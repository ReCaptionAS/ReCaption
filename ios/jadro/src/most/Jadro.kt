// Most mezi aplikací pro iPhone (Swift) a společnou logikou ReCaptionu: jednoduché funkce s řetězci,
// ať se ve Swiftu nemusí pracovat s Kotlin enumy a kolekcemi.
package cz.recaption.ios

import cz.recaption.core.AutoZone
import cz.recaption.core.BuiltinPhrases
import cz.recaption.core.Deepl
import cz.recaption.core.Glossary
import cz.recaption.core.GameListFetch
import cz.recaption.core.GameGuess
import cz.recaption.core.GameListJson
import cz.recaption.core.GameProfiles
import cz.recaption.core.ReadyKind
import cz.recaption.core.ReadyLines
import cz.recaption.core.ReadyStore
import cz.recaption.core.I18n
import cz.recaption.core.Lang
import cz.recaption.core.MatchSize
import cz.recaption.core.Gender
import cz.recaption.core.Natural
import cz.recaption.core.ObjectiveImperative
import cz.recaption.core.ObjectiveTracker
import cz.recaption.core.OcrBlock
import cz.recaption.core.SupportPayment
import cz.recaption.core.OcrLine
import cz.recaption.core.OfflinePrep
import cz.recaption.core.PhoneLogin
import cz.recaption.core.Ps5
import cz.recaption.core.QuickWords
import cz.recaption.core.SourceLang
import cz.recaption.core.CoverArea
import cz.recaption.core.CoverBox
import cz.recaption.core.ReadSlowdown
import cz.recaption.core.Captions
import cz.recaption.core.MoneyHud
import cz.recaption.core.NetTrouble
import cz.recaption.core.Perf
import cz.recaption.core.CornerPrompts
import cz.recaption.core.RecentLines
import cz.recaption.core.HelpLinks
import cz.recaption.core.StableLines
import cz.recaption.core.ShowQueue
import cz.recaption.core.ObjectiveColors
import cz.recaption.core.NameColor
import cz.recaption.core.SpeakerColors
import cz.recaption.core.SubtitleTracker
import cz.recaption.core.TvSender
import cz.recaption.core.TextLogic
import cz.recaption.core.ScreenLayout
import cz.recaption.core.SizeKeeper
import cz.recaption.core.TvLook
import cz.recaption.core.TvSettings
import cz.recaption.core.Zone

object ReCaptionJadro {
    /** Text aplikace v jazyce [lang] („cs“, „sk“, „en“…); neznámý jazyk = angličtina, neznámý klíč = klíč. */
    fun text(lang: String, key: String): String = I18n.t(Lang.ui(lang) ?: Lang.EN, key)

    /** Jazyk aplikace podle jazyků zařízení (první, který ReCaption umí), jinak angličtina – jako na Androidu. */
    fun uiLang(preferred: List<String>): String =
        preferred.map { it.substringBefore('-').substringBefore('_').lowercase() }.firstNotNullOfOrNull { Lang.ui(it) }?.code ?: Lang.EN.code

    /** Jazyky aplikace: kód → název („cs“ → „Čeština“). */
    fun languages(): List<String> = Lang.uiLangs.map { it.code + "|" + it.label }

    /**
     * Zpráva `stav` pro TV (TvSender.statusMessage na Androidu): řádky vlevo nahoře v TV, [barvy] „ok“ / „pozor“ / „info“
     * po řádcích [texty]. Skládá ji Swift (TvStav) ze stejných textů jako TvStatus.rows na Androidu.
     */
    /** Stránka „Podpořit ReCaption ☕“ (HelpLinks.SUPPORT) – Domů v iPhonu a čtvereček v TV. */
    fun podporaAdresa(): String = HelpLinks.SUPPORT

    /** Text čtverečku „Podpořit“ pro TV: rovnou QR platba podle jazyka aplikace (sk = PAY by square, jinak česká QR platba). */
    fun podporaPlatba(lang: String): String = SupportPayment.qrText(Lang.ui(lang) ?: Lang.EN)

    /** Zpráva `podpora` pro TV (TvSender.supportMessage): čtvereček jako PNG v base64 → aplikace v TV ho ukáže vpravo dole. */
    fun podporaZprava(pngBase64: String): String = "{\"typ\":\"podpora\",\"obrazek\":" + TvSender.json("data:image/png;base64," + pngBase64) + "}"

    fun stavZprava(barvy: List<String>, texty: List<String>): String =
        texty.indices.joinToString(",", "{\"typ\":\"stav\",\"radky\":[", "]}") { i ->
            "{\"barva\":${TvSender.json(barvy.getOrElse(i) { "info" })},\"text\":${TvSender.json(texty[i])}}"
        }

    /** Jazyky překladu (bez angličtiny, jako Lang.targets na Androidu): kód → název. */
    fun targetLanguages(): List<String> = Lang.targets.map { it.code + "|" + it.label }

    /** Jazyky titulků ve hře, které jde zvolit k jazyku překladu [cilKod] (SourceLang.offered): „kód|název“. */
    fun zdroje(cilKod: String): List<String> {
        val cil = Lang.targets.firstOrNull { it.code == cilKod } ?: return listOf("en|English")
        return SourceLang.offered(cil).map { it.code + "|" + it.label }
    }

    /** Skutečný jazyk titulků: stejný jako jazyk překladu (nebo neznámý) = angličtina (SourceLang.effective). */
    fun zdrojEfektivni(zdrojKod: String, cilKod: String): String {
        val cil = Lang.targets.firstOrNull { it.code == cilKod } ?: return "en"
        return SourceLang.effective(zdrojKod.ifEmpty { null }, cil).code
    }

    fun zdrojAnglicky(zdrojKod: String): Boolean = SourceLang.of(zdrojKod).english

    /** Jazyk pro offline překladač iPhonu podle kódu jazyka překladu (srbština latinkou jako na Androidu přes chorvatštinu). */
    fun offlineJazyk(langCode: String): String = if (langCode == "sr") "hr" else langCode

    /** Úprava přečteného řádku titulku (jako na Androidu po čtení z obrazu). */
    fun clean(line: String): String = TextLogic.clean(line)

    // ---- PlayStation: stejná logika jako core/Ps5.kt a core/PhoneLogin.kt na Androidu ----

    /** Jednorázový kód z adresy, na kterou Sony po přihlášení přesměruje (celá adresa, dotaz i jen kód). */
    fun ps5AuthCode(textNeboUrl: String): String? = Ps5.authCodeFromTyped(textNeboUrl)

    /** Přístupový token z první odpovědi Sony (JSON). */
    fun ps5AccessToken(json: String): String? = Ps5.accessTokenFrom(json)

    /** Číslo účtu zakódované base64 (8 bajtů) z druhé odpovědi Sony o účtu (JSON). */
    fun ps5AccountId(userInfoJson: String): String? = Ps5.accountIdFromUserInfo(userInfoJson)

    /** Jméno účtu (Online ID) z téže odpovědi; prázdné, když chybí. */
    fun ps5AccountName(userInfoJson: String): String = PhoneLogin.nameFromUserInfo(userInfoJson) ?: ""

    /** Zpráva, kterou se PS5 ptá na stav (UDP na [ps5PortHledani], jako Ps5Pairing.discover na Androidu – jen na jednu adresu). */
    fun ps5HledaciZprava(): String = Ps5.searchPacket(true).decodeToString()

    fun ps5PortHledani(): Int = Ps5.DISCOVERY_PORT_PS5

    /**
     * Zpráva, která probudí PS5 z klidového režimu (UDP na [ps5PortHledani]) – stejný text jako chiaki_discovery_wakeup
     * (chiaki-ng lib/src/discovery.c), který posílá Android (Ps5Link.wake). [registKeyBase64] = klíč ze spárování
     * (Ps5Host.registKey); null = z klíče nejde číslo pro probuzení vzít.
     */
    fun ps5ProbouzeciZprava(registKeyBase64: String): String? {
        val klic = try { java.util.Base64.getDecoder().decode(registKeyBase64) } catch (e: IllegalArgumentException) { return null }
        val cislo = Ps5.wakeCredential(klic) ?: return null
        return "WAKEUP * HTTP/1.1\nclient-type:vr\nauth-type:R\nmodel:w\napp-type:r\nuser-credential:$cislo\n" +
            "device-discovery-protocol-version:00030010\n"
    }

    /**
     * Adresy domácí sítě k hledání PS5 (Ps5.sweepTargets jako na Androidu) bez vysílání na všechny – broadcast iPhone
     * bez zvláštního svolení Applu nepustí, jednotlivé adresy ano. Neplatná adresa iPhonu = prázdné.
     */
    fun ps5AdresyHledani(mojeIp: String, prefix: Int): List<String> {
        val v = Ps5.sweepTargets(mojeIp, prefix)
        return if (v.size <= 2) emptyList() else v.drop(2)
    }

    /** Odpověď PS5 na hledání: „1|jméno|host-id“ (1 = v klidovém režimu, 0 = zapnutá); null = není to PlayStation. */
    fun ps5Odpoved(text: String): String? = Ps5.parseDiscoveryReply(text)?.let {
        (if (it.standby) "1" else "0") + "|" + it.name.replace("|", " ") + "|" + it.id.replace("|", "")
    }

    /**
     * Která z nalezených PS5 ([nalezene] „adresa|host-id“) je ta spárovaná: podle host-id [znameId]; když id ještě
     * neznáme (spárováno před touto verzí), jen jediná nalezená PS5. null = žádná / nejisté.
     */
    fun ps5Vybrat(nalezene: List<String>, znameId: String): String? {
        val p = nalezene.map { it.substringBefore("|") to it.substringAfter("|", "") }
        if (znameId.isNotEmpty()) return p.firstOrNull { it.second.equals(znameId, ignoreCase = true) }?.first
        return p.singleOrNull()?.first
    }

    /** Odpověď PS5 na [ps5HledaciZprava]: 1 = v klidovém režimu, 0 = zapnutá, -1 = není to odpověď PlayStationu. */
    fun ps5Spi(odpoved: String): Int = Ps5.parseDiscoveryReply(odpoved)?.let { if (it.standby) 1 else 0 } ?: -1

    /**
     * Hlídání obrazu za spojení (Ps5.watchdog jako na Androidu): 0 = v pořádku, 1 = data chodí, ale nic se nedekóduje
     * (12 s) → spojit znovu, 2 = z PS5 nechodí nic 45 s → spojit znovu.
     */
    /** Od kolika ms bez dat z PS5 jde o výpadek (`PS5|stall`, Ps5.NET_STALL_LOG_MS jako na Androidu). */
    val ps5VypadekMs: Long get() = Ps5.NET_STALL_LOG_MS

    /** Tolik výpadků během okna (Ps5.FLAP_WINDOW_MS) = spojení „škytá“ → obnovit ho (Ps5.flapping jako na Androidu). */
    fun ps5Kolisani(vypadku: Int): Boolean = Ps5.flapping(vypadku)

    /**
     * Rozlišení obrazu z PS5 jako na Androidu (core/Perf.kt + Ps5.allowHighRes): 4 = 1080p na silném iPhonu (paměť jako
     * TV s 3 GB a víc), jinak 3 = 720p. iPhone pásmo Wi-Fi nezjistí – bere se jako neznámé (Android na neznámé síti
     * 1080p také dovolí); po nestabilním spojení s 1080p ([selhalo], Ps5Opakovani.snizitKvalitu) už jen 720p.
     * [nizkyVykon] = úsporný režim nebo přehřátý iPhone – drobné titulky se pak čtou z 720p.
     */
    fun ps5Rozliseni(pametMb: Long, nizkyVykon: Boolean, selhalo: Boolean): Int =
        if (!selhalo && !nizkyVykon && Perf.forDevice(pametMb, false).captureWidth >= 1920 && Ps5.allowHighRes(Ps5.Net.UNKNOWN)) 4 else 3

    fun ps5Hlidani(spojenoMs: Long, bezObrazuMs: Long, bezDatMs: Long): Int = when (Ps5.watchdog(spojenoMs, bezObrazuMs, bezDatMs)) {
        Ps5.Watchdog.OK -> 0
        Ps5.Watchdog.DECODER -> 1
        Ps5.Watchdog.NETWORK -> 2
    }

    /**
     * Důvod, proč PS5 spojení odmítla, z konce záznamu knihovny (Ps5.refusal jako na Androidu): „ACCOUNT“, „IN_USE“, „CRASH“,
     * „VERSION“, „UNREACHABLE“, „UNKNOWN“; "" = v záznamu není.
     */
    fun ps5Odmitnuti(konecZaznamu: String): String = Ps5.refusal(konecZaznamu)?.name ?: ""

    /** Převzalo Remote Play jiné zařízení (Ps5.otherDevice podle textu důvodu ukončení)? */
    fun ps5JineZarizeni(duvod: String): Boolean = Ps5.otherDevice(Ps5.QUIT_REMOTE_DISCONNECTED, duvod)

    /** Platná adresa PlayStation v domácí síti (IPv4 nebo jméno počítače)? */
    fun ps5ValidHost(s: String): Boolean = Ps5.validHost(s)

    /** Osmimístný kód z obrazovky PS5 (mezery/pomlčky nevadí) na číslo; -1, když je neplatný. */
    fun ps5ParsePin(input: String): Int = Ps5.parsePin(input) ?: -1

    // ---- DeepL: stejná logika jako core/Deepl.kt na Androidu (síť ve Swiftu, DeeplClient.swift) ----

    /** Uklidí vložený klíč (mezery, uvozovky, předpona „DeepL-Auth-Key“). */
    fun deeplCleanKey(raw: String): String = Deepl.cleanKey(raw)

    /** Je to vůbec klíč DeepL (podle tvaru)? */
    fun deeplKeyValid(key: String): Boolean = Deepl.keyKind(key) != null

    /** Adresa pro POST – Free a Pro mají každý svou. */
    fun deeplTranslateUrl(key: String): String = Deepl.translateUrl(key)

    /** Hlavička Authorization pro DeepL. */
    fun deeplAuthHeader(key: String): String = Deepl.authHeader(key)

    /** Klíč na obrazovce: jen začátek a konec. */
    fun deeplMasked(key: String): String = Deepl.masked(key)

    /** Cílový jazyk DeepL podle kódu jazyka aplikace („cs“ → „CS“); null = DeepL tenhle jazyk neumí. */
    fun deeplTarget(langCode: String): String? = Lang.values().firstOrNull { it.code == langCode }?.let { Deepl.target(it) }

    /** Tělo POST /v2/translate pro jeden řádek (bez slovníku jmen – ten je zatím jen na Androidu). */
    fun deeplRequestJson(text: String, target: String): String = Deepl.requestJson(listOf(Deepl.source(text, null)), target)

    /** Přeložený řádek z odpovědi /v2/translate; null = odpověď nedává smysl. */
    fun deeplParseTranslation(json: String): String? = Deepl.parseTranslations(json, 1)?.firstOrNull()
}

/** Jeden řádek přečtený z obrazu (Apple Vision) – souřadnice v pixelech oblasti čtení, (0,0) vlevo nahoře. */
class RadekObrazu(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * Skládání titulku z řádků obrazu jako na Androidu (TextLogic.assemble v TranslatorService): řádky jedné repliky
 * se spojí mezerou, řádek začínající mluvčím je nová replika, nevycentrované řádky (ovládání, údaje v rozích),
 * moc malé / velké písmo, hlášky a menu hry a text, který nevypadá jako replika, se vynechají.
 * Apple Vision bloky nevrací (ML Kit ano) – sestaví je [bloky] podle polohy řádků.
 */
object Skladani {
    /**
     * [sirka] × [vyska] = celý snímek, [radky] v pixelech oblasti čtení, která začíná vlevo (x = 0) a sahá přes celou
     * šířku. Vrací text titulku ("" = žádný). Meze stejné jako TranslatorService na Androidu (podíly výšky snímku).
     */
    fun titulek(radky: List<RadekObrazu>, sirka: Int, vyska: Int, hraId: String): String =
        slozit(radky, sirka, vyska, 0, hraId, -1f).text

    /**
     * Jako [titulek], navíc kde anglický titulek na obrazovce je (zlomky celého snímku, pro polohu pruhu v TV –
     * „přes titulky“ / „těsně nad“). [oblastY] = horní hrana oblasti čtení v pixelech snímku.
     * U hry, jejíž profil má pokyny ([GameProfile.prompts], se zvlášť vyčlení řádek s úkolem úplně dole
     * (jako TranslatorService na Androidu); [ukolNahore] = naučená horní hrana úkolu ([UkolHry.nahore], -1 = nevíme).
     */
    fun slozit(radky: List<RadekObrazu>, sirka: Int, vyska: Int, oblastY: Int, hraId: String, ukolNahore: Float): SlozenyTitulek {
        if (radky.isEmpty() || sirka <= 0 || vyska <= 0) return SlozenyTitulek("", -1f, -1f, -1f, -1f)
        val profil = GameProfiles.of(hraId.ifEmpty { null })
        // u her s ovládáním vpravo dole je ten roh vyhrazený ovládání a vpravo nahoře jsou peníze – titulek ani úkol tam
        // nezačíná (jako withoutCorner na Androidu: CornerPrompts.reserved, MoneyHud.reserved)
        val roh = profil.places.corner; val penize = profil.places.money
        val vyhrazeno = profil.cornerSpec != null && (roh != null || penize != null)
        val lines = radky.filterNot { r ->
            vyhrazeno && (r.left.toFloat() / sirka).let { lf -> ((oblastY + r.top).toFloat() / vyska).let { tf ->
                roh?.let { CornerPrompts.reserved(lf, tf, it) } == true || penize?.let { MoneyHud.reserved(lf, tf, it) } == true } }
        }.map { OcrLine(it.text, it.left, it.top, it.right, it.bottom) }
        if (lines.isEmpty()) return SlozenyTitulek("", -1f, -1f, -1f, -1f)
        val ukoly = profil.prompts && profil.places.objectiveTop != null
        val p = TextLogic.assemble(
            bloky(lines),
            minLineHeight = (vyska * 0.013f).toInt(),
            subtitlesOnly = true,
            screenCenterX = sirka / 2,
            centerTolerance = (sirka * 0.14f).toInt(),
            maxLineHeight = (vyska * 0.085f).toInt(),
            screen = profil.screen,
            objectives = ukoly,
            objectiveTop = if (ukoly && ukolNahore >= 0f) (ukolNahore * vyska).toInt() - oblastY else -1,
            objectiveMinTop = profil.places.objectiveTop?.takeIf { ukoly }?.let { (vyska * it).toInt() - oblastY } ?: -1,
        )
        val h = vyska.toFloat(); val w = sirka.toFloat()
        val u = p.objective
        val ukol = u?.let { TextLogic.clean(it.text) } ?: ""
        val uBox = if (u != null) floatArrayOf(u.left / w, (oblastY + u.top) / h, u.right / w, (oblastY + u.bottom) / h)
            else floatArrayOf(-1f, -1f, -1f, -1f)
        val cteni = (oblastY / h).coerceIn(0f, 1f)
        if (p.text.isEmpty() || p.top < 0) return SlozenyTitulek(p.text, -1f, -1f, -1f, -1f, ukol, uBox[0], uBox[1], uBox[2], uBox[3], 0f, cteni)
        return SlozenyTitulek(p.text, (oblastY + p.top) / h, (oblastY + p.bottom) / h,
            if (p.left >= 0) p.left / w else -1f, if (p.right > p.left) p.right / w else -1f,
            ukol, uBox[0], uBox[1], uBox[2], uBox[3], p.lineHeight / h, cteni)
    }

    /**
     * Řádky → bloky (jako textBlocks z ML Kitu): řádek patří k bloku, když začíná těsně pod jeho posledním řádkem
     * (mezera nejvýš 0,6 výšky písma) a vodorovně se s ním překrývá. Titulek o dvou řádcích = jeden blok,
     * údaje v rozích obrazu = vlastní bloky (jinak by blok „přes střed“ vypadal vycentrovaný).
     */
    internal fun bloky(lines: List<OcrLine>): List<OcrBlock> {
        val out = ArrayList<MutableList<OcrLine>>()
        for (l in spojitRadky(lines).sortedBy { it.top }) {
            val blok = out.lastOrNull { b ->
                val p = b.last()
                val mezera = l.top - p.bottom
                mezera <= 0.6f * maxOf(p.height, l.height) && mezera >= -p.height / 2 && l.left < p.right && l.right > p.left
            }
            if (blok != null) blok.add(l) else out.add(mutableListOf(l))
        }
        return out.map { OcrBlock(it) }
    }

    /**
     * Kusy jednoho řádku obrazu → jeden řádek (jako řádek z ML Kitu na Androidu). Apple Vision vrací barevné jméno
     * mluvčího („Lucia:“) jako samostatný kus vedle repliky – bez spojení skončily v různých blocích a jméno vypadlo
     * (sběr replik iPhonu 29. 11.–1. 12. 2026: z 1471 replik GTA VI jen 20 se jménem, Android má jméno u většiny).
     * Spojí se jen kusy podobné výšky, které se svisle překrývají aspoň z 60 % a vodorovně je dělí nejvýš 1,5 výšky písma.
     */
    internal fun spojitRadky(lines: List<OcrLine>): List<OcrLine> {
        val out = ArrayList<OcrLine>()
        for (l in lines.sortedBy { it.left }) {
            val i = out.indexOfLast { p ->
                val h = minOf(p.height, l.height).coerceAtLeast(1)
                val hMax = maxOf(p.height, l.height)
                val prekryv = minOf(p.bottom, l.bottom) - maxOf(p.top, l.top)
                val mezera = l.left - p.right
                hMax <= h * 1.6f && prekryv >= 0.6f * h && mezera >= -h / 2 && mezera <= 1.5f * maxOf(p.height, l.height)
            }
            if (i < 0) { out.add(l); continue }
            val p = out[i]
            out[i] = OcrLine(p.text.trimEnd() + " " + l.text.trimStart(), p.left, minOf(p.top, l.top), maxOf(p.right, l.right),
                maxOf(p.bottom, l.bottom), words = if (p.words.isNotEmpty() && l.words.isNotEmpty()) p.words + l.words else emptyList())
        }
        return out
    }
}

/**
 * Opakování spojení s PS5 – stejná pravidla jako Ps5Link.failed() na Androidu: po neúspěchu čím dál déle (1,5 s … 30 s),
 * po rozpadlém spojení aspoň 15 s, po čtyřech krátkých spojeních po sobě (pod minutu) konec – opakované připojování
 * ruší hráče u konzole. iPhone má vždy 720p, takže krok „1080p → 720p“ odpadá. Časy v ms dává Swift.
 */
class Ps5Opakovani {
    private var neuspechy = 0
    private var kratkaSpojeni = 0
    private var pripojenoOd = -1L
    /**
     * Navázané spojení spadlo a ještě se znovu nespojilo (Ps5Link.recoveringFromDrop): dokud to trvá, platí aspoň
     * [Ps5.AFTER_DROP_MS] na KAŽDÝ další pokus, i na ty, které PS5 hned odmítne – PS5 po pádu chvíli odmítá i nové
     * žádosti („Remote is already in use“) a pokus po 3–12 s by odmítnutí jen prodlužoval (hlášení iPhonu 26. 11. 2026).
     */
    private var zotaveni = false

    /** Spojení běží v 1080p (nastaví Ps5Model před každým pokusem). */
    var vysoke = false
    /** Po krátkých spojeních s 1080p se má přejít na 720p (Ps5Model si to uloží a shodí). */
    var snizitKvalitu = false

    /** Spojení se navázalo (událost „připojeno“). */
    fun pripojeno(nyni: Long) { pripojenoOd = nyni; zotaveni = false }

    /** Spojení skončilo (nebo se nenavázalo): za kolik ms zkusit znovu; -1 = přestat (spojení pořád hned padá). */
    fun konec(nyni: Long): Long {
        val od = pripojenoOd
        pripojenoOd = -1L
        val rozpadle = od >= 0
        if (rozpadle) {
            if (nyni - od >= Ps5.STABLE_SESSION_MS) { neuspechy = 0; kratkaSpojeni = 0 } else kratkaSpojeni++
            zotaveni = true
        }
        when (Ps5.afterShortSessions(kratkaSpojeni, vysoke)) {
            Ps5.Unstable.GIVE_UP -> return -1L
            // dvě krátká spojení s 1080p → dál 720p (jako Ps5Link na Androidu, Prefs.highResFailed)
            Ps5.Unstable.LOWER_QUALITY -> { vysoke = false; snizitKvalitu = true }
            Ps5.Unstable.RETRY -> {}
        }
        neuspechy++
        return maxOf(Ps5.retryDelayMs(neuspechy), if (rozpadle || zotaveni) Ps5.AFTER_DROP_MS else 0L)
    }

    fun reset() { neuspechy = 0; kratkaSpojeni = 0; pripojenoOd = -1L; zotaveni = false }

    /**
     * Spojení skončilo, protože Remote Play používá jiné zařízení („Remote is already in use“, 0x80108b10, nebo ho
     * převzalo za běhu): nepočítá se mezi krátká spojení ani neúspěchy – ReCaption čeká, až se uvolní, a zkouší to
     * dál po [OBSAZENO_MS], místo aby po čtyřech pokusech přestal (jako čtečka pro TV na PC 0.4). Vrací ms do pokusu.
     */
    fun konecObsazeno(nyni: Long): Long {
        if (pripojenoOd >= 0) zotaveni = true
        pripojenoOd = -1L
        kratkaSpojeni = 0
        return OBSAZENO_MS
    }

    /**
     * Spojení ukončil ReCaption sám (Zastavit, odchod z aplikace; [odpojeno], ms): za kolik ms se smí spojit znovu.
     * PS5 i po čistém ukončení (knihovna pošle Disconnect) drží relaci ještě 7–8 s a dřívější pokus odmítne jako
     * „Remote is already in use“ (změřeno na PC s PS5 29. 11. 2026: odmítnuto 6,6 s po ukončení, spojeno 8,0 s po něm)
     * – proto [PO_ZASTAVENI_MS] od ukončení. Dřív 15 s ([Ps5.AFTER_DROP_MS] jako po pádu), návrat do hry zbytečně čekal.
     */
    fun odkladPoOdpojeni(odpojeno: Long, nyni: Long): Long = (PO_ZASTAVENI_MS - (nyni - odpojeno)).coerceIn(0L, PO_ZASTAVENI_MS)

    /**
     * PS5 odmítla spojení jako obsazené („Remote is already in use“): za kolik ms zkusit znovu. Krátce po čistém
     * ukončení našeho spojení ([odZastaveniMs] ≥ 0, ms od Zastavit / odchodu z aplikace; po pádu -1) drží PS5 ještě starou relaci a pustí ji za pár sekund –
     * odmítnuté pokusy dobu nijak neprodlužují (změřeno na PC: pokusy po 1 s, spojeno 8–9 s po ukončení), takže stačí
     * [OBSAZENO_KRATCE_MS]. Jinak (obsadilo ji jiné zařízení, nebo staré spojení visí déle) jako dřív [OBSAZENO_MS].
     */
    fun poObsazeno(odZastaveniMs: Long): Long =
        if (odZastaveniMs in 0L until OBSAZENO_OKNO_MS) OBSAZENO_KRATCE_MS else OBSAZENO_MS

    companion object {
        /** Jak dlouho PS5 drží relaci po čistém ukončení (naměřeno 7–8 s) + rezerva. */
        const val PO_ZASTAVENI_MS = 9_000L
        const val OBSAZENO_KRATCE_MS = 3_000L
        const val OBSAZENO_MS = 20_000L
        /** Do kdy od ukončení našeho spojení se „obsazeno“ bere jako dobíhající stará relace. */
        const val OBSAZENO_OKNO_MS = 30_000L
    }
}

/**
 * Odhad hry z titulků (core/GameGuess jako na Androidu v telefonu): jména, která má jen jedna hra ze staženého seznamu.
 * Na iPhonu zatím nic nepřepíná – Domů jen nabídne Přepnout / Nechat. Po stažení nového seznamu her se sestaví znovu.
 */
class OdhadHry {
    private var verze = -1
    private var odhad = GameGuess()

    /** Přečtený anglický titulek (i se jménem mluvčího). */
    fun text(t: String) {
        val v = GameProfiles.catalog.version
        if (v != verze) { verze = v; odhad = GameGuess() }
        odhad.onText(t)
    }

    /** Odhadnutá hra „id|název“, nebo null (málo jmen, plete se, nebo jen univerzální profil). */
    fun hra(): String? = odhad.guess()?.let { it.id + "|" + it.title }

    /**
     * Hra rozpoznaná s jistotou „id|název“ (core/GameGuess.sure) – na Androidu a PC se s ní profil zapne sám
     * (rozhodnutí majitele 29. 11. 2026). Swift ji zatím nepoužívá (zapnutí a „· rozpoznáno“ na Domů chybí).
     */
    fun jista(): String? = odhad.sure()?.let { it.id + "|" + it.title }

    fun reset() = odhad.reset()
}

/**
 * Automatická oblast čtení jako na Androidu (core/AutoZone, výchozí automatika): napřed spodní třetina obrazu, po dvou
 * titulcích ve stejné výšce jen pás od nich dolů (méně nápisů ze scény), po 2 min bez titulku znovu celá spodní třetina.
 * Jedna instance na čtení (fronta čtení ve Swiftu), časy v ms.
 */
class OblastCteni {
    private val z = AutoZone()
    val vlevo: Float get() = z.current.left
    val nahore: Float get() = z.current.top
    val vpravo: Float get() = z.current.right
    val dole: Float get() = z.current.bottom
    /** Najde se titulek pás už zná (pro Domů / hlášení). */
    val nalezeno: Boolean get() = z.learned != null

    /** Ukázaný titulek v dané výšce (zlomky obrazu); true = oblast se změnila. */
    fun titulek(nahore: Float, dole: Float, nyni: Long): Boolean = z.onSubtitle(nahore, dole, nyni)

    /** Každé čtení; true = po dlouhé době bez titulku zpět na celou spodní třetinu. */
    fun tik(nyni: Long): Boolean = z.onTick(nyni)

    fun reset() = z.reset()
}

/**
 * Složený titulek a kde byl anglický originál (zlomky snímku 0..1; -1 = nevíme). [ukol] = řádek s úkolem pod titulky
 * („" = žádný) a jeho místo ([ukolVlevo] … [ukolDole]).
 */
class SlozenyTitulek(
    val text: String, val nahore: Float, val dole: Float, val vlevo: Float, val vpravo: Float,
    val ukol: String = "", val ukolVlevo: Float = -1f, val ukolNahore: Float = -1f, val ukolVpravo: Float = -1f, val ukolDole: Float = -1f,
    /** Velikost písma anglického titulku jako zlomek výšky obrazu (TextLogic.fontSizeOf; 0 = nevíme) – pro „velikost podle hry“. */
    val vyskaPisma: Float = 0f,
    /** Horní hrana oblasti čtení (zlomek výšky) – poloha „nad oblastí čtení“ v TV (OblastCteni mění pás). */
    val cteniNahore: Float = 2f / 3f,
)

/** Výchozí hodnoty a polohy úkolu pro Swift (stejný tvar jako VzhledTv.PRUHLEDNOST – objekt, ne companion). */
object UkolVolby {
    const val PISMO = UkolHry.PISMO
    const val POZADI = UkolHry.POZADI
    const val POD = UkolHry.POD
    const val NA_MISTE = UkolHry.NA_MISTE
    const val NAD = UkolHry.NAD
    const val NAHORE = UkolHry.NAHORE
}

/**
 * Úkol pod titulky – hry s pokyny v profilu), jako handleObjective / showObjective na Androidu s výchozím vzhledem
 * nové instalace (písmo 12, těsně pod anglickým úkolem, pozadí 40 %). Úkol se překládá jako rozkaz („Jeď k přístavu“,
 * [ObjectiveImperative]) a jen offline – DeepL z rozkazu dělá podstatné jméno (záznam testera na Androidu).
 * Jedna instance na hru ([hraId] prázdné = univerzální profil, ten úkoly nemá).
 */
class UkolHry(val hraId: String) {
    private val profil = GameProfiles.of(hraId.ifEmpty { null })
    private val tracker = ObjectiveTracker().apply { known = { ReadyStore.knows(it, ReadyKind.OBJECTIVE) } }
    /** Postavy hry: jméno / přezdívka → žena (pro 4. pád jména a opravu jmen v úkolu). */
    private val postavy: Map<String, Boolean> =
        profil.characters.flatMap { c -> c.allNames.map { it to (c.gender == Gender.F) } }.toMap()

    /** Zná profil hry úkoly? */
    val zapnuto: Boolean get() = profil.prompts

    /** Naučená horní hrana úkolu (zlomek výšky obrazu, -1 = ještě nevíme) – pro [Skladani.slozit]. */
    val nahore: Float get() = tracker.top

    /** Přečtený úkol ([text] "" = žádný) → null = beze změny, "" = schovat, jinak anglický úkol k překladu. */
    fun aktualizuj(text: String, nahore: Float): String? {
        val t = text.ifEmpty { null }?.let { if (postavy.isEmpty()) it else ObjectiveImperative.fixNames(it, postavy.keys) }
        return when (val c = tracker.update(t, nahore)) {
            is ObjectiveTracker.Change.Show -> c.text
            ObjectiveTracker.Change.Hide -> ""
            ObjectiveTracker.Change.Keep -> null
        }
    }

    private fun lang(kod: String) = Lang.targets.firstOrNull { it.code == kod }

    /** Text pro offline překladač: u rozkazu „Please drive to …“ (cs/sk), jinak úkol jak je. */
    fun offlineText(en: String, langCode: String): String = offlineTextZ(en, langCode, true)

    /** Totéž pro jazyk titulků ve hře – rozkaz („Please …“) jen u angličtiny ([anglicky]). */
    fun offlineTextZ(en: String, langCode: String, anglicky: Boolean): String {
        val l = lang(langCode)
        return if (l != null && ObjectiveImperative.applies(en, l, anglicky)) ObjectiveImperative.prepare(en) else TextLogic.forTranslator(en)
    }

    /** Hotový úkol z překladu [offlineText] ("" = nepřeložilo se → anglicky). */
    fun hotovo(en: String, langCode: String, preklad: String): String = hotovoZ(en, langCode, preklad, true)

    /** Je úkol rozkaz („Drive to the harbor“)? Pak jen offline – DeepL z něj dělá podstatné jméno (jako na Androidu). */
    fun jeRozkaz(en: String, langCode: String, anglicky: Boolean): Boolean = lang(langCode)?.let { ObjectiveImperative.applies(en, it, anglicky) } == true

    /** Úkol přeložený DeepL (PrekladTitulku): 4. pád jména postavy a nepřeložené názvy jako po offline překladu. */
    fun poDeepl(en: String, langCode: String, preklad: String): String {
        val l = lang(langCode) ?: return preklad
        if (preklad.isBlank()) return en
        return ObjectiveImperative.leave(en, ObjectiveImperative.accusative(en, preklad, l) { postavy[it] }, l)
    }

    fun hotovoZ(en: String, langCode: String, preklad: String, anglicky: Boolean): String {
        val l = lang(langCode) ?: return en
        if (preklad.isBlank()) return en
        val rozkaz = ObjectiveImperative.applies(en, l, anglicky)
        val tr0 = if (rozkaz) ObjectiveImperative.finish(preklad) ?: preklad else preklad
        val tr = if (anglicky) Natural.fix(l, en, tr0) else tr0
        val akuzativ = ObjectiveImperative.accusative(en, TextLogic.finishTranslation(en, tr), l) { postavy[it] }
        return ObjectiveImperative.leave(en, akuzativ, l)
    }

    /** Zpráva `ukol` pro TV: přeložený úkol těsně pod anglickým (místo jako SubtitleOverlay.showObjective, poloha -5). */
    fun zprava(text: String, vlevo: Float, nahore: Float, vpravo: Float, dole: Float): String =
        zpravaVzhled(text, vlevo, nahore, vpravo, dole, PISMO, POD, POZADI)

    /**
     * Totéž s volbami vzhledu úkolu (Titulky → Hra, jako Prefs.objSize / objPos / objBg na Androidu): [pismo] velikost 12–48,
     * [poloha] [POD] těsně pod anglickým úkolem / [NA_MISTE] přes něj / [NAD] těsně nad ním / [NAHORE] nahoře obrazu,
     * [pozadi] neprůhlednost 0–100. Místo jako SubtitleOverlay.showObjective (výška pruhu odhadem ≈ 1,25 řádku).
     */
    fun zpravaVzhled(text: String, vlevo: Float, nahore: Float, vpravo: Float, dole: Float,
                     pismo: Int, poloha: Int, pozadi: Int): String {
        if (text.isBlank() || vlevo < 0f || dole <= nahore) return schovat()
        val px = TvLook.textPx(if (pismo > 0) pismo else PISMO, 0)
        val h = px * 1.25f / TvLook.SCREEN_H
        val cy: Float? = when (poloha) {
            NA_MISTE -> null
            NAD -> nahore - 0.006f - h / 2f
            NAHORE -> 0.08f + h / 2f
            else -> dole + h * 0.36f
        }?.coerceIn(h / 2f, 1f - h * (if (poloha == POD) 0.2f else 0.5f))
        val box = if (cy == null) listOf(vlevo, nahore, vpravo, dole) else {
            val cx = if (poloha == NAHORE) 0.5f else (vlevo + vpravo) / 2f
            listOf(cx - 0.2f, cy - 0.001f, cx + 0.2f, cy + 0.001f)
        }
        val m = box.joinToString(",") { f(it) }
        return "{\"typ\":\"ukol\",\"text\":${TvSender.json(text)},\"misto\":[$m],\"pismo\":${px.coerceIn(16, 120)}," +
            "\"pozadi\":${pozadi.coerceIn(0, 100)},\"barva\":\"#FFFFFF\"}"
    }

    fun schovat(): String = "{\"typ\":\"ukol\",\"text\":\"\"}"

    // ---- barevná slova úkolu (pokus jako ObjectiveColors / askObjectiveColors na Androidu, výchozí vypnuto) ----

    /** Obdélník slova v pixelech bez okrajů (NameColor.inset): [l,t,r,b], prázdné = moc malé na barvu. */
    fun okrajeSlova(l: Int, t: Int, r: Int, b: Int): List<Int> = NameColor.inset(l, t, r, b)?.toList() ?: emptyList()

    /** Barva písma z bodů YUV ([n] bodů, NameColor.fromSamples): 0xRRGGBB, -1 = bílé / nečitelné. */
    fun barvaZBodu(ys: IntArray, us: IntArray, vs: IntArray, n: Int): Int = NameColor.fromSamples(ys, us, vs, n) ?: -1

    /** Slova úkolu a jejich barvy (-1 = bez barvy) → barevné kusy „text“ (ObjectiveColors.runs); pořadí sedí s [barvyKusu]. */
    fun kusy(slova: List<String>, barvy: List<Int>): List<String> =
        ObjectiveColors.runs(slova, barvy.map { if (it < 0) null else it }).take(6).map { it.text }

    fun barvyKusu(slova: List<String>, barvy: List<Int>): List<Int> =
        ObjectiveColors.runs(slova, barvy.map { if (it < 0) null else it }).take(6).map { it.color }

    /** Kus bez interpunkce na krajích – co poslat offline překladači samostatně, když kus v překladu doslova není. */
    fun jadroKusu(kus: String): String = TextLogic.forTranslator(ObjectiveColors.core(kus))

    /**
     * Pole `casti` do zprávy úkolu (TvSender.objectiveMessage): kusy [kusy] s barvami [barvy] najde v [preklad] doslova,
     * jinak podle samostatného překladu kusu [prekladyKusu] ("" = není). "" = nic barevného → zpráva beze změny.
     */
    fun casti(preklad: String, kusy: List<String>, barvy: List<Int>, prekladyKusu: List<String>): String {
        val spans = ArrayList<Pair<IntRange, Int>>()
        for (i in kusy.indices) {
            val taken = spans.map { it.first }
            // pojistka: hledání v jiném pádě je regulární výraz – kdyby ho Kotlin pro iPhone nezvládl, kus zůstane bílý, nespadne to
            val hit = runCatching { ObjectiveColors.locate(preklad, kusy[i], taken) }.getOrNull()
                ?: prekladyKusu.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { runCatching { ObjectiveColors.locate(preklad, it, taken) }.getOrNull() }
            if (hit != null) spans.add(hit to barvy[i])
        }
        val parts = ObjectiveColors.parts(preklad, spans)?.takeIf { p -> p.any { it.color != null } } ?: return ""
        return parts.joinToString(",", ",\"casti\":[", "]") { pt ->
            "{\"text\":${TvSender.json(pt.text)},\"barva\":" + (pt.color?.let { "\"${SpeakerColors.hex(it)}\"" } ?: "null") + "}"
        }
    }

    /** Zpráva úkolu s barevnými částmi [casti] (z [casti]; "" = beze změny). */
    fun zpravaBarevna(text: String, vlevo: Float, nahore: Float, vpravo: Float, dole: Float,
                      pismo: Int, poloha: Int, pozadi: Int, casti: String): String {
        val z = zpravaVzhled(text, vlevo, nahore, vpravo, dole, pismo, poloha, pozadi)
        return if (casti.isEmpty() || !z.endsWith("}") || text.isBlank()) z else z.dropLast(1) + casti + "}"
    }

    /** Zlomek 0..1 na čtyři desetinná místa s tečkou („0.9352“) – bez String.format (Kotlin pro iPhone ho v tomto balíčku nemá). */
    private fun f(v: Float): String {
        val x = kotlin.math.round(v.coerceIn(0f, 1f) * 10000f).toInt()
        return (x / 10000).toString() + "." + (x % 10000).toString().padStart(4, '0')
    }

    companion object {
        /** Výchozí vzhled úkolu nové instalace na Androidu (Prefs.DEFAULT_OBJ_SIZE, DEFAULT_OBJ_BG). */
        const val PISMO = 12
        const val POZADI = 40
        /** Polohy úkolu – stejná čísla jako Prefs.objPos na Androidu (-5 výchozí od 1.00). */
        const val POD = -5
        const val NA_MISTE = -1
        const val NAD = -2
        const val NAHORE = -4
    }
}

/**
 * Vzhled pruhu v TV LG / Samsung (díl 5): stejné zprávy jako Android – `nastaveni` po připojení a po každé změně
 * ([TvSettings.message]), žádost TV o změnu z nabídky OK ([TvSettings.parse]) a pole `vzhled` u titulku ([TvLook.json]).
 * Hodnoty si drží Swift (UserDefaults, klíče [KLICE] s předponou „tv_“), výchozí jako nová instalace na Androidu
 * (Prefs: 60 %, písmo 14, těsně nad titulkem, okraj 1). Velikost 0 = „podle hry“ (písmo jako anglický titulek, MatchSize).
 */
object VzhledTv {
    val KLICE = listOf("pruhlednost", "velikost", "poloha", "original", "okraj", "jmena", "velikostOrig", "barvaPisma")
    const val PRUHLEDNOST = 60
    const val VELIKOST = 14
    const val POLOHA = "tesne"
    const val OKRAJ = 1
    /** Barvy písma jako Prefs.TEXT_COLORS na Androidu (bílá, žlutá, zelená, modrá). */
    private val BARVY = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFE066.toInt(), 0xFFA8F0A8.toInt(), 0xFF9FD8FF.toInt())

    fun pruhlednosti(): List<Int> = TvSettings.OPACITIES
    fun velikosti(): List<Int> = TvSettings.TEXT_SIZES
    fun polohy(): List<String> = TvSettings.POSITIONS.keys.toList()

    private fun poloha(p: String) = TvSettings.POSITIONS[p] ?: ScreenLayout.Position.ABOVE_TEXT

    /** [velikost] 0 = podle hry: TV dostane `podleHry` a záložní velikost [VELIKOST] (jako Prefs.textSize / matchSize na Androidu). */
    fun nastaveni(pruhlednost: Int, velikost: Int, poloha: String, original: Boolean, okraj: Int, jmena: Boolean,
                  velikostOrig: Int, barva: Int): String =
        TvSettings.message(pruhlednost, if (velikost > 0) velikost else VELIKOST, velikost <= 0, poloha(poloha), original,
            okraj, jmena, velikostOrig, barva)

    /** Velikost „podle hry“ ustálená přes několik čtení (SizeKeeper jako tvSizeKeeper v SubtitleOverlay) – jen z fronty TV. */
    private val drzakVelikosti = SizeKeeper()
    /** „Přes titulky“: okraj kolem anglického textu a v rozhovoru se plocha jen zvětšuje (CoverBox), celá oblast titulků (CoverArea). */
    private val kryt = CoverBox()
    private val krytVse = CoverArea()
    private var ukazano = false

    /** Pruh v TV se schoval – plocha krytí se v dalším rozhovoru začne znovu (jako SubtitleOverlay.hide na Androidu). */
    fun skryto(nyni: Long) { if (ukazano) krytVse.hidden(nyni); ukazano = false; kryt.reset() }

    /**
     * Pole vzhled jako [vzhled], u polohy „přes titulky“ s plochou krytí jako SubtitleOverlay.show na Androidu (od 0.97.56 okraj,
     * s [zakrytVse] celá oblast posledních titulků a pole kryt – volba „Zakrýt celou oblast titulků“).
     */
    fun vzhledKryt(pruhlednost: Int, velikost: Int, poloha: String, okraj: Int, barva: Int, velikostOrig: Int,
                   titulek: SlozenyTitulek?, original: String?, zakrytVse: Boolean, nyni: Long): String {
        val layout = ScreenLayout(read = Zone(0f, titulek?.cteniNahore ?: (2f / 3f), 1f, 1f)).withPosition(poloha(poloha))
        val podleHry = if (velikost <= 0) drzakVelikosti.next(MatchSize.textPx(titulek?.vyskaPisma ?: 0f, TvLook.SCREEN_H)) else 0
        val px = TvLook.textPx(if (velikost > 0) velikost else VELIKOST, podleHry)
        val orig = if (velikostOrig > 0) kotlin.math.round(TvLook.textPx(velikostOrig, 0) * 100f / px).toInt() else 62
        val t = titulek?.nahore ?: -1f; val b = titulek?.dole ?: -1f; val l = titulek?.vlevo ?: -1f; val r = titulek?.vpravo ?: -1f
        if (!ukazano) kryt.reset()
        ukazano = true
        val vse = zakrytVse && layout.cover && t >= 0f
        val cb = when {
            vse -> krytVse.next(t, b, l, r, layout.read, nyni)
            layout.cover -> kryt.next(t, b, l, r)
            else -> null
        }
        return TvLook.json(layout, pruhlednost, px, BARVY[barva.coerceIn(0, BARVY.size - 1)], false,
            cb?.get(0) ?: t, cb?.get(1) ?: b, cb?.get(2) ?: l, cb?.get(3) ?: r,
            original, okraj, origPercent = orig, coverAll = vse && cb != null)
    }

    /**
     * Žádost TV o změnu (`{"typ":"zmen",…}`) → [ZmenaTv] (klíč z [KLICE], ano/ne jako 1/0, velikost 0 = podle hry);
     * null = není to žádost nebo neplatná hodnota.
     */
    fun zmena(text: String): ZmenaTv? = when (val c = TvSettings.parse(text)) {
        is TvSettings.Change.Opacity -> ZmenaTv("pruhlednost", c.percent, "")
        is TvSettings.Change.TextSize -> ZmenaTv("velikost", c.sp, "")     // 0 = podle velikosti titulků ve hře
        is TvSettings.Change.Position -> TvSettings.POSITIONS.entries.firstOrNull { it.value == c.position }?.let { ZmenaTv("poloha", 0, it.key) }
        is TvSettings.Change.Original -> ZmenaTv("original", if (c.show) 1 else 0, "")
        is TvSettings.Change.Pad -> ZmenaTv("okraj", c.pad, "")
        is TvSettings.Change.Names -> ZmenaTv("jmena", if (c.colored) 1 else 0, "")
        is TvSettings.Change.OrigSize -> ZmenaTv("velikostOrig", c.sp, "")
        is TvSettings.Change.TextColor -> ZmenaTv("barvaPisma", c.index, "")
        null -> null
    }

    /**
     * Pole `vzhled` zprávy `ukaz`: oblast čtení iPhonu = spodní třetina obrazu; [titulek] = kde byl anglický titulek
     * (pro „přes titulky“ / „těsně nad“), [original] = anglický text, jen se zapnutým originálem.
     */
    fun vzhled(pruhlednost: Int, velikost: Int, poloha: String, okraj: Int, barva: Int, velikostOrig: Int,
               titulek: SlozenyTitulek?, original: String?): String {
        val layout = ScreenLayout(read = Zone(0f, titulek?.cteniNahore ?: (2f / 3f), 1f, 1f)).withPosition(poloha(poloha))
        // podle hry: písmo jako anglický titulek (výška obrazu TV 1080), dokud ji neznáme, záložní velikost
        val podleHry = if (velikost <= 0) drzakVelikosti.next(MatchSize.textPx(titulek?.vyskaPisma ?: 0f, TvLook.SCREEN_H)) else 0
        val px = TvLook.textPx(if (velikost > 0) velikost else VELIKOST, podleHry)
        val orig = if (velikostOrig > 0) kotlin.math.round(TvLook.textPx(velikostOrig, 0) * 100f / px).toInt() else 62
        return TvLook.json(layout, pruhlednost, px, BARVY[barva.coerceIn(0, BARVY.size - 1)], false,
            titulek?.nahore ?: -1f, titulek?.dole ?: -1f, titulek?.vlevo ?: -1f, titulek?.vpravo ?: -1f,
            original, okraj, origPercent = orig)
    }
}

/**
 * Barvy jmen mluvčích pro TV (pole `casti` zprávy `ukaz`, jako TvSender.partsJson na Androidu): každá postava
 * svou barvu po celou dobu ([SpeakerColors]), postavy z profilu hry barvy jako ve hře ([GameProfile.colorsByKey]).
 * Jedna instance na hru – [hraId] prázdné = univerzální profil.
 */
class BarvyJmen(val hraId: String) {
    private val barvy = SpeakerColors(GameProfiles.of(hraId.ifEmpty { null }).colorsByKey)
    private val pokyny = GameProfiles.of(hraId.ifEmpty { null }).prompts

    /** Řádky pruhu jako JSON pole; [barevne] = false → jména bez barvy (volba „Jména barevně“ vypnutá). */
    fun casti(text: String, barevne: Boolean): String {
        val segs = TextLogic.segments(text).let { if (pokyny) TextLogic.markPrompt(it) else it }
        // naučená barva jména z obrazu má přednost před profilem (jako takeNameColor → learnColor na Androidu)
        if (barevne) segs.mapNotNull { it.speaker }.forEach { n -> NameColor.learned(n)?.let { c -> barvy.learn(n, c) } }
        val colors = if (barevne) barvy.colorsFor(segs) else emptyMap()
        return segs.joinToString(",", "[", "]") { s ->
            when {
                s.choice -> "{\"volba\":true,\"text\":${TvSender.json(s.body)}}"
                s.prompt -> "{\"pokyn\":true,\"text\":${TvSender.json(s.body)}}"
                s.speaker != null -> "{\"jmeno\":${TvSender.json(s.speaker!!)}" +
                    (colors[s.speaker]?.let { ",\"barva\":\"${SpeakerColors.hex(it)}\"" } ?: "") +
                    ",\"text\":${TvSender.json(s.body)}}"
                else -> "{\"text\":${TvSender.json(s.body)}}"
            }
        }
    }
}

/**
 * Vlastní slovník hráče (Titulky → Vlastní slovník, jako na Androidu): „anglicky = překlad“ pro každý jazyk překladu zvlášť,
 * uložený ve Swiftu jako jeden text (UserDefaults „dict_<jazyk>“, stejný tvar jako Prefs na Androidu – Glossary.serializeUser).
 * Výraz se přeloží vždy stejně, celá věta (s interpunkcí nebo přes 3 slova) má hotový překlad.
 */
object VlastniSlovnik {
    /** Položky „anglicky<TAB>překlad“ v uloženém pořadí. */
    fun polozky(data: String): List<String> = Glossary.parseUser(data).map { it.key + "\t" + it.value }

    /** Přidá / přepíše položku; prázdný výraz nebo překlad = beze změny. */
    fun pridat(data: String, anglicky: String, preklad: String): String {
        val en = anglicky.trim(); val tr = preklad.trim()
        if (en.isEmpty() || tr.isEmpty()) return data
        val m = Glossary.parseUser(data)
        // Kotlin pro iPhone nedovolí remove(null) – na JVM by to prošlo (java.util.LinkedHashMap)
        m.keys.firstOrNull { it.equals(en, ignoreCase = true) }?.let { m.remove(it) }
        m[en] = tr
        return Glossary.serializeUser(m)
    }

    fun odebrat(data: String, anglicky: String): String {
        val m = Glossary.parseUser(data)
        m.remove(anglicky)
        return Glossary.serializeUser(m)
    }
}

/** Změna vzhledu z TV: [klic] z [VzhledTv.KLICE], [cislo] číselná hodnota (ano/ne = 1/0), [text] jen u polohy. */
class ZmenaTv(val klic: String, val cislo: Int, val text: String)

/**
 * Jedna instance na pás čtení – ať se ve Swiftu nemusí pracovat s Kotlin sealed class [SubtitleTracker.Action]
 * (stejná třída jako core/SubtitleTracker.kt na Androidu, jen bez otisku obrazu [core.FrameSignature] – ten
 * iPhone zatím nepočítá). Volat [precti] po každém přečtení řádku z obrazu.
 */
class Titulkovac {
    // fastComplete = true: obraz z PS5 je čistý (žádná kamera na TV), titulek se ukáže hned po prvním přečtení
    // – stejně jako TranslatorService.kt na Androidu (SubtitleTracker(hideAfterEmpty = 3, fastComplete = true)).
    // věta z hotových překladů (načtený soubor) se ukáže po prvním čtení i zdánlivě zkomolená (jako na Androidu od 1.4.x)
    private val tracker = SubtitleTracker(hideAfterEmpty = 3, fastComplete = true).apply { known = { ReadyStore.knows(it) } }

    /**
     * null = nic se neděje (titulek beze změny), "" = schovat, jinak text k ukázání. Při Show se hned potvrdí
     * (confirmShown) – iPhone zatím titulek jen ukáže/pošle do TV, žádný async překlad to nemůže zpozdit jako
     * na Androidu (deeplThenShow), takže se nečeká na zvláštní potvrzení zvenčí.
     */
    fun precti(radek: String): String? = when (val a = tracker.onOcr(radek)) {
        is SubtitleTracker.Action.Show -> { tracker.confirmShown(a.text); a.text }
        SubtitleTracker.Action.Hide -> ""
        SubtitleTracker.Action.None -> null
    }

    fun reset() = tracker.reset()
}

/**
 * Seznam her (díl 5, začátek – core/GameListFetch.kt, core/GameProfiles.kt na Androidu). Data her samotná
 * jsou soukromá (hry/… v ReCaption-data) – sem jde jen stažený JSON a to, co z něj GameProfiles umí přečíst
 * (verze, počet her). [get] je obyčejné synchronní GET (Swift si ho udělá přes URLSession se semaforem,
 * stejně jako Android HttpURLConnection na jiném vlákně – GameListFetch.run volá [get] blokujícně, nejvýš 2×).
 */
object GameListBridge {
    /** Verze právě použitého seznamu (0 = jen vestavěný univerzální profil, žádný stažený). */
    fun verze(): Int = GameProfiles.catalog.version

    /** Kolik her seznam zná. */
    fun pocetHer(): Int = GameProfiles.catalog.games.size

    /** Hry v seznamu (bez univerzálního profilu): „id|název“, jako Titulky → Hra na Androidu. */
    fun games(): List<String> = GameProfiles.catalog.games.map { it.id + "|" + it.title }

    /** Výsledek [stahnout]: [text] je k uložení (`hry-profily.json`, jen při skutečné aktualizaci), [detail] do záznamu. */
    class VysledekStazeni(val text: String?, val detail: String)

    /**
     * Stáhne nový seznam, je-li novější než [aktualniVerze] (volá [get] nejvýš 2×, blokujícně). Při úspěchu
     * seznam rovnou nastaví ([GameProfiles.use]); [nactiUlozeny] pak přečte uložený text při příštím spuštění.
     */
    fun stahnout(aktualniVerze: Int, appVerze: Int, get: (String, Int) -> String?): VysledekStazeni {
        val r = GameListFetch.run(aktualniVerze, appVerze, get)
        val aktualizovano = r.outcome == GameListFetch.Outcome.UPDATED
        if (aktualizovano) GameProfiles.use(r.catalog)
        return VysledekStazeni(if (aktualizovano) r.text else null, r.detail)
    }

    /** Načte uložený seznam z minula (App.onCreate na Androidu) – mimo řetězec [stahnout], žádná síť. */
    fun nactiUlozeny(text: String, appVerze: Int) {
        GameListJson.parse(text, appVerze).catalog?.let { GameProfiles.use(it) }
    }

    // ---- hotové překlady (od 1.4.x, core/ReadyLines; jako GameListUpdate na Androidu) ----
    // Swift: soubor `hotove-<hotoveKlic>.txt` vedle `hry-profily.json`; po spuštění a po změně hry nebo jazyka
    // hotoveNacti(uložený text), po stažení seznamu hotoveStahnout(…) a nový text uložit. Bez toho vše jako dřív.

    /** Jméno souboru (bez přípony) pro hru [hraId] a dvojici [zdroj] → [cil]; "" = univerzální profil (nic). */
    fun hotoveKlic(hraId: String, zdroj: String, cil: String): String =
        if (hraId.isEmpty() || hraId == GameProfiles.UNIVERSAL.id) "" else ReadyLines.key(hraId, zdroj, cil)

    /** Je pro hru a jazyky v seznamu her ohlášený soubor, který v paměti není? (→ přečíst uložený, jinak stáhnout) */
    fun hotoveChybi(hraId: String, zdroj: String, cil: String): Boolean =
        hotoveKlic(hraId, zdroj, cil).isNotEmpty() && GameProfiles.catalog.readyFor(hraId, zdroj, cil) != null &&
            ReadyStore.of(hraId, zdroj, cil) == null

    /** Uložený text hotových překladů do paměti (jiné dvojice z paměti pryč); false = neplatný / jiná hra či jazyk. */
    fun hotoveNacti(text: String, hraId: String, zdroj: String, cil: String): Boolean {
        val klic = hotoveKlic(hraId, zdroj, cil)
        for (k in ReadyStore.keys()) if (k != klic) ReadyStore.remove(k)
        if (klic.isEmpty()) return false
        val r = ReadyLines.parse(text, hraId, zdroj, cil) ?: return false
        ReadyStore.put(r)
        return true
    }

    /**
     * Stáhne hotové překlady, jsou-li v seznamu her ohlášené novější než v paměti (volá [get] nejvýš 2×, blokujícně);
     * při úspěchu je rovnou použije. [VysledekStazeni.text] = k uložení do `hotove-<hotoveKlic>.txt`.
     */
    fun hotoveStahnout(hraId: String, zdroj: String, cil: String, get: (String, Int) -> String?): VysledekStazeni {
        if (hotoveKlic(hraId, zdroj, cil).isEmpty()) return VysledekStazeni(null, "hotove zadne")
        val r = GameListFetch.ready(GameProfiles.catalog, hraId, zdroj, cil, ReadyStore.version(hraId, zdroj, cil), get)
        val nove = r.outcome == GameListFetch.Outcome.UPDATED
        if (nove) r.lines?.let { ReadyStore.put(it) }
        return VysledekStazeni(if (nove) r.text else null, r.detail)
    }

    /**
     * Hotový překlad jednoho textu daného [druh]u ([ReadyKind.code], např. „u“ úkol), null = není. S univerzálním profilem
     * ([hraId] "" nebo univerzální) z načteného souboru odhadnuté hry ([ReadyStore.single]). Pro úkol (bez PrekladTitulku).
     */
    fun hotovy(text: String, hraId: String, zdroj: String, cil: String, druh: String): String? {
        val kind = druh.firstOrNull()?.let { ReadyKind.of(it) } ?: return null
        val r = if (hraId.isEmpty() || hraId == GameProfiles.UNIVERSAL.id) ReadyStore.single(zdroj, cil) else ReadyStore.of(hraId, zdroj, cil)
        val t = text.trim()
        return r?.find(t, kind)?.let { TextLogic.finishTranslation(t, it) }
    }

    /** Řádek do záznamu (`PREKLAD|hotovy|…`: kolik textů se vzalo z hotových překladů), "" = žádné načtené. */
    fun hotoveZaznam(hraId: String, zdroj: String, cil: String): String = ReadyStore.of(hraId, zdroj, cil)?.logLine() ?: ""

    /**
     * Řádky přečtené z obrazu bez toho, co podle profilu hry není replika ([GameProfile.screen], jako
     * TextLogic.assemble(screen = …) na Androidu): obrazovka s aspoň dvěma nápisy menu = nic, hlášky hry
     * („MISSION PASSED“) a řádky podle tvaru se vynechají. [hraId] prázdné = univerzální profil (všechny hry).
     */
    /** Zná profil hry pokyny a úkol pod titulky? Podle toho se v Titulkách ukáže volba úkolu. */
    fun maUkol(hraId: String): Boolean = hraId.isNotEmpty() && GameProfiles.of(hraId).prompts

    /**
     * Rada, jak hru nastavit, aby se titulky četly (GameProfile.hint, jako řádek „gamehint“ v Titulkách na Androidu):
     * klíč textu („<klíč>“ popisek, „<klíč>_val“ hodnota, „<klíč>_desc“ vysvětlení); "" = hra radu nemá.
     */
    fun rada(hraId: String): String = if (hraId.isEmpty()) "" else GameProfiles.of(hraId).hint ?: ""

    fun bezHlasek(radky: List<String>, hraId: String): List<String> {
        val screen = GameProfiles.of(hraId.ifEmpty { null }).screen
        if (screen.isMenu(radky)) return emptyList()
        return radky.filterNot { screen.isHud(it) }
    }
}

/**
 * Překlad jednoho titulku přes DeepL se slovníkem hry – stejný postup jako DeeplTranslator.plan / merge na Androidu:
 * titulek po mluvčích ([TextLogic.segments]), krátké repliky a celé věty s pevným překladem se neposílají, jména
 * postav a místa se zabalí do značky, ať je DeepL nepřekládá ([Deepl.source] + [Glossary.prepare]), po překladu
 * tykání ([Natural]) a rod postav ([Glossary.genders]). Síť dělá Swift ([telo] → POST → [hotovo]).
 * Jen angličtina jako jazyk titulků (iPhone zatím jiný neumí).
 */
class PrekladTitulku(text: String, langCode: String, hraId: String, slovnik: String, zdroj: String = "en", mluvci: String = "",
                     /** Druh textu pro hotové překlady ([ReadyKind.code]: „r“ replika, „u“ úkol, „t“ telefon, „i“ tip…); "" = kterýkoli. */
                     druh: String = "") {
    private val druhTextu: ReadyKind? = druh.firstOrNull()?.let { ReadyKind.of(it) }
    /** Mluvčí pro části bez jména v textu (příchozí SMS od kontaktu) – jen pro rod, do výsledku nejde (jako translateSegments). */
    private val mluvciMimo: String? = mluvci.ifBlank { null }
    /** Jazyk titulků ve hře („Překládat z“, core/SourceLang) – anglické úpravy (rychlá slovíčka, tykání, rod…) jen u angličtiny. */
    private val zdrojJazyk = SourceLang.of(zdroj)
    private val en = zdrojJazyk.english
    private val lang: Lang? = Lang.targets.firstOrNull { it.code == langCode }
    // pokyn pod titulkem „Take your shot“) jako samostatná část, jako translateSegments na Androidu
    private val segs = TextLogic.segments(text).let { if (GameProfiles.of(hraId.ifEmpty { null }).prompts) TextLogic.markPrompt(it) else it }
    /** Slovník jako Prefs.glossary na Androidu: jména hry + hotové hlášky + vlastní slovník hráče ([slovnik], přednost). */
    private val glossary: Glossary? = lang?.let { l ->
        val game = GameProfiles.of(hraId.ifEmpty { null })
        val user = Glossary.parseUser(slovnik)
        val sentences = LinkedHashMap(BuiltinPhrases.forLang(l))
        val terms = LinkedHashMap(game.termsFor(l))     // pojmy hry; vlastní slovník je přepíše
        for ((k, v) in user) if (Glossary.isSentence(k)) sentences[k] = v else terms[k] = v
        // hotové překlady hry pro tuto dvojici jazyků (od 1.4.x, načtené přes ReCaptionJadro.hotoveNacti / hotoveStahnout)
        // s univerzálním profilem hotové překlady odhadnuté hry, je-li načtený (Swift: hotoveNacti s id odhadu)
        val ready = if (game.id == GameProfiles.UNIVERSAL.id) ReadyStore.single(zdrojJazyk.code, l.code)
            else ReadyStore.of(game.id, zdrojJazyk.code, l.code)
        Glossary(game.keepNames, terms, sentences, game.cast, user.keys.filterNot { Glossary.isSentence(it) },
            ready = ready, userSentences = user.keys.filter { Glossary.isSentence(it) })
    }
    /** Části s pevným překladem (index části → překlad). */
    private val pevne = HashMap<Int, String>()
    private val index = ArrayList<Int>()
    private val tela = ArrayList<String>()
    private val zdroje = ArrayList<String>()
    /** Text připravený pro offline překladač (jména za značkami [1], [2]…; jako OfflineTranslator na Androidu). */
    private val pripravy = ArrayList<OfflinePrep.Prepared>()

    init {
        if (lang != null) segs.forEachIndexed { i, s ->
            val body = TextLogic.normalizeCase(s.body, en)
            // hotový překlad hry (od 1.4.x) – přednost před rychlými slovíčky, offline i DeepL; rod a tečka v [slozit]
            val hotovy = glossary?.readyLine(body, if (s.prompt) ReadyKind.PROMPT else druhTextu ?: ReadyKind.LINE, s.speaker ?: mluvciMimo)
            if (hotovy != null) {
                pevne[i] = TextLogic.finishTranslation(body, glossary.genders(lang, body, hotovy, s.speaker ?: mluvciMimo, en))
                return@forEachIndexed
            }
            val rychle = if (en) QuickWords.lookup(lang.code, body) else null
            if (rychle != null) { pevne[i] = rychle; return@forEachIndexed }
            // popisky zvuků v závorkách („[laughs]“, jako translateSegments na Androidu): jen popisky se známým překladem
            // ze slovníku hry → pevně a zpátky do závorek; část s textem i popiskem jde překladači celá
            val kusy = Captions.pieces(body)
            if (kusy.any { it.second } && kusy.none { !it.second && it.first.isNotBlank() } &&
                kusy.all { (t, cap) -> !cap || Captions.inner(t).first.let { it.isEmpty() || Captions.word(it, lang) != null } }) {
                pevne[i] = kusy.joinToString(" ") { (t, _) ->
                    val (inner, music) = Captions.inner(t)
                    if (inner.isEmpty()) t else Captions.wrap(TextLogic.finishTranslation(inner, Captions.word(inner, lang) ?: inner), music)
                }
                return@forEachIndexed
            }
            val input = TextLogic.forTranslator(body)
            val veta = glossary?.sentence(input, withReady = false)   // hotový překlad už hledal readyLine výš (s druhem a mluvčím)
            if (veta != null) { pevne[i] = veta; return@forEachIndexed }
            val p = glossary?.prepare(input, en) ?: OfflinePrep.prepare(input, en)
            index += i; tela += body; zdroje += Deepl.source(input, p); pripravy += p
        }
    }

    /** Tělo POST /v2/translate pro cílový jazyk DeepL [target]; null = není co posílat (vše má pevný překlad). */
    fun telo(target: String): String? = if (zdroje.isEmpty()) null else Deepl.requestJson(zdroje, target, zdrojJazyk.deepl)

    /** Dává odpověď DeepL smysl (stejný počet překladů)? Jinak se překládá offline. */
    fun deeplPlatny(json: String?): Boolean = json != null && Deepl.parseTranslations(json, zdroje.size) != null

    /**
     * Hotový titulek: [json] = odpověď DeepL (null = DeepL nepoužit / selhal → části bez pevného překladu zůstanou
     * anglicky, jako dřív). Odpověď s jiným počtem překladů se nebere.
     */
    fun hotovo(json: String?): String = slozit(json?.let { Deepl.parseTranslations(it, zdroje.size) })

    /**
     * Texty pro offline překladač (Apple Translation ve Swiftu), jeden po druhém: u části se jmény napřed se značkami,
     * hned za ním bez nich (záloha, když překladač značky poškodí – OfflinePrep.finish vrátí null). Prázdné = vše
     * má pevný překlad.
     */
    fun offlineTexty(): List<String> = pripravy.flatMap { if (it.names.isEmpty()) listOf(it.plain) else listOf(it.protectedText, it.plain) }

    /** Hotový titulek z překladů [offlineTexty] ve stejném pořadí; "" = ten text se nepřeložil (část zůstane anglicky). */
    fun hotovoOffline(preklady: List<String>): String {
        if (preklady.size != offlineTexty().size) return hotovo(null)
        var j = 0
        val casti = pripravy.map { p ->
            if (p.names.isEmpty()) preklady[j++].ifEmpty { null }
            else {
                val sJmeny = preklady[j++]; val bez = preklady[j++]
                sJmeny.takeIf { it.isNotEmpty() }?.let { OfflinePrep.finish(p, it) } ?: bez.ifEmpty { null }
            }
        }
        return slozit(casti)
    }

    /** Pevné překlady + překlady částí ([preklady] po částech [index]; null část = zůstane anglicky). */
    private fun slozit(preklady: List<String?>?): String {
        val l = lang ?: return TextLogic.joinSegments(segs)
        val out = segs.toMutableList()
        for ((i, p) in pevne) out[i] = out[i].copy(body = p)
        if (preklady != null) index.forEachIndexed { k, i ->
            val preklad = preklady.getOrNull(k) ?: return@forEachIndexed
            val body = tela[k]
            val natural = if (en) Natural.fix(l, body, preklad) else preklad
            val tr = glossary?.genders(l, body, natural, out[i].speaker ?: mluvciMimo, en) ?: natural
            out[i] = out[i].copy(body = TextLogic.finishTranslation(body, tr))
        }
        return TextLogic.joinSegments(out)
    }
}

/**
 * Fronta titulků pro TV (core/ShowQueue jako na Androidu, od 0.97.46): každý titulek je v TV aspoň [minMs] (Nejkratší doba
 * titulku, výchozí 1 s), rychlejší repliky čekají (nejvýš 3, žádná přes 5 s); tentýž titulek přečtený lépe (StableLines.supersedes)
 * nahradí předchozí místo čekání. Po zmizení anglického titulku zůstane překlad ještě „Nechat déle“ ([schovatV]).
 * Hodnota = překlad a originál spojené [SEP]; Swift volá [dalsi] podle [zaKolik].
 */
class FrontaTitulku(minMs: Int) {
    private val q = ShowQueue<String>(minMs.toLong(), replaces = { a, b -> StableLines.supersedes(a.substringAfter(SEP), b.substringAfter(SEP)) })

    fun nastavMin(ms: Int) { q.minMs = ms.toLong() }

    /** Nový přeložený titulek: true = ukázat hned, false = čeká ve frontě (přijde z [dalsi]). */
    fun vloz(preklad: String, original: String, nyni: Long): Boolean = q.submit(preklad + SEP + original, nyni) is ShowQueue.Action.Show

    /** Anglický titulek zmizel – schovat nejdřív v [cas] (ms), až se fronta vyprázdní. */
    fun schovatV(cas: Long) = q.requestHide(cas)

    /** Co teď: „S“ + překlad + SEP + originál = ukázat, „H“ = schovat, null = nic. */
    fun dalsi(nyni: Long): String? = when (val a = q.poll(nyni)) {
        is ShowQueue.Action.Show -> "S" + a.value
        ShowQueue.Action.Hide -> "H"
        ShowQueue.Action.None -> null
    }

    /** Za kolik ms zavolat [dalsi] znovu (-1 = není na co čekat). */
    fun zaKolik(nyni: Long): Long = q.dueIn(nyni)

    fun vymazat() = q.clear()

    companion object { const val SEP = "\u0001" }
}

/** Oddělovač překladu a originálu ve [FrontaTitulku] (objekt kvůli Swiftu – companion tam není vidět jako .shared). */
object FrontaVolby {
    const val SEP = FrontaTitulku.SEP
    /** Nejkratší doba titulku (ms) a výchozí 1 s – Prefs.MIN_SHOW_TIMES na Androidu. */
    val MIN: List<Int> = listOf(0, 500, 1000, 1500, 2000, 3000)
    const val MIN_VYCHOZI = 1000
    /** Nechat déle (ms) a výchozí +1 s – Prefs.HOLD_TIMES. */
    val DELE: List<Int> = listOf(0, 500, 1000, 2000)
    const val DELE_VYCHOZI = 1000
}

/**
 * Stálý překlad téhož titulku (core/RecentLines jako na Androidu od 0.97.83, výchozí zapnuto): replika, která už v TV byla
 * (i jako jiná varianta čtení), dostane tentýž překlad – pruh nepoblikává různými překlady stejné věty. Po částech (mluvčích);
 * když se počet částí originálu a překladu liší, překlad zůstane, jak je.
 */
class StalyPreklad {
    private val pamet = RecentLines()

    fun ustal(original: String, preklad: String, nyni: Long): String {
        val en = TextLogic.segments(original)
        val tr = TextLogic.segments(preklad)
        if (en.isEmpty() || en.size != tr.size) return preklad
        return TextLogic.joinSegments(pamet.stabilize(en, tr, nyni))
    }

    /** Titulek zmizel (konec rozhovoru, když se do 1,5 s nevrátí). */
    fun konec(nyni: Long) = pamet.endConversation(nyni)

    /** Jiný jazyk, hra nebo slovník – zapamatované překlady neplatí. */
    fun vymazat() = pamet.clear()
}

/** Zpomalilo čtení? (core/ReadSlowdown jako sampleReadSpeed na Androidu) – vzorek počtu dekódovaných snímků nejvýš 1× za ~1 s. */
class PomaleCteni {
    private val r = ReadSlowdown()
    /** true = čtení je pomalé (oranžový řádek ve stavu TV). [aktivni] = spojení drží a čte se, [videt] = aplikace je vidět. */
    fun vzorek(nyni: Long, pocet: Long, aktivni: Boolean, videt: Boolean): Boolean = r.sample(nyni, pocet, aktivni, videt)
}

/**
 * Výpadky obrazu z PS5 (jako core/NetTrouble na Androidu od 1.4.2): oranžový řádek „Obraz z PS5 · výpadky obrazu“ na Domů
 * a ve stavu v TV, když obraz za posledních [NetTrouble.WINDOW_MS] vypadl aspoň [NetTrouble.MIN_EVENTS]× (blízké události
 * do [NetTrouble.SAME_MS] jako jedna), nebo když šlo o opakované krátké výpadky (flapping). Zmizí, když za posledních 10 min
 * už nejsou. iPhone pásmo Wi-Fi ani sílu signálu nezjistí (iOS je bez zvláštního oprávnění nedá) a zhasnutý displej na
 * iPhonu výpadky nedělá (aplikace na pozadí nečte) – proto bez příčiny v závorce; co s tím, říká Nápověda (hc7_warn, hc7_net).
 */
class VypadkyObrazu {
    private val casy = ArrayList<Long>()
    private val opakovane = ArrayList<Boolean>()

    /** Výpadek obrazu: data z PS5 přestala chodit, obraz stojí, nebo [flapping] (opakované krátké výpadky). */
    fun vypadek(nyni: Long, flapping: Boolean) {
        val posledni = casy.lastOrNull()
        if (posledni != null && nyni - posledni < NetTrouble.SAME_MS) {
            if (flapping) opakovane[opakovane.size - 1] = true
            return
        }
        casy.add(nyni); opakovane.add(flapping)
        orezat(nyni)
    }

    /** Ukázat upozornění? */
    fun upozornit(nyni: Long): Boolean {
        orezat(nyni)
        return casy.size >= NetTrouble.MIN_EVENTS || opakovane.any { it }
    }

    /** Nové Připojit: zapomenout. */
    fun reset() { casy.clear(); opakovane.clear() }

    private fun orezat(nyni: Long) {
        while (casy.isNotEmpty() && nyni - casy[0] > NetTrouble.WINDOW_MS) { casy.removeAt(0); opakovane.removeAt(0) }
    }
}

/**
 * Barva jména mluvčího z obrazu (askNameColor / takeNameColor na Androidu): které jméno teď přečíst, kde je v řádku
 * a zapsání změřené barvy (NameColor.record – hlasování, naučená barva pak jde do TV přes BarvyJmen).
 */
object BarvyJmenZObrazu {
    private val dotazano = HashMap<String, Long>()

    /** Jméno mluvčího na začátku řádku („NINA: …“), které je v ukázaném titulku [titulek] a má se teď měřit; "" = ne. */
    fun jmenoKMereni(radek: String, titulek: String, nyni: Long): String {
        val name = TextLogic.splitSpeaker(radek).speaker ?: return ""
        if (!titulek.contains(name) || NameColor.settled(name)) return ""
        val key = SpeakerColors.key(name)
        val wait = if (NameColor.learned(name) != null) 15_000L else 3000L
        if (nyni - (dotazano[key] ?: 0L) < wait) return ""
        dotazano[key] = nyni
        return name
    }

    /** Kde je jméno v řádku (odhad podle počtu znaků jako na Androidu bez rámečků slov), bez okrajů; prázdné = moc malé. */
    fun oblast(radek: String, jmeno: String, left: Int, top: Int, right: Int, bottom: Int): List<Int> {
        val frac = (jmeno.length + 1).toFloat() / maxOf(1, radek.length)
        return NameColor.inset(left, top, left + ((right - left) * frac).toInt(), bottom)?.toList() ?: emptyList()
    }

    /** Body YUV jména → barva (NameColor.fromSamples) a zápis do hlasování; vrací naučenou barvu jako #RRGGBB nebo "". */
    fun zapis(jmeno: String, ys: IntArray, us: IntArray, vs: IntArray, n: Int): String {
        NameColor.record(TextLogic.normalizeName(jmeno), NameColor.fromSamples(ys, us, vs, n), 0)
        return NameColor.learned(TextLogic.normalizeName(jmeno))?.let { SpeakerColors.hex(it) } ?: ""
    }
}
