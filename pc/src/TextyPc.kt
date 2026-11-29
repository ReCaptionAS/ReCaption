package cz.recaption.pc

/**
 * Jazyk okna ReCaptionu pro PC (zkušební): texty okna se píšou česky přímo v kódu a tady se překládají podle zvoleného
 * jazyka aplikace (⚙ → O aplikaci → Jazyk aplikace; výchozí podle systému: čeština / slovenština, jinak angličtina).
 * Překládá se celý text, a když není v tabulce, po částech oddělených „ · “ (stavové řádky „Překlad · Čeština · chybí“).
 * Co v tabulce není, zůstane česky. Zatím angličtina a slovenština; ostatní jazyky aplikace mají angličtinu (jako
 * `I18n` v core u jazyků bez vlastních textů). Delší popisy v dialozích a Nápovědě zatím jen česky.
 */
internal object TextyPc {
    /** Kód jazyka okna (cs, sk, en, …) – nastavuje se při spuštění z [Nastaveni.jazykAplikace]. */
    @Volatile var jazyk: String = "cs"

    /** Jazyk okna jako [cz.recaption.core.Lang] – pro texty ze společného jádra (`I18n.t`), které mají všech 11 jazyků. */
    val lang: cz.recaption.core.Lang get() = cz.recaption.core.Lang.values().firstOrNull { it.code == jazyk } ?: cz.recaption.core.Lang.EN

    /** Delší text (dialog): česky pro češtinu a slovenštinu, jinak anglicky. */
    fun dlg(cs: String, en: String): String = if (jazyk == "cs" || jazyk == "sk") cs else en

    /** „Krok 3 z 6“ v jazyce okna (záhlaví průvodce). */
    fun krok(i: Int, n: Int): String = when (jazyk) {
        "cs", "sk" -> "Krok $i z $n"; "de" -> "Schritt $i von $n"; "pl" -> "Krok $i z $n"; "hu" -> "$i. lépés / $n"
        "uk" -> "Крок $i з $n"; "es" -> "Paso $i de $n"; "fr" -> "Étape $i sur $n"; "it" -> "Passo $i di $n"; "hi" -> "चरण $i / $n"
        else -> "Step $i of $n"
    }

    fun t(text: String): String {
        if (jazyk == "cs" || text.isEmpty()) return text
        val tab = if (jazyk == "sk") SK else EN
        // další jazyky (de, pl, hu, uk, es, fr, it, hi): vlastní tabulka, co v ní chybí, anglicky
        fun jeden(x: String): String = TextyPcDalsi.t(jazyk, x) ?: tab[x] ?: x
        TextyPcDalsi.t(jazyk, text)?.let { return it }
        val dalsi = jazyk in TextyPcDalsi.JAZYKY
        // u dalších jazyků napřed po částech (ať „PS5 · nespárováno“ nevezme celé anglicky), u en / sk napřed celý text
        if (dalsi && " · " in text) return text.split(" · ").joinToString(" · ") { jeden(it) }
        tab[text]?.let { return it }
        if (" · " in text) return text.split(" · ").joinToString(" · ") { jeden(it) }
        return text
    }

    private val EN = mapOf(
        "Domů" to "Home", "Titulky" to "Subtitles", "Nápověda" to "Help", "⚙  Nastavení" to "⚙  Settings", "Nastavení" to "Settings",
        "Ano" to "Yes", "Ne" to "No", "Zapnuto" to "On", "Vypnuto" to "Off", "Automaticky" to "Automatic",
        "Spustit" to "Start", "Zastavit" to "Stop", "Hrát" to "Play", "Stáhnout" to "Download", "Připravit" to "Prepare",
        "Spárovat" to "Pair", "Spárovat znovu" to "Pair again", "Zkusit znovu" to "Try again", "Vybrat" to "Choose",
        "Vybrat okno" to "Choose window", "Obnovit okno" to "Restore window", "Povolit" to "Allow", "Pokračovat" to "Continue",
        "Zpět" to "Back", "Zrušit" to "Cancel", "Zavřít" to "Close", "Kopírovat" to "Copy", "Přečíst" to "Read", "Přepnout" to "Switch",
        "Připraveno" to "Ready", "Běží" to "Running", "Chyba" to "Error", "Chybí příprava" to "Setup missing",
        "Příprava…" to "Preparing…", "Načítání…" to "Loading…", "Hledání PS5…" to "Looking for PS5…",
        "Připojování k PS5…" to "Connecting to PS5…", "Probouzení PS5…" to "Waking PS5…", "Spouštění hry…" to "Starting the game…",
        "Stahování chiaki-ng…" to "Downloading chiaki-ng…", "Čeká na PS5" to "Waiting for PS5", "Čeká na zapnutí PS5" to "Waiting for PS5 to turn on",
        "Čeká na okno hry" to "Waiting for the game window",
        "Použití" to "Use", "Hraji na PC" to "Playing on PC", "Hraji na Macu" to "Playing on Mac",
        "Čtečka pro TV" to "TV reader", "Čtečka pro TV (hra na PS5 v TV)" to "TV reader (game on PS5 on the TV)",
        "Čtečka pro TV LG / Samsung" to "TV reader for LG / Samsung",
        "Hra" to "Game", "Hra běží v" to "Game runs in", "Okno hry" to "Game window", "Konzole" to "Console", "Spárovat PS5" to "Pair PS5",
        "Spojení s PS5" to "PS5 connection", "Vestavěné (pokus)" to "Built-in (experimental)", "Vestavěné spojení s PS5" to "Built-in PS5 connection",
        "Nezhasínat PC při překladu" to "Keep PC awake while translating", "Nezhasínat Mac při překladu" to "Keep Mac awake while translating",
        "Hlasitost hry" to "Game volume", "Ztlumeno" to "Muted",
        "Překlad" to "Translation", "Jazyk překladu" to "Translation language", "Výstup" to "Output", "Příprava" to "Setup",
        "Pruh na PC" to "Bar on PC", "Pruh na Macu" to "Bar on Mac", "PC i TV" to "PC and TV", "Mac i TV" to "Mac and TV",
        "TV LG / Samsung" to "LG / Samsung TV", "Jiný program" to "Other program", "Ukázková hra" to "Demo game",
        "chiaki-ng v ReCaptionu" to "chiaki-ng in ReCaption",
        "DeepL online" to "DeepL online", "Klíč DeepL" to "DeepL key", "Klíč na webu DeepL" to "DeepL key on the web",
        "Ladění" to "Debugging", "Záznam" to "Log", "Záznam hry do složky" to "Record game to folder", "Složka záznamů" to "Records folder",
        "O aplikaci" to "About", "Verze" to "Version", "Průvodce nastavením" to "Setup guide", "Poslat vývojáři" to "Send to developer",
        "Jazyk aplikace" to "App language",
        "Pruh s překladem" to "Translation bar", "Velikost písma" to "Font size", "Podle titulků" to "Match subtitles",
        "Barva textu" to "Text colour", "Velikost originálu" to "Original size", "Barevná jména" to "Coloured names",
        "Tučné písmo" to "Bold", "Neprůhlednost pozadí" to "Background opacity", "Okraj pruhu" to "Bar padding", "Poloha" to "Position",
        "Originál pod překladem" to "Original below translation", "Nejkratší doba titulku" to "Minimum subtitle time",
        "Nechat déle" to "Keep longer", "Zkušební pruh" to "Test bar", "Obnovit výchozí vzhled" to "Reset look",
        "Přes titulky" to "Over subtitles", "Těsně nad titulkem" to "Just above the subtitle", "Nahoře" to "Top", "Dole" to "Bottom",
        "Bílá" to "White", "Žlutá" to "Yellow", "Zelená" to "Green", "Modrá" to "Blue",
        "Univerzální" to "Universal", "Pokyny pod titulky" to "Prompts below subtitles", "Úkol pod titulky" to "Objective below subtitles",
        "Překlad menu hry" to "Game menu translation", "Tipy hry" to "Game tips", "Překlad telefonu ve hře" to "In-game phone translation",
        "Menu vpravo dole" to "Bottom-right menu", "Nad seznamem" to "Above the list", "Přes text" to "Over the text",
        "Pokyny u předmětů" to "Item prompts",
        "Vlastní slovník" to "Own dictionary", "prázdný" to "empty",
        "<html><u>Přeskočit průvodce</u></html>" to "<html><u>Skip the guide</u></html>",
        "<html>Hrát: PC najde PS5 a spustí hru v okně chiaki-ng.</html>" to "<html>Play: the PC finds the PS5 and starts the game in a chiaki-ng window.</html>",
        "<html>Jednou stáhnout překladový model (bez internetu pak překládá PC samo)<br>a chiaki-ng – program, přes který se PC připojí k PS5 (asi 120 MB).</html>" to "<html>Download the translation model once (then the PC translates without internet)<br>and chiaki-ng – the program the PC uses to connect to the PS5 (about 120 MB).</html>",
        "<html>Nepovinné. DeepL online překládá přirozeněji; zdarma 1 000 000 znaků.<br>Bez klíče zůstává offline překlad.</html>" to "<html>Optional. DeepL online translates more naturally; 1,000,000 characters free.<br>Without a key the offline translation stays.</html>",
        "<html>Spustit a pak PS5 zapnout ovladačem – PC se připojí samo.<br>Okno chiaki-ng nechat otevřené, ne minimalizované.</html>" to "<html>Start, then turn the PS5 on with the controller – the PC connects by itself.<br>Keep the chiaki-ng window open, not minimised.</html>",
        "<html>V TV musí být aplikace ReCaption – nahraje se jednou, nejsnáz telefonem s Androidem.<br>Pak v TV spustit ReCaption a vybrat HDMI s PS5 – TV najde PC v síti sama.</html>" to "<html>The ReCaption app must be on the TV – it is installed once, most easily with an Android phone.<br>Then start ReCaption on the TV and choose the HDMI with the PS5 – the TV finds the PC on the network by itself.</html>",
        "Bez telefonu s Androidem: z PC" to "Without an Android phone: from the PC",
        "Co chybí, jde dokončit na Domů." to "Anything missing can be finished on Home.",
        "DeepL tento jazyk neumí – zůstane offline překlad." to "DeepL does not support this language – offline translation stays.",
        "bez klíče" to "no key",
        "Do aplikace ReCaption v TV LG / Samsung" to "To the ReCaption app on an LG / Samsung TV",
        "Do čeho se titulky ze hry překládají. Titulky ve hře mají být anglicky." to "What the game subtitles are translated into. Subtitles in the game should be in English.",
        "Hotovo" to "Done",
        "Jak na PS5 založit účet pro ReCaption" to "How to create the account for ReCaption on the PS5",
        "Lepší překlad (DeepL)" to "Better translation (DeepL)",
        "PlayStation" to "PlayStation",
        "Pruh na PC a zároveň do TV" to "Bar on the PC and to the TV at once",
        "Pruh přes okno hry na PC" to "Bar over the game window on the PC",
        "nepovedlo se" to "failed",
        "stahování… (asi minuta)" to "downloading… (about a minute)",
        "Přeskočit – zůstat u offline překladu" to "Skip – stay with offline translation",
        "ReCaption do TV LG" to "ReCaption on an LG TV",
        "ReCaption do TV Samsung" to "ReCaption on a Samsung TV",
        "ReCaption do TV" to "ReCaption on the TV",
        "Krok 1 z 6 · Jazyk překladu" to "Step 1 of 6 · Translation language",
        "Hlavní účet · ten, na kterém se na PS5 hraje" to "Main account · the one you play on the PS5",
        "Hledat znovu" to "Search again",
        "Jiná PS5" to "Another PS5",
        "Jiný účet" to "Another account",
        "Kód z PS5" to "Code from the PS5",
        "Kód · 8 číslic" to "Code · 8 digits",
        "PS5 v síti" to "PS5 on the network",
        "PS5 zapnutá · stejná síť jako PC" to "PS5 on · same network as the PC",
        "PS5 · hledání" to "PS5 · searching",
        "PS5 · nenalezena" to "PS5 · not found",
        "PS5: Nastavení → Systém → Remote Play → Spárovat zařízení (ve starším systému Propojit zařízení)" to "PS5: Settings → System → Remote Play → Pair Device",
        "Párování · chyba" to "Pairing · error",
        "Přihlásit v prohlížeči" to "Sign in in the browser",
        "Fotoaparát · stejná Wi-Fi" to "Camera · same Wi-Fi",
        "Účet PlayStation" to "PlayStation account",
        "Spárování s PS5" to "Pairing with the PS5",
        "Telefonem" to "With a phone",
        "Stránka pro telefon · nedostupná" to "Page for the phone · unavailable",
        "Párování" to "Pairing",
        "Účet" to "Account",
        "Zdroj" to "Source",
        "čeká na přihlášení" to "waiting for sign-in", "V tomto PC" to "On this PC", "V tomto Macu" to "On this Mac", "Spárováno" to "Paired",
        "ověřování" to "checking", "přihlásit znovu" to "sign in again", "herní účet" to "gaming account", "adresa neplatí" to "address not valid",
        "Oblast čtení" to "Reading area", "Spodní třetina" to "Bottom third", "Spodní polovina" to "Bottom half",
        "Probouzet PlayStation" to "Wake the PlayStation", "Rychlejší čtení" to "Faster reading",
        "❚❚ Pozastavit" to "❚❚ Pause", "▶ Pokračovat" to "▶ Resume", "Návod na webu" to "Guide on the web",
        "≡ Titulky ke čtení" to "≡ Subtitles to read", "▲ Starší titulky" to "▲ Older subtitles", "Návod na webu" to "Guide on the web",
        "chybí" to "missing", "neúplný" to "incomplete", "připraveno" to "ready", "připravený" to "ready", "stahování" to "downloading", "nespárováno" to "not paired",
        "spárováno" to "paired", "zapnutá" to "on", "v klidovém režimu" to "in rest mode", "nenalezena" to "not found",
        "nenalezeno" to "not found", "nalezeno" to "found", "připojeno" to "connected", "nepřipojeno" to "not connected",
        "připojování" to "connecting", "hledání" to "searching", "hraje se" to "playing", "minimalizované" to "minimised",
        "bez zvuku" to "no sound", "bez chiaki-ng" to "without chiaki-ng", "chyba přípravy" to "setup error", "model se nestáhl" to "model not downloaded", "offline" to "offline",
        "Překlad" to "Translation", "Čeština" to "Czech", "spárováno herním účtem" to "paired with the game account",
        "Obraz z PS5" to "PS5 picture", "nechodí" to "not coming", "snímků/s" to "fps", "nová" to "new",
        "Hra na PC" to "Game on PC", "vestavěné spojení" to "built-in connection", "ovladač" to "controller", "připojen" to "connected",
        "Zdroj" to "Source", "ukázková hra" to "demo game", "Nahrávání obrazovky" to "Screen recording", "chybí povolení" to "permission missing",
        "Rychlost čtení" to "Reading speed", "Poslední titulek" to "Last subtitle",
        "Krok" to "Step", "Pokračovat bez stažení" to "Continue without downloading", "Spárovat později" to "Pair later",
        "Na Domů" to "To Home", "Kde se hraje?" to "Where do you play?", "Kam s překladem?" to "Where should the translation go?",
        "Vložit klíč" to "Enter key", "Změnit klíč" to "Change key", "Klíč zdarma na webu DeepL" to "Free key on the DeepL website",
        "Kde je klíč v účtu DeepL" to "Where the key is in the DeepL account",
        "Spojení s PS5 · vestavěné" to "PS5 connection · built-in", "Překlad · připravený" to "Translation · ready",
        "chiaki-ng · připravený" to "chiaki-ng · ready", "PS5 · nespárováno" to "PS5 · not paired",
    )

    private val SK = mapOf(
        "Domů" to "Domov", "Titulky" to "Titulky", "Nápověda" to "Pomocník", "⚙  Nastavení" to "⚙  Nastavenia", "Nastavení" to "Nastavenia",
        "Ano" to "Áno", "Ne" to "Nie", "Zapnuto" to "Zapnuté", "Vypnuto" to "Vypnuté", "Automaticky" to "Automaticky",
        "Spustit" to "Spustiť", "Zastavit" to "Zastaviť", "Hrát" to "Hrať", "Stáhnout" to "Stiahnuť", "Připravit" to "Pripraviť",
        "Spárovat" to "Spárovať", "Spárovat znovu" to "Spárovať znova", "Zkusit znovu" to "Skúsiť znova", "Vybrat" to "Vybrať",
        "Vybrat okno" to "Vybrať okno", "Obnovit okno" to "Obnoviť okno", "Povolit" to "Povoliť", "Pokračovat" to "Pokračovať",
        "Zpět" to "Späť", "Zrušit" to "Zrušiť", "Zavřít" to "Zavrieť", "Kopírovat" to "Kopírovať", "Přečíst" to "Prečítať", "Přepnout" to "Prepnúť",
        "Připraveno" to "Pripravené", "Běží" to "Beží", "Chyba" to "Chyba", "Chybí příprava" to "Chýba príprava",
        "Příprava…" to "Príprava…", "Načítání…" to "Načítava sa…", "Hledání PS5…" to "Hľadanie PS5…",
        "Připojování k PS5…" to "Pripájanie k PS5…", "Probouzení PS5…" to "Prebúdzanie PS5…", "Spouštění hry…" to "Spúšťanie hry…",
        "Stahování chiaki-ng…" to "Sťahovanie chiaki-ng…", "Čeká na PS5" to "Čaká na PS5", "Čeká na zapnutí PS5" to "Čaká na zapnutie PS5",
        "Čeká na okno hry" to "Čaká na okno hry",
        "Použití" to "Použitie", "Hraji na PC" to "Hrám na PC", "Hraji na Macu" to "Hrám na Macu",
        "Čtečka pro TV" to "Čítačka pre TV", "Čtečka pro TV (hra na PS5 v TV)" to "Čítačka pre TV (hra na PS5 v TV)",
        "Čtečka pro TV LG / Samsung" to "Čítačka pre TV LG / Samsung",
        "Hra" to "Hra", "Hra běží v" to "Hra beží v", "Okno hry" to "Okno hry", "Konzole" to "Konzola", "Spárovat PS5" to "Spárovať PS5",
        "Spojení s PS5" to "Spojenie s PS5", "Vestavěné (pokus)" to "Vstavané (pokus)", "Vestavěné spojení s PS5" to "Vstavané spojenie s PS5",
        "Nezhasínat PC při překladu" to "Nevypínať PC pri preklade", "Nezhasínat Mac při překladu" to "Nevypínať Mac pri preklade",
        "Hlasitost hry" to "Hlasitosť hry", "Ztlumeno" to "Stlmené",
        "Překlad" to "Preklad", "Jazyk překladu" to "Jazyk prekladu", "Výstup" to "Výstup", "Příprava" to "Príprava",
        "Pruh na PC" to "Pruh na PC", "PC i TV" to "PC aj TV", "TV LG / Samsung" to "TV LG / Samsung", "Jiný program" to "Iný program",
        "Ukázková hra" to "Ukážková hra", "Klíč DeepL" to "Kľúč DeepL", "Klíč na webu DeepL" to "Kľúč na webe DeepL",
        "Ladění" to "Ladenie", "Záznam" to "Záznam", "Záznam hry do složky" to "Záznam hry do priečinka", "Složka záznamů" to "Priečinok záznamov",
        "O aplikaci" to "O aplikácii", "Verze" to "Verzia", "Průvodce nastavením" to "Sprievodca nastavením", "Poslat vývojáři" to "Poslať vývojárovi",
        "Jazyk aplikace" to "Jazyk aplikácie",
        "Pruh s překladem" to "Pruh s prekladom", "Velikost písma" to "Veľkosť písma", "Podle titulků" to "Podľa titulkov",
        "Barva textu" to "Farba textu", "Velikost originálu" to "Veľkosť originálu", "Barevná jména" to "Farebné mená",
        "Tučné písmo" to "Tučné písmo", "Neprůhlednost pozadí" to "Nepriehľadnosť pozadia", "Okraj pruhu" to "Okraj pruhu", "Poloha" to "Poloha",
        "Originál pod překladem" to "Originál pod prekladom", "Nejkratší doba titulku" to "Najkratší čas titulku",
        "Nechat déle" to "Nechať dlhšie", "Zkušební pruh" to "Skúšobný pruh", "Obnovit výchozí vzhled" to "Obnoviť predvolený vzhľad",
        "Přes titulky" to "Cez titulky", "Těsně nad titulkem" to "Tesne nad titulkom", "Nahoře" to "Hore", "Dole" to "Dole",
        "Bílá" to "Biela", "Žlutá" to "Žltá", "Zelená" to "Zelená", "Modrá" to "Modrá",
        "Univerzální" to "Univerzálny", "Pokyny pod titulky" to "Pokyny pod titulkami", "Úkol pod titulky" to "Úloha pod titulkami",
        "Překlad menu hry" to "Preklad menu hry", "Tipy hry" to "Tipy hry", "Překlad telefonu ve hře" to "Preklad telefónu v hre",
        "Menu vpravo dole" to "Menu vpravo dole", "Nad seznamem" to "Nad zoznamom", "Přes text" to "Cez text", "Pokyny u předmětů" to "Pokyny pri predmetoch",
        "Vlastní slovník" to "Vlastný slovník", "prázdný" to "prázdny",
        "Oblast čtení" to "Oblasť čítania", "Spodní třetina" to "Spodná tretina", "Spodní polovina" to "Spodná polovica",
        "Probouzet PlayStation" to "Prebúdzať PlayStation", "Rychlejší čtení" to "Rýchlejšie čítanie",
        "❚❚ Pozastavit" to "❚❚ Pozastaviť", "▶ Pokračovat" to "▶ Pokračovať",
        "≡ Titulky ke čtení" to "≡ Titulky na čítanie", "▲ Starší titulky" to "▲ Staršie titulky", "Návod na webu" to "Návod na webe",
        "chybí" to "chýba", "neúplný" to "neúplný", "připraveno" to "pripravené", "připravený" to "pripravený", "stahování" to "sťahovanie", "nespárováno" to "nespárované",
        "spárováno" to "spárované", "zapnutá" to "zapnutá", "v klidovém režimu" to "v režime pokoja", "nenalezena" to "nenájdená",
        "nenalezeno" to "nenájdené", "nalezeno" to "nájdené", "připojeno" to "pripojené", "nepřipojeno" to "nepripojené",
        "připojování" to "pripájanie", "hledání" to "hľadanie", "hraje se" to "hrá sa", "minimalizované" to "minimalizované",
        "bez zvuku" to "bez zvuku", "chyba přípravy" to "chyba prípravy", "model se nestáhl" to "model sa nestiahol", "Čeština" to "Čeština", "spárováno herním účtem" to "spárované herným účtom",
        "Obraz z PS5" to "Obraz z PS5", "nechodí" to "nechodí", "snímků/s" to "snímok/s", "nová" to "nová",
        "Hra na PC" to "Hra na PC", "vestavěné spojení" to "vstavané spojenie", "ovladač" to "ovládač", "připojen" to "pripojený",
        "Kde se hraje?" to "Kde sa hrá?", "Kam s překladem?" to "Kam s prekladom?", "Pokračovat bez stažení" to "Pokračovať bez stiahnutia",
        "Spárovat později" to "Spárovať neskôr", "Na Domů" to "Na Domov",
    )
}
