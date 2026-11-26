/*
 * ReCaption – účet Microsoft pro vzdálené hraní z Xboxu.
 *
 * Licence: AGPL-3.0 (viz LICENSE).
 */
package cz.recaption

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import cz.recaption.core.DiagLog
import cz.recaption.core.MiniJson
import cz.recaption.core.Redact
import cz.recaption.core.XboxAuth
import cz.recaption.core.XboxFail
import cz.recaption.core.XboxWire
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Přihlášení účtem Microsoft a tokeny pro streamování. Uložený je jen obnovovací token (zašifrovaný
 * klíčem z Android Keystore), jméno hráče a vybraný Xbox; přístupový a streamovací token žijí jen
 * v paměti procesu. Odhlásit se smí jen tehdy, když to Microsoft výslovně řekne ([XboxAuth.refreshOutcome]).
 */
object XboxAccount {
    class XboxException(val fail: XboxFail, message: String) : Exception(message)

    private const val PREFS = "xbox"
    private const val K_RT = "rt"
    private const val K_GAMERTAG = "gamertag"
    private const val K_CONSOLE_ID = "console_id"
    private const val K_CONSOLE_NAME = "console_name"
    private const val ALIAS = "recaption-xbox-v1"
    private const val AAD = "xbox:refresh"
    private const val TIMEOUT_MS = 15_000
    private const val FORM = "application/x-www-form-urlencoded"

    /** Zámek pro tokeny v paměti i pro jejich získávání (ať se neobnovují dvakrát souběžně). */
    private val lock = Any()
    private val keyLock = Any()
    @Volatile private var ms: XboxAuth.MsTokens? = null
    @Volatile private var gs: XboxAuth.Stream? = null

    private fun prefs(c: Context): SharedPreferences = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun now() = System.currentTimeMillis()

    // ---------------- záznam ----------------

    fun log(msg: String) {
        val line = "XBOX|" + Redact.clean(msg, memorySecrets())
        Log.i("TP_TEST", line)
        DiagLog.add(line)
        EventFile.add(line)
    }

    // ---------------- uložené údaje ----------------

    fun signedIn(c: Context): Boolean = prefs(c).contains(K_RT)
    fun ready(c: Context): Boolean = signedIn(c) && consoleId(c) != null
    fun gamertag(c: Context): String = prefs(c).getString(K_GAMERTAG, null) ?: ""
    fun consoleId(c: Context): String? = prefs(c).getString(K_CONSOLE_ID, null)
    fun consoleName(c: Context): String = prefs(c).getString(K_CONSOLE_NAME, null) ?: "Xbox"

    fun setConsole(c: Context, id: String, name: String) {
        prefs(c).edit().putString(K_CONSOLE_ID, id).putString(K_CONSOLE_NAME, name).apply()
    }

    fun signOut(c: Context) {
        prefs(c).edit().clear().apply()
        synchronized(lock) { ms = null; gs = null }
        log("signed out")
    }

    fun refreshToken(c: Context): String? {
        val text = prefs(c).getString(K_RT, null) ?: return null
        return try { LgVault.open(key(), AAD, text).toString(Charsets.UTF_8) } catch (_: Exception) { null }
    }

    fun memorySecrets(): List<String> = listOfNotNull(ms?.access, gs?.gsToken)

    private fun saveRefresh(c: Context, rt: String) {
        val sealed = LgVault.seal(key(), AAD, rt.toByteArray(Charsets.UTF_8))
        prefs(c).edit().putString(K_RT, sealed).apply()
    }

    /** Klíč AES-256 (GCM) v Android Keystore; vytvoří se při první potřebě. */
    private fun key(): SecretKey = synchronized(keyLock) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
            generateKey()
        }
    }

    // ---------------- přihlášení kódem zařízení ----------------

    fun requestCode(): XboxAuth.DeviceCode {
        val (st, text) = http("POST", XboxAuth.DEVICE_CODE_URL, XboxWire.deviceCodeForm(), FORM)
        log("kód zařízení: odpověď $st")
        if (st != 200) throw XboxException(XboxFail.NETWORK, "devicecode $st")
        return XboxAuth.parseDeviceCode(text, now()) ?: throw XboxException(XboxFail.NETWORK, "devicecode")
    }

    /** @return true přihlášeno, false nepovedlo se / kód vypršel, null zrušeno */
    fun waitForLogin(c: Context, code: XboxAuth.DeviceCode, cancelled: () -> Boolean): Boolean? {
        var interval = code.intervalS
        while (!cancelled() && now() < code.expiresAt) {
            val until = now() + interval * 1000L
            while (now() < until) {
                if (cancelled()) return null
                Thread.sleep(100)
            }
            if (cancelled()) return null
            val (st, text) = http("POST", XboxAuth.TOKEN_URL, XboxWire.pollForm(code.deviceCode), FORM)
            if (st == 200) {
                val t = XboxAuth.parseTokens(text, now())
                val rt = t?.refresh
                if (t == null || rt == null) { log("login: odpověď bez tokenu"); return false }
                saveRefresh(c, rt)
                synchronized(lock) { ms = t; gs = null }
                log("signed in")
                try { stream(c) } catch (e: XboxException) { log("po přihlášení: ${e.fail}") } catch (e: Exception) { log("po přihlášení: ${e.javaClass.simpleName}") }
                return true
            }
            when (val p = XboxAuth.pollState(text)) {
                XboxAuth.Poll.PENDING -> Unit
                XboxAuth.Poll.SLOW_DOWN -> interval += 5
                else -> { log("login: $p"); return false }
            }
        }
        if (cancelled()) return null
        log("login: kód vypršel")
        return false
    }

    // ---------------- tokeny ----------------

    /** Platný přístupový token Microsoft (z paměti, nebo obnovený z uloženého obnovovacího). */
    private fun msToken(c: Context): String = synchronized(lock) {
        ms?.let { if (XboxAuth.valid(it.expiresAt, now())) return it.access }
        val rt = refreshToken(c) ?: throw XboxException(XboxFail.AUTH, "nepřihlášeno")
        val (st, text) = http("POST", XboxAuth.TOKEN_URL, XboxWire.refreshForm(rt), FORM)
        when (XboxAuth.refreshOutcome(st, text)) {
            XboxAuth.Refresh.SIGNED_OUT -> {
                log("refresh $st → přihlášení neplatí")
                prefs(c).edit().remove(K_RT).apply()
                ms = null; gs = null
                throw XboxException(XboxFail.AUTH, "refresh $st")
            }
            XboxAuth.Refresh.RETRY -> {
                log("refresh $st")
                throw XboxException(XboxFail.NETWORK, "refresh $st")
            }
            XboxAuth.Refresh.OK -> {
                val t = XboxAuth.parseTokens(text, now()) ?: throw XboxException(XboxFail.NETWORK, "refresh $st")
                t.refresh?.let { saveRefresh(c, it) }
                ms = t
                t.access
            }
        }
    }

    fun stream(c: Context): XboxAuth.Stream = synchronized(lock) {
        gs?.let { if (XboxAuth.valid(it.expiresAt, now())) return it }
        val access = msToken(c)

        val (st1, t1) = http("POST", XboxAuth.USER_AUTH_URL, XboxWire.userAuthBody(access), headers = XboxWire.XBL_HEADERS)
        if (st1 != 200) {
            log("user auth $st1")
            throw XboxException(if (st1 == 401) XboxFail.AUTH else XboxFail.NETWORK, "user auth $st1")
        }
        val user = XboxAuth.parseUserToken(t1) ?: throw XboxException(XboxFail.NETWORK, "user")

        val (st2, t2) = http("POST", XboxAuth.XSTS_URL, XboxWire.xstsBody(user), headers = XboxWire.XBL_HEADERS)
        if (st2 != 200) {
            log("xsts $st2")
            throw XboxException(XboxAuth.xstsError(st2, t2), "xsts $st2")
        }
        val xsts = XboxAuth.parseXsts(t2) ?: throw XboxException(XboxFail.NETWORK, "xsts")
        xsts.gamertag?.let { prefs(c).edit().putString(K_GAMERTAG, it).apply() }

        val (st3, t3) = http("POST", XboxAuth.XHOME_LOGIN_URL, XboxWire.xhomeLoginBody(xsts.token), headers = XboxWire.XHOME_LOGIN_HEADERS)
        if (st3 != 200) {
            log("xhome login $st3")
            throw XboxException(if (st3 == 401 || st3 == 403) XboxFail.PROFILE else XboxFail.NETWORK, "xhome login $st3")
        }
        val s = XboxAuth.parseStream(t3, now()) ?: throw XboxException(XboxFail.NETWORK, "xhome")
        gs = s
        log("region ${XboxWire.region(s.baseUri)}")
        s
    }

    fun renewStream(c: Context): XboxAuth.Stream = synchronized(lock) {
        gs = null
        stream(c)
    }

    fun transferToken(c: Context): String {
        msToken(c)
        val rt = refreshToken(c) ?: throw XboxException(XboxFail.AUTH, "nepřihlášeno")
        val (st, text) = http("POST", XboxAuth.TRANSFER_URL, XboxWire.transferForm(rt), FORM)
        if (st != 200) {
            log("transfer $st")
            throw XboxException(XboxFail.AUTH, "transfer $st")
        }
        val access = MiniJson.obj(text)?.get("access_token") as? String
        if (access.isNullOrEmpty()) throw XboxException(XboxFail.AUTH, "transfer")
        return access
    }

    fun gssvHeaders(s: XboxAuth.Stream): Map<String, String> = XboxWire.gssvHeaders(s.gsToken)

    fun consoles(c: Context): List<XboxAuth.XboxConsole> {
        val s = stream(c)
        val (st, text) = http("GET", "${s.baseUri}/v6/servers/home?mr=50", null, headers = gssvHeaders(s))
        if (st == 401 || st == 403) {
            synchronized(lock) { if (gs === s) gs = null }
            throw XboxException(XboxFail.AUTH, "servers $st")
        }
        if (st != 200) {
            log("servers $st")
            throw XboxException(XboxFail.NETWORK, "servers $st")
        }
        return XboxAuth.parseConsoles(text) ?: throw XboxException(XboxFail.NETWORK, "servers")
    }

    // ---------------- síť ----------------

    /** Jeden požadavek; chyba sítě = stav 0 a prázdný text (nikdy výjimka). */
    fun http(method: String, url: String, body: String?, type: String = "application/json",
             headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                for ((k, v) in headers) setRequestProperty(k, v)
            }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", type)
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val st = conn.responseCode
            val stream = if (st in 200..299) conn.inputStream else conn.errorStream
            val text = try { stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "" } catch (_: Exception) { "" }
            st to text
        } catch (e: Exception) {
            log("síť: ${e.javaClass.simpleName}")
            0 to ""
        } finally {
            conn?.disconnect()
        }
    }
}
