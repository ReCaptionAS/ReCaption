package cz.recaption

import android.content.Context
import cz.recaption.core.DevReplies
import cz.recaption.core.DiagLog
import cz.recaption.core.ReportUpload
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Odpovědi vývojáře na hlášení (od 29. 11. 2026, logika a popis v [DevReplies]): pamatuje si kódy odeslaných hlášení
 * (Poslat vývojáři i automatické hlášení) a při otevření aplikace se nejvýš 1× za 30 min zeptá serveru, jestli k nim
 * vývojář něco napsal. Vlastní SharedPreferences `odpovedi_vyvojare` (nic z existujícího nastavení se nemění).
 * Dotaz nese jen ty kódy – nic jiného se neposílá; bez odeslaného hlášení se neptá vůbec.
 */
object DevReplyCheck {
    private const val PREFS = "odpovedi_vyvojare"
    private const val K_CODES = "kody"
    private const val K_REPLIES = "odpovedi"
    private const val K_ASKED = "dotaz_cas"
    private const val K_FAILED = "dotaz_chyba"
    private val running = AtomicBoolean(false)

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Po úspěšném odeslání hlášení: zapamatovat kód (nejvýš 30 posledních, 60 dní). */
    fun remember(c: Context, code: String?) {
        try {
            synchronized(this) {
                val s = sp(c)
                s.edit().putString(K_CODES, DevReplies.remember(s.getString(K_CODES, null), code, System.currentTimeMillis())).apply()
            }
        } catch (_: Throwable) {}
    }

    /** Všechny uložené odpovědi (nejnovější první) – čte jen malý text ze SharedPreferences. */
    fun all(c: Context): List<DevReplies.Reply> = try { DevReplies.replies(sp(c).getString(K_REPLIES, null)) } catch (_: Throwable) { emptyList() }

    fun unread(c: Context): List<DevReplies.Reply> = DevReplies.unread(all(c))

    fun markRead(c: Context, code: String) {
        synchronized(this) {
            val s = sp(c)
            s.edit().putString(K_REPLIES, DevReplies.serializeReplies(DevReplies.markRead(all(c), code))).apply()
        }
    }

    /**
     * Při otevření aplikace: když jsou kódy a od posledního dotazu uplynulo 30 min (po chybě 10), zeptá se na pozadí.
     * [onNew] (z vlákna na pozadí) jen když přibyla nepřečtená odpověď.
     */
    fun maybeCheck(c: Context, onNew: () -> Unit) {
        val ctx = c.applicationContext
        val now = System.currentTimeMillis()
        val s = sp(ctx)
        val codes = DevReplies.active(DevReplies.codes(s.getString(K_CODES, null)), now)
        if (!DevReplies.shouldAsk(codes, s.getLong(K_ASKED, 0), s.getBoolean(K_FAILED, false), now)) return
        if (!running.compareAndSet(false, true)) return
        s.edit().putLong(K_ASKED, now).apply()
        Thread({
            var ok = false
            try {
                val cfg = ReportUpload.config(get(ReportUpload.CONFIG_URL))
                if (cfg != null) {
                    val fetched = DevReplies.parse(post(cfg.url + DevReplies.PATH, DevReplies.request(codes)), codes.map { it.code })
                    if (fetched != null) {
                        ok = true
                        val before: Set<Pair<String, String>>
                        val after: List<DevReplies.Reply>
                        synchronized(this) {
                            val old = all(ctx)
                            before = DevReplies.unread(old).map { it.code to it.time }.toSet()
                            after = DevReplies.merge(old, fetched, System.currentTimeMillis())
                            sp(ctx).edit().putString(K_REPLIES, DevReplies.serializeReplies(after)).apply()
                        }
                        val news = DevReplies.unread(after).count { (it.code to it.time) !in before }
                        DiagLog.add("REPLY|kódů ${codes.size} · odpovědí ${fetched.size} · nových $news")
                        if (news > 0) onNew()
                    }
                }
            } catch (_: Throwable) {
            } finally {
                if (!ok) DiagLog.add("REPLY|dotaz se nepovedl")
                sp(ctx).edit().putBoolean(K_FAILED, !ok).apply()
                running.set(false)
            }
        }, "tp-odpovedi").apply { isDaemon = true; start() }
    }

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        return try { if (c.responseCode != 200) null else readSome(c.inputStream, ReportUpload.MAX_ANSWER) } finally { c.disconnect() }
    }

    private fun post(url: String, body: String): String? {
        val data = body.toByteArray(Charsets.UTF_8)
        val h = URL(url).openConnection() as HttpURLConnection
        return try {
            h.requestMethod = "POST"
            h.doOutput = true
            h.useCaches = false
            h.instanceFollowRedirects = false
            h.connectTimeout = 8000; h.readTimeout = 10000
            h.setFixedLengthStreamingMode(data.size)
            h.setRequestProperty("Content-Type", "application/json")
            h.setRequestProperty(ReportUpload.HEADER_VERSION, BuildInfo.VERSION_CODE.toString())
            h.outputStream.use { it.write(data) }
            if (h.responseCode != 200) null else readSome(h.inputStream, DevReplies.MAX_ANSWER)
        } finally { h.disconnect() }
    }

    private fun readSome(s: InputStream?, max: Int): String? = s?.use { inp ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (out.size() <= max) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
        if (out.size() > max) null else out.toString("UTF-8")
    }
}
