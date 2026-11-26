package cz.recaption.core

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/*
 * Tvar zašifrovaných údajů v nastavení (spárování TV LG, klíč DeepL, účet Xbox, klíč ADB):
 * Base64 (standardní, s doplňky) z IV (12 B) ‖ šifrový text ‖ tag (16 B), AES-GCM s doplňkovým textem (AAD).
 * Klíč dodá volající (Android Keystore); tady je jen skládání a čtení, aby šlo hlídat testem.
 * Tvar se nesmí měnit – hráči by přišli o uložené klíče.
 */
object SealedData {
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun seal(key: SecretKey, aad: String, data: ByteArray): String {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key)       // IV si vybere šifra (Keystore jiný ani nedovolí)
        c.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val body = c.doFinal(data)
        return Base64.getEncoder().encodeToString(c.iv + body)
    }

    fun open(key: SecretKey, aad: String, text: String): ByteArray {
        val raw = Base64.getDecoder().decode(text)
        require(raw.size > IV_BYTES + TAG_BITS / 8) { "zašifrovaná data jsou moc krátká" }
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES))
        c.updateAAD(aad.toByteArray(Charsets.UTF_8))
        return c.doFinal(raw, IV_BYTES, raw.size - IV_BYTES)
    }
}
