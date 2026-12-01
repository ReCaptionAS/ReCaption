// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

import java.util.Base64

/** Launch spec – parametry obrazu pro konzoli (díl 2, § 8). Pevná šablona, kterou PS5 očekává. */
object LaunchSpec {
    const val MTU = 1454; const val RTT_MS = 1

    fun json(p: RpVideoProfile, handshakeKey: ByteArray, mtu: Int = MTU, rttMs: Int = RTT_MS): String =
        "{\"sessionId\":\"sessionId4321\",\"streamResolutions\":[{\"resolution\":{\"width\":${p.width},\"height\":${p.height}}," +
        "\"maxFps\":${p.maxFps},\"score\":10}]," +
        "\"network\":{\"bwKbpsSent\":${p.bitrateKbps},\"bwLoss\":0.001000,\"mtu\":$mtu,\"rtt\":$rttMs,\"ports\":[53,2053]},\"slotId\":1," +
        "\"appSpecification\":{\"minFps\":30,\"minBandwidth\":0,\"extTitleId\":\"ps3\",\"version\":1,\"timeLimit\":1,\"startTimeout\":100," +
        "\"afkTimeout\":100,\"afkTimeoutDisconnect\":100},\"konan\":{\"ps3AccessToken\":\"accessToken\",\"ps3RefreshToken\":\"refreshToken\"}," +
        "\"requestGameSpecification\":{\"model\":\"bravia_tv\",\"platform\":\"android\",\"audioChannels\":\"5.1\",\"language\":\"sp\"," +
        "\"acceptButton\":\"X\",\"connectedControllers\":[\"xinput\",\"ds3\",\"ds4\"],\"yuvCoefficient\":\"bt601\",\"videoEncoderProfile\":\"hw4.1\"," +
        "\"audioEncoderProfile\":\"audio1\",\"adaptiveStreamMode\": \"resize\"},\"userProfile\":{\"onlineId\":\"psnId\",\"npId\":\"npId\"," +
        "\"region\":\"US\",\"languagesUsed\":[\"en\",\"jp\"]},\"videoCodec\":\"${p.codec.launchName}\"," +
        "\"dynamicRange\":\"${if (p.codec.hdr) "HDR" else "SDR"}\",\"handshakeKey\":\"${Base64.getEncoder().encodeToString(handshakeKey)}\"}"

    /** JSON + 00, XOR s RP-CFB(počítadlo 0) nad nulami (= OFB), base64. */
    fun encode(json: String, cipher: RpCfb): String {
        val t = json.toByteArray(Charsets.US_ASCII) + byteArrayOf(0)
        val stream = cipher.encrypt(0, ByteArray(t.size))
        for (i in t.indices) t[i] = (t[i].toInt() xor stream[i].toInt()).toByte()
        return Base64.getEncoder().encodeToString(t)
    }
}

/** Obsah zprávy BIG (díl 2, § 9); kódování v TakionProto (díl 3). */
class RpBig(val sessionId: String, val launchSpecB64: String, val ecdhPub: ByteArray, val ecdhSig: ByteArray) {
    val clientVersion = 12
    val encryptedKey = byteArrayOf(0, 0, 0, 0)
}
