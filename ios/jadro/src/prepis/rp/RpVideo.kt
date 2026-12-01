// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Jedna jednotka obrazu – pole z hlavičky paketu (díl 3) a rozšifrovaná data (díl 4, § 9). */
class RpVideoUnit(val packetIndex: Int, val frameIndex: Int, val unitIndex: Int, val unitsTotal: Int,
                  val unitsFec: Int, val streamIndex: Int, val data: ByteArray) {
    override fun toString() = "RpVideoUnit(p=$packetIndex, f=$frameIndex, u=$unitIndex/$unitsTotal, fec=$unitsFec, ${data.size} B)"
    companion object {
        fun of(header: AvHeader, body: ByteArray): RpVideoUnit =
            RpVideoUnit(header.packetIndex, header.frameIndex, header.unitIndex, header.unitsTotal, header.fecWord,
                header.streamIndex, body)
    }
}

/** Přerovnání paketů obrazu podle packetIndex (díl 4, § 1). Čas v µs. Jedno vlákno, bez zámku. */
class RpVideoReorder(private val window: Int = 64, private val timeoutUs: Long = 16_000) {
    private var start = -1
    private val slots = arrayOfNulls<RpVideoUnit>(window)
    private var waitingSince = -1L    // -1 = nečeká se
    private var waitingFor = 0
    /** Čítače pro záznam: pozdě/dvakrát zahozené, vyhozené z čela (skok za okno), přeskočené díry. */
    @Volatile var droppedLate = 0L; private set
    @Volatile var droppedDup = 0L; private set
    @Volatile var evicted = 0L; private set
    @Volatile var skipped = 0L; private set

    private fun empty() = slots.all { it == null }
    private fun highest(): Int { var h = -1; for (i in slots.indices) if (slots[i] != null) h = i; return h }
    private fun shift() { System.arraycopy(slots, 1, slots, 0, window - 1); slots[window - 1] = null; start = (start + 1) and 0xFFFF }
    private fun clear() { slots.fill(null) }

    fun push(unit: RpVideoUnit, nowUs: Long): List<RpVideoUnit> {
        val idx = unit.packetIndex and 0xFFFF
        if (start < 0) start = (idx - unit.unitIndex) and 0xFFFF
        var drop = false
        var d = (idx - start) and 0xFFFF
        if (empty()) {
            if (d == 0x8000) { start = idx; d = 0 }
            else if (Serial.lt16(idx, start)) { drop = true; droppedLate++ }
        } else {
            val end = (start + highest() + 1) and 0xFFFF
            if (((idx - end) and 0xFFFF) == 0x8000) { drop = true; droppedLate++ }
            else if (d == 0x8000) { evicted += slots.count { it != null }; clear(); start = idx; d = 0 }
            else if (Serial.lt16(idx, start)) { drop = true; droppedLate++ }
        }
        if (!drop) {
            if (d >= window) {
                while (((idx - start) and 0xFFFF) >= window) {
                    if (slots[0] != null) evicted++
                    shift()
                    if (empty()) { start = idx; break }
                }
                d = (idx - start) and 0xFFFF
            }
            if (slots[d] == null) slots[d] = unit else droppedDup++
        }
        return process(nowUs)
    }

    fun poll(nowUs: Long): List<RpVideoUnit> = process(nowUs)

    private fun process(nowUs: Long): List<RpVideoUnit> {
        val out = ArrayList<RpVideoUnit>()
        while (true) {
            var any = false
            while (slots[0] != null) { out.add(slots[0]!!); shift(); any = true }
            if (any) waitingSince = -1
            if (empty()) return out
            if (waitingSince < 0) { waitingSince = nowUs; waitingFor = start; return out }
            if (waitingFor != start) {
                if (Serial.gt16(start, waitingFor)) waitingFor = start
                else { waitingSince = nowUs; waitingFor = start; return out }
            }
            if (nowUs - waitingSince <= timeoutUs) return out
            while (slots[0] == null) { shift(); skipped++ }
            waitingSince = -1
        }
    }

    /** Za kolik ms zavolat poll: 0 = hned, null = nečeká se. */
    fun nextTimeoutMs(nowUs: Long): Long? {
        if (waitingSince < 0) return null
        val rem = timeoutUs - (nowUs - waitingSince)
        if (rem <= 0) return 0
        return (rem + 999) / 1000
    }
}

/** Skládání jednoho snímku z jednotek (díl 4, § 3). */
class RpFrameAssembler {
    sealed interface Result {
        class Complete(val frame: ByteArray, val repaired: Boolean) : Result
        object Lost : Result
        object Invalid : Result
    }

    private var k = 0
    private var m = 1
    private var u = 0
    private var units: Array<ByteArray?> = arrayOfNulls(0)
    private var lens = IntArray(0)
    private var src = 0
    private var fec = 0
    private var valid = false

    fun begin(first: RpVideoUnit): Boolean {
        valid = false
        if (first.unitsTotal < first.unitsFec) return false
        k = first.unitsTotal - first.unitsFec
        m = maxOf(first.unitsFec, 1)
        if (k + m > 512) return false
        val d = first.data
        u = if (first.unitIndex < k) { if (d.size < 2) return false; d.size + RpBytes.u16(d, 0) } else d.size
        if (u == 0) return false
        units = arrayOfNulls(k + m); lens = IntArray(k + m); src = 0; fec = 0
        valid = true
        return true
    }

    fun put(unit: RpVideoUnit): Boolean {
        if (!valid) return false
        val i = unit.unitIndex
        if (i >= unit.unitsTotal || i >= k + m) return false
        val d = unit.data
        if (d.isEmpty() || d.size > u || units[i] != null) return false
        units[i] = d.copyOf(u); lens[i] = d.size
        if (i < k) src++ else fec++
        return true
    }

    val enoughUnits: Boolean get() = valid && src + fec >= k

    fun assemble(): Result {
        if (!valid || k == 0) return Result.Invalid
        var repaired = false
        val len = lens.copyOf()
        if (src < k) {
            val work = units.copyOf()
            if (!RpFec.decode(work, k, m, u)) return Result.Lost
            for (j in 0 until k) if (units[j] == null) {
                val pad = RpBytes.u16(work[j]!!, 0)
                if (pad >= u) return Result.Lost   // O13
                len[j] = u - pad
                units[j] = work[j]
            }
            repaired = true
        }
        var total = 0
        for (j in 0 until k) if (len[j] >= 2) total += len[j] - 2
        val out = ByteArray(total)
        var o = 0
        for (j in 0 until k) if (len[j] >= 2) { System.arraycopy(units[j]!!, 2, out, o, len[j] - 2); o += len[j] - 2 }
        return Result.Complete(out, repaired)
    }

    val received: Int get() = if (valid) src + fec else 0
    val expected: Int get() = if (valid) k + m else 0
}
