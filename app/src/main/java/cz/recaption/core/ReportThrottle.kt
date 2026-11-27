package cz.recaption.core

/**
 * Pojistka proti zahlcení schránky ručními hlášeními (od 1.4-rc22, přání majitele – tlačítko „Poslat hlášení“ na Domů):
 * nejvýš [MAX_PER_DAY] odeslání bez snímků za 24 h (dávka snímků bez limitu) a aspoň [MIN_GAP_MS] mezi nimi. Odeslání nad limit se navenek tváří jako
 * odeslané (průběh, pak kód naposledy skutečně odeslaného hlášení), ale na server nic nejde – ať testeři opakovaným
 * mačkáním nezahltí schránku ani bezplatný plán. Automatická hlášení mají vlastní odstup ([AutoReport]).
 * Historie = časy odeslání (ms) oddělené čárkou, uložené v aplikaci.
 */
object ReportThrottle {
    const val MIN_GAP_MS = 3 * 60_000L
    const val MAX_PER_DAY = 6
    const val DAY_MS = 24 * 60 * 60_000L

    private fun times(history: String?, now: Long): List<Long> =
        history.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.filter { it in (now - DAY_MS)..now }

    /** Smí se teď skutečně odeslat? */
    fun allowed(history: String?, now: Long): Boolean {
        val t = times(history, now)
        if (t.size >= MAX_PER_DAY) return false
        return t.none { now - it < MIN_GAP_MS }
    }

    /** Historie po skutečném odeslání v čase [now] (starší než den se zahodí). */
    fun record(history: String?, now: Long): String = (times(history, now) + now).joinToString(",")
}
