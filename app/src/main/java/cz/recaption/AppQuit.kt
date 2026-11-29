package cz.recaption

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import cz.recaption.core.DiagLog

/**
 * Ukončení celé appky (⚙ → Obecné „Ukončit aplikaci“ a od 1.4.2 tlačítko Ukončit v notifikaci překladu i zobrazovače,
 * přání majitele): zastaví záznam snímků, překlad, zobrazovač a stránku pro nastavení z telefonu, zavře všechny
 * otevřené obrazovky appky (i z výpisu posledních aplikací) a nakonec ukončí proces – na pozadí pak nic neběží.
 */
object AppQuit {
    fun quit(c: Context, why: String) {
        DiagLog.add("STOP|$why")
        try { SnapRecorder.stop(why) } catch (_: Throwable) {}
        // služby by jinak držely proces a notifikaci
        TranslatorService.stopReason = why
        try { c.stopService(Intent(c, TranslatorService::class.java)) } catch (_: Throwable) {}
        try { c.stopService(Intent(c, DisplayService::class.java)) } catch (_: Throwable) {}
        try { RemoteHost.stop() } catch (_: Throwable) {}
        // otevřené obrazovky (z notifikace nemáme odkaz na aktivitu) – zavřít úlohy appky
        try { c.getSystemService(ActivityManager::class.java)?.appTasks?.forEach { it.finishAndRemoveTask() } } catch (_: Throwable) {}
        Handler(Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 300)
    }
}
