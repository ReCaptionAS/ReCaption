// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Obsah paketů udržení relace (díl 5, § 2, § 5) – čisté funkce; volá je TakionCore, které vyhradí pozici klíče. */
object RpKeepAlive {
    /** Klidový stav ovladače, 28 B (§ 2.2). */
    val IDLE_STATE: ByteArray = RpBytes.unhex("a0ff7fff7fff7fff7f9999ff7ffef7ef1f0000000000000000000001")!!
    const val STATE_RAW_LEN = 44
    const val CONGESTION_RAW_LEN = 15

    /** Paket stavu ovladače (§ 2.3): seq 0..65535, keyPos = už vyhrazená pozice. */
    fun statePacket(seq: Int, keyPos: Long, state: ByteArray, key: RpStreamKey): ByteArray {
        val p = ByteArray(12 + state.size)
        p[0] = 6
        RpBytes.put16(p, 1, seq and 0xFFFF)
        p[3] = 0
        System.arraycopy(state, 0, p, 12, state.size)
        key.xor(keyPos + 16, p, 12, state.size)
        TakionWire.sign(p, key, keyPos)
        return p
    }

    /** Paket historie tlačítek (§ 3): newest = číslo nejnovější události, count = událostí v paketu (1..9),
     *  events zašifrované od keyPos + 16, GMAC jako u stavu. Surová délka pro počítadlo = events + 16. */
    fun historyPacket(newest: Int, count: Int, events: ByteArray, keyPos: Long, key: RpStreamKey): ByteArray {
        val p = ByteArray(12 + events.size)
        p[0] = 1
        RpBytes.put16(p, 1, newest and 0xFFFF)
        p[3] = (count - 1).toByte()
        System.arraycopy(events, 0, p, 12, events.size)
        key.xor(keyPos + 16, p, 12, events.size)
        TakionWire.sign(p, key, keyPos)
        return p
    }

    /** Paket congestion (§ 5.1); key == null = před BANG (pozice i MAC nulové). */
    fun congestionPacket(received: Int, lost: Int, keyPos: Long, key: RpStreamKey?): ByteArray {
        val p = ByteArray(15)
        p[0] = 5
        RpBytes.put16(p, 3, received and 0xFFFF)
        RpBytes.put16(p, 5, lost and 0xFFFF)
        TakionWire.sign(p, key, keyPos)
        return p
    }
}

/** Počítadla pro congestion (díl 5, § 5.3). Vnitřně synchronizované. */
class RpLossStats(private val maxLoss: Double = 0.0) {
    private var framesReceived = 0L
    private var framesLost = 0L
    private var audioCount = 0L
    private var audioMax = 0
    private var audioPrevMax = 0

    @Synchronized fun addFrame(received: Int, lost: Int) { framesReceived += received; framesLost += lost }

    /** Zvukový paket: ověří podmínky § 5.3 a případně započítá index rámce. true = započítán. */
    @Synchronized fun addAudio(header: AvHeader, dataLength: Int): Boolean {
        if (header.video || header.haptics || header.codec != 5 || dataLength <= 0) return false
        val fec = header.fecWord
        val src = fec and 0xf; val fecUnits = (fec shr 4) and 0xf; val unitSize = (fec shr 8) and 0xff
        if (src + fecUnits != header.unitsTotal) return false
        if (dataLength != unitSize * header.unitsTotal) return false
        audioCount++
        if (Serial.gt16(header.frameIndex, audioMax)) audioMax = header.frameIndex
        return true
    }

    /** (přijato, ztraceno) ořezané na 16 bitů; počítadla se vynulují. */
    @Synchronized fun take(): Pair<Int, Int> {
        val span = (audioMax.toLong() - audioPrevMax.toLong()).toULong()
        val count = audioCount.toULong()
        val audioLost = if (count > span) span else span - count
        var received = framesReceived.toULong() + count
        var lost = framesLost.toULong() + audioLost
        val total = received + lost
        if (total > 0uL && lost.toDouble() / total.toDouble() > maxLoss) {
            lost = (total.toDouble() * maxLoss).toULong()
            received = total - lost
        }
        framesReceived = 0; framesLost = 0; audioCount = 0; audioPrevMax = audioMax
        return (received and 0xFFFFuL).toInt() to (lost and 0xFFFFuL).toInt()
    }
}
