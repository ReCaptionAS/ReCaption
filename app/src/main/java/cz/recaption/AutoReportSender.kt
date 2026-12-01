package cz.recaption

import android.content.Context
import android.os.Build
import cz.recaption.core.AutoReport
import cz.recaption.core.DiagLog
import cz.recaption.core.ReportUpload
import cz.recaption.core.TvSchop
import cz.recaption.core.TvSender
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Appka si sama pošle hlášení u vybraných chyb ([AutoReport]) – bez dialogu, na vlastním vlákně, stejnou
 * cestou na server jako [ReportSender]. Volá se z místa, kde chyba nastane (`TranslatorService`, `CrashLog`,
 * [ExitReasons]); sama ověří volbu ([Prefs.autoReport]), adresu serveru a odstup od posledního odeslání
 * ([AutoReport.allowed], u závažných chyb [AutoReport.allowedSerious]) – co se nepovede, appka jen tiše zahodí,
 * tlačítko „Poslat vývojáři“ zůstává jako záloha.
 *
 * Posílá jen technický otisk chyby ([AutoReport.minimal], od 27. 11. 2026 kvůli GDPR) – ne celé hlášení:
 * verze aplikace a systému, model zařízení, typ TV, výpis chyby a technické řádky záznamu bez jmen a adres.
 */
object AutoReportSender {
    /** [crash] = výpis chyby (pád, zamrznutí), null = jen záznam událostí (výpadky spojení, zaseknuté čtení). */
    /** [crashClock] = čas pádu „HH:mm:ss“ (od systému, [ExitReasons]) – hlášení pak má i záznam těsně před pádem. */
    fun maybeSend(c: Context, reason: String, crash: String? = null, crashClock: String? = null) {
        val ctx = c.applicationContext
        // emulátor zkoušky na GitHubu (pád uvnitř ML Kit při stahování balíčku) by zaplnil seznam hlášení od testerů
        if (NetInfo.isEmulator || !Prefs.autoReport(ctx)) return
        val now = System.currentTimeMillis()
        // odstup se počítá od pokusu, ne od úspěchu – ať appka při výpadku sítě nezkouší pořád znovu
        if (reason in AutoReport.SERIOUS) {
            // závažná chyba: jiná projde hned (aspoň 10 min od minulé), stejná jednou za den, nejvýš 6 za den
            val sig = AutoReport.signature(reason, crash)
            if (!AutoReport.allowedSerious(now, Prefs.autoReportSerious(ctx), sig)) return
            Prefs.setAutoReportSerious(ctx, AutoReport.addSerious(Prefs.autoReportSerious(ctx), now, sig))
        } else {
            if (!AutoReport.allowed(now, Prefs.autoReportLastAny(ctx), Prefs.autoReportLastReason(ctx, reason))) return
            Prefs.setAutoReportLastAny(ctx, now)
            Prefs.setAutoReportLastReason(ctx, reason, now)
        }
        Thread({ send(ctx, reason, crash, crashClock) }, "tp-auto-hlaseni").apply { isDaemon = true; start() }
    }

    /** Jména, která se v hlášení nesmí objevit (konzole, TV, účty) – navíc ke klíčům z [DiagReport.secrets]. */
    private fun names(c: Context): List<String> {
        val out = mutableListOf<String>()
        out += DiagReport.secrets(c)
        Prefs.ps5Hosts(c).forEach { out += it.name }
        Prefs.ps5Host(c)?.let { out += it.name }
        out += Prefs.psnName(c)
        Prefs.phoneAccounts(c).forEach { out += it.name }
        runCatching { XboxAccount.gamertag(c) }.getOrNull()?.let { out += it }
        TvSender.lastSeen?.announce?.model?.let { out += it }
        return out.filter { it.isNotBlank() }
    }

    /** Technický otisk chyby ([AutoReport.minimal]). */
    private fun text(c: Context, reason: String, crash: String?, crashClock: String?): String {
        val events = EventFile.tail(1500).lines()
        val names = names(c)
        val before = crashClock?.let { AutoReport.beforeCrash(events, it, names) }.orEmpty()
        // varianta a typ APK (hlášení z TV TCL: 32bitová „box“) a dekodér videa z posledního běhu
        val running = (if (android.os.Process.is64Bit()) "64bit" else "32bit") + " · " + (System.getProperty("os.arch") ?: "?")
        return AutoReport.minimal(
            reason,
            listOf(
                "Aplikace" to "ReCaption ${BuildInfo.VERSION.removePrefix("verze ")} (${BuildInfo.VERSION_CODE})",
                "Varianta" to BuildConfig.FLAVOR,
                "Procesor" to (Build.SUPPORTED_ABIS?.joinToString("/") ?: "?"),
                "Běží jako" to running,
                "Dekodér" to (AutoReport.lastDecoder(before.ifEmpty { events }) ?: ""),
                "Systém" to "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
                "Zařízení" to (Build.MANUFACTURER + " " + Build.MODEL),
                "Typ TV" to Prefs.tvType(c).key,
            ),
            crash,
            events.takeLast(400),
            names,
        ) + AutoReport.beforeSection(before, crashClock.orEmpty()) + AutoReport.tvSchopSection(cz.recaption.core.TvSchop.read())
    }

    private fun send(ctx: Context, reason: String, crash: String?, crashClock: String?) {
        try {
            val cfgText = get(ReportUpload.CONFIG_URL)
            val cfg = ReportUpload.config(cfgText) ?: return
            val text = text(ctx, reason, crash, crashClock).toByteArray(Charsets.UTF_8)
            val info = info(ctx, reason).toByteArray(Charsets.UTF_8)
            val zip = pack(text, info)
            if (zip.size.toLong() > cfg.maxBytes) return
            val code = upload(ctx, cfg, zip, reason)
            // i k automatickému hlášení může vývojář odpovědět (DevReplyCheck)
            if (code != null) DevReplyCheck.remember(ctx, code)
            DiagLog.add("AUTOSEND|$reason|" + if (code != null) "ok" else "chyba")
        } catch (_: Throwable) {
            // tiše – automatické hlášení je jen navíc, nikdy nic jiného neshodí
        }
    }

    private fun pack(report: ByteArray, info: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.setLevel(Deflater.DEFAULT_COMPRESSION)
            fun put(name: String, data: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
            put(ReportUpload.ZIP_REPORT, report)
            put(ReportUpload.ZIP_INFO, info)
        }
        return out.toByteArray()
    }

    /**
     * Zkouška TV / Zkouška zařízení (aplikace v TV 1.6.18, Android TV): hráč zmáčkl Poslat → hned malé hlášení s řádkem
     * `TVSCHOP|…` (důvod [TvSchop.REASON]; bez limitů automatických hlášení – ty hlídají chyby, tohle je výslovná žádost).
     * [details] = čitelný výpis pod řádkem. Vrací kód hlášení, nebo null. Volat mimo hlavní vlákno.
     */
    fun sendCheck(c: Context, line: String, details: String = ""): String? = try {
        val ctx = c.applicationContext
        val cfg = ReportUpload.config(get(ReportUpload.CONFIG_URL))
        if (cfg == null) null else {
            val text = ("Zkouška schopností (" + TvSchop.REASON + ")\n" + AutoReport.tvSchopSection(line) +
                (if (details.isNotBlank()) "\n" + AutoReport.scrub(details, emptyList()).take(4000) + "\n" else "")).toByteArray(Charsets.UTF_8)
            val zip = pack(text, info(ctx, TvSchop.REASON).toByteArray(Charsets.UTF_8))
            if (zip.size.toLong() > cfg.maxBytes) null
            else upload(ctx, cfg, zip, TvSchop.REASON, tvInfo = listOfNotNull(TvSchop.value(line, "platforma"), TvSchop.value(line, "aplikace")).joinToString(" "))
                ?.also { DiagLog.add("AUTOSEND|${TvSchop.REASON}|ok") }
        }
    } catch (_: Throwable) { null }

    /** `info.json`: jen to, co je v hlášení nahoře (verze, systém, model zařízení, typ TV), navíc `auto`/`duvod`. */
    private fun info(c: Context, reason: String): String = ReportUpload.infoJson(listOf(
        "verze" to BuildInfo.VERSION.removePrefix("verze "),
        "verzeKod" to BuildInfo.VERSION_CODE,
        "cas" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date()),
        "zarizeni" to (Build.MANUFACTURER + " " + Build.MODEL),
        "androidSdk" to Build.VERSION.SDK_INT,
        "typTv" to Prefs.tvType(c).key,
        "auto" to true,
        "duvod" to reason,
    ))

    private fun headerSafe(s: String?): String? =
        s?.trim()?.filter { it.code >= 32 }?.take(ReportUpload.HEADER_MAX)?.takeIf { it.isNotEmpty() }

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        return try {
            if (c.responseCode != 200) null else readSome(c.inputStream)
        } finally { c.disconnect() }
    }

    private fun readSome(s: InputStream?): String? = s?.use { inp ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (out.size() <= ReportUpload.MAX_ANSWER) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
        if (out.size() > ReportUpload.MAX_ANSWER) null else out.toString("UTF-8")
    }

    /** Odeslat; vrátí kód hlášení ze serveru, nebo null. */
    private fun upload(c: Context, cfg: ReportUpload.Config, zip: ByteArray, reason: String, tvInfo: String? = null): String? {
        val h = URL(cfg.uploadUrl).openConnection() as HttpURLConnection
        return try {
            h.requestMethod = "POST"
            h.doOutput = true
            h.useCaches = false
            h.instanceFollowRedirects = false
            h.connectTimeout = 15000
            h.readTimeout = 30000
            h.setFixedLengthStreamingMode(zip.size)
            h.setRequestProperty("Content-Type", "application/zip")
            h.setRequestProperty(ReportUpload.HEADER_VERSION, BuildInfo.VERSION_CODE.toString())
            h.setRequestProperty(ReportUpload.HEADER_KIND, ReportUpload.KIND_REPORT)
            h.setRequestProperty(ReportUpload.HEADER_AUTO, "1")
            h.setRequestProperty(ReportUpload.HEADER_REASON, reason)
            // jen model zařízení a typ TV (ne model TV ani hra) – stejné údaje jako v hlášení
            headerSafe(Build.MANUFACTURER + " " + Build.MODEL)?.let { h.setRequestProperty(ReportUpload.HEADER_DEVICE, it) }
            headerSafe(Prefs.tvType(c).key)?.let { h.setRequestProperty(ReportUpload.HEADER_TV_TYPE, it) }
            // Zkouška TV: platforma a verze aplikace v TV (sloupec TV na /hlaseni, filtr v ci/tv-schopnosti.py)
            headerSafe(tvInfo)?.let { h.setRequestProperty(ReportUpload.HEADER_TV_INFO, it) }
            h.outputStream.use { it.write(zip) }
            val status = h.responseCode
            if (status != 200 && status != 201) null
            else ReportUpload.answer(status, try { readSome(h.inputStream) } catch (_: Throwable) { null }).code
        } finally { h.disconnect() }
    }
}
