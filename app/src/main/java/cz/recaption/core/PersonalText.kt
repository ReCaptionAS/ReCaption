package cz.recaption.core

/**
 * Osobní údaje a texty, které nejsou ze hry, ve sběru textů ([LineBank], od 30. 11. 2026): souhlas se sběrem slibuje
 * jen texty hry – „žádné osobní údaje, účty, jméno hráče“ (`ln_help`). Ve schránce se přesto objevily řádky z obrazovek
 * mimo hru (přihlášení, profil, oznámení konzole): e-maily, telefonní čísla, webové adresy a přihlašovací jména.
 * Takový řádek se do sběru vůbec neuloží (ani se neodešle). Stejná pravidla má `ci/repliky.py` v soukromém repu
 * pro data, která už ve schránce jsou – při změně upravit obojí (testy `PersonalTextTest`).
 *
 * Zásada: osobní údaj nesmí projít nikdy; jinak raději nechat projít text hry než ho vyhodit. Proto se jména lidí
 * obecně nemažou (jména postav jsou žádoucí) – vypadne celý řádek, ve kterém je s jménem e-mail, telefon či adresa.
 * Jazyk textu nerozhoduje – pravidla platí pro texty ve všech jazycích stejně.
 *
 * Adresy webů projdou (herní weby, texty vydavatele) – vypadne jen odkaz na profil člověka a stránky konzole; e-mail
 * projde jen na doméně se jménem z profilu hry (rozhodnutí 30. 11. 2026: osobní údaj nesmí projít, herní prvky se nesmí zablokovat).
 * Co projde (rozhodnutí, viz testy): částky („$2,320“, „$1,250,000“), skóre a čísla s čárkami po tisících, data, časy a roky v copyrightu,
 * krátká čísla, smyšlená čísla 555 z filmů a her („Harbor City 555-0100“, „(305) 555-0123“), věty s „password“ v rozhovoru
 * („What's the password?“), jména postav („Call Mira“), účty postav ve hře („@HarborCityLove“, „BigTony99“).
 * Přezdívky podle tvaru se nevyřazují – jen oznámení konzole a online hry se jmény hráčů ([OZNAMENI]).
 */
object PersonalText {
    /** Druhy vyřazených řádků (pro počty – nikdy se nevypisuje samotný text). */
    const val EMAIL = "e-mail"
    const val TELEFON = "telefon"
    const val WEB = "web"
    const val KARTA = "karta/ucet"
    const val PRIHLASENI = "prihlaseni/profil"
    const val OZNAMENI = "oznameni konzole"

    /**
     * Druh osobního údaje v [text], nebo null = text může do sběru. [names] = jména z profilu hry (místa, postavy –
     * [GameProfile.names]): e-mail na doméně se jménem z hry („…@leonidagov.org“) a smyšlené číslo u jména z hry
     * („Harbor City 305 555 012“) jsou text hry.
     */
    fun find(text: String, names: Collection<String> = emptyList()): String? {
        val t = text.replace('\u00A0', ' ')
        if (EMAIL_AT.containsMatchIn(t)) return EMAIL
        for (m in EMAIL_RE.findAll(t)) if (!hasGameName(m.value.substringAfter('@'), names)) return EMAIL
        // adresy webů samy osobní údaj nejsou (herní weby, právní texty vydavatele) – jen odkaz na profil člověka
        if (PROFILE_URL.containsMatchIn(t)) return WEB
        if (PLATFORM_URL.containsMatchIn(t)) return OZNAMENI
        if (IBAN_RE.findAll(t).any { m -> m.value.count { it.isDigit() } >= 10 } || ACCOUNT_RE.containsMatchIn(t) ||
            MASKED_CARD.containsMatchIn(t)) return KARTA
        // čísla: napřed pryč částky, čísla s čárkami po tisících, data a časy – ty nejsou telefon
        val n = t.replace(MONEY_RE, " ").replace(THOUSANDS_RE, " ").replace(DATE_RE, " ").replace(TIME_RE, " ").replace(YEARS_RE, " ")
        for (m in NUMBER_RUN.findAll(n)) {
            val digits = m.value.count { it.isDigit() }
            if (FICTION_555.containsMatchIn(m.value) || fiction555(m.value, t, names)) continue
            if (digits in 13..19 && cardLike(m.value)) return KARTA
            if (phoneLike(m.value, digits)) return TELEFON
        }
        if (LOCAL_PHONE.findAll(n).any { !it.value.startsWith("555") }) return TELEFON
        if (loginScreen(t)) return PRIHLASENI
        if (CONSOLE_EN.containsMatchIn(t) || CONSOLE_CS.containsMatchIn(t)) return OZNAMENI
        return null
    }

    /** true = text (a mluvčí, když je) smí do sběru; [names] viz [find]. */
    fun allowed(text: String, speaker: String? = null, names: Collection<String> = emptyList()): Boolean =
        find(text, names) == null && (speaker == null || find(speaker, names) == null)

    /** Obsahuje [s] (bez mezer a interpunkce) některé jméno z hry aspoň o 5 písmenech? */
    private fun hasGameName(s: String, names: Collection<String>): Boolean {
        if (names.isEmpty()) return false
        val k = s.lowercase().filter { it.isLetterOrDigit() }
        return names.any { n -> val m = n.lowercase().filter { it.isLetterOrDigit() }; m.length >= 5 && m in k }
    }

    /**
     * Useknuté nebo špatně přečtené smyšlené číslo („305 555 01“, „305 555 012“): 555 jako druhá skupina po trojmístné
     * předvolbě, bez +. Poslední skupina jiné délky než 3 = americký tvar; 3-3-3 (jako české číslo) jen u jména z hry.
     */
    private fun fiction555(run: String, line: String, names: Collection<String>): Boolean {
        if (run.startsWith("+")) return false
        val g = run.split(Regex("""[^0-9]+""")).filter { it.isNotEmpty() }
        val i = g.indexOf("555")
        if (i < 1 || g[i - 1].length != 3) return false
        return i == g.lastIndex || g.last().length != 3 || hasGameName(line, names)
    }

    // ---------------- pravidla ----------------

    // e-mail i přečtený s mezerami kolem @ a tečky, s hvězdičkami (skrytá část „j***@…“)
    private val EMAIL_RE = Regex("""[A-Za-z0-9._%+*\-]+ ?@ ?[A-Za-z0-9\-]+( ?\. ?[A-Za-z0-9\-]+)* ?\. ?[A-Za-z]{2,}""")
    // „jmeno at gmail dot com“, „(at)“
    private val EMAIL_AT = Regex("""[A-Za-z0-9._\-]+ ?[(\[]at[)\]] ?[A-Za-z0-9\-]+""", RegexOption.IGNORE_CASE)

    // odkaz na profil člověka na sociální síti / herní platformě („instagram.com/jan.novak“, „twitch.tv/hrac“, „discord.gg/…“)
    private val PROFILE_URL = Regex(
        """\b(?:facebook|fb|instagram|twitter|x|tiktok|youtube|twitch|psnprofiles|steamcommunity|linkedin|discord|discordapp|threads|snapchat|reddit)\.(?:com|tv|gg|net) ?/ ?[@A-Za-z0-9_.\-]{2,}""" +
            """|\b(?:discord\.gg|t\.me|youtu\.be) ?/""",
        RegexOption.IGNORE_CASE)
    // stránky konzole a obchodu (ne hra): podmínky PlayStation Store, zrušení předplatného…
    private val PLATFORM_URL = Regex(
        """\b(?:playstation|playstationnetwork|sony|xbox|microsoft|steampowered|nintendo|epicgames)\.(?:com|net)\b|\bplay\. ?st ?/""",
        RegexOption.IGNORE_CASE)

    // IBAN: kód země, kontrolní číslice a skupiny po 4 (s mezerami i bez), aspoň 10 číslic
    private val IBAN_RE = Regex("""\b[A-Z]{2}[0-9]{2} ?(?:[A-Z0-9]{4} ?){2,7}[A-Z0-9]{1,4}\b""")
    // české číslo účtu „123456789/0800“, „19-2000145399/0800“
    private val ACCOUNT_RE = Regex("""\b(?:[0-9]{1,6}-)?[0-9]{6,10}/[0-9]{4}\b""")
    // skrytá karta „**** **** **** 1234“
    private val MASKED_CARD = Regex("""(?:[*•]{4}[ \-]?){3}[0-9]{4}""")

    private val MONEY_RE = Regex("""[$€£¥] ?[0-9][0-9,. ]*[0-9]|[0-9][0-9,.]* ?(?:[$€£¥]|Kč|USD|EUR|CZK)""")
    private val THOUSANDS_RE = Regex("""\b[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]+)?\b""")
    private val DATE_RE = Regex("""\b[0-9]{1,4}[./\-][0-9]{1,2}[./\-][0-9]{2,4}\b""")
    // rozsah let v copyrightu („© 2012-2026 Rockstar Games“)
    private val YEARS_RE = Regex("""\b(?:19|20)[0-9]{2} ?[\-–] ?(?:19|20)[0-9]{2}\b""")
    private val TIME_RE = Regex("""\b[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?\b""")
    // souvislá řada číslic s oddělovači telefonních čísel (mezera, pomlčka, tečka, závorky), případně s + na začátku
    private val NUMBER_RUN = Regex("""\+?\(?[0-9](?:[0-9]|[ .\-()]{1,3}(?=[0-9(]))*[0-9]""")
    // smyšlená čísla z filmů a her (555-0100 až 555-0199 a obecně 555-xxxx)
    private val FICTION_555 = Regex("""(?:^|[^0-9])555[ .\-]?[0-9]{4}(?![0-9])""")
    // místní číslo bez předvolby „867-5309“
    private val LOCAL_PHONE = Regex("""(?<![0-9\-])[0-9]{3}-[0-9]{4}(?![0-9\-])""")

    /**
     * Telefon: aspoň 9 číslic (s + nebo ve 3 a více skupinách aspoň 8 – i useknuté čtení „777 123 45“), nejvýš 15,
     * skupiny číslic delší než 1 (jen předvolba „1“ může být sama).
     */
    private fun phoneLike(run: String, digits: Int): Boolean {
        val groups = run.split(Regex("""[^0-9]+""")).filter { it.isNotEmpty() }
        val min = if (run.startsWith("+") || groups.size >= 3) 8 else 9
        if (digits < min || digits > 15) return false
        return groups.count { it.length == 1 } <= 1
    }

    /** Karta: 13–19 číslic vcelku nebo ve skupinách po 4. */
    private fun cardLike(run: String): Boolean {
        val groups = run.split(Regex("""[^0-9]+""")).filter { it.isNotEmpty() }
        return groups.size == 1 || groups.dropLast(1).all { it.length == 4 }
    }

    // Přezdívky podle tvaru (@jmeno, Hrac1989, hrac_cz) se tu NEvyřazují (rozhodnutí 30. 11. 2026): účty postav
    // v herním telefonu a sociální síti hry jsou texty hry. Vyřazují se jen oznámení konzole a online hry se jmény
    // skutečných hráčů (níž); druhou pojistkou je `ci/repliky.py` – řádek s přezdívkou od jediného hráče jde stranou.
    // Oznámení podle toho, co ve sběru skutečně bylo: „X joined the match“, „X has invited you to join a race“,
    // „[PARTY] X is the new party leader“, „X earned a gold trophy“, žádost o přátelství, Game Base, Remote Play…
    private val CONSOLE_EN = Regex(
        """\b(?:joined|left) the (?:match|party|lobby|session)\b|\bhas invited you\b|\binvited you to (?:join|a|the|play)\b""" +
            """|\bsent you a (?:friend request|party invite|game invite)\b|\bfriend requests?\b|\bis now playing\b""" +
            """|\bis the new party leader\b|\bjoined your party\b|\bstarted a party\b|\bparty chat\b|\[(?:party|team)\]""" +
            """|\b(?:earned|unlocked) (?:a |the )?(?:bronze|silver|gold|platinum) trophy\b|\btrophy (?:unlocked|earned)\b""" +
            """|\bachievement unlocked\b|\bgame base\b|\bappear(?:ing)? offline\b|\bremote play\b|\bshare ?play\b""",
        RegexOption.IGNORE_CASE)
    // totéž z konzole nastavené česky / slovensky
    private val CONSOLE_CS = Regex(
        """pomocí aplikace|pomocou aplikácie|Uživatel se připojil|Používateľ sa pripojil|Zobrazuje se offline|Zobrazuje sa offline""" +
            """|nedávné zprávy|nedávne správy|žádost o přátelství|žiadosť o priateľstvo|vás pozval|ťa pozval""" +
            """|získal[a]? (?:bronzovou|stříbrnou|zlatou|platinovou) trofej|(?:se připojil[a]?|opustil[a]?) (?:k )?(?:party|párty)""",
        RegexOption.IGNORE_CASE)

    // přihlašovací obrazovka a profil (konzole, obchod, sociální sítě – ne hra)
    private val LOGIN_ALWAYS = Regex(
        """\b(?:psn|online|sign[ \-]?in|account|user|player)[ \-]?id\b|\bgamertag\b|\bverification code\b|\b(?:2|two)[ \-]?(?:step|factor) (?:verification|authentication)\b|\bpasscode\b""",
        RegexOption.IGNORE_CASE)
    // popisek pole s hodnotou: „Password: …“, „Username: …“, „E-mail: …“
    private val LOGIN_FIELD = Regex(
        """(?:^|\s)(?:password|username|user name|login|e-?mail(?: address)?|phone(?: number)?|mobile(?: number)?|date of birth|real name)\s*[:=]\s*\S""",
        RegexOption.IGNORE_CASE)
    // celý řádek je jen popisek přihlášení („Sign In“, „Password“, „Forgot your password?“)
    private val LOGIN_LABEL = Regex(
        """^(?:sign[ \-]?in|sign[ \-]?out|log[ \-]?in|log[ \-]?out|password|username|user name|e-?mail(?: address)?|forgot (?:your )?password|create (?:an )?account|remember me|sign[ \-]?in with [a-z ]+)[.!?:]?$""",
        RegexOption.IGNORE_CASE)

    private fun loginScreen(t: String): Boolean {
        if (LOGIN_ALWAYS.containsMatchIn(t) || LOGIN_FIELD.containsMatchIn(t)) return true
        val s = t.trim().trim('•', '·', '-', '>', '<', ' ')
        return LOGIN_LABEL.matches(s)
    }
}
