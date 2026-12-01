// Paměť překladů offline překladače iPhonu – jako `cache` v TranslatorService na Androidu (core/TranslationCache):
// stejný text se podruhé nepřekládá (hned a vždy stejně), uložená v souboru pro každou dvojici jazyků zvlášť
// (Swift: OfflinePreklad, soubor `preklady_<zdroj>-<cíl>.tsv` v Documents). Jen výsledky překladače Applu (vstup je
// text po slovníku hry se značkami jmen) – DeepL ani hotové překlady hry se sem nemíchají.
package cz.recaption.ios

import cz.recaption.core.TranslationCache

class PametPrekladu {
    private val c = TranslationCache()

    /** Uložený překlad textu, null = není. */
    fun najdi(text: String): String? = c.get(text)

    /** Zapamatuje překlad (prázdný se nepamatuje). */
    fun uloz(text: String, preklad: String) = c.put(text, preklad)

    /** Kolik nových záznamů od posledního uložení. */
    fun zmen(): Int = c.dirty

    fun pocet(): Int = c.size()

    /** Text k uložení do souboru (vynuluje [zmen]). */
    fun vypis(): String = c.dump()

    fun nacti(data: String) = c.load(data)
}
