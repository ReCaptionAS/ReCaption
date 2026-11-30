package cz.recaption

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import cz.recaption.core.AutoReport
import cz.recaption.core.NativeTrace
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pády, které Java nezachytí (`CrashLog`): pád v nativní části (spojení s konzolí, chiaki-ng) a zamrznutí
 * („Aplikace neodpovídá“). Android 11+ je po dalším spuštění vydá ([ActivityManager.getHistoricalProcessExitReasons]);
 * appka je pak pošle jako automatické hlášení ([AutoReportSender], jen technický otisk chyby). Od 27. 11. 2026.
 * Na starších Androidech nic. Běží jednou při spuštění, na vlastním vlákně (dotaz na systém).
 */
object ExitReasons {
    fun check(c: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        val ctx = c.applicationContext
        Thread({ try { run(ctx) } catch (_: Throwable) {} }, "tp-konec").apply { isDaemon = true; start() }
    }

    private fun run(ctx: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        val seen = Prefs.autoReportExitSeen(ctx)
        val am = ctx.getSystemService(ActivityManager::class.java) ?: return
        val list = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 10)
        val newest = list.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
        // první spuštění s touhle verzí: starší ukončení už nikoho nezajímají, jen si zapamatovat, kde se začíná
        if (seen == 0L) { Prefs.setAutoReportExitSeen(ctx, newest); return }
        val fresh = list.filter { it.timestamp > seen }.sortedBy { it.timestamp }
        if (fresh.isEmpty()) return
        Prefs.setAutoReportExitSeen(ctx, newest)
        // nejvýš jedno hlášení za spuštění – nejnovější závažné ukončení (zbytek by stejně zastavil odstup)
        val e = fresh.lastOrNull { it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || it.reason == ApplicationExitInfo.REASON_ANR }
            ?: return
        val native = e.reason == ApplicationExitInfo.REASON_CRASH_NATIVE
        val time = SimpleDateFormat("d. M. yyyy HH:mm:ss", Locale.US).format(Date(e.timestamp))
        val sb = StringBuilder()
        sb.append(time).append(" · ").append(if (native) "pád v nativní části" else "aplikace neodpovídá")
            .append(" · proces ").append(e.processName.substringAfter(':', "hlavní").take(30))
            .append(" · stav ").append(e.status)
        // číslo signálu slovy (TV TCL: vždy 4 = nedovolená instrukce, HONOR: 11)
        if (native) NativeTrace.signalName(e.status)?.let { sb.append(" (").append(it).append(')') }
        sb.append('\n')
        e.description?.takeIf { it.isNotBlank() }?.let { sb.append(it.take(300)).append('\n') }
        // proces skončil během zkoušky zařízení (spustil ji hráč) – ve kterém kroku
        cz.recaption.core.DeviceCheck.parse(DeviceCheckRunner.Files.read(DeviceCheckRunner.Files.journal(ctx)))?.takeIf { it.pid == e.pid }?.let { j ->
            (j.crashed ?: j.results.firstOrNull { it.outcome == cz.recaption.core.DeviceCheck.Outcome.CRASH }?.step)
                ?.let { sb.append("zkouška zařízení: krok ").append(it.id).append('\n') }
        }
        if (native) {
            // co v tu chvíli běželo v nativní části (čtení textu, překlad, dekodér) – Android 11 knihovnu neprozradí
            NativeTrace.describe(NativeStopa.previous, e.pid, e.timestamp).forEach { sb.append(it).append('\n') }
            // poslední chyby knihovny pro spojení – bez klíčů a výpisů dat
            val lib = try {
                Ps5Link.logFile(ctx).takeIf { it.exists() }?.readLines()?.takeLast(200).orEmpty()
            } catch (_: Throwable) { emptyList() }
            lib.filter { (it.contains("[E]") || it.contains("[W]")) && !it.contains("offset") &&
                listOf("Regist", "Key", "Morning", "Auth", "Nonce").none { k -> it.contains(k, ignoreCase = true) } }
                .takeLast(15).forEach { sb.append("knihovna: ").append(it.trim().take(160)).append('\n') }
        } else {
            val traces = try {
                // jen začátek výpisu (hlavní vlákno je nahoře) – nečíst celý několikamegabajtový soubor do paměti
                e.traceInputStream?.use { s ->
                    val buf = ByteArray(400_000); var n = 0
                    while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                    String(buf, 0, n, Charsets.UTF_8)
                }
            } catch (_: Throwable) { null }
            traces?.let { sb.append(AutoReport.mainThread(it)).append('\n') }
        }
        val clock = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(e.timestamp))
        AutoReportSender.maybeSend(ctx, if (native) AutoReport.REASON_NATIVE else AutoReport.REASON_ANR, sb.toString(), clock)
    }
}
