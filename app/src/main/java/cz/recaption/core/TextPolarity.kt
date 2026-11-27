package cz.recaption.core

/**
 * Tmavé písmo na světlém pozadí – text z telefonu ve hře: bubliny zpráv, seznam SMS, „Fleeca, Laguna Lane“),
 * ne titulek (titulky jsou bílé). Dávka 3WMD-6WFC (22. 11. 2026): spodek displeje telefonu zasahoval do oblasti čtení
 * a 65 ze 74 „titulků“ byl text z telefonu. Od 0.97.94, jen u her, jejichž titulky jsou bílé (zatím.
 */
object TextPolarity {
    /**
     * [gray] = jasy bodů v rámečku řádku (0–255). Titulek má vždy bílé písmo (90. percentil 240+ i na snímcích
     * zmenšených do JPEG), text telefonu ne: světlé pozadí (medián ≥ 100), nic bílého (90. percentil < 220) a nic
     * výrazně světlejšího než pozadí (90. percentil nejvýš o 40 nad mediánem). Na snímku 0035 dávky: bublina
     * „Been busy handyman?“ 10/50/90 % = 126/142/146 (písmo v JPEG rozmazané), titulky 13/28/244 a 9/27/240.
     */
    fun darkOnLight(gray: IntArray): Boolean {
        if (gray.size < 20) return false
        val s = gray.sortedArray()
        val med = s[s.size / 2]
        val p90 = s[(s.size * 9) / 10]
        if (med >= 100 && p90 < 220 && p90 - med <= 40) return true
        // bílá bublina / karta za denního světla (hlášení PDDJ-V277: 10/50/90 % = 131/245/252, spodní řádky bublin
        // se ukazovaly jako titulky): pozadí skoro bílé a nejjasnější, písmo výrazně tmavší. Bílé písmo na světlé
        // scéně má 90. percentil zřetelně nad pozadím, titulky s tmavým podkladem mají medián nízko.
        val p10 = s[s.size / 10]
        return med >= 180 && p90 - med <= 15 && med - p10 >= 60
    }
}
