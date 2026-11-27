package cz.recaption

import android.content.Context
import android.os.Build
import cz.recaption.core.AutoReport
import cz.recaption.core.DiagLog
import cz.recaption.core.ReportUpload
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
 * cestou na server jako [ReportSender] (jen „hlášení“, bez dávky snímků). Volá se z místa, kde chyba
 * nastane (`TranslatorService`, `CrashLog`); sama ověří volbu ([Prefs.autoReport]), adresu serveru a
 * odstup od posledního odeslání ([AutoReport.allowed]) – co se nepovede, appka jen tiše zahodí, tlačítko
 * „Poslat vývojáři“ zůstává jako záloha.
 */
object AutoReportSender {
    /** [reportText] = už hotové hlášení (po pádu appka posílá to z minulého běhu), null = sestaví se aktuální. */
    fun maybeSend(c: Context, reason: String, reportText: String? = null) {
        val ctx = c.applicationContext
        // emulátor zkoušky na GitHubu (pád uvnitř ML Kit při stahování balíčku) by zaplnil seznam hlášení od testerů
        if (NetInfo.isEmulator || !Prefs.autoReport(ctx)) return
        val now = System.currentTimeMillis()
        if (!AutoReport.allowed(now, Prefs.autoReportLastAny(ctx), Prefs.autoReportLastReason(ctx, reason))) return
        // odstup se počítá od pokusu, ne od úspěchu – ať appka při výpadku sítě nezkouší pořád znovu
        Prefs.setAutoReportLastAny(ctx, now)
        Prefs.setAutoReportLastReason(ctx, reason, now)
        Thread({ send(ctx, reason, reportText) }, "tp-auto-hlaseni").apply { isDaemon = true; start() }
    }

    private fun send(ctx: Context, reason: String, reportText: String?) {
        try {
            val cfgText = get(ReportUpload.CONFIG_URL)
            val cfg = ReportUpload.config(cfgText) ?: return
            val text = (reportText ?: DiagReport.build(ctx).full).toByteArray(Charsets.UTF_8)
            val info = info(ctx, reason).toByteArray(Charsets.UTF_8)
            val zip = pack(text, info)
            if (zip.size.toLong() > cfg.maxBytes) return
            val ans = upload(ctx, cfg, zip, reason)
            DiagLog.add("AUTOSEND|$reason|" + if (ans) "ok" else "chyba")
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

    /** `info.json`: stejné technické údaje jako u ručního hlášení, navíc `auto`/`duvod`. */
    private fun info(c: Context, reason: String): String {
        val tv = TvSender.lastSeen?.announce
        return ReportUpload.infoJson(listOf(
            "verze" to BuildInfo.VERSION.removePrefix("verze "),
            "verzeKod" to BuildInfo.VERSION_CODE,
            "cas" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date()),
            "zarizeni" to (Build.MANUFACTURER + " " + Build.MODEL),
            "androidSdk" to Build.VERSION.SDK_INT,
            "jeTv" to Prefs.isTv(c),
            "typTv" to Prefs.tvType(c).key,
            "konzole" to Prefs.console(c).code,
            "hra" to Prefs.gameId(c),
            "jazykPrekladu" to Prefs.lang(c).code,
            "jazykAplikace" to Prefs.uiLang(c).code,
            "tvPlatforma" to tv?.platform,
            "tvVerze" to tv?.version,
            "auto" to true,
            "duvod" to reason,
        ))
    }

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

    private fun upload(c: Context, cfg: ReportUpload.Config, zip: ByteArray, reason: String): Boolean {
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
            val tv = TvSender.lastSeen?.announce
            headerSafe(Build.MANUFACTURER + " " + Build.MODEL)?.let { h.setRequestProperty(ReportUpload.HEADER_DEVICE, it) }
            headerSafe(Prefs.tvType(c).key)?.let { h.setRequestProperty(ReportUpload.HEADER_TV_TYPE, it) }
            headerSafe(listOfNotNull(tv?.platform, tv?.version).joinToString(" "))?.let { h.setRequestProperty(ReportUpload.HEADER_TV_INFO, it) }
            headerSafe(Prefs.gameId(c).takeIf { it != "all" })?.let { h.setRequestProperty(ReportUpload.HEADER_GAME, it) }
            h.outputStream.use { it.write(zip) }
            val status = h.responseCode
            status == 200 || status == 201
        } finally { h.disconnect() }
    }
}
