// Poslat vývojáři z iPhonu (díl 5): stejná schránka hlášení jako „Poslat vývojáři“ na Androidu (core/ReportUpload.kt) –
// adresa z pomoc/hlaseni.json, POST ZIPu s hlaseni.txt a info.json, odpověď = kód pro vývojáře. Text hlášení skládá
// Swift (stav aplikace a záznam událostí), sem jde jen očištění od tajných údajů, info.json a ZIP. Síť dělá Swift.
package cz.recaption.ios

import cz.recaption.core.Redact
import cz.recaption.core.ReportUpload

object HlaseniIos {
    /** Kde je nastavení schránky (`hlaseni.json` na stránkách s pomocí). */
    fun konfiguraceUrl(): String = ReportUpload.CONFIG_URL

    /** Adresa pro POST z obsahu `hlaseni.json`; null = odesílání není nastavené (prázdná / neplatná adresa). */
    fun adresa(konfigurace: String): String? = ReportUpload.config(konfigurace)?.uploadUrl

    val hlavickaVerze: String get() = ReportUpload.HEADER_VERSION
    val hlavickaDruh: String get() = ReportUpload.HEADER_KIND
    val druh: String get() = ReportUpload.KIND_REPORT
    /**
     * Kategorie situace (jako ReportSender na Androidu od 1.3.26): kódy v pevném pořadí (titulky, ovladani, menu, telefon,
     * tipy, ukol), text v nabídce snd_cat_<kód>; výchozí všechny zaškrtnuté. Do hlavičky [hlavickaKategorie] a do info.json.
     */
    val kategorie: List<String> get() = ReportUpload.Category.values().map { it.key }
    val hlavickaKategorie: String get() = ReportUpload.HEADER_CATEGORY
    /** Zaškrtnuté kódy → „titulky,menu“ v pevném pořadí ("" = žádná). */
    fun kategorieText(kody: List<String>): String =
        ReportUpload.Category.serialize(ReportUpload.Category.parse(kody.joinToString(","))) ?: ""
    /** Automatické hlášení (core/AutoReport jako na Androidu): hlavičky, důvod opakovaných výpadků a odstup. */
    val hlavickaAuto: String get() = ReportUpload.HEADER_AUTO
    val hlavickaDuvod: String get() = ReportUpload.HEADER_REASON
    val duvodVypadky: String get() = cz.recaption.core.AutoReport.REASON_FLAPPING
    /** Ruční hlášení: smí se teď skutečně odeslat (ReportThrottle – jinak se jen tváří odeslaně)? [historie] = časy ms čárkou. */
    fun smiRucne(historie: String, nyni: Long): Boolean = cz.recaption.core.ReportThrottle.allowed(historie, nyni)
    /** Historie ručních hlášení po skutečném odeslání. */
    fun zapsatRucne(historie: String, nyni: Long): String = cz.recaption.core.ReportThrottle.record(historie, nyni)
    /** Smí se teď poslat automatické hlášení? (nejvýš 1× denně, se stejným důvodem 1× týdně; časy v ms, 0 = nikdy) */
    fun smiAutomaticky(nyni: Long, posledniCokoli: Long, posledniDuvod: Long): Boolean =
        cz.recaption.core.AutoReport.allowed(nyni, posledniCokoli, posledniDuvod)
    /** Pád aplikace / zamrznutí (hlášení systému o pádu, MetricKit) – závažné chyby s vlastním odstupem. */
    val duvodPad: String get() = cz.recaption.core.AutoReport.REASON_CRASH
    val duvodZamrznuti: String get() = cz.recaption.core.AutoReport.REASON_ANR
    fun jeZavazne(duvod: String): Boolean = duvod in cz.recaption.core.AutoReport.SERIOUS
    /** Otisk chyby (stejné místo pádu = stejný otisk) – stejná závažná chyba se hlásí nejvýš jednou za den. */
    fun otisk(duvod: String, chyba: String): String = cz.recaption.core.AutoReport.signature(duvod, chyba)
    /** Smí se poslat hlášení závažné chyby? [historie] = dřívější („čas|otisk,…“), jiná chyba projde i týž den. */
    fun smiZavazne(nyni: Long, historie: String, otisk: String): Boolean =
        cz.recaption.core.AutoReport.allowedSerious(nyni, historie, otisk)
    fun pridejZavazne(historie: String, nyni: Long, otisk: String): String =
        cz.recaption.core.AutoReport.addSerious(historie, nyni, otisk)

    /**
     * Text automatického hlášení – jen technický otisk chyby (AutoReport.minimal jako na Androidu): [fakta] = řádky
     * „Popis|hodnota“, [chyba] = výpis pádu ("" = žádný), [radky] = záznam událostí, [jmena] = jména a klíče ke skrytí.
     */
    fun automatickyText(duvod: String, fakta: List<String>, chyba: String, radky: List<String>, jmena: List<String>): String =
        cz.recaption.core.AutoReport.minimal(duvod,
            fakta.map { it.substringBefore('|') to it.substringAfter('|', "") },
            chyba.ifEmpty { null }, radky, jmena)

    /** `info.json` automatického hlášení – jen údaje z jeho hlavičky (verze, systém, model, typ TV) a důvod. */
    fun automatickyInfo(verze: String, sestaveni: String, cas: String, zarizeni: String, ios: String, typTv: String,
                        duvod: String): String =
        ReportUpload.infoJson(listOf(
            "verze" to verze,
            "sestaveni" to sestaveni,
            "cas" to cas,
            "zarizeni" to zarizeni,
            "ios" to ios,
            "typTv" to typTv.ifEmpty { null },
            "auto" to true,
            "duvod" to duvod,
        ))

    /** Kolik konců spojení během [okno] ms = opakované výpadky (Ps5.FLAP_COUNT za Ps5.FLAP_WINDOW_MS). */
    val vypadkuNaHlaseni: Int get() = cz.recaption.core.Ps5.FLAP_COUNT
    val oknoVypadku: Long get() = cz.recaption.core.Ps5.FLAP_WINDOW_MS
    /** Druh balíku s dávkou snímků (hlášení + snimky/…), jako ReportSender na Androidu. */
    val druhSnimky: String get() = ReportUpload.KIND_SNAPS
    val zipHlaseni: String get() = ReportUpload.ZIP_REPORT
    val zipInfo: String get() = ReportUpload.ZIP_INFO

    /** Text bez klíčů, tokenů, čísla účtu a PINu ([Redact], jako každé hlášení na Androidu); [tajne] = uložené hodnoty navíc. */
    fun ocistit(text: String, tajne: List<String>): String = Redact.clean(text, tajne)

    /**
     * Nepovinný popis od testera („Co se stalo?“, jako ReportSender na Androidu od 1.3.7): ořízlý na 1000 znaků a přes
     * [Redact] (volný text); "" = bez popisu.
     */
    fun popis(text: String, tajne: List<String>): String =
        text.trim().take(1000).takeIf { it.isNotEmpty() }?.let { Redact.clean(it, tajne) } ?: ""

    /** Text hlášení s popisem jako prvním řádkem („Popis od testera: …“), stejně jako na Androidu. */
    fun text(popis: String, zaklad: String): String = if (popis.isEmpty()) zaklad else "Popis od testera: $popis\n\n$zaklad"

    /** `info.json` – jen technické údaje (verze, zařízení, nastavení) a popis od testera ([popis], "" = bez něj). */
    fun info(popis: String, verze: String, sestaveni: String, cas: String, zarizeni: String, ios: String, hra: String,
             jazykPrekladu: String, jazykAplikace: String, tvPlatforma: String, tvVerze: String, kategorie: String): String =
        ReportUpload.infoJson(listOf(
            "popis" to popis.ifEmpty { null },
            "kategorie" to kategorie.ifEmpty { null },
            "verze" to verze,
            "sestaveni" to sestaveni,
            "cas" to cas,
            "zarizeni" to zarizeni,
            "ios" to ios,
            "jeTv" to false,
            "typTv" to "ios",
            "konzole" to "ps",
            "hra" to hra.ifEmpty { null },
            "jazykPrekladu" to jazykPrekladu,
            "jazykAplikace" to jazykAplikace,
            "tvPlatforma" to tvPlatforma.ifEmpty { null },
            "tvVerze" to tvVerze.ifEmpty { null },
        ))

    /** ZIP s `hlaseni.txt` a `info.json` jako base64 (Swift si ho rozbalí do Data a pošle). */
    fun zip(hlaseni: String, info: String): String =
        java.util.Base64.getEncoder().encodeToString(zipBajty(listOf(ReportUpload.ZIP_REPORT to hlaseni.encodeToByteArray(),
            ReportUpload.ZIP_INFO to info.encodeToByteArray())))

    /** Odpověď schránky → „K7M2-QX9P“ (kód pro vývojáře), nebo „!snd_e_…“ (klíč textu chyby). */
    fun odpoved(stav: Int, telo: String): String {
        val a = ReportUpload.answer(stav, telo)
        val kod = a.code
        return if (kod != null) ReportUpload.display(kod) else "!" + (a.error ?: ReportUpload.E_FAIL)
    }

    /** Druh balíku replik (hlavička X-ReCaption-Druh pro SberReplik). */
    val druhRepliky: String get() = ReportUpload.KIND_LINES

    /** Odpověď `GET <schránka>/v1/stav`: true = umí vlastní meze replik (posílat i častěji než 1× denně), null = nevíme. */
    fun serverUmiRepliky(json: String): Boolean? = cz.recaption.core.MiniJson.obj(json)?.let { it["repliky"] == true }

    /** Adresa schránky (bez /v1/nahrat) z obsahu `hlaseni.json` – pro dotaz na /v1/stav. */
    fun schranka(konfigurace: String): String? = ReportUpload.config(konfigurace)?.url

    /** Chyba sítě (bez odpovědi) – klíč textu. */
    val chybaSite: String get() = ReportUpload.E_NET

    // ---- ZIP bez komprese (stačí na pár kB textu; Kotlin pro iPhone java.util.zip nemá) ----

    internal fun zipBajty(soubory: List<Pair<String, ByteArray>>): ByteArray {
        val out = ArrayList<Byte>()
        val centralni = ArrayList<Byte>()
        fun u16(b: MutableList<Byte>, v: Int) { b.add((v and 0xFF).toByte()); b.add(((v shr 8) and 0xFF).toByte()) }
        fun u32(b: MutableList<Byte>, v: Long) { for (i in 0 until 4) b.add(((v shr (8 * i)) and 0xFF).toByte()) }
        val datum = ((2000 - 1980) shl 9) or (1 shl 5) or 1      // 1. 1. 2000 (jako balíčky pro TV)
        for ((jmeno, data) in soubory) {
            val n = jmeno.encodeToByteArray()
            val crc = crc32(data)
            val odsazeni = out.size.toLong()
            u32(out, 0x04034b50); u16(out, 20); u16(out, 0x0800); u16(out, 0); u16(out, 0); u16(out, datum)
            u32(out, crc); u32(out, data.size.toLong()); u32(out, data.size.toLong()); u16(out, n.size); u16(out, 0)
            out.addAll(n.toList()); out.addAll(data.toList())
            u32(centralni, 0x02014b50); u16(centralni, 20); u16(centralni, 20); u16(centralni, 0x0800); u16(centralni, 0)
            u16(centralni, 0); u16(centralni, datum); u32(centralni, crc); u32(centralni, data.size.toLong())
            u32(centralni, data.size.toLong()); u16(centralni, n.size); u16(centralni, 0); u16(centralni, 0)
            u16(centralni, 0); u16(centralni, 0); u32(centralni, 0); u32(centralni, odsazeni)
            centralni.addAll(n.toList())
        }
        val zacatekCentralni = out.size.toLong()
        out.addAll(centralni)
        u32(out, 0x06054b50); u16(out, 0); u16(out, 0); u16(out, soubory.size); u16(out, soubory.size)
        u32(out, centralni.size.toLong()); u32(out, zacatekCentralni); u16(out, 0)
        return out.toByteArray()
    }

    private val CRC_TABULKA = LongArray(256) { n ->
        var c = n.toLong()
        repeat(8) { c = if (c and 1L != 0L) 0xEDB88320L xor (c ushr 1) else c ushr 1 }
        c
    }

    internal fun crc32(data: ByteArray): Long {
        var c = 0xFFFFFFFFL
        for (b in data) c = CRC_TABULKA[((c xor b.toLong()) and 0xFF).toInt()] xor (c ushr 8)
        return c xor 0xFFFFFFFFL
    }
}
