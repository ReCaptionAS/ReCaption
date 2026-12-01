package cz.recaption.core

/**
 * Šablona průvodce nastavením – JEDNO místo pravdy pro webového průvodce (`pomoc/pruvodce.html`) i průvodce v aplikaci
 * (přání majitele 24. 11. 2026: web a aplikace se rozjížděly). Celý průvodce je tu jako data:
 *  - hlavní kroky ([KROKY]) a jejich podkroky v pevném pořadí,
 *  - texty (čeština + angličtina přímo, ostatní jazyky aplikace v [PruvodcePreklady] – appka i web ve všech 11 jazycích, viz [T]),
 *  - kde se co dělá ([Podkrok.kde]: 📱 telefon / 📺 TV / 🎮 konzole / 🌐 web),
 *  - klipy ([Klip] → id `krok-<krok>[-<podkrok>][-<tv>][-<konzole>]`, výběr jako [VideoSteps]),
 *  - podmínky ([Kdy]): pro jakou TV (atv / lg / samsung), konzoli (ps5 / xbox), čím se nastavuje (na: telefon / ovladac / jine / iphone),
 *    jak se ReCaption dostane do Android TV (cesta: telefon / downloader / usb), DeepL (dl: ano / ne), na čem průvodce běží
 *    (beh: web / tv / telefon / pc) a jak se ReCaption dostane do iPhonu (ip: sideloadly / xcode / sidestore, jen web). Co platí jen někde, má [Kdy] výslovně; bez [Kdy] = všude.
 *  - PC (Windows / Mac, zkušební – 27. 11. 2026, přání majitele): `na = pc` = PC čte pro TV LG / Samsung, `tv = pc` = hraní
 *    přímo na PC (bez TV). Jen PS5. `os` = Windows / Mac (od 1. 12. 2026) – volba v podkroku stažení, Mac má vlastní kroky, kde se liší. Průvodce v ReCaptionu pro PC bere texty z podkroků s [Podkrok.pc] ([pcNadpis], [pcRadky]).
 *
 * Web: [webJs] vyrobí `pomoc/pruvodce-data.js` (commitnutý); `pruvodce.html` jen vykreslí, co dostane. Test `PruvodceTest`
 * hlídá, že soubor odpovídá šabloně a že každý klip z `pomoc/videa/kroky.json` patří k podkroku šablony.
 * Přegenerovat: `gradlew -p ReCaption-data/testy test -Ppruvodce` (nebo proměnná prostředí PRUVODCE_ZAPSAT=1 při testu).
 *
 * Texty mohou obsahovat HTML (odkazy, tučné) – web ho vykreslí, aplikace ho bere přes [plain]. Zástupné znaky:
 * `{tv}` = jméno TV (Android TV / TV LG / TV Samsung), `{znacka}` = LG / Samsung.
 */
object Pruvodce {

    /**
     * Text v jazycích: [cs] a [en] vždy, ostatní jazyky aplikace v [jine] (kód [Lang.code]) nebo v [PruvodcePreklady]
     * (podle anglického znění – změna anglického textu = nový překlad, hlídá PruvodceTest). Chybí-li: slovenština bere
     * češtinu (jako web), ostatní angličtinu.
     */
    class T(val cs: String, val en: String, val jine: Map<String, String> = emptyMap()) {
        fun get(lang: String): String = when (lang) {
            "cs" -> cs; "en" -> en
            else -> jine[lang] ?: PruvodcePreklady.get(lang, en) ?: if (lang == "sk") cs else en
        }
    }

    /**
     * Podmínka: každé vyplněné pole musí sedět (uvnitř pole stačí jedna hodnota). [sKlipem] = jen když podkrok má klip.
     * `cesta` se na webu jmenuje `in`.
     */
    data class Kdy(
        val tv: Set<String>? = null, val na: Set<String>? = null, val ko: Set<String>? = null,
        val dl: Set<String>? = null, val cesta: Set<String>? = null, val beh: Set<String>? = null, val sKlipem: Boolean = false,
        val ip: Set<String>? = null, val os: Set<String>? = null,
    ) {
        fun plati(s: Stav, maKlip: Boolean = false): Boolean =
            (tv == null || s.tv in tv) && (na == null || s.na in na) && (ko == null || s.ko in ko) && (dl == null || s.dl in dl) &&
                (cesta == null || s.cesta in cesta) && (beh == null || s.beh in beh) && (!sKlipem || maKlip) && (ip == null || s.ip in ip) &&
                (os == null || s.os in os)
    }

    /**
     * Volby hráče. U LG / Samsungu a Android TV jako displeje čte telefon s Androidem ([na] telefon), zkušebně iPhone
     * ([na] iphone) – viz [normal]. iPhone je jen čtečka (PS5 i Xbox, od 27. 11. 2026): u Android TV s celou appkou se z něj
     * stane web v prohlížeči (čte TV sama). Android TV jako displej s iPhonem (zkušební, 26. 11. 2026 – majitel:
     * průvodce iPhone jako čtečku pro zobrazovač nenabízel): ReCaption TV do TV jen Downloaderem nebo flash diskem
     * (od 27. 11. 2026 i z iPhonu po síti – AtvNahrani.swift); u telefonu s Androidem cesta vždy z telefonu.
     * [ip] = čím se ReCaption nahraje do iPhonu (od 1. 12. 2026, jen web: Sideloadly, Xcode na Macu, SideStore); bez iPhonu vždy výchozí.
     * [os] = jaký počítač u PC (win / mac, od 1. 12. 2026 – Adam: „Mac do průvodce kompletně“, Mac 0.8 = stejná aplikace jako PC 0.8);
     * bez PC vždy výchozí.
     */
    data class Stav(val tv: String, val na: String, val ko: String, val dl: String, val cesta: String, val beh: String = "web", val ip: String = "sideloadly",
                    val os: String = "win") {
        fun normal(): Stav = when {
            // PC: hraní na PC (tv = pc) i čtečka pro LG / Samsung (na = pc) – jen PS5
            tv == "pc" -> copy(na = "pc", ko = "ps5", cesta = "telefon")
            (tv == "lg" || tv == "samsung") && na == "pc" -> copy(ko = "ps5")
            (tv == "lg" || tv == "samsung" || tv == "atv_display") && na == "iphone" -> this
            tv == "atv_display" -> copy(na = "telefon", cesta = "telefon")
            tv != "atv" -> copy(na = "telefon")
            na == "iphone" || na == "pc" -> copy(na = "jine")
            else -> this
        }.let { if (it.na != "iphone" && it.ip != "sideloadly") it.copy(ip = "sideloadly") else it }
            .let { if (it.na != "pc" && it.os != "win") it.copy(os = "win") else it }
    }

    /** Varianta textu: první, jejíž [kdy] platí. */
    class V(val kdy: Kdy?, val t: T)

    class Text(val varianty: List<V>) {
        fun pro(s: Stav, maKlip: Boolean = false): T? = varianty.firstOrNull { it.kdy?.plati(s, maKlip) ?: true }?.t
    }

    class Moznost(val v: String, val nazev: Text, val popis: Text, val vypnuto: Kdy? = null)

    /** Blok obsahu podkroku: p, pozn, dal (➜ věta, od které vede aplikace), ol, ul, qr (obrázek obrazky/qr-<text>.svg), otazka, volby. */
    class Blok(
        val typ: String, val text: Text? = null, val polozky: List<V> = emptyList(), val kdy: Kdy? = null,
        val id: String? = null, val klic: String? = null, val moznosti: List<Moznost> = emptyList(),
    )

    /** Klip podkroku: [pod] = id podkroku v id klipu (null = klip celého kroku). */
    class Klip(val pod: String?, val kdy: Kdy? = null)
    // Klipy obrazovek appky jsou kreslené z appky pro Android – iPhone má jiný vzhled, proto u nich klip jen bez iPhonu
    // (NE_IPH); klipy toho, co se dělá v TV, na PS5 nebo na webu, platí i pro iPhone.

    /**
     * Podkrok. [app] = obrazovka průvodce v aplikaci, kterou podkrok popisuje (MainActivity: langs, device, console, lang,
     * perm, done) – aplikace z něj vezme nadpis a body pod ním ([appNadpis], [appRadky]); ovládací prvky má vlastní.
     */
    class Podkrok(val id: String, val nazev: Text, val kde: Text?, val bloky: List<Blok>, val kdy: Kdy? = null, val klip: Klip? = null, val app: String? = null,
                  /** Obrazovka průvodce v ReCaptionu pro PC ([PC_OBRAZOVKY]). */
                  val pc: String? = null)

    /** Hlavní krok; [id] je i jméno kroku v id klipů. [kdy] = kdy se krok ukáže (jinak se přeskočí a nepočítá). */
    class Krok(val id: String, val nazev: T, val podkroky: List<Podkrok>, val kdy: Kdy? = null)

    // ---------------- pomocníci zápisu ----------------
    private fun set(s: String?) = s?.split(",")?.toSet()
    private fun k(tv: String? = null, na: String? = null, ko: String? = null, dl: String? = null, cesta: String? = null, klip: Boolean = false, beh: String? = null, ip: String? = null,
                  os: String? = null) =
        Kdy(set(tv), set(na), set(ko), set(dl), set(cesta), set(beh), klip, set(ip), set(os))
    /** Jen na webu (aplikace to má jako vlastní ovládací prvek, nebo to v ní nedává smysl). */
    private val JEN_WEB = k(beh = "web")
    private fun tx(cs: String, en: String) = Text(listOf(V(null, T(cs, en))))
    private fun vs(vararg v: V) = Text(v.toList())
    private fun v(kdy: Kdy?, cs: String, en: String) = V(kdy, T(cs, en))
    private fun i(cs: String, en: String, kdy: Kdy? = null) = V(kdy, T(cs, en))
    private fun p(text: Text, kdy: Kdy? = null) = Blok("p", text, kdy = kdy)
    private fun p(cs: String, en: String, kdy: Kdy? = null) = p(tx(cs, en), kdy)
    private fun pozn(cs: String, en: String, kdy: Kdy? = null) = Blok("pozn", tx(cs, en), kdy = kdy)
    private fun pozn(text: Text, kdy: Kdy? = null) = Blok("pozn", text, kdy = kdy)
    private fun dal(cs: String, en: String) = Blok("dal", tx(cs, en))
    private fun ol(vararg p: V, kdy: Kdy? = null) = Blok("ol", polozky = p.toList(), kdy = kdy)
    private fun ul(vararg p: V, kdy: Kdy? = null) = Blok("ul", polozky = p.toList(), kdy = kdy)
    private fun qr(jmeno: String) = Blok("qr", tx(jmeno, jmeno))
    private fun otazka(cs: String, en: String) = Blok("otazka", tx(cs, en))
    private fun volby(id: String, klic: String, vararg m: Moznost) = Blok("volby", id = id, klic = klic, moznosti = m.toList())
    private fun m(v: String, nazev: Text, popis: Text, vypnuto: Kdy? = null) = Moznost(v, nazev, popis, vypnuto)

    // podmínky, které se opakují
    private val LGS = k(tv = "lg,samsung")          // LG / Samsung: čte telefon s Androidem nebo iPhone
    private val ATV = k(tv = "atv")
    // Android TV jako zobrazovač (od 1.3.2–1.3.4): slabší Android TV/box jen ukazuje pruh, čte a překládá jiné
    // zařízení (telefon nebo silnější box) – stejná role jako TV LG/Samsung, jen appka místo webos/tizen přijímače.
    private val ATV_DISPLAY = k(tv = "atv_display")
    // „potřebuje vždy telefon“ skupina (Stav.normal() jim na vynucuje na „telefon“)
    private val POTREBA_TELEFON = k(tv = "lg,samsung,atv_display")
    private val BEZ_ATV = k(tv = "lg,samsung,atv_display,pc")   // volby jen pro Android TV s celou appkou
    private val KAMERA = k(na = "telefon")           // telefon s Androidem a ReCaptionem (u LG / Samsungu, když ne iPhone)
    private val ANDR_LGS = k(tv = "lg,samsung", na = "telefon")   // LG / Samsung, čte telefon s Androidem
    // čte telefon s Androidem a posílá do TV: LG / Samsung i Android TV jako displej (tam je na vždy telefon)
    private val ANDR_CTE = k(tv = "lg,samsung,atv_display", na = "telefon")
    private val IPH = k(na = "iphone")               // LG / Samsung / Android TV jako displej, čte iPhone (zkušební)
    // PC (zkušební): čte PC (čtečka pro LG / Samsung i hraní na PC), jen PS5
    private val PC = k(na = "pc")
    private val PC_CTE = k(tv = "lg,samsung", na = "pc")   // PC čte pro TV LG / Samsung
    private val HRA_PC = k(tv = "pc")                       // hraní přímo na PC, bez TV
    // Windows / Mac (volba os v podkroku stažení, od 1. 12. 2026): Mac má vlastní kroky tam, kde se liší
    private val PC_WIN = k(na = "pc", os = "win")
    private val PC_MAC = k(na = "pc", os = "mac")
    private val HRA_MAC = k(tv = "pc", os = "mac")
    private val NE_PC = k(na = "telefon,ovladac,jine,iphone")
    private val S_TV = k(tv = "atv,lg,samsung,atv_display") // je TV (ne hraní na PC)
    private val PS_TV = k(ko = "ps5", tv = "atv,lg,samsung,atv_display")
    private val NE_IPH = k(na = "telefon,ovladac,jine")
    private val WEBEM = k(na = "telefon,jine")       // DeepL klíč se vkládá na webu / v telefonu, ne ovladačem
    private val PS = k(ko = "ps5")
    private val XBOX = k(ko = "xbox")

    // kde se to dělá
    private val TEL = T("📱 telefon", "📱 phone")
    private val TV = T("📺 TV", "📺 TV")
    private val PS5 = T("🎮 PS5", "🎮 PS5")
    private val TEL_TV = T("📱 telefon + 📺 TV", "📱 phone + 📺 TV")
    private val WEB = T("📱 telefon / 💻 počítač", "📱 phone / 💻 computer")
    private val IPHONE = T("📱 iPhone", "📱 iPhone")
    private val POCITAC = T("💻 počítač", "💻 computer")
    private val PC_TV = T("💻 počítač + 📺 TV", "💻 computer + 📺 TV")
    private val MAC_K = T("💻 Mac", "💻 Mac")
    private fun kde(t: T) = Text(listOf(V(null, t)))
    /** Počítač – u Macu „💻 Mac“. */
    private val KDE_PC = Text(listOf(V(PC_MAC, MAC_K), V(null, POCITAC)))
    private val KDE_PC_TV = Text(listOf(V(PC_MAC, T("💻 Mac + 📺 TV", "💻 Mac + 📺 TV")), V(null, PC_TV)))
    /** Kde je aplikace: u LG / Samsungu a Android TV jako displeje telefon (nebo iPhone), u Android TV televize. */
    private val KDE_APP = Text(listOf(V(PC_MAC, MAC_K), V(PC, POCITAC), V(IPH, IPHONE), V(POTREBA_TELEFON, TEL), V(null, TV)))
    /** Kde se páruje PS5: iPhone, telefon s aplikací, stránka TV v prohlížeči, nebo TV ovladačem. */
    private val APP_PAR = listOf(V(PC_MAC, MAC_K), V(PC, POCITAC), V(IPH, IPHONE), V(KAMERA, TEL), V(k(na = "jine"), T("📺 TV / 💻 stránka TV", "📺 TV / 💻 TV page")), V(null, TV))

    private const val APK = "<a class=\"stahnout\" href=\"https://recaption.pages.dev/stahnout/telefon\">⬇ ReCaption.apk</a>"
    /** Varianta appky pro Android TV / box (od 1.3.2, Play Protect) – USB cesta do TV; telefon dostane [APK]. */
    private const val APK_TV = "<a class=\"stahnout\" href=\"https://recaption.pages.dev/stahnout/tv\">⬇ ReCaption-TV.apk</a>"
    private val DAL_TV = dal("Dál podle průvodce v TV.", "From here, follow the guide on the TV.")

    /** Společné texty stránky (záhlaví, postup, tlačítka). */
    val UI: Map<String, T> = linkedMapOf(
        "title" to T("Průvodce nastavením · ReCaption", "Setup guide · ReCaption"),
        "desc" to T("Průvodce nastavením ReCaptionu krok za krokem – Android TV, LG, Samsung, PlayStation 5, Xbox.",
            "Step-by-step setup guide for ReCaption – Android TV, LG, Samsung, PlayStation 5, Xbox."),
        "nav_jak" to T("Jak to funguje", "How it works"), "nav_pruvodce" to T("Průvodce", "Setup guide"), "nav_kafe" to T(" Podpořit", " Support"),
        "nav_stahnout" to T("Stáhnout", "Download"), "bok" to T("Kroky jako v aplikaci", "Steps as in the app"),
        "pata" to T("Aplikace není produktem společnosti Sony Interactive Entertainment ani Microsoftu.", "This app is not a product of Sony Interactive Entertainment or Microsoft."),
        "qr" to T("naskenovat telefonem", "scan with the phone"),
        "uvod" to T("Stejné kroky jako průvodce v aplikaci. U každého kroku je vidět, kde se dělá: 📱 telefon, 📺 TV, 🎮 konzole.",
            "The same steps as the guide in the app. Each step shows where it's done: 📱 phone, 📺 TV, 🎮 console."),
        "krok" to T("Krok ", "Step "), "z" to T(" z ", " of "), "podkrok" to T("podkrok ", "sub-step "), "hotovo" to T("Hotovo", "Done"),
        "zpet" to T("← Zpět", "← Back"), "dokoncit" to T("Dokončit ✓", "Finish ✓"), "na_hotovo" to T("Hotovo →", "Done →"), "dal" to T("Pokračovat →", "Continue →"),
        "prehled" to T("Co je potřeba", "What you need"), "prehled_krok" to T("Před začátkem", "Before you start"),
        "prehled_uvod" to T("Co si připravit – podle TV.", "What to get ready – by TV type."),
        "nepovinne" to T("nepovinné", "optional"), "zacit" to T("Začít →", "Start →"), "prehled_bok" to T("i", "i"),
        "tv_atv" to T("Android TV", "Android TV"), "tv_lg" to T("TV LG", "LG TV"), "tv_samsung" to T("TV Samsung", "Samsung TV"),
        "tv_atv_display" to T("Android TV", "Android TV"), "tv_pc" to T("PC", "PC"),
    )

    // ---------------- 0 · Začínáme (jen web: co se děje před spuštěním ReCaptionu) ----------------
    // Texty pro běžného hráče (přání majitele 24. 11. 2026): krátké body „co zmáčknout, co zavřít, co zkopírovat“,
    // nic o tom, jak to funguje uvnitř; co aplikace udělá sama, nanejvýš jednou větou. Netyká se ani nevyká (infinitiv).

    private val PLAY_PROTECT = i("Když se ukáže <b>Play Protect</b>: <b>Další podrobnosti</b> → <b>Přesto nainstalovat</b>.",
        "If <b>Play Protect</b> appears: <b>More details</b> → <b>Install anyway</b>.")
    // Play Protect hlásí appku jako neznámou (přání majitele 26. 11. 2026, po screenshotu „Doporučujeme kontrolu
    // aplikace“): oprávnění REQUEST_INSTALL_PACKAGES / UPDATE_PACKAGES_WITHOUT_USER_ACTION appce dovolí nabídnout
    // aktualizaci přímo v ní (tlačítko Aktualizovat na Domů), ať se při každé nové verzi nemusí znovu stahovat
    // a instalovat celý soubor ručně – Play Protect to u appek mimo obchod bere jako podezřelé samo o sobě.
    private val PLAY_PROTECT_PROC = pozn(
        "Proč appka o tohle žádá? Umí se sama aktualizovat na novou verzi přímo v sobě (tlačítko Aktualizovat na Domů), ať se při každé nové verzi nemusí znovu stahovat a instalovat celý soubor ručně.",
        "Why does the app ask for this? It can update itself to a new version from inside the app (the Update button on Home), so a new file doesn't need to be downloaded and installed by hand every time.")
    /** Instalace ReCaptionu do telefonu (APK z prohlížeče) – stejné kroky ve dvou podkrocích. */
    private val DO_TELEFONU_KROKY = ol(
        i("$APK – otevřít v telefonu a stáhnout.", "$APK – open on the phone and download."),
        i("Klepnout na stažený soubor (v oznámení, nebo Soubory → Stažené).", "Tap the downloaded file (in the notification, or Files → Downloads)."),
        i("Když se telefon zeptá: <b>Nastavení</b> → zapnout <b>Povolit z tohoto zdroje</b> → Zpět.", "If the phone asks: <b>Settings</b> → turn on <b>Allow from this source</b> → Back."),
        PLAY_PROTECT,
        i("<b>Instalovat</b> → <b>Otevřít</b>.", "<b>Install</b> → <b>Open</b>."),
    )
    private val N_DO_TELEFONU = tx("ReCaption do telefonu", "ReCaption on the phone")
    private val PLAY_PROTECT_VYPNOUT = pozn(
        "Ta možnost tam není? Vypnout kontrolu Play Protect – <b>Google TV:</b> Nastavení → Soukromí → Zabezpečení → vypnout „Scan apps with Play Protect“. <b>Starší TV:</b> Google Play → ikona účtu → Play Protect → ozubené kolo → vypnout. Po instalaci zase zapnout.",
        "That option isn't there? Turn off Play Protect scanning – <b>Google TV:</b> Settings → Privacy → Security → turn off “Scan apps with Play Protect”. <b>Older TV:</b> Google Play → account icon → Play Protect → gear icon → turn off. Turn it back on after installing.")
    private val SESTAVENI = pozn("Položka chybí? Nastavení → Systém → Informace → 7× zmáčknout <b>Sestavení</b>, pak znovu.",
        "Option missing? Settings → System → About → press <b>Build</b> 7 times, then try again.")

    // ---------------- iPhone (zkušební – 26. 11. 2026, přání majitele) ----------------
    // ReCaption pro iPhone (ios/) = čtečka pro TV LG / Samsung místo telefonu s Androidem (na = iphone). Do iPhonu se nahrává
    // s Apple ID zdarma (platí 7 dní) jednou ze tří cest (volba ip, od 1. 12. 2026 – Adam): Sideloadly z počítače, Xcode na Macu
    // (sestavení z kódu) nebo SideStore (počítač jen jednou, podpis se obnovuje v iPhonu; ReCaption-data navrhy/iphone-sidestore.md).
    // Zjištění k Sideloadly (zdroje, limity, chyby) jsou v ReCaption-data dokumenty/ios/CTI-ME.md#zdarma. Do TV LG nahraje ReCaption
    // iPhone sám (zkušební); do TV Samsung ne – tam jednou telefon s Androidem (Apps2Samsung) nebo počítač (Tizen Studio).
    private val PC_IPHONE = T("💻 počítač + 📱 iPhone", "💻 computer + 📱 iPhone")
    private val MAC_IPHONE = T("💻 Mac + 📱 iPhone", "💻 Mac + 📱 iPhone")
    private const val IPA = "<a class=\"stahnout\" href=\"https://recaption.pages.dev/d/ios/ReCaption-iPhone.ipa\">⬇ ReCaption-iPhone.ipa</a>"
    private const val SIDELOADLY = "<a href=\"https://sideloadly.io\" target=\"_blank\" rel=\"noopener\">Sideloadly</a>"
    private const val ITUNES = "<a href=\"https://www.apple.com/itunes/download/win64\" target=\"_blank\" rel=\"noopener\">iTunes ze stránek Apple</a>"
    private const val ITUNES_EN = "<a href=\"https://www.apple.com/itunes/download/win64\" target=\"_blank\" rel=\"noopener\">iTunes from Apple's website</a>"
    private const val ILOADER = "<a href=\"https://github.com/nab138/iloader/releases\" target=\"_blank\" rel=\"noopener\">iloader</a>"
    private const val BREW = "<a href=\"https://brew.sh\" target=\"_blank\" rel=\"noopener\">brew.sh</a>"
    /** Zdroj aplikací ReCaption pro SideStore (R2 ios/sidestore.json, obnovuje ReCaption-data ci/sidestore/zdroj.py při vydání iPhonu). */
    private const val ZDROJ = "https://recaption.pages.dev/d/ios/sidestore.json"
    private const val ZDROJ_TL = "<a class=\"stahnout\" href=\"sidestore://source?url=$ZDROJ\">➕ Přidat do SideStore</a>"
    private const val ZDROJ_TL_EN = "<a class=\"stahnout\" href=\"sidestore://source?url=$ZDROJ\">➕ Add to SideStore</a>"
    private val DAL_IPHONE = dal("Dál podle průvodce v iPhonu.", "From here, follow the guide on the iPhone.")
    private val SL = k(na = "iphone", ip = "sideloadly")
    private val XC = k(na = "iphone", ip = "xcode")
    private val SS = k(na = "iphone", ip = "sidestore")
    private val MISTNI_SIT = pozn("PS5 nebo TV se nenajde? Nastavení iPhonu → ReCaption → zapnout <b>Místní síť</b>. Když tam přepínač není, ReCaption smazat a nahrát znovu – dotaz se ukáže při prvním otevření. iPhone a PS5 musí být na stejné Wi‑Fi (ne síť pro hosty), bez VPN a bez <b>Soukromého přenosu iCloud</b>. PS5 jde zadat i ručně: na PS5 Nastavení → Síť → Stav připojení → <b>Adresa IPv4</b>.", "PS5 or TV not found? iPhone Settings → ReCaption → turn on <b>Local Network</b>. If the switch isn't there, delete ReCaption and install it again – the question appears when it's first opened. The iPhone and the PS5 must be on the same Wi‑Fi (not a guest network), without a VPN and without <b>iCloud Private Relay</b>. The PS5 can also be entered by hand: on the PS5 Settings → Network → Connection Status → <b>IPv4 Address</b>.")
    private val IPHONE_KROKY = listOf(
        Podkrok("iphone", tx("ReCaption do iPhonu (zkušební)", "ReCaption on the iPhone (experimental)"), vs(v(XC, "💻 Mac + 📱 iPhone", "💻 Mac + 📱 iPhone"), v(null, "💻 počítač + 📱 iPhone", "💻 computer + 📱 iPhone")), listOf(
            p(vs(v(ATV_DISPLAY, "Zkušební verze. iPhone čte a překládá titulky, ReCaption TV v TV je jen ukazuje.", "Experimental version. The iPhone reads and translates the subtitles, ReCaption TV on the TV only shows them."),
                v(null, "Zkušební verze. iPhone čte titulky pro TV LG / Samsung místo telefonu s Androidem.", "Experimental version. The iPhone reads the subtitles for an LG / Samsung TV instead of an Android phone."))),
            p("Jak nahrát ReCaption do iPhonu? Všechny cesty jsou zdarma, s běžným Apple ID.", "How to install ReCaption on the iPhone? All ways are free, with a normal Apple ID."),
            volby("v-ip", "ip",
                m("sideloadly", tx("💻 Sideloadly (Windows / Mac)", "💻 Sideloadly (Windows / Mac)"), tx("nejjednodušší – napoprvé asi 15 minut, každých 7 dní znovu z počítače", "the simplest – about 15 minutes the first time, again from the computer every 7 days")),
                m("xcode", tx("🍎 Xcode (jen Mac)", "🍎 Xcode (Mac only)"), tx("nástroj Applu – aplikace se sestaví z kódu, napoprvé asi hodina, každých 7 dní znovu z Macu", "Apple's tool – the app is built from the code, about an hour the first time, again from the Mac every 7 days")),
                m("sidestore", tx("📲 SideStore (novější)", "📲 SideStore (newer)"), tx("bez nahrávání každých 7 dní – obnovuje se v iPhonu, počítač jen jednou", "no reinstalling every 7 days – it renews on the iPhone, the computer only once"))),
            ul(i("Počítač s Windows 10 / 11 nebo Mac.", "A computer with Windows 10 / 11 or a Mac.", k(na = "iphone", ip = "sideloadly,sidestore")),
                i("Mac s aktuálním macOS a asi 20 GB volného místa (Xcode a sestavení).", "A Mac with an up-to-date macOS and about 20 GB of free space (Xcode and the build).", XC),
                i("Kabel, kterým se iPhone nabíjí, zapojený do počítače.", "The cable the iPhone charges with, plugged into the computer."),
                i("Apple ID (e-mail a heslo jako v App Storu) – zdarma, žádný placený účet.", "An Apple ID (e-mail and password as in the App Store) – free, no paid account."),
                i("iPhone po ruce – při přihlášení na něj přijde kód.", "The iPhone at hand – a code arrives on it when signing in.")),
            pozn(vs(v(SL, "Aplikace platí 7 dní, pak se nahraje znovu stejně (jde i samo přes Wi‑Fi).", "The app is valid for 7 days, then it's installed again the same way (it can also happen by itself over Wi‑Fi)."),
                v(XC, "Aplikace platí 7 dní, pak se v Xcode znovu zmáčkne ▶.", "The app is valid for 7 days, then press ▶ in Xcode again."),
                v(null, "Novější cesta – s ReCaptionem zatím málo vyzkoušená. Aplikace platí 7 dní a SideStore ji v iPhonu prodlužuje sám (s aplikací LocalDevVPN). Když nejde, zbývá Sideloadly.", "A newer way – not yet tried much with ReCaption. The app is valid for 7 days and SideStore renews it on the iPhone by itself (with the LocalDevVPN app). If it doesn't work, Sideloadly remains."))),
            pozn(vs(v(XC, "Apple ID se zadává jen do Xcode – posílá ho jen Applu.", "The Apple ID is entered only into Xcode – it sends it only to Apple."),
                v(null, "Apple ID a heslo posílá Sideloadly jen Applu. Kdo nechce použít svoje hlavní Apple ID, založí si zdarma druhé (appleid.apple.com) jen pro tohle.", "Sideloadly sends the Apple ID and password only to Apple. Anyone who doesn't want to use their main Apple ID can create a second one for free (appleid.apple.com) just for this.")), kdy = k(na = "iphone", ip = "sideloadly,xcode")),
            pozn("iloader a SideStore posílají Apple ID a heslo jen Applu. Kdo nechce použít svoje hlavní Apple ID, založí si zdarma druhé (appleid.apple.com) jen pro tohle.", "iloader and SideStore send the Apple ID and password only to Apple. Anyone who doesn't want to use their main Apple ID can create a second one for free (appleid.apple.com) just for this.", SS),
        ), kdy = IPH),

        // ---- Sideloadly ----
        Podkrok("iphone-programy", tx("Programy v počítači", "Programs on the computer"), kde(T("💻 počítač", "💻 computer")), listOf(
            p("<b>Windows</b>", "<b>Windows</b>"),
            ol(i("Jsou v počítači iTunes nebo iCloud z Microsoft Storu? Odinstalovat (Nastavení → Aplikace).", "Are iTunes or iCloud from the Microsoft Store on the computer? Uninstall them (Settings → Apps)."),
                i("Nainstalovat $ITUNES.", "Install $ITUNES_EN."),
                i("Nainstalovat iCloud ze stránek Apple – odkaz je na stránce $SIDELOADLY.", "Install iCloud from Apple's website – the link is on the $SIDELOADLY page."),
                i("Na stránce $SIDELOADLY stáhnout verzi pro Windows a nainstalovat.", "On the $SIDELOADLY page download the Windows version and install it."),
                i("Restartovat počítač.", "Restart the computer.")),
            p("<b>Mac</b>", "<b>Mac</b>"),
            ol(i("Na stránce $SIDELOADLY stáhnout verzi pro macOS (.dmg).", "On the $SIDELOADLY page download the macOS version (.dmg)."),
                i("Ve složce <b>Stažené soubory</b> stažený soubor dvakrát kliknout – otevře se okno.", "In the <b>Downloads</b> folder double-click the downloaded file – a window opens."),
                i("V okně přetáhnout ikonu Sideloadly na složku <b>Aplikace</b>.", "In the window drag the Sideloadly icon onto the <b>Applications</b> folder."),
                i("Finder → <b>Aplikace</b> → Sideloadly dvakrát kliknout.", "Finder → <b>Applications</b> → double-click Sideloadly."),
                i("Hlásí, že vývojáře nejde ověřit? <b>OK</b> → Nastavení systému → Soukromí a zabezpečení → dole <b>Přesto otevřít</b> → heslo Macu.", "Says the developer can't be verified? <b>OK</b> → System Settings → Privacy &amp; Security → at the bottom <b>Open Anyway</b> → the Mac password."),
                i("Ptá se Mac, jestli Sideloadly něco povolit? <b>Povolit</b>.", "The Mac asks whether to allow something for Sideloadly? <b>Allow</b>.")),
            pozn("Vždy nejnovější Sideloadly – starší verze se často nepřihlásí.", "Always the latest Sideloadly – older versions often fail to sign in."),
        ), kdy = SL),
        Podkrok("iphone-nahrat", tx("Nahrát do iPhonu", "Install on the iPhone"), kde(PC_IPHONE), listOf(
            ol(i("$IPA – stáhnout do počítače.", "$IPA – download it to the computer."),
                i("iPhone připojit kabelem k počítači a odemknout.", "Connect the iPhone to the computer with the cable and unlock it."),
                i("Mac se ptá <b>Povolit připojení příslušenství?</b> → <b>Povolit</b>.", "The Mac asks <b>Allow accessory to connect?</b> → <b>Allow</b>."),
                i("V iPhonu <b>Důvěřovat tomuto počítači?</b> → <b>Důvěřovat</b> → zadat kód iPhonu.", "On the iPhone <b>Trust This Computer?</b> → <b>Trust</b> → enter the iPhone passcode."),
                i("Spustit Sideloadly – nahoře se ukáže jméno iPhonu.", "Start Sideloadly – the iPhone's name appears at the top."),
                i("Soubor ReCaption-iPhone.ipa přetáhnout do okna Sideloadly.", "Drag the ReCaption-iPhone.ipa file into the Sideloadly window."),
                i("Do políčka Apple ID napsat e-mail Apple ID → <b>Start</b>.", "Type the Apple ID e-mail into the Apple ID field → <b>Start</b>."),
                i("Napsat heslo Apple ID (běžné heslo).", "Type the Apple ID password (the normal password)."),
                i("V iPhonu <b>Povolit</b> → šestimístný kód opsat do Sideloadly.", "On the iPhone <b>Allow</b> → copy the six-digit code into Sideloadly."),
                i("Počkat na <b>Done</b> – kabel do té doby neodpojovat.", "Wait for <b>Done</b> – don't unplug the cable until then.")),
            p("<b>Když Sideloadly nejde:</b>", "<b>If Sideloadly doesn't work:</b>"),
            ul(i("<b>Přihlášení Apple ID selhává</b> (<b>-80045</b>, <b>anisette</b>, <b>Guru Meditation</b>): nejnovější Sideloadly; v <b>Advanced options</b> přepnout Anisette na <b>Local</b> nebo <b>Fake Anisette</b>; jiné Apple ID.", "<b>Apple ID sign-in fails</b> (<b>-80045</b>, <b>anisette</b>, <b>Guru Meditation</b>): the latest Sideloadly; in <b>Advanced options</b> switch Anisette to <b>Local</b> or <b>Fake Anisette</b>; another Apple ID."),
                i("Heslo: běžné heslo Apple ID a pak kód z iPhonu (dvoufázové ověření). Heslo pro aplikace (app-specific) s Apple ID zdarma nefunguje.", "Password: the normal Apple ID password and then the code from the iPhone (two-factor authentication). An app-specific password doesn't work with a free Apple ID."),
                i("Jméno iPhonu se neukáže (<b>no devices detected</b>): v iPhonu znovu <b>Důvěřovat</b>, restartovat počítač, jiný kabel nebo zásuvka USB. Windows: iTunes a iCloud ze stránek Applu, ne z Microsoft Storu; iPhone jednou otevřít v iTunes. Mac: iPhone jednou otevřít ve Finderu v bočním panelu.", "The iPhone's name doesn't appear (<b>no devices detected</b>): <b>Trust</b> again on the iPhone, restart the computer, another cable or USB port. Windows: iTunes and iCloud from Apple's website, not from the Microsoft Store; open the iPhone once in iTunes. Mac: open the iPhone once in the Finder sidebar."),
                i("Mac: když Sideloadly iPhone nevidí ani po odemčení a <b>Důvěřovat</b> ve Finderu, nainstalovat z App Storu <b>Xcode</b>, jednou ho otevřít a nechat doinstalovat dodatečné součásti. Pak už Sideloadly iPhone uvidí i bez spuštěného Xcode.", "Mac: if Sideloadly still doesn't see the iPhone after unlocking and <b>Trust</b> in Finder, install <b>Xcode</b> from the App Store, open it once and let it install the additional components. After that Sideloadly sees the iPhone even without Xcode running."),
                i("<b>LOCKDOWN_E_INVALID_HOST_ID</b>: v iPhonu znovu <b>Důvěřovat</b>, restartovat počítač s připojeným iPhonem.", "<b>LOCKDOWN_E_INVALID_HOST_ID</b>: <b>Trust</b> again on the iPhone, restart the computer with the iPhone connected."),
                i("<b>Bundle ID</b> obsazené? <b>Advanced options</b> → změnit Bundle ID → znovu <b>Start</b>.", "<b>Bundle ID</b> taken? <b>Advanced options</b> → change the Bundle ID → <b>Start</b> again."),
                i("Limity Apple ID zdarma: nejvýš <b>3 takové aplikace</b> v iPhonu (<b>maximum number of installed apps</b> – jednu smazat) a <b>10 nových za 7 dní</b> (<b>10 App IDs</b> – počkat pár dní, nebo jiné Apple ID).", "Free Apple ID limits: at most <b>3 such apps</b> on the iPhone (<b>maximum number of installed apps</b> – delete one) and <b>10 new ones per 7 days</b> (<b>10 App IDs</b> – wait a few days, or use another Apple ID)."),
                i("<b>no longer valid</b>: zkontrolovat datum a čas v počítači i v iPhonu.", "<b>no longer valid</b>: check the date and time on the computer and the iPhone.")),
            pozn("Nic z toho nepomohlo? Na Macu jde cesta <b>Xcode</b>, jinak <b>SideStore</b> – volba v 0.1.", "None of this helped? On a Mac there's the <b>Xcode</b> way, otherwise <b>SideStore</b> – the choice in 0.1."),
        ), kdy = SL, klip = Klip("sideloadly")),

        // ---- Xcode (Mac) – převzato ze skryté stránky iphone-test (smazaná 1. 12. 2026) ----
        Podkrok("iphone-xcode", tx("Xcode v Macu", "Xcode on the Mac"), kde(T("💻 Mac", "💻 Mac")), listOf(
            ol(i("Z App Storu nainstalovat <b>Xcode</b> (zdarma, kolem 10 GB).", "Install <b>Xcode</b> from the App Store (free, about 10 GB)."),
                i("Xcode jednou otevřít a nechat doinstalovat součásti a <b>iOS</b> (jinak Xcode → Settings → <b>Components</b>).", "Open Xcode once and let it install the components and <b>iOS</b> (otherwise Xcode → Settings → <b>Components</b>)."),
                i("Otevřít <b>Terminál</b> a nainstalovat Homebrew – příkaz je na $BREW (vložit do Terminálu, heslo Macu).", "Open <b>Terminal</b> and install Homebrew – the command is on $BREW (paste it into Terminal, the Mac password)."),
                i("V Terminálu nainstalovat Javu 17: <code>brew install --cask temurin@17</code>", "In Terminal install Java 17: <code>brew install --cask temurin@17</code>"),
                i("Xcode → Settings → <b>Accounts</b> → <b>+</b> → Apple Account → přihlásit Apple ID. Vznikne „Personal Team“ zdarma.", "Xcode → Settings → <b>Accounts</b> → <b>+</b> → Apple Account → sign in with the Apple ID. A free “Personal Team” is created.")),
        ), kdy = XC),
        Podkrok("iphone-xcode-pripojit", tx("iPhone a Xcode", "The iPhone and Xcode"), kde(MAC_IPHONE), listOf(
            ol(i("iPhone připojit kabelem k Macu a odemknout. Mac se ptá na připojení příslušenství → <b>Povolit</b>.", "Connect the iPhone to the Mac with the cable and unlock it. The Mac asks about connecting an accessory → <b>Allow</b>."),
                i("V iPhonu <b>Důvěřovat tomuto počítači?</b> → <b>Důvěřovat</b> → zadat kód iPhonu.", "On the iPhone <b>Trust This Computer?</b> → <b>Trust</b> → enter the iPhone passcode."),
                i("V Xcode: <b>Window</b> → <b>Devices and Simulators</b> – vlevo se ukáže iPhone. Počkat, až Xcode iPhone připraví.", "In Xcode: <b>Window</b> → <b>Devices and Simulators</b> – the iPhone appears on the left. Wait until Xcode has prepared the iPhone."),
                i("Teď se v iPhonu ukáže <b>Režim pro vývojáře</b> – zapnout ho podle dalšího podkroku hned, než se v Xcode zmáčkne ▶.", "Now <b>Developer Mode</b> appears on the iPhone – turn it on as in the next sub-step right away, before pressing ▶ in Xcode.")),
        ), kdy = XC),

        // ---- SideStore – podle ReCaption-data navrhy/iphone-sidestore.md ----
        Podkrok("iphone-sidestore", tx("Připravit SideStore", "Prepare SideStore"), kde(PC_IPHONE), listOf(
            p("<b>Počítač</b> (jen jednou)", "<b>Computer</b> (only once)"),
            ol(i("Windows: nainstalovat $ITUNES (ne z Microsoft Storu). Mac nic navíc nepotřebuje.", "Windows: install $ITUNES_EN (not from the Microsoft Store). A Mac needs nothing extra."),
                i("Stáhnout a nainstalovat $ILOADER (Windows <code>.msi</code>, Mac <code>.dmg</code>; na Macu při prvním otevření Nastavení systému → Soukromí a zabezpečení → <b>Přesto otevřít</b>).", "Download and install $ILOADER (Windows <code>.msi</code>, Mac <code>.dmg</code>; on a Mac on first opening System Settings → Privacy &amp; Security → <b>Open Anyway</b>).")),
            p("<b>iPhone</b>", "<b>iPhone</b>"),
            ol(i("Z App Storu nainstalovat <b>LocalDevVPN</b>, otevřít → <b>Connect</b> → povolit přidání VPN. VPN vede jen do iPhonu samotného.", "Install <b>LocalDevVPN</b> from the App Store, open it → <b>Connect</b> → allow adding the VPN. The VPN only leads to the iPhone itself.")),
            p("<b>Nahrát SideStore</b>", "<b>Install SideStore</b>"),
            ol(i("iPhone připojit kabelem, odemknout, v iPhonu <b>Důvěřovat</b> → zadat kód iPhonu.", "Connect the iPhone with the cable, unlock it, on the iPhone <b>Trust</b> → enter the iPhone passcode."),
                i("V iloaderu se přihlásit Apple ID (e-mail přesně, i s velkými písmeny), heslem a kódem, který přijde do iPhonu.", "In iloader sign in with the Apple ID (the e-mail exactly, including capital letters), the password and the code that arrives on the iPhone."),
                i("Vybrat iPhone → <b>Install SideStore (Stable)</b>. Počkat na hotovo – iloader dá do iPhonu i párovací soubor.", "Choose the iPhone → <b>Install SideStore (Stable)</b>. Wait until it's done – iloader also puts the pairing file on the iPhone.")),
            pozn("Přihlášení v iloaderu hlásí <b>-80045</b>? Počkat pár minut a zkusit znovu, nebo jiné Apple ID. Časté pokusy Apple na chvíli blokuje.", "Sign-in in iloader says <b>-80045</b>? Wait a few minutes and try again, or use another Apple ID. Apple briefly blocks frequent attempts."),
        ), kdy = SS),

        // ---- společné: Režim pro vývojáře a důvěra (všechny tři cesty) ----
        Podkrok("iphone-povolit", tx("Povolit v iPhonu", "Allow on the iPhone"), kde(IPHONE), listOf(
            ol(i("Nastavení → Soukromí a zabezpečení → úplně dole <b>Režim pro vývojáře</b> → zapnout.", "Settings → Privacy &amp; Security → at the very bottom <b>Developer Mode</b> → turn on."),
                i("<b>Restartovat</b> – iPhone se vypne a zapne.", "<b>Restart</b> – the iPhone turns off and on."),
                i("Po restartu odemknout → <b>Zapnout</b> → zadat kód iPhonu.", "After the restart unlock it → <b>Turn On</b> → enter the iPhone passcode.")),
            pozn(vs(v(XC, "<b>Režim pro vývojáře v seznamu chybí?</b> Ukáže se až po připojení k Xcode: iPhone kabelem → Xcode → <b>Window → Devices and Simulators</b> → v iPhonu <b>Důvěřovat</b>. Pak Nastavení zavřít a otevřít znovu. Nezaměnit s <b>Režimem blokování</b> – ten se nezapíná.", "<b>Developer Mode missing from the list?</b> It appears only after connecting to Xcode: the iPhone by cable → Xcode → <b>Window → Devices and Simulators</b> → <b>Trust</b> on the iPhone. Then close Settings and open them again. Don't confuse it with <b>Lockdown Mode</b> – that one stays off."),
                v(SS, "<b>Režim pro vývojáře v seznamu chybí?</b> Ukáže se až po nahrání SideStore iloaderem (předchozí podkrok), nebo po jednom připojení k Macu s Xcode: Xcode → <b>Window → Devices and Simulators</b> → v iPhonu <b>Důvěřovat</b>. Pak Nastavení zavřít a otevřít znovu. Nezaměnit s <b>Režimem blokování</b> – ten se nezapíná.", "<b>Developer Mode missing from the list?</b> It appears only after SideStore is installed with iloader (previous sub-step), or after connecting once to a Mac with Xcode: Xcode → <b>Window → Devices and Simulators</b> → <b>Trust</b> on the iPhone. Then close Settings and open them again. Don't confuse it with <b>Lockdown Mode</b> – that one stays off."),
                v(null, "<b>Režim pro vývojáře v seznamu chybí?</b> Ukáže se až po prvním pokusu o nahrání v Sideloadly (i nepovedeném), nebo po jednom připojení k Macu s Xcode: iPhone kabelem → Xcode → <b>Window → Devices and Simulators</b> → v iPhonu <b>Důvěřovat</b>. Pak Nastavení zavřít a otevřít znovu. Nezaměnit s <b>Režimem blokování</b> – ten se nezapíná.", "<b>Developer Mode missing from the list?</b> It appears only after the first attempt to install with Sideloadly (even a failed one), or after connecting once to a Mac with Xcode: the iPhone by cable → Xcode → <b>Window → Devices and Simulators</b> → <b>Trust</b> on the iPhone. Then close Settings and open them again. Don't confuse it with <b>Lockdown Mode</b> – that one stays off."))),
            p("<b>Důvěřovat vývojáři</b>", "<b>Trust the developer</b>", kdy = k(na = "iphone", ip = "sideloadly,sidestore")),
            ol(i("Nastavení → Obecné → <b>Správa VPN a zařízení</b>.", "Settings → General → <b>VPN &amp; Device Management</b>."),
                i("Klepnout na e-mail Apple ID → <b>Důvěřovat</b> → znovu <b>Důvěřovat</b>.", "Tap the Apple ID e-mail → <b>Trust</b> → <b>Trust</b> again."),
                i("Na ploše otevřít ReCaption → přístup k <b>místní síti</b> povolit.", "Open ReCaption on the Home Screen → allow access to the <b>local network</b>.", SL),
                kdy = k(na = "iphone", ip = "sideloadly,sidestore")),
            MISTNI_SIT.let { Blok(it.typ, it.text, kdy = SL) },
        ), kdy = IPH),

        // ---- Xcode: sestavení (po Režimu pro vývojáře) ----
        Podkrok("iphone-xcode-sestavit", tx("Sestavit a nahrát", "Build and install"), kde(MAC_IPHONE), listOf(
            p("<b>1. Kód (Terminál)</b>", "<b>1. The code (Terminal)</b>"),
            ol(i("<code>git clone https://github.com/ReCaptionAS/ReCaption.git</code>", "<code>git clone https://github.com/ReCaptionAS/ReCaption.git</code>"),
                i("<code>cd ReCaption &amp;&amp; bash ios/priprav.sh</code> – napoprvé 10–20 minut. Ptá se na vývojářské nástroje? Potvrdit.", "<code>cd ReCaption &amp;&amp; bash ios/priprav.sh</code> – 10–20 minutes the first time. Asks about developer tools? Confirm."),
                i("<code>open ios/ReCaption.xcodeproj</code> – otevře se Xcode.", "<code>open ios/ReCaption.xcodeproj</code> – Xcode opens.")),
            p("<b>2. Podpis a nahrání (Xcode)</b>", "<b>2. Signing and installing (Xcode)</b>"),
            ol(i("Vlevo projekt <b>ReCaption</b> → target <b>ReCaption</b> → <b>Signing &amp; Capabilities</b> → <b>Team</b>: své jméno (Personal Team).", "On the left the <b>ReCaption</b> project → <b>ReCaption</b> target → <b>Signing &amp; Capabilities</b> → <b>Team</b>: your name (Personal Team)."),
                i("Hlásí obsazený <b>Bundle Identifier</b>? Změnit na jedinečný, např. <code>cz.recaption.prijmeni</code>.", "Says the <b>Bundle Identifier</b> is taken? Change it to a unique one, e.g. <code>cz.recaption.surname</code>."),
                i("Nahoře vybrat jako cíl svůj iPhone (ne simulátor) → <b>▶</b> (Run).", "At the top choose your iPhone as the target (not a simulator) → <b>▶</b> (Run)."),
                i("V iPhonu Nastavení → Obecné → <b>Správa VPN a zařízení</b> → e-mail Apple ID → <b>Důvěřovat</b>. V Xcode znovu ▶.", "On the iPhone Settings → General → <b>VPN &amp; Device Management</b> → the Apple ID e-mail → <b>Trust</b>. Press ▶ in Xcode again."),
                i("ReCaption se v iPhonu otevře → přístup k <b>místní síti</b> povolit.", "ReCaption opens on the iPhone → allow access to the <b>local network</b>.")),
            MISTNI_SIT,
        ), kdy = XC),

        // ---- SideStore: ReCaption ze zdroje ----
        Podkrok("iphone-sidestore-zdroj", tx("ReCaption ze SideStore", "ReCaption from SideStore"), kde(IPHONE), listOf(
            ol(i("V <b>LocalDevVPN</b> zmáčknout <b>Connect</b> a otevřít <b>SideStore</b>. Ptá se na párovací soubor? <b>Na mém iPhonu</b> → SideStore → <code>ALTPairingFile.mobiledevicepairing</code>.", "In <b>LocalDevVPN</b> press <b>Connect</b> and open <b>SideStore</b>. Asks for the pairing file? <b>On My iPhone</b> → SideStore → <code>ALTPairingFile.mobiledevicepairing</code>."),
                i("SideStore → <b>Settings</b> → přihlásit stejným Apple ID.", "SideStore → <b>Settings</b> → sign in with the same Apple ID."),
                i("$ZDROJ_TL – nebo záložka <b>Sources</b> → <b>+</b> → napsat <code>$ZDROJ</code>.", "$ZDROJ_TL_EN – or the <b>Sources</b> tab → <b>+</b> → type <code>$ZDROJ</code>."),
                i("Ve zdroji ReCaption → <b>Free</b> (Získat) – ReCaption se nainstaluje.", "In the ReCaption source → <b>Free</b> (Get) – ReCaption installs."),
                i("Na ploše otevřít ReCaption → přístup k <b>místní síti</b> povolit.", "Open ReCaption on the Home Screen → allow access to the <b>local network</b>.")),
            pozn("Přihlášení v SideStore hlásí <b>-80045</b> nebo <b>-80046</b>? SideStore → Settings → <b>Anisette server</b> → „SideStore (New)“. Nepomůže-li: resetovat <b>adi.pb</b>, SideStore úplně zavřít a přihlásit znovu; mezi pokusy chvíli počkat.", "Sign-in in SideStore says <b>-80045</b> or <b>-80046</b>? SideStore → Settings → <b>Anisette server</b> → “SideStore (New)”. If that doesn't help: reset <b>adi.pb</b>, close SideStore completely and sign in again; wait a while between attempts."),
            pozn("Nejste připojeni k Wi‑Fi / VPN? Zapnout Wi‑Fi, v LocalDevVPN odpojit a znovu <b>Connect</b>.", "Not connected to Wi‑Fi / VPN? Turn on Wi‑Fi, in LocalDevVPN disconnect and <b>Connect</b> again."),
            MISTNI_SIT,
        ), kdy = SS),

        // ---- po 7 dnech ----
        Podkrok("iphone-7dni", tx("Po 7 dnech", "After 7 days"), kde(PC_IPHONE), listOf(
            p("Kolik dní zbývá, ukazuje Domů. Po 7 dnech ReCaption nejde otevřít – nahrát znovu:", "Home shows how many days are left. After 7 days ReCaption won't open – install it again:"),
            ol(i("Stáhnout nový $IPA.", "Download a new $IPA."),
                i("iPhone připojit kabelem, v Sideloadly přetáhnout soubor → stejné Apple ID → <b>Start</b>.", "Connect the iPhone with the cable, drag the file into Sideloadly → the same Apple ID → <b>Start</b>."),
                i("Bylo poprvé změněné Bundle ID? Změnit ho stejně. Nastavení i spárování zůstanou.", "Was the Bundle ID changed the first time? Change it the same way. Settings and pairing stay.")),
            p("<b>Samo přes Wi‑Fi</b> (nemusí vždy vyjít):", "<b>By itself over Wi‑Fi</b> (doesn't always work):"),
            ul(i("Při nahrání v Sideloadly zapnout automatické obnovování.", "When installing, turn on automatic refresh in Sideloadly."),
                i("Jednou s kabelem zapnout Wi‑Fi – Windows: iTunes → iPhone → Souhrn → <b>Synchronizovat přes Wi‑Fi</b>; Mac: Finder → iPhone → <b>Zobrazovat iPhone na Wi‑Fi</b>.", "Once with the cable turn on Wi‑Fi – Windows: iTunes → iPhone → Summary → <b>Sync over Wi‑Fi</b>; Mac: Finder → iPhone → <b>Show this iPhone when on Wi‑Fi</b>."),
                i("Obnovuje se, když běží počítač se Sideloadly a iPhone je ve stejné Wi‑Fi s rozsvíceným displejem.", "It refreshes when the computer with Sideloadly is on and the iPhone is on the same Wi‑Fi with the screen on.")),
            DAL_IPHONE,
        ), kdy = SL),
        Podkrok("iphone-xcode-7dni", tx("Po 7 dnech", "After 7 days"), kde(MAC_IPHONE), listOf(
            p("Kolik dní zbývá, ukazuje Domů. Po 7 dnech ReCaption nejde otevřít:", "Home shows how many days are left. After 7 days ReCaption won't open:"),
            ol(i("iPhone připojit kabelem, v Xcode otevřít projekt a zmáčknout <b>▶</b>. Nastavení i spárování zůstanou.", "Connect the iPhone with the cable, open the project in Xcode and press <b>▶</b>. Settings and pairing stay."),
                i("Novější verze: v Terminálu ve složce ReCaption <code>git pull</code> a <code>bash ios/priprav.sh</code>, pak v Xcode ▶.", "A newer version: in Terminal in the ReCaption folder <code>git pull</code> and <code>bash ios/priprav.sh</code>, then ▶ in Xcode.")),
            DAL_IPHONE,
        ), kdy = XC),
        Podkrok("iphone-sidestore-7dni", tx("Obnova v iPhonu", "Renewal on the iPhone"), kde(IPHONE), listOf(
            ul(i("SideStore prodlužuje sám, když je zapnutá <b>LocalDevVPN</b>. Ručně: SideStore → <b>My Apps</b> → klepnout na počet dní u ReCaptionu (nebo <b>Refresh All</b>).", "SideStore renews by itself while <b>LocalDevVPN</b> is on. By hand: SideStore → <b>My Apps</b> → tap the number of days next to ReCaption (or <b>Refresh All</b>)."),
                i("Doporučeno jednou nastavit <b>Zkratky</b> → Automatizace → <b>+</b> → Denní čas (např. 3:00, spustit hned) → akce LocalDevVPN <b>Connect</b> → akce SideStore <b>Refresh All Apps</b>.", "Recommended once: <b>Shortcuts</b> → Automation → <b>+</b> → Time of Day (e.g. 3:00, run immediately) → the LocalDevVPN <b>Connect</b> action → the SideStore <b>Refresh All Apps</b> action."),
                i("Nová verze ReCaptionu se ukáže v SideStore → <b>My Apps</b> → <b>Update</b>.", "A new ReCaption version shows in SideStore → <b>My Apps</b> → <b>Update</b>.")),
            pozn("Chyba párovacího souboru (po aktualizaci iOS)? Na počítači iPhone kabelem → iloader → <b>Manage Pairing File</b> → <b>Place</b> u SideStore. Vypršel i SideStore? Znovu <b>Install SideStore</b> v iloaderu – data v ReCaptionu zůstanou.", "Pairing file error (after an iOS update)? On the computer, the iPhone by cable → iloader → <b>Manage Pairing File</b> → <b>Place</b> for SideStore. SideStore expired too? <b>Install SideStore</b> again in iloader – ReCaption's data stay."),
            DAL_IPHONE,
        ), kdy = SS),
    )

    // ---------------- PC (zkušební – 27. 11. 2026, přání majitele) ----------------
    // ReCaption pro Windows / Mac (pc/): čtečka pro TV LG / Samsung místo telefonu (na = pc), nebo hraní přímo na PC (tv = pc).
    private const val PC_ZIP = "<a class=\"stahnout\" href=\"https://recaption.pages.dev/stahnout/pc\">⬇ ReCaption-PC.zip</a>"
    private const val MAC_DMG = "<a class=\"stahnout\" href=\"https://recaption.pages.dev/stahnout/mac\">⬇ ReCaption-Mac.dmg</a>"
    private val PC_KROKY = listOf(
        Podkrok("pc", tx("ReCaption do počítače (zkušební)", "ReCaption on the computer (experimental)"), KDE_PC, listOf(
            p(vs(v(HRA_PC, "Zkušební verze. Hra běží v okně na počítači, překlad je v pruhu přes okno hry.", "Experimental version. The game runs in a window on the computer, the translation is in a bar over the game window."),
                v(null, "Zkušební verze. Počítač čte titulky pro TV LG / Samsung místo telefonu s Androidem.", "Experimental version. The computer reads the subtitles for an LG / Samsung TV instead of an Android phone."))),
            // Windows a Mac = stejná aplikace (PC 0.8 / Mac 0.8), liší se stažení, spuštění a povolení (pomoc/pc.md#rozdily)
            volby("v-os", "os",
                m("win", tx("🪟 Windows 10 / 11", "🪟 Windows 10 / 11"), tx("64 bit, asi 1,5 GB místa", "64-bit, about 1.5 GB of space")),
                m("mac", tx("🍎 Mac", "🍎 Mac"), tx("Apple Silicon (M1 a novější), macOS 12 nebo novější, asi 2 GB místa", "Apple Silicon (M1 or newer), macOS 12 or newer, about 2 GB of space"))),
            ol(i("$PC_ZIP – stáhnout.", "$PC_ZIP – download it."),
                i("ZIP rozbalit (pravé tlačítko → <b>Extrahovat vše</b>) a ve složce spustit <b>ReCaption.exe</b>.", "Extract the ZIP (right-click → <b>Extract All</b>) and start <b>ReCaption.exe</b> in the folder."),
                i("Windows hlásí „Systém Windows ochránil váš počítač“? <b>Další informace</b> → <b>Přesto spustit</b>.", "Windows says “Windows protected your PC”? <b>More info</b> → <b>Run anyway</b>."),
                i("Na dotaz brány firewall <b>Povolit přístup</b>.", "When the firewall asks: <b>Allow access</b>."), kdy = k(os = "win")),
            // Mac (pc/src/Mac.kt, mac.yml): .dmg bez podpisu Applu → Přesto otevřít; Info.plist NSLocalNetworkUsageDescription → dotaz na místní síť.
            // Nahrávání obrazovky chce jen zdroj „Jiný program“ (Aplikace.kt: rPovoleni) – čtečka i hraní přes vlastní spojení s PS5 ne.
            ol(i("$MAC_DMG – stáhnout.", "$MAC_DMG – download it."),
                i("Soubor otevřít a <b>ReCaption</b> přetáhnout do složky <b>Aplikace</b>, pak ho tam spustit.", "Open the file and drag <b>ReCaption</b> to the <b>Applications</b> folder, then start it there."),
                i("Mac ho poprvé odmítne? Nastavení systému → Soukromí a zabezpečení → dole <b>Přesto otevřít</b>.", "The Mac refuses it the first time? System Settings → Privacy &amp; Security → at the bottom <b>Open Anyway</b>."),
                i("Na dotaz macOS na <b>místní síť</b> a příchozí spojení <b>Povolit</b>.", "When macOS asks about the <b>local network</b> and incoming connections: <b>Allow</b>."), kdy = k(os = "mac")),
            pozn("Mac s procesorem Intel zatím ne. <b>Nahrávání obrazovky</b> ReCaption chce jen při ⚙ → <b>Hra běží v</b> · <b>Jiný program</b> – pak na Domů <b>Povolit</b>.",
                "Macs with an Intel processor aren't supported yet. ReCaption only asks for <b>Screen recording</b> with ⚙ → <b>Game runs in</b> · <b>Other program</b> – then <b>Allow</b> on Home.", kdy = k(os = "mac")),
            pozn("Do systému se nic neinstaluje. Nová verze: stáhnout znovu, nastavení zůstane.", "Nothing is installed into the system. New version: download again, the settings stay.", kdy = k(os = "win")),
            dal("Dál podle průvodce v počítači.", "From here, follow the guide on the computer."),
        ), kdy = PC),
    )

    private val ZACINAME = Krok("instalace", T("Začínáme", "Getting started"), listOf(
        // všechny volby kroku 0 na jedné stránce – přání majitele
        Podkrok("volby", tx("TV, nastavení a konzole", "TV, setup and console"), null, listOf(
            otazka("Jaká TV?", "Which TV?"),
            volby("v-tv", "tv",
                m("atv", tx("📺 Android TV / Google TV", "📺 Android TV / Google TV"), tx("Sony, Philips, TCL, Chromecast, Shield…", "Sony, Philips, TCL, Chromecast, Shield…")),
                m("lg", tx("🟥 LG (webOS)", "🟥 LG (webOS)"), tx("potřebuje i telefon s Androidem (zkušebně iPhone)", "also needs an Android phone (experimental: iPhone)")),
                m("samsung", tx("🟦 Samsung (Tizen)", "🟦 Samsung (Tizen)"), tx("potřebuje i telefon s Androidem (zkušebně iPhone)", "also needs an Android phone (experimental: iPhone)")),
                m("atv_display", tx("📺 Android TV (jen zobrazuje)", "📺 Android TV (display only)"),
                    tx("slabší TV – ReCaption TV jen ukazuje, čte a překládá telefon nebo silnější box", "weaker TVs – ReCaption TV only shows, a phone or a stronger box reads and translates")),
                m("pc", tx("💻 Bez TV – hraní na PC", "💻 No TV – playing on the computer"),
                    tx("hra v okně na PC, překlad v pruhu přes ni (zkušební, jen PS5)", "the game in a window on the computer, the translation in a bar over it (experimental, PS5 only)"))),
            pozn("Do TV patří appka <b>ReCaption TV</b>, do telefonu <b>ReCaption</b>. Režim jde v TV kdykoli přepnout: ⚙ → Obecné → <b>Zařízení</b> (Celá appka v TV / Jen zobrazovat).",
                "<b>ReCaption TV</b> goes on the TV, <b>ReCaption</b> on the phone. The mode can be switched on the TV any time: ⚙ → General → <b>Device</b> (Full app on the TV / Display only).", kdy = k(tv = "atv,atv_display")),
            otazka("Čím nastavovat?", "What to set up with?"),
            volby("v-na", "na",
                m("telefon", vs(v(ATV, "📱 Pomocník v telefonu s Androidem", "📱 Helper on an Android phone"), v(null, "📱 Telefon s Androidem", "📱 Android phone")),
                    vs(v(ATV, "doporučeno – nic se neopisuje, číslo z PS5 načte kamera", "recommended – nothing to type, the camera reads the PS5 number"),
                        v(null, "telefon čte titulky pro TV a provede nastavením", "the phone reads the subtitles for the TV and guides the setup")), vypnuto = HRA_PC),
                m("ovladac", tx("📺 Jen ovladač TV", "📺 TV remote only"), tx("bez telefonu – jen přihlášení k PS5 jednou přes čtvereček", "no phone – only the PS5 sign-in once via a QR code"), vypnuto = BEZ_ATV),
                m("jine", tx("🌐 Web v prohlížeči", "🌐 Web in a browser"), tx("telefon, iPhone nebo počítač – nic se neinstaluje", "a phone, iPhone or computer – nothing to install"), vypnuto = BEZ_ATV),
                m("iphone", tx("📱 iPhone (zkušební)", "📱 iPhone (experimental)"),
                    vs(v(k(tv = "samsung"), "iPhone čte titulky pro TV; do TV Samsung je potřeba jednou nahrát z Androidu nebo počítače", "the iPhone reads the subtitles for the TV; installing on the Samsung TV needs Android or a computer once"),
                        v(ATV_DISPLAY, "iPhone čte a překládá, ReCaption TV jen ukazuje – nahrání z počítače, platí 7 dní", "the iPhone reads and translates, ReCaption TV only shows – installed from a computer, valid for 7 days"),
                        v(null, "iPhone čte titulky pro TV – nahrání z počítače, platí 7 dní", "the iPhone reads the subtitles for the TV – installed from a computer, valid for 7 days")), vypnuto = k(tv = "atv,pc")),
                m("pc", tx("💻 Počítač (Windows / Mac, zkušební)", "💻 Computer (Windows / Mac, experimental)"),
                    tx("PC čte titulky pro TV místo telefonu – jen PS5", "the computer reads the subtitles for the TV instead of a phone – PS5 only"), vypnuto = k(tv = "atv,atv_display"))),
            otazka("Jaká konzole?", "Which console?"),
            volby("v-ko", "ko",
                m("ps5", tx("🎮 PlayStation 5", "🎮 PlayStation 5"), tx("potřebuje druhý účet PlayStation (zdarma)", "needs a second PlayStation account (free)")),
                m("xbox", tx("🟩 Xbox Series X|S", "🟩 Xbox Series X|S"), tx("stačí účet, kterým se hraje", "the account you play with is enough"), vypnuto = PC)),
            pozn("Víc konzolí nebo TV se přidá na konci.", "More consoles or TVs are added at the end."),
        )),
        // ReCaption do telefonu: LG / Samsung (telefon čte, vždy) a Android TV s pomocníkem v telefonu
        Podkrok("aplikace", N_DO_TELEFONU, kde(TEL), listOf(
            qr("stahnout"),
            DO_TELEFONU_KROKY,
            PLAY_PROTECT_PROC,
            pozn("V telefonu se ukáže <b>Přihlášení pro TV</b> – to je správně.", "The phone shows <b>Sign-in for the TV</b> – that's right."),
        ), kdy = KAMERA, klip = Klip("mobil")),
        // Android TV: jak dostat ReCaption do TV – z telefonu jde vždy
        Podkrok("cesta", tx("Jak nahrát do TV?", "How to install on the TV?"), null, listOf(
            p("Stačí jednou – další verze se nahrají samy.", "Only once – later versions install by themselves."),
            volby("v-in", "in",
                m("telefon", tx("📱 Z telefonu", "📱 From the phone"), vs(v(KAMERA, "telefon ho nahraje přes Wi‑Fi", "the phone installs it over Wi‑Fi"),
                    v(null, "potřebuje telefon s Androidem – jen na nahrání", "needs an Android phone – just for installing"))),
                m("downloader", tx("📥 Downloader", "📥 Downloader"), tx("jen ovladačem TV", "just the TV remote")),
                m("usb", tx("💾 USB flash disk", "💾 USB flash drive"), tx("soubor z počítače na flash disk", "a file from a computer on a flash drive"))),
        ), kdy = ATV),
        // Android TV jako displej s iPhonem: z iPhonu po síti (zkušební, AtvNahrani.swift), Downloaderem nebo flash diskem
        Podkrok("cesta", tx("Jak nahrát do TV?", "How to install on the TV?"), null, listOf(
            p("Stačí jednou – další verze se nahrají samy.", "Only once – later versions install by themselves."),
            volby("v-in-iphone", "in",
                m("telefon", tx("📱 Z iPhonu (zkušební)", "📱 From the iPhone (experimental)"), tx("iPhone ho nahraje přes Wi‑Fi", "the iPhone installs it over Wi‑Fi")),
                m("downloader", tx("📥 Downloader", "📥 Downloader"), tx("jen ovladačem TV", "just the TV remote")),
                m("usb", tx("💾 USB flash disk", "💾 USB flash drive"), tx("soubor z počítače na flash disk", "a file from a computer on a flash drive"))),
        ), kdy = k(tv = "atv_display", na = "iphone")),
        // jen pro nahrání do TV: aplikace do telefonu i u toho, kdo nastavuje ovladačem nebo webem
        Podkrok("aplikace", N_DO_TELEFONU, kde(TEL), listOf(
            qr("stahnout"),
            DO_TELEFONU_KROKY,
            PLAY_PROTECT_PROC,
            pozn("V telefonu se ukáže <b>Přihlášení pro TV</b> – to je správně.", "The phone shows <b>Sign-in for the TV</b> – that's right."),
        ), kdy = k(tv = "atv", cesta = "telefon", na = "ovladac,jine"), klip = Klip("mobil")),
        // skutečný postup v aplikaci: PhoneHelperActivity → tlačítko at_open → AtvInstallActivity (karta kroků, Nahrát do TV)
        Podkrok("telefon", tx("ReCaption TV do TV z telefonu", "ReCaption TV on the TV from the phone"), kde(TEL_TV), listOf(
            ol(i("V TV: Nastavení → Systém → Informace → 7× zmáčknout <b>Sestavení</b> (starší TV: Předvolby zařízení → Informace).",
                "On the TV: Settings → System → About → press <b>Build</b> 7 times (older TVs: Device Preferences → About)."),
                i("Zpět → <b>Pro vývojáře</b> → zapnout <b>Ladění USB</b> (Fire TV: Moje Fire TV → Možnosti pro vývojáře → <b>Ladění ADB</b>).",
                    "Back → <b>Developer options</b> → turn on <b>USB debugging</b> (Fire TV: My Fire TV → Developer Options → <b>ADB debugging</b>)."),
                i("V telefonu dole zmáčknout <b>Nahrát ReCaption do Android TV</b> → <b>Nahrát do TV</b>.", "On the phone, at the bottom, press <b>Install ReCaption on Android TV</b> → <b>Install on TV</b>."),
                i("V TV u <b>Povolit ladění?</b> zaškrtnout <b>Vždy povolit</b> → <b>OK</b>.", "On the TV, at <b>Allow debugging?</b>, tick <b>Always allow</b> → <b>OK</b>."),
                i("ReCaption TV se v TV spustí a telefon sám pokračuje nastavením.", "ReCaption TV starts on the TV and the phone continues with the setup by itself.")),
            pozn("Telefon napíše „Tato TV chce párovací kód“? V 0.1 zvolit <b>Downloader</b>.", "The phone says “This TV asks for a pairing code”? Choose <b>Downloader</b> in 0.1."),
            dal("Dál podle průvodce v telefonu.", "From here, follow the guide on the phone."),
        ), kdy = k(tv = "atv", cesta = "telefon"), klip = Klip("telefon")),
        // Downloader
        Podkrok("downloader", tx("Downloader do TV", "Downloader on the TV"), kde(TV), listOf(
            ol(i("Na ovladači <b>Domů</b> → <b>Google Play</b> (Google TV: Aplikace → Hledat).", "Press <b>Home</b> → <b>Google Play</b> (Google TV: Apps → Search)."),
                i("Najít <b>Downloader</b> od AFTVnews (oranžová ikona) → <b>Instalovat</b> → <b>Otevřít</b>.", "Find <b>Downloader</b> by AFTVnews (orange icon) → <b>Install</b> → <b>Open</b>."),
                i("Přístup k souborům → <b>Povolit</b>, novinky zavřít <b>OK</b>.", "Access to files → <b>Allow</b>, close the news with <b>OK</b>.")),
        ), kdy = k(tv = "atv,atv_display", cesta = "downloader"), klip = Klip("downloader")),
        Podkrok("stahnout", tx("Stáhnout ReCaption TV", "Download ReCaption TV"), kde(TV), listOf(
            ol(i("V Downloaderu zvolit řádek s adresou.", "In Downloader select the address field."),
                i("Napsat <span class=\"kod\">7251949</span> → <b>Go</b>.", "Type <span class=\"kod\">7251949</span> → <b>Go</b>."),
                i("Počkat na stažení. Ukáže se stránka? Zvolit žluté <b>ReCaption-TV.apk</b>.", "Wait for the download. A page appears? Select the yellow <b>ReCaption-TV.apk</b>.")),
            pozn("Kód nejde? Napsat <b>recaption.pages.dev/tv</b>.", "Code not working? Type <b>recaption.pages.dev/tv</b>."),
        ), kdy = k(tv = "atv,atv_display", cesta = "downloader")),
        Podkrok("povolit", tx("Povolit instalaci", "Allow installing"), kde(TV), listOf(
            ol(i("TV se zeptá → <b>Nastavení</b> → <b>Downloader</b> na <b>Povoleno</b> → Zpět.", "The TV asks → <b>Settings</b> → set <b>Downloader</b> to <b>Allowed</b> → Back."),
                i("Starší TV: Nastavení → Předvolby zařízení → Zabezpečení a omezení → <b>Neznámé zdroje</b> → zapnout Downloader.",
                    "Older TVs: Settings → Device Preferences → Security & restrictions → <b>Unknown sources</b> → turn on Downloader.")),
            SESTAVENI,
        ), kdy = k(tv = "atv,atv_display", cesta = "downloader"), klip = Klip("povolit")),
        Podkrok("spustit", tx("Nainstalovat a spustit", "Install and start"), kde(TV), listOf(
            ol(i("<b>Instalovat</b> (neukáže se? Stáhnout v Downloaderu znovu).", "<b>Install</b> (doesn't appear? Download again in Downloader)."),
                PLAY_PROTECT,
                i("<b>Otevřít</b>.", "<b>Open</b>.")),
            PLAY_PROTECT_VYPNOUT,
            DAL_TV,
        ), kdy = k(tv = "atv,atv_display", cesta = "downloader"), klip = Klip("spustit")),
        // USB flash disk
        Podkrok("usb", tx("Nahrát ReCaption TV na flash disk", "Copy ReCaption TV to a flash drive"), kde(T("💻 počítač / 📱 telefon", "💻 computer / 📱 phone")), listOf(
            ol(i("$APK_TV – stáhnout v počítači.", "$APK_TV – download it on a computer."),
                i("Soubor <b>ReCaption-TV.apk</b> zkopírovat na flash disk.", "Copy the <b>ReCaption-TV.apk</b> file to a flash drive."),
                i("Flash disk zastrčit do TV.", "Plug the flash drive into the TV.")),
        ), kdy = k(tv = "atv,atv_display", cesta = "usb"), klip = Klip("usb")),
        Podkrok("soubor", tx("Otevřít soubor v TV", "Open the file on the TV"), kde(TV), listOf(
            ol(i("V TV otevřít <b>Správce souborů</b> / <b>Files</b> (chybí? Z Google Play nainstalovat <b>File Commander</b>).", "On the TV open <b>File manager</b> / <b>Files</b> (missing? Install <b>File Commander</b> from Google Play)."),
                i("Otevřít flash disk → <b>ReCaption-TV.apk</b>.", "Open the flash drive → <b>ReCaption-TV.apk</b>.")),
        ), kdy = k(tv = "atv,atv_display", cesta = "usb")),
        Podkrok("povolit", tx("Povolit instalaci", "Allow installing"), kde(TV), listOf(
            ol(i("TV se zeptá → <b>Nastavení</b> → správce souborů na <b>Povoleno</b> → Zpět.", "The TV asks → <b>Settings</b> → set the file manager to <b>Allowed</b> → Back."),
                i("Starší TV: Nastavení → Předvolby zařízení → Zabezpečení a omezení → <b>Neznámé zdroje</b> → zapnout správce souborů.",
                    "Older TVs: Settings → Device Preferences → Security & restrictions → <b>Unknown sources</b> → turn on the file manager.")),
            SESTAVENI,
        ), kdy = k(tv = "atv,atv_display", cesta = "usb"), klip = Klip("povolit")),
        Podkrok("spustit", tx("Nainstalovat a spustit", "Install and start"), kde(TV), listOf(
            ol(i("<b>Instalovat</b>.", "<b>Install</b>."),
                PLAY_PROTECT,
                i("<b>Otevřít</b>. Flash disk jde vyndat.", "<b>Open</b>. The flash drive can be removed.")),
            PLAY_PROTECT_VYPNOUT,
            DAL_TV,
        ), kdy = k(tv = "atv,atv_display", cesta = "usb"), klip = Klip("spustit")),
        // LG / Samsung: pomocník se přepne na celou aplikaci (čtečka pro TV)
        Podkrok("ctecka", tx("Telefon pro {tv}", "Phone for the {tv}"), kde(TEL), listOf(
            ol(i("V telefonu v <b>Přihlášení pro TV</b> zmáčknout <b>Číst pro TV</b>.", "On the phone, in <b>Sign-in for the TV</b>, press <b>Read for the TV</b>."),
                i("Otevře se průvodce – dál podle něj.", "The guide opens – follow it from here.")),
        ), kdy = ANDR_CTE),
    ) + IPHONE_KROKY + PC_KROKY, kdy = k().copy(beh = setOf("web")))

    // ---------------- 1 · Jazyky ----------------
    private val JAZYKY = Krok("jazyky", T("Jazyky", "Languages"), listOf(
        Podkrok("jazyky", tx("Jazyky", "Languages"), KDE_APP, listOf(
            ul(i("<b>Jazyk aplikace</b> – nabídky ReCaptionu.", "<b>App language</b> – ReCaption's menus."),
                i("<b>Překládat z</b> – jazyk titulků ve hře (obvykle angličtina).", "<b>Translate from</b> – the game's subtitle language (usually English)."),
                i("<b>Jazyk překladu</b> – do čeho překládat.", "<b>Translation language</b> – what to translate into.")),
        ), klip = Klip(null, NE_IPH), app = "langs", pc = "jazyk"),
        // Android TV: čím se nastavuje zbytek (na) – jen postup, volba je v 0.1
        Podkrok("nastaveni", tx("Jak nastavit", "How to set up"),
            vs(V(k(na = "ovladac"), TV), V(KAMERA, TEL_TV), v(null, "📺 TV + 🌐 prohlížeč", "📺 TV + 🌐 browser")), listOf(
            ol(i("Nechat <b>📺 Jen ovladač TV</b> → <b>Pokračovat</b>.", "Keep <b>📺 TV remote only</b> → <b>Continue</b>."), kdy = k(na = "ovladac", cesta = "downloader,usb")),
            ol(i("Zvolit <b>📱 Pomocník v telefonu s Androidem</b>.", "Choose <b>📱 Helper on an Android phone</b>."),
                i("Čtvereček v TV naskenovat telefonem.", "Scan the QR code on the TV with the phone."),
                i("Zvolit <b>V aplikaci ReCaption (Android)</b>.", "Choose <b>In the ReCaption app (Android)</b>."),
                i("Účet, PS5 a DeepL nastavit v telefonu.", "Set up the account, PS5 and DeepL on the phone.", PS),
                // Xbox: přihlášení je v kroku Konzole, nastavení telefonem má jen DeepL (phoneSetupScreen)
                i("DeepL nastavit v telefonu.", "Set up DeepL on the phone.", XBOX),
                i("V TV zmáčknout <b>Pokračovat na TV</b>.", "On the TV press <b>Continue on the TV</b>."),
                kdy = k(na = "telefon", cesta = "downloader,usb")),
            // nahráno z telefonu: telefon je s TV spojený sám (AtvInstallActivity → TV dostala klíč), nic se neskenuje
            ol(i("Telefon je s TV už spojený – v TV je předvybraný <b>📱 Pomocník v telefonu</b>.", "The phone is already connected to the TV – <b>📱 Helper on an Android phone</b> is preselected on the TV."),
                i("Kroky jdou v telefonu i v TV – pokračovat jde na kterémkoli z nich.", "The steps follow on the phone and the TV – continue on either one."),
                kdy = k(cesta = "telefon", na = "telefon,ovladac")),
            pozn("Raději ovladačem? V TV zvolit <b>📺 Jen ovladač TV</b> – telefon zůstane připojený a ukazuje stejný krok.", "Prefer the remote? On the TV choose <b>📺 TV remote only</b> – the phone stays connected and shows the same step.", kdy = k(na = "ovladac", cesta = "telefon")),
            ol(i("Zvolit <b>🌐 Web v prohlížeči</b>.", "Choose <b>🌐 Web in a browser</b>."),
                i("Čtvereček v TV naskenovat telefonem nebo iPhonem – v počítači napsat adresu pod ním.", "Scan the QR code on the TV with a phone or iPhone – on a computer type the address below it."),
                i("Zvolit <b>Pokračovat v prohlížeči</b>.", "Choose <b>Continue in the browser</b>."),
                i("Účet, PS5 a DeepL nastavit na stránce.", "Set up the account, PS5 and DeepL on the page.", PS),
                // Xbox: přihlášení je v kroku Konzole, nastavení telefonem má jen DeepL (phoneSetupScreen)
                i("DeepL nastavit na stránce.", "Set up DeepL on the page.", XBOX),
                i("V TV zmáčknout <b>Pokračovat na TV</b>.", "On the TV press <b>Continue on the TV</b>."),
                // i když ReCaption TV nahrál telefon (cesta telefon) – web se v TV zvolí stejně
                kdy = k(na = "jine")),
        ), kdy = ATV),
    ))

    // ---------------- 2 · Zařízení a TV ----------------
    private val ZARIZENI = Krok("zarizeni", T("Zařízení a TV", "Device and TV"), listOf(
        Podkrok("zarizeni", tx("Zařízení", "Device"), KDE_APP, listOf(
            // telefon i tablet krok Zařízení přeskočí samy (MainActivity.autoStep / obviousReader) – web to řekne
            p(vs(v(k(tv = "lg,samsung,atv_display", beh = "web"), "Telefon i tablet tento krok přeskočí samy.", "A phone or tablet skips this step by itself."),
                v(POTREBA_TELEFON, "Zvolit <b>Telefon nebo tablet</b> → <b>Pokračovat</b>.", "Choose <b>Phone or tablet</b> → <b>Continue</b>."),
                v(null, "Zvolit <b>Celá appka v TV</b> → <b>Pokračovat</b> (TV čte a překládá sama).", "Choose <b>Full app on the TV</b> → <b>Continue</b> (the TV reads and translates by itself)."))),
            pozn("Slabší TV? <b>Jen zobrazovat – čte telefon</b>: čte a překládá ReCaption v telefonu, TV jen ukazuje pruh. Pak v 0.1 zvolit <b>Android TV (jen zobrazuje)</b>. Přepnout jde kdykoli: ⚙ → Obecné → <b>Zařízení</b>.",
                "Weaker TV? <b>Display only – the phone reads</b>: ReCaption on the phone reads and translates, the TV only shows the bar. Then choose <b>Android TV (display only)</b> in 0.1. It can be switched any time: ⚙ → General → <b>Device</b>.", kdy = ATV),
        ), kdy = NE_IPH, klip = Klip("rezim", ATV), app = "device"),
        // PC: kde se hraje, jednou stáhnout překladový model (spojení s PS5 je v balíčku od PC 0.7), u hraní na PC kam s překladem
        Podkrok("pouziti", tx("Použití", "Usage"), KDE_PC, listOf(
            p(vs(v(HRA_MAC, "Zvolit <b>Hraji na Macu</b> → <b>Pokračovat</b>: hra v okně na Macu 🟢 herním účtem.", "Choose <b>Playing on Mac</b> → <b>Continue</b>: the game in a window on the Mac with the 🟢 gaming account."),
                v(HRA_PC, "Zvolit <b>Hraji na PC</b> → <b>Pokračovat</b>: hra v okně na PC 🟢 herním účtem.", "Choose <b>Playing on PC</b> → <b>Continue</b>: the game in a window on the computer with the 🟢 gaming account."),
                v(null, "Zvolit <b>Čtečka pro TV LG / Samsung</b> → <b>Pokračovat</b>: hra jde z PS5 do TV, počítač se připojí 🔵 účtem pro ReCaption.", "Choose <b>TV reader for LG / Samsung</b> → <b>Continue</b>: the game goes from the PS5 to the TV, the computer connects with the 🔵 account for ReCaption."))),
        ), kdy = PC, pc = "pouziti"),
        Podkrok("priprava", tx("Příprava", "Setup"), KDE_PC, listOf(
            ol(i("Zmáčknout <b>Stáhnout</b> – překladový model, jen jednou.", "Press <b>Download</b> – the translation model, only once."),
                i("Pak počítač překládá sám, i bez internetu.", "After that the computer translates by itself, even without the internet.")),
            pozn("Stažení jde dokončit i později na Domů.", "The download can also be finished later on Home."),
        ), kdy = PC, pc = "priprava"),
        Podkrok("vystup", tx("Výstup", "Output"), KDE_PC, listOf(
            ul(i("<b>Pruh na PC</b> – překlad přes okno hry.", "<b>Bar on PC</b> – the translation over the game window.", k(os = "win")),
                i("<b>Pruh na Macu</b> – překlad přes okno hry.", "<b>Bar on Mac</b> – the translation over the game window.", k(os = "mac")),
                i("<b>TV LG / Samsung</b> nebo <b>PC i TV</b> – i do aplikace ReCaption v TV.", "<b>LG / Samsung TV</b> or <b>PC and TV</b> – also to the ReCaption app on the TV.", k(os = "win")),
                i("<b>TV LG / Samsung</b> nebo <b>Mac i TV</b> – i do aplikace ReCaption v TV.", "<b>LG / Samsung TV</b> or <b>Mac and TV</b> – also to the ReCaption app on the TV.", k(os = "mac"))),
        ), kdy = HRA_PC, pc = "vystup"),
        // TV LG: účet, vývojářský režim, Key Server, nahrání z telefonu
        Podkrok("ucet", tx("Účet LG pro vývojáře", "LG developer account"), kde(WEB), listOf(
            ol(i("Otevřít <a href=\"https://webostv.developer.lge.com/\" target=\"_blank\" rel=\"noopener\">webostv.developer.lge.com</a> → <b>Sign In</b> → <b>Create Account</b>.",
                "Open <a href=\"https://webostv.developer.lge.com/\" target=\"_blank\" rel=\"noopener\">webostv.developer.lge.com</a> → <b>Sign In</b> → <b>Create Account</b>."),
                i("Vyplnit e-mail a heslo (zdarma) – poznamenat si je.", "Enter an e-mail and password (free) – note them down.")),
            pozn("Jeden účet LG = vývojářský režim na jedné TV.", "One LG account = Developer Mode on one TV."),
        ), kdy = k(tv = "lg")),
        Podkrok("dev", tx("Vývojářský režim v TV", "Developer Mode on the TV"), kde(TV), listOf(
            ol(i("V TV: <b>Domů</b> → <b>LG Content Store</b> (novější TV: <b>Apps</b>).", "On the TV: <b>Home</b> → <b>LG Content Store</b> (newer TVs: <b>Apps</b>)."),
                i("Najít <b>Developer Mode</b> → <b>Instalovat</b> → <b>Otevřít</b>.", "Find <b>Developer Mode</b> → <b>Install</b> → <b>Open</b>."),
                i("Přihlásit se účtem LG.", "Sign in with the LG account."),
                i("Zapnout <b>Dev Mode Status</b> → potvrdit restart.", "Turn on <b>Dev Mode Status</b> → confirm the restart.")),
        ), kdy = k(tv = "lg"), klip = Klip("dev")),
        Podkrok("key", tx("Key Server", "Key Server"), kde(TV), listOf(
            ol(i("Po restartu znovu otevřít <b>Developer Mode</b>.", "After the restart open <b>Developer Mode</b> again."),
                i("Zapnout <b>Key Server</b>.", "Turn on <b>Key Server</b>."),
                i("Obrazovku nechat otevřenou (je na ní <b>IP</b> a <b>Passphrase</b>).", "Keep the screen open (it shows the <b>IP</b> and <b>Passphrase</b>).")),
            pozn("Režim po čase vyprší – v Developer Mode zmáčknout <b>Extend</b>.", "The mode expires after a while – press <b>Extend</b> in Developer Mode."),
        ), kdy = k(tv = "lg"), klip = Klip("key")),
        Podkrok("nahrat", tx("Nahrát ReCaption do TV LG", "Install ReCaption on the LG TV"), kde(TEL_TV), listOf(
            ol(i("V telefonu v kroku Televize zvolit <b>LG</b> → <b>Nahrát ReCaption do TV LG</b>.", "On the phone, in the TV step, choose <b>LG</b> → <b>Install ReCaption on LG TV</b>."),
                i("IP a Passphrase načíst kamerou (📷) nebo opsat.", "Read the IP and Passphrase with the camera (📷) or type them in."),
                i("<b>Nahrát do TV</b>.", "<b>Install on TV</b>.")),
        ), kdy = k(tv = "lg", na = "telefon"), klip = Klip(null)),
        // iPhone nahraje ReCaption do TV LG sám (zkušební, ios-dil2-ps5: Key Server + Passphrase, SSH jako Android; kamera zatím ne)
        Podkrok("nahrat", tx("Nahrát ReCaption do TV LG (zkušební)", "Install ReCaption on the LG TV (experimental)"), kde(T("📱 iPhone + 📺 TV", "📱 iPhone + 📺 TV")), listOf(
            ol(i("V iPhonu: ⚙ Nastavení → <b>Nahrát ReCaption do TV LG</b>.", "On the iPhone: ⚙ Settings → <b>Install ReCaption on LG TV</b>."),
                i("IP a Passphrase načíst kamerou (📷) nebo opsat.", "Read the IP and Passphrase with the camera (📷) or type them in."),
                i("<b>Nahrát do TV</b>.", "<b>Install on TV</b>.")),
            pozn("Nejde to? Nahrát jde i z počítače (<a href=\"https://recaption.pages.dev/lg.html#pocitac\">webOS Dev Manager</a>) nebo z telefonu s Androidem (<b>Nahrát ReCaption do TV LG</b>), číst pak může iPhone.",
                "Doesn't work? It can also be installed from a computer (<a href=\"https://recaption.pages.dev/lg.html#pocitac\">webOS Dev Manager</a>) or from an Android phone (<b>Install ReCaption on LG TV</b>), then the iPhone can do the reading."),
        ), kdy = k(tv = "lg", na = "iphone")),
        // PC: ReCaption pro PC / Mac nahraje ReCaption do TV sám (od PC 0.8, LgOkno) – webOS Dev Manager jen jako záloha (lg.md#pocitac)
        Podkrok("nahrat", tx("Nahrát ReCaption do TV LG z počítače", "Install ReCaption on the LG TV from the computer"), KDE_PC_TV, listOf(
            ol(i("V ReCaptionu v počítači: ⚙ Nastavení → <b>Nahrát ReCaption do TV LG</b> (nebo tlačítko na Domů).", "In ReCaption on the computer: ⚙ Settings → <b>Install ReCaption on LG TV</b> (or the button on Home)."),
                i("IP adresa TV se najde sama; opsat <b>Passphrase</b> z aplikace Developer Mode.", "The TV's IP address is found automatically; type in the <b>Passphrase</b> from the Developer Mode app."),
                i("<b>Nahrát do TV</b>.", "<b>Install on TV</b>.")),
            pozn("Vývojářský režim po čase vyprší – ReCaption v počítači ho umí prodlužovat (volba <b>Prodlužovat vývojářský režim</b>, počítač musí aspoň občas běžet). Jde to i programem <a href=\"https://recaption.pages.dev/lg.html#pocitac\">webOS Dev Manager</a>.",
                "Developer Mode expires after a while – ReCaption on the computer can extend it (option <b>Extend Developer Mode</b>, the computer has to run now and then). It also works with <a href=\"https://recaption.pages.dev/lg.html#pocitac\">webOS Dev Manager</a>."),
        ), kdy = PC_CTE.copy(tv = setOf("lg")), pc = "tv"),
        // TV Samsung + iPhone: Samsung pustí jen balíček podepsaný pro účet a konkrétní TV (Apps2Samsung jen na Androidu) –
        // jednou z telefonu s Androidem (stačí půjčený), nebo z počítače Tizen Studiem; dál stejné kroky jako u Androidu
        Podkrok("android", tx("Nahrát z počítače nebo z Androidu", "Install from a computer or Android"), kde(T("💻 počítač / 📱 telefon", "💻 computer / 📱 phone")), listOf(
            p("Z iPhonu ReCaption do TV Samsung nahrát nejde. Stačí to jednou z počítače nebo z telefonu s Androidem (i půjčeného) – pak už čte iPhone.", "ReCaption can't be installed on a Samsung TV from the iPhone. Do it once from a computer or an Android phone (even a borrowed one) – then the iPhone does the reading."),
            ul(i("<b>Z počítače</b>: Apps2Samsung pro Windows / Mac – <a href=\"https://recaption.pages.dev/samsung.html#pocitac\">návod</a> (Host PC IP = adresa počítače).", "<b>From a computer</b>: Apps2Samsung for Windows / Mac – <a href=\"https://recaption.pages.dev/samsung.html#pocitac\">guide</a> (Host PC IP = the computer's address)."),
                i("<b>Z telefonu s Androidem</b> (stačí půjčený): $APK nainstalovat a další kroky udělat v něm.", "<b>From an Android phone</b> (a borrowed one is fine): install $APK and do the next steps on it.")),
        ), kdy = k(tv = "samsung", na = "iphone")),
        // TV Samsung + PC: Apps2Samsung pro počítač (samsung.md#pocitac) připravit PŘED vývojářským režimem – hráč ví, odkud
        // se nahrává, než v kroku dev zadá Host PC IP = adresu tohoto počítače (1. 12. 2026, obdoba „android“ u iPhonu);
        // samotná instalace až po zapnutí režimu (podkrok „instalace“ níž)
        Podkrok("pocitac", tx("Nahrát ReCaption do TV Samsung z počítače", "Install ReCaption on the Samsung TV from the computer"), KDE_PC_TV, listOf(
            ol(i("<a class=\"stahnout\" href=\"https://github.com/Apps2Samsung/Apps2Samsung/releases/latest\" target=\"_blank\" rel=\"noopener\">⬇ Apps2Samsung</a> pro počítač – stáhnout a nainstalovat.",
                "<a class=\"stahnout\" href=\"https://github.com/Apps2Samsung/Apps2Samsung/releases/latest\" target=\"_blank\" rel=\"noopener\">⬇ Apps2Samsung</a> for the computer – download and install it."),
                i("<b>⋯</b> → <b>Add a source</b> → <code>https://recaption.pages.dev/d/latest/apps2samsung.json</code>.", "<b>⋯</b> → <b>Add a source</b> → <code>https://recaption.pages.dev/d/latest/apps2samsung.json</code>.")),
        ), kdy = PC_CTE.copy(tv = setOf("samsung")), pc = "tv"),
        // TV Samsung: pomocník v telefonu (SamsungInstallActivity – řádek Host PC IP s adresou telefonu), vývojářský režim s tou
        // adresou, Apps2Samsung, přidat zdroj, nainstalovat. Pomocník je první, ať hráč adresu vidí tam, kde ji zadává
        // (27. 11. 2026 – dřív krok Vývojářský režim odkazoval na řádek, který se otevřel až o dva podkroky dál).
        Podkrok("pomocnik", tx("Pomocník pro TV Samsung", "Samsung TV helper"), kde(TEL), listOf(
            ol(i("V telefonu v kroku Televize zvolit <b>Samsung</b> → <b>Nahrát ReCaption do TV Samsung</b>.", "On the phone, in the TV step, choose <b>Samsung</b> → <b>Install ReCaption on Samsung TV</b>."),
                i("Pomocník ukáže adresu telefonu v řádku <b>Host PC IP</b> – nechat ho otevřený.", "The helper shows the phone's address in the <b>Host PC IP</b> row – keep it open.")),
        ), kdy = k(tv = "samsung", na = "telefon,iphone")),
        Podkrok("dev", tx("Vývojářský režim v TV", "Developer mode on the TV"), kde(TV), listOf(
            ol(i("V TV: <b>Domů</b> → <b>Aplikace</b> → na ovladači zadat <b>1 2 3 4 5</b>.", "On the TV: <b>Home</b> → <b>Apps</b> → enter <b>1 2 3 4 5</b> on the remote."),
                i("<b>Developer mode</b> → <b>On</b>.", "<b>Developer mode</b> → <b>On</b>."),
                i("Do <b>Host PC IP</b> napsat adresu z řádku <b>Host PC IP</b> v pomocníkovi → <b>OK</b>.",
                    "In <b>Host PC IP</b> enter the address from the <b>Host PC IP</b> row in the helper → <b>OK</b>.", NE_IPH),
                // s iPhonem se nahrává z Androidu nebo z počítače (podkrok „android“) – adresa toho zařízení, ne iPhonu
                i("Do <b>Host PC IP</b> napsat adresu telefonu s Androidem, ze kterého se nahrává (z počítače adresu počítače) → <b>OK</b>.",
                    "In <b>Host PC IP</b> enter the address of the Android phone used for installing (from a computer: the computer's address) → <b>OK</b>.", IPH),
                i("Do <b>Host PC IP</b> napsat adresu počítače (Nastavení → Síť a internet → Vlastnosti → <b>Adresa IPv4</b>) → <b>OK</b>.",
                    "In <b>Host PC IP</b> enter the computer's address (Settings → Network &amp; internet → Properties → <b>IPv4 address</b>) → <b>OK</b>.", PC_WIN),
                i("Do <b>Host PC IP</b> napsat adresu Macu (Nastavení systému → Wi‑Fi → u sítě <b>Podrobnosti</b> → TCP/IP → <b>Adresa IP</b>) → <b>OK</b>.",
                    "In <b>Host PC IP</b> enter the Mac's address (System Settings → Wi‑Fi → <b>Details</b> next to the network → TCP/IP → <b>IP address</b>) → <b>OK</b>.", PC_MAC),
                i("TV restartovat: podržet vypínač, dokud TV nezhasne a znovu nenaběhne.", "Restart the TV: hold the power button until the TV turns off and back on.")),
        ), kdy = k(tv = "samsung"), klip = Klip("dev")),
        Podkrok("apps", tx("Apps2Samsung do telefonu", "Apps2Samsung on the phone"), kde(TEL), listOf(
            qr("apps2samsung"),
            ol(i("<a class=\"stahnout\" href=\"https://github.com/Apps2Samsung/Apps2Samsung/releases/latest\" target=\"_blank\" rel=\"noopener\">⬇ Apps2Samsung</a> – stáhnout soubor <code>…-android.apk</code>.",
                "<a class=\"stahnout\" href=\"https://github.com/Apps2Samsung/Apps2Samsung/releases/latest\" target=\"_blank\" rel=\"noopener\">⬇ Apps2Samsung</a> – download the <code>…-android.apk</code> file."),
                i("Nainstalovat stejně jako ReCaption.", "Install it the same way as ReCaption.")),
        ), kdy = k(tv = "samsung", na = "telefon,iphone"), klip = Klip("apps")),
        Podkrok("nahrat", tx("Nahrát ReCaption do TV Samsung", "Install ReCaption on the Samsung TV"), kde(TEL), listOf(
            ol(i("V pomocníkovi zmáčknout <b>Přidat ReCaption do Apps2Samsungu</b> → v Apps2Samsungu potvrdit.", "In the helper press <b>Add ReCaption to Apps2Samsung</b> → confirm in Apps2Samsung.")),
        ), kdy = k(tv = "samsung", na = "telefon,iphone"), klip = Klip(null)),
        Podkrok("instalace", tx("Nainstalovat v Apps2Samsungu", "Install in Apps2Samsung"), kde(TEL_TV), listOf(
            ol(i("V Apps2Samsungu vybrat TV → u ReCaptionu <b>Install</b>.", "In Apps2Samsung pick the TV → <b>Install</b> next to ReCaption."),
                i("Napoprvé se přihlásit účtem Samsung (zdarma).", "The first time, sign in with a Samsung account (free)."),
                i("V TV spustit ReCaption.", "Start ReCaption on the TV.")),
            pozn("Nová verze: v Apps2Samsungu <b>Update</b>.", "New version: <b>Update</b> in Apps2Samsung."),
            pozn("Máte v TV ReCaption z doby před verzí 1.6.19? Nová aplikace v TV má jiné označení. V Apps2Samsungu dejte u ReCaptionu <b>Update</b>. Když skončí chybou, v TV starý ReCaption odstraňte (Aplikace → ReCaption → Odstranit) a v Apps2Samsungu dejte <b>Install</b>. Stačí jednou, další aktualizace půjdou zase přes Update.",
                "Have ReCaption on the TV from before version 1.6.19? The new TV app has a different identifier. Press <b>Update</b> at ReCaption in Apps2Samsung. If it ends with an error, delete the old ReCaption on the TV (Apps → ReCaption → Delete) and press <b>Install</b> in Apps2Samsung. Only needed once – later updates work through Update again."),
            pozn("Nejde to? Kontrola krok za krokem a nejčastější hlášky Apps2Samsungu: <a href=\"https://recaption.pages.dev/samsung.html#nejde\">návod</a>.", "Not working? Step-by-step check and the most common Apps2Samsung messages: <a href=\"https://recaption.pages.dev/en/samsung.html#nejde\">guide</a>."),
        ), kdy = k(tv = "samsung", na = "telefon,iphone")),
        // PC: po vývojářském režimu (krok dev) už jen nainstalovat v Apps2Samsungu připraveném v podkroku „pocitac“ výš
        Podkrok("instalace", tx("Nainstalovat v Apps2Samsungu", "Install in Apps2Samsung"), KDE_PC_TV, listOf(
            ol(i("Vybrat TV → u ReCaptionu <b>Install</b> (napoprvé přihlásit účtem Samsung, zdarma).", "Pick the TV → <b>Install</b> next to ReCaption (the first time, sign in with a Samsung account, free)."),
                i("V TV spustit ReCaption.", "Start ReCaption on the TV.")),
            pozn("Nová verze: v Apps2Samsungu <b>Update</b>.", "New version: <b>Update</b> in Apps2Samsung."),
            pozn("Máte v TV ReCaption z doby před verzí 1.6.19? Nová aplikace v TV má jiné označení. V Apps2Samsungu dejte u ReCaptionu <b>Update</b>. Když skončí chybou, v TV starý ReCaption odstraňte (Aplikace → ReCaption → Odstranit) a v Apps2Samsungu dejte <b>Install</b>. Stačí jednou, další aktualizace půjdou zase přes Update.",
                "Have ReCaption on the TV from before version 1.6.19? The new TV app has a different identifier. Press <b>Update</b> at ReCaption in Apps2Samsung. If it ends with an error, delete the old ReCaption on the TV (Apps → ReCaption → Delete) and press <b>Install</b> in Apps2Samsung. Only needed once – later updates work through Update again."),
            pozn("Nejde to? Kontrola krok za krokem a nejčastější hlášky Apps2Samsungu: <a href=\"https://recaption.pages.dev/samsung.html#nejde\">návod</a>.", "Not working? Step-by-step check and the most common Apps2Samsung messages: <a href=\"https://recaption.pages.dev/en/samsung.html#nejde\">guide</a>."),
        ), kdy = PC_CTE.copy(tv = setOf("samsung")), pc = "tv"),
        // Android TV jako zobrazovač: nahrání stejnou cestou jako „nahrání do Android TV z telefonu“ (AtvInstaller,
        // ladění po síti), jen na JINÉ zařízení, než na kterém běží tento krok průvodce.
        Podkrok("nahrat", tx("ReCaption TV na zobrazovač", "ReCaption TV on the display device"), kde(TEL_TV), listOf(
            ol(i("Na zobrazovači: Nastavení → Systém → Informace → 7× zmáčknout <b>Sestavení</b>, pak zapnout <b>Ladění USB</b> (Pro vývojáře).",
                "On the display device: Settings → System → About → press <b>Build</b> 7 times, then turn on <b>USB debugging</b> (Developer options)."),
                i("V telefonu v kroku Televize zvolit <b>Android TV (jen zobrazuje)</b> → <b>Nahrát ReCaption do Android TV</b>.",
                    "On the phone, in the TV step, choose <b>Android TV (display only)</b> → <b>Install ReCaption on Android TV</b>."),
                i("Zadat adresu zobrazovače (telefon ho zkusí najít v síti sám).", "Enter the display device's address (the phone tries to find it on the network by itself)."),
                i("Na zobrazovači u <b>Povolit ladění?</b> zaškrtnout <b>Vždy povolit</b> → <b>OK</b>.", "On the display device, at <b>Allow debugging?</b>, tick <b>Always allow</b> → <b>OK</b>.")),
            pozn("ReCaption TV se na zobrazovači spustí sám – jen ukazuje pruh, čte a překládá tenhle telefon (nebo jiný box).",
                "ReCaption TV starts on the display device by itself – it just shows the bar, this phone (or another box) reads and translates."),
            pozn("ReCaption TV už v TV je (Downloader, USB)? V TV v kroku Zařízení zvolit <b>Jen zobrazovat – čte telefon</b> – telefon si TV v síti najde sama.",
                "ReCaption TV is already on the TV (Downloader, USB)? On the TV, in the Device step, choose <b>Display only – the phone reads</b> – the TV finds the phone on the network by itself."),
        ), kdy = k(tv = "atv_display", na = "telefon"), klip = Klip(null)),
        // Android TV jako displej s iPhonem (zkušební): ReCaption TV v režimu Jen zobrazovat najde iPhone na portu 8787 jako telefon
        // nahrání z iPhonu po síti (ADB jako AtvInstaller na Androidu, AtvNahrani.swift) – TV se pak spustí jako zobrazovač sama
        Podkrok("nahrat", tx("ReCaption TV z iPhonu (zkušební)", "ReCaption TV from the iPhone (experimental)"), kde(T("📱 iPhone + 📺 TV", "📱 iPhone + 📺 TV")), listOf(
            ol(i("V TV: Nastavení → Systém → Informace → 7× zmáčknout <b>Sestavení</b> (starší TV: Předvolby zařízení → Informace).",
                "On the TV: Settings → System → About → press <b>Build</b> 7 times (older TVs: Device Preferences → About)."),
                i("Zpět → <b>Pro vývojáře</b> → zapnout <b>Ladění USB</b> (Fire TV: Moje Fire TV → Možnosti pro vývojáře → <b>Ladění ADB</b>).",
                    "Back → <b>Developer options</b> → turn on <b>USB debugging</b> (Fire TV: My Fire TV → Developer Options → <b>ADB debugging</b>)."),
                i("V iPhonu: ⚙ Nastavení → <b>Nahrát ReCaption do Android TV</b> → <b>Nahrát do TV</b>.", "On the iPhone: ⚙ Settings → <b>Install ReCaption on Android TV</b> → <b>Install on TV</b>."),
                i("V TV u <b>Povolit ladění?</b> zaškrtnout <b>Vždy povolit</b> → <b>OK</b>.", "On the TV, at <b>Allow debugging?</b>, tick <b>Always allow</b> → <b>OK</b>."),
                i("ReCaption TV se v TV spustí jako zobrazovač a iPhone si najde sám.", "ReCaption TV starts on the TV as a display device and finds the iPhone by itself.")),
            pozn("iPhone napíše, že TV chce párovací kód? V 0.1 zvolit <b>Downloader</b>.", "The iPhone says the TV asks for a pairing code? Choose <b>Downloader</b> in 0.1."),
        ), kdy = k(tv = "atv_display", na = "iphone", cesta = "telefon")),
        Podkrok("displej", tx("Zobrazovač a iPhone", "The display device and the iPhone"), kde(T("📱 iPhone + 📺 TV", "📱 iPhone + 📺 TV")), listOf(
            ol(i("V TV otevřít <b>ReCaption TV</b> → v kroku Zařízení zvolit <b>Jen zobrazovat – čte telefon</b>.", "On the TV open <b>ReCaption TV</b> → in the Device step choose <b>Display only – the phone reads</b>.", k(cesta = "downloader,usb")),
                i("V iPhonu otevřít ReCaption – zobrazovač si iPhone v síti najde sám.", "Open ReCaption on the iPhone – the display device finds the iPhone on the network by itself."),
                i("Hotovo, když iPhone na Domů ukazuje <b>· připojeno</b>.", "Done when the iPhone's Home shows <b>· connected</b>.")),
            pozn("Zkušební – s iPhonem zatím nevyzkoušeno, potřebuje nejnovější ReCaption TV.", "Experimental – not yet tried with an iPhone, needs the latest ReCaption TV."),
        ), kdy = k(tv = "atv_display", na = "iphone")),
        Podkrok("povolit", tx("Povolit pruh na zobrazovači", "Allow the bar on the display device"), kde(TV), listOf(
            ol(i("Poprvé se na zobrazovači zeptá na Usnadnění: zmáčknout <b>Otevřít nastavení TV</b>.", "The first time, the display device asks about Accessibility: press <b>Open TV settings</b>."),
                i("Dole zvolit <b>ReCaption TV</b> → zapnout → <b>OK</b>.", "At the bottom choose <b>ReCaption TV</b> → turn on → <b>OK</b>."),
                i("Zmáčknout <b>Zpět</b> – zobrazovač pokračuje sám.", "Press <b>Back</b> – the display device continues by itself.")),
        ), kdy = ATV_DISPLAY),
    ))

    // ---------------- 3 · Konzole ----------------
    private val KONZOLE = Krok("konzole", T("Konzole", "Console"), listOf(
        Podkrok("konzole", tx("Konzole", "Console"), KDE_APP, listOf(
            p(vs(v(XBOX, "Zvolit <b>Xbox</b> → <b>Pokračovat</b>.", "Choose <b>Xbox</b> → <b>Continue</b>."),
                v(null, "Zvolit <b>PlayStation 5</b> → <b>Pokračovat</b>.", "Choose <b>PlayStation 5</b> → <b>Continue</b>."))),
        ), kdy = NE_PC, klip = Klip(null, k(ko = "ps5", na = "telefon,ovladac,jine")), app = "console"),
        Podkrok("psn", tx("🔵 Účet pro ReCaption", "🔵 Account for ReCaption"), kde(WEB), listOf(
            Blok("qr", tx("psn-cs", "psn-en")),
            p("ReCaption potřebuje vlastní 🔵 účet. Na 🟢 svém účtu se hraje dál.", "ReCaption needs its own 🔵 account. You keep playing on your 🟢 account."),
            ol(i("<a class=\"stahnout\" href=\"https://www.playstation.com/cs-cz/support/account/create-account-for-psn/\" target=\"_blank\" rel=\"noopener\">Založit účet PlayStation</a>",
                "<a class=\"stahnout\" href=\"https://www.playstation.com/en-gb/support/account/create-account-for-psn/\" target=\"_blank\" rel=\"noopener\">Create a PlayStation account</a>"),
                i("Jiný e-mail než u 🟢 herního účtu → potvrdit v e-mailu.", "A different e-mail than the 🟢 gaming account → confirm it in the e-mail."),
                i("Datum narození dospělého.", "An adult's date of birth.")),
            pozn("PlayStation Plus není potřeba.", "No PlayStation Plus needed."),
        ), kdy = PS_TV, klip = Klip("psn")),
        Podkrok("uzivatel", tx("🔵 Uživatel na PS5", "🔵 User on the PS5"), kde(PS5), listOf(
            ol(i("Na PS5 vpravo nahoře <b>ikona profilu</b> → <b>Přepnout uživatele</b>.", "On the PS5, the <b>profile icon</b> at the top right → <b>Switch User</b>."),
                i("<b>Přidat uživatele</b> → <b>Přidat uživatele do tohoto systému PS5</b> → <b>Začít</b>.", "<b>Add User</b> → <b>Add User to This PS5</b> → <b>Get Started</b>."),
                i("Přihlásit se 🔵 účtem (QR kódem nebo e-mailem).", "Sign in with the 🔵 account (QR code or e-mail)."),
                i("Zapamatovat si jméno 🔵 uživatele.", "Remember the 🔵 user's name.")),
        ), kdy = PS_TV),
        Podkrok("rp", tx("Remote Play na PS5", "Remote Play on the PS5"), kde(PS5), listOf(
            ol(i("Na PS5 přepnout na <b>🔵 uživatele</b>.", "On the PS5 switch to the <b>🔵 user</b>."),
                i("Nastavení → Systém → Aplikace Remote Play → zapnout <b>Povolit aplikaci Remote Play</b>.", "Settings → System → Remote Play → turn on <b>Enable Remote Play</b>."),
                i("Tamtéž zapnout <b>Skrýt stav připojení aplikace Remote Play</b> – u 🔵 i u 🟢 uživatele.", "In the same place turn on <b>Hide Remote Play Connection Status Pop-Up</b> – for both the 🔵 and the 🟢 user.")),
            pozn("<b>Spárovat zařízení</b> zatím ne – až v kroku Připojení.", "Don't use <b>Pair Device</b> yet – that's in the Connecting step."),
        ), kdy = PS_TV),
        Podkrok("xbox", tx("Xbox a účet Microsoft", "Xbox and Microsoft account"), vs(v(IPH, "🎮 Xbox + 📱 iPhone", "🎮 Xbox + 📱 iPhone"), v(null, "🎮 Xbox + 📱 telefon", "🎮 Xbox + 📱 phone")), listOf(
            ol(i("Na Xboxu: Nastavení → Zařízení a připojení → Vzdálené funkce → zapnout <b>Povolit vzdálené funkce</b>.", "On the Xbox: Settings → Devices & connections → Remote features → turn on <b>Enable remote features</b>."),
                i("Nastavení → Obecné → Režim napájení → <b>Spánek</b>.", "Settings → General → Power mode → <b>Sleep</b>."),
                i("V ReCaptionu zmáčknout <b>Přihlásit účet Microsoft</b> – ukáže se kód.", "In ReCaption press <b>Sign in with a Microsoft account</b> – a code appears."),
                i("V telefonu nebo počítači otevřít <a href=\"https://www.microsoft.com/link\" target=\"_blank\" rel=\"noopener\">microsoft.com/link</a> → zadat kód → přihlásit se účtem, kterým se hraje.",
                    "On a phone or computer open <a href=\"https://www.microsoft.com/link\" target=\"_blank\" rel=\"noopener\">microsoft.com/link</a> → enter the code → sign in with the account you play with."),
                i("Vybrat svůj Xbox.", "Pick your Xbox.")),
        ), kdy = XBOX, klip = Klip(null)),
    ), kdy = S_TV)

    // ---------------- 4 · Překlad ----------------
    private val PREKLAD = Krok("preklad", T("Překlad", "Translation"), listOf(
        Podkrok("preklad", tx("Překlad", "Translation"), KDE_APP, listOf(
            ol(i("Zmáčknout <b>Stáhnout</b> (jazykový balíček, jen jednou).", "Press <b>Download</b> (the language pack, only once).", NE_IPH),
                i("V iPhonu: <b>Titulky</b> → jazyk překladu → <b>Stáhnout jazyk</b> (offline překladač Applu, iOS 18 a novější).", "On the iPhone: <b>Subtitles</b> → translation language → <b>Download language</b> (Apple's offline translator, iOS 18 or newer).", IPH),
                i("Překladový model se stáhl v kroku Příprava.", "The translation model was downloaded in the Setup step.", PC),
                i("<b>DeepL</b> – přesnější online překlad, zdarma s vlastním klíčem:", "<b>DeepL</b> – a more accurate online translation, free with your own key:", JEN_WEB),
                i("<b>DeepL</b> – nepovinné, přesnější online překlad, zdarma s vlastním klíčem. Bez klíče zůstává offline překlad.", "<b>DeepL</b> – optional, a more accurate online translation, free with your own key. Without a key, translation stays offline.", k(na = "pc", beh = "pc"))),
            volby("v-dl", "dl",
                m("ne", tx("Stačí offline překlad", "Offline translation is enough"), tx("zmáčknout <b>Přeskočit – zůstat u offline překladu</b>", "press <b>Skip – stay with offline translation</b>")),
                m("ano", tx("Chci i DeepL", "I want DeepL too"), tx("účet a klíč v dalších podkrocích", "account and key in the next sub-steps"))),
        ), klip = Klip(null, NE_IPH), app = "lang", pc = "deepl"),
        Podkrok("ucet", tx("DeepL – účet", "DeepL – account"), kde(WEB), listOf(
            qr("deepl"),
            ol(i("<a class=\"stahnout\" href=\"https://www.deepl.com/pro#api\" target=\"_blank\" rel=\"noopener\">DeepL – záložka API</a> → u <b>Developer</b> zmáčknout <b>Sign up for free</b>.",
                "<a class=\"stahnout\" href=\"https://www.deepl.com/pro#api\" target=\"_blank\" rel=\"noopener\">DeepL – API tab</a> → on <b>Developer</b> press <b>Sign up for free</b>."),
                i("Vyplnit e-mail a heslo, plán nechat <b>Developer</b> → potvrdit e-mail.", "Enter an e-mail and password, keep the <b>Developer</b> plan → confirm the e-mail."),
                i("Už je účet DeepL? Přihlásit se a zmáčknout totéž tlačítko.", "Already have a DeepL account? Sign in and press the same button.")),
            pozn("Zdarma 1 000 000 znaků. Visí to na „Security check“? Vypnout VPN nebo blokování reklam.", "Free for 1,000,000 characters. Stuck on “Security check”? Turn off VPN or ad blocking."),
        ), kdy = k(dl = "ano"), klip = Klip("ucet")),
        Podkrok("klic", tx("DeepL – klíč", "DeepL – key"), Text(listOf(V(PC_MAC, MAC_K), V(PC, POCITAC), V(IPH, IPHONE), V(WEBEM, WEB), V(null, TEL_TV))), listOf(
            ol(i("Čtvereček v TV naskenovat telefonem.", "Scan the QR code on the TV with a phone.", k(na = "ovladac")),
                i("Otevřít <a href=\"https://www.deepl.com/your-account/keys\" target=\"_blank\" rel=\"noopener\">stránku s klíči</a>.", "Open <a href=\"https://www.deepl.com/your-account/keys\" target=\"_blank\" rel=\"noopener\">the keys page</a>."),
                i("U klíče zmáčknout <b>ikonu kopírování</b> (žádný není? <b>Create key</b>).", "Press the <b>copy icon</b> next to the key (none there? <b>Create key</b>)."),
                i("V ReCaptionu podržet prst v políčku → <b>Vložit</b> → <b>Uložit a ověřit klíč</b>.", "In ReCaption long-press the field → <b>Paste</b> → <b>Save and check key</b>.", KAMERA),
                i("V iPhonu: <b>Titulky</b> → <b>Lepší překlad (DeepL)</b> → <b>Klíč DeepL</b> podržet prst → <b>Vložit</b> → <b>Uložit</b>.", "On the iPhone: <b>Subtitles</b> → <b>Better translation (DeepL)</b> → long-press <b>DeepL key</b> → <b>Paste</b> → <b>Save</b>.", IPH),
                i("V počítači: <b>Vložit klíč</b> → vložit (Ctrl+V, na Macu ⌘V) → <b>OK</b>.", "On the computer: <b>Enter key</b> → paste (Ctrl+V, on a Mac ⌘V) → <b>OK</b>.", PC_WIN),
                i("Na Macu: <b>Vložit klíč</b> → vložit (⌘V) → <b>OK</b>.", "On the Mac: <b>Enter key</b> → paste (⌘V) → <b>OK</b>.", PC_MAC),
                i("Na stránce ReCaption podržet prst v políčku → <b>Vložit</b> → <b>Odeslat do TV</b>.", "On the ReCaption page long-press the field → <b>Paste</b> → <b>Send to TV</b>.", k(tv = "atv", na = "ovladac,jine")),
                i("Hotovo, když svítí <b>✔ DeepL je nastavený</b>.", "Done when <b>✔ DeepL is set up</b> shows.", NE_IPH),
                i("Hotovo, když Domů ukazuje <b>DeepL online + offline</b>.", "Done when Home shows <b>DeepL online + offline</b>.", k(na = "iphone,pc"))),
        ), kdy = k(dl = "ano"), klip = Klip("klic", NE_IPH)),
    ))

    // ---------------- 5 · Zobrazení titulků (jen Android TV – u LG / Samsungu kreslí pruh TV sama) ----------------
    private val ZOBRAZENI = Krok("zobrazeni", T("Zobrazení titulků", "Showing subtitles"), listOf(
        Podkrok("zobrazeni", tx("Zobrazení titulků", "Showing subtitles"), kde(TEL), listOf(
            p("Jen zmáčknout <b>Pokračovat</b>.", "Just press <b>Continue</b>."),
        ), kdy = LGS),
        Podkrok("povolit", tx("Povolit v Usnadnění", "Allow in Accessibility"), kde(TV), listOf(
            ol(i("Zmáčknout <b>Otevřít nastavení TV</b>.", "Press <b>Open TV settings</b>."),
                i("Dole zvolit <b>ReCaption TV</b> → zapnout → <b>OK</b>.", "At the bottom choose <b>ReCaption TV</b> → turn on → <b>OK</b>."),
                i("Zmáčknout <b>Zpět</b> – průvodce pokračuje sám.", "Press <b>Back</b> – the guide continues by itself.")),
            pozn("Titulky po aktualizaci nejdou? V Usnadnění ReCaption TV vypnout a zapnout.", "Subtitles not showing after an update? Turn ReCaption TV off and on in Accessibility."),
            // Android 13+: u appky nainstalované mimo obchod je Usnadnění zašedlé („Omezené nastavení“)
            pozn("ReCaption TV je v Usnadnění zašedlý nebo píše <b>Omezené nastavení</b>? Nastavení → Aplikace → ReCaption TV → <b>⋮</b> (nebo dole v seznamu) → <b>Povolit omezená nastavení</b>, pak ReCaption TV v Usnadnění zapnout znovu.",
                "ReCaption TV greyed out in Accessibility or says <b>Restricted setting</b>? Settings → Apps → ReCaption TV → <b>⋮</b> (or at the bottom of the list) → <b>Allow restricted settings</b>, then turn ReCaption TV on in Accessibility again."),
        ), kdy = ATV, klip = Klip(null), app = "perm"),
    ), kdy = ATV)

    // ---------------- 6 · Připojení (jen PlayStation – Xbox se připojil v kroku Konzole) ----------------
    private val PRIPOJENI = Krok("pripojeni", T("Připojení", "Connecting"), listOf(
        Podkrok("xbox", tx("Xbox připojen", "Xbox connected"), KDE_APP, listOf(
            p("Není co párovat – zmáčknout <b>Pokračovat</b>.", "Nothing to pair – press <b>Continue</b>."),
        ), kdy = XBOX),
        Podkrok("najit", tx("Najít PlayStation", "Find the PlayStation"), kde(PS5), listOf(
            ol(i("Zapnout PS5 – stejná Wi‑Fi nebo kabel do stejného routeru.", "Turn on the PS5 – same Wi‑Fi or a cable to the same router."),
                i("PS5 se najde sama. Nenajde? Na PS5: Nastavení → Síť → Stav připojení → <b>Adresa IPv4</b> → opsat nebo načíst kamerou 📷.",
                    "The PS5 is found by itself. Not found? On the PS5: Settings → Network → Connection Status → <b>IPv4 Address</b> → type it in or read it with the camera 📷.", KAMERA),
                i("PS5 se najde sama. Nenajde? Na PS5: Nastavení → Síť → Stav připojení → <b>Adresa IPv4</b> → opsat.",
                    "The PS5 is found by itself. Not found? On the PS5: Settings → Network → Connection Status → <b>IPv4 Address</b> → type it in.", k(na = "ovladac,jine")),
                i("V iPhonu: <b>Konzole</b> → <b>Najít PS5 v síti</b>. Nenajde? Na PS5: Nastavení → Síť → Stav připojení → <b>Adresa IPv4</b> → napsat nebo načíst kamerou 📷.",
                    "On the iPhone: <b>Console</b> → <b>Find PS5 on the network</b>. Not found? On the PS5: Settings → Network → Connection Status → <b>IPv4 Address</b> → type it in or read it with the camera 📷.", IPH),
                i("Počítač najde PS5 v síti sám. Nenajde? <b>Hledat znovu</b> – PS5 musí být zapnutá, ne v klidovém režimu.", "The computer finds the PS5 on the network by itself. Not found? <b>Search again</b> – the PS5 must be on, not in rest mode.", PC)),
            pozn("Video ukazuje celé připojení.", "The video shows the whole connection.", kdy = k(klip = true)),
        ), kdy = PS, klip = Klip(null, NE_IPH)),
        Podkrok("ucet", vs(v(HRA_PC, "🟢 Herní účet", "🟢 Gaming account"), v(null, "🔵 Účet pro ReCaption", "🔵 Account for ReCaption")), Text(APP_PAR), listOf(
            p(vs(v(HRA_PC, "V počítači: <b>PS5 · nespárováno</b> → <b>Spárovat</b> – přihlásit se 🟢 herním účtem (tím, na kterém se hraje).", "On the computer: <b>PS5 · not paired</b> → <b>Pair</b> – sign in with the 🟢 gaming account (the one you play on)."),
                v(PC, "V počítači: <b>PS5 · nespárováno</b> → <b>Spárovat</b> – přihlásit se 🔵 účtem pro ReCaption, ne herním.", "On the computer: <b>PS5 · not paired</b> → <b>Pair</b> – sign in with the 🔵 account for ReCaption, not the gaming one."),
                v(IPH, "V iPhonu: <b>Konzole</b> → <b>Přihlásit účtem PlayStation</b> (nebo <b>Použít účet 🔵 JMÉNO</b>) – vždy 🔵 účtem, ne herním.", "On the iPhone: <b>Console</b> → <b>Sign in with PlayStation account</b> (or <b>Use account 🔵 NAME</b>) – always the 🔵 account, not the gaming one."),
                v(null, "Zmáčknout <b>Použít účet 🔵 JMÉNO</b>, nebo <b>Přihlásit se účtem</b> – vždy 🔵 účtem, ne herním.", "Press <b>Use account 🔵 NAME</b>, or <b>Sign in with the account</b> – always the 🔵 account, not the gaming one."))),
            // PC (29. 11. 2026, přání majitele): víc účtů, každý s vlastním spárováním (ReCaption pro PC, UctyOkno)
            pozn("Víc účtů (třeba další člen rodiny, nebo 🟢 pro hraní na PC i 🔵 pro čtení do TV): ⚙ → <b>Účty PlayStation</b> → <b>+ Účet</b>. Každý účet má vlastní spárování.",
                "More accounts (another family member, or 🟢 for playing on the computer and 🔵 for reading for the TV): ⚙ → <b>PlayStation accounts</b> → <b>+ Account</b>. Each account has its own pairing.", kdy = PC),
        ), kdy = PS, klip = Klip("ucet", NE_IPH), pc = "ps5"),
        Podkrok("prihlaseni", tx("Přihlášení", "Sign-in"), Text(listOf(V(IPH, IPHONE), V(KAMERA, TEL), V(null, WEB))), listOf(
            ol(i("Čtvereček naskenovat telefonem (i iPhonem), nebo <b>Přihlásit v prohlížeči</b>.", "Scan the QR code with a phone (an iPhone works too), or <b>Sign in in the browser</b>."),
                i("Zadat e-mail a heslo účtu; u <b>Passkey</b> zmáčknout <b>Remind Me Later</b>.", "Enter the account's e-mail and password; at <b>Passkey</b> press <b>Remind Me Later</b>."),
                i("Adresu bílé stránky „redirect“ zkopírovat a vložit.", "Copy the address of the white “redirect” page and paste it."),
                i("Hotovo, když svítí <b>Účet · JMÉNO</b>.", "Done when <b>Account · NAME</b> shows."),
                kdy = PC),
            ol(i("Na stránce Sony v iPhonu zadat e-mail a heslo 🔵 účtu.", "On the Sony page on the iPhone enter the 🔵 account's e-mail and password."),
                i("Hotovo, když Konzole ukazuje jméno 🔵 účtu.", "Done when Console shows the 🔵 account's name."),
                kdy = IPH),
            ol(i("Zadat e-mail a heslo 🔵 účtu.", "Enter the 🔵 account's e-mail and password."),
                i("Hotovo, když svítí <b>Ověřený účet: 🔵 JMÉNO</b>.", "Done when <b>Verified account: 🔵 NAME</b> shows."),
                kdy = KAMERA),
            ol(i("Čtvereček v TV naskenovat telefonem (nebo adresu otevřít v počítači) → <b>Přihlásit se u PlayStation</b>.", "Scan the QR code on the TV with a phone (or open the address on a computer) → <b>Sign in to PlayStation</b>."),
                i("Zadat e-mail a heslo 🔵 účtu.", "Enter the 🔵 account's e-mail and password."),
                i("Na bílé stránce „redirect“ klepnout na adresu nahoře → <b>Kopírovat</b>.", "On the white “redirect” page tap the address at the top → <b>Copy</b>."),
                i("Zpět na kartu ReCaption → <b>Vložit</b>.", "Back to the ReCaption tab → <b>Paste</b>."),
                i("Hotovo, když svítí <b>Ověřený účet: 🔵 JMÉNO</b>.", "Done when <b>Verified account: 🔵 NAME</b> shows."),
                kdy = k(na = "ovladac,jine")),
            pozn("Svítí jméno 🟢 herního účtu? <b>Přihlásit jiný účet</b> a stránku otevřít v anonymním okně.", "Shows the 🟢 gaming account's name? <b>Sign in another account</b> and open the page in a private window.", kdy = k(na = "ovladac,jine")),
        ), kdy = PS, klip = Klip("prihlaseni", NE_IPH)),
        Podkrok("rp", tx("Remote Play na PS5", "Remote Play on the PS5"), kde(PS5), listOf(
            ol(i("Na PS5 přepnout na <b>🔵 uživatele</b>.", "On the PS5 switch to the <b>🔵 user</b>."),
                i("Zkontrolovat, že je zapnuté <b>Povolit aplikaci Remote Play</b>.", "Check that <b>Enable Remote Play</b> is on.")),
        ), kdy = PS_TV, klip = Klip("rp")),
        // hraní na PC: Remote Play pod 🟢 herním účtem (druhý účet není potřeba)
        Podkrok("rp", tx("Remote Play na PS5", "Remote Play on the PS5"), kde(PS5), listOf(
            ol(i("Na PS5 pod 🟢 herním účtem: Nastavení → Systém → Aplikace Remote Play → zapnout <b>Povolit aplikaci Remote Play</b>.", "On the PS5 under the 🟢 gaming account: Settings → System → Remote Play → turn on <b>Enable Remote Play</b>.")),
        ), kdy = HRA_PC, pc = "ps5"),
        Podkrok("cislo", tx("Číslo z PS5", "Number from the PS5"), Text(APP_PAR.map { V(it.kdy, T("🎮 PS5 → " + it.t.cs, "🎮 PS5 → " + it.t.en)) }), listOf(
            ol(i("Na PS5 pod 🔵: Nastavení → Systém → Aplikace Remote Play → <b>Spárovat zařízení</b>.", "On the PS5 under 🔵: Settings → System → Remote Play → <b>Pair Device</b>.", S_TV),
                i("Na PS5 pod 🟢: Nastavení → Systém → Aplikace Remote Play → <b>Spárovat zařízení</b>.", "On the PS5 under 🟢: Settings → System → Remote Play → <b>Pair Device</b>.", HRA_PC),
                i("Osmimístné číslo opsat nebo načíst kamerou 📷.", "Type in the eight-digit number or read it with the camera 📷.", KAMERA),
                i("Osmimístné číslo opsat.", "Type in the eight-digit number.", k(na = "ovladac,jine")),
                i("Osmimístné číslo opsat do ReCaptionu v počítači.", "Type the eight-digit number into ReCaption on the computer.", PC),
                i("V iPhonu: číslo napsat do <b>Osmimístný kód z PS5</b> → <b>Spárovat</b>, nebo načíst kamerou 📷 (spáruje se samo).", "On the iPhone: type the number into <b>Eight-digit code from the PS5</b> → <b>Pair</b>, or read it with the camera 📷 (pairs by itself).", IPH),
                i("Hotovo, když svítí <b>Spárováno</b>.", "Done when <b>Paired</b> shows.")),
            pozn("Chyba <b>CE‑110032‑7</b>? Na PS5 přepnout na uživatele, kterého ukazuje ReCaption, a vyvolat nové číslo.",
                "Error <b>CE‑110032‑7</b>? Switch the PS5 to the user ReCaption shows and get a new number."),
        ), kdy = PS, klip = Klip("cislo", NE_IPH)),
        // hraní na PC (29. 11. 2026, přání majitele): ovladač připojený přímo k PC, jeho vstup jde do PS5
        Podkrok("ovladac", tx("Ovladač", "Controller"), KDE_PC, listOf(
            ol(i("DualSense nebo DualShock 4 připojit k počítači kabelem USB.", "Connect a DualSense or DualShock 4 to the computer with a USB cable."),
                i("Nebo přes Bluetooth: na ovladači držet <b>Create</b> (DualShock 4: <b>Share</b>) a <b>PS</b>, až lišta bliká; pak ve Windows Nastavení → Bluetooth a zařízení → <b>Přidat zařízení</b>, na Macu Nastavení systému → <b>Bluetooth</b>.",
                    "Or via Bluetooth: on the controller hold <b>Create</b> (DualShock 4: <b>Share</b>) and <b>PS</b> until the light bar flashes; then on Windows Settings → Bluetooth &amp; devices → <b>Add device</b>, on a Mac System Settings → <b>Bluetooth</b>."),
                i("Hotovo, když svítí <b>Ovladač · jméno ovladače</b>.", "Done when <b>Controller · controller name</b> shows.")),
            pozn("Jde i jiný herní ovladač pro PC, nebo klávesnice: WASD levá páčka, šipky směrový kříž, Enter ×, Backspace ○.",
                "Another game controller for PCs works too, or the keyboard: WASD left stick, arrows d-pad, Enter ×, Backspace ○."),
        ), kdy = HRA_PC, pc = "ovladac"),
    ), kdy = PS)

    // ---------------- cesty v aplikaci (názvy z textů aplikace, ať návody a průvodce sedí s tím, co hráč vidí) ----------------

    /** Text aplikace [key] v jazyce [lang] (kód [Lang.code]). */
    private fun app(lang: String, key: String): String = I18n.t(Lang.ui(lang) ?: Lang.EN, key)

    /** Kde je Poslat vývojáři v appce pro Android: ⚙ Nastavení → Experimentální → Ladění a hlášení → Poslat vývojáři (od 1.4-rc23). */
    private fun poslatAndroid(lang: String) = "⚙ " + listOf("m_settings", "dl_section", "dbg_group", "snd_btn").joinToString(" → ") { app(lang, it) }

    /** Kde je Poslat vývojáři na iPhonu: Domů → Poslat vývojáři. */
    private fun poslatIphone(lang: String) = app(lang, "m_home") + " → " + app(lang, "snd_btn")

    /** „Něco nejde?“ v jazycích aplikace (začátek poznámky v Hotovo). */
    private val NEJDE = mapOf("cs" to "Něco nejde?", "sk" to "Niečo nejde?", "en" to "Something not working?", "pl" to "Coś nie działa?",
        "de" to "Etwas geht nicht?", "hu" to "Valami nem működik?", "uk" to "Щось не працює?", "es" to "¿Algo no funciona?",
        "fr" to "Un problème ?", "it" to "Qualcosa non funziona?", "hi" to "कुछ काम नहीं कर रहा?")

    /** Poznámka v Hotovo pro Android: „Něco nejde? ⚙ Nastavení → … → <b>Poslat vývojáři</b>.“ ve všech jazycích (cesta z textů aplikace). */
    private fun nejdeAndroid(): T {
        fun x(l: String) = NEJDE.getValue(l) + " " + poslatAndroid(l).replace(Regex("""→ ([^→]+)$"""), "→ <b>$1</b>") + (if (l == "hi") "।" else ".")
        return T(x("cs"), x("en"), NEJDE.keys.filter { it != "cs" && it != "en" }.associateWith { x(it) })
    }

    // ---------------- Hotovo ----------------
    private val HOTOVO = Krok("hotovo", T("Hotovo", "Done"), listOf(
        Podkrok("hrat", tx("Hrát", "Play"), vs(v(HRA_MAC, "🎮 PS5 + 💻 Mac", "🎮 PS5 + 💻 Mac"), v(HRA_PC, "🎮 PS5 + 💻 počítač", "🎮 PS5 + 💻 computer"), v(PC_MAC, "🎮 PS5 + 💻 Mac + 📺 TV", "🎮 PS5 + 💻 Mac + 📺 TV"), v(PC, "🎮 PS5 + 💻 počítač + 📺 TV", "🎮 PS5 + 💻 computer + 📺 TV"), v(k(na = "iphone", ko = "xbox"), "🎮 Xbox + 📱 iPhone + 📺 TV", "🎮 Xbox + 📱 iPhone + 📺 TV"), v(IPH, "🎮 PS5 + 📱 iPhone + 📺 TV", "🎮 PS5 + 📱 iPhone + 📺 TV"), v(k(ko = "xbox", tv = "lg,samsung,atv_display"), "🎮 Xbox + 📱 telefon + 📺 TV", "🎮 Xbox + 📱 phone + 📺 TV"), v(XBOX, "🎮 Xbox + 📺 TV", "🎮 Xbox + 📺 TV"),
            v(POTREBA_TELEFON, "🎮 PS5 + 📱 telefon + 📺 TV", "🎮 PS5 + 📱 phone + 📺 TV"), v(null, "🎮 PS5 + 📺 TV", "🎮 PS5 + 📺 TV")), listOf(
            ol(i("Na PS5 přepnout zpět na 🟢 <b>herní účet</b>.", "On the PS5 switch back to the 🟢 <b>gaming account</b>.", PS_TV),
                i("V TV spustit <b>ReCaption</b> → vybrat HDMI s konzolí.", "On the TV start <b>ReCaption</b> → pick the HDMI input with the console.", LGS),
                i("V TV otevřít <b>ReCaption TV</b> – zobrazovač se spustí a telefon si najde sám.", "On the TV open <b>ReCaption TV</b> – the display starts and finds the phone by itself.", k(tv = "atv_display", na = "telefon")),
                i("V TV otevřít <b>ReCaption TV</b> – zobrazovač se spustí a iPhone si najde sám.", "On the TV open <b>ReCaption TV</b> – the display starts and finds the iPhone by itself.", k(tv = "atv_display", na = "iphone")),
                i("V telefonu zmáčknout <b>▶</b> (Spustit).", "On the phone press <b>▶</b> (Start).", ANDR_CTE),
                i("V iPhonu na Domů zmáčknout <b>▶</b> (■ = konec).", "On the iPhone, on Home, press <b>▶</b> (■ = stop).", IPH),
                i("V počítači zmáčknout <b>Spustit</b> a pak PS5 zapnout ovladačem – počítač se připojí sám.", "On the computer press <b>Start</b>, then turn on the PS5 with the controller – the computer connects by itself.", PC_CTE),
                i("V počítači zmáčknout <b>Hrát</b> – hra se otevře v okně na počítači.", "On the computer press <b>Play</b> – the game opens in a window on the computer.", HRA_PC),
                i("V ReCaptionu zmáčknout <b>▶</b> (Spustit) → <b>Zpět do hry</b>.", "In ReCaption press <b>▶</b> (Start) → <b>Back to game</b>.", ATV),
                i("Ve hře zapnout <b>anglické titulky</b> (GTA VI i pozadí: Settings → UI → Subtitles &amp; Captions → Background).", "Turn on <b>English subtitles</b> in the game (GTA VI also the background: Settings → UI → Subtitles &amp; Captions → Background).")),
            p(vs(v(LGS, "Vzhled titulků při hře: <b>OK</b> na ovladači TV.", "Subtitle look while playing: <b>OK</b> on the TV remote."),
                v(null, "Vzhled titulků: stránka <b>Titulky</b> v ReCaptionu.", "Subtitle look: the <b>Subtitles</b> page in ReCaption."))),
            pozn(vs(v(PC, "Něco nejde? V počítači ⚙ Nastavení → <b>Poslat vývojáři</b>.", "Something not working? On the computer ⚙ Settings → <b>Send to developer</b>."),
                v(IPH, "Něco nejde? V iPhonu na Domů → <b>Poslat vývojáři</b>.", "Something not working? On the iPhone, on Home → <b>Send to developer</b>."),
                V(null, nejdeAndroid()))),
            // 1.4: dvě appky – v TV omylem appka pro telefon (nebo naopak) → na Domů varování s tlačítkem Opravit (Updater.switchVariant)
            pozn("Domů hlásí <b>Tahle appka je pro jiný typ zařízení</b>? Zmáčknout <b>Opravit</b> – správná appka se stáhne a nainstaluje sama.",
                "Home says <b>This app is for a different device type</b>? Press <b>Fix</b> – the right app downloads and installs by itself.", kdy = k(na = "telefon,ovladac,jine", beh = "web")),
        ), klip = Klip("hrat", NE_IPH), app = "done", pc = "hotovo"),
        Podkrok("telefon", tx("Telefon při hraní", "The phone while playing"), kde(TEL), listOf(
            ul(i("Telefon na nabíječku, stejná Wi‑Fi jako konzole a TV.", "Phone on the charger, same Wi‑Fi as the console and TV."),
                i("Zapnout ⚙ Nastavení → Obecné → Telefon jako čtečka → <b>Nezhasínat displej telefonu</b> (se zhasnutým čte pomalu).", "Turn on ⚙ Settings → General → Phone as a reader → <b>Keep phone screen on</b> (with it off, reading is slow)."),
                i("<b>☾</b> na Domů ztmaví displej, čte se dál.", "<b>☾</b> on Home darkens the screen, reading goes on."),
                i("Když se zeptá na běh na pozadí → <b>Povolit</b>. Telefon Samsung: tamtéž <b>Nikdy neuspávat telefon (Samsung)</b>.", "When asked about background use → <b>Allow</b>. Samsung phone: in the same place <b>Never let the phone sleep (Samsung)</b>.")),
        ), kdy = ANDR_CTE),
        Podkrok("telefon", tx("iPhone při hraní", "The iPhone while playing"), kde(IPHONE), listOf(
            ul(i("iPhone na nabíječku, stejná Wi‑Fi jako konzole a TV.", "iPhone on the charger, same Wi‑Fi as the console and TV."),
                i("ReCaption nechat otevřený – na pozadí ho iOS zastaví. Displej nezhasne sám.", "Keep ReCaption open – iOS stops it in the background. The screen stays on by itself."),
                i("<b>☾</b> na Domů ztmaví displej, čte se dál.", "<b>☾</b> on Home darkens the screen, reading goes on."),
                i("Kolik dní zbývá do nového nahrání, ukazuje Domů.", "Home shows how many days are left until the next install.")),
        ), kdy = IPH),
        Podkrok("pc", tx("Počítač při hraní", "The computer while playing"), KDE_PC, listOf(
            ul(i("Počítač na napájení, stejná síť jako PS5 a TV.", "The computer on power, the same network as the PS5 and the TV.", PC_CTE),
                i("Počítač na napájení, stejná síť jako PS5.", "The computer on power, the same network as the PS5.", HRA_PC),
                i("⚙ → Použití → <b>Nezhasínat PC při překladu</b> – PC neusne a čte rychle.", "⚙ → Use → <b>Keep PC awake while translating</b> – the computer doesn't sleep and reads fast.", k(os = "win")),
                // Mac: caffeinate (Nezhasinat.kt) – zavřené víko Mac uspí i tak (dokumenty/pc/CTI-ME.md)
                i("⚙ → Použití → <b>Nezhasínat Mac při překladu</b> – Mac neusne a čte rychle. Víko nechat otevřené.", "⚙ → Use → <b>Keep Mac awake while translating</b> – the Mac doesn't sleep and reads fast. Keep the lid open.", k(os = "mac")),
                i("Okno hry nechat otevřené, ne minimalizované.", "Keep the game window open, not minimised.", HRA_PC)),   // čtečka 0.8 okno hry nemá
        ), kdy = PC),
        Podkrok("vic", tx("Víc TV nebo konzolí", "More TVs or consoles"), KDE_APP, kdy = NE_PC, bloky = listOf(
            ul(i("<b>Další PS5</b>: Konzole → <b>Spárovat další PS5</b>.", "<b>Another PS5</b>: Console → <b>Pair another PS5</b>.", PS),
                i("<b>PS5 i Xbox</b>: ⚙ Nastavení → Obecné → <b>Konzole</b>.", "<b>PS5 and Xbox</b>: ⚙ Settings → General → <b>Console</b>.", NE_IPH),
                i("<b>PS5 i Xbox</b>: stránka <b>Konzole</b> → <b>Konzole</b>.", "<b>PS5 and Xbox</b>: the <b>Console</b> page → <b>Console</b>.", IPH),
                i("<b>Dvě TV LG / Samsung</b>: stačí jeden telefon.", "<b>Two LG / Samsung TVs</b>: one phone is enough.", ANDR_LGS),
                // jen u Android TV (i zobrazovače) – u LG / Samsungu a iPhonu by rada mátla
                i("<b>Dvě Android TV</b>: ReCaption TV do každé.", "<b>Two Android TVs</b>: ReCaption TV on each.", k(tv = "atv,atv_display"))),
        )),
    ))

    // ---------------- Přehled „Co je potřeba“ (před krokem 0, přání majitele 24. 11. 2026) ----------------

    /** Položka přehledu; [nepovinne] = šedě s „nepovinné“. */
    class Polozka(val t: T, val nepovinne: Boolean = false)

    /** Řádek přehledu = jedno zařízení / věc; [bunky] po sloupcích [PREHLED_SLOUPCE] (prázdná = v tom sloupci není potřeba). */
    class Radek(val ikona: String, val nazev: T, val bunky: List<List<Polozka>>)

    /** Sloupce přehledu: Android TV a LG / Samsung (u nich čte telefon). */
    val PREHLED_SLOUPCE: List<T> = listOf(T("Android TV / Google TV", "Android TV / Google TV"), T("TV LG / Samsung", "LG / Samsung TV"))

    private fun po(cs: String, en: String, nepovinne: Boolean = false) = Polozka(T(cs, en), nepovinne)
    private val KONZOLE_POTREBA = listOf(
        po("<b>PlayStation 5</b>: 🟢 herní účet – hraje se na něm jako dřív", "<b>PlayStation 5</b>: 🟢 gaming account – you play on it as before"),
        po("+ 🔵 druhý účet jen pro ReCaption (zdarma) s povoleným Remote Play", "+ 🔵 a second account just for ReCaption (free) with Remote Play enabled"),
        po("<b>Xbox</b>: účet Microsoft, kterým se hraje (zapnuté vzdálené funkce)", "<b>Xbox</b>: the Microsoft account you play with (remote features on)"),
    )

    /** Co je potřeba – zařízení pod sebou, sloupce podle TV. */
    val PREHLED: List<Radek> = listOf(
        Radek("tv", T("Televize", "TV"), listOf(
            listOf(po("Aplikace <b>ReCaption TV</b> v TV – čte titulky a ukazuje překlad přes hru", "The <b>ReCaption TV</b> app on the TV – reads the subtitles and shows the translation over the game"),
                po("jednou povolit pruh v Usnadnění", "allow the bar once in Accessibility"),
                po("slabší TV: jen ukazuje pruh, čte a překládá telefon s ReCaptionem", "weaker TV: it only shows the bar, a phone with ReCaption reads and translates", nepovinne = true)),
            listOf(po("Aplikace <b>ReCaption</b> v TV – ukazuje překlad přes hru", "The <b>ReCaption</b> app on the TV – shows the translation over the game"),
                po("<b>LG</b>: vývojářský režim + účet LG pro vývojáře (zdarma)", "<b>LG</b>: Developer Mode + an LG developer account (free)"),
                po("<b>Samsung</b>: vývojářský režim + Apps2Samsung v telefonu", "<b>Samsung</b>: developer mode + Apps2Samsung on the phone"),
                po("s iPhonem: LG nahraje iPhone (zkušební), Samsung jednou z telefonu s Androidem nebo počítače", "with an iPhone: the iPhone installs on LG (experimental), Samsung once from an Android phone or a computer", nepovinne = true)),
        )),
        Radek("konzole", T("Konzole", "Console"), listOf(KONZOLE_POTREBA, KONZOLE_POTREBA)),
        Radek("telefon", T("Telefon s Androidem", "Android phone"), listOf(
            listOf(po("pomocník při nastavení – nahraje ReCaption do TV, číslo z PS5 přečte kamerou; jde i jen ovladačem nebo na webu", "a setup helper – installs ReCaption on the TV, the camera reads the PS5 number; the remote or the web works too", nepovinne = true)),
            listOf(po("Aplikace <b>ReCaption</b> v telefonu – čte obraz hry, překládá a posílá titulky do TV", "The <b>ReCaption</b> app on the phone – reads the game picture, translates and sends the subtitles to the TV"),
                po("při hraní na nabíječce, Android 8 nebo novější", "on the charger while playing, Android 8 or newer"),
                po("zkušebně místo něj iPhone – nahrání z počítače programem Sideloadly, platí 7 dní", "experimental: an iPhone instead – installed from a computer with Sideloadly, valid for 7 days", nepovinne = true),
                po("zkušebně místo něj počítač s Windows nebo Mac (Apple Silicon) – jen PS5", "experimental: a Windows computer or a Mac (Apple Silicon) instead – PS5 only", nepovinne = true)),
        )),
        Radek("sit", T("Domácí síť", "Home network"), listOf(
            listOf(po("konzole a TV ve stejné síti (stejná Wi‑Fi nebo kabel do stejného routeru)", "the console and the TV on the same network (same Wi‑Fi or a cable to the same router)")),
            listOf(po("konzole, TV a telefon ve stejné síti (stejná Wi‑Fi nebo kabel do stejného routeru)", "the console, the TV and the phone on the same network (same Wi‑Fi or a cable to the same router)")),
        )),
        Radek("deepl", T("Lepší překlad", "Better translation"), listOf(
            listOf(po("klíč DeepL (zdarma) – přirozenější online překlad; bez něj se překládá offline", "a DeepL key (free) – a more natural online translation; without it, translation is offline", nepovinne = true)),
            listOf(po("klíč DeepL (zdarma) – přirozenější online překlad; bez něj se překládá offline", "a DeepL key (free) – a more natural online translation; without it, translation is offline", nepovinne = true)),
        )),
    )

    /** Celý průvodce v pořadí: 0 Začínáme (jen web), 1–6 hlavní kroky jako v aplikaci, poslední Hotovo. */
    val KROKY: List<Krok> = listOf(ZACINAME, JAZYKY, ZARIZENI, KONZOLE, PREKLAD, ZOBRAZENI, PRIPOJENI, HOTOVO)

    // ---------------- průvodce v aplikaci pro Android ----------------

    /**
     * Obrazovky průvodce v aplikaci pro Android v pořadí (index = `W_…` v MainActivity, zkouška v emulátoru jimi kliká naslepo)
     * a hlavní krok šablony, do kterého patří. Pořadí hlavních kroků = [KROKY] bez Začínáme (hlídá PruvodceSouladTest).
     */
    val APP_OBRAZOVKY: List<Pair<String, String>> = listOf(
        "langs" to "jazyky", "device" to "zarizeni", "tv" to "zarizeni", "console" to "konzole", "lang" to "preklad",
        "translate" to "preklad", "perm" to "zobrazeni", "pair" to "pripojeni", "done" to "hotovo",
    )

    /**
     * Obrazovky spárování PS5 (krok Připojení, „Spárování · 1 z 4“) a podkroky šablony, které na nich jsou – stejně v aplikaci
     * pro Android, na iPhonu i v návodech (`pomoc/ps5.md`). Pořadí podkroků = podkroky Připojení pro PS5 (hlídá test).
     */
    val PAROVANI: List<List<String>> = listOf(listOf("najit", "ucet"), listOf("prihlaseni"), listOf("rp"), listOf("cislo"))

    /** Pořadí obrazovky spárování (1..[PAROVANI].size) s podkrokem [podkrok]; 0 = podkrok na žádné není. */
    fun parovaniPoradi(podkrok: String): Int = PAROVANI.indexOfFirst { podkrok in it } + 1

    // ---------------- průvodce v ReCaptionu pro PC ----------------

    /** Obrazovky průvodce v ReCaptionu pro PC ([Podkrok.pc]) a hlavní krok šablony, ve kterém jsou. */
    val PC_OBRAZOVKY: List<Pair<String, String>> = listOf(
        "jazyk" to "jazyky", "pouziti" to "zarizeni", "priprava" to "zarizeni", "vystup" to "zarizeni", "tv" to "zarizeni",
        "ps5" to "pripojeni", "ovladac" to "pripojeni", "deepl" to "preklad", "hotovo" to "hotovo",
    )

    /** Volby v ReCaptionu pro PC: [ctecka] = čtečka pro TV [tv] (lg / samsung), jinak hraní na PC; [mac] = běží na Macu (Os.mac). */
    fun pcStav(ctecka: Boolean, tv: String, deepl: Boolean, mac: Boolean = false) =
        Stav(if (!ctecka) "pc" else if (tv == "samsung") "samsung" else "lg", "pc", "ps5", if (deepl) "ano" else "ne", "telefon", "pc",
            os = if (mac) "mac" else "win").normal()

    private fun obrazovkaPc(scr: String, s: Stav): List<Podkrok> = KROKY.flatMap { podkroky(it, s) }.filter { it.pc == scr }

    /** Nadpis obrazovky průvodce v ReCaptionu pro PC; null = obrazovka pro [s] v šabloně není. */
    fun pcNadpis(scr: String, s: Stav, lang: String): String? = obrazovkaPc(scr, s).firstOrNull()?.nazev?.pro(s)?.let { plain(it.get(lang), s, lang) }

    /** Body obrazovky průvodce v ReCaptionu pro PC (jako [appRadky]). */
    fun pcRadky(scr: String, s: Stav, lang: String): List<Pair<String, String>> = radky(obrazovkaPc(scr, s), s, lang)

    /** Kolik hlavních kroků ukáže průvodce v aplikaci pro [s] (bez Začínáme a Hotovo) – „Krok X z N“. */
    fun pocetKroku(s: Stav): Int = kroky(s).count { it.id != "instalace" && it.id != "hotovo" }

    // ---------------- fakta v ručně psaných návodech (pomoc/*.md, pomoc/en/*.md, pomoc/index.html) ----------------

    /** Název volby bez ikony na začátku („📱 Pomocník…“ → „Pomocník…“) – dlaždice na webu mají ikonu zvlášť. */
    private fun bezIkony(s: String) = s.replace(Regex("""^\S+\s+"""), "")

    private fun pocet(n: Int, lang: String): String = "$n " + when (lang) {
        "cs" -> if (n in 2..4) "kroky" else "kroků"
        "sk" -> if (n in 2..4) "kroky" else "krokov"
        "pl" -> if (n in 2..4) "kroki" else "kroków"
        "de" -> "Schritte"; "hu" -> "lépés"; "uk" -> if (n in 2..4) "кроки" else "кроків"; "es" -> "pasos"
        "fr" -> "étapes"; "it" -> "passaggi"; "hi" -> "चरण"
        else -> "steps"
    }

    /** Uvozovky kolem názvu z aplikace podle jazyka. */
    private fun uvoz(lang: String, t: String) = when (lang) { "cs", "sk", "de" -> "„$t“"; "pl" -> "„$t”"; else -> "\"$t\"" }

    /** Jazyky aplikace kromě češtiny a angličtiny (web má od 27. 11. 2026 průvodce a úvodní stránku ve všech). */
    private val JINE: List<String> get() = Lang.uiLangs.map { it.code }.filter { it != "cs" && it != "en" }

    /**
     * Fakta, která návody na webu přebírají ze šablony (všechny jazyky aplikace). V návodu je fakt mezi značkami
     * `<!--f:klíč-->…<!--/f-->` (jazyk podle složky: `pomoc/en/…` anglicky, `pomoc/sk/…` slovensky…, jinak česky; `<!--f:klíč@en-->` výslovně) a obsah
     * mezi nimi vkládá [vlozFakta] – ručně se nepíše. Texty bez HTML a apostrofů (jdou i do řetězců ve skriptech stránek).
     */
    fun fakta(): Map<String, T> {
        val atv = appStav("atv", "ovladac", "ps5", false, "tv")
        val cte = appStav("lg", "telefon", "ps5", false, "telefon")
        fun f(fn: (String) -> String) = T(fn("cs"), fn("en"), JINE.associateWith { l -> fn(l).replace("'", "’") })   // apostrof by rozbil řetězce ve skriptech stránek
        fun na(v: String) = f { l -> volba("na", v, atv, l)!!.first }
        val n = PAROVANI.size
        return linkedMapOf(
            "na_telefon" to na("telefon"), "na_jine" to na("jine"), "na_ovladac" to na("ovladac"),
            "na_iphone" to f { l -> volba("na", "iphone", cte.copy(na = "iphone"), l)!!.first },
            "tv_atv_display" to f { l -> volba("tv", "atv_display", atv, l)!!.first },
        ).let { m -> m + m.mapKeys { it.key + "_t" }.mapValues { (_, t) -> T(bezIkony(t.cs), bezIkony(t.en), t.jine.mapValues { bezIkony(it.value) }) } } + linkedMapOf(   // _t = bez ikony
            "parovani" to f { l -> pocet(n, l) + " (" + uvoz(l, app(l, "pg_sub").replace("%1", "1").replace("%2", "$n")) + ")" },
            "parovani_n" to f { "$n" },
            "kroky_atv" to f { l -> pocet(pocetKroku(atv), l) }, "kroky_atv_n" to f { "${pocetKroku(atv)}" },
            "kroky_ctecka" to f { l -> pocet(pocetKroku(cte), l) },
            "poslat_android" to f { l -> poslatAndroid(l) }, "poslat_iphone" to f { l -> poslatIphone(l) },
        )
    }

    /** Značka faktu v návodu: `<!--f:klíč[@jazyk]-->obsah<!--/f-->`. */
    val ZNACKA_FAKTU = Regex("""<!--f:([a-z_]+)(?:@([a-z]{2}))?-->(.*?)<!--/f-->""")

    /** Návod [obsah] s fakty ze šablony mezi značkami ([lang] = jazyk souboru). Neznámý klíč = chyba. */
    fun vlozFakta(obsah: String, lang: String): String {
        val fa = fakta()
        return ZNACKA_FAKTU.replace(obsah) { m ->
            val (klic, l) = m.destructured
            val t = fa[klic] ?: error("neznámý fakt průvodce: $klic")
            "<!--f:$klic" + (if (l.isEmpty()) "" else "@$l") + "-->" + t.get(l.ifEmpty { lang }) + "<!--/f-->"
        }
    }

    /** Možné hodnoty voleb (pořadí = výchozí první). */
    val VOLBY: Map<String, List<String>> = linkedMapOf(
        "tv" to listOf("atv", "lg", "samsung", "atv_display", "pc"), "na" to listOf("telefon", "ovladac", "jine", "iphone", "pc"), "ko" to listOf("ps5", "xbox"),
        "dl" to listOf("ne", "ano"), "in" to listOf("telefon", "downloader", "usb"), "ip" to listOf("sideloadly", "xcode", "sidestore"),
        "os" to listOf("win", "mac"),
    )

    /** Všechny kombinace voleb (po [Stav.normal], bez opakování) – pro testy. */
    fun stavy(beh: String = "web"): List<Stav> = VOLBY.getValue("tv").flatMap { tv -> VOLBY.getValue("na").flatMap { na -> VOLBY.getValue("ko").flatMap { ko ->
        VOLBY.getValue("dl").flatMap { dl -> VOLBY.getValue("in").flatMap { c -> VOLBY.getValue("ip").flatMap { ip -> VOLBY.getValue("os").map { os ->
            Stav(tv, na, ko, dl, c, beh, ip, os).normal() } } } } } } }.distinct()

    /** Podkroky kroku [krok], které se pro volby [s] ukážou (v pořadí šablony). */
    fun podkroky(krok: Krok, s: Stav): List<Podkrok> = krok.podkroky.filter { it.kdy?.plati(s) ?: true }

    /** Kroky, které se pro [s] ukážou (Začínáme a Hotovo podle [Krok.kdy] jako ostatní). */
    fun kroky(s: Stav): List<Krok> = KROKY.filter { it.kdy?.plati(s) ?: true }

    /** Všechny texty šablony, které se překládají (bez jmen obrázků QR) – pro test překladů. */
    fun texty(): List<T> {
        val out = mutableListOf<T>()
        out += UI.values; out += PREHLED_SLOUPCE
        for (r in PREHLED) { out += r.nazev; r.bunky.forEach { c -> c.forEach { out += it.t } } }
        for (kr in KROKY) {
            out += kr.nazev
            for (pk in kr.podkroky) {
                pk.nazev.varianty.forEach { out += it.t }; pk.kde?.varianty?.forEach { out += it.t }
                for (b in pk.bloky) {
                    if (b.typ != "qr") b.text?.varianty?.forEach { out += it.t }
                    b.polozky.forEach { out += it.t }
                    b.moznosti.forEach { m -> m.nazev.varianty.forEach { out += it.t }; m.popis.varianty.forEach { out += it.t } }
                }
            }
        }
        return out
    }

    // ---------------- aplikace ----------------

    /** Hlavní krok podle id ([VideoSteps.STEPS] a „instalace“). */
    fun krok(id: String): Krok = KROKY.first { it.id == id }

    /** Volby hráče v aplikaci: [tv] atv / lg / samsung, [na] telefon / ovladac / jine (iphone má jen web a aplikace pro iPhone), [ko] ps5 / xbox; [beh] tv / telefon. */
    fun appStav(tv: String, na: String, ko: String, deepl: Boolean, beh: String) = Stav(tv, na, ko, if (deepl) "ano" else "ne", "telefon", beh).normal()

    /** Název a popis volby [v] z bloku voleb [klic] (tv, na, ko, dl) – v aplikaci stejně jako na webu. */
    fun volba(klic: String, v: String, s: Stav, lang: String): Pair<String, String>? {
        for (kr in KROKY) for (pk in kr.podkroky) for (b in pk.bloky) if (b.klic == klic) {
            val m = b.moznosti.firstOrNull { it.v == v } ?: return null
            val n = m.nazev.pro(s) ?: return null
            return plain(n.get(lang), s, lang) to plain(m.popis.pro(s)?.get(lang) ?: "", s, lang)
        }
        return null
    }

    private fun obrazovka(app: String, s: Stav): List<Podkrok> = KROKY.flatMap { podkroky(it, s) }.filter { it.app == app }

    /** Nadpis obrazovky průvodce v aplikaci; null = obrazovka v šabloně není. */
    fun appNadpis(app: String, s: Stav, lang: String): String? = obrazovka(app, s).firstOrNull()?.nazev?.pro(s)?.let { plain(it.get(lang), s, lang) }

    /** Body pod nadpisem obrazovky v aplikaci: (text, druh p / li / pozn) – odstavce, body seznamů a poznámky, které pro [s] platí. */
    fun appRadky(app: String, s: Stav, lang: String): List<Pair<String, String>> = radky(obrazovka(app, s), s, lang)

    private fun radky(pks: List<Podkrok>, s: Stav, lang: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for (pk in pks) for (b in pk.bloky) {
            if (b.kdy?.plati(s) == false) continue
            when (b.typ) {
                "p", "pozn" -> b.text?.pro(s)?.let { out += plain(it.get(lang), s, lang) to b.typ }
                "ol", "ul" -> b.polozky.filter { it.kdy?.plati(s) ?: true }.forEach { out += plain(it.t.get(lang), s, lang) to "li" }
            }
        }
        return out
    }

    private fun plain(t: String, s: Stav, lang: String) = plain(t).replace("{tv}", UI.getValue("tv_" + s.tv).get(lang)).replace("{znacka}", if (s.tv == "lg") "LG" else "Samsung")

    /** Text bez HTML (pro aplikaci). */
    fun plain(html: String): String = html.replace(Regex("<[^>]+>"), "").replace("&amp;", "&")

    // ---------------- web: pomoc/pruvodce-data.js ----------------

    /**
     * Obsah `pomoc/pruvodce-data.js`: `window.PRUVODCE = {…};` (JSON). Texty cs + en vždy, ostatní jazyky aplikace jen tam, kde
     * šablona překlad má (jinak web vezme totéž co [T.get]: slovenština češtinu, ostatní angličtinu).
     */
    fun webJs(): String {
        val b = StringBuilder()
        b.append("// VYGENEROVÁNO z app/src/main/java/cz/recaption/core/Pruvodce.kt – needitovat ručně (test PruvodceTest hlídá soulad).\n")
        b.append("// Přegenerovat: gradlew -p ReCaption-data/testy test -Ppruvodce\n")
        b.append("window.PRUVODCE = {\n\"ui\": {")
        UI.entries.forEachIndexed { n, (key, t) -> if (n > 0) b.append(','); b.append("\n ").append(q(key)).append(": ").append(jt(t)) }
        b.append("\n},\n\"volby\": {")
        VOLBY.entries.forEachIndexed { n, (key, l) -> if (n > 0) b.append(", "); b.append(q(key)).append(": [").append(l.joinToString(", ") { q(it) }).append(']') }
        b.append("},\n\"prehled\": {\"sloupce\": [").append(PREHLED_SLOUPCE.joinToString(", ") { jt(it) }).append("], \"radky\": [")
        PREHLED.forEachIndexed { n, r ->
            if (n > 0) b.append(',')
            b.append("\n {\"ikona\": ").append(q(r.ikona)).append(", \"n\": ").append(jt(r.nazev)).append(", \"bunky\": [")
            b.append(r.bunky.joinToString(", ") { c -> "[" + c.joinToString(", ") { "{" + jl(it.t) + (if (it.nepovinne) ", \"nep\": true" else "") + "}" } + "]" }).append("]}")
        }
        b.append("]},\n\"kroky\": [")
        KROKY.forEachIndexed { n, kr ->
            if (n > 0) b.append(',')
            b.append("\n {\"id\": ").append(q(kr.id)).append(", \"n\": ").append(jt(kr.nazev))
            kr.kdy?.let { b.append(", \"kdy\": ").append(jk(it)) }
            b.append(", \"pod\": [")
            kr.podkroky.forEachIndexed { m, pk ->
                if (m > 0) b.append(',')
                b.append("\n  {\"id\": ").append(q(pk.id)).append(", \"n\": ").append(jtext(pk.nazev))
                pk.kde?.let { b.append(", \"kde\": ").append(jtext(it)) }
                pk.kdy?.let { b.append(", \"kdy\": ").append(jk(it)) }
                pk.app?.let { b.append(", \"app\": ").append(q(it)) }   // obrazovka v aplikaci (čte i studio videonávodů)
                pk.klip?.let { kl -> b.append(", \"klip\": {\"pod\": ").append(kl.pod?.let { q(it) } ?: "null"); kl.kdy?.let { b.append(", \"kdy\": ").append(jk(it)) }; b.append('}') }
                b.append(",\n   \"bloky\": [")
                pk.bloky.forEachIndexed { o, bl -> if (o > 0) b.append(','); b.append("\n    ").append(jblok(bl)) }
                b.append("]}")
            }
            b.append("]}")
        }
        b.append("\n]\n};\n")
        return b.toString()
    }

    private fun jblok(b: Blok): String {
        val s = StringBuilder("{\"t\": ").append(q(b.typ))
        b.kdy?.let { s.append(", \"kdy\": ").append(jk(it)) }
        b.text?.let { s.append(", \"x\": ").append(jtext(it)) }
        if (b.polozky.isNotEmpty()) s.append(", \"polozky\": [").append(b.polozky.joinToString(", ") { jv(it) }).append(']')
        b.id?.let { s.append(", \"id\": ").append(q(it)) }
        b.klic?.let { s.append(", \"klic\": ").append(q(it)) }
        if (b.moznosti.isNotEmpty()) s.append(", \"moznosti\": [").append(b.moznosti.joinToString(", ") { m ->
            "{\"v\": ${q(m.v)}, \"n\": ${jtext(m.nazev)}, \"d\": ${jtext(m.popis)}" + (m.vypnuto?.let { ", \"vypnuto\": ${jk(it)}" } ?: "") + "}"
        }).append(']')
        return s.append('}').toString()
    }

    private fun jl(t: T): String = "\"cs\": ${q(t.cs)}, \"en\": ${q(t.en)}" +
        JINE.joinToString("") { l -> (t.jine[l] ?: PruvodcePreklady.get(l, t.en))?.let { ", ${q(l)}: ${q(it)}" } ?: "" }
    private fun jt(t: T) = "{" + jl(t) + "}"
    private fun jv(v: V) = "{" + (v.kdy?.let { "\"kdy\": ${jk(it)}, " } ?: "") + jl(v.t) + "}"
    private fun jtext(t: Text) = "[" + t.varianty.joinToString(", ") { jv(it) } + "]"
    private fun jk(k: Kdy): String {
        val p = mutableListOf<String>()
        fun f(n: String, s: Set<String>?) { if (s != null) p += "${q(n)}: [" + s.joinToString(", ") { q(it) } + "]" }
        f("tv", k.tv); f("na", k.na); f("ko", k.ko); f("dl", k.dl); f("in", k.cesta); f("beh", k.beh); f("ip", k.ip); f("os", k.os)
        if (k.sKlipem) p += "\"klip\": true"
        return "{" + p.joinToString(", ") + "}"
    }

    /** Řetězec JSON (UTF-8 beze změny, `</` rozdělené kvůli <script>). */
    private fun q(s: String): String {
        val b = StringBuilder("\"")
        for (c in s) when {
            c == '"' -> b.append("\\\"")
            c == '\\' -> b.append("\\\\")
            c == '\n' -> b.append("\\n")
            c < ' ' || c == ' ' || c == ' ' -> b.append(String.format("\\u%04x", c.code))
            else -> b.append(c)
        }
        return b.append('"').toString().replace("</", "<\\/")
    }
}
