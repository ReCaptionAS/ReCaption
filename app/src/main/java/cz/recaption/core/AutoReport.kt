package cz.recaption.core

/**
 * Appka sama pošle hlášení vývojáři u vybraných chyb, kde by jinak tester musel vědět, že má stisknout
 * „Poslat vývojáři“ (přání majitele 25. 11. 2026, po hlášení testera XB44-3PKC). Rozhodnutí kdy a co (čisté
 * funkce, testy [AutoReportTest]) – samo odeslání dělá `AutoReportSender` (Android) / `HlaseniModel` (iPhone).
 *
 * Vypínatelné (⚙ → Experimentální → Ladění a hlášení, `Prefs.autoReport`), ale výchozí **zapnuto**
 * (výjimka ze zásady „nové chování výchozí vypnuto“ – přání majitele 25. 11. 2026, potřebuje ty chyby
 * vidět hned). Pozná se podle hlavičky `X-ReCaption-Auto` / pole `auto` + `duvod` v `info.json`.
 *
 * **Jen technický otisk chyby (od 27. 11. 2026, přání majitele kvůli GDPR):** automatické hlášení není celé hlášení
 * jako „Poslat vývojáři“, ale [minimal] – druh chyby, verze aplikace a systému, model zařízení, typ TV, výpis
 * chyby a posledních [EVENT_LINES] technických řádků záznamu ([cleanLine]). Bez jmen konzole, TV a účtů, adres
 * v síti, titulků, hry a snímků. Popis pro hráče: `pomoc/soukromi.md` (#automaticke) – měň obojí najednou.
 */
object AutoReport {
    /** Opakované krátké výpadky spojení s PS5 (`Ps5.flapping`), appka spojení obnovila sama. */
    const val REASON_FLAPPING = "flapping"
    /** Zaseknuté rozpoznání textu (`TranslatorService.OCR_TIMEOUT_MS`), opakovaně za jeden běh. */
    const val REASON_OCRHANG = "ocrhang"
    /** Appka od posledního spuštění spadla (`CrashLog`, na iPhonu hlášení systému o pádu). */
    const val REASON_CRASH = "pad"
    /** Pád v nativní části (spojení s konzolí, chiaki-ng) – Java ho nezachytí, zjistí se po dalším spuštění od systému. */
    const val REASON_NATIVE = "pad-spojeni"
    /** Aplikace zamrzla („Aplikace neodpovídá“ / na iPhonu dlouhé zamrznutí), zjistí se po dalším spuštění. */
    const val REASON_ANR = "zamrznuti"

    /** Závažné chyby – mají vlastní, volnější odstup ([allowedSerious]), méně závažné dál nejvýš jednou za den. */
    val SERIOUS = setOf(REASON_CRASH, REASON_NATIVE, REASON_ANR)

    /** Než se smí poslat další méně závažné automatické hlášení (jakýmkoli důvodem) – ať appka nehlásí pořád dokola. */
    const val COOLDOWN_ANY_MS = 24 * 3600_000L
    /** Než se smí poslat další méně závažné automatické hlášení se stejným důvodem (navíc k [COOLDOWN_ANY_MS]). */
    const val COOLDOWN_REASON_MS = 7 * 24 * 3600_000L

    /**
     * Smí appka teď poslat méně závažné automatické hlášení s důvodem [reason]? [lastAny] = kdy byl poslední (jakýkoli
     * méně závažný důvod), [lastReason] = kdy byl poslední se stejným důvodem; obojí 0 = nikdy.
     */
    fun allowed(now: Long, lastAny: Long, lastReason: Long): Boolean =
        now - lastAny >= COOLDOWN_ANY_MS && now - lastReason >= COOLDOWN_REASON_MS

    /** Závažná chyba: aspoň tolik mezi dvěma hlášeními (pád hned po spuštění dokola nezahltí schránku). */
    const val SERIOUS_GAP_MS = 10 * 60_000L
    /** Závažná chyba: nejvýš tolik hlášení za 24 h. */
    const val SERIOUS_PER_DAY = 6
    /** Stejná závažná chyba (stejný [signature]) nejvýš jednou za tuto dobu – nová chyba projde hned. */
    const val SERIOUS_SAME_MS = 24 * 3600_000L
    private const val DAY_MS = 24 * 3600_000L

    /**
     * Smí appka teď poslat hlášení závažné chyby s otiskem [signature]? [history] = dřívější závažná hlášení
     * („čas|otisk“ oddělené čárkou, [addSerious]). Jiná chyba projde hned (s odstupem [SERIOUS_GAP_MS]),
     * stejná jen jednou za den, celkem nejvýš [SERIOUS_PER_DAY] za den.
     */
    fun allowedSerious(now: Long, history: String, signature: String): Boolean {
        val h = parseSerious(history)
        return h.none { now - it.first < SERIOUS_GAP_MS } &&
            h.count { now - it.first < DAY_MS } < SERIOUS_PER_DAY &&
            h.none { it.second == signature && now - it.first < SERIOUS_SAME_MS }
    }

    /** Zapíše hlášení závažné chyby do historie (drží jen posledních 24 h, nejvýš 20 záznamů). */
    fun addSerious(history: String, now: Long, signature: String): String =
        (parseSerious(history).filter { now - it.first < DAY_MS } + (now to signature)).takeLast(20)
            .joinToString(",") { "${it.first}|${it.second}" }

    private fun parseSerious(history: String): List<Pair<Long, String>> = history.split(',').mapNotNull { e ->
        val i = e.indexOf('|')
        if (i <= 0) null else e.substring(0, i).toLongOrNull()?.let { it to e.substring(i + 1) }
    }

    /**
     * Otisk chyby: druh + druh výjimky + první místa v kódu aplikace (řádky „at …“ s cz.recaption / ReCaption, jinak
     * první místa vůbec), bez čísel řádků – stejné místo pádu v jiné verzi dá stejný otisk. Krátký šestnáctkový text
     * (do historie se nic čitelného nedává).
     */
    fun signature(reason: String, crash: String?): String {
        val lines = (crash ?: "").lines().map { it.trim() }
        val head = lines.firstOrNull { it.contains("Exception") || it.contains("Error") }?.substringBefore(':')
        val all = lines.filter { it.startsWith("at ") }
        val own = all.filter { it.contains("cz.recaption") || it.contains("ReCaption") }
        val frames = (listOfNotNull(head) + own.ifEmpty { all }.take(4))
            .joinToString("\n") { l -> l.replace(LINE_NO, ")") }
        val h = (reason + "\n" + frames).hashCode()
        return (h.toLong() and 0xffffffffL).toString(16)
    }

    private val LINE_NO = Regex(":[0-9]+\\)")

    /** Kolik posledních řádků záznamu jde do hlášení. */
    const val EVENT_LINES = 50
    /** Nejvýš tolik znaků výpisu chyby (výpis pádu, zamrznutí). */
    const val CRASH_MAX = 6000

    /**
     * Druhy řádků záznamu, které jsou čistě technické (spojení, síť, dekodér, rychlost, paměť…) – jen ty jdou do
     * automatického hlášení. Řádky s texty ze hry (SHOW, OBJ, MENU, TIP, PHONE, WORLD, CORNER, GAME, COLOR…),
     * přihlášením (LOGIN, PSN, PAIR) a všechno ostatní se vynechá.
     */
    val TECH = setOf(
        "PS5", "LINK", "NET", "SCREEN", "MEM", "STOP", "START", "PERF", "READ", "OCRHANG", "DEC", "VIDEO", "IMAGE",
        "PRIO", "SLOW", "MODEL", "TVB", "UPD", "AUTOSEND", "CRASH", "A11Y", "OKNA", "WARM", "SCALE", "LAT", "ERROR",
        "QUEUE", "DISPLAY", "TV", "PING", "XBOX", "SEND",
    )

    private val IPV4 = Regex("\\b[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}(:[0-9]{1,5})?\\b")
    private val IPV6 = Regex("\\b[0-9a-fA-F]{1,4}(:[0-9a-fA-F]{0,4}){4,7}\\b")
    private val MAC = Regex("\\b[0-9a-fA-F]{2}([:-][0-9a-fA-F]{2}){5}\\b|…[0-9a-fA-F]{4}\\b|\\b[0-9a-fA-F]{12}\\b")
    private val HEXDUMP = Regex("\\[W\\] +[0-9]+ ([0-9a-f]{2} ){4}")
    private const val GONE = "•••"

    /** Řádky, které nesou jména konzolí, TV nebo účtu (hledání v síti, spárování) – vynechají se celé. */
    private val NAMED_LINE = listOf("v síti:", "spárováno:", "účet ", "host-name", "Online ID", "nová adresa", "address changed")

    /** Odstraní z textu adresy v síti, MAC a jména ([names]: konzole, TV, účty) a klíče (Redact). */
    fun scrub(text: String, names: Collection<String>): String {
        var s = Redact.clean(text, names)
        s = s.replace(IPV4, GONE).replace(MAC, GONE).replace(IPV6, GONE)
        return s
    }

    /**
     * Jeden řádek záznamu pro automatické hlášení, nebo null = vynechat. Řádek má tvar „čas DRUH|…“ (čas nepovinný);
     * projde jen technický druh ([TECH]) bez jmen ([NAMED_LINE]), adresy a jména se skryjí ([scrub]).
     */
    fun cleanLine(line: String, names: Collection<String>): String? {
        val bar = line.indexOf('|')
        if (bar <= 0) return null
        val kind = line.substring(0, bar).substringAfterLast(' ').trim()
        if (kind !in TECH) return null
        if (NAMED_LINE.any { line.contains(it, ignoreCase = true) }) return null
        // hexdump knihovny (offset 0 1 2 …) nic neříká a může nést data spojení
        if (line.contains("offset 0") || HEXDUMP.containsMatchIn(line)) return null
        return scrub(line, names).take(220)
    }

    /**
     * Celé automatické hlášení. [facts] = řádky „Popis: hodnota“ (verze aplikace, systém, model zařízení, typ TV),
     * [crash] = výpis chyby (nebo null), [events] = řádky záznamu od nejstaršího, [names] = jména ke skrytí.
     */
    fun minimal(reason: String, facts: List<Pair<String, String>>, crash: String?, events: List<String>,
                names: Collection<String>): String {
        val sb = StringBuilder()
        sb.append("Automatické hlášení: ").append(reason).append('\n')
        sb.append("(jen technický otisk chyby – bez jmen, adres, titulků a snímků)\n\n")
        for ((k, v) in facts) if (v.isNotBlank()) sb.append(k).append(": ").append(scrub(v, names).take(80)).append('\n')
        if (!crash.isNullOrBlank()) {
            sb.append("\n=== chyba ===\n").append(scrub(crash, names).take(CRASH_MAX).trimEnd()).append('\n')
        }
        val lines = events.mapNotNull { cleanLine(it, names) }.takeLast(EVENT_LINES)
        if (lines.isNotEmpty()) {
            sb.append("\n=== záznam (technické řádky) ===\n")
            lines.forEach { sb.append(it).append('\n') }
        }
        return sb.toString()
    }

    /** Kolik technických řádků záznamu z doby těsně před pádem jde do hlášení ([beforeCrash]). */
    const val BEFORE_LINES = 40

    /**
     * Technické řádky záznamu těsně před pádem (hlášení 482G-2QC2, 2NK2-S9X5, TVFB-USFF: pád v nativní části po OCRHANG,
     * Android 11 stopu nevydá). [events] = řádky „HH:mm:ss DRUH|…“ od nejstaršího, [crashClock] = čas pádu „HH:mm:ss“.
     * Řádky s pozdějším časem na konci záznamu jsou z nového spuštění a přeskočí se; pak se vezme posledních [max]
     * technických řádků ([cleanLine]). Odhad podle času bez data – pád těsně před půlnocí se pozná hůř. Prázdné = nic.
     */
    fun beforeCrash(events: List<String>, crashClock: String, names: Collection<String>, max: Int = BEFORE_LINES): List<String> {
        if (!CLOCK.matches(crashClock)) return emptyList()
        var end = events.size
        while (end > 0) {
            val t = events[end - 1].take(8)
            if (CLOCK.matches(t) && t > crashClock) end-- else break
        }
        return events.subList(0, end).mapNotNull { cleanLine(it, names) }.takeLast(max)
    }

    /** Oddíl hlášení s řádky [beforeCrash] (prázdný seznam = prázdný text). */
    fun beforeSection(lines: List<String>, crashClock: String): String =
        if (lines.isEmpty()) "" else "\n=== před pádem (do $crashClock) ===\n" + lines.joinToString("") { it + "\n" }

    /**
     * Schopnosti televize (řádky `TVSCHOP|…` ze zkoušky v aplikaci v TV 1.6.18, viz TvSchop) – model a čísla, nic osobního;
     * model TV se tu neskrývá (jinak by rozbor po modelech nešel), adresy ano. Jen řádky TVSCHOP, nejvýš 5. Prázdné = nic.
     */
    fun tvSchopSection(lines: String): String {
        val l = lines.lines().filter { it.startsWith("TVSCHOP|") }.takeLast(5).map { scrub(it, emptyList()).take(600) }
        return if (l.isEmpty()) "" else "\n=== schopnosti televize ===\n" + l.joinToString("") { it + "\n" }
    }

    /** Poslední dekodér videa zmíněný v záznamu (`dec=` / `decoder=` v řádcích VIDEO, LINK, START), nebo null. */
    fun lastDecoder(lines: List<String>): String? = lines.asReversed().firstNotNullOfOrNull { l ->
        DECODER.find(l)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() && it != "?" && it != "null" }
    }

    private val CLOCK = Regex("[0-9]{2}:[0-9]{2}:[0-9]{2}")
    private val DECODER = Regex("\\bdec(?:oder)?=([^|]+)")

    /**
     * Z výpisu vláken při zamrznutí (Android ANR) jen hlavní vlákno – ostatní vlákna nic neřeknou a výpis je dlouhý.
     */
    fun mainThread(traces: String, maxLines: Int = 60): String {
        val lines = traces.lines()
        val start = lines.indexOfFirst { it.startsWith("\"main\"") }
        if (start < 0) return lines.take(maxLines).joinToString("\n")
        val end = (start + 1 until lines.size).firstOrNull { lines[it].isBlank() } ?: lines.size
        return lines.subList(start, end).take(maxLines).joinToString("\n")
    }
}
