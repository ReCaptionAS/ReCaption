// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

import java.math.BigInteger

/** Křivka secp256k1 (parametry SEC 2) nad BigInteger – Android ani nové JDK ji nemají (díl 2, § 6). */
object Secp256k1 {
    val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    val GX = BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16)
    val GY = BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16)
    private val SEVEN = BigInteger.valueOf(7)

    /** Bod v Jacobiho souřadnicích (x = X/Z², y = Y/Z³); Z = 0 = nekonečno. */
    private class J(val x: BigInteger, val y: BigInteger, val z: BigInteger)
    private val INF = J(BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    private fun dbl(p: J): J {
        if (p.z.signum() == 0 || p.y.signum() == 0) return INF
        val ysq = p.y.multiply(p.y).mod(P)
        val s = BigInteger.valueOf(4).multiply(p.x).multiply(ysq).mod(P)
        val m = BigInteger.valueOf(3).multiply(p.x).multiply(p.x).mod(P)
        val nx = m.multiply(m).subtract(s.shiftLeft(1)).mod(P)
        val ny = m.multiply(s.subtract(nx)).subtract(BigInteger.valueOf(8).multiply(ysq).multiply(ysq)).mod(P)
        val nz = BigInteger.TWO.multiply(p.y).multiply(p.z).mod(P)
        return J(nx, ny, nz)
    }

    private fun add(p: J, q: J): J {
        if (p.z.signum() == 0) return q
        if (q.z.signum() == 0) return p
        val z1s = p.z.multiply(p.z).mod(P); val z2s = q.z.multiply(q.z).mod(P)
        val u1 = p.x.multiply(z2s).mod(P); val u2 = q.x.multiply(z1s).mod(P)
        val s1 = p.y.multiply(z2s).multiply(q.z).mod(P); val s2 = q.y.multiply(z1s).multiply(p.z).mod(P)
        if (u1 == u2) return if (s1 == s2) dbl(p) else INF
        val h = u2.subtract(u1).mod(P); val r = s2.subtract(s1).mod(P)
        val h2 = h.multiply(h).mod(P); val h3 = h2.multiply(h).mod(P)
        val u1h2 = u1.multiply(h2).mod(P)
        val nx = r.multiply(r).subtract(h3).subtract(u1h2.shiftLeft(1)).mod(P)
        val ny = r.multiply(u1h2.subtract(nx)).subtract(s1.multiply(h3)).mod(P)
        val nz = h.multiply(p.z).multiply(q.z).mod(P)
        return J(nx, ny, nz)
    }

    private fun mul(k: BigInteger, x: BigInteger, y: BigInteger): Pair<BigInteger, BigInteger>? {
        var r = INF
        val base = J(x, y, BigInteger.ONE)
        for (i in k.bitLength() - 1 downTo 0) {
            r = dbl(r)
            if (k.testBit(i)) r = add(r, base)
        }
        if (r.z.signum() == 0) return null
        val zi = r.z.modInverse(P)
        val zi2 = zi.multiply(zi).mod(P)
        return r.x.multiply(zi2).mod(P) to r.y.multiply(zi2).multiply(zi).mod(P)
    }

    private fun num(b: ByteArray): BigInteger = BigInteger(1, b)
    private fun bytes32(v: BigInteger): ByteArray {
        val b = v.toByteArray()
        return when {
            b.size == 32 -> b
            b.size > 32 -> b.copyOfRange(b.size - 32, b.size)
            else -> ByteArray(32 - b.size) + b
        }
    }

    fun isValidPrivate(priv32: ByteArray): Boolean {
        if (priv32.size != 32) return false
        val d = num(priv32)
        return d.signum() > 0 && d < N
    }

    /** 65 B, 04‖X‖Y. */
    fun publicKey(priv32: ByteArray): ByteArray {
        require(isValidPrivate(priv32)) { "neplatný soukromý klíč" }
        val (x, y) = mul(num(priv32), GX, GY)!!
        return byteArrayOf(4) + bytes32(x) + bytes32(y)
    }

    /** Bod z veřejného klíče (65 B nekomprimovaně, 33 B komprimovaně – O16); neplatný → null. */
    fun decodePoint(pub: ByteArray): Pair<BigInteger, BigInteger>? {
        if (pub.size == 65 && pub[0].toInt() == 4) {
            val x = num(pub.copyOfRange(1, 33)); val y = num(pub.copyOfRange(33, 65))
            if (x >= P || y >= P) return null
            if (y.multiply(y).mod(P) != x.pow(3).add(SEVEN).mod(P)) return null
            return x to y
        }
        if (pub.size == 33 && (pub[0].toInt() == 2 || pub[0].toInt() == 3)) {
            val x = num(pub.copyOfRange(1, 33))
            if (x >= P) return null
            val rhs = x.pow(3).add(SEVEN).mod(P)
            var y = rhs.modPow(P.add(BigInteger.ONE).shiftRight(2), P)
            if (y.multiply(y).mod(P) != rhs) return null
            if (y.testBit(0) != (pub[0].toInt() == 3)) y = P.subtract(y)
            return x to y
        }
        return null
    }

    /** 32 B X; výjimka při neplatném bodu nebo výsledku v nekonečnu. */
    fun sharedSecret(priv32: ByteArray, remotePub: ByteArray): ByteArray {
        require(isValidPrivate(priv32)) { "neplatný soukromý klíč" }
        val (x, y) = decodePoint(remotePub) ?: throw IllegalArgumentException("neplatný klíč konzole")
        val r = mul(num(priv32), x, y) ?: throw IllegalArgumentException("výsledek v nekonečnu")
        return bytes32(r.first)
    }
}

/** ECDH pro jednu relaci (díl 2, § 6). priv32 = null → náhodný platný klíč. */
class RpEcdh(private val crypto: RpCrypto, priv32: ByteArray? = null) {
    private val priv: ByteArray = priv32 ?: run {
        var d: ByteArray
        do { d = crypto.random(32) } while (!Secp256k1.isValidPrivate(d))
        d
    }
    val publicKey: ByteArray = Secp256k1.publicKey(priv)

    fun signature(handshakeKey: ByteArray): ByteArray = crypto.hmacSha256(handshakeKey, publicKey)

    fun secret(remotePub: ByteArray): ByteArray = Secp256k1.sharedSecret(priv, remotePub)

    /** Klíč a podpis z BANG → (lokální index 2, vzdálený index 3), null = chyba ECDH. Podpis se neověřuje. */
    fun streamKeys(remotePub: ByteArray, remoteSig: ByteArray, handshakeKey: ByteArray): Pair<RpStreamKey, RpStreamKey>? {
        if (remoteSig.isEmpty()) return null
        val s = try { secret(remotePub) } catch (_: Throwable) { return null }
        return RpStreamCipher(crypto, RpStreamCipher.LOCAL, handshakeKey, s) to
            RpStreamCipher(crypto, RpStreamCipher.REMOTE, handshakeKey, s)
    }

    /** Jen do záznamu: sedí podpis konzole jako HMAC(handshakeKey, klíč konzole)? */
    fun remoteSignatureMatches(remotePub: ByteArray, remoteSig: ByteArray, handshakeKey: ByteArray): Boolean =
        crypto.hmacSha256(handshakeKey, remotePub).contentEquals(remoteSig)
}
