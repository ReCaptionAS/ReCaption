// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Hlavička zvuku ze STREAMINFO (díl 8, § 1): bajt 0 kanály, 1 bity, 2..5 frekvence, 6..9 rámec, 10..13 neznámé (BE). */
data class RpAudioHeader(val channels: Int, val bits: Int, val rate: Int, val frameSize: Int, val unknown: Long) {
    /** Kanály 1–2, frekvence Opusu, délka rámce 2,5–60 ms (díl 8, § 1). */
    val usable: Boolean get() {
        if (channels !in 1..2) return false
        if (rate !in setOf(8000, 12000, 16000, 24000, 48000)) return false
        // rámec = frekvence × {2,5; 5; 10; 20; 40; 60} ms
        return listOf(25, 50, 100, 200, 400, 600).any { it.toLong() * rate == frameSize.toLong() * 10000 }
    }
    val pcmBytes: Int get() = frameSize * channels * 2

    companion object {
        fun parse(b: ByteArray): RpAudioHeader? {
            if (b.size != 14) return null
            return RpAudioHeader(RpBytes.u8(b, 0), RpBytes.u8(b, 1), RpBytes.u32(b, 2).toInt(), RpBytes.u32(b, 6).toInt(), RpBytes.u32(b, 10))
        }
        fun encode(h: RpAudioHeader): ByteArray {
            val b = ByteArray(14)
            b[0] = h.channels.toByte(); b[1] = h.bits.toByte()
            RpBytes.put32(b, 2, h.rate.toLong()); RpBytes.put32(b, 6, h.frameSize.toLong()); RpBytes.put32(b, 10, h.unknown)
            return b
        }
    }
}

/** Kontroly a rozdělení jednotek zvukového paketu (díl 8, § 4.1–4.4). */
object RpAudioUnits {
    fun check(h: AvHeader, bodyLength: Int): Boolean {
        if (h.video || h.haptics || h.codec != 5 || bodyLength <= 0) return false
        val fec = h.fecWord
        val s = fec and 0xf; val r = (fec shr 4) and 0xf; val u = (fec shr 8) and 0xff
        return s + r == h.unitsTotal && bodyLength == u * h.unitsTotal
    }

    class Unit(val frameIndex: Int, val data: ByteArray, val copy: Boolean)

    /** Jednotky v pořadí předání: copiesFirst = přepis (OZ1, nejstarší kopie první), jinak pořadí knihovny. */
    fun split(h: AvHeader, body: ByteArray, startup: Boolean, copiesFirst: Boolean): List<Unit> {
        val fec = h.fecWord
        val s = fec and 0xf; val r = (fec shr 4) and 0xf; val u = (fec shr 8) and 0xff
        val f = h.frameIndex
        val src = (0 until s).map { k -> Unit((f + k) and 0xFFFF, body.copyOfRange(k * u, (k + 1) * u), false) }
        val cop = (0 until r).mapNotNull { j ->
            if (startup && f + j < r + 1) null
            else Unit((f - r + j) and 0xFFFF, body.copyOfRange((s + j) * u, (s + j + 1) * u), true)
        }
        return if (copiesFirst) cop + src else src + cop
    }
}

/** Přijímač zvuku (díl 8, § 4–5): rámce Opus v pořadí přehrávání, null = ztráta. Jedno vlákno, bez zámku. */
class RpAudioReceiver(
    private val useCopies: Boolean = true,
    private val maxConceal: Int = 5,
    private val staleReset: Int = 50,
    private val log: (String) -> Unit = {},
) {
    private var header: RpAudioHeader? = null
    private var started = false
    private var next = 0
    private val pending = LinkedHashMap<Int, ByteArray>()
    private var startup = true
    private var staleRun = 0
    private var lastBadLogMs = 0L
    /** Čítače pro záznam. */
    var frames = 0L; private set
    var concealed = 0L; private set
    var late = 0L; private set
    var gapsSkipped = 0L; private set

    fun header(h: RpAudioHeader) {
        header = h; started = false; next = 0; pending.clear(); startup = true; staleRun = 0
    }

    private fun restart() { started = false; next = 0; pending.clear(); staleRun = 0 }

    fun packet(h: AvHeader, body: ByteArray): List<ByteArray?> {
        if (header == null) return emptyList()
        if (!RpAudioUnits.check(h, body.size)) {
            val now = System.nanoTime() / 1_000_000
            if (now - lastBadLogMs >= 10_000) { lastBadLogMs = now; log("zvuk: paket nevyhovuje (slovo FEC 0x%04x, tělo %d B)".format(h.fecWord, body.size)) }
            return emptyList()
        }
        if (h.frameIndex > 0x8000) startup = false
        val units = RpAudioUnits.split(h, body, startup, useCopies)
        val out = ArrayList<ByteArray?>()
        var allLate = units.isNotEmpty()
        val wasStarted = started
        for (u in units) if (!frame(u.frameIndex, u.data, out)) {} else allLate = false
        if (wasStarted) {
            if (out.isNotEmpty()) staleRun = 0
            else if (allLate) {
                staleRun++
                if (staleReset > 0 && staleRun >= staleReset) { log("zvuk: $staleRun paketů jen opožděných – nové předplnění"); restart() }
            }
        }
        return out
    }

    /** true = rámec nebyl opožděný/duplicitní. */
    private fun frame(i: Int, data: ByteArray, out: MutableList<ByteArray?>): Boolean {
        if (!started) {
            if (pending.containsKey(i)) { late++; return false }
            pending[i] = data
            if (pending.size >= 3) {
                started = true
                next = pending.keys.reduce { a, b -> if (Serial.lt16(b, a)) b else a }
                while (pending.isNotEmpty()) {
                    val d = pending.remove(next)
                    if (d != null) { out += d; frames++ } else { out += null; concealed++ }
                    next = (next + 1) and 0xFFFF
                }
            }
            return true
        }
        if (i == next) { out += data; frames++; next = (next + 1) and 0xFFFF; return true }
        if (!Serial.gt16(i, next)) { late++; return false }
        val gap = (i - next) and 0xFFFF
        val n = minOf(gap, maxConceal)
        repeat(n) { out += null; concealed++ }
        if (gap > maxConceal) { gapsSkipped++; log("zvuk: mezera $gap rámců, utajeno jen $maxConceal") }
        out += data; frames++
        next = (i + 1) and 0xFFFF
        return true
    }
}
