package cz.recaption.core

/**
 * Barvy jmen mluvčích v pruhu: každá postava má svou, aby se v rozhovoru dalo poznat, kdo mluví.
 *
 * Stejné jméno má po celou dobu čtení stejnou barvu ("MIRA" i "Mira" jsou jedna postava).
 * První mluvčí dostane žlutou jako dřív; další barva se vybere podle jména (pořád stejně),
 * ale tak, aby se nepotkala s barvou nikoho z posledních mluvčích. Všechny barvy jsou světlé,
 * dobře čitelné na černém pruhu, a liší se od bílého textu i šedého originálu.
 */
class SpeakerColors(
    /**
     * Pevné barvy postav z profilu hry ([GameProfile.colorsByKey]: zjednodušené jméno i přezdívky → barva), jako
     * ve hře (např. jedna postava žlutě, druhá tyrkysově). Ostatní postavy dostanou barvu z palety, jinou než tyto.
     */
    private val preset: Map<String, Int> = emptyMap(),
) {

    companion object {
        /** Žlutá (dosavadní barva jmen), modrá, zelená, růžová, fialová, oranžová, tyrkysová.
         * Růžová (1.0.3, hlášení 8JJX-5P5Q): odstín #F59A9A byl spíš lososový, skutečná růžová barva úkolu ve hře
         * je sytější, blíž purpurové – změřeno ze snímku na ~#F981B1. */
        val PALETTE: IntArray = longArrayOf(
            0xFFF2C14E, 0xFF7FC8F8, 0xFF8EDB8A, 0xFFF981B1, 0xFFC7A6F7, 0xFFF5A55A, 0xFF6FE0D2,
        ).map { it.toInt() }.toIntArray()

        private const val MAX_NAMES = 200

        /** Jméno sjednocené pro porovnání (velikost písmen, diakritika, interpunkce). */
        fun key(name: String): String = TextLogic.simplify(name)

        /** Barva jako "#RRGGBB" (pro televizi LG). */
        fun hex(color: Int): String = String.format("#%06X", color and 0xFFFFFF)

        /** Do téhle vzdálenosti ([distance]) jsou dvě barvy ve hře „ta samá“ (dvě postavy stejnou barvou) – nechají se. */
        const val SAME = 14.0
        /** Pod touhle vzdáleností jsou dvě různé barvy na černém pruhu k nerozeznání – ta pohyblivá se odsune ([separate]). */
        const val MIN_DIST = 50.0

        /** Vzdálenost barev (RGB, zelená vážená víc – oko ji rozliší nejlépe). */
        fun distance(a: Int, b: Int): Double {
            val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
            val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
            val db = (a and 0xFF) - (b and 0xFF)
            return Math.sqrt(2.0 * dr * dr + 4.0 * dg * dg + 3.0 * db * db) / 3.0
        }

        /**
         * Barva [c] odsunutá od blízkých barev jiných postav [others] (od 1.4.2, přání majitele – hlášení JZ4D-6KNR: jedna postava
         * je ve hře broskvová #F2C472, jiná žlutá #F2C14E; v pruhu vypadaly stejně). Ve hře „ta samá“ barva ([SAME]) zůstává;
         * blízká, ale jiná ([MIN_DIST]) se posune ve směru od té druhé, až je rozdíl vidět. Výsledek zůstává světlý.
         */
        fun separate(c: Int, others: Collection<Int>): Int {
            var r = ((c shr 16) and 0xFF).toDouble(); var g = ((c shr 8) and 0xFF).toDouble(); var b = (c and 0xFF).toDouble()
            repeat(3) {
                val cur = (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
                val o = others.filter { val d = distance(cur, it); d > SAME && d < MIN_DIST }.minByOrNull { distance(cur, it) } ?: return cur
                val d = distance(cur, o).coerceAtLeast(1.0)
                val k = (MIN_DIST - d) / d + 0.05
                r = (r + (r - ((o shr 16) and 0xFF)) * k).coerceIn(90.0, 255.0)
                g = (g + (g - ((o shr 8) and 0xFF)) * k).coerceIn(90.0, 255.0)
                b = (b + (b - (o and 0xFF)) * k).coerceIn(90.0, 255.0)
            }
            return (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
        }
    }

    // v pořadí, jak naposledy mluvili (nejnovější na konci)
    private val known = LinkedHashMap<String, Int>(16, 0.75f, true)

    @Synchronized fun colorOf(name: String): Int {
        val k = key(name)
        if (k.isEmpty()) return PALETTE[0]
        // pevná (naučená nebo z profilu) barva blízká barvě JINÉ postavy se odsune; barvy palety zůstávají (kotvy),
        // posouvá se ta druhá (od 1.4.2, hlášení JZ4D-6KNR)
        (learnedColors[k] ?: preset[k])?.let { fixed -> return distinct(k, fixed) }
        known[k]?.let { return it }
        // paleta bez barev, které mají postavy z profilu hry (ať se nepletou)
        val palette = PALETTE.filter { it !in preset.values }.ifEmpty { PALETTE.toList() }
        val recent = known.values.toList().takeLast(palette.size - 1).toSet()
        val start = if (known.isEmpty()) 0 else Math.floorMod(k.hashCode(), palette.size)
        var color = palette[start]
        for (i in palette.indices) {
            val c = palette[(start + i) % palette.size]
            if (c !in recent) { color = c; break }
        }
        known[k] = color
        if (known.size > MAX_NAMES) known.remove(known.keys.first())
        return color
    }

    /** Pevná barva [c] postavy [k] odsunutá od pevných barev ostatních postav ([separate]); barva z palety se nehýbe. */
    private fun distinct(k: String, c: Int): Int {
        if (c in PALETTE) return c
        val others = (preset.keys + learnedColors.keys).filter { it != k }.mapNotNull { learnedColors[it] ?: preset[it] }
            .filter { it != c }.toSet()
        // ze dvou pohyblivých barev se hýbe jen jedna (ta s „větším“ jménem), ať se neodtlačují obě
        val anchors = others.filter { o -> o in PALETTE || (preset.keys + learnedColors.keys).any { n -> n != k && n < k && (learnedColors[n] ?: preset[n]) == o } }
        return separate(c, anchors)
    }

    /** Barvy naučené z obrazu hry – mají přednost i před profilem (hra po aktualizaci mohla barvy změnit). */
    private val learnedColors = HashMap<String, Int>()

    /** Barva naučená z obrazu hry (≥ 2 shody) – nahradí přidělenou i barvu z profilu hry. */
    @Synchronized fun learn(name: String, color: Int) {
        val k = key(name)
        if (k.isEmpty()) return
        learnedColors[k] = color
        known[k] = color
    }

    /** Barvy všech mluvčích v pruhu (jméno → barva). */
    fun colorsFor(segments: List<Segment>): Map<String, Int> =
        segments.mapNotNull { it.speaker }.distinct().associateWith { colorOf(it) }
}
