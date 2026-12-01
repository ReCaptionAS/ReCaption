package cz.recaption.core

/**
 * Část telefonu ve hře (od 1.4.5, Adam 1. 12. 2026: „telefon vylepšit rovnou“, návrh `navrhy/telefon-sekce.md` v soukromém
 * repu): ve které aplikaci telefonu hráč je – podle sady ovládání vpravo dole ([CornerTracker], čte se už kvůli bráně
 * telefonu) a podle toho, co se v telefonu přečetlo ([PhoneRead]). Obojí musí sedět, jinak [NEZNAMA] = dnešní vzhled.
 * [code] jde do aplikace v TV (`"sekce"`); [NEZNAMA] se neposílá.
 */
enum class PhoneSection(val code: String) {
    NEZNAMA(""), DOMOV("domov"), PRIPOMINKY("pripominky"), SEZNAM("seznam"), KONVERZACE("konverzace"),
    SIT("sit"), PROFIL("profil"), CLANEK("clanek"), KONTAKTY("kontakty"), NASTAVENI("nastaveni");

    companion object {
        fun of(code: String?): PhoneSection? = values().firstOrNull { it != NEZNAMA && it.code == code }
    }
}

/**
 * Pravidlo sady ovládání vpravo dole: všechna [controls] tam jsou a žádné z [without] → telefon je v jedné z [sections]
 * (kterou přesně, rozhodne obsah). Tlačítka velkými písmeny jako ve hře („SCROLL“, „VIEW COMMENTS“).
 */
data class PhoneSectionRule(val controls: List<String>, val without: List<String> = emptyList(), val sections: List<PhoneSection>)

/**
 * Data hry o částech telefonu (profil hry, pole `telefon.sekce` – data GTA VI jsou v soukromém repu). Vzory řádků:
 * bez ohledu na velikost písmen, `*` = libovolný text, `#` = číslo („12“, „7K“, „1.2M“), ikona na začátku řádku se nepočítá.
 */
data class PhoneSectionSpec(
    /** Sady ovládání vpravo dole, první pasující platí. */
    val rules: List<PhoneSectionRule> = emptyList(),
    /** Značky obsahu: řádek, podle kterého se část pozná („All Contacts“ → kontakty, „Wallpaper“ → nastavení). */
    val marks: Map<PhoneSection, List<String>> = emptyMap(),
    /** Mezititulky v seznamech („Suggested“, „Messages“, „Third-Party Plugins“) – malým písmem, ne jako položka. */
    val heads: List<String> = emptyList(),
    /** Systémové štítky (konverzace: „Messages encrypted“, „* started a group chat“; síť: „Sponsored“) – uprostřed v oválku. */
    val labels: List<String> = emptyList(),
    /** Počet členů skupiny pod jménem konverzace („# Members“, „Members“) – podnadpis, ne zpráva. */
    val members: List<String> = emptyList(),
    /** Podpis článku („By *“). */
    val byline: List<String> = emptyList(),
    /** Počty v profilu účtu („# Followers“, „# Following“). */
    val counts: List<String> = emptyList(),
    /** Ikona druhu připomínky (hovor, zpravy, sit, clanek) → vzory podrobnosti pod jménem („Call“, „# new messages“). */
    val icons: Map<String, List<String>> = emptyMap(),
    /** Tlačítko ovládání, se kterým je dole v konverzaci nabízená (ještě neodeslaná) odpověď („SEND“). */
    val reply: String = "",
    /**
     * Pevné překlady textů telefonu: jazyk → vzor → překlad. V překladu `*` a `#` vloží zachycený text / číslo;
     * „a|b|c“ = tvary podle čísla (1 / 2–4 / jinak; jen pro češtinu a slovenštinu, jinde 1 / jinak).
     */
    val texts: Map<String, Map<String, String>> = emptyMap(),
) {
    val isEmpty: Boolean get() = rules.isEmpty()

    /**
     * Pevný překlad řádku telefonu, nebo null (pak přeloží překladač). [wild] = i vzory s `*` („By *“, „* started a group
     * chat“) – jen u odstavce, jehož druh je poznaný ([PhoneLook.kinds]); u běžné zprávy by „By the pier“ bylo „Autor: the pier“.
     */
    fun fixed(text: String, lang: Lang, wild: Boolean = true): String? {
        val words = texts[lang.code] ?: return null
        val t = PhoneSections.clean(text)
        for ((pattern, out) in words) {
            if (!wild && '*' in pattern) continue
            val m = PhoneSections.regex(pattern).matchEntire(t) ?: continue
            return PhoneSections.fill(pattern, out, m, lang)
        }
        return null
    }
}

/**
 * Vzhled jednoho čtení telefonu podle části ([PhoneSections.look]). Po odstavcích [PhoneRead.paragraphs]:
 * [kinds] druh (null = jako dnes): „stitek“ (systémový štítek uprostřed), „priloha“ (karta přílohy pod zprávou),
 * „odpoved“ (nabízená odpověď – tlačítko), „mezititulek“, „nadpis“ / „podpis“ (článek), „pocty“ (profil účtu),
 * „polozka“ (karta v seznamu); skryté: „podnadpis“ (počet členů – jde do [subtitle]) a „odesilatel“ (jméno odesílatele
 * ve skupině – jde do [senders] u další zprávy). [bodies] = text k překladu (bez jména odesílatele slitého se zprávou).
 */
data class PhoneLook(
    val section: PhoneSection,
    val title: String?,
    val subtitle: String?,
    val kinds: List<String?>,
    val senders: List<String?>,
    val speakers: List<String?>,
    val bodies: List<String>,
    val icons: List<String?>,
    val group: Boolean,
) {
    /** Odstavec se v panelu neukáže sám (je v nadpisu nebo u další zprávy). */
    fun hidden(i: Int): Boolean = kinds.getOrNull(i) in PhoneSections.HIDDEN

    /** Kdo píše příchozí zprávu [i] (rod 1. osoby): ve skupině odesílatel (null = nevíme), jinak nadpis konverzace. */
    fun speaker(i: Int, read: PhoneRead): String? =
        if (read.sides.getOrNull(i) != 'l' || read.attach.getOrNull(i) == true) null else if (group) speakers.getOrNull(i) else read.title

    /** Strana pro aplikaci v TV a panel (starší TV druh nezná – kreslí podle strany). */
    fun side(i: Int, orig: Char): Char = when (kinds.getOrNull(i)) {
        "stitek", "mezititulek", "nadpis", "podpis", "pocty" -> 's'
        "odpoved" -> 'p'
        "polozka" -> 'k'
        else -> orig
    }

    companion object {
        /** Dnešní vzhled (část neznámá). */
        fun plain(read: PhoneRead): PhoneLook = PhoneLook(PhoneSection.NEZNAMA, read.title, null, read.paragraphs.map { null },
            read.paragraphs.map { null }, read.paragraphs.map { null }, read.paragraphs, read.paragraphs.map { null }, false).withAuthor(read)
    }

    /**
     * Příspěvek v sociální síti: @účet autora nad textem příspěvku jako ve hře, ne jako nadpis úplně nahoře panelu (Adam
     * 1. 12. 2026: „jméno by to mohlo psát nad textem jako v originále“) – jde jako odesílatel prvního odstavce s textem
     * (panel i aplikace v TV ho kreslí tučně nad textem; starší TV „@účet: text“).
     */
    fun withAuthor(read: PhoneRead): PhoneLook {
        val name = read.title?.takeIf { read.feed && it.isNotBlank() } ?: return this
        val i = read.paragraphs.indices.firstOrNull { read.sides.getOrNull(it) != 'c' && read.paragraphs[it].isNotBlank() && kinds.getOrNull(it) == null }
            ?: return this
        return copy(title = null, senders = senders.indices.map { if (it == i) name else senders[it] })
    }
}

object PhoneSections {
    /** Druhy odstavců, které se v panelu neukážou samostatně. */
    val HIDDEN = setOf("podnadpis", "odesilatel")

    /** Druhy, které zná aplikace v TV (a panel na Androidu) – jiné se neposílají. */
    val KINDS = setOf("stitek", "priloha", "odpoved", "mezititulek", "nadpis", "podpis", "pocty", "polozka")

    /** Ikony druhu připomínky, které zná aplikace v TV. */
    val ICONS = setOf("hovor", "zpravy", "sit", "clanek")

    /** Řádek bez ikony na začátku a bez mezer navíc (ikona se čte jako „@“, „*“, „®“, „☆“…; @účet a #štítek zůstávají). */
    fun clean(text: String): String {
        var t = text.trim().replace(Regex("\\s+"), " ")
        // jen samotný znak ikony na začátku („★ Suggested“, „* All Contacts“), ne @účet
        if (t.length >= 3 && !t[0].isLetterOrDigit() && t[0] != '@' && t[0] != '#' && t[1] == ' ') t = t.substring(2)
        return t.trimStart { !it.isLetterOrDigit() && it != '@' && it != '#' && it != '$' && it != '(' && it != '\'' && it != '"' }.trimEnd()
    }

    /** Vzor řádku → regulární výraz (`*` = text, `#` = číslo s K/M). Vzorů je pár desítek – bez mezipaměti (i pro iPhone). */
    fun regex(pattern: String): Regex {
        val b = StringBuilder()
        for (part in Regex("[*#]|[^*#]+").findAll(pattern.trim())) b.append(when (part.value) {
            "*" -> "(.+?)"
            "#" -> "(\\d[\\d.,]*[KkMm]?)"
            else -> Regex.escape(part.value)
        })
        return Regex(b.toString(), RegexOption.IGNORE_CASE)
    }

    /** Řádek odpovídá některému ze vzorů. */
    fun matches(text: String, patterns: List<String>): Boolean {
        if (patterns.isEmpty()) return false
        val t = clean(text)
        return t.isNotEmpty() && patterns.any { regex(it).matches(t) }
    }

    /** Pevný překlad podle vzoru: `*` / `#` za zachycené kusy (v pořadí ze vzoru), tvar podle prvního čísla. */
    internal fun fill(pattern: String, out: String, m: MatchResult, lang: Lang): String {
        val marks = Regex("[*#]").findAll(pattern).map { it.value }.toList()
        val groups = m.groupValues.drop(1)
        val number = marks.indices.firstOrNull { marks[it] == "#" }?.let { groups.getOrNull(it) }
        var o = out
        if ('|' in o) {
            val forms = o.split('|')
            val n = number?.takeIf { it.all { c -> c.isDigit() } }?.toLongOrNull()
            o = if (lang.code == "cs" || lang.code == "sk") when {
                n == 1L -> forms[0]; n != null && n in 2..4 -> forms.getOrElse(1) { forms.last() }; else -> forms.last()
            } else if (n == 1L) forms[0] else forms.getOrElse(1) { forms.last() }
        }
        // zachycené kusy v pořadí: každý `*` / `#` v překladu bere další kus téhož druhu
        val stars = marks.indices.filter { marks[it] == "*" }.map { groups.getOrElse(it) { "" } }.iterator()
        val nums = marks.indices.filter { marks[it] == "#" }.map { groups.getOrElse(it) { "" } }.iterator()
        val sb = StringBuilder()
        for (c in o) when (c) {
            '*' -> sb.append(if (stars.hasNext()) stars.next() else "")
            '#' -> sb.append(if (nums.hasNext()) nums.next() else "")
            else -> sb.append(c)
        }
        return sb.toString().trim()
    }

    /** Jaká pravidla sady ovládání sedí (první pasující), nebo null. */
    fun rule(controls: List<String>?, spec: PhoneSectionSpec): PhoneSectionRule? {
        val c = controls?.map { it.trim().uppercase() }?.toSet()?.takeIf { it.isNotEmpty() } ?: return null
        return spec.rules.firstOrNull { r -> r.controls.all { it.uppercase() in c } && r.without.none { it.uppercase() in c } }
    }

    private fun lines(read: PhoneRead): List<String> = listOfNotNull(read.title) + read.paragraphs

    /**
     * Část podle obsahu (jen z toho, co se už přečetlo): karta s „N Notifications“ = domov, nadpis „Název (N)“ = připomínky,
     * příspěvek (@účet a srdíčka) = síť, značky z dat hry, seznam jmen s náhledy = seznam zpráv, bubliny = konverzace,
     * podpis „By …“ = článek. null = nevíme.
     */
    fun content(read: PhoneRead, spec: PhoneSectionSpec): PhoneSection? {
        if (read.card) return if (read.title?.let { PhoneCard.header(it) } != null) PhoneSection.PRIPOMINKY else PhoneSection.DOMOV
        val all = lines(read)
        // značky z dat hry (kontakty, nastavení, profil…) mají přednost před tvarem
        for (s in listOf(PhoneSection.KONTAKTY, PhoneSection.NASTAVENI, PhoneSection.PROFIL, PhoneSection.SEZNAM, PhoneSection.CLANEK)) {
            if (all.any { matches(it, spec.marks[s].orEmpty()) }) return s
        }
        if (all.any { matches(it, spec.counts) }) return PhoneSection.PROFIL
        if (read.feed) return PhoneSection.SIT
        if (read.names.count { it != null } >= PhoneScreen.LIST_MIN) return PhoneSection.SEZNAM
        // podpis článku mezi prvními odstavci a žádná bublina
        if (read.sides.none { it == 'p' || it == 'l' } && read.paragraphs.take(3).any { matches(it, spec.byline) }) return PhoneSection.CLANEK
        if (read.sides.any { it == 'p' } || (read.title != null && read.sides.any { it == 'l' })) return PhoneSection.KONVERZACE
        return null
    }

    /**
     * Část telefonu: sada ovládání vpravo dole ([controls], texty tlačítek; null = nevidět / stará) určí, kde hráč může
     * být, obsah ([content]) přesně kde. Spor, chybějící sada nebo data hry = [PhoneSection.NEZNAMA] (dnešní vzhled).
     */
    fun decide(controls: List<String>?, read: PhoneRead?, spec: PhoneSectionSpec?): PhoneSection {
        if (spec == null || spec.isEmpty || read == null) return PhoneSection.NEZNAMA
        val r = rule(controls, spec) ?: return PhoneSection.NEZNAMA
        val c = content(read, spec) ?: return PhoneSection.NEZNAMA
        return if (c in r.sections) c else PhoneSection.NEZNAMA
    }

    /**
     * Jméno odesílatele ve skupině: jen známé jméno (postava / místo z profilu hry nebo člen z nadpisu skupiny „Moses Watkins,
     * Jason, Lucia“ i s křestním jménem) – krátká zpráva s velkými písmeny („Not Much“) jménem není.
     */
    private fun senderLike(t: String, names: Collection<String>): Boolean = names.any { it.equals(t.trim(), ignoreCase = true) }

    /**
     * Vzhled čtení [read] pro část [section]: druhy odstavců, odesílatelé ve skupině, podnadpis, ikony připomínek.
     * [controls] = sada vpravo dole (nabízená odpověď jen se [PhoneSectionSpec.reply]), [names] = jména postav a míst
     * z profilu hry (odesílatel slitý se zprávou: „Moses Lmk how it goes“).
     */
    fun look(section: PhoneSection, read: PhoneRead, controls: List<String>?, spec: PhoneSectionSpec?, names: Collection<String> = emptyList()): PhoneLook {
        if (spec == null || section == PhoneSection.NEZNAMA) return PhoneLook.plain(read)
        val n = read.paragraphs.size
        val kinds = MutableList<String?>(n) { null }
        val senders = MutableList<String?>(n) { null }
        val speakers = MutableList<String?>(n) { null }
        val bodies = read.paragraphs.toMutableList()
        val icons = MutableList<String?>(n) { null }
        var title = read.title
        var subtitle: String? = null
        var group = false
        fun text(i: Int) = read.paragraphs[i]
        fun isText(i: Int) = read.sides.getOrNull(i) != 'c' && text(i).isNotBlank()
        when (section) {
            PhoneSection.KONVERZACE -> {
                // počet členů skupiny: slitý s nadpisem („Hit 'n' Run VC 12 Members“), nebo první odstavec pod ním („Members“)
                title?.let { t ->
                    val cut = spec.members.mapNotNull { p -> Regex("^(.+?)\\s+(" + regex(p).pattern + ")$", RegexOption.IGNORE_CASE).matchEntire(t) }.firstOrNull()
                    if (cut != null) { title = cut.groupValues[1].trim(); subtitle = cut.groupValues[2].trim() }
                }
                for (i in 0 until minOf(2, n)) if (subtitle == null && isText(i) && matches(text(i), spec.members)) { kinds[i] = "podnadpis"; subtitle = clean(text(i)) }
                group = subtitle != null || title?.contains(", ") == true
                // členové z nadpisu skupiny (bez „…“ na konci zkráceného nadpisu) a jejich křestní jména
                val members = title.orEmpty().split(", ").map { it.trim().trimEnd('.', '…').trim() }.filter { it.length >= 2 }
                val known = (names + members + members.map { it.substringBefore(' ') }).filter { it.length >= 2 }.distinct().sortedByDescending { it.length }
                var who: String? = null
                for (i in 0 until n) {
                    if (kinds[i] != null || !isText(i)) continue
                    val t = text(i).trim()
                    when {
                        matches(t, spec.labels) -> { kinds[i] = "stitek"; who = null }
                        read.attach.getOrNull(i) == true -> kinds[i] = "priloha"
                        read.sides.getOrNull(i) == 'p' -> who = null
                        group && read.sides.getOrNull(i) == 'l' -> {
                            val next = (i + 1 until n).firstOrNull { isText(it) }
                            // jméno odesílatele samostatně nad bublinou
                            if (next != null && read.sides.getOrNull(next) == 'l' && read.attach.getOrNull(next) != true &&
                                senderLike(t, known) && !matches(text(next), spec.labels)) {
                                kinds[i] = "odesilatel"; who = t; senders[next] = t
                            } else {
                                // jméno slité se zprávou („Moses Lmk how it goes“) – jen známé jméno z profilu hry
                                val pre = if (senders[i] != null) null else known.firstOrNull { k ->
                                    t.length > k.length + 3 && t.startsWith("$k ") && t.substring(k.length + 1).count { it.isLetter() } >= 3 }
                                if (pre != null) { senders[i] = pre; who = pre; bodies[i] = t.substring(pre.length + 1).trim() }
                                speakers[i] = senders[i] ?: who
                                if (senders[i] != null) who = senders[i]
                            }
                        }
                    }
                }
                // nabízená odpověď: poslední odstavec, vlastní, jen když ovládání nabízí odeslat
                val last = (0 until n).lastOrNull { isText(it) }
                if (last != null && spec.reply.isNotEmpty() && controls?.any { it.equals(spec.reply, ignoreCase = true) } == true &&
                    read.sides.getOrNull(last) == 'p' && kinds[last] == null) kinds[last] = "odpoved"
            }
            PhoneSection.SEZNAM -> for (i in 0 until n) if (isText(i) && read.names.getOrNull(i) == null && matches(text(i), spec.heads)) kinds[i] = "mezititulek"
            PhoneSection.KONTAKTY, PhoneSection.NASTAVENI -> for (i in 0 until n) if (isText(i))
                kinds[i] = if (matches(text(i), spec.heads)) "mezititulek" else "polozka"
            PhoneSection.CLANEK -> {
                val first = (0 until n).firstOrNull { isText(it) }
                for (i in 0 until n) if (isText(i) && matches(text(i), spec.byline)) kinds[i] = "podpis"
                if (first != null && kinds[first] == null && text(first).length <= 160) kinds[first] = "nadpis"
            }
            PhoneSection.SIT -> for (i in 0 until n) if (isText(i) && matches(text(i), spec.labels)) kinds[i] = "stitek"
            PhoneSection.PROFIL -> for (i in 0 until n) if (isText(i) && matches(text(i), spec.counts)) kinds[i] = "pocty"
            PhoneSection.PRIPOMINKY, PhoneSection.DOMOV -> for (i in 0 until n) {
                val detail = text(i).substringAfter(PhoneCard.SEP, "").ifEmpty { if (section == PhoneSection.DOMOV) "" else text(i) }
                icons[i] = spec.icons.entries.firstOrNull { (k, p) -> k in ICONS && matches(detail, p) }?.key
            }
            PhoneSection.NEZNAMA -> {}
        }
        return PhoneLook(section, title, subtitle, kinds, senders, speakers, bodies, icons, group).withAuthor(read)
    }
}

/**
 * Část telefonu v čase: první určení se bere hned (nová obrazovka), změna už ukázané části až po [CONFIRM] shodných
 * určeních po sobě – sada vpravo dole se čte zvlášť a při přechodu se o 1–2 s zpožďuje, vzhled pak nebliká.
 */
class PhoneSectionTracker {
    var shown: PhoneSection = PhoneSection.NEZNAMA
        private set
    private var pending: PhoneSection? = null
    private var count = 0

    /** Nové čtení stejného obsahu: vrací část, podle které se má kreslit. */
    fun update(s: PhoneSection): PhoneSection {
        if (s == shown) { pending = null; count = 0; return shown }
        if (shown == PhoneSection.NEZNAMA && s != PhoneSection.NEZNAMA) { shown = s; pending = null; count = 0; return shown }
        if (s == pending) count++ else { pending = s; count = 1 }
        if (count >= CONFIRM) { shown = s; pending = null; count = 0 }
        return shown
    }

    /** Nový obsah telefonu: část se bere hned (obsah ji potvrdil). */
    fun fresh(s: PhoneSection): PhoneSection { shown = s; pending = null; count = 0; return s }

    fun reset() { shown = PhoneSection.NEZNAMA; pending = null; count = 0 }

    companion object { const val CONFIRM = 2 }
}
