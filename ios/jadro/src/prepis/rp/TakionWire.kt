// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Bajty paketů Takionu (díl 3, § 2–6). Čisté funkce. */
object TakionWire {
    const val PORT = 9296
    const val RWND = 0x19000
    const val STREAMS = 100
    const val CH_INIT = 1; const val CH_INIT_ACK = 2; const val CH_DATA = 0; const val CH_DATA_ACK = 3
    const val CH_COOKIE = 0x0a; const val CH_COOKIE_ACK = 0x0b

    private fun control(tag: Int, chunk: Int, flags: Int, body: ByteArray): ByteArray {
        val p = ByteArray(17 + body.size)
        p[0] = 0
        RpBytes.put32(p, 1, tag.toLong())
        p[13] = chunk.toByte(); p[14] = flags.toByte()
        RpBytes.put16(p, 15, body.size + 4)
        System.arraycopy(body, 0, p, 17, body.size)
        return p
    }

    fun init(localTag: Int): ByteArray {
        val b = ByteArray(16)
        RpBytes.put32(b, 0, localTag.toLong()); RpBytes.put32(b, 4, RWND.toLong())
        RpBytes.put16(b, 8, STREAMS); RpBytes.put16(b, 10, STREAMS); RpBytes.put32(b, 12, localTag.toLong())
        return control(0, CH_INIT, 0, b)
    }

    fun cookie(remoteTag: Int, cookie: ByteArray): ByteArray = control(remoteTag, CH_COOKIE, 0, cookie)

    /** DATA kus; [first] = s bajtem typu dat (0). */
    fun data(remoteTag: Int, tsn: Int, channel: Int, last: Boolean, first: Boolean, body: ByteArray): ByteArray {
        val c = ByteArray(8 + (if (first) 1 else 0) + body.size)
        RpBytes.put32(c, 0, tsn.toLong()); RpBytes.put16(c, 4, channel)
        System.arraycopy(body, 0, c, if (first) 9 else 8, body.size)
        return control(remoteTag, CH_DATA, if (last) 1 else 0, c)
    }

    fun dataAck(remoteTag: Int, tsn: Int): ByteArray {
        val c = ByteArray(12)
        RpBytes.put32(c, 0, tsn.toLong()); RpBytes.put32(c, 4, RWND.toLong())
        return control(remoteTag, CH_DATA_ACK, 0, c)
    }

    /** Posun MAC a PK podle typu (§ 2); null = typ bez MAC. Třetí: nuluje se při výpočtu i PK? */
    private fun offsets(type: Int): Triple<Int, Int, Boolean>? = when (type) {
        0 -> Triple(5, 9, true)
        1, 6 -> Triple(8, 4, false)
        2, 3 -> Triple(10, 14, false)
        5 -> Triple(7, 11, true)
        else -> null
    }

    private fun computeMac(pkt: ByteArray, key: RpStreamKey, keyPos: Long, o: Triple<Int, Int, Boolean>): ByteArray {
        val c = pkt.copyOf()
        for (i in 0 until 4) c[o.first + i] = 0
        if (o.third) for (i in 0 until 4) c[o.second + i] = 0
        else RpBytes.put32(c, o.second, keyPos)
        return key.mac(keyPos, c)
    }

    /** Zapíše PK (dolních 32 b) a MAC; key == null → obojí nuly. */
    fun sign(pkt: ByteArray, key: RpStreamKey?, keyPos: Long) {
        val o = offsets(pkt[0].toInt() and 0x0f) ?: throw IllegalArgumentException("typ bez MAC")
        if (key == null) { for (i in 0 until 4) { pkt[o.first + i] = 0; pkt[o.second + i] = 0 }; return }
        val mac = computeMac(pkt, key, keyPos, o)
        RpBytes.put32(pkt, o.second, keyPos)
        System.arraycopy(mac, 0, pkt, o.first, 4)
    }

    fun keyPosLow(pkt: ByteArray): Long? {
        val o = offsets(pkt[0].toInt() and 0x0f) ?: return null
        if (pkt.size < o.second + 4 || pkt.size < o.first + 4) return null
        return RpBytes.u32(pkt, o.second)
    }

    fun macOk(pkt: ByteArray, key: RpStreamKey, keyPos: Long): Boolean {
        val o = offsets(pkt[0].toInt() and 0x0f) ?: return false
        if (pkt.size < maxOf(o.first, o.second) + 4) return false
        val m = computeMac(pkt, key, keyPos, o)
        for (i in 0 until 4) if (m[i] != pkt[o.first + i]) return false
        return true
    }

    fun keyAdvance(n: Int): Int = n + n % 16

    class Chunk(val type: Int, val flags: Int, val keyPosLow: Long, val body: ByteArray)

    /** Kontrola § 3; null = zahodit. */
    fun parseControl(pkt: ByteArray, localTag: Int): Chunk? {
        if (pkt.size < 17 || pkt[0].toInt() != 0) return null
        if (RpBytes.u32(pkt, 1) != (localTag.toLong() and 0xFFFFFFFFL)) return null
        val l = RpBytes.u16(pkt, 15)
        if (pkt.size != 13 + l || l < 4) return null
        return Chunk(pkt[13].toInt() and 0xFF, pkt[14].toInt() and 0xFF, RpBytes.u32(pkt, 9), pkt.copyOfRange(17, pkt.size))
    }

    data class InitAck(val tag: Int, val rwnd: Int, val outStreams: Int, val inStreams: Int, val tsn: Int, val cookie: ByteArray)

    sealed class InitAckResult {
        class Ok(val ack: InitAck) : InitAckResult()
        object Retry : InitAckResult()
        object Fail : InitAckResult()
    }

    fun parseInitAck(pkt: ByteArray, localTag: Int): InitAckResult {
        if (pkt.size < 65) return InitAckResult.Retry
        val c = parseControl(pkt, localTag) ?: return InitAckResult.Retry
        if (c.type != CH_INIT_ACK || c.flags != 0 || c.body.size < 48) return InitAckResult.Retry
        val b = c.body
        val ack = InitAck(RpBytes.u32(b, 0).toInt(), RpBytes.u32(b, 4).toInt(), RpBytes.u16(b, 8), RpBytes.u16(b, 10),
            RpBytes.u32(b, 12).toInt(), b.copyOfRange(16, 48))
        if (ack.tag == 0) return InitAckResult.Fail
        if (ack.outStreams == 0 || ack.outStreams > STREAMS) return InitAckResult.Fail
        if (ack.inStreams == 0 || ack.inStreams < STREAMS) return InitAckResult.Fail
        return InitAckResult.Ok(ack)
    }
}

/** Sériová čísla (RFC 1982, díl 3 § 5.6). */
object Serial {
    fun lt32(a: Long, b: Long): Boolean { val d = (b - a) and 0xFFFFFFFFL; return d in 1L..0x7FFFFFFFL }
    fun gt32(a: Long, b: Long): Boolean = lt32(b, a)
    fun lt16(a: Int, b: Int): Boolean { val d = (b - a) and 0xFFFF; return d in 1..0x7FFF }
    fun gt16(a: Int, b: Int): Boolean = lt16(b, a)
}

/** Rozšíření 32bitové pozice klíče na 64 bitů (díl 3, § 6.5). */
class KeyPosTracker {
    var prev = 0L; private set

    fun expand(low: Long): Long {
        val l = low and 0xFFFFFFFFL
        val prevLow = prev and 0xFFFFFFFFL
        var high = prev ushr 32
        if (Serial.gt32(l, prevLow) && l < prevLow) high++
        else if (Serial.lt32(l, prevLow) && l > prevLow && high > 0) high--
        return (high shl 32) or l
    }

    fun commit(pos: Long) { prev = pos }
}

/** Rozebraná vnější hlavička A/V paketu (díl 3, § 10). */
data class AvHeader(val video: Boolean, val extended: Boolean, val packetIndex: Int, val frameIndex: Int,
                    val unitIndex: Int, val unitsTotal: Int, val fecWord: Int, val codec: Int,
                    val keyPosLow: Long, val word18: Int, val streamIndex: Int, val haptics: Boolean,
                    val bodyOffset: Int)

object TakionAv {
    /** null = krátký / jiný typ. */
    fun parse(pkt: ByteArray): AvHeader? {
        if (pkt.isEmpty()) return null
        val type = pkt[0].toInt() and 0x0f
        val ext = pkt[0].toInt() and 0x10 != 0
        when (type) {
            2 -> {
                if (pkt.size < 25) return null
                val w = RpBytes.u32(pkt, 5)
                return AvHeader(true, ext, RpBytes.u16(pkt, 1), RpBytes.u16(pkt, 3), (w ushr 21).toInt(),
                    ((w ushr 10) and 0x7ff).toInt() + 1, (w and 0x3ff).toInt(), RpBytes.u8(pkt, 9), RpBytes.u32(pkt, 14),
                    RpBytes.u16(pkt, 18), RpBytes.u8(pkt, 20) ushr 5, false, if (ext) 24 else 21)
            }
            3 -> {
                if (pkt.size < 21 || (ext && pkt.size < 24)) return null
                val w = RpBytes.u32(pkt, 5)
                val sub = RpBytes.u8(pkt, if (ext) 22 else 19)
                return AvHeader(false, ext, RpBytes.u16(pkt, 1), RpBytes.u16(pkt, 3), (w ushr 24).toInt(),
                    ((w ushr 16) and 0xff).toInt() + 1, (w and 0xffff).toInt(), RpBytes.u8(pkt, 9), RpBytes.u32(pkt, 14),
                    RpBytes.u8(pkt, 18), 0, sub == 2, if (ext) 23 else 20)
            }
            else -> return null
        }
    }
}

/** Okno příjmu DATA: 16 míst od TSN [start] (díl 3, § 5.3). */
class DataWindow(start: Int) {
    var base: Long = start.toLong() and 0xFFFFFFFFL; private set
    private val slots = arrayOfNulls<ByteArray>(SIZE)
    private var count = 0

    /** true = uloženo; false = staré, duplikát nebo mimo okno. */
    fun push(tsn: Int, item: ByteArray): Boolean {
        val t = tsn.toLong() and 0xFFFFFFFFL
        if (Serial.lt32(t, base)) return false
        val idx = (t - base) and 0xFFFFFFFFL
        if (idx >= SIZE) return false
        val i = idx.toInt()
        if (slots[i] != null) return false
        slots[i] = item
        if (i + 1 > count) count = i + 1
        return true
    }

    /** Souvislé kusy od začátku okna (TSN, položka); posune začátek. */
    fun pullAll(): List<Pair<Int, ByteArray>> {
        val out = ArrayList<Pair<Int, ByteArray>>()
        while (count > 0 && slots[0] != null) {
            out.add(base.toInt() to slots[0]!!)
            System.arraycopy(slots, 1, slots, 0, SIZE - 1); slots[SIZE - 1] = null
            count--; base = (base + 1) and 0xFFFFFFFFL
        }
        return out
    }

    /** Nedoručené položky v okně (pro kontrolu MAC při vzniku klíče). */
    fun pending(): List<Pair<Int, ByteArray>> = (0 until count).mapNotNull { i -> slots[i]?.let { ((base + i).toInt()) to it } }

    fun remove(tsn: Int) {
        val idx = ((tsn.toLong() and 0xFFFFFFFFL) - base) and 0xFFFFFFFFL
        if (idx < count) slots[idx.toInt()] = null
    }

    companion object { const val SIZE = 16 }
}

/** Odesílací fronta DATA s opakováním (díl 3, § 5.5). Čas zvenku. */
class ResendQueue {
    private class Item(val tsn: Long, val pkt: ByteArray, var sentMs: Long, var tries: Int)
    private val items = ArrayList<Item>()

    val size: Int get() = items.size

    /** false = fronta plná (kus se neuloží). */
    fun add(tsn: Int, pkt: ByteArray, nowMs: Long): Boolean {
        if (items.size >= CAPACITY) return false
        items.add(Item(tsn.toLong() and 0xFFFFFFFFL, pkt, nowMs, 0))
        return true
    }

    /** Vyřadí kusy s TSN ≤ cumTsn (sériově); vrátí jejich TSN. */
    fun ack(cumTsn: Int): List<Int> {
        val c = cumTsn.toLong() and 0xFFFFFFFFL
        val gone = items.filter { it.tsn == c || Serial.lt32(it.tsn, c) }
        items.removeAll(gone.toSet())
        return gone.map { it.tsn.toInt() }
    }

    /** Kusy k opakování (víc než 200 ms od posledního odeslání); 25× opakované se vyřadí i se staršími. */
    fun due(nowMs: Long): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var dropUpTo = -1
        for ((i, it) in items.withIndex()) {
            if (nowMs - it.sentMs <= RESEND_MS) continue
            if (it.tries >= MAX_TRIES) { dropUpTo = i; continue }
            it.sentMs = nowMs; it.tries++
            out.add(it.pkt)
        }
        if (dropUpTo >= 0) {
            val limit = items[dropUpTo].tsn
            items.removeAll { it.tsn == limit || Serial.lt32(it.tsn, limit) }
        }
        return out
    }

    companion object { const val CAPACITY = 1024; const val RESEND_MS = 200L; const val MAX_TRIES = 25 }
}
