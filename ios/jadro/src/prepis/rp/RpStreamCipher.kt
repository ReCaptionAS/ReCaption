// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Šifra proudu, jak ji potřebuje Takion (díl 3): GMAC 4 B a XOR proudem klíče na pozici. */
interface RpStreamKey {
    fun mac(keyPos: Long, data: ByteArray): ByteArray
    fun xor(keyPos: Long, data: ByteArray, off: Int, len: Int)
}

/** Implementace RpStreamKey (díl 2, § 7). Index 2 = odchozí, 3 = příchozí. Vnitřně synchronizovaná (malá mezipaměť). */
class RpStreamCipher(private val crypto: RpCrypto, index: Int, handshakeKey: ByteArray, secret: ByteArray) : RpStreamKey {
    val key: ByteArray
    val iv: ByteArray
    private val g0: ByteArray
    private var lastK = -1L
    private var lastG: ByteArray = ByteArray(0)
    private var lastBlockNo = -1L
    private var lastBlock: ByteArray = ByteArray(0)
    /** H (AES klíče GMAC nad nulovým blokem) pro poslední klíč GMAC – nepočítá se znovu u každého paketu. */
    private var lastHk = -1L
    private var lastH: ByteArray = ByteArray(0)

    init {
        require(handshakeKey.size == 16)
        val msg = byteArrayOf(1, index.toByte(), 0) + handshakeKey + byteArrayOf(1, 0)
        val h = crypto.hmacSha256(secret, msg)
        key = h.copyOfRange(0, 16)
        iv = h.copyOfRange(16, 32)
        g0 = fold(key, iv)
    }

    private fun fold(x: ByteArray, y: ByteArray): ByteArray {
        val s = crypto.sha256(x + y)
        return ByteArray(16) { (s[it].toInt() xor s[it + 16].toInt()).toByte() }
    }

    @Synchronized fun gmacKey(k: Long): ByteArray {
        if (k == 0L) return g0.copyOf()
        if (k == lastK) return lastG.copyOf()
        val g = fold(g0, counterAdd(iv, k * GMAC_IV_STEP))
        lastK = k; lastG = g
        return g.copyOf()
    }

    @Synchronized private fun block(j: Long): ByteArray {
        if (j == lastBlockNo) return lastBlock
        val b = crypto.aesBlock(key, counterAdd(iv, j))
        lastBlockNo = j; lastBlock = b
        return b
    }

    @Synchronized private fun gmacKeyAndH(k: Long): Pair<ByteArray, ByteArray> {
        val g = gmacKey(k)
        if (k != lastHk) { lastH = crypto.aesBlock(g, ByteArray(16)); lastHk = k }
        return g to lastH
    }

    override fun mac(keyPos: Long, data: ByteArray): ByteArray {
        val k = if (keyPos == 0L) 0L else java.lang.Long.divideUnsigned(keyPos - 1, GMAC_KEY_POS)
        val nonce = counterAdd(iv, keyPos ushr 4)
        val (g, h) = gmacKeyAndH(k)
        return Ghash.gmacTag(crypto, g, nonce, data, 0, data.size, h).copyOf(4)
    }

    override fun xor(keyPos: Long, data: ByteArray, off: Int, len: Int) {
        if (len <= 0) return
        val j0 = keyPos ushr 4
        val skip0 = (keyPos and 15).toInt()
        val n = (skip0 + len + 15) / 16
        if (n <= 2) {
            // krátká data (ovladač, řízení): po blocích s malou mezipamětí jako dřív
            var j = j0; var skip = skip0; var i = 0
            while (i < len) {
                val b = block(j)
                while (skip < 16 && i < len) { data[off + i] = (data[off + i].toInt() xor b[skip].toInt()).toByte(); skip++; i++ }
                skip = 0; j++
            }
            return
        }
        // obraz: čítače všech bloků najednou a jedno volání AES (místní spec díl 2 § 7.3)
        val ctr = ByteArray(n * 16)
        val c = counterAdd(iv, j0)
        for (b in 0 until n) {
            System.arraycopy(c, 0, ctr, b * 16, 16)
            var k = 0
            while (k < 16) { val v = (c[k].toInt() and 0xFF) + 1; c[k] = v.toByte(); if (v <= 0xFF) break; k++ }
        }
        val ks = crypto.aesEcb(key, ctr)
        for (i in 0 until len) data[off + i] = (data[off + i].toInt() xor ks[skip0 + i].toInt()).toByte()
    }

    fun keyStream(keyPos: Long, len: Int): ByteArray = ByteArray(len).also { xor(keyPos, it, 0, len) }

    companion object {
        const val LOCAL = 2; const val REMOTE = 3
        const val GMAC_KEY_POS = 45000L; const val GMAC_IV_STEP = 44910L

        /** Součet iv a v jako 128bitových čísel little-endian (bajt 0 nejnižší), přetečení se zahodí. */
        fun counterAdd(iv: ByteArray, v: Long): ByteArray {
            val out = iv.copyOf()
            var carry = 0L
            var add = v
            for (i in 0 until 16) {
                val s = (out[i].toLong() and 0xFF) + (add and 0xFF) + carry
                out[i] = s.toByte()
                carry = s ushr 8
                add = add ushr 8
            }
            return out
        }
    }
}

/** GHASH a GMAC s libovolně dlouhým IV podle NIST SP 800-38D (díl 2, § 7.4). */
object Ghash {
    private fun hi(b: ByteArray, o: Int): Long { var v = 0L; for (i in 0 until 8) v = (v shl 8) or (b[o + i].toLong() and 0xFF); return v }

    /** Násobení v GF(2^128) (bitové pořadí GCM). */
    private fun mul(xh: Long, xl: Long, hh: Long, hl: Long): LongArray {
        var zh = 0L; var zl = 0L
        var vh = hh; var vl = hl
        for (i in 0 until 128) {
            val bit = if (i < 64) (xh ushr (63 - i)) and 1L else (xl ushr (127 - i)) and 1L
            if (bit == 1L) { zh = zh xor vh; zl = zl xor vl }
            val lsb = vl and 1L
            vl = (vl ushr 1) or (vh shl 63)
            vh = vh ushr 1
            if (lsb == 1L) vh = vh xor (0xE1L shl 56)
        }
        return longArrayOf(zh, zl)
    }

    private class State(val hh: Long, val hl: Long) {
        var yh = 0L; var yl = 0L
        fun block(b: ByteArray, o: Int) {
            val r = mul(yh xor hi(b, o), yl xor hi(b, o + 8), hh, hl)
            yh = r[0]; yl = r[1]
        }
        fun data(d: ByteArray, off: Int, len: Int) {
            var i = 0
            while (i + 16 <= len) { block(d, off + i); i += 16 }
            if (i < len) { val p = ByteArray(16); System.arraycopy(d, off + i, p, 0, len - i); block(p, 0) }
        }
        fun lengths(aBits: Long, cBits: Long) { block(RpBytes.be64(aBits) + RpBytes.be64(cBits), 0) }
        fun out(): ByteArray = RpBytes.be64(yh) + RpBytes.be64(yl)
    }

    /** Značka GMAC (16 B): AAD = data[off, off+len), šifrovaný text prázdný. */
    fun gmacTag(crypto: RpCrypto, key: ByteArray, iv: ByteArray, aad: ByteArray, off: Int, len: Int,
                h: ByteArray = crypto.aesBlock(key, ByteArray(16))): ByteArray {
        val hh = hi(h, 0); val hl = hi(h, 8)
        val j0 = if (iv.size == 12) iv + byteArrayOf(0, 0, 0, 1) else State(hh, hl).run {
            data(iv, 0, iv.size); lengths(0, iv.size.toLong() * 8); out()
        }
        val s = State(hh, hl).run { data(aad, off, len); lengths(len.toLong() * 8, 0); out() }
        val e = crypto.aesBlock(key, j0)
        return ByteArray(16) { (e[it].toInt() xor s[it].toInt()).toByte() }
    }
}
