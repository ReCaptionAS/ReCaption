package cz.recaption.core

/** Proč se nahrání ReCaptionu do TV LG nepovedlo (název = klíč textu `lg_e_…`). */
enum class LgError { ADDRESS, PACKAGE, KEY_SERVER, PASSPHRASE, NOT_PAIRED, HOST_CHANGED, SSH, TRANSFER, INSTALL, VERIFY, UNKNOWN_VERSION, TIMEOUT, CANCELLED }

class LgException(val code: LgError, val detail: String? = null) :
    Exception(if (detail != null) "${code.name}: $detail" else code.name)

/** Co se s aplikací v TV udělá. */
enum class LgAction { INSTALL, UPDATE, LAUNCH, LAUNCH_NEWER }

/** Kroky nahrávání v pořadí, jak se ukazují (název = klíč textu `lg_p_…`). */
enum class LgPhase { PACKAGE, KEY, CONNECT, CHECK, UPLOAD, INSTALL, VERIFY, LAUNCH }

/** Ověřený balíček pro TV LG. */
class LgBundle(val version: String, val sha256: String, val data: ByteArray)

/** Rozhodování a čtení odpovědí při nahrávání do TV LG ve vývojářském režimu (bez Androidu). */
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
    private val VERSION = Regex("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}")
    private val TOKEN = Regex("[A-Za-z0-9]{8,256}")
    private val STATUS_LINE = Regex("HTTP/1\\.[01] 200( .*)?")
    private val CONTENT_LENGTH = Regex("content-length: *([0-9]+)\r?", RegexOption.IGNORE_CASE)
    private val ERROR_CODE = Regex("-?[0-9]{1,10}")
    private const val PEM_BEGIN = "-----BEGIN RSA PRIVATE KEY-----"
    private const val PEM_END = "-----END RSA PRIVATE KEY-----"
    private const val HEADER_MAX = 8192
    private const val KEY_MAX = 16384

    /** Adresa TV v domácí síti. */
    fun address(value: String): String {
        val t = value.trim()
        val parts = t.split('.')
        val nums = parts.map { if (OCTET.matches(it)) it.toInt() else -1 }
        val ok = parts.size == 4 && nums.all { it in 0..255 } && run {
            val (a, b) = nums
            val home = a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
            home && nums[3] != 0 && nums[3] != 255
        }
        if (!ok) throw LgException(LgError.ADDRESS)
        return t
    }

    /** Podoby Passphrase k vyzkoušení; prázdný seznam = použít uložené spárování. */
    fun passphrase(value: String): List<String> {
        val t = value.trim()
        if (t.isEmpty()) return emptyList()
        if (!PASS.matches(t)) throw LgException(LgError.PASSPHRASE)
        return listOf(t, t.uppercase()).distinct()
    }

    private fun parts(v: String): List<Long> {
        if (!VERSION.matches(v)) throw LgException(LgError.UNKNOWN_VERSION)
        return v.split('.').map { it.toLong() }
    }

    fun compare(a: String, b: String): Int {
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until 3) {
            val c = x[i].compareTo(y[i])
            if (c != 0) return c
        }
        return 0
    }

    /** Co udělat podle verze v TV; starší verze se přes novější nikdy nedává. */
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

    /** Verze z appinfo.json nainstalované aplikace v TV. */
    fun installedVersion(appinfo: String): String {
        val o = MiniJson.obj(appinfo) ?: throw LgException(LgError.UNKNOWN_VERSION)
        if (o["id"] != APP_ID) throw LgException(LgError.VERIFY)
        val v = o["version"] as? String ?: throw LgException(LgError.UNKNOWN_VERSION)
        if (!VERSION.matches(v)) throw LgException(LgError.UNKNOWN_VERSION)
        return v
    }

    /** Ověří balíček podle jeho popisu (receiver-manifest.json). */
    fun bundle(manifest: String, data: ByteArray): LgBundle {
        val o = MiniJson.obj(manifest) ?: throw LgException(LgError.PACKAGE)
        val version = o["version"] as? String
        val hash = LgIpk.sha256(data)
        val ok = version != null && VERSION.matches(version) &&
            o["schema"] == 1L &&
            o["platform"] == "webos" &&
            o["id"] == APP_ID &&
            o["file"] == LgIpk.fileName(APP_ID, version) &&
            o["size"] == data.size.toLong() &&
            data.size > 8 && String(data, 0, 8, Charsets.ISO_8859_1) == "!<arch>\n" &&
            o["sha256"] == hash
        if (!ok) throw LgException(LgError.PACKAGE)
        return LgBundle(version!!, hash, data)
    }

    /** Tělo odpovědi Key Serveru TV (zašifrovaný klíč SSH v PEM). */
    fun keyFromHttp(data: ByteArray): ByteArray {
        fun fail(): Nothing = throw LgException(LgError.KEY_SERVER)
        val s = String(data, Charsets.ISO_8859_1)
        val end = s.indexOf("\r\n\r\n")
        if (end < 0 || end > HEADER_MAX) fail()
        val header = s.substring(0, end)
        val first = header.split(Regex("\r\n|\n|\r")).first()
        if (!STATUS_LINE.matches(first)) fail()
        if (header.lowercase().contains("transfer-encoding:")) fail()
        val body = data.copyOfRange(end + 4, data.size)
        for (line in header.split('\n')) {
            val m = CONTENT_LENGTH.matchEntire(line) ?: continue
            val n = m.groupValues[1].toLongOrNull()
            if (n != null && n != body.size.toLong()) fail()
            break
        }
        if (body.size > KEY_MAX) fail()
        val text = String(body, Charsets.US_ASCII)
        if (!text.startsWith(PEM_BEGIN) || !text.contains(PEM_END)) fail()
        return body
    }

    /** Klíč relace vývojářského režimu ze souboru v TV. */
    fun sessionToken(text: String): String? {
        val t = text.trim()
        return if (TOKEN.matches(t)) t else null
    }

    /**
     * Jeden řádek výstupu instalační služby TV: true = nainstalováno, null = ještě běží,
     * chyba = [LgException] s kódem INSTALL.
     */
    fun installEvent(line: String): Boolean? {
        val o = MiniJson.obj(line) ?: return null
        val details = o["details"] as? Map<*, *>
        if (o["returnValue"] == false || nonZero(o["errorCode"]) || nonZero(details?.get("errorCode"))) {
            throw installError(o)
        }
        val state = (details?.get("state") as? String)?.uppercase() ?: ""
        if (state.contains("FAIL") || state.contains("ERROR") || state == "CANCELLED" || state == "CANCELED") {
            throw installError(o)
        }
        if (state == "INSTALLED" || state == "SUCCESS" || state.startsWith("SUCCESS_")) return true
        return null
    }

    private fun nonZero(v: Any?): Boolean {
        if (v == null) return false
        val t = v.toString()
        return t != "0" && t != "0.0"
    }

    /** Chyba instalace s kódem a důvodem z odpovědi TV (nic jiného z odpovědi). */
    fun installError(json: Map<String, Any?>): LgException {
        val details = json["details"] as? Map<*, *>
        val code = listOf(details?.get("errorCode"), json["errorCode"]).firstNotNullOfOrNull { v ->
            val t = when (v) {
                null -> null
                is Number -> v.toLong().toString()
                else -> v.toString()
            }
            t?.takeIf { ERROR_CODE.matches(it) && it != "0" }
        }
        val reason = listOf(details?.get("reason"), details?.get("errorText"), json["errorText"], json["reason"])
            .firstNotNullOfOrNull { v -> (v as? String)?.let(::cleanReason)?.takeIf { it.isNotEmpty() } }
        val parts = listOfNotNull(code?.let { "errorCode=$it" }, reason)
        return LgException(LgError.INSTALL, if (parts.isEmpty()) null else parts.joinToString(" · "))
    }

    private fun cleanReason(text: String): String {
        val sb = StringBuilder()
        var inRun = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val pair = c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()
            val cp = if (pair) 0x10000 + ((c.code - 0xD800) shl 10) + (text[i + 1].code - 0xDC00) else c.code
            if (isOther(cp) || cp == 0x20 || cp in 0x09..0x0D) {
                if (!inRun) sb.append(' ')
                inRun = true
            } else {
                sb.append(c)
                if (pair) sb.append(text[i + 1])
                inRun = false
            }
            i += if (pair) 2 else 1
        }
        return sb.toString().trim().take(200)
    }

    /** Znak kategorie Unicode C (řídicí, formátovací, soukromý, osamocený surrogate, nepřiřazený). */
    private fun isOther(cp: Int): Boolean = when (Character.getType(cp)) {
        Character.CONTROL.toInt(), Character.FORMAT.toInt(), Character.PRIVATE_USE.toInt(),
        Character.SURROGATE.toInt(), Character.UNASSIGNED.toInt() -> true
        else -> false
    }

    fun hostKeyOk(saved: String?, seen: String): Boolean = saved == null || saved == seen
}

/** Zbývající čas vývojářského režimu TV LG ([seconds] zjištěno v čase [checkedAt], ms). */
data class LgDevTime(val seconds: Long, val checkedAt: Long) {
    fun remaining(now: Long): Long = maxOf(0L, seconds - maxOf(0L, now - checkedAt) / 1000)
    fun days(now: Long): Long = remaining(now) / 86400
    fun hours(now: Long): Long = remaining(now) / 3600
    fun fresh(now: Long): Boolean = now >= checkedAt && now - checkedAt <= 86_400_000L
    fun warn(now: Long): Boolean = remaining(now) < WARN_SECONDS

    companion object {
        const val WARN_SECONDS = 259_200L
        const val REFRESH_MS = 3_600_000L
        const val FULL_SECONDS = 3_600_000L
        const val RENEW_MS = 86_400_000L
        const val RENEW_RETRY_MS = 10_800_000L

        private val TIME = Regex("([0-9]{1,5}):([0-5][0-9]):([0-5][0-9])")

        /** Odpověď služby LG `{"result":"success","errorMsg":"HHH:MM:SS"}`. */
        fun parse(text: String, now: Long): LgDevTime {
            val o = MiniJson.obj(text)
            require(o != null) { "LG: odpověď není JSON" }
            require(o["result"] == "success") { "LG: result" }
            val msg = o["errorMsg"] as? String
            require(msg != null) { "LG: chybí čas" }
            val m = TIME.matchEntire(msg.trim())
            require(m != null) { "LG: tvar času" }
            val h = m.groupValues[1].toLong()
            require(h <= 87_600L && now > 0) { "LG: čas mimo rozsah" }
            return LgDevTime(h * 3600 + m.groupValues[2].toLong() * 60 + m.groupValues[3].toLong(), now)
        }

        fun shouldRefresh(lastTry: Long, now: Long, manual: Boolean): Boolean =
            manual || lastTry <= 0 || now < lastTry || now - lastTry >= REFRESH_MS

        fun shouldRenew(lastTry: Long, now: Long, known: LgDevTime?): Boolean {
            if (lastTry > 0 && now >= lastTry && now - lastTry < RENEW_MS) return false
            if (known != null && known.fresh(now) && known.remaining(now) > FULL_SECONDS - RENEW_MS / 1000) return false
            return true
        }

        /** Čas „posledního pokusu“ po neúspěchu: další pokus pak za 3 h. */
        fun failedTry(now: Long): Long = now - RENEW_MS + RENEW_RETRY_MS

        /** Odpověď prodloužení `{"result":"success","errorCode":"200",…}`; jinak výjimka. */
        fun renewed(text: String) {
            val o = MiniJson.obj(text)
            require(o != null) { "LG: odpověď není JSON" }
            require(o["result"] == "success") { "LG: result" }
            val c = o["errorCode"]
            require(c == null || c == "200" || c == 200L) { "LG: errorCode" }
        }
    }
}
