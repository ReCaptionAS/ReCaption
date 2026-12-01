package cz.recaption.core

/** Druh textu hry u hotového překladu – stejný anglický text může mít jako úkol jiný překlad (rozkaz) než jako replika. */
enum class ReadyKind(val code: Char) {
    /** Replika v titulcích. */
    LINE('r'),
    /** Úkol pod titulky (rozkaz, „Nastup do auta“). */
    OBJECTIVE('u'),
    /** Pokyn hry („Hold to view nearby locations“). */
    PROMPT('p'),
    /** Menu hry (pauza, mapa, popisy). */
    MENU('m'),
    /** Menu vpravo dole (nápovědy tlačítek). */
    CORNER('h'),
    /** Telefon ve hře (zprávy, upozornění). */
    PHONE('t'),
    /** Tipy hry. */
    TIP('i');

    companion object {
        fun of(c: Char): ReadyKind? = values().firstOrNull { it.code == c }
    }
}

/**
 * Hotové překlady celých textů jedné hry pro jednu dvojici jazyků (zdroj → cíl), přeložené předem (od 1.4.x).
 *
 * Nejsou v seznamu her ([GameListJson]) – ten nese jen jejich ohlášení (pole `hotovePreklady`: hra, zdroj, cíl, verze),
 * samotné překlady jsou samostatný soubor ke stažení `GET <server>/v1/hry/hotove/<hra>-<zdroj>-<cil>` ([GameListFetch.ready]).
 * Důvod: celý objem (desítky tisíc vět) by seznam her nafoukl přes jeho mez 2 MB (starší aplikace by pak nevzaly ani
 * seznam) a každé spuštění by četlo JSON s větami všech jazyků; takhle si hráč stáhne jen svou hru a svou dvojici jazyků
 * a starší aplikace o souboru nevědí.
 *
 * Tvar souboru (UTF-8, řádky, tabulátor mezi sloupci; prázdné řádky se přeskočí):
 * ```
 * #ReCaption hotove 1
 * #hra gta6
 * #zdroj en
 * #cil cs
 * #verze 3
 * r	f	klíč	překlad	[překlad pro ženu]
 * +	klíč varianty           ← jiné čtení téhož textu (chyba čtení), stejný překlad jako řádek nad ním
 * ```
 * - 1. sloupec = druh ([ReadyKind.code]: r replika, u úkol, p pokyn, m menu, h menu vpravo dole, t telefon, i tip),
 * - 2. sloupec = rod mluvčího, pro kterého je překlad napsaný (`m`, `f`, prázdný = bez rodu / neznámý),
 * - klíč = anglický text po [TextLogic.simplify] (malá písmena, bez diakritiky, interpunkce jako mezera) – na velikosti
 *   písmen, čárkách a apostrofech nezáleží; nezjednodušený klíč se zjednoduší při čtení,
 * - nepovinný 5. sloupec = překlad, když mluví žena (věty v 1. osobě s rodem).
 *
 * Hledání ([find]) je přesné po zjednodušení a pak „volné“ (u klíčů od [LOOSE_MIN] znaků): sjednocené časté chyby čtení
 * (`I`/`l`/`1`/`|` → l, `0` → o, `rn` → m, `vv` → w). Volný klíč, který by ukazoval na dva různé překlady, se vynechá.
 * Mapy se staví jednou při načtení (pod 1 s i pro 50 000 položek), hledání je pár hledání v HashMapě.
 */
class ReadyLines private constructor(
    val game: String,
    val source: String,
    val target: String,
    val version: Int,
    private val exact: Array<HashMap<String, Entry>>,
    private val loose: Array<HashMap<String, Entry>>,
    /** Počet klíčů (včetně variant čtení). */
    val size: Int,
) {
    /** Jeden hotový překlad: [text] (pro muže nebo bez rodu), [female] pro ženu, [gender] = pro koho je [text] psaný. */
    class Entry(val text: String, val female: String?, val gender: Gender?)

    /** Počty nalezených textů po druzích (pro záznam `PREKLAD|hotovy|…`); nepřesné při souběhu, stačí pro přehled. */
    private val hits = IntArray(ReadyKind.values().size)
    @Volatile private var misses = 0

    /** Klíč seznamu, ve kterém je ([key]). */
    val key: String get() = key(game, source, target)

    /**
     * Hotový překlad [text] jako druhu [kind] (null = kterýkoli, replika napřed), nebo null. [speaker] = rod mluvčího,
     * když je známý: ženě se dá ženský překlad, je-li; překlad psaný pro ženu se muži nedá (mužský tvar z něj
     * [Glossary.genders] neudělá) – pak se překládá jako dřív.
     */
    fun find(text: String, kind: ReadyKind? = null, speaker: Gender? = null, count: Boolean = true): String? =
        findKey(simple(text), kind, speaker, count)

    /** Jako [find], ale [k] už je po [TextLogic.simplify]; [count] = započítat do [logLine]. */
    fun findKey(k: String, kind: ReadyKind? = null, speaker: Gender? = null, count: Boolean = true): String? {
        if (k.isEmpty()) return null
        val order = ORDER[kind]!!
        var e: Entry? = null
        var at: ReadyKind? = null
        for (kd in order) { e = exact[kd.ordinal][k]; if (e != null) { at = kd; break } }
        if (e == null && k.length >= LOOSE_MIN) {
            val lk = loosen(k)
            for (kd in order) { e = loose[kd.ordinal][lk]; if (e != null) { at = kd; break } }
        }
        val out = when {
            e == null -> null
            speaker == Gender.F -> e.female ?: e.text
            speaker == Gender.M && e.gender == Gender.F -> null
            else -> e.text
        }
        if (count) { if (out != null && at != null) hits[at.ordinal]++ else misses++ }
        return out
    }

    /**
     * Je přečtený [text] celý v hotových překladech (každá část titulku; jméno mluvčího bez zkomolení, [StableLines.noise])?
     * Takový text je jistě přečtený správně – [SubtitleTracker] a [ObjectiveTracker] ho ukážou hned, bez čekání na druhé
     * shodné čtení (od 1.4.x). Do záznamu se nepočítá. [kind] = druh pro pořadí hledání (null = kterýkoli).
     */
    fun knows(text: String, kind: ReadyKind? = null): Boolean {
        val segs = TextLogic.segments(ButtonIcons.bare(text))
        if (segs.isEmpty()) return false
        return segs.all { s ->
            (s.speaker == null || StableLines.noise(s.speaker + ":") == 0) &&
                findKey(simple(s.body), kind, count = false) != null
        }
    }

    /** Řádek do záznamu: kolik textů se vzalo z hotových překladů (po druzích) a kolik ne. */
    fun logLine(): String = "PREKLAD|hotovy|$key|v$version|" +
        ReadyKind.values().joinToString(" ") { "${it.code}=${hits[it.ordinal]}" } + "|jinak=$misses|polozek=$size"

    /** Nalezeno celkem (všechny druhy). */
    val found: Int get() = hits.sum()

    companion object {
        const val HEADER = "#ReCaption hotove 1"
        /** Největší soubor, který se přijme (znaků). */
        const val MAX_SIZE = 24_000_000
        private const val MAX_LINES = 400_000
        private const val MAX_KEY = 600
        private const val MAX_TEXT = 800
        /** Volné hledání (sjednocené chyby čtení) jen u klíčů aspoň takhle dlouhých – u krátkých by se pletly různé texty. */
        const val LOOSE_MIN = 12
        private val ID = Regex("^[a-z0-9_]{1,32}$")
        private val LANG = Regex("^[a-z]{2,3}$")

        /** Pořadí druhů při hledání: napřed stejný druh, pak podobné; úkol (rozkaz) jen u úkolu a pokynu. */
        private val ORDER: Map<ReadyKind?, List<ReadyKind>> = mapOf(
                null to listOf(ReadyKind.LINE, ReadyKind.PHONE, ReadyKind.TIP, ReadyKind.MENU, ReadyKind.CORNER, ReadyKind.PROMPT, ReadyKind.OBJECTIVE),
                ReadyKind.LINE to listOf(ReadyKind.LINE, ReadyKind.PHONE, ReadyKind.TIP, ReadyKind.PROMPT, ReadyKind.MENU, ReadyKind.CORNER),
                ReadyKind.OBJECTIVE to listOf(ReadyKind.OBJECTIVE, ReadyKind.PROMPT, ReadyKind.LINE, ReadyKind.PHONE, ReadyKind.TIP, ReadyKind.MENU, ReadyKind.CORNER),
                ReadyKind.PROMPT to listOf(ReadyKind.PROMPT, ReadyKind.OBJECTIVE, ReadyKind.CORNER, ReadyKind.MENU, ReadyKind.TIP, ReadyKind.LINE, ReadyKind.PHONE),
                ReadyKind.MENU to listOf(ReadyKind.MENU, ReadyKind.CORNER, ReadyKind.TIP, ReadyKind.PROMPT, ReadyKind.LINE, ReadyKind.PHONE),
                ReadyKind.CORNER to listOf(ReadyKind.CORNER, ReadyKind.MENU, ReadyKind.PROMPT, ReadyKind.TIP, ReadyKind.LINE, ReadyKind.PHONE),
                ReadyKind.PHONE to listOf(ReadyKind.PHONE, ReadyKind.LINE, ReadyKind.TIP, ReadyKind.MENU, ReadyKind.CORNER, ReadyKind.PROMPT),
                ReadyKind.TIP to listOf(ReadyKind.TIP, ReadyKind.MENU, ReadyKind.PROMPT, ReadyKind.CORNER, ReadyKind.LINE, ReadyKind.PHONE),
        )

        fun key(game: String, source: String, target: String) = "$game-$source-$target"

        /**
         * Klíč po [TextLogic.simplify]; text, který už zjednodušený je (klíče ze souboru), se jen projde – rychlé
         * i na iPhonu, kde jsou regulární výrazy pomalé.
         */
        fun simple(t: String): String {
            var ok = t.isNotEmpty() && t[0] != ' ' && t[t.length - 1] != ' '
            if (ok) {
                var prevSpace = false
                for (c in t) {
                    val good = (c in 'a'..'z') || (c in '0'..'9') || (c == ' ' && !prevSpace)
                    if (!good) { ok = false; break }
                    prevSpace = c == ' '
                }
            }
            return if (ok) t else TextLogic.simplify(t)
        }

        /** Volný klíč: sjednocené časté chyby čtení obrazu (vstup už po [simple]). */
        fun loosen(k: String): String {
            val b = StringBuilder(k.length)
            var i = 0
            while (i < k.length) {
                val c = k[i]
                val n = if (i + 1 < k.length) k[i + 1] else ' '
                when {
                    c == 'r' && n == 'n' -> { b.append('m'); i += 2; continue }
                    c == 'v' && n == 'v' -> { b.append('w'); i += 2; continue }
                    c == 'i' || c == '1' || c == 'l' -> b.append('l')
                    c == '0' -> b.append('o')
                    else -> b.append(c)
                }
                i++
            }
            return b.toString()
        }

        /**
         * Přečte soubor hotových překladů. [game], [source], [target] = co se čekalo (jiná hlavička = null);
         * null kterýkoli = bez kontroly. Neplatný řádek se vynechá, neplatný celek = null. Nikdy nespadne.
         */
        fun parse(text: String, game: String? = null, source: String? = null, target: String? = null): ReadyLines? = try {
            parseOrNull(text, game, source, target)
        } catch (_: Throwable) { null }

        private fun parseOrNull(text: String, wantGame: String?, wantSource: String?, wantTarget: String?): ReadyLines? {
            if (text.length > MAX_SIZE || !text.startsWith(HEADER)) return null
            val head = HashMap<String, String>()
            val n = ReadyKind.values().size
            val exact = Array(n) { HashMap<String, Entry>() }
            // volné klíče: null v mapě = víc různých překladů (vynechá se na konci)
            val looseRaw = Array(n) { HashMap<String, Entry?>() }
            // stejné překlady (varianty čtení, stejné věty v různých druzích) jako jeden řetězec – méně paměti
            val texts = HashMap<String, String>()
            var last: Entry? = null
            var lastKind = -1
            var lines = 0
            var size = 0
            var start = 0
            while (start < text.length) {
                var end = text.indexOf('\n', start)
                if (end < 0) end = text.length
                val line = text.substring(start, if (end > start && text[end - 1] == '\r') end - 1 else end)
                start = end + 1
                if (++lines > MAX_LINES) break
                if (line.isEmpty()) continue
                if (line[0] == '#') {
                    val sp = line.indexOf(' ')
                    if (sp > 1) head[line.substring(1, sp)] = line.substring(sp + 1).trim()
                    continue
                }
                val cols = line.split('\t')
                if (cols[0] == "+") {
                    // varianta čtení předchozího řádku
                    val e = last ?: continue
                    val k = cols.getOrNull(1)?.takeIf { it.length <= MAX_KEY }?.let { simple(it) } ?: continue
                    if (k.isNotEmpty() && put(exact[lastKind], looseRaw[lastKind], k, e)) size++
                    continue
                }
                last = null
                if (cols.size < 4 || cols[0].length != 1) continue
                val kind = ReadyKind.of(cols[0][0]) ?: continue
                val gender = when (cols[1]) { "m" -> Gender.M; "f" -> Gender.F; "" -> null; else -> continue }
                val k = cols[2].takeIf { it.length <= MAX_KEY }?.let { simple(it) }?.takeIf { it.isNotEmpty() } ?: continue
                val tr = cols[3].trim().takeIf { it.isNotEmpty() && it.length <= MAX_TEXT } ?: continue
                val fem = cols.getOrNull(4)?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT }
                val e = Entry(texts.getOrPut(tr) { tr }, fem?.let { f -> texts.getOrPut(f) { f } }, gender)
                last = e; lastKind = kind.ordinal
                if (put(exact[kind.ordinal], looseRaw[kind.ordinal], k, e)) size++
            }
            val game = head["hra"]?.takeIf { ID.matches(it) } ?: return null
            val source = head["zdroj"]?.takeIf { LANG.matches(it) } ?: return null
            val target = head["cil"]?.takeIf { LANG.matches(it) } ?: return null
            val version = head["verze"]?.toIntOrNull()?.takeIf { it > 0 } ?: return null
            if (wantGame != null && wantGame != game) return null
            if (wantSource != null && wantSource != source) return null
            if (wantTarget != null && wantTarget != target) return null
            if (source == target) return null
            val loose = Array(n) { i ->
                val m = HashMap<String, Entry>()
                for ((lk, e) in looseRaw[i]) if (e != null && !exact[i].containsKey(lk)) m[lk] = e
                m
            }
            return ReadyLines(game, source, target, version, exact, loose, size)
        }

        /** Přidá klíč (první výskyt vyhrává – soubor je řazený podle četnosti); true = nový klíč. */
        private fun put(exact: HashMap<String, Entry>, loose: HashMap<String, Entry?>, k: String, e: Entry): Boolean {
            if (exact.containsKey(k)) return false
            exact[k] = e
            if (k.length >= LOOSE_MIN) {
                val lk = loosen(k)
                if (!loose.containsKey(lk)) loose[lk] = e
                else { val o = loose[lk]; if (o != null && o.text != e.text) loose[lk] = null }
            }
            return true
        }
    }
}

/**
 * Načtené hotové překlady v paměti (jeden soubor na hru a dvojici jazyků). Plní je platforma (Android `GameListUpdate`,
 * PC `SeznamHer`, iPhone most `Jadro`) z uloženého nebo staženého souboru; slovník překladu ([Glossary]) si je bere
 * podle zvolené hry a jazyků ([of]).
 */
object ReadyStore {
    @Volatile private var all: Map<String, ReadyLines> = emptyMap()

    /** Hotové překlady pro hru [game] a dvojici [source] → [target], nebo null. */
    fun of(game: String?, source: String, target: String): ReadyLines? =
        game?.let { all[ReadyLines.key(it, source, target)] }

    fun put(r: ReadyLines) { all = all + (r.key to r) }

    /**
     * Jediné načtené hotové překlady pro dvojici [source] → [target] (kterékoli hry), nebo null – pro univerzální profil,
     * když platforma načetla soubor odhadnuté hry (iPhone: Swift předá `hotoveNacti` s id odhadu).
     */
    fun single(source: String, target: String): ReadyLines? =
        all.values.filter { it.source == source && it.target == target }.singleOrNull()

    /** Je [text] v některých načtených hotových překladech ([ReadyLines.knows])? Pro iPhone (jeden načtený soubor). */
    fun knows(text: String, kind: ReadyKind? = null): Boolean = all.values.any { it.knows(text, kind) }

    fun remove(key: String) { all = all - key }

    /** Klíče načtených souborů ([ReadyLines.key]). */
    fun keys(): Set<String> = all.keys

    fun clear() { all = emptyMap() }

    /** Verze načteného souboru (0 = žádný) – do podpisu slovníku, ať se po novém souboru zahodí paměť překladů. */
    fun version(game: String?, source: String, target: String): Int = of(game, source, target)?.version ?: 0
}
