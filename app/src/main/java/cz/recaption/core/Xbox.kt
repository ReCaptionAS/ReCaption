package cz.recaption.core

// Xbox – logika bez Androidu: volba konzole, čtení odpovědí přihlášení Microsoft / Xbox Live / xHome,
// pomůcky pro relaci vzdáleného hraní (SDP, kandidáti ICE, Teredo), binární zprávy kanálu „input“,
// zprávy kanálu „message“ a rozhodování o dalším pokusu o spojení.
// Překládá se i pro iPhone (Kotlin/Native) – proto bez java.* a bez ByteBuffer.

/** Čtení polí odpovědí: prázdný text = chybí, číslo i jako text. */
private object Pole {
    fun text(m: Map<String, Any?>?, k: String): String? = (m?.get(k) as? String)?.takeIf { it.isNotEmpty() }

    fun cislo(m: Map<String, Any?>?, k: String): Long? = when (val v = m?.get(k)) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull()
        else -> null
    }

    @Suppress("UNCHECKED_CAST")
    fun mapa(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>

    fun pole(text: String): List<Any?>? = runCatching { MiniJson.parse(text) as? List<Any?> }.getOrNull()
}

/** Konzole, ze které se čte obraz; v Prefs (klíč `console`) se ukládá [code]. */
enum class Console(val code: String) {
    PLAYSTATION("ps"),
    XBOX("xbox");

    /** Klíč textu pro tuto konzoli – Xbox má vlastní znění jen tam, kde existuje `xb_…`. */
    fun key(k: String): String {
        if (this != XBOX) return k
        val vlastni = "xb_$k"
        return if (I18n.has(vlastni)) vlastni else k
    }

    companion object {
        fun of(code: String?): Console = values().firstOrNull { it.code == code } ?: PLAYSTATION
    }
}

/** Proč se spojení s Xboxem nepovedlo; pořadí se nemění. */
enum class XboxFail {
    AUTH, PROFILE, NOT_FOUND, OFFLINE, NOT_READY, REFUSED, TIMEOUT, NETWORK, ICE, KICKED, NO_VIDEO;

    val textKey: String get() = "xb_e_" + name.lowercase()
}

object XboxAuth {
    const val CLIENT_ID = "1f907974-e22b-4810-a9de-d9647380c97e"
    const val SCOPE = "xboxlive.signin openid profile offline_access"
    const val DEVICE_CODE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
    const val TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
    const val USER_AUTH_URL = "https://user.auth.xboxlive.com/user/authenticate"
    const val XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize"
    const val XHOME_LOGIN_URL = "https://xhome.gssv-play-prod.xboxlive.com/v2/login/user"
    const val TRANSFER_URL = "https://login.live.com/oauth20_token.srf"
    const val TRANSFER_SCOPE = "service::http://Passport.NET/purpose::PURPOSE_XBOX_CLOUD_CONSOLE_TRANSFER_TOKEN"
    const val DEFAULT_LINK = "https://www.microsoft.com/link"
    const val EXPIRY_MARGIN_MS = 120_000L
    const val XERR_NO_PROFILE = 2148916233L
    const val XERR_CHILD = 2148916238L

    data class DeviceCode(val userCode: String, val verificationUri: String, val deviceCode: String, val intervalS: Int, val expiresAt: Long)

    fun parseDeviceCode(json: String, now: Long): DeviceCode? {
        val m = MiniJson.obj(json) ?: return null
        val user = Pole.text(m, "user_code") ?: return null
        val device = Pole.text(m, "device_code") ?: return null
        val uri = Pole.text(m, "verification_uri")?.takeIf { it.startsWith("https://") } ?: DEFAULT_LINK
        val interval = (Pole.cislo(m, "interval") ?: 5L).coerceIn(1L, 15L).toInt()
        val platnost = (Pole.cislo(m, "expires_in") ?: 900L).coerceIn(60L, 3600L)
        return DeviceCode(user, uri, device, interval, now + platnost * 1000)
    }

    /** Adresa ke zobrazení: bez https://, www. a lomítek na konci. */
    fun shortLink(uri: String): String = uri.removePrefix("https://").removePrefix("www.").trimEnd('/')

    enum class Poll { PENDING, SLOW_DOWN, EXPIRED, DENIED, FAILED }

    fun pollState(json: String): Poll = when (Pole.text(MiniJson.obj(json), "error")) {
        null, "authorization_pending" -> Poll.PENDING
        "slow_down" -> Poll.SLOW_DOWN
        "expired_token", "code_expired" -> Poll.EXPIRED
        "authorization_declined", "access_denied" -> Poll.DENIED
        else -> Poll.FAILED
    }

    data class MsTokens(val access: String, val refresh: String?, val expiresAt: Long)

    fun parseTokens(json: String, now: Long): MsTokens? {
        val m = MiniJson.obj(json) ?: return null
        val access = Pole.text(m, "access_token") ?: return null
        val sekundy = maxOf(Pole.cislo(m, "expires_in") ?: 3600L, 60L)
        return MsTokens(access, Pole.text(m, "refresh_token"), now + sekundy * 1000)
    }

    fun valid(expiresAt: Long, now: Long): Boolean = expiresAt > 0 && now < expiresAt - EXPIRY_MARGIN_MS

    enum class Refresh { OK, SIGNED_OUT, RETRY }

    private val ODHLASENO = setOf("invalid_grant", "interaction_required", "unauthorized_client")

    /** Odhlásit jen tehdy, když to Microsoft výslovně řekne – výpadek sítě nikdy. */
    fun refreshOutcome(status: Int, json: String): Refresh {
        val m = MiniJson.obj(json)
        if (status == 200 && Pole.text(m, "access_token") != null) return Refresh.OK
        if ((status == 400 || status == 401) && Pole.text(m, "error") in ODHLASENO) return Refresh.SIGNED_OUT
        return Refresh.RETRY
    }

    fun parseUserToken(json: String): String? = Pole.text(MiniJson.obj(json), "Token")

    data class Xsts(val token: String, val gamertag: String?)

    fun parseXsts(json: String): Xsts? {
        val m = MiniJson.obj(json) ?: return null
        val token = Pole.text(m, "Token") ?: return null
        val xui = Pole.mapa(m["DisplayClaims"])?.get("xui") as? List<*>
        val prvni = Pole.mapa(xui?.firstOrNull())
        return Xsts(token, Pole.text(prvni, "gtg"))
    }

    fun xstsError(status: Int, json: String): XboxFail {
        val chyba = Pole.cislo(MiniJson.obj(json), "XErr")
        return when {
            chyba == XERR_NO_PROFILE || chyba == XERR_CHILD -> XboxFail.PROFILE
            status == 401 || status == 403 -> XboxFail.AUTH
            else -> XboxFail.NETWORK
        }
    }

    data class Stream(val gsToken: String, val baseUri: String, val expiresAt: Long)

    fun parseStream(json: String, now: Long): Stream? {
        val m = MiniJson.obj(json) ?: return null
        val gs = Pole.text(m, "gsToken") ?: return null
        val regiony = (Pole.mapa(m["offeringSettings"])?.get("regions") as? List<*>) ?: return null
        val objekty = regiony.mapNotNull { Pole.mapa(it) }
        val vybrany = objekty.firstOrNull { it["isDefault"] == true } ?: objekty.firstOrNull() ?: return null
        val base = (vybrany["baseUri"] as? String)?.trimEnd('/') ?: return null
        if (!base.startsWith("https://")) return null
        val sekundy = maxOf(Pole.cislo(m, "durationInSeconds") ?: 3600L, 60L)
        return Stream(gs, base, now + sekundy * 1000)
    }

    data class XboxConsole(val id: String, val name: String, val powerState: String) {
        val isOn: Boolean get() = powerState.equals("On", ignoreCase = true)
    }

    fun parseConsoles(json: String): List<XboxConsole>? {
        val m = MiniJson.obj(json) ?: return null
        val vysledky = m["results"] as? List<*> ?: return emptyList()
        return vysledky.mapNotNull { v ->
            val o = Pole.mapa(v) ?: return@mapNotNull null
            val id = Pole.text(o, "serverId") ?: return@mapNotNull null
            XboxConsole(id, Pole.text(o, "deviceName") ?: "Xbox", Pole.text(o, "powerState") ?: "")
        }
    }
}

object XboxSession {
    enum class Step { WAIT, CONNECT, READY, FAILED }

    data class State(val step: Step, val error: String?, val name: String? = null, val transferUri: String? = null)

    fun state(json: String): State {
        val m = MiniJson.obj(json) ?: return State(Step.WAIT, null)
        val jmeno = (m["state"] as? String)?.take(40)
        val prenos = (m["transferUri"] as? String)?.trim()?.trimEnd('/')
            ?.takeIf { it.startsWith("https://") && ' ' !in it }
        return when (jmeno) {
            "Provisioned" -> State(Step.READY, null, jmeno, prenos)
            "ReadyToConnect" -> State(Step.CONNECT, null, jmeno, prenos)
            "Failed" -> State(Step.FAILED, (Pole.mapa(m["errorDetails"])?.get("message") as? String) ?: "", jmeno, prenos)
            else -> State(Step.WAIT, null, jmeno, prenos)
        }
    }

    /** Adresa relace: celá adresa z odpovědi zůstává, jinak se cesta připojí k hostiteli. */
    fun sessionUrl(host: String, path: String): String =
        if (path.startsWith("https://")) path.trimEnd('/')
        else host.trimEnd('/') + "/" + path.trim('/')

    fun authExpired(status: Int): Boolean = status == 401 || status == 403

    const val FIRST_FRAME_MS = 25_000L

    fun failOf(message: String?): XboxFail {
        val t = (message ?: "").lowercase()
        return when {
            "register" in t -> XboxFail.NOT_READY
            "offline" in t || "poweredoff" in t || "standby" in t -> XboxFail.OFFLINE
            "auth" in t || "token" in t -> XboxFail.AUTH
            else -> XboxFail.REFUSED
        }
    }

    fun exchangeResponse(json: String): String? = Pole.text(MiniJson.obj(json), "exchangeResponse")

    fun exchangeError(json: String): String? =
        Pole.mapa(MiniJson.obj(json)?.get("errorDetails"))?.get("message") as? String

    data class SdpAnswer(val ok: Boolean, val sdp: String?)

    fun sdpAnswer(exchange: String): SdpAnswer {
        val m = MiniJson.obj(exchange) ?: return SdpAnswer(false, null)
        val stav = m["status"] as? String ?: "success"
        val sdp = Pole.text(m, "sdp")
        return SdpAnswer(stav == "success" && sdp != null, sdp)
    }

    fun keepAliveSeconds(json: String): Int {
        val v = MiniJson.obj(json)?.get("keepAlivePulseInSeconds")
        return ((v as? Number)?.toInt() ?: 20).coerceIn(10, 120)
    }

    data class Candidate(val mid: String, val index: Int, val text: String)

    fun remoteCandidates(exchange: String): List<Candidate> {
        val seznam = Pole.pole(exchange) ?: return emptyList()
        val ven = ArrayList<Candidate>()
        for (v in seznam) {
            val o = Pole.mapa(v) ?: continue
            val text = (o["candidate"] as? String)?.trim() ?: continue
            if (text.isEmpty() || text == "a=end-of-candidates") continue
            val midHodnota = o["sdpMid"]
            val mid = (midHodnota as? String) ?: midHodnota?.toString() ?: "0"
            val index = when (val i = o["sdpMLineIndex"]) {
                is Number -> i.toInt()
                is String -> i.toDoubleOrNull()?.toInt() ?: 0
                else -> 0
            }
            if ("UDP" in text && "tcptype" in text) continue
            ven.add(Candidate(mid, index, text))
            for (radek in teredo(text)) ven.add(Candidate(mid, index, radek))
        }
        return ven
    }

    const val XBOX_GAME_PORT = 3074

    /** Kandidát s adresou Teredo (2001:0000::/32) rozbalený na IPv4 serveru a klienta (RFC 4380). */
    fun teredo(candidate: String): List<String> {
        val casti = candidate.trim().split(Regex("\\s+"))
        if (casti.size < 6) return emptyList()
        val port = casti[5].toIntOrNull() ?: 9002
        val b = ipv6(casti[4]) ?: return emptyList()
        if (b[0] != 0x20 || b[1] != 0x01 || b[2] != 0 || b[3] != 0) return emptyList()
        val server = "${b[4]}.${b[5]}.${b[6]}.${b[7]}"
        val klient = (12..15).joinToString(".") { (b[it] xor 0xFF).toString() }
        val portKlienta = ((b[10] shl 8) or b[11]) xor 0xFFFF
        val dvojice = mutableListOf(klient to portKlienta, server to port, klient to port)
        if (port != XBOX_GAME_PORT) {
            dvojice.add(server to XBOX_GAME_PORT)
            dvojice.add(klient to XBOX_GAME_PORT)
        }
        return dvojice.mapIndexed { i, (ip, p) -> "a=candidate:${10 + i} 1 UDP 100 $ip $p typ host " }
    }

    /** Adresa IPv6 jako 16 bajtů, nebo null. */
    fun ipv6(s: String): IntArray? {
        if (':' !in s || '%' in s || s.count { it == ':' } > 7) return null
        val zkratka = s.indexOf("::")
        val skupiny: List<String>
        if (zkratka >= 0) {
            if (s.indexOf("::", zkratka + 1) >= 0) return null
            val vlevo = s.substring(0, zkratka).let { if (it.isEmpty()) emptyList() else it.split(':') }
            val vpravo = s.substring(zkratka + 2).let { if (it.isEmpty()) emptyList() else it.split(':') }
            val doplnit = 8 - vlevo.size - vpravo.size
            if (doplnit < 0) return null
            skupiny = vlevo + List(doplnit) { "0" } + vpravo
        } else {
            skupiny = s.split(':')
            if (skupiny.size != 8) return null
        }
        val ven = IntArray(16)
        for ((i, g) in skupiny.withIndex()) {
            if (g.isEmpty() || g.length > 4) return null
            val n = g.toIntOrNull(16) ?: return null
            if (g.any { it == '+' || it == '-' }) return null
            ven[i * 2] = n shr 8
            ven[i * 2 + 1] = n and 0xFF
        }
        return ven
    }

    private val POMOCNE = setOf("rtx", "red", "ulpfec", "flexfec-03")

    /** Jména kodeků obrazu v nabídce, v pořadí z řádku m=video, bez pomocných (rtx, red, fec). */
    fun videoCodecs(sdp: String): List<String> {
        val radky = sdp.split(Regex("\r?\n"))
        val m = radky.indexOfFirst { it.startsWith("m=video") }
        if (m < 0) return emptyList()
        var konec = m + 1
        while (konec < radky.size && !radky[konec].startsWith("m=")) konec++
        val oddil = radky.subList(m + 1, konec)
        val ven = ArrayList<String>()
        for (pt in radky[m].trim().split(" ").drop(3)) {
            val mapa = oddil.firstOrNull { it.startsWith("a=rtpmap:$pt ") } ?: continue
            val jmeno = mapa.substringAfter(' ').substringBefore('/')
            if (POMOCNE.any { it.equals(jmeno, ignoreCase = true) }) continue
            if (jmeno !in ven) ven.add(jmeno)
        }
        return ven
    }

    fun offerLine(sdp: String): String {
        val kodeky = videoCodecs(sdp)
        val seznam = if (kodeky.isEmpty()) "žádný kodek" else kodeky.joinToString(",")
        val h264 = kodeky.any { it.equals("H264", ignoreCase = true) }
        return "nabídka obraz: $seznam | H264=" + (if (h264) "ano" else "NE")
    }

    const val BITRATE_KBPS = 3000

    /** H.264 na první místo (nejdřív profil Main, pak Constrained Baseline) a omezený datový tok obrazu. */
    fun preferH264(sdp: String, bitrateKbps: Int = BITRATE_KBPS): String {
        val sep = if ("\r\n" in sdp) "\r\n" else "\n"
        val radky = sdp.split(sep).toMutableList()
        val m = radky.indexOfFirst { it.startsWith("m=video") }
        if (m < 0) return sdp
        val casti = radky[m].split(" ")
        if (casti.size <= 3) return sdp

        fun poradi(pt: String): Int {
            val mapa = radky.firstOrNull { it.startsWith("a=rtpmap:$pt ") } ?: return 9
            if (!mapa.contains("H264", ignoreCase = true)) return 5
            val fmtp = radky.firstOrNull { it.startsWith("a=fmtp:$pt ") }?.lowercase() ?: return 3
            return when {
                "profile-level-id=4d" in fmtp -> 0
                "profile-level-id=42e" in fmtp -> 1
                "profile-level-id=420" in fmtp -> 2
                else -> 3
            }
        }

        radky[m] = (casti.take(3) + casti.drop(3).sortedBy { poradi(it) }).joinToString(" ")
        var j = m + 1
        while (j < radky.size && (radky[j].startsWith("i=") || radky[j].startsWith("c="))) j++
        val tok = "b=AS:$bitrateKbps"
        if (j < radky.size && radky[j].startsWith("b=")) radky[j] = tok else radky.add(j, tok)
        return radky.joinToString(sep)
    }
}

/** Binární zprávy kanálu „input“ (little endian). Ovládání se nikdy neposílá, jen údaje o snímcích. */
object XboxInput {
    const val REPORT_METADATA = 1
    const val REPORT_CLIENT_METADATA = 8
    const val HEADER_BYTES = 14
    const val FRAME_BYTES = 28
    const val FEEDBACK_MS = 1_000L
    const val DECODE_MS = 10L

    private const val MAX_SNIMKU = 29

    data class Frame(val serverDataKey: Long, val arrivalMs: Long, val submittedMs: Long, val decodedMs: Long, val renderedMs: Long)

    /** Zápis čísel v pořadí little endian do pevného pole. */
    private class Zapis(velikost: Int) {
        val bajty = ByteArray(velikost)
        private var pos = 0

        fun u8(v: Int) { bajty[pos++] = v.toByte() }

        fun u16(v: Int) { u8(v and 0xFF); u8((v ushr 8) and 0xFF) }

        fun u32(v: Int) { for (s in 0 until 32 step 8) u8((v ushr s) and 0xFF) }

        fun f64(v: Double) {
            val bity = v.toRawBits()
            for (s in 0 until 64 step 8) u8(((bity ushr s) and 0xFF).toInt())
        }

        fun hlavicka(typ: Int, sequence: Long, cas: Double) { u16(typ); u32(sequence.toInt()); f64(cas) }
    }

    fun clientMetadata(nowMs: Double, maxTouchpoints: Int = 0, sequence: Long = 0): ByteArray {
        val w = Zapis(HEADER_BYTES + 1)
        w.hlavicka(REPORT_CLIENT_METADATA, sequence, nowMs)
        w.u8(maxTouchpoints.coerceIn(0, 255))
        return w.bajty
    }

    fun metadataPacket(sequence: Long, nowMs: Long, frames: List<Frame>): ByteArray {
        val vybrane = frames.take(MAX_SNIMKU)
        val w = Zapis(HEADER_BYTES + 1 + FRAME_BYTES * vybrane.size)
        w.hlavicka(REPORT_METADATA, sequence, nowMs.toDouble())
        w.u8(vybrane.size)
        for (f in vybrane) {
            for (v in longArrayOf(f.serverDataKey, f.arrivalMs, f.submittedMs, f.decodedMs, f.renderedMs, nowMs, nowMs)) w.u32(v.toInt())
        }
        return w.bajty
    }

    /** Údaj o posledním snímku pro zpětnou vazbu; starší než 2 s (nebo žádný) = snímek „teď“. */
    fun feedbackFrame(nowMs: Long, lastFrameMs: Long, wallMs: Long): Frame {
        val stari = nowMs - lastFrameMs
        val decoded = if (lastFrameMs > 0 && stari in 0..2000) lastFrameMs else nowMs
        val submitted = decoded - DECODE_MS
        return Frame(wallMs, submitted, submitted, decoded, decoded)
    }
}

/** Zprávy JSON kanálu „message“ – čtení a odpovědi na to, co neobsloužíme. */
object XboxMessages {
    data class Incoming(val type: String, val id: String, val target: String, val cv: String, val content: String)

    const val DISCONNECT = "serverInitiatedDisconnect"
    private const val DOTYKY = "/streaming/touchcontrols"

    fun parse(raw: String): Incoming? {
        val m = MiniJson.obj(raw.replace("\u0000", "").trim()) ?: return null
        val type = m["type"] as? String ?: return null
        fun pole(k: String): String = when (val v = m[k]) {
            null -> ""
            is String -> v
            else -> v.toString()
        }
        return Incoming(type, pole("id"), pole("target"), pole("cv"), pole("content"))
    }

    fun isDisconnect(m: Incoming): Boolean = m.target.endsWith(DISCONNECT)

    fun incrementCv(cv: String): String {
        if (cv.isEmpty()) return "1"
        val tecka = cv.lastIndexOf('.')
        val n = cv.substring(tecka + 1).toLongOrNull() ?: return "$cv.1"
        return cv.substring(0, tecka + 1) + (n + 1)
    }

    fun reply(m: Incoming): String? {
        if (m.type != "TransactionStart" && m.type != "Message") return null
        if (isDisconnect(m) || m.id.isEmpty()) return null
        if (m.target.startsWith(DOTYKY)) {
            if (m.type == "Message") return null
            return "{\"type\":\"ReceiverCancel\",\"id\":" + Deepl.jsonStr(m.id) +
                ",\"cv\":" + Deepl.jsonStr(incrementCv(incrementCv(m.cv))) + "}"
        }
        return "{\"type\":\"Unhandled\",\"id\":" + Deepl.jsonStr(m.id) +
            ",\"target\":" + Deepl.jsonStr(m.target) +
            ",\"cv\":" + Deepl.jsonStr(incrementCv(m.cv)) + "}"
    }

    /**
     * Varování před nečinností (`serverInitiatedDisconnect` s důvodem `WarningForBeingIdle`): za kolik
     * sekund Xbox relaci ukončí (`secondsUntilKick`, chybí → 120). Není to varování → null – pak jde
     * o skutečné ukončení relace.
     */
    fun idleWarningSeconds(m: Incoming): Int? {
        if (!isDisconnect(m)) return null
        val c = MiniJson.obj(m.content) ?: return null
        if (c["reason"] != "WarningForBeingIdle") return null
        val s = (c["secondsUntilKick"] as? Number)?.toInt() ?: return IDLE_KICK_DEFAULT_S
        return s.coerceIn(0, 3600)
    }
    const val IDLE_KICK_DEFAULT_S = 120

    fun logLine(m: Incoming): String? {
        if ((m.type == "Message" || m.type == "TransactionStart") && m.target.endsWith("titleinfo")) return null
        val zaklad = "zpráva ${m.type} ${m.target}".trimEnd()
        val obsah = m.content.replace(Regex("\\s+"), " ").take(120)
        return if (obsah.isEmpty()) zaklad else "$zaklad $obsah"
    }
}

/** Kdy zkusit spojení znovu: přihlášení a chybějící konzole hned konec, spící Xbox jen kontrolovat. */
class XboxRetry {
    companion object {
        const val STABLE_MS = 60_000L
        const val GIVE_UP_AFTER = 5
        const val OFFLINE_CHECK_MS = 20_000L
        const val AFTER_WAKE_MS = 6_000L

        fun delayMs(failures: Int): Long = when {
            failures <= 1 -> 5_000L
            failures == 2 -> 15_000L
            failures == 3 -> 30_000L
            else -> 60_000L
        }
    }

    data class Decision(val state: Ps5.Link, val retryInMs: Long?)

    var failures: Int = 0
        private set

    private var spojenoOd = 0L

    fun connected(now: Long) { spojenoOd = now }

    fun failed(f: XboxFail, now: Long): Decision {
        val od = spojenoOd
        spojenoOd = 0L
        if (od > 0 && now - od >= STABLE_MS) failures = 0
        return when (f) {
            XboxFail.AUTH, XboxFail.PROFILE, XboxFail.NOT_FOUND -> Decision(Ps5.Link.FAILED, null)
            XboxFail.OFFLINE -> Decision(Ps5.Link.WAITING, OFFLINE_CHECK_MS)
            else -> {
                failures++
                if (failures >= GIVE_UP_AFTER) Decision(Ps5.Link.FAILED, null)
                else Decision(Ps5.Link.WAITING, maxOf(delayMs(failures), if (od > 0) 15_000L else 0L))
            }
        }
    }
}
