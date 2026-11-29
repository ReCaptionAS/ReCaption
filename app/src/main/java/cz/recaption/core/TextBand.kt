package cz.recaption.core

/**
 * Rychlejší čtení: v šedém výřezu oblasti titulků najde pás s řádky textu
 * (světlé písmo s ostrou hranou proti tmavšímu okolí). Rozpoznání textu pak čte
 * jen ten pás. Když se nic nenajde nebo by pás pokryl skoro celý výřez, vrací null
 * a čte se celý výřez.
 */
object TextBand {
    /** Jas, nad kterým je bod „světlý“. */
    const val BRIGHT = 150

    /** O kolik musí být bod světlejší než soused o dva sloupce vedle, aby byl „ostrý“. */
    const val EDGE = 45

    /** Polootevřený obdélník: sloupce left ≤ x < right, řádky top ≤ y < bottom. */
    data class Band(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /** [luma] = jas po řádcích (`luma[y*w + x]`), může být delší než w*h. */
    fun find(luma: IntArray, w: Int, h: Int): Band? {
        if (w < 8 || h < 4 || luma.size < w * h) return null
        val need = maxOf(3, w / 400)
        var minX = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var first = -1
        var last = -1
        for (y in 0 until h) {
            val row = y * w
            var count = 0
            var x = 2
            while (x < w - 2) {
                val v = luma[row + x]
                if (v > BRIGHT && (v - luma[row + x - 2] > EDGE || v - luma[row + x + 2] > EDGE)) {
                    count++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                }
                x += 2
            }
            if (count >= need) {
                if (first < 0) first = y
                last = y
            }
        }
        if (first < 0 || maxX < minX) return null
        val n = last - first + 1
        val pad = maxOf(12, (n * 0.6f).toInt())
        val left = maxOf(0, minX - pad)
        val top = maxOf(0, first - pad)
        val right = minOf(w, maxX + pad + 1)
        val bottom = minOf(h, last + pad + 1)
        val area = (right - left).toLong() * (bottom - top)
        if (area > w.toLong() * h * 0.8) return null
        return Band(left, top, right, bottom)
    }
}
