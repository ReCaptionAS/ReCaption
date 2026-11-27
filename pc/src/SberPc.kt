package cz.recaption.pc

import cz.recaption.core.LineBank
import cz.recaption.core.ReportUpload
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Sbírání textů ze hry jako `LineCollector` v aplikaci pro Android (výchozí zapnuto, jen s profilem hry, popis `ln_help`):
 * titulky, pokyny, úkoly, menu a tipy, které ReCaption přečetl a přeložil, se ukládají do `repliky.tsv` ve složce nástrojů
 * a občas se pošlou vývojáři (druh `repliky`, jen hra v hlavičce – nic o zařízení). Logika: `core/LineBank.kt`.
 * Vypnutí smaže všechno nasbírané. Zápis do paměti je levný, ukládání a odesílání běží na vlastním vlákně.
 */
internal object SberPc {
    private val bank = LineBank()
    private val soubor = File(Nastroje.slozka, "repliky.tsv")
    private val vlakno = Executors.newSingleThreadExecutor { r -> Thread(r, "pc-repliky").apply { isDaemon = true } }
    @Volatile private var nacteno = false
    @Volatile private var ulozeno = 0L
    @Volatile private var pokus = 0L
    @Volatile private var odesila = false

    private fun nacti() {
        if (nacteno) return
        val text = runCatching { soubor.takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull()
        synchronized(bank) { if (!nacteno) { bank.load(text); nacteno = true } }
    }

    /** (různých textů, čtení k odeslání) – pro Nastavení. */
    fun souhrn(): Pair<Int, Int> { nacti(); return synchronized(bank) { bank.size to bank.pendingCount } }

    /** Text ukázaný hráči ([druh] z [LineBank.KINDS]); [hra] = id profilu (univerzální se nesbírá). */
    fun pridej(nast: Nastaveni, hra: String, mluvci: String?, text: String, druh: String = LineBank.REPLIKA) {
        if (!nast.sber || hra == "all") return
        vlakno.execute {
            nacti()
            val ted = System.currentTimeMillis()
            val (zmena, ceka) = synchronized(bank) { bank.add(hra, "en", mluvci, text, ted, druh) to bank.pendingCount }
            if (!zmena) return@execute
            if (ted - ulozeno > 30_000) { ulozeno = ted; uloz() }
            if (!odesila && LineBank.due(ceka, nast.sberOdeslano, pokus, ted)) { pokus = ted; odesli(nast) }
        }
    }

    /** Konec čtení: uložit, co je v paměti. */
    fun uloz() = vlakno.execute { ulozHned() }

    private fun ulozHned() {
        val text = synchronized(bank) { if (!bank.dirty) return; bank.dirty = false; bank.save() }
        runCatching {
            soubor.parentFile?.mkdirs()
            val part = File(soubor.parentFile, soubor.name + ".part")
            part.writeText(text, Charsets.UTF_8)
            if (!part.renameTo(soubor)) { soubor.delete(); part.renameTo(soubor) }
        }.onFailure { synchronized(bank) { bank.dirty = true } }
    }

    /** Vypnutí: nic dalšího se nesbírá a nasbírané se smaže. */
    fun vypni(nast: Nastaveni) {
        nast.sber = false
        vlakno.execute { synchronized(bank) { bank.clear(); bank.dirty = false }; nacteno = true; soubor.delete() }
    }

    /** Odeslat teď (na vlákně sběru); [hotovo] dostane null = v pořádku / nic k odeslání, jinak klíč chyby. */
    fun odesliTed(nast: Nastaveni, hotovo: (String?) -> Unit) = vlakno.execute { nacti(); hotovo(odesli(nast)) }

    private fun odesli(nast: Nastaveni): String? {
        if (!nast.sber) return null
        odesila = true
        try {
            val (seznam, pocty) = synchronized(bank) { bank.pendingEntries().let { l -> l to l.map { it.count } } }
            if (seznam.isEmpty()) return null
            val tsv = LineBank.upload(seznam)
            val cfg = ReportUpload.config(stahni(ReportUpload.CONFIG_URL)) ?: return ReportUpload.E_OFF
            val hry = seznam.map { it.game }.distinct().joinToString(",")
            val info = ReportUpload.infoJson(listOf("druh" to ReportUpload.KIND_LINES, "format" to 1,
                "verze" to "${Os.POCITAC} ${VerzePc.NAZEV}", "verzeKod" to VerzePc.KOD, "hra" to hry,
                "replik" to seznam.size, "cteni" to pocty.sum()))
            val zip = ByteArrayOutputStream().also { out ->
                ZipOutputStream(out).use { z ->
                    z.putNextEntry(ZipEntry(ReportUpload.ZIP_LINES)); z.write(tsv.toByteArray(Charsets.UTF_8)); z.closeEntry()
                    z.putNextEntry(ZipEntry(ReportUpload.ZIP_INFO)); z.write(info.toByteArray(Charsets.UTF_8)); z.closeEntry()
                }
            }.toByteArray()
            if (zip.size > cfg.maxBytes) return ReportUpload.E_BIG
            val h = URL(cfg.uploadUrl).openConnection() as HttpURLConnection
            val odpoved = try {
                h.requestMethod = "POST"; h.doOutput = true; h.useCaches = false; h.instanceFollowRedirects = false
                h.connectTimeout = 15000; h.readTimeout = 60000
                h.setFixedLengthStreamingMode(zip.size)
                h.setRequestProperty("Content-Type", "application/zip")
                h.setRequestProperty(ReportUpload.HEADER_VERSION, VerzePc.KOD.toString())
                h.setRequestProperty(ReportUpload.HEADER_KIND, ReportUpload.KIND_LINES)
                // jen hra – žádné údaje o zařízení (slibuje to popis ln_help)
                h.setRequestProperty(ReportUpload.HEADER_GAME, hry.take(ReportUpload.HEADER_MAX))
                h.outputStream.use { it.write(zip) }
                val stav = h.responseCode
                ReportUpload.answer(stav, runCatching { (if (stav < 400) h.inputStream else h.errorStream)?.use { String(it.readNBytes(ReportUpload.MAX_ANSWER), Charsets.UTF_8) } }.getOrNull())
            } finally { h.disconnect() }
            if (!odpoved.ok) return odpoved.error ?: ReportUpload.E_FAIL
            synchronized(bank) { bank.markSent(seznam, pocty) }
            nast.sberOdeslano = System.currentTimeMillis()
            ulozHned()
            return null
        } catch (_: Throwable) {
            return ReportUpload.E_NET
        } finally { odesila = false }
    }

    private fun stahni(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 8000
            if (c.responseCode != 200) null else c.inputStream.use { String(it.readNBytes(ReportUpload.MAX_ANSWER), Charsets.UTF_8) }
        } finally { c.disconnect() }
    }.getOrNull()
}
