// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/**
 * Šifra „RP-CFB“ (díl 1, § 3.4): IV = prvních 16 B z HMAC-SHA256(H, sůl ‖ počítadlo big-endian),
 * pak AES-128-CFB128. Každé volání začíná znovu od IV.
 */
class RpCfb(private val crypto: RpCrypto, val key: ByteArray, val salt: ByteArray) {
    fun iv(counter: Long): ByteArray = crypto.hmacSha256(HMAC_KEY, salt + RpBytes.be64(counter)).copyOf(16)
    fun encrypt(counter: Long, data: ByteArray): ByteArray = crypto.aesCfb(key, iv(counter), data, true)
    fun decrypt(counter: Long, data: ByteArray): ByteArray = crypto.aesCfb(key, iv(counter), data, false)

    companion object {
        /** Klíč HMAC pro PS5 (pevná hodnota protokolu). */
        val HMAC_KEY: ByteArray = RpBytes.unhex("464687b349ca8ce859c5270f5d7a69d6")!!
    }
}
