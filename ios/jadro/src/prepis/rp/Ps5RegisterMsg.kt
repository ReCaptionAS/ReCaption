// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

import java.util.Base64

/** Výsledek spárování – pole odpovídají tomu, co se uloží do Ps5Host. */
data class Ps5Registered(
    val name: String,            // PS5-Nickname, "" když chybí
    val registKey: ByteArray,    // 16 B, text doplněný nulami
    val morning: ByteArray,      // RP-Key, 16 B
    val mac: ByteArray,          // 6 B
    val keyType: Int,            // RP-KeyType, 0 když chybí
    val apSsid: String, val apBssid: String, val apKey: String, val apName: String,
) {
    override fun equals(other: Any?): Boolean = other is Ps5Registered && name == other.name &&
        registKey.contentEquals(other.registKey) && morning.contentEquals(other.morning) && mac.contentEquals(other.mac) &&
        keyType == other.keyType && apSsid == other.apSsid && apBssid == other.apBssid && apKey == other.apKey && apName == other.apName
    override fun hashCode(): Int = name.hashCode() * 31 + registKey.contentHashCode()
    /** Bez klíčů – do záznamu. */
    override fun toString(): String = "Ps5Registered(name=$name, keyType=$keyType, mac=${RpBytes.hex(mac)})"
}

enum class PairError { PAIRING_SCREEN_CLOSED, NO_RESPONSE, CONNECT_FAILED, WRONG_PIN, WRONG_ACCOUNT,
                       IN_USE, CONSOLE_CRASH, VERSION, REFUSED, BAD_RESPONSE, NETWORK, CANCELED }

/** Chyba párování s důvodem; [reasonCode] = RP-Application-Reason, je-li. */
class PairException(val error: PairError, val reasonCode: Long? = null, msg: String? = null) :
    Exception(msg ?: error.name)

/** Zprávy registrace (spárování) s PS5 – díl 1, § 3. */
object Ps5RegisterMsg {
    const val PORT = 9295
    const val PAD = 0x1E0
    const val MAX_RESPONSE = 1500

    /** Pevný identifikátor klienta Remote Play, který PS5 vyžaduje. */
    const val CLIENT_TYPE = "dabfa2ec873de5839bee8d3f4c0239c4282c07c25c6077a2931afcf0adc0d34f"

    /** Sloupec 1 tabulky klíčů registrace PS5 (posun p0 = 1 při výplni 0x41). */
    private val R0 = RpBytes.unhex("d860e146bdb0bd94b460070bb14fe723")!!
    /** Sloupec 8 tabulky zakrytí PS5 (posun p1 = 8 při výplni 0x41). */
    private val R1 = RpBytes.unhex("a83761b527fc076e62433aa701958a85")!!

    /** Hledání pro registraci: „SRC3“ + 0. */
    val SEARCH: ByteArray = "SRC3".toByteArray(Charsets.US_ASCII) + byteArrayOf(0)

    /** Platná odpověď na hledání začíná „RES3“. */
    fun isSearchReply(d: ByteArray, len: Int = d.size): Boolean =
        len >= 4 && d[0] == 'R'.code.toByte() && d[1] == 'E'.code.toByte() && d[2] == 'S'.code.toByte() && d[3] == '3'.code.toByte()

    /** Hlavička HTTP (§ 3.2) pro tělo délky [bodyLength]. */
    fun header(bodyLength: Int): ByteArray = (
        "POST /sie/ps5/rp/sess/rgst HTTP/1.1\r\n" +
        " HTTP/1.1\r\n" +
        "HOST: 10.0.2.15\r\n" +
        "User-Agent: remoteplay Windows\r\n" +
        "Connection: close\r\n" +
        "Content-Length: $bodyLength\r\n" +
        "RP-Version: 1.0\r\n" +
        "\r\n").toByteArray(Charsets.US_ASCII)

    /** Tělo (§ 3.3) + klíč šifry a sůl pro rozšifrování odpovědi. */
    class Body(val bytes: ByteArray, val cipher: RpCfb)

    /** Klíč šifry K: R0 s PINem v posledních čtyřech bajtech. */
    fun cipherKey(pin: Int): ByteArray {
        val k = R0.copyOf()
        k[12] = (k[12].toInt() xor ((pin ushr 24) and 0xFF)).toByte()
        k[13] = (k[13].toInt() xor ((pin ushr 16) and 0xFF)).toByte()
        k[14] = (k[14].toInt() xor ((pin ushr 8) and 0xFF)).toByte()
        k[15] = (k[15].toInt() xor (pin and 0xFF)).toByte()
        return k
    }

    /** Zakrytá sůl Z (§ 3.3 bod 5). */
    fun maskedSalt(salt: ByteArray): ByteArray =
        ByteArray(16) { i -> (((salt[i].toInt() xor R1[i].toInt()) and 0xFF) + 0xD3 + i).toByte() }

    fun innerText(accountId: ByteArray): ByteArray =
        ("Client-Type: $CLIENT_TYPE\r\nNp-AccountId: ${Base64.getEncoder().encodeToString(accountId)}\r\n")
            .toByteArray(Charsets.US_ASCII)

    fun body(crypto: RpCrypto, salt: ByteArray, pin: Int, accountId: ByteArray): Body {
        require(salt.size == 16 && accountId.size == 8)
        val pad = ByteArray(PAD) { 0x41 }
        val z = maskedSalt(salt)
        System.arraycopy(z, 8, pad, 0xC7, 8)
        System.arraycopy(z, 0, pad, 0x191, 8)
        val cipher = RpCfb(crypto, cipherKey(pin), salt.copyOf())
        return Body(pad + cipher.encrypt(0, innerText(accountId)), cipher)
    }

    /** Rozšifrované tělo odpovědi → výsledek, nebo PairException(BAD_RESPONSE). [log] dostane neznámé klíče. */
    fun parse(decrypted: ByteArray, log: (String) -> Unit = {}): Ps5Registered {
        var end = decrypted.indexOf(0.toByte())
        if (end < 0) end = decrypted.size
        val text = String(decrypted, 0, end, Charsets.UTF_8)
        val values = HashMap<String, String>()
        for (raw in text.split('\r', '\n')) {
            if (raw.isEmpty()) continue
            val c = raw.indexOf(':')
            if (c < 0) throw PairException(PairError.BAD_RESPONSE, msg = "řádek bez dvojtečky")
            val key = raw.substring(0, c)
            var v = raw.substring(c + 1)
            if (v.startsWith(" ")) v = v.substring(1)
            if (v.isEmpty()) throw PairException(PairError.BAD_RESPONSE, msg = "prázdná hodnota $key")
            values[key] = v
            if (key !in KNOWN) log("neznámý klíč $key")
        }
        fun hexOf(key: String, max: Int, exact: Boolean): ByteArray? {
            val b = values[key]?.let { RpBytes.unhex(it) } ?: return null
            if (b.size > max || (exact && b.size != max)) return null
            return b
        }
        val regist = hexOf("PS5-RegistKey", 16, false) ?: throw PairException(PairError.BAD_RESPONSE, msg = "PS5-RegistKey")
        val morning = hexOf("RP-Key", 16, true) ?: throw PairException(PairError.BAD_RESPONSE, msg = "RP-Key")
        val mac = hexOf("PS5-Mac", 6, true) ?: throw PairException(PairError.BAD_RESPONSE, msg = "PS5-Mac")
        val nick = values["PS5-Nickname"]?.takeIf { it.toByteArray(Charsets.UTF_8).size <= 31 } ?: ""
        values["RP-SupportCmd"]?.let { log("RP-SupportCmd $it") }
        return Ps5Registered(
            name = nick, registKey = regist.copyOf(16), morning = morning, mac = mac,
            keyType = values["RP-KeyType"]?.let { parseNumber(it) } ?: 0,
            apSsid = values["AP-Ssid"] ?: "", apBssid = values["AP-Bssid"] ?: "",
            apKey = values["AP-Key"] ?: "", apName = values["AP-Name"] ?: "",
        )
    }

    private val KNOWN = setOf("PS5-RegistKey", "RP-Key", "PS5-Mac", "PS5-Nickname", "AP-Ssid", "AP-Bssid",
        "AP-Key", "AP-Name", "RP-KeyType", "RP-SupportCmd")

    private fun parseNumber(s: String): Int? {
        val t = s.trim()
        return if (t.startsWith("0x") || t.startsWith("0X")) t.substring(2).toLongOrNull(16)?.toInt() else t.toLongOrNull()?.toInt()
    }

    /** RP-Application-Reason → PairError (§ 3.5). */
    fun reason(code: Long): PairError = when (code) {
        0x80108b09L -> PairError.WRONG_PIN
        0x80108b02L -> PairError.WRONG_ACCOUNT
        0x80108b10L -> PairError.IN_USE
        0x80108b15L -> PairError.CONSOLE_CRASH
        0x80108b11L -> PairError.VERSION
        else -> PairError.REFUSED
    }

    /** Rozebraná hlavička odpovědi. */
    class Head(val code: Int, val reason: Long?, val contentLength: Int?)

    /** Hlavička odpovědi (text do prázdného řádku) → Head; nejde rozebrat → PairException(BAD_RESPONSE). */
    fun parseHead(text: String): Head {
        val head = RpHttpHead.parse(text) ?: throw PairException(PairError.BAD_RESPONSE, msg = "hlavička")
        return Head(head.code, head.get("RP-Application-Reason")?.let { RpHttpHead.hexNumber(it) },
            head.get("Content-Length", true)?.trim()?.toIntOrNull())
    }

    /** Chyba pro hlavičku odpovědi, null = kód 200 a tělo jde číst (§ 3.11). [headLen] = délka hlavičky v bajtech. */
    fun headError(h: Head, headLen: Int): PairException? {
        if (h.code != 200) return if (h.reason != null) PairException(reason(h.reason), h.reason) else PairException(PairError.REFUSED)
        val n = h.contentLength ?: return PairException(PairError.BAD_RESPONSE, msg = "Content-Length")
        if (n <= 0) return PairException(PairError.BAD_RESPONSE, msg = "Content-Length")
        if (headLen.toLong() + n > MAX_RESPONSE) return PairException(PairError.BAD_RESPONSE, msg = "odpověď příliš dlouhá")
        return null
    }
}
