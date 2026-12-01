// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

import java.util.Base64

/** Typy řídicích zpráv (pevná čísla protokolu, díl 2 § 4.5). */
object RpCtrlType {
    const val DISPLAY_A = 0x01; const val PIN_REQ = 0x04; const val LOGIN = 0x05; const val DISPLAY_B = 0x16
    const val SESSION_ID = 0x33; const val MIC = 0x36; const val GOTO_BED = 0x50; const val HEARTBEAT_REQ = 0xfe
    const val HEARTBEAT_REP = 0x1fe; const val DISPLAY_DEVICES = 0x910; const val PIN_REP = 0x8004
}

class RpCtrlMsg(val type: Int, val body: ByteArray) {
    override fun toString() = "RpCtrlMsg(0x%x, %d B)".format(type, body.size)
}

/** Přeplnění vyrovnávací paměti řídicího kanálu (zpráva > 512 B včetně hlavičky, díl 2 § 4.4). */
class RpCtrlOverflow(val messageLength: Long) : Exception("řídicí zpráva delší než 512 B")

/** Rámce a počítadla řídicího kanálu (díl 2, § 4.4). Není vláknově bezpečné. */
class RpCtrlCodec(private val cipher: RpCfb, remoteCounter: Long, localCounter: Long = 5) {
    var local: Long = localCounter; private set
    var remote: Long = remoteCounter; private set
    private val buf = ByteArray(MAX)
    private var len = 0

    fun encode(type: Int, body: ByteArray = ByteArray(0)): ByteArray {
        val out = ByteArray(8 + body.size)
        RpBytes.put32(out, 0, body.size.toLong())
        RpBytes.put16(out, 4, type)
        if (body.isNotEmpty()) {
            System.arraycopy(cipher.encrypt(local, body), 0, out, 8, body.size)
            local++
        }
        return out
    }

    /** Přidá přijaté bajty, vrátí hotové zprávy (rozšifrované). Hází RpCtrlOverflow při 8 + n > 512. */
    fun feed(bytes: ByteArray, off: Int = 0, len: Int = bytes.size): List<RpCtrlMsg> {
        val out = ArrayList<RpCtrlMsg>()
        var o = off
        var left = len
        while (true) {
            // co nejvíc do vyrovnávací paměti
            val n = minOf(left, MAX - this.len)
            System.arraycopy(bytes, o, buf, this.len, n)
            this.len += n; o += n; left -= n
            var progressed = false
            while (this.len >= 8) {
                val bodyLen = RpBytes.u32(buf, 0)
                if (8 + bodyLen > MAX) throw RpCtrlOverflow(8 + bodyLen)
                val total = 8 + bodyLen.toInt()
                if (this.len < total) break
                val type = RpBytes.u16(buf, 4)
                var body = buf.copyOfRange(8, total)
                if (body.isNotEmpty()) { body = cipher.decrypt(remote, body); remote++ }
                out.add(RpCtrlMsg(type, body))
                System.arraycopy(buf, total, buf, 0, this.len - total)
                this.len -= total
                progressed = true
            }
            if (left == 0) return out
            if (!progressed && this.len == MAX) throw RpCtrlOverflow(this.len.toLong())
        }
    }

    companion object { const val MAX = 512 }
}

/**
 * Logika řídicího kanálu bez sítě (díl 2, § 4.6–4.10): co odpovědět, jakou událost hlásit, odpočet 10 s
 * a náhradní číslo relace. Čas zvenku: monotónní ms. Není vláknově bezpečná – volá ji jen vlákno kanálu.
 */
class RpCtrlLogic(
    /** Celé sekundy monotónních hodin od spuštění zařízení. */
    private val uptimeSeconds: () -> Long,
    /** Náhoda pro náhradní číslo; výjimka → Fail(CTRL_LOST). */
    private val random: (Int) -> ByteArray,
    private val log: (String) -> Unit = {},
    /** DUALSENSE → úvodní zprávy 0x13, 0x11, 0x36, 0x36, 0x910 (díl 7, § 7). */
    private val padType: RpPadType = RpPadType.DUALSHOCK4,
) {
    sealed class Out {
        class Send(val type: Int, val body: ByteArray) : Out() {
            override fun toString() = "Send(0x%x, %s)".format(type, RpBytes.hex(body))
        }
        /** Odpověď 200 na /sess/ctrl přijata – start 10 s na číslo relace. */
        class Accepted(val serverType: Int?) : Out() { override fun toString() = "Accepted($serverType)" }
        /** Číslo relace: z 0x33 (fallback = false), nebo náhradní po vypršení 10 s (fallback = true). Jen jednou. */
        class SessionId(val id: String, val fallback: Boolean) : Out() { override fun toString() = "SessionId(${id.length} znaků, fallback=$fallback)" }
        class PinRequest(val incorrect: Boolean) : Out() { override fun toString() = "PinRequest($incorrect)" }
        object LoggedIn : Out() { override fun toString() = "LoggedIn" }
        class CantDisplay(val cant: Boolean) : Out() { override fun toString() = "CantDisplay($cant)" }
        /** Selhání: CTRL_CONNECT (8, do odpovědi 200) nebo CTRL_LOST (7, potom). Vlákno kanálu končí. */
        class Fail(val cause: RpCause, val detail: String) : Out() { override fun toString() = "Fail($cause, $detail)" }
        /** Konzole zavřela TCP po odpovědi 200 – není selhání, vlákno kanálu končí. */
        object Closed : Out() { override fun toString() = "Closed" }
    }

    private var accepted = false
    private var deadline = Long.MAX_VALUE
    private var pinWaiting = false
    private var pinRequests = 0
    private var dispA = false
    private var dispB = false

    var sessionId: String? = null
        private set

    /** Odpověď 200 rozebrána: Accepted, při prohibit i CantDisplay(true); start odpočtu. */
    fun accepted(a: RpSessionMsg.CtrlAccepted, nowMs: Long): List<Out> {
        accepted = true
        deadline = nowMs + SESSION_ID_MS
        val out = ArrayList<Out>()
        out.add(Out.Accepted(a.serverType))
        if (a.prohibit) out.add(Out.CantDisplay(true))
        return out
    }

    fun onMessage(m: RpCtrlMsg, nowMs: Long): List<Out> {
        val b = m.body
        return when (m.type) {
            RpCtrlType.SESSION_ID -> {
                if (sessionId != null) { log("další číslo relace ignorováno"); emptyList() }
                else {
                    if (b.isNotEmpty() && (b[0].toInt() and 0xFF) != 0x4a) log("číslo relace: první bajt 0x%02x".format(b[0].toInt() and 0xFF))
                    val id = parseSessionId(b)
                    if (id != null) haveSession(id, false) else { log("neplatné číslo relace: ${popisTela(b)}"); fallback() }
                }
            }
            RpCtrlType.PIN_REQ -> when {
                sessionId != null -> listOf(Out.Fail(RpCause.CTRL_LOST, "žádost o PIN po čísle relace"))
                pinWaiting -> { log("žádost o PIN, předchozí ještě čeká"); emptyList() }
                else -> pinRequest()
            }
            RpCtrlType.LOGIN -> {
                if (b.isEmpty()) { log("přihlášení bez těla"); emptyList() }
                else {
                    if (b.size != 1) log("přihlášení: tělo ${b.size} B")
                    if (b[0].toInt() == 0) listOf(Out.LoggedIn)
                    else when {
                        sessionId != null -> { log("špatný PIN po čísle relace"); emptyList() }
                        pinRequests == 0 -> { log("špatný PIN bez žádosti"); emptyList() }
                        pinWaiting -> { log("špatný PIN, žádost ještě čeká"); emptyList() }
                        else -> pinRequest()
                    }
                }
            }
            RpCtrlType.HEARTBEAT_REQ -> {
                if (b.isNotEmpty()) log("heartbeat s tělem ${b.size} B")
                listOf(Out.Send(RpCtrlType.HEARTBEAT_REP, ByteArray(0)))
            }
            RpCtrlType.DISPLAY_A -> {
                if (b.isEmpty()) emptyList()
                else if (b[0].toInt() == 1) { dispA = true; emptyList() }
                else if (b[0].toInt() == 0 && !dispB) { dispA = false; listOf(Out.CantDisplay(false)) }
                else emptyList()
            }
            RpCtrlType.DISPLAY_B -> {
                if (b.size < 2) emptyList()
                else {
                    val allOk = b[0].toInt() == 1 && (b[1].toInt() and 0xFF) == 0xff
                    var out: List<Out> = emptyList()
                    if (dispA && !allOk && !dispB) { dispB = true; out = listOf(Out.CantDisplay(true)) }
                    else if (dispB && allOk) dispB = false
                    out
                }
            }
            else -> { log("řídicí zpráva 0x%x, %d B".format(m.type, b.size)); emptyList() }
        }
    }

    private fun pinRequest(): List<Out> {
        val incorrect = pinRequests > 0
        pinRequests++
        pinWaiting = true
        return listOf(Out.PinRequest(incorrect))
    }

    /** PIN pro čekající žádost → Send(0x8004, …) a nový odpočet 10 s; bez čekající žádosti prázdný seznam (O11). */
    fun pin(pin: String, nowMs: Long): List<Out> {
        if (!pinWaiting) return emptyList()
        pinWaiting = false
        deadline = nowMs + SESSION_ID_MS
        return listOf(Out.Send(RpCtrlType.PIN_REP, pin.toByteArray(Charsets.US_ASCII)))
    }

    /** Vypršel-li odpočet: náhradní číslo → SessionId(…, fallback = true) + Send ×3; jinak prázdný seznam. */
    fun onTime(nowMs: Long): List<Out> {
        if (nowMs < nextDeadline()) return emptyList()
        log("číslo relace do 10 s nepřišlo – náhradní")
        return fallback()
    }

    private fun fallback(): List<Out> {
        val r = try { random(48) } catch (e: Throwable) { return listOf(Out.Fail(RpCause.CTRL_LOST, "náhoda pro náhradní číslo relace")) }
        return haveSession(fallbackId(uptimeSeconds(), r), true)
    }

    private fun haveSession(id: String, fallback: Boolean): List<Out> {
        sessionId = id
        deadline = Long.MAX_VALUE
        return listOf<Out>(Out.SessionId(id, fallback)) + intro(padType).map { Out.Send(it.type, it.body.copyOf()) }
    }

    /** Kdy zavolat onTime (absolutní ms); Long.MAX_VALUE = odpočet neběží. */
    fun nextDeadline(): Long = if (!accepted || pinWaiting || sessionId != null) Long.MAX_VALUE else deadline

    companion object {
        const val SESSION_ID_MS = 10_000L

        /** Jen pro záznam: délka a druhy znaků těla 0x33 (bez obsahu – číslo relace do záznamu nepatří). */
        fun popisTela(b: ByteArray): String {
            val r = if (b.size > 1) b.copyOfRange(1, b.size) else ByteArray(0)
            var alnum = 0; var tisk = 0; var jine = 0
            for (x in r) { val c = x.toInt() and 0xFF
                when { c in 0x30..0x39 || c in 0x41..0x5a || c in 0x61..0x7a -> alnum++; c in 0x20..0x7e -> tisk++; else -> jine++ } }
            return "tělo ${b.size} B, za prvním bajtem písmen/číslic $alnum, jiných tisknutelných $tisk, netisknutelných $jine"
        }

        fun parseSessionId(body: ByteArray): String? {
            if (body.size < 2) return null
            val rest = body.copyOfRange(1, body.size)
            if (rest.size !in 24..78) return null
            if (!rest.all { val c = it.toInt().toChar(); c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' }) return null
            return String(rest, Charsets.US_ASCII)
        }

        /** Text náhradního čísla: uptime desítkově ‖ base64(random48) s „=“. */
        fun fallbackId(uptimeSeconds: Long, random48: ByteArray): String =
            uptimeSeconds.toString() + Base64.getEncoder().encodeToString(random48)

        /** Úvodní zprávy podle typu ovladače (díl 2 § 4.10, díl 7 § 7). */
        fun intro(padType: RpPadType): List<RpCtrlMsg> = if (padType == RpPadType.DUALSENSE) listOf(
            RpCtrlMsg(0x13, byteArrayOf(0, 0x40, 0)),
            RpCtrlMsg(0x11, RpBytes.unhex("a0ab51bdd17e0000ffffffffff000000")!!)) + INTRO else INTRO

        val INTRO: List<RpCtrlMsg> = listOf(
            RpCtrlMsg(RpCtrlType.MIC, byteArrayOf(0, 1, 1, 0x59)),
            RpCtrlMsg(RpCtrlType.MIC, byteArrayOf(0, 1, 1, 0x59)),
            RpCtrlMsg(RpCtrlType.DISPLAY_DEVICES, byteArrayOf(0, 0, 0, 0)),
        )
    }
}
