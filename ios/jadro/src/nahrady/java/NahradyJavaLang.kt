// Náhrada java.lang.Long (jen statické pomůcky pro čísla bez znaménka, které používá core/rp).
// Pozor: v tomto souboru „Long“ znamená tuto náhradu – Kotlinový typ se píše kotlin.Long.
@file:Suppress("PackageDirectoryMismatch")
package java.lang

// internal: jinak se zveřejní do Objective-C jako „JadroLong“ a srazí se s vestavěným typem čísel (build 29. 11. 2026 spadl na „symbol multiply defined“)
internal object Long {
    fun parseUnsignedLong(s: String, radix: Int): kotlin.Long = s.toULong(radix).toLong()
    fun divideUnsigned(a: kotlin.Long, b: kotlin.Long): kotlin.Long = (a.toULong() / b.toULong()).toLong()
    fun remainderUnsigned(a: kotlin.Long, b: kotlin.Long): kotlin.Long = (a.toULong() % b.toULong()).toLong()
    fun compareUnsigned(a: kotlin.Long, b: kotlin.Long): Int = a.toULong().compareTo(b.toULong())
}
