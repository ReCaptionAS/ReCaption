// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

import java.util.Base64

/** Výsledek žádosti o relaci (díl 2, § 2.3). */
sealed class RpInitResult {
    class Ok(val nonce: ByteArray) : RpInitResult()
    /** Odpověď bez úspěchu (RpCause.REQUEST_REJECTED); appReason = RP-Application-Reason, serverVersion = RP-Version. */
    class Rejected(val httpCode: Int, val appReason: Long?, val serverVersion: String?) : RpInitResult()
    /** Hlavička nejde rozebrat, je delší než 512 B, nebo nonce není 16 B (RpCause.REQUEST_BAD_RESPONSE). */
    class Bad(val detail: String) : RpInitResult()
}

/** Žádost o relaci a žádost řídicího kanálu (díl 2, § 2 a § 4.1–4.3). */
object RpSessionMsg {
    const val PORT = 9295
    const val MAX_HEAD = 512

    /** registKey do prvního nulového bajtu, hex malými písmeny. */
    fun registKeyHex(registKey: ByteArray): String {
        val z = registKey.indexOf(0.toByte())
        return RpBytes.hex(if (z < 0) registKey else registKey.copyOf(z))
    }

    fun initRequest(hostIp: String, registKey: ByteArray, version: String = "1.0"): ByteArray = (
        "GET /sie/ps5/rp/sess/init HTTP/1.1\r\n" +
        "Host: $hostIp:$PORT\r\n" +
        "User-Agent: remoteplay Windows\r\n" +
        "Connection: close\r\n" +
        "Content-Length: 0\r\n" +
        "RP-Registkey: ${registKeyHex(registKey)}\r\n" +
        "Rp-Version: $version\r\n" +
        "\r\n").toByteArray(Charsets.US_ASCII)

    fun parseInit(head: ByteArray): RpInitResult {
        if (head.size > MAX_HEAD) return RpInitResult.Bad("hlavička delší než $MAX_HEAD B")
        val h = RpHttpHead.parse(head) ?: return RpInitResult.Bad("hlavička nejde rozebrat")
        val nonceText = h.get("RP-Nonce")
        if (h.code == 200 && nonceText != null) {
            val nonce = b64(nonceText) ?: return RpInitResult.Bad("neplatný nonce")
            if (nonce.size != 16) return RpInitResult.Bad("neplatný nonce (${nonce.size} B)")
            return RpInitResult.Ok(nonce)
        }
        return RpInitResult.Rejected(h.code, h.get("RP-Application-Reason")?.let { RpHttpHead.hexNumber(it) },
            h.get("RP-Version", ignoreCase = true))
    }

    /** Base64 shovívavě (i bez „=“, odchylka O16); chyba → null. */
    fun b64(s: String): ByteArray? = try { Base64.getDecoder().decode(s.trim()) } catch (_: IllegalArgumentException) { null }

    private fun enc(b: ByteArray): String = Base64.getEncoder().encodeToString(b)

    fun did(random16: ByteArray): ByteArray {
        require(random16.size == 16)
        return RpBytes.unhex("00180000000700400080")!! + random16 + ByteArray(6)
    }

    /** § 4.1–4.2; did32 = celých 32 B. Lokální počítadlo po žádosti = 5. */
    fun ctrlRequest(hostIp: String, registKey: ByteArray, cipher: RpCfb, did32: ByteArray, codec: RpCodec, version: String = "1.0"): ByteArray {
        val auth = enc(cipher.encrypt(0, registKey.copyOf(16)))
        val did = enc(cipher.encrypt(1, did32))
        val os = enc(cipher.encrypt(2, "Win10.0.0".toByteArray(Charsets.US_ASCII) + byteArrayOf(0)))
        val bitrate = enc(cipher.encrypt(3, ByteArray(4)))
        val t = codec.streamingType
        val stream = enc(cipher.encrypt(4, byteArrayOf(t.toByte(), (t shr 8).toByte(), (t shr 16).toByte(), (t shr 24).toByte())))
        return ("GET /sie/ps5/rp/sess/ctrl HTTP/1.1\r\n" +
            "Host: $hostIp:$PORT\r\n" +
            "User-Agent: remoteplay Windows\r\n" +
            "Connection: keep-alive\r\n" +
            "Content-Length: 0\r\n" +
            "RP-Auth: $auth\r\n" +
            "RP-Version: $version\r\n" +
            "RP-Did: $did\r\n" +
            "RP-ControllerType: 3\r\n" +
            "RP-ClientType: 11\r\n" +
            "RP-OSType: $os\r\n" +
            "RP-ConPath: 1\r\n" +
            "RP-PadProcNo: 3\r\n" +
            "RP-StartBitrate: $bitrate\r\n" +
            "RP-StreamingType: $stream\r\n" +
            "\r\n").toByteArray(Charsets.US_ASCII)
    }

    class CtrlAccepted(val serverType: Int?, val prohibit: Boolean, val remoteCounter: Long)

    /** Odpověď řídicího kanálu (§ 4.3); null = chyba (CTRL_CONNECT, 8). */
    fun parseCtrl(head: ByteArray, cipher: RpCfb): CtrlAccepted? {
        if (head.size > MAX_HEAD) return null
        val h = RpHttpHead.parse(head) ?: return null
        if (h.code != 200) return null
        var type: Int? = null
        var remote = 0L
        h.get("RP-Server-Type")?.let { st ->
            val b = b64(st) ?: return null
            if (b.size > 16) return null
            if (b.size == 16) {
                type = cipher.decrypt(0, b)[0].toInt() and 0xFF
                remote = 1
            }
        }
        val prohibit = h.get("RP-Prohibit")?.trim()?.toIntOrNull() == 1
        return CtrlAccepted(type, prohibit, remote)
    }
}

/** Klíče relace z nonce a morning (díl 2, § 3). */
object RpSessionKeys {
    fun cipherKey(nonce: ByteArray, morning: ByteArray): ByteArray {
        val b = T_B[(nonce[7].toInt() and 0xFF) ushr 3]
        return ByteArray(16) { i -> ((((morning[i].toInt() and 0xFF) + 0x18 + i) and 0xFF) xor (nonce[i].toInt() and 0xFF) xor (b[i].toInt() and 0xFF)).toByte() }
    }

    fun salt(nonce: ByteArray): ByteArray {
        val a = T_A[(nonce[0].toInt() and 0xFF) ushr 3]
        return ByteArray(16) { i -> ((((nonce[i].toInt() and 0xFF) - 0x2D - i) and 0xFF) xor (a[i].toInt() and 0xFF)).toByte() }
    }

    fun cipher(crypto: RpCrypto, nonce: ByteArray, morning: ByteArray): RpCfb =
        RpCfb(crypto, cipherKey(nonce, morning), salt(nonce))

    /** Tabulka A (prvních 16 B každého řádku; pevné hodnoty protokolu PS5). */
    private val T_A: List<ByteArray> = listOf(
        "7fae83204739b65b239b5ca537c4df59",
        "2ab3fdb232863ce71a96149db1d99072",
        "88ace4147723049e30ec3f27e7c2b176",
        "a1ee5deac0b968eea261b9b469120990",
        "ff23bb189356ff48d8d371a1c3613083",
        "54056b8d42560401d80be7830a66b294",
        "5217285ce510c77703ba5189736a2868",
        "b16778794c6eb197b3b77f54a7025535",
        "e7566bc33cee8931d5f1235cec453c55",
        "331720a07617233f76acb4cc075a6222",
        "589615c9f8197ba007b301c8fce0b6f4",
        "30b6688750069854512b2e5715011f85",
        "bafa39eccfe812883083a62ad208d5ae",
        "fb2f1383ce0a24cb427aa6266d52d69b",
        "abca48539e31055d5078e50d2d877c83",
        "3fbc19ae901bce021d75d3d16fd1c2f0",
        "48f0b337054dbe6927da04c233a345b1",
        "7171e0f3cc8ba618886d1e2f3c6b6989",
        "e6c5f900ca329f2087d7ea1518bbe024",
        "450ce7c21abcccff6d3f1557941ca225",
        "61a2b1ef31a8a9021aa289f8ecee97f6",
        "9d95f3c75dcb12082c49e1d5936752a3",
        "9ee54462eeebbea49a953db3693fda9a",
        "f3e20b7255138b971258f44a5236c642",
        "6c78c98b44bc858093ba6ce3d23995c6",
        "5814c5a2d9ef2d9d97f7ec55f72e4c0f",
        "e8b8348645fcf461934a7f2c3febd1ce",
        "c3d21cc10e4a44f774ce00694399bdb7",
        "7d2b99ce223b2dc96f4d38874520c567",
        "1113e6e7866892930a71a55b9501ae09",
        "17d5d72f9e5686d1989c24a28284adee",
        "07facfea1be76dc1f38a0b214e6647a4"
    ).map { RpBytes.unhex(it)!! }

    /** Tabulka B (prvních 16 B každého řádku; pevné hodnoty protokolu PS5). */
    private val T_B: List<ByteArray> = listOf(
        "e134171df517dae11be60c7335d46b42",
        "f4b69372ae46405d263098f8c7beb72c",
        "cf797090c57af3b13d590859e141ae65",
        "1d37b5a78b198a50502da9894e6e7dbf",
        "2989b61132db0d7558e29a1a1b08662a",
        "309b97be9f0c1e4eff3ae20615ba579d",
        "4942db524bbbd9638f6d9d3bd7e349bc",
        "dc76ac59e6e356811d29f96548c37050",
        "d488bf3a7e0022b28a80fef9751ad1cc",
        "19076062dc4b996495eaf6ccfc97e57f",
        "ebfcdaf3423a43b0d224fe04d1314777",
        "55bc0a759082a2182f12263192eb4738",
        "6e45e09983807402e304e67a64c9088a",
        "f0993426a2a5c815e9916fd7c1c7e6c5",
        "5d2c6b55bb5b44d1f8369b81193a4718",
        "d7aef2b8b1c1b7d6e89f6a68317dbef3",
        "9ff2e237410986523faca4984e426c81",
        "64316bfdf8017514acb5182fefd5424d",
        "2d392c1124220fac65bfd6daef8200fb",
        "622c8dd8b6776e1a2aa534daad756488",
        "6cb018cec8ed825d4d1843895706fdc2",
        "5c82232b437f55ecf8fb23ed49921dcf",
        "3b6aad42071a765eda5a23441d2dc9ec",
        "61f29b4fb412334d6a86e2f0d94d457a",
        "098a95edd9862af2c6fd722f3d189f7f",
        "ab504885710d68559196a28751daf84c",
        "b045bd9f988d5a504765686fc308784c",
        "90c256a96203d1bd7754706a96cebde0",
        "57cbf44d2c8fb82cae4e314deeb95031",
        "7530ffb1fcef2e0508283d448a4a03e3",
        "546913d59b68125b4acfa2b9509fc0cc",
        "1bcd10d79229651e028d084e68d370f7"
    ).map { RpBytes.unhex(it)!! }
}
