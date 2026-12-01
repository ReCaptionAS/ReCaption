package cz.recaption.core

/**
 * Peníze (hotovost / banka) přes celou hru, i na mapě: jen číslo a měna, nikdy se nemá číst ani překládat. Místo je jen
 * v profilu hry ([GameAreas.money]); hra bez něj peníze nemá.
 */
object MoneyHud {
    fun reserved(left: Float, top: Float, area: MoneyArea): Boolean = left >= area.left && top <= area.bottom
}
