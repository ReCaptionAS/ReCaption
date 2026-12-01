package cz.recaption.ios

import cz.recaption.core.RemoteSetup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Nastavení Android TV z iPhonu (NastaveniTv.kt) – stejný přenos jako telefon s Androidem v režimu Nastavuji TV. */
class NastaveniTvTest {
    @Test fun cilZeCtverecku() {
        assertEquals("192.168.1.40|8765|abc234|", NastaveniTvMost.cil("http://192.168.1.40:8765/p/abc234"))
        assertEquals("192.168.1.40|8765|abc234|", NastaveniTvMost.cil("http://192.168.1.40:8765/p/abc234/"))
        assertEquals("192.168.1.40|8765|abc234|Obývák", NastaveniTvMost.cil("recaption://tv?h=192.168.1.40&p=8765&k=abc234&n=Ob%C3%BDv%C3%A1k"))
        // jen domácí síť
        assertNull(NastaveniTvMost.cil("http://8.8.8.8:8765/p/abc234"))
        assertNull(NastaveniTvMost.cil("http://192.168.1.40:8765/jinde/abc234"))
        assertNull(NastaveniTvMost.cil("https://example.com"))
    }

    private fun tv(prefs: Map<String, Any?>) = NastaveniTvMost.nacti(RemoteSetup.snapshot("Obývák", prefs, hasDeeplKey = true, deeplOn = false, overlay = true))!!

    @Test fun snimekAZmena() {
        val n = tv(mapOf("text_size" to 22, "bold_text" to true))
        assertEquals("Obývák", n.jmeno)
        assertTrue(n.maKlicDeepl)
        assertEquals(1, n.pruh)
        val radky = n.radky("cs")
        val vel = radky.first { it.klic == "text_size" }
        assertEquals("22", vel.moznosti[vel.vybrano])
        assertEquals(1, radky.first { it.klic == "bold_text" }.vybrano)
        // změna jde do TV jako rozdíl, stejná hodnota nic neposílá
        val data = n.zvol("text_size", vel.moznosti.indexOf("30"))
        assertNotNull(data)
        assertEquals(mapOf<String, Any?>("text_size" to 30), RemoteSetup.decode(data))
        assertNull(n.zvol("text_size", vel.moznosti.indexOf("30")))
        assertEquals(mapOf<String, Any?>("bold_text" to false), RemoteSetup.decode(n.zvol("bold_text", 0)!!))
    }

    @Test fun vychoziHodnotyJakoAndroid() {
        val r = tv(emptyMap()).radky("cs")
        val op = r.first { it.klic == "opacity" }
        assertEquals("60 %", op.moznosti[op.vybrano])
        assertEquals(1, r.first { it.klic == "auto_zone" }.vybrano)
        assertEquals(1, r.first { it.klic == "fast_read" }.vybrano)
        val drz = r.first { it.klic == "hold_ms" }
        assertEquals("+1 s", drz.moznosti[drz.vybrano])
        // univerzální profil: jen šedý řádek, žádné volby textů hry
        assertEquals(-1, r.first { it.klic == "gp_only_subs" }.vybrano)
    }

    @Test fun polohaMeniRozlozeni() {
        val n = tv(emptyMap())
        val zmena = RemoteSetup.decode(n.zvol("poloha", 0)!!)!!
        assertTrue((zmena["layout"] as String).isNotEmpty())
        // přes titulky → nabídne se i „celé pole titulků“
        assertTrue(n.radky("cs").any { it.klic == "cover_all" })
    }

    @Test fun pozadavky() {
        assertTrue(NastaveniTvMost.teloStav().contains("op=stav"))
        assertNull(NastaveniTvMost.teloKod("1234"))
        assertTrue(NastaveniTvMost.teloKod("1234 5678")!!.contains("pin=12345678"))
        assertEquals("OK", NastaveniTvMost.odpoved(200, "OK"))
        assertEquals("UNREACHABLE", NastaveniTvMost.odpoved(0, null))
        assertEquals("Adam|ok|PS5-151|true", NastaveniTvMost.info("{\"acc\":\"Adam\",\"pair\":\"ok\",\"ps5\":\"PS5-151\",\"deepl\":true}"))
        assertEquals("-|idle||false", NastaveniTvMost.info("{\"acc\":null,\"pair\":\"idle\",\"ps5\":null,\"deepl\":false}"))
    }
}
