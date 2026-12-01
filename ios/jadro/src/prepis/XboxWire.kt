/*
 * ReCaption – Xbox: přesné texty požadavků a zpráv a malá rozhodnutí spojení (bez Androidu a sítě).
 *
 * Licence: AGPL-3.0 (viz LICENSE).
 */
package cz.recaption.core

/**
 * Všechno, co [cz.recaption.XboxAccount] a [cz.recaption.XboxLink] posílají Microsoftu a konzoli, jako
 * čisté funkce – aby šly bajtově ohlídat testy. Konzole je citlivá na tvar JSON (pořadí klíčů, typy
 * čísel, `"cv":""`), proto se tu nic neskládá obecným serializátorem.
 */
object XboxWire {
    private fun q(s: String) = Deepl.jsonStr(s)

    // ---------------- formuláře OAuth ----------------

    /** Kódování hodnoty formuláře stejně jako `URLEncoder` v UTF-8 (mezera = `+`, ostatní `%XX`). */
    fun formEnc(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            when {
                ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '.' || ch == '-' || ch == '*' || ch == '_' -> append(ch)
                ch == ' ' -> append('+')
                else -> { append('%'); append(HEX[c shr 4]); append(HEX[c and 15]) }
            }
        }
    }
    private const val HEX = "0123456789ABCDEF"

    const val DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code"

    fun deviceCodeForm(): String = "client_id=${XboxAuth.CLIENT_ID}&scope=${formEnc(XboxAuth.SCOPE)}"

    fun pollForm(deviceCode: String): String =
        "grant_type=${formEnc(DEVICE_GRANT)}&client_id=${XboxAuth.CLIENT_ID}&device_code=${formEnc(deviceCode)}"

    fun refreshForm(refreshToken: String): String =
        "client_id=${XboxAuth.CLIENT_ID}&grant_type=refresh_token&refresh_token=${formEnc(refreshToken)}&scope=${formEnc(XboxAuth.SCOPE)}"

    fun transferForm(refreshToken: String): String =
        "client_id=${XboxAuth.CLIENT_ID}&grant_type=refresh_token&refresh_token=${formEnc(refreshToken)}&scope=${formEnc(XboxAuth.TRANSFER_SCOPE)}"

    // ---------------- Xbox Live a xHome ----------------

    fun userAuthBody(msToken: String): String =
        "{\"Properties\":{\"AuthMethod\":\"RPS\",\"RpsTicket\":${q("d=$msToken")},\"SiteName\":\"user.auth.xboxlive.com\"}," +
            "\"RelyingParty\":\"http://auth.xboxlive.com\",\"TokenType\":\"JWT\"}"

    fun xstsBody(userToken: String): String =
        "{\"Properties\":{\"SandboxId\":\"RETAIL\",\"UserTokens\":[${q(userToken)}]}," +
            "\"RelyingParty\":\"http://gssv.xboxlive.com/\",\"TokenType\":\"JWT\"}"

    fun xhomeLoginBody(xstsToken: String): String = "{\"token\":${q(xstsToken)},\"offeringId\":\"xhome\"}"

    /** Hlavičky požadavků na user.auth a XSTS. */
    val XBL_HEADERS: Map<String, String> = linkedMapOf(
        "x-xbl-contract-version" to "1",
        "Cache-Control" to "no-cache",
        "Origin" to "https://www.xbox.com",
        "Referer" to "https://www.xbox.com/",
    )

    /** Hlavičky přihlášení do xHome (`/v2/login/user`). */
    val XHOME_LOGIN_HEADERS: Map<String, String> = linkedMapOf(
        "Cache-Control" to "no-store, must-revalidate, no-cache",
        "x-gssv-client" to "XboxComBrowser",
    )

    /** Popis zařízení v hlavičce `X-MS-Device-Info` – pevný, prohlížeč Edge v rozlišení 1280×720. */
    const val DEVICE_INFO =
        "{\"appInfo\":{\"env\":{\"clientAppId\":\"www.xbox.com\",\"clientAppType\":\"browser\",\"clientAppVersion\":\"29.9.35\"," +
            "\"clientSdkVersion\":\"10.6.8\",\"httpEnvironment\":\"prod\",\"sdkInstallId\":\"\"}}," +
            "\"dev\":{\"hw\":{\"make\":\"Microsoft\",\"model\":\"unknown\",\"platformType\":\"desktop\",\"sdktype\":\"web\"}," +
            "\"os\":{\"name\":\"android\",\"ver\":\"22631.2715\",\"platform\":\"desktop\"}," +
            "\"displayInfo\":{\"dimensions\":{\"widthInPixels\":1280,\"heightInPixels\":720},\"pixelDensity\":{\"dpiX\":1,\"dpiY\":1}}," +
            "\"browser\":{\"browserName\":\"edge\",\"browserVersion\":\"140.0.3485.66\"}}}"

    fun gssvHeaders(gsToken: String): Map<String, String> = linkedMapOf(
        "Authorization" to "Bearer $gsToken",
        "X-MS-Device-Info" to DEVICE_INFO,
        "X-Gssv-Client" to "XboxComBrowser",
    )

    /** Krátké jméno oblasti serveru pro záznam: `https://weu.gssv-play-prod…` → `weu`. */
    fun region(baseUri: String): String = baseUri.removePrefix("https://").substringBefore('.')

    // ---------------- relace ----------------

    fun playBody(consoleId: String): String =
        "{\"clientSessionId\":\"\",\"titleId\":\"\",\"systemUpdateGroup\":\"\",\"settings\":{\"nanoVersion\":\"V3;WebrtcTransport.dll\"," +
            "\"enableTextToSpeech\":false,\"highContrast\":0,\"locale\":\"en-US\",\"useIceConnection\":false,\"timezoneOffsetMinutes\":60," +
            "\"sdkType\":\"web\",\"osName\":\"android\"},\"serverId\":${q(consoleId)},\"fallbackRegionNames\":[]}"

    fun connectBody(userToken: String): String = "{\"userToken\":${q(userToken)}}"

    fun offerBody(sdp: String): String =
        "{\"messageType\":\"offer\",\"sdp\":${q(sdp)},\"configuration\":{\"chatConfiguration\":{\"bytesPerSample\":2," +
            "\"expectedClipDurationMs\":20,\"format\":{\"codec\":\"opus\",\"container\":\"webm\"},\"numChannels\":1," +
            "\"sampleFrequencyHz\":24000},\"chat\":{\"minVersion\":1,\"maxVersion\":1},\"control\":{\"minVersion\":1,\"maxVersion\":3}," +
            "\"input\":{\"minVersion\":1,\"maxVersion\":8},\"message\":{\"minVersion\":1,\"maxVersion\":1}}}"

    /** Naši kandidáti ICE (text, index řádku m=, mid) v jednom požadavku. */
    fun iceBody(candidates: List<XboxSession.Candidate>): String =
        candidates.joinToString(",", "{\"messageType\":\"iceCandidate\",\"candidate\":[", "]}") {
            "{\"candidate\":${q(it.text)},\"sdpMLineIndex\":${it.index},\"sdpMid\":${q(it.mid)}}"
        }

    const val KEEPALIVE_BODY = "{}"

    // ---------------- datové kanály ----------------

    /** Datové kanály v pořadí založení: jméno → protokol. */
    val CHANNELS: List<Pair<String, String>> = listOf(
        "chat" to "chatV1", "control" to "controlV1", "input" to "1.0", "message" to "messageV1",
    )

    fun handshake(id: String): String = "{\"type\":\"Handshake\",\"version\":\"messageV1\",\"id\":${q(id)},\"cv\":\"0\"}"

    const val CONTROL_AUTH = "{\"message\":\"authorizationRequest\",\"accessKey\":\"4BDB3609-C1F1-4195-9B37-FEFF45DA8B8E\"}"
    const val CONTROL_PAD_ADDED = "{\"message\":\"gamepadChanged\",\"gamepadIndex\":0,\"wasAdded\":true}"
    const val CONTROL_PAD_REMOVED = "{\"message\":\"gamepadChanged\",\"gamepadIndex\":0,\"wasAdded\":false}"
    const val CONTROL_KEYFRAME = "{\"message\":\"videoKeyframeRequested\",\"ifrRequested\":true}"

    /** Zprávy na kanál `control` hned po potvrzení handshake (ovladač přidán a hned odebrán). */
    val CONTROL_AFTER_HANDSHAKE = listOf(CONTROL_AUTH, CONTROL_PAD_ADDED, CONTROL_PAD_REMOVED)

    /** Cíl a obsah zpráv nastavení na kanál `message` (v pořadí odeslání). */
    fun settings(installId: String): List<Pair<String, String>> = listOf(
        "/streaming/systemUi/configuration" to "{\"version\":[0,2,0],\"systemUis\":[]}",
        "/streaming/properties/clientappinstallidchanged" to "{\"clientAppInstallId\":${q(installId)}}",
        "/streaming/characteristics/orientationchanged" to "{\"orientation\":0}",
        "/streaming/characteristics/touchinputenabledchanged" to "{\"touchInputEnabled\":false}",
        "/streaming/characteristics/clientdevicecapabilities" to "{}",
        "/streaming/characteristics/dimensionschanged" to
            "{\"horizontal\":1280,\"vertical\":720,\"preferredWidth\":1280,\"preferredHeight\":720,\"safeAreaLeft\":0," +
            "\"safeAreaTop\":0,\"safeAreaRight\":1280,\"safeAreaBottom\":720,\"supportsCustomResolution\":true}",
    )

    /** Obálka zprávy na kanál `message`; obsah jde jako text (JSON v řetězci). */
    fun message(target: String, content: String, id: String): String =
        "{\"type\":\"Message\",\"content\":${q(content)},\"id\":${q(id)},\"target\":${q(target)},\"cv\":\"\"}"

    /** Řádek záznamu k první zprávě kanálu chat / control / input. */
    fun channelLine(name: String, data: ByteArray): String {
        val text = data.decodeToString()
        val what = if (text.startsWith("{")) text.replace(WS, " ").take(120) else "${data.size} B"
        return "kanál $name: $what"
    }
    private val WS = Regex("\\s+")

    // ---------------- rozhodnutí ----------------

    const val KEYFRAME_FIRST_MS = 2_000L
    const val KEYFRAME_CHECK_MS = 500L
    const val STALL_MS = 1_200L
    const val KEYFRAME_GAP_MS = 2_000L
    const val KEYFRAME_EVERY_MS = 5_000L

    /** Znovu žádat o klíčový snímek: obraz stojí (a poslední žádost není čerstvá), nebo je žádost stará. */
    fun needKeyframe(now: Long, lastFrameAt: Long, lastRequestAt: Long): Boolean =
        (lastFrameAt > 0 && now - lastFrameAt > STALL_MS && now - lastRequestAt > KEYFRAME_GAP_MS) ||
            now - lastRequestAt > KEYFRAME_EVERY_MS

    enum class Attempt { NOT_FOUND, OFFLINE_FIRST, OFFLINE, WOKE, CONNECT }

    /**
     * Co udělat s vybraným Xboxem podle seznamu konzolí. Vypnutý Xbox se nebudí (relace by ho zapnula):
     * jen se čeká a po zapnutí hráčem se chvíli počká, ať se nejdřív připojí jeho ovladač.
     */
    fun attempt(consoles: List<XboxAuth.XboxConsole>, id: String, wasOff: Boolean): Attempt {
        val k = consoles.firstOrNull { it.id == id } ?: return Attempt.NOT_FOUND
        return when {
            !k.isOn -> if (wasOff) Attempt.OFFLINE else Attempt.OFFLINE_FIRST
            wasOff -> Attempt.WOKE
            else -> Attempt.CONNECT
        }
    }

    /** Minuty od spojení ICE do záznamu konce relace (na desetiny, oříznuté); bez spojení 0.0. */
    fun minutesSince(connectedAt: Long, now: Long): Double =
        if (connectedAt <= 0) 0.0 else ((now - connectedAt) / 6000) / 10.0

    /** Jak dlouho čekat na knihovnu WebRTC (vytvoření / nastavení popisu SDP), která mlčí. */
    const val SDP_WAIT_MS = 30_000L

    /** Selhání kroku SDP: knihovna popis odmítla = [refused], jen mlčela = TIMEOUT (ne odmítnutí konzolí). */
    fun sdpFail(timedOut: Boolean, refused: XboxFail): XboxFail = if (timedOut) XboxFail.TIMEOUT else refused

    /** Chyba výměny `sdp` / `ice` se čte jen z odpovědi 200 s textem; jiné kódy = čekat dál. */
    fun exchangeErrorOf(status: Int, text: String): String? =
        if (status == 200 && text.isNotBlank()) XboxSession.exchangeError(text) else null

    /** Vlákna zvuku knihovny WebRTC (AudioTrackJavaThread, AudioRecordJavaThread…) – pojistka proti pádu. */
    fun isAudioThread(name: String?): Boolean {
        val n = name ?: return false
        return n.startsWith("AudioTrack") || n.startsWith("AudioRecord") ||
            (n.contains("Audio") && (n.contains("Track") || n.contains("Record")))
    }

    /** Co udělat, když skončí relace, při zakládání nové relace po varování před nečinností. */
    enum class Ended {
        /** Skončila nová (náhradní) relace – zahodit ji, stará jede dál. */
        DROP_NEXT,
        /** Skončila relace, která už neplatí – nic. */
        IGNORE,
        /** Skončila stará relace a nová už se zakládá – obraz převezme nová, bez neúspěchu. */
        PROMOTE_NEXT,
        /** Běžný konec relace – neúspěch a nový pokus. */
        FAIL,
    }

    fun ended(isNext: Boolean, isCurrent: Boolean, hasNext: Boolean): Ended = when {
        isNext -> Ended.DROP_NEXT
        !isCurrent -> Ended.IGNORE
        hasNext -> Ended.PROMOTE_NEXT
        else -> Ended.FAIL
    }

    /** První snímek: nová relace po varování = přepnout na ni (stará se zavře až teď), aktuální = připojeno. */
    enum class First { SWITCH, CONNECTED, IGNORE }

    fun first(isNext: Boolean, isCurrent: Boolean): First = when {
        isNext -> First.SWITCH
        isCurrent -> First.CONNECTED
        else -> First.IGNORE
    }

    /** Založit novou relaci po varování: jen pro aktuální relaci a jen jednu najednou. */
    fun replaceOnIdle(stopped: Boolean, isCurrent: Boolean, hasNext: Boolean): Boolean = !stopped && isCurrent && !hasNext
}

