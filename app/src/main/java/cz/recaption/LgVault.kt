package cz.recaption

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import cz.recaption.core.LgDevTime
import cz.recaption.core.LgWire
import cz.recaption.core.SealedData
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Uložené údaje o TV LG (SharedPreferences `lg_tv`): poslední adresa, a pro každou TV klíč SSH, otisk klíče TV,
 * klíč relace vývojářského režimu, zbývající čas režimu, časy pokusů a verze ReCaptionu v TV.
 * Klíč SSH a klíč relace jsou zašifrované klíčem z Android Keystore. Názvy klíčů, alias i tvar dat
 * se nesmí měnit – po aktualizaci by hráč přišel o spárování (a přes [seal]/[open] i o DeepL, Xbox a ADB).
 */
class LgVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("lg_tv", Context.MODE_PRIVATE)

    private fun k(ip: String, what: String) = LgWire.prefix(ip) + "." + what

    var lastIp: String
        get() = prefs.getString("ip", "") ?: ""
        set(v) = prefs.edit().putString("ip", v).apply()

    fun hostKey(ip: String): String? = prefs.getString(k(ip, "host"), null)

    fun paired(ip: String): Boolean = prefs.contains(k(ip, "ssh")) && hostKey(ip) != null

    fun sshKey(ip: String): ByteArray? = decrypt(ip, "ssh")

    fun savePairing(ip: String, host: String, sshKey: ByteArray) {
        require(sshKey.size in 256..8192) { "klíč SSH má nečekanou délku" }
        prefs.edit()
            .putString(k(ip, "ssh"), seal(key(), "$ip:ssh", sshKey))
            .putString(k(ip, "host"), host)
            .apply()
    }

    fun forget(ip: String) {
        val e = prefs.edit()
        listOf("ssh", "host", "token", "secs", "checked", "renew").forEach { e.remove(k(ip, it)) }
        e.apply()
    }

    fun token(ip: String): String? = decrypt(ip, "token")?.let { b -> try { String(b, Charsets.UTF_8) } finally { b.fill(0) } }

    fun saveToken(ip: String, token: String) {
        if (token(ip) == token) return
        val data = token.toByteArray(Charsets.UTF_8)
        try {
            // nový klíč relace = dřív zjištěný čas režimu už neplatí
            prefs.edit()
                .putString(k(ip, "token"), seal(key(), "$ip:token", data))
                .remove(k(ip, "secs")).remove(k(ip, "checked")).remove(k(ip, "try"))
                .apply()
        } finally { data.fill(0) }
    }

    fun devTime(ip: String): LgDevTime? {
        if (!prefs.contains(k(ip, "secs"))) return null
        return LgDevTime(prefs.getLong(k(ip, "secs"), 0), prefs.getLong(k(ip, "checked"), 0))
    }

    fun saveDevTime(ip: String, t: LgDevTime) =
        prefs.edit().putLong(k(ip, "secs"), t.seconds).putLong(k(ip, "checked"), t.checkedAt).apply()

    fun lastTry(ip: String): Long = prefs.getLong(k(ip, "try"), 0)
    fun setLastTry(ip: String, t: Long) = prefs.edit().putLong(k(ip, "try"), t).apply()

    fun renewTry(ip: String): Long = prefs.getLong(k(ip, "renew"), 0)
    fun setRenewTry(ip: String, t: Long) = prefs.edit().putLong(k(ip, "renew"), t).apply()

    fun tvVersion(ip: String): String? = prefs.getString(k(ip, "ver"), null)
    fun setTvVersion(ip: String, v: String) = prefs.edit().putString(k(ip, "ver"), v).apply()

    /** Dešifrovat uložený údaj; chybí nebo nejde přečíst = null (nikdy výjimka). */
    private fun decrypt(ip: String, what: String): ByteArray? {
        val text = prefs.getString(k(ip, what), null) ?: return null
        return try { open(key(), "$ip:$what", text) } catch (_: Exception) { null }
    }

    companion object {
        private const val ALIAS = "recaption-lg-v1"
        private val LOCK = Any()

        /** Klíč z Android Keystore; při prvním použití se vytvoří (jen jednou, i ze dvou vláken). */
        private fun key(): SecretKey = synchronized(LOCK) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build())
                generateKey()
            }
        }

        /** Zašifrovat [data] klíčem [key] (tvar viz [SealedData]); používají i DeepL, Xbox a ADB. */
        fun seal(key: SecretKey, aad: String, data: ByteArray): String = SealedData.seal(key, aad, data)

        fun open(key: SecretKey, aad: String, text: String): ByteArray = SealedData.open(key, aad, text)
    }
}
