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
 * Spárované TV LG: soukromý klíč SSH a klíč relace vývojářského režimu (zašifrované klíčem
 * z Android Keystore), otisk klíče TV, zjištěný zbývající čas režimu a verze ReCaptionu v TV.
 * Údaje každé TV jsou pod předponou odvozenou z adresy. Tvar uložených dat se nesmí měnit.
 */
class LgVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun k(ip: String, what: String) = LgWire.prefix(ip) + "." + what

    /** Adresa TV, se kterou se aplikace naposledy spojila. */
    var lastIp: String
        get() = prefs.getString("ip", "") ?: ""
        set(value) { prefs.edit().putString("ip", value).apply() }

    fun hostKey(ip: String): String? = prefs.getString(k(ip, "host"), null)

    fun paired(ip: String): Boolean = prefs.contains(k(ip, "ssh")) && hostKey(ip) != null

    fun sshKey(ip: String): ByteArray? = try {
        prefs.getString(k(ip, "ssh"), null)?.let { open(secret(), "$ip:ssh", it) }
    } catch (_: Exception) {
        null
    }

    fun savePairing(ip: String, host: String, sshKey: ByteArray) {
        require(sshKey.size in 256..8192) { "klíč SSH má nečekanou délku" }
        prefs.edit()
            .putString(k(ip, "ssh"), seal(secret(), "$ip:ssh", sshKey))
            .putString(k(ip, "host"), host)
            .apply()
    }

    fun forget(ip: String) {
        val e = prefs.edit()
        for (what in listOf("ssh", "host", "token", "secs", "checked", "renew")) e.remove(k(ip, what))
        e.apply()
    }

    fun token(ip: String): String? = try {
        prefs.getString(k(ip, "token"), null)?.let { String(open(secret(), "$ip:token", it), Charsets.UTF_8) }
    } catch (_: Exception) {
        null
    }

    fun saveToken(ip: String, token: String) {
        if (token(ip) == token) return
        prefs.edit()
            .putString(k(ip, "token"), seal(secret(), "$ip:token", token.toByteArray(Charsets.UTF_8)))
            .remove(k(ip, "secs"))
            .remove(k(ip, "checked"))
            .remove(k(ip, "try"))
            .apply()
    }

    fun devTime(ip: String): LgDevTime? {
        val secs = k(ip, "secs")
        if (!prefs.contains(secs)) return null
        return LgDevTime(prefs.getLong(secs, 0L), prefs.getLong(k(ip, "checked"), 0L))
    }

    fun saveDevTime(ip: String, t: LgDevTime) {
        prefs.edit().putLong(k(ip, "secs"), t.seconds).putLong(k(ip, "checked"), t.checkedAt).apply()
    }

    fun lastTry(ip: String): Long = prefs.getLong(k(ip, "try"), 0L)

    fun setLastTry(ip: String, t: Long) { prefs.edit().putLong(k(ip, "try"), t).apply() }

    fun renewTry(ip: String): Long = prefs.getLong(k(ip, "renew"), 0L)

    fun setRenewTry(ip: String, t: Long) { prefs.edit().putLong(k(ip, "renew"), t).apply() }

    fun tvVersion(ip: String): String? = prefs.getString(k(ip, "ver"), null)

    fun setTvVersion(ip: String, v: String) { prefs.edit().putString(k(ip, "ver"), v).apply() }

    companion object {
        private const val FILE = "lg_tv"
        private const val ALIAS = "recaption-lg-v1"
        private val lock = Any()

        /** Klíč AES-256 v Android Keystore (vytvoří se poprvé). */
        private fun secret(): SecretKey = synchronized(lock) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                .apply {
                    init(
                        KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                            .setKeySize(256)
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build()
                    )
                }
                .generateKey()
        }

        /** Zašifrovat [data] klíčem [key] (tvar viz [SealedData]); používají i DeepL, Xbox a ADB. */
        fun seal(key: SecretKey, aad: String, data: ByteArray): String = SealedData.seal(key, aad, data)

        /** Dešifrovat text z [seal]; jiný doplňkový text nebo poškozená data = výjimka. */
        fun open(key: SecretKey, aad: String, text: String): ByteArray = SealedData.open(key, aad, text)
    }
}
