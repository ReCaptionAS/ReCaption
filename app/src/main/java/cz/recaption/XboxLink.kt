/*
 * ReCaption – příjem obrazu z Xboxu přes vzdálené hraní (xHome, WebRTC).
 *
 * Licence: AGPL-3.0 (viz LICENSE).
 */
package cz.recaption

import android.content.Context
import android.os.SystemClock
import cz.recaption.core.MiniJson
import cz.recaption.core.Ps5
import cz.recaption.core.XboxAuth
import cz.recaption.core.XboxFail
import cz.recaption.core.XboxInput
import cz.recaption.core.XboxMessages
import cz.recaption.core.XboxRetry
import cz.recaption.core.XboxSession
import cz.recaption.core.XboxWire
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Spojení s Xboxem: jen příjem obrazu. Zvuk se nepřehrává a ovládání se neposílá (ovladač se jen
 * ohlásí a hned odhlásí). Vypnutý Xbox se nebudí – čeká se, až ho hráč zapne. „Připojeno“ platí až
 * s prvním snímkem. Snímky jdou do [StreamReader.feedI420] jen tehdy, když o ně čtečka stojí.
 */
class XboxLink(ctx: Context, private val consoleId: String, private val reader: StreamReader,
               private val gpu: Boolean) : ConsoleLink {

    companion object {
        @Volatile var state: Ps5.Link = Ps5.Link.OFF
            private set
        /** Klíč textu (`xb_e_…`) posledního důvodu neúspěchu; null po úspěšném spojení. */
        @Volatile var reason: String? = null
            private set
        /** Kdy přišel první snímek (uptime ms), 0 = nespojeno. */
        @Volatile var connectedSince: Long = 0
            private set

        private val initLock = Any()
        @Volatile private var webrtcReady = false

        /** Knihovna WebRTC se inicializuje jen jednou za běh procesu. */
        private fun initWebRtc(c: Context) {
            if (webrtcReady) return
            synchronized(initLock) {
                if (webrtcReady) return
                PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(c).createInitializationOptions())
                guardAudioThreads()
                webrtcReady = true
            }
        }

        /** Vlákna zvuku WebRTC – zvuk se nepřehrává ani nenahrává, jejich chyba nesmí shodit appku. */
        private val AUDIO_THREADS = setOf("AudioTrackJavaThread", "AudioRecordJavaThread")

        /**
         * Pojistka: kdyby se zvuk přece jen spustil a jeho vlákno spadlo (AssertionError ve
         * WebRtcAudioTrack při novém spojení, hlášení DTK2-S92A), skončí jen to vlákno – ostatní
         * chyby jdou dál původní obsluze (záznam pádu) beze změny.
         */
        private fun guardAudioThreads() {
            val prev = Thread.getDefaultUncaughtExceptionHandler() ?: return
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                val audio = t.name in AUDIO_THREADS &&
                    e.stackTrace.any { it.className.startsWith("org.webrtc.audio.") }
                if (audio) {
                    try { log("chyba zvuku WebRTC (${t.name}): ${e.javaClass.simpleName} – zvuk se nepoužívá, pokračuji") } catch (_: Throwable) { }
                } else prev.uncaughtException(t, e)
            }
        }

        private const val PREPARE_MS = 90_000L
        private const val PREPARE_POLL_MS = 1_000L
        private const val EXCHANGE_MS = 30_000L
        private const val EXCHANGE_POLL_MS = 700L
        private const val SDP_WAIT_S = 10L
        private const val GATHER_WAIT_S = 4L
        /** Zkoumané síťové rozhraní: mobilní data (4), VPN (8) a loopback (16) se nepoužívají. */
        private const val IGNORE_NETWORKS = 4 or 8 or 16

        private fun log(msg: String) = XboxAccount.log(msg)
        private fun uptime() = SystemClock.uptimeMillis()
    }

    private val app: Context = ctx.applicationContext
    private val worker: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "tp-xbox").apply { isDaemon = true }
    }
    @Volatile private var stopped = false
    @Volatile private var session: Session? = null
    private var pending: ScheduledFuture<*>? = null
    private val retry = XboxRetry()
    /** Při minulém pokusu byl Xbox vypnutý (záznam jen poprvé, po zapnutí chvíli počkat). */
    private var wasOff = false
    /** Relace, kterou právě zakládá tento pokus (jen vlákno tp-xbox). */
    private var attempting: Session? = null
    /**
     * Nová relace zakládaná napřed po varování před nečinností – stará zatím běží; převezme obraz
     * s prvním snímkem ([firstFrame]).
     */
    @Volatile private var standby: Session? = null

    /** Relace byla zavřená během zakládání – tiše skončit. */
    private class Closed : Exception()

    override val connectedForMs: Long
        get() {
            val since = connectedSince
            return if (state == Ps5.Link.CONNECTED && since > 0) uptime() - since else 0
        }

    override fun start() {
        stopped = false
        post { attempt() }
    }

    override fun restart(why: String) {
        post {
            if (stopped) return@post
            log("restart: $why")
            closeStandby()
            closeSession()
            failed(XboxFail.NO_VIDEO)
        }
    }

    override fun stop() {
        stopped = true
        pending?.cancel(false)
        closeStandby()
        closeSession()
        state = Ps5.Link.OFF
        connectedSince = 0
        worker.shutdown()
    }

    private fun post(task: () -> Unit) {
        try { worker.execute(task) } catch (_: RejectedExecutionException) { }
    }

    private fun schedule(ms: Long) {
        pending?.cancel(false)
        pending = try { worker.schedule({ attempt() }, ms, TimeUnit.MILLISECONDS) } catch (_: RejectedExecutionException) { null }
    }

    private fun closeSession() {
        val s = session
        session = null
        s?.close()
    }

    private fun closeStandby() {
        val s = standby
        standby = null
        s?.close()
    }

    /**
     * Xbox varoval, že relaci za [secs] s ukončí kvůli nečinnosti (hráč hraje ovladačem u konzole,
     * přes nás nic nejde). Stará relace běží dál, napřed se založí nová a s prvním snímkem obraz
     * převezme – titulky se nepřeruší. Nepovede-li se, naváže se znovu hned (bez čekání na vyhození).
     */
    private fun renew(s: Session, secs: Int) = post {
        if (stopped || session !== s || standby != null) return@post
        log("Xbox varuje před nečinností (konec za $secs s) – nové spojení napřed")
        val n = Session()
        standby = n
        try {
            n.open()
        } catch (_: Closed) {
            // zavřená během zakládání (zastavení, konec) – nic dalšího
        } catch (e: Throwable) {
            val f = (e as? XboxAccount.XboxException)?.fail ?: XboxFail.NETWORK
            log("nové spojení napřed nevyšlo: ${f.name.lowercase()} ${(e.message ?: "").take(60)}")
            if (standby === n) { standby = null; n.close() }
            renewFailed(f)
        }
    }

    /** Nová relace napřed nevyšla: stará stejně brzy skončí – navázat znovu hned. */
    private fun renewFailed(f: XboxFail) {
        if (stopped) return
        if (session != null) {
            closeSession()
            state = Ps5.Link.CONNECTING
            post { attempt() }
        } else failed(f)
    }

    /** Jeden pokus o spojení (vlákno tp-xbox, smí blokovat). */
    private fun attempt() {
        if (stopped || session != null) return
        attempting = null
        state = Ps5.Link.CONNECTING
        connectedSince = 0
        try {
            val list = XboxAccount.consoles(app)
            when (XboxWire.attempt(list, consoleId, wasOff)) {
                XboxWire.Attempt.NOT_FOUND -> throw XboxAccount.XboxException(XboxFail.NOT_FOUND, "konzole není na účtu")
                XboxWire.Attempt.OFFLINE_FIRST, XboxWire.Attempt.OFFLINE -> {
                    if (!wasOff) {
                        val k = list.first { it.id == consoleId }
                        log("Xbox ${k.powerState} – čekám, až ho hráč zapne")
                        wasOff = true
                    }
                    failed(XboxFail.OFFLINE)
                }
                XboxWire.Attempt.WOKE -> {
                    wasOff = false
                    state = Ps5.Link.WAITING
                    schedule(XboxRetry.AFTER_WAKE_MS)
                }
                XboxWire.Attempt.CONNECT -> {
                    val s = Session()
                    session = s
                    attempting = s
                    s.open()
                }
            }
        } catch (_: Closed) {
            // relace se zavřela během zakládání (zastavení / konec z jiného vlákna) – nic dalšího
        } catch (e: XboxAccount.XboxException) {
            log("chyba ${e.fail}: ${e.message}")
            setupFailed(e.fail)
        } catch (e: Throwable) {
            // i Error z knihovny WebRTC – jinak by stav zůstal „připojuje se“ bez dalšího pokusu (revize 1.4-rc7)
            log("chyba ${e.javaClass.simpleName}: ${(e.message ?: "").take(80)}")
            setupFailed(XboxFail.NETWORK)
        }
    }

    /**
     * Zakládání skončilo výjimkou (záznam už je zapsaný). Po zastavení se nic nehlásí; relaci, kterou
     * mezitím ukončilo jiné vlákno (a neúspěch už nahlásilo), nehlásit podruhé.
     */
    private fun setupFailed(f: XboxFail) {
        if (stopped) return
        val s = attempting
        if (s != null && session !== s) return
        closeSession()
        failed(f)
    }

    /** Neúspěch: rozhodnout o dalším pokusu (vlákno tp-xbox). */
    private fun failed(f: XboxFail) {
        if (stopped) return
        val d = retry.failed(f, uptime())
        reason = f.textKey
        state = d.state
        connectedSince = 0
        log("stav ${d.state} (${f.name.lowercase()})" + (d.retryInMs?.let { ", znovu za ${it / 1000} s" } ?: ""))
        d.retryInMs?.let { schedule(it) }
    }

    /** Relace skončila (z kteréhokoli vlákna); platí jen pro aktuální relaci nebo relaci napřed. */
    private fun ended(s: Session, f: XboxFail) = post {
        if (s === standby) {
            standby = null
            s.close()
            log("nové spojení napřed skončilo (${f.name.lowercase()})")
            renewFailed(f)
            return@post
        }
        if (session !== s) return@post
        if (standby != null) {
            // stará relace skončila dřív, než nová napřed převzala obraz – počkat na ni
            session = null
            s.close()
            state = Ps5.Link.CONNECTING
            log("staré spojení skončilo, čekám na nové")
            return@post
        }
        closeSession()
        failed(f)
    }

    private fun firstFrame(s: Session, at: Long) = post {
        if (stopped) return@post
        if (s === standby) {
            // nová relace napřed převzala obraz; starou zavřít (relaci na Xboxu jen, má-li jinou adresu)
            standby = null
            val old = session
            session = s
            if (old != null) old.close(remote = old.url != s.url)
            log("nové spojení převzalo obraz")
            state = Ps5.Link.CONNECTED
            reason = null
            if (connectedSince == 0L) connectedSince = at
            retry.connected(at)
            return@post
        }
        if (session !== s) return@post
        log("spojeno (obraz chodí)")
        state = Ps5.Link.CONNECTED
        reason = null
        connectedSince = at
        retry.connected(at)
    }

    // =====================================================================================

    /** Jedna relace vzdáleného hraní: požadavky na xHome, WebRTC a datové kanály. */
    private inner class Session {
        private val closed = AtomicBoolean(false)
        private val timer: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "tp-xbox-relace").apply { isDaemon = true }
        }
        private val res = Any()
        @Volatile private var stream: XboxAuth.Stream? = null
        @Volatile var url: String? = null
            private set

        private var egl: EglBase? = null
        private var adm: JavaAudioDeviceModule? = null
        private var factory: PeerConnectionFactory? = null
        private var pc: PeerConnection? = null
        private val channels = LinkedHashMap<String, DataChannel>()

        private val gathered = CountDownLatch(1)
        private val local = ArrayList<XboxSession.Candidate>()

        private val frames = AtomicLong()
        @Volatile private var lastFrameAt = 0L
        @Volatile private var iceConnectedAt = 0L
        private var feedbackSeq = 0L
        @Volatile private var feedbackSent = 0L
        private var keyframeAt = 0L
        private val loggedChannels = HashSet<String>()

        /** Stopa obrazu se [sink] – při zavření se sink odebere dřív, než se spojení uvolní. */
        @Volatile private var videoTrack: VideoTrack? = null
        /** Vlastní vlákno čtečky: dekodér WebRTC snímek jen zkopíruje a hned se vrátí. */
        private val frameWorker: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "tp-xbox-snimky").apply { isDaemon = true }
        }
        private val frameLock = Any()
        /** Kopie snímku čekající na čtečku (nejvýš jedna, novější přepíše starší). */
        private var pendingFrame: FrameCopy? = null
        /** Volný buffer pro další kopii (ať se nealokuje přes 1 MB na každý snímek). */
        private var spareFrame: FrameCopy? = null

        private fun alive() { if (closed.get()) throw Closed() }

        private fun pause(ms: Long) {
            val until = uptime() + ms
            while (true) {
                alive()
                val left = until - uptime()
                if (left <= 0) return
                Thread.sleep(minOf(left, 100L))
            }
        }

        private fun ok(st: Int) = st in 200..299

        /** Požadavek na `<url relace>/<co>`; při 401/403 jednou obnovit streamovací token a zopakovat. */
        private fun req(method: String, what: String, body: String?): Pair<Int, String> {
            alive()
            val base = url ?: throw XboxAccount.XboxException(XboxFail.NETWORK, "$what bez relace")
            var r = XboxAccount.http(method, "$base/$what", body, headers = XboxAccount.gssvHeaders(stream!!))
            if (XboxSession.authExpired(r.first) && !closed.get()) {
                log("$what ${r.first} → obnovuji token")
                try {
                    stream = XboxAccount.renewStream(app)
                } catch (e: XboxAccount.XboxException) {
                    log("obnova tokenu: ${e.fail}"); return r
                } catch (e: Exception) {
                    log("obnova tokenu: ${e.javaClass.simpleName}"); return r
                }
                r = XboxAccount.http(method, "$base/$what", body, headers = XboxAccount.gssvHeaders(stream!!))
                log("$what po obnově ${r.first}")
            }
            return r
        }

        /** Založení a navázání relace (vlákno tp-xbox, blokuje). */
        fun open() {
            val s = XboxAccount.stream(app)
            stream = s

            // 1. založení relace
            val (st, text) = XboxAccount.http("POST", "${s.baseUri}/v5/sessions/home/play",
                XboxWire.playBody(consoleId), headers = XboxAccount.gssvHeaders(s))
            if (XboxSession.authExpired(st)) throw XboxAccount.XboxException(XboxFail.AUTH, "play $st")
            if (!ok(st)) throw XboxAccount.XboxException(if (st == 0) XboxFail.NETWORK else XboxFail.REFUSED, "play $st")
            val path = (MiniJson.obj(text)?.get("sessionPath") as? String)?.takeIf { it.isNotEmpty() }
                ?: throw XboxAccount.XboxException(XboxFail.REFUSED, "play bez relace")
            url = XboxSession.sessionUrl(s.baseUri, path)
            log("relace založena")

            // 2. čekání, až Xbox relaci připraví
            prepare(path)

            // 3. nastavení relace
            val (cs, ct) = req("GET", "configuration", null)
            val keepAlive = if (ok(cs)) XboxSession.keepAliveSeconds(ct) else 20
            log("keepalive $keepAlive s")

            // 4.–6. WebRTC, nabídka a kandidáti
            build()
            offer()
            ice()

            // 7. udržování relace
            periodic(keepAlive * 1000L, keepAlive * 1000L) {
                val (ks, _) = try { req("POST", "keepalive", XboxWire.KEEPALIVE_BODY) } catch (_: Exception) { return@periodic }
                if (!ok(ks)) log("keepalive $ks")
                if (feedbackSent > 0) log("zpětná vazba snímků: $feedbackSent, snímků ${frames.get()}")
            }
        }

        private fun prepare(path: String) {
            val deadline = uptime() + PREPARE_MS
            var seen = false
            var lastName: String? = null
            var connectSent = false
            while (uptime() < deadline) {
                val (st, text) = req("GET", "state", null)
                if (XboxSession.authExpired(st)) throw XboxAccount.XboxException(XboxFail.AUTH, "state $st")
                if (ok(st)) {
                    val s = XboxSession.state(text)
                    if (!seen || s.name != lastName) {
                        seen = true; lastName = s.name
                        log("stav relace ${s.name ?: "?"}")
                    }
                    s.transferUri?.let {
                        val moved = XboxSession.sessionUrl(it, path)
                        if (moved != url) { url = moved; log("relace přesunuta (transferUri)") }
                    }
                    when (s.step) {
                        XboxSession.Step.READY -> { log("Xbox připraven"); return }
                        XboxSession.Step.CONNECT -> if (!connectSent) {
                            connectSent = true
                            val token = XboxAccount.transferToken(app)
                            val (cs, _) = req("POST", "connect", XboxWire.connectBody(token))
                            if (!ok(cs)) throw XboxAccount.XboxException(XboxFail.AUTH, "connect $cs")
                        }
                        XboxSession.Step.FAILED -> {
                            val err = s.error ?: ""
                            throw XboxAccount.XboxException(XboxSession.failOf(err), "relace: ${err.take(60)}")
                        }
                        XboxSession.Step.WAIT -> Unit
                    }
                }
                pause(PREPARE_POLL_MS)
            }
            throw XboxAccount.XboxException(XboxFail.TIMEOUT, "stav")
        }

        /** Čekání na odpověď Xboxu na naši nabídku / kandidáty (GET téže cesty). */
        private fun exchange(what: String): String {
            val deadline = uptime() + EXCHANGE_MS
            while (uptime() < deadline) {
                val (st, text) = req("GET", what, null)
                if (st == 200 && text.isNotEmpty()) {
                    XboxSession.exchangeResponse(text)?.let { return it }
                    XboxSession.exchangeError(text)?.let {
                        throw XboxAccount.XboxException(XboxFail.REFUSED, "$what: ${it.take(60)}")
                    }
                }
                pause(EXCHANGE_POLL_MS)
            }
            throw XboxAccount.XboxException(XboxFail.TIMEOUT, what)
        }

        // ---------------- WebRTC ----------------

        private fun build(): Unit = synchronized(res) {
            alive()
            initWebRtc(app)
            val e = if (gpu) EglBase.create() else null
            egl = e
            val ctx = e?.eglBaseContext
            val audio = JavaAudioDeviceModule.builder(app)
                .setUseHardwareAcousticEchoCanceler(false)
                .setUseHardwareNoiseSuppressor(false)
                .createAudioDeviceModule()
            audio.setSpeakerMute(true)
            audio.setMicrophoneMute(true)
            adm = audio
            val f = PeerConnectionFactory.builder()
                .setOptions(PeerConnectionFactory.Options().apply { networkIgnoreMask = IGNORE_NETWORKS })
                .setAudioDeviceModule(audio)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(ctx, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(ctx))
                .createPeerConnectionFactory()
            factory = f
            val config = PeerConnection.RTCConfiguration(emptyList()).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                candidateNetworkPolicy = PeerConnection.CandidateNetworkPolicy.LOW_COST
            }
            val p = f.createPeerConnection(config, observer)
                ?: throw XboxAccount.XboxException(XboxFail.ICE, "WebRTC")
            pc = p
            // Zvuk hraje TV sama z HDMI: přijatý zvuk nepřehrávat a nic nenahrávat. Nabídka SDP se tím
            // nemění (zvukový kanál v ní zůstává, jak ho Xbox čeká), jen se nespustí vlákno přehrávání.
            try { p.setAudioPlayout(false) } catch (_: Throwable) { }
            try { p.setAudioRecording(false) } catch (_: Throwable) { }
            for ((name, protocol) in XboxWire.CHANNELS) {
                val ch = p.createDataChannel(name, DataChannel.Init().apply { ordered = true; this.protocol = protocol })
                    ?: throw XboxAccount.XboxException(XboxFail.ICE, "WebRTC")
                ch.registerObserver(ChannelWatch(name, ch))
                channels[name] = ch
            }
            p.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV))
            p.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY))
        }

        private fun <T> withPc(block: (PeerConnection) -> T): T = synchronized(res) {
            alive()
            block(pc ?: throw Closed())
        }

        private fun offer() {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            }
            val made = SdpWait()
            withPc { it.createOffer(made, constraints) }
            val desc = made.await() ?: throw XboxAccount.XboxException(XboxFail.ICE, "offer: ${made.error ?: "bez odpovědi"}")
            val sdp = XboxSession.preferH264(desc.description)
            log(XboxSession.offerLine(sdp))
            val set = SdpWait()
            withPc { it.setLocalDescription(set, SessionDescription(SessionDescription.Type.OFFER, sdp)) }
            if (set.awaitSet() == false) throw XboxAccount.XboxException(XboxFail.REFUSED, "local SDP: ${set.error ?: "bez odpovědi"}")

            val (st, _) = req("POST", "sdp", XboxWire.offerBody(sdp))
            if (!ok(st)) throw XboxAccount.XboxException(XboxFail.REFUSED, "sdp $st")
            val answer = XboxSession.sdpAnswer(exchange("sdp"))
            val remote = answer.sdp
            if (!answer.ok || remote == null) throw XboxAccount.XboxException(XboxFail.REFUSED, "sdp odmítnuto")
            val rset = SdpWait()
            withPc { it.setRemoteDescription(rset, SessionDescription(SessionDescription.Type.ANSWER, remote)) }
            if (rset.awaitSet() == false) throw XboxAccount.XboxException(XboxFail.REFUSED, "remote SDP: ${rset.error ?: "bez odpovědi"}")
        }

        private fun ice() {
            gathered.await(GATHER_WAIT_S, TimeUnit.SECONDS)
            alive()
            val ours = synchronized(local) { ArrayList(local) }
            val (st, _) = req("POST", "ice", XboxWire.iceBody(ours))
            if (!ok(st)) throw XboxAccount.XboxException(XboxFail.ICE, "ice $st")
            val theirs = XboxSession.remoteCandidates(exchange("ice"))
            withPc { p -> for (c in theirs) p.addIceCandidate(IceCandidate(c.mid, c.index, c.text)) }
            log("ICE: naše ${ours.size}, Xbox ${theirs.size}")
        }

        /** Čekání na výsledek createOffer / setLocal / setRemote. */
        private inner class SdpWait : SdpObserver {
            private val done = CountDownLatch(1)
            @Volatile var desc: SessionDescription? = null
            @Volatile var error: String? = null
            @Volatile private var set = false
            override fun onCreateSuccess(d: SessionDescription?) { desc = d; done.countDown() }
            override fun onSetSuccess() { set = true; done.countDown() }
            override fun onCreateFailure(e: String?) { error = e ?: "?"; done.countDown() }
            override fun onSetFailure(e: String?) { error = e ?: "?"; done.countDown() }
            fun await(): SessionDescription? { waitDone(); return desc }
            /** true nastaveno, false výslovné selhání, null bez odpovědi do 10 s (pak se pokračuje). */
            fun awaitSet(): Boolean? { waitDone(); return if (set) true else if (error != null) false else null }
            private fun waitDone() {
                val until = uptime() + SDP_WAIT_S * 1000
                while (!done.await(100, TimeUnit.MILLISECONDS)) {
                    alive()
                    if (uptime() >= until) return
                }
            }
        }

        /*
         * Zpětná volání z nativních vláken WebRTC: výjimka ani Error z nich nesmí utéct do nativního
         * kódu (ten na ni shodí celý proces – „pád v nativní části“), proto vše v [safe]. Zámek [res]
         * se v nich nebere: zavření pod ním čeká na tatáž vlákna WebRTC (uváznutí).
         */
        private val sink = VideoSink { frame -> safe { onFrame(frame) } }

        private val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) = safe { iceChange(s) }

            private fun iceChange(s: PeerConnection.IceConnectionState?) {
                log("ICE $s")
                when (s) {
                    PeerConnection.IceConnectionState.CONNECTED -> if (iceConnectedAt == 0L) {
                        iceConnectedAt = uptime()
                        later(XboxSession.FIRST_FRAME_MS) {
                            if (frames.get() == 0L && !closed.get()) {
                                log("po spojení žádný snímek")
                                ended(this@Session, XboxFail.NO_VIDEO)
                            }
                        }
                    }
                    PeerConnection.IceConnectionState.FAILED -> ended(this@Session, XboxFail.ICE)
                    PeerConnection.IceConnectionState.CLOSED -> if (!closed.get()) ended(this@Session, XboxFail.KICKED)
                    else -> Unit
                }
            }
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) = safe {
                if (s == PeerConnection.IceGatheringState.COMPLETE) gathered.countDown()
            }
            override fun onIceCandidate(c: IceCandidate?) = safe {
                if (c == null) return@safe
                synchronized(local) { local += XboxSession.Candidate(c.sdpMid ?: "0", c.sdpMLineIndex, c.sdp) }
            }
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
            override fun onAddStream(s: MediaStream?) {}
            override fun onRemoveStream(s: MediaStream?) {}
            override fun onDataChannel(d: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) {}
            override fun onTrack(t: RtpTransceiver?) = safe {
                if (closed.get()) return@safe
                when (val track = t?.receiver?.track()) {
                    is VideoTrack -> if (videoTrack == null) { videoTrack = track; track.addSink(sink) }
                    null -> Unit
                    else -> if (track.kind() == MediaStreamTrack.AUDIO_TRACK_KIND) track.setEnabled(false)
                }
            }
        }

        // ---------------- datové kanály ----------------

        private inner class ChannelWatch(private val name: String, private val ch: DataChannel) : DataChannel.Observer {
            override fun onBufferedAmountChange(previous: Long) {}
            override fun onStateChange() = safe {
                if (!closed.get() && name == "message" && ch.state() == DataChannel.State.OPEN) {
                    onTimer { sendText("message", XboxWire.handshake(UUID.randomUUID().toString())) }
                }
            }
            override fun onMessage(b: DataChannel.Buffer) = safe {
                // buffer platí jen během volání – zkopírovat hned
                val d = b.data.duplicate()
                val data = ByteArray(d.remaining())
                d.get(data)
                onTimer { received(name, data) }
            }
        }

        private fun send(name: String, data: ByteArray): Unit = synchronized(res) {
            if (closed.get()) return@synchronized
            val ch = channels[name] ?: return@synchronized
            try {
                if (ch.state() != DataChannel.State.OPEN) return@synchronized
                ch.send(DataChannel.Buffer(ByteBuffer.wrap(data), true))
            } catch (_: Exception) { }
        }

        private fun sendText(name: String, text: String) = send(name, text.toByteArray(Charsets.UTF_8))

        private fun received(name: String, data: ByteArray) {
            if (closed.get()) return
            if (name != "message") {
                if (loggedChannels.add(name)) log(XboxWire.channelLine(name, data))
                return
            }
            val m = XboxMessages.parse(data.toString(Charsets.UTF_8)) ?: return
            XboxMessages.logLine(m)?.let { log(it) }
            XboxMessages.reply(m)?.let { sendText("message", it) }
            if (m.type == "HandshakeAck") handshakeDone()
            if ((m.type == "TransactionStart" || m.type == "Message") && XboxMessages.isDisconnect(m)) {
                val idle = XboxMessages.idleWarningSeconds(m)
                if (idle != null) {
                    // jen varování („za N s vyhodím“) – relace ještě běží, titulky jdou dál
                    renew(this, idle)
                    return
                }
                log("Xbox ukončil spojení po ${XboxWire.minutesSince(iceConnectedAt, uptime())} min")
                ended(this, XboxFail.KICKED)
            }
        }

        /** Po potvrzení handshake: ovladač na chvíli, údaje klienta, zpětná vazba a žádost o obraz. */
        private fun handshakeDone() {
            log("handshake")
            for (c in XboxWire.CONTROL_AFTER_HANDSHAKE) sendText("control", c)
            send("input", XboxInput.clientMetadata(uptime().toDouble(), 0, 0))
            periodic(XboxInput.FEEDBACK_MS, XboxInput.FEEDBACK_MS) { feedback() }
            val installId = UUID.randomUUID().toString()
            for ((target, content) in XboxWire.settings(installId)) {
                sendText("message", XboxWire.message(target, content, UUID.randomUUID().toString()))
            }
            requestKeyframe()
            periodic(XboxWire.KEYFRAME_FIRST_MS, XboxWire.KEYFRAME_CHECK_MS) {
                if (XboxWire.needKeyframe(uptime(), lastFrameAt, keyframeAt)) requestKeyframe()
            }
        }

        private fun requestKeyframe() {
            sendText("control", XboxWire.CONTROL_KEYFRAME)
            keyframeAt = uptime()
        }

        /** Zpráva o zobrazeném snímku – bez ní Xbox usoudí, že se nikdo nedívá, a relaci ukončí. */
        private fun feedback() {
            val last = lastFrameAt
            if (last == 0L) return
            val now = uptime()
            feedbackSeq++
            val frame = XboxInput.feedbackFrame(now, last, System.currentTimeMillis())
            send("input", XboxInput.metadataPacket(feedbackSeq, now, listOf(frame)))
            feedbackSent++
            if (feedbackSent == 1L) log("zpětná vazba snímků zapnuta (každou 1 s)")
        }

        // ---------------- snímky ----------------

        private fun onFrame(frame: VideoFrame) {
            if (closed.get()) return
            val n = frames.incrementAndGet()
            val now = uptime()
            lastFrameAt = now
            val buffer = frame.buffer
            if (n == 1L) {
                log("první snímek ${buffer.width}x${buffer.height} (${buffer.javaClass.simpleName}${if (gpu) "" else ", bez GPU"})")
                firstFrame(this, now)
            }
            // nová relace napřed (staré ještě běží): obraz zatím nečíst, převezme ho po prvním snímku
            if (session !== this) return
            // čtečka ještě nevzala předchozí kopii, nebo snímek nechce → nepřevádět
            val busy = synchronized(frameLock) { pendingFrame != null }
            if (busy || !reader.wantsFrame()) { reader.frameSkipped(); return }
            // Snímek i I420 platí jen během tohoto volání: roviny zkopírovat do vlastní paměti,
            // I420 hned uvolnit a čtečku (pomalá, kreslí i náhledy) pustit na vlastním vlákně.
            val i420 = try { buffer.toI420() } catch (_: Throwable) { null } ?: return
            val copy = try {
                if (closed.get()) null
                else FrameCopy.from(i420, synchronized(frameLock) { spareFrame.also { spareFrame = null } })
            } finally {
                try { i420.release() } catch (_: Throwable) { }
            }
            if (copy == null) { if (!closed.get()) reader.frameSkipped(); return }
            val first = synchronized(frameLock) {
                val none = pendingFrame == null
                pendingFrame?.let { spareFrame = it }
                pendingFrame = copy
                none
            }
            if (first && !closed.get()) {
                try { frameWorker.execute { safe { feedPending() } } } catch (_: RejectedExecutionException) { }
            }
        }

        /** Vlákno tp-xbox-snimky: čekající kopii předá čtečce a buffer vrátí k dalšímu použití. */
        private fun feedPending() {
            val c = synchronized(frameLock) { pendingFrame.also { pendingFrame = null } } ?: return
            try {
                if (!closed.get()) reader.feedI420(ByteBuffer.wrap(c.y), c.strideY, ByteBuffer.wrap(c.u), c.strideU,
                    ByteBuffer.wrap(c.v), c.strideV, c.width, c.height)
            } finally {
                synchronized(frameLock) { if (spareFrame == null) spareFrame = c }
            }
        }

        // ---------------- časovače ----------------

        private fun onTimer(task: () -> Unit) {
            try { timer.execute { if (!closed.get()) task() } } catch (_: RejectedExecutionException) { }
        }

        private fun later(ms: Long, task: () -> Unit) {
            try { timer.schedule({ if (!closed.get()) task() }, ms, TimeUnit.MILLISECONDS) } catch (_: RejectedExecutionException) { }
        }

        private fun periodic(first: Long, every: Long, task: () -> Unit) {
            try {
                timer.scheduleAtFixedRate({
                    if (!closed.get()) try { task() } catch (_: Exception) { }
                }, first, every, TimeUnit.MILLISECONDS)
            } catch (_: RejectedExecutionException) { }
        }

        // ---------------- konec ----------------

        /**
         * Zavřít relaci (opakovatelné, z kteréhokoli vlákna). [remote] false = relaci na Xboxu nerušit
         * (nová relace napřed dostala tutéž adresu).
         */
        fun close(remote: Boolean = true) {
            if (!closed.compareAndSet(false, true)) return
            gathered.countDown()
            // časovače (zpětná vazba, klíčový snímek, keepalive) a čtečka snímků už nic nespustí
            timer.shutdownNow()
            frameWorker.shutdownNow()
            Thread({
                val u = url
                val s = stream
                if (remote && u != null && s != null) {
                    try { XboxAccount.http("DELETE", u, null, headers = XboxAccount.gssvHeaders(s)) } catch (_: Exception) { }
                }
                // pořadí je důležité – jinak nativní knihovna padá
                synchronized(res) {
                    // nejdřív odpojit čtečku od stopy (počká na právě běžící snímek)
                    try { videoTrack?.removeSink(sink) } catch (_: Throwable) { }
                    videoTrack = null
                    try { pc?.close() } catch (_: Exception) { }
                    for (ch in channels.values) {
                        try { ch.unregisterObserver(); ch.dispose() } catch (_: Exception) { }
                    }
                    channels.clear()
                    try { pc?.dispose() } catch (_: Exception) { }
                    pc = null
                    try { factory?.dispose() } catch (_: Exception) { }
                    factory = null
                    try { adm?.release() } catch (_: Exception) { }
                    adm = null
                    try { egl?.release() } catch (_: Exception) { }
                    egl = null
                }
                synchronized(frameLock) { pendingFrame = null; spareFrame = null }
                log("relace ukončena (snímků ${frames.get()}, zpětná vazba $feedbackSent)")
            }, "tp-xbox-konec").apply { isDaemon = true }.start()
        }
    }
}

/** Zkopírované roviny I420 jednoho snímku (vlastní paměť, nezávislá na WebRTC). */
private class FrameCopy(var y: ByteArray, var u: ByteArray, var v: ByteArray) {
    var strideY = 0; var strideU = 0; var strideV = 0
    var width = 0; var height = 0

    companion object {
        /** Kopie z [i] (jen dokud platí); [reuse] = starý buffer, když se vejde. null = nesmyslné rozměry. */
        fun from(i: VideoFrame.I420Buffer, reuse: FrameCopy?): FrameCopy? {
            val w = i.width; val h = i.height
            if (w <= 0 || h <= 0 || i.strideY < w) return null
            val ch = (h + 1) / 2
            val ny = i.strideY * h; val nu = i.strideU * ch; val nv = i.strideV * ch
            if (nu <= 0 || nv <= 0) return null
            val c = reuse ?: FrameCopy(ByteArray(0), ByteArray(0), ByteArray(0))
            if (c.y.size < ny) c.y = ByteArray(ny)
            if (c.u.size < nu) c.u = ByteArray(nu)
            if (c.v.size < nv) c.v = ByteArray(nv)
            copy(i.dataY, c.y, ny); copy(i.dataU, c.u, nu); copy(i.dataV, c.v, nv)
            c.strideY = i.strideY; c.strideU = i.strideU; c.strideV = i.strideV
            c.width = w; c.height = h
            return c
        }

        private fun copy(src: ByteBuffer, dst: ByteArray, n: Int) {
            val d = src.duplicate().apply { position(0) }
            val k = minOf(n, d.remaining())
            d.get(dst, 0, k)
            if (k < n) java.util.Arrays.fill(dst, k, n, 0)
        }
    }
}

/** Tělo zpětného volání z nativního vlákna WebRTC: výjimka ani Error nesmí utéct ven, jen se zapíše. */
private inline fun safe(block: () -> Unit) {
    try { block() } catch (t: Throwable) {
        try { XboxAccount.log("chyba ve zpětném volání WebRTC: ${t.javaClass.simpleName}: ${(t.message ?: "").take(80)}") } catch (_: Throwable) { }
    }
}
