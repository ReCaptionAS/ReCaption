// Xbox z iPhonu (díl 8): stejné požadavky, čtení odpovědí a rozhodnutí jako XboxAccount / XboxLink na Androidu
// (core/Xbox.kt, core/XboxWire.kt). Síť, WebRTC a Keychain dělá Swift (XboxUcet.swift, XboxSpojeni.swift);
// sem jde jen to, co je na Androidu ve společné logice – jednoduché typy, ať Swift nepracuje s Kotlin enumy.
package cz.recaption.ios

import cz.recaption.core.XboxAuth
import cz.recaption.core.XboxFail
import cz.recaption.core.XboxInput
import cz.recaption.core.XboxMessages
import cz.recaption.core.XboxRetry
import cz.recaption.core.XboxSession
import cz.recaption.core.XboxWire

object XboxIos {
    // ---------------- adresy a formuláře ----------------

    val urlKodu: String get() = XboxAuth.DEVICE_CODE_URL
    val urlTokenu: String get() = XboxAuth.TOKEN_URL
    val urlUzivatele: String get() = XboxAuth.USER_AUTH_URL
    val urlXsts: String get() = XboxAuth.XSTS_URL
    val urlXhome: String get() = XboxAuth.XHOME_LOGIN_URL
    val urlPrenosu: String get() = XboxAuth.TRANSFER_URL

    fun formKodu(): String = XboxWire.deviceCodeForm()
    fun formCekani(kodZarizeni: String): String = XboxWire.pollForm(kodZarizeni)
    fun formObnovy(obnovovaci: String): String = XboxWire.refreshForm(obnovovaci)
    fun formPrenosu(obnovovaci: String): String = XboxWire.transferForm(obnovovaci)
    fun teloUzivatele(pristup: String): String = XboxWire.userAuthBody(pristup)
    fun teloXsts(uzivatelsky: String): String = XboxWire.xstsBody(uzivatelsky)
    fun teloXhome(xsts: String): String = XboxWire.xhomeLoginBody(xsts)

    val hlavickyXbl: Map<String, String> get() = XboxWire.XBL_HEADERS
    val hlavickyXhome: Map<String, String> get() = XboxWire.XHOME_LOGIN_HEADERS
    fun hlavickyRelace(gsToken: String): Map<String, String> = XboxWire.gssvHeaders(gsToken)
    fun oblast(adresa: String): String = XboxWire.region(adresa)

    // ---------------- přihlášení ----------------

    class Kod(val uzivatelsky: String, val adresa: String, val kratkaAdresa: String, val zarizeni: String,
              val intervalS: Int, val platiDo: Long)

    fun kod(json: String, nyni: Long): Kod? = XboxAuth.parseDeviceCode(json, nyni)?.let {
        Kod(it.userCode, it.verificationUri, XboxAuth.shortLink(it.verificationUri), it.deviceCode, it.intervalS, it.expiresAt)
    }

    /** Odpověď na čekání: 0 = ještě ne, 1 = zpomalit, 2 = konec (vypršel, odmítnuto, chyba). */
    fun cekani(json: String): Int = when (XboxAuth.pollState(json)) {
        XboxAuth.Poll.PENDING -> 0
        XboxAuth.Poll.SLOW_DOWN -> 1
        else -> 2
    }

    class Tokeny(val pristup: String, val obnovovaci: String?, val platiDo: Long)

    fun tokeny(json: String, nyni: Long): Tokeny? =
        XboxAuth.parseTokens(json, nyni)?.let { Tokeny(it.access, it.refresh, it.expiresAt) }

    fun platny(platiDo: Long, nyni: Long): Boolean = XboxAuth.valid(platiDo, nyni)

    /** Výsledek obnovy: 0 = v pořádku, 1 = přihlášení neplatí (odhlásit), 2 = zkusit později (síť – nikdy neodhlašovat). */
    fun obnova(stav: Int, json: String): Int = when (XboxAuth.refreshOutcome(stav, json)) {
        XboxAuth.Refresh.OK -> 0
        XboxAuth.Refresh.SIGNED_OUT -> 1
        XboxAuth.Refresh.RETRY -> 2
    }

    fun uzivatelskyToken(json: String): String? = XboxAuth.parseUserToken(json)

    class Xsts(val token: String, val jmeno: String?)

    fun xsts(json: String): Xsts? = XboxAuth.parseXsts(json)?.let { Xsts(it.token, it.gamertag) }

    /** Proč XSTS odmítl (jméno [XboxFail]: PROFILE, AUTH, NETWORK). */
    fun chybaXsts(stav: Int, json: String): String = XboxAuth.xstsError(stav, json).name

    class Proud(val token: String, val adresa: String, val platiDo: Long)

    fun proud(json: String, nyni: Long): Proud? =
        XboxAuth.parseStream(json, nyni)?.let { Proud(it.gsToken, it.baseUri, it.expiresAt) }

    class Konzole(val id: String, val jmeno: String, val stav: String, val zapnuta: Boolean)

    fun konzole(json: String): List<Konzole>? =
        XboxAuth.parseConsoles(json)?.map { Konzole(it.id, it.name, it.powerState, it.isOn) }

    /** Co s vybraným Xboxem: 0 = není na účtu, 1 = vypnutý (poprvé), 2 = vypnutý, 3 = právě zapnutý, 4 = spojit. */
    fun pokus(seznam: List<Konzole>, id: String, bylVypnuty: Boolean): Int =
        when (XboxWire.attempt(seznam.map { XboxAuth.XboxConsole(it.id, it.jmeno, it.stav) }, id, bylVypnuty)) {
            XboxWire.Attempt.NOT_FOUND -> 0
            XboxWire.Attempt.OFFLINE_FIRST -> 1
            XboxWire.Attempt.OFFLINE -> 2
            XboxWire.Attempt.WOKE -> 3
            XboxWire.Attempt.CONNECT -> 4
        }

    /** Klíč textu chyby (`xb_e_…`) k jménu [XboxFail]; neznámé jméno = chyba sítě. */
    fun textChyby(chyba: String): String = selhani(chyba).textKey

    private fun selhani(chyba: String): XboxFail = XboxFail.values().firstOrNull { it.name == chyba } ?: XboxFail.NETWORK

    // ---------------- relace ----------------

    fun teloHrani(konzoleId: String): String = XboxWire.playBody(konzoleId)
    fun teloConnect(token: String): String = XboxWire.connectBody(token)
    fun teloNabidky(sdp: String): String = XboxWire.offerBody(sdp)
    val teloKeepAlive: String get() = XboxWire.KEEPALIVE_BODY

    class Kandidat(val mid: String, val index: Int, val text: String)

    fun teloIce(kandidati: List<Kandidat>): String = XboxWire.iceBody(kandidati.map { XboxSession.Candidate(it.mid, it.index, it.text) })

    /** Cesta relace z odpovědi na založení (`sessionPath`), null = chybí. */
    fun cestaRelace(json: String): String? =
        (cz.recaption.core.MiniJson.obj(json)?.get("sessionPath") as? String)?.takeIf { it.isNotEmpty() }

    fun adresaRelace(hostitel: String, cesta: String): String = XboxSession.sessionUrl(hostitel, cesta)
    fun vyprselToken(stav: Int): Boolean = XboxSession.authExpired(stav)

    /** Stav relace: [krok] 0 = čekat, 1 = poslat connect, 2 = připraveno, 3 = selhalo ([chyba] = jméno [XboxFail]). */
    class StavRelace(val krok: Int, val chyba: String, val popis: String, val jmeno: String, val prenos: String?)

    fun stavRelace(json: String): StavRelace {
        val s = XboxSession.state(json)
        val krok = when (s.step) {
            XboxSession.Step.WAIT -> 0
            XboxSession.Step.CONNECT -> 1
            XboxSession.Step.READY -> 2
            XboxSession.Step.FAILED -> 3
        }
        val popis = s.error ?: ""
        return StavRelace(krok, XboxSession.failOf(popis).name, popis, s.name ?: "?", s.transferUri)
    }

    fun keepAlive(json: String): Int = XboxSession.keepAliveSeconds(json)
    fun odpovedVymeny(json: String): String? = XboxSession.exchangeResponse(json)
    fun chybaVymeny(json: String): String? = XboxSession.exchangeError(json)

    /** SDP odpovědi Xboxu; null = odmítnuto. */
    fun sdpOdpovedi(vymena: String): String? = XboxSession.sdpAnswer(vymena).let { if (it.ok) it.sdp else null }

    fun kandidatiXboxu(vymena: String): List<Kandidat> =
        XboxSession.remoteCandidates(vymena).map { Kandidat(it.mid, it.index, it.text) }

    fun preferH264(sdp: String): String = XboxSession.preferH264(sdp)
    fun radekNabidky(sdp: String): String = XboxSession.offerLine(sdp)
    val prvniSnimekMs: Long get() = XboxSession.FIRST_FRAME_MS

    // ---------------- datové kanály ----------------

    /** Kanály v pořadí založení: „jméno|protokol“. */
    val kanaly: List<String> get() = XboxWire.CHANNELS.map { it.first + "|" + it.second }

    fun handshake(id: String): String = XboxWire.handshake(id)
    val ridiciPoHandshake: List<String> get() = XboxWire.CONTROL_AFTER_HANDSHAKE
    val zadostOKlicovySnimek: String get() = XboxWire.CONTROL_KEYFRAME

    /** Zprávy nastavení po handshake – [ids] = náhodná id zpráv, aspoň tolik, kolik je zpráv (8 stačí). */
    fun zpravyNastaveni(instalace: String, ids: List<String>): List<String> =
        XboxWire.settings(instalace).mapIndexed { i, (cil, obsah) -> XboxWire.message(cil, obsah, ids.getOrElse(i) { "$i" }) }

    fun radekKanalu(jmeno: String, text: String): String = XboxWire.channelLine(jmeno, text.encodeToByteArray())

    val prvniKlicovyMs: Long get() = XboxWire.KEYFRAME_FIRST_MS
    val kontrolaKlicovehoMs: Long get() = XboxWire.KEYFRAME_CHECK_MS
    fun potrebaKlicoveho(nyni: Long, posledniSnimek: Long, posledniZadost: Long): Boolean =
        XboxWire.needKeyframe(nyni, posledniSnimek, posledniZadost)

    fun minutOd(spojeno: Long, nyni: Long): Double = XboxWire.minutesSince(spojeno, nyni)

    // ---------------- kanál input (zpětná vazba o snímcích) ----------------

    val zpetnaVazbaMs: Long get() = XboxInput.FEEDBACK_MS

    /** Bajty jako čísla 0–255 (Swift si je převede na Data). */
    fun metadataKlienta(nyniMs: Double): List<Int> = XboxInput.clientMetadata(nyniMs, 0, 0).map { it.toInt() and 0xFF }

    fun zpetnaVazba(poradi: Long, nyni: Long, posledniSnimek: Long, hodiny: Long): List<Int> =
        XboxInput.metadataPacket(poradi, nyni, listOf(XboxInput.feedbackFrame(nyni, posledniSnimek, hodiny)))
            .map { it.toInt() and 0xFF }

    // ---------------- kanál message ----------------

    /** Přijatá zpráva: [odpoved] k odeslání (null = nic), [zaznam] do záznamu, [hotovo] = potvrzený handshake, [konec] = Xbox končí. */
    class Zprava(val typ: String, val odpoved: String?, val zaznam: String?, val hotovo: Boolean, val konec: Boolean)

    fun zprava(text: String): Zprava? {
        val m = XboxMessages.parse(text) ?: return null
        val konec = (m.type == "TransactionStart" || m.type == "Message") && XboxMessages.isDisconnect(m)
        return Zprava(m.type, XboxMessages.reply(m), XboxMessages.logLine(m), m.type == "HandshakeAck", konec)
    }

    // ---------------- další pokus ----------------

    val poZapnutiMs: Long get() = XboxRetry.AFTER_WAKE_MS

    /** Opakování spojení jako XboxRetry na Androidu. */
    class Opakovani {
        private val r = XboxRetry()
        fun spojeno(nyni: Long) = r.connected(nyni)

        /** Za kolik ms zkusit znovu; -1 = už ne (přihlášení, chybějící konzole, moc neúspěchů). */
        fun selhalo(chyba: String, nyni: Long): Long = r.failed(selhani(chyba), nyni).retryInMs ?: -1L
    }
}
