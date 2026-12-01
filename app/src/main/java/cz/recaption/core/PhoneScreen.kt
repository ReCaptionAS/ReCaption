package cz.recaption.core

/**
 * Telefon ve hře: zprávy, kontakty, sociální síť, zprávy z novin…) – překlad obsahu do panelu vedle
 * telefonu (od 0.97.95, volba Titulky → Hra „Překlad telefonu“, výchozí vypnuto). Podle dávky testera 3WMD-6WFC
 * (22. 11. 2026): pěšky / vsedě displej x 0,355–0,60, y 0,17–0,83, v autě vpravo; světle šedé pozadí, tmavé písmo
 * (vlastní zprávy bílé v modrých bublinách), řádek ~2,2 % výšky.
 */
/**
 * Přečtený telefon: odstavce, kde je jeho text (zlomky obrazu), u každého odstavce strana ([sides]: 'l' příchozí
 * bublina vlevo, 'p' vlastní bublina vpravo, 's' jiný text – seznam, článek) a nadpis (jméno nahoře uprostřed).
 */
data class PhoneRead(
    val paragraphs: List<String>, val left: Float, val top: Float, val right: Float, val bottom: Float,
    val sides: List<Char> = paragraphs.map { 's' }, val title: String? = null,
    /** U čáry ('c') obdélník obrázku ve hře (zlomky obrazu: vlevo, nahoře, vpravo, dole), jinak null (od 0.97.100). */
    val images: List<FloatArray?> = paragraphs.map { null },
    /** Karta upozornění na domovské obrazovce ([PhoneCard]): nadpis i odstavce se překládají (pevně, jinak překladačem). */
    val card: Boolean = false,
    /**
     * Kde je každý odstavec v telefonu (zlomky obrazu: vlevo, nahoře, vpravo, dole; u čáry null) a výška řádku písma –
     * pro překlad přímo přes původní text (od 0.97.110, volba „přes text v telefonu“).
     */
    val boxes: List<FloatArray?> = paragraphs.map { null },
    val lineH: Float = 0f,
    /** Příspěvek v sociální síti (od 0.97.114): [title] = @jméno autora, odstavce = jen text příspěvku. */
    val feed: Boolean = false,
    /**
     * Seznam konverzací (řádek = jméno kontaktu a pod ním náhled poslední zprávy): jméno ke každému odstavci, nebo null.
     * Jméno se nepřekládá a ukáže se před překladem náhledu („Jméno: …“) – dřív se překládalo slité s náhledem.
     */
    val names: List<String?> = paragraphs.map { null },
    /**
     * Příloha pod zprávou v konverzaci (karta s ikonou vlevo: místo na mapě, odkaz na článek) – není to zpráva kontaktu,
     * v panelu se ukáže se značkou a překládá se bez rodu mluvčího. Dřív splývala se zprávou nad sebou nebo vypadala jako další zpráva.
     */
    val attach: List<Boolean> = paragraphs.map { false },
    /** Natočení telefonu (sklon řádků, [PhoneScreen.tilt]; 0 = rovně) – překlad přes text se natočí stejně (od 1.00-rc21). */
    val tilt: Float = 0f,
    /** Kde je nadpis (zlomky obrazu; u natočeného telefonu střed otočený do obrazu) – pro [PhoneScreen.chatHeader]. */
    val titleBox: FloatArray? = null,
    /**
     * Záhlaví konverzace (od 1.4.3.11, Adam 1. 12. 2026): vedle jména nahoře kolečko s fotkou kontaktu ([PhoneScreen.chatHeader]).
     * Pak jsou odstavce bubliny, i když se vlastní (modrá) bublina v ztlumeném displeji barvou skoro nepozná.
     */
    val chat: Boolean = false,
)

object PhoneScreen {

    /**
     * Nápověda ovládání vpravo dole („SELECT ×“, „CONTROL Ⓛ / REEL IN Ⓡ“, „VIEW COMMENTS ×“) není telefon: telefon končí
     * nejvýš u 0,85 šířky, nápověda začíná od ~0,86. Dřív se četla jako telefon a překlad skákal přes originální ovládání
     * (majitel 24. 11. 2026, dávka 38K7-5K4G). Patří k menu vpravo dole, ne k telefonu.
     */
    fun controlHint(l: MenuLine, fullW: Int, fullH: Int): Boolean = l.left >= fullW * 0.86f && l.top >= fullH * 0.55f

    /** Mřížka pro poznání změny obsahu (6 × 6 políček přes pás) – beze změny se znovu nečte. */
    val GRID: List<FloatArray> = (0 until 6).flatMap { r -> (0 until 6).map { c ->
        val x = 0.30f + c * 0.105f; val y = 0.12f + r * 0.14f
        floatArrayOf(x, y, x + 0.05f, y + 0.06f)
    } }

    fun changed(a: IntArray?, b: IntArray?, limit: Int = 10): Boolean {
        if (a == null || b == null || a.size != b.size) return true
        return a.indices.any { kotlin.math.abs(a[it] - b[it]) > limit }
    }

    /** Jasy bodů v obdélníku (nejvýš 48 × 10 vzorků) z jasové roviny [gray] (0–255 v dolním bajtu) šířky [w]. */
    fun samples(gray: IntArray, w: Int, h: Int, left: Int, top: Int, right: Int, bottom: Int): IntArray {
        val x0 = left.coerceIn(0, w - 1); val x1 = right.coerceIn(x0 + 1, w)
        val y0 = top.coerceIn(0, h - 1); val y1 = bottom.coerceIn(y0 + 1, h)
        val sx = maxOf(1, (x1 - x0) / 48); val sy = maxOf(1, (y1 - y0) / 10)
        val out = ArrayList<Int>(512)
        var y = y0
        while (y < y1) { var x = x0; while (x < x1) { out += gray[y * w + x] and 0xFF; x += sx }; y += sy }
        return out.toIntArray()
    }

    private val TIME = Regex("^\\d{1,2}[:.]\\d{2}\\s*([ap]\\.?m\\.?)?$", RegexOption.IGNORE_CASE)
    private val NUMBERISH = Regex("^[^A-Za-z]*$")
    /**
     * Obecné názvy aplikací a stavový řádek – nepřekládají se. Značky aplikací konkrétní hry jsou data her
     * ([GameProfile.phoneApps], seznam her ke stažení) – [apps].
     */
    private val SKIP = setOf("back", "fitness", "contacts", "news", "weather",
        "settings", "gallery", "camera", "reminders", "notifications", "typing", "new message")

    private val SKIP_TIGHT = SKIP.map { it.replace(" ", "") }.toSet()

    /** Značky aplikací v telefonu ve hře ze seznamu her (malými písmeny, bez mezer) – zůstávají jako ve hře. */
    val apps: Set<String> get() = GameProfiles.catalog.phoneApps

    /** Řádek, který do překladu nepatří: čas, čísla a symboly, název aplikace, kousek (méně než 3 písmena). */
    fun junk(text: String): Boolean {
        val t = text.trim()
        if (t.count { it.isLetter() } < 3) return true
        if (TIME.matches(t) || NUMBERISH.matches(t) || likes(t)) return true
        // i s tečkami a ikonou kolem („••• Typing...“ pod konverzací – slévalo se s poslední zprávou, dávka NDNS-VQZ7)
        // čtečka občas vynechá mezeru („Newmessage“)
        return t.lowercase().trim { !it.isLetter() }.let { it in SKIP || it.replace(" ", "").let { k -> k in SKIP_TIGHT || k in apps } }
    }

    private val MARKS = Regex("^[?!.…¿¡ ]{1,8}$")

    /**
     * Zpráva jen z otazníků / vykřičníků („??“, „?!“ – dávka JJAG-MBQB, majitel: „chyběly tam otazníky“): není to kousek
     * textu, ale celá zpráva – do překladu jde beze změny (dřív ji [junk] zahodil, má méně než 3 písmena).
     */
    fun marks(text: String): Boolean = text.trim().let { t -> MARKS.matches(t) && t.any { it == '?' || it == '!' } }

    /**
     * Řádek se srdíčkem a komentáři pod příspěvkem v sociální síti („♡ 52K ◯ 6“ – čtečka ho čte „V52KD6“, „?484D6“,
     * „8KD5“; dávka 4KHZ-AJKC): krátký, s číslem a nejvýš 4 písmeny (ikony a K/M).
     */
    fun likes(text: String): Boolean {
        val t = text.trim()
        return t.length in 2..16 && t.any { it.isDigit() } && t.count { it.isLetter() } <= 4 && !TIME.matches(t)
    }

    /** Jméno autora příspěvku („@ThisThat“; čtečka před zavináč občas přidá kousek ikony: „G@Lambda_Bro_69“). */
    fun handle(text: String): String? {
        val t = text.trim()
        val at = t.indexOf('@')
        if (at !in 0..2) return null
        // modrá fajfka ověřeného účtu za jménem se čte jako „?“, „©“, „Ø“ (dávka J8KFNWVG: „@Jmeno?“ – příspěvek se pak
        // nepoznal a jméno se překládalo slité s textem)
        val name = t.substring(at).substringBefore(' ').let { n -> n.take(1) + n.drop(1).trimEnd { !it.isLetterOrDigit() && it != '_' } }
        return name.takeIf { n -> n.length >= 3 && n.drop(1).all { it.isLetterOrDigit() || it == '_' || it == '.' } }
    }

    /**
     * Tmavé písmo na světlém pozadí v telefonu (od 0.97.114): jako [TextPolarity.darkOnLight], navíc bílá karta příspěvku
     * v sociální síti (pozadí 210–230 podle jasu fotky nad ní – dřív se střídalo „telefon / není“ a překlad se neukázal):
     * světlé pozadí, nic světlejšího než pozadí a v rámečku opravdu tmavé písmo.
     */
    fun darkText(gray: IntArray): Boolean {
        if (TextPolarity.darkOnLight(gray)) return true
        if (gray.size < 20) return false
        val s = gray.sortedArray()
        val p10 = s[s.size / 10]; val med = s[s.size / 2]; val p90 = s[(s.size * 9) / 10]
        return (med >= 150 && p90 < 248 && p90 - med <= 25 && med - p10 >= 50) || dimText(s)
    }

    /**
     * Ztlumený displej (dávka 6RKU-RZW3: noc, postava stojí ve tmě nebo jde – hra telefon přitmaví, pozadí displeje má jas
     * jen 55–95 a písmo 25–60): stejnoměrné pozadí (90. percentil skoro jako medián) a písmo zřetelně tmavší. Dřív se
     * takový telefon vůbec nepoznal (všechny řádky „světlé písmo není“) a SMS ani seznam zpráv se nepřekládaly.
     * [s] = seřazené jasy.
     */
    private fun dimText(s: IntArray): Boolean {
        val p10 = s[s.size / 10]; val med = s[s.size / 2]; val p90 = s[(s.size * 9) / 10]
        return med in 45..150 && p90 - med <= maxOf(6, med / 8) && med - p10 >= maxOf(14, med * 27 / 100)
    }

    /**
     * Tmavé písmo na úplně bílé kartě (příspěvek v sociální síti za jasného displeje, dávka NDNS-VQZ7: pozadí 245–255,
     * 90. percentil 248–255 – [darkText] ho kvůli stropu 248 nebral a příspěvky se četly jen občas). Samotné nestačí:
     * stejně vypadá bílý titulek s tmavým obrysem přes přesvětlené nebe, proto ho [read] bere jen s dalším řádkem
     * se stejným levým okrajem a nad pásem titulků ([WHITE_B]).
     */
    fun whiteCard(gray: IntArray): Boolean {
        if (gray.size < 20) return false
        val s = gray.sortedArray()
        val p10 = s[s.size / 10]; val med = s[s.size / 2]; val p90 = s[(s.size * 9) / 10]
        return med >= 225 && p90 >= 248 && med - p10 >= 50
    }

    /** Hashtagy z textu příspěvku pryč („text #Neco #Jine“ → text a „#Neco #Jine“) – nepřekládají se, ukážou se za překladem. */
    fun hashtags(text: String): Pair<String, String> {
        val words = text.trim().split(Regex("\\s+"))
        val tags = words.filter { it.length >= 2 && it[0] == '#' }
        if (tags.isEmpty()) return text to ""
        return words.filter { it !in tags }.joinToString(" ").trim() to tags.joinToString(" ")
    }

    /**
     * Jméno autora bez zavináče: čtečka ho občas nepřečte („SomeUser_99“ nad fotkou). Jedno slovo aspoň 6 znaků
     * s velkým písmenem uvnitř, číslicí nebo podtržítkem.
     */
    fun bareHandle(text: String): String? {
        val t = text.trim().trimStart('<', '(', ' ')
        if (t.length < 6 || ' ' in t || !t.all { it.isLetterOrDigit() || it == '_' || it == '.' } || !t[0].isLetter()) return null
        return if (t.drop(1).any { it.isUpperCase() || it.isDigit() || it == '_' }) "@$t" else null
    }

    /** Modrost pozadí odstavce z barevných bodů (ARGB): průměr prostředních jasů (bez písma), b − (r + g) / 2; null = málo bodů. */
    fun blueness(argb: IntArray): Int? {
        if (argb.size < 12) return null
        val byLuma = argb.sortedBy { p -> ((p shr 16) and 0xFF) * 3 + ((p shr 8) and 0xFF) * 6 + (p and 0xFF) }
        val mid = byLuma.subList(byLuma.size * 3 / 10, maxOf(byLuma.size * 3 / 10 + 1, byLuma.size * 7 / 10))
        val r = mid.sumOf { (it shr 16) and 0xFF } / mid.size
        val g = mid.sumOf { (it shr 8) and 0xFF } / mid.size
        val b = mid.sumOf { it and 0xFF } / mid.size
        return b - (r + g) / 2
    }

    /**
     * Strana bubliny podle barvy (od 0.97.114, dávka 4KHZ-AJKC – podle odsazení vyšly všechny bubliny vlastní/modré):
     * vlastní zprávy jsou v modré bublině (sytě modrá s bílým písmem, nebo světle modrá s tmavým), příchozí šedé.
     * [blue] = [blueness] pozadí každého odstavce (u čáry null). Bez barev nebo u karty upozornění beze změny.
     */
    fun withBubbleColors(r: PhoneRead, blue: List<Int?>, lift: Int? = null): PhoneRead {
        if (r.card || r.feed || blue.size != r.paragraphs.size) return r
        val texts = r.sides.indices.filter { r.sides[it] != 'c' }
        if (texts.isEmpty() || texts.any { blue[it] == null }) return r
        // za denního světla hra tónuje obraz do žluta (dávka F6PV-UY39: světle modrá vlastní bublina −10, šedá příchozí −35,
        // obě pod [BLUE]) – SMS pak neměly bubliny vlevo / vpravo. Proto i o [BLUE_REL] modřejší než nejméně modrý odstavec.
        // nejméně modrý odstavec – bez odlehlé hodnoty (zelená cedule nad telefonem v autě, modrost −27 proti −5…−7 u bublin,
        // dávka V9XKEABM: proti ní vypadaly všechny bubliny jako vlastní)
        val sorted = texts.map { blue[it]!! }.sorted()
        // (jen jediná odlehlá hodnota mezi aspoň 5 odstavci – za dne bývá příchozí bublina jediná a o 25 méně modrá než vlastní)
        val least = if (sorted.size >= 5 && sorted[1] >= sorted[sorted.size / 2] - BLUE_OUTLIER && sorted[0] < sorted[sorted.size / 2] - BLUE_OUTLIER)
            sorted[1] else sorted.first()
        // ztlumený displej v noci (dávky V9XKEABM a GPYT64AS, v autě): vlastní bublina jen +5…+6, příchozí −6…−10 – rozdíl 11–15,
        // pod [BLUE_REL]; v konverzaci (jméno nahoře / kolečko s fotkou) stačí [BLUE_REL_DIM], když je bublina opravdu do modra
        val dim = r.chat || r.title != null
        val own = texts.filter { val b = blue[it]!!
            b >= BLUE || b - least >= BLUE_REL || (dim && b >= BLUE_DIM && b - least >= BLUE_REL_DIM) }
        // SMS, nebo jiná aplikace? (od 1.00-rc21, majitel: „neumíš poznat, co je sms a co ne“) – zprávy jsou v bublinách:
        // vlastní modrá, příchozí světlejší než pozadí displeje ([lift] = o kolik je okraj kolem textu světlejší než okraj
        // displeje). Nadpis nahoře mají i jiné aplikace (zprávy z novin), proto bez modré bubliny jen s bublinami příchozími.
        val chat = own.isNotEmpty() || r.chat || (r.title != null && (lift == null || lift >= BUBBLE_LIFT))
        val sides = r.sides.indices.map { i ->
            if (r.sides[i] == 'c') 'c' else if (i in own) 'p' else if (chat) 'l' else 's'
        }
        // modrá „příloha“ je vlastní široká bublina, ne karta
        return r.copy(sides = sides, attach = r.attach.indices.map { i -> r.attach[i] && i !in own })
    }

    /**
     * Řádek barevného snímku v rozsahu telefonu: [y] zlomek výšky, [frac] podíl modrých bodů sloupce (vlastní bublina),
     * [left]–[right] kde jsou (zlomky šířky), [light] = řádek bez textu, ale zřetelně světlejší než pozadí displeje
     * (příchozí – šedá – bublina bez textu; odhad, viz [withBlankBubbles]).
     */
    data class BlueRow(val y: Float, val frac: Float, val left: Float, val right: Float, val light: Float = 0f)

    /**
     * Bubliny bez textu (jen emoji – palec nahoru; dávka JJAG-MBQB, majitel: „chyběly tam palce“): čtečka v nich nic
     * nepřečte, ale bublina je vidět v barvách. Souvislý pás řádků s modrou ([BlueRow.frac] ≥ [BLANK_FRAC]) aspoň
     * na výšku řádku písma, který se nepřekrývá s žádným odstavcem s textem, je odstavec bez textu se stranou 'p' (vlastní)
     * a obrázkem ([PhoneRead.images]) – služba z něj vyřízne obrázek a ukáže ho v bublině (TV od aplikace 1.5.24).
     *
     * **Příchozí (šedá) bublina jen s emoji (odhad, 26. 11. 2026 – na skutečném zařízení neověřeno, majitel: „chyběl tam
     * palec jako samostatná bublina“, přijatá od druhé strany, ne vlastní):** vlastní bubliny jsou modré, ale příchozí
     * jsou jen šedé (viz [withBubbleColors]) – bez modré v nich nejde poznat prázdná vlastní bublina od prázdné příchozí.
     * Pás řádků bez textu, ale zřetelně světlejší než pozadí displeje ([BlueRow.light] ≥ [BLANK_FRAC]), který se nepřekrývá
     * s žádnou už nalezenou modrou bublinou (modrá má přednost), je odstavec se stranou 'l' (příchozí). Jen v konverzaci.
     */
    fun withBlankBubbles(r: PhoneRead, rows: List<BlueRow>): PhoneRead {
        if (r.card || r.feed || rows.size < 3 || r.lineH <= 0f || !(r.title != null || 'p' in r.sides || 'l' in r.sides)) return r
        fun runsOf(frac: (BlueRow) -> Float): List<FloatArray> {
            val out = ArrayList<FloatArray>()
            var start = -1
            for (i in 0..rows.size) {
                val on = i < rows.size && frac(rows[i]) >= BLANK_FRAC
                if (on && start < 0) start = i
                if (!on && start >= 0) {
                    val part = rows.subList(start, i)
                    out += floatArrayOf(part.minOf { it.left }, part.first().y, part.maxOf { it.right }, part.last().y)
                    start = -1
                }
            }
            return out
        }
        val texts = r.boxes.indices.mapNotNull { i -> r.boxes[i]?.takeIf { r.paragraphs[i].isNotBlank() } }
        val margin = r.lineH * 0.2f
        fun valid(b: FloatArray) = b[3] - b[1] >= r.lineH && b[3] - b[1] <= r.lineH * 4 &&
            texts.none { t -> b[1] < t[3] + margin && b[3] > t[1] - margin }
        val blue = runsOf { it.frac }.filter(::valid).map { it to 'p' }
        // příchozí jen tam, kde není modrá (modrá bublina by se jinak brala dvakrát)
        val light = runsOf { it.light }.filter(::valid)
            .filter { lr -> blue.none { (b, _) -> b[1] < lr[3] && lr[1] < b[3] } }.map { it to 'l' }
        val blank = (blue + light).sortedBy { it.first[1] }
        if (blank.isEmpty()) return r
        data class E(val top: Float, val text: String, val side: Char, val image: FloatArray?, val box: FloatArray?, val name: String?, val attach: Boolean)
        val all = r.paragraphs.indices.map { i ->
            E(r.boxes.getOrNull(i)?.get(1) ?: r.images.getOrNull(i)?.get(1) ?: -1f, r.paragraphs[i], r.sides[i], r.images.getOrNull(i),
                r.boxes.getOrNull(i), r.names.getOrNull(i), r.attach.getOrNull(i) == true)
        }.toMutableList()
        for ((b, side) in blank) {
            // za poslední odstavec, který je nad bublinou (odstavce bez místa – čáry – zůstávají, kde jsou)
            val at = all.indexOfLast { it.top in 0f..b[1] } + 1
            all.add(at, E(b[1], "", side, b, b, null, false))
        }
        return r.copy(paragraphs = all.map { it.text }, sides = all.map { it.side }, images = all.map { it.image },
            boxes = all.map { it.box }, names = all.map { it.name }, attach = all.map { it.attach })
    }

    /**
     * Záhlaví konverzace (od 1.4.3.11, Adam 1. 12. 2026: „nejde detekovat SMS třeba podle kolečka s fotkou vpravo nahoře?“):
     * vpravo od jména nahoře je kolečko s fotkou kontaktu – jediná souvislá skvrna velká zhruba jako 1–2 výšky řádku, zřetelně
     * jiná než pozadí záhlaví. Měřeno na dávkách V9XKEABM, GPYT64AS (v autě, ztlumený displej: pozadí záhlaví ~65, fotka 5–35)
     * a J8KFNWVG (pěšky, telefon natočený ~0,1). [luma] = jas bodu celého obrazu (null = mimo čtený výřez).
     * Bez nadpisu nebo místa nadpisu false.
     */
    fun chatHeader(r: PhoneRead, fullW: Int, fullH: Int, luma: (Int, Int) -> Int?): Boolean {
        val tb = r.titleBox ?: return false
        if (r.card || r.feed || fullW <= 0 || fullH <= 0) return false
        val lh = (r.lineH * fullH).coerceAtLeast(6f)
        val cx = (tb[0] + tb[2]) / 2f * fullW; val cy = (tb[1] + tb[3]) / 2f * fullH
        // u dvouřádkového nadpisu skupiny je fotka u horního řádku
        val rowY = if ((tb[3] - tb[1]) * fullH > lh * 1.6f) tb[1] * fullH + lh * 0.6f else cy
        val x0 = (tb[2] * fullW + lh).toInt(); val x1 = (r.right * fullW + lh * 3.5f).toInt().coerceAtMost(fullW - 1)
        if (x1 - x0 < lh * 2) return false
        val half = (lh * 1.3f).toInt()
        fun yAt(x: Int) = (rowY + r.tilt * (x - cx)).toInt()
        // pozadí záhlaví hned vpravo od jména (dál už může být fotka nebo rámeček telefonu)
        val near = ArrayList<Int>()
        for (x in (tb[2] * fullW + lh * 0.3f).toInt()..(tb[2] * fullW + lh * 1.5f).toInt())
            for (dy in -(lh * 0.3f).toInt()..(lh * 0.3f).toInt()) luma(x, yAt(x) + dy)?.let { near += it }
        if (near.size < 10) return false
        near.sort()
        val bg = near[near.size / 2]
        val thr = maxOf(20, bg * 3 / 10)
        fun ink(x: Int, dy: Int) = luma(x, yAt(x) + dy)?.let { kotlin.math.abs(it - bg) >= thr } ?: true
        // pravý okraj displeje: první sloupce „jiné“ skoro celou výškou (rámeček telefonu, za ním scéna) – fotka má nad sebou
        // a pod sebou pozadí záhlaví
        var end = x1
        var run = 0
        for (x in x0..x1) {
            run = if ((-half..half).count { ink(x, it) } >= (2 * half + 1) * 0.85f) run + 1 else 0
            if (run >= lh * 0.5f) { end = x - run; break }
        }
        if (end - x0 < lh) return false
        // řádky „jiné“ skoro celou šířkou (okraj displeje nad záhlavím, hrana záhlaví) se nepočítají
        val rowsOk = (-half..half).filter { dy -> (x0..end).count { ink(it, dy) } < (end - x0 + 1) * 0.5f }
        // sloupce: kolik bodů se liší od pozadí a jak vysoko / nízko
        val cnt = IntArray(end - x0 + 1); val lo = IntArray(cnt.size) { Int.MAX_VALUE }; val hi = IntArray(cnt.size) { Int.MIN_VALUE }
        for (x in x0..end) for (dy in rowsOk) {
            if (ink(x, dy)) { val k = x - x0; cnt[k]++; lo[k] = minOf(lo[k], dy); hi[k] = maxOf(hi[k], dy) }
        }
        val need = maxOf(2, (lh * 0.3f).toInt())
        val runs = ArrayList<IntArray>()
        var start = -1
        for (k in 0..cnt.size) {
            val on = k < cnt.size && cnt[k] >= need
            if (on && start < 0) start = k
            if (!on && start >= 0) { runs += intArrayOf(start, k - 1); start = -1 }
        }
        // drobnosti (šum, kousek písmene) se nepočítají, ani pás až na konec (rámeček telefonu, který nebyl tmavý celou výškou –
        // žlutý kryt telefonu pěšky, dávka J8KFNWVG)
        val big = runs.filter { it[1] - it[0] + 1 >= lh * 0.4f && it[1] < cnt.size - 1 }
        if (big.size != 1) return false
        val (a, b) = big[0].let { it[0] to it[1] }
        val w = b - a + 1
        val h = (a..b).maxOf { hi[it] } - (a..b).minOf { lo[it] } + 1
        return w >= lh * 0.6f && w <= lh * 2.4f && h >= lh * 0.6f && h <= lh * 2.4f && w <= h * 1.8f && h <= w * 1.8f
    }

    /**
     * Telefon z řádků OCR (souřadnice v pixelech celého obrazu [fullW]×[fullH]): otevřený je, když aspoň [MIN_DARK]
     * řádky mají tmavé písmo na světlém pozadí ([dark]) a leží pod sebou ve sloupci široké nejvýš 0,3 obrazu;
     * pak se berou všechny řádky v tom sloupci (i bílé v modrých bublinách) od 14 řádků nad prvním tmavým řádkem (jméno nahoře, pod ním i vysoká fotka příspěvku)
     * po 16 řádků pod posledním (mezi nimi bývá fotka), shora dolů. Nový odstavec po mezeře větší než 0,8 řádku nebo při jiném levém okraji
     * (bubliny vlevo a vpravo). null = telefon není otevřený / nic ke čtení. Tmavé aplikace (fitness, počasí) zatím ne.
     */
    fun read(lines: List<MenuLine>, fullW: Int, fullH: Int, area: PhoneArea, dark: (MenuLine) -> Boolean): PhoneRead? =
        read(lines, fullW, fullH, area, { false }, dark)

    /**
     * Sklon telefonu: o kolik bodů se levý okraj textu posouvá na jeden bod výšky (pěšky drží postava telefon šikmo –
     * dávka 3WMD-6WFC: levý okraj řádků seznamu ujede shora dolů o 60 bodů na 390, tj. −0,16; v autě je telefon rovně).
     * Medián sklonu mezi dvojicemi řádků aspoň 3 řádky od sebe; bere se jen sklon 0,03–0,3, po kterém se víc řádků
     * sejde na stejném levém okraji než bez něj. 0 = rovně / nejde určit.
     */
    fun slant(c: List<MenuLine>): Float {
        if (c.size < 4) return 0f
        val lh = c.map { it.bottom - it.top }.sorted()[c.size / 2].coerceAtLeast(1)
        val slopes = ArrayList<Float>()
        for (i in c.indices) for (j in c.indices) {
            val dy = c[j].top - c[i].top
            if (dy >= lh * 3) slopes += (c[j].left - c[i].left).toFloat() / dy
        }
        if (slopes.size < 3) return 0f
        slopes.sort()
        val k = slopes[slopes.size / 2]
        if (kotlin.math.abs(k) < 0.03f || kotlin.math.abs(k) > 0.3f) return 0f
        val y0 = c.minOf { it.top }
        fun aligned(q: Float): Int {
            val xs = c.map { it.left - q * (it.top - y0) }
            return xs.maxOf { x -> xs.count { kotlin.math.abs(it - x) <= lh * 0.4f } }
        }
        return if (aligned(k) > aligned(0f)) k else 0f
    }

    /**
     * Jako [read], navíc [white] = řádek s tmavým písmem na úplně bílé kartě ([whiteCard]). Šikmo držený telefon se
     * napřed narovná ([slant]) – jinak levé okraje řádků neseděly a seznam, odstavce i strany bublin se četly špatně.
     * [area] = telefon této hry z profilu (pravý okraj širokého pásu).
     */
    fun read(lines: List<MenuLine>, fullW: Int, fullH: Int, area: PhoneArea, white: (MenuLine) -> Boolean, dark: (MenuLine) -> Boolean): PhoneRead? {
        // jas se měří v původním obraze (rámečky čtečky), až pak se řádky narovnávají
        val d = lines.map { dark(it) }
        val w = lines.indices.map { !d[it] && white(lines[it]) }
        val a = tilt(lines.filterIndexed { i, l -> (d[i] || w[i]) && !junk(l.text) })
        if (a == 0f) return sheared(lines, fullW, fullH, d, w, area)
        // natočený telefon (chůze, dávka 6RKU-RZW3 – řádky skloněné o 0,07–0,13): rámečky čtečky jsou kolem šikmých řádků,
        // takže se překrývaly (článek z 23 řádků = 20 „odstavců“, obsah se nikdy nepotvrdil). Řádky se otočí zpátky
        // kolem středu textu, přečtou se jako rovný telefon a místa odstavců se otočí zase do obrazu.
        val cx = lines.map { (it.left + it.right) / 2f }.sorted()[lines.size / 2]
        val cy = lines.map { (it.top + it.bottom) / 2f }.sorted()[lines.size / 2]
        val cos = 1f / kotlin.math.sqrt(1f + a * a); val sin = a * cos
        val sa = kotlin.math.abs(sin); val det = (cos * cos - sa * sa).coerceAtLeast(0.3f)
        val flat = lines.map { l ->
            val bw = (l.right - l.left).toFloat(); val bh = (l.bottom - l.top).toFloat()
            // skutečná šířka a výška řádku z rámečku kolem natočeného obdélníku
            val ww = ((bw * cos - bh * sa) / det).coerceIn(1f, bw)
            val hh = ((bh * cos - bw * sa) / det).coerceIn(maxOf(1f, bh * 0.35f), bh)
            val dx = (l.left + l.right) / 2f - cx; val dy = (l.top + l.bottom) / 2f - cy
            val x = cx + dx * cos + dy * sin; val y = cy - dx * sin + dy * cos
            l.copy(left = Math.round(x - ww / 2), right = Math.round(x + ww / 2), top = Math.round(y - hh / 2), bottom = Math.round(y + hh / 2))
        }
        val r = sheared(flat, fullW, fullH, d, w, area) ?: return null
        // zpátky do obrazu (zlomky): střed se otočí, velikost zůstane
        fun back(x: Float, y: Float): Pair<Float, Float> {
            val dx = x * fullW - cx; val dy = y * fullH - cy
            return (cx + dx * cos - dy * sin) / fullW to (cy + dx * sin + dy * cos) / fullH
        }
        fun turn(b: FloatArray?): FloatArray? = b?.let {
            val (x, y) = back((it[0] + it[2]) / 2f, (it[1] + it[3]) / 2f)
            val hw = (it[2] - it[0]) / 2f; val hh = (it[3] - it[1]) / 2f
            floatArrayOf(x - hw, y - hh, x + hw, y + hh)
        }
        val corners = listOf(back(r.left, r.top), back(r.right, r.top), back(r.left, r.bottom), back(r.right, r.bottom))
        return r.copy(left = corners.minOf { it.first }, top = corners.minOf { it.second }, right = corners.maxOf { it.first },
            bottom = corners.maxOf { it.second }, boxes = r.boxes.map { turn(it) }, images = r.images.map { turn(it) }, tilt = a,
            titleBox = turn(r.titleBox))
    }

    /**
     * Natočení telefonu z řádků čtečky ([MenuLine.angle]): medián sklonu delších řádků (aspoň 8 znaků), aspoň 3 a většina
     * blízko mediánu; bere se 0,03–0,35. 0 = rovně nebo čtečka sklon nedává (pak jen [slant]).
     */
    fun tilt(c: List<MenuLine>): Float {
        val a = c.filter { it.text.trim().length >= 8 && it.angle != 0f }.map { it.angle }.sorted()
        if (a.size < 3) return 0f
        val m = a[a.size / 2]
        if (kotlin.math.abs(m) < 0.03f || kotlin.math.abs(m) > 0.35f) return 0f
        return if (a.count { kotlin.math.abs(it - m) <= 0.04f } * 10 >= a.size * 6) m else 0f
    }

    /** Jako [read] nad (už narovnanými) řádky; [d] / [w] = tmavé písmo / bílá karta po řádcích (měřené v původním obraze). */
    private fun sheared(lines: List<MenuLine>, fullW: Int, fullH: Int, d: List<Boolean>, w: List<Boolean>, area: PhoneArea): PhoneRead? {
        val k = slant(lines.filterIndexed { i, l -> (d[i] || w[i]) && !junk(l.text) })
        if (k == 0f) return straight(lines, fullW, fullH, { l -> lines.indexOfFirst { it === l }.let { it >= 0 && w[it] } },
            { l -> lines.indexOfFirst { it === l }.let { it >= 0 && d[it] } }, area, clipTop = true)
        val y0 = lines.map { it.top }.sorted()[lines.size / 2]
        fun dx(y: Float) = k * (y - y0)
        // šikmý řádek má rámeček tím vyšší, čím je delší (krátké jméno 21 bodů, dlouhý řádek 29–37) – mezery mezi řádky pak
        // mizely a odstavce se slévaly; o kolik na bod šířky, se změří z řádků samých (medián mezi dvojicemi s rozdílem
        // šířky aspoň 60 bodů) a výška se o to zmenší, střed zůstává
        val grow = ArrayList<Float>()
        for (a in lines) for (b in lines) {
            val dw = (b.right - b.left) - (a.right - a.left)
            if (dw >= 60) grow += ((b.bottom - b.top) - (a.bottom - a.top)).toFloat() / dw
        }
        val g = if (grow.size < 3) 0f else grow.sorted()[grow.size / 2].coerceIn(0f, 0.2f)
        val adj = lines.map { l ->
            val s = dx(l.top.toFloat()).let { Math.round(it) }
            val h = l.bottom - l.top
            val h2 = Math.round(h - (l.right - l.left) * g).coerceIn((h * 0.5f).toInt().coerceAtLeast(1), h)
            val top = l.top + (h - h2) / 2
            l.copy(left = l.left - s, right = l.right - s, top = top, bottom = top + h2)
        }
        val r = straight(adj, fullW, fullH, { l -> adj.indexOfFirst { it === l }.let { it >= 0 && w[it] } },
            { l -> adj.indexOfFirst { it === l }.let { it >= 0 && d[it] } }, area) ?: return null
        // místa odstavců zpátky do šikmého obrazu (překlad přes text, barva bubliny)
        fun shift(b: FloatArray?) = b?.let { val s = dx((it[1] + it[3]) / 2f * fullH) / fullW
            floatArrayOf(it[0] + s, it[1], it[2] + s, it[3]) }
        return r.copy(boxes = r.boxes.map { shift(it) }, titleBox = shift(r.titleBox))
    }

    private fun straight(lines: List<MenuLine>, fullW: Int, fullH: Int, white: (MenuLine) -> Boolean, dark: (MenuLine) -> Boolean,
                         area: PhoneArea, clipTop: Boolean = false): PhoneRead? {
        if (fullW <= 0 || fullH <= 0) return null
        // řádek uříznutý pravým okrajem čteného pásu není telefon, ale nápis ve scéně (světelná tabule u silnice vedle telefonu
        // v autě se četla jako telefon a schovala kartu upozornění, dávka 4KHZ-AJKC)
        val clipped = fullW * area.band.right - 4
        val strict = lines.filter { it.right < clipped && dark(it) && !junk(it.text) }
        // bílá karta: jen řádky nad pásem titulků, které mají souseda se stejným levým okrajem (titulky jsou na střed)
        val pale = lines.filter { it !in strict && it.right < clipped && it.bottom <= fullH * WHITE_B && !junk(it.text) && white(it) }
        // řádek se srdíčky pod příspěvkem (do překladu nepatří, ale je to spolehlivá známka příspěvku)
        val hearts = lines.filter { likes(it.text) && (dark(it) || white(it)) }
        val cand = strict + pale + hearts
        val dark0 = strict + pale.filter { w -> cand.any { c -> c !== w && kotlin.math.abs(c.left - w.left) <= (w.bottom - w.top) &&
            kotlin.math.abs(c.top - w.top) <= (w.bottom - w.top) * 4 } }
        // jednořádkový příspěvek: stačí jeden řádek, když jsou hned pod ním srdíčka se stejným levým okrajem
        val need = if (dark0.size == 1 && dark0[0].let { d -> hearts.any { c -> kotlin.math.abs(c.left - d.left) <= (d.bottom - d.top) &&
                c.top > d.top && c.top - d.bottom <= (d.bottom - d.top) * 2 } }) 1 else MIN_DARK
        if (dark0.size < need) return null
        val lh0 = dark0.map { it.bottom - it.top }.sorted()[dark0.size / 2]
        // levý okraj telefonu = okraj, u kterého začíná nejvíc tmavých řádků (bubliny vlevo, text příspěvku); tmavý nápis ve scéně
        // vlevo od telefonu (cedule „PREPAID TOLLS“ nad telefonem v autě, dávka 4KHZ-AJKC) se nebere – dřív byl nahoře jako nesmyslný
        // řádek a posunul levý okraj, takže všechny bubliny vypadaly jako vlastní (vpravo)
        val edge = dark0.maxWith(compareBy<MenuLine>({ d -> dark0.count { kotlin.math.abs(it.left - d.left) <= lh0 } }, { -it.left })).left
        // a nic daleko vpravo od toho okraje: tmavý nápis na světlé ceduli za telefonem („TRAVEL C“ na budově vpravo nahoře,
        // dávka F6PV-UY39) dřív roztáhl sloupec přes 0,3 obrazu – příspěvek v sociální síti se pak vůbec nečetl a nad
        // konverzací byl nesmyslný nadpis „Cestování c“. Vlastní bublina vpravo začíná nejvýš ~0,15 obrazu od okraje.
        val darkLines = dark0.filter { it.left >= edge - lh0 * 1.5f && it.left <= edge + fullW * 0.2f && it.right <= edge + fullW * 0.3f }
        if (darkLines.size < need) return null
        val left = darkLines.minOf { it.left }; val right = darkLines.maxOf { it.right }
        if (right - left > fullW * 0.3f) return null
        val w = right - left
        val lh = darkLines.map { it.bottom - it.top }.sorted()[darkLines.size / 2]
        val top = darkLines.minOf { it.top } - lh * 14; val bottom = darkLines.maxOf { it.bottom } + lh * 16
        val colAll = lines.filter { l -> l.left >= left - lh * 1.5f && l.right <= right + w / 4 && l.top >= top && l.bottom <= bottom }
            .sortedBy { it.top }
        // sociální síť (od 0.97.114): příspěvek = @jméno, text a řádek se srdíčky; co je nad jménem (konec předchozího příspěvku)
        // a pod srdíčky (místo, kousek dalšího příspěvku dole na displeji) se nebere – majitel: „ignoroval bych ten kousek dalšího“
        var feedName: String? = null
        var from = 0; var to = colAll.size
        // jméno autora: se zavináčem, nebo bez něj jedno „slepené“ slovo, pod kterým je fotka (mezera přes 4 řádky)
        // jméno bez zavináče jen mimo střed (autor příspěvku je u levého okraje): jméno konverzace nahoře uprostřed (název
        // aplikace nad skoro prázdnou konverzací, dávky V9XKEABM a GPYT64AS) se dřív bralo jako autor a konverzace se ukázala jako příspěvek
        val allL = colAll.minOfOrNull { it.left } ?: 0; val allR = colAll.maxOfOrNull { it.right } ?: 0
        fun centered(l: MenuLine) = l.left - allL > (allR - allL) * 0.15f &&
            kotlin.math.abs((l.left + l.right) / 2f - (allL + allR) / 2f) < (allR - allL) * 0.15f
        fun author(i: Int): String? = handle(colAll[i].text) ?: bareHandle(colAll[i].text)?.takeIf {
            !centered(colAll[i]) && i + 1 < colAll.size && colAll[i + 1].top - colAll[i].bottom > (colAll[i].bottom - colAll[i].top) * 4 }
        val likesAt = colAll.indices.firstOrNull { i -> likes(colAll[i].text) && (0 until i).any { author(it) != null } }
        // řádek se srdíčky čtečka někdy nepřečte: pak se bere jen první odstavec pod jménem (pod ním bývá místo a další příspěvek)
        var firstOnly = false
        if (likesAt != null) {
            val h0 = (0 until likesAt).last { author(it) != null }
            feedName = author(h0)
            from = h0 + 1; to = likesAt
        } else colAll.indices.firstOrNull { author(it) != null && ' ' !in colAll[it].text.trim() }?.let { h0 ->   // jen samotné jméno na řádku
            if (h0 + 1 < colAll.size) { feedName = author(h0); from = h0 + 1; firstOnly = true }
        }
        // název aplikace jako jméno konverzace nahoře (zprávy od aplikace, dávky V9XKEABM a GPYT64AS): zůstává jako
        // nadpis (nepřekládá se), jinak by nadpisem byl systémový štítek pod ním
        val col0 = colAll.subList(from, to).filterIndexed { i, l -> !junk(l.text) || marks(l.text) ||
            (i == 0 && feedName == null && l.text.trim().lowercase().replace(" ", "") in apps) }
        if (col0.isEmpty()) return null
        // řádek napůl schovaný pod jménem nahoře (konverzace odrolovaná – horní půlka písmen je pod lištou se jménem): čtečka
        // z něj dělá nesmyslná slova, která se slila s první zprávou (dávka 6RKU-RZW3). Pozná se
        // tak, že začíná hned pod jménem (mezera pod 0,3 řádku), mezi jménem a první zprávou je jinak volno. Jen u rovně drženého
        // telefonu – u šikmého jsou rámečky řádků vyšší a mezery mezi nimi mizí
        val col = if (clipTop && feedName == null && col0.size >= 3 && col0[0].text.trim().length <= 30 &&
            col0[0].right - col0[0].left < (col0.maxOf { it.right } - col0.minOf { it.left }) / 2 && col0[1].top - col0[0].bottom < (col0[0].bottom - col0[0].top) * 0.3f &&
            kotlin.math.abs((col0[0].left + col0[0].right) / 2f - (col0.minOf { it.left } + col0.maxOf { it.right }) / 2f) <
                (col0.maxOf { it.right } - col0.minOf { it.left }) * 0.12f) col0.filterIndexed { i, _ -> i != 1 } else col0
        class Para(val text: StringBuilder, var left: Int, var right: Int, var lines: Int, val divider: Boolean = false,
                   val imgTop: Int = 0, val imgBottom: Int = 0, var top: Int = 0, var bottom: Int = 0, val first: String = "") {
            /** Poslední řádek odstavce (vlevo, vpravo, počet znaků) – nadpis skupiny na dva řádky. */
            var lastL = left; var lastR = right; var lastN = text.length
        }
        val paras = ArrayList<Para>()
        // rozestup řádků uvnitř odstavce (středy řádků, ne mezera mezi rámečky): u natočeného telefonu je mezera mezi
        // rámečky velmi citlivá na to, jak těsně čtečka rámeček zakreslí – o pár bodů těsnější rámečky a jedna bublina SMS
        // se rozpadla na kusy po řádcích, o pár bodů volnější a dvě bubliny se slily (dávka 9S7X-VQFN). Rozestup středů
        // se s rámečky nemění: uvnitř bubliny ~1 řádek, mezi bublinami skoro dvojnásobek.
        val pitch = rowPitch(col, lh)
        var prev: MenuLine? = null
        for (l in col) {
            val p = prev
            val h = l.bottom - l.top
            // práh podle typické výšky řádku (medián [lh], ne výšky zrovna tohoto řádku): jméno v seznamu konverzací
            // bývá tučné a o pár bodů jinak vysoké než náhled zprávy pod ním, takže se stejná dvojice řádků jednou
            // slila a podruhé ne (dávka 845E-5DJ3: stejný nehybný seznam dával snímek od snímku jinak odstavců,
            // 4 skutečné zprávy se tak v překladu rozpadly na ~11 „bublin“ – jméno a náhled zůstaly dvěma kusy).
            val gapSplit = p != null && l.top - p.bottom > lh * 0.8f
            val step = if (p == null) 0f else (l.top + l.bottom - p.top - p.bottom) / 2f
            val newPara = p == null || kotlin.math.abs(l.left - p.left) > lh * 1.2f ||
                (if (pitch > 0f) (gapSplit && step > pitch * PITCH_SPLIT) || step > pitch * PITCH_SURE else gapSplit)
            // velká mezera (víc než 4 řádky) = obrázek (příspěvek v sociální síti, fotka v konverzaci) → čára (od 0.97.98)
            // (i podle rozestupu středů – těsné rámečky natočeného telefonu dělaly „obrázky“ mezi běžnými bublinami)
            if (p != null && l.top - p.bottom > h * 4 && (pitch <= 0f || step > pitch * PITCH_IMAGE)) paras += Para(StringBuilder(), l.left, l.right, 0, divider = true,
                imgTop = p.bottom + h / 2, imgBottom = l.top - h / 2)
            if (newPara) paras += Para(StringBuilder(l.text.trim()), l.left, l.right, 1, top = l.top, bottom = l.bottom, first = l.text.trim())
            else paras.last().let { q -> q.text.append(' ').append(l.text.trim()); q.left = minOf(q.left, l.left); q.right = maxOf(q.right, l.right); q.lines++
                q.bottom = maxOf(q.bottom, l.bottom); q.lastL = l.left; q.lastR = l.right; q.lastN = l.text.trim().length }
            prev = l
        }
        if (firstOnly) paras.indexOfFirst { !it.divider }.let { i -> if (i >= 0) { val keep = paras[i]; paras.clear(); paras += keep } }
        // místo pod příspěvkem („Some Beach“ za ikonou špendlíku), když čtečka nepřečte jméno autora ani srdíčka: poslední
        // jednořádkový název hned za odstavcem s hashtagem do překladu nepatří (střídal se s čistým čtením a překlad poblikával)
        if (feedName == null && paras.size >= 2 && paras.last().let { q -> !q.divider && q.lines == 1 &&
                nameLike(q.text.toString().trimStart { !it.isLetter() }) } && '#' in paras[paras.size - 2].text) paras.removeAt(paras.size - 1)
        if (paras.isEmpty()) return null
        val colL = col.minOf { it.left }; val colR = col.maxOf { it.right }
        val colW = (colR - colL).coerceAtLeast(1); val colC = (colL + colR) / 2f
        // nadpis: první odstavec, krátký řádek uprostřed (jméno v konverzaci, „Messages“…); u skupiny dva řádky – jména
        // a pod nimi počet členů (dávka V9XKEABM: dřív nadpis nebyl a jména s počtem členů se překládala jako zpráva)
        fun titleLike(q: Para) = q.lines in 1..2 && q.text.length <= (if (q.lines == 1) 30 else 50) &&
            kotlin.math.abs((q.left + q.right) / 2f - colC) < colW * 0.15f && (if (q.lines == 1) q.left - colL > colW * 0.15f
                // dva řádky: i druhý (krátký, počet členů) na střed – dvouřádková vlastní bublina má druhý řádek u svého levého okraje
                else q.lastN <= 20 && kotlin.math.abs((q.lastL + q.lastR) / 2f - colC) < colW * 0.1f && q.lastL - colL > colW * 0.15f)
        // jméno skupiny a počet členů pod ním jako dva odstavce (natočený telefon – řádky na střed mají jiný levý okraj, dávka
        // J8KFNWVG): oba na střed a těsně pod sebou → jeden nadpis (dlouhé jméno skupiny skoro přes celou šířku začíná u okraje)
        if (feedName == null && paras.size > 2 && paras[0].lines == 1 && paras[1].lines == 1 && !paras[0].divider && !paras[1].divider &&
            paras[0].text.length <= 50 && kotlin.math.abs((paras[0].left + paras[0].right) / 2f - colC) < colW * 0.1f &&
            titleLike(paras[1]) && paras[1].text.length <= 20 && paras[1].top - paras[0].bottom < lh * 0.8f) {
            val a0 = paras[0]; val a1 = paras.removeAt(1)
            a0.text.append(' ').append(a1.text); a0.lines = 2; a0.lastL = a1.left; a0.lastR = a1.right; a0.lastN = a1.text.length
            a0.left = minOf(a0.left, a1.left); a0.right = maxOf(a0.right, a1.right); a0.bottom = maxOf(a0.bottom, a1.bottom)
        }
        // samotný řádek vysoko nad nadpisem (cedule u silnice nad telefonem v autě, dávka V9XKEABM):
        // nad jménem konverzace v telefonu nic není, takže to do telefonu nepatří (dřív kvůli němu nebyl nadpis a modrost
        // zelené cedule udělala ze všech bublin vlastní)
        if (feedName == null && paras.size > 2 && paras[0].lines == 1 && !paras[0].divider && !paras[1].divider && !titleLike(paras[0]) && titleLike(paras[1]) &&
            paras[1].top - paras[0].bottom > lh * 2) paras.removeAt(0)
        val first = paras.first()
        val title = feedName ?: first.text.toString().takeIf { paras.size > 1 && !first.divider && titleLike(first) }
        val titleBox = if (title != null && feedName == null) floatArrayOf(first.left.toFloat() / fullW, first.top.toFloat() / fullH,
            first.right.toFloat() / fullW, first.bottom.toFloat() / fullH) else null
        val body = if (title != null && feedName == null) paras.drop(1) else paras
        if (body.isEmpty()) return null
        // vlastní zpráva = bublina zarovnaná vpravo (začíná daleko od levého okraje); s ní je to konverzace a ostatní
        // odstavce jsou příchozí bubliny vlevo, jinak obyčejný text (seznam, článek); přesněji podle barvy ([withBubbleColors])
        val onRight = body.map { !it.divider && feedName == null && it.left - colL > colW * 0.25f }
        val chat = onRight.any { it }
        val sides = body.indices.map { i -> if (body[i].divider) 'c' else if (onRight[i]) 'p' else if (chat) 'l' else 's' }
        // seznam konverzací: aspoň [LIST_MIN] odstavce o dvou řádcích, první řádek krátké jméno (bez věty) – jméno zvlášť
        val named = body.map { b -> b.first.takeIf { !chat && feedName == null && !b.divider && b.lines == 2 && nameLike(it) } }
        // v seznamu i kontakt s náhledem jen z emoji (čtečka náhled nepřečte → jeden řádek): jméno se nepřekládá (dřív se
        // jméno ze dvou běžných slov přeložilo, dávka 6RKU-RZW3)
        val names0 = if (named.count { it != null } >= LIST_MIN) body.indices.map { i ->
            named[i] ?: body[i].first.takeIf { !body[i].divider && body[i].lines == 1 && nameLike(it) }
        } else named.map { null }
        // příloha: krátký odstavec odsazený o ikonu (1,2–2,6 řádku od levého okraje sloupce) těsně pod zprávou u levého okraje
        // (dávka NDNS-VQZ7: zpráva x 770, karta x 805–811, mezera 10–20 px při řádku ~20 px); vlastní širokou bublinu,
        // která začíná podobně, vyřadí barva ([withBubbleColors])
        val lhB = body.filter { !it.divider }.map { (it.bottom - it.top) / it.lines.coerceAtLeast(1) }.sorted().let { if (it.isEmpty()) 1 else it[it.size / 2] }
        val attach0 = body.indices.map { i ->
            val b = body[i]; val prev = body.getOrNull(i - 1)
            (title != null || chat) && feedName == null && names0.all { it == null } && !b.divider && b.lines <= 3 && prev != null && !prev.divider &&
                b.left - colL >= lhB * 1.2f && b.left - colL <= lhB * 2.6f && prev.left - colL <= lhB * 0.6f && b.top - prev.bottom <= lhB * 1.6f
        }
        val (texts0, kept0) = cut(body.indices.map { i ->
            val t = body[i].text.toString()
            names0[i]?.let { t.removePrefix(it).trim() } ?: t
        }, newestLast = chat)
        // čára jen mezi texty: ne na začátku, na konci ani dvě za sebou
        val keep = kept0.indices.filter { k ->
            sides[kept0[k]] != 'c' || (k > 0 && k < kept0.size - 1 && sides[kept0[k - 1]] != 'c')
        }
        val texts = keep.map { texts0[it] }; val kept = keep.map { kept0[it] }
        if (texts.none { it.isNotBlank() }) return null
        // obrázek přes celou šířku sloupce (bubliny bývají užší než fotka – o kus širší, ale ne za telefon)
        val images = kept.map { i ->
            val b = body[i]
            if (!b.divider || b.imgBottom - b.imgTop < 8) null
            else floatArrayOf((colL - colW * 0.04f).coerceAtLeast(0f) / fullW, b.imgTop.toFloat() / fullH,
                (colR + colW * 0.04f).coerceAtMost(fullW.toFloat()) / fullW, b.imgBottom.toFloat() / fullH)
        }
        val boxes = kept.map { i -> body[i].takeIf { !it.divider }?.let { b ->
            floatArrayOf(b.left.toFloat() / fullW, b.top.toFloat() / fullH, b.right.toFloat() / fullW, b.bottom.toFloat() / fullH) } }
        return PhoneRead(texts, colL.toFloat() / fullW, col.minOf { it.top }.toFloat() / fullH,
            colR.toFloat() / fullW, col.maxOf { it.bottom }.toFloat() / fullH, kept.map { sides[it] }, title, images,
            boxes = boxes, lineH = col.map { it.bottom - it.top }.sorted()[col.size / 2].toFloat() / fullH, feed = feedName != null,
            names = kept.map { names0[it] }, attach = kept.map { attach0[it] }, titleBox = titleBox)
    }

    /** Jméno kontaktu v seznamu konverzací: 1–3 slova, nejvýš 22 znaků, velké písmeno nebo @ na začátku, žádný konec věty. */
    fun nameLike(text: String): Boolean {
        val t = text.trim()
        if (t.length !in 2..22 || t.split(' ').size > 3 || t.count { it.isLetter() } < 2) return false
        return (t[0].isUpperCase() || t[0] == '@') && t.last() !in ".!?…,:"
    }

    /**
     * Nejvýš [MAX_CHARS] znaků (panel vedle telefonu): celé odstavce, v konverzaci ([newestLast]) ty nejnovější (dole),
     * jinak od začátku; jediný dlouhý se zkrátí na hranici slova. Vrací texty a jejich původní pořadí.
     */
    fun cut(paras: List<String>, newestLast: Boolean = false): Pair<List<String>, List<Int>> {
        val order = if (newestLast) paras.indices.reversed() else paras.indices
        val keep = ArrayList<Int>()
        var n = 0
        var single: String? = null
        for (i in order) {
            val p = paras[i]
            if (n + p.length <= MAX_CHARS) { keep += i; n += p.length; continue }
            if (keep.isEmpty()) { keep += i; single = p.take(MAX_CHARS).substringBeforeLast(' ') + " …" }
            break
        }
        keep.sort()
        return keep.map { if (single != null) single else paras[it] } to keep
    }

    /**
     * Panel s překladem vedle telefonu: vpravo od něj, když je telefon v levé části (pěšky), jinak vlevo (v autě vpravo);
     * široký 0,24, shora od telefonu, dole nejníž 0,80 (pod tím titulky).
     */
    fun panel(r: PhoneRead): FloatArray {
        val w = 0.24f
        val top = (r.top - 0.03f).coerceIn(0.08f, 0.5f)
        val phoneL = r.left - 0.03f; val phoneR = r.right + 0.03f
        return if ((r.left + r.right) / 2f < 0.58f && phoneR + w <= 0.97f) floatArrayOf(phoneR, top, phoneR + w, 0.80f)
        else floatArrayOf((phoneL - w).coerceAtLeast(0.02f), top, phoneL.coerceAtLeast(0.02f + w), 0.80f)
    }

    /**
     * Telefon jako ve hře (od 1.4-rc13, hlášení W8C273UV): panel vedle telefonu velký jako jeho displej [display]
     * (zlomky obrazu; z brány [PhoneGate.quad], jinak z textu). Vpravo od telefonu, když je střed displeje vlevo od
     * [PhoneArea.panelSide], jinak vlevo; mezera [SHAPE_GAP], dole nejníž [PhoneArea.panelBottom].
     */
    fun shapePanel(r: PhoneRead, display: FloatArray, area: PhoneArea): FloatArray {
        val w = (display[2] - display[0]).coerceIn(0.14f, 0.3f)
        val top = display[1].coerceIn(0.03f, 0.5f)
        val bottom = display[3].coerceIn(top + 0.2f, area.panelBottom)
        // strana podle středu displeje (hranice z profilu hry, ať panel nepřeskakuje ze strany na strany)
        val right = (display[0] + display[2]) / 2f < area.panelSide && display[2] + SHAPE_GAP + w <= 0.98f
        return if (right) floatArrayOf(display[2] + SHAPE_GAP, top, display[2] + SHAPE_GAP + w, bottom)
        else { val x1 = (display[0] - SHAPE_GAP).coerceAtLeast(0.02f + w); floatArrayOf(x1 - w, top, x1, bottom) }
    }

    /** Displej telefonu odhadem z textu (bez brány): text a okraj kolem. */
    fun displayOf(r: PhoneRead): FloatArray = floatArrayOf(r.left - 0.012f, r.top - 0.04f, r.right + 0.012f, r.bottom + 0.04f)

    /**
     * Výška odstavce v panelu [shapePanel] (0 = nahoře, 1 = dole): horní okraj [box] odstavce v displeji [display];
     * null = nevíme (čára, obrázek).
     */
    fun shapeY(box: FloatArray?, display: FloatArray): Float? {
        if (box == null || box.size < 4) return null
        val h = display[3] - display[1]
        if (h <= 0f) return null
        return ((box[1] - display[1]) / h).coerceIn(0f, 1f)
    }

    const val SHAPE_GAP = 0.015f

    /** Podíl modrých bodů v řádku sloupce telefonu, od kterého je v řádku vlastní bublina. */
    const val BLANK_FRAC = 0.12f
    const val MIN_DARK = 2
    const val LIST_MIN = 3
    /** Bílá karta se bere jen nad touto výškou obrazu (pod ní jsou titulky). */
    const val WHITE_B = 0.80f
    /** Modrost pozadí, od které je bublina vlastní (šedá ~0, světle modrá ~20, sytě modrá ~50 – dávka 4KHZ-AJKC). */
    const val BLUE = 10
    /** Výchozí bubliny překladu telefonu (0xRRGGBB): vlastní sytě modrá, příchozí světle modrošedá (dřív šedá do růžova). */
    const val OWN_COLOR = 0x3A78D8
    const val IN_COLOR = 0x9DB2D2
    /** Vlastní bublina proti nejméně modrému odstavci v téže konverzaci (tónovaný obraz, [withBubbleColors]). */
    const val BLUE_REL = 15
    /** Ztlumený displej v konverzaci: vlastní bublina aspoň [BLUE_DIM] modrá a o [BLUE_REL_DIM] modřejší než příchozí. */
    const val BLUE_REL_DIM = 11
    const val BLUE_DIM = 3
    /** Odstavec o tolik méně modrý než medián se do „nejméně modrého“ nepočítá (barevný nápis ve scéně, ne bublina). */
    const val BLUE_OUTLIER = 15
    /** O kolik je bublina příchozí zprávy světlejší než pozadí displeje (jas; ve hře ~12–20, ztlumený displej ~6). */
    const val BUBBLE_LIFT = 3
    /**
     * O kolik musí být řádek světlejší než odhadnuté pozadí displeje, aby šlo o příchozí (šedou) bublinu bez textu
     * ([BlueRow.light], [withBlankBubbles]) – vyšší než [BUBBLE_LIFT], protože se srovnává s odhadem pozadí z celého
     * snímku, ne s těsným okrajem textu. Odhad, na skutečném zařízení neověřeno – proto VYPNUTO (256 = jas nikdy
     * nestačí; revize 1.4-rc2: světlý pás bez textu, třeba fotka nebo lišta, by se ukázal jako obrázek v bublině).
     * Zapnout (původně 16) až po ověření na dávce snímků s příchozí bublinou jen s emoji.
     */
    const val BLANK_LIGHT_LIFT = 256
    const val MAX_CHARS = 700

    /** Nový odstavec, když je mezera mezi rámečky velká a zároveň rozestup středů aspoň tolikrát větší než v odstavci. */
    const val PITCH_SPLIT = 1.3f
    /** Nový odstavec vždy, když je rozestup středů aspoň tolikrát větší než v odstavci (i když se rámečky skoro dotýkají). */
    const val PITCH_SURE = 1.8f
    /** Obrázek (čára) mezi odstavci jen při rozestupu středů aspoň tolikrát větším než v odstavci (a velké mezeře). */
    const val PITCH_IMAGE = 4f

    /**
     * Typický rozestup středů sousedních řádků uvnitř odstavce (body; [col] seřazené shora): dolní čtvrtina rozestupů
     * řádků se stejným levým okrajem. 0 = nejde určit (málo dvojic, nebo jsou skoro všechny řádky samostatné – seznam
     * jednořádkových zpráv; pak platí jen mezera mezi rámečky jako dřív). Výška písma pro tu kontrolu se odhaduje
     * ze šířky znaků ([fontHeight]), ne z výšky rámečků – ta je u natočeného telefonu právě nespolehlivá.
     */
    fun rowPitch(col: List<MenuLine>, lh: Int): Float {
        val fh = fontHeight(col)
        if (fh <= 0f) return 0f
        val d = col.zipWithNext().filter { (a, b) -> kotlin.math.abs(b.left - a.left) <= lh * 1.2f }
            .map { (a, b) -> (b.top + b.bottom - a.top - a.bottom) / 2f }.filter { it > fh * 0.5f }.sorted()
        if (d.size < 3) return 0f
        val p = d[d.size / 4]
        return if (p > fh * PITCH_MAX) 0f else p
    }

    /** Rozestup řádků v odstavci nejvýš tolik výšek písma (víc = dolní čtvrtina jsou mezery mezi odstavci). */
    const val PITCH_MAX = 1.8f

    /** Odhad výšky písma (body) z průměrné šířky znaku delších řádků (aspoň 8 znaků); 0 = málo řádků. */
    fun fontHeight(col: List<MenuLine>): Float {
        val w = col.filter { it.text.trim().length >= 8 }.map { (it.right - it.left).toFloat() / it.text.trim().length }.sorted()
        if (w.size < 2) return 0f
        return w[w.size / 2] * 2.1f
    }
}

/**
 * Obsah telefonu v čase: nový obsah se ukáže po dvou podobných čteních (čtečka čte tentýž text pokaždé trochu jinak),
 * stejný obsah se znovu nepřekládá; zmizí po [MISSES] čteních bez telefonu.
 *
 * Porovnání je po odstavcích a snese kolísání čtečky (dávka NDNS-VQZ7, 23. 11. 2026 – seznam zpráv a konverzace se
 * 15 s nepřeložily, protože počet odstavců mezi čteními kolísal 5/6/7 a dvě „stejná“ čtení po sobě nepřišla): mezery
 * se nepočítají, odstavec jednou slitý a jednou rozdělený je tentýž, potvrzení stačí při shodě [CONFIRM] odstavců.
 * Nový odstavec (i krátká nová zpráva) je vždy změna.
 */
class PhoneTracker {
    private var shown: List<String> = emptyList()
    private var pending: List<String>? = null
    private var misses = 0
    private var pendingMisses = 0

    data class Result(val paragraphs: List<String>, val changed: Boolean)

    val current: List<String> get() = shown

    /** Čeká se na druhé (potvrzující) čtení – služba pak čte znovu hned, ne až po 3 s. */
    val waiting: Boolean get() = pending != null

    /** Ukázaný obsah při posledním čtení chyběl – služba čte znovu hned, ať starý překlad nevisí další 3 s. */
    val missing: Boolean get() = misses > 0

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** Tentýž odstavec přečtený dvakrát: podobný a skoro stejně dlouhý (krátká zpráva přilepená na konec je nový text). */
    private fun alike(x: String, y: String) =
        kotlin.math.abs(x.length - y.length) <= maxOf(1, maxOf(x.length, y.length) / 25) && TextLogic.similar(x, y)

    /** [whole] = [parts] za sebou (odstavec jednou slitý, jednou rozdělený): rozdíl nejvýš třetina nejkratší části. */
    private fun joined(parts: List<String>, whole: String): Boolean {
        val run = parts.joinToString("")
        return alike(run, whole) && TextLogic.levenshtein(run, whole) <= parts.minOf { it.length } / 3
    }

    /** Kolik odstavců z [b] je i v [a]: stejný / podobný, slitý ze 2–3 sousedních v [a], nebo část odstavce z [a] rozděleného v [b]. */
    private fun known(a: List<String>, b: List<String>): Int {
        if (a.isEmpty()) return 0
        var n = 0
        for (i in b.indices) {
            val p = b[i]
            val hit = a.any { alike(it, p) } ||
                a.indices.any { j -> (2..3).any { k -> j + k <= a.size && joined(a.subList(j, j + k), p) } } ||
                (2..3).any { k -> (maxOf(0, i - k + 1)..minOf(i, b.size - k)).any { from -> a.any { joined(b.subList(from, from + k), it) } } }
            if (hit) n++
        }
        return n
    }

    fun update(read: List<String>): Result {
        val r = read.map(::norm).filter { it.isNotEmpty() }   // čáry místo obrázků se neporovnávají
        // čtení jen se značkami bez písmen (plocha telefonu s ikonami) je jako čtení bez textu – dřív starý překlad
        // zůstal viset, dokud se telefon nezavřel (hlášení majitele 29. 11. 2026, GTA: Domů na telefonu)
        if (r.isEmpty()) {
            // jedno čtení bez telefonu (rozmazaný snímek, jas karty na hranici) rozpracovaný obsah neruší – dřív se tak
            // příspěvky v sociální síti nikdy nepotvrdily (dávka 4KHZ-AJKC)
            if (++pendingMisses >= MISSES) { pending = null; pendingMisses = 0 }
            if (shown.isEmpty()) return Result(shown, false)
            if (++misses < MISSES) return Result(shown, false)
            shown = emptyList(); misses = 0
            return Result(shown, true)
        }
        misses = 0; pendingMisses = 0
        val s = shown.map(::norm).filter { it.isNotEmpty() }
        // nic nového a nic nechybí = stejný obsah
        if (s.isNotEmpty() && known(s, r) == r.size && known(r, s) == s.size) { pending = null; return Result(shown, false) }
        val p = pending
        // nový obsah, když nic není ukázané: ukázat hned po prvním čtení (od 0.97.134 jen krátký – náhled zprávy vpravo dole;
        // od 1.00-rc21 každý, dávka 6RKU-RZW3: SMS v autě se ukázaly až po 4–5 s, protože čtečka četla konverzaci pokaždé
        // trochu jinak a potvrzení trvalo; další čtení obsah jen zpřesní a stejné odstavce se znovu nepřekládají)
        if (shown.isEmpty() && p == null) { shown = read; return Result(shown, true) }
        // nová zpráva v otevřené konverzaci (všechno ukázané je dál vidět a přibyl nejvýš [QUICK_PARAS] odstavce) – hned
        if (s.isNotEmpty() && known(r, s) == s.size && r.size - known(s, r) in 1..QUICK_PARAS) {
            pending = null; shown = read; return Result(shown, true)
        }
        // úplně jiná obrazovka (jiná konverzace, ze seznamu do konverzace a zpět – z ukázaného zbyla nejvýš třetina): hned,
        // jako když nic ukázané není (dávka JJAG-MBQB, majitel: „mění se to po moc dlouhé době“ – nová konverzace čekala
        // na dvě shodná čtení 4–7 s)
        if (s.isNotEmpty() && known(s, r) * 3 <= r.size && known(r, s) * 3 <= s.size) {
            pending = null; shown = read; return Result(shown, true)
        }
        val q = p?.map(::norm)?.filter { it.isNotEmpty() }
        if (q == null || known(q, r) < r.size * CONFIRM || known(r, q) < q.size * CONFIRM) { pending = read; return Result(shown, false) }
        pending = null
        shown = read
        return Result(shown, true)
    }

    fun reset() { shown = emptyList(); pending = null; misses = 0; pendingMisses = 0 }

    companion object { const val MISSES = 2; const val QUICK_PARAS = 2; const val CONFIRM = 0.7f }
}
