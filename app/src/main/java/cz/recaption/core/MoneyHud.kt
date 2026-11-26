package cz.recaption.core

/**
 * Peníze (hotovost / banka) vpravo nahoře přes celou hru, i na mapě (zatím – tester hlásil, že se mu
 * přeložilo „$2,320“ / „$460“ na mapě, 25. 11. 2026): jen číslo a měna, nikdy se nemá číst ani překládat.
 * Výřez je vysoko nahoře a jen po pravé straně, mimo pás telefonu ve hře ([PhoneSpot] u začíná až
 * od 0,15 výšky), ať se tam telefon nikdy neschová.
 */
object MoneyHud {
    const val ZONE_LEFT = 0.75f
    const val ZONE_BOTTOM = 0.14f
    fun reserved(left: Float, top: Float): Boolean = left >= ZONE_LEFT && top <= ZONE_BOTTOM
}
