package cz.recaption.pc

import cz.recaption.core.Deepl
import cz.recaption.core.BuiltinPhrases
import cz.recaption.core.Captions
import cz.recaption.core.GameMenu
import cz.recaption.core.GameProfiles
import cz.recaption.core.Glossary
import cz.recaption.core.MatchSize
import cz.recaption.core.MenuLine
import cz.recaption.core.MenuTracker
import cz.recaption.core.NameColor
import cz.recaption.core.ObjectiveTracker
import cz.recaption.core.OfflinePrep
import cz.recaption.core.TranslationCache
import cz.recaption.core.TvLook
import cz.recaption.core.TvSettings
import cz.recaption.core.DemoGame
import cz.recaption.core.Lang
import cz.recaption.core.Natural
import cz.recaption.core.OcrBlock
import cz.recaption.core.OcrLine
import cz.recaption.core.Picked
import cz.recaption.core.QuickWords
import cz.recaption.core.ReadyKind
import cz.recaption.core.RecentLines
import cz.recaption.core.ShowQueue
import cz.recaption.core.StableLines
import cz.recaption.core.Segment
import cz.recaption.core.SpeakerColors
import cz.recaption.core.SubtitleTracker
import cz.recaption.core.TextLogic
import cz.recaption.core.TvSender
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Čtení a překlad titulků – totéž co překlad v aplikaci pro Android TV, jen na počítači.
 *
 * Výběr titulků, rozhodování, kdy větu ukázat a schovat, i posílání do televize jsou tytéž soubory
 * ze složky `core` – nic se tu neopisuje. Liší se jen to, co Android dělá svými knihovnami: obraz,
 * čtení textu a překlad obstarává pomocník `cteni.py`.
 *
 * Spouští ji okno aplikace ([main] v `Aplikace.kt`) i příkazová řádka (`Main.kt`).
 */

private const val STALE_MS = 15_000L      // text, který stojí beze změny déle, je nápis nebo menu
private const val HOLD_MS = 1_000L        // překlad zůstane chvíli po zmizení angličtiny, ať se dá dočíst
private const val INTERVAL_MS = 120L
/** Okno, které neexistuje: čtečka pro TV běží (TV připojená, modely načtené) a čeká na chiaki-ng. */
const val CEKA_NA_OKNO = "pid:0"

/** Kde leží nástroje z přípravy (`priprava.ps1`) a soubory čtečky. */
object Nastroje {
    val slozka =
        if (Os.mac) File(System.getProperty("user.home"), "Library/Application Support/ReCaptionTools")
        else File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "ReCaptionTools")
    /** Složka `pc` v repozitáři – nastavuje ji spouštěcí skript; v balíčku ke stažení složka `app` vedle ReCaption.exe. */
    val pc = File(System.getProperty("recaption.pc", "."))
    /** Python s knihovnami přibalený v balíčku ke stažení (`ReCaption-PC.zip`, `.github/workflows/pc.yml`). */
    val pribaleny = File(pc, if (Os.windows) "python/python.exe" else "python/bin/python3")
    /** Přibalený Python, jinak prostředí z přípravy (`priprava.ps1`, potřebuje nainstalovaný Python). */
    val python: File get() = if (pribaleny.exists()) pribaleny else File(slozka, if (Os.windows) "venv/Scripts/python.exe" else "venv/bin/python3")
    val pomocnik = File(pc, "cteni.py")
    val priprava = File(pc, if (Os.windows) "priprava.ps1" else "priprava.sh")
    val chyby = File(slozka, "cteni-chyby.txt")

    /** Záznamy pro ladění: `zaznamy\pc-<čas>\` v repozitáři (v .gitignore). */
    fun zaznamy(): File =
        // Mac: složka `pc` je uvnitř aplikace (ReCaption.app), kam se zapisovat nemá – záznamy jdou k nástrojům
        if (Os.mac) File(slozka, "zaznamy") else File(pc.absoluteFile.parentFile ?: pc.absoluteFile, "zaznamy")

    fun slozkaModelu(jazyk: String) = File(slozka, "modely/en_$jazyk")

    /** Úplný překladový model (neúplný = jako by nebyl, příprava ho stáhne znovu – [ModelArgos]). */
    fun model(jazyk: String): File? = ModelArgos.balik(slozkaModelu(jazyk))?.takeIf { ModelArgos.uplny(it) }

    /** Model je stažený jen zčásti (hlášení SYNE-GT35). */
    fun modelNeuplny(jazyk: String) = ModelArgos.neuplny(slozkaModelu(jazyk))

    /** Je všechno připravené pro tento jazyk? */
    fun pripraveno(jazyk: String) = python.exists() && model(jazyk) != null && pomocnik.exists()
}

/** Spojení s pomocníkem `cteni.py` (viz popis řádků tam). */
private class Helper(python: String, script: File, model: String, lang: String, window: String, errors: File?, record: File?,
                     rychle: Boolean = false, oblastOd: Float = 2f / 3f) {
    sealed class Read {
        object Same : Read()
        data class Error(val text: String) : Read()
        data class Frame(val lines: List<OcrLine>, val w: Int, val h: Int, val x0: Int, val y0: Int, val ms: Long) : Read()
    }

    private val process: Process
    private val out: BufferedWriter
    private val input: BufferedReader

    init {
        val cmd = mutableListOf(python, script.absolutePath, "--model", model, "--jazyk", lang)
        if (window.isNotEmpty()) { cmd += "--okno"; cmd += window }
        if (record != null) { cmd += "--zaznam"; cmd += record.absolutePath }
        if (rychle) cmd += "--rychle"
        if (oblastOd != 2f / 3f) { cmd += "--oblast-od"; cmd += oblastOd.toString() }
        val pb = ProcessBuilder(cmd)
        // Mac: Python je uvnitř aplikace – své pomocné soubory (.pyc) nesmí zapisovat do ní (porušil by se její podpis)
        if (Os.mac) pb.environment()["PYTHONPYCACHEPREFIX"] = File(Nastroje.slozka, "pyc").path
        if (errors != null) {
            errors.parentFile?.mkdirs()
            pb.redirectError(ProcessBuilder.Redirect.to(errors))
        } else pb.redirectError(ProcessBuilder.Redirect.INHERIT)
        process = pb.start()
        out = process.outputStream.bufferedWriter(Charsets.UTF_8)
        input = process.inputStream.bufferedReader(Charsets.UTF_8)
        // první řádek přijde, až jsou načtené modely
        while (true) {
            val l = input.readLine() ?: error("pomocník cteni.py se nespustil (chybí knihovny Pythonu nebo model?)")
            if (l == "PRIPRAVENO") break
        }
    }

    private fun ask(vararg parts: String): String {
        out.write(parts.joinToString("\t")); out.write("\n"); out.flush()
        return input.readLine() ?: error("pomocník cteni.py skončil")
    }

    fun read(force: Boolean, demoText: String?): Read {
        val head = (if (demoText == null) ask("CTI", if (force) "1" else "0")
            else ask("CTI", if (force) "1" else "0", demoText.replace("\n", "\\n"))).split('\t')
        return when (head[0]) {
            "STEJNE" -> Read.Same
            "OK" -> {
                val n = head[1].toInt()
                val lines = (0 until n).mapNotNull {
                    val p = (input.readLine() ?: error("pomocník cteni.py skončil")).split('\t', limit = 5)
                    if (p.size < 5) null else OcrLine(p[4], p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toInt())
                }
                Read.Frame(lines, head[2].toInt(), head[3].toInt(), head[4].toInt(), head[5].toInt(), head[6].toLong())
            }
            else -> Read.Error(head.getOrElse(1) { "?" })
        }
    }

    /** Jiné okno hry za běhu (čtečka pro TV: nové okno chiaki-ng po každém připojení k PS5). */
    fun window(name: String) { ask("OKNO", name.replace('\t', ' ')) }

    fun translate(text: String): String? {
        val r = ask("PRELOZ", text.replace('\t', ' ').replace('\n', ' ')).split('\t', limit = 2)
        return if (r[0] == "OK") r.getOrElse(1) { "" }.takeIf { it.isNotBlank() } else null
    }

    /** Barva písma v obdélníku posledního snímku (celý obraz); null = málo bodů. */
    fun barva(l: Int, t: Int, r: Int, b: Int): Int? {
        val p = ask("BARVA", "$l", "$t", "$r", "$b").split('\t')
        if (p[0] != "OK" || p.size < 4) return null
        return (0xFF shl 24) or (p[1].toInt() shl 16) or (p[2].toInt() shl 8) or p[3].toInt()
    }

    class Menu(val lines: List<MenuLine>, val w: Int, val h: Int, val ms: Long)

    /** Horní část posledního snímku pro menu hry ([cz.recaption.core.GameMenu]). */
    /** Mřížka jasu posledního snímku (zlomky) – (šířka, výška, jasy po řádcích). */
    fun mrizka(box: FloatArray, cols: Int, rows: Int): Triple<Int, Int, IntArray>? {
        val p = ask("MRIZKA", "${box[0]}", "${box[1]}", "${box[2]}", "${box[3]}", "$cols", "$rows").split('\t')
        if (p[0] != "OK" || p.size < 4) return null
        val v = p[3].split(' ').mapNotNull { it.toIntOrNull() }.toIntArray()
        return if (v.size == cols * rows) Triple(p[1].toInt(), p[2].toInt(), v) else null
    }

    /** Řádky výřezu telefonu: řádek s natočením a vzorky jasu (jako PhoneScreen.samples); druhá hodnota = [šířka, výška] snímku. */
    fun telefon(box: FloatArray): Pair<List<Pair<MenuLine, IntArray>>, IntArray>? {
        val head = ask("TELEFON", "${box[0]}", "${box[1]}", "${box[2]}", "${box[3]}").split('\t')
        if (head[0] != "OK") return null
        val n = head[1].toInt()
        val lines = (0 until n).mapNotNull {
            val p = (input.readLine() ?: error("pomocník cteni.py skončil")).split('\t', limit = 7)
            if (p.size < 7) null else MenuLine(p[6], p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toInt(), -1,
                angle = p[4].toFloatOrNull() ?: 0f) to p[5].split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
        }
        return lines to intArrayOf(head[2].toInt(), head[3].toInt())
    }

    /** Pokyny u předmětů: řádky výřezu a u každého, jestli má vlevo ikonu tlačítka (WorldPrompts.iconLeft z výřezu jasu). */
    fun predmety(box: FloatArray): Menu? {
        val head = ask("PREDMETY", "${box[0]}", "${box[1]}", "${box[2]}", "${box[3]}").split('\t')
        if (head[0] != "OK") return null
        val n = head[1].toInt()
        val ikony = HashMap<MenuLine, Boolean>()
        val lines = (0 until n).mapNotNull {
            val p = (input.readLine() ?: error("pomocník cteni.py skončil")).split('\t', limit = 7)
            if (p.size < 7) return@mapNotNull null
            val l = MenuLine(p[6], p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt())
            val v = p[5].split(',').mapNotNull { it.toIntOrNull() }
            if (v.size >= 4 && v[2] > 0 && v[3] > 0 && v.size >= 4 + v[2] * v[3]) {
                val gray = v.subList(4, 4 + v[2] * v[3]).toIntArray()
                // souřadnice ve výřezu (vlevo nahoře = x0, y0); text začíná na pravém okraji výřezu
                ikony[l] = cz.recaption.core.WorldPrompts.iconLeft(gray, v[2], v[3], l.left - v[0], l.top - v[1], l.bottom - v[1])
            }
            l
        }
        predmetyIkony = ikony
        return Menu(lines, head[2].toInt(), head[3].toInt(), head[4].toLong())
    }
    /** Ikony tlačítek u řádků posledního čtení [predmety]. */
    var predmetyIkony: Map<MenuLine, Boolean> = emptyMap()
        private set

    /** Jasový profil výřezu posledního snímku (PhoneMotion.profile) – sledování telefonu mezi čteními. */
    fun profil(box: FloatArray): cz.recaption.core.PhoneMotion.Profile? {
        val p = ask("PROFIL", "${box[0]}", "${box[1]}", "${box[2]}", "${box[3]}").split('\t')
        if (p[0] != "OK" || p.size < 3) return null
        val c = p[1].split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
        val r = p[2].split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
        return if (c.isEmpty() || r.isEmpty()) null else cz.recaption.core.PhoneMotion.Profile(box, c, r)
    }

    fun menu(): Menu? {
        val head = ask("MENU").split('\t')
        if (head[0] != "OK") return null
        val n = head[1].toInt()
        val lines = (0 until n).mapNotNull {
            val p = (input.readLine() ?: error("pomocník cteni.py skončil")).split('\t', limit = 6)
            if (p.size < 6) null else MenuLine(p[5], p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt())
        }
        return Menu(lines, head[2].toInt(), head[3].toInt(), head[4].toLong())
    }

    /** Výřez posledního snímku (zlomky 0–1) – řádky v souřadnicích celého snímku s jasem písma (90. percentil). */
    fun oblast(l: Float, t: Float, r: Float, b: Float): Menu? {
        val head = ask("OBLAST", "$l", "$t", "$r", "$b").split('\t')
        if (head[0] != "OK") return null
        val n = head[1].toInt()
        val lines = (0 until n).mapNotNull {
            val p = (input.readLine() ?: error("pomocník cteni.py skončil")).split('\t', limit = 6)
            if (p.size < 6) null else MenuLine(p[5], p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt())
        }
        return Menu(lines, head[2].toInt(), head[3].toInt(), head[4].toLong())
    }

    fun stop() { try { process.destroy() } catch (_: Throwable) {} }
}

/**
 * Řádky, které k sobě patří (dvouřádkový titulek), spojí do bloků: leží těsně pod sebou
 * a vodorovně se překrývají. Android dostává bloky hotové od své čtečky textu.
 */
internal fun toBlocks(lines: List<OcrLine>): List<OcrBlock> {
    val blocks = ArrayList<MutableList<OcrLine>>()
    for (l in lines.sortedBy { it.top }) {
        val home = blocks.firstOrNull { b ->
            val last = b.last()
            val gap = l.top - last.bottom
            val overlap = min(l.right, last.right) - max(l.left, last.left)
            gap < 0.8f * max(l.height, last.height) && gap > -0.5f * l.height && overlap > 0
        }
        if (home != null) home.add(l) else blocks.add(mutableListOf(l))
    }
    return blocks.map { OcrBlock(it) }
}

/** Co se s čtením právě děje – pro stránku Domů. */
data class Stav(
    val faze: Faze,
    /** Doba posledního čtení textu v ms (0 = zatím nic). */
    val ms: Long = 0,
    val televize: Int = 0,
    val original: String = "",
    val preklad: String = "",
    val chyba: String = "",
    /** Jak dlouho odpovídal DeepL naposledy (0 = zatím ne). */
    val deeplMs: Long = 0,
    /** Proč DeepL naposledy nepomohl (null = v pořádku). */
    val deeplChyba: Deepl.Problem? = null,
    /** Kolik snímků smyčka čtení zpracovala (pro upozornění na zpomalené čtení, `ReadSlowdown`). */
    val snimky: Long = 0,
) {
    enum class Faze { STOJI, NACITANI, BEZI, BEZ_OKNA, CHYBA }
}

class Ctecka(
    private val jazyk: String,
    /** Část titulku okna s hrou; prázdné = ukázka bez PlayStationu. */
    private val okno: String,
    /** pc | tv | oboje */
    private val vystup: String,
    private val pruh: Pruh?,
    /** Pruh s přeloženým úkolem přes anglický úkol; null = úkol se na PC neukazuje. */
    private val pruhUkolu: Pruh? = null,
    private val log: (String) -> Unit,
    private val zmena: (Stav) -> Unit = {},
    private val port: Int = TvSender.PORT,
    private val python: String = Nastroje.python.path,
    private val pomocnik: File = Nastroje.pomocnik,
    private val chyby: File? = null,
    /** Překládat přes DeepL (klíč v [DeeplPc]); offline zůstává jako záloha. */
    private val deepl: Boolean = false,
    /**
     * Záznam pro ladění: každé spuštění čtení dostane vlastní složku `pc-<čas>` s `zaznam.txt`
     * (co se přečetlo a kde, co se vzalo, překlady) a barevnými snímky celé hry (`cteni.py`).
     */
    private val zaznamy: File? = null,
    /** Profil hry (`core/GameProfiles.kt`): jména, rod postav, pojmy, co přeskočit, barvy, pokyny, menu. */
    private val hra: String = "all",
    /** Texty hry navíc k titulkům (jen u her, jejichž profil je zná): pokyny pod titulky, úkol pod titulky, menu hry. */
    private val pokyny: Boolean = true,
    private val ukol: Boolean = true,
    private val menu: Boolean = false,
    /** Aktuální vzhled pruhu – posílá se i do TV (mění se za běhu). */
    private val vzhled: () -> Vzhled = { Vzhled() },
    /** Vzhled změněný ovladačem TV (OK při hře) – uložit jako z okna PC. */
    private val zmenaZTv: (TvSettings.Change) -> Unit = {},
    /** Řádky stavu pro TV vlevo nahoře (barva „ok“/„pozor“/„info“, text) – jako Domů. */
    private val stavTv: () -> List<Pair<String, String>> = { emptyList() },
    /** Nejkratší doba titulku v ms (0 = vypnuto) – fronta rychlých replik jako na Androidu (`ShowQueue`). */
    private val minDoba: () -> Long = { 1000L },
    /** „Nechat déle“: překlad zůstane po zmizení angličtiny ještě tolik ms. */
    private val nechatDele: () -> Long = { HOLD_MS },
    /** Tipy hry vlevo nahoře (jen u profilu s rohem ovládání, jako na Androidu `Prefs.gameTips`). */
    private val tipy: Boolean = false,
    /** Sbírání textů ze hry (druh z `LineBank.KINDS`, mluvčí, anglický text) – jako `collectLines` na Androidu. */
    private val sber: (String, String?, String) -> Unit = { _, _, _ -> },
    /** Spojení s TV, které drží okno aplikace i mimo čtení (jako `TvIdle` na Androidu); null = vlastní po dobu čtení. */
    private val sdilenyTv: TvSender? = null,
    /** Pruh pro tip hry na PC (hraní na PC – na Androidu okno popisu menu); null = tipy jen do TV. */
    private val pruhTipu: Pruh? = null,
    /** Pruh pro menu vpravo dole a pokyny u předmětů na PC (hraní na PC); null = jen do TV. */
    private val pruhVedle: Pruh? = null,
    /** Každý ukázaný anglický titulek (odhad hry). */
    private val naTitulek: (String) -> Unit = {},
    /** Překlad telefonu ve hře (jen u profilu s rohem ovládání a polohami telefonu, jako `Prefs.phonePanel`). */
    private val telefon: Boolean = false,
    /** Menu vpravo dole: 0 = vypnuto, 1 = nad seznamem, 2 = přes text (jako `Prefs.cornerMenu`, jen u her s rohem ovládání). */
    private val roh: Int = 0,
    /** Vlastní slovník hráče pro jazyk překladu (`Glossary.serializeUser`), null = žádný. */
    private val vlastniSlovnik: String? = null,
    /** Započítání překladu do statistiky (true = z paměti, bez překladače). */
    private val pocitej: (Boolean) -> Unit = {},
    /** Pokyny u předmětů („OPEN DOOR“ – jako `Prefs.worldPrompts`, jen u her s rohem ovládání). */
    private val predmety: Boolean = false,
    /** Rychlejší čtení: jen pás s textem (jako `Prefs.fastRead`, od Androidu 1.00 výchozí zapnuto). */
    private val rychle: Boolean = false,
    /** Odkud se čtou titulky (zlomek výšky obrazu): 2/3 = spodní třetina (výchozí, jako Android), 0,5 = spodní polovina. */
    private val oblastOd: Float = 2f / 3f,
) {
    /** Titulek připravený k ukázání (do pruhu i do TV) – čeká ve frontě, dokud předchozí nebyl vidět nejkratší dobu. */
    private class Ukazka(val segs: List<Segment>, val colors: Map<String, Int>, val text: String, val look: String,
                         val spot: Misto, val orig: String, val en: String)

    private var zapisovac: java.io.Writer? = null
    private val casZaznamu = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    /** Řádek do `zaznam.txt` (když záznam běží). */
    private fun zapis(m: String) {
        val w = zapisovac ?: return
        runCatching { w.write("${java.time.LocalTime.now().format(casZaznamu)} $m\n"); w.flush() }
    }

    private fun hlas(m: String) { log(m); zapis(m) }

    @Volatile private var konec = false
    private var stav = Stav(Stav.Faze.NACITANI)
        set(v) { if (v != field) { field = v; zmena(v) } }

    fun zastav() { konec = true }

    /** Pozastaveno (jako ❚❚ na telefonu): nic se nečte ani neukazuje, spojení s PS5 a TV zůstává. */
    @Volatile var pauza = false

    /** Okno, ze kterého se má číst dál („pid:1234“) – převezme se před dalším čtením. */
    @Volatile private var noveOkno: String? = null
    fun okno(nazev: String) { noveOkno = nazev }

    /** Běží, dokud se nezavolá [zastav]. Vrací se po úklidu (pruh schovaný, port zavřený). */
    fun bez() {
        val demo = okno.isEmpty()
        var sender: TvSender? = null
        var helper: Helper? = null
        try {
            zmena(stav)
            val model = Nastroje.model(jazyk) ?: error(
                if (Nastroje.modelNeuplny(jazyk)) "překladový model pro jazyk $jazyk je neúplný – Připravit ho stáhne znovu"
                else "chybí překladový model pro jazyk $jazyk")
            if (vystup != "pc") {
                sender = sdilenyTv ?: TvSender { log("televize: $it") }
                // vzhled změněný ovladačem TV (OK při hře): uložit jako z okna PC, nové volby se pošlou zpět
                sender.onChange = { ch -> hlas("TV: změna vzhledu ${ch.javaClass.simpleName}"); zmenaZTv(ch) }
                if (sdilenyTv == null && !sender.start(port)) error("port pro televizi je obsazený – neběží už jiná čtečka?")
            }
            nactiPamet()
            val slozka = zaznamy?.let { File(it, "pc-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))) }
            if (slozka != null) {
                slozka.mkdirs()
                zapisovac = File(slozka, "zaznam.txt").bufferedWriter(Charsets.UTF_8)
                log("Záznam do ${slozka.path}")
                zapis("ReCaption pro PC · jazyk $jazyk · okno „$okno“ · výstup $vystup · DeepL ${if (deepl) "ano" else "ne"} · " +
                    "hra ${profil.id} · pokyny ${if (pokyny) "ano" else "ne"} · úkol ${if (ukol) "ano" else "ne"} · menu ${if (menu) "ano" else "ne"}")
                zapis("CTENI = text ze spodní třetiny obrazu, souřadnice v celém obraze [vlevo,nahoře-vpravo,dole]; snímky celé hry jsou snimek-*.jpg")
            }
            log("Načítám čtení textu a překladač…")
            helper = Helper(python, pomocnik, model.path, jazyk, okno, chyby, slozka, rychle, oblastOd)
            if (konec) return
            hlas((if (demo) "Běží ukázka (bez PlayStationu)." else if (okno == CEKA_NA_OKNO) "Čeká na obraz z PS5." else "Čtu okno „$okno“.") +
                (if (deepl) " Překlad DeepL online + offline." else " Překlad offline."))
            stav = Stav(Stav.Faze.BEZI)
            smycka(helper, sender, demo)
            stav = Stav(Stav.Faze.STOJI)
        } catch (e: Throwable) {
            hlas("Chyba: ${e.message}")
            stav = Stav(Stav.Faze.CHYBA, chyba = e.message ?: e.toString())
        } finally {
            pruh?.schovej()
            pruhUkolu?.schovej()
            pruhTipu?.schovej()
            pruhVedle?.schovej()
            sender?.hide(); if (sdilenyTv == null) sender?.stop()
            helper?.stop()
            ulozPamet()
            runCatching { zapisovac?.close() }
            zapisovac = null
            if (stav.faze != Stav.Faze.CHYBA) stav = Stav(Stav.Faze.STOJI)
        }
    }

    // ---- profil hry a slovník (jako `Prefs.glossary` na Androidu, bez vlastního slovníku) ----

    private val lang = Lang.of(jazyk)
    private val profil = GameProfiles.of(hra)
    /** Místa textů hry na obrazovce z profilu hry – jako `TranslatorService.areas` na Androidu; část bez oblasti se nečte. */
    private val oblasti = profil.places
    // vlastní slovník hráče (jako `Prefs.glossary` na Androidu): přepíše pojmy hry, věty jdou mezi hotové hlášky
    private val slovnik = run {
        val user = Glossary.parseUser(vlastniSlovnik)
        val vety = LinkedHashMap(BuiltinPhrases.forLang(lang))
        val pojmy = LinkedHashMap(profil.termsFor(lang))
        for ((k, v) in user) if (Glossary.isSentence(k)) vety[k] = v else pojmy[k] = v
        // hotové překlady hry (od 1.4.x; PC čte jen anglické titulky) – přednost před offline i DeepL
        Glossary(profil.keepNames, pojmy, vety, profil.cast, user.keys.filterNot { Glossary.isSentence(it) },
            ready = SeznamHer.hotove(profil.id, "en", jazyk, log), userSentences = user.keys.filter { Glossary.isSentence(it) })
    }
    private val menuSpec = if (menu && oblasti.menu != null) profil.menuSpec else null

    /** Paměť offline překladů – stejná věta se nepřekládá znovu. Zvlášť pro jazyk a hru (jiná jména). */
    private val pamet = TranslationCache()
    // paměť zvlášť i podle vlastního slovníku (změna slovníku = nové překlady, jako glossarySignature na Androidu)
    private val souborPameti = File(Nastroje.slozka, "pamet-$jazyk-${profil.id}" + (if (vlastniSlovnik.isNullOrBlank()) "" else "-" + Integer.toHexString(vlastniSlovnik.hashCode())) + ".txt")

    private fun nactiPamet() {
        runCatching { if (souborPameti.exists()) pamet.load(souborPameti.readText(Charsets.UTF_8)) }
    }

    private fun ulozPamet() {
        if (pamet.dirty == 0) return
        runCatching {
            souborPameti.parentFile?.mkdirs()
            val tmp = File(souborPameti.path + ".tmp")
            tmp.writeText(pamet.dump(), Charsets.UTF_8)
            if (!tmp.renameTo(souborPameti)) { souborPameti.delete(); tmp.renameTo(souborPameti) }
        }
    }

    /**
     * Offline překlad jako `OfflineTranslator.translate` na Androidu: ručně zadaná věta, jména a pojmy hry
     * schované za značky (nepřekládají se), slang → spisovná angličtina, u češtiny tykání ([Natural]).
     */
    private fun prelozOffline(helper: Helper, text: String): String? {
        pamet.get(text)?.let { pocitej(true); return it }
        // hotové překlady hry hledá volající s druhem textu a mluvčím (translateSegments), tady jen ručně zadané věty
        slovnik.sentence(text, withReady = false)?.let { pocitej(true); return it }
        val p = slovnik.prepare(text)
        var vysledek: String? = null
        if (p.names.isNotEmpty()) helper.translate(p.protectedText)?.let { vysledek = OfflinePrep.finish(p, it) }
        val hotovo = (vysledek ?: helper.translate(p.plain) ?: return null).let { Natural.fix(lang, text, it) }
        pamet.put(text, hotovo)
        pocitej(false)
        if (pamet.dirty >= 20) ulozPamet()
        return hotovo
    }

    private fun smycka(helper: Helper, sender: TvSender?, demo: Boolean) {
        val tracker = SubtitleTracker(hideAfterEmpty = 3, fastComplete = true)
        // věta z hotových překladů hry se ukáže po prvním čtení i zdánlivě zkomolená (jako na Androidu od 1.4.x)
        tracker.known = { slovnik.ready?.knows(it) == true }
        val start = System.currentTimeMillis()
        var hideAt = 0L
        var shown = false
        var steadyText = ""
        var steadySince = 0L
        var lastError = ""
        var lastTvs = -1
        // každý mluvčí má svou barvu jména; postavy z profilu hry jako ve hře (např. jedna postava žlutě, druhá tyrkysově)
        val speakerColors = SpeakerColors(profil.colorsByKey)
        NameColor.reset()
        NameColor.profile = profil.colorsByKey
        val colorAsked = HashMap<String, Long>()
        // kde na snímku byl anglický titulek (poměry v obraze) – podle toho se položí pruh
        var spot = Misto(0.5f, -1f, -1f, 0f)
        var spotLR = -1f to -1f
        var lastRead = ""
        // menu hry: čte se horní část obrazu, jen když v pruhu není titulek
        val menuTracker = menuSpec?.let { MenuTracker(it) }
        val menuWords = HashMap<String, String>()
        var menuShown = false
        var menuKey = ""
        var menuAt = 0L
        var statusAt = 0L
        // úkol pod titulky: vyčlení se z titulků vždy (jako na Androidu), překládá a ukazuje jen s volbou
        val ukoly = ObjectiveTracker()
        ukoly.known = { slovnik.ready?.knows(it, ReadyKind.OBJECTIVE) == true }
        // stálý překlad téhož řádku jako na Androidu od 0.97.83 (`RecentLines`): varianty čtení dostanou překlad,
        // který už v pruhu byl, a stejný překlad se do pruhu znovu neposílá (pruh by blikl)
        val recentLines = RecentLines()
        var lastSegs: List<Segment>? = null

        // Jako na Androidu od 0.97.2: s DeepL se počká na jeho překlad (nejvýš ~2,5 s) a ukáže se jen
        // jedna varianta; offline jen když DeepL nepomůže. Krátká slova ze slovníčku zůstávají offline.
        fun translateSegments(text: String, druh: ReadyKind = ReadyKind.LINE): List<Segment>? {
            val parts = TextLogic.segments(text).let { if (profil.prompts) TextLogic.markPrompt(it) else it }
            val bodies = parts.map { TextLogic.normalizeCase(it.body) }
            // hotové překlady hry (od 1.4.x) s druhem textu a mluvčím – přednost před vším, do DeepL nejdou
            val hotove = parts.indices.map { slovnik.readyLine(bodies[it], if (parts[it].prompt) ReadyKind.PROMPT else druh, parts[it].speaker) }
            val quick = bodies.map { QuickWords.lookup(jazyk, it) }
            // popisky zvuků v závorkách („[laughs]“) zvlášť jako na Androidu od 0.97.116: vlastní slovník, jinak offline, zpátky do závorek
            val pieces = bodies.map { Captions.pieces(it) }
            val ask = bodies.indices.filter {
                hotove[it] == null && quick[it] == null && pieces[it].none { p -> p.second } &&
                    slovnik.sentence(TextLogic.forTranslator(bodies[it]), withReady = false) == null
            }
            val online = if (deepl && ask.isNotEmpty()) {
                val t0 = System.currentTimeMillis()
                DeeplPc.preloz(lang, ask.map { TextLogic.forTranslator(bodies[it]) }, slovnik)?.also {
                    stav = stav.copy(deeplMs = System.currentTimeMillis() - t0, deeplChyba = null)
                } ?: run {
                    stav = stav.copy(deeplChyba = DeeplPc.backoff.lastProblem); null
                }
            } else null
            val result = ArrayList<Segment>()
            parts.forEachIndexed { i, s ->
                val body = bodies[i]
                hotove[i]?.let { h ->
                    result.add(Segment(s.speaker?.let { TextLogic.normalizeName(it) }, TextLogic.finishTranslation(body, slovnik.genders(lang, body, h, s.speaker)), s.choice, s.prompt, caption = s.caption))
                    return@forEachIndexed
                }
                if (pieces[i].any { it.second }) {
                    val kusy = ArrayList<String>()
                    for ((t, cap) in pieces[i]) {
                        if (cap) {
                            val (inner, music) = Captions.inner(t)
                            val w = Captions.word(inner, lang) ?: (if (inner.isEmpty()) "" else prelozOffline(helper, TextLogic.forTranslator(inner)) ?: return null)
                            kusy += if (inner.isEmpty()) t else Captions.wrap(TextLogic.finishTranslation(inner, w), music)
                        } else {
                            val tr0 = slovnik.readyLine(t, druh, s.speaker) ?: QuickWords.lookup(jazyk, t) ?: prelozOffline(helper, TextLogic.forTranslator(t)) ?: return null
                            kusy += TextLogic.finishTranslation(t, slovnik.genders(lang, t, tr0, s.speaker))
                        }
                    }
                    result.add(Segment(s.speaker?.let { TextLogic.normalizeName(it) }, kusy.joinToString(" "), s.choice, s.prompt, caption = s.caption))
                    return@forEachIndexed
                }
                val fromDeepl = online?.getOrNull(ask.indexOf(i))?.let { Natural.fix(lang, body, it) }
                val raw = quick[i] ?: fromDeepl ?: prelozOffline(helper, TextLogic.forTranslator(body)) ?: return null
                // rod postav (mluvčí, oslovený) – až po paměti překladů, ta je jen podle textu
                val tr = slovnik.genders(lang, body, raw, s.speaker)
                result.add(Segment(s.speaker?.let { TextLogic.normalizeName(it) }, TextLogic.finishTranslation(body, tr), s.choice, s.prompt))
            }
            return result
        }

        /** Vzhled pro TV (`TvLook`) – stejné volby jako pruh na PC; [box] = překlad menu vedle menu. */
        fun look(original: String?, box: Pair<Float, Float>? = null): String {
            val v = vzhled()
            val matched = if (v.pismo == 0 && spot.radek > 0f) MatchSize.textPx(spot.radek, TvLook.SCREEN_H) else 0
            val tvOriginal = original?.takeIf { v.original }?.let { o ->
                TextLogic.segments(o).joinToString("\n") { s -> (s.speaker?.let { TextLogic.normalizeName(it) + ": " } ?: "") + s.body }
            }
            return TvLook.json(
                v.layout(), v.pozadi, TvLook.textPx(if (v.pismo > 0) v.pismo else 22, matched), v.barva.rgb, v.tucne,
                spot.nahore, spot.dole, spotLR.first, spotLR.second, tvOriginal, v.okraj, box,
                // velikost originálu v % písma překladu (TV ji omezí na 30–100) – jen když ji hráč nastavil
                origPercent = if (v.origPismo > 0 && v.pismo > 0) (v.origPismo * 100 / v.pismo).coerceIn(30, 100) else 62,
            )
        }

        fun hide() { if (shown) { shown = false; lastSegs = null; sender?.hide(); pruh?.schovej() } }

        // fronta rychlých replik (Android od 0.97.46): každý titulek je v pruhu aspoň nejkratší dobu, rychlejší čekají
        val fronta = ShowQueue<Ukazka>(minDoba(), replaces = { o, n -> StableLines.supersedes(o.en, n.en) })
        fun zobraz(u: Ukazka) {
            shown = true
            lastSegs = u.segs
            sender?.show(u.text, TvSender.partsJson(u.segs, u.colors), u.look)
            pruh?.ukaz(u.segs, u.colors, u.spot, u.orig)
            cz.recaption.core.ReadFeed.add(u.orig, u.segs, u.colors)
            naTitulek(u.en)
            TextLogic.segments(u.en).let { if (profil.prompts) TextLogic.markPrompt(it) else it }.forEach { s ->
                sber(if (s.prompt) cz.recaption.core.LineBank.POKYN else cz.recaption.core.LineBank.REPLIKA, s.speaker, s.body)
            }
            stav = stav.copy(original = u.orig, preklad = u.text.replace('\n', ' '))
        }

        fun schovejUkol() { pruhUkolu?.schovej(); sender?.sendObjective(TvSender.objectiveMessage(null)) }

        /**
         * Úkol pod titulky jako na Androidu (`TranslatorService.handleObjective`): nový úkol přeložit a ukázat
         * přes anglický úkol, drží se, dokud ho čtení vidí; s vypnutou volbou se jen vyčlení z titulků.
         */
        fun ukolZeCteni(line: OcrLine?, r: Helper.Read.Frame) {
            val top = line?.let { (r.y0 + it.top).toFloat() / r.h } ?: -1f
            when (val ch = ukoly.update(line?.text, top)) {
                is ObjectiveTracker.Change.Show -> {
                    val l = line ?: return
                    if (!ukol) return
                    val segs = translateSegments(ch.text, ReadyKind.OBJECTIVE) ?: return
                    val text = segs.joinToString(" ") { it.body }.trim()
                    if (text.isEmpty()) return
                    val vyska = TextLogic.fontSizeOf(l).toFloat() / r.h
                    pruhUkolu?.ukaz(listOf(Segment(null, text)), emptyMap(),
                        Misto((r.x0 + (l.left + l.right) / 2f) / r.w, (r.y0 + l.top).toFloat() / r.h, (r.y0 + l.bottom).toFloat() / r.h, vyska))
                    if (sender != null) {
                        val v = vzhled()
                        val box = floatArrayOf((r.x0 + l.left).toFloat() / r.w, (r.y0 + l.top).toFloat() / r.h,
                            (r.x0 + l.right).toFloat() / r.w, (r.y0 + l.bottom).toFloat() / r.h)
                        val px = TvLook.textPx(if (v.pismo > 0) v.pismo else 22, if (v.pismo == 0) MatchSize.textPx(vyska, TvLook.SCREEN_H) else 0)
                        sender.sendObjective(TvSender.objectiveMessage(text, box, px, v.pozadi, SpeakerColors.hex(v.barva.rgb)))
                    }
                    sber(cz.recaption.core.LineBank.UKOL, null, ch.text)
                    hlas("úkol: ${ch.text}  →  $text")
                }
                ObjectiveTracker.Change.Hide -> { schovejUkol(); zapis("úkol schován") }
                ObjectiveTracker.Change.Keep -> {}
            }
        }

        /** Barva jména z obrazu hry: jednou za 3 s pro jméno, které ještě nemá naučenou ([NameColor]). */
        fun barvaJmena(r: Helper.Read.Frame, text: String) {
            val now = System.currentTimeMillis()
            for (line in r.lines) {
                val name = TextLogic.splitSpeaker(line.text).speaker ?: continue
                if (!text.contains(name)) continue
                val key = SpeakerColors.key(name)
                if (NameColor.learned(name) != null || now - (colorAsked[key] ?: 0L) < 3000) continue
                colorAsked[key] = now
                val frac = (name.length + 1).toFloat() / max(1, line.text.length)
                val nameRight = line.left + ((line.right - line.left) * frac).toInt()
                val t0 = System.nanoTime()
                val rgb = helper.barva(r.x0 + line.left, r.y0 + line.top, r.x0 + nameRight, r.y0 + line.bottom)
                    ?.takeIf { NameColor.isColored(it) }
                val jmeno = TextLogic.normalizeName(name)
                NameColor.record(jmeno, rgb, (System.nanoTime() - t0) / 1000)
                zapis("BARVA $jmeno ${rgb?.let { SpeakerColors.hex(it) } ?: "-"}")
                NameColor.learned(jmeno)?.let { c -> speakerColors.learn(jmeno, c) }
                return
            }
        }

        /** Menu hry: vrací true, když je menu vidět (pak se titulky nečtou). */
        fun menu(now: Long): Boolean {
            val spec = menuSpec ?: return false
            val mt = menuTracker ?: return false
            if (now - menuAt < (if (menuShown) 400 else 1500)) return menuShown
            if (!menuShown && shown) return false
            menuAt = now
            val m = helper.menu() ?: return menuShown
            val (view, changed) = mt.update(GameMenu.read(m.lines, m.w, m.h, spec, oblasti.menu ?: return false))
            if (view == null) {
                if (menuShown) {
                    menuShown = false; menuKey = ""
                    pruh?.schovej(); sender?.hide()
                    zapis("MENU off")
                }
                return false
            }
            if (changed || view.key != menuKey) {
                menuKey = view.key
                fun preloz(t: String) = menuWords.getOrPut(t) {
                    translateSegments(t)?.let { TextLogic.joinSegments(it) }?.replace('\n', ' ') ?: t
                }
                val items = view.items.map { spec.word(lang, it) ?: preloz(it) }
                val text = GameMenu.text(view.kind, items, view.selected, view.title?.let { preloz(it) }, view.description?.let { preloz(it) })
                val radky = text.split('\n')
                pruh?.ukazMenu(radky, view.box)
                sender?.show(text, TvSender.partsJson(radky.map { Segment(null, it) }), look(null, view.box))
                (view.items + listOfNotNull(view.title, view.description)).forEach { sber(cz.recaption.core.LineBank.MENU, null, it) }
                hlas("menu ${view.kind}: ${view.items.joinToString(", ")} · vybraná ${view.selected} (${m.ms} ms)")
            }
            // titulky se během menu nečtou – po zavření menu začne čtení od začátku; úkol se v menu schová
            if (!menuShown) { hideAt = 0; tracker.reset(); fronta.clear(); if (ukoly.current != null) { ukoly.reset(); schovejUkol() } }
            menuShown = true
            return true
        }

        // tipy hry vlevo nahoře (Android od 0.97.145): čtou se jednou za sekundu, jen bez menu, a ukážou se přes anglický tip
        val tipyZapnute = tipy && profil.cornerSpec != null && oblasti.tip != null
        // menu vpravo dole (Android od 0.97.88, `startCorner` / `checkCorner`): jen do TV, nejvýš 1× za 1 s (s ukázaným 0,5 s)
        val rohSpec = if (roh > 0 && oblasti.corner != null && (sender != null || pruhVedle != null)) profil.cornerSpec else null
        // pokyny u předmětů (Android od 0.97.88, `startWorld` / `checkWorld`): jen do TV, ne při titulku v pruhu (čtení titulků má přednost)
        val predmetyZap = predmety && profil.cornerSpec != null && (sender != null || pruhVedle != null)
        val worldTracker = cz.recaption.core.WorldTracker()
        val worldSlova = HashMap<String, String>()
        var worldAt = 0L
        fun predmety(now: Long) {
            if (!predmetyZap || menuShown) return
            if (now - worldAt < (if (shown) 2000 else if (worldTracker.current.isEmpty()) 1000 else 700)) return
            worldAt = now
            val W = cz.recaption.core.WorldPrompts
            val m = helper.predmety(floatArrayOf(W.ZONE_L, W.ZONE_T, W.ZONE_R, W.ZONE_B)) ?: return
            val ikony = helper.predmetyIkony
            val (pokyny, zmena) = worldTracker.update(W.read(m.lines, m.w, m.h) { l -> ikony[l] == true })
            if (!zmena) return
            if (pokyny.isEmpty()) { sender?.sendWorld(TvSender.worldMessage(emptyList())); pruhVedle?.schovej(); zapis("WORLD|off"); return }
            val polozky = pokyny.map { p ->
                val tr = worldSlova.getOrPut(p.text) {
                    translateSegments(cz.recaption.core.CornerPrompts.titleCase(p.text))?.let { TextLogic.joinSegments(it) }?.replace('\n', ' ') ?: p.text
                }.uppercase(java.util.Locale.ROOT)
                val hh = (p.bottom - p.top) * 1.3f; val cy = (p.top + p.bottom) / 2f
                tr to floatArrayOf(p.left, cy - hh / 2f, p.right, cy + hh / 2f)
            }
            val pismo = pokyny.map { w -> (if (w.lineH > 0f) w.lineH else w.bottom - w.top) * 0.68f }.average().toFloat()
            sender?.sendWorld(TvSender.worldMessage(polozky, Math.round(pismo * TvLook.SCREEN_H), maxOf(vzhled().pozadi, 85), "#FFFFFF"))
            // na PC u prvního pokynu (přes anglický text)
            pruhVedle?.ukazMenu(polozky.map { it.first }, polozky.first().second[0] to polozky.first().second[1])
            pokyny.forEach { sber(cz.recaption.core.LineBank.PREDMET, null, it.text) }
            zapis("WORLD|show|" + pokyny.joinToString(",") { it.text })
        }
        val rohTracker = cz.recaption.core.CornerTracker()
        val rohSlova = HashMap<String, String>()
        var rohAt = 0L
        fun roh(now: Long) {
            val spec = rohSpec ?: return
            val videt = rohTracker.view != null
            if (menuShown || now - rohAt < (if (videt) 500 else 1000)) return
            rohAt = now
            val C = cz.recaption.core.CornerPrompts
            val ca = oblasti.corner ?: return
            val m = helper.oblast(ca.left, ca.top, 1f, 1f) ?: return
            val (view, zmena) = rohTracker.update(C.read(m.lines, m.w, m.h, spec, ca), spec.layout)
            if (!zmena) return
            if (view == null) { sender?.sendCorner(TvSender.cornerMessage()); pruhVedle?.schovej(); zapis("CORNER|off"); return }
            val texty = view.items.map { item ->
                val tr = spec.word(lang, item.text) ?: rohSlova.getOrPut(item.text) {
                    translateSegments(C.titleCase(item.text))?.let { TextLogic.joinSegments(it) }?.replace('\n', ' ') ?: item.text
                }
                C.line(tr.uppercase(java.util.Locale.forLanguageTag(lang.code)), item) to item.dim
            }
            val boxes = C.boxes(view, roh, spec)
            if (boxes.size != texty.size) return
            val v = vzhled()
            sender?.sendCorner(TvSender.cornerMessage(roh, texty, boxes, Math.round(C.textHeight(view) * TvLook.SCREEN_H),
                maxOf(v.pozadi, if (roh == 1) 60 else 85), GameMenu.TINT_HEX, C.icons(view, roh)))
            // na PC jako řádky u seznamu vpravo dole
            pruhVedle?.ukazMenu(texty.map { it.first }, boxes.first()[0] to boxes.first()[1])
            view.items.forEach { sber(cz.recaption.core.LineBank.ROH, null, it.text) }
            zapis("CORNER|show|" + view.items.joinToString(",") { it.text })
        }
        // telefon ve hře (Android od 0.97.95, brána od 1.4): jen do TV
        val tel = if (telefon && profil.cornerSpec != null && oblasti.phone != null && oblasti.corner != null && (sender != null || pruhTipu != null)) TelefonPc(profil, lang, helper::mrizka, helper::telefon, helper::profil,
            { t, mluvci -> translateSegments(t)?.let { segs ->
                // rod 1. osoby podle kontaktu (příchozí zpráva) – jako menuTranslate(…, speaker) na Androidu
                val text = TextLogic.joinSegments(segs).replace('\n', ' ')
                if (mluvci != null) slovnik.genders(lang, t, text, mluvci) else text } ?: t },
            { m -> sender?.sendPhone(m) }, ::zapis,
            // hraní na PC: panel s překladem telefonu v pruhu na PC (stejné zobrazení jako překlad menu)
            pruhTipu?.let { p -> { radky: List<String>?, roh: FloatArray? -> if (radky == null || roh == null) p.schovej() else p.ukazMenu(radky, roh[0] to roh[1]) } },
        ).also { hlas("Překlad telefonu ve hře zapnutý.") } else null
        val tipTracker = cz.recaption.core.TipTracker()
        var tipAt = 0L
        var tipVidet = false
        fun tip(now: Long) {
            if (!tipyZapnute || menuShown || now - tipAt < 1000) return
            tipAt = now
            val H = cz.recaption.core.HelpTip
            val ta = oblasti.tip ?: return
            val m = helper.oblast(ta.box.left, ta.box.top, ta.box.right, ta.box.bottom) ?: return
            val (t, zmena) = tipTracker.update(H.read(m.lines, m.w, m.h, ta) { it.bright >= 170 })
            if (!zmena) return
            if (t == null) {
                if (tipVidet) { tipVidet = false; sender?.sendMenuDesc(TvSender.menuDescMessage(null, null)); pruhTipu?.schovej(); zapis("TIP|off") }
                return
            }
            val pr = translateSegments(t.text)?.let { TextLogic.joinSegments(it) }?.replace('\n', ' ') ?: return
            tipVidet = true
            val v = vzhled()
            val px = Math.round(t.lineH * 0.95f * TvLook.SCREEN_H * 1.1f).coerceIn(22, TvLook.textPx(if (v.pismo > 0) v.pismo else 22, 0).coerceAtLeast(22))
            sender?.sendMenuDesc(TvSender.menuDescMessage(null, pr, H.place(t, ta), px, GameMenu.TIP_BG, GameMenu.TINT_HEX))
            // na PC přes anglický tip (pruh na místě tipu, výška řádku jako v originále)
            pruhTipu?.let { p ->
                val b = H.place(t, ta)
                p.ukaz(listOf(Segment(null, pr)), emptyMap(), Misto((b[0] + b[2]) / 2f, b[1], b[3], t.lineH))
            }
            sber(cz.recaption.core.LineBank.TIP, null, t.text)
            hlas("tip: ${t.text}  →  $pr (${m.ms} ms)")
        }

        var vedlejsi = 0
        while (!konec) {
            val now = System.currentTimeMillis()
            noveOkno?.let { o ->
                noveOkno = null
                helper.window(o)
                hideAt = 0; hide(); tracker.reset(); fronta.clear(); lastError = ""
                if (o != CEKA_NA_OKNO) hlas("Čtu okno „$o“.")
            }
            if (sender != null) {
                if (sender.connected != lastTvs) {
                    lastTvs = sender.connected
                    log("připojených televizí: $lastTvs")
                    stav = stav.copy(televize = lastTvs)
                }
                // volby vzhledu pro nabídku OK v TV (posílá se jen změna) a stav vlevo nahoře každé 2 s
                val v = vzhled()
                sender.sendSettings(TvSettings.message(v.pozadi, if (v.pismo > 0) v.pismo else 22, v.pismo == 0, v.poloha.tv, v.original,
                    pad = v.okraj, coloredNames = v.jmena, origSp = v.origPismo, colorIndex = Nastaveni.BARVY.indexOfFirst { it.second == (v.barva.rgb and 0xFFFFFF) }.coerceAtLeast(0)))
                if (now - statusAt > 2000) { statusAt = now; sender.sendStatus(TvSender.statusMessage(stavTv())) }
            }
            if (pauza) {
                // pozastaveno: pruh, úkol a fronta pryč, čtení stojí (stav do TV běží dál výš)
                if (shown || fronta.waitingCount > 0) { hideAt = 0; hide(); fronta.clear(); tracker.reset() }
                Thread.sleep(200)
                continue
            }
            val demoText = if (demo) DemoGame.subtitleAt(now - start) else null
            val r = helper.read(force = !tracker.isSettled, demoText = demoText)
            // menu hry otevřené → jeho překlad vedle menu, titulky se nečtou
            if (r !is Helper.Read.Error && menu(now)) {
                Thread.sleep(max(20L, INTERVAL_MS - (System.currentTimeMillis() - now)))
                continue
            }
            when (r) {
                Helper.Read.Same -> {}
                is Helper.Read.Error -> {
                    // čtečka pro TV před spojením s PS5 okno nemá – to není chyba
                    if (r.text != lastError) { lastError = r.text; if (!r.text.contains(CEKA_NA_OKNO)) hlas("obraz není: ${r.text}") }
                    stav = stav.copy(faze = Stav.Faze.BEZ_OKNA, chyba = r.text)
                    hideAt = 0; hide(); tracker.reset(); fronta.clear()
                    if (ukoly.current != null) { ukoly.reset(); schovejUkol() }
                }
                is Helper.Read.Frame -> {
                    if (lastError.isNotEmpty()) { lastError = ""; hlas("obraz je zpět (${r.w}×${r.h})") }
                    stav = stav.copy(faze = Stav.Faze.BEZI, chyba = "", ms = r.ms, snimky = stav.snimky + 1)
                    // Stejné hranice jako v aplikaci pro Android TV (TranslatorService.process).
                    // roh vpravo dole je u her s ovládáním v rohu vyhrazený jemu (Android `withoutCorner`: CornerPrompts.reserved)
                    // a peníze vpravo nahoře se nepřekládají (MoneyHud) – titulek ani úkol tam nejsou
                    val radky = if (profil.cornerSpec == null) r.lines else r.lines.filterNot { l ->
                        val lf = (r.x0 + l.left).toFloat() / r.w; val tf = (r.y0 + l.top).toFloat() / r.h
                        oblasti.corner?.let { cz.recaption.core.CornerPrompts.reserved(lf, tf, it) } == true ||
                            oblasti.money?.let { cz.recaption.core.MoneyHud.reserved(lf, tf, it) } == true
                    }
                    val foreign = TextLogic.looksForeign(radky.joinToString("\n") { it.text })
                    val picked = if (foreign) Picked("", 0) else TextLogic.assemble(
                        toBlocks(radky),
                        minLineHeight = (r.h * 0.013f).toInt(),
                        subtitlesOnly = true,
                        screenCenterX = r.w / 2 - r.x0,
                        centerTolerance = (r.w * 0.14f).toInt(),
                        maxLineHeight = (r.h * 0.085f).toInt(),
                        screen = profil.screen,
                        objectives = profil.prompts && oblasti.objectiveTop != null,
                        objectiveTop = if (profil.prompts && ukoly.top >= 0f) (ukoly.top * r.h).toInt() - r.y0 else -1,
                        // úkol jen ve spodních 14 % obrazu (v je vždy úplně dole, pod titulky)
                        objectiveMinTop = oblasti.objectiveTop?.takeIf { profil.prompts }?.let { (r.h * it).toInt() - r.y0 } ?: -1,
                    )
                    if (profil.prompts && !foreign) ukolZeCteni(picked.objective, r)
                    if (zapisovac != null) {
                        val read = r.lines.joinToString(" ; ") { "[${r.x0 + it.left},${r.y0 + it.top}-${r.x0 + it.right},${r.y0 + it.bottom}] ${it.text}" }
                        val line = "CTENI ${r.ms} ms ${r.w}×${r.h} | " + read.ifEmpty { "–" } +
                            " | vzato: " + picked.text.replace('\n', ' ').ifEmpty { "–" }
                        if (read != lastRead) { lastRead = read; zapis(line) }
                    }
                    if (picked.top >= 0 && picked.left >= 0 && r.w > 0 && r.h > 0) {
                        spot = Misto(
                            (r.x0 + (picked.left + picked.right) / 2f) / r.w,
                            (r.y0 + picked.top).toFloat() / r.h,
                            (r.y0 + picked.bottom).toFloat() / r.h,
                            picked.lineHeight.toFloat() / r.h,
                        )
                        spotLR = (r.x0 + picked.left).toFloat() / r.w to (r.x0 + picked.right).toFloat() / r.w
                    }
                    if (picked.text.isEmpty() || !TextLogic.looksForeign(picked.text)) {
                        if (picked.text.isEmpty() || !TextLogic.similar(picked.text, steadyText)) { steadyText = picked.text; steadySince = now }
                        // volby odpovědí smí stát déle – hráč se rozhoduje
                        val staleMs = if (TextLogic.hasChoices(picked.text)) TextLogic.CHOICES_STALE_MS else STALE_MS
                        if (picked.text.isNotEmpty() && now - steadySince > staleMs) {
                            if (shown) { hideAt = 0; hide(); hlas("schováno (text stojí dlouho – není to titulek)") }
                        } else when (val action = tracker.onOcr(picked.text, slowDevice = r.ms > 500)) {
                            is SubtitleTracker.Action.Show -> translateSegments(action.text)?.let { prelozeno ->
                                val correction = tracker.shown.isNotEmpty() && TextLogic.similar(action.text, tracker.shown)
                                tracker.confirmShown(action.text)
                                hideAt = 0
                                val en = TextLogic.segments(action.text).let { if (profil.prompts) TextLogic.markPrompt(it) else it }
                                val all = if (en.size == prelozeno.size) recentLines.stabilize(en, prelozeno, now, preferNew = correction) else prelozeno
                                // pokyny pro hráče jen s volbou Pokyny pod titulky
                                val segs = if (pokyny) all else all.filter { !it.prompt }
                                if (shown && segs == lastSegs) { fronta.cancelHide(); hideAt = 0; zapis("SHOW|stejne"); return@let }
                                barvaJmena(r, action.text)
                                val text = TextLogic.joinSegments(segs)
                                val colors = if (vzhled().jmena) speakerColors.colorsFor(segs) else emptyMap()
                                val orig = action.text.replace('\n', ' ')
                                val u = Ukazka(segs, colors, text, look(action.text), spot, orig, action.text)
                                fronta.minMs = minDoba()
                                if (fronta.minMs <= 0) zobraz(u)
                                else when (fronta.submit(u, now)) {
                                    is ShowQueue.Action.Show -> zobraz(u)
                                    else -> zapis("QUEUE|wait ${fronta.waitingCount}")
                                }
                                hlas("${r.ms} ms  $orig  →  ${text.replace('\n', ' ')}")
                            }
                            SubtitleTracker.Action.Hide -> {
                                recentLines.endConversation(now)
                                if (fronta.minMs > 0) fronta.requestHide(now + nechatDele())
                                else if (nechatDele() <= 0) hide() else hideAt = now + nechatDele()
                            }
                            SubtitleTracker.Action.None ->
                                // na obrazovce je už jiný titulek → starý překlad hned schovej (s frontou až po nejkratší době)
                                if (tracker.isChanging && picked.text.isNotEmpty() && shown &&
                                    (fronta.minMs <= 0 || (fronta.minElapsed(now) && fronta.waitingCount == 0))) {
                                    hideAt = 0; hide(); fronta.clear()
                                }
                        }
                    }
                }
            }
            if (hideAt in 1..System.currentTimeMillis()) { hideAt = 0; hide() }
            // tip až po titulcích kola a jen když se titulek neustaluje (jako vedlejší čtení na Androidu, `SideReads`)
            if (r is Helper.Read.Frame || r == Helper.Read.Same) {
                // vedlejší čtení (tip, roh, předměty, telefon) jen po ustálení titulku a nejvýš jedno za kolo – pomocník čte
                // obrázky po jednom, titulky mají přednost (jako `SideReads` na Androidu); kdo není na řadě, počká na další kolo
                if (tracker.isSettled) when (vedlejsi++ % 4) {
                    0 -> tip(System.currentTimeMillis())
                    1 -> roh(System.currentTimeMillis())
                    2 -> predmety(System.currentTimeMillis())
                    else -> if (!menuShown) tel?.tik(System.currentTimeMillis())
                }
                if (!menuShown) tel?.sleduj(System.currentTimeMillis())
            } else tel?.schovej()
            if (fronta.minMs > 0) when (val a = fronta.poll(System.currentTimeMillis())) {
                is ShowQueue.Action.Show -> { zobraz(a.value); zapis("QUEUE|next ${fronta.waitingCount}") }
                ShowQueue.Action.Hide -> hide()
                ShowQueue.Action.None -> {}
            }
            Thread.sleep(max(20L, INTERVAL_MS - (System.currentTimeMillis() - now)))
        }
    }
}
