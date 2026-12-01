// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/**
 * Síť pro [RpMachine] a [RpPairMachine] – dělá ji aplikace (iPhone: Swift). Volání nesmí stroj volat zpátky hned
 * (výsledky přijdou později přes on…); [udpSend] vrací výsledek hned (soket bez čekání).
 */
interface RpIo {
    /** TCP na adresu konzole a [port]; připojení → onTcpConnected(id), chyba / konec → onTcpClosed(id, …). */
    fun tcpOpen(id: Int, port: Int)
    fun tcpSend(id: Int, data: ByteArray)
    fun tcpClose(id: Int)
    /** UDP „připojené“ na adresu konzole a [port]; false = soket nejde otevřít. Příjem → onUdpData. */
    fun udpOpen(port: Int): Boolean
    fun udpSend(data: ByteArray): Boolean
    fun udpClose()
}

/** Fáze relace [RpMachine] (stejné jako RpState na Androidu). */
enum class RpMachineState { NEW, REQUEST, CTRL, LOGIN_PIN, TAKION, WAIT_BANG, WAIT_STREAMINFO, STREAMING, CLOSING, ENDED }

/**
 * Jedna relace Remote Play s PS5 jen pro obraz – stejný postup jako RpSession (díl 5, § 10.2: žádost o relaci,
 * řídicí kanál, Takion, obraz, úklid § 7.1), ale bez vláken: aplikace volá [start] a události sítě a času
 * (onTcp…, onUdp…, [onTime]) z JEDNÉ fronty a síť obstarává přes [RpIo]. Pro iPhone; měření linky se nedělá
 * (pevné hodnoty dílu 2, jako na Androidu s výchozím nastavením), zvuk ani ovladač ze hry ne (jen klidový stav).
 */
class RpMachine(
    registKey: ByteArray,
    morning: ByteArray,
    private val ip: String,
    private val profile: RpVideoProfile,
    private val crypto: RpCrypto,
    private val io: RpIo,
    private val listener: Listener,
    private val log: (String) -> Unit,
    /** Důležité milníky, chyby a souhrny (do hlášení); podrobnosti jdou jen do [log]. */
    private val milestone: (String) -> Unit = {},
    /** Celé sekundy od spuštění zařízení (náhradní číslo relace). */
    private val uptimeSeconds: () -> Long = { System.nanoTime() / 1_000_000_000 },
    private val tcpPort: Int = RpSessionMsg.PORT,
    private val udpPort: Int = TakionWire.PORT,
    private val summaryMs: Long = 30_000,
    /**
     * Odolnost na Wi-Fi (převzato z PC 0.4, RpSession; výchozí vypnuto, iPhone zapíná v RpIos):
     *  - [idrPriZtrate]: neopravitelný snímek → žádost o klíčový snímek, rozbité rozdílové snímky se do něj nekreslí;
     *  - [stropZtrat]: hlášená ztráta paketů nejvýš tento podíl (0–1), ať krátký výpadek Wi-Fi nesrazí kvalitu obrazu;
     *  - [jinaVerze]: odmítne-li konzole verzi protokolu, žádost se zopakuje (až 2×) s verzí, kterou konzole uvedla;
     *  - [bezZtratNaStartuMs]: prvních tolik ms po prvním snímku se hlásí nulová ztráta – PS5 tak na začátku nesníží
     *    kvalitu kvůli zakolísání při rozjezdu.
     */
    private val idrPriZtrate: Boolean = false,
    private val stropZtrat: Double = 1.0,
    private val jinaVerze: Boolean = false,
    private val bezZtratNaStartuMs: Long = 0,
) {
    interface Listener {
        fun onConnected()
        fun onLoginPinRequest(incorrect: Boolean)
        /** Snímek s počátečními kódy (Annex B); false = dekodér ho nepřijal. */
        fun onVideoFrame(frame: ByteArray, framesLost: Int, recovered: Boolean): Boolean
        /** Přesně jednou, i po [stop]. */
        fun onEnd(end: RpEnd)
    }

    private val registKey = registKey.copyOf()
    private val morning = morning.copyOf()

    init {
        require(registKey.size == 16) { "registKey musí mít 16 B" }
        require(morning.size == 16) { "morning musí mít 16 B" }
    }

    var state: RpMachineState = RpMachineState.NEW; private set
    private var ended = false

    private fun monoMs() = System.nanoTime() / 1_000_000
    private fun monoUs() = System.nanoTime() / 1000
    private fun ms(line: String) { log(line); try { milestone(line) } catch (_: Throwable) {} }

    // ---- TCP: žádost o relaci a řídicí kanál ----
    private var nextId = 1
    private class Tcp(val id: Int, val purpose: Int, val attempt: Int) {
        var connected = false
        var deadline = Long.MAX_VALUE       // připojení / hlavička odpovědi
        val head = ByteArray(RpSessionMsg.MAX_HEAD + 1)
        var len = 0
        var headDone = false
    }
    private var tcp: Tcp? = null           // nejvýš jedno TCP (žádost, pak řídicí kanál)
    private val REQ = 1
    private val CTRL = 2

    private var cipher: RpCfb? = null
    private var logic: RpCtrlLogic? = null
    private var ctrlCodec: RpCtrlCodec? = null
    private var ctrlReq: ByteArray? = null
    private var ctrlHeartbeats = 0L
    private var sessionId: String? = null

    // ---- Takion ----
    private var core: TakionCore? = null
    private var reorder: RpVideoReorder? = null
    private var recv: RpVideoReceiver? = null
    private var udpOpen = false
    private var lastSendErrorMs = 0L
    private var sendErrors = 0L
    private var nextCong = Long.MAX_VALUE
    private var pad: RpPadSender? = null
    private val stats = RpLossStats(0.0)
    private var idrAsked = 0L
    private var firstFrame = false
    private var firstFrameMs = 0L
    /** Verze protokolu v žádosti o relaci a řídicím kanálu („1.0“, nebo co konzole chtěla – [jinaVerze]). */
    private var verze = "1.0"
    private var pokusVerze = 0
    private var lastVideo = RpVideoStats()
    private var lastTk = TkStats()
    private var lastReo = LongArray(4)
    private var lastCtrlHb = 0L
    private var lastSummaryMs = 0L
    private val otherMsgs = HashMap<String, Long>()
    private var tichoDatagramu = -1L
    private var tichoOd = 0L

    // ================= veřejné =================

    fun start() {
        if (state != RpMachineState.NEW) return
        state = RpMachineState.REQUEST
        ms("start: profil ${profile.width}x${profile.height} @${profile.maxFps} ${profile.bitrateKbps} kb/s, kodek ${profile.codec}, měření linky vypnuté")
        log("žádost o relaci (konzole ${RpRedact.ip(ip)}:$tcpPort)")
        openTcp(REQ, 1)
    }

    /** Ukončí relaci (konec přijde přes onEnd se STOPPED). */
    fun stop() { finish(RpEnd(RpCause.STOPPED, detail = "zastaveno")) }

    fun setLoginPin(pin: String) {
        val l = logic
        if (state == RpMachineState.LOGIN_PIN && l != null) {
            state = RpMachineState.CTRL
            try {
                val outs = l.pin(pin, monoMs())
                if (outs.isEmpty()) log("PIN zahozen (konzole na něj nečeká)")
                ctrlHandle(outs)
            } catch (f: Finish) { finish(f.end) } catch (e: Throwable) { finish(RpEnd(RpCause.INTERNAL, detail = "vnitřní chyba ${e::class.simpleName}")) }
        } else log("PIN mimo čekání na PIN zahozen")
    }

    fun requestIdr(): Boolean {
        val c = core ?: return false
        if (state != RpMachineState.STREAMING) return false
        val ok = sendVia(c.send(2, TakionProto.IDR_REQUEST, monoMs()))
        if (ok) idrAsked++
        return ok
    }

    /** Za kolik ms zavolat [onTime] (1–100). */
    fun nextWakeMs(): Long {
        if (ended) return 100
        val now = monoMs()
        var dl = Long.MAX_VALUE
        tcp?.let { dl = minOf(dl, it.deadline) }
        logic?.let { if (tcp?.purpose == CTRL) dl = minOf(dl, it.nextDeadline()) }
        core?.let { dl = minOf(dl, it.nextDeadline(), nextCong) }
        pad?.let { dl = minOf(dl, it.nextDeadline()) }
        reorder?.nextTimeoutMs(monoUs())?.let { dl = minOf(dl, now + it) }
        return if (dl == Long.MAX_VALUE) 100 else (dl - now).coerceIn(1, 100)
    }

    fun onTime() {
        if (ended) return
        val now = monoMs()
        try {
            val t = tcp
            if (t != null && now >= t.deadline) tcpTimeout(t)
            if (ended) return
            val l = logic
            if (l != null && tcp?.purpose == CTRL && tcp?.headDone == true && now >= l.nextDeadline()) ctrlHandle(l.onTime(now))
            if (ended) return
            val c = core ?: return
            val outs = ArrayList<TkOut>()
            if (now >= c.nextDeadline()) outs += c.onTime(now)
            handleTk(sendAll(outs), monoUs())
            if (ended) return
            reorder?.let { r -> if (r.nextTimeoutMs(monoUs()) == 0L) for (u in r.poll(monoUs())) unit(u) }
            if (ended) return
            if (now >= nextCong) { nextCong = now + 200; val (rc, lo) = stats.take(); c.congestionDatagram(rc, hlasenaZtrata(rc, lo, now))?.let { sendVia(listOf(TkOut.Send(it))) } }
            val p = pad
            if (p != null && now >= p.nextDeadline()) for (o in p.onTime(now)) when (o) {
                is RpPadOut.State -> c.stateDatagram(o.seq, o.body)?.let { sendVia(listOf(TkOut.Send(it))) }
                is RpPadOut.History -> c.historyDatagram(o.seq, o.count, o.events)?.let { sendVia(listOf(TkOut.Send(it))) }
            }
            if (state == RpMachineState.STREAMING) {
                if (now - lastSummaryMs >= summaryMs) summary(false)
                hlidejTicho(now)
            }
        } catch (f: Finish) { finish(f.end) } catch (e: Throwable) { finish(RpEnd(RpCause.INTERNAL, detail = "vnitřní chyba ${e::class.simpleName}")) }
    }

    fun onTcpConnected(id: Int) {
        val t = tcp ?: return
        if (t.id != id || ended) return
        try {
            t.connected = true
            t.deadline = monoMs() + 5000
            if (t.purpose == REQ) io.tcpSend(id, RpSessionMsg.initRequest(ip, registKey, verze))
            else io.tcpSend(id, ctrlReq!!)
        } catch (f: Finish) { finish(f.end) } catch (e: Throwable) { finish(RpEnd(RpCause.INTERNAL, detail = "vnitřní chyba ${e::class.simpleName}")) }
    }

    fun onTcpData(id: Int, data: ByteArray) {
        val t = tcp ?: return
        if (t.id != id || ended) return
        try {
            if (!t.headDone) {
                val n = minOf(data.size, t.head.size - t.len)
                data.copyInto(t.head, t.len, 0, n)
                t.len += n
                val end = RpHttpHead.headEnd(t.head, t.len)
                if (end < 0) {
                    if (t.len >= t.head.size) {
                        if (t.purpose == REQ) throw Finish(RpEnd(RpCause.REQUEST_BAD_RESPONSE, detail = "žádost o relaci: hlavička delší než 512 B"))
                        throw Finish(RpEnd(RpCause.CTRL_CONNECT, detail = "řídicí kanál: spojení zavřeno před odpovědí"))
                    }
                    return
                }
                t.headDone = true
                t.deadline = Long.MAX_VALUE
                val head = t.head.copyOf(end)
                // co přišlo za hlavičkou: zbytek bufferu + zbytek tohoto kusu
                val rest = t.head.copyOfRange(end, t.len) + data.copyOfRange(n, data.size)
                if (t.purpose == REQ) requestHead(t, head) else ctrlHead(t, head, rest)
            } else if (t.purpose == CTRL) ctrlFeed(data)
        } catch (f: Finish) { finish(f.end) } catch (e: Throwable) { finish(RpEnd(RpCause.INTERNAL, detail = "vnitřní chyba ${e::class.simpleName}")) }
    }

    /** [error] null = konzole spojení zavřela; [refused] = spojení odmítnuto (ECONNREFUSED). */
    fun onTcpClosed(id: Int, error: String?, refused: Boolean) {
        val t = tcp ?: return
        if (t.id != id || ended) return
        tcp = null
        try {
            if (t.purpose == REQ) {
                if (!t.connected) {
                    if (refused) throw Finish(RpEnd(RpCause.REQUEST_REFUSED_TCP, detail = "žádost o relaci: spojení odmítnuto"))
                    throw Finish(RpEnd(RpCause.REQUEST_CONNECT, detail = "žádost o relaci: ${error ?: "připojení"}"))
                }
                if (!t.headDone) throw Finish(RpEnd(RpCause.REQUEST_NO_RESPONSE, detail = "žádost o relaci: odpověď nepřišla"))
                return
            }
            // řídicí kanál
            if (!t.connected) throw Finish(RpEnd(RpCause.CTRL_CONNECT, detail = "řídicí kanál: připojení ${error ?: "selhalo"}"))
            if (!t.headDone) throw Finish(RpEnd(RpCause.CTRL_CONNECT, detail = "řídicí kanál: spojení zavřeno před odpovědí"))
            if (error == null) {
                log("řídicí kanál zavřen konzolí")
                ctrlEvent(RpCtrlLogic.Out.Closed)
            } else throw Finish(RpEnd(RpCause.CTRL_LOST, detail = "řídicí kanál: čtení $error"))
        } catch (f: Finish) { finish(f.end) } catch (e: Throwable) { finish(RpEnd(RpCause.INTERNAL, detail = "vnitřní chyba ${e::class.simpleName}")) }
    }

    fun onUdpData(pkt: ByteArray) {
        val c = core ?: return
        if (ended) return
        try {
            val nowMs = monoMs()
            val o = ArrayList<TkOut>()
            o += c.onDatagram(pkt, nowMs)
            if (nowMs >= c.nextDeadline()) o += c.onTime(nowMs)
            val nowUs = monoUs()
            handleTk(sendAll(o), nowUs)
            if (ended) return
            reorder?.let { r -> if (r.nextTimeoutMs(nowUs) == 0L) for (u in r.poll(nowUs)) unit(u) }
        } catch (f: Finish) { finish(f.end) } catch (e: Throwable) { finish(RpEnd(RpCause.INTERNAL, detail = "vnitřní chyba ${e::class.simpleName}")) }
    }

    fun onUdpError(what: String) {
        if (ended || core == null) return
        log("Takion: příjem skončil: $what")
        finish(RpEnd(causeOf(TkEnd.NETWORK), null, detail = "Takion: ${TkEnd.NETWORK} (příjem skončil chybou)"))
    }

    // ================= vnitřní =================

    private class Finish(val end: RpEnd) : Exception()

    /** Ztráta hlášená konzoli: na startu 0 ([bezZtratNaStartuMs]), jinak nejvýš [stropZtrat] z přijatých + ztracených. */
    private fun hlasenaZtrata(r: Int, l: Int, now: Long): Int = when {
        bezZtratNaStartuMs > 0 && (!firstFrame || now - firstFrameMs < bezZtratNaStartuMs) -> 0
        stropZtrat < 1.0 && r + l > 0 && l.toDouble() / (r + l) > stropZtrat -> (stropZtrat * r / (1 - stropZtrat)).toInt().coerceIn(0, l)
        else -> l
    }

    private fun openTcp(purpose: Int, attempt: Int) {
        val t = Tcp(nextId++, purpose, attempt)
        t.deadline = monoMs() + 5000
        tcp = t
        io.tcpOpen(t.id, tcpPort)
    }

    private fun closeTcp() {
        val t = tcp ?: return
        tcp = null
        try { io.tcpClose(t.id) } catch (_: Throwable) {}
    }

    private fun tcpTimeout(t: Tcp) {
        if (t.purpose == REQ) {
            closeTcp()
            if (!t.connected) finish(RpEnd(RpCause.REQUEST_CONNECT, detail = "žádost o relaci: připojení vypršelo"))
            else finish(RpEnd(RpCause.REQUEST_NO_RESPONSE, detail = "žádost o relaci: odpověď nepřišla"))
            return
        }
        closeTcp()
        if (!t.connected) { finish(RpEnd(RpCause.CTRL_CONNECT, detail = "řídicí kanál: připojení vypršelo")); return }
        if (t.attempt == 1) { log("řídicí kanál: odpověď nepřišla, znovu"); openTcp(CTRL, 2); return }
        finish(RpEnd(RpCause.CTRL_CONNECT, detail = "řídicí kanál: odpověď 2× nepřišla"))
    }

    private fun requestHead(t: Tcp, head: ByteArray) {
        closeTcp()
        when (val r = RpSessionMsg.parseInit(head)) {
            is RpInitResult.Ok -> {
                log("žádost o relaci: 200, nonce ${r.nonce.size} B")
                ms("žádost o relaci: přijata")
                startCtrl(r.nonce)
            }
            is RpInitResult.Bad -> throw Finish(RpEnd(RpCause.REQUEST_BAD_RESPONSE, detail = "žádost o relaci: ${r.detail}"))
            is RpInitResult.Rejected -> {
                r.serverVersion?.let { log("RP-Version konzole $it") }
                val v = r.serverVersion
                if (jinaVerze && pokusVerze < 2 && !v.isNullOrBlank() && v != verze) {
                    pokusVerze++
                    ms("žádost o relaci: konzole chce verzi $v – nový pokus")
                    verze = v
                    openTcp(REQ, 1)
                    return
                }
                throw Finish(RpEnd(RpCause.REQUEST_REJECTED, null, r.appReason, r.serverVersion,
                    "žádost o relaci: HTTP ${r.httpCode}" + (r.appReason?.let { " RP-Application-Reason 0x%08x".format(it) } ?: "")))
            }
        }
    }

    private fun startCtrl(nonce: ByteArray) {
        val c = RpSessionKeys.cipher(crypto, nonce, morning)
        cipher = c
        logic = RpCtrlLogic(uptimeSeconds, { n -> crypto.random(n) }, log, RpPadType.DUALSHOCK4)
        ctrlReq = RpSessionMsg.ctrlRequest(ip, registKey, c, RpSessionMsg.did(crypto.random(16)), profile.codec, verze)
        state = RpMachineState.CTRL
        openTcp(CTRL, 1)
    }

    private fun ctrlHead(t: Tcp, head: ByteArray, rest: ByteArray) {
        val a = RpSessionMsg.parseCtrl(head, cipher!!)
            ?: throw Finish(RpEnd(RpCause.CTRL_CONNECT, detail = "řídicí kanál: odpověď odmítnuta"))
        log("řídicí kanál: odpověď 200, typ konzole " + when (a.serverType) { null -> "neuveden"; 2 -> "2 (PS5)"; 0 -> "0 (PS4)"; 1 -> "1 (PS4 Pro)"; else -> "${a.serverType}" } +
            (if (a.prohibit) ", RP-Prohibit" else "") + ", data za hlavičkou ${rest.size} B")
        ctrlCodec = RpCtrlCodec(cipher!!, a.remoteCounter)
        ctrlHandle(logic!!.accepted(a, monoMs()))
        if (ended) return
        if (rest.isNotEmpty()) ctrlFeed(rest)
    }

    private fun ctrlFeed(b: ByteArray) {
        val codec = ctrlCodec ?: return
        val msgs = try { codec.feed(b, 0, b.size) } catch (e: RpCtrlOverflow) {
            throw Finish(RpEnd(RpCause.CTRL_LOST, detail = "řídicí kanál: zpráva delší než 512 B"))
        }
        for (m in msgs) {
            if (m.type == 0xfe) { if (ctrlHeartbeats++ == 0L) log("řídicí kanál: první heartbeat konzole (další jen v souhrnu)") }
            ctrlHandle(logic!!.onMessage(m, monoMs()))
            if (ended) return
        }
    }

    private fun ctrlHandle(outs: List<RpCtrlLogic.Out>) {
        for (o in outs) {
            if (ended) return
            if (o is RpCtrlLogic.Out.Send) {
                val t = tcp
                val codec = ctrlCodec
                if (t != null && t.purpose == CTRL && codec != null) io.tcpSend(t.id, codec.encode(o.type, o.body))
                else log("řídicí kanál: odeslání zprávy 0x%x selhalo (není spojení)".format(o.type))
            } else {
                when (o) {
                    is RpCtrlLogic.Out.SessionId -> log(if (o.fallback) "náhradní číslo relace" else "číslo relace, ${o.id.length} znaků")
                    is RpCtrlLogic.Out.PinRequest -> log("PIN vyžádán")
                    else -> {}
                }
                ctrlEvent(o)
            }
        }
    }

    private fun ctrlEvent(o: RpCtrlLogic.Out) {
        when (o) {
            is RpCtrlLogic.Out.PinRequest -> {
                if (sessionId != null) { log("žádost o PIN během proudu"); return }
                ms("řízení: konzole chce přihlašovací PIN" + if (o.incorrect) " (předchozí špatně)" else "")
                state = RpMachineState.LOGIN_PIN
                callListener { listener.onLoginPinRequest(o.incorrect) }
            }
            is RpCtrlLogic.Out.SessionId -> {
                if (sessionId != null) return
                sessionId = o.id
                ms(if (o.fallback) "řízení: číslo relace nepřišlo nebo je neplatné – náhradní (${o.id.length} znaků)" else "řízení: číslo relace přijato (${o.id.length} znaků)")
                startTakion(o.id)
            }
            is RpCtrlLogic.Out.Fail ->
                throw Finish(RpEnd(o.cause, detail = if (state == RpMachineState.STREAMING) "řídicí kanál selhal během proudu: ${o.detail}" else o.detail))
            is RpCtrlLogic.Out.Accepted -> ms("řízení: připojeno, typ konzole " + when (o.serverType) { null -> "neuveden"; 2 -> "PS5"; else -> "${o.serverType}" })
            is RpCtrlLogic.Out.CantDisplay -> log(if (o.cant) "konzole: obraz nelze zobrazit" else "konzole: obraz lze zobrazit")
            RpCtrlLogic.Out.LoggedIn -> ms("řízení: přihlášeno PINem")
            // i před číslem relace: bez řídicího kanálu by relace stála (logika už nemá čím poslat čas)
            RpCtrlLogic.Out.Closed -> throw Finish(RpEnd(RpCause.CTRL_LOST, detail = "konzole zavřela řídicí kanál"))
            is RpCtrlLogic.Out.Send -> {}
        }
    }

    private fun startTakion(sid: String) {
        state = RpMachineState.CTRL
        val lr = RpLinkResult.FALLBACK
        ms("linka: " + lr.describe(false))
        val hk: ByteArray
        val ecdh: RpEcdh
        val big: ByteArray
        try {
            hk = crypto.random(16)
            ecdh = RpEcdh(crypto)
            val ls = LaunchSpec.encode(LaunchSpec.json(profile, hk, lr.mtuIn, lr.launchRttMs), cipher!!)
            big = TakionProto.big(sid, ls, ecdh.publicKey, ecdh.signature(hk))
        } catch (e: Throwable) { throw Finish(RpEnd(RpCause.INTERNAL, detail = "příprava klíčů ${e::class.simpleName}")) }
        var tag = 0
        while (tag == 0) tag = crypto.random(4).let { RpBytes.u32(it, 0).toInt() }
        val c = TakionCore(tag, big, lr.bigLimit, ackDuplicates = true, padType = RpPadType.DUALSHOCK4, audio = false) { pub, sig ->
            if (!ecdh.remoteSignatureMatches(pub, sig, hk)) log("podpis konzole nesedí (neověřuje se)")
            ecdh.streamKeys(pub, sig, hk)
        }
        val reo = RpVideoReorder()
        val sink = object : RpVideoSink {
            override fun corruptFrame(start: Int, end: Int) { sendVia(c.send(2, TakionProto.corruptFrame(start, end), monoMs())) }
            override fun requestIdr(): Boolean = sendVia(c.send(2, TakionProto.IDR_REQUEST, monoMs()))
            override fun video(data: ByteArray, framesLost: Int, recovered: Boolean): Boolean {
                if (ended) return false
                val ok = try { listener.onVideoFrame(data, framesLost, recovered) } catch (t: Throwable) { log("dekodér: ${t::class.simpleName}"); false }
                val isHeader = data.size > 4 && (if (profile.codec == RpCodec.H264) (data[4].toInt() and 0x1f) == 7
                    else ((data[4].toInt() ushr 1) and 0x3f) in 32..34)
                if (!firstFrame && !isHeader) { firstFrame = true; firstFrameMs = monoMs(); ms("obraz: první snímek ${data.size} B, dekodér ${if (ok) "přijal" else "nepřijal"}") }
                return ok
            }
            override fun unitStats(received: Int, lost: Int) { stats.addFrame(received, lost) }
        }
        val r = RpVideoReceiver(sink, h265 = profile.codec != RpCodec.H264, idrOnFecFailure = idrPriZtrate, clockMs = ::monoMs, log = log)
        core = c; reorder = reo; recv = r
        state = RpMachineState.TAKION
        if (!io.udpOpen(udpPort)) throw Finish(RpEnd(RpCause.TAKION_HANDSHAKE, detail = "Takion: soket nejde otevřít"))
        udpOpen = true
        val now = monoMs()
        handleTk(sendAll(c.start(now)), monoUs())
        ms("Takion: navazuji (UDP $udpPort), BIG ${big.size} B, mez kusu ${lr.bigLimit}, DF nenastavuje se")
        nextCong = now + 200
    }

    /** Odešle Send v pořadí; chyba s failEnd → konec. Vrací výstupy bez Send. */
    private fun sendAll(o: List<TkOut>): List<TkOut> {
        val rest = ArrayList<TkOut>()
        for (x in o) {
            if (x is TkOut.Send) {
                val ok = udpOpen && try { io.udpSend(x.pkt) } catch (_: Throwable) { false }
                if (!ok) {
                    sendErrors++
                    if (x.failEnd != null) { log("Takion: odeslání selhalo → konec ${x.failEnd}"); return listOf(TkOut.Closed(x.failEnd, null)) }
                    val now = monoMs()
                    if (now - lastSendErrorMs >= 10_000) { lastSendErrorMs = now; log("Takion: odeslání selhalo") }
                }
            } else rest.add(x)
        }
        return rest
    }

    /** Odešle datagramy; true = něco odešlo bez chyby. */
    private fun sendVia(o: List<TkOut>): Boolean {
        if (o.isEmpty() || !udpOpen) return false
        var ok = true
        for (x in o) if (x is TkOut.Send) {
            if (!(try { io.udpSend(x.pkt) } catch (_: Throwable) { false })) { ok = false; sendErrors++ }
        }
        return ok
    }

    private fun unit(u: RpVideoUnit) { if (!ended) recv?.unit(u) }

    private fun handleTk(outs: List<TkOut>, nowUs: Long) {
        for (x in outs) {
            if (ended) return
            when (x) {
                is TkOut.Video -> reorder?.let { r -> for (u in r.push(RpVideoUnit.of(x.header, x.body), nowUs)) unit(u) }
                is TkOut.Log -> log("Takion: ${x.text}")
                else -> onTk(x)
            }
        }
    }

    private fun onTk(o: TkOut) {
        when (o) {
            TkOut.Connected -> { state = RpMachineState.WAIT_BANG; ms("Takion: navázán, BIG odeslán, čekám na BANG") }
            is TkOut.Message -> {
                val m = o.msg
                if (m is TkMessage.Bang) { state = RpMachineState.WAIT_STREAMINFO; ms("BANG: $m") }
                else if (m is TkMessage.StreamInfo) ms("STREAMINFO: $m, kodek ${profile.codec}")
                else if (m is TkMessage.Disconnect) ms("konzole poslala DISCONNECT „${m.reason}“")
                else {
                    val typ = m.toString()
                    val n = (otherMsgs[typ] ?: 0L) + 1
                    otherMsgs[typ] = n
                    if (n == 1L) log("zpráva: $m (další stejné jen v souhrnu)")
                }
            }
            is TkOut.StreamReady -> {
                recv?.streamInfo(o.resolutions.map { RpVideoReceiver.Profile(it.width, it.height, it.header) })
                val now = monoMs()
                pad = RpPadSender(now)
                lastSummaryMs = now
                tichoOd = now
                ms("ovladač: zatím jen klidový stav à 200 ms (CONTROLLERCONNECTION ${RpPadType.DUALSHOCK4})")
                state = RpMachineState.STREAMING
                callListener { listener.onConnected() }
            }
            is TkOut.Audio -> stats.addAudio(o.header, o.bodyLength)
            is TkOut.Closed -> throw Finish(RpEnd(causeOf(o.why), o.remoteReason, detail = "Takion: ${o.why}" +
                when (o.why) { TkEnd.REMOTE_DISCONNECT, TkEnd.REMOTE_SHUTDOWN -> " (ukončila konzole)"; TkEnd.NETWORK -> " (příjem skončil chybou)"; else -> "" }))
            else -> {}
        }
    }

    private fun causeOf(e: TkEnd): RpCause = when (e) {
        TkEnd.HANDSHAKE_FAILED -> RpCause.TAKION_HANDSHAKE
        TkEnd.BIG_SEND_FAILED, TkEnd.BANG_TIMEOUT, TkEnd.BANG_VERSION, TkEnd.BANG_KEY, TkEnd.BANG_NO_KEY, TkEnd.ECDH_FAILED -> RpCause.TAKION_BANG
        TkEnd.STREAMINFO_TIMEOUT, TkEnd.STREAMINFO_BAD -> RpCause.TAKION_STREAMINFO
        TkEnd.REMOTE_DISCONNECT, TkEnd.REMOTE_SHUTDOWN -> RpCause.REMOTE_DISCONNECT
        TkEnd.NETWORK -> RpCause.TAKION_RECEIVE
    }

    private inline fun callListener(f: () -> Unit) {
        if (ended) return
        try { f() } catch (e: Throwable) { log("posluchač: ${e::class.simpleName}") }
    }

    /** Hlídání ticha (místní spec díl 5 § 5): 15 s bez jediného datagramu od konzole = konec relace. */
    private fun hlidejTicho(now: Long) {
        val d = core?.stats?.datagrams ?: return
        if (d != tichoDatagramu) { tichoDatagramu = d; tichoOd = now; return }
        if (now - tichoOd >= SILENCE_MS) throw Finish(RpEnd(RpCause.TAKION_RECEIVE, detail = "${SILENCE_MS / 1000} s od konzole nic nepřišlo"))
    }

    private fun summary(final: Boolean) {
        val c = core ?: return
        val r = recv ?: return
        val now = monoMs()
        val secs = maxOf(1L, (now - lastSummaryMs) / 1000)
        lastSummaryMs = now
        val label = if (final) "konec relace" else "$secs s"
        val v = r.stats; val dv = v - lastVideo; lastVideo = v
        val reo = reorder?.let { longArrayOf(it.droppedLate, it.droppedDup, it.evicted, it.skipped) } ?: LongArray(4)
        val dr = LongArray(4) { reo[it] - lastReo[it] }; lastReo = reo
        val tk = c.stats.copy()
        val p = lastTk; lastTk = tk
        ms("rp video $label: snímků ${dv.frames} (${dv.frames / secs}/s, ${dv.bytes * 8 / secs / 1000} kb/s), opraveno FEC ${dv.repaired}, " +
            "neopravitelné ${dv.lostEvents} (${dv.lostFrames} snímků), bez reference ${dv.refMissing}, dekodér nepřijal ${dv.decoderRejected}, " +
            "neplatné ${dv.invalidFrames}, jednotek ${dv.unitsReceived}/ztraceno ${dv.unitsLost}, CORRUPTFRAME ${dv.corruptSent}, " +
            "klíčový snímek vyžádán ${idrAsked}× celkem, přerovnání: pozdě ${dr[0]}, dvakrát ${dr[1]}, vyhozeno ${dr[2]}, díry ${dr[3]}")
        ms("rp takion $label: datagramů ${tk.datagrams - p.datagrams} (obraz ${tk.video - p.video}, zvuk ${tk.audio - p.audio}), " +
            "špatný MAC ${tk.macFail - p.macFail}, vadné ${tk.badPacket - p.badPacket}, zpráv ${tk.messages - p.messages}" +
            "/nečitelných ${tk.badMessages - p.badMessages}, opakováno ${tk.resent - p.resent}, duplikáty ${tk.dataDup - p.dataDup}, " +
            "heartbeat ${tk.heartbeats - p.heartbeats}, řízení heartbeat ${ctrlHeartbeats - lastCtrlHb}, chyb odeslání $sendErrors celkem, " +
            "pozice klíče ven 0x%x dovnitř 0x%x".format(c.localKeyPos, c.remoteKeyPos))
        lastCtrlHb = ctrlHeartbeats
        if (otherMsgs.isNotEmpty()) log("ostatní zprávy celkem: " + otherMsgs.entries.sortedBy { it.key }.joinToString { "${it.key} ×${it.value}" })
        ms("rp ovladač $label: posláno stavů ${tk.states - p.states} (jen klidový stav), historie tlačítek ${tk.histories - p.histories}, hlášení ztrát ${tk.congestions - p.congestions}; " +
            "od konzole vibrace ${tk.rumble - p.rumble}, info ovladače ${tk.controllerInfo - p.controllerInfo}, " +
            "efekty spouští ${tk.triggerEffects - p.triggerEffects}, jiná data ${tk.otherData - p.otherData} (nepoužívá se)")
    }

    /** Konec relace a úklid § 7.1 (pořadí závazné); onEnd přesně jednou. */
    private fun finish(end0: RpEnd) {
        if (ended) return
        ended = true
        val reached = state
        state = RpMachineState.CLOSING
        try { if (lastSummaryMs > 0) summary(true) } catch (_: Throwable) {}
        val c = core
        val tkInfo = c?.stats?.let { ", Takion INIT×${it.initTries} COOKIE×${it.cookieTries} datagramů ${it.datagrams} špatný MAC ${it.macFail}" } ?: ""
        pad = null                                                     // 1 (stav ovladače už ne)
        if (c != null && udpOpen) {                                    // 2 DISCONNECT
            try { for (x in c.stop(monoMs())) if (x is TkOut.Send) try { io.udpSend(x.pkt) } catch (_: Throwable) {} } catch (_: Throwable) {}
        }
        nextCong = Long.MAX_VALUE                                      // 3
        if (udpOpen) { udpOpen = false; try { io.udpClose() } catch (_: Throwable) {} }   // 4
        closeTcp()                                                     // 5
        state = RpMachineState.ENDED
        val result = end0
        ms("konec: důvod ${result.reason.code} (${result.reason.text}), příčina ${result.rpCauseName()}, fáze $reached" +
            (result.text?.let { ", text konzole „$it“" } ?: "") + (result.appReason?.let { ", RP-Application-Reason 0x%08x".format(it) } ?: "") +
            (if (result.detail.isNotEmpty()) " – ${result.detail}" else "") + tkInfo)
        try { listener.onEnd(result) } catch (e: Throwable) { log("posluchač onEnd: ${e::class.simpleName}") }
    }

    companion object {
        /** Kolik ms bez jediného datagramu od konzole ukončí relaci (místní spec díl 5 § 5). */
        const val SILENCE_MS = 15_000L
    }
}
