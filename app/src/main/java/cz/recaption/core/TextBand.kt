package cz.recaption.core

/**
 * Pás s textem v oblasti titulků – podklad pro volbu „Rychlejší čtení“.
 *
 * Ze šedého výřezu oblasti titulků (jas 0–255, řádky za sebou) najde obdélník, ve kterém leží řádky
 * textu: světlé písmo s ostrou hranou vůči tmavšímu okolí. Rozpoznání textu (OCR) pak čte jen tento
 * pás místo celé oblasti, což čtení zrychlí. Když se text nenajde nebo by pás zabral skoro celý výřez,
 * vrací `null` a čte se celá oblast jako bez volby.
 */
object TextBand {
    /** Bod musí být světlejší než tato hodnota, aby se počítal jako písmo. */
    const val BRIGHT = 150

    /** O kolik musí být bod světlejší než soused o dva sloupce vedle (ostrá hrana písma). */
    const val EDGE = 45

    /** Nalezený pás; sloupce `left ≤ x < right`, řádky `top ≤ y < bottom`. */
    data class Band(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /** Nejmenší rozměry výřezu, se kterými má hledání smysl. */
    private const val MIN_W = 8
    private const val MIN_H = 4

    /** Vzdálenost souseda, se kterým se porovnává hrana (a krok mezi zkoumanými sloupci). */
    private const val STEP = 2

    /** Pás větší než tento podíl výřezu se nevyplatí – čte se celý výřez. */
    private const val MAX_SHARE = 0.8

    fun find(luma: IntArray, w: Int, h: Int): Band? {
        if (w < MIN_W || h < MIN_H || luma.size < w * h) return null

        val need = maxOf(3, w / 400)
        var firstRow = -1
        var lastRow = -1
        var minX = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE

        for (y in 0 until h) {
            val row = y * w
            var hits = 0
            var x = STEP
            while (x < w - STEP) {
                if (sharpBright(luma, row + x)) {
                    hits++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                }
                x += STEP
            }
            if (hits >= need) {
                if (firstRow < 0) firstRow = y
                lastRow = y
            }
        }
        if (firstRow < 0 || maxX < minX) return null

        // Okraj kolem textu: aspoň 12 bodů, u vyššího textu 60 % jeho výšky.
        val rows = lastRow - firstRow + 1
        val pad = maxOf(12, rows * 3 / 5)

        val band = Band(
            left = maxOf(0, minX - pad),
            top = maxOf(0, firstRow - pad),
            right = minOf(w, maxX + pad + 1),
            bottom = minOf(h, lastRow + pad + 1),
        )
        val area = band.width.toLong() * band.height
        if (area > w.toLong() * h * MAX_SHARE) return null
        return band
    }

    /** Světlý bod, který má aspoň z jedné strany (o dva sloupce vedle) výrazně tmavší okolí. */
    private fun sharpBright(luma: IntArray, i: Int): Boolean {
        val v = luma[i]
        if (v <= BRIGHT) return false
        return v - luma[i - STEP] > EDGE || v - luma[i + STEP] > EDGE
    }
}
