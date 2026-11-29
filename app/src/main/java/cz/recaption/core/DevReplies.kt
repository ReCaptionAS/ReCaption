package cz.recaption.core

/**
 * Odpovědi vývojáře na hlášení (od 29. 11. 2026, přání majitele – kontakt na testery nemá a mít nechce, GDPR).
 * Odpověď je svázaná jen s kódem hlášení (`K7M2QX9P`), který zná jen tahle aplikace: po odeslání ([ReportUpload])
 * si kód zapamatuje ([remember], nejvýš [MAX_CODES] posledních, nejvýš [KEEP_DAYS] dní) a při otevření aplikace se
 * nejvýš 1× za [ASK_EVERY_MS] zeptá serveru `POST <url>/v1/odpovedi` jen na ty kódy ([shouldAsk], [request]).
 * Žádný nový údaj se tím neposílá – server ty kódy zná, protože hlášení přijal.
 *
 * Tady je všechno bez Androidu (testy `DevRepliesTest`): uložení kódů a odpovědí jako text v SharedPreferences,
 * čtení odpovědi serveru, sloučení s uloženými a stav přečteno. Dotaz a zobrazení jsou `DevReplyCheck` a MainActivity.
 *
 * Smlouva se serverem: `POST <url>/v1/odpovedi`, tělo `{"kody":["K7M2QX9P",…]}` (nejvýš 30), hlavička verze →
 * 200 `{"odpovedi":[{"kod":"K7M2QX9P","text":"…","cas":"2026-11-29T10:00:00.000Z"}]}`; 429 = moc dotazů.
 * Upravená odpověď má nový `cas` → ukáže se znovu jako nepřečtená.
 */
object DevReplies {
    const val PATH = "/v1/odpovedi"
    const val MAX_CODES = 30
    const val KEEP_DAYS = 60
    const val KEEP_MS = KEEP_DAYS * 24L * 3600 * 1000
    const val ASK_EVERY_MS = 30 * 60_000L
    /** Po chybě (síť, 429) se zkusí nejdřív za tuhle dobu – ne při každém otevření aplikace. */
    const val RETRY_MS = 10 * 60_000L
    /** Nejdelší odpověď, kterou aplikace vezme (server dovolí 1000 znaků). */
    const val MAX_TEXT = 2000
    /** Největší čtená odpověď serveru (znaků). */
    const val MAX_ANSWER = 64 * 1024

    /** Zapamatovaný kód odeslaného hlášení a kdy se odeslalo. */
    data class Sent(val code: String, val at: Long)

    /** Odpověď vývojáře: kód hlášení, text, čas zápisu na serveru (ISO, slouží i jako „verze“) a přečteno. */
    data class Reply(val code: String, val text: String, val time: String, val read: Boolean = false, val seenAt: Long = 0)

    // ---------------- kódy odeslaných hlášení ----------------

    /** Uložený text (`KOD:čas,KOD:čas`) → kódy; poškozené položky se přeskočí. Nejnovější první. */
    fun codes(stored: String?): List<Sent> = stored.orEmpty().split(',').mapNotNull { part ->
        val i = part.indexOf(':')
        if (i <= 0) return@mapNotNull null
        val code = ReportUpload.normalize(part.substring(0, i)) ?: return@mapNotNull null
        val at = part.substring(i + 1).toLongOrNull() ?: return@mapNotNull null
        Sent(code, at)
    }.sortedByDescending { it.at }.distinctBy { it.code }

    fun serialize(list: List<Sent>): String = list.joinToString(",") { "${it.code}:${it.at}" }

    /** Platné kódy: nejvýš [MAX_CODES] nejnovějších, ne starší [KEEP_MS] (a ne z budoucnosti po změně hodin o víc než den). */
    fun active(list: List<Sent>, now: Long): List<Sent> =
        list.filter { now - it.at in -24L * 3600 * 1000..KEEP_MS }.sortedByDescending { it.at }.take(MAX_CODES)

    /** Nový kód odeslaného hlášení k uloženým → nový uložený text. Neplatný kód nic nemění. */
    fun remember(stored: String?, code: String?, now: Long): String {
        val c = code?.let { ReportUpload.normalize(it) } ?: return serialize(active(codes(stored), now))
        return serialize(active(listOf(Sent(c, now)) + codes(stored).filter { it.code != c }, now))
    }

    /** Zeptat se teď? Jen když nějaké kódy jsou, nejvýš 1× za [ASK_EVERY_MS] (po chybě za [RETRY_MS]). */
    fun shouldAsk(codes: List<Sent>, lastAsk: Long, lastFailed: Boolean, now: Long): Boolean {
        if (codes.isEmpty()) return false
        if (lastAsk <= 0 || lastAsk > now) return true
        return now - lastAsk >= if (lastFailed) RETRY_MS else ASK_EVERY_MS
    }

    /** Tělo dotazu: jen kódy, nic jiného. */
    fun request(codes: List<Sent>): String =
        "{\"kody\":[" + codes.take(MAX_CODES).joinToString(",") { "\"${it.code}\"" } + "]}"

    // ---------------- odpověď serveru ----------------

    /** Tělo odpovědi serveru → odpovědi jen k [asked] kódům (cizí kód by server poslat neměl – zahodí se), nebo null = neplatné. */
    fun parse(body: String?, asked: Collection<String>): List<Reply>? {
        if (body == null || body.length > MAX_ANSWER) return null
        val o = MiniJson.obj(body) ?: return null
        val arr = o["odpovedi"] as? List<*> ?: return null
        val ask = asked.toSet()
        return arr.mapNotNull { x ->
            val m = x as? Map<*, *> ?: return@mapNotNull null
            val code = (m["kod"] as? String)?.let { ReportUpload.normalize(it) }?.takeIf { it in ask } ?: return@mapNotNull null
            val text = clean(m["text"] as? String) ?: return@mapNotNull null
            val time = (m["cas"] as? String)?.trim()?.take(40)?.filter { it.code >= 32 }.orEmpty()
            Reply(code, text, time)
        }.distinctBy { it.code }
    }

    /** Text k zobrazení: bez řídicích znaků kromě konce řádku, nejvýš [MAX_TEXT] znaků; prázdný = null. */
    fun clean(s: String?): String? {
        if (s == null) return null
        val t = s.replace("\r\n", "\n").replace('\r', '\n')
            .map { if (it == '\n' || it.code >= 32 && it.code != 127) it else ' ' }.joinToString("")
            .replace(Regex("\n{3,}"), "\n\n").trim()
        return t.take(MAX_TEXT).trim().takeIf { it.isNotEmpty() }
    }

    // ---------------- uložené odpovědi ----------------

    /**
     * Sloučit uložené s právě staženými: nová odpověď a odpověď se změněným časem (vývojář ji upravil) = nepřečtená;
     * stejná zůstane, jak byla. Odpověď, kterou server smazal, v aplikaci zůstane (kdo si ji přečetl, má ji dál).
     * Odpovědi ke kódům starším [KEEP_MS] (podle času, kdy je aplikace poprvé viděla) a nad [MAX_CODES] zmizí.
     */
    fun merge(stored: List<Reply>, fetched: List<Reply>, now: Long): List<Reply> {
        val old = stored.associateBy { it.code }
        val fresh = fetched.map { f ->
            val o = old[f.code]
            if (o != null && o.time == f.time && o.text == f.text) o else f.copy(read = false, seenAt = now)
        }
        val freshCodes = fresh.map { it.code }.toSet()
        return (fresh + stored.filter { it.code !in freshCodes })
            .filter { now - it.seenAt in -24L * 3600 * 1000..KEEP_MS }
            .sortedByDescending { it.seenAt }.take(MAX_CODES)
    }

    fun unread(list: List<Reply>): List<Reply> = list.filter { !it.read }

    fun markRead(list: List<Reply>, code: String): List<Reply> = list.map { if (it.code == code) it.copy(read = true) else it }

    /** Uložení odpovědí: jeden řádek na odpověď `kod\tčas\tpřečteno\tviděno\ttext` (text s `\n`, `\t`, `\\`). */
    fun serializeReplies(list: List<Reply>): String = list.joinToString("\n") {
        listOf(it.code, esc(it.time), if (it.read) "1" else "0", it.seenAt.toString(), esc(it.text)).joinToString("\t")
    }

    fun replies(stored: String?): List<Reply> = stored.orEmpty().split('\n').mapNotNull { line ->
        val p = line.split('\t')
        if (p.size != 5) return@mapNotNull null
        val code = ReportUpload.normalize(p[0]) ?: return@mapNotNull null
        val text = clean(unesc(p[4])) ?: return@mapNotNull null
        Reply(code, text, unesc(p[1]), p[2] == "1", p[3].toLongOrNull() ?: 0)
    }

    /** Předvyplněný popis k odpovědi vývojáři (Poslat vývojáři): „Re: K7M2-QX9P“ a nový řádek. */
    fun prefill(code: String): String = "Re: " + ReportUpload.display(code) + "\n"

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
    private fun unesc(s: String): String = buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 'n' -> append('\n'); 't' -> append('\t'); else -> append(s[i + 1]) }
                i += 2
            } else { append(c); i++ }
        }
    }
}
