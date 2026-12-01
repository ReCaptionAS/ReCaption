// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/**
 * Jedno spárování s PS5 (díl 1, § 3) – stejné kroky jako Ps5Register na Androidu (SRC3 → RES3 ≤ 3 s, po 100 ms TCP,
 * žádost, odpověď ≤ 3 s, rozšifrování), ale bez vláken: aplikace volá [start], události sítě a [onTime] z jedné
 * fronty a síť obstarává přes [RpIo]. Výsledek [done] přijde přesně jednou.
 */
class RpPairMachine(
    private val ip: String,
    private val accountId: ByteArray,
    private val pin: Int,
    private val crypto: RpCrypto,
    private val io: RpIo,
    private val log: (String) -> Unit,
    private val port: Int = Ps5RegisterMsg.PORT,
    private val done: (Ps5Registered?, PairError?, Long?) -> Unit,
) {
    private enum class St { NEW, SEARCH, PAUSE, CONNECT, HEAD, BODY, DONE }
    private var st = St.NEW
    private var deadline = Long.MAX_VALUE
    private val tcpId = 1
    private var body: Ps5RegisterMsg.Body? = null
    private val buf = ByteArray(Ps5RegisterMsg.MAX_RESPONSE)
    private var len = 0
    private var headEnd = -1
    private var need = 0

    private fun monoMs() = System.nanoTime() / 1_000_000

    fun start() {
        if (st != St.NEW) return
        log("hledám SRC3 → ${RpRedact.ip(ip)}:$port (UDP)")
        if (!io.udpOpen(port)) { fail(PairError.NETWORK, null, "SRC3 soket"); return }
        st = St.SEARCH
        deadline = monoMs() + 3000
        if (!io.udpSend(Ps5RegisterMsg.SEARCH)) fail(PairError.NETWORK, null, "SRC3 odeslání")
    }

    /** Zrušení → done(null, CANCELED, null). */
    fun stop() { if (st != St.DONE) finish(null, PairError.CANCELED, null) }

    fun nextWakeMs(): Long {
        if (deadline == Long.MAX_VALUE) return 100
        return (deadline - monoMs()).coerceIn(1, 100)
    }

    fun onTime() {
        if (st == St.DONE || monoMs() < deadline) return
        when (st) {
            St.SEARCH -> fail(PairError.NO_RESPONSE, null, "RES3 nepřišlo")
            St.PAUSE -> {
                st = St.CONNECT
                deadline = monoMs() + 3000
                io.tcpOpen(tcpId, port)
            }
            St.CONNECT -> fail(PairError.CONNECT_FAILED, null, "TCP vypršelo")
            St.HEAD, St.BODY -> fail(PairError.NO_RESPONSE, null, "vypršelo čtení")
            else -> {}
        }
    }

    fun onUdpData(d: ByteArray) {
        if (st != St.SEARCH) return
        if (!Ps5RegisterMsg.isSearchReply(d, d.size)) return
        log("RES3 (${d.size} B)")
        try { io.udpClose() } catch (_: Throwable) {}
        st = St.PAUSE
        deadline = monoMs() + 100
    }

    fun onUdpError(what: String, refused: Boolean) {
        if (st != St.SEARCH) return
        if (refused) fail(PairError.PAIRING_SCREEN_CLOSED, null, "port zavřený")
        else fail(PairError.NETWORK, null, "příjem $what")
    }

    fun onTcpConnected(id: Int) {
        if (id != tcpId || st != St.CONNECT) return
        try {
            val b = Ps5RegisterMsg.body(crypto, crypto.random(16), pin, accountId)
            body = b
            val head = Ps5RegisterMsg.header(b.bytes.size)
            log("TCP připojeno, posílám žádost ${head.size} + ${b.bytes.size} B")
            io.tcpSend(id, head + b.bytes)
            st = St.HEAD
            deadline = monoMs() + 3000
        } catch (e: Throwable) { fail(PairError.NETWORK, null, "žádost ${e::class.simpleName}") }
    }

    fun onTcpData(id: Int, d: ByteArray) {
        if (id != tcpId || (st != St.HEAD && st != St.BODY)) return
        try {
            val room = buf.size - len
            if (d.size > room && st == St.HEAD) throw PairException(PairError.BAD_RESPONSE, msg = "hlavička bez konce")
            val n = minOf(d.size, room)
            d.copyInto(buf, len, 0, n)
            len += n
            if (st == St.HEAD) {
                headEnd = RpHttpHead.headEnd(buf, len)
                if (headEnd < 0) {
                    if (len >= buf.size) throw PairException(PairError.BAD_RESPONSE, msg = "hlavička bez konce")
                    return
                }
                val h = Ps5RegisterMsg.parseHead(String(buf, 0, headEnd, Charsets.ISO_8859_1))
                log("odpověď HTTP ${h.code}, hlavička $headEnd B" + (h.reason?.let { ", RP-Application-Reason %08x".format(it) } ?: "") +
                    (h.contentLength?.let { ", Content-Length $it" } ?: ""))
                Ps5RegisterMsg.headError(h, headEnd)?.let { throw it }
                need = h.contentLength!!
                log("odpověď 200, $need B")
                st = St.BODY
                deadline = monoMs() + 3000
            }
            if (st == St.BODY && len >= headEnd + need) complete()
        } catch (e: PairException) {
            fail(e.error, e.reasonCode, e.message ?: "")
        } catch (e: Throwable) { fail(PairError.NETWORK, null, "čtení ${e::class.simpleName}") }
    }

    fun onTcpClosed(id: Int, error: String?, @Suppress("UNUSED_PARAMETER") refused: Boolean) {
        if (id != tcpId) return
        when (st) {
            St.CONNECT -> fail(PairError.CONNECT_FAILED, null, error ?: "zavřeno")
            St.HEAD -> fail(PairError.NO_RESPONSE, null, "spojení zavřeno před hlavičkou")
            St.BODY -> if (len >= headEnd + need) complete() else fail(PairError.NO_RESPONSE, null, "spojení zavřeno před koncem těla")
            else -> {}
        }
    }

    private fun complete() {
        if (st == St.DONE) return
        val b = body!!
        val plain = b.cipher.decrypt(0, buf.copyOfRange(headEnd, headEnd + need))
        val r = try { Ps5RegisterMsg.parse(plain) { log(it) } } catch (e: PairException) {
            log("rozšifrované tělo nejde rozebrat (${e.message}), řádků ${String(plain, Charsets.ISO_8859_1).count { it == '\n' }}")
            fail(e.error, e.reasonCode, e.message ?: ""); return
        }
        log("rozšifrováno: RegistKey ano, RP-Key ano, MAC …${RpBytes.hex(r.mac).takeLast(4)}, RP-KeyType ${r.keyType}")
        log("spárováno: ${r.name}")
        finish(r, null, null)
    }

    private fun fail(e: PairError, code: Long?, detail: String) {
        if (st == St.DONE) return
        log("chyba $e${code?.let { " kód %08x".format(it) } ?: ""} $detail")
        finish(null, e, code)
    }

    private fun finish(r: Ps5Registered?, e: PairError?, code: Long?) {
        if (st == St.DONE) return
        val was = st
        st = St.DONE
        deadline = Long.MAX_VALUE
        if (was == St.SEARCH) try { io.udpClose() } catch (_: Throwable) {}
        if (was == St.CONNECT || was == St.HEAD || was == St.BODY) try { io.tcpClose(tcpId) } catch (_: Throwable) {}
        try { done(r, e, code) } catch (t: Throwable) { log("posluchač párování: ${t::class.simpleName}") }
    }
}
