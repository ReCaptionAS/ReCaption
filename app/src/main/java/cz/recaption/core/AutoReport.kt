package cz.recaption.core

/**
 * Appka sama pošle hlášení vývojáři u vybraných chyb, kde by jinak tester musel vědět, že má stisknout
 * „Poslat vývojáři“ (přání majitele 25. 11. 2026, po hlášení testera XB44-3PKC). Jen rozhodnutí kdy (čistá
 * funkce, testy [AutoReportTest]) – samo odeslání dělá `AutoReportSender` (Android, bez Androidu zbytečný).
 *
 * Vypínatelné (⚙ → Experimentální → Ladění a hlášení, `Prefs.autoReport`), ale výchozí **zapnuto**
 * (výjimka ze zásady „nové chování výchozí vypnuto“ – přání majitele 25. 11. 2026, potřebuje ty chyby
 * vidět hned). Posílá se jen „hlášení“ (bez dávky snímků), ať je to malé a rychlé; pozná se podle
 * hlavičky [cz.recaption.ReportSender] / pole `auto` + `duvod` v `info.json`.
 */
object AutoReport {
    /** Opakované krátké výpadky spojení s PS5 (`Ps5.flapping`), appka spojení obnovila sama. */
    const val REASON_FLAPPING = "flapping"
    /** Zaseknuté rozpoznání textu (`TranslatorService.OCR_TIMEOUT_MS`), opakovaně za jeden běh. */
    const val REASON_OCRHANG = "ocrhang"
    /** Appka od posledního spuštění spadla (`CrashLog`). */
    const val REASON_CRASH = "pad"

    /** Než se smí poslat další automatické hlášení (jakýmkoli důvodem) – ať appka nehlásí pořád dokola. */
    const val COOLDOWN_ANY_MS = 24 * 3600_000L
    /** Než se smí poslat další automatické hlášení se stejným důvodem (navíc k [COOLDOWN_ANY_MS]). */
    const val COOLDOWN_REASON_MS = 7 * 24 * 3600_000L

    /**
     * Smí appka teď poslat automatické hlášení s důvodem [reason]? [lastAny] = kdy byl poslední (jakýkoli
     * důvod), [lastReason] = kdy byl poslední se stejným důvodem; obojí 0 = nikdy.
     */
    fun allowed(now: Long, lastAny: Long, lastReason: Long): Boolean =
        now - lastAny >= COOLDOWN_ANY_MS && now - lastReason >= COOLDOWN_REASON_MS
}
