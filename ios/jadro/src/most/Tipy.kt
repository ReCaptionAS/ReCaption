// Tipy hry vlevo nahoře „Tip: …“) z iPhonu – jako startTip / checkTip na Androidu: čtení pole tipu (core/HelpTip),
// ustálení (TipTracker) a zpráva do TV „menupopis“ (TvSender.menuDescMessage) s překladem pod anglickým boxem.
// Jas písma (Android bere jen bílé písmo) iPhone zatím nezkoumá – HelpTip.read bez [light].
package cz.recaption.ios

import cz.recaption.core.GameMenu
import cz.recaption.core.GameOptions
import cz.recaption.core.GameProfiles
import cz.recaption.core.HelpTip
import cz.recaption.core.MenuLine
import cz.recaption.core.Tip
import cz.recaption.core.TipTracker
import cz.recaption.core.TvLook
import cz.recaption.core.TvSender

class TipyHry(val hraId: String) {
    private val tracker = TipTracker()
    private var tip: Tip? = null

    /** Místo tipu z profilu hry; bez něj se tipy nečtou. */
    private val oblast = GameProfiles.of(hraId.ifEmpty { null }).places.tip

    /** Pole čtení tipu (zlomky obrazu, počátek vlevo nahoře) pro regionOfInterest ve Swiftu; bez oblasti prázdné (0). */
    val vlevo: Float get() = oblast?.box?.left ?: 0f
    val nahore: Float get() = oblast?.box?.top ?: 0f
    val vpravo: Float get() = oblast?.box?.right ?: 0f
    val dole: Float get() = oblast?.box?.bottom ?: 0f

    /**
     * Řádky přečtené v poli tipu ([radky] v pixelech celého snímku [sirka] × [vyska]) → null = beze změny,
     * "" = tip zmizel (schovat), jinak anglický text tipu k překladu.
     */
    fun precti(radky: List<RadekObrazu>, sirka: Int, vyska: Int): String? {
        val lines = radky.map { MenuLine(it.text, it.left, it.top, it.right, it.bottom, 255) }
        val (t, zmena) = tracker.update(HelpTip.read(lines, sirka, vyska, oblast ?: return null))
        if (!zmena) return null
        tip = t
        return t?.text ?: ""
    }

    /** Zpráva do TV s překladem [preklad] pod anglickým tipem (místo, písmo a pozadí jako SubtitleOverlay.showMenuDesc). */
    fun zprava(preklad: String): String {
        val t = tip ?: return schovat()
        if (preklad.isBlank()) return schovat()
        val max = TvLook.textPx(VzhledTv.VELIKOST, 0).coerceAtLeast(22)
        val px = if (t.lineH > 0f) kotlin.math.round(t.lineH * 0.95f * TvLook.SCREEN_H * 1.1f).toInt().coerceIn(22, max) else max
        // stejný tvar jako TvSender.menuDescMessage na Androidu (ta na iPhonu není – náhrada TvSender umí jen json)
        val m = HelpTip.place(t, oblast ?: return schovat()).joinToString(",") { f(it) }
        return "{\"typ\":\"menupopis\",\"nadpis\":\"\",\"text\":${TvSender.json(preklad)},\"misto\":[$m]," +
            "\"pismo\":${px.coerceIn(16, 120)},\"pozadi\":${GameMenu.SETTINGS_BG},\"barva\":\"#FFFFFF\"}"
    }

    /** Zlomek 0..1 na čtyři desetinná místa s tečkou – bez String.format (na iPhonu v tomto balíčku není). */
    private fun f(v: Float): String {
        val x = kotlin.math.round(v.coerceIn(0f, 1f) * 10000f).toInt()
        return (x / 10000).toString() + "." + (x % 10000).toString().padStart(4, '0')
    }

    fun schovat(): String = "{\"typ\":\"menupopis\",\"text\":\"\"}"

    fun reset() { tracker.reset(); tip = null }

    companion object {
        /** Má hra tipy zapnuté v základu (GameOptions.GAME_DEFAULTS –? Podle toho se v Titulkách ukáže volba Tipy hry. */
        fun vychozi(hraId: String): Boolean = GameOptions.GAME_DEFAULTS[hraId]?.contains(GameOptions.Option.TIP) == true
    }
}

/** Pro Swift bez companion: volba Tipy hry se ukáže u hry s rohem ovládání v profilu (jako Android), výchozí zapnuto u. */
object TipyVolba {
    fun maTipy(hraId: String): Boolean = hraId.isNotEmpty() && cz.recaption.core.GameProfiles.of(hraId).cornerSpec != null &&
        cz.recaption.core.GameProfiles.of(hraId).places.tip != null
    fun vychozi(hraId: String): Boolean = TipyHry.vychozi(hraId)
}
