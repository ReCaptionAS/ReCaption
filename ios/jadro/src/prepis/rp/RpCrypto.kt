// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Kryptografické primitivy, které core potřebuje. JVM implementace v app (javax.crypto). */
interface RpCrypto {
    /** AES-128, jeden blok 16 B, šifrování (ECB bez paddingu). */
    fun aesBlock(key: ByteArray, block16: ByteArray): ByteArray
    /** AES-128 ECB nad více bloky najednou (délka násobek 16) – pro proud klíče po dávkách (místní spec díl 2 § 7.3). */
    fun aesEcb(key: ByteArray, blocks: ByteArray): ByteArray {
        val out = ByteArray(blocks.size)
        var i = 0
        while (i < blocks.size) { System.arraycopy(aesBlock(key, blocks.copyOfRange(i, i + 16)), 0, out, i, 16); i += 16 }
        return out
    }
    /** AES-128-CFB128 (plný blokový zpětný vazbový režim, segment 128 bitů), bez paddingu, délka libovolná. */
    fun aesCfb(key: ByteArray, iv: ByteArray, data: ByteArray, encrypt: Boolean): ByteArray
    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray
    fun sha256(data: ByteArray): ByteArray
    /** Kryptograficky bezpečná náhoda. */
    fun random(n: Int): ByteArray
}

/** Drobné pomůcky pro bajty (hex, big-endian). */
object RpBytes {
    fun hex(b: ByteArray): String = buildString(b.size * 2) {
        for (x in b) { val v = x.toInt() and 0xFF; append("0123456789abcdef"[v shr 4]); append("0123456789abcdef"[v and 15]) }
    }

    /** Hex → bajty; lichá délka nebo jiný znak → null. Mezery a konce řádků se přeskočí. */
    fun unhex(s: String): ByteArray? {
        val t = s.filter { !it.isWhitespace() }
        if (t.length % 2 != 0) return null
        val out = ByteArray(t.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(t[2 * i], 16); val lo = Character.digit(t[2 * i + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    fun be64(v: Long): ByteArray = ByteArray(8) { ((v ushr (56 - 8 * it)) and 0xFF).toByte() }
    fun be32(v: Int): ByteArray = ByteArray(4) { ((v ushr (24 - 8 * it)) and 0xFF).toByte() }
    fun be16(v: Int): ByteArray = byteArrayOf(((v ushr 8) and 0xFF).toByte(), (v and 0xFF).toByte())

    fun u8(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF
    fun u16(b: ByteArray, i: Int): Int = (u8(b, i) shl 8) or u8(b, i + 1)
    fun u32(b: ByteArray, i: Int): Long = (u16(b, i).toLong() shl 16) or u16(b, i + 2).toLong()
    fun put16(b: ByteArray, i: Int, v: Int) { b[i] = (v ushr 8).toByte(); b[i + 1] = v.toByte() }
    fun put32(b: ByteArray, i: Int, v: Long) { for (k in 0 until 4) b[i + k] = (v ushr (24 - 8 * k)).toByte() }
}
