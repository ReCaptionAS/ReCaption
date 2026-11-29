package cz.recaption

import android.content.Context
import cz.recaption.core.LgDevTime
import cz.recaption.core.LgInstall
import cz.recaption.core.TvType
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

/**
 * Vývojářský režim TV LG: kolik dní zbývá (dotaz na službu LG s klíčem relace z TV, nejvýš jednou za hodinu)
 * a prodloužení jednou denně – to jen se zapnutou volbou „Prodlužovat vývojářský režim“ a typem TV LG.
 * Dotazy běží na vlastním vlákně; adresa s klíčem relace se nikam nezapisuje.
 */
object LgDevMode {
    /** Poslední zjištění času se nepovedlo. */
    @Volatile var failed = false
        private set
    /** Poslední prodloužení se nepovedlo. */
    @Volatile var renewFailed = false
        private set

    private val checking = AtomicBoolean(false)
    private val renewing = AtomicBoolean(false)
    private val TOKEN = Regex("[A-Za-z0-9]{8,256}")
    private const val TIMEOUT_MS = 8000
    private const val BODY_MAX = 16_384

    /** Čerstvý zjištěný čas režimu poslední TV, jinak null. */
    fun known(context: Context): LgDevTime? {
        val v = LgVault(context)
        val ip = v.lastIp
        if (ip.isEmpty()) return null
        return v.devTime(ip)?.takeIf { it.fresh(System.currentTimeMillis()) }
    }

    fun hasSession(context: Context): Boolean {
        val v = LgVault(context)
        val ip = v.lastIp
        return ip.isNotEmpty() && v.token(ip) != null
    }

    /** Zjistit zbývající čas (ručně kdykoli, jinak nejvýš jednou za hodinu). [done] přijde z vlákna na pozadí. */
    fun refresh(context: Context, manual: Boolean, done: () -> Unit) {
        val v = LgVault(context)
        val ip = v.lastIp
        if (ip.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!LgDevTime.shouldRefresh(v.lastTry(ip), now, manual)) return
        val token = v.token(ip) ?: return
        if (!checking.compareAndSet(false, true)) return
        v.setLastTry(ip, now)
        background("tp-lg-devmode") {
            try {
                val t = LgDevTime.parse(ask(LgInstall.CHECK_URL, token), System.currentTimeMillis())
                if (v.token(ip) == token) v.saveDevTime(ip, t)
                failed = false
            } catch (_: Exception) {
                failed = true
            } finally {
                checking.set(false)
                done()
            }
        }
    }

    /** Prodloužit režim (jen se zapnutou volbou, nejvýš jednou denně). [done] jen když se opravdu ptalo. */
    fun renew(context: Context, done: (() -> Unit)? = null) {
        if (!Prefs.lgDevRenew(context) || Prefs.tvType(context) != TvType.LG) return
        val v = LgVault(context)
        val ip = v.lastIp
        if (ip.isEmpty()) return
        if (!LgDevTime.shouldRenew(v.renewTry(ip), System.currentTimeMillis(), v.devTime(ip))) return
        if (!renewing.compareAndSet(false, true)) return
        background("tp-lg-renew") {
            val start = System.currentTimeMillis()
            var asked = false
            try {
                val token = v.token(ip)
                if (token == null) {
                    v.setRenewTry(ip, LgDevTime.failedTry(start))   // další pokus za 3 h
                } else {
                    asked = true
                    v.setRenewTry(ip, start)
                    extend(v, ip, token, start)
                }
            } finally {
                renewing.set(false)
                if (asked) done?.invoke()
            }
        }
    }

    private fun extend(v: LgVault, ip: String, token: String, start: Long) {
        try {
            LgDevTime.renewed(ask(LgInstall.RESET_URL, token))
            renewFailed = false
            log("LGDEV|renew|ok")
        } catch (e: Exception) {
            renewFailed = true
            v.setRenewTry(ip, LgDevTime.failedTry(start))
            log("LGDEV|renew|chyba " + reason(e))
            return
        }
        // nový čas hned po prodloužení; nepovede se = nevadí
        try {
            val now = System.currentTimeMillis()
            val t = LgDevTime.parse(ask(LgInstall.CHECK_URL, token), now)
            if (v.token(ip) == token) { v.saveDevTime(ip, t); v.setLastTry(ip, now) }
            failed = false
        } catch (_: Exception) {}
    }

    /** Důvod do záznamu: jen naše popisy (bez zprávy prázdný), jinak jméno třídy – nikdy adresa ani klíč relace. */
    private fun reason(e: Exception): String =
        if (e is IllegalArgumentException || e is IllegalStateException) e.message.orEmpty()
        else e.javaClass.simpleName

    private fun log(line: String) {
        try { EventFile.add(line) } catch (_: Throwable) {}
        try { cz.recaption.core.DiagLog.add(line) } catch (_: Throwable) {}
    }

    private fun background(name: String, work: () -> Unit) =
        Thread(work, name).apply { isDaemon = true }.start()

    /** GET na službu LG s klíčem relace; vrací tělo odpovědi. */
    private fun ask(base: String, token: String): String {
        require(token.matches(TOKEN)) { "LG: tvar klíče relace" }
        val conn = URL(base + token).openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            val code = conn.responseCode
            if (code != 200) throw IllegalStateException("LG: http $code")
            val body = conn.inputStream.use { input ->
                cz.recaption.core.LgWire.readCapped(input, BODY_MAX, {}) { IllegalArgumentException("LG: odpověď je moc dlouhá") }
            }
            return String(body, Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }
}
