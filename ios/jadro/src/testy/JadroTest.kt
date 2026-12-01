package cz.recaption.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JadroTest {
    @Test fun textyAJazyky() {
        assertEquals("Domů", ReCaptionJadro.text("cs", "m_home"))
        assertEquals("Home", ReCaptionJadro.text("en", "m_home"))
        assertEquals("Home", ReCaptionJadro.text("ja", "m_home"))
        assertEquals("de", ReCaptionJadro.uiLang(listOf("de-DE", "cs-CZ")))
        assertEquals("sk", ReCaptionJadro.uiLang(listOf("ja-JP", "sk")))
        assertEquals("en", ReCaptionJadro.uiLang(listOf("ja-JP")))
        // jazyků aplikace přibývá (1.00-rc11: 37) – jen že jsou tam aspoň ty původní
        val l = ReCaptionJadro.languages().map { it.substringBefore("|") }
        assertTrue(l.size >= 10 && "cs" in l && "en" in l, l.toString())
        // jazyk překladu nemá angličtinu (Lang.targets)
        val cile = ReCaptionJadro.targetLanguages().map { it.substringBefore("|") }
        assertTrue("cs" in cile && "en" !in cile, cile.toString())
    }

    @Test fun ps5AuthCodeZUrl() {
        assertEquals("abc123", ReCaptionJadro.ps5AuthCode("https://remoteplay.dl.playstation.net/remoteplay/redirect?code=abc123&state=x"))
    }

    @Test fun ps5AuthCodeNic() {
        assertEquals(null, ReCaptionJadro.ps5AuthCode("nic tu není"))
    }

    @Test fun ps5Token() {
        // accessTokenFrom chce aspoň 8 znaků (core/Ps5.kt) – "tok" bylo moc krátké, test byl špatně, ne kód
        assertEquals("tok12345", ReCaptionJadro.ps5AccessToken("{\"access_token\":\"tok12345\",\"expires_in\":3600}"))
    }

    @Test fun ps5UcetId() {
        val b64 = ReCaptionJadro.ps5AccountId("{\"user_id\":\"1234567890\"}")
        assertTrue(b64 != null && b64.isNotEmpty(), b64.toString())
    }

    @Test fun ps5UcetJmeno() {
        assertEquals("Hrac123", ReCaptionJadro.ps5AccountName("{\"online_id\":\"Hrac123\"}"))
    }

    @Test fun ps5UcetJmenoPrazdne() {
        assertEquals("", ReCaptionJadro.ps5AccountName("{}"))
    }

    @Test fun ps5Adresa() {
        assertTrue(ReCaptionJadro.ps5ValidHost("192.168.1.23"))
        assertTrue(!ReCaptionJadro.ps5ValidHost(""))
        assertEquals(12345678, ReCaptionJadro.ps5ParsePin("1234 5678"))
        assertEquals(-1, ReCaptionJadro.ps5ParsePin("123"))
    }

    @Test fun deepl() {
        assertEquals("abc-123", ReCaptionJadro.deeplCleanKey(" DeepL-Auth-Key abc-123 "))
        assertTrue(ReCaptionJadro.deeplKeyValid("12345678-1234-1234-1234-123456789012:fx"))
        assertTrue(!ReCaptionJadro.deeplKeyValid("krátce"))
        assertTrue(ReCaptionJadro.deeplTranslateUrl("12345678-1234-1234-1234-123456789012:fx").contains("api-free.deepl.com"))
        assertEquals("CS", ReCaptionJadro.deeplTarget("cs"))
        assertEquals(null, ReCaptionJadro.deeplTarget("neznamy"))
        val telo = ReCaptionJadro.deeplRequestJson("Hello", "CS")
        assertTrue(telo.contains("\"target_lang\":\"CS\"") && telo.contains("Hello"), telo)
        assertEquals("Ahoj", ReCaptionJadro.deeplParseTranslation("{\"translations\":[{\"text\":\"Ahoj\"}]}"))
    }

    @Test fun titulkovac() {
        val t = Titulkovac()
        // obraz z PS5 je čistý → ukáže se hned po prvním přečtení (fastComplete)
        assertEquals("Hello there.", t.precti("Hello there."))
        // stejný text znovu = beze změny (ne nový Show, ne Hide)
        assertEquals(null, t.precti("Hello there."))
        // schování až po hideAfterEmpty (3) prázdných čteních za sebou
        assertEquals(null, t.precti(""))
        assertEquals(null, t.precti(""))
        assertEquals("", t.precti(""))
    }

    private val konfigHry = "{\"format\":1,\"url\":\"https://x.example\",\"maxMB\":45}"
    private fun getHry(seznam: String?): (String, Int) -> String? = { url, _ ->
        when {
            url.endsWith("hlaseni.json") -> konfigHry
            url.endsWith("/v1/hry/verze") -> "5"
            url.endsWith("/v1/hry/profily") -> seznam
            else -> null
        }
    }
    // prázdné "hry":[] by GameListJson.parse schválně odmítlo jako neplatné ("prazdny") – aspoň jedna hra
    private val popisHry = "{\"format\":1,\"verze\":5,\"minAppVerze\":1,\"hry\":[{\"id\":\"a\",\"nazev\":\"A\"}]}"

    @Test fun seznamHerStahneNovy() {
        val r = GameListBridge.stahnout(0, 999, getHry(popisHry))
        assertTrue(r.text != null, r.detail)
        assertEquals(5, GameListBridge.verze())
        assertEquals(1, GameListBridge.pocetHer())
        assertEquals(listOf("a|A"), GameListBridge.games())
    }

    @Test fun seznamHerUzAktualni() {
        // aktuální verze (5) je stejná jako ta na serveru → žádný text k uložení
        val r = GameListBridge.stahnout(5, 999, getHry(popisHry))
        assertEquals(null, r.text)
    }

    @Test fun seznamHerNactiUlozeny() {
        GameListBridge.nactiUlozeny("{\"format\":1,\"verze\":7,\"minAppVerze\":1,\"hry\":[{\"id\":\"b\",\"nazev\":\"B\"}]}", 999)
        assertEquals(7, GameListBridge.verze())
    }

    // snímek 1920 × 1080, oblast čtení = spodní třetina (360 px), písmo ~40 px
    @Test fun skladaniDvouRadku() {
        val radky = listOf(
            RadekObrazu("leave before dark.", 700, 245, 1220, 285),
            RadekObrazu("MAREK: I told you we should", 600, 200, 1320, 240),
            RadekObrazu("Ammo 30", 20, 300, 200, 330),   // údaj v rohu – ne titulek
        )
        assertEquals("MAREK: I told you we should leave before dark.", Skladani.titulek(radky, 1920, 1080, ""))
    }

    @Test fun skladaniDvouMluvcich() {
        val radky = listOf(
            RadekObrazu("MAREK: Where are you going?", 620, 200, 1300, 240),
            RadekObrazu("NINA: Home.", 820, 245, 1100, 285),
        )
        assertEquals("MAREK: Where are you going?\nNINA: Home.", Skladani.titulek(radky, 1920, 1080, ""))
    }

    // Apple Vision vrací barevné jméno mluvčího jako samostatný kus vedle repliky na stejném řádku (sběr replik iPhonu
    // 29. 11.–1. 12. 2026: z 1471 replik GTA VI jen 20 se jménem) – kusy jednoho řádku se spojí, jméno zůstane
    @Test fun skladaniJmenoZvlastVision() {
        val radky = listOf(
            RadekObrazu("Lucia:", 780, 200, 900, 240),
            RadekObrazu("Shit. Hope you're ok.", 912, 201, 1140, 241),
        )
        assertEquals("Lucia: Shit. Hope you're ok.", Skladani.titulek(radky, 1920, 1080, ""))
        val dva = listOf(
            RadekObrazu("MAREK:", 560, 200, 700, 240),
            RadekObrazu("I told you we should", 712, 200, 1360, 240),
            RadekObrazu("leave before dark.", 700, 245, 1220, 285),
        )
        assertEquals("MAREK: I told you we should leave before dark.", Skladani.titulek(dva, 1920, 1080, ""))
        // daleko od sebe na stejné výšce (údaj v rohu) se nespojí
        val roh = listOf(RadekObrazu("Ammo 30", 20, 200, 200, 240), RadekObrazu("Okay.", 900, 200, 1020, 240))
        assertEquals("Okay.", Skladani.titulek(roh, 1920, 1080, ""))
    }

    @Test fun pametPrekladu() {
        val p = PametPrekladu()
        p.uloz("Hey,  Cal!", "Ahoj, Cale!")
        p.uloz("Nothing", "")
        assertEquals("Ahoj, Cale!", p.najdi(" Hey, Cal! "))
        assertEquals(null, p.najdi("Nothing"))
        assertEquals(1, p.zmen())
        val q = PametPrekladu()
        q.nacti(p.vypis())
        assertEquals(0, p.zmen())
        assertEquals("Ahoj, Cale!", q.najdi("Hey, Cal!"))
        assertEquals(1, q.pocet())
    }

    @Test fun skladaniJenRoh() {
        assertEquals("", Skladani.titulek(listOf(RadekObrazu("Ammo 30", 20, 300, 200, 330)), 1920, 1080, ""))
        assertEquals("", Skladani.titulek(emptyList(), 1920, 1080, ""))
    }

    @Test fun polohaTitulku() {
        val radky = listOf(
            RadekObrazu("MAREK: I told you we should", 600, 200, 1320, 240),
            RadekObrazu("leave before dark.", 700, 245, 1220, 285),
        )
        val t = Skladani.slozit(radky, 1920, 1080, 720, "", -1f)
        assertEquals("MAREK: I told you we should leave before dark.", t.text)
        assertTrue(kotlin.math.abs(t.nahore - 920f / 1080f) < 0.001f && kotlin.math.abs(t.dole - 1005f / 1080f) < 0.001f, "${t.nahore} ${t.dole}")
        assertTrue(kotlin.math.abs(t.vlevo - 600f / 1920f) < 0.001f && kotlin.math.abs(t.vpravo - 1320f / 1920f) < 0.001f, "${t.vlevo} ${t.vpravo}")
        assertEquals(-1f, Skladani.slozit(emptyList(), 1920, 1080, 720, "", -1f).nahore)
    }

    @Test fun vzhledTv() {
        val n = VzhledTv.nastaveni(60, 14, "tesne", false, 1, true, 0, 0)
        assertTrue(n.startsWith("{\"typ\":\"nastaveni\"") && n.contains("\"poloha\":\"tesne\"") && n.contains("\"podleHry\":false"), n)
        val z = VzhledTv.zmena("{\"typ\":\"zmen\",\"klic\":\"pruhlednost\",\"hodnota\":80}")
        assertTrue(z != null && z.klic == "pruhlednost" && z.cislo == 80)
        assertEquals("nahore", VzhledTv.zmena("{\"typ\":\"zmen\",\"klic\":\"poloha\",\"hodnota\":\"nahore\"}")?.text)
        assertEquals(1, VzhledTv.zmena("{\"typ\":\"zmen\",\"klic\":\"original\",\"hodnota\":true}")?.cislo)
        // nepovolená hodnota, „podle hry“ a jiné zprávy se neberou
        assertEquals(null, VzhledTv.zmena("{\"typ\":\"zmen\",\"klic\":\"pruhlednost\",\"hodnota\":55}"))
        // velikost 0 = podle hry: přijme se a TV dostane podleHry
        assertEquals(0, VzhledTv.zmena("{\"typ\":\"zmen\",\"klic\":\"velikost\",\"hodnota\":0}")?.cislo)
        assertTrue(VzhledTv.nastaveni(60, 0, "tesne", false, 1, true, 0, 0).contains("\"podleHry\":true"))
        // písmo podle anglického titulku: 4 % výšky obrazu → kolem 43 px na obrazovce 1080
        val vh = VzhledTv.vzhled(60, 0, "tesne", 1, 0, 0, SlozenyTitulek("x", 0.85f, 0.9f, 0.3f, 0.7f, vyskaPisma = 0.04f), null)
        assertTrue(vh.contains("\"pismo\":42") || vh.contains("\"pismo\":43"), vh)
        assertEquals(null, VzhledTv.zmena("{\"typ\":\"pripojeno\"}"))
        val t = SlozenyTitulek("x", 0.85f, 0.93f, 0.3f, 0.7f)
        val v = VzhledTv.vzhled(60, 14, "pres", 1, 0, 0, t, "Hello.")
        assertTrue(v.contains("\"poloha\":\"pres\"") && v.contains("\"text\":[0.8500,0.9300,0.3000,0.7000]") && v.contains("\"original\":\"Hello.\""), v)
        assertTrue(VzhledTv.vzhled(60, 14, "tesne", 1, 0, 0, null, null).contains("\"poloha\":\"tesne\""))
    }

    @Test fun hlaseni() {
        assertEquals(0x352441C2L, HlaseniIos.crc32("abc".encodeToByteArray()))
        val z = HlaseniIos.zipBajty(listOf("a.txt" to "ahoj".encodeToByteArray(), "b.json" to "{}".encodeToByteArray()))
        // začátek ZIPu a konec centrálního adresáře se dvěma soubory
        assertEquals(listOf<Byte>(0x50, 0x4B, 0x03, 0x04), z.take(4))
        val eocd = z.size - 22
        assertEquals(listOf<Byte>(0x50, 0x4B, 0x05, 0x06), z.toList().subList(eocd, eocd + 4))
        assertEquals(2, z[eocd + 10].toInt())
        assertTrue(HlaseniIos.zip("x", "{}").isNotEmpty())
        assertEquals("https://schranka.example/v1/nahrat",
            HlaseniIos.adresa("{\"format\":1,\"url\":\"https://schranka.example\",\"maxMB\":45}"))
        assertEquals(null, HlaseniIos.adresa("{\"format\":1,\"url\":\"\"}"))
        assertEquals("K7M2-QX9P", HlaseniIos.odpoved(200, "{\"kod\":\"K7M2QX9P\",\"platnost_dni\":30}"))
        assertEquals("!snd_e_busy", HlaseniIos.odpoved(429, ""))
        // uložená tajná hodnota se v hlášení nesmí objevit
        assertTrue(!HlaseniIos.ocistit("klic=tajnaHodnota123 ok", listOf("tajnaHodnota123")).contains("tajnaHodnota123"))
        assertTrue(HlaseniIos.info("", "0.1", "151", "2026-11-25", "iPhone15,2", "26.1", "", "cs", "cs", "webos", "1.5.50", "")
            .contains("\"typTv\": \"ios\""))
        // popis od testera: ořízlý, první řádek hlášení a pole popis v info.json
        assertEquals("", HlaseniIos.popis("   ", emptyList()))
        assertEquals(1000, HlaseniIos.popis("x".repeat(1500), emptyList()).length)
        assertEquals("Popis od testera: Nejde obraz\n\nzbytek", HlaseniIos.text("Nejde obraz", "zbytek"))
        assertEquals("zbytek", HlaseniIos.text("", "zbytek"))
        assertTrue(HlaseniIos.info("Nejde obraz", "0.1", "1", "", "", "", "", "cs", "cs", "", "", "titulky").contains("\"popis\": \"Nejde obraz\""))
    }

    @Test fun sberReplik() {
        val s = SberReplik()
        // bez hry (univerzální profil) se nesbírá
        assertTrue(!s.pridatTitulek("", "MAREK: Hi there.", 0))
        assertTrue(s.pridatTitulek("t", "MAREK: Hi there.", 0))
        assertTrue(s.pridatTitulek("t", "MAREK: Hi there.", 1000))            // stejná replika = počet 2
        assertTrue(s.pridatUkol("t", "Drive to the harbor.", 2000))
        assertEquals(2, s.pocet)
        assertEquals(3, s.kOdeslani)
        assertTrue(s.zmeneno)
        val ulozeno = s.ulozit()
        assertTrue(!s.zmeneno)
        // bez serveru s vlastními mezemi nejvýš 1× denně, s ním hned po dni nebo 150 čteních
        assertTrue(!s.casOdeslat(0, 0, 3000, false))
        assertTrue(s.casOdeslat(0, 0, 25L * 3_600_000L, true))
        val zip = s.pripravit("0.1", "5019")
        assertTrue(zip != null && zip.isNotEmpty())
        s.odeslano()
        assertEquals(0, s.kOdeslani)
        assertEquals(null, s.pripravit("0.1", "5019"))
        // načtení uloženého souboru vrátí stejné texty
        val s2 = SberReplik(); s2.nacist(ulozeno)
        assertEquals(2, s2.pocet)
        s2.smazat(); assertEquals(0, s2.pocet)
        assertEquals(true, HlaseniIos.serverUmiRepliky("{\"repliky\":true}"))
        assertEquals(false, HlaseniIos.serverUmiRepliky("{\"ok\":true}"))
        assertEquals("https://schranka.example", HlaseniIos.schranka("{\"format\":1,\"url\":\"https://schranka.example\",\"maxMB\":45}"))
    }

    @Test fun oblastCteni() {
        val o = OblastCteni()
        // na začátku spodní třetina
        assertTrue(kotlin.math.abs(o.nahore - 0.66f) < 0.001f && o.dole == 1f && !o.nalezeno)
        // dva titulky dole ve stejné výšce → užší pás od nich ke spodnímu okraji
        assertTrue(!o.titulek(0.85f, 0.90f, 1000))
        assertTrue(o.titulek(0.86f, 0.91f, 2000))
        assertTrue(o.nalezeno && o.nahore > 0.7f, "${o.nahore}")
        // text uprostřed obrazovky oblast nezúží
        assertTrue(!o.titulek(0.40f, 0.45f, 3000))
        // po 2 minutách bez titulku znovu celá spodní třetina
        assertTrue(o.tik(3000 + 121_000))
        assertTrue(!o.nalezeno)
        // složený titulek nese horní hranu oblasti (poloha „nad oblastí čtení“ v TV)
        val t = Skladani.slozit(listOf(RadekObrazu("Hello there.", 700, 100, 1220, 140)), 1920, 1080, 810, "", -1f)
        assertTrue(kotlin.math.abs(t.cteniNahore - 0.75f) < 0.001f, "${t.cteniNahore}")
    }

    @Test fun odhadHry() {
        // vymyšlená hra se třemi jmény, která nemá nikdo jiný
        GameListBridge.nactiUlozeny("{\"format\":1,\"verze\":11,\"minAppVerze\":1,\"hry\":[{\"id\":\"v\",\"nazev\":\"Vymyslena\",\"jmena\":[\"Zorvath\",\"Quellin\",\"Brandoth\"]}]}", 999)
        try {
            val o = OdhadHry()
            o.text("ZORVATH: Where is Quellin?")
            assertEquals(null, o.hra())                // zatím dvě jména
            o.text("Brandoth is waiting.")
            assertEquals("v|Vymyslena", o.hra())
        } finally { cz.recaption.core.GameProfiles.use(null) }
    }

    // vymyšlená hra s polem tipu vlevo nahoře (místo tipu jen z profilu, od 1. 12. 2026)
    private val hraTip = "{\"format\":1,\"verze\":11,\"minAppVerze\":1,\"hry\":[{\"id\":\"x\",\"nazev\":\"X\",\"jmena\":[\"Marek\"]," +
        "\"oblasti\":{\"tip\":{\"pole\":[0.0,0.03,0.34,0.55],\"textVlevoDo\":0.1,\"prekladVpravoDo\":0.36,\"podDo\":0.74}}}]}"

    @Test fun tipyHry() {
        GameListBridge.nactiUlozeny(hraTip, 999)
        try { tipyHryX() } finally { cz.recaption.core.GameProfiles.use(null) }
    }

    private fun tipyHryX() {
        val t = TipyHry("x")
        // box tipu vlevo nahoře (1920 × 1080): řádky u levého okraje, písmo ~2,5 % výšky, rozestup ~2,9 %
        val radky = listOf(
            RadekObrazu("Tip: press the button to", 50, 292, 420, 319),
            RadekObrazu("open the phone and call", 50, 323, 410, 350),
            RadekObrazu("your friend.", 50, 354, 230, 381),
        )
        assertEquals(null, t.precti(radky, 1920, 1080))            // napoprvé jen poznamenat
        val en = t.precti(radky, 1920, 1080)                        // podruhé ukázat
        assertTrue(en != null && en.startsWith("Tip: press the button to open the phone"), "$en")
        val z = t.zprava("Tip: stiskem tlačítka otevřít telefon a zavolat příteli.")
        assertTrue(z.startsWith("{\"typ\":\"menupopis\",\"nadpis\":\"\",\"text\":\"Tip: stiskem") && z.contains("\"misto\":[0.") &&
            z.contains("\"pozadi\":40"), z)
        // tip zmizel: po dvou čteních bez něj schovat
        assertEquals(null, t.precti(emptyList(), 1920, 1080))
        assertEquals("", t.precti(emptyList(), 1920, 1080))
        assertEquals("{\"typ\":\"menupopis\",\"text\":\"\"}", t.schovat())
        assertTrue(TipyVolba.vychozi("gta6") && !TipyVolba.vychozi("x") && !TipyVolba.maTipy(""))
    }

    @Test fun frontaTitulku() {
        val f = FrontaTitulku(1000)
        assertTrue(f.vloz("Ahoj.", "Hi.", 0))
        assertTrue(!f.vloz("Jak se máš?", "How are you?", 300))   // první ještě nebyl vidět 1 s → čeká
        assertEquals(700L, f.zaKolik(300))
        assertEquals(null, f.dalsi(500))
        assertEquals("SJak se máš?" + FrontaVolby.SEP + "How are you?", f.dalsi(1000))
        f.schovatV(2500)
        assertEquals(null, f.dalsi(2000))
        assertEquals("H", f.dalsi(2500))
        val bez = FrontaTitulku(0)
        assertTrue(bez.vloz("A", "a", 0) && bez.vloz("B", "b", 10))
    }

    @Test fun stalyPreklad() {
        val s = StalyPreklad()
        assertEquals("Kde jsi?", s.ustal("Where are you?", "Kde jsi?", 0))
        // tatáž replika přečtená trochu jinak → v TV zůstane první překlad
        assertEquals("Kde jsi?", s.ustal("Where are you ?", "Kdepak jsi?", 500))
        // jiný počet částí → beze změny
        assertEquals("A\nB", s.ustal("One line", "A\nB", 900))
    }

    @Test fun menuHry() {
        // veřejné repo nemá data her – jen že bez profilu menu nic nedělá a volby sedí s Androidem
        val m = MenuHry("")
        assertTrue(!m.zapnuto && !m.otevrene)
        assertEquals(0, m.precti(listOf(RadekMenu("MAP", 10, 10, 50, 20, 200, emptyList())), 1920, 1080, 0))
        assertEquals(MenuVolba.SKRYT, m.zprava("cs", emptyList(), emptyList()))
        assertTrue(m.kPrekladu("cs").isEmpty())
        assertTrue(m.vzorky().isEmpty() && !m.rychle(listOf(200), 0) && !m.mizi(0))
        assertTrue(m.brana().isEmpty() && m.hlidat().isEmpty() && !m.znakMenu(emptyList(), 0))
        assertEquals(MenuVolba.POPIS_SKRYT, m.zpravaPopis("cs", emptyList(), emptyList(), 14))
        assertTrue(MenuVolba.vychozi("gta6") && !MenuVolba.vychozi("jina"))
        assertEquals(2, MenuVolba.pod(100, 120).size)
    }

    @Test fun telefonHry() {
        // bez profilu hry (veřejné repo nemá data her) telefon nic nečte; volby sedí s Androidem
        val t = TelefonHry("")
        assertTrue(!t.zapnuto && !t.ukazany)
        assertEquals(0, t.oblast(0).size)   // místo telefonu jen z profilu hry (od 1. 12. 2026)
        assertEquals(0, t.precti(listOf(RadekTelefonu("Hi", 10, 10, 50, 20, 0f, IntArray(4))), 1920, 1080, 0))
        assertEquals(TelefonVolba.SKRYT, t.zprava("cs", emptyList(), emptyList()))
        assertTrue(!t.chceBarvy && t.ramecky().isEmpty() && t.telefonBox().isEmpty() && t.prahModre > 0)
        assertTrue(t.obrazkyKVyrezu().isEmpty())
        assertTrue(t.profilOblast().isEmpty() && t.sledovaniOblast().isEmpty() && !t.krok(listOf(1), listOf(1)) && t.posunutaZprava() == "")
        assertTrue(TelefonVolba.vychozi("gta6") && !TelefonVolba.vychozi("jina"))
    }

    @Test fun odmitnutiPs5() {
        assertEquals("", ReCaptionJadro.ps5Odmitnuti(""))
        assertTrue(ReCaptionJadro.ps5JineZarizeni("Remote Play is already in use by another device"))
    }

    @Test fun barvyJmenZObrazu() {
        assertEquals("NINA", BarvyJmenZObrazu.jmenoKMereni("NINA: Hi.", "NINA: Hi.", 100000))
        assertEquals("", BarvyJmenZObrazu.jmenoKMereni("NINA: Hi.", "NINA: Hi.", 101000))   // znovu až za 3 s
        assertEquals("", BarvyJmenZObrazu.jmenoKMereni("Hi there.", "Hi there.", 200000))
        assertEquals(4, BarvyJmenZObrazu.oblast("NINA: Hi there.", "NINA", 100, 500, 900, 540).size)
    }

    @Test fun krytiPresTitulky() {
        val t = SlozenyTitulek("Hi.", 0.80f, 0.84f, 0.40f, 0.60f)
        VzhledTv.skryto(0)
        val v = VzhledTv.vzhledKryt(60, 14, "pres", 1, 0, 0, t, null, false, 0)
        assertTrue(v.contains("pres") && !v.contains("kryt"), v)
        val vse = VzhledTv.vzhledKryt(60, 14, "pres", 1, 0, 0, t, null, true, 100)
        assertTrue(vse.contains("\"kryt\":true"), vse)
    }

    @Test fun upozorneniSms() {
        val u = UpozorneniHry()
        // hra bez upozornění v profilu (oblast jen z profilu, od 1. 12. 2026): nic se nečte
        assertEquals(0, u.oblast("").size)
        assertEquals(0, u.precti(emptyList(), 1920, 1080, ""))
        assertEquals(UpozorneniVolba.SKRYT, u.zprava("Ahoj"))
    }

    @Test fun kategorieHlaseni() {
        assertTrue(HlaseniIos.kategorie.containsAll(listOf("titulky", "menu", "telefon")))
        assertEquals("titulky,menu", HlaseniIos.kategorieText(listOf("menu", "titulky", "nesmysl")))
        assertEquals("", HlaseniIos.kategorieText(emptyList()))
    }

    @Test fun lgBalicekSedi() {
        val control = "Package: cz.recaption.tv\nVersion: 1.5.50\nArchitecture: all"
        val info = "{\"id\":\"cz.recaption.tv\",\"version\":\"1.5.50\"}"
        assertTrue(LgTv.balicekSedi(control, info, "1.5.50"))
        assertTrue(!LgTv.balicekSedi(control, info, "1.5.51"))   // tv-verze.txt už novější, balíček ještě starý
        assertTrue(!LgTv.balicekSedi(control.replace("cz.recaption.tv", "jina.app"), info, "1.5.50"))
    }

    @Test fun podpora() {
        assertTrue(ReCaptionJadro.podporaAdresa().startsWith("https://"))
        assertEquals("{\"typ\":\"podpora\",\"obrazek\":\"data:image/png;base64,QUJD\"}", ReCaptionJadro.podporaZprava("QUJD"))
    }

    @Test fun stavProTv() {
        assertEquals("{\"typ\":\"stav\",\"radky\":[{\"barva\":\"ok\",\"text\":\"iPhone · překlad běží\"},{\"barva\":\"pozor\",\"text\":\"PS5 \\\"x\\\"\"}]}",
            ReCaptionJadro.stavZprava(listOf("ok", "pozor"), listOf("iPhone · překlad běží", "PS5 \"x\"")))
        assertEquals("{\"typ\":\"stav\",\"radky\":[]}", ReCaptionJadro.stavZprava(emptyList(), emptyList()))
    }

    @Test fun barevnaSlovaUkolu() {
        val u = UkolHry("")
        val slova = listOf("Go", "to", "the", "safehouse.")
        val zluta = 0xF2C14E
        val barvy = listOf(-1, -1, -1, zluta)
        val kusy = u.kusy(slova, barvy)
        assertEquals(1, kusy.size)
        assertTrue(u.jadroKusu(kusy[0]).startsWith("safehouse"))   // jako Android: TextLogic.forTranslator (tečka na konci)
        // kus v překladu doslova není → podle samostatného překladu kusu, i v jiném pádě (úkryt → úkrytu)
        val c = u.casti("Jdi do úkrytu.", kusy, u.barvyKusu(slova, barvy), listOf("úkryt"))
        assertTrue(c.startsWith(",\"casti\":[") && c.contains("úkrytu") && c.contains("\"barva\":\"#"), c)
        assertEquals("", u.casti("Jdi domů.", kusy, u.barvyKusu(slova, barvy), listOf("")))
        val z = u.zpravaBarevna("Jdi do úkrytu.", 0.3f, 0.8f, 0.7f, 0.84f, 12, UkolVolby.POD, 40, c)
        assertTrue(z.endsWith(c + "}"), z)
        assertTrue(u.okrajeSlova(0, 0, 2, 2).isEmpty())
        assertEquals(-1, u.barvaZBodu(IntArray(4), IntArray(4), IntArray(4), 4))
    }

    @Test fun hledaniPs5VSiti() {
        val a = ReCaptionJadro.ps5AdresyHledani("192.168.1.23", 24)
        assertEquals(253, a.size)
        assertTrue("192.168.1.1" in a && "192.168.1.254" in a && "192.168.1.23" !in a)
        assertTrue(a.none { it.endsWith(".255") || it == "255.255.255.255" })
        assertTrue(ReCaptionJadro.ps5AdresyHledani("nic", 24).isEmpty())
        val o = ReCaptionJadro.ps5Odpoved("HTTP/1.1 620 Server Standby\nhost-id:ABC123\nhost-type:PS5\nhost-name:PS5-151\n")
        assertEquals("1|PS5-151|ABC123", o)
        assertEquals(null, ReCaptionJadro.ps5Odpoved("nesmysl"))
        assertEquals("192.168.1.9", ReCaptionJadro.ps5Vybrat(listOf("192.168.1.5|X", "192.168.1.9|abc123"), "ABC123"))
        assertEquals(null, ReCaptionJadro.ps5Vybrat(listOf("192.168.1.5|X"), "ABC123"))
        assertEquals("192.168.1.5", ReCaptionJadro.ps5Vybrat(listOf("192.168.1.5|X"), ""))
        assertEquals(null, ReCaptionJadro.ps5Vybrat(listOf("192.168.1.5|X", "192.168.1.6|Y"), ""))
    }

    @Test fun prekladZJinehoJazyka() {
        // jazyk titulků němčina: DeepL dostane source_lang DE, anglické úpravy se nedělají
        val p = PrekladTitulku("Wo bist du?", "cs", "", "", "de")
        assertTrue(p.telo("CS")!!.contains("\"source_lang\":\"DE\""))
        assertTrue(PrekladTitulku("Where are you?", "cs", "", "").telo("CS")!!.contains("\"source_lang\":\"EN\""))
        assertTrue(ReCaptionJadro.zdroje("cs").contains("de|Deutsch") && !ReCaptionJadro.zdroje("cs").any { it.startsWith("cs|") })
        assertEquals("en", ReCaptionJadro.zdrojEfektivni("cs", "cs"))
        assertEquals("de", ReCaptionJadro.zdrojEfektivni("de", "cs"))
        assertEquals("en", ReCaptionJadro.zdrojEfektivni("", "cs"))
        assertTrue(ReCaptionJadro.zdrojAnglicky("en") && !ReCaptionJadro.zdrojAnglicky("de"))
        // úkol z němčiny: žádné „Please …“
        assertEquals("Fahre zum Hafen.", UkolHry("").offlineTextZ("Fahre zum Hafen.", "cs", false))
    }

    @Test fun ps5Stav() {
        assertTrue(ReCaptionJadro.ps5HledaciZprava().startsWith("SRCH * HTTP/1.1"))
        assertEquals(9302, ReCaptionJadro.ps5PortHledani())
        // klíč ze spárování je šestnáctkové číslo v ASCII (doplněné nulami) → user-credential v desítkové soustavě
        val klic = java.util.Base64.getEncoder().encodeToString("1a2b3c4d".encodeToByteArray() + ByteArray(8))
        assertEquals("WAKEUP * HTTP/1.1\nclient-type:vr\nauth-type:R\nmodel:w\napp-type:r\nuser-credential:439041101\n" +
            "device-discovery-protocol-version:00030010\n", ReCaptionJadro.ps5ProbouzeciZprava(klic))
        assertEquals(null, ReCaptionJadro.ps5ProbouzeciZprava("!!!"))
        assertEquals(1, ReCaptionJadro.ps5Spi("HTTP/1.1 620 Server Standby\nhost-id:ABC\nhost-type:PS5\nhost-name:PS5-1\n"))
        assertEquals(0, ReCaptionJadro.ps5Spi("HTTP/1.1 200 Ok\nhost-id:ABC\nhost-type:PS5\n"))
        assertEquals(-1, ReCaptionJadro.ps5Spi("nesmysl"))
        assertEquals(0, ReCaptionJadro.ps5Hlidani(5_000, 20_000, 20_000))      // krátce po spojení se nehlídá
        assertEquals(1, ReCaptionJadro.ps5Hlidani(60_000, 13_000, 1_000))      // data chodí, obraz ne
        assertEquals(2, ReCaptionJadro.ps5Hlidani(60_000, 50_000, 46_000))     // nechodí nic
        assertEquals(8_000L, ReCaptionJadro.ps5VypadekMs)
        assertEquals(false, ReCaptionJadro.ps5Kolisani(2))
        assertEquals(true, ReCaptionJadro.ps5Kolisani(3))
    }

    @Test fun ps5Opakovani() {
        val o = Ps5Opakovani()
        // nenavázané spojení: 3 s, 6 s, 12 s… (první neúspěch = druhý pokus)
        assertEquals(3000L, o.konec(0))
        assertEquals(6000L, o.konec(0))
        o.reset()
        // rozpadlé spojení: aspoň 15 s
        o.pripojeno(0); assertEquals(15_000L, o.konec(10_000))
        o.pripojeno(20_000); assertEquals(15_000L, o.konec(30_000))
        o.pripojeno(40_000); assertEquals(15_000L, o.konec(50_000))
        // čtvrté krátké spojení po sobě → přestat
        o.pripojeno(60_000); assertEquals(-1L, o.konec(70_000))
        // dlouhé spojení vše vynuluje
        o.reset(); o.pripojeno(0); assertEquals(15_000L, o.konec(120_000))
        // po pádu i pokusy, které PS5 hned odmítne, aspoň 15 s – dokud se znovu nespojí (Ps5Link.recoveringFromDrop)
        o.reset(); o.pripojeno(0); assertEquals(15_000L, o.konec(120_000))
        assertEquals(15_000L, o.konec(140_000))
        assertEquals(15_000L, o.konec(160_000))
        o.pripojeno(170_000); assertEquals(15_000L, o.konec(300_000))
        // nové Připojit: zotavení se ruší
        o.reset(); assertEquals(3000L, o.konec(0))
        // po Zastavit / návratu do aplikace: aspoň 9 s od odpojení (PS5 drží relaci 7–8 s)
        assertEquals(5_000L, o.odkladPoOdpojeni(1_000, 5_000))
        assertEquals(9_000L, o.odkladPoOdpojeni(1_000, 1_000))
        assertEquals(0L, o.odkladPoOdpojeni(1_000, 60_000))
        // obsazeno krátce po našem konci = dobíhá stará relace (3 s), jinak 20 s; -1 = nevíme
        assertEquals(3_000L, o.poObsazeno(2_000))
        assertEquals(20_000L, o.poObsazeno(45_000))
        assertEquals(20_000L, o.poObsazeno(-1))
        // 1080p: po dvou krátkých spojeních dál 720p (Ps5.afterShortSessions jako na Androidu)
        o.reset(); o.vysoke = true
        o.pripojeno(0); o.konec(10_000)
        assertEquals(false, o.snizitKvalitu)
        o.pripojeno(20_000); o.konec(30_000)
        assertEquals(true, o.snizitKvalitu)
        assertEquals(false, o.vysoke)
    }

    @Test fun ps5Rozliseni() {
        assertEquals(4, ReCaptionJadro.ps5Rozliseni(6_000, false, false))   // silný iPhone
        assertEquals(3, ReCaptionJadro.ps5Rozliseni(2_000, false, false))   // 2 GB
        assertEquals(3, ReCaptionJadro.ps5Rozliseni(6_000, true, false))    // úsporný režim / horko
        assertEquals(3, ReCaptionJadro.ps5Rozliseni(6_000, false, true))    // 1080p bylo nestabilní
    }

    @Test fun vypadkyObrazu() {
        val v = VypadkyObrazu()
        assertEquals(false, v.upozornit(0))
        v.vypadek(1_000, false)
        assertEquals(false, v.upozornit(1_000))           // jeden výpadek nic
        v.vypadek(3_000, false)                            // týž výpadek z jiného místa (do 5 s)
        assertEquals(false, v.upozornit(3_000))
        v.vypadek(60_000, false)
        assertEquals(true, v.upozornit(60_000))            // dva za 10 min
        assertEquals(true, v.upozornit(600_000))
        assertEquals(false, v.upozornit(661_001))          // starší než 10 min zmizí
        v.vypadek(700_000, false); v.vypadek(702_000, true)   // flapping k témuž výpadku
        assertEquals(true, v.upozornit(702_000))
        v.reset()
        assertEquals(false, v.upozornit(702_000))
    }

    @Test fun branaTelefonuARoh() {
        // bez ikony ovládání vpravo dole je telefon zavřený a nic se neschovává
        val t = TelefonHry("")
        assertEquals(false, t.otevreny)
        // bez profilu hry ani ikona, ani displej (místa jen z profilu, od 1. 12. 2026)
        assertEquals(0, t.branaIkona(1920, 1080).size)
        assertEquals(0, t.branaDisplej().size)
        t.branaKontrola(false, IntArray(0), 1920, 1080, null)
        assertEquals(false, t.otevreny)
        assertEquals(false, t.zavreno())
        // hra bez menu vpravo dole: nic se nečte ani neposílá
        val r = RohHry("", RohVolba.NAD)
        assertEquals(false, r.zapnuto)
        assertEquals(false, r.cist(List(r.otisk().size / 4) { 0 }, 0))
        assertEquals(RohVolba.SKRYT, r.zprava("cs", emptyList(), emptyList(), 50))
        assertEquals(false, RohVolba.maRoh(""))
    }

    @Test fun barvyJmen() {
        val b = BarvyJmen("")
        val c = b.casti("MAREK: Ahoj.\nNINA: Nazdar.\nKam jdeš?", true)
        assertTrue(c.startsWith("[{\"jmeno\":\"MAREK\",\"barva\":\"#F2C14E\",\"text\":\"Ahoj.\"}"), c)
        assertTrue(c.contains("{\"jmeno\":\"NINA\",\"barva\":\"#") && c.endsWith("{\"text\":\"Kam jdeš?\"}]"), c)
        // stejné jméno má pořád stejnou barvu, i jinak napsané
        assertTrue(b.casti("Marek: Jo.", true).contains("\"barva\":\"#F2C14E\""))
        // bez barev jen jména
        assertEquals("[{\"jmeno\":\"MAREK\",\"text\":\"Ahoj.\"}]", b.casti("MAREK: Ahoj.", false))
    }

    // vymyšlená hra s pokyny a úkolem pod titulky (jako – data skutečných her do veřejného repa nepatří
    private val hraU = "{\"format\":1,\"verze\":10,\"minAppVerze\":1,\"hry\":[{\"id\":\"u\",\"nazev\":\"U\",\"jmena\":[\"Marek\"],\"pokyny\":true,\"oblasti\":{\"ukolOd\":0.915}}]}"

    @Test fun ukolPodTitulky() {
        GameListBridge.nactiUlozeny(hraU, 999)
        try {
            val u = UkolHry("u")
            assertTrue(u.zapnuto)
            assertTrue(GameListBridge.maUkol("u") && !GameListBridge.maUkol(""))
            // titulek uprostřed oblasti, úkol úplně dole (pod 91,5 % výšky obrazu) s volným místem nad sebou
            val radky = listOf(
                RadekObrazu("MAREK: We need to go now.", 620, 150, 1300, 190),
                RadekObrazu("Drive to the harbor.", 760, 300, 1160, 330),
            )
            val t = Skladani.slozit(radky, 1920, 1080, 720, "u", u.nahore)
            assertEquals("MAREK: We need to go now.", t.text)
            assertEquals("Drive to the harbor.", t.ukol)
            assertTrue(kotlin.math.abs(t.ukolNahore - 1020f / 1080f) < 0.001f, "${t.ukolNahore}")
            // úkol se ukáže po prvním přečtení, stejný znovu = beze změny
            assertEquals("Drive to the harbor.", u.aktualizuj(t.ukol, t.ukolNahore))
            assertEquals(null, u.aktualizuj(t.ukol, t.ukolNahore))
            // rozkaz pro offline překladač a zpět
            assertTrue(u.offlineText("Drive to the harbor.", "cs").startsWith("Please drive"))
            val hotovo = u.hotovo("Drive to the harbor.", "cs", "Prosím, jeďte do přístavu.")
            assertTrue(!hotovo.contains("Prosím") && hotovo.contains("přístavu"), hotovo)
            assertEquals("Drive to the harbor.", u.hotovo("Drive to the harbor.", "cs", ""))
            val z = u.zprava("Jeď do přístavu.", t.ukolVlevo, t.ukolNahore, t.ukolVpravo, t.ukolDole)
            assertTrue(z.startsWith("{\"typ\":\"ukol\",\"text\":\"Jeď do přístavu.\",\"misto\":[") && z.contains("\"pozadi\":40"), z)
            assertEquals("{\"typ\":\"ukol\",\"text\":\"\"}", u.zprava("", -1f, -1f, -1f, -1f))
            // volby vzhledu: na místě = rámeček anglického úkolu, nahoře = střed obrazu nahoře, písmo a pozadí podle volby
            val naMiste = u.zpravaVzhled("Jeď.", 0.4f, 0.94f, 0.6f, 0.97f, 20, UkolHry.NA_MISTE, 80)
            assertTrue(naMiste.contains("\"misto\":[0.4000,0.9400,0.6000,0.9700]") && naMiste.contains("\"pozadi\":80") &&
                naMiste.contains("\"pismo\":45"), naMiste)
            assertTrue(u.zpravaVzhled("Jeď.", 0.4f, 0.94f, 0.6f, 0.97f, 12, UkolHry.NAHORE, 40).contains("\"misto\":[0.3000,"))
            // bez profilu s pokyny se úkol nevyčleňuje
            assertTrue(!UkolHry("").zapnuto)
            assertEquals("", Skladani.slozit(radky, 1920, 1080, 720, "", -1f).ukol)
        } finally { cz.recaption.core.GameProfiles.use(null) }
    }

    // vymyšlená hra (data skutečných her do veřejného repa nepatří)
    private val hraT = "{\"format\":1,\"verze\":9,\"minAppVerze\":1,\"hry\":[{\"id\":\"t\",\"nazev\":\"T\",\"jmena\":[\"Marek\"]," +
        "\"napisy\":[\"MISSION PASSED\"],\"menu\":[\"Settings\",\"Brightness\"]}]}"

    @Test fun hlaskyAMenuHry() {
        GameListBridge.nactiUlozeny(hraT, 999)
        try {
            assertEquals(listOf("Hi there."), GameListBridge.bezHlasek(listOf("MISSION PASSED", "Hi there."), "t"))
            assertEquals(emptyList<String>(), GameListBridge.bezHlasek(listOf("Settings", "Brightness", "Hi there."), "t"))
            // univerzální profil zná hlášky všech her
            assertEquals(listOf("Hi there."), GameListBridge.bezHlasek(listOf("MISSION PASSED", "Hi there."), ""))
        } finally { cz.recaption.core.GameProfiles.use(null) }
    }

    @Test fun prekladSeJmenyHry() {
        GameListBridge.nactiUlozeny(hraT, 999)
        try {
            val p = PrekladTitulku("I saw Marek.", "cs", "t", "")
            val telo = p.telo("CS")
            assertTrue(telo != null && telo.contains("<k>Marek</k>"), telo)
            assertEquals("Viděl jsem Marek.", p.hotovo("{\"translations\":[{\"text\":\"Viděl jsem <k>Marek</k>.\"}]}"))
            // DeepL selhal → originál, jako dřív
            assertEquals("I saw Marek.", p.hotovo(null))
            // odpověď s jiným počtem překladů se nebere
            assertEquals("I saw Marek.", p.hotovo("{\"translations\":[]}"))
            assertTrue(p.deeplPlatny("{\"translations\":[{\"text\":\"x\"}]}"))
            assertTrue(!p.deeplPlatny("{\"translations\":[]}") && !p.deeplPlatny(null))
        } finally { cz.recaption.core.GameProfiles.use(null) }
    }

    @Test fun offlinePrekladSeJmeny() {
        GameListBridge.nactiUlozeny(hraT, 999)
        try {
            val p = PrekladTitulku("MAREK: I saw Marek.\nNINA: Go home.", "cs", "t", "")
            val vstupy = p.offlineTexty()
            // část se jménem: se značkou a bez ní; část bez jména jednou
            assertEquals(3, vstupy.size)
            assertTrue(vstupy[0].contains("[1]") && !vstupy[1].contains("[1]"), vstupy.toString())
            // značka přežila → jméno zpátky
            val ok = p.hotovoOffline(listOf("Viděl jsem [1].", "Viděl jsem Marka.", "Jdi domů."))
            assertTrue(ok.contains("Viděl jsem Marek") && ok.contains("Jdi domů"), ok)
            // značka poškozená → překlad bez značek
            val zaloha = p.hotovoOffline(listOf("Viděl jsem.", "Viděl jsem Marka.", "Jdi domů."))
            assertTrue(zaloha.contains("Viděl jsem Marka"), zaloha)
            // nepřeloženo → anglicky; jiný počet → celý originál
            assertTrue(p.hotovoOffline(listOf("", "", "Jdi domů.")).contains("I saw Marek"))
            assertTrue(p.hotovoOffline(listOf("x")).contains("Go home"))
        } finally { cz.recaption.core.GameProfiles.use(null) }
    }

    @Test fun vlastniSlovnik() {
        var d = VlastniSlovnik.pridat("", "gun", "bouchačka")
        d = VlastniSlovnik.pridat(d, "Hello there.", "Nazdárek.")
        d = VlastniSlovnik.pridat(d, "GUN", "pistole")            // stejný výraz jinak napsaný = přepíše
        d = VlastniSlovnik.pridat(d, " ", "nic")                   // prázdný výraz = beze změny
        assertEquals(listOf("Hello there.\tNazdárek.", "GUN\tpistole"), VlastniSlovnik.polozky(d))
        // celá věta má hotový překlad (nic se nepřekládá), výraz se schová za značku a vrátí přeložený
        assertEquals("Nazdárek.", PrekladTitulku("Hello there.", "cs", "", d).hotovo(null))
        val p = PrekladTitulku("Give me the gun.", "cs", "", d)
        val vstupy = p.offlineTexty()
        assertTrue(vstupy[0].contains("[1]"), vstupy.toString())
        assertTrue(p.hotovoOffline(listOf("Dej mi [1].", "Dej mi zbraň.")).contains("pistole"))
        assertEquals(listOf("Hello there.\tNazdárek."), VlastniSlovnik.polozky(VlastniSlovnik.odebrat(d, "GUN")))
    }

    @Test fun offlineJazyk() {
        assertEquals("hr", ReCaptionJadro.offlineJazyk("sr"))
        assertEquals("cs", ReCaptionJadro.offlineJazyk("cs"))
    }

    // Nahrání do TV LG z iPhonu (most LgTv.kt): klíč z Key Serveru, převod klíče pro SSH, rozhodnutí a události
    // zkušební klíč 512 bitů (openssl genrsa) jako DER a zašifrovaný jako z Key Serveru TV: AES-128-CBC, heslo A1B2C3
    private val lgDer = "MIIBOgIBAAJBAJauNT0SaA9xfUJitMO+iP9V20vepNyROVx+Jx1F+4fX2Eo46551gc7BwMsqotvSmyRr8AaMVtR3iV6U+aIMyaECAwEAAQJAGw59ENJVTTCbxWfj/aIhB3hrQFxiThjlq+4bJ+6BFAsvidU2a0t2pHvsiXMYLVSYI+/N5sfs+2SXbtWBom5CgQIhAMYxIaHVswocRoo6zwwsUm5CqimeZM2wq9EGvAxwQySFAiEAwqFtmiz18E1QNIhcP9WvC3TQhxcaZsiRtMm6+6P0WW0CIH6WNPgL6U4k3z088K/Cw2efdtYcUCA8npFkrsl3DruNAiATz7jHW9JA/q2uWz8ApHCn+uELDzf5xGrIe0xUNxE1VQIhALFR6NUbV1wogpxCNzh8oemLepngNkg2yNS72FQYXL9W"
    private val lgPem = "-----BEGIN RSA PRIVATE KEY-----\r\nProc-Type: 4,ENCRYPTED\r\nDEK-Info: AES-128-CBC,58A7E79749348E4DAAADA7BC8D2BE15B\r\n\r\n" +
        "V0bBRbU6grls6AIeiY3pfidg3W4izv7s2R6gVO1g1QdxXeunuJfmqnbW0w0Z5ON1\nBELdIVISz4yS3eZkYk+SC6fBfITgQE6iK0+7TeAVo2V077hasPJK8Yd/A+G32ik8\n" +
        "qC71M90vZHStkImgipLylZMMyhTFj7uIEhp5j9DJfE4S727cAnNXnaelStadBaVb\npaUEe1E7jWMqjRY4qpbuGwnlQjjCF1mV5xeTvmcVyuAm5XEoFfpSICVFby6cFQT5\n" +
        "UMnJBwU8v/poJxJIoEwTbGQCqY8RWXIVQ0zkwzv+NXBzFk4v6wvQg8pCWV+3L5V7\nx7FlSp+rnFDCPwwSltqDVDybt+Ae3aR1X3kVpqU1+WToifwaRf8YQD0XUq+lwkxB\n" +
        "ocBA321uGE2eI30E5kKVh0fdKfilh4Rwt3q06bTABQw=\n-----END RSA PRIVATE KEY-----\n"

    @Test fun lgKlicZKeyServeru() {
        val http = "HTTP/1.0 200 OK\r\nContent-Type: text/plain\r\n\r\n" + lgPem
        val k = LgTv.klicZOdpovedi(java.util.Base64.getEncoder().encodeToString(http.encodeToByteArray()))
        assertTrue(k.ok, k.chyba)
        assertEquals("key_server", LgTv.klicZOdpovedi(java.util.Base64.getEncoder().encodeToString("HTTP/1.0 404 Not Found\r\n\r\n".encodeToByteArray())).chyba)
        val pem = LgTv.pem(k.hodnota)
        assertTrue(pem != null)
        assertEquals("AES-128-CBC", pem!!.algoritmus)
        assertEquals(16, pem.delkaKlice)
        assertEquals("WKfnl0k0jk2qrae8jSvhWw==", pem.ivBase64)
        assertEquals(320, java.util.Base64.getDecoder().decode(pem.dataBase64).size)
        // nezašifrovaný klíč nebo neznámá šifra = nic
        assertEquals(null, LgTv.pem(lgPem.replace("Proc-Type: 4,ENCRYPTED", "X-Neco: 1")))
        assertEquals(null, LgTv.pem(lgPem.replace("AES-128-CBC", "AES-128-GCM")))
    }

    @Test fun lgKlicProSsh() {
        val o = LgTv.openssh(lgDer)
        assertTrue(o != null && o.startsWith("-----BEGIN OPENSSH PRIVATE KEY-----\n") && o.endsWith("-----END OPENSSH PRIVATE KEY-----\n"), o.toString())
        val b = java.util.Base64.getDecoder().decode(o!!.lines().drop(1).dropLast(2).joinToString(""))
        assertEquals("openssh-key-v1", b.copyOfRange(0, 14).decodeToString())
        assertEquals(0.toByte(), b[14])
        // cipher none, kdf none; veřejná i soukromá část „ssh-rsa“
        assertTrue(b.decodeToString().contains("none") && b.decodeToString().contains("ssh-rsa"))
        val n = LgTv.rsaDer(java.util.Base64.getDecoder().decode(lgDer))!![1]
        assertTrue(b.toList().windowed(n.size).any { it == n.toList() }, "modul v klíči")
        // špatná Passphrase = po odemčení nesmysl → null
        assertEquals(null, LgTv.openssh(java.util.Base64.getEncoder().encodeToString(ByteArray(320) { (it * 7).toByte() })))
        assertEquals(null, LgTv.openssh("nic"))
    }

    @Test fun lgRozhodnutiAUdalosti() {
        assertEquals("192.168.1.20", LgTv.adresa(" 192.168.1.20 ").hodnota)
        assertEquals("address", LgTv.adresa("8.8.8.8").chyba)
        assertEquals("a1b2c3\nA1B2C3", LgTv.passphrase("a1b2c3").hodnota)
        assertEquals("", LgTv.passphrase("").hodnota)
        assertEquals("passphrase", LgTv.passphrase("abc").chyba)
        assertEquals("1.5.50", LgTv.verzeBalicku("1.5.50\n").hodnota)
        assertTrue(!LgTv.verzeBalicku("<html>").ok)
        assertEquals("INSTALL", LgTv.rozhodnout("", "1.5.50").hodnota)
        assertEquals("UPDATE", LgTv.rozhodnout("1.5.49", "1.5.50").hodnota)
        assertEquals("LAUNCH", LgTv.rozhodnout("1.5.50", "1.5.50").hodnota)
        assertEquals("LAUNCH_NEWER", LgTv.rozhodnout("1.6.0", "1.5.50").hodnota)
        assertEquals("unknown_version", LgTv.rozhodnout("x", "1.5.50").chyba)
        assertEquals("1.5.44", LgTv.nainstalovanaVerze("{\"id\":\"${LgTv.appId}\",\"version\":\"1.5.44\"}").hodnota)
        assertEquals("verify", LgTv.nainstalovanaVerze("{\"id\":\"cizi\",\"version\":\"1.5.44\"}").chyba)
        assertEquals("0", LgTv.udalostInstalace("{\"returnValue\":true,\"details\":{\"state\":\"installing\"}}").hodnota)
        assertEquals("1", LgTv.udalostInstalace("{\"returnValue\":true,\"details\":{\"state\":\"installed\"}}").hodnota)
        val e = LgTv.udalostInstalace("{\"returnValue\":false,\"errorCode\":-5,\"errorText\":\"bad ipk\"}")
        assertEquals("install", e.chyba)
        assertTrue(e.podrobnost.contains("bad ipk"), e.podrobnost)
        assertEquals(1, LgTv.spusteni("{\"returnValue\":true}"))
        assertEquals(-1, LgTv.spusteni("{\"returnValue\":false}"))
        assertEquals(0, LgTv.spusteni("nic"))
        assertTrue(LgTv.otiskOk("", "SHA256:x") && LgTv.otiskOk("SHA256:x", "SHA256:x") && !LgTv.otiskOk("SHA256:x", "SHA256:y"))
        val cesta = "/media/developer/temp/recaption-0f8fad5b-d9cb-469f-a165-70867728950e.ipk"
        assertEquals("/usr/bin/luna-send-pub -i 'luna://com.webos.appInstallService/dev/install' " +
            "'{\"id\":\"cz.recaption.tv\",\"ipkUrl\":\"$cesta\",\"subscribe\":true}'", LgTv.prikazInstalace(cesta))
        assertEquals(null, LgTv.prikazInstalace("/tmp/x'; rm -rf /"))
        assertTrue(LgTv.prikazSpusteni().contains("applicationManager/launch"))
        assertEquals(listOf("package", "key", "connect", "check", "upload", "install", "verify", "launch"), LgTv.kroky())
    }
}
