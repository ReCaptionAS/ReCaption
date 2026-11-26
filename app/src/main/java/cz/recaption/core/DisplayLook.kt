package cz.recaption.core

/**
 * Čtecí protějšek [TvLook.json] – vzhled a poloha pruhu pro zařízení v roli „jen displej“
 * (1.3.2, [DisplayClient], `android-tv-jako-displej.md`). Stejné pole `vzhled` zprávy `ukaz`
 * ([TvSender]), jaké dostává i televize LG/Samsung (`app.js`, `vzhledPruhu`) – [topLeft] dělá
 * v Kotlinu totéž, co ta funkce v JavaScriptu.
 *
 * V1 (jen pruh s titulky): `misto` (pevné místo pro menu hry) a `original` (anglický originál)
 * se čtou, ale nekreslí se – zobrazovač v první verzi umí jen samotný pruh s překladem.
 */
data class DisplayLook(
    val opacityPercent: Int = 100,
    val fontPx: Int = 50,
    val color: Int = -1,           // ARGB (bílá), [SpeakerColors.hex] formát #RRGGBB bez alfy
    val bold: Boolean = false,
    val pad: Int = 1,
    val poloha: String = "nad",    // "pres" | "tesne" | "nad" | "stred" | "misto"
    val stred: Float = 0.08f,
    val sirka: Float = 0.84f,
    val cteniTop: Float = 0.74f,
    val cteniBottom: Float = 0.98f,
    val textBox: FloatArray? = null,   // [nahoře, dole, vlevo?, vpravo?] – 0..1
    val kryt: Boolean = false,
) {
    companion object {
        fun parse(json: String): DisplayLook? = MiniJson.obj(json)?.let { parse(it) }

        @Suppress("UNCHECKED_CAST")
        fun parse(m: Map<String, Any?>): DisplayLook {
            fun num(k: String): Double? = (m[k] as? Number)?.toDouble()
            fun arr(k: String): List<Double>? = (m[k] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() }
            val cteni = arr("cteni")
            val text = arr("text")?.takeIf { it.size >= 2 && it[1] > it[0] }
            val color = (m["barva"] as? String)?.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) }
                ?.let { (0xFF shl 24) or it.substring(1).toInt(16) } ?: -1
            return DisplayLook(
                opacityPercent = num("pozadi")?.toInt()?.coerceIn(0, 100) ?: 100,
                fontPx = num("pismo")?.toInt()?.coerceIn(16, 120) ?: 50,
                color = color,
                bold = m["tucne"] == true,
                pad = num("okraj")?.toInt()?.coerceIn(0, 3) ?: 1,
                poloha = (m["poloha"] as? String) ?: "nad",
                stred = num("stred")?.toFloat()?.coerceIn(0f, 1f) ?: 0.08f,
                sirka = num("sirka")?.toFloat()?.coerceIn(0.2f, 1f) ?: 0.84f,
                cteniTop = cteni?.getOrNull(0)?.toFloat()?.coerceIn(0f, 1f) ?: 0.74f,
                cteniBottom = cteni?.getOrNull(1)?.toFloat()?.coerceIn(0f, 1f) ?: 0.98f,
                textBox = text?.map { it.toFloat() }?.toFloatArray(),
                kryt = m["kryt"] == true,
            )
        }
    }

    /** Okraj nad/pod textem jako zlomek výšky řádku (`app.js`, `x = [0.04,0.16,0.32,0.5][okraj]`). */
    val padFraction: Float get() = floatArrayOf(0.04f, 0.16f, 0.32f, 0.5f).getOrElse(pad) { 0.04f }

    /**
     * Výška pruhu (zlomek obrazu 0..1) pro polohu „pres“ – viz `app.js` řádky 531–540. Jiné polohy
     * nechávají výšku na obsahu textu (vrací null = žádný požadavek na minimální výšku).
     */
    fun minHeightFraction(): Float? {
        if (poloha != "pres") return null
        if (textBox != null && kryt) return (textBox[1] - textBox[0]).coerceIn(0.02f, 0.33f)
        val x = textBox?.let { it[1] - it[0] } ?: (cteniBottom - cteniTop)
        return (x + 0.024f).coerceIn(0.02f, 1f).coerceAtMost(0.25f)
    }

    /**
     * Levý horní rok pruhu (zlomky obrazu 0..1), podle naměřené šířky/výšky obsahu (`app.js`, řádky 548–581).
     * [measuredW]/[measuredH] = skutečná šířka/výška nakresleného textu (zlomek obrazu) – Android změří
     * stejně jako prohlížeč `getBoundingClientRect` po vložení textu.
     */
    fun topLeft(measuredW: Float, measuredH: Float): Pair<Float, Float> {
        val h = measuredH
        val top: Float = when {
            poloha == "pres" -> {
                val mid = if (textBox != null) (textBox[0] + textBox[1]) / 2f else (cteniTop + cteniBottom) / 2f
                (mid - h / 2f).coerceIn(0f, (1f - h).coerceAtLeast(0f))
            }
            poloha == "tesne" && textBox != null -> (textBox[0] - 0.006f - h).coerceAtLeast(0f)
            poloha == "stred" -> mimoCteni(stred - h / 2f, h)
            textBox != null && cteniBottom - cteniTop > 0.6f -> (textBox[0] - 0.006f - h).coerceAtLeast(0f)
            else -> mimoCteni(cteniTop - 0.006f - h, h)
        }
        val stredX = if (poloha == "pres" && textBox != null && textBox.size >= 4 && textBox[3] > textBox[2])
            (textBox[2] + textBox[3]) / 2f else 0.5f
        val left = (stredX - measuredW / 2f).coerceIn(0f, (1f - measuredW).coerceAtLeast(0f))
        return left to top
    }

    /** Mimo oblast čtení (`app.js`, `mimoCteni`) – posune pruh nad/pod ni, když by ji zakrýval. */
    private fun mimoCteni(chciIn: Float, h: Float): Float {
        var chci = chciIn
        val mezera = 0.006f
        if (chci + h > cteniTop - mezera && chci < cteniBottom + mezera) {
            val nad = cteniTop - mezera - h
            val pod = cteniBottom + mezera
            chci = if (nad >= 0f && (chci + h / 2f <= (cteniTop + cteniBottom) / 2f || pod + h > 1f)) nad
            else if (pod + h <= 1f) pod
            else nad.coerceAtLeast(0f)
        }
        return chci.coerceIn(0f, (1f - h).coerceAtLeast(0f))
    }
}
