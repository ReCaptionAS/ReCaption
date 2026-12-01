package cz.recaption.core

import java.net.URLEncoder

/**
 * Průvodce ReCaptionem pro televizi Samsung přes Apps2Samsung (od 0.97.52, SamsungInstallActivity):
 * aplikace Apps2Samsung (zdarma, Android; https://github.com/Apps2Samsung/Apps2Samsung) sama najde televizi,
 * jedním přihlášením účtem Samsung vyrobí podpis pro tu televizi a nahraje do ní libovolný soubor .wgt.
 * ReCaption jí předá zdroj a pak rovnou otevře instalaci ReCaptionu (1. 12. 2026, navrhy/vse-v-aplikaci.md bod 5):
 *  - zdroj [SOURCE_URL] = „feed“ na recaption.pages.dev (ne GitHub), skládá ho `ReCaption-data/cloudflare/_worker.js`
 *    z `ReCaption-Samsung.wgt` a `tv-verze.txt` v kanálu `latest` – s id aplikace a verzí, takže Apps2Samsung pozná
 *    ReCaption nainstalovaný v TV a nabídne Update; feed (ručně Add a source) umí Apps2Samsung od [FEED_FROM],
 *  - odkazy `apps2samsung://source?url=…` a `apps2samsung://install?app=ReCaption` ([installLink], otevře rovnou
 *    ReCaption, nic se nehledá) od [LINKS_FROM]; sám nic neinstaluje, hráč potvrdí,
 *  - Apps2Samsung starší než [FEED_FROM] feed nezná: pak jen ručně dosavadní zdroj na GitHubu [GITHUB_SOURCE_URL]
 *    (ten se neruší – starší aplikace ReCaption ho dál předávají).
 * Rozhoduje [plan] podle verze Apps2Samsungu v telefonu. Ověřeno v kódu Apps2Samsungu (Core/Catalog/InstallLink.cs,
 * UserSources.cs, AddLatestRelease.cs, InstalledAppUpdates.cs), na skutečné TV zatím ne.
 *
 * Kroky se odškrtávají samy, kde to jde (vývojářský režim podle REST API televize a portu SDB 26101 na nalezené
 * TV Samsung, Apps2Samsung v tomto telefonu, ReCaption z TV se ohlásilo), jinak tlačítkem „Hotovo“.
 *
 * Vývojářský režim (od aplikace v TV 1.5.47 / ReCaption 1.0.x): TV Samsung odpovídá v domácí síti na
 * `GET http://<TV>:8001/api/v2/` JSONem `{"device":{"developerMode":"1","developerIP":"192.168.1.20","modelName":…,"name":…},…}`
 * (tvar podle Apps2Samsungu a dokumentace samsungtv-ws). Z něj [devState] pozná vypnutý režim, Host PC IP jinou než
 * adresa telefonu, adresu uloženou pozpátku i zapnutý režim bez restartu TV (port 26101 ještě zavřený). Když REST
 * neodpoví, platí jen otevřený port jako dřív.
 */
object SamsungSetup {
    enum class Step { DEV_MODE, INSTALLER, SOURCE, INSTALL, READY }

    /** Port, na kterém TV Samsung ve vývojářském režimu přijímá nástroje (sdb). */
    const val SDB_PORT = 26101

    /** Balíček aplikace Apps2Samsung v Androidu. */
    const val INSTALLER_PACKAGE = "nl.madebypatrick.apps2samsung"

    /** Zdroj pro Apps2Samsung (od 1. 12. 2026): feed ve tvaru `third-party-apps.json` na našem webu, žádný GitHub.
     *  Apps2Samsung ho pozná podle koncovky `.json`; v něm je jeden poskytovatel s vydáním ve tvaru GitHub API
     *  (`apps2samsung-vydani.json`, .wgt z `recaption.pages.dev/d/latest/`). */
    const val SOURCE_URL = "https://recaption.pages.dev/d/latest/apps2samsung.json"

    /** Dosavadní zdroj (holý odkaz na repozitář – tester 24. 11. 2026: odkaz na stránku vydání tehdejší Apps2Samsung
     *  odmítl; tenhle tvar jediný ověřený na skutečné TV). Jen pro Apps2Samsung starší než [FEED_FROM], ručně. */
    const val GITHUB_SOURCE_URL = "https://github.com/ReCaptionAS/ReCaption"

    /** Id aplikace v TV (`tizen/app/config.xml`) = `app_id` ve vydání pro Apps2Samsung (feed) – podle něj Apps2Samsung
     *  pozná ReCaption nainstalovaný v TV a nabídne Update. Odkaz install jde podle jména ([CATALOG_NAME]). */
    const val APP_ID = "ReCaption1.ReCaption"

    /**
     * Aplikace v TV od této verze má nové id widgetu (`SamsungWgt.WIDGET_ID`, adresa ReCaptionu místo starého repozitáře
     * na GitHubu; rozhodnutí majitele 1. 12. 2026). Balíček i id aplikace zůstaly, takže Apps2Samsung nabídne Update;
     * kdyby ho TV přes starou aplikaci nepřijala, hráč starou v TV odinstaluje a dá Install ([reinstall]).
     */
    const val NEW_ID_FROM = "1.6.19"

    /**
     * Má průvodce aktualizace říct, že nová aplikace v TV má nové označení a při chybě je potřeba starou odinstalovat?
     * [tvVersion] = verze ohlášená z TV (null nebo nečitelná = velmi stará aplikace bez verze), [bundled] = verze k nahrání.
     */
    fun reinstall(tvVersion: String?, bundled: String?): Boolean {
        val from = version(NEW_ID_FROM)!!
        val b = bundled?.let { version(it) } ?: return false
        if (compare(b, from) < 0) return false
        val tv = tvVersion?.let { version(it) } ?: return true
        return compare(tv, from) < 0
    }

    /** Apps2Samsung, od kterého jde zdroj = feed .json (ručně ⋯ → Add a source), a od kterého zná odkazy apps2samsung://. */
    const val FEED_FROM = "3.2.0"
    const val LINKS_FROM = "3.3.1"

    /**
     * Pořadí zdrojů: kdo ReCaption přidal dřív (GitHub, revize 1, nebo nic uloženého = 0), ten má při aktualizaci
     * jednou přidat nový zdroj – GitHub už ReCaption nevydává. Ukládá průvodce po předání zdroje (`Prefs`).
     */
    const val SOURCE_REV = 2

    /** Název souboru ve vydání (Apps2Samsung bere soubory .wgt). */
    const val WGT_ASSET = "ReCaption-Samsung.wgt"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Odkaz, který otevře Apps2Samsung s předvyplněným zdrojem ReCaption. */
    fun sourceLink(url: String = SOURCE_URL): String = "apps2samsung://source?url=" + enc(url)

    /** Totéž přes web (čtvereček pro telefon; stránka předá odkaz aplikaci, jinak nabídne její stažení). */
    fun sourceWebLink(url: String = SOURCE_URL): String = "https://apps2samsung.com/source?url=" + enc(url)

    /**
     * Co průvodce Apps2Samsungu předá: [url] = zdroj, [links] = odkazy apps2samsung:// tahle verze otevře (jinak jen
     * ručně ⋯ → Add a source a adresa), [installLink] = po přidání zdroje jde otevřít rovnou instalaci ReCaptionu,
     * [outdated] = verze Apps2Samsungu je známá a starší než [LINKS_FROM] (průvodce poradí aktualizovat ho).
     */
    data class SourcePlan(val url: String, val links: Boolean, val installLink: Boolean, val outdated: Boolean)

    /**
     * Rozhodnutí podle verze Apps2Samsungu v tomto telefonu ([installerVersion] = versionName, null = neví se:
     * není tady, průvodce běží v TV/boxu, nebo verze nejde přečíst). Neznámá verze = dnešní Apps2Samsung (stahuje se
     * nejnovější), odkazy se zkusí a při neúspěchu převezme web apps2samsung.com.
     */
    fun plan(installerVersion: String?): SourcePlan {
        val v = installerVersion?.let { version(it) } ?: return SourcePlan(SOURCE_URL, links = true, installLink = true, outdated = false)
        return when {
            compare(v, version(LINKS_FROM)!!) >= 0 -> SourcePlan(SOURCE_URL, links = true, installLink = true, outdated = false)
            compare(v, version(FEED_FROM)!!) >= 0 -> SourcePlan(SOURCE_URL, links = false, installLink = false, outdated = true)
            else -> SourcePlan(GITHUB_SOURCE_URL, links = false, installLink = false, outdated = true)
        }
    }

    /** Má hráč při aktualizaci nejdřív znovu přidat zdroj? (Zdroj uložený dřív než [SOURCE_REV], tedy GitHub nebo nic.) */
    fun sourceOutdated(storedRev: Int): Boolean = storedRev < SOURCE_REV

    /** „3.3.3“, „3.3.3-beta“, „v3.4“ → čísla; null = nejde přečíst. */
    internal fun version(s: String): List<Int>? {
        val m = Regex("^v?(\\d{1,4}(?:\\.\\d{1,6}){0,3})").find(s.trim()) ?: return null
        return m.groupValues[1].split('.').map { it.toInt() }
    }

    private fun compare(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }

    /**
     * Jméno ReCaptionu v seznamu Apps2Samsungu. Zdroj z GitHubu bez vlastního jména se v Apps2Samsungu jmenuje podle
     * repozitáře („ReCaption“, `UserSources.DefaultName`), feed na našem webu má `displayName` / `name` „ReCaption“
     * (`ReCaption-data/cloudflare/_worker.js`). Odkaz `install?app=` hledá nejdřív přesnou shodu jména bez ohledu
     * na velikost písmen, pak `app_id` (`InstallLink.Resolve`, Apps2Samsung 3.3.1+, #1066) – jméno tak sedí na oba zdroje.
     */
    const val CATALOG_NAME = "ReCaption"

    /**
     * Odkaz, který v Apps2Samsungu otevře rovnou kartu ReCaptionu (Install / Update) – hráč nic nehledá v seznamu.
     * Funguje, až když je zdroj ReCaption přidaný (krok 3); jinak Apps2Samsung napíše, že aplikaci nezná.
     * Sám nic neinstaluje, hráč ťukne na Install.
     */
    fun installLink(): String = "apps2samsung://install?app=" + enc(CATALOG_NAME)

    /** Totéž přes web (čtvereček pro telefon). */
    fun installWebLink(): String = "https://apps2samsung.com/install?app=" + enc(CATALOG_NAME)

    /** Výsledek jedné kontroly „kde se to zaseklo“. */
    enum class Mark { OK, BAD, UNKNOWN }

    /** Řádek kontroly: klíč textu (s `%s` / `%1` / `%2` doplní průvodce) a stav. */
    data class CheckRow(val key: String, val mark: Mark)

    /**
     * Kontrola před instalací v Apps2Samsungu, v pořadí, v jakém se nejčastěji zasekne (1. 12. 2026): telefon v domácí
     * síti ([phoneIp]), TV Samsung nalezená v síti ([tvIp]), vývojářský režim pro tento telefon ([dev]). První řádek
     * s [Mark.BAD] je to, co opravit; [Mark.UNKNOWN] = nejde zjistit (TV neodpovídá), ne chyba.
     */
    fun checklist(phoneIp: String?, tvIp: String?, dev: DevState): List<CheckRow> {
        val rows = mutableListOf<CheckRow>()
        rows += if (phoneIp != null) CheckRow("sa_chk_wifi", Mark.OK) else CheckRow("sa_chk_wifi_no", Mark.BAD)
        rows += if (tvIp != null) CheckRow("sa_chk_tv", Mark.OK) else CheckRow("sa_chk_tv_no", Mark.UNKNOWN)
        rows += when {
            dev == DevState.READY -> CheckRow("sa_chk_dev", Mark.OK)
            dev == DevState.UNKNOWN -> CheckRow("sa_chk_dev_unk", Mark.UNKNOWN)
            else -> CheckRow(devStateKey(dev) ?: "sa_chk_dev_unk", Mark.BAD)
        }
        return rows
    }

    /** První řádek kontroly, který je potřeba opravit (null = nic zjevně nechybí). */
    fun firstProblem(rows: List<CheckRow>): CheckRow? = rows.firstOrNull { it.mark == Mark.BAD }

    /** Dotaz SSDP na televize Samsung (ovladač Tizen) – kvůli adrese TV a zkoušce vývojářského režimu. */
    fun searchMessage(): String =
        "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
            "ST: urn:samsung.com:device:RemoteControlReceiver:1\r\n\r\n"

    /** Odpověď SSDP od televize Samsung → její adresa (odesílatel [from]), jen v domácí síti; jinak null. */
    fun parseResponse(text: String, from: String): String? {
        if (text.length > 4096 || !text.startsWith("HTTP/1.1 200")) return null
        if (!text.lowercase().contains("samsung")) return null
        return runCatching { LgInstall.address(from) }.getOrNull()
    }

    /** Port REST API televize Samsung (odpovídá i bez vývojářského režimu). */
    const val API_PORT = 8001

    /** Dotaz HTTP/1.0 na REST API (čte se přímo ze soketu, aby aplikace nemusela povolit HTTP bez šifrování). */
    fun apiRequest(ip: String): String = "GET /api/v2/ HTTP/1.0\r\nHost: $ip:$API_PORT\r\nConnection: close\r\n\r\n"

    /** Co o sobě TV říká v `/api/v2/`. [developerMode] null = pole chybí. */
    data class TvInfo(
        val developerMode: Boolean?,
        /** Host PC IP z vývojářského režimu; null = nevyplněná (prázdná nebo 0.0.0.0). */
        val developerIp: String?,
        val model: String?,
        val name: String?,
    )

    /**
     * Odpověď HTTP (s hlavičkou i bez ní) z `/api/v2/` → [TvInfo]; null = nejde o REST API televize Samsung
     * (jiný stav než 200, HTML ze směrovače, JSON bez `device`, přes 64 kB).
     */
    fun parseApi(raw: String): TvInfo? {
        if (raw.length > 65536) return null
        var body = raw
        if (raw.startsWith("HTTP/")) {
            if (!Regex("^HTTP/1\\.[01] 200\\b").containsMatchIn(raw)) return null
            val end = raw.indexOf("\r\n\r\n").takeIf { it >= 0 }?.plus(4) ?: raw.indexOf("\n\n").takeIf { it >= 0 }?.plus(2) ?: return null
            body = raw.substring(end)
        }
        val root = MiniJson.obj(body.trim()) ?: return null
        @Suppress("UNCHECKED_CAST")
        val d = root["device"] as? Map<String, Any?> ?: return null
        fun str(k: String) = (d[k] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val mode = when (str("developerMode")) { "1" -> true; "0" -> false; else -> null }
        val ip = str("developerIP")?.takeIf { isIpv4(it) && it != "0.0.0.0" }
        return TvInfo(mode, ip, str("modelName")?.take(40), str("name")?.take(60))
    }

    private fun isIpv4(s: String) = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(s)
        ?.groupValues?.drop(1)?.all { it.toInt() <= 255 } == true

    /** Adresa s obrácenými čísly: 192.168.1.20 → 20.1.168.192 (tak ji některé TV Samsung uloží). */
    fun reversed(ip: String): String = ip.split('.').reversed().joinToString(".")

    /** Stav vývojářského režimu v TV, jak ho ukáže průvodce. */
    enum class DevState {
        /** Nic se neví (REST neodpověděl a port SDB je zavřený). */
        UNKNOWN,
        /** Developer mode vypnutý. */
        OFF,
        /** Zapnutý, ale Host PC IP prázdná. */
        NO_IP,
        /** Host PC IP je jiné zařízení než tento telefon. */
        OTHER_IP,
        /** Host PC IP je adresa telefonu pozpátku (TV ji tak uložila). */
        REVERSED_IP,
        /** Zapnutý a adresa sedí, ale port SDB je zavřený = TV se po zapnutí nerestartovala. */
        RESTART,
        /** Hotovo. */
        READY,
    }

    /**
     * Rozhodnutí podle REST API ([info], null = neodpovědělo), otevřeného portu SDB a adresy zařízení
     * s Apps2Samsungem ([phoneIp] = adresa tohoto telefonu; na TV/boxu null – Host PC IP je jiný telefon, adresa se neporovnává).
     */
    fun devState(info: TvInfo?, sdbOpen: Boolean, phoneIp: String?): DevState {
        if (info?.developerMode == null) return if (sdbOpen) DevState.READY else DevState.UNKNOWN
        if (!info.developerMode) return DevState.OFF
        val dev = info.developerIp ?: return DevState.NO_IP
        // 127.0.0.1 = přeposílání přes jinou aplikaci v TV (TV-Store) – není to „jiné zařízení“
        if (phoneIp != null && dev != phoneIp && dev != "127.0.0.1") {
            if (dev == reversed(phoneIp)) return if (sdbOpen) DevState.READY else DevState.REVERSED_IP
            return DevState.OTHER_IP
        }
        if (sdbOpen || phoneIp == null) return DevState.READY
        return DevState.RESTART
    }

    /** Klíč textu stavu pro průvodce (null = nic neukazovat). */
    fun devStateKey(s: DevState): String? = when (s) {
        DevState.OFF -> "sa_dm_off"
        DevState.NO_IP -> "sa_dm_noip"
        DevState.OTHER_IP -> "sa_dm_other"
        DevState.REVERSED_IP -> "sa_dm_reversed"
        DevState.RESTART -> "sa_dm_restart"
        DevState.UNKNOWN, DevState.READY -> null
    }

    /**
     * Aktualizace fungující aplikace v TV (krátká stránka místo celého průvodce, 1. 12. 2026): má se připsat věta
     * o nové adrese telefonu? Jen když TV sama hlásí vývojářský režim zapnutý pro jiné zařízení – telefon dostal od
     * routeru jinou adresu, než jaká je v TV jako Host PC IP. Vypnutý režim, chybějící restart ani neznámý stav sem nepatří.
     */
    fun addressChanged(s: DevState): Boolean = s == DevState.OTHER_IP || s == DevState.REVERSED_IP

    /** Co se o přípravě ví. Ručně potvrzené kroky se počítají jako hotové. */
    data class Probe(
        /** Vývojářský režim v TV (port SDB otevřený, nebo potvrzeno). */
        val devMode: Boolean,
        /** Apps2Samsung je v tomto telefonu (nebo potvrzeno). */
        val installer: Boolean,
        /** Zdroj ReCaption byl předán Apps2Samsungu (nebo potvrzeno). */
        val source: Boolean,
        /** Co se ohlásilo z televize. */
        val check: TvCheck,
    )

    /** První krok, který ještě není hotový. Starší ReCaption v TV = jen aktualizovat v Apps2Samsungu. */
    fun step(p: Probe): Step = when {
        p.check.ok -> Step.READY
        p.check == TvCheck.OLDER || p.check == TvCheck.NO_VERSION -> Step.INSTALL
        !p.devMode -> Step.DEV_MODE
        !p.installer -> Step.INSTALLER
        !p.source -> Step.SOURCE
        else -> Step.INSTALL
    }

    /** Je krok [s] hotový? (Pro odškrtnutí v seznamu.) */
    fun done(s: Step, p: Probe): Boolean = step(p).ordinal > s.ordinal
}
