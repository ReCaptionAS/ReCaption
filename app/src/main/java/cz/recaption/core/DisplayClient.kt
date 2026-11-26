package cz.recaption.core

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64

/** Co zobrazovač dostal od čtecího zařízení ([TvSender]) a má podle toho udělat. */
sealed class DisplayEvent {
    /** `{"typ":"ukaz",…}` – ukázat pruh. [parts] a [look] viz [TvSender.partsJson] / [TvLook.json]; null = neznámé/chybí. */
    data class Shown(val text: String, val look: DisplayLook?) : DisplayEvent()
    /** `{"typ":"skryj",…}` – schovat pruh. */
    object Hidden : DisplayEvent()
}

/**
 * Zobrazovač ([TvType.ANDROID_DISPLAY], `android-tv-jako-displej.md`) jako WebSocket klient –
 * stejný protokol jako aplikace v televizi LG/Samsung ([TvSender]), jen psaný v Kotlinu místo
 * JavaScriptu. Připojí se na ruční adresu čtecího zařízení (telefon/box s plnou appkou), pošle
 * ohlášení (`{"typ":"pripojeno","platforma":"recaption",…}`, viz [TvAnnounce.RECAPTION_DISPLAY])
 * a čte zprávy `ukaz`/`skryj` ([TvSender.showMessage] / [TvSender.hideMessage]).
 *
 * V1 (jen pruh s titulky, `android-tv-jako-displej.md`): ostatní zprávy (`ukol`, `menupolozky`,
 * `telefon`, `roh`, `predmety`, `nastaveni`, `stav`, `podpora`) se čtou a zahazují – zobrazovač
 * je ukáže až v další verzi. Bez Androidu, aby šlo vyzkoušet v unit testech (stejně jako [TvSender]).
 */
class DisplayClient(
    /**
     * Adresa telefonu před každým pokusem; [failures] = kolik pokusů po sobě se nepřipojilo (po spojení zase 0).
     * Služba tu při neúspěchu hledá telefon v síti ([DisplayFinder]); null = zatím nikde, zkusí se znovu.
     */
    private val hostFor: (failures: Int) -> String?,
    private val port: Int,
    /** Jméno a verze pro ohlášení [announceMessage] (model zařízení, verze appky). */
    private val model: String,
    private val version: String,
    private val onEvent: (DisplayEvent) -> Unit,
    private val onStatus: (Status) -> Unit = {},
    private val log: (String) -> Unit = {},
    /** Bez zprávy déle než tohle = telefon zmizel ([ALIVE_MS]; jen když telefon posílá ping, viz [connectOnce]). */
    private val aliveMs: Int = ALIVE_MS,
    /** Přestávka mezi pokusy o spojení. */
    private val retryMs: Long = RETRY_MS,
) {
    /** Pevná adresa (zkoušky, ruční zadání). */
    constructor(host: String, port: Int, model: String, version: String, onEvent: (DisplayEvent) -> Unit,
                onStatus: (Status) -> Unit = {}, log: (String) -> Unit = {}, aliveMs: Int = ALIVE_MS, retryMs: Long = RETRY_MS) :
        this({ _: Int -> host }, port, model, version, onEvent, onStatus, log, aliveMs, retryMs)

    /** FINDING = telefon se hledá v síti (služba to ohlásí sama, [hostFor] může trvat i desítky sekund). */
    enum class Status { FINDING, CONNECTING, CONNECTED, LOST }

    /** Adresa, ke které je zobrazovač právě připojený (null = žádná). */
    @Volatile var connectedHost: String? = null
        private set
    private var failures = 0

    companion object {
        const val RETRY_MS = 3000L
        /** Telefon posílá ping každých [TvSender.PING_MS]; tři vynechané = spojení je mrtvé. */
        const val ALIVE_MS = 45_000
        private const val MAX_HEAD = 4 * 1024
        /** Nejdelší text pruhu (titulek má pár desítek znaků) – delší se ořízne, ať přes celou obrazovku nejde nic podvrhnout. */
        const val MAX_SHOW = 500
        /** Delší zprávy (obrázky telefonu ve hře) zobrazovač zatím nepotřebuje – přeskočí je, spojení nezavře. */
        private const val MAX_TEXT = 256 * 1024
        private const val MAX_SKIP = 16L * 1024 * 1024

        /** Jedna zpráva od telefonu: [opcode] WebSocketu, [text] u textové zprávy (null = jiná nebo přeskočená). */
        class Frame(val opcode: Int, val text: String?)

        /**
         * Přečte zprávu od telefonu (nemaskovanou, jak ji posílá [TvSender.frame]). Na rozdíl od [TvSender.readFrame]
         * zná i 64bitovou délku a dlouhou zprávu jen přeskočí. null = konec spojení (zavření, nesmyslná délka).
         */
        fun readServerFrame(input: InputStream): Frame? {
            val b0 = input.read(); val b1 = input.read()
            if (b0 < 0 || b1 < 0) return null
            val opcode = b0 and 0x0F
            var len = (b1 and 0x7F).toLong()
            if (len == 126L) {
                val hi = input.read(); val lo = input.read()
                if (hi < 0 || lo < 0) return null
                len = ((hi shl 8) or lo).toLong()
            } else if (len == 127L) {
                len = 0
                repeat(8) { val b = input.read(); if (b < 0) return null; len = (len shl 8) or b.toLong() }
            }
            if (len < 0 || len > MAX_SKIP) return null
            val mask = if (b1 and 0x80 != 0) ByteArray(4).also { if (!readFully(input, it)) return null } else null
            if (opcode == 0x8) return null
            if (len > MAX_TEXT) {
                var left = len
                val buf = ByteArray(8192)
                while (left > 0) { val n = input.read(buf, 0, minOf(left, buf.size.toLong()).toInt()); if (n < 0) return null; left -= n }
                return Frame(opcode, null)
            }
            val data = ByteArray(len.toInt())
            if (!readFully(input, data)) return null
            if (mask != null) for (i in data.indices) data[i] = (data[i].toInt() xor mask[i % 4].toInt()).toByte()
            return Frame(opcode, if (opcode == 0x1) String(data, Charsets.UTF_8) else null)
        }

        private fun readFully(input: InputStream, buf: ByteArray): Boolean {
            var got = 0
            while (got < buf.size) { val n = input.read(buf, got, buf.size - got); if (n < 0) return false; got += n }
            return true
        }

        /** Náhodný klíč pro žádost o WebSocket (16 bajtů base64, jako prohlížeč). */
        fun randomKey(): String = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })

        /** Žádost o přepnutí na WebSocket (HTTP/1.1 Upgrade), jako prohlížeč televize LG/Samsung. */
        fun handshakeRequest(host: String, port: Int, key: String): String =
            "GET / HTTP/1.1\r\nHost: $host:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n"

        /** Odpověď serveru nese správný [TvSender.acceptKey] pro náš klíč? */
        fun verifyAccept(responseHead: String, key: String): Boolean {
            val accept = responseHead.split("\r\n").drop(1)
                .firstOrNull { it.substringBefore(':').trim().equals("Sec-WebSocket-Accept", ignoreCase = true) }
                ?.substringAfter(':')?.trim() ?: return false
            return accept == TvSender.acceptKey(key)
        }

        /**
         * Zpráva od zobrazovače čtečce jako maskovaný rámec – klient WebSocketu musí podle pravidel maskovat
         * (RFC 6455, 5.3). Android čtečka ([TvSender.readFrame]) bere obojí, iPhone (systémový WebSocket) nemaskovaný
         * rámec od klienta odmítne a spojení zavře – do 1.4-rc11 proto zobrazovač s iPhonem nešel.
         */
        fun clientFrame(text: String): ByteArray {
            val data = text.toByteArray(Charsets.UTF_8)
            val mask = ByteArray(4).also { SecureRandom().nextBytes(it) }
            val out = ByteArrayOutputStream(data.size + 14)
            out.write(0x81)
            if (data.size < 126) out.write(0x80 or data.size)
            else if (data.size < 65536) { out.write(0x80 or 126); out.write(data.size shr 8 and 0xFF); out.write(data.size and 0xFF) }
            else { out.write(0x80 or 127); for (sh in 56 downTo 0 step 8) out.write(((data.size.toLong() shr sh) and 0xFF).toInt()) }
            out.write(mask)
            for (i in data.indices) out.write((data[i].toInt() xor mask[i % 4].toInt()) and 0xFF)
            return out.toByteArray()
        }

        fun announceMessage(model: String, version: String): String =
            "{\"typ\":\"pripojeno\",\"platforma\":\"${TvAnnounce.RECAPTION_DISPLAY}\",\"verze\":${TvSender.json(version)}," +
                "\"televize\":${TvSender.json(model)}}"

        /** `null` = jiná/nerozpoznaná zpráva (zahodit). */
        @Suppress("UNCHECKED_CAST")
        fun parseMessage(text: String): DisplayEvent? {
            val m = MiniJson.obj(text) ?: return null
            return when (m["typ"]) {
                "ukaz" -> {
                    val t = (m["text"] as? String ?: return null).take(MAX_SHOW)
                    DisplayEvent.Shown(t, (m["vzhled"] as? Map<String, Any?>)?.let { DisplayLook.parse(it) })
                }
                "skryj" -> DisplayEvent.Hidden
                else -> null
            }
        }

        /** Hlavičky odpovědi serveru (po prázdný řádek); null = podezřele dlouhé nebo spojení skončilo. */
        private fun readHead(input: InputStream): String? {
            val end = "\r\n\r\n"
            val out = ByteArrayOutputStream()
            var match = 0
            while (out.size() < MAX_HEAD) {
                val b = input.read()
                if (b < 0) return null
                out.write(b)
                match = if (b == end[match].code) match + 1 else if (b == end[0].code) 1 else 0
                if (match == end.length) return String(out.toByteArray(), 0, out.size() - end.length, Charsets.ISO_8859_1)
            }
            return null
        }
    }

    @Volatile private var running = false
    private var thread: Thread? = null
    /** Právě otevřené spojení – [stop] ho zavře, ať telefon hned ví, že TV odešla (dřív čekalo, až telefon něco pošle). */
    @Volatile private var socket: Socket? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "tp-display-client").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        try { socket?.close() } catch (_: Throwable) {}
        thread?.interrupt()
        thread = null
    }

    private fun loop() {
        while (running) {
            val connected = try { connectOnce() } catch (_: Throwable) { false }
            connectedHost = null
            failures = if (connected) 0 else failures + 1
            // spojení skončilo → pruh schovat, ať poslední titulek nevisí přes hru (telefon se už neozve)
            if (connected) try { onEvent(DisplayEvent.Hidden) } catch (_: Throwable) {}
            if (running) { onStatus(Status.LOST); try { Thread.sleep(retryMs) } catch (_: InterruptedException) { break } }
        }
    }

    /** Jeden pokus; true = spojení se navázalo (i když pak skončilo). */
    private fun connectOnce(): Boolean {
        val host = hostFor(failures) ?: return false
        if (!running) return false
        onStatus(Status.CONNECTING)
        var ok = false
        try { Socket().use { s ->
            socket = s
            if (!running) return false
            s.connect(java.net.InetSocketAddress(host, port), 4000)
            s.soTimeout = 8000
            val key = randomKey()
            s.getOutputStream().apply { write(handshakeRequest(host, port, key).toByteArray(Charsets.US_ASCII)); flush() }
            val head = readHead(s.getInputStream()) ?: run { log("display: bez odpovědi"); return false }
            if (!verifyAccept(head, key)) { log("display: špatný klíč"); return false }
            // hlídání živosti: telefon (od 1.4-rc3) posílá ping každých 15 s; bez zprávy [aliveMs] = zmizel bez rozloučení
            // (vybitý, mimo Wi-Fi). Starší telefon ping neposílá – u něj se kvůli tichu neodpojuje.
            s.soTimeout = aliveMs
            var pinged = false
            s.getOutputStream().apply { write(clientFrame(announceMessage(model, version))); flush() }
            ok = true
            connectedHost = host
            onStatus(Status.CONNECTED)
            log("display: připojeno k $host:$port")
            val input = s.getInputStream()
            while (running) {
                val f = try { readServerFrame(input) } catch (_: java.net.SocketTimeoutException) {
                    if (pinged) { log("display: telefon se ${aliveMs / 1000} s neozval, spojím znovu"); break }
                    continue
                } ?: break
                if (f.opcode == 0x9) pinged = true
                f.text?.let { t -> parseMessage(t)?.let { onEvent(it) } }
            }
        } } catch (_: Exception) {
        } finally { socket = null }
        return ok
    }
}
