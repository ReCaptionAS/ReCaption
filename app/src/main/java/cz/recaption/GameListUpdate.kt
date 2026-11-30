package cz.recaption

import android.content.Context
import android.util.Log
import cz.recaption.core.DiagLog
import cz.recaption.core.GameListFetch
import cz.recaption.core.GameListJson
import cz.recaption.core.GameProfiles
import cz.recaption.core.ReadyLines
import cz.recaption.core.ReadyStore
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Seznam her (profily: jména, postavy s rodem, pojmy, nápisy, menu…) jako třetí aktualizace vedle aplikace
 * a aplikace v TV. Data her v aplikaci ani ve veřejném repu nejsou – stahují se z našeho serveru ([GameListFetch]).
 * Dokud žádný seznam stažený není, jede univerzální profil bez jmen a aplikace se o stažení pokusí sama
 * (při otevření aplikace i při spuštění překladu, nejvýš jednou za 2 min), bez ohledu na volbu „Seznam her automaticky“.
 * Volba hráče (`Prefs.gameId`) se nikdy nemění – hra, která v seznamu chybí, jede s univerzálním profilem.
 */
object GameListUpdate {
    private const val FILE = "hry-profily.json"
    /** Automatická kontrola nejvýš jednou za 6 h (od 1.00 vždy – volba „Seznam her automaticky“ zmizela). */
    private const val AUTO_EVERY_MS = 6 * 3600_000L
    /** Bez staženého seznamu se zkouší znovu nejdřív po 2 min (aplikace i služba). */
    private const val NEEDED_EVERY_MS = 2 * 60_000L
    @Volatile private var lastTry = 0L

    enum class State { IDLE, CHECKING, UPDATED, CURRENT, FAILED }

    /** Stav pro řádek v Titulky → Hra (čte se z paměti, nic se nepočítá). */
    @Volatile var state = State.IDLE
        private set

    private fun log(msg: String) { Log.i("TP_TEST", "GAMES|$msg"); DiagLog.add("GAMES|$msg"); EventFile.add("GAMES|$msg") }

    private fun file(c: Context) = File(c.filesDir, FILE)

    /** Soubor hotových překladů pro hru a dvojici jazyků ([ReadyLines], od 1.4.x). */
    private fun readyFile(c: Context, key: String) = File(c.filesDir, "hotove-$key.txt")

    /** Klíč hotových překladů podle nastavení (zvolená hra, „Překládat z“, jazyk překladu); null = univerzální profil. */
    private fun readyKey(c: Context): Triple<String, String, String>? {
        val game = Prefs.gameId(c).takeIf { it != GameProfiles.UNIVERSAL.id } ?: return null
        return Triple(game, Prefs.sourceLang(c).code, Prefs.lang(c).code)
    }

    /** Hotové překlady jsou pro tuto hru a jazyky ohlášené, ale v paměti nejsou (ani uložené) → stáhnout hned. */
    private fun readyMissing(c: Context): Boolean {
        val (g, s, t) = readyKey(c) ?: return false
        return GameProfiles.catalog.readyFor(g, s, t) != null && ReadyStore.of(g, s, t) == null
    }

    /**
     * Načte uložené hotové překlady pro současné nastavení do paměti (jiné dvojice z paměti pustí). Volat mimo
     * hlavní vlákno (čtení souboru ~stovky ms). true = v paměti se něco změnilo (slovník se má sestavit znovu).
     */
    fun loadReady(c: Context): Boolean {
        val k = readyKey(c)
        val key = k?.let { ReadyLines.key(it.first, it.second, it.third) }
        var changed = false
        // jiná hra nebo jazyk → ostatní soubory z paměti pryč (desítky tisíc vět)
        for (r in ReadyStore.keys()) if (r != key) { ReadyStore.remove(r); changed = true }
        if (k == null || key == null || ReadyStore.of(k.first, k.second, k.third) != null) return changed
        val f = readyFile(c, key)
        if (!f.exists() || f.length() > ReadyLines.MAX_SIZE * 3L) return changed
        val t0 = System.currentTimeMillis()
        val r = try { ReadyLines.parse(f.readText(Charsets.UTF_8), k.first, k.second, k.third) } catch (_: Throwable) { null }
        if (r == null) { log("hotove ulozene neplatne $key"); return changed }
        ReadyStore.put(r)
        log("hotove nacteno $key v${r.version} (${r.size}) ${System.currentTimeMillis() - t0}ms")
        return true
    }

    /** Hotové překlady pro současné nastavení na pozadí (po otevření aplikace, změně hry nebo jazyka); běžící překlad je převezme. */
    fun loadReadyAsync(c: Context) {
        if (readyLoading) return
        readyLoading = true
        val app = c.applicationContext
        Thread({
            val changed = try { loadReady(app) } catch (_: Throwable) { false } finally { readyLoading = false }
            if (changed) reloadService(app)
        }, "hotove-preklady").start()
    }
    @Volatile private var readyLoading = false

    /** Jsou hotové překlady pro současné nastavení v paměti tak, jak mají (nic k načtení ani k puštění)? */
    fun readyLoaded(c: Context): Boolean {
        val k = readyKey(c)
        val key = k?.let { ReadyLines.key(it.first, it.second, it.third) }
        if (ReadyStore.keys().any { it != key }) return false
        return k == null || ReadyStore.of(k.first, k.second, k.third) != null || !readyFile(c, key!!).exists()
    }

    private fun reloadService(app: Context) {
        if (TranslatorService.running) try {
            app.startService(android.content.Intent(app, TranslatorService::class.java).setAction(TranslatorService.ACTION_RELOAD))
        } catch (_: Throwable) {}
    }

    /** Nové hotové překlady ze serveru, jsou-li ohlášené novější než uložené (běží ve vlákně [check]). true = nové. */
    private fun syncReady(c: Context): Boolean {
        loadReady(c)
        val (g, s, t) = readyKey(c) ?: return false
        val r = GameListFetch.ready(GameProfiles.catalog, g, s, t, ReadyStore.version(g, s, t), ::get)
        log(r.detail)
        if (r.outcome != GameListFetch.Outcome.UPDATED) return false
        val lines = r.lines ?: return false
        val f = readyFile(c, lines.key)
        val tmp = File(c.filesDir, f.name + ".part")
        tmp.writeText(r.text!!, Charsets.UTF_8)
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw java.io.IOException("rename") }
        ReadyStore.put(lines)
        return true
    }

    /** Při spuštění aplikace: uložený stažený seznam, když je novější než vestavěný a jde přečíst. */
    fun load(c: Context) {
        try {
            val f = file(c)
            if (!f.exists() || f.length() > GameListJson.MAX_SIZE * 3L) return
            val r = GameListJson.parse(f.readText(Charsets.UTF_8), BuildInfo.VERSION_CODE)
            val cat = r.catalog
            if (cat != null && cat.version > GameProfiles.BUILTIN.version) GameProfiles.use(cat)
            else log("ulozeny nepouzit: ${r.problem ?: "verze ${r.version}"}")
        } catch (t: Throwable) { log("load ${t.javaClass.simpleName}") }
        loadReadyAsync(c)
    }

    /**
     * Automatická kontrola (po otevření aplikace a při spuštění překladu): bez staženého seznamu vždy (nejvýš jednou
     * za 2 min), jinak nejvýš jednou za 6 h (od 1.00 vždy, přání majitele); jen se sítí.
     */
    fun maybeAuto(c: Context, done: (Boolean) -> Unit) {
        if (state == State.CHECKING) return
        val now = System.currentTimeMillis()
        // hotové překlady ohlášené pro zvolenou hru a jazyky, ale nestažené (nová hra / jazyk) → hned, jen ne častěji než za 2 min
        if (GameProfiles.catalog.downloaded && readyMissing(c)) {
            // uložený soubor jen načíst (bez sítě); stahuje se, jen když uložený není
            val key = readyKey(c)?.let { ReadyLines.key(it.first, it.second, it.third) }
            if (key != null && readyFile(c, key).exists()) { loadReadyAsync(c); return }
            if (now - lastTry in 0 until NEEDED_EVERY_MS) return
        } else if (!GameProfiles.catalog.downloaded) {
            if (now - lastTry in 0 until NEEDED_EVERY_MS) return
        } else {
            if (now - Prefs.gamesChecked(c) in 0 until AUTO_EVERY_MS) return
        }
        if (!online(c)) return
        check(c, done)
    }

    /**
     * Zjistí verzi na serveru a novější seznam stáhne, ověří, uloží a začne používat. Běží na pozadí;
     * [done] dostane true, když se seznam změnil (volá se mimo hlavní vlákno).
     */
    fun check(c: Context, done: (Boolean) -> Unit) {
        if (state == State.CHECKING) return
        state = State.CHECKING
        val app = c.applicationContext
        lastTry = System.currentTimeMillis()
        Thread({
            var changed = false
            try {
                Prefs.setGamesChecked(app, System.currentTimeMillis())
                val r = GameListFetch.run(GameProfiles.catalog.version, BuildInfo.VERSION_CODE, ::get)
                log(r.detail)
                state = when (r.outcome) {
                    GameListFetch.Outcome.FAILED -> State.FAILED
                    GameListFetch.Outcome.CURRENT -> State.CURRENT
                    GameListFetch.Outcome.UPDATED -> {
                        save(app, r.text!!)
                        GameProfiles.use(r.catalog)
                        changed = true
                        State.UPDATED
                    }
                }
            } catch (t: Throwable) { state = State.FAILED; log("chyba ${t.javaClass.simpleName}") }
            // hotové překlady zvolené hry (soubor zvlášť, jen když je ohlášený novější)
            if (state != State.FAILED) try { if (syncReady(app)) changed = true } catch (t: Throwable) { log("hotove chyba ${t.javaClass.simpleName}") }
            // běžící překlad si nový seznam načte hned (jména, rod, menu…), i když aplikace není otevřená
            if (changed && TranslatorService.running) try {
                app.startService(android.content.Intent(app, TranslatorService::class.java).setAction(TranslatorService.ACTION_RELOAD))
            } catch (_: Throwable) {}
            try { done(changed) } catch (_: Throwable) {}
        }, "seznam-her").start()
    }

    /** Uloží seznam přes dočasný soubor – rozepsaný soubor nikdy nezůstane jako platný. */
    private fun save(c: Context, text: String) {
        val f = file(c)
        val tmp = File(c.filesDir, "$FILE.part")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw java.io.IOException("rename") }
    }

    /** Text z adresy (nejvýš [max] znaků), null = nejde. Volat mimo hlavní vlákno. */
    private fun get(url: String, max: Int): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 10000
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        return try {
            if (c.responseCode != 200) null
            else c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                val b = StringBuilder()
                val buf = CharArray(8192)
                while (true) {
                    val n = r.read(buf)
                    if (n < 0) break
                    b.append(buf, 0, n)
                    if (b.length > max) return null
                }
                b.toString()
            }
        } finally { c.disconnect() }
    }

    @Suppress("DEPRECATION")
    private fun online(c: Context): Boolean = try {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        cm.activeNetworkInfo?.isConnected == true
    } catch (_: Throwable) { true }
}
