// Překlad menu hry na iPhonu (jako checkMenu / showMenuList na Androidu, první verze 26. 11. 2026): menu zleva, podmenu,
// Fotostudio a panel mise vpravo – popisky na místě položek do TV (zpráva menupolozky, aplikace v TV 1.5.31+); Nastavení:
// vybraná záložka, popisky Schématu ovládání, patička a popis vybrané volby ve vlastním okně (menupopis).
// Rozpoznání menu, jeho položek a vybrané položky je společné s Androidem (core/GameMenu.kt, MenuTracker); Swift dodá
// řádky z Vision s jasem pod písmem (GameMenu.under) a přeloží, co profil hry nezná (offline, jako menuTranslate(deepl = false)).
package cz.recaption.ios

import cz.recaption.core.ButtonIcons
import cz.recaption.core.GameMenu
import cz.recaption.core.GameOptions
import cz.recaption.core.GameProfiles
import cz.recaption.core.Lang
import cz.recaption.core.MenuLabel
import cz.recaption.core.MenuLine
import cz.recaption.core.MenuTerms
import cz.recaption.core.MenuTracker
import cz.recaption.core.MenuView
import cz.recaption.core.MenuWord
import cz.recaption.core.ReadyKind
import cz.recaption.core.ReadyStore
import cz.recaption.core.TextLogic
import cz.recaption.core.TvLook
import cz.recaption.core.TvSender

private const val POPIS_SKRYT_ = "{\"typ\":\"menupopis\",\"text\":\"\"}"
private const val POPIS_SKRYT = POPIS_SKRYT_

/** Slovo řádku menu z Vision: text, rámeček v pixelech celého snímku, průměrný jas pod písmem (0–255). */
class SlovoMenu(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val jas: Int)

/** Řádek menu z Vision (rámeček v pixelech celého snímku, jas pod řádkem) se slovy. */
class RadekMenu(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val jas: Int, val slova: List<SlovoMenu>)

object MenuVolba {
    /** Zná profil hry menu? */
    fun maMenu(hraId: String): Boolean = hraId.isNotEmpty() && GameProfiles.of(hraId).menuSpec != null && GameProfiles.of(hraId).places.menu != null

    /** Výchozí stav volby „Překlad menu hry“ (vypnuto, u zapnuto – GameOptions.GAME_DEFAULTS). */
    fun vychozi(hraId: String): Boolean = GameOptions.GAME_DEFAULTS[hraId]?.contains(GameOptions.Option.MENU) == true

    /** Kde měřit jas slova: pás těsně pod písmeny [top, bottom] (GameMenu.under) – vybraná záložka = bílý rámeček. */
    fun pod(top: Int, bottom: Int): List<Int> = GameMenu.under(top, bottom).toList()

    /** Schovat popisky menu v TV. */
    const val SKRYT = "{\"typ\":\"menupolozky\",\"polozky\":[]}"
    /** Schovat popis volby Nastavení v TV. */
    const val POPIS_SKRYT = POPIS_SKRYT_

}

class MenuHry(val hraId: String) {
    /** Místa menu z profilu hry; bez nich se menu nečte. */
    private val oblast = GameProfiles.of(hraId.ifEmpty { null }).places.menu
    private val spec = GameProfiles.of(hraId.ifEmpty { null }).menuSpec?.takeIf { oblast != null }
    private val tracker = spec?.let { MenuTracker(it) }
    private var view: MenuView? = null

    val zapnuto: Boolean get() = spec != null
    /** Je menu na obrazovce (titulky se pak nečtou, jako na Androidu)? */
    val otevrene: Boolean get() = view != null
    val druh: String get() = view?.kind ?: ""

    /** Přečtené řádky celého snímku → 0 = beze změny, 1 = nové / změněné menu (přeložit [kPrekladu], poslat [zprava]), 2 = menu zavřené. */
    fun precti(radky: List<RadekMenu>, sirka: Int, vyska: Int, nyni: Long): Int {
        val s = spec ?: return 0
        val t = tracker ?: return 0
        val lines = radky.map { r ->
            MenuLine(r.text, r.left, r.top, r.right, r.bottom, r.jas, r.slova.map { MenuWord(it.text, it.left, it.top, it.right, it.bottom, it.jas) })
        }
        val read = GameMenu.read(lines, sirka, vyska, s, oblast ?: return 0, view?.kind == "settings", null)
        val r = t.update(read, nyni, nyni)
        val bylo = view
        view = r.view
        val v = r.view ?: return if (bylo != null) 2 else 0
        return if (r.changed || bylo == null || v.listKey != bylo.listKey) 1 else 0
    }

    fun reset() { tracker?.reset(); view = null }

    /** Kde měřit jas položek pro rychlý výběr (MenuTracker.sampleRects): obdélníky po čtyřech zlomcích za sebou; prázdné = nic. */
    fun vzorky(): List<Float> = if (view == null) emptyList() else tracker?.sampleRects()?.flatMap { it.take(4) } ?: emptyList()

    /**
     * Rychlý výběr podle jasu na novém snímku (MenuTracker.fast jako menuFast na Androidu): [jasy] = průměrný jas každého
     * obdélníku z [vzorky]. true = vybraná položka se posunula → poslat [zprava] znovu (bez nového čtení).
     */
    fun rychle(jasy: List<Int>, nyni: Long): Boolean {
        val t = tracker ?: return false
        if (view == null || jasy.isEmpty()) return false
        val r = t.fast(jasy.toIntArray(), nyni)
        if (r.view != null) view = r.view
        return r.changed && r.view != null
    }

    // ---- znak menu z jasu a hlídání seznamu voleb (jako gate / menuFast na Androidu) ----

    private val brany = oblast?.let { GameMenu.pauseCells(it) + GameMenu.missionCells(it) } ?: emptyList()
    private var hlidane: IntArray? = null

    /** Políčka znaku menu (menu zleva pauseCells + panel mise missionCells z profilu) po čtyřech zlomcích; bez profilu menu prázdné. */
    fun brana(): List<Float> = if (spec == null) emptyList() else brany.flatMap { it.take(4) }

    /** Je na snímku znak menu ([jasy] z [brana])? Zavřené menu se pak čte hned; u otevřeného menu zleva hlídá zavření. */
    fun znakMenu(jasy: List<Int>, nyni: Long): Boolean {
        val n = oblast?.let { GameMenu.pauseCells(it).size } ?: return false
        if (brany.isEmpty() || jasy.size < brany.size) return false
        val g = jasy.toIntArray()
        val left = g.copyOfRange(0, n)
        val je = GameMenu.pauseGate(left) || GameMenu.missionGate(g.copyOfRange(n, g.size), left)
        if (view?.kind == "pause") tracker?.gate(je, nyni)
        return je
    }

    /** Nastavení: pásy seznamu voleb (GameMenu.WATCH) po čtyřech zlomcích; jinde prázdné. */
    fun hlidat(): List<Float> = if (view?.kind == "settings") GameMenu.WATCH.flatMap { it.take(4) } else { hlidane = null; emptyList() }

    /** Posunul se bílý pruh v seznamu voleb Nastavení (GameMenu.watchChanged)? Pak číst hned (nový popis volby). */
    fun posunVolby(jasy: List<Int>): Boolean {
        val w = jasy.toIntArray()
        val prev = hlidane
        if (prev == null || GameMenu.watchChanged(prev, w)) { hlidane = w; return prev != null }
        return false
    }

    /** Zmizel bílý pruh výběru (menu se zavírá)? Pak číst hned (MenuTracker.vanishing). */
    fun mizi(nyni: Long): Boolean = tracker?.vanishing(nyni) == true

    private fun lang(kod: String) = Lang.targets.firstOrNull { it.code == kod }

    /** Hotový překlad textu menu ze souboru hotových překladů hry (od 1.4.x, core/ReadyLines; iPhone čte jen anglické menu). */
    private fun hotovy(l: Lang, x: String): String? =
        ReadyStore.of(hraId, "en", l.code)?.find(x, ReadyKind.MENU)?.let { TextLogic.finishTranslation(x, it) }

    /** Anglické texty aktuálního menu, které profil hry nezná – přeloží je Swift (offline). */
    fun kPrekladu(langCode: String): List<String> {
        val v = view ?: return emptyList()
        val s = spec ?: return emptyList()
        val l = lang(langCode) ?: return emptyList()
        val out = LinkedHashSet<String>()
        v.footer.forEach { (n, _) -> if (GameMenu.footerWord(l.code, n) == null) out.add(paticka(n)) }
        if (v.kind == "settings") {
            v.items.getOrNull(v.selected)?.let { if (s.word(l, it) == null) out.add(it) }
            v.controls.forEach { (t, _, _) -> if (s.word(l, t) == null) out.add(GameMenu.titleCase(t)) }
        }
        if (v.kind == "settings" || v.kind == "photo") {
            v.title?.let { if (s.word(l, it) == null) out.add(it) }
            v.description?.let { d ->
                if (s.word(l, d) == null) {
                    val c = s.cover(l, d)
                    if (c == null) out.add(d) else c.forEach { (e, t) -> if (t == null) out.add(e) }
                }
            }
            v.list.forEach { if (s.word(l, it) == null) out.add(it) }
        }
        if (v.kind != "pause" && v.kind != "photo") return out.filter { hotovy(l, it) == null }  // texty s hotovým překladem Swift nepřekládá
        v.items.forEach { if (s.near(l, it) == null) out.add(it) }
        v.head?.first?.let { h -> if (s.word(l, h) == null) out.add(GameMenu.titleCase(h)) }
        v.side.forEach { (t, _) ->
            val ch = GameMenu.chapter(t)
            if (ch != null) { if (s.word(l, "Chapter 1") == null) out.add("Chapter $ch") } else if (s.word(l, t) == null) out.add(t)
        }
        return out.filter { hotovy(l, it) == null }  // texty s hotovým překladem Swift nepřekládá
    }

    /** Zpráva menupolozky pro TV: překlady [en] → [tr] (ze Swiftu) a vlastní překlady z profilu hry. Nic k ukázání = [MenuVolba.SKRYT]. */
    fun zprava(langCode: String, en: List<String>, tr: List<String>): String {
        val v = view ?: return MenuVolba.SKRYT
        val s = spec ?: return MenuVolba.SKRYT
        val l = lang(langCode) ?: return MenuVolba.SKRYT
        val m = en.indices.associate { en[it] to tr.getOrElse(it) { "" } }
        fun p(x: String): String = hotovy(l, x) ?: m[x]?.takeIf { it.isNotBlank() }?.let { MenuTerms.fix(it, l) } ?: x
        // tlačítka v patičce (RESTORE ALL, BACK…) – verzálkami, vlevo od / nad původními (GameMenu.footerLabels)
        val pat = if (v.footer.isEmpty()) emptyList() else GameMenu.footerLabels(v.footer,
            v.footer.map { (n, _) -> (GameMenu.footerWord(l.code, n) ?: p(paticka(n))).uppercase() }, v.kind == "settings", oblast ?: return MenuVolba.SKRYT, s.layout.footerRight)
        if (v.kind == "settings") {
            // jen vybraná záložka nad lištou a popisky ovladače ve Schématu ovládání (jako showMenuList na Androidu)
            val tab = v.items.getOrNull(v.selected)?.let { (s.word(l, it) ?: p(it)).uppercase() }
            val controls = v.controls.map { (t, _, _) -> (s.word(l, t) ?: p(GameMenu.titleCase(t))).uppercase() }
            return stitky(listOfNotNull(GameMenu.tabLabel(v.rects.getOrNull(v.selected), tab, oblast ?: return MenuVolba.SKRYT)) + GameMenu.controlLabels(v.controls, controls) + pat)
        }
        if (v.kind != "pause" && v.kind != "photo") return stitky(pat)
        val photo = v.kind == "photo"
        val items = v.items.map { s.near(l, it) ?: p(it) }
        val head = v.head?.first?.let { h -> (s.word(l, h) ?: p(GameMenu.titleCase(h))).uppercase() }
        val side = v.side.map { (t, _) ->
            val ch = GameMenu.chapter(t)
            val x = if (ch != null) (s.word(l, "Chapter 1")?.substringBeforeLast(' ')?.let { "$it $ch" } ?: p("Chapter $ch")) else s.word(l, t) ?: p(t)
            if (t.none { it.isLowerCase() }) x.uppercase() else x
        }
        val bg = if (photo) GameMenu.SETTINGS_BG else 0
        val list = (if (photo) GameMenu.photoLabels(v, items) else GameMenu.pauseLabels(v, items, oblast ?: return MenuVolba.SKRYT)) +
            GameMenu.sideLabels(v.side, side, bg = bg, selected = v.sideSel) + listOfNotNull(GameMenu.headLabel(v.head, head, bg))
        return stitky(list + pat)
    }

    /** Název tlačítka patičky pro překladač („RESTORE ALL“ → „Restore all“). */
    private fun paticka(n: String) = n.lowercase().replaceFirstChar { it.uppercase() }

    /**
     * Zpráva menupopis: nadpis a popis vybrané volby Nastavení (a Fotostudia) ve vlastním okně přes anglický popis, seznam pod ním
     * (TvSender.menuDescMessage + SubtitleOverlay.showMenuDesc na Androidu). Jinde = schovat. [velikost] = písmo pruhu v TV (sp).
     */
    fun zpravaPopis(langCode: String, en: List<String>, tr: List<String>, velikost: Int): String {
        val v = view ?: return POPIS_SKRYT
        val s = spec ?: return POPIS_SKRYT
        val l = lang(langCode) ?: return POPIS_SKRYT
        if (v.kind != "settings" && v.kind != "photo") return POPIS_SKRYT
        val box = v.descBox ?: return POPIS_SKRYT
        if (v.title == null && v.description == null) return POPIS_SKRYT
        val m = en.indices.associate { en[it] to tr.getOrElse(it) { "" } }
        fun p(x: String): String = hotovy(l, x) ?: m[x]?.takeIf { it.isNotBlank() }?.let { MenuTerms.fix(it, l) } ?: x
        val title = v.title?.let { (s.word(l, it) ?: p(it)).uppercase() }
        val desc = v.description?.let { d -> s.word(l, d) ?: s.cover(l, d)?.joinToString(" ") { (e, t) -> t ?: p(e) } ?: p(d) }
        val list = v.list.map { s.word(l, it) ?: p(it) }
        val tvMax = TvLook.textPx(velikost, 0)
        val px = if (v.descLine > 0f) kotlin.math.round(v.descLine * TvLook.SCREEN_H * 1.1f).toInt().coerceIn(22, maxOf(tvMax, 22)) else tvMax
        val apart = v.titleBox != null && !title.isNullOrBlank()
        val titlePx = if (v.titleLine > 0f) kotlin.math.round(v.titleLine * TvLook.SCREEN_H * 1.15f).toInt().coerceIn(px + 4, maxOf(px + 4, (tvMax * 1.3f).toInt())) else px + 6
        fun arr(a: FloatArray) = a.take(4).joinToString(",") { f(it) }
        val n = if (apart) ",\"nadpisMisto\":[${arr(v.titleBox!!)}],\"pismoNadpis\":${titlePx.coerceIn(16, 140)}" else ""
        val lb = v.listBox
        val sez = if (list.isNotEmpty() && lb != null && lb.size >= 4)
            ",\"seznam\":[${list.take(16).joinToString(",") { TvSender.json(it) }}],\"seznamMisto\":[${arr(lb)}],\"seznamKrok\":${kotlin.math.round(v.listStep * TvLook.SCREEN_H).toInt().coerceIn(12, 120)}" else ""
        if (box.size < 4) return POPIS_SKRYT
        return "{\"typ\":\"menupopis\",\"nadpis\":${TvSender.json(title ?: "")},\"text\":${TvSender.json(desc ?: "")},\"misto\":[${arr(box)}]," +
            "\"pismo\":${px.coerceIn(16, 120)},\"pozadi\":${GameMenu.SETTINGS_BG.coerceIn(0, 100)},\"barva\":\"#FFFFFF\"$n$sez}"
    }

    /** Stejný tvar jako TvSender.menuLabelsMessage na Androidu (ikony tlačítek v patičce ano, obrázky položek ze hry zatím ne). */
    private fun stitky(items: List<MenuLabel>): String {
        val ok = items.filter { it.box.size >= 4 && it.text.isNotBlank() }.take(32)
        if (ok.isEmpty()) return MenuVolba.SKRYT
        val p = ok.joinToString(",") {
            val mm = it.box.take(4).joinToString(",") { x -> f(x) }
            "{\"text\":${TvSender.json(it.text)},\"misto\":[$mm],\"pismo\":${it.px.coerceIn(12, 120)},\"zarovnani\":\"${if (it.right) "r" else "l"}\"," +
                "\"pozadi\":${it.bg.coerceIn(0, 100)}" + (if (it.selected) ",\"vybrana\":true" else ",\"barva\":\"${GameMenu.TINT_HEX}\"") +
                (if (it.parts.isEmpty()) "" else ",\"casti\":[" + it.parts.take(6).joinToString(",") { (pt, ic) ->
                    // ikona tlačítka (○ ✕ R1…) jen ze známých tvarů, jako TvSender.menuLabelsMessage na Androidu
                    "{\"text\":${TvSender.json(pt)}" + (ic?.takeIf { c -> c in ButtonIcons.KNOWN }?.let { c -> ",\"tlacitko\":\"$c\"" } ?: "") + "}"
                } + "]") + "}"
        }
        return "{\"typ\":\"menupolozky\",\"polozky\":[$p]}"
    }

    /** Zlomek na čtyři desetinná místa s tečkou – bez String.format (v tomto balíčku ho Kotlin pro iPhone nemá). */
    private fun f(v: Float): String {
        val x = kotlin.math.round(v.coerceIn(0f, 1f) * 10000f).toInt()
        return (x / 10000).toString() + "." + (x % 10000).toString().padStart(4, '0')
    }
}
