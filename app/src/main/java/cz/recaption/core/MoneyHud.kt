package cz.recaption.core

/**
 * Peníze (hotovost / banka) vpravo nahoře přes celou hru, i na mapě: jen číslo a měna, nikdy se nemá číst ani překládat.
 * Výřez je vysoko nahoře a jen po pravé straně, ať do něj nezasáhne telefon ve hře. Místo pro konkrétní hru je v profilu
 * ([GameAreas.money]); tady výchozí.
 */
object MoneyHud {
    const val ZONE_LEFT = 0.75f
    const val ZONE_BOTTOM = 0.14f
    fun reserved(left: Float, top: Float, area: MoneyArea = MoneyArea()): Boolean = left >= area.left && top <= area.bottom
}
