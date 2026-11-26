package cz.recaption.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LgPomocTest {
    @Test fun kamerouKodPs5PoDvouCtenich() {
        val h = KameraHlasovani()
        assertEquals("", h.kodPs5(listOf("Propojit zařízení", "1234 5678")))
        assertEquals("12345678", h.kodPs5(listOf("1234 5678")))
    }

    @Test fun kamerouTvLg() {
        val h = KameraHlasovani()
        val obrazovka = listOf("Dev Mode Status ON", "Key Server ON", "Passphrase: A1B2C3", "IP 192.168.1.20")
        h.lg(obrazovka)
        val r = h.lg(obrazovka)
        assertEquals("192.168.1.20", r.ip)
        assertEquals("A1B2C3", r.passphrase)
    }

    @Test fun krokyPripravy() {
        assertEquals("find_tv", LgPomoc.krok(false, false, false, false, ""))
        assertEquals("dev_mode", LgPomoc.krok(true, false, false, false, ""))
        assertEquals("key_server", LgPomoc.krok(true, true, false, false, ""))
        assertEquals("passphrase", LgPomoc.krok(true, true, true, false, "12"))
        assertEquals("ready", LgPomoc.krok(true, true, true, false, "a1b2c3"))
        assertEquals("ready", LgPomoc.krok(true, true, false, true, ""))
        assertEquals(listOf("find_tv", "dev_mode", "key_server", "passphrase", "ready"), LgPomoc.kroky())
    }

    @Test fun rezimLg() {
        assertEquals(3 * 3600 + 5 * 60 + 7L, LgPomoc.zbyva("{\"result\":\"success\",\"errorMsg\":\"003:05:07\"}", 1_000))
        assertEquals(-1L, LgPomoc.zbyva("nesmysl", 1_000))
        assertEquals(100L, LgPomoc.zbyvaTed(110, 1_000, 11_000))
        assertEquals(-1L, LgPomoc.zbyvaTed(110, 1_000, 1_000 + 2 * 86_400_000L))
        assertTrue(LgPomoc.brzyVyprsi(3600))
        assertTrue(LgPomoc.prodlouzeno("{\"result\":\"success\",\"errorCode\":\"200\"}"))
        assertEquals("", LgPomoc.klicRelace("x"))
    }

    @Test fun samsungZRestApi() {
        val odpoved = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n\r\n" +
            "{\"device\":{\"developerMode\":\"0\",\"developerIP\":\"\",\"modelName\":\"QE55Q80\"}}"
        val s = LgPomoc.samsung(odpoved, false)
        assertEquals("QE55Q80", s?.nazev)
        assertEquals("sa_dm_off", s?.stavKlic)
        assertNull(LgPomoc.samsung("HTTP/1.1 404 Not Found\r\n\r\n", false))
    }

    @Test fun verze() {
        assertTrue(LgPomoc.porovnat("1.5.44", "1.5.45") < 0)
        assertEquals(0, LgPomoc.porovnat("1.5.45", "1.5.45"))
    }
}
