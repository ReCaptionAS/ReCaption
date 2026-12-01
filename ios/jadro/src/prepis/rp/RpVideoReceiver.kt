// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Co přijímač potřebuje od okolí – volá se ve vlákně příjmu (díl 4, § 9). */
interface RpVideoSink {
    fun corruptFrame(start: Int, end: Int)
    fun requestIdr(): Boolean
    /** Hlavička videa nebo snímek pro dekodér; false = dekodér snímek nepřijal. */
    fun video(data: ByteArray, framesLost: Int, recovered: Boolean): Boolean
    fun unitStats(received: Int, lost: Int)
}

/** Čítače přijímače obrazu pro záznam (souhrn za 30 s počítá relace rozdílem). */
data class RpVideoStats(
    val frames: Long = 0, val repaired: Long = 0, val lostEvents: Long = 0, val lostFrames: Long = 0,
    val refMissing: Long = 0, val decoderRejected: Long = 0, val idrSkipped: Long = 0, val corruptSent: Long = 0,
    val idrAuto: Long = 0, val headers: Long = 0, val invalidFrames: Long = 0, val oldPackets: Long = 0,
    val unitsReceived: Long = 0, val unitsLost: Long = 0, val bytes: Long = 0,
) {
    operator fun minus(o: RpVideoStats) = RpVideoStats(frames - o.frames, repaired - o.repaired, lostEvents - o.lostEvents,
        lostFrames - o.lostFrames, refMissing - o.refMissing, decoderRejected - o.decoderRejected, idrSkipped - o.idrSkipped,
        corruptSent - o.corruptSent, idrAuto - o.idrAuto, headers - o.headers, invalidFrames - o.invalidFrames,
        oldPackets - o.oldPackets, unitsReceived - o.unitsReceived, unitsLost - o.unitsLost, bytes - o.bytes)
}

/** Přijímač obrazu (díl 4, § 5, § 6). Jedno vlákno, bez zámku. */
class RpVideoReceiver(private val sink: RpVideoSink, h265: Boolean = false,
                      private val idrOnFecFailure: Boolean = false, private val clockMs: () -> Long,
                      private val log: (String) -> Unit = {}) {
    class Profile(val width: Int, val height: Int, val header: ByteArray)

    private var profiles: List<Profile>? = null
    private var profile = -1
    private val reader = RpSliceReader(h265)
    private var cur = -1
    private var closed = -1
    private var lastGood = 0
    private val refs = ArrayDeque<Int>()
    private var framesLost = 0
    var framesLostTotal = 0; private set
    private var waitingForIdr = false
    private var idrAt = 0L
    private var frame = RpFrameAssembler()
    private var frameValid = false
    /** Čítače (zapisuje vlákno příjmu, čte plánovač – jen pro záznam). */
    @Volatile var stats = RpVideoStats(); private set
    private inline fun st(f: RpVideoStats.() -> RpVideoStats) { stats = stats.f() }

    fun streamInfo(profiles: List<Profile>) { if (this.profiles == null) this.profiles = profiles }

    fun unit(u: RpVideoUnit) {
        val f = u.frameIndex and 0xFFFF
        if (cur >= 0 && Serial.lt16(f, cur)) { st { copy(oldPackets = oldPackets + 1) }; return }
        if (profile != u.streamIndex) {
            val list = profiles ?: return
            if (u.streamIndex >= list.size) return
            profile = u.streamIndex
            val h = list[profile].header
            try { sink.video(h, 0, false) } catch (_: Throwable) {}
            st { copy(headers = headers + 1) }
            if (!reader.header(h)) log("obraz: SPS nejde přečíst")
        }
        if (cur < 0 || Serial.gt16(f, cur)) {
            sink.unitStats(frame.received, frame.expected - frame.received)
            st { copy(unitsReceived = unitsReceived + frame.received, unitsLost = unitsLost + frame.expected - frame.received) }
            if (cur >= 0 && cur != closed) close()
            val expected = (lastGood + 1) and 0xFFFF
            if (Serial.gt16(f, expected) && !(cur < 0 && f == 1)) { sink.corruptFrame(expected, (f - 1) and 0xFFFF); st { copy(corruptSent = corruptSent + 1) } }
            cur = f
            frame = RpFrameAssembler()
            frameValid = frame.begin(u)
            if (!frameValid) st { copy(invalidFrames = invalidFrames + 1) }
        }
        if (!frameValid) return
        frame.put(u)
        if (cur != closed && (frame.enoughUnits || u.unitIndex == u.unitsTotal - 1)) close()
    }

    private fun askIdr(force: Boolean) {
        val now = clockMs()
        if (!waitingForIdr || force) {
            if (sink.requestIdr()) { waitingForIdr = true; idrAt = now; st { copy(idrAuto = idrAuto + 1) } }
        } else if (now - idrAt >= 1000) {
            sink.requestIdr(); idrAt = now
        }
    }

    private fun close() {
        if (!frameValid) return
        when (val r = frame.assemble()) {
            RpFrameAssembler.Result.Invalid -> return
            RpFrameAssembler.Result.Lost -> {
                sink.corruptFrame((lastGood + 1) and 0xFFFF, cur)
                if (idrOnFecFailure) askIdr(false)
                val lost = ((cur - (lastGood + 1)) and 0xFFFF) + 1
                st { copy(corruptSent = corruptSent + 1, lostEvents = lostEvents + 1, lostFrames = lostFrames + lost) }
                framesLost += lost; framesLostTotal += lost
                closed = cur
            }
            is RpFrameAssembler.Result.Complete -> {
                val s = reader.slice(r.frame)
                if (waitingForIdr) {
                    if (s?.type != RpSliceReader.Type.I) { closed = cur; st { copy(idrSkipped = idrSkipped + 1) }; askIdr(false); return }
                    waitingForIdr = false
                }
                if (s != null && s.type == RpSliceReader.Type.P && s.refBack != null) {
                    val refFrame = (cur - s.refBack - 1) and 0xFFFF
                    if (refFrame !in refs) { framesLost++; framesLostTotal++; closed = cur; st { copy(refMissing = refMissing + 1) }; return }
                }
                val ok = try { sink.video(r.frame, framesLost, false) } catch (_: Throwable) { false }
                framesLost = 0
                if (ok) { refs.addLast(cur); while (refs.size > 16) refs.removeFirst(); lastGood = cur }
                st { copy(frames = frames + (if (ok) 1 else 0), decoderRejected = decoderRejected + (if (ok) 0 else 1),
                    repaired = repaired + (if (r.repaired) 1 else 0), bytes = bytes + r.frame.size) }
                closed = cur
            }
        }
    }
}
