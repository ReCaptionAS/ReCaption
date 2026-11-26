// Nahrání ReCaptionu do televize LG ve vývojářském režimu – rozhodování a čtení odpovědí televize
// a služby LG, bez sítě a bez Androidu (síť a SSH dělá LgInstaller). Zbývající doba vývojářského
// režimu je LgDevTime.
package cz.recaption.core

/** Chyby nahrání; název malými písmeny je klíč textu lg_e_… */
enum class LgError { ADDRESS, PACKAGE, KEY_SERVER, PASSPHRASE, NOT_PAIRED, HOST_CHANGED, SSH, TRANSFER, INSTALL, VERIFY, UNKNOWN_VERSION, TIMEOUT, CANCELLED }

class LgException(val code: LgError, val detail: String? = null) :
    Exception(if (detail == null) code.name else code.name + ": " + detail)

/** Co se s aplikací v televizi udělá. */
enum class LgAction { INSTALL, UPDATE, LAUNCH, LAUNCH_NEWER }

/** Kroky nahrávání v pořadí, jak se ukazují; název malými písmeny je klíč textu lg_p_… */
enum class LgPhase { PACKAGE, KEY, CONNECT, CHECK, UPLOAD, INSTALL, VERIFY, LAUNCH }

/** Ověřený balíček .ipk s verzí a otiskem. */
class LgBundle(val version: String, val sha256: String, val data: ByteArray)

object LgInstall {
    const val APP_ID = LgIpk.APP_ID
    const val APPINFO_PATH = "/media/developer/apps/usr/palm/applications/$APP_ID/appinfo.json"
    const val TEMP_DIR = "/media/developer/temp"
    const val SESSION_PATH = "/var/luna/preferences/devmode_enabled"
    const val KEY_PORT = 9991
    const val SSH_PORT = 9922
    const val SSH_USER = "prisoner"
    const val CHECK_URL = "https://developer.lge.com/secure/CheckDevModeSession.dev?sessionToken="
    const val RESET_URL = "https://developer.lge.com/secure/ResetDevModeSession.dev?sessionToken="
    const val TIMEOUT_MS = 120_000L

    private val OCTET = Regex("0|[1-9][0-9]{0,2}")
    private val PASS = Regex("[A-Za-z0-9]{6}")
    private val VERSION = Regex("([0-9]{1,8})\\.([0-9]{1,8})\\.([0-9]{1,8})")
    private val TOKEN = Regex("[A-Za-z0-9]{8,256}")
    private val STATUS_LINE = Regex("HTTP/1\\.[01] 200( .*)?")
    private val LINE_BREAK = Regex("\r\n|\n|\r")
    private val CONTENT_LENGTH = Regex("content-length: *([0-9]+)\r?", RegexOption.IGNORE_CASE)
    private val CODE = Regex("-?[0-9]{1,10}")
    private const val HEAD_END = "\r\n\r\n"
    private const val MAX_HEAD = 8192
    private const val MAX_KEY = 16384
    private const val KEY_BEGIN = "-----BEGIN RSA PRIVATE KEY-----"
    private const val KEY_END = "-----END RSA PRIVATE KEY-----"

    /** Adresa televize v domácí síti (IPv4). */
    fun address(value: String): String {
        val text = value.trim()
        val parts = text.split('.')
        if (parts.size != 4 || parts.any { !OCTET.matches(it) }) throw LgException(LgError.ADDRESS)
        val n = parts.map { it.toInt() }
        if (n.any { it > 255 }) throw LgException(LgError.ADDRESS)
        val home = n[0] == 10 || (n[0] == 172 && n[1] in 16..31) || (n[0] == 192 && n[1] == 168) || (n[0] == 169 && n[1] == 254)
        if (!home || n[3] == 0 || n[3] == 255) throw LgException(LgError.ADDRESS)
        return text
    }

    /** Passphrase z aplikace Developer Mode; prázdná = TV už je spárovaná. Vrací varianty k vyzkoušení. */
    fun passphrase(value: String): List<String> {
        val text = value.trim()
        if (text.isEmpty()) return emptyList()
        if (!PASS.matches(text)) throw LgException(LgError.PASSPHRASE)
        return listOf(text, text.uppercase()).distinct()
    }

    private fun parts(v: String): List<Long> {
        val m = VERSION.matchEntire(v) ?: throw LgException(LgError.UNKNOWN_VERSION)
        return m.groupValues.drop(1).map { it.toLong() }
    }

    private fun validVersion(v: Any?): Boolean = v is String && VERSION.matches(v)

    fun compare(a: String, b: String): Int {
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until 3) {
            val c = x[i].compareTo(y[i])
            if (c != 0) return c.coerceIn(-1, 1)
        }
        return 0
    }

    fun decide(installed: String?, bundled: String): LgAction {
        if (installed == null) {
            parts(bundled)
            return LgAction.INSTALL
        }
        val c = compare(installed, bundled)
        return when {
            c < 0 -> LgAction.UPDATE
            c == 0 -> LgAction.LAUNCH
            else -> LgAction.LAUNCH_NEWER
        }
    }

    /** Verze z appinfo.json nainstalované aplikace v televizi. */
    fun installedVersion(appinfo: String): String {
        val json = MiniJson.obj(appinfo) ?: throw LgException(LgError.UNKNOWN_VERSION)
        if (json["id"] != APP_ID) throw LgException(LgError.VERIFY)
        val v = json["version"]
        if (!validVersion(v)) throw LgException(LgError.UNKNOWN_VERSION)
        return v as String
    }

    /** Balíček z APK nebo stažený, ověřený podle popisu (receiver-manifest.json). */
    fun bundle(manifest: String, data: ByteArray): LgBundle {
        val m = MiniJson.obj(manifest) ?: throw LgException(LgError.PACKAGE)
        val version = m["version"]
        if (!validVersion(version)) throw LgException(LgError.PACKAGE)
        version as String
        val hash = LgIpk.sha256(data)
        val ok = m["schema"] == 1L &&
            m["platform"] == "webos" &&
            m["id"] == APP_ID &&
            m["file"] == LgIpk.fileName(APP_ID, version) &&
            m["size"] == data.size.toLong() &&
            data.size > 8 && String(data, 0, 8, Charsets.ISO_8859_1) == "!<arch>\n" &&
            m["sha256"] == hash
        if (!ok) throw LgException(LgError.PACKAGE)
        return LgBundle(version, hash, data)
    }

    /** Tělo odpovědi Key Serveru TV (zašifrovaný klíč SSH v PEM). */
    fun keyFromHttp(data: ByteArray): ByteArray {
        fun fail(): Nothing = throw LgException(LgError.KEY_SERVER)
        val text = String(data, Charsets.ISO_8859_1)
        val end = text.indexOf(HEAD_END)
        if (end < 0 || end > MAX_HEAD) fail()
        val head = text.substring(0, end)
        if (!STATUS_LINE.matches(head.split(LINE_BREAK).first())) fail()
        if (head.contains("transfer-encoding:", ignoreCase = true)) fail()
        val body = data.copyOfRange(end + HEAD_END.length, data.size)
        // platí jen první řádek „Content-Length: číslo“ (za číslem nejvýš CR), ostatní se nečtou
        val length = head.split('\n').firstNotNullOfOrNull { CONTENT_LENGTH.matchEntire(it)?.groupValues?.get(1)?.toLongOrNull() }
        if (length != null && length != body.size.toLong()) fail()
        if (body.size > MAX_KEY) fail()
        val pem = String(body, Charsets.ISO_8859_1)
        if (!pem.startsWith(KEY_BEGIN) || !pem.contains(KEY_END)) fail()
        return body
    }

    /** Klíč relace vývojářského režimu ze souboru SESSION_PATH. */
    fun sessionToken(text: String): String? = text.trim().takeIf { TOKEN.matches(it) }

    /**
     * Jeden řádek výstupu instalace: true = nainstalováno, null = ještě běží (nebo neznámý řádek),
     * chyba = výjimka z installError.
     */
    fun installEvent(line: String): Boolean? {
        val json = MiniJson.obj(line) ?: return null
        val details = json["details"] as? Map<*, *>
        if (json["returnValue"] == false || nonZero(json["errorCode"]) || nonZero(details?.get("errorCode"))) {
            throw installError(json)
        }
        val state = (details?.get("state") as? String)?.uppercase() ?: ""
        if ("FAIL" in state || "ERROR" in state || state == "CANCELLED" || state == "CANCELED") throw installError(json)
        return if (state == "INSTALLED" || state == "SUCCESS" || state.startsWith("SUCCESS_")) true else null
    }

    private fun nonZero(v: Any?): Boolean {
        if (v == null) return false
        val s = v.toString()
        return s != "0" && s != "0.0"
    }

    /** Chyba instalace jen s kódem a důvodem z odpovědi, nic jiného. */
    fun installError(json: Map<String, Any?>): LgException {
        val details = json["details"] as? Map<*, *>
        val code = listOf(details?.get("errorCode"), json["errorCode"]).firstNotNullOfOrNull { v ->
            val s = when (v) {
                null -> null
                is Number -> v.toLong().toString()
                else -> v.toString()
            }
            s?.takeIf { CODE.matches(it) && it != "0" }
        }
        val reason = listOf(details?.get("reason"), details?.get("errorText"), json["errorText"], json["reason"])
            .firstNotNullOfOrNull { v -> (v as? String)?.let(::cleanReason)?.takeIf { it.isNotEmpty() } }
        val detail = listOfNotNull(code?.let { "errorCode=$it" }, reason).joinToString(" · ").ifEmpty { null }
        return LgException(LgError.INSTALL, detail)
    }

    // jen společné Kotlin API (bez java.lang.Character) – soubor se překládá i pro iPhone
    private fun hidden(c: Char): Boolean = c == ' ' || c.code in 0x09..0x0D ||
        c.category == CharCategory.CONTROL || c.category == CharCategory.FORMAT ||
        c.category == CharCategory.PRIVATE_USE || c.category == CharCategory.UNASSIGNED

    private fun cleanReason(s: String): String {
        val sb = StringBuilder()
        var gap = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val pair = c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()
            if (pair) {
                sb.append(c).append(s[i + 1])
                gap = false
                i += 2
                continue
            }
            if (c.isSurrogate() || hidden(c)) {
                if (!gap) sb.append(' ')
                gap = true
            } else {
                sb.append(c)
                gap = false
            }
            i++
        }
        return sb.toString().trim().take(200)
    }

    /** Otisk klíče TV: první spojení přijmout, pak jen stejný. */
    fun hostKeyOk(saved: String?, seen: String): Boolean = saved == null || saved == seen
}

/** Zbývající doba vývojářského režimu TV LG, jak ji služba LG hlásila v čase checkedAt (ms). */
data class LgDevTime(val seconds: Long, val checkedAt: Long) {
    fun remaining(now: Long): Long {
        val passed = maxOf(0L, now - checkedAt) / 1000
        return maxOf(0L, seconds - passed)
    }

    fun days(now: Long): Long = remaining(now) / 86_400
    fun hours(now: Long): Long = remaining(now) / 3_600
    fun fresh(now: Long): Boolean = now >= checkedAt && now - checkedAt <= 86_400_000L
    fun warn(now: Long): Boolean = remaining(now) < WARN_SECONDS

    companion object {
        const val WARN_SECONDS = 259_200L
        const val REFRESH_MS = 3_600_000L
        const val FULL_SECONDS = 3_600_000L
        const val RENEW_MS = 86_400_000L
        const val RENEW_RETRY_MS = 10_800_000L

        private val TIME_LEFT = Regex("([0-9]{1,5}):([0-5][0-9]):([0-5][0-9])")

        private fun success(text: String): Map<String, Any?> {
            val json = requireNotNull(MiniJson.obj(text)) { "odpověď není JSON" }
            require(json["result"] == "success") { "služba LG neodpověděla success" }
            return json
        }

        /** Odpověď CHECK_URL: {"result":"success","errorMsg":"HHH:MM:SS"}. */
        fun parse(text: String, now: Long): LgDevTime {
            val json = success(text)
            val msg = json["errorMsg"] as? String
            val m = requireNotNull(msg?.trim()?.let { TIME_LEFT.matchEntire(it) }) { "neznámý tvar doby" }
            val (h, min, s) = m.destructured
            val hours = h.toLong()
            require(hours <= 87_600 && now > 0) { "nesmyslná doba" }
            return LgDevTime(hours * 3600 + min.toLong() * 60 + s.toLong(), now)
        }

        fun shouldRefresh(lastTry: Long, now: Long, manual: Boolean): Boolean =
            manual || lastTry <= 0 || now < lastTry || now - lastTry >= REFRESH_MS

        fun shouldRenew(lastTry: Long, now: Long, known: LgDevTime?): Boolean {
            if (lastTry > 0 && now >= lastTry && now - lastTry < RENEW_MS) return false
            if (known != null && known.fresh(now) && known.remaining(now) > FULL_SECONDS - RENEW_MS / 1000) return false
            return true
        }

        /** Čas „posledního pokusu“ po neúspěchu tak, aby další pokus byl za RENEW_RETRY_MS. */
        fun failedTry(now: Long): Long = now - RENEW_MS + RENEW_RETRY_MS

        /** Odpověď RESET_URL: {"result":"success","errorCode":"200",…}; jinak výjimka. */
        fun renewed(text: String) {
            val json = success(text)
            val code = json["errorCode"]
            require(code == null || code == "200" || code == 200L) { "prodloužení se nepovedlo" }
        }
    }
}
