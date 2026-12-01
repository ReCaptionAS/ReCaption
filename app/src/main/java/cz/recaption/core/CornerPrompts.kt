package cz.recaption.core

/**
 * Menu vpravo dole (nápovědy tlačítek při hraní, zatím – „DISABLE AUTO DRIVE“, „SPEED 1/2/3“, „CAMERA 1/2/3“,
 * u postav „TALK / TAUNT / HOLD HANDS / MAREK“, fotoaparát v telefonu „TAKE PHOTO … ZOOM (X1.0) … EXIT“ – až 8 položek):
 *  - svislý seznam vpravo dole, VERZÁLKY bílým úzkým písmem, zarovnané doprava, vpravo ikona tlačítka,
 *  - spodní řádek ve výšce [CornerArea.bottomFrom]–[CornerArea.bottomTo], stálý rozestup řádků ([CornerLayout]),
 *  - neaktivní položka je šedá (jas písma pod [CornerShape.dim]),
 *  - ve stejném rohu bývá v menu vodorovná lišta (PHOTO STUDIO · SELECT · BACK) – ta se nepřekládá (null).
 * Nic se v něm nevybírá – jen se překládá, kdykoli je vidět, i souběžně s titulky a úkolem.
 * Ikona tlačítka u položky ([CornerItem.icon]): L1/R1/L2/R2 z textu, kotouč × ○ □ △ z jasu výřezu ([ButtonIcons]);
 * ukáže se za překladem jen „nad položkami“ ([icons]).
 * Místo na obrazovce i tvar seznamu (výška řádku, rozestupy, jas, verzálky – [CornerShape]) jsou jen v profilu hry
 * ([GameAreas.corner], [CornerArea]); hra bez nich ovládání v rohu nemá.
 * Volba Titulky → Hra → „Menu vpravo dole“ (výchozí vypnuto). Bez Androidu – testy `CornerPromptsTest`.
 */
class CornerSpec(
    /** Známé položky verzálkami, bez přípony „1/2/3“ / „(X1.0)“ / „(1/17)“ (ta se nepřekládá). */
    val items: List<String>,
    /** Pevné překlady: kód jazyka → (položka → překlad). Jiné jazyky přeloží překladač. */
    val words: Map<String, Map<String, String>> = emptyMap(),
    /** Jména postav v seznamu (MAREK) – známá, nepřekládají se. */
    val keep: List<String> = emptyList(),
    /** Rozestup řádků z profilu hry (od 1.3.25) – ovládání vpravo dole se nemění, nemusí se měřit při každém čtení. */
    val layout: CornerLayout = CornerLayout(),
    /**
     * Položky s ikonou aplikace vlevo před textem (od 1.4-rc17, položka s ikonou aplikace v rohu – hlášení EXTQ-NRC2): překlad končí
     * o [CornerPrompts.ICON_LEFT] víc vlevo, ať ikonu nezakryje.
     */
    val iconLeft: List<String> = emptyList(),
) {
    internal val iconLeftKeys: Set<String> = iconLeft.map { CornerPrompts.compact(it) }.toSet()
    // jména postav až od 3 písmen (od 1.0.04): dvoupísmenná přezdívka z profilu („LU“) v seznamu ovládání nebývá a useknuté
    // čtení položky („LU…“ z „LURE FISH“, dávka 38K7-5K4G) by se za ni vydávalo – jméno se nepřekládá a seznam by „znal“
    internal val keys: Map<String, String> = (items + keep.filter { CornerPrompts.compact(it).length >= 3 })
        .associateBy { CornerPrompts.compact(it) }.filterKeys { it.length >= 2 }

    /** Pevný překlad položky (jméno zůstává), nebo null (pak ji přeloží překladač). */
    fun word(lang: Lang, item: String): String? {
        if (keep.any { it.equals(item, ignoreCase = true) }) return item
        return words[lang.code]?.entries?.firstOrNull { it.key.equals(item, ignoreCase = true) }?.value
    }
}

/**
 * Položka seznamu: [text] = položka ze slovníku (u neznámé přečtený text), [suffix] = „1/2/3“, „(X1.0)“, „(1/17)“,
 * „($10)“ (beze změny),
 * [dim] = šedá (neaktivní), [known] = ze slovníku profilu. Poloha přečteného textu ve zlomcích obrazu.
 * [icon] = ikona tlačítka vpravo od textu ([ButtonIcons]: „x“, „o“, „s“, „t“, nebo z textu „L1“ / „R2“, víc ikon
 * mezerou „L2 R2“); null = nevíme.
 */
data class CornerItem(
    val text: String, val suffix: String, val dim: Boolean, val known: Boolean,
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val icon: String? = null,
    /**
     * Vlevo před textem je značka hry – růžové kolečko u jména postavy při misi (od 1.4.2, hlášení 4SPA-GUME; čtečka ho
     * nepřečte, pozná se z barvy – [CornerPrompts.markWindow], [CornerPrompts.isMark]). Překlad pak začíná až za ním.
     */
    val mark: Boolean = false,
) {
    val center: Float get() = (top + bottom) / 2f
}

/**
 * Rozložení ovládání vpravo dole uložené v profilu hry (od 1.3.25, přání majitele: velikost písma menu a ovládání
 * hráč ve hře nezmění – jen titulky – takže se nemusí měřit pokaždé znovu, stejně jako [MenuLayout]). [step] = rozestup
 * řádků jako zlomek výšky obrazu; 0 = neznámé, změří se z čtení. Rychlá kontrola: když se změřená hodnota výrazně liší
 * ([CornerPrompts.LAYOUT_TOLERANCE]), hra se nejspíš změnila → platí změřená.
 */
data class CornerLayout(val step: Float = 0f)

/**
 * Seznam vpravo dole v pořadí shora dolů. [step] = rozestup řádků (zlomek výšky), [top] = horní okraj první položky,
 * [right] = pravý okraj textu (zlomky obrazu), [leftLimit] = nejdál doleva, kam smí překlad růst (z profilu hry; 0 = bez meze).
 */
data class CornerView(val items: List<CornerItem>, val step: Float, val top: Float, val right: Float, val leftLimit: Float = 0f) {
    /** Jen na porovnání, jestli se seznam změnil. */
    val key: String get() = items.joinToString("|") { it.text + (if (it.suffix.isEmpty()) "" else " " + it.suffix) + (if (it.dim) "~" else "") }

    /** Ikony tlačítek po položkách (jen na porovnání). */
    val iconKey: String get() = items.joinToString("|") { (it.icon ?: "") + (if (it.mark) "*" else "") }

    /** Položky bez ikony z textu doplní [find] (ikona z obrazu, [ButtonIcons.find]); null = nevíme. */
    fun withIcons(find: (CornerItem) -> String?): CornerView =
        copy(items = items.map { if (it.icon != null) it else it.copy(icon = find(it) ?: CornerPrompts.DEFAULT_ICONS[it.text]) })
}

object CornerPrompts {
    /**
     * Nejvíc řádků překladu ovládání, které umí pruh ukázat (obecná mez kreslení; kolik položek seznam hry má, říká tvar
     * rohu [CornerShape.maxItems] – nesmí být víc).
     */
    const val MAX_ITEMS = 8

    /**
     * Ikona položky, kterou čtečka ani jas nepoznají (od 1.00-rc21, majitel: „ikona pro tlačítko R nebo L se šipkami“):
     * SCROLL v telefonu = pravá páčka (R v kolečku se šipkami).
     */
    val DEFAULT_ICONS = mapOf("SCROLL" to ButtonIcons.RIGHT_STICK)

    /**
     * Roh vyhrazený ovládání: řádek, který **začíná** vpravo od [CornerArea.reservedLeft] šířky a pod [CornerArea.top]
     * výšky, patří ovládání (nebo upozornění telefonu, to má vlastní čtení) – titulek ani úkol tam nezačínají (jsou na středu).
     * [left], [top] = levý horní roh řádku ve zlomcích obrazu.
     */
    fun reserved(left: Float, top: Float, area: CornerArea): Boolean = left >= area.reservedLeft && top >= area.top

    /**
     * Řádek ovládání vpravo dole podle tvaru (bez slovníku): verzálky, nejvýš 4 slova, konec u sloupce ikon. Upozornění
     * telefonu (jméno odesílatele / text zprávy malými písmeny) takhle nevypadá – [PhoneNotice] takové řádky nebere.
     */
    fun looksLikePrompt(l: MenuLine, w: Int, h: Int, area: CornerArea): Boolean {
        if (w <= 0 || h <= 0 || !reserved(l.left.toFloat() / w, l.top.toFloat() / h, area)) return false
        val sh = area.shape
        val ls = l.text.filter { it.isLetter() }
        if (ls.length < sh.promptLetters || l.text.trim().split(Regex("\\s+")).size > sh.promptWords) return false
        return ls.count { it.isUpperCase() } >= ls.length * sh.upper && l.right >= w * (area.iconLeft - sh.promptRight)
    }

    /** Rychlá kontrola rozestupu z profilu ([CornerLayout]): změřený dál než o tolik (podíl) = hra se nejspíš změnila. */
    const val LAYOUT_TOLERANCE = 0.25f
    /** Nejmenší šířka podkladu překladu vlevo vedle položky (zlomek šířky, [boxes] režim 1). */
    const val MIN_W = 0.03f
    /** Šířka ikony aplikace před položkou i s mezerou (zlomek šířky; u testované hry ~0,02). */
    const val ICON_LEFT = 0.026f
    /** Výška písma překladu jako podíl rozestupu řádků. */
    // od 1.4.2 0,38 (hlášení EZ3A-7RGB, majitel: „zbytečně vysoký podklad u překladu i písmo, zmenši obojí, podklad víc“; dřív 0,47)
    const val TEXT_FRAC = 0.38f
    /**
     * Polovina výšky podkladu překladu „nad položkami“ (vlevo vedle položky) jako podíl rozestupu řádků – podklad těsně
     * kolem písma s malým okrajem (od 1.4.2; dřív 0,45 = skoro celý rozestup). „Přes položky“ dál 0,45, ať zakryje originál.
     */
    const val BOX_HALF = 0.31f
    /**
     * Mezera mezi překladem a originální položkou (zlomek šířky; od 1.4.2 blíž – hlášení HHUF-5EKR, dřív 0,012; od 1.4.3
     * o kus zpět, majitel: „posunuté moc“ – v 1.4.2 0,005). Totéž patička mapy ([GameMenu.footerLabels]).
     */
    const val BESIDE_GAP = 0.008f
    /**
     * Posun překladu dolů vůči středu rámečku položky (podíl rozestupu; od 1.4.2 – majitel: „o pár pixelů níž“, 0,07; od 1.4.3
     * 0,035; od 1.4.4 nula – hlášení JU25-P5N7, majitel: „trochu nízko, dát na střed originálního písma“; verzálky překladu
     * jsou ve svém řádku na středu, takže střed rámečku originálu = střed jeho písma).
     */
    const val BESIDE_DOWN = 0f
    /**
     * Šířka růžového kolečka mise před textem položky i s mezerou (zlomek šířky; dávka 4SPA-GUME, 1280×720: kolečko
     * x 1168–1181, text od 1191 – překlad začíná o tolik víc vlevo, ať značku nezakryje).
     */
    const val MARK_LEFT = 0.019f

    /** Kde hledat kolečko ([CornerItem.mark]): úsek vlevo od textu položky ve výšce jejího středu (zlomky obrazu, [CornerShape.markFrom]…). */
    fun markWindow(it: CornerItem, area: CornerArea): FloatArray = area.shape.let { s ->
        floatArrayOf(it.left - s.markFrom, it.center - s.markHalf, it.left - s.markTo, it.center + s.markHalf) }

    /**
     * Je barva z úseku [markWindow] (barva písma / značky – [NameColor.fromSamples]) značka mise? Barva z tvaru rohu
     * ([CornerShape.markR]…; u GTA VI sytě růžová – tráva, beton ani bílé písmo takové nejsou). null = bez barvy.
     */
    fun isMark(rgb: Int?, area: CornerArea): Boolean {
        if (rgb == null) return false
        val s = area.shape
        val r = (rgb shr 16) and 0xFF; val g = (rgb shr 8) and 0xFF; val b = rgb and 0xFF
        return r >= s.markR && b >= s.markB && r - g >= s.markRG && b - g >= s.markBG
    }

    /** Držený čitelný předmět (plakát, leták – ne telefon: v seznamu je „PUT DOWN“ místo „BACK“/„EXIT“
     *  (dávky 5DY4-ZRGC, MT9Z-KGY9 – appka ho četla jako otevřený telefon, poloha i tvar jsou stejné jako u telefonu). */
    /** Položky ovládání, které má jen otevřený telefon ve hře (vedle BACK / EXIT). */
    val PHONE_ITEMS = setOf("SCROLL", "SEND", "SELECT", "REMINDERS", "VIEW COMMENTS", "TAB", "OPTIONS", "TAKE PHOTO", "SELFIE", "GALLERY")

    /**
     * Je seznam vpravo dole ovládání otevřeného telefonu? (BACK nebo EXIT a aspoň jedna z [PHONE_ITEMS]; od 1.4-rc17 –
     * brána telefonu se pak otevře i bez tvaru displeje, [PhoneOpen.update].) Menu hry má tlačítka ve vodorovné liště, ta se sem nedostane.
     */
    fun phoneControls(view: CornerView?): Boolean {
        val t = view?.items?.map { it.text.uppercase() } ?: return false
        return (t.contains("BACK") || t.contains("EXIT")) && t.any { it in PHONE_ITEMS }
    }

    fun holdingItem(view: CornerView?): Boolean = view?.items?.any { it.text.equals("PUT DOWN", ignoreCase = true) } == true

    /**
     * Levná brána před čtením: pásy ve sloupci ikon ([CornerArea.iconLeft]–[CornerArea.iconRight]) kolem až
     * [CornerShape.maxItems] řádků seznamu. Když se jejich jas od minula nezměnil a seznam není vidět, čtení se přeskočí (nejdéle 3 s).
     */
    fun gate(area: CornerArea): List<FloatArray> = (0 until minOf(area.shape.maxItems, MAX_ITEMS)).map { i ->
        val c = area.iconBottom - i * area.iconStep
        floatArrayOf(area.iconLeft, c - area.shape.gateHalf, area.iconRight, c + area.shape.gateHalf)
    }

    /** Otisk výřezu: políčka ikon ([gate]) a dvě políčka textu vlevo od každého – změna = jiný seznam. */
    fun print(area: CornerArea): List<FloatArray> = gate(area).let { g ->
        val s = area.shape
        g + g.flatMap { listOf(floatArrayOf(area.iconLeft - s.printFrom, it[1], area.iconLeft - s.printMid, it[3]),
            floatArrayOf(area.iconLeft - s.printMid, it[1], area.iconLeft - s.printTo, it[3])) }
    }

    /** Řádek, který vypadá jako vodorovná lišta v menu (položky vedle sebe) – pak se nepřekládá nic. */
    private val BAR = CornerItem("", "", false, false, 0f, 0f, 0f, 0f)

    /** „SPEED 1/2/3“, „1J2“, „I/2“, „1/ 2“: čísla voleb za položkou. */
    private val SUFFIX = Regex("(?<=[A-Za-z\\s])\\s*([0-9IlZ])\\s*[/J]\\s*([0-9IlZ])(?:\\s*[/J]\\s*([0-9IlZ]))?")
    /**
     * Hodnota v závorce za položkou („ZOOM (X1.0)“, „FILTER (1/17)“, „GALLERY (3/32)“) – nepřekládá se. Uvnitř jen číslice
     * (čtečka čte i l/I/O), tečka, čárka, lomítko a x na začátku; aspoň jedna číslice a tečka, lomítko nebo x.
     */
    private val PAREN = Regex("\\s*\\(\\s*([xX×]?\\s*[0-9IlOo][0-9IlOo.,/ ]*?)\\s*[)）]")
    /** Cena za položkou („TIP ($10)“, čtečka čte i „(S10）“) – nepřekládá se. */
    private val PRICE = Regex("\\s*\\(\\s*[\$S]\\s*([0-9][0-9,.]*)\\s*[)）]?")
    /** Za příponou smí být jen zbytky ikon („SPEED1/2/3L2R2“ – dvě ikony slepené). */
    private val REST = Regex("^([lr][12li]|[o0x9c])*$")
    /** Zbytky ikony tlačítka za textem: „(9)“, „©“, „@“, „L2“, „R1“, „Ll“, „X“, „O“. */
    private val JUNK = Regex("^(\\(.{0,3}\\)?|\\(|[©@®°•×△□○◯]+|[OoXx0]|[(\\[{|]?[LR][123lI][)\\]}|]?|[)\\]}|\\[{]|Ll|Rl)$")
    /** Ikona s číslicí přilepená k poslednímu slovu neznámé položky („EATR1“, „EATR1)“) – číslice ve slově nebývá. */
    private val GLUED = Regex("^([A-Z]{2,})[(\\[{|]?([LR][123])[)\\]}|]?$")
    /** Totéž přilepené k poslednímu slovu (po [compact]): „TAUNTO“, „MARKERSR1“. */
    private val TAIL = Regex("^([o0x9c]|[lr][12li])$")

    /** Zjednodušený tvar bez mezer („DISABLEAUTO DRIVE“ = „DISABLE AUTO DRIVE“). */
    fun compact(s: String): String = TextLogic.simplify(s).replace(" ", "")

    /** Rozpozná seznam z řádků výřezu (souřadnice v celém obrazu [w] × [h]); [area] = místo podle profilu hry. null = žádný seznam. */
    fun read(lines: List<MenuLine>, w: Int, h: Int, spec: CornerSpec, area: CornerArea): CornerView? {
        val (zone, stack) = stack(lines, w, h, spec, area) ?: return null
        return fromStack(zone, stack, w, h, area)
    }

    /**
     * Vpravo dole je jasně vidět jen jediná obecná položka (samotné EXIT / BACK – záložka mapy „Jason & Lucia“, hlášení
     * WTU27MHS: „přepnul jsem záložku, zůstalo tam jen Ukončit, a překlad ostatního ovládání zůstal“). [read] takovou
     * položku nebere (bývá skoro všude), ale dřívější seznam pak na obrazovce určitě není – služba ho schová hned,
     * ne až po dalších čteních ([CornerTracker.update] s `gone`).
     */
    fun loneGeneric(lines: List<MenuLine>, w: Int, h: Int, spec: CornerSpec, area: CornerArea): Boolean {
        val (_, stack) = stack(lines, w, h, spec, area) ?: return false
        val it = stack.singleOrNull()?.first ?: return false
        return it.known && it.text in area.shape.generic
    }

    /** Položky pod sebou od spodní (na místě z profilu) nahoru a řádky výřezu, ze kterých se četlo; null = nic. */
    private fun stack(lines: List<MenuLine>, w: Int, h: Int, spec: CornerSpec, area: CornerArea):
            Pair<List<MenuLine>, List<Pair<CornerItem, MenuLine>>>? {
        if (w <= 0 || h <= 0) return null
        val s = area.shape
        val zone = lines.filter { it.top >= h * area.top && it.right > w * s.zoneRight }
        val cands = ArrayList<Pair<CornerItem, MenuLine>>()
        for (l in zone) {
            val c = item(l, w, h, spec, s) ?: continue
            if (c === BAR) return null
            cands += c to l
        }
        if (cands.isEmpty()) return null
        val sorted = cands.sortedByDescending { it.first.bottom }
        val bottom = sorted.firstOrNull { it.first.center in area.bottomFrom..area.bottomTo } ?: return null
        val stack = arrayListOf(bottom)
        var prev = bottom.first
        for (c in sorted) {
            if (stack.size >= minOf(s.maxItems, MAX_ITEMS)) break
            val it = c.first
            if (c === bottom || it.center >= prev.center - s.above) continue
            if (kotlin.math.abs(it.right - bottom.first.right) > s.align) continue
            val gap = prev.center - it.center
            // rozestup položek, nebo jedna položka vynechaná čtením
            if (gap in s.stepFrom..s.stepTo || gap in s.skipFrom..s.skipTo) { stack += c; prev = it }
            else if (gap > s.skipTo) break
        }
        return zone to stack
    }

    private fun fromStack(zone: List<MenuLine>, stack: List<Pair<CornerItem, MenuLine>>, w: Int, h: Int, area: CornerArea): CornerView? {
        val s = area.shape
        val generic = s.generic
        // od 1.4.2 i bez položky ze slovníku hry (hlášení GPCS-W64C: u zvířat „PRAISE / SCOLD / STUDY / CAT“, v rozhovoru
        // „QUESTION / THREATEN / ZACH“, sám „DROP“ – nic z toho profil neznal a ovládání se vůbec neukázalo): seznam aspoň
        // dvou položek pod sebou (verzálky, společný pravý okraj, rozestup ovládání) stačí tvarem; jediná položka jen
        // známá (ne obecná – BACK, SELECT, EXIT bývají skoro všude), nebo se zbytkem ikony tlačítka za textem
        if (stack.size == 1) {
            val (it, line) = stack[0]
            val iconSeen = it.icon != null || compact(line.text).length > compact(it.text + it.suffix).length ||
                zone.any { o -> o !== line && o.left >= it.right * w - w * s.iconBefore && o.left <= it.right * w + w * s.iconAfter &&
                    kotlin.math.abs((o.top + o.bottom) / 2f - it.center * h) < (it.bottom - it.top) * h / 2f }
            val ok = if (it.known) it.text !in generic else iconSeen
            if (!ok) return null
        } else {
            // „ZIPLINE / BACK“ (nápis nad obecnou položkou) ne: buď konkrétní známá položka, dvě obecné, nebo dvě neznámé
            val gen = stack.count { it.first.known && it.first.text in generic }
            if (stack.none { it.first.known && it.first.text !in generic } && gen < 2 && stack.size - gen < 2) return null
        }
        // vodorovná lišta: vedle položky (vlevo od ní, v pravé části obrazu) jiný text na stejném řádku
        for ((it, line) in stack) {
            val lh = (it.bottom - it.top) * h
            if (zone.any { o -> o !== line && letters(o.text) >= 3 && o.left > w * s.barLeft && o.right < it.left * w &&
                    kotlin.math.abs((o.top + o.bottom) / 2f - it.center * h) < lh / 2f }) return null
        }
        val used = stack.map { it.second }
        val items = gluedDisc(stack.map { (c, _) -> withShoulderLine(c, zone.filter { o -> used.none { u -> u === o } }, w, h, s) }, s).sortedBy { it.top }
        val gaps = items.zipWithNext { a, b -> b.center - a.center }.filter { it in s.stepFrom..s.stepTo }
        val step = gaps.minOrNull() ?: s.step
        val right = items.map { it.right }.sorted()[items.size / 2]
        return CornerView(items, step, items.first().top, right, area.leftLimit)
    }

    private fun letters(s: String) = s.count { it.isLetter() }

    /**
     * Kotouč ikony × ○ □ přilepený k poslednímu slovu jako písmeno („DROP □“ → „DROPO“, majitel 29. 11. 2026: přeložilo se
     * „Dropo“). Pozná se polohou: slovo končí O / 0 / Q / D / X a sahá o šířku kotouče dál vpravo než ostatní položky
     * (text položek je zarovnaný doprava, kotouče stojí za ním) – písmeno se odebere a pravý okraj vrátí, ikonu pak najde
     * obraz ([CornerView.withIcons]). Jen neznámé položky bez ikony a jen když jsou vidět aspoň dvě položky.
     */
    internal fun gluedDisc(items: List<CornerItem>, s: CornerShape): List<CornerItem> {
        if (items.size < 2) return items
        return items.mapIndexed { i, it ->
            val t = it.text
            if (it.known || it.icon != null || it.suffix.isNotEmpty() || t.length < 4 || t.last() !in "O0QDX" || !t[t.length - 2].isLetter()) return@mapIndexed it
            val others = items.filterIndexed { j, _ -> j != i }.map { o -> o.right }.sorted()
            val ref = others[others.size / 2]
            // přesah za pravý okraj ostatních položek (nejméně) a šířka kotouče i s mezerou z tvaru rohu
            if (it.right - ref < s.discMin) return@mapIndexed it
            it.copy(text = t.dropLast(1).trimEnd(), right = it.right - s.discW)
        }
    }

    /** „SPEED 1/2/3 [L2] [R2]“: ikonu, kterou čtečka přečetla jako samostatný řádek vpravo od položky, přidá k ní. */
    private fun withShoulderLine(item: CornerItem, others: List<MenuLine>, w: Int, h: Int, s: CornerShape): CornerItem {
        val extra = others.filter { o -> o.left >= item.right * w - w * s.iconBefore && o.left <= item.right * w + w * s.iconAfter &&
                kotlin.math.abs((o.top + o.bottom) / 2f - item.center * h) < (item.bottom - item.top) * h / 2f }
            .sortedBy { o -> o.left }
            .flatMap { o ->
                val t = o.text.trim().split(WS).filter { s -> s.isNotEmpty() }
                val icons = t.mapNotNull { s -> ButtonIcons.shoulder(s) }
                if (icons.isNotEmpty() && icons.size == t.size) icons else emptyList()
            }
        if (extra.isEmpty()) return item
        return item.copy(icon = (listOfNotNull(item.icon) + extra).distinct().take(2).joinToString(" "))
    }

    private val WS = Regex("\\s+")
    /** Ikony ramenních tlačítek ve zbytku řádku za příponou („l2r2“). */
    private val SHOULDERS = Regex("[lr][12li]")

    private fun shoulders(rest: String): List<String> = SHOULDERS.findAll(rest).mapNotNull { ButtonIcons.shoulder(it.value) }.toList()

    /** Obsah závorky „x1.0“, „1/l7“ → „X1.0“, „1/17“; null = není to hodnota (jen číslo jako zbytek ikony „(9)“). */
    private fun paren(s: String): String? {
        var t = s.replace(" ", "").replace(',', '.')
        val x = t.firstOrNull()?.let { it == 'x' || it == 'X' || it == '×' } == true
        if (x) t = t.substring(1)
        t = t.map { when (it) { 'I', 'l' -> '1'; 'O', 'o' -> '0'; else -> it } }.joinToString("")
        if (t.isEmpty() || !t[0].isDigit() || !t.last().isDigit() || t.none { it.isDigit() }) return null
        if (!x && '.' !in t && '/' !in t) return null
        if (t.count { it == '/' } > 1 || t.count { it == '.' } > 1) return null
        return (if (x) "X" else "") + t
    }

    /** Jeden řádek → položka, [BAR] (vodorovná lišta), nebo null (není to položka). */
    private fun item(l: MenuLine, w: Int, h: Int, spec: CornerSpec, s: CornerShape): CornerItem? {
        val hFrac = (l.bottom - l.top).toFloat() / h
        // výška rámečku řádku (písmena + okraj čtečky)
        if (hFrac < s.lineMin || hFrac > s.lineMax) return null
        // slova s písmeny (bez zbytků ikon) – podle nich pravý okraj, jas a mezery
        val words = l.words.filter { letters(it.text) >= 2 && !JUNK.matches(it.text.trim()) }
        val lineH = maxOf(1, l.bottom - l.top)
        if (words.size >= 2) {
            val ws = words.sortedBy { it.left }
            // mezera mezi slovy přes [CornerShape.barGap] výšky řádku = položky vedle sebe (lišta v menu)
            if (ws.zipWithNext().any { (a, b) -> b.left - a.right > lineH * s.barGap }) return BAR
        }
        // okraj kolečka ikony přečtený jako závorky („EAT (R1)“, „( R1 )“, „[L2]“) – ikona, ne text (od 1.4.2)
        // (všechna tlačítka z [ButtonIcons.BUTTONS] – ikona se nekreslí, ale do textu položky a překladu nepatří)
        val (raw, rimmed) = ButtonIcons.strip(l.text.trim())
        var base = raw
        var suffix = ""
        val icons = ArrayList<String>(rimmed.filter { it in ButtonIcons.KNOWN })
        SUFFIX.find(raw)?.let { m ->
            val rest = compact(raw.substring(m.range.last + 1))
            if (m.value.any { it.isDigit() } && rest.length <= 6 && REST.matches(rest)) {
                icons += shoulders(rest)
                base = raw.substring(0, m.range.first)
                suffix = listOfNotNull(m.groups[1], m.groups[2], m.groups[3]).joinToString("/") { g ->
                    when (g.value) { "I", "l" -> "1"; "Z" -> "2"; else -> g.value }
                }
            }
        }
        if (suffix.isEmpty()) PAREN.find(raw)?.let { m ->
            val rest = compact(raw.substring(m.range.last + 1))
            val v = paren(m.groups[1]!!.value)
            if (m.range.first > 0 && v != null && rest.length <= 6 && REST.matches(rest)) {
                icons += shoulders(rest)
                base = raw.substring(0, m.range.first)
                suffix = "($v)"
            }
        }
        if (suffix.isEmpty()) PRICE.find(raw)?.let { m ->
            val rest = compact(raw.substring(m.range.last + 1))
            if (m.range.first > 0 && rest.length <= 6 && REST.matches(rest)) {
                icons += shoulders(rest)
                base = raw.substring(0, m.range.first)
                suffix = "($" + m.groups[1]!!.value + ")"
            }
        }
        val tokens = base.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        // samotné „L“ / „R“ za položkou = useknutá ikona L1/R1 („TAB L“, dávka 4KHZ-AJKC; od 0.97.114)
        while (tokens.isNotEmpty() && (JUNK.matches(tokens.last()) || (tokens.size >= 2 && tokens.last() in setOf("L", "R")))) {
            ButtonIcons.shoulder(tokens.last())?.let { icons.add(0, it) }
            tokens.removeAt(tokens.size - 1)
        }
        tokens.lastOrNull()?.let { t -> GLUED.matchEntire(t)?.let { m ->
            icons.add(0, m.groupValues[2]); tokens[tokens.size - 1] = m.groupValues[1] } }
        base = tokens.joinToString(" ")
        val ls = base.filter { it.isLetter() }
        if (ls.length < 2 || tokens.size > s.maxWords || base.length > 30) return null
        if (ls.count { it.isUpperCase() } < ls.length * s.upper) return null
        // otazník / tři tečky na konci smí (volby v rozhovoru „SERIOUSLY?“, „OKAY...“ – hlášení GPCS-W64C), uvnitř ne
        if (base.trimEnd('?', '!', '.', '…', ' ').any { it in ":.?!" }) return null
        // pravý okraj i s hodnotou v závorce („GALLERY (3/32)“ – závorka je vpravo), bez zbytků ikon
        val rightWords = if (suffix.startsWith("(")) l.words.filter { wd -> !JUNK.matches(wd.text.trim()) &&
            (letters(wd.text) >= 2 || wd.text.any { it.isDigit() }) } else words
        val right = (rightWords.maxOfOrNull { it.right } ?: l.right).toFloat() / w
        if (right < s.rightFrom || right > s.rightTo) return null
        val left = (words.minOfOrNull { it.left } ?: l.left).toFloat() / w
        val known = match(base, spec)
        // ikona přilepená k poslednímu slovu („MARKERSR1“)
        if (known != null) {
            val k = compact(base); val kk = compact(known)
            if (k.length > kk.length && k.startsWith(kk)) ButtonIcons.shoulder(k.substring(kk.length))?.let { icons.add(0, it) }
        }
        val bright = if (words.isNotEmpty()) words.maxOf { it.bright } else l.bright
        return CornerItem(known ?: base, suffix, bright in 0 until s.dim, known != null,
            left, l.top.toFloat() / h, right, l.bottom.toFloat() / h,
            icons.distinct().take(2).joinToString(" ").ifEmpty { null })
    }

    /** Položka ze slovníku profilu: přesně, s přilepeným zbytkem ikony, nebo s drobnou chybou čtení (dlouhé). */
    internal fun match(text: String, spec: CornerSpec): String? {
        val k = compact(text)
        if (k.length < 2) return null
        spec.keys[k]?.let { return it }
        spec.keys.entries.filter { k.length > it.key.length && k.startsWith(it.key) && TAIL.matches(k.substring(it.key.length)) }
            .maxByOrNull { it.key.length }?.let { return it.value }
        if (k.length <= 6) return null
        val scored = spec.keys.entries.filter { it.key.length > 6 }.map { it to distance(k, it.key, 2) }.filter { it.second <= 2 }
        val best = scored.minOfOrNull { it.second } ?: return null
        val top = scored.filter { it.second == best }
        return if (top.size == 1) top[0].first.value else null
    }

    /** Vzdálenost úprav (nejvýš [limit] + 1). */
    internal fun distance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                rowMin = minOf(rowMin, cur[j])
            }
            if (rowMin > limit) return limit + 1
            prev = cur
        }
        return prev[b.length]
    }

    // ---------- kam položit překlad ----------

    /**
     * Obdélník pro překlad každé položky (vlevo, nahoře, vpravo, dole ve zlomcích obrazu), v pořadí položek.
     * Text se zarovná doprava k pravému okraji; levý okraj = nejmenší šířka (u „přes položky“ zakryje anglický text),
     * doleva smí růst nejvýš k [CornerView.leftLimit].
     *  - [mode] 1 „nad položkami“: řádky nad horní položkou (dolní okraj o 0,8 % výš), pravý okraj jako text ve hře
     *    (ikony zůstanou vidět), výška řádku = rozestup ve hře, pořadí jako ve hře; s ikonou tlačítka ([icons]) pravý
     *    okraj až za ikonou ve sloupci ikon hry,
     *  - [mode] 2 „přes položky“: každý řádek přes svůj anglický řádek (střed ± 0,45 rozestupu), o kousek přes okraje.
     */
    fun boxes(v: CornerView, mode: Int, spec: CornerSpec? = null): List<FloatArray> {
        val step = stepOf(v)
        val limit = v.leftLimit
        val n = v.items.size
        return if (mode == 1) {
            // od 1.0.01 (přání majitele): každý překlad vlevo vedle své položky ve stejné výšce, zarovnaný doprava k jejímu
            // začátku – originál i s ikonou zůstane vidět, překlad žlutě. Dřív řádky nad seznamem (překrývaly se s ním).
            v.items.map { it ->
                val icon = spec != null && compact(it.text) in spec.iconLeftKeys
                val r = (it.left - BESIDE_GAP - (if (icon) ICON_LEFT else 0f) - (if (it.mark) MARK_LEFT else 0f)).coerceAtLeast(limit + 0.05f)
                // levý okraj = jen nejmenší šířka podkladu (TV i Android ho berou jako min. šířku, delší text roste doleva);
                // dřív r − 0,4 a podklad byl doleva zbytečně dlouhý (hlášení W8C273UV)
                // ve výšce středu originálu ([BESIDE_DOWN] od 1.4.4 nula – posun dolů byl na TV vidět jako „trochu nízko“)
                val cy = it.center + BESIDE_DOWN * step
                floatArrayOf(maxOf(limit, r - MIN_W), cy - BOX_HALF * step, r, cy + BOX_HALF * step)
            }
        } else {
            val r = minOf(1f, v.right + 0.003f)
            v.items.map { it ->
                floatArrayOf((it.left - 0.006f).coerceIn(limit, r), it.center - 0.45f * step, r, it.center + 0.45f * step)
            }
        }
    }

    /**
     * Ikona tlačítka za překladem každé položky ([CornerItem.icon], jen známé tvary [ButtonIcons.KNOWN]), nebo null.
     * Jen „nad položkami“ – u „přes položky“ je hned vedle vidět ikona hry.
     */
    // od 1.0.01 překlad vlevo vedle originálu – ikona hry je hned vedle vidět, vlastní se nekreslí
    @Suppress("UNUSED_PARAMETER")
    fun icons(v: CornerView, mode: Int): List<String?> = v.items.map { null }

    /** Výška písma překladu (zlomek výšky obrazu): ~62 % řádku. */
    // písmo ~53 % řádku (od 0.97.124 menší – majitel: „trochu menším písmem“; dřív 62 %)
    // od 1.4-rc16 47 % (majitel po rc15: „písmo trochu zmenšit“)
    fun textHeight(v: CornerView): Float = stepOf(v) * TEXT_FRAC

    /**
     * Rozestup řádků seznamu: z čtení ([read] ho vždy vyplní, i z tvaru rohu u jediné položky); bez něj dvojnásobek
     * výšky řádku položky (rozestup ovládání bývá kolem dvou výšek rámečku).
     */
    private fun stepOf(v: CornerView): Float = if (v.step > 0f) v.step else
        v.items.map { it.bottom - it.top }.sorted().let { it.getOrNull(it.size / 2) ?: 0f } * 2f

    /** Text řádku: překlad a beze změny přípona „1/2/3“ / „(X1.0)“. */
    fun line(translation: String, item: CornerItem): String = if (item.suffix.isEmpty()) translation else "$translation ${item.suffix}"

    /** „DISABLE AUTO DRIVE“ → „Disable auto drive“ (překladač verzálky překládá hůř). */
    fun titleCase(t: String): String = t.lowercase().replaceFirstChar { it.uppercase() }

    /**
     * Obecné akce ovládání telefonu ve hře, které překladač plete (od 1.4.2, majitel: „Pick up“ u hovoru je zvednout, ne
     * vyzvednout / zavolat): česky a slovensky pevně, jinak null (přeloží překladač). Data hry (položky profilu) mají přednost.
     */
    private val ACTIONS: Map<String, Map<String, String>> = mapOf(
        "cs" to mapOf("PICK UP" to "Přijmout", "ANSWER" to "Přijmout", "HANG UP" to "Zavěsit", "DECLINE" to "Odmítnout", "IGNORE" to "Ignorovat"),
        "sk" to mapOf("PICK UP" to "Prijať", "ANSWER" to "Prijať", "HANG UP" to "Zavesiť", "DECLINE" to "Odmietnuť", "IGNORE" to "Ignorovať"),
    )

    fun action(lang: Lang, item: String): String? = ACTIONS[lang.code]?.get(item.trim().uppercase())
}

/**
 * Seznam vpravo dole v čase: ukáže se po jednom čtení, když jsou všechny položky ze slovníku, jinak až po dvou stejných
 * čteních; změna (jiné položky, jiná šedá) hned; zmizí po [MISSES] čteních bez seznamu (neblikne).
 */
class CornerTracker {
    private var shown: CornerView? = null
    private var pending: String? = null
    private var misses = 0
    private var unsure = 0

    data class Result(val view: CornerView?, val changed: Boolean)

    /** Co je teď ukázané (null = nic). */
    val view: CornerView? get() = shown

    fun reset() { shown = null; pending = null; misses = 0; unsure = 0 }

    /**
     * [gone] = čtení jasně ukázalo, že dřívější seznam na obrazovce není (vpravo dole jen samotné EXIT –
     * [CornerPrompts.loneGeneric]): schová se hned, ne až po [MISSES] čteních bez seznamu.
     */
    fun update(read: CornerView?, layout: CornerLayout = CornerLayout(), gone: Boolean = false): Result {
        if (read == null) {
            pending = null; unsure = 0
            val s = shown ?: return Result(null, false)
            if (!gone && ++misses < MISSES) return Result(s, false)
            reset()
            return Result(null, true)
        }
        misses = 0
        val s = shown
        if (s != null && s.key == read.key) {
            unsure = 0
            // stejný seznam: ikona se jen doplní nebo změní, jedno čtení bez ní ji neschová
            // a čtení jen s částí ikon („TAB“ s L1 R1 → jen R1, dávka 6RKU-RZW3) je nezmenší – ikony neblikají
            val merged = s.copy(items = s.items.zip(read.items) { a, b -> a.copy(icon = mergeIcon(a.icon, b.icon), mark = b.mark) })
            if (merged.iconKey == s.iconKey) return Result(s, false)
            shown = merged
            return Result(merged, true)
        }
        // jen jiná šedost týchž položek (položka přeblikává šedá / bílá – hlášení EXTQ-NRC2): až po dvou stejných čteních
        if (s != null && read.key != pending && s.items.map { it.text + "|" + it.suffix } == read.items.map { it.text + "|" + it.suffix }) {
            pending = read.key; return Result(s, false)
        }
        val sure = read.items.all { it.known } || read.key == pending
        // nejisté čtení bez potvrzení viselo klidně napořád (zmizelá položka, např. R3, tak zůstala zobrazená –
        // dávka DSXW-MJSD) – po pár nejistých čteních za sebou se věří novému i bez druhého stejného potvrzení
        if (!sure && ++unsure < UNSURE_LIMIT) { pending = read.key; return Result(s, false) }
        pending = null; unsure = 0
        // rozestup řádků z profilu hry (od 1.3.25), pokud sedí se změřeným – jinak se hra nejspíš změnila, platí změřený
        val next = (if (s != null) steadyItems(keepIcons(read, s), s) else read).let { it.copy(step = resolveStep(it.step, layout.step)) }
        shown = next
        return Result(next, true)
    }

    /** Rozestup z profilu, nebo změřený, když profil nemá hodnotu nebo se výrazně liší. */
    private fun resolveStep(measured: Float, prof: Float): Float = when {
        // s profilem vždy jen profil (od 1.4-rc16, majitel: „u položek, které profil zná, nic neměřit a neměnit“)
        prof > 0f -> prof
        else -> measured
    }

    /**
     * Položka, která v [old] už byla (stejný text) a čtení ji posunulo jen o chvění čtečky, zůstane na dřívějším místě
     * (od 1.4-rc13, hlášení W8C273UV – majitel: „text vpravo dole stále poskakuje“: seznam se v telefonu mění často,
     * SELECT, BACK ↔ SCROLL, SEND, BACK, a překlad BACK se pokaždé posunul o pár bodů).
     */
    private fun steadyItems(read: CornerView, old: CornerView): CornerView {
        val items = read.items.map { it ->
            val o = old.items.firstOrNull { o -> o.text == it.text && o.suffix == it.suffix } ?: return@map it
            val tolY = (o.bottom - o.top) * 0.5f
            if (kotlin.math.abs(o.left - it.left) <= STEADY_X && kotlin.math.abs(o.right - it.right) <= STEADY_X &&
                kotlin.math.abs(o.center - it.center) <= tolY) it.copy(left = o.left, top = o.top, right = o.right, bottom = o.bottom)
            else it
        }
        return read.copy(items = items, top = items.firstOrNull()?.top ?: read.top)
    }

    /** Položky bez ikony vezmou ikonu stejné položky z [old] (změnila se jiná položka). */
    private fun keepIcons(read: CornerView, old: CornerView): CornerView = read.copy(items = read.items.map { it ->
        if (it.icon != null) it else it.copy(icon = old.items.firstOrNull { o -> o.text == it.text && o.suffix == it.suffix }?.icon)
    })

    companion object {
        const val MISSES = 2
        /** Kolik nejistých čtení za sebou se ještě drží dřívější seznam, než se věří novému i bez potvrzení. */
        const val UNSURE_LIMIT = 4
        /** Vodorovné chvění čtečky, o které se položka ještě nepřesune ([steadyItems]; zlomek šířky). */
        const val STEADY_X = 0.008f

        /** Ikona po novém čtení: nic nebo jen část dřívějších ikon → zůstávají dřívější; jinak nová. */
        fun mergeIcon(old: String?, new: String?): String? {
            if (new == null || old == null) return new ?: old
            val o = old.split(' '); val n = new.split(' ')
            return if (n.all { it in o }) old else new
        }
    }
}
