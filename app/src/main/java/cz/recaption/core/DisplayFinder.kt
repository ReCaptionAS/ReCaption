package cz.recaption.core

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Zobrazovač (Android TV „jen zobrazovat“) si telefon v domácí síti najde sám – stejně jako aplikace v TV LG/Samsung
 * (`app.js`, `hledej`): nejdřív minulá adresa, pak celá síť /24 na portu [TvSender.PORT]. Telefon se pozná podle
 * zprávy `vitej` ([TvSender.HELLO]) hned po spojení. Spojení se po zkoušce zavře (připojuje se [DisplayClient]).
 * Bez Androidu (testy DisplayFinderTest).
 */
object DisplayFinder {
    /** Adresy k projití: minulá napřed, pak sousedé v /24 od nejbližších, bez vlastní adresy. */
    fun candidates(own: String?, last: String?): List<String> {
        val out = LinkedHashSet<String>()
        if (last != null && PhoneLogin.isHomeAddress(last) && last != own) out += last
        val m = own?.let { Regex("^(\\d+\\.\\d+\\.\\d+)\\.(\\d+)$").find(it) }
        if (m != null && PhoneLogin.isHomeAddress(own)) {
            val prefix = m.groupValues[1]
            val me = m.groupValues[2].toInt()
            (1..254).filter { it != me }.sortedBy { kotlin.math.abs(it - me) }.forEach { out += "$prefix.$it" }
        }
        return out.toList()
    }

    /** Je na [host] ReCaption, který posílá titulky (odpoví `vitej`)? */
    fun probe(host: String, port: Int = TvSender.PORT, connectMs: Int = 400, answerMs: Int = 1500): Boolean = try {
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), connectMs)
            s.soTimeout = answerMs
            val key = DisplayClient.randomKey()
            s.getOutputStream().apply { write(DisplayClient.handshakeRequest(host, port, key).toByteArray(Charsets.US_ASCII)); flush() }
            val head = readHead(s.getInputStream()) ?: return false
            if (!DisplayClient.verifyAccept(head, key)) return false
            val first = TvSender.readFrame(s.getInputStream()) ?: return false
            MiniJson.obj(first)?.get("typ") == "vitej"
        }
    } catch (_: Exception) { false }

    /**
     * Projde [hosts] souběžně ([threads] naráz) a vrátí první, který odpověděl; null = nikde. Minulá adresa
     * (první v seznamu) se zkouší sama napřed, ať se při obvyklém spuštění síť vůbec neprochází.
     */
    fun find(hosts: List<String>, port: Int = TvSender.PORT, threads: Int = 32, isCancelled: () -> Boolean = { false }): String? {
        if (hosts.isEmpty()) return null
        if (probe(hosts[0], port, connectMs = 800)) return hosts[0]
        val rest = hosts.drop(1)
        if (rest.isEmpty() || isCancelled()) return null
        val pool = Executors.newFixedThreadPool(threads.coerceIn(1, 64)) { r -> Thread(r, "tp-display-find").apply { isDaemon = true } }
        return try {
            val done = ExecutorCompletionService<String?>(pool)
            rest.forEach { h -> done.submit(Callable { if (isCancelled()) null else h.takeIf { probe(it, port) } }) }
            repeat(rest.size) {
                if (isCancelled()) return null
                val r = done.poll(5, TimeUnit.SECONDS)?.get() ?: return@repeat
                return r
            }
            null
        } finally { pool.shutdownNow() }
    }

    /** Hlavičky odpovědi (po prázdný řádek); null = spojení skončilo nebo jsou podezřele dlouhé. */
    private fun readHead(input: InputStream): String? {
        val end = "\r\n\r\n"
        val out = ByteArrayOutputStream()
        var match = 0
        while (out.size() < 4096) {
            val b = input.read()
            if (b < 0) return null
            out.write(b)
            match = if (b == end[match].code) match + 1 else if (b == end[0].code) 1 else 0
            if (match == end.length) return String(out.toByteArray(), 0, out.size() - end.length, Charsets.ISO_8859_1)
        }
        return null
    }

    /** Verze pro ohlášení (`verze` v [TvAnnounce] chce tři čísla): „1.3“ → „1.3.0“, „1.3.3“ beze změny. */
    fun announceVersion(versionName: String): String {
        val parts = versionName.split('.').map { p -> p.takeWhile { it.isDigit() } }.filter { it.isNotEmpty() }.take(3)
        return (parts + List(3 - parts.size) { "0" }).joinToString(".")
    }
}

/**
 * Kdy smí zobrazovač prohledat celou síť (1.4-rc3, revize: bez telefonu TV procházela /24 každých ~7 s celé dny).
 * Uložená adresa se zkouší dál často (každé ~3 s, jedno spojení), celá síť (253 spojení) jen poprvé a pak po čím dál
 * delší přestávce ([firstPauseMs], dvojnásobek, nejvýš [maxPauseMs]); se zhasnutou obrazovkou TV vůbec ne.
 * Po spojení nebo nalezení telefonu se přestávky vrací na začátek. Bez Androidu (testy DisplaySearchPlanTest).
 */
class DisplaySearchPlan(private val firstPauseMs: Long = 30_000, private val maxPauseMs: Long = 120_000) {
    private var misses = 0
    private var nextAt = 0L

    /** Prohledat teď celou síť? [saved] = je uložená adresa telefonu, [failures] = pokusy po sobě bez spojení. */
    @Synchronized fun shouldSearch(saved: Boolean, failures: Int, now: Long, screenOn: Boolean): Boolean =
        screenOn && (!saved || failures >= 2) && now >= nextAt

    /** Výsledek hledání celé sítě. */
    @Synchronized fun searched(found: Boolean, now: Long) {
        if (found) reset() else { misses++; nextAt = now + pause(misses) }
    }

    /** Spojení s telefonem se navázalo. */
    @Synchronized fun connected() = reset()

    /** Přestávka po [misses]. neúspěšném hledání po sobě. */
    fun pause(misses: Int): Long =
        if (misses <= 0) 0 else minOf(firstPauseMs shl (misses - 1).coerceAtMost(16), maxPauseMs)

    private fun reset() { misses = 0; nextAt = 0 }
}
