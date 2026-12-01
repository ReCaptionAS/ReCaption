// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/**
 * Kryptografie v čistém Kotlinu (AES-128 jen šifrování – víc protokol nepotřebuje, CFB, SHA-256, HMAC) pro iPhone,
 * kde javax.crypto není. Android a PC dál používají JvmRpCrypto; zkoušky na PC porovnávají obojí na stejných datech.
 * [random] = kryptograficky bezpečná náhoda od systému (iPhone: SecRandomCopyBytes).
 */
class RpSoftCrypto(private val random: (Int) -> ByteArray) : RpCrypto {
    private class Rk(val key: ByteArray, val rk: IntArray)
    // posledních pár klíčů (obraz: jeden klíč proudu, řízení: jiný) – rozpis klíče je dražší než blok
    private val keys = ArrayList<Rk>(4)

    private fun roundKeys(key: ByteArray): IntArray {
        require(key.size == 16) { "AES-128: klíč 16 B" }
        for (i in keys.indices) if (keys[i].key.contentEquals(key)) {
            val k = keys[i]
            if (i != 0) { keys.removeAt(i); keys.add(0, k) }
            return k.rk
        }
        val rk = expand(key)
        keys.add(0, Rk(key.copyOf(), rk))
        if (keys.size > 4) keys.removeAt(keys.size - 1)
        return rk
    }

    override fun aesBlock(key: ByteArray, block16: ByteArray): ByteArray {
        require(block16.size == 16)
        val out = ByteArray(16)
        encrypt(roundKeys(key), block16, 0, out, 0)
        return out
    }

    override fun aesEcb(key: ByteArray, blocks: ByteArray): ByteArray {
        require(blocks.size % 16 == 0)
        val rk = roundKeys(key)
        val out = ByteArray(blocks.size)
        var i = 0
        while (i < blocks.size) { encrypt(rk, blocks, i, out, i); i += 16 }
        return out
    }

    override fun aesCfb(key: ByteArray, iv: ByteArray, data: ByteArray, encrypt: Boolean): ByteArray {
        require(iv.size == 16)
        val rk = roundKeys(key)
        val out = ByteArray(data.size)
        val reg = iv.copyOf()
        val ks = ByteArray(16)
        var i = 0
        while (i < data.size) {
            encrypt(rk, reg, 0, ks, 0)
            val n = minOf(16, data.size - i)
            for (k in 0 until n) {
                val c = (data[i + k].toInt() xor ks[k].toInt()).toByte()
                out[i + k] = c
                // do registru jde šifrovaný text (při šifrování výstup, při dešifrování vstup)
                reg[k] = if (encrypt) c else data[i + k]
            }
            i += n
        }
        return out
    }

    override fun sha256(data: ByteArray): ByteArray = Sha256.digest(data)

    override fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        var k = if (key.size > 64) Sha256.digest(key) else key
        k = k.copyOf(64)
        val ipad = ByteArray(64) { (k[it].toInt() xor 0x36).toByte() }
        val opad = ByteArray(64) { (k[it].toInt() xor 0x5c).toByte() }
        return Sha256.digest(opad + Sha256.digest(ipad + data))
    }

    override fun random(n: Int): ByteArray {
        val r = random.invoke(n)
        require(r.size == n) { "náhoda: špatná délka" }
        return r
    }

    companion object {
        private val SBOX = IntArray(256)
        private val TE0 = IntArray(256)
        private val TE1 = IntArray(256)
        private val TE2 = IntArray(256)
        private val TE3 = IntArray(256)

        init {
            // S-box podle FIPS-197: inverze v GF(2^8) a afinní zobrazení
            var p = 1
            var q = 1
            do {
                p = (p xor (p shl 1) xor (if (p and 0x80 != 0) 0x1B else 0)) and 0xFF
                q = q xor (q shl 1); q = q xor (q shl 2); q = q xor (q shl 4); q = q and 0xFF
                if (q and 0x80 != 0) q = q xor 0x09
                val x = q xor rotl8(q, 1) xor rotl8(q, 2) xor rotl8(q, 3) xor rotl8(q, 4)
                SBOX[p] = (x xor 0x63) and 0xFF
            } while (p != 1)
            SBOX[0] = 0x63
            for (i in 0 until 256) {
                val s = SBOX[i]
                val s2 = xtime(s)
                val s3 = s2 xor s
                val t = (s2 shl 24) or (s shl 16) or (s shl 8) or s3
                TE0[i] = t
                TE1[i] = (t ushr 8) or (t shl 24)
                TE2[i] = (t ushr 16) or (t shl 16)
                TE3[i] = (t ushr 24) or (t shl 8)
            }
        }

        private fun rotl8(x: Int, n: Int): Int = ((x shl n) or (x ushr (8 - n))) and 0xFF
        private fun xtime(x: Int): Int = ((x shl 1) xor (if (x and 0x80 != 0) 0x1B else 0)) and 0xFF

        private fun subWord(w: Int): Int =
            (SBOX[w ushr 24] shl 24) or (SBOX[(w ushr 16) and 0xFF] shl 16) or (SBOX[(w ushr 8) and 0xFF] shl 8) or SBOX[w and 0xFF]

        private fun expand(key: ByteArray): IntArray {
            val w = IntArray(44)
            for (i in 0 until 4) w[i] = be(key, 4 * i)
            var rcon = 1
            for (i in 4 until 44) {
                var t = w[i - 1]
                if (i % 4 == 0) {
                    t = subWord((t shl 8) or (t ushr 24)) xor (rcon shl 24)
                    rcon = xtime(rcon)
                }
                w[i] = w[i - 4] xor t
            }
            return w
        }

        private fun be(b: ByteArray, o: Int): Int =
            ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

        private fun put(b: ByteArray, o: Int, v: Int) {
            b[o] = (v ushr 24).toByte(); b[o + 1] = (v ushr 16).toByte(); b[o + 2] = (v ushr 8).toByte(); b[o + 3] = v.toByte()
        }

        private fun encrypt(rk: IntArray, inp: ByteArray, io: Int, out: ByteArray, oo: Int) {
            var s0 = be(inp, io) xor rk[0]
            var s1 = be(inp, io + 4) xor rk[1]
            var s2 = be(inp, io + 8) xor rk[2]
            var s3 = be(inp, io + 12) xor rk[3]
            var k = 4
            for (round in 1 until 10) {
                val t0 = TE0[s0 ushr 24] xor TE1[(s1 ushr 16) and 0xFF] xor TE2[(s2 ushr 8) and 0xFF] xor TE3[s3 and 0xFF] xor rk[k]
                val t1 = TE0[s1 ushr 24] xor TE1[(s2 ushr 16) and 0xFF] xor TE2[(s3 ushr 8) and 0xFF] xor TE3[s0 and 0xFF] xor rk[k + 1]
                val t2 = TE0[s2 ushr 24] xor TE1[(s3 ushr 16) and 0xFF] xor TE2[(s0 ushr 8) and 0xFF] xor TE3[s1 and 0xFF] xor rk[k + 2]
                val t3 = TE0[s3 ushr 24] xor TE1[(s0 ushr 16) and 0xFF] xor TE2[(s1 ushr 8) and 0xFF] xor TE3[s2 and 0xFF] xor rk[k + 3]
                s0 = t0; s1 = t1; s2 = t2; s3 = t3
                k += 4
            }
            put(out, oo, ((SBOX[s0 ushr 24] shl 24) or (SBOX[(s1 ushr 16) and 0xFF] shl 16) or (SBOX[(s2 ushr 8) and 0xFF] shl 8) or SBOX[s3 and 0xFF]) xor rk[40])
            put(out, oo + 4, ((SBOX[s1 ushr 24] shl 24) or (SBOX[(s2 ushr 16) and 0xFF] shl 16) or (SBOX[(s3 ushr 8) and 0xFF] shl 8) or SBOX[s0 and 0xFF]) xor rk[41])
            put(out, oo + 8, ((SBOX[s2 ushr 24] shl 24) or (SBOX[(s3 ushr 16) and 0xFF] shl 16) or (SBOX[(s0 ushr 8) and 0xFF] shl 8) or SBOX[s1 and 0xFF]) xor rk[42])
            put(out, oo + 12, ((SBOX[s3 ushr 24] shl 24) or (SBOX[(s0 ushr 16) and 0xFF] shl 16) or (SBOX[(s1 ushr 8) and 0xFF] shl 8) or SBOX[s2 and 0xFF]) xor rk[43])
        }
    }
}

/** SHA-256 (FIPS 180-4). */
object Sha256 {
    private val K: IntArray = ("428a2f98 71374491 b5c0fbcf e9b5dba5 3956c25b 59f111f1 923f82a4 ab1c5ed5 " +
        "d807aa98 12835b01 243185be 550c7dc3 72be5d74 80deb1fe 9bdc06a7 c19bf174 " +
        "e49b69c1 efbe4786 0fc19dc6 240ca1cc 2de92c6f 4a7484aa 5cb0a9dc 76f988da " +
        "983e5152 a831c66d b00327c8 bf597fc7 c6e00bf3 d5a79147 06ca6351 14292967 " +
        "27b70a85 2e1b2138 4d2c6dfc 53380d13 650a7354 766a0abb 81c2c92e 92722c85 " +
        "a2bfe8a1 a81a664b c24b8b70 c76c51a3 d192e819 d6990624 f40e3585 106aa070 " +
        "19a4c116 1e376c08 2748774c 34b0bcb5 391c0cb3 4ed8aa4a 5b9cca4f 682e6ff3 " +
        "748f82ee 78a5636f 84c87814 8cc70208 90befffa a4506ceb bef9a3f7 c67178f2")
        .split(' ').map { it.toLong(16).toInt() }.toIntArray()
    private val H0: IntArray = "6a09e667 bb67ae85 3c6ef372 a54ff53a 510e527f 9b05688c 1f83d9ab 5be0cd19"
        .split(' ').map { it.toLong(16).toInt() }.toIntArray()

    fun digest(data: ByteArray): ByteArray {
        val h = H0.copyOf()
        val bitLen = data.size.toLong() * 8
        val padLen = ((data.size + 9 + 63) / 64) * 64
        val m = ByteArray(padLen)
        data.copyInto(m)
        m[data.size] = 0x80.toByte()
        for (i in 0 until 8) m[padLen - 1 - i] = (bitLen ushr (8 * i)).toByte()
        val w = IntArray(64)
        var off = 0
        while (off < padLen) {
            for (i in 0 until 16) w[i] = ((m[off + 4 * i].toInt() and 0xFF) shl 24) or ((m[off + 4 * i + 1].toInt() and 0xFF) shl 16) or
                ((m[off + 4 * i + 2].toInt() and 0xFF) shl 8) or (m[off + 4 * i + 3].toInt() and 0xFF)
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]; var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (i in 0 until 64) {
                val S1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + S1 + ch + K[i] + w[i]
                val S0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = S0 + maj
                hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh
            off += 64
        }
        val out = ByteArray(32)
        for (i in 0 until 8) { out[4 * i] = (h[i] ushr 24).toByte(); out[4 * i + 1] = (h[i] ushr 16).toByte(); out[4 * i + 2] = (h[i] ushr 8).toByte(); out[4 * i + 3] = h[i].toByte() }
        return out
    }
}
