package cz.recaption.pc

import cz.recaption.core.GameScope
import java.awt.Color
import java.io.File
import java.util.Properties

/** Nastavení aplikace pro počítač – soubor `aplikace.properties` ve složce nástrojů. */
class Nastaveni(private val soubor: File = File(Nastroje.slozka, "aplikace.properties")) {
    private val p = Properties().apply {
        runCatching { soubor.inputStream().use { load(it.reader(Charsets.UTF_8)) } }
    }

    @Synchronized private fun uloz() {
        runCatching {
            soubor.parentFile?.mkdirs()
            soubor.outputStream().use { p.store(it.writer(Charsets.UTF_8), "ReCaption pro počítač") }
        }
    }

    /** Nastavení ještě neexistovalo (první spuštění) – podle toho se ukáže průvodce. */
    private val novy = p.isEmpty

    /** Průvodce prvním spuštěním prošel nebo přeskočil; kdo měl nastavení už před průvodcem, ho nedostane. */
    var pruvodceHotovo: Boolean get() = text("pruvodce", if (novy) "false" else "true") == "true"; set(v) = nastav("pruvodce", v)

    private fun text(k: String, d: String) = p.getProperty(k) ?: d
    private fun cislo(k: String, d: Int) = p.getProperty(k)?.toIntOrNull() ?: d
    private fun nastav(k: String, v: Any) { p.setProperty(k, v.toString()); uloz() }

    /** Statistika překladu (jako Nastavení → Čtení a překlad → Statistika na Androidu): přeložené titulky a kolik z paměti. */
    val statPreklady: Int get() = cislo("statPreklady", 0)
    val statPamet: Int get() = cislo("statPamet", 0)
    private var neulozeno = 0
    /** Započítá jeden překlad; ukládá se jen po 20 (čtení překládá i menu a telefon, ať se nepíše soubor pořád). */
    @Synchronized fun pricti(zPameti: Boolean) {
        p.setProperty("statPreklady", (statPreklady + 1).toString())
        if (zPameti) p.setProperty("statPamet", (statPamet + 1).toString())
        if (++neulozeno >= 20) { neulozeno = 0; uloz() }
    }
    @Synchronized fun ulozStatistiku() { if (neulozeno > 0) { neulozeno = 0; uloz() } }
    fun vynulujStatistiku() { p.setProperty("statPreklady", "0"); p.setProperty("statPamet", "0"); neulozeno = 0; uloz() }

    /** Nastavení do hlášení pro vývojáře: bez čísel a jmen účtů (zbytek ještě projde `Redact`). */
    fun vypis(): String = p.stringPropertyNames().sorted()
        .filterNot { it == "kodUctu" || it.startsWith("ucet") || it.startsWith("parovaniUcet") || it == "hlaseniOdeslano" || it == "pingId" || it == "odpovedi" }
        .joinToString("\n") { "$it = ${p.getProperty(it)}" }

    /** Časy ručně odeslaných hlášení za poslední den (`ReportThrottle`). */
    var hlaseniOdeslano: String get() = text("hlaseniOdeslano", ""); set(v) = nastav("hlaseniOdeslano", v)
    /** Kód naposledy odeslaného hlášení (nad limit se ukáže znovu, jako na Androidu). */
    var hlaseniKod: String get() = text("hlaseniKod", ""); set(v) = nastav("hlaseniKod", v)
    /** Odpovědi vývojáře na hlášení (`OdpovediPc`, stejně jako `DevReplyCheck` na Androidu): kódy odeslaných hlášení,
     *  uložené odpovědi (text `DevReplies`), čas posledního dotazu a jestli se nepovedl. */
    var odpovediKody: String get() = text("odpovediKody", ""); set(v) = nastav("odpovediKody", v)
    var odpovedi: String get() = text("odpovedi", ""); set(v) = nastav("odpovedi", v)
    var odpovediDotaz: Long get() = text("odpovediDotaz", "0").toLongOrNull() ?: 0L; set(v) = nastav("odpovediDotaz", v)
    var odpovediChyba: Boolean get() = text("odpovediChyba", "false") == "true"; set(v) = nastav("odpovediChyba", v)

    /** Část titulku okna s hrou. */
    var okno: String get() = text("okno", "chiaki"); set(v) = nastav("okno", v)
    /**
     * Odkud je obraz hry: chiaki (ReCaption samo spustí hru v chiaki-ng), okno (hra běží v jiném
     * programu, čte se okno podle [okno]), ukazka (ukázková hra bez PlayStationu).
     */
    var zdroj: String
        get() = p.getProperty("zdroj") ?: if (text("ukazka", "false") == "true") "ukazka" else "chiaki"
        set(v) = nastav("zdroj", v)
    val ukazka: Boolean get() = zdroj == "ukazka"
    /** Jméno spárované konzole v chiaki-ng (prázdné = první). */
    var konzole: String get() = text("konzole", ""); set(v) = nastav("konzole", v)
    /**
     * Použití: pc = hraje se na PC v chiaki-ng herním účtem (dosavadní, výchozí), ctecka = čtečka pro TV
     * LG / Samsung (hra běží na PS5 v TV, PC se připojí účtem pro ReCaption a posílá překlad do TV).
     */
    var pouziti: String get() = text("pouziti", VYCHOZI_POUZITI).let { v -> if (POUZITI.any { it.first == v }) v else VYCHOZI_POUZITI }; set(v) = nastav("pouziti", v)
    val ctecka: Boolean get() = pouziti == "ctecka"
    /** Konzole čtečky pro TV (spárovaná zvlášť v profilu chiaki-ng [Chiaki.PROFIL_CTECKY]); prázdné = první. */
    var konzoleCtecka: String get() = text("konzoleCtecka", ""); set(v) = nastav("konzoleCtecka", v)
    /** Účet pro ReCaption (druhý uživatel na PS5) pro čtečku pro TV – jen číslo a jméno, jako [ucetId]. */
    var ucetCteckaId: String get() = text("ucetCteckaId", ""); set(v) = nastav("ucetCteckaId", v)
    var ucetCteckaJmeno: String get() = text("ucetCteckaJmeno", ""); set(v) = nastav("ucetCteckaJmeno", v)
    /** Kterým účtem byla konzole spárovaná ([rezim] pc / ctecka) – pozná se tak spárování herním účtem. */
    fun ucetParovani(rezim: String, konzole: String): String = text("parovaniUcet.$rezim.$konzole", "")
    fun ucetParovani(rezim: String, konzole: String, ucet: String) = nastav("parovaniUcet.$rezim.$konzole", ucet)
    /** Poslední ohlášená TV („LG OLED55B7“) – na Domů i před spuštěním. */
    var tvNazev: String get() = text("tvNazev", ""); set(v) = nastav("tvNazev", v)
    // výchozí jazyk překladu = jazyk Windows / macOS, umí-li ho ReCaption (od 1.0.10, přání majitele), jinak čeština
    var jazyk: String get() = text("jazyk", cz.recaption.core.Lang.system(java.util.Locale.getDefault().language)?.code ?: "cs"); set(v) = nastav("jazyk", v)
    /** pc | tv | oboje */
    var vystup: String get() = text("vystup", "pc"); set(v) = nastav("vystup", v)
    /** Překlad přes DeepL (klíč je zvlášť a zašifrovaný, viz DeeplPc). */
    var deepl: Boolean get() = text("deepl", "false") == "true"; set(v) = nastav("deepl", v)
    /** Záznam hry pro ladění (snímky + co se četlo) do `zaznamy\pc-<čas>\`. */
    var zaznamHry: Boolean get() = text("zaznamHry", "false") == "true"; set(v) = nastav("zaznamHry", v)
    /** Nezhasínat počítač při překladu (počítač neusne, displej nezhasne) – výchozí vypnuto, viz [Nezhasinat]. */
    var nezhasinat: Boolean get() = text("nezhasinat", "false") == "true"; set(v) = nastav("nezhasinat", v)
    /** Účet PlayStation pro spárování (zakódované číslo účtu a jméno; heslo se nikdy neukládá). */
    var ucetId: String get() = text("ucetId", ""); set(v) = nastav("ucetId", v)
    var ucetJmeno: String get() = text("ucetJmeno", ""); set(v) = nastav("ucetJmeno", v)

    /** Velikost písma v pruhu jako na Androidu (12–48, jednotky jako sp na TV); 0 = podle titulků ve hře. */
    // výchozí hodnoty jako nová instalace na Androidu od 1.00 (přání majitele 24. 11. 2026): písmo 14, pozadí 60 %, těsně nad
    // titulkem – jen pro ty, kdo volbu nikdy neměnili (uložené hodnoty platí dál)
    var pismo: Int get() = cislo("pismo", 14).let { if (it == 0 || it in PISMA) it else 14 }; set(v) = nastav("pismo", v)
    /** Velikost originálu pod překladem: 0 = automaticky (62 % překladu), jinak 12–48 jako překlad (`Prefs.origSp`). */
    var origPismo: Int get() = cislo("origPismo", 0).let { if (it == 0 || it in PISMA) it else 0 }; set(v) = nastav("origPismo", v)
    /** Neprůhlednost pozadí pruhu v % (0 = jen písmo se stínem). */
    var pozadi: Int get() = cislo("pozadi", 60).let { v -> POZADI.minByOrNull { Math.abs(it - v) } ?: 60 }; set(v) = nastav("pozadi", v)
    var barva: Int get() = cislo("barva", 0).coerceIn(0, BARVY.size - 1); set(v) = nastav("barva", v)
    var tucne: Boolean get() = text("tucne", "true") == "true"; set(v) = nastav("tucne", v)
    var poloha: Poloha
        get() = runCatching { Poloha.valueOf(text("poloha", "NAD")) }.getOrDefault(Poloha.NAD)
        set(v) = nastav("poloha", v.name)
    /** Okraj pruhu nad a pod textem 0–3 (jako na Androidu). */
    var okraj: Int get() = cislo("okraj", 1).coerceIn(0, 3); set(v) = nastav("okraj", v)
    /** Anglický originál pod překladem. */
    var original: Boolean get() = text("original", "false") == "true"; set(v) = nastav("original", v)

    /** Profil hry (`core/GameProfiles.kt`); „all“ = univerzální. Zápis = volba hráče (samočinné zapnutí [autoHra] končí). */
    var hra: String get() = text("hra", "all"); set(v) { p.remove("hraAuto"); nastav("hra", v) }
    /** Hra zapnutá samočinně podle titulků (jako `Prefs.autoGame` na Androidu), dokud ji hráč nezmění; jinak null. */
    val hraAuto: String? get() = p.getProperty("hraAuto")?.takeIf { it == hra }
    /** Smí se profil [id] zapnout sám? Jen bez vlastní volby hráče (i univerzální) a ne odmítnutá hra (`Prefs.mayAutoGame`). */
    fun smiAutoHru(id: String): Boolean = id != hra && id != odhadNe && cz.recaption.core.GameProfiles.of(id).id == id &&
        (!p.containsKey("hra") || p.getProperty("hraAuto") == hra)
    fun autoHra(id: String) { p.setProperty("hraAuto", id); nastav("hra", id) }
    /**
     * Texty hry navíc k titulkům – každý má vlastní přepínač jako na Androidu od 0.97.59 (`Prefs.gamePrompts` /
     * `gameMenu` / `objectiveOn`, [cz.recaption.core.GameScope]). Dřív jedna volba „Rozsah čtení“ (klíč `textyHry`,
     * už se nenastavuje ani nemaže): kdo měl „Jen titulky“, má přepínače vypnuté, dokud některý sám nepřepne
     * (značky: uložené `pokyny` / `ukolVolba` / `menuVolba`).
     */
    private val stareTexty: Boolean? get() = p.getProperty("textyHry")?.let { it == "true" }
    /** Pokyny pro hráče pod titulky: „Take your shot“) – výchozí zapnuto. */
    var pokyny: Boolean
        get() = GameScope.resolve(stareTexty, p.containsKey("pokyny"), text("pokyny", "true") == "true")
        set(v) = nastav("pokyny", v)
    /** Úkol pod titulky ve vlastním pruhu – výchozí zapnuto. */
    var ukol: Boolean
        get() = GameScope.resolve(stareTexty, text("ukolVolba", "false") == "true", text("ukol", "true") == "true")
        set(v) { p.setProperty("ukolVolba", "true"); nastav("ukol", v) }
    /** Překlad menu hry – výchozí vypnuto. */
    var menuHry: Boolean
        get() = GameScope.resolve(stareTexty, text("menuVolba", "false") == "true", text("menuHry", "false") == "true")
        set(v) { p.setProperty("menuVolba", "true"); nastav("menuHry", v) }

    /** Nejkratší doba titulku v ms (fronta rychlých replik, jako `Prefs.minShowMs`, výchozí 1 s jako na Androidu od 1.00). */
    var minDoba: Int get() = cislo("minDoba", 1000).let { v -> MIN_DOBY.minByOrNull { Math.abs(it - v) } ?: 1000 }; set(v) = nastav("minDoba", v)
    /** „Nechat déle“ v ms (jako `Prefs.holdMs`, výchozí +1 s). */
    var nechatDele: Int get() = cislo("nechatDele", 1000).let { v -> NECHAT_DELE.minByOrNull { Math.abs(it - v) } ?: 1000 }; set(v) = nastav("nechatDele", v)

    /** Automatické hlášení vybraných chyb (jako `Prefs.autoReport` na Androidu – výchozí zapnuto). */
    var autoHlaseni: Boolean get() = text("autoHlaseni", "true") == "true"; set(v) = nastav("autoHlaseni", v)
    var autoPosledni: Long get() = text("autoPosledni", "0").toLongOrNull() ?: 0L; set(v) = nastav("autoPosledni", v)
    fun autoPosledniDuvod(duvod: String): Long = text("autoPosledni.$duvod", "0").toLongOrNull() ?: 0L
    fun autoPosledniDuvod(duvod: String, cas: Long) = nastav("autoPosledni.$duvod", cas)
    /** Velikost `pady.txt`, která už byla nahlášena (nový pád = soubor narostl). */
    var padyNahlaseno: Long get() = text("padyNahlaseno", "0").toLongOrNull() ?: 0L; set(v) = nastav("padyNahlaseno", v)

    /** Čtečka pro TV přes vestavěné spojení s PS5 místo chiaki-ng (zkušební, výchozí vypnuto). */
    var vestavene: Boolean get() = text("vestavene", "false") == "true"; set(v) = nastav("vestavene", v)

    /** Anonymní počítadlo uživatelů (`PingPc`): náhodné id a časy posledních pokusů. */
    var pingId: String get() = text("pingId", ""); set(v) = nastav("pingId", v)
    var pingPosledni: Long get() = text("pingPosledni", "0").toLongOrNull() ?: 0L; set(v) = nastav("pingPosledni", v)
    var pingOtevreni: Long get() = text("pingOtevreni", "0").toLongOrNull() ?: 0L; set(v) = nastav("pingOtevreni", v)

    /** Tipy hry vlevo nahoře (jen hry s profilem, který je zná – u GTA VI jako na Androidu výchozí zapnuto). */
    var tipy: Boolean get() = text("tipy", "true") == "true"; set(v) = nastav("tipy", v)

    /** Sbírání textů ze hry (jako `Prefs.collectLines` – výchozí zapnuto; vypnutím se nasbírané smaže). */
    var sber: Boolean get() = text("sber", "true") == "true"; set(v) = nastav("sber", v)
    var sberOdeslano: Long get() = text("sberOdeslano", "0").toLongOrNull() ?: 0L; set(v) = nastav("sberOdeslano", v)

    /** Odhad hry, který hráč odmítl („Nechat“) – znovu se nenabídne (jako `Prefs.dismissGameGuess`). */
    var odhadNe: String get() = text("odhadNe", ""); set(v) = nastav("odhadNe", v)

    /** Překlad telefonu ve hře (jen hry s profilem, který telefon zná – u GTA VI jako na Androidu výchozí zapnuto). */
    var telefon: Boolean get() = text("telefon", "true") == "true"; set(v) = nastav("telefon", v)

    /** Čtyřmístný kód účtu pro ReCaption na PS5 (jen když ho PS5 chce – vestavěné spojení; jako `Prefs.ps5LoginPin`). */
    var kodUctu: String get() = text("kodUctu", ""); set(v) = nastav("kodUctu", v)

    /** Menu vpravo dole: 0 vypnuto (výchozí jako na Androidu), 1 nad seznamem, 2 přes text. */
    var roh: Int get() = cislo("roh", 0).coerceIn(0, 2); set(v) = nastav("roh", v)

    /** Pokyny u předmětů (výchozí vypnuto jako na Androidu). */
    var predmety: Boolean get() = text("predmety", "false") == "true"; set(v) = nastav("predmety", v)

    /** Hlasitost zvuku z PS5 při hraní na PC s vestavěným spojením (0–100 %). */
    var hlasitost: Int get() = cislo("hlasitost", 100).coerceIn(0, 100); set(v) = nastav("hlasitost", v)

    /** Jazyk okna ([TextyPc]): výchozí podle systému – čeština, slovenština, jinak angličtina. */
    var jazykAplikace: String
        get() = text("jazykAplikace", java.util.Locale.getDefault().language.let { l -> if (JAZYKY_OKNA.any { it.first == l }) l else "en" })
        set(v) = nastav("jazykAplikace", v)

    /** Vlastní slovník hráče pro jazyk [lang] (anglicky → překlad, `Glossary.serializeUser`, jako `Prefs.userDict`). */
    fun slovnik(lang: String): String? = p.getProperty("slovnik.$lang")
    fun slovnik(lang: String, v: String?) { if (v.isNullOrBlank()) p.remove("slovnik.$lang") else p.setProperty("slovnik.$lang", v); uloz() }

    /** Čtečka probouzí PS5 z klidového režimu (jako `Prefs.ps5Wake` na Androidu – výchozí vypnuto, zapne ji na účtu pro ReCaption). */
    var probouzet: Boolean get() = text("probouzet", "false") == "true"; set(v) = nastav("probouzet", v)

    /** Rychlejší čtení – jen pás s textem (jako na Androidu od 1.00 výchozí zapnuto). */
    var rychle: Boolean get() = text("rychle", "true") == "true"; set(v) = nastav("rychle", v)

    /** Poloha okna hry na PC (vestavěné spojení): „x,y,š,v,cela“. */
    var hraOkno: String get() = text("hraOkno", ""); set(v) = nastav("hraOkno", v)

    /** Barevná jména mluvčích (výchozí zapnuto jako na Androidu). */
    var jmena: Boolean get() = text("jmena", "true") == "true"; set(v) = nastav("jmena", v)

    fun vzhled() = Vzhled(pismo, pozadi, Color(BARVY[barva].second), tucne, poloha, okraj, original, pokyny, jmena, origPismo,
        if (oblast == "polovina") 0.5f else 2f / 3f)

    /** Oblast čtení titulků: „tretina“ (spodní třetina, výchozí jako na Androidu) / „polovina“ (spodní polovina – titulky výš). */
    var oblast: String get() = text("oblast", "tretina").let { if (it == "polovina") it else "tretina" }; set(v) = nastav("oblast", v)

    /** Obnovit výchozí vzhled (Titulky → dole, jako na Androidu): klíče vzhledu pryč, platí výchozí hodnoty. */
    fun obnovVzhled() {
        listOf("pismo", "origPismo", "pozadi", "barva", "tucne", "poloha", "okraj", "original", "jmena").forEach { p.remove(it) }
        uloz()
    }

    companion object {
        /** Mac je hlavně čtečka pro TV (hra běží na PS5 v TV) – tam je výchozí; ve Windows zůstává hraní na PC. */
        val VYCHOZI_POUZITI = if (Os.mac) "ctecka" else "pc"
        /** Stejné hodnoty jako na Androidu a v TV (`TvSettings.TEXT_SIZES`, `TvSettings.OPACITIES`). */
        val PISMA = cz.recaption.core.TvSettings.TEXT_SIZES
        /** Jazyky okna, které mají texty ([TextyPc]). */
        val JAZYKY_OKNA = listOf("cs" to "Čeština", "sk" to "Slovenčina", "en" to "English", "de" to "Deutsch", "pl" to "Polski",
            "hu" to "Magyar", "uk" to "Українська", "es" to "Español", "fr" to "Français", "it" to "Italiano", "hi" to "हिन्दी")
        /** Stejné hodnoty jako `Prefs.MIN_SHOW_TIMES` / `Prefs.HOLD_TIMES` na Androidu. */
        val MIN_DOBY = listOf(0, 500, 1000, 1500, 2000, 3000)
        val NECHAT_DELE = listOf(0, 500, 1000, 2000)
        val POZADI = cz.recaption.core.TvSettings.OPACITIES
        /** Stejné barvy jako na Android TV (Prefs.TEXT_COLORS). */
        val BARVY = listOf("Bílá" to 0xFFFFFF, "Žlutá" to 0xFFE066, "Zelená" to 0xA8F0A8, "Modrá" to 0x9FD8FF)
        val ZDROJE = listOf("chiaki" to "chiaki-ng v ReCaptionu", "okno" to "Jiný program", "ukazka" to "Ukázková hra")
        val VYSTUPY = listOf("pc" to Os.text("Pruh na PC"), "tv" to "TV LG / Samsung", "oboje" to Os.text("PC i TV"))
        val POUZITI = listOf("pc" to Os.text("Hraji na PC"), "ctecka" to "Čtečka pro TV (hra na PS5 v TV)")
    }
}
