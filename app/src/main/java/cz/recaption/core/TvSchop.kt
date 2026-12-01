package cz.recaption.core

import java.io.File

/**
 * Zkouška TV (aplikace v TV LG / Samsung od 1.6.18, obrazovka z Nápovědy) a Zkouška zařízení na Android TV: co zařízení
 * umí (prohlížeč, jádra, WebAssembly, WebCodecs, MSE, výpočet, u LG služba na pozadí – Node a UDP, rozbalení vzorového
 * snímku, čtení vzorového pásu titulků). TV pošle `{"typ":"schopnosti","poslat":true,"udaje":{…}}` (viz `app.js`, `zkMer`);
 * z toho se tu složí jeden řádek `TVSCHOP|zdroj=webos|platforma=webos|tv=…|…` pro hlášení – rozbor „TV bez telefonu“
 * po modelech (ReCaption-data, skill rozbor-hlaseni, `ci/tv-schopnosti.py`). S `poslat` ho telefon hned odešle
 * do schránky ([onSend]) a TV vrátí kód ([codeMessage]); bez odpovědi do 15 s pošle TV hlášení sama.
 *
 * Bere se jen pevný seznam klíčů ([KEYS]) a v hodnotách jen bezpečné znaky (žádné `|`, `=`, nové řádky), adresy
 * v síti se skryjí. Starší ReCaption zprávu nezná a přeskočí ji (TvAnnounce / TvLog / TvSettings vrátí null).
 */
object TvSchop {
    const val TYPE = "schopnosti"
    /** Odpověď TV s kódem hlášení (aplikace v TV ho ukáže; starší ji přeskočí). */
    const val CODE_TYPE = "schopnostiKod"
    /** Důvod hlášení na serveru (`X-ReCaption-Duvod`), stejný jako u hlášení, které pošle TV sama. */
    const val REASON = "zkouska-tv"
    const val PREFIX = "TVSCHOP|"
    const val FILE = "tv-schopnosti.txt"
    /** Kolik posledních různých televizí se drží v souboru. */
    const val MAX_TVS = 5
    const val MAX_VALUE = 40

    /** Klíče v pořadí řádku; nic jiného z televize se nebere. */
    val KEYS = listOf(
        "zdroj", "platforma", "tv", "system", "aplikace", "chromium", "jader", "pamet", "wasm", "simd", "vlakna",
        "vd264", "vd265", "mse264", "mse265", "js", "sluzba", "node", "arch", "jaderSluzba", "pametSluzba", "wasmSluzba",
        "udp", "dek", "dekMs", "ocr", "ocrNacteniMs", "ocrMs", "ocrShoda", "stazeniKB", "stazeniMs", "ms", "konec",
    )
    /** Delší hodnoty (model a systém televize). */
    private val LONG = setOf("tv", "system")
    private val IPV4 = Regex("\\b\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\b")
    private val BAD = Regex("[^\\p{L}\\p{N} ._()/+:,?•–-]")

    /** Soubor s posledními řádky (nastaví Android část); null = jen v paměti. */
    @Volatile var file: File? = null
    /** Zavolá se s hotovým řádkem (Android: záznam událostí, ať jde i do automatického hlášení). */
    @Volatile var onLine: ((String) -> Unit)? = null
    /**
     * TV chce výsledek poslat (`poslat: true`): Android ho odešle do schránky a zavolá odpověď s kódem (null = nepovedlo se).
     * Volá se z vlákna spojení – posílat na jiném vlákně. Null = telefon neposílá (TV pak pošle sama).
     */
    @Volatile var onSend: ((line: String, done: (code: String?) -> Unit) -> Unit)? = null

    /** Řádek `TVSCHOP|…` ze zprávy od televize; null, když to není zkouška schopností. */
    fun parse(msg: String): String? {
        if (!msg.contains("\"$TYPE\"")) return null
        val m = MiniJson.obj(msg) ?: return null
        if (m["typ"] != TYPE) return null
        val u = m["udaje"] as? Map<*, *> ?: return null
        return line(u.entries.associate { (k, v) -> k.toString() to v })
    }

    /** Řádek TVSCHOP z hodnot (klíče z [KEYS], ostatní se vynechají; stejné čištění jako u zprávy z TV). */
    fun line(values: Map<String, Any?>): String? {
        val parts = KEYS.mapNotNull { k -> clean(values[k], if (k in LONG) 60 else MAX_VALUE, ip = k != NO_IP)?.let { "$k=$it" } }
        return if (parts.isEmpty()) null else PREFIX + parts.joinToString("|")
    }

    /**
     * Zkouška zařízení na Android TV / boxu ([DeviceCheck], od 1.6.18): stejný řádek jako ze Zkoušky TV LG / Samsung, ať jde
     * všechno do jedné tabulky. [facts] = zdroj, tv (výrobce a model), system, aplikace, jader, pamet (GB) – doplní Android.
     * Rozbalení = krok H264 (MediaCodec, doba kroku včetně spuštění dekodéru), čtení = krok OCR (ML Kit; popis
     * „98 % · 412 ms / 120 ms / 118 ms“ → načtení = první čtení, čtení = nejrychlejší z dalších, shoda).
     */
    fun fromDeviceCheck(results: Collection<DeviceCheck.Result>, facts: Map<String, Any?>): String? {
        val v = LinkedHashMap<String, Any?>(facts)
        val h = results.firstOrNull { it.step == DeviceCheck.Step.H264 }
        if (h != null) {
            v["dek"] = if (h.outcome == DeviceCheck.Outcome.OK) "mediacodec" else "nejde"
            if (h.outcome == DeviceCheck.Outcome.OK && h.ms >= 0) v["dekMs"] = h.ms
        }
        val h5 = results.firstOrNull { it.step == DeviceCheck.Step.H265 }
        if (h != null) v["vd264"] = if (h.outcome == DeviceCheck.Outcome.OK) "ano" else "ne"
        if (h5 != null) v["vd265"] = if (h5.outcome == DeviceCheck.Outcome.OK) "ano" else "ne"
        val o = results.firstOrNull { it.step == DeviceCheck.Step.OCR }
        if (o != null) {
            v["ocr"] = if (o.outcome == DeviceCheck.Outcome.OK) "mlkit" else "nejde"
            Regex("^(\\d+) %").find(o.detail)?.let { v["ocrShoda"] = it.groupValues[1].toInt() }
            val times = Regex("(\\d+) ms").findAll(o.detail).map { it.groupValues[1].toLong() }.toList()
            if (times.isNotEmpty()) v["ocrNacteniMs"] = times.first()
            if (times.size > 1) v["ocrMs"] = times.drop(1).min()
        }
        v["ms"] = results.filter { it.ms >= 0 }.sumOf { it.ms }.takeIf { it > 0 }
        return line(v)
    }

    /** Chce TV výsledek hned poslat (tlačítko Poslat)? */
    fun wantsSend(msg: String): Boolean = MiniJson.obj(msg)?.get("poslat") == true

    /** Odpověď do TV: kód hlášení, nebo chyba (TV pak pošle sama). */
    fun codeMessage(code: String?): String =
        if (code != null && Regex("[A-Z0-9-]{4,12}").matches(code)) "{\"typ\":\"$CODE_TYPE\",\"kod\":\"$code\"}"
        else "{\"typ\":\"$CODE_TYPE\",\"chyba\":\"neposlano\"}"

    /** Verze aplikace („1.4.3.6“) vypadá jako adresa IPv4 – u ní se adresy neskrývají. */
    private const val NO_IP = "aplikace"

    /** Hodnota do řádku: text / číslo, bez nebezpečných znaků a adres ([ip] = skrýt adresy IPv4); prázdné = null. */
    fun clean(v: Any?, max: Int = MAX_VALUE, ip: Boolean = true): String? {
        val s = when (v) {
            null -> return null
            is String -> v
            is Boolean -> if (v) "ano" else "ne"
            is Double -> if (v == Math.floor(v) && !v.isInfinite() && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()
            is Number -> v.toString()
            else -> return null
        }
        val out = BAD.replace(if (ip) IPV4.replace(s, "•••") else s, " ").replace(Regex("\\s+"), " ").trim().take(max).trim()
        return out.ifEmpty { null }
    }

    /** Hodnota klíče z řádku `TVSCHOP|…` (pro rozbor a testy). */
    fun value(line: String, key: String): String? =
        line.removePrefix(PREFIX).split('|').firstOrNull { it.startsWith("$key=") }?.substringAfter('=')

    /** Přidá řádek k posledním (jeden na televizi – platforma + model), nejnovější poslední. */
    fun merge(old: String?, line: String, max: Int = MAX_TVS): String {
        fun id(l: String) = (value(l, "platforma") ?: "") + "/" + (value(l, "tv") ?: "")
        val keep = (old ?: "").lines().filter { it.startsWith(PREFIX) && id(it) != id(line) }
        return (keep + line).takeLast(max).joinToString("\n") + "\n"
    }

    /** Uloží řádek a ohlásí ho ([onLine]). */
    @Synchronized fun add(line: String) {
        try {
            file?.let { f -> f.writeText(merge(if (f.exists()) f.readText(Charsets.UTF_8) else "", line), Charsets.UTF_8) }
        } catch (_: Exception) {}
        try { onLine?.invoke(line) } catch (_: Throwable) {}
    }

    /** Uložené řádky ("" když žádná televize zkoušku neposlala). */
    @Synchronized fun read(): String = try { file?.takeIf { it.exists() }?.readText(Charsets.UTF_8)?.trim() ?: "" } catch (_: Exception) { "" }
}
