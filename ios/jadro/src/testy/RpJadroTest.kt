// Vlastní spojení s PS5 v Kotlinu pro iPhone: velká čísla (náhrada BigInteger), klíč secp256k1, šifrování v čistém
// Kotlinu a stroj relace bez sítě. Stejné vektory jako pc/test/rp (Dil2Test) – tady na kompilátoru pro iPhone.
package cz.recaption.ios

import cz.recaption.core.rp.*
import java.math.BigInteger
import kotlin.test.*

class RpJadroTest {
    private fun h(s: String) = RpBytes.unhex(s)!!
    private fun hx(b: ByteArray) = RpBytes.hex(b)
    private val soft = RpSoftCrypto { n -> ByteArray(n) { (it * 37 + 11).toByte() } }

    @Test fun velka_cisla() {
        val a = BigInteger("123456789abcdef0123456789abcdef0fedcba9876543210", 16)
        val b = BigInteger("fedcba98765432100123456789", 16)
        assertEquals("1234567890123456789012345678901234567890", BigInteger("1234567890123456789012345678901234567890", 10).toString())
        assertEquals(a, a.multiply(b).divide(b))
        assertEquals(BigInteger.ZERO, a.multiply(b).mod(b))
        val r = a.mod(b)
        assertEquals(a, a.divide(b).multiply(b).add(r))
        assertTrue(r < b && r.signum() >= 0)
        // záporné mezivýsledky (Secp256k1: rozdíl před mod)
        assertEquals(BigInteger.valueOf(3), BigInteger.valueOf(-4).mod(BigInteger.valueOf(7)))
        assertEquals(BigInteger.valueOf(-5), BigInteger.valueOf(2).subtract(BigInteger.valueOf(7)))
        assertEquals("-ff", BigInteger("-255", 10).toString(16))
        assertEquals(BigInteger.valueOf(5), BigInteger.valueOf(3).modInverse(BigInteger.valueOf(7)))
        assertEquals(BigInteger.valueOf(445), BigInteger.valueOf(4).modPow(BigInteger.valueOf(13), BigInteger.valueOf(497)))
        assertEquals(BigInteger.valueOf(1000000), BigInteger.TEN.pow(6))
        assertEquals("00ff", hx(BigInteger.valueOf(255).toByteArray()))
        assertEquals("00", hx(BigInteger.ZERO.toByteArray()))
        assertEquals("ff01", hx(BigInteger.valueOf(-255).toByteArray()))
        assertEquals(BigInteger.valueOf(0x1234), BigInteger(1, h("1234")))
        // inverze velkým modulem (P křivky)
        val x = BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16)
        assertEquals(BigInteger.ONE, x.modInverse(Secp256k1.P).multiply(x).mod(Secp256k1.P))
    }

    @Test fun klic_secp256k1() {
        val d1 = ByteArray(32) { 0x11 }; val d2 = ByteArray(32) { 0x22 }
        val hk = h("0f0e0d0c0b0a09080706050403020100")
        val q1 = Secp256k1.publicKey(d1); val q2 = Secp256k1.publicKey(d2)
        assertEquals("044f355bdcb7cc0af728ef3cceb9615d90684bb5b2ca5f859ab0f0b704075871aa385b6b1b8ead809ca67454d9683fcf2ba03456d6fe2c4abe2b07f0fbdbb2f1c1", hx(q1))
        assertEquals("04466d7fcae563e5cb09a0d1870bb580344804617879a14949cf22285f1bae3f276728176c3c6431f8eeda4538dc37c865e2784f3a9e77d044f33e407797e1278a", hx(q2))
        assertEquals("77e0510d5042e2f5e9e59c977b81eeed590cf7d20c1c51da451a8eaa9fdc45ff", hx(Secp256k1.sharedSecret(d1, q2)))
        assertEquals("77e0510d5042e2f5e9e59c977b81eeed590cf7d20c1c51da451a8eaa9fdc45ff", hx(Secp256k1.sharedSecret(d2, q1)))
        assertEquals("bd95ecf97b9209ad7f1ef11b6c851fc8f71c624ae16ddca147b98091d218e3f5", hx(RpEcdh(soft, d1).signature(hk)))
        val one = ByteArray(31) + byteArrayOf(1)
        assertEquals("0479be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798483ada7726a3c4655da4fbfc0e1108a8fd17b448a68554199c47d08ffb10d4b8", hx(Secp256k1.publicKey(one)))
        val nm1 = Secp256k1.N.subtract(BigInteger.ONE).toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        val p = Secp256k1.publicKey(nm1)
        assertEquals(Secp256k1.P.subtract(Secp256k1.GY), BigInteger(1, p.copyOfRange(33, 65)))
        val bad = q2.copyOf(); bad[64] = (bad[64] + 1).toByte()
        assertFailsWith<IllegalArgumentException> { Secp256k1.sharedSecret(d1, bad) }
        val comp = byteArrayOf(if (q2[64].toInt() and 1 == 1) 3 else 2) + q2.copyOfRange(1, 33)
        assertEquals("77e0510d5042e2f5e9e59c977b81eeed590cf7d20c1c51da451a8eaa9fdc45ff", hx(Secp256k1.sharedSecret(d1, comp)))
    }

    @Test fun sifrovani() {
        assertEquals("69c4e0d86a7b0430d8cdb78070b4c55a", hx(soft.aesBlock(h("000102030405060708090a0b0c0d0e0f"), h("00112233445566778899aabbccddeeff"))))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hx(soft.sha256("abc".encodeToByteArray())))
        // RFC 4231, případ 2
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            hx(soft.hmacSha256("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray())))
        // NIST SP 800-38A F.3.13 (CFB128-AES128 šifrování, první dva bloky)
        val k = h("2b7e151628aed2a6abf7158809cf4f3c"); val iv = h("000102030405060708090a0b0c0d0e0f")
        val p = h("6bc1bee22e409f96e93d7e117393172aae2d8a571e03ac9c9eb76fac45af8e51")
        val c = soft.aesCfb(k, iv, p, true)
        assertEquals("3b3fd92eb72dad20333449f8e83cfb4ac8a64537a0b3a93fcde3cdad9f1ce58b", hx(c))
        assertEquals(hx(p), hx(soft.aesCfb(k, iv, c, false)))
    }

    /** Síť jen zapisuje, co stroj chce; odpovědi „konzole“ se podávají ručně. */
    private class Io : RpIo {
        val calls = ArrayList<String>()
        val sent = ArrayList<ByteArray>()
        override fun tcpOpen(id: Int, port: Int) { calls += "open $id $port" }
        override fun tcpSend(id: Int, data: ByteArray) { calls += "send $id"; sent += data }
        override fun tcpClose(id: Int) { calls += "close $id" }
        override fun udpOpen(port: Int): Boolean { calls += "udp $port"; return true }
        override fun udpSend(data: ByteArray): Boolean = true
        override fun udpClose() { calls += "udp close" }
    }

    @Test fun stroj_odmitnuti_zadosti() {
        val io = Io()
        val m = RpMachine(ByteArray(16), ByteArray(16), "192.168.1.5", RpVideoProfile.preset(RpResolution.P720), soft, io,
            object : RpMachine.Listener {
                override fun onConnected() {}
                override fun onLoginPinRequest(incorrect: Boolean) {}
                override fun onVideoFrame(frame: ByteArray, framesLost: Int, recovered: Boolean) = true
                override fun onEnd(end: RpEnd) { endHolder = end }
            }, {})
        m.start()
        assertEquals(listOf("open 1 9295"), io.calls)
        m.onTcpConnected(1)
        assertTrue(io.sent.single().decodeToString().startsWith("GET /sie/ps5/rp/sess/init HTTP/1.1"))
        m.onTcpData(1, "HTTP/1.1 403 Forbidden\r\nRP-Application-Reason: 80108b10\r\n".encodeToByteArray())
        assertNull(endHolder)
        m.onTcpData(1, "Content-Length: 0\r\n\r\n".encodeToByteArray())
        val end = endHolder
        assertEquals(4, end!!.reason.code)
        assertEquals(cz.recaption.core.Ps5.Refusal.IN_USE, cz.recaption.core.Ps5.refusalOf(end))
        assertTrue("close 1" in io.calls)
        assertEquals(RpMachineState.ENDED, m.state)
        m.stop()   // po konci nic
    }

    private var endHolder: RpEnd? = null
}
