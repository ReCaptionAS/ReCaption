// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

sealed class TkOut {
    /** Datagram k odeslání hned pod zámkem. failEnd ≠ null: selže-li odeslání, TakionLink zbytek dávky zahodí
     *  a vydá Closed(failEnd). */
    class Send(val pkt: ByteArray, val failEnd: TkEnd? = null) : TkOut()
    object Connected : TkOut()
    class StreamReady(val resolutions: List<TkMessage.Resolution>, val audioHeader: ByteArray = ByteArray(0)) : TkOut()
    /** Obrazový paket po kontrole MAC, tělo už dešifrované, v pořadí příchodu (jen do TakionLink → reorder). */
    class Video(val header: AvHeader, val body: ByteArray) : TkOut()
    /** Zvukový paket po kontrole MAC; body = dešifrované tělo se zvukem zapnutým (díl 8, § 3), jinak null. */
    class Audio(val header: AvHeader, val bodyLength: Int, val body: ByteArray? = null) : TkOut()
    class Message(val msg: TkMessage) : TkOut()
    /** Konec Takionu. Jádro při něm nic neposílá a soket nezavírá (DISCONNECT pošle úklid). */
    class Closed(val why: TkEnd, val remoteReason: String?) : TkOut() { override fun toString() = "Closed($why, $remoteReason)" }
    /** Řádek do záznamu (bez klíčů) – TakionLink ho jen zapíše. */
    class Log(val text: String) : TkOut()
    /** Data ovladače od konzole (typ dat 7 vibrace, 9 info ovladače, 11 efekty spouští) ve stavu BĚŽÍ (díl 7, § 6). */
    class PadData(val dataType: Int, val data: ByteArray) : TkOut()
    /** Haptika DualSense: zvukový paket s podtypem 2, dešifrované tělo (jen padType = DUALSENSE). */
    class Haptics(val header: AvHeader, val body: ByteArray) : TkOut()
}

enum class TkEnd { HANDSHAKE_FAILED, BIG_SEND_FAILED, BANG_TIMEOUT, BANG_VERSION, BANG_KEY, BANG_NO_KEY, ECDH_FAILED,
                   STREAMINFO_TIMEOUT, STREAMINFO_BAD, REMOTE_DISCONNECT, REMOTE_SHUTDOWN, NETWORK }

/** Čítače Takionu pro záznam (čte je TakionLink pod zámkem jádra). */
class TkStats {
    var initTries = 0; var cookieTries = 0
    var datagrams = 0L; var macFail = 0L; var badPacket = 0L
    var deferredAv = 0; var deferredDropped = 0
    var resent = 0L; var dataDup = 0L; var dataSent = 0L; var acksSent = 0L
    var video = 0L; var audio = 0L; var messages = 0L; var badMessages = 0L
    var heartbeats = 0L; var states = 0L; var congestions = 0L; var histories = 0L
    /** Data od konzole kromě protobufu: vibrace (7), info ovladače – LED (9), efekty spouští (11), jiné. */
    var rumble = 0L; var controllerInfo = 0L; var triggerEffects = 0L; var otherData = 0L

    fun copy(): TkStats = TkStats().also { c ->
        c.initTries = initTries; c.cookieTries = cookieTries; c.datagrams = datagrams; c.macFail = macFail; c.badPacket = badPacket
        c.deferredAv = deferredAv; c.deferredDropped = deferredDropped; c.resent = resent; c.dataDup = dataDup; c.dataSent = dataSent
        c.acksSent = acksSent; c.video = video; c.audio = audio; c.messages = messages; c.badMessages = badMessages
        c.heartbeats = heartbeats; c.states = states; c.congestions = congestions; c.histories = histories; c.rumble = rumble
        c.controllerInfo = controllerInfo; c.triggerEffects = triggerEffects; c.otherData = otherData
    }
}

/**
 * Stavový automat Takionu a proudového spojení bez soketu (díl 3, § 4–12): vstup datagram/čas/příkaz → výstupy.
 * Není vláknově bezpečný – volá se jen pod zámkem TakionLink. Čas: monotónní ms.
 */
class TakionCore(
    private val localTag: Int,
    /** Hotová zpráva BIG (TakionProto.big); jádro ji pošle samo hned po COOKIE_ACK. */
    private val big: ByteArray,
    /** Mez M pro dělení BIG (§ 5.2). */
    private val bigLimit: Int = 1404,
    /** O18: na duplikát DATA znovu poslat DATA_ACK (výchozí vypnuto, jako knihovna). */
    private val ackDuplicates: Boolean = false,
    /** Typ ovladače (díl 7, § 7): CONTROLLERCONNECTION a dešifrování haptiky. */
    private val padType: RpPadType = RpPadType.DUALSHOCK4,
    /** Zvuk (díl 8): dešifrovat tělo zvukových paketů. */
    private val audio: Boolean = false,
    private val ecdh: (pub: ByteArray, sig: ByteArray) -> Pair<RpStreamKey, RpStreamKey>?,
) {
    enum class St { NEW, INIT, COOKIE, WAIT_BANG, WAIT_STREAMINFO, RUNNING, CLOSED, STOPPED }

    var state = St.NEW; private set
    /** Čítače pro záznam. */
    val stats = TkStats()
    /** Poslední přijatá pozice klíče (pro záznam). */
    val remoteKeyPos: Long get() = remotePos.prev
    private var attempts = 0
    private var handshakeDeadline = Long.MAX_VALUE
    private var stepDeadline = Long.MAX_VALUE       // BANG / STREAMINFO
    private var resendDeadline = Long.MAX_VALUE
    private var heartbeatDeadline = Long.MAX_VALUE
    private var remoteTag = 0
    private var cookie = ByteArray(0)
    private var skippedInitAck = false
    private var tsn = localTag
    private var window: DataWindow? = null
    private val resend = ResendQueue()
    private var localKey: RpStreamKey? = null
    private var remoteKey: RpStreamKey? = null
    private var localPos = 0L
    private val remotePos = KeyPosTracker()
    private val deferredAv = ArrayList<ByteArray>()
    private var stashedStreamInfo: TkMessage.StreamInfo? = null
    private var bigSent = false

    private val alive get() = state != St.CLOSED && state != St.STOPPED && state != St.NEW
    private val connected get() = state == St.WAIT_BANG || state == St.WAIT_STREAMINFO || state == St.RUNNING

    fun start(nowMs: Long): List<TkOut> {
        if (state != St.NEW) return emptyList()
        state = St.INIT
        attempts = 1
        stats.initTries = 1
        handshakeDeadline = nowMs + LIMIT_MS
        return listOf(TkOut.Send(TakionWire.init(localTag)))
    }

    private fun close(out: MutableList<TkOut>, why: TkEnd, text: String? = null) {
        state = St.CLOSED
        out.add(TkOut.Closed(why, text))
    }

    private fun reserve(n: Int): Long { val p = localPos; localPos += TakionWire.keyAdvance(n); return p }

    /** Jeden DATA kus: TSN, podpis (je-li klíč), fronta opakování. */
    private fun dataPacket(channel: Int, data: ByteArray, first: Boolean, last: Boolean, nowMs: Long, queue: Boolean = true): ByteArray {
        val t = tsn; tsn++
        stats.dataSent++
        val p = TakionWire.data(remoteTag, t, channel, last, first, data)
        val key = localKey
        if (key != null) TakionWire.sign(p, key, reserve(data.size))
        if (queue) resend.add(t, p, nowMs)
        return p
    }

    /** BIG po kusech s mezí M (§ 5.2), nepodepsaný; O17: vyjde-li zbytek přesně 0, poslední kus nese příznak 1. */
    private fun sendBig(out: MutableList<TkOut>, nowMs: Long) {
        val m = bigLimit
        var off = 0
        var first = true
        while (big.size - off > m - 26) {
            val n = if (first) m - 26 else m - 25
            val last = off + n == big.size
            out.add(TkOut.Send(dataPacket(1, big.copyOfRange(off, off + n), first, last, nowMs), TkEnd.BIG_SEND_FAILED))
            off += n; first = false
        }
        if (off < big.size || first)
            out.add(TkOut.Send(dataPacket(1, big.copyOfRange(off, big.size), first, true, nowMs), TkEnd.BIG_SEND_FAILED))
        bigSent = true
    }

    fun onDatagram(pkt: ByteArray, nowMs: Long): List<TkOut> {
        val out = ArrayList<TkOut>()
        when (state) {
            St.INIT -> when (val r = TakionWire.parseInitAck(pkt, localTag)) {
                is TakionWire.InitAckResult.Ok -> {
                    remoteTag = r.ack.tag; cookie = r.ack.cookie
                    state = St.COOKIE; attempts = 1; stats.cookieTries = 1
                    handshakeDeadline = nowMs + LIMIT_MS   // místní spec díl 3 § 3.1: 5 s na každý pokus
                    out.add(TkOut.Log("INIT_ACK přijat (pokus ${stats.initTries}), posílám COOKIE"))
                    out.add(TkOut.Send(TakionWire.cookie(remoteTag, cookie)))
                }
                TakionWire.InitAckResult.Retry -> {
                    if (attempts >= 3) close(out, TkEnd.HANDSHAKE_FAILED)
                    else { attempts++; stats.initTries = attempts; handshakeDeadline = nowMs + LIMIT_MS; out.add(TkOut.Log("INIT znovu ($attempts), nevyhovující odpověď")); out.add(TkOut.Send(TakionWire.init(localTag))) }
                }
                TakionWire.InitAckResult.Fail -> { out.add(TkOut.Log("INIT_ACK s neplatnými hodnotami")); close(out, TkEnd.HANDSHAKE_FAILED) }
            }
            St.COOKIE -> {
                // další INIT_ACK (konzole opakuje) se přeskočí vždy – místní spec díl 3 § 3.1 bod 5
                if (pkt.size > 13 && pkt[13].toInt() == TakionWire.CH_INIT_ACK) { skippedInitAck = true; return out }
                val c = TakionWire.parseControl(pkt, localTag)
                if (c != null && c.type == TakionWire.CH_COOKIE_ACK && c.flags == 0) {
                    state = St.WAIT_BANG
                    handshakeDeadline = Long.MAX_VALUE
                    window = DataWindow(remoteTag)
                    resendDeadline = nowMs + RESEND_CHECK_MS
                    sendBig(out, nowMs)
                    stepDeadline = nowMs + LIMIT_MS
                    out.add(TkOut.Log("COOKIE_ACK přijat (pokus ${stats.cookieTries}), BIG ${big.size} B odeslán, mez kusu $bigLimit"))
                    out.add(TkOut.Connected)
                } else if (attempts >= 3) close(out, TkEnd.HANDSHAKE_FAILED)
                else { attempts++; stats.cookieTries = attempts; handshakeDeadline = nowMs + LIMIT_MS; out.add(TkOut.Log("COOKIE znovu ($attempts)")); out.add(TkOut.Send(TakionWire.cookie(remoteTag, cookie))) }
            }
            St.WAIT_BANG, St.WAIT_STREAMINFO, St.RUNNING -> received(pkt, nowMs, out)
            else -> {}
        }
        return out
    }

    private fun received(pkt: ByteArray, nowMs: Long, out: MutableList<TkOut>) {
        if (pkt.isEmpty()) return
        stats.datagrams++
        val type = pkt[0].toInt() and 0x0f
        val key = remoteKey
        if (key != null) {
            val low = TakionWire.keyPosLow(pkt) ?: run { stats.badPacket++; return }
            val pos = remotePos.expand(low)
            if (type != 0 && type != 2 && type != 3) { stats.badPacket++; return }
            if (!TakionWire.macOk(pkt, key, pos)) {
                // jen prvních pár do záznamu, dál čítač (souhrn píše relace)
                if (stats.macFail++ < 5) out.add(TkOut.Log("špatný MAC, typ $type, pozice 0x%x".format(pos)))
                return
            }
            remotePos.commit(pos)
            if (type == 0) control(pkt, nowMs, out) else av(pkt, pos, out)
        } else {
            when (type) {
                0 -> { TakionWire.keyPosLow(pkt)?.let { remotePos.commit(remotePos.expand(it)) }; control(pkt, nowMs, out) }
                2, 3 -> if (deferredAv.size < MAX_DEFERRED) { deferredAv.add(pkt); stats.deferredAv++ } else stats.deferredDropped++
                else -> { stats.badPacket++; out.add(TkOut.Log("paket typu $type zahozen")) }
            }
        }
    }

    private fun av(pkt: ByteArray, pos: Long, out: MutableList<TkOut>) {
        val h = TakionAv.parse(pkt) ?: return
        val len = pkt.size - h.bodyOffset
        if (len < 0) return
        if (!h.video) {
            if (h.haptics && padType == RpPadType.DUALSENSE) {
                val body = pkt.copyOfRange(h.bodyOffset, pkt.size)
                remoteKey!!.xor(pos + 16, body, 0, body.size)
                out.add(TkOut.Haptics(h, body)); return
            }
            stats.audio++
            if (audio && !h.haptics) {
                val body = pkt.copyOfRange(h.bodyOffset, pkt.size)
                remoteKey!!.xor(pos + 16, body, 0, body.size)
                out.add(TkOut.Audio(h, len, body))
            } else out.add(TkOut.Audio(h, len))
            return
        }
        stats.video++
        val body = pkt.copyOfRange(h.bodyOffset, pkt.size)
        remoteKey!!.xor(pos + 16, body, 0, body.size)
        out.add(TkOut.Video(h, body))
    }

    private fun control(pkt: ByteArray, nowMs: Long, out: MutableList<TkOut>) {
        val c = TakionWire.parseControl(pkt, localTag) ?: return
        when (c.type) {
            TakionWire.CH_DATA -> data(c, pkt, nowMs, out)
            TakionWire.CH_DATA_ACK -> {
                if (c.body.size != 12) return
                val dups = RpBytes.u16(c.body, 10)
                if (dups != 0) out.add(TkOut.Log("DATA_ACK: duplikáty $dups"))
                resend.ack(RpBytes.u32(c.body, 0).toInt())
            }
            else -> {}
        }
    }

    private fun data(c: TakionWire.Chunk, pkt: ByteArray, nowMs: Long, out: MutableList<TkOut>) {
        if (c.body.size < 9) return
        val t = RpBytes.u32(c.body, 0).toInt()
        val w = window ?: return
        if (!w.push(t, pkt)) {
            stats.dataDup++
            if (ackDuplicates && w.base != (t.toLong() and 0xFFFFFFFFL)) out.add(TkOut.Send(ack((w.base - 1).toInt())))
            return
        }
        val delivered = w.pullAll()
        if (delivered.isEmpty()) return
        val closedOut = ArrayList<TkOut>()
        for ((_, p) in delivered) {
            if (state == St.CLOSED) break
            val ch = TakionWire.parseControl(p, localTag) ?: continue
            if (ch.flags != 1) out.add(TkOut.Log("DATA s příznakem ${ch.flags}"))
            val dataType = ch.body[8].toInt() and 0xFF
            if (dataType != 0) {
                when (dataType) { 7 -> stats.rumble++; 9 -> stats.controllerInfo++; 11 -> stats.triggerEffects++; else -> stats.otherData++ }
                if (dataType == 7 || dataType == 9 || dataType == 11) {
                    if (state == St.RUNNING) out.add(TkOut.PadData(dataType, ch.body.copyOfRange(9, ch.body.size)))
                    else out.add(TkOut.Log("data ovladače typu $dataType před STREAMINFO – jen záznam"))
                } else out.add(TkOut.Log("neznámý typ dat $dataType zahozen"))
                continue
            }
            message(ch.body.copyOfRange(9, ch.body.size), nowMs, out, closedOut)
        }
        out.add(TkOut.Send(ack(delivered.last().first)))
        out.addAll(closedOut)
    }

    private fun ack(t: Int): ByteArray {
        stats.acksSent++
        val p = TakionWire.dataAck(remoteTag, t)
        localKey?.let { TakionWire.sign(p, it, reserve(29)) }
        return p
    }

    private fun message(b: ByteArray, nowMs: Long, out: MutableList<TkOut>, closedOut: MutableList<TkOut>) {
        val m = TakionProto.parse(b)
        if (m == null) { stats.badMessages++; out.add(TkOut.Log("zpráva nejde rozebrat (${b.size} B)")); return }
        stats.messages++
        out.add(TkOut.Message(m))
        if (m is TkMessage.Disconnect) {
            state = St.CLOSED
            closedOut.add(TkOut.Closed(if (m.reason == RpEnds.SERVER_SHUTDOWN) TkEnd.REMOTE_SHUTDOWN else TkEnd.REMOTE_DISCONNECT, m.reason))
            return
        }
        when (state) {
            St.WAIT_BANG -> when (m) {
                is TkMessage.StreamInfo -> if (stashedStreamInfo == null) stashedStreamInfo = m
                is TkMessage.Bang -> bang(m, nowMs, out, closedOut)
                else -> {}
            }
            St.WAIT_STREAMINFO -> if (m is TkMessage.StreamInfo) streamInfo(m, nowMs, out, closedOut)
            else -> {}
        }
    }

    private fun fail(closedOut: MutableList<TkOut>, why: TkEnd) { state = St.CLOSED; closedOut.add(TkOut.Closed(why, null)) }

    private fun bang(m: TkMessage.Bang, nowMs: Long, out: MutableList<TkOut>, closedOut: MutableList<TkOut>) {
        if (!m.versionOk) return fail(closedOut, TkEnd.BANG_VERSION)
        if (!m.keyOk) return fail(closedOut, TkEnd.BANG_KEY)
        if (m.pubKey.isEmpty() || m.sig.isEmpty()) return fail(closedOut, TkEnd.BANG_NO_KEY)
        val keys = ecdh(m.pubKey, m.sig) ?: run { out.add(TkOut.Log("BANG: klíč konzole neplatný, ECDH selhalo")); return fail(closedOut, TkEnd.ECDH_FAILED) }
        out.add(TkOut.Log("BANG: klíče proudu odvozeny (ECDH ok, klíč konzole ${m.pubKey.size} B), odloženo A/V ${deferredAv.size}"))
        localKey = keys.first; remoteKey = keys.second
        state = St.WAIT_STREAMINFO
        stepDeadline = nowMs + LIMIT_MS
        // nedoručené kusy v okně: kontrola MAC, se špatným ven
        window?.let { w ->
            for ((t, p) in w.pending()) {
                val low = TakionWire.keyPosLow(p) ?: continue
                val pos = remotePos.expand(low)
                if (TakionWire.macOk(p, keys.second, pos)) remotePos.commit(pos) else w.remove(t)
            }
        }
        // odložené A/V pakety hned (O19), znovu s kontrolou MAC
        // STREAMINFO (přišlo-li před BANG) napřed, ať přijímač obrazu zná profily dřív, než dostane odložený obraz
        // (jinak by se první klíčový snímek tiše zahodil)
        stashedStreamInfo?.let { stashedStreamInfo = null; streamInfo(it, nowMs, out, closedOut) }
        val av = ArrayList(deferredAv); deferredAv.clear()
        for (p in av) received(p, nowMs, out)
    }

    private fun streamInfo(m: TkMessage.StreamInfo, nowMs: Long, out: MutableList<TkOut>, closedOut: MutableList<TkOut>) {
        if (m.audioHeader.size != 14) out.add(TkOut.Log("STREAMINFO: hlavička zvuku ${m.audioHeader.size} B místo 14 – zvuk se nepoužije, obraz jede dál"))
        out.add(TkOut.Send(dataPacket(9, TakionProto.STREAMINFO_ACK, true, true, nowMs), TkEnd.STREAMINFO_BAD))
        out.add(TkOut.Send(dataPacket(1, TakionProto.controllerConnection(padType), true, true, nowMs), TkEnd.STREAMINFO_BAD))
        out.add(TkOut.Send(dataPacket(1, TakionProto.MIC_STREAMINFO, true, true, nowMs), TkEnd.STREAMINFO_BAD))
        out.add(TkOut.StreamReady(m.resolutions, m.audioHeader))
        state = St.RUNNING
        stepDeadline = Long.MAX_VALUE
        heartbeatDeadline = nowMs + HEARTBEAT_MS
    }

    fun onTime(nowMs: Long): List<TkOut> {
        val out = ArrayList<TkOut>()
        if (!alive) return out
        if (nowMs >= handshakeDeadline && (state == St.INIT || state == St.COOKIE)) {
            // vypršení pokusu: INIT / COOKIE znovu, celkem nejvýš 3 pokusy (místní spec díl 3 § 3.1) – jeden ztracený
            // datagram po Wi-Fi tak neukončí spojení
            if (attempts >= 3) { close(out, TkEnd.HANDSHAKE_FAILED); return out }
            attempts++
            handshakeDeadline = nowMs + LIMIT_MS
            if (state == St.INIT) { stats.initTries = attempts; out.add(TkOut.Log("INIT znovu ($attempts), odpověď nepřišla")); out.add(TkOut.Send(TakionWire.init(localTag))) }
            else { stats.cookieTries = attempts; out.add(TkOut.Log("COOKIE znovu ($attempts), odpověď nepřišla")); out.add(TkOut.Send(TakionWire.cookie(remoteTag, cookie))) }
            return out
        }
        if (nowMs >= stepDeadline) {
            if (state == St.WAIT_BANG) { close(out, TkEnd.BANG_TIMEOUT); return out }
            if (state == St.WAIT_STREAMINFO) { close(out, TkEnd.STREAMINFO_TIMEOUT); return out }
        }
        if (connected && nowMs >= resendDeadline) {
            for (p in resend.due(nowMs)) { stats.resent++; out.add(TkOut.Send(p)) }
            while (resendDeadline <= nowMs) resendDeadline += RESEND_CHECK_MS
        }
        if (state == St.RUNNING && nowMs >= heartbeatDeadline) {
            stats.heartbeats++
            out.add(TkOut.Send(dataPacket(1, TakionProto.HEARTBEAT, true, true, nowMs)))
            heartbeatDeadline += HEARTBEAT_MS
            if (heartbeatDeadline <= nowMs) heartbeatDeadline = nowMs + HEARTBEAT_MS
        }
        return out
    }

    fun nextDeadline(): Long {
        if (!alive) return Long.MAX_VALUE
        var d = Long.MAX_VALUE
        if (state == St.INIT || state == St.COOKIE) d = minOf(d, handshakeDeadline)
        if (state == St.WAIT_BANG || state == St.WAIT_STREAMINFO) d = minOf(d, stepDeadline)
        if (connected) d = minOf(d, resendDeadline)
        if (state == St.RUNNING) d = minOf(d, heartbeatDeadline)
        return d
    }

    /** Datová zpráva jedním kusem, příznak 1; prázdný seznam = jádro není ve stavu BĚŽÍ. */
    fun send(channel: Int, msg: ByteArray, nowMs: Long): List<TkOut> {
        if (state != St.RUNNING) return emptyList()
        return listOf(TkOut.Send(dataPacket(channel, msg, true, true, nowMs)))
    }

    /** Jen pro úklid relace: vydalo-li jádro BIG, vrátí jednou DISCONNECT; pak je jádro zastavené. */
    fun stop(nowMs: Long): List<TkOut> {
        if (state == St.STOPPED) return emptyList()
        val out = ArrayList<TkOut>()
        if (bigSent) out.add(TkOut.Send(dataPacket(1, TakionProto.disconnect(), true, true, nowMs, queue = false)))
        state = St.STOPPED
        return out
    }

    fun stateDatagram(seq: Int, state: ByteArray): ByteArray? {
        val key = localKey ?: return null
        if (!alive) return null
        stats.states++
        return RpKeepAlive.statePacket(seq, reserve(RpKeepAlive.STATE_RAW_LEN), state, key)
    }

    /** Celý datagram historie tlačítek (díl 5, § 3): vyhradí pozici pro surovou délku events + 16, zašifruje, podepíše.
     *  null = šifra proudu ještě není, nebo po Closed / stop. */
    fun historyDatagram(seq: Int, count: Int, events: ByteArray): ByteArray? {
        val newest = seq
        val key = localKey ?: return null
        if (!alive || events.isEmpty()) return null
        stats.histories++
        return RpKeepAlive.historyPacket(newest, count, events, reserve(events.size + 16), key)
    }

    fun congestionDatagram(received: Int, lost: Int): ByteArray? {
        // až po navázání Takionu (místní spec díl 5) – během INIT/COOKIE konzole hlášení ztrát nečeká
        if (state == St.STOPPED || state == St.CLOSED || !connected) return null
        stats.congestions++
        val key = localKey
        return if (key == null) RpKeepAlive.congestionPacket(received, lost, 0, null)
        else RpKeepAlive.congestionPacket(received, lost, reserve(RpKeepAlive.CONGESTION_RAW_LEN), key)
    }

    /** Pozice odchozího čítače – pro testy a záznam. */
    val localKeyPos: Long get() = localPos

    companion object {
        const val LIMIT_MS = 5000L
        const val RESEND_CHECK_MS = 100L
        const val HEARTBEAT_MS = 1000L
        const val MAX_DEFERRED = 32
    }
}
