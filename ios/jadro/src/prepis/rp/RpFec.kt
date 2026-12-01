// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** GF(2^8) s polynomem 0x11D a Cauchyho Reed-Solomon pro jednotky obrazu (díl 4, § 4). */
object RpFec {
    private val EXP = IntArray(510)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x; LOG[x] = i
            x = x shl 1
            if (x > 0xFF) x = x xor 0x11D
        }
        for (i in 255 until 510) EXP[i] = EXP[i - 255]
    }

    fun exp(i: Int): Int = EXP[i % 255]

    fun mul(a: Int, b: Int): Int = if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    fun inv(a: Int): Int { require(a != 0); return EXP[(255 - LOG[a]) % 255] }

    /** C[r][j] = 1 / (r xor (m + j)); null, když k + m > 256. */
    fun matrix(k: Int, m: Int): Array<IntArray>? {
        if (k + m > 256 || k < 0 || m < 1) return null
        return Array(m) { r -> IntArray(k) { j -> inv(r xor (m + j)) } }
    }

    /** Jen pro testy: m FEC jednotek z k plných zdrojových jednotek stejné délky. */
    fun encode(source: List<ByteArray>, m: Int): List<ByteArray> {
        val k = source.size
        val c = matrix(k, m)!!
        val u = source[0].size
        return List(m) { r ->
            ByteArray(u) { b ->
                var v = 0
                for (j in 0 until k) v = v xor mul(c[r][j], source[j][b].toInt() and 0xFF)
                v.toByte()
            }
        }
    }

    /** units: k + m míst (zdrojové, pak FEC), null = chybí. Doplní chybějící zdrojové na místě. false = nejde. */
    fun decode(units: Array<ByteArray?>, k: Int, m: Int, unitSize: Int): Boolean {
        if (k + m > 256 || units.size < k + m) return false
        val missingSrc = (0 until k).filter { units[it] == null }
        if (missingSrc.isEmpty()) return true
        val present = (0 until k + m).filter { units[it] != null }
        if (present.size < k) return false
        val c = matrix(k, m) ?: return false
        val rows = present.take(k)
        // A = vybrané řádky generující matice, inverze Gaussovou eliminací
        val a = Array(k) { t -> val i = rows[t]; IntArray(k) { j -> if (i < k) (if (i == j) 1 else 0) else c[i - k][j] } }
        val invM = Array(k) { i -> IntArray(k) { j -> if (i == j) 1 else 0 } }
        for (col in 0 until k) {
            var piv = col
            while (piv < k && a[piv][col] == 0) piv++
            if (piv == k) return false
            if (piv != col) {
                val t1 = a[piv]; a[piv] = a[col]; a[col] = t1
                val t2 = invM[piv]; invM[piv] = invM[col]; invM[col] = t2
            }
            val ip = inv(a[col][col])
            for (j in 0 until k) { a[col][j] = mul(a[col][j], ip); invM[col][j] = mul(invM[col][j], ip) }
            for (r in 0 until k) {
                if (r == col || a[r][col] == 0) continue
                val f = a[r][col]
                for (j in 0 until k) { a[r][j] = a[r][j] xor mul(f, a[col][j]); invM[r][j] = invM[r][j] xor mul(f, invM[col][j]) }
            }
        }
        val sel = rows.map { units[it]!! }
        for (j in missingSrc) {
            val out = ByteArray(unitSize)
            val coef = invM[j]
            for (t in 0 until k) {
                val f = coef[t]
                if (f == 0) continue
                val s = sel[t]
                for (b in 0 until unitSize) out[b] = (out[b].toInt() xor mul(f, s[b].toInt() and 0xFF)).toByte()
            }
            units[j] = out
        }
        return true
    }
}
