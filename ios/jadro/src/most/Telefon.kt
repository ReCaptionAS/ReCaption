// Překlad telefonu ve hře na iPhonu (jako startPhone / checkPhone na Androidu, první verze 26. 11. 2026): otevřená aplikace
// v telefonu (SMS, seznam konverzací, příspěvky) i karta upozornění na domovské obrazovce → panel s překladem vedle telefonu
// do TV (zpráva telefon, aplikace v TV 1.5.22+). Rozpoznání telefonu a odstavců je společné s Androidem (core/PhoneScreen,
// PhoneCard, PhoneTracker, PhoneZone – výřez kolem telefonu podle profilu hry). Swift dodá řádky z Vision (se sklonem)
// a body jasu každého řádku (PhoneScreen.samples – stejná mřížka 48×10) a přeloží odstavce.
// Zatím ne: překlad přímo přes text v telefonu, panel na volné straně, sledování pohybu telefonu mezi čteními (PhoneFollow),
// barvy bublin a obrázky (bubliny jen s emoji).
package cz.recaption.ios

import cz.recaption.core.GameMenu
import cz.recaption.core.GameOptions
import cz.recaption.core.GameProfiles
import cz.recaption.core.Lang
import cz.recaption.core.MenuLine
import cz.recaption.core.PhoneCard
import cz.recaption.core.PhoneFollow
import cz.recaption.core.PhoneFreeSide
import cz.recaption.core.PhoneLoading
import cz.recaption.core.PhoneMotion
import cz.recaption.core.PhoneRead
import cz.recaption.core.PhoneNotice
import cz.recaption.core.NoticeTracker
import cz.recaption.core.Notice
import cz.recaption.core.PhoneScreen
import cz.recaption.core.PhoneTracker
import cz.recaption.core.PhoneZone
import cz.recaption.core.PhoneGate
import cz.recaption.core.PhoneOpen
import cz.recaption.core.TvSender

/** Řádek z výřezu kolem telefonu: text, rámeček v pixelech celého snímku, sklon (o kolik bodů klesne na bod šířky) a body jasu. */
class RadekTelefonu(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val sklon: Float, val body: IntArray)

object TelefonVolba {
    /** Zná profil hry telefon (u Androidu podle rohu ovládání –? */
    fun maTelefon(hraId: String): Boolean = hraId.isNotEmpty() && GameProfiles.of(hraId).cornerSpec != null &&
        GameProfiles.of(hraId).places.phone != null && GameProfiles.of(hraId).places.corner != null

    /** Výchozí stav volby „Překlad telefonu ve hře“ (vypnuto, u zapnuto – GameOptions.GAME_DEFAULTS). */
    fun vychozi(hraId: String): Boolean = GameOptions.GAME_DEFAULTS[hraId]?.contains(GameOptions.Option.PHONE) == true

    /** Výchozí stav volby „Telefon jako ve hře“ (vypnuto, u GTA VI zapnuto – GameOptions.GAME_DEFAULTS, PHONE_SHAPE). */
    fun vychoziTvar(hraId: String): Boolean = GameOptions.GAME_DEFAULTS[hraId]?.contains(GameOptions.Option.PHONE_SHAPE) == true

    /** Umístění překladu telefonu (objekt kvůli Swiftu): vedle telefonu / přes text / na volné straně. */
    const val VEDLE = TelefonHry.UMISTENI_VEDLE
    const val PRES = TelefonHry.UMISTENI_PRES
    const val VOLNA = TelefonHry.UMISTENI_VOLNA

    /** Schovat panel telefonu v TV. */
    const val SKRYT = "{\"typ\":\"telefon\",\"zpravy\":[]}"
}

class TelefonHry(val hraId: String) {
    private val profil = GameProfiles.of(hraId.ifEmpty { null })
    /** Telefon této hry z profilu; bez něj se telefon nečte. */
    private val oblast = profil.places.phone
    private val spec = profil.cornerSpec?.takeIf { oblast != null }
    private val zona = oblast?.let { PhoneZone(profil.phoneSpots, it) }
    private val tracker = PhoneTracker()
    /** Panel na volné straně obrazu (PhoneFreeSide – strana a výška s hysterezí, jako na Androidu od 1.0.5). */
    private val volnaStrana = PhoneFreeSide()
    /** Konverzace se ještě načítá – „• • •“ pod zprávami (PhoneLoading jako Android od 1.4.3, aplikace v TV 1.6.15). */
    private val nacitani = PhoneLoading()
    private var cteni: PhoneRead? = null
    private var odstavce: List<String> = emptyList()
    /** Obrázky bublin jen s emoji (data:image/jpeg;base64,…) po odstavcích; "" = žádný. */
    private var obrazky: List<String> = emptyList()

    // ---- sledování telefonu mezi čteními (PhoneMotion + PhoneFollow jako startPhoneFollow na Androidu) ----
    /** Čtení, podle kterého je překlad položený (posun se počítá proti němu). */
    private var zaklad: PhoneRead? = null
    private var sledovani = PhoneFollow(PhoneFollow.PANEL)
    /** Jasový profil kolem telefonu z posledního čtení a posun, který k němu patří. */
    private var ref: PhoneMotion.Profile? = null
    private var refX = 0f
    private var refY = 0f
    /** Pro tenhle obdélník chce jádro profil z téhož snímku jako čtení (Swift ho spočítá a vrátí [nastavProfil]). */
    private var chciProfil: FloatArray? = null
    private var cekaX = 0f
    private var cekaY = 0f
    /** Poslední zpráva (pro posunutou zprávu při sledování): jazyk, překlady, umístění. */
    private var posledni: Triple<String, Pair<List<String>, List<String>>, Int>? = null
    private var posunX = 0f
    private var posunY = 0f

    val zapnuto: Boolean get() = spec != null

    /**
     * Telefon jako ve hře (Titulky → Hra, jako Prefs.phoneShape / PHONE_SHAPE na Androidu od 1.4-rc13, u GTA VI výchozí
     * zapnuto): panel vedle telefonu velký jako jeho displej, řádky ve výšce jako v telefonu, seznam konverzací a karta
     * upozornění jako karty se jménem. Jen s umístěním „vedle telefonu“. Swift nastaví před každou zprávou.
     */
    var tvar: Boolean = false
    /** Je v TV panel telefonu? */
    var ukazany: Boolean = false
        private set

    /** Kde číst: výřez kolem telefonu (zlomky obrazu vlevo, nahoře, vpravo, dole), jinak široká oblast; s otevřenou branou kolem displeje. */
    fun oblast(nyni: Long): List<Float> {
        val z = zona ?: return emptyList()
        val a = oblast ?: return emptyList()
        return z.next(nyni, brana.box?.let { PhoneGate.zone(it, a) }).toList()
    }

    // ---- brána „telefon je otevřený“ (core/PhoneGate jako startPhone na Androidu od 1.00-rc21): bez otevřeného telefonu
    // se nečte vůbec – při jízdě se jinak jako telefon četly nápisy nad silnicí (dávka CW8G-3SHU) ----
    private val brana = PhoneOpen()

    /** Telefon je podle brány otevřený (čte se). */
    val otevreny: Boolean get() = brana.open

    /** Obdélník ikony tlačítka vpravo dole (zlomky) a velikost mřížky n×n: [vlevo, nahoře, vpravo, dole, n] pro snímek [sirka]×[vyska]. */
    fun branaIkona(sirka: Int, vyska: Int): List<Float> {
        val (b, n) = PhoneGate.iconBox(sirka, vyska, profil.places.corner ?: return emptyList())
        return b.toList() + n.toFloat()
    }

    /** Široký pás pro tvar displeje (zlomky) a mřížka: [vlevo, nahoře, vpravo, dole, sloupců, řádků]. */
    fun branaDisplej(): List<Float> {
        val w = zona?.wide ?: return emptyList()
        return w.toList() + PhoneGate.COLS.toFloat() + PhoneGate.ROWS.toFloat()
    }

    /** Je vpravo dole ikona tlačítka v kroužku (ovládání telefonu)? [mrizka] = jas n×n z [branaIkona] (PhoneGate.sample). */
    fun ikona(mrizka: IntArray, n: Int): Boolean = PhoneGate.icon(mrizka, n)

    /**
     * Nová kontrola brány: [ikona] z [ikona], [displej] = mřížka z [branaDisplej] (prázdná = neměřeno – bez ikony se neměří),
     * [roh] = menu vpravo dole, je-li zapnuté (ovládání telefonu otevře bránu i bez tvaru displeje; držený předmět
     * „PUT DOWN“ ji zavře). Vrací true, když se stav změnil – popis pro záznam [branaPopis].
     */
    fun branaKontrola(ikona: Boolean, displej: IntArray, sirka: Int, vyska: Int, roh: RohHry?): Boolean {
        val drzi = roh?.drziPredmet == true
        val ic = ikona && !drzi
        val quad = if (!ic || displej.isEmpty()) null else oblast?.let { PhoneGate.quad(displej, sirka, vyska, it, profil.phoneSpots.map { s -> s.box }) }
        val ovladani = ic && quad == null && roh?.ovladaniTelefonu == true
        val spots = profil.phoneSpots
        val zaloha = if (spots.isEmpty()) null else floatArrayOf(spots.minOf { it.box[0] }, spots.minOf { it.box[1] }, spots.maxOf { it.box[2] }, spots.maxOf { it.box[3] })
        val zmena = brana.update(ic, quad, ovladani, zaloha)
        if (zmena) branaPopis = if (brana.open) "otevreny" + (if (quad == null) "|ovladani-telefonu" else "") else "zavreny|" + brana.reason
        return zmena
    }

    /** Stav brány do záznamu (PHONEP|brana|…). */
    var branaPopis: String = ""
        private set

    /** Brána zavřená: ukázaný překlad pryč hned (true = poslat schování do TV). */
    fun zavreno(): Boolean {
        val bylo = ukazany || tracker.waiting
        if (bylo) reset()
        return bylo
    }

    /** Čeká obsah na potvrzující čtení (pak číst hned znovu, jako na Androidu)? */
    val ceka: Boolean get() = tracker.waiting

    /**
     * Přečtené řádky → 0 = beze změny, 1 = nový obsah (přeložit [kPrekladu], poslat [zprava]), 2 = telefon pryč (schovat),
     * 3 = obsah stejný, jen zhasla indikace načítání „• • •“ (poslat [posunutaZprava]).
     */
    fun precti(radky: List<RadekTelefonu>, sirka: Int, vyska: Int, nyni: Long): Int {
        if (spec == null) return 0
        val a = oblast ?: return 0
        val body = HashMap<MenuLine, IntArray>()
        val lines = radky.map { r -> MenuLine(r.text, r.left, r.top, r.right, r.bottom, -1, angle = r.sklon).also { body[it] = r.body } }
        fun g(l: MenuLine) = body[l] ?: IntArray(0)
        val read = PhoneScreen.read(lines, sirka, vyska, a, { l -> PhoneScreen.whiteCard(g(l)) }) { l -> PhoneScreen.darkText(g(l)) }
            ?: PhoneCard.read(lines, sirka, vyska) { l -> PhoneCard.light(g(l)) }
        zona?.found(read?.let { floatArrayOf(it.left, it.top, it.right, it.bottom) }, nyni)
        val r = tracker.update(read?.paragraphs ?: emptyList())
        val base = zaklad
        val nacitaZmena = nacitani.read(r.changed, tracker.waiting, nyni)
        if (!r.changed) {
            // stejný obsah, telefon se jen pohnul: překlad se posune (bez nového překladu) a profil pro sledování se obnoví
            if (read != null && base != null && ukazany && !read.card && !base.card && sleduje()) {
                val (dx, dy) = PhoneMotion.delta(base, read)
                chciProfil = PhoneMotion.area(floatArrayOf(read.left, read.top, read.right, read.bottom)); cekaX = dx; cekaY = dy
                sledovani.target(dx, dy)
            }
            return if (nacitaZmena && ukazany) 3 else 0
        }
        if (r.paragraphs.isEmpty() || read == null) {
            cteni = null; odstavce = emptyList(); zaklad = null; ref = null; chciProfil = null; sledovani.reset()
            nacitani.hidden()
            return if (ukazany) { ukazany = false; 2 } else 0
        }
        // nové místo překladu: dosavadní posun se přepočte, ať nic neskočí (překlad pak dojede plynule)
        if (base != null && ukazany && !base.card && !read.card &&
            (PhoneScreen.panel(base)[0] < base.left) == (PhoneScreen.panel(read)[0] < read.left)) {
            val (dx, dy) = PhoneMotion.delta(base, read)
            sledovani.rebase(-dx, -dy)
        } else sledovani.reset()
        zaklad = read
        ref = null
        chciProfil = if (read.card) null else PhoneMotion.area(floatArrayOf(read.left, read.top, read.right, read.bottom))
        cekaX = 0f; cekaY = 0f
        cteni = read; odstavce = r.paragraphs; obrazky = emptyList()
        // konverzace, do které hra ještě přidává zprávy: „• • •“, dokud se neustálí (seznam, karta a „přes text“ ne – viz zpráva)
        if (read.card || read.names.count { it != null } >= PhoneScreen.LIST_MIN) nacitani.hidden()
        else nacitani.shown(read.title, r.paragraphs.sumOf { it.length }, nyni)
        return 1
    }

    fun reset() {
        tracker.reset(); cteni = null; odstavce = emptyList(); ukazany = false; nacitani.hidden()
        zaklad = null; ref = null; chciProfil = null; sledovani.reset(); posledni = null
    }

    // ---- barvy bublin (jako withPhoneColors na Androidu): vlastní zpráva modře vpravo, příchozí bublina vlevo ----

    /** Má smysl měřit barvy? (jen otevřená aplikace, ne karta upozornění ani příspěvek v sociální síti) */
    val chceBarvy: Boolean get() = cteni?.let { !it.card && !it.feed } == true

    /** Rámečky odstavců po čtyřech zlomcích (odstavec bez rámečku = -1, -1, -1, -1). */
    fun ramecky(): List<Float> = cteni?.boxes?.flatMap { it?.take(4) ?: listOf(-1f, -1f, -1f, -1f) } ?: emptyList()

    /** Strany odstavců („l“ příchozí, „p“ vlastní, „s“ jiný, „c“ čára) jako řetězec po znacích. */
    fun strany(): String = cteni?.sides?.joinToString("") ?: ""

    /** Telefon: vlevo, nahoře, vpravo, dole (zlomky) a výška řádku písma. */
    fun telefonBox(): List<Float> = cteni?.let { listOf(it.left, it.top, it.right, it.bottom, it.lineH) } ?: emptyList()

    /** Modrost bodů ARGB jednoho odstavce (PhoneScreen.blueness); -1 = nevíme. */
    fun modrost(argb: IntArray): Int = PhoneScreen.blueness(argb) ?: -1

    /** Práh modré u řádků sloupce telefonu (PhoneScreen.BLUE). */
    val prahModre: Int get() = PhoneScreen.BLUE

    /**
     * Barvy do čtení: [modre] modrost odstavců (-1 = nevíme), [zdvih] okraj příchozí bubliny proti pozadí (medián, Int.MIN_VALUE =
     * nevíme), řádky sloupce telefonu ([ry] výška, [podil] modrých bodů, [od]–[po] kde) → PhoneScreen.withBubbleColors / withBlankBubbles.
     */
    fun obarvi(modre: List<Int>, zdvih: Int, ry: List<Float>, podil: List<Float>, od: List<Float>, po: List<Float>) {
        val r = cteni ?: return
        if (r.card || r.feed) return
        val c = PhoneScreen.withBubbleColors(r, modre.map { if (it < 0) null else it }, if (zdvih == Int.MIN_VALUE) null else zdvih)
        val rows = ry.indices.map { PhoneScreen.BlueRow(ry[it], podil.getOrElse(it) { 0f }, od.getOrElse(it) { 0f }, po.getOrElse(it) { 0f }) }
        cteni = PhoneScreen.withBlankBubbles(c, rows)
    }

    /**
     * Bubliny bez textu (jen emoji, PhoneScreen.withBlankBubbles po [obarvi]): kde je vyříznout ze snímku – po čtyřech zlomcích
     * za každý odstavec, ostatní -1, -1, -1, -1. Swift je vyřízne jako malé JPEG a vrátí [nastavObrazky] (jako TvPhoneImages).
     */
    fun obrazkyKVyrezu(): List<Float> {
        val r = cteni ?: return emptyList()
        return r.paragraphs.indices.flatMap { i ->
            val b = r.images.getOrNull(i)
            if (b != null && b.size >= 4 && r.paragraphs[i].isBlank() && r.sides.getOrElse(i) { 's' } != 'c') b.take(4) else listOf(-1f, -1f, -1f, -1f)
        }
    }

    /** Vyříznuté obrázky k [obrazkyKVyrezu] (data:image/jpeg;base64,…; "" = žádný). */
    fun nastavObrazky(uri: List<String>) { obrazky = uri }

    /** Sleduje se pohyb? Ne u panelu na volné straně (jako Android – jen dojede při přesunu) a u karty upozornění. */
    private fun sleduje() = posledni?.third != UMISTENI_VOLNA

    /** Obdélník (zlomky po čtyřech), pro který chce jádro jasový profil z právě přečteného snímku; prázdné = nic. */
    fun profilOblast(): List<Float> = chciProfil?.toList() ?: emptyList()

    /** Jasový profil ([sloupce] a [radky] – průměrný jas jako PhoneMotion.profile) pro [profilOblast]. */
    fun nastavProfil(sloupce: List<Int>, radky: List<Int>) {
        val box = chciProfil ?: return
        chciProfil = null
        if (sloupce.isEmpty() || radky.isEmpty()) return
        ref = PhoneMotion.Profile(box, sloupce.toIntArray(), radky.toIntArray())
        refX = cekaX; refY = cekaY
    }

    /** Kde měřit profil při sledování (~10× za s); prázdné = nesleduje se. */
    fun sledovaniOblast(): List<Float> = if (ukazany && sleduje()) ref?.box?.toList() ?: emptyList() else emptyList()

    /**
     * Krok sledování: profil [sloupce] / [radky] teď proti profilu z čtení → posun (velký skok = jiný obsah, počká na čtení)
     * → PhoneFollow (plynule, s mrtvým pásmem). true = překlad se posunul → poslat [posunutaZprava].
     */
    fun krok(sloupce: List<Int>, radky: List<Int>): Boolean {
        val r = ref ?: return false
        if (sloupce.size == r.cols.size && radky.size == r.rows.size) {
            val sh = PhoneMotion.shift(r, PhoneMotion.Profile(r.box, sloupce.toIntArray(), radky.toIntArray()))
            if (sh != null && kotlin.math.abs(sh.first) < 0.08f && kotlin.math.abs(sh.second) < 0.08f) sledovani.target(refX + sh.first, refY + sh.second)
        }
        return sledovani.step()
    }

    /** Poslední zpráva telefonu posunutá o aktuální posun sledování ("" = není co posunout). */
    fun posunutaZprava(): String {
        val p = posledni ?: return ""
        if (!ukazany) return ""
        posunX = sledovani.x; posunY = sledovani.y
        return zpravaUmisteni(p.first, p.second.first, p.second.second, p.third)
    }

    /** Obdélník posunutý o posun sledování. */
    private fun pos(b: FloatArray): List<Float> = listOf(b[0] + posunX, b[1] + posunY, b[2] + posunX, b[3] + posunY)

    companion object {
        const val UMISTENI_VEDLE = 0
        const val UMISTENI_PRES = 1
        const val UMISTENI_VOLNA = 2
    }

    private fun lang(kod: String) = Lang.targets.firstOrNull { it.code == kod }

    /** Mluvčí pro rod u textu [text] z [kPrekladu]: příchozí zprávy (bublina vlevo) píše kontakt z nadpisu, jinak "". */
    fun mluvci(text: String): String {
        val r = cteni ?: return ""
        if (r.card || r.feed) return ""
        val i = r.paragraphs.indexOf(text)
        return if (i >= 0 && r.sides.getOrNull(i) == 'l') r.title ?: "" else ""
    }

    /** Texty k překladu (offline): odstavce podle druhu (jméno kontaktu, hashtagy a „??“ zůstávají), u karty i nadpis. */
    fun kPrekladu(langCode: String): List<String> {
        val read = cteni ?: return emptyList()
        val l = lang(langCode)
        val out = LinkedHashSet<String>()
        if (read.card) {
            (odstavce + listOfNotNull(read.title)).forEach { t ->
                t.split(PhoneCard.SEP).forEach { part -> if (l == null || PhoneCard.fixed(part, l, spec) == null) out.add(part) }
            }
            return out.toList()
        }
        read.paragraphs.forEachIndexed { i, p ->
            if (p.isBlank() || PhoneScreen.marks(p)) return@forEachIndexed
            if (read.feed) { val body = PhoneScreen.hashtags(p).first; if (body.count { it.isLetter() } >= 3) out.add(body); return@forEachIndexed }
            out.add(p)
        }
        return out.toList()
    }

    /** Zpráva telefon pro TV: panel vedle telefonu (PhoneScreen.panel), nadpis = kontakt (u karty přeložený), zprávy se stranou. */
    fun zprava(langCode: String, en: List<String>, tr: List<String>): String = zpravaUmisteni(langCode, en, tr, UMISTENI_VEDLE)

    /**
     * Totéž s umístěním (Titulky → Hra „Překlad telefonu · umístění“ jako na Androidu): [UMISTENI_VEDLE] panel vedle telefonu,
     * [UMISTENI_PRES] každý odstavec přes svůj text v telefonu, [UMISTENI_VOLNA] panel na opačné polovině obrazu ve výšce telefonu.
     * Seznam konverzací jde vždy náhled po náhledu ve výšce svého řádku (vedle telefonu).
     */
    fun zpravaUmisteni(langCode: String, en: List<String>, tr: List<String>, umisteni: Int): String {
        if (posledni?.second?.first !== en) { posunX = sledovani.x; posunY = sledovani.y }
        posledni = Triple(langCode, en to tr, umisteni)
        val read = cteni ?: return TelefonVolba.SKRYT
        val l = lang(langCode)
        val m = en.indices.associate { en[it] to tr.getOrElse(it) { "" } }
        fun p(x: String): String = m[x]?.takeIf { it.isNotBlank() } ?: x
        fun karta(t: String) = t.split(PhoneCard.SEP).joinToString(PhoneCard.SEP) { part -> l?.let { PhoneCard.fixed(part, it, spec) } ?: p(part) }
        val texts: List<String>
        val title: String?
        if (read.card) {
            texts = odstavce.map { karta(it) }
            title = read.title?.let { karta(it) }
        } else {
            title = read.title
            texts = read.paragraphs.mapIndexed { i, x ->
                val name = read.names.getOrNull(i)
                when {
                    name != null -> if (x.isBlank()) name else name + ": " + p(x)
                    x.isBlank() -> x
                    PhoneScreen.marks(x) -> x.trim()
                    read.attach.getOrNull(i) == true -> "› " + p(x)
                    read.feed -> PhoneScreen.hashtags(x).let { (body, tags) ->
                        listOf(if (body.count { it.isLetter() } >= 3) p(body) else body, tags).filter { it.isNotBlank() }.joinToString(" ") }
                    else -> p(x)
                }
            }
        }
        val phone = floatArrayOf(read.left, read.top, read.right, read.bottom)
        val volna = if (umisteni == UMISTENI_VOLNA) volnaStrana.place(phone) else null
        val strana = volna ?: PhoneScreen.panel(read)
        val seznam = !read.card && read.names.count { it != null } >= PhoneScreen.LIST_MIN
        val px = kotlin.math.round((if (read.lineH > 0f) read.lineH else 0.021f) * 1080 * 0.95f).toInt().coerceIn(14, 60)
        val a = oblast
        if (tvar && umisteni == UMISTENI_VEDLE && a != null) return zpravaTvar(read, texts, title, seznam, a)
        if ((umisteni == UMISTENI_PRES && !read.card) || seznam) {
            // přes text v telefonu (každý odstavec na svém místě), nebo náhledy seznamu vedle telefonu ve výšce řádku
            val items = texts.indices.mapNotNull { i ->
                read.boxes.getOrNull(i)?.takeIf { texts[i].isNotBlank() }?.let { b ->
                    texts[i] to (if (umisteni == UMISTENI_PRES && !seznam) b else floatArrayOf(strana[0], b[1], strana[2], b[3]))
                }
            }
            if (items.isEmpty()) { ukazany = false; return TelefonVolba.SKRYT }
            ukazany = true
            val z = items.take(10).joinToString(",") { (t, b) -> "{\"text\":${TvSender.json(t)},\"misto\":[${pos(b).joinToString(",") { f(it) }}]}" }
            return "{\"typ\":\"telefon\",\"rezim\":\"pres\"" + (if (seznam) ",\"vedle\":true" else "") + ",\"pismo\":$px,\"zpravy\":[$z]}"
        }
        fun obr(i: Int) = obrazky.getOrNull(i)?.takeIf { it.startsWith("data:image/jpeg;base64,") }
        val keep = texts.indices.filter { i -> read.sides.getOrElse(i) { 's' } != 'c' && (texts[i].isNotBlank() || obr(i) != null) }
        if (keep.isEmpty()) { ukazany = false; return TelefonVolba.SKRYT }
        val box = strana
        if (box.size < 4) return TelefonVolba.SKRYT
        ukazany = true
        val misto = (if (volna != null) box.take(4) else pos(box)).joinToString(",") { f(it) }
        val z = keep.joinToString(",") { i ->
            val s = read.sides.getOrElse(i) { 's' }
            // bublina jen s emoji: obrázek vyříznutý ze hry (aplikace v TV 1.5.24+; starší prázdnou bublinu vynechá)
            "{\"text\":${TvSender.json(texts[i])},\"strana\":\"${if (s == 'p' || s == 'l') s else 's'}\"" +
                (obr(i)?.takeIf { texts[i].isBlank() }?.let { ",\"obrazek\":\"$it\"" } ?: "") + "}"
        }
        // písmo a pozadí jako SubtitleOverlay.showPhone na Androidu (0,021 výšky, průhledné jako ostatní překlady menu)
        return "{\"typ\":\"telefon\",\"misto\":[$misto],\"pismo\":${kotlin.math.round(0.021f * 1080).toInt().coerceIn(12, 60)}," +
            "\"pozadi\":${GameMenu.SETTINGS_BG.coerceIn(0, 100)}," + (if (volna != null) "\"volna\":true," else "") +
            // „nacita“ (aplikace v TV 1.6.15, jako TvSender.phoneMessage): konverzace se ještě načítá; starší TV pole přeskočí
            (if (nacitani.on) "\"nacita\":true," else "") + (if (title.isNullOrBlank()) "" else "\"nadpis\":${TvSender.json(title)},") + "\"zpravy\":[$z]}"
    }

    /**
     * Zpráva „telefon“ jako ve hře (TvSender.phoneMessage(pevny = true) na Androidu): panel PhoneScreen.shapePanel u displeje
     * (z brány, jinak odhadem z textu), u každé zprávy „y“ = výška v displeji; seznam konverzací a karta upozornění jako
     * karty („k“) se jménem tučně („jmeno“, text dál „Jméno: …“ pro starší TV). Části telefonu (PhoneSections) zatím ne.
     */
    private fun zpravaTvar(read: PhoneRead, texts: List<String>, title: String?, seznam: Boolean, a: cz.recaption.core.PhoneArea): String {
        val display = brana.box ?: PhoneScreen.displayOf(read)
        val side = PhoneScreen.shapePanel(read, display, a)
        fun obr(i: Int) = obrazky.getOrNull(i)?.takeIf { it.startsWith("data:image/jpeg;base64,") }
        val keep = texts.indices.filter { i -> read.sides.getOrElse(i) { 's' } != 'c' && (texts[i].isNotBlank() || obr(i) != null) }
        if (keep.isEmpty()) { ukazany = false; return TelefonVolba.SKRYT }
        ukazany = true
        val z = keep.joinToString(",") { i ->
            val karta = if (read.card) PhoneCard.item(texts[i]) else null
            val t = karta?.second ?: texts[i]
            val s0 = read.sides.getOrElse(i) { 's' }
            val s = if (seznam || read.card) 'k' else if (s0 == 'p' || s0 == 'l') s0 else 's'
            val jmeno = (if (seznam) read.names.getOrNull(i) else karta?.first)?.takeIf { it.isNotBlank() && t.startsWith("$it: ") }
            val y = PhoneScreen.shapeY(read.boxes.getOrNull(i), display)
            "{\"text\":${TvSender.json(t)},\"strana\":\"$s\"" +
                (obr(i)?.takeIf { t.isBlank() }?.let { ",\"obrazek\":\"$it\"" } ?: "") +
                (y?.let { ",\"y\":" + f3(it) } ?: "") +
                (jmeno?.let { ",\"jmeno\":${TvSender.json(it)}" } ?: "") + "}"
        }
        val misto = pos(side).joinToString(",") { f(it) }
        return "{\"typ\":\"telefon\",\"misto\":[$misto],\"pismo\":${kotlin.math.round(0.021f * 1080).toInt().coerceIn(12, 60)}," +
            "\"pozadi\":${GameMenu.SETTINGS_BG.coerceIn(0, 100)},\"pevny\":true," +
            (if (nacitani.on && !read.card && !seznam) "\"nacita\":true," else "") +
            (if (title.isNullOrBlank()) "" else "\"nadpis\":${TvSender.json(title)},") + "\"zpravy\":[$z]}"
    }

    /** Zlomek 0–1 na tři desetinná místa (bez String.format). */
    private fun f3(v: Float): String {
        val x = kotlin.math.round(v.coerceIn(0f, 1f) * 1000f).toInt()
        return (x / 1000).toString() + "." + (x % 1000).toString().padStart(3, '0')
    }

    private fun f(v: Float): String {
        val x = kotlin.math.round(v.coerceIn(0f, 1f) * 10000f).toInt()
        return (x / 10000).toString() + "." + (x % 10000).toString().padStart(4, '0')
    }
}

/**
 * Upozornění vpravo dole bez telefonu v ruce (SMS od kontaktu, upozornění aplikace – checkNotice na Androidu, s volbou
 * Překlad telefonu): výřez z profilu hry (PhoneArea.notice), NoticeTracker, překlad na místě upozornění (zpráva predmety).
 */
class UpozorneniHry {
    private val tracker = NoticeTracker()
    private var n: Notice? = null

    /** Výřez upozornění hry [hraId] z profilu (zlomky vlevo, nahoře, vpravo, dole); prázdné = hra upozornění nemá. */
    fun oblast(hraId: String): List<Float> = GameProfiles.of(hraId.ifEmpty { null }).places.phone?.notice?.array?.toList() ?: emptyList()

    /** Řádky výřezu → 0 = beze změny, 1 = nové upozornění (přeložit [text], poslat [zprava]), 2 = pryč (schovat). */
    fun precti(radky: List<RadekTelefonu>, sirka: Int, vyska: Int, hraId: String): Int {
        val p = GameProfiles.of(hraId.ifEmpty { null }).places
        val a = p.phone ?: return 0
        val lines = radky.map { MenuLine(it.text, it.left, it.top, it.right, it.bottom, -1) }
        val r = tracker.update(PhoneNotice.read(lines, sirka, vyska, a, p.corner))
        if (!r.changed) return 0
        n = r.notice
        return if (r.notice == null) 2 else 1
    }

    /** Text k překladu ("" = nic). */
    val text: String get() = n?.text ?: ""
    /** Odesílatel SMS (jméno se nepřekládá, rod v 1. osobě podle něj); jinak "". */
    val mluvci: String get() = n?.takeIf { it.sms }?.app ?: ""

    /** Zpráva predmety s překladem na místě upozornění (písmo podle řádku jako SubtitleOverlay.showWorld). */
    fun zprava(preklad: String): String {
        val x = n ?: return SKRYT
        if (preklad.isBlank()) return SKRYT
        val lineH = if (x.lineH > 0f) x.lineH else x.bottom - x.top
        val m = listOf(x.left, x.top, x.right, x.bottom).joinToString(",") { f(it) }
        return "{\"typ\":\"predmety\",\"pismo\":${kotlin.math.round(lineH * 0.68f * 1080).toInt().coerceIn(12, 120)},\"pozadi\":85," +
            "\"barva\":\"#FFFFFF\",\"polozky\":[{\"text\":${TvSender.json(preklad)},\"misto\":[$m]}]}"
    }

    private fun f(v: Float): String {
        val q = kotlin.math.round(v.coerceIn(0f, 1f) * 10000f).toInt()
        return (q / 10000).toString() + "." + (q % 10000).toString().padStart(4, '0')
    }

    companion object { const val SKRYT = "{\"typ\":\"predmety\",\"polozky\":[]}" }
}

/** Schovat upozornění v TV (objekt kvůli Swiftu). */
object UpozorneniVolba { const val SKRYT = UpozorneniHry.SKRYT }
