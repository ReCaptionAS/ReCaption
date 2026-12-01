package cz.recaption.core

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64

/** Co zobrazovač dostal od čtecího zařízení ([TvSender]) a má podle toho udělat. */
sealed class DisplayEvent {
    /**
     * `{"typ":"ukaz",…}` – ukázat pruh. [look] viz [TvLook.json] (null = neznámé/chybí), [parts] = řádky pruhu z pole `casti`
     * ([TvSender.partsJson] – jména mluvčích v barvách, volby, pokyny; prázdné = jen [text]), [original] = anglický originál pod
     * překladem (`vzhled.original`) a jeho velikost v % ([originalPercent]), [place] = pevné místo překladu menu hry
     * (`vzhled.misto` u polohy „misto“: vlevo, nahoře, rozestup řádků – zlomky obrazu).
     */
    data class Shown(
        val text: String,
        val look: DisplayLook?,
        val parts: List<DisplayPart> = emptyList(),
        val original: String? = null,
        val originalPercent: Int = 62,
        val place: DisplayPlace? = null,
    ) : DisplayEvent()
    /** `{"typ":"skryj",…}` – schovat pruh. */
    object Hidden : DisplayEvent()
    /** Spojení s telefonem skončilo – schovat i úkol, menu, telefon a ostatní texty hry (pruh schová [Hidden]). */
    object Disconnected : DisplayEvent()
    /** `{"typ":"ukol",…}` – úkol pod titulky; null = schovat. */
    data class Objective(val objective: DisplayObjective?) : DisplayEvent()
    /** `{"typ":"menupopis",…}` – popis volby menu / tip hry; null = schovat. */
    data class MenuDesc(val desc: DisplayMenuDesc?) : DisplayEvent()
    /** `{"typ":"roh",…}` – ovládání vpravo dole; null = schovat. */
    data class Corner(val corner: DisplayCorner?) : DisplayEvent()
    /** `{"typ":"menupolozky",…}` – popisky menu hry na jejich místě; prázdné = schovat. */
    data class MenuLabels(val items: List<DisplayMenuLabel>) : DisplayEvent()
    /** `{"typ":"predmety",…}` – pokyny u předmětů; null = schovat. */
    data class World(val world: DisplayWorld?) : DisplayEvent()
    /** `{"typ":"telefon",…}` – panel telefonu ([panel]) nebo překlad přímo přes text ([over]); obojí null = schovat. */
    data class Phone(val panel: DisplayPhone? = null, val over: DisplayPhoneOver? = null) : DisplayEvent()
}

/** Obdélník ve zlomcích obrazu 0..1 (pole `misto` zpráv z [TvSender]). */
data class DisplayBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** Řádek pruhu z pole `casti` ([TvSender.partsJson]); [color] = ARGB barva jména, null = bez barvy. */
data class DisplayPart(
    val text: String,
    val speaker: String? = null,
    val color: Int? = null,
    val choice: Boolean = false,
    val prompt: Boolean = false,
    val selected: Boolean = false,
)

/** Pevné místo překladu menu hry v pruhu (`vzhled.misto`): levý horní roh a rozestup řádků (0 = bez rozestupu). */
data class DisplayPlace(val left: Float, val top: Float, val step: Float)

/** Kus úkolu: text v barvě ([color], null = výchozí), nebo ikona tlačítka ([button], [ButtonIcons.KNOWN]). */
data class DisplayPiece(val text: String, val color: Int? = null, val button: String? = null)

/** Úkol pod titulky ([TvSender.objectiveMessage]); [box] = kde byl anglický úkol, null = dole uprostřed. */
data class DisplayObjective(
    val text: String,
    val pieces: List<DisplayPiece>,
    val box: DisplayBox?,
    val fontPx: Int,
    val opacityPercent: Int,
    val color: Int,
) {
    /** Střed úkolu (zlomky obrazu) – střed anglického úkolu, bez něj dole uprostřed (`app.js`, `ukolUkaz`). */
    val center: Pair<Float, Float> get() = box?.let { (it.left + it.right) / 2f to (it.top + it.bottom) / 2f } ?: (0.5f to 0.9f)
}

/** Popis volby menu / tip hry ([TvSender.menuDescMessage]). */
data class DisplayMenuDesc(
    val title: String,
    val text: String,
    val box: DisplayBox,
    val fontPx: Int,
    val opacityPercent: Int,
    val color: Int,
    /** Barva podkladu (`podklad`, tipy hry šedomodře); null = černá. */
    val under: Int?,
    /** Nadpis zvlášť nad anglickým nadpisem (`nadpisMisto`); null = nadpis tučně nad popisem. */
    val titleBox: DisplayBox?,
    val titlePx: Int,
    val list: List<String>,
    val listBox: DisplayBox?,
    val listStep: Int,
)

/** Položka ovládání vpravo dole ([TvSender.cornerMessage]); [icons] = ikony tlačítek za textem (nejvýš 2). */
data class DisplayCornerItem(val text: String, val box: DisplayBox, val grey: Boolean, val icons: List<String>)
data class DisplayCorner(val items: List<DisplayCornerItem>, val fontPx: Int, val opacityPercent: Int, val color: Int)

/** Popisek menu hry na jeho místě ([TvSender.menuLabelsMessage]). */
data class DisplayMenuLabel(
    val text: String,
    val box: DisplayBox,
    val fontPx: Int,
    val right: Boolean,
    val opacityPercent: Int,
    val selected: Boolean,
    /** Odstín překladu (`barva`), null = bílá. */
    val color: Int?,
    /** Ikona položky ze hry (`data:image/png;base64,…`). */
    val icon: String?,
    /** Patička: kusy textu, za každým nepovinně ikona tlačítka. */
    val parts: List<DisplayPiece>,
)

data class DisplayWorldItem(val text: String, val box: DisplayBox)
/** Pokyny u předmětů ([TvSender.worldMessage]). */
data class DisplayWorld(val items: List<DisplayWorldItem>, val fontPx: Int, val opacityPercent: Int, val color: Int)

/**
 * Zpráva v panelu telefonu ([TvSender.phoneMessage]). [side]: 'l' příchozí, 'p' vlastní, 's' jiný text, 'k' karta,
 * 'c' čára / obrázek mezi zprávami. [image] = `data:image/jpeg;base64,…` (u 'c' a u bubliny jen s emoji).
 * [y] = výška zprávy v telefonu ve hře 0..1 (jen u [DisplayPhone.fixed]), jinak -1.
 */
data class DisplayPhoneMsg(
    val side: Char,
    val text: String,
    val image: String? = null,
    val y: Float = -1f,
    val name: String? = null,
    val sender: String? = null,
    val kind: String? = null,
    val icon: String? = null,
)

/** Panel telefonu s bublinami ([TvSender.phoneMessage]). */
data class DisplayPhone(
    val title: String,
    val subtitle: String?,
    val section: String,
    val box: DisplayBox,
    val fontPx: Int,
    val opacityPercent: Int,
    val msgs: List<DisplayPhoneMsg>,
    val free: Boolean = false,
    val fixed: Boolean = false,
    val loading: Boolean = false,
    /** Barvy bublin z profilu hry (vlastní, příchozí), null = výchozí. */
    val ownColor: Int? = null,
    val incomingColor: Int? = null,
)

data class DisplayPhoneOverItem(val text: String, val box: DisplayBox)
/** Překlad telefonu přímo přes text ([TvSender.phoneOverMessage]); [beside] = náhledy vedle telefonu (tmavé pozadí). */
data class DisplayPhoneOver(val items: List<DisplayPhoneOverItem>, val fontPx: Int, val beside: Boolean)

/**
 * Čtení zpráv pro zobrazovač – stejná pravidla jako aplikace v TV LG/Samsung (`app.js`: `ukolUkaz`, `rohUkaz`,
 * `predmetyUkaz`, `menuPolozkyUkaz`, `telefonUkaz`, `popisUkaz`): stejné meze čísel, stejné výchozí hodnoty, stejné
 * kontroly obdélníků a stejné nejvyšší počty. Co app.js přeskočí, přeskočí i zobrazovač.
 */
@Suppress("UNCHECKED_CAST")
internal object DisplayMessages {
    private val HEX = Regex("#[0-9A-Fa-f]{6}")
    private val PHONE_SECTIONS = setOf("domov", "pripominky", "seznam", "konverzace", "sit", "profil", "clanek", "kontakty", "nastaveni")
    private const val JPEG = "data:image/jpeg;base64,"
    private const val PNG = "data:image/png;base64,"

    /** Jako `cislo(x, od, az, vychozi)` v app.js: číslo omezené do meze, jinak výchozí. */
    fun num(v: Any?, lo: Double, hi: Double, def: Double): Double {
        val x = when (v) { is Number -> v.toDouble(); is String -> v.trim().toDoubleOrNull(); else -> null }
        return if (x == null || x.isNaN() || x.isInfinite()) def else x.coerceIn(lo, hi)
    }
    fun int(v: Any?, lo: Int, hi: Int, def: Int): Int = Math.round(num(v, lo.toDouble(), hi.toDouble(), def.toDouble())).toInt()

    /** `#RRGGBB` → neprůhledná ARGB barva; cokoli jiného null (`barvaJmena` v app.js). */
    fun color(v: Any?): Int? = (v as? String)?.takeIf { HEX.matches(it) }?.let { (0xFF shl 24) or it.substring(1).toInt(16) }

    fun str(v: Any?): String = when (v) { null -> ""; is String -> v; is Double -> if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString(); else -> v.toString() }
    fun blank(s: String) = s.isBlank()

    /** Pole `misto` jako čtyři čísla 0..1, neplatné −1 (jako app.js); null = nejde o pole se 4 prvky. */
    fun box(v: Any?): FloatArray? {
        val l = v as? List<*> ?: return null
        if (l.size < 4) return null
        return FloatArray(4) { num(l[it], 0.0, 1.0, -1.0).toFloat() }
    }
    private fun FloatArray.toBox() = DisplayBox(this[0], this[1], this[2], this[3])
    private fun list(v: Any?): List<Any?>? = (v as? List<Any?>)?.takeIf { it.isNotEmpty() }
    private fun obj(v: Any?): Map<String, Any?> = v as? Map<String, Any?> ?: emptyMap()

    fun parts(v: Any?): List<DisplayPart> = (list(v) ?: emptyList()).take(40).map { o ->
        val c = obj(o)
        val t = str(c["text"])
        when {
            c["vybrana"] == true -> DisplayPart(t, selected = true)
            c["pokyn"] == true -> DisplayPart(t, prompt = true)
            c["volba"] == true -> DisplayPart(t, choice = true)
            else -> DisplayPart(t, speaker = (c["jmeno"] as? String)?.takeIf { it.isNotEmpty() }?.take(60), color = color(c["barva"]))
        }
    }

    fun place(look: Map<String, Any?>?): DisplayPlace? {
        if (look?.get("poloha") != "misto") return null
        val m = look["misto"] as? List<*> ?: return null
        if (m.size < 2) return null
        return DisplayPlace(num(m[0], 0.0, 1.0, 0.3).toFloat(), num(m[1], 0.0, 1.0, 0.2).toFloat(),
            if (m.size >= 3) num(m[2], 0.0, 0.2, 0.0).toFloat() else 0f)
    }

    const val OBJECTIVE_MAX = 300
    fun objective(z: Map<String, Any?>): DisplayObjective? {
        val text = str(z["text"]).take(OBJECTIVE_MAX)
        if (blank(text)) return null
        val pieces = ArrayList<DisplayPiece>()
        list(z["casti"])?.let { casti ->
            var left = OBJECTIVE_MAX
            for (o in casti.take(40)) {
                if (left <= 0) break
                val c = obj(o)
                val b = c["tlacitko"] as? String
                if (b != null && b in ButtonIcons.KNOWN) { pieces += DisplayPiece("", button = b); continue }
                val t = str(c["text"]).take(left)
                left -= t.length
                pieces += DisplayPiece(t, color(c["barva"]))
            }
        }
        val m = box(z["misto"])?.takeIf { it[0] >= 0 && it[1] >= 0 && it[2] > it[0] && it[3] > it[1] }
        return DisplayObjective(text, pieces, m?.toBox(), int(z["pismo"], 16, 120, 40), int(z["pozadi"], 0, 100, 90), color(z["barva"]) ?: -1)
    }

    const val CORNER_MAX = 8
    fun corner(z: Map<String, Any?>): DisplayCorner? {
        val p = list(z["polozky"]) ?: return null
        val items = ArrayList<DisplayCornerItem>()
        for (o in p) {
            if (items.size >= CORNER_MAX) break
            val c = obj(o)
            val t = str(c["text"])
            val m = box(c["misto"]) ?: continue
            if (blank(t) || m[0] < 0 || m[1] < 0 || m[2] <= 0.55f || m[3] <= m[1] || m[0] > m[2]) continue
            val icons = (c["ikona"] as? String)?.split(' ')?.filter { it in ButtonIcons.KNOWN }?.take(2) ?: emptyList()
            items += DisplayCornerItem(t.take(60), m.toBox(), c["seda"] == true, icons)
        }
        if (items.isEmpty()) return null
        return DisplayCorner(items, int(z["pismo"], 12, 120, 32), int(z["pozadi"], 0, 100, 85), color(z["barva"]) ?: -1)
    }

    const val WORLD_MAX = 3
    fun world(z: Map<String, Any?>): DisplayWorld? {
        val p = list(z["polozky"]) ?: return null
        val items = ArrayList<DisplayWorldItem>()
        for (o in p) {
            if (items.size >= WORLD_MAX) break
            val c = obj(o)
            val t = str(c["text"])
            val m = box(c["misto"]) ?: continue
            if (blank(t) || m[0] < 0 || m[1] < 0 || m[2] < 0 || m[3] <= m[1] || m[0] > m[2] || m[0] >= 0.97f) continue
            items += DisplayWorldItem(t.take(40), m.toBox())
        }
        if (items.isEmpty()) return null
        return DisplayWorld(items, int(z["pismo"], 12, 120, 32), int(z["pozadi"], 0, 100, 85), color(z["barva"]) ?: -1)
    }

    const val MENU_LABELS_MAX = 32
    fun menuLabels(z: Map<String, Any?>): List<DisplayMenuLabel> {
        val p = list(z["polozky"]) ?: return emptyList()
        val items = ArrayList<DisplayMenuLabel>()
        for (o in p) {
            if (items.size >= MENU_LABELS_MAX) break
            val c = obj(o)
            val t = str(c["text"])
            val m = box(c["misto"]) ?: continue
            if (blank(t) || m[0] < 0 || m[1] < 0 || m[2] < 0 || m[3] <= m[1] || m[0] > m[2]) continue
            val selected = c["vybrana"] == true
            val icon = (c["ikona"] as? String)?.takeIf { it.startsWith(PNG) && it.length < 4000 }
            val parts = list(c["casti"])?.take(6)?.map { q ->
                val k = obj(q)
                DisplayPiece(str(k["text"]).take(60), button = (k["tlacitko"] as? String)?.takeIf { it in ButtonIcons.KNOWN })
            } ?: emptyList()
            items += DisplayMenuLabel(t.take(120), m.toBox(), int(c["pismo"], 12, 120, 28), c["zarovnani"] == "r",
                int(c["pozadi"], 0, 100, 0), selected, if (selected) null else color(c["barva"]), icon, parts)
        }
        return items
    }

    const val DESC_MAX = 600
    fun menuDesc(z: Map<String, Any?>): DisplayMenuDesc? {
        val title = str(z["nadpis"]).take(120)
        val text = str(z["text"]).take(DESC_MAX)
        if (blank(text) && blank(title)) return null
        val m = box(z["misto"]) ?: return null
        if (m[0] < 0 || m[1] < 0 || m[2] <= m[0]) return null
        val tb = box(z["nadpisMisto"])?.takeIf { !blank(title) && it[0] >= 0 && it[3] > 0 && it[2] > it[0] }
        val raw = z["seznamMisto"] as? List<*>
        val listBox = if (raw != null && raw.size >= 4) DisplayBox(num(raw[0], 0.0, 1.0, 0.7).toFloat(), num(raw[1], 0.0, 1.0, 0.3).toFloat(),
            num(raw[2], 0.0, 1.0, 0.99).toFloat(), num(raw[3], 0.0, 1.0, 1.0).toFloat()) else null
        val items = if (listBox != null) list(z["seznam"])?.take(16)?.map { str(it).take(60) } ?: emptyList() else emptyList()
        return DisplayMenuDesc(title, text, m.toBox(), int(z["pismo"], 16, 120, 32), int(z["pozadi"], 0, 100, 90),
            color(z["barva"]) ?: -1, color(z["podklad"]), tb?.toBox(), int(z["pismoNadpis"], 16, 140, 40),
            items, listBox?.takeIf { items.isNotEmpty() }, int(z["seznamKrok"], 12, 120, 36))
    }

    const val PHONE_MAX = 12
    const val PHONE_IMAGE_MAX = 70_000
    fun phone(z: Map<String, Any?>): DisplayEvent.Phone {
        val p = list(z["zpravy"])
        if (z["rezim"] == "pres" && p != null) {
            val items = ArrayList<DisplayPhoneOverItem>()
            for (o in p.take(10)) {
                val c = obj(o)
                val m = box(c["misto"]) ?: continue
                if (m[0] < 0 || m[1] < 0 || m[2] <= m[0]) continue
                items += DisplayPhoneOverItem(str(c["text"]).take(400), m.toBox())
            }
            return DisplayEvent.Phone(over = items.takeIf { it.isNotEmpty() }?.let { DisplayPhoneOver(it, int(z["pismo"], 14, 60, 22), z["vedle"] == true) })
        }
        val m = box(z["misto"])
        if (p == null || m == null || m[0] < 0 || m[1] < 0 || m[2] <= m[0] || m[3] <= m[1]) return DisplayEvent.Phone()
        val msgs = ArrayList<DisplayPhoneMsg>()
        for (o in p.drop(maxOf(0, p.size - PHONE_MAX * 3))) {
            val c = obj(o)
            val img = (c["obrazek"] as? String)?.takeIf { it.startsWith(JPEG) && it.length < PHONE_IMAGE_MAX }
            if (c["strana"] == "c") {
                if (msgs.isEmpty()) continue
                msgs += DisplayPhoneMsg('c', "", img)
                continue
            }
            val text = str(c["text"])
            val side = when (c["strana"]) { "p" -> 'p'; "s" -> 's'; "k" -> 'k'; else -> 'l' }
            val y = num(c["y"], 0.0, 1.0, -1.0).toFloat()
            if (blank(text) && side != 's' && img != null) { msgs += DisplayPhoneMsg(side, "", img, y); continue }
            if (blank(text)) continue
            val kind = (c["druh"] as? String)?.takeIf { it in PhoneSections.KINDS }
            val icon = (c["ikona"] as? String)?.takeIf { it in PhoneSections.ICONS }
            val name = (c["jmeno"] as? String)?.takeIf { !blank(it) && text.startsWith("$it: ") }
            val sender = (c["odesilatel"] as? String)?.takeIf { !blank(it) && name == null && text.startsWith("$it: ") }
            msgs += DisplayPhoneMsg(side, text.take(400), y = y, name = name?.take(60), sender = sender?.take(60), kind = kind, icon = icon)
        }
        val shown = if (msgs.size > PHONE_MAX) msgs.subList(msgs.size - PHONE_MAX, msgs.size).toList() else msgs
        if (shown.isEmpty()) return DisplayEvent.Phone()
        val barvy = obj(z["barvy"])
        val title = str(z["nadpis"]).take(40)
        return DisplayEvent.Phone(panel = DisplayPhone(
            title = title,
            subtitle = (z["podnadpis"] as? String)?.takeIf { !blank(it) && !blank(title) }?.take(40),
            section = (z["sekce"] as? String)?.takeIf { it in PHONE_SECTIONS } ?: "",
            box = m.toBox(), fontPx = int(z["pismo"], 12, 60, 28), opacityPercent = int(z["pozadi"], 0, 100, 90), msgs = shown,
            free = z["volna"] == true, fixed = z["pevny"] == true, loading = z["nacita"] == true,
            ownColor = color(barvy["p"]), incomingColor = color(barvy["l"]),
        ))
    }
}

/**
 * Zobrazovač ([TvType.ANDROID_DISPLAY], `android-tv-jako-displej.md`) jako WebSocket klient –
 * stejný protokol jako aplikace v televizi LG/Samsung ([TvSender]), jen psaný v Kotlinu místo
 * JavaScriptu. Připojí se na ruční adresu čtecího zařízení (telefon/box s plnou appkou), pošle
 * ohlášení (`{"typ":"pripojeno","platforma":"recaption",…}`, viz [TvAnnounce.RECAPTION_DISPLAY])
 * a čte zprávy `ukaz`/`skryj` ([TvSender.showMessage] / [TvSender.hideMessage]).
 *
 * Od prosince 2026 (hlášení AHME27A3) ukazuje totéž co aplikace v TV LG/Samsung: pruh s barevnými jmény a volbami, úkol,
 * popis menu a tipy, ovládání vpravo dole, popisky menu, pokyny u předmětů a telefon ([parseMessage]). Zprávy
 * `nastaveni`, `stav`, `podpora` a `zivy` se čtou a zahazují (patří nabídce a Domů aplikace v TV).
 * Bez Androidu, aby šlo vyzkoušet v unit testech (stejně jako [TvSender]).
 */
class DisplayClient(
    /**
     * Adresa telefonu před každým pokusem; [failures] = kolik pokusů po sobě se nepřipojilo (po spojení zase 0).
     * Služba tu při neúspěchu hledá telefon v síti ([DisplayFinder]); null = zatím nikde, zkusí se znovu.
     */
    private val hostFor: (failures: Int) -> String?,
    private val port: Int,
    /** Jméno a verze pro ohlášení [announceMessage] (model zařízení, verze appky). */
    private val model: String,
    private val version: String,
    private val onEvent: (DisplayEvent) -> Unit,
    private val onStatus: (Status) -> Unit = {},
    private val log: (String) -> Unit = {},
    /** Bez zprávy déle než tohle = telefon zmizel ([ALIVE_MS]; jen když telefon posílá ping, viz [connectOnce]). */
    private val aliveMs: Int = ALIVE_MS,
    /** Přestávka mezi pokusy o spojení. */
    private val retryMs: Long = RETRY_MS,
) {
    /** Pevná adresa (zkoušky, ruční zadání). */
    constructor(host: String, port: Int, model: String, version: String, onEvent: (DisplayEvent) -> Unit,
                onStatus: (Status) -> Unit = {}, log: (String) -> Unit = {}, aliveMs: Int = ALIVE_MS, retryMs: Long = RETRY_MS) :
        this({ _: Int -> host }, port, model, version, onEvent, onStatus, log, aliveMs, retryMs)

    /** FINDING = telefon se hledá v síti (služba to ohlásí sama, [hostFor] může trvat i desítky sekund). */
    enum class Status { FINDING, CONNECTING, CONNECTED, LOST }

    /** Adresa, ke které je zobrazovač právě připojený (null = žádná). */
    @Volatile var connectedHost: String? = null
        private set
    private var failures = 0

    companion object {
        const val RETRY_MS = 3000L
        /** Telefon posílá ping každých [TvSender.PING_MS]; tři vynechané = spojení je mrtvé. */
        const val ALIVE_MS = 45_000
        private const val MAX_HEAD = 4 * 1024
        /** Nejdelší text pruhu (titulek má pár desítek znaků) – delší se ořízne, ať přes celou obrazovku nejde nic podvrhnout. */
        const val MAX_SHOW = 500
        /**
         * Delší zprávy zobrazovač přeskočí, spojení nezavře. Panel telefonu nese obrázky ze hry (každý do 70 000 znaků,
         * víc v jedné zprávě) – proto 1 MB (dřív 256 kB, kdy zobrazovač telefon neukazoval).
         */
        private const val MAX_TEXT = 1024 * 1024
        private const val MAX_SKIP = 16L * 1024 * 1024

        /** Jedna zpráva od telefonu: [opcode] WebSocketu, [text] u textové zprávy (null = jiná nebo přeskočená). */
        class Frame(val opcode: Int, val text: String?)

        /**
         * Přečte zprávu od telefonu (nemaskovanou, jak ji posílá [TvSender.frame]). Na rozdíl od [TvSender.readFrame]
         * zná i 64bitovou délku a dlouhou zprávu jen přeskočí. null = konec spojení (zavření, nesmyslná délka).
         */
        fun readServerFrame(input: InputStream): Frame? {
            val b0 = input.read(); val b1 = input.read()
            if (b0 < 0 || b1 < 0) return null
            val opcode = b0 and 0x0F
            var len = (b1 and 0x7F).toLong()
            if (len == 126L) {
                val hi = input.read(); val lo = input.read()
                if (hi < 0 || lo < 0) return null
                len = ((hi shl 8) or lo).toLong()
            } else if (len == 127L) {
                len = 0
                repeat(8) { val b = input.read(); if (b < 0) return null; len = (len shl 8) or b.toLong() }
            }
            if (len < 0 || len > MAX_SKIP) return null
            val mask = if (b1 and 0x80 != 0) ByteArray(4).also { if (!readFully(input, it)) return null } else null
            if (opcode == 0x8) return null
            if (len > MAX_TEXT) {
                var left = len
                val buf = ByteArray(8192)
                while (left > 0) { val n = input.read(buf, 0, minOf(left, buf.size.toLong()).toInt()); if (n < 0) return null; left -= n }
                return Frame(opcode, null)
            }
            val data = ByteArray(len.toInt())
            if (!readFully(input, data)) return null
            if (mask != null) for (i in data.indices) data[i] = (data[i].toInt() xor mask[i % 4].toInt()).toByte()
            return Frame(opcode, if (opcode == 0x1) String(data, Charsets.UTF_8) else null)
        }

        private fun readFully(input: InputStream, buf: ByteArray): Boolean {
            var got = 0
            while (got < buf.size) { val n = input.read(buf, got, buf.size - got); if (n < 0) return false; got += n }
            return true
        }

        /** Náhodný klíč pro žádost o WebSocket (16 bajtů base64, jako prohlížeč). */
        fun randomKey(): String = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })

        /** Žádost o přepnutí na WebSocket (HTTP/1.1 Upgrade), jako prohlížeč televize LG/Samsung. */
        fun handshakeRequest(host: String, port: Int, key: String): String =
            "GET / HTTP/1.1\r\nHost: $host:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n"

        /** Odpověď serveru nese správný [TvSender.acceptKey] pro náš klíč? */
        fun verifyAccept(responseHead: String, key: String): Boolean {
            val accept = responseHead.split("\r\n").drop(1)
                .firstOrNull { it.substringBefore(':').trim().equals("Sec-WebSocket-Accept", ignoreCase = true) }
                ?.substringAfter(':')?.trim() ?: return false
            return accept == TvSender.acceptKey(key)
        }

        /**
         * Zpráva od zobrazovače čtečce jako maskovaný rámec – klient WebSocketu musí podle pravidel maskovat
         * (RFC 6455, 5.3). Android čtečka ([TvSender.readFrame]) bere obojí, iPhone (systémový WebSocket) nemaskovaný
         * rámec od klienta odmítne a spojení zavře – do 1.4-rc11 proto zobrazovač s iPhonem nešel.
         */
        fun clientFrame(text: String): ByteArray {
            val data = text.toByteArray(Charsets.UTF_8)
            val mask = ByteArray(4).also { SecureRandom().nextBytes(it) }
            val out = ByteArrayOutputStream(data.size + 14)
            out.write(0x81)
            if (data.size < 126) out.write(0x80 or data.size)
            else if (data.size < 65536) { out.write(0x80 or 126); out.write(data.size shr 8 and 0xFF); out.write(data.size and 0xFF) }
            else { out.write(0x80 or 127); for (sh in 56 downTo 0 step 8) out.write(((data.size.toLong() shr sh) and 0xFF).toInt()) }
            out.write(mask)
            for (i in data.indices) out.write((data[i].toInt() xor mask[i % 4].toInt()) and 0xFF)
            return out.toByteArray()
        }

        fun announceMessage(model: String, version: String): String =
            "{\"typ\":\"pripojeno\",\"platforma\":\"${TvAnnounce.RECAPTION_DISPLAY}\",\"verze\":${TvSender.json(version)}," +
                "\"televize\":${TvSender.json(model)}}"

        /**
         * `null` = jiná/nerozpoznaná zpráva (zahodit). Rozumí všem zprávám, které telefon posílá aplikaci v TV LG/Samsung
         * ([TvSender]): pruh s částmi a originálem, úkol, popis menu / tip, ovládání vpravo dole, popisky menu, pokyny
         * u předmětů a telefon – pravidla jako `app.js` ([DisplayMessages]).
         */
        @Suppress("UNCHECKED_CAST")
        fun parseMessage(text: String): DisplayEvent? {
            val m = MiniJson.obj(text) ?: return null
            return try {
                when (m["typ"]) {
                    "ukaz" -> {
                        val t = (m["text"] as? String ?: return null).take(MAX_SHOW)
                        val v = m["vzhled"] as? Map<String, Any?>
                        val orig = (v?.get("original") as? String)?.takeIf { it.isNotBlank() }?.take(MAX_SHOW)
                        DisplayEvent.Shown(t, v?.let { DisplayLook.parse(it) }, DisplayMessages.parts(m["casti"]), orig,
                            if (v?.get("pismoOrig") is Number) DisplayMessages.int(v["pismoOrig"], 30, 100, 62) else 62,
                            DisplayMessages.place(v))
                    }
                    "skryj" -> DisplayEvent.Hidden
                    "ukol" -> DisplayEvent.Objective(DisplayMessages.objective(m))
                    "menupopis" -> DisplayEvent.MenuDesc(DisplayMessages.menuDesc(m))
                    "roh" -> DisplayEvent.Corner(DisplayMessages.corner(m))
                    "menupolozky" -> DisplayEvent.MenuLabels(DisplayMessages.menuLabels(m))
                    "predmety" -> DisplayEvent.World(DisplayMessages.world(m))
                    "telefon" -> DisplayMessages.phone(m)
                    else -> null
                }
            } catch (_: RuntimeException) { null }
        }

        /** Hlavičky odpovědi serveru (po prázdný řádek); null = podezřele dlouhé nebo spojení skončilo. */
        private fun readHead(input: InputStream): String? {
            val end = "\r\n\r\n"
            val out = ByteArrayOutputStream()
            var match = 0
            while (out.size() < MAX_HEAD) {
                val b = input.read()
                if (b < 0) return null
                out.write(b)
                match = if (b == end[match].code) match + 1 else if (b == end[0].code) 1 else 0
                if (match == end.length) return String(out.toByteArray(), 0, out.size() - end.length, Charsets.ISO_8859_1)
            }
            return null
        }
    }

    @Volatile private var running = false
    private var thread: Thread? = null
    /** Právě otevřené spojení – [stop] ho zavře, ať telefon hned ví, že TV odešla (dřív čekalo, až telefon něco pošle). */
    @Volatile private var socket: Socket? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "tp-display-client").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        try { socket?.close() } catch (_: Throwable) {}
        thread?.interrupt()
        thread = null
    }

    private fun loop() {
        while (running) {
            val connected = try { connectOnce() } catch (_: Throwable) { false }
            connectedHost = null
            failures = if (connected) 0 else failures + 1
            // spojení skončilo → pruh schovat, ať poslední titulek nevisí přes hru (telefon se už neozve)
            if (connected) try { onEvent(DisplayEvent.Hidden); onEvent(DisplayEvent.Disconnected) } catch (_: Throwable) {}
            if (running) { onStatus(Status.LOST); try { Thread.sleep(retryMs) } catch (_: InterruptedException) { break } }
        }
    }

    /** Jeden pokus; true = spojení se navázalo (i když pak skončilo). */
    private fun connectOnce(): Boolean {
        val host = hostFor(failures) ?: return false
        if (!running) return false
        onStatus(Status.CONNECTING)
        var ok = false
        try { Socket().use { s ->
            socket = s
            if (!running) return false
            s.connect(java.net.InetSocketAddress(host, port), 4000)
            s.soTimeout = 8000
            val key = randomKey()
            s.getOutputStream().apply { write(handshakeRequest(host, port, key).toByteArray(Charsets.US_ASCII)); flush() }
            val head = readHead(s.getInputStream()) ?: run { log("display: bez odpovědi"); return false }
            if (!verifyAccept(head, key)) { log("display: špatný klíč"); return false }
            // hlídání živosti: telefon (od 1.4-rc3) posílá ping každých 15 s; bez zprávy [aliveMs] = zmizel bez rozloučení
            // (vybitý, mimo Wi-Fi). Starší telefon ping neposílá – u něj se kvůli tichu neodpojuje.
            s.soTimeout = aliveMs
            var pinged = false
            s.getOutputStream().apply { write(clientFrame(announceMessage(model, version))); flush() }
            ok = true
            connectedHost = host
            onStatus(Status.CONNECTED)
            log("display: připojeno k $host:$port")
            val input = s.getInputStream()
            while (running) {
                val f = try { readServerFrame(input) } catch (_: java.net.SocketTimeoutException) {
                    if (pinged) { log("display: telefon se ${aliveMs / 1000} s neozval, spojím znovu"); break }
                    continue
                } ?: break
                if (f.opcode == 0x9) pinged = true
                f.text?.let { t -> parseMessage(t)?.let { onEvent(it) } }
            }
        } } catch (_: Exception) {
        } finally { socket = null }
        return ok
    }
}
