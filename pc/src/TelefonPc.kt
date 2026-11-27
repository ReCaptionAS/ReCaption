package cz.recaption.pc

import cz.recaption.core.GameMenu
import cz.recaption.core.GameProfile
import cz.recaption.core.Lang
import cz.recaption.core.MenuLine
import cz.recaption.core.PhoneCard
import cz.recaption.core.PhoneGate
import cz.recaption.core.PhoneOpen
import cz.recaption.core.PhoneRead
import cz.recaption.core.PhoneScreen
import cz.recaption.core.PhoneTracker
import cz.recaption.core.PhoneZone
import cz.recaption.core.TvLook
import cz.recaption.core.TvSender

/**
 * Překlad telefonu ve hře (GTA VI) na PC – postup jako `TranslatorService.startPhone` / `checkPhone` na Androidu, jen bez
 * sledování pohybu telefonu mezi čteními a bez obrázků v bublinách:
 *  1. brána „telefon je otevřený“ ([PhoneGate]: kroužek ovládání vpravo dole + světlý displej v poloze z profilu),
 *  2. čtení jen výřezu kolem telefonu ([PhoneZone]), otisk beze změny = nečte se,
 *  3. [PhoneScreen.read] (zprávy, seznam, příspěvek) / [PhoneCard] (karta upozornění) → [PhoneTracker] (potvrzení druhým čtením),
 *  4. překlad odstavců a panel do TV (`TvSender.phoneMessage`, telefon jako ve hře – panel velký jako displej).
 * Volá se z vlákna čtení ([Ctecka]) – pomocník `cteni.py` je jen jeden, takže vše po sobě.
 */
internal class TelefonPc(
    private val profil: GameProfile,
    private val lang: Lang,
    /** Mřížka jasu posledního snímku (zlomky obrazu, sloupců, řádků) → (šířka, výška, jasy). */
    private val mrizka: (FloatArray, Int, Int) -> Triple<Int, Int, IntArray>?,
    /** Řádky výřezu posledního snímku s natočením a vzorky jasu. */
    private val cti: (FloatArray) -> Pair<List<Pair<MenuLine, IntArray>>, IntArray>?,
    /** Překlad textu (rod 1. osoby podle mluvčího, když je známý). */
    private val preloz: (String, String?) -> String,
    private val poslat: (String) -> Unit,
    private val log: (String) -> Unit,
) {
    private val open = PhoneOpen()
    private val zona = PhoneZone(profil.phoneSpots)
    private val polohy = profil.phoneSpots.map { it.box }
    private val tracker = PhoneTracker()
    private var kontrola = 0L
    private var cteno = 0L
    private var otisk: IntArray? = null
    private var videt = false
    private var stav = ""

    private fun stav(s: String) { if (s != stav) { stav = s; log(s) } }

    /** Telefon pryč (menu hry, konec čtení): schovat. */
    fun schovej() {
        if (videt) { videt = false; poslat(TvSender.PHONE_HIDE) }
        tracker.update(emptyList())
        otisk = null
    }

    fun tik(now: Long) {
        if (now - kontrola < (if (videt) 600 else 1000)) return
        kontrola = now
        val G = PhoneGate
        // rozměr snímku z malé mřížky (pomocník ho vrací s každou mřížkou)
        val (fw, fh, _) = mrizka(floatArrayOf(0f, 0f, 0.01f, 0.01f), 1, 1) ?: return
        val (iconBox, n) = G.iconBox(fw, fh)
        val icon = mrizka(iconBox, n, n)?.let { G.icon(it.third, n) } ?: return
        val quad = if (!icon) null else mrizka(PhoneZone.WIDE, G.COLS, G.ROWS)?.let { G.quad(it.third, fw, fh, polohy) }
        val zaloha = polohy.takeIf { it.isNotEmpty() }?.let { s -> floatArrayOf(s.minOf { it[0] }, s.minOf { it[1] }, s.maxOf { it[2] }, s.maxOf { it[3] }) }
        if (open.update(icon, quad, false, zaloha)) stav("PHONEP|brana|" + (if (open.open) "otevreny" else "zavreny|" + open.reason))
        val box = open.box
        if (!open.open || box == null) {
            if (videt || tracker.waiting) { schovej(); stav("PHONEP|off|brana") }
            return
        }
        val zone = zona.next(now, G.zone(box))
        // otisk výřezu 6 × 6 (jedním dotazem; na Androidu [PhoneGate.grid] – tady řez středem políček)
        val grid = mrizka(zone, 6, 6)?.third ?: return
        val minule = otisk
        otisk = grid
        if (!PhoneScreen.changed(minule, grid) && !tracker.waiting && now - cteno < 3000) return
        cteno = now
        precti(zone)
    }

    private fun precti(zone: FloatArray) {
        val S = PhoneScreen
        val (radky, rozmer) = cti(zone) ?: return
        val fw = rozmer[0]; val fh = rozmer[1]
        val vzorky = HashMap<MenuLine, IntArray>()
        radky.forEach { (l, v) -> vzorky[l] = v }
        val lines = radky.map { it.first }
        val vlastni = lines.filterNot { S.controlHint(it, fw, fh) }
        val read0: PhoneRead? = S.read(vlastni, fw, fh, { l -> S.whiteCard(vzorky[l] ?: IntArray(0)) }) { l -> S.darkText(vzorky[l] ?: IntArray(0)) }
            ?: PhoneCard.read(vlastni, fw, fh) { l -> PhoneCard.light(vzorky[l] ?: IntArray(0)) }
        zona.found(read0?.let { floatArrayOf(it.left, it.top, it.right, it.bottom) }, System.currentTimeMillis())
        val (odstavce, zmena) = tracker.update(read0?.paragraphs ?: emptyList())
        if (!zmena) return
        val read = read0
        if (odstavce.isEmpty() || read == null) {
            if (videt) { videt = false; poslat(TvSender.PHONE_HIDE); stav("PHONEP|off") }
            return
        }
        val texty = if (read.card) odstavce.map { karta(it) } else read.paragraphs.mapIndexed { i, p -> odstavec(read, i, p) }
        val nadpis = if (read.card) read.title?.let { karta(it) } else read.title
        val seznam = !read.card && read.names.count { it != null } >= PhoneScreen.LIST_MIN
        // telefon jako ve hře: panel velký jako displej, zprávy ve výšce jako v telefonu (výchozí u GTA VI)
        val display = open.box ?: S.displayOf(read)
        val panel = S.shapePanel(read, display)
        val nechat = texty.indices.filter { i -> read.sides.getOrElse(i) { 's' } != 'c' && texty[i].isNotBlank() }
        val zpravy = nechat.map { i -> texty[i] to (if (seznam || read.card) 's' else read.sides.getOrElse(i) { 's' }) }
        val ys = nechat.map { i -> S.shapeY(read.boxes.getOrNull(i), display) }
        val jmena = nechat.map { i -> if (seznam) read.names.getOrNull(i) else null }
        if (zpravy.isEmpty()) { if (videt) { videt = false; poslat(TvSender.PHONE_HIDE) }; return }
        videt = true
        poslat(TvSender.phoneMessage(nadpis, zpravy, panel, Math.round(0.021f * TvLook.SCREEN_H), GameMenu.SETTINGS_BG,
            emptyList(), false, intArrayOf(
                if (profil.phoneOwn != 0) profil.phoneOwn else PhoneScreen.OWN_COLOR,
                if (profil.phoneIn != 0) profil.phoneIn else PhoneScreen.IN_COLOR), true, ys, jmena))
        stav("PHONEP|show|odstavcu=${odstavce.size}")
        log("PHONEP|tr|" + read.paragraphs.indices.joinToString(" ¦ ") { i -> read.paragraphs[i].take(90) + " → " + texty.getOrElse(i) { "" }.take(90) }.take(900))
    }

    private fun karta(t: String): String = t.split(PhoneCard.SEP).joinToString(PhoneCard.SEP) { part ->
        PhoneCard.fixed(part, lang, profil.cornerSpec) ?: preloz(part, null)
    }

    /** Odstavec podle druhu – jako `phoneParagraph` na Androidu. */
    private fun odstavec(read: PhoneRead, i: Int, p: String): String {
        val jmeno = read.names.getOrNull(i)
        if (jmeno != null) return if (p.isBlank()) jmeno else jmeno + ": " + preloz(p, null)
        if (p.isBlank()) return p
        if (PhoneScreen.marks(p)) return p.trim()
        if (read.attach.getOrNull(i) == true) return "› " + preloz(p, null)
        if (read.feed) return PhoneScreen.hashtags(p).let { (body, tags) ->
            listOf(if (body.count { it.isLetter() } >= 3) preloz(body, null) else body, tags).filter { it.isNotBlank() }.joinToString(" ")
        }
        return preloz(p, read.title?.takeIf { read.sides.getOrNull(i) == 'l' })
    }
}
