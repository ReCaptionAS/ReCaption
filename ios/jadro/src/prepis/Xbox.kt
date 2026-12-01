/*
 * ReCaption – Xbox: logika přihlášení účtem Microsoft, relace vzdáleného hraní a zpráv kanálů
 * (bez Androidu a bez sítě; stejný kód se překládá i pro iPhone).
 *
 * Kód je napsaný nově podle vlastní specifikace. Postup protokolu (adresy, tvary požadavků a odpovědí,
 * binární reporty kanálu input, zprávy kanálu message, Teredo) odpovídá otevřeným projektům
 * xbox-xcloud-player (MIT) a XStreaming (AGPL-3.0).
 *
 * Licence: AGPL-3.0 (viz LICENSE).
 */
package cz.recaption.core

// ---------------- pomocné čtení JSON ----------------

/** Neprázdný text pole, jinak null. */
private fun Map<String, Any?>.text(k: String): String? = (this[k] as? String)?.takeIf { it.isNotEmpty() }

/** Číslo pole (číslo nebo číslo zapsané textem), jinak null. */
private fun Map<String, Any?>.num(k: String): Long? = when (val v = this[k]) {
    is Number -> v.toLong()
    is String -> v.toLongOrNull()
    else -> null
}

@Suppress("UNCHECKED_CAST")
private fun Any?.asObj(): Map<String, Any?>? = this as? Map<String, Any?>

private fun parseAny(text: String): Any? = runCatching { MiniJson.parse(text) }.getOrNull()

/** Kterou konzoli hráč používá (uloženo v Prefs pod klíčem `console` jako [code]). */
enum class Console(val code: String) {
    PLAYSTATION("ps"),
    XBOX("xbox");

    /** Klíč textu pro tuto konzoli: Xbox má vlastní variantu `xb_…`, pokud existuje. */
    fun key(k: String): String = if (this == XBOX && I18n.has("xb_$k")) "xb_$k" else k

    companion object {
        fun of(code: String?): Console = values().firstOrNull { it.code == code } ?: PLAYSTATION
    }
}

/** Důvod, proč spojení s Xboxem nevyšlo (text `xb_e_…`). Pořadí se nemění. */
enum class XboxFail {
    AUTH, PROFILE, NOT_FOUND, OFFLINE, NOT_READY, REFUSED, TIMEOUT, NETWORK, ICE, KICKED, NO_VIDEO;

    val textKey: String get() = "xb_e_" + name.lowercase()
}

/** Přihlášení účtem Microsoft (kód zařízení) a tokeny Xbox Live / xHome. */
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
    /** Token se obnovuje dvě minuty před koncem platnosti. */
    const val EXPIRY_MARGIN_MS = 120_000L
    /** XSTS: účet nemá profil Xbox. */
    const val XERR_NO_PROFILE = 2148916233L
    /** XSTS: dětský účet bez souhlasu rodiče. */
    const val XERR_CHILD = 2148916238L

    data class DeviceCode(val userCode: String, val verificationUri: String, val deviceCode: String, val intervalS: Int, val expiresAt: Long)

    fun parseDeviceCode(json: String, now: Long): DeviceCode? {
        val o = MiniJson.obj(json) ?: return null
        val user = o.text("user_code") ?: return null
        val device = o.text("device_code") ?: return null
        val uri = o.text("verification_uri")?.takeIf { it.startsWith("https://") } ?: DEFAULT_LINK
        val interval = (o.num("interval") ?: 5L).coerceIn(1L, 15L).toInt()
        val life = (o.num("expires_in") ?: 900L).coerceIn(60L, 3600L)
        return DeviceCode(user, uri, device, interval, now + life * 1000)
    }

    /** Adresa pro zobrazení: bez `https://`, `www.` a lomítek na konci. */
    fun shortLink(uri: String): String = uri.removePrefix("https://").removePrefix("www.").trimEnd('/')

    enum class Poll { PENDING, SLOW_DOWN, EXPIRED, DENIED, FAILED }

    fun pollState(json: String): Poll = when (MiniJson.obj(json)?.text("error")) {
        null, "authorization_pending" -> Poll.PENDING
        "slow_down" -> Poll.SLOW_DOWN
        "expired_token", "code_expired" -> Poll.EXPIRED
        "authorization_declined", "access_denied" -> Poll.DENIED
        else -> Poll.FAILED
    }

    data class MsTokens(val access: String, val refresh: String?, val expiresAt: Long)

    fun parseTokens(json: String, now: Long): MsTokens? {
        val o = MiniJson.obj(json) ?: return null
        val access = o.text("access_token") ?: return null
        val life = maxOf(o.num("expires_in") ?: 3600L, 60L)
        return MsTokens(access, o.text("refresh_token"), now + life * 1000)
    }

    fun valid(expiresAt: Long, now: Long): Boolean = expiresAt > 0 && now < expiresAt - EXPIRY_MARGIN_MS

    enum class Refresh { OK, SIGNED_OUT, RETRY }

    private val SIGN_OUT_ERRORS = setOf("invalid_grant", "interaction_required", "unauthorized_client")

    /** Odhlásit jen tehdy, když to Microsoft výslovně řekne; síť, výpadek serveru apod. = zkusit později. */
    fun refreshOutcome(status: Int, json: String): Refresh {
        val o = MiniJson.obj(json)
        if (status == 200 && o?.text("access_token") != null) return Refresh.OK
        if ((status == 400 || status == 401) && o?.text("error") in SIGN_OUT_ERRORS) return Refresh.SIGNED_OUT
        return Refresh.RETRY
    }

    fun parseUserToken(json: String): String? = MiniJson.obj(json)?.text("Token")

    data class Xsts(val token: String, val gamertag: String?)

    fun parseXsts(json: String): Xsts? {
        val o = MiniJson.obj(json) ?: return null
        val token = o.text("Token") ?: return null
        val first = ((o["DisplayClaims"].asObj())?.get("xui") as? List<*>)?.firstOrNull().asObj()
        return Xsts(token, first?.text("gtg"))
    }

    fun xstsError(status: Int, json: String): XboxFail {
        val err = MiniJson.obj(json)?.num("XErr")
        return when {
            err == XERR_NO_PROFILE || err == XERR_CHILD -> XboxFail.PROFILE
            status == 401 || status == 403 -> XboxFail.AUTH
            else -> XboxFail.NETWORK
        }
    }

    data class Stream(val gsToken: String, val baseUri: String, val expiresAt: Long)

    fun parseStream(json: String, now: Long): Stream? {
        val o = MiniJson.obj(json) ?: return null
        val gs = o.text("gsToken") ?: return null
        val regions = ((o["offeringSettings"].asObj())?.get("regions") as? List<*>) ?: return null
        val objs = regions.mapNotNull { it.asObj() }
        val pick = objs.firstOrNull { it["isDefault"] == true } ?: objs.firstOrNull() ?: return null
        val base = (pick["baseUri"] as? String)?.trimEnd('/') ?: return null
        if (!base.startsWith("https://")) return null
        val life = maxOf(o.num("durationInSeconds") ?: 3600L, 60L)
        return Stream(gs, base, now + life * 1000)
    }

    data class XboxConsole(val id: String, val name: String, val powerState: String) {
        val isOn: Boolean get() = powerState.equals("On", ignoreCase = true)
    }

    fun parseConsoles(json: String): List<XboxConsole>? {
        val o = MiniJson.obj(json) ?: return null
        val list = o["results"] as? List<*> ?: return emptyList()
        return list.mapNotNull { it.asObj() }.mapNotNull { c ->
            val id = c.text("serverId") ?: return@mapNotNull null
            XboxConsole(id, c.text("deviceName") ?: "Xbox", c.text("powerState") ?: "")
        }
    }
}

/** Relace vzdáleného hraní: stavy, adresy, výměna SDP a kandidátů ICE. */
object XboxSession {
    enum class Step { WAIT, CONNECT, READY, FAILED }

    data class State(val step: Step, val error: String?, val name: String? = null, val transferUri: String? = null)

    fun state(json: String): State {
        val o = MiniJson.obj(json) ?: return State(Step.WAIT, null)
        val name = (o["state"] as? String)?.take(40)
        val transfer = (o["transferUri"] as? String)?.trim()?.trimEnd('/')
            ?.takeIf { it.startsWith("https://") && ' ' !in it }
        return when (name) {
            "Provisioned" -> State(Step.READY, null, name, transfer)
            "ReadyToConnect" -> State(Step.CONNECT, null, name, transfer)
            "Failed" -> State(Step.FAILED, ((o["errorDetails"].asObj())?.get("message") as? String) ?: "", name, transfer)
            else -> State(Step.WAIT, null, name, transfer)
        }
    }

    /** Adresa relace: celá adresa z odpovědi zůstává, jinak cesta na daném serveru. */
    fun sessionUrl(host: String, path: String): String =
        if (path.startsWith("https://")) path.trimEnd('/') else host.trimEnd('/') + "/" + path.trim('/')

    fun authExpired(status: Int): Boolean = status == 401 || status == 403

    /** Bez prvního snímku do této doby od spojení se zkusí znovu. */
    const val FIRST_FRAME_MS = 25_000L

    fun failOf(message: String?): XboxFail {
        val m = message?.lowercase() ?: ""
        return when {
            "register" in m -> XboxFail.NOT_READY
            "offline" in m || "poweredoff" in m || "standby" in m -> XboxFail.OFFLINE
            "auth" in m || "token" in m -> XboxFail.AUTH
            else -> XboxFail.REFUSED
        }
    }

    fun exchangeResponse(json: String): String? = (MiniJson.obj(json)?.get("exchangeResponse") as? String)?.takeIf { it.isNotEmpty() }

    fun exchangeError(json: String): String? = (MiniJson.obj(json)?.get("errorDetails").asObj())?.get("message") as? String

    data class SdpAnswer(val ok: Boolean, val sdp: String?)

    fun sdpAnswer(exchange: String): SdpAnswer {
        val o = MiniJson.obj(exchange) ?: return SdpAnswer(false, null)
        val status = o["status"] as? String ?: "success"
        val sdp = o.text("sdp")
        return SdpAnswer(status == "success" && sdp != null, sdp)
    }

    fun keepAliveSeconds(json: String): Int =
        ((MiniJson.obj(json)?.get("keepAlivePulseInSeconds") as? Number)?.toInt() ?: 20).coerceIn(10, 120)

    data class Candidate(val mid: String, val index: Int, val text: String)

    /** Kandidáti ICE od Xboxu; za každý kandidát Teredo i z něj rozbalené adresy IPv4. */
    fun remoteCandidates(exchange: String): List<Candidate> {
        val list = parseAny(exchange) as? List<*> ?: return emptyList()
        val out = ArrayList<Candidate>()
        for (item in list) {
            val o = item.asObj() ?: continue
            val text = (o["candidate"] as? String)?.trim() ?: continue
            if (text.isEmpty() || text == "a=end-of-candidates") continue
            val mid = when (val m = o["sdpMid"]) {
                is String -> m
                null -> "0"
                else -> m.toString()
            }
            val index = when (val i = o["sdpMLineIndex"]) {
                is Number -> i.toInt()
                is String -> i.toDoubleOrNull()?.toInt() ?: 0
                else -> 0
            }
            if ("UDP" in text && "tcptype" in text) continue
            out += Candidate(mid, index, text)
            for (t in teredo(text)) out += Candidate(mid, index, t)
        }
        return out
    }

    /** Herní port Xboxu. */
    const val XBOX_GAME_PORT = 3074

    private val SPACES = Regex("\\s+")

    /** Kandidát s adresou Teredo (RFC 4380) → kandidáti s adresou serveru a klienta v IPv4. */
    fun teredo(candidate: String): List<String> {
        val parts = candidate.trim().split(SPACES)
        if (parts.size < 6) return emptyList()
        val port = parts[5].toIntOrNull() ?: 9002
        val b = ipv6(parts[4]) ?: return emptyList()
        if (b[0] != 0x20 || b[1] != 0x01 || b[2] != 0 || b[3] != 0) return emptyList()
        val server = "${b[4]}.${b[5]}.${b[6]}.${b[7]}"
        val client = "${b[12] xor 255}.${b[13] xor 255}.${b[14] xor 255}.${b[15] xor 255}"
        val clientPort = ((b[10] shl 8) or b[11]) xor 0xFFFF
        val pairs = mutableListOf(client to clientPort, server to port, client to port)
        if (port != XBOX_GAME_PORT) { pairs += server to XBOX_GAME_PORT; pairs += client to XBOX_GAME_PORT }
        return pairs.mapIndexed { i, (ip, p) -> "a=candidate:${10 + i} 1 UDP 100 $ip $p typ host " }
    }

    /** Adresa IPv6 jako 16 bajtů (0..255), nebo null. */
    fun ipv6(s: String): IntArray? {
        if (':' !in s || '%' in s || s.count { it == ':' } > 7) return null
        val halves = s.split("::")
        if (halves.size > 2) return null
        fun groups(t: String): List<String> = if (t.isEmpty()) emptyList() else t.split(':')
        val all: List<String> = if (halves.size == 1) {
            groups(s).takeIf { it.size == 8 } ?: return null
        } else {
            val left = groups(halves[0])
            val right = groups(halves[1])
            val fill = 8 - left.size - right.size
            if (fill < 0) return null
            left + List(fill) { "0" } + right
        }
        val out = IntArray(16)
        for ((i, g) in all.withIndex()) {
            if (g.isEmpty() || g.length > 4) return null
            val v = g.toIntOrNull(16) ?: return null
            if (g.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
            out[i * 2] = v shr 8
            out[i * 2 + 1] = v and 0xFF
        }
        return out
    }

    private val SKIP_CODECS = setOf("rtx", "red", "ulpfec", "flexfec-03")

    /** Kodeky obrazu v nabídce SDP (bez pomocných rtx/red/fec), v pořadí nabídky. */
    fun videoCodecs(sdp: String): List<String> {
        val lines = sdp.split(Regex("\r?\n"))
        val start = lines.indexOfFirst { it.startsWith("m=video") }
        if (start < 0) return emptyList()
        var end = lines.size
        for (j in start + 1 until lines.size) if (lines[j].startsWith("m=")) { end = j; break }
        val section = lines.subList(start, end)
        val out = ArrayList<String>()
        for (pt in lines[start].trim().split(" ").drop(3)) {
            val map = section.firstOrNull { it.startsWith("a=rtpmap:$pt ") } ?: continue
            val name = map.substringAfter(' ').substringBefore('/')
            if (name.lowercase() in SKIP_CODECS) continue
            if (name !in out) out += name
        }
        return out
    }

    fun offerLine(sdp: String): String {
        val c = videoCodecs(sdp)
        val list = if (c.isEmpty()) "žádný kodek" else c.joinToString(",")
        val h264 = if (c.any { it.equals("H264", ignoreCase = true) }) "ano" else "NE"
        return "nabídka obraz: $list | H264=$h264"
    }

    /** Datový tok obrazu, o který se žádá (kb/s). */
    const val BITRATE_KBPS = 3000

    /** H.264 na první místo nabídky (nejdřív profil Main, pak Constrained Baseline, Baseline) a omezený tok. */
    fun preferH264(sdp: String, bitrateKbps: Int = BITRATE_KBPS): String {
        val sep = if ("\r\n" in sdp) "\r\n" else "\n"
        val lines = sdp.split(sep).toMutableList()
        val m = lines.indexOfFirst { it.startsWith("m=video") }
        if (m < 0) return sdp
        val parts = lines[m].split(" ")
        if (parts.size <= 3) return sdp
        fun rank(pt: String): Int {
            val map = lines.firstOrNull { it.startsWith("a=rtpmap:$pt ") } ?: return 9
            if (!map.contains("H264", ignoreCase = true)) return 5
            val fmtp = lines.firstOrNull { it.startsWith("a=fmtp:$pt ") }?.lowercase() ?: ""
            return when {
                "profile-level-id=4d" in fmtp -> 0
                "profile-level-id=42e" in fmtp -> 1
                "profile-level-id=420" in fmtp -> 2
                else -> 3
            }
        }
        lines[m] = (parts.take(3) + parts.drop(3).sortedBy { rank(it) }).joinToString(" ")
        var j = m + 1
        while (j < lines.size && (lines[j].startsWith("i=") || lines[j].startsWith("c="))) j++
        val b = "b=AS:$bitrateKbps"
        if (j < lines.size && lines[j].startsWith("b=")) lines[j] = b else lines.add(j, b)
        return lines.joinToString(sep)
    }
}

/** Binární reporty kanálu `input` (little endian, vlastní zápis bez java.nio). */
object XboxInput {
    const val REPORT_METADATA = 1
    const val REPORT_CLIENT_METADATA = 8
    const val HEADER_BYTES = 14
    const val FRAME_BYTES = 28
    /** Zpětná vazba o zobrazených snímcích se posílá každou sekundu. */
    const val FEEDBACK_MS = 1_000L
    /** Odhadovaná doba dekódování snímku. */
    const val DECODE_MS = 10L

    private const val MAX_FRAMES = 29

    data class Frame(val serverDataKey: Long, val arrivalMs: Long, val submittedMs: Long, val decodedMs: Long, val renderedMs: Long)

    private class Le(size: Int) {
        val b = ByteArray(size)
        var p = 0
        fun u8(v: Int) { b[p++] = v.toByte() }
        fun u16(v: Int) { u8(v); u8(v shr 8) }
        fun u32(v: Int) { u8(v); u8(v shr 8); u8(v shr 16); u8(v shr 24) }
        fun u64(v: Long) { u32(v.toInt()); u32((v ushr 32).toInt()) }
        fun header(type: Int, sequence: Long, time: Double) { u16(type); u32(sequence.toInt()); u64(time.toRawBits()) }
    }

    fun clientMetadata(nowMs: Double, maxTouchpoints: Int = 0, sequence: Long = 0): ByteArray {
        val w = Le(HEADER_BYTES + 1)
        w.header(REPORT_CLIENT_METADATA, sequence, nowMs)
        w.u8(maxTouchpoints.coerceIn(0, 255))
        return w.b
    }

    fun metadataPacket(sequence: Long, nowMs: Long, frames: List<Frame>): ByteArray {
        val list = frames.take(MAX_FRAMES)
        val w = Le(HEADER_BYTES + 1 + FRAME_BYTES * list.size)
        w.header(REPORT_METADATA, sequence, nowMs.toDouble())
        w.u8(list.size)
        for (f in list) {
            for (v in longArrayOf(f.serverDataKey, f.arrivalMs, f.submittedMs, f.decodedMs, f.renderedMs, nowMs, nowMs)) w.u32(v.toInt())
        }
        return w.b
    }

    /** Snímek do zpětné vazby: poslední skutečný, je-li čerstvý (do 2 s), jinak „teď“. */
    fun feedbackFrame(nowMs: Long, lastFrameMs: Long, wallMs: Long): Frame {
        val decoded = if (lastFrameMs > 0 && nowMs - lastFrameMs in 0..2000) lastFrameMs else nowMs
        val submitted = decoded - DECODE_MS
        return Frame(wallMs, submitted, submitted, decoded, decoded)
    }
}

/** JSON zprávy kanálu `message`. */
object XboxMessages {
    data class Incoming(val type: String, val id: String, val target: String, val cv: String, val content: String)

    const val DISCONNECT = "serverInitiatedDisconnect"
    private const val TOUCH = "/streaming/touchcontrols"

    fun parse(raw: String): Incoming? {
        val o = MiniJson.obj(raw.replace("\u0000", "").trim()) ?: return null
        val type = o["type"] as? String ?: return null
        fun f(k: String): String = when (val v = o[k]) {
            null -> ""
            is String -> v
            else -> v.toString()
        }
        return Incoming(type, f("id"), f("target"), f("cv"), f("content"))
    }

    fun isDisconnect(m: Incoming): Boolean = m.target.endsWith(DISCONNECT)

    /** Varování konzole, že hráč nic nedělá a relace se brzy ukončí (cíl nebo obsah zprávy). */
    const val IDLE_WARNING = "WarningForBeingIdle"
    /** Za kolik sekund Xbox po varování odpojí, když to zpráva neříká. */
    const val IDLE_KICK_DEFAULT_S = 60
    private val IDLE_KEYS = listOf("second", "timeout", "remaining", "kick")

    /**
     * Je zpráva varováním před nečinností? Vrací za kolik sekund Xbox odpojí (z obsahu zprávy – první
     * číselné pole s „second“ / „timeout“ / „remaining“ / „kick“ v názvu, 1–3600; jinak [IDLE_KICK_DEFAULT_S]),
     * jinak null. Odpověď na varování je nová relace bez výpadku obrazu, ne odpojení.
     */
    fun idleWarningSeconds(m: Incoming): Int? {
        if (m.type != "Message" && m.type != "TransactionStart") return null
        if (isDisconnect(m)) return null
        val hit = m.target.contains(IDLE_WARNING, ignoreCase = true) || m.content.contains(IDLE_WARNING, ignoreCase = true)
        if (!hit) return null
        val o = MiniJson.obj(m.content) ?: return IDLE_KICK_DEFAULT_S

        for ((k, v) in o) {
            val key = k.lowercase()
            if (IDLE_KEYS.none { it in key }) continue
            val n = when (v) {
                is Long -> v
                is Double -> v.toLong()
                is String -> v.trim().toLongOrNull()
                else -> null
            } ?: continue
            if (n in 1L..3600L) return n.toInt()
        }
        return IDLE_KICK_DEFAULT_S
    }


    /** Další hodnota korelačního vektoru: poslední číslo za tečkou +1. */
    fun incrementCv(cv: String): String {
        if (cv.isEmpty()) return "1"
        val last = cv.substringAfterLast('.')
        val n = last.toLongOrNull() ?: return "$cv.1"
        val head = if ('.' in cv) cv.substringBeforeLast('.') + "." else ""
        return head + (n + 1)
    }

    /** Odpověď na zprávu, kterou neobsluhujeme (aby konzole nečekala), nebo null. */
    fun reply(m: Incoming): String? {
        if (m.type != "TransactionStart" && m.type != "Message") return null
        if (isDisconnect(m) || m.id.isEmpty()) return null
        if (m.target.startsWith(TOUCH)) {
            if (m.type == "Message") return null
            return "{\"type\":\"ReceiverCancel\",\"id\":${Deepl.jsonStr(m.id)},\"cv\":${Deepl.jsonStr(incrementCv(incrementCv(m.cv)))}}"
        }
        return "{\"type\":\"Unhandled\",\"id\":${Deepl.jsonStr(m.id)},\"target\":${Deepl.jsonStr(m.target)},\"cv\":${Deepl.jsonStr(incrementCv(m.cv))}}"
    }

    private val WS = Regex("\\s+")

    /** Řádek do záznamu (časté zprávy o hře se vynechají). */
    fun logLine(m: Incoming): String? {
        if ((m.type == "Message" || m.type == "TransactionStart") && m.target.endsWith("titleinfo")) return null
        val head = "zpráva ${m.type} ${m.target}".trimEnd()
        val body = m.content.replace(WS, " ").take(120)
        return if (body.isEmpty()) head else "$head $body"
    }
}

/** Kdy a jestli zkusit spojení znovu. Vypnutý Xbox se jen hlídá a nepočítá se. */
class XboxRetry {
    companion object {
        /** Spojení delší než tohle nuluje počítadlo neúspěchů. */
        const val STABLE_MS = 60_000L
        const val GIVE_UP_AFTER = 5
        const val OFFLINE_CHECK_MS = 20_000L
        /** Po zapnutí Xboxu hráčem chvíli počkat, ať se nejdřív připojí jeho ovladač. */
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

    private var connectedAt = 0L

    fun connected(now: Long) { connectedAt = now }

    fun failed(f: XboxFail, now: Long): Decision {
        val since = connectedAt
        connectedAt = 0
        if (since > 0 && now - since >= STABLE_MS) failures = 0
        return when (f) {
            XboxFail.AUTH, XboxFail.PROFILE, XboxFail.NOT_FOUND -> Decision(Ps5.Link.FAILED, null)
            XboxFail.OFFLINE -> Decision(Ps5.Link.WAITING, OFFLINE_CHECK_MS)
            else -> {
                failures++
                if (failures >= GIVE_UP_AFTER) Decision(Ps5.Link.FAILED, null)
                else Decision(Ps5.Link.WAITING, maxOf(delayMs(failures), if (since > 0) 15_000L else 0L))
            }
        }
    }
}
