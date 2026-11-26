// Náhrada java.math.BigInteger pro Kotlin na iPhonu – jen nezáporná čísla a jen to, co potřebuje core/AtvInstall.kt
// (veřejný klíč ADB: bitLength, posuny, zbytek po dělení, odčítání, inverze modulo malé číslo). Pomalé, ale stačí
// na jeden klíč RSA 2048 (2^4096 mod n = dělení posouváním a odčítáním).
@file:Suppress("PackageDirectoryMismatch")
package java.math

/** Nezáporné celé číslo: slova po 32 bitech od nejnižšího, bez nul navíc nahoře. */
class BigInteger private constructor(words: IntArray) : Comparable<BigInteger> {
    private val w: IntArray = trim(words)

    /** Číslo z textu v soustavě [radix] (2–36), jen nezáporné. */
    constructor(text: String, radix: Int) : this(parse(text, radix))

    companion object {
        val ZERO = BigInteger(IntArray(0))
        val ONE = BigInteger(intArrayOf(1))
        val TWO = BigInteger(intArrayOf(2))

        fun valueOf(v: Long): BigInteger {
            if (v < 0) throw ArithmeticException("záporná čísla náhrada neumí")
            return BigInteger(intArrayOf(v.toInt(), (v ushr 32).toInt()))
        }

        private fun trim(a: IntArray): IntArray {
            var n = a.size
            while (n > 0 && a[n - 1] == 0) n--
            return if (n == a.size) a else a.copyOf(n)
        }

        private fun parse(text: String, radix: Int): IntArray {
            require(radix in 2..36)
            val t = text.trim()
            require(t.isNotEmpty() && !t.startsWith("-")) { "číslo" }
            var r = IntArray(0)
            for (c in t) {
                val d = c.digitToIntOrNull(radix) ?: throw NumberFormatException(text)
                r = mulAdd(r, radix, d)
            }
            return r
        }

        private fun mulAdd(a: IntArray, m: Int, add: Int): IntArray {
            val out = IntArray(a.size + 1)
            var carry = add.toLong() and 0xffffffffL
            for (i in a.indices) {
                val v = (a[i].toLong() and 0xffffffffL) * m + carry
                out[i] = v.toInt()
                carry = v ushr 32
            }
            out[a.size] = carry.toInt()
            return out
        }
    }

    private fun word(i: Int): Long = if (i < w.size) w[i].toLong() and 0xffffffffL else 0L

    fun signum(): Int = if (w.isEmpty()) 0 else 1

    fun bitLength(): Int = if (w.isEmpty()) 0 else (w.size - 1) * 32 + (32 - w[w.size - 1].countLeadingZeroBits())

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
        return BigInteger(out)
    }

    fun shiftRight(n: Int): BigInteger {
        if (n < 0) return shiftLeft(-n)
        if (n == 0) return this
        val ws = n / 32
        val bs = n % 32
        if (ws >= w.size) return ZERO
        val out = IntArray(w.size - ws)
        for (i in out.indices) {
            val v = (word(i + ws) ushr bs) or ((word(i + ws + 1) shl (32 - bs)) and if (bs == 0) 0L else 0xffffffffL)
            out[i] = v.toInt()
        }
        return BigInteger(out)
    }

    fun add(o: BigInteger): BigInteger {
        val n = maxOf(w.size, o.w.size)
        val out = IntArray(n + 1)
        var carry = 0L
        for (i in 0 until n) {
            val v = word(i) + o.word(i) + carry
            out[i] = v.toInt()
            carry = v ushr 32
        }
        out[n] = carry.toInt()
        return BigInteger(out)
    }

    /** Jen když výsledek není záporný (jinak ArithmeticException). */
    fun subtract(o: BigInteger): BigInteger {
        if (this < o) throw ArithmeticException("záporný výsledek náhrada neumí")
        val out = IntArray(w.size)
        var borrow = 0L
        for (i in w.indices) {
            var v = word(i) - o.word(i) - borrow
            borrow = if (v < 0) { v += 1L shl 32; 1L } else 0L
            out[i] = v.toInt()
        }
        return BigInteger(out)
    }

    /** Zbytek po dělení [m] (m > 0): posouváním a odčítáním po bitech. */
    fun mod(m: BigInteger): BigInteger {
        if (m.signum() <= 0) throw ArithmeticException("modul musí být kladný")
        if (this < m) return this
        if (m.bitLength() <= 31) {
            // rychlá cesta pro malé moduly
            val d = m.word(0)
            var r = 0L
            for (i in w.indices.reversed()) r = ((r shl 32) or word(i)) % d
            return valueOf(r)
        }
        var r = ZERO
        for (bit in bitLength() - 1 downTo 0) {
            r = r.shiftLeft(1)
            if (testBit(bit)) r = r.add(ONE)
            if (r >= m) r = r.subtract(m)
        }
        return r
    }

    /** Inverze modulo [m]; náhrada umí jen m < 2^62 (core ji potřebuje modulo 2^32). */
    fun modInverse(m: BigInteger): BigInteger {
        if (m.signum() <= 0 || m.bitLength() > 62) throw ArithmeticException("modul mimo rozsah náhrady")
        val mm = m.toLong()
        var a = mod(m).toLong()
        var b = mm
        var x0 = 1L
        var x1 = 0L
        while (b != 0L) {
            val q = a / b
            val t = a - q * b; a = b; b = t
            val tx = x0 - q * x1; x0 = x1; x1 = tx
        }
        if (a != 1L) throw ArithmeticException("BigInteger not invertible.")
        return valueOf(((x0 % mm) + mm) % mm)
    }

    /** Nejnižších 64 bitů (jako Java). */
    fun toLong(): Long = word(0) or (word(1) shl 32)

    /** Nejnižších 32 bitů (jako Java). */
    fun toInt(): Int = word(0).toInt()

    fun toByteArrayUnsigned(): ByteArray {
        val n = (bitLength() + 7) / 8
        return ByteArray(n) { i -> (word((n - 1 - i) / 4) ushr (((n - 1 - i) % 4) * 8)).toByte() }
    }

    override fun compareTo(other: BigInteger): Int {
        if (w.size != other.w.size) return w.size.compareTo(other.w.size)
        for (i in w.indices.reversed()) {
            val c = word(i).compareTo(other.word(i))
            if (c != 0) return c
        }
        return 0
    }

    override fun equals(other: Any?): Boolean = other is BigInteger && compareTo(other) == 0
    override fun hashCode(): Int = w.contentHashCode()

    fun toString(radix: Int): String {
        if (w.isEmpty()) return "0"
        val sb = StringBuilder()
        var x = this
        val r = valueOf(radix.toLong())
        while (x.signum() > 0) {
            val d = x.mod(r).toInt()
            sb.append(d.digitToChar(radix).lowercaseChar())
            x = x.divSmall(radix)
        }
        return sb.reverse().toString()
    }

    private fun divSmall(d: Int): BigInteger {
        val out = IntArray(w.size)
        var r = 0L
        for (i in w.indices.reversed()) {
            val cur = (r shl 32) or word(i)
            out[i] = (cur / d).toInt()
            r = cur % d
        }
        return BigInteger(out)
    }

    override fun toString(): String = toString(10)
}
