// Menu vpravo dole na iPhonu (nápovědy tlačítek „R1 CALL · L2 LUCIA“, jako startCorner / checkCorner / showCorner na Androidu,
// 30. 11. 2026): volba hry „Menu vpravo dole“ (vypnuto / nad položkami / přes položky, výchozí vypnuto jako na Androidu).
// Rozpoznání položek, sledování seznamu a místa překladů jsou společné s Androidem (core/CornerPrompts.kt: CornerPrompts.read,
// CornerTracker, CornerPrompts.boxes); Swift dodá řádky z Vision s jasem písma (90. percentil jako brightP90) a jasy
// políček levné brány (otisk výřezu), přeloží, co profil hry nezná (offline), a zprávu `roh` pošle do TV.
package cz.recaption.ios

import cz.recaption.core.CornerPrompts
import cz.recaption.core.CornerTracker
import cz.recaption.core.CornerView
import cz.recaption.core.GameMenu
import cz.recaption.core.GameOptions
import cz.recaption.core.GameProfiles
import cz.recaption.core.Lang
import cz.recaption.core.MenuLine
import cz.recaption.core.MenuWord
import cz.recaption.core.PhoneScreen
import cz.recaption.core.ReadyKind
import cz.recaption.core.ReadyStore
import cz.recaption.core.TextLogic
import cz.recaption.core.TvLook
import cz.recaption.core.TvSender

object RohVolba {
    /** Zná profil hry menu vpravo dole? */
    fun maRoh(hraId: String): Boolean = GameOptions.hasOptions(hraId) && GameProfiles.of(hraId).cornerSpec != null &&
        GameProfiles.of(hraId).places.corner != null

    /** Volba: 0 = vypnuto, 1 = nad položkami (překlad vlevo vedle), 2 = přes položky. Klíč jako na Androidu (corner_menu@<hra>). */
    const val VYPNUTO = 0
    const val NAD = 1
    const val PRES = 2
    fun klic(hraId: String): String = GameOptions.key(GameOptions.Option.CORNER, hraId)

    /** Schovat menu vpravo dole v TV (TvSender.CORNER_HIDE). */
    const val SKRYT = "{\"typ\":\"roh\",\"polozky\":[]}"

}

/** Menu vpravo dole jedné hry v jednom režimu (nová instance při změně hry nebo volby). Jen z fronty čtení. */
class RohHry(val hraId: String, val rezim: Int) {
    private val spec = GameProfiles.of(hraId.ifEmpty { null }).cornerSpec
    /** Místo ovládání vpravo dole z profilu hry; bez něj se roh nečte. */
    private val oblast = GameProfiles.of(hraId.ifEmpty { null }).places.corner

    /** Výřez, kde se čte (zlomky celého snímku, počátek vlevo nahoře). */
    val vlevo: Float get() = oblast?.left ?: 1f
    val nahore: Float get() = oblast?.top ?: 1f

    /** Políčka otisku (CornerPrompts.print jako na Androidu) po čtyřech zlomcích – Swift změří průměrný jas každého. */
    fun otisk(): List<Float> = oblast?.let { CornerPrompts.print(it).flatMap { b -> b.take(4) } } ?: emptyList()
    private val tracker = CornerTracker()
    private var view: CornerView? = null
    private var brana: IntArray? = null
    private var otisk: IntArray? = null
    private var stejne = 0
    private var ctenoV = 0L
    private var kontrolaV = -10_000L

    val zapnuto: Boolean get() = spec != null && oblast != null && rezim > 0
    /** Je teď v TV ukázané? */
    val ukazany: Boolean get() = view != null
    /** Seznam je ovládání telefonu ve hře (BACK/EXIT a SCROLL, SEND…) – brána telefonu se otevře i bez tvaru displeje. */
    val ovladaniTelefonu: Boolean get() = CornerPrompts.phoneControls(view)
    /** Postava drží čitelný předmět („PUT DOWN“) – stejný tvar jako telefon, ale telefon to není. */
    val drziPredmet: Boolean get() = CornerPrompts.holdingItem(view)

    /**
     * Číst teď roh? (startCorner na Androidu) Bez seznamu nejvýš 1× za 1 s, se seznamem 1× za 0,5 s; [jasy] = průměrný jas
     * políček [otisk] tohoto snímku. Beze změny jasu ikon (bez seznamu) / otisku (se seznamem) se nečte, nejdéle 3 s.
     */
    fun cist(jasy: List<Int>, nyni: Long): Boolean {
        if (!zapnuto) return false
        val ukazano = view != null
        if (nyni - kontrolaV < (if (ukazano) 500 else 1000)) return false
        kontrolaV = nyni
        val vse = jasy.toIntArray()
        val n = CornerPrompts.gate(oblast ?: return false).size
        if (vse.size < n) return false
        val g = vse.copyOfRange(0, n)
        val minulaBrana = brana
        brana = g
        val minulyOtisk = otisk
        otisk = vse
        stejne = if (PhoneScreen.changed(minulyOtisk, vse, 8)) 0 else stejne + 1
        if (ukazano && stejne >= 2 && nyni - ctenoV < 3000) return false
        if (!ukazano && minulaBrana != null && !GameMenu.watchChanged(minulaBrana, g, 20) && nyni - ctenoV < 3000) return false
        ctenoV = nyni
        return true
    }

    /**
     * Přečtené řádky výřezu (rámečky v pixelech celého snímku, jas písma) → 0 = beze změny, 1 = nový / změněný seznam
     * (přeložit [kPrekladu], poslat [zprava]), 2 = seznam zmizel (poslat [RohVolba.SKRYT]).
     */
    fun precti(radky: List<RadekMenu>, sirka: Int, vyska: Int): Int {
        val s = spec ?: return 0
        val lines = radky.map { r ->
            MenuLine(r.text, r.left, r.top, r.right, r.bottom, r.jas, r.slova.map { MenuWord(it.text, it.left, it.top, it.right, it.bottom, it.jas) })
        }
        val read = CornerPrompts.read(lines, sirka, vyska, s, oblast ?: return 0)
        val r = tracker.update(read, s.layout)
        if (!r.changed) return 0
        val bylo = view
        view = r.view
        return if (r.view != null) 1 else if (bylo != null) 2 else 0
    }

    fun reset() { tracker.reset(); view = null; brana = null; otisk = null; stejne = 0 }

    private fun lang(kod: String) = Lang.targets.firstOrNull { it.code == kod }

    /** Anglické položky, které profil hry ani slovník akcí nezná – přeloží je Swift (offline), jako menuTranslate na Androidu. */
    fun kPrekladu(langCode: String): List<String> {
        val v = view ?: return emptyList()
        val s = spec ?: return emptyList()
        val l = lang(langCode) ?: return emptyList()
        return v.items.filter { s.word(l, it.text) == null && CornerPrompts.action(l, it.text) == null }
            .map { CornerPrompts.titleCase(it.text) }.distinct()
            .filter { hotovy(l, it) == null }  // texty s hotovým překladem Swift nepřekládá
    }

    /**
     * Hotový překlad položky ze souboru hotových překladů hry (od 1.4.x, core/ReadyLines, druh „h“ – jako menuTranslate(kind =
     * CORNER) na Androidu; dřív iPhone položky vpravo dole překládal jen offline). iPhone čte jen anglické ovládání.
     */
    private fun hotovy(l: Lang, x: String): String? =
        ReadyStore.of(hraId, "en", l.code)?.find(x, ReadyKind.CORNER)?.let { TextLogic.finishTranslation(x, it) }

    /**
     * Zpráva `roh` pro TV (TvSender.cornerMessage + SubtitleOverlay.showCorner na Androidu): překlady verzálkami jako ve hře,
     * šedé položky šedě, místo každého řádku z CornerPrompts.boxes; [pruhlednost] = pozadí pruhu z Titulků (aspoň 60 / 85 %).
     */
    fun zprava(langCode: String, en: List<String>, tr: List<String>, pruhlednost: Int): String {
        val v = view ?: return RohVolba.SKRYT
        val s = spec ?: return RohVolba.SKRYT
        val l = lang(langCode) ?: return RohVolba.SKRYT
        val m = en.indices.associate { en[it] to tr.getOrElse(it) { "" } }
        val radky = v.items.map { item ->
            val t = s.word(l, item.text) ?: CornerPrompts.action(l, item.text)
                ?: CornerPrompts.titleCase(item.text).let { x -> hotovy(l, x) ?: m[x]?.takeIf { it.isNotBlank() } ?: x }
            CornerPrompts.line(t.uppercase(), item) to item.dim
        }
        val boxes = CornerPrompts.boxes(v, rezim, s)
        if (radky.isEmpty() || boxes.size != radky.size || boxes.any { it.size < 4 }) return RohVolba.SKRYT
        val pozadi = maxOf(pruhlednost, if (rezim == RohVolba.NAD) 60 else 85).coerceIn(0, 100)
        val pismo = kotlin.math.round(CornerPrompts.textHeight(v) * TvLook.SCREEN_H).toInt().coerceIn(12, 120)
        val p = radky.indices.joinToString(",") { i ->
            "{\"text\":${TvSender.json(radky[i].first)},\"misto\":[${boxes[i].take(4).joinToString(",") { f(it) }}],\"seda\":${radky[i].second}}"
        }
        return "{\"typ\":\"roh\",\"rezim\":\"${if (rezim == RohVolba.NAD) "nad" else "pres"}\",\"pismo\":$pismo," +
            "\"pozadi\":$pozadi,\"barva\":\"${GameMenu.TINT_HEX}\",\"polozky\":[$p]}"
    }

    /** Do záznamu (CORNER|show|…): položky a kolik je šedých. */
    fun popis(): String = view?.let { v ->
        v.items.joinToString(",") { it.text + (if (it.suffix.isEmpty()) "" else " " + it.suffix) } + "|seda=" + v.items.count { it.dim }
    } ?: ""

    /** Zlomek na čtyři desetinná místa s tečkou – bez String.format (v tomto balíčku ho Kotlin pro iPhone nemá). */
    private fun f(v: Float): String {
        val x = kotlin.math.round(v.coerceIn(0f, 1f) * 10000f).toInt()
        return (x / 10000).toString() + "." + (x % 10000).toString().padStart(4, '0')
    }
}
