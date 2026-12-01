// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Výsledek měření linky (díl 6, § 8); FALLBACK = pevné hodnoty dílu 2. */
data class RpLinkResult(
    val mtuIn: Int, val mtuOut: Int, val rttUs: Long,
    val dontFragment: Boolean,
    val failure: RpProbeFail?,            // null = měření uspělo (nebo se nedělalo – FALLBACK)
) {
    val launchRttMs: Int get() = (rttUs / 1000).toInt()
    val bigLimit: Int get() = minOf(mtuIn, mtuOut) - 50
    /** Řádek do záznamu. */
    fun describe(measured: Boolean): String = when {
        !measured -> "MTU $mtuIn/$mtuOut, RTT ${rttUs} µs, ${if (dontFragment) "DF" else "bez DF"} (měření linky vypnuté, pevné hodnoty)"
        failure == null -> "MTU $mtuIn/$mtuOut, RTT ${rttUs} µs, DF (měření linky uspělo)"
        else -> "MTU $mtuIn/$mtuOut, RTT ${rttUs} µs, bez DF (měření linky selhalo: $failure, pevné hodnoty)"
    }
    companion object {
        val FALLBACK = RpLinkResult(1454, 1454, 1000, false, null)
        fun failed(f: RpProbeFail) = FALLBACK.copy(failure = f)
    }
}

enum class RpProbeFail { CONNECT, VERSION, BANG, ECHO_ACK, NO_PONG, MTU_OUT, FINAL_ACK, REMOTE_DISCONNECT, NETWORK, TIMEOUT, STOPPED }

/** Zprávy a pakety měření linky (díl 6, § 4–5). Čisté funkce. */
object RpProbeWire {
    const val PORT = 9297
    const val MTU_MIN = 576
    const val MTU_MAX = 1454
    const val RTT_PING = 548

    private fun w() = Proto.Writer()

    val PROTOCOL_REQUEST: ByteArray = w().varint(1, 31).message(31, w().varint(1, 9)).toBytes()
    val EMPTY_BIG: ByteArray = w().varint(1, 0).message(2, w().varint(1, 9).text(2, "").text(3, "").bytes(4, ByteArray(0))).toBytes()
    fun echo(on: Boolean): ByteArray = w().varint(1, 12).message(14, w().varint(1, 0).message(2, w().bool(1, on))).toBytes()
    fun mtuCommand(id: Int, mtuReq: Int): ByteArray =
        w().varint(1, 12).message(14, w().varint(1, 1).message(3, w().varint(1, id.toLong()).varint(2, mtuReq.toLong()))).toBytes()
    fun clientMtu(id: Int, mtuReq: Int, state: Boolean, mtuDown: Int): ByteArray =
        w().varint(1, 12).message(14, w().varint(1, 4).message(5, w().varint(1, id.toLong()).varint(2, mtuReq.toLong())
            .bool(3, state).varint(4, mtuDown.toLong()))).toBytes()

    /** Ping (§ 5.2); fill = výplň od posunu 26 opakovaně (přepis nuly). */
    fun ping(unit: Int, tag: Int, size: Int, fill: ByteArray = ByteArray(1)): ByteArray {
        val p = ByteArray(maxOf(size, 26))
        p[0] = 3
        RpBytes.put32(p, 5, ((unit.toLong() shl 21) or (0x7ffL shl 10)) and 0xFFFFFFFFL)
        p[9] = 0xff.toByte()
        RpBytes.put32(p, 22, tag.toLong() and 0xFFFFFFFFL)
        if (fill.any { it.toInt() != 0 }) for (i in 26 until p.size) p[i] = fill[(i - 26) % fill.size]
        return p
    }

    data class Av7(val video: Boolean, val frameIndex: Int, val unit: Int, val dataOffset: Int)

    /** Hlavička A/V verze 7 (§ 5.1); null = krátký / jiný typ. */
    fun parseAv7(pkt: ByteArray): Av7? {
        if (pkt.isEmpty()) return null
        val type = pkt[0].toInt() and 0x0f
        if (type != 2 && type != 3) return null
        val ext = pkt[0].toInt() and 0x10 != 0
        val off = (if (type == 2) 21 else 18) + (if (ext) 3 else 0)
        if (pkt.size < off) return null
        val w = RpBytes.u32(pkt, 5)
        return Av7(type == 2, RpBytes.u16(pkt, 3), ((w ushr 21) and 0x7ff).toInt(), off)
    }

    fun isPong(pkt: ByteArray, unit: Int, tag: Int): Boolean {
        val a = parseAv7(pkt) ?: return false
        if (a.video || a.frameIndex != 0 || a.unit != unit) return false
        if (pkt.size - a.dataOffset < 8) return false
        return RpBytes.u32(pkt, a.dataOffset + 4) == (tag.toLong() and 0xFFFFFFFFL)
    }

    fun isMtuReply(pkt: ByteArray, id: Int): Boolean {
        val a = parseAv7(pkt) ?: return false
        return a.video && a.frameIndex == (id and 0xFFFF)
    }

    sealed class In { object VersionAck : In(); object Bang : In(); class ClientMtu(val id: Int) : In(); object Disconnect : In(); object Other : In() }

    fun parse(msg: ByteArray): In {
        val f = Proto.fields(msg) ?: return In.Other
        val type = f.lastOrNull { it.number == 1 && it.wire == 0 }?.varint?.toInt() ?: 0
        fun has(n: Int) = f.any { it.number == n && it.wire == 2 }
        return when {
            type == 32 && has(32) -> In.VersionAck
            type == 1 && has(3) -> In.Bang
            type == 8 && has(10) -> In.Disconnect
            type == 12 && has(14) -> {
                val g = Proto.fields(f.last { it.number == 14 && it.wire == 2 }.bytes!!) ?: return In.Other
                val cmd = g.lastOrNull { it.number == 1 && it.wire == 0 }?.varint?.toInt() ?: 0
                val inner = g.lastOrNull { it.number == 5 && it.wire == 2 }?.bytes
                if (cmd == 4 && inner != null) {
                    val h = Proto.fields(inner) ?: return In.Other
                    In.ClientMtu((h.lastOrNull { it.number == 1 && it.wire == 0 }?.varint ?: -1).toInt())
                } else In.Other
            }
            else -> In.Other
        }
    }

    data class Search(val min: Int, val max: Int, val cur: Int) { val done get() = max - min <= 1 }

    fun step(s: Search, success: Boolean): Search {
        val mn = if (success) s.cur else s.min
        val mx = if (success) s.max else s.cur
        return Search(mn, mx, mn + (mx - mn) / 2)
    }

    fun mtuTimeoutMs(rttUs: Long): Long = (rttUs * 5 / 1000).coerceIn(5, 500)
}

sealed class ProbeOut {
    class Send(val pkt: ByteArray) : ProbeOut()
    class Log(val line: String) : ProbeOut()
    class Done(val result: RpLinkResult) : ProbeOut()
}

/**
 * Stavový automat měření linky bez soketu (díl 6, § 3–7). Čas v µs (monotónní). Takion bez MAC (díl 3, § 3–5).
 * Done vždy právě jednou, jako poslední výstup.
 */
class RpLinkProbe(private val localTag: Int, private val random32: () -> Int) {
    private enum class St { NEW, INIT, COOKIE, VERSION, BANG, ECHO_ON, RTT, ECHO_OFF, MTU_IN, MTU_OUT_WAIT, MTU_OUT, FINAL, DONE }

    private var st = St.NEW
    private var attempts = 0
    private var startUs = 0L
    private var deadline = Long.MAX_VALUE          // limit aktuálního kroku
    private var remoteTag = 0
    private var cookie = ByteArray(0)
    private var skippedInitAck = false
    private var tsn = localTag
    private var window: DataWindow? = null
    private val resend = ResendQueue()
    private var resendAtUs = Long.MAX_VALUE
    private var bangSeen = false
    private var waitAck = 0L                        // TSN, na jehož DATA_ACK se čeká
    // RTT
    private var pingNo = 0
    private var pingTag = 0
    private var pingUnit = 0
    private var pingSentUs = 0L
    private val rtts = ArrayList<Long>()
    private var rttUs = 0L
    private var tMs = 5L
    // MTU
    private var search = RpProbeWire.Search(RpProbeWire.MTU_MIN, RpProbeWire.MTU_MAX, RpProbeWire.MTU_MAX)
    private var tryNo = 0
    private var mtuId = 0
    private var mtuIn = 0
    private var mtuOut = 0

    private fun sendData(channel: Int, msg: ByteArray, nowUs: Long): ProbeOut.Send {
        val t = tsn; tsn++
        val p = TakionWire.data(remoteTag, t, channel, true, true, msg)
        resend.add(t, p, nowUs / 1000)
        return ProbeOut.Send(p)
    }

    private fun finish(out: MutableList<ProbeOut>, r: RpLinkResult, nowUs: Long, disconnect: Boolean) {
        if (st == St.DONE) return
        if (disconnect) out.add(ProbeOut.Send(TakionWire.data(remoteTag, tsn++, 1, true, true, TakionProto.disconnect())))
        st = St.DONE
        deadline = Long.MAX_VALUE; resendAtUs = Long.MAX_VALUE
        out.add(ProbeOut.Log(if (r.failure == null) "měření linky: MTU ${r.mtuIn}/${r.mtuOut}, RTT ${r.rttUs} µs, DF"
            else "měření linky: selhalo (${r.failure}), pevné hodnoty"))
        out.add(ProbeOut.Done(r))
    }

    private fun fail(out: MutableList<ProbeOut>, f: RpProbeFail, nowUs: Long, disconnect: Boolean = bangSeen) =
        finish(out, RpLinkResult.failed(f), nowUs, disconnect)

    fun start(nowUs: Long): List<ProbeOut> {
        if (st != St.NEW) return emptyList()
        st = St.INIT; attempts = 1; startUs = nowUs
        deadline = nowUs + 5_000_000
        return listOf(ProbeOut.Send(TakionWire.init(localTag)))
    }

    fun stop(nowUs: Long): List<ProbeOut> {
        val out = ArrayList<ProbeOut>()
        if (st != St.DONE) finish(out, RpLinkResult.failed(RpProbeFail.STOPPED), nowUs, false)
        return out
    }

    /** Chyba socketu (příjem/odeslání) – NETWORK, u navazování CONNECT. */
    fun onNetworkError(nowUs: Long): List<ProbeOut> {
        val out = ArrayList<ProbeOut>()
        if (st == St.DONE) return out
        if (st == St.INIT || st == St.COOKIE) fail(out, RpProbeFail.CONNECT, nowUs, false) else fail(out, RpProbeFail.NETWORK, nowUs)
        return out
    }

    fun onSendTooBig(nowUs: Long): List<ProbeOut> {
        val out = ArrayList<ProbeOut>()
        if (st == St.MTU_OUT) mtuOutResult(false, nowUs, out)
        return out
    }

    fun onDatagram(pkt: ByteArray, nowUs: Long): List<ProbeOut> {
        val out = ArrayList<ProbeOut>()
        if (pkt.isEmpty()) return out
        when (st) {
            St.NEW, St.DONE -> {}
            St.INIT -> when (val r = TakionWire.parseInitAck(pkt, localTag)) {
                is TakionWire.InitAckResult.Ok -> {
                    remoteTag = r.ack.tag; cookie = r.ack.cookie; st = St.COOKIE; attempts = 1
                    out.add(ProbeOut.Send(TakionWire.cookie(remoteTag, cookie)))
                }
                TakionWire.InitAckResult.Retry -> if (attempts >= 3) fail(out, RpProbeFail.CONNECT, nowUs, false)
                    else { attempts++; out.add(ProbeOut.Send(TakionWire.init(localTag))) }
                TakionWire.InitAckResult.Fail -> fail(out, RpProbeFail.CONNECT, nowUs, false)
            }
            St.COOKIE -> {
                if (!skippedInitAck && pkt.size > 13 && pkt[13].toInt() == TakionWire.CH_INIT_ACK) { skippedInitAck = true; return out }
                val c = TakionWire.parseControl(pkt, localTag)
                if (c != null && c.type == TakionWire.CH_COOKIE_ACK && c.flags == 0) {
                    window = DataWindow(remoteTag)
                    resendAtUs = nowUs + 100_000
                    st = St.VERSION
                    deadline = nowUs + 5_000_000
                    out.add(sendData(1, RpProbeWire.PROTOCOL_REQUEST, nowUs))
                } else if (attempts >= 3) fail(out, RpProbeFail.CONNECT, nowUs, false)
                else { attempts++; out.add(ProbeOut.Send(TakionWire.cookie(remoteTag, cookie))) }
            }
            else -> received(pkt, nowUs, out)
        }
        return out
    }

    private fun received(pkt: ByteArray, nowUs: Long, out: MutableList<ProbeOut>) {
        val type = pkt[0].toInt() and 0x0f
        if (type == 2 || type == 3) { av(pkt, nowUs, out); return }
        if (type != 0) return
        val c = TakionWire.parseControl(pkt, localTag) ?: return
        when (c.type) {
            TakionWire.CH_DATA_ACK -> {
                if (c.body.size != 12) return
                val t = RpBytes.u32(c.body, 0)
                resend.ack(t.toInt())
                if (t == waitAck) ackReceived(nowUs, out)
            }
            TakionWire.CH_DATA -> {
                if (c.body.size < 9) return
                val w = window ?: return
                if (!w.push(RpBytes.u32(c.body, 0).toInt(), c.body)) return
                val got = w.pullAll()
                if (got.isEmpty()) return
                val msgs = got.filter { (it.second[8].toInt() and 0xFF) == 0 }.map { it.second.copyOfRange(9, it.second.size) }
                out.add(ProbeOut.Send(TakionWire.dataAck(remoteTag, got.last().first)))
                for (m in msgs) { if (st == St.DONE) break; message(RpProbeWire.parse(m), nowUs, out) }
            }
        }
    }

    private fun message(m: RpProbeWire.In, nowUs: Long, out: MutableList<ProbeOut>) {
        when {
            m is RpProbeWire.In.Disconnect -> { out.add(ProbeOut.Log("měření linky: PS5 měření ukončila")); fail(out, RpProbeFail.REMOTE_DISCONNECT, nowUs) }   // O22
            st == St.VERSION && m === RpProbeWire.In.VersionAck -> {
                st = St.BANG; deadline = nowUs + 5_000_000
                out.add(sendData(1, RpProbeWire.EMPTY_BIG, nowUs))
            }
            st == St.BANG && m === RpProbeWire.In.Bang -> {
                bangSeen = true
                st = St.ECHO_ON; deadline = nowUs + 5_000_000
                val s = sendData(8, RpProbeWire.echo(true), nowUs); waitAck = RpBytes.u32(s.pkt, 17); out.add(s)
            }
            st == St.MTU_OUT_WAIT && m is RpProbeWire.In.ClientMtu && m.id == 1 -> {
                st = St.MTU_OUT
                search = RpProbeWire.Search(RpProbeWire.MTU_MIN, RpProbeWire.MTU_MAX, mtuIn)
                tryNo = 0
                mtuOutAttemptOrNext(nowUs, out)
            }
            else -> {}
        }
    }

    private fun ackReceived(nowUs: Long, out: MutableList<ProbeOut>) {
        when (st) {
            St.ECHO_ON -> { st = St.RTT; pingNo = 0; nextPing(nowUs, out) }
            St.ECHO_OFF -> {
                if (rtts.isEmpty()) { fail(out, RpProbeFail.NO_PONG, nowUs); return }
                rttUs = rtts.sum() / rtts.size
                tMs = RpProbeWire.mtuTimeoutMs(rttUs)
                out.add(ProbeOut.Log("měření linky: RTT $rttUs µs (${rtts.size} pongů), limit pokusu $tMs ms"))
                st = St.MTU_IN
                search = RpProbeWire.Search(RpProbeWire.MTU_MIN, RpProbeWire.MTU_MAX, RpProbeWire.MTU_MAX)
                tryNo = 0
                mtuInAttemptOrNext(nowUs, out)
            }
            St.FINAL -> finish(out, RpLinkResult(mtuIn, mtuOut, rttUs, true, null), nowUs, true)
            else -> {}
        }
    }

    private fun nextPing(nowUs: Long, out: MutableList<ProbeOut>) {
        if (pingNo >= 10) {
            st = St.ECHO_OFF; deadline = nowUs + 5_000_000
            val s = sendData(8, RpProbeWire.echo(false), nowUs); waitAck = RpBytes.u32(s.pkt, 17); out.add(s)
            return
        }
        pingTag = random32(); pingUnit = pingNo; pingSentUs = nowUs
        deadline = nowUs + 1_000_000
        out.add(ProbeOut.Send(RpProbeWire.ping(pingUnit, pingTag, RpProbeWire.RTT_PING)))
        pingNo++
    }

    private fun mtuInAttemptOrNext(nowUs: Long, out: MutableList<ProbeOut>) {
        if (search.done) {
            mtuIn = search.min
            out.add(ProbeOut.Log("měření linky: MTU dovnitř $mtuIn"))
            st = St.MTU_OUT_WAIT; deadline = nowUs + 5_000_000
            out.add(sendData(8, RpProbeWire.clientMtu(1, mtuIn, true, mtuIn), nowUs))
            return
        }
        mtuId++
        deadline = nowUs + tMs * 1000
        out.add(sendData(8, RpProbeWire.mtuCommand(mtuId, search.cur), nowUs))
    }

    private fun mtuInResult(ok: Boolean, nowUs: Long, out: MutableList<ProbeOut>) {
        if (ok || tryNo >= 2) { search = RpProbeWire.step(search, ok); tryNo = 0 } else tryNo++
        mtuInAttemptOrNext(nowUs, out)
    }

    private fun mtuOutAttemptOrNext(nowUs: Long, out: MutableList<ProbeOut>) {
        if (search.done) {
            mtuOut = search.min
            out.add(ProbeOut.Log("měření linky: MTU ven $mtuOut"))
            st = St.FINAL; deadline = nowUs + 5_000_000
            val s = sendData(8, RpProbeWire.clientMtu(2, search.max, false, mtuIn), nowUs); waitAck = RpBytes.u32(s.pkt, 17); out.add(s)
            return
        }
        pingTag = random32(); pingUnit = tryNo
        deadline = nowUs + tMs * 1000
        out.add(ProbeOut.Send(RpProbeWire.ping(pingUnit, pingTag, search.cur - 28)))
    }

    private fun mtuOutResult(ok: Boolean, nowUs: Long, out: MutableList<ProbeOut>) {
        if (ok || tryNo >= 2) { search = RpProbeWire.step(search, ok); tryNo = 0 } else tryNo++
        mtuOutAttemptOrNext(nowUs, out)
    }

    private fun av(pkt: ByteArray, nowUs: Long, out: MutableList<ProbeOut>) {
        when (st) {
            St.RTT -> if (RpProbeWire.isPong(pkt, pingUnit, pingTag)) { rtts.add(nowUs - pingSentUs); nextPing(nowUs, out) }
            St.MTU_IN -> if (RpProbeWire.isMtuReply(pkt, mtuId)) mtuInResult(true, nowUs, out)
            St.MTU_OUT -> if (RpProbeWire.isPong(pkt, pingUnit, pingTag)) mtuOutResult(true, nowUs, out)
            else -> {}
        }
    }

    fun onTime(nowUs: Long): List<ProbeOut> {
        val out = ArrayList<ProbeOut>()
        if (st == St.NEW || st == St.DONE) return out
        if (nowUs - startUs >= TOTAL_US) { fail(out, if (st == St.INIT || st == St.COOKIE) RpProbeFail.CONNECT else RpProbeFail.TIMEOUT, nowUs); return out }
        if (nowUs >= resendAtUs) {
            for (p in resend.due(nowUs / 1000)) out.add(ProbeOut.Send(p))
            while (resendAtUs <= nowUs) resendAtUs += 100_000
        }
        if (nowUs >= deadline) {
            when (st) {
                St.INIT, St.COOKIE -> fail(out, RpProbeFail.CONNECT, nowUs, false)
                St.VERSION -> fail(out, RpProbeFail.VERSION, nowUs, false)
                St.BANG -> fail(out, RpProbeFail.BANG, nowUs, false)
                St.ECHO_ON, St.ECHO_OFF -> fail(out, RpProbeFail.ECHO_ACK, nowUs)
                St.RTT -> nextPing(nowUs, out)
                St.MTU_IN -> mtuInResult(false, nowUs, out)
                St.MTU_OUT_WAIT -> fail(out, RpProbeFail.MTU_OUT, nowUs)
                St.MTU_OUT -> mtuOutResult(false, nowUs, out)
                St.FINAL -> fail(out, RpProbeFail.FINAL_ACK, nowUs)
                else -> {}
            }
        }
        return out
    }

    fun nextDeadlineUs(): Long = if (st == St.NEW || st == St.DONE) Long.MAX_VALUE else minOf(deadline, resendAtUs, startUs + TOTAL_US)

    companion object { const val TOTAL_US = 15_000_000L }
}
