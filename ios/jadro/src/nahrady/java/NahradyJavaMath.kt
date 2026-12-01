// Náhrada java.math.BigInteger pro Kotlin na iPhonu – jen to, co potřebuje core: AtvInstall.kt (veřejný klíč ADB)
// a core/rp/Secp256k1.kt (klíč pro spojení s PS5, mezivýsledky i záporné). Znaménko + velikost po 32bitových slovech,
// dělení podle Knutha (algoritmus D). Chová se jako Java v rozsahu, který core používá.
@file:Suppress("PackageDirectoryMismatch")
package java.math

/** Celé číslo: znaménko (-1, 0, 1) a velikost ve slovech po 32 bitech od nejnižšího, bez nul navíc nahoře. */
class BigInteger private constructor(private val sign: Int, words: IntArray) : Comparable<BigInteger> {
    private val w: IntArray = trim(words)
    private val sg: Int = if (w.isEmpty()) 0 else sign

    /** Číslo z textu v soustavě [radix] (2–36), případně se znaménkem „-“. */
    constructor(text: String, radix: Int) : this(if (text.trim().startsWith("-")) -1 else 1, parse(text.trim().removePrefix("-"), radix))

    /** Jako Java BigInteger(signum, magnitude): velikost big-endian bez znaménka. */
    constructor(signum: Int, magnitude: ByteArray) : this(signum, fromBytes(magnitude)) {
        require(signum in -1..1) { "signum" }
        if (signum == 0 && w.isNotEmpty()) throw NumberFormatException("signum 0 s nenulovou velikostí")
    }

    companion object {
        val ZERO = BigInteger(0, IntArray(0))
        val ONE = BigInteger(1, intArrayOf(1))
        val TWO = BigInteger(1, intArrayOf(2))
        val TEN = BigInteger(1, intArrayOf(10))
        private const val M = 0xffffffffL

        fun valueOf(v: Long): BigInteger {
            if (v == 0L) return ZERO
            val neg = v < 0
            // Long.MIN_VALUE: velikost 2^63 se do Long nevejde, ale jako bez znaménka ano
            val a = if (neg) -v else v
            return BigInteger(if (neg) -1 else 1, intArrayOf(a.toInt(), (a ushr 32).toInt()))
        }

        private fun trim(a: IntArray): IntArray {
            var n = a.size
            while (n > 0 && a[n - 1] == 0) n--
            return if (n == a.size) a else a.copyOf(n)
        }

        private fun fromBytes(b: ByteArray): IntArray {
            val n = (b.size + 3) / 4
            val out = IntArray(n)
            for (i in b.indices) {
                val k = b.size - 1 - i   // pozice bajtu od nejnižšího
                out[k / 4] = out[k / 4] or ((b[i].toInt() and 0xFF) shl ((k % 4) * 8))
            }
            return out
        }

        private fun parse(t: String, radix: Int): IntArray {
            require(radix in 2..36)
            if (t.isEmpty()) throw NumberFormatException("prázdné číslo")
            var r = IntArray(0)
            for (c in t) {
                val d = c.digitToIntOrNull(radix) ?: throw NumberFormatException(t)
                r = mulAdd(r, radix, d)
            }
            return r
        }

        private fun mulAdd(a: IntArray, m: Int, add: Int): IntArray {
            val out = IntArray(a.size + 1)
            var carry = add.toLong() and M
            for (i in a.indices) {
                val v = (a[i].toLong() and M) * m + carry
                out[i] = v.toInt()
                carry = v ushr 32
            }
            out[a.size] = carry.toInt()
            return out
        }

        private fun cmpMag(a: IntArray, b: IntArray): Int {
            if (a.size != b.size) return a.size.compareTo(b.size)
            for (i in a.indices.reversed()) {
                val c = (a[i].toLong() and M).compareTo(b[i].toLong() and M)
                if (c != 0) return c
            }
            return 0
        }

        private fun addMag(a: IntArray, b: IntArray): IntArray {
            val n = maxOf(a.size, b.size)
            val out = IntArray(n + 1)
            var carry = 0L
            for (i in 0 until n) {
                val v = (if (i < a.size) a[i].toLong() and M else 0L) + (if (i < b.size) b[i].toLong() and M else 0L) + carry
                out[i] = v.toInt()
                carry = v ushr 32
            }
            out[n] = carry.toInt()
            return out
        }

        /** a − b pro |a| ≥ |b|. */
        private fun subMag(a: IntArray, b: IntArray): IntArray {
            val out = IntArray(a.size)
            var borrow = 0L
            for (i in a.indices) {
                var v = (a[i].toLong() and M) - (if (i < b.size) b[i].toLong() and M else 0L) - borrow
                borrow = if (v < 0) { v += 1L shl 32; 1L } else 0L
                out[i] = v.toInt()
            }
            return out
        }

        private fun mulMag(a: IntArray, b: IntArray): IntArray {
            if (a.isEmpty() || b.isEmpty()) return IntArray(0)
            val out = IntArray(a.size + b.size)
            for (i in a.indices) {
                var carry = 0L
                val ai = a[i].toLong() and M
                if (ai == 0L) continue
                for (j in b.indices) {
                    val t = ai * (b[j].toLong() and M) + (out[i + j].toLong() and M) + carry
                    out[i + j] = t.toInt()
                    carry = t ushr 32
                }
                out[i + b.size] = carry.toInt()
            }
            return out
        }

        /** Podíl a zbytek velikostí (b nenulové) – Knuth, algoritmus D. */
        private fun divMag(a0: IntArray, b0: IntArray): Pair<IntArray, IntArray> {
            val a = trim(a0); val b = trim(b0)
            if (cmpMag(a, b) < 0) return IntArray(0) to a
            if (b.size == 1) {
                val d = b[0].toLong() and M
                val q = IntArray(a.size)
                var r = 0L
                for (i in a.indices.reversed()) {
                    val cur = (r shl 32) or (a[i].toLong() and M)
                    // cur < d·2^32 ≤ 2^64 – dělení bez znaménka
                    q[i] = (cur.toULong() / d.toULong()).toLong().toInt()
                    r = (cur.toULong() % d.toULong()).toLong()
                }
                return q to intArrayOf(r.toInt())
            }
            val s = b[b.size - 1].countLeadingZeroBits()
            val n = b.size
            val m = a.size - n
            // normalizace: nejvyšší bit dělitele = 1
            val v = IntArray(n)
            val u = IntArray(a.size + 1)
            for (i in n - 1 downTo 0) {
                val hi = b[i] shl s
                val lo = if (s != 0 && i > 0) b[i - 1] ushr (32 - s) else 0
                v[i] = hi or lo
            }
            u[a.size] = if (s != 0) a[a.size - 1] ushr (32 - s) else 0
            for (i in a.size - 1 downTo 0) {
                val hi = a[i] shl s
                val lo = if (s != 0 && i > 0) a[i - 1] ushr (32 - s) else 0
                u[i] = hi or lo
            }
            val q = IntArray(m + 1)
            val vTop = v[n - 1].toLong() and M
            val vNext = v[n - 2].toLong() and M
            for (j in m downTo 0) {
                val num = ((u[j + n].toLong() and M) shl 32) or (u[j + n - 1].toLong() and M)
                var qhat = (num.toULong() / vTop.toULong()).toLong()
                var rhat = (num.toULong() % vTop.toULong()).toLong()
                while (qhat >= (1L shl 32) ||
                    (qhat * vNext).toULong() > ((rhat shl 32) or (u[j + n - 2].toLong() and M)).toULong()) {
                    qhat--
                    rhat += vTop
                    if (rhat >= (1L shl 32)) break
                }
                // u[j..j+n] −= qhat·v
                var borrow = 0L
                var carry = 0L
                for (i in 0 until n) {
                    val p = qhat * (v[i].toLong() and M) + carry
                    carry = p ushr 32
                    val t = (u[i + j].toLong() and M) - (p and M) - borrow
                    u[i + j] = t.toInt()
                    borrow = if (t < 0) 1L else 0L
                }
                val t = (u[j + n].toLong() and M) - carry - borrow
                u[j + n] = t.toInt()
                if (t < 0) {
                    // přičíst zpět (qhat o 1 větší)
                    qhat--
                    var c = 0L
                    for (i in 0 until n) {
                        val x = (u[i + j].toLong() and M) + (v[i].toLong() and M) + c
                        u[i + j] = x.toInt()
                        c = x ushr 32
                    }
                    u[j + n] = (u[j + n] + c.toInt())
                }
                q[j] = qhat.toInt()
            }
            // zbytek = u[0..n) >> s
            val r = IntArray(n)
            for (i in 0 until n) {
                val lo = u[i] ushr s
                val hi = if (s != 0) u[i + 1] shl (32 - s) else 0
                r[i] = lo or hi
            }
            return q to r
        }
    }

    private fun word(i: Int): Long = if (i < w.size) w[i].toLong() and M else 0L

    fun signum(): Int = sg

    fun negate(): BigInteger = BigInteger(-sg, w)

    fun abs(): BigInteger = if (sg < 0) negate() else this

    /** Počet bitů velikosti (pro záporná čísla core bitLength nepoužívá). */
    fun bitLength(): Int = if (w.isEmpty()) 0 else (w.size - 1) * 32 + (32 - w[w.size - 1].countLeadingZeroBits())

    /** Bit velikosti (core se ptá jen nezáporných čísel). */
    fun testBit(n: Int): Boolean = n >= 0 && (word(n / 32) ushr (n % 32)) and 1L == 1L

    fun shiftLeft(n: Int): BigInteger {
        if (n < 0) return shiftRight(-n)
        if (w.isEmpty() || n == 0) return this
        val ws = n / 32
        val bs = n % 32
        val out = IntArray(w.size + ws + 1)
        for (i in w.indices) {
            val v = word(i) shl bs
            out[i + ws] = out[i + ws] or v.toInt()
            out[i + ws + 1] = out[i + ws + 1] or (v ushr 32).toInt()
        }
        return BigInteger(sg, out)
    }

    /** Posun velikosti doprava (core posouvá jen nezáporná čísla). */
    fun shiftRight(n: Int): BigInteger {
        if (n < 0) return shiftLeft(-n)
        if (n == 0) return this
        val ws = n / 32
        val bs = n % 32
        if (ws >= w.size) return ZERO
        val out = IntArray(w.size - ws)
        for (i in out.indices) {
            val v = (word(i + ws) ushr bs) or ((word(i + ws + 1) shl (32 - bs)) and if (bs == 0) 0L else M)
            out[i] = v.toInt()
        }
        return BigInteger(sg, out)
    }

    fun add(o: BigInteger): BigInteger {
        if (o.sg == 0) return this
        if (sg == 0) return o
        if (sg == o.sg) return BigInteger(sg, addMag(w, o.w))
        val c = cmpMag(w, o.w)
        return when {
            c == 0 -> ZERO
            c > 0 -> BigInteger(sg, subMag(w, o.w))
            else -> BigInteger(o.sg, subMag(o.w, w))
        }
    }

    fun subtract(o: BigInteger): BigInteger = add(o.negate())

    fun multiply(o: BigInteger): BigInteger = if (sg == 0 || o.sg == 0) ZERO else BigInteger(sg * o.sg, mulMag(w, o.w))

    /** Celočíselné dělení se zaokrouhlením k nule (jako Java). */
    fun divide(o: BigInteger): BigInteger {
        if (o.sg == 0) throw ArithmeticException("BigInteger divide by zero")
        if (sg == 0) return ZERO
        return BigInteger(sg * o.sg, divMag(w, o.w).first)
    }

    /** Zbytek se znaménkem dělence (jako Java). */
    fun remainder(o: BigInteger): BigInteger {
        if (o.sg == 0) throw ArithmeticException("BigInteger divide by zero")
        if (sg == 0) return ZERO
        return BigInteger(sg, divMag(w, o.w).second)
    }

    /** Zbytek po dělení [m] (m > 0), vždy 0 ≤ výsledek < m (jako Java). */
    fun mod(m: BigInteger): BigInteger {
        if (m.sg <= 0) throw ArithmeticException("BigInteger: modulus not positive")
        val r = remainder(m)
        return if (r.sg < 0) r.add(m) else r
    }

    fun pow(e: Int): BigInteger {
        if (e < 0) throw ArithmeticException("Negative exponent")
        var r = ONE
        var b = this
        var k = e
        while (k > 0) {
            if (k and 1 == 1) r = r.multiply(b)
            k = k ushr 1
            if (k > 0) b = b.multiply(b)
        }
        return r
    }

    /** this^e mod m (e ≥ 0, m > 0). */
    fun modPow(e: BigInteger, m: BigInteger): BigInteger {
        if (m.sg <= 0) throw ArithmeticException("BigInteger: modulus not positive")
        if (e.sg < 0) return modInverse(m).modPow(e.negate(), m)
        var r = ONE.mod(m)
        val b = mod(m)
        for (i in e.bitLength() - 1 downTo 0) {
            r = r.multiply(r).mod(m)
            if (e.testBit(i)) r = r.multiply(b).mod(m)
        }
        return r
    }

    /** Inverze modulo [m] (rozšířený Eukleidův algoritmus). */
    fun modInverse(m: BigInteger): BigInteger {
        if (m.sg <= 0) throw ArithmeticException("BigInteger: modulus not positive")
        var a = mod(m)
        var b = m
        var x0 = ONE
        var x1 = ZERO
        while (b.sg != 0) {
            val (qm, rm) = divMag(a.w, b.w)
            val q = BigInteger(1, qm)
            val r = BigInteger(1, rm)
            a = b; b = r
            val tx = x0.subtract(q.multiply(x1)); x0 = x1; x1 = tx
        }
        if (a != ONE) throw ArithmeticException("BigInteger not invertible.")
        return x0.mod(m)
    }

    /** Nejnižších 64 bitů dvojkového doplňku (jako Java). */
    fun toLong(): Long { val v = word(0) or (word(1) shl 32); return if (sg < 0) -v else v }

    /** Nejnižších 32 bitů dvojkového doplňku (jako Java). */
    fun toInt(): Int = toLong().toInt()

    /** Velikost big-endian bez znaménka a bez nul navíc (náhrada navíc, AtvInstall ji nepoužívá přes Javu). */
    fun toByteArrayUnsigned(): ByteArray {
        val n = (bitLength() + 7) / 8
        return ByteArray(n) { i -> (word((n - 1 - i) / 4) ushr (((n - 1 - i) % 4) * 8)).toByte() }
    }

    /** Dvojkový doplněk big-endian v nejmenší délce (jako Java; nula = jeden bajt 0). */
    fun toByteArray(): ByteArray {
        if (sg >= 0) {
            val u = toByteArrayUnsigned()
            return if (u.isEmpty() || u[0] < 0) byteArrayOf(0) + u else u
        }
        // záporné: −x = ~(x − 1)
        val mag = BigInteger(1, w).subtract(ONE).toByteArrayUnsigned()
        val inv = if (mag.isEmpty() || mag[0] < 0) byteArrayOf(0) + mag else mag
        return ByteArray(inv.size) { (inv[it].toInt().inv()).toByte() }
    }

    override fun compareTo(other: BigInteger): Int {
        if (sg != other.sg) return sg.compareTo(other.sg)
        val c = cmpMag(w, other.w)
        return if (sg < 0) -c else c
    }

    override fun equals(other: Any?): Boolean = other is BigInteger && compareTo(other) == 0
    override fun hashCode(): Int = w.contentHashCode() * 31 + sg

    fun toString(radix: Int): String {
        if (w.isEmpty()) return "0"
        val sb = StringBuilder()
        var x = BigInteger(1, w)
        val r = intArrayOf(radix)
        while (x.sg > 0) {
            val (q, rem) = divMag(x.w, r)
            sb.append((if (rem.isEmpty()) 0 else rem[0]).digitToChar(radix).lowercaseChar())
            x = BigInteger(1, q)
        }
        if (sg < 0) sb.append('-')
        return sb.reverse().toString()
    }

    override fun toString(): String = toString(10)
}
