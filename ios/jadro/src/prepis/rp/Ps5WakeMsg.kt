// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Zpráva, která probudí PS5 z klidového režimu (díl 1, § 2). */
object Ps5WakeMsg {
    const val PORT = 9302

    fun build(credential: ULong): ByteArray {
        val text = "WAKEUP * HTTP/1.1\n" +
            "client-type:vr\n" +
            "auth-type:R\n" +
            "model:w\n" +
            "app-type:r\n" +
            "user-credential:$credential\n" +
            "device-discovery-protocol-version:00030010\n"
        return text.toByteArray(Charsets.US_ASCII) + byteArrayOf(0)
    }
}
