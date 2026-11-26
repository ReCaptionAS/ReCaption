package cz.recaption.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Most pro Xbox z iPhonu (díl 8) – jen převody, logika samotná má testy z Androidu (XboxTest v ReCaption-data). */
class XboxIosTest {
    private val x = XboxIos

    @Test fun kodZarizeni() {
        val k = assertNotNull(x.kod("""{"user_code":"ABCD1234","device_code":"dc","verification_uri":"https://www.microsoft.com/link","interval":5,"expires_in":900}""", 1000))
        assertEquals("ABCD1234", k.uzivatelsky)
        assertEquals("microsoft.com/link", k.kratkaAdresa)
        assertEquals(5, k.intervalS)
        assertEquals(901_000L, k.platiDo)
        assertNull(x.kod("{}", 0))
        assertEquals(0, x.cekani("""{"error":"authorization_pending"}"""))
        assertEquals(1, x.cekani("""{"error":"slow_down"}"""))
        assertEquals(2, x.cekani("""{"error":"expired_token"}"""))
    }

    @Test fun obnovaNeodhlasujePriVypadkuSite() {
        assertEquals(2, x.obnova(0, ""))
        assertEquals(1, x.obnova(400, """{"error":"invalid_grant"}"""))
        assertEquals(0, x.obnova(200, """{"access_token":"a","expires_in":3600}"""))
    }

    @Test fun konzoleAPokus() {
        val l = assertNotNull(x.konzole("""{"results":[{"serverId":"F1","deviceName":"Obývák","powerState":"ConnectedStandby"},{"serverId":"F2","deviceName":"Pokoj","powerState":"On"}]}"""))
        assertEquals(listOf("Obývák", "Pokoj"), l.map { it.jmeno })
        assertEquals(listOf(false, true), l.map { it.zapnuta })
        assertEquals(0, x.pokus(l, "F9", false))
        assertEquals(1, x.pokus(l, "F1", false))
        assertEquals(2, x.pokus(l, "F1", true))
        assertEquals(3, x.pokus(l, "F2", true))
        assertEquals(4, x.pokus(l, "F2", false))
        assertEquals("xb_e_offline", x.textChyby("OFFLINE"))
        assertEquals("xb_e_network", x.textChyby("nesmysl"))
    }

    @Test fun opakovani() {
        val o = XboxIos.Opakovani()
        assertEquals(-1L, o.selhalo("AUTH", 0))
        assertEquals(20_000L, o.selhalo("OFFLINE", 0))
        assertTrue(o.selhalo("ICE", 0) > 0)
    }

    @Test fun zpravyAVazba() {
        assertEquals(15, x.metadataKlienta(1.0).size)
        val v = x.zpetnaVazba(1, 5000, 4990, 123)
        assertEquals(14 + 1 + 28, v.size)
        assertTrue(v.all { it in 0..255 })
        assertEquals(6, x.zpravyNastaveni("i", List(8) { "id$it" }).size)
        val z = assertNotNull(x.zprava("""{"type":"TransactionStart","id":"7","target":"/streaming/x","cv":"1"}"""))
        assertNotNull(z.odpoved)
        assertTrue(!z.konec && !z.hotovo)
        assertTrue(assertNotNull(x.zprava("""{"type":"HandshakeAck","id":"1"}""")).hotovo)
        assertTrue(assertNotNull(x.zprava("""{"type":"Message","id":"2","target":"/streaming/serverInitiatedDisconnect"}""")).konec)
        assertEquals(4, x.kanaly.size)
        assertEquals(1, x.stavRelace("""{"state":"ReadyToConnect"}""").krok)
        assertEquals(2, x.stavRelace("""{"state":"Provisioned"}""").krok)
    }
}
