// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Rozebraná zpráva od konzole (díl 3, § 7.1). */
sealed class TkMessage {
    data class Bang(val versionOk: Boolean, val keyOk: Boolean, val pubKey: ByteArray, val sig: ByteArray,
                    val serverVersion: Int, val sessionKey: String) : TkMessage() {
        override fun toString() = "Bang(verze=$versionOk, klíč=$keyOk, ${pubKey.size} B, podpis ${sig.size} B, server $serverVersion)"
    }
    data class Resolution(val width: Int, val height: Int, val header: ByteArray) {
        override fun toString() = "${width}x$height (${header.size} B)"
    }
    data class StreamInfo(val resolutions: List<Resolution>, val audioHeader: ByteArray) : TkMessage() {
        override fun toString() = "StreamInfo($resolutions, zvuk ${audioHeader.size} B)"
    }
    data class Disconnect(val reason: String) : TkMessage()
    data class Other(val type: Int) : TkMessage()
}

/** Zprávy protobufu v obalu (díl 3, § 7). */
object TakionProto {
    const val BIG = 0; const val BANG = 1; const val HEARTBEAT_T = 3; const val CORRUPT = 5; const val DISCONNECT = 8
    const val STREAMINFO = 13; const val STREAMINFO_ACK_T = 14; const val QUALITY = 16; const val CONTROLLER = 21; const val IDR = 25

    private fun w() = Proto.Writer()

    fun big(sessionId: String, launchSpecB64: String, ecdhPub: ByteArray, ecdhSig: ByteArray, version: Int = 12): ByteArray =
        w().varint(1, BIG.toLong()).message(2, w().varint(1, version.toLong()).text(2, sessionId).text(3, launchSpecB64)
            .bytes(4, byteArrayOf(0, 0, 0, 0)).bytes(5, ecdhPub).bytes(6, ecdhSig)).toBytes()

    fun big(b: RpBig): ByteArray = big(b.sessionId, b.launchSpecB64, b.ecdhPub, b.ecdhSig, b.clientVersion)

    val HEARTBEAT: ByteArray = w().varint(1, HEARTBEAT_T.toLong()).toBytes()
    val STREAMINFO_ACK: ByteArray = w().varint(1, STREAMINFO_ACK_T.toLong()).toBytes()
    val IDR_REQUEST: ByteArray = w().varint(1, IDR.toLong()).toBytes()
    fun controllerConnection(type: RpPadType): ByteArray =
        w().varint(1, CONTROLLER.toLong()).message(22, w().bool(2, true).varint(3, type.wire.toLong())).toBytes()
    val CONTROLLER_DS4: ByteArray = controllerConnection(RpPadType.DUALSHOCK4)
    val MIC_STREAMINFO: ByteArray = w().varint(1, STREAMINFO.toLong())
        .message(15, w().bytes(2, RpBytes.unhex("01100000bb80000001e000000001")!!)).toBytes()

    fun disconnect(reason: String = "Client Disconnecting"): ByteArray =
        w().varint(1, DISCONNECT.toLong()).message(10, w().text(1, reason)).toBytes()

    fun corruptFrame(start: Int, end: Int): ByteArray =
        w().varint(1, CORRUPT.toLong()).message(6, w().varint(1, start.toLong() and 0xFFFFFFFFL).varint(2, end.toLong() and 0xFFFFFFFFL)).toBytes()

    /** null = nejde rozebrat (i pole delší než mez § 9.3a); text DISCONNECT delší než 255 B se ořízne. */
    fun parse(b: ByteArray): TkMessage? {
        val f = Proto.fields(b) ?: return null
        val type = f.lastOrNull { it.number == 1 && it.wire == 0 }?.varint?.toInt() ?: 0
        fun inner(n: Int): List<Proto.Field>? {
            val raw = f.lastOrNull { it.number == n && it.wire == 2 }?.bytes ?: return null
            return Proto.fields(raw)
        }
        fun has(n: Int) = f.any { it.number == n && it.wire == 2 }
        return when (type) {
            BANG -> {
                if (!has(3)) return TkMessage.Other(type)
                val g = inner(3) ?: return null
                val pub = g.lastOrNull { it.number == 8 && it.wire == 2 }?.bytes ?: ByteArray(0)
                val sig = g.lastOrNull { it.number == 9 && it.wire == 2 }?.bytes ?: ByteArray(0)
                if (pub.size > 128 || sig.size > 32) return null
                TkMessage.Bang(
                    versionOk = (g.lastOrNull { it.number == 4 && it.wire == 0 }?.varint ?: 0) != 0L,
                    keyOk = (g.lastOrNull { it.number == 3 && it.wire == 0 }?.varint ?: 0) != 0L,
                    pubKey = pub, sig = sig,
                    serverVersion = (g.lastOrNull { it.number == 1 && it.wire == 0 }?.varint ?: 0).toInt(),
                    sessionKey = g.lastOrNull { it.number == 5 && it.wire == 2 }?.bytes?.let { String(it, Charsets.UTF_8) } ?: "")
            }
            STREAMINFO -> {
                if (!has(15)) return TkMessage.Other(type)
                val g = inner(15) ?: return null
                val res = ArrayList<TkMessage.Resolution>()
                for (p in g) {
                    if (p.number != 1 || p.wire != 2) continue
                    val r = Proto.fields(p.bytes!!) ?: return null
                    val header = r.lastOrNull { it.number == 3 && it.wire == 2 }?.bytes ?: continue
                    if (res.size >= 8) continue
                    res.add(TkMessage.Resolution(
                        (r.lastOrNull { it.number == 1 && it.wire == 0 }?.varint ?: 0).toInt(),
                        (r.lastOrNull { it.number == 2 && it.wire == 0 }?.varint ?: 0).toInt(), header))
                }
                val audio = g.lastOrNull { it.number == 2 && it.wire == 2 }?.bytes ?: ByteArray(0)
                // jiná délka zvukové hlavičky než 14 B jen do záznamu (místní spec díl 2 § 8.4), nikdy konec spojení
                TkMessage.StreamInfo(res, audio)
            }
            DISCONNECT -> {
                if (!has(10)) return TkMessage.Other(type)
                val g = inner(10) ?: return null
                var r = g.lastOrNull { it.number == 1 && it.wire == 2 }?.bytes ?: ByteArray(0)
                if (r.size > 255) r = r.copyOf(255)
                TkMessage.Disconnect(String(r, Charsets.UTF_8))
            }
            else -> TkMessage.Other(type)
        }
    }

    /** Kolik profilů STREAMINFO bylo zahozeno nad mez 8 – jen do záznamu. */
    fun streamInfoProfiles(b: ByteArray): Int {
        val f = Proto.fields(b) ?: return 0
        val g = f.lastOrNull { it.number == 15 && it.wire == 2 }?.bytes?.let { Proto.fields(it) } ?: return 0
        return g.count { it.number == 1 && it.wire == 2 }
    }
}
