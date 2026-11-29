package cz.recaption

import android.content.Context
import cz.recaption.core.LgDevTime
import cz.recaption.core.LgInstall
import cz.recaption.core.LgWire
import cz.recaption.core.TvType
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

/**
 * Zbývající dny vývojářského režimu TV LG (dotaz na službu LG nejvýš 1× za hodinu) a jeho
 * prodloužení – to jen se zapnutou volbou, nejvýš 1× denně. Adresa s klíčem relace se nikam nezapisuje.
 */
object LgDevMode {
    private const val TIMEOUT_MS = 8000
    private const val BODY_MAX = 16_384
    private val TOKEN = Regex("[A-Za-z0-9]{8,256}")

    /** Poslední zjištění času se nepovedlo. */
    @Volatile var failed: Boolean = false
        private set

    /** Poslední prodloužení se nepovedlo. */
    @Volatile var renewFailed: Boolean = false
        private set

    private val checking = AtomicBoolean(false)
    private val renewing = AtomicBoolean(false)

    /** Čerstvě zjištěný zbývající čas poslední TV, jinak null. */
    fun known(context: Context): LgDevTime? {
        val vault = LgVault(context)
        val ip = vault.lastIp
        if (ip.isEmpty()) return null
        return vault.devTime(ip)?.takeIf { it.fresh(System.currentTimeMillis()) }
    }

    /** Je uložený klíč relace vývojářského režimu poslední TV? */
    fun hasSession(context: Context): Boolean {
        val vault = LgVault(context)
        val ip = vault.lastIp
        return ip.isNotEmpty() && vault.token(ip) != null
    }

    /** Zjistí zbývající čas režimu ([done] se volá z vlákna na pozadí). */
    fun refresh(context: Context, manual: Boolean, done: () -> Unit) {
        val vault = LgVault(context)
        val ip = vault.lastIp
        if (ip.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!LgDevTime.shouldRefresh(vault.lastTry(ip), now, manual)) return
        val token = vault.token(ip) ?: return
        if (!checking.compareAndSet(false, true)) return
        vault.setLastTry(ip, now)
        thread("tp-lg-devmode") {
            try {
                val t = LgDevTime.parse(ask(LgInstall.CHECK_URL, token), now)
                if (vault.token(ip) == token) vault.saveDevTime(ip, t)
                failed = false
            } catch (_: Exception) {
                failed = true
            } finally {
                checking.set(false)
                done()
            }
        }
    }

    /** Prodlouží vývojářský režim, je-li zapnutá volba a je čas ([done] jen když se opravdu ptalo). */
    fun renew(context: Context, done: (() -> Unit)? = null) {
        if (!Prefs.lgDevRenew(context) || Prefs.tvType(context) != TvType.LG) return
        val vault = LgVault(context)
        val ip = vault.lastIp
        if (ip.isEmpty()) return
        val start = System.currentTimeMillis()
        if (!LgDevTime.shouldRenew(vault.renewTry(ip), start, vault.devTime(ip))) return
        if (!renewing.compareAndSet(false, true)) return
        thread("tp-lg-renew") {
            var asked = false
            try {
                val token = vault.token(ip)
                if (token == null) {
                    vault.setRenewTry(ip, LgDevTime.failedTry(start))
                    return@thread
                }
                asked = true
                vault.setRenewTry(ip, start)
                try {
                    LgDevTime.renewed(ask(LgInstall.RESET_URL, token))
                    renewFailed = false
                    log("LGDEV|renew|ok")
                    try {
                        val now = System.currentTimeMillis()
                        val t = LgDevTime.parse(ask(LgInstall.CHECK_URL, token), now)
                        if (vault.token(ip) == token) {
                            vault.saveDevTime(ip, t)
                            vault.setLastTry(ip, now)
                        }
                        failed = false
                    } catch (_: Exception) {
                        // nový čas se zjistí příště
                    }
                } catch (e: Exception) {
                    renewFailed = true
                    vault.setRenewTry(ip, LgDevTime.failedTry(start))
                    val why = if (e is IllegalArgumentException || e is IllegalStateException) e.message
                        ?: e.javaClass.simpleName else e.javaClass.simpleName
                    log("LGDEV|renew|chyba $why")
                }
            } finally {
                renewing.set(false)
                if (asked) done?.invoke()
            }
        }
    }

    private fun thread(name: String, body: () -> Unit) {
        Thread(body, name).apply { isDaemon = true }.start()
    }

    private fun log(line: String) {
        try { EventFile.add(line) } catch (_: Throwable) {}
        try { cz.recaption.core.DiagLog.add(line) } catch (_: Throwable) {}
    }

    /** Dotaz na službu LG s klíčem relace; vrací tělo odpovědi. */
    private fun ask(base: String, token: String): String {
        require(TOKEN.matches(token)) { "LG: tvar klíče relace" }
        val c = URL(base + token).openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = TIMEOUT_MS
            c.readTimeout = TIMEOUT_MS
            val code = c.responseCode
            check(code == 200) { "LG: http $code" }
            val body = c.inputStream.use { input ->
                LgWire.readCapped(input, BODY_MAX, {}) { IllegalArgumentException("LG: odpověď je moc dlouhá") }
            }
            return String(body, Charsets.UTF_8)
        } finally {
            c.disconnect()
        }
    }
}
