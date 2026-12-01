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
    private val hra: GameProfile,
    private val lang: Lang,
    /** Mřížka jasu posledního snímku (zlomky obrazu, sloupců, řádků) → (šířka, výška, jasy). */
    private val mrizka: (FloatArray, Int, Int) -> Triple<Int, Int, IntArray>?,
    /** Řádky výřezu posledního snímku s natočením a vzorky jasu. */
    private val cti: (FloatArray) -> Pair<List<Pair<MenuLine, IntArray>>, IntArray>?,
    /** Jasový profil výřezu (sledování pohybu telefonu mezi čteními, jako `StreamReader.grayProfile`). */
    private val profil: (FloatArray) -> cz.recaption.core.PhoneMotion.Profile?,
    /** Překlad textu (rod 1. osoby podle mluvčího, když je známý). */
    private val preloz: (String, String?) -> String,
    private val poslat: (String) -> Unit,
    private val log: (String) -> Unit,
    /** Překlad i do pruhu na PC (hraní na PC): řádky a levý horní roh panelu; null = schovat. */
    private val pc: ((List<String>?, FloatArray?) -> Unit)? = null,
) {
    private var posledniPc: ((Float, Float) -> Unit)? = null
    private val open = PhoneOpen()
    /** Telefon této hry z profilu (Ctecka telefon bez něj nezapne). */
    private val oblast = hra.places.phone!!
    private val zona = PhoneZone(hra.phoneSpots, oblast)
    private val polohy = hra.phoneSpots.map { it.box }
    private val tracker = PhoneTracker()
    private var kontrola = 0L
    private var cteno = 0L
    private var otisk: IntArray? = null
    private var videt = false
    private var stav = ""

    // sledování telefonu mezi čteními (Android od 1.00-rc21, `startPhoneFollow`): ~10× za s jasový profil kolem telefonu
    // proti profilu z posledního čtení → posun → [cz.recaption.core.PhoneFollow] (plynule, pohupování panel nehýbe)
    private val follow = cz.recaption.core.PhoneFollow(cz.recaption.core.PhoneFollow.PANEL)
    private var ref: cz.recaption.core.PhoneMotion.Profile? = null
    private var refX = 0f
    private var refY = 0f
    private var zaklad: PhoneRead? = null
    private var posledniZprava: ((Float, Float) -> String)? = null
    private var sledovanoAt = 0L
    private var tvAt = 0L
    private var tvX = 0f
    private var tvY = 0f

    /** Volat často z vlákna čtení: s ukázaným překladem nejvýš 10× za s posune panel za telefonem (do TV nejvýš ~3× za s). */
    fun sleduj(now: Long) {
        if (!videt || now - sledovanoAt < 100) return
        sledovanoAt = now
        val r = ref ?: return
        val cur = profil(r.box) ?: return
        val sh = cz.recaption.core.PhoneMotion.shift(r, cur)
        // velký skok profilu = jiný obsah (rolování), ne pohyb – počká na čtení
        if (sh != null && kotlin.math.abs(sh.first) < 0.08f && kotlin.math.abs(sh.second) < 0.08f) follow.target(refX + sh.first, refY + sh.second)
        if (!follow.step()) return
        val far = maxOf(kotlin.math.abs(follow.x - tvX), kotlin.math.abs(follow.y - tvY))
        if ((far >= 0.004f || (far >= 0.001f && now - tvAt >= 1000)) && now - tvAt >= 300) {
            tvAt = now; tvX = follow.x; tvY = follow.y
            posledniZprava?.let { poslat(it(follow.x, follow.y)) }
            posledniPc?.invoke(follow.x, follow.y)
        }
    }

    private fun profilKolem(read: PhoneRead) =
        if (read.card) null else profil(cz.recaption.core.PhoneMotion.area(floatArrayOf(read.left, read.top, read.right, read.bottom)))

    private fun stav(s: String) { if (s != stav) { stav = s; log(s) } }

    /** Telefon pryč (menu hry, konec čtení): schovat. */
    fun schovej() {
        if (videt) { videt = false; poslat(TvSender.PHONE_HIDE); pc?.invoke(null, null) }
        tracker.update(emptyList())
        otisk = null
        ref = null; zaklad = null; posledniZprava = null; follow.reset()
    }

    fun tik(now: Long) {
        if (now - kontrola < (if (videt) 600 else 1000)) return
        kontrola = now
        val G = PhoneGate
        // rozměr snímku z malé mřížky (pomocník ho vrací s každou mřížkou)
        val (fw, fh, _) = mrizka(floatArrayOf(0f, 0f, 0.01f, 0.01f), 1, 1) ?: return
        val (iconBox, n) = G.iconBox(fw, fh, hra.places.corner ?: return)
        val icon = mrizka(iconBox, n, n)?.let { G.icon(it.third, n) } ?: return
        val quad = if (!icon) null else mrizka(zona.wide, G.COLS, G.ROWS)?.let { G.quad(it.third, fw, fh, oblast, polohy) }
        val zaloha = polohy.takeIf { it.isNotEmpty() }?.let { s -> floatArrayOf(s.minOf { it[0] }, s.minOf { it[1] }, s.maxOf { it[2] }, s.maxOf { it[3] }) }
        if (open.update(icon, quad, false, zaloha)) stav("PHONEP|brana|" + (if (open.open) "otevreny" else "zavreny|" + open.reason))
        val box = open.box
        if (!open.open || box == null) {
            if (videt || tracker.waiting) { schovej(); stav("PHONEP|off|brana") }
            return
        }
        val zone = zona.next(now, G.zone(box, oblast))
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
        val read0: PhoneRead? = S.read(vlastni, fw, fh, oblast, { l -> S.whiteCard(vzorky[l] ?: IntArray(0)) }) { l -> S.darkText(vzorky[l] ?: IntArray(0)) }
            ?: PhoneCard.read(vlastni, fw, fh) { l -> PhoneCard.light(vzorky[l] ?: IntArray(0)) }
        zona.found(read0?.let { floatArrayOf(it.left, it.top, it.right, it.bottom) }, System.currentTimeMillis())
        val (odstavce, zmena) = tracker.update(read0?.paragraphs ?: emptyList())
        if (!zmena) {
            // stejný obsah, telefon se jen pohnul: překlad se posune (bez nového překladu) a profil pro sledování se obnoví
            val z = zaklad
            if (read0 != null && z != null && videt && !read0.card && !z.card) {
                val (dx, dy) = cz.recaption.core.PhoneMotion.delta(z, read0)
                profilKolem(read0)?.let { p -> ref = p; refX = dx; refY = dy }
                follow.target(dx, dy)
            }
            return
        }
        val read = read0
        if (odstavce.isEmpty() || read == null) {
            if (videt) { videt = false; poslat(TvSender.PHONE_HIDE); pc?.invoke(null, null); stav("PHONEP|off") }
            return
        }
        val texty = if (read.card) odstavce.map { karta(it) } else read.paragraphs.mapIndexed { i, p -> odstavec(read, i, p) }
        val nadpis = if (read.card) read.title?.let { karta(it) } else read.title
        val seznam = !read.card && read.names.count { it != null } >= PhoneScreen.LIST_MIN
        // telefon jako ve hře: panel velký jako displej, zprávy ve výšce jako v telefonu (výchozí u GTA VI)
        val display = open.box ?: S.displayOf(read)
        val panel = S.shapePanel(read, display, oblast)
        val nechat = texty.indices.filter { i -> read.sides.getOrElse(i) { 's' } != 'c' && texty[i].isNotBlank() }
        val zpravy = nechat.map { i -> texty[i] to (if (seznam || read.card) 's' else read.sides.getOrElse(i) { 's' }) }
        val ys = nechat.map { i -> S.shapeY(read.boxes.getOrNull(i), display) }
        val jmena = nechat.map { i -> if (seznam) read.names.getOrNull(i) else null }
        if (zpravy.isEmpty()) { if (videt) { videt = false; poslat(TvSender.PHONE_HIDE) }; return }
        videt = true
        val barvy = intArrayOf(if (hra.phoneOwn != 0) hra.phoneOwn else PhoneScreen.OWN_COLOR, if (hra.phoneIn != 0) hra.phoneIn else PhoneScreen.IN_COLOR)
        val zprava = { dx: Float, dy: Float ->
            TvSender.phoneMessage(nadpis, zpravy, floatArrayOf(panel[0] + dx, panel[1] + dy, panel[2] + dx, panel[3] + dy),
                Math.round(0.021f * TvLook.SCREEN_H), GameMenu.SETTINGS_BG, emptyList(), false, barvy, true, ys, jmena)
        }
        // nový obsah na novém místě: posun od začátku (překlad se položí přesně na telefon)
        follow.reset(); tvX = 0f; tvY = 0f
        zaklad = read; ref = profilKolem(read); refX = 0f; refY = 0f
        posledniZprava = zprava
        poslat(zprava(0f, 0f))
        // na PC jako text v panelu vedle telefonu: nadpis, zprávy (vlastní se značkou »)
        pc?.let { f ->
            val radky = listOfNotNull(nadpis) + zpravy.map { (t, s) -> (if (s == 'p') "» " else "") + t }
            posledniPc = { dx, dy -> f(radky, floatArrayOf(panel[0] + dx, panel[1] + dy)) }
            posledniPc?.invoke(0f, 0f)
        }
        stav("PHONEP|show|odstavcu=${odstavce.size}")
        log("PHONEP|tr|" + read.paragraphs.indices.joinToString(" ¦ ") { i -> read.paragraphs[i].take(90) + " → " + texty.getOrElse(i) { "" }.take(90) }.take(900))
    }

    private fun karta(t: String): String = t.split(PhoneCard.SEP).joinToString(PhoneCard.SEP) { part ->
        PhoneCard.fixed(part, lang, hra.cornerSpec) ?: preloz(part, null)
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
