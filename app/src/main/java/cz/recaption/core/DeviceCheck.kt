package cz.recaption.core

/**
 * Zkouška zařízení (⚙ → Experimentální → Ladění a hlášení, od 30. 11. 2026 – pád na TV TCL se signálem SIGILL, který
 * šel ladit jen přes testera po kouskách). Hráč ji spustí sám tlačítkem; postupně vyzkouší jednotlivé části aplikace
 * (dekodér, čtení obrazu, čtení textu, offline překlad, souběh jako ve hře…) a ukáže, která na zařízení selže.
 *
 * Tady jen čistá logika (testy `DeviceCheckTest` v ReCaption-data): pořadí kroků, **deník** (před každým krokem se zapíše
 * „začíná krok X“, po něm výsledek – po pádu aplikace se z něj pozná, ve kterém kroku spadla), seznam kroků, které už
 * jednou spadly (napříště se přeskočí, dokud hráč nechce zkusit znovu), a formát výsledku (`ZKOUSKA|krok|výsledek|ms`).
 * Samotné kroky na zařízení dělá `DeviceCheckRunner`, obrazovku `DeviceCheckActivity`.
 */
object DeviceCheck {

    /** Kroky v pořadí, ve kterém se dělají. [id] jde do deníku a záznamu (neměnit – čte se i po aktualizaci). */
    enum class Step(val id: String) {
        DEVICE("zarizeni"),
        H264("h264"),
        H264_SW("h264_sw"),
        H265("h265"),
        FRAMES("obraz"),
        OCR("cteni"),
        TRANSLATE("preklad"),
        PLAY("soubeh"),
        OVERLAY("pruh"),
        NETWORK("sit");

        /** Klíč textu s názvem kroku (`zk_s_…`). */
        val key: String get() = "zk_s_$id"

        companion object {
            fun of(id: String): Step? = entries.firstOrNull { it.id == id }
        }
    }

    enum class Outcome(val code: String, val mark: String) {
        OK("ok", "✓"),
        FAIL("chyba", "✗"),
        SKIP("preskoceno", "–"),
        /** Aplikace v tomto kroku spadla (poznalo se z deníku při dalším otevření). */
        CRASH("pad", "✗");

        companion object {
            fun of(code: String): Outcome? = entries.firstOrNull { it.code == code }
        }
    }

    /** Výsledek kroku: [ms] = doba kroku (-1 = neznámá, třeba po pádu), [detail] = krátký technický popis. */
    data class Result(val step: Step, val outcome: Outcome, val ms: Long, val detail: String = "")

    const val TAG = "ZKOUSKA"
    private const val START = "zacatek"
    private const val BEGIN = "krok"
    private const val END = "konec"
    /** Nejvýš tolik znaků popisu v řádku záznamu (popisy jsou krátké, tohle je jen pojistka). */
    const val DETAIL_MAX = 300

    /** Popis bez znaků, které by rozbily řádek (svislá čára, konce řádků). */
    fun safe(s: String): String = s.replace('|', '/').replace('\n', ' ').replace('\r', ' ').trim().take(DETAIL_MAX)

    /** Řádek do záznamu i deníku: `ZKOUSKA|krok|výsledek|ms`, s popisem navíc `|popis`. */
    fun line(r: Result): String =
        "$TAG|${r.step.id}|${r.outcome.code}|${r.ms}" + safe(r.detail).let { if (it.isEmpty()) "" else "|$it" }

    /** Opak [line]; null = cizí nebo poškozený řádek. */
    fun parseLine(s: String): Result? {
        val p = s.trim().split('|', limit = 5)
        if (p.size < 4 || p[0] != TAG) return null
        val step = Step.of(p[1]) ?: return null
        val outcome = Outcome.of(p[2]) ?: return null
        val ms = p[3].toLongOrNull() ?: return null
        return Result(step, outcome, ms, p.getOrNull(4).orEmpty())
    }

    /** Řádky deníku: začátek běhu (čas, číslo procesu), začátek kroku a konec běhu. Výsledek kroku = [line]. */
    fun startLine(at: Long, pid: Int) = "$START|$at|$pid"
    fun beginLine(s: Step) = "$BEGIN|${s.id}"
    fun endLine(reason: String = "") = if (reason.isEmpty()) END else "$END|${safe(reason)}"

    /**
     * Přečtený deník posledního běhu: kdy začal ([startedAt], ms od 1970), v jakém procesu ([pid]), výsledky hotových
     * kroků, krok, který začal a nedoběhl ([running] – po pádu aplikace je to ten, ve kterém spadla), a jestli běh
     * skončil řádně ([finished]).
     */
    data class Journal(val startedAt: Long, val pid: Int, val results: List<Result>, val running: Step?, val finished: Boolean) {
        /** Aplikace během zkoušky skončila uprostřed kroku (pád, vypnutí systémem). */
        val crashed: Step? get() = if (finished) null else running
    }

    /** Přečte deník; null = žádný běh (prázdný nebo cizí soubor). Řádky z dřívějších běhů (před posledním začátkem) se nepočítají. */
    fun parse(text: String?): Journal? {
        if (text.isNullOrBlank()) return null
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val first = lines.indexOfLast { it.startsWith("$START|") }
        if (first < 0) return null
        val head = lines[first].split('|')
        val at = head.getOrNull(1)?.toLongOrNull() ?: 0L
        val pid = head.getOrNull(2)?.toIntOrNull() ?: 0
        val results = ArrayList<Result>()
        var running: Step? = null
        var finished = false
        for (l in lines.drop(first + 1)) {
            when {
                l == END || l.startsWith("$END|") -> { finished = true; running = null }
                l.startsWith("$BEGIN|") -> running = Step.of(l.substringAfter('|'))
                else -> parseLine(l)?.let { r ->
                    // stejný krok znovu (např. zapsaný pád) nahradí starší výsledek
                    results.removeAll { it.step == r.step }
                    results += r
                    if (running == r.step) running = null
                }
            }
        }
        return Journal(at, pid, results, running, finished)
    }

    /**
     * Po pádu: deník doplněný o výsledek „spadlo“ u kroku [Journal.crashed] (s popisem [detail], např. signál) a ukončený,
     * ať se pád nepočítá při dalším otevření znovu. Bez pádu vrací text beze změny.
     */
    fun closeCrashed(text: String, detail: String): String {
        val j = parse(text) ?: return text
        val step = j.crashed ?: return text
        val sep = if (text.endsWith("\n") || text.isEmpty()) "" else "\n"
        return text + sep + line(Result(step, Outcome.CRASH, -1, detail)) + "\n" + endLine("pad") + "\n"
    }

    /** Kroky, které už někdy spadly (soubor: jedno [Step.id] na řádek). */
    fun parseCrashed(text: String?): Set<Step> =
        text.orEmpty().lines().mapNotNull { Step.of(it.trim()) }.toSet()

    fun crashedText(steps: Set<Step>): String = Step.entries.filter { it in steps }.joinToString("\n") { it.id }

    /**
     * Co se při spuštění udělá: všechny kroky v pořadí; ty, které už spadly ([crashed]), se přeskočí, pokud je hráč
     * nechce zkusit znovu ([retry]). Vrací dvojice krok → spustit?
     */
    fun plan(crashed: Set<Step>, retry: Set<Step> = emptySet()): List<Pair<Step, Boolean>> =
        Step.entries.map { it to (it !in crashed || it in retry) }

    /**
     * Shoda přečteného textu s očekávaným (0..100 %): bez velikosti písmen, interpunkce a mezer navíc. Celý očekávaný
     * text uvnitř přečteného = 100; jinak nejlepší řádek (nebo celý text) podle počtu úprav po znacích.
     */
    fun match(expected: String, read: String): Int {
        val e = norm(expected)
        if (e.isEmpty()) return 0
        val all = norm(read)
        if (all.contains(e)) return 100
        val candidates = read.lines().map { norm(it) }.filter { it.isNotEmpty() } + all
        val best = candidates.minOfOrNull { distance(e, it) } ?: e.length
        return ((1.0 - best.toDouble() / e.length).coerceIn(0.0, 1.0) * 100).toInt()
    }

    /** Kolik procent shody stačí, aby čtení textu prošlo. */
    const val MATCH_OK = 85

    private fun norm(s: String): String =
        s.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val c = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + c)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /**
     * Rozdělí vzorek videa (Annex B, začátky `00 00 01` / `00 00 00 01`) na snímky tak, jak je posílá konzole: hlavičky
     * (SPS/PPS/SEI, u H.265 i VPS) se přilepí k následujícímu snímku, každý obrazový kousek uzavře snímek. Předpoklad:
     * jeden kousek na snímek (vzorek je tak zakódovaný). [hevc] = H.265.
     */
    fun accessUnits(data: ByteArray, hevc: Boolean): List<ByteArray> {
        val starts = ArrayList<Int>()   // pozice začátku (včetně 00 00 01 / 00 00 00 01)
        var i = 0
        while (i + 3 <= data.size) {
            if (data[i].toInt() == 0 && data[i + 1].toInt() == 0 && data[i + 2].toInt() == 1) {
                starts += if (i > 0 && data[i - 1].toInt() == 0) i - 1 else i
                i += 3
            } else i++
        }
        val out = ArrayList<ByteArray>()
        var auStart = -1
        for ((k, s) in starts.withIndex()) {
            val end = if (k + 1 < starts.size) starts[k + 1] else data.size
            val hdr = s + (if (data[s + 2].toInt() == 1) 3 else 4)
            if (hdr >= data.size) break
            val b = data[hdr].toInt() and 0xFF
            val vcl = if (hevc) ((b shr 1) and 0x3F) < 32 else (b and 0x1F) in 1..5
            if (auStart < 0) auStart = s
            if (vcl) { out += data.copyOfRange(auStart, end); auStart = -1 }
        }
        return out
    }

    /**
     * Výsledek zkoušky jako text pro hlášení vývojáři: hlavička (verze, zařízení), případný pád a řádek za každý krok
     * („✓ dekodér H.264 · 120 ms · OMX… 30/30“) a pod tím řádky záznamu. [names] = název kroku (česky, hlášení je česky).
     */
    fun report(header: String, results: List<Result>, crashed: Step?, crashDetail: String?, names: (Step) -> String): String {
        val sb = StringBuilder("=== zkouška zařízení ===\n").append(header.trim()).append('\n')
        if (crashed != null) sb.append("Zkouška spadla v kroku: ").append(names(crashed))
            .append(crashDetail?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "").append('\n')
        val ok = results.count { it.outcome == Outcome.OK }
        sb.append("V pořádku ").append(ok).append(" z ").append(results.size).append('\n')
        for (r in results.sortedBy { it.step.ordinal }) {
            sb.append(r.outcome.mark).append(' ').append(names(r.step))
            if (r.ms >= 0) sb.append(" · ").append(r.ms).append(" ms")
            if (r.outcome == Outcome.SKIP) sb.append(" · přeskočeno")
            if (r.outcome == Outcome.CRASH) sb.append(" · spadlo")
            if (r.detail.isNotBlank()) sb.append(" · ").append(r.detail.trim())
            sb.append('\n')
        }
        sb.append('\n')
        results.sortedBy { it.step.ordinal }.forEach { sb.append(line(it)).append('\n') }
        return sb.toString()
    }

    /** Vybrané schopnosti procesoru z `/proc/cpuinfo` (bez rootu): architektura, model, řádek „Features“. */
    fun cpuSummary(cpuinfo: String): String {
        fun field(name: String) = cpuinfo.lines().firstOrNull { it.substringBefore(':').trim().equals(name, true) }
            ?.substringAfter(':')?.trim()?.takeIf { it.isNotEmpty() }
        val cores = cpuinfo.lines().count { it.substringBefore(':').trim().equals("processor", true) }
        val parts = listOfNotNull(
            field("Hardware")?.let { "hardware $it" },
            (field("model name") ?: field("Processor"))?.let { "model $it" },
            field("CPU architecture")?.let { "architektura $it" },
            field("CPU implementer")?.let { i -> "jádro $i/" + (field("CPU part") ?: "?") },
            cores.takeIf { it > 0 }?.let { "jader $it" },
            (field("Features") ?: field("flags"))?.let { "instrukce: $it" },
        )
        return parts.joinToString(" · ").ifEmpty { "?" }
    }
}
