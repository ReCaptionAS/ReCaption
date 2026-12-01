package cz.recaption.core

/**
 * Místa textů hry na obrazovce (zlomky obrazu 0–1): kde se hledá pás titulků, úkol, tip, ovládání vpravo dole, menu hry
 * a peníze. Každý profil hry je může mít vlastní ([GameProfile.areas], pole `oblasti` v seznamu her), takže se dají
 * doladit aktualizací seznamu her bez nové aplikace. Výchozí hodnoty – hry bez profilu, univerzální profil a profil bez
 * pole `oblasti` – jsou konstanty v kódu jednotlivých částí ([AutoZone], [TextLogic.OBJECTIVE_ZONE_TOP], [HelpTip],
 * [CornerPrompts], [GameMenu], [MoneyHud]). Starší aplikace pole `oblasti` neznají a přeskočí ho.
 */
data class GameAreas(
    val subtitles: SubtitleArea = SubtitleArea(),
    /** Úkol pod titulky jen pod touto výškou (pás úkolu, titulky tam nejsou). */
    val objectiveTop: Float = TextLogic.OBJECTIVE_ZONE_TOP,
    val tip: TipArea = TipArea(),
    val corner: CornerArea = CornerArea(),
    val menu: MenuArea = MenuArea(),
    val money: MoneyArea = MoneyArea(),
) {
    companion object {
        val DEFAULT = GameAreas()
    }
}

/** Pás titulků ([AutoZone]): hledání od [scanTop], místo titulků jen se středem pod [learnFrom], zapamatovaný pás nejníž od [bandTop]. */
data class SubtitleArea(
    val scanTop: Float = AutoZone.SCAN.top,
    val learnFrom: Float = AutoZone.LEARN_FROM,
    val bandTop: Float = AutoZone.BOTTOM_TOP,
)

/**
 * Tip / nápověda hry ([HelpTip]): pole čtení [left]–[right] × [top]–[bottom], levý okraj textu nejvýš [maxLeft],
 * překlad nejvýš do šířky [maxRight], pod originálem jen nad výškou [belowLimit].
 */
data class TipArea(
    val left: Float = HelpTip.ZONE_L,
    val top: Float = HelpTip.ZONE_T,
    val right: Float = HelpTip.ZONE_R,
    val bottom: Float = HelpTip.ZONE_B,
    val maxLeft: Float = HelpTip.MAX_LEFT,
    val maxRight: Float = HelpTip.MAX_RIGHT,
    val belowLimit: Float = HelpTip.BELOW_LIMIT,
)

/**
 * Ovládání vpravo dole ([CornerPrompts]): výřez od [left] / [top], roh vyhrazený ovládání od [reservedLeft] (a od [top]),
 * překlad doleva nejdál k [leftLimit], spodní položka se středem v [bottomFrom]–[bottomTo].
 */
data class CornerArea(
    val left: Float = CornerPrompts.ZONE_LEFT,
    val top: Float = CornerPrompts.ZONE_TOP,
    val reservedLeft: Float = CornerPrompts.RESERVED_LEFT,
    val leftLimit: Float = CornerPrompts.LEFT_LIMIT,
    val bottomFrom: Float = CornerPrompts.BOTTOM_FROM,
    val bottomTo: Float = CornerPrompts.BOTTOM_TO,
)

/**
 * Menu hry ([GameMenu]): popis volby se čte do [bodyBottom], překlad popisu nejníž do [descBottom], pravý okraj pruhu
 * vybrané položky menu zleva [pauseBarRight], levý okraj překladu patičky v Nastavení [footerLeft], lišta záložek
 * nahoře uprostřed nad [topBar].
 */
data class MenuArea(
    val bodyBottom: Float = GameMenu.BODY_BOTTOM,
    val descBottom: Float = GameMenu.DESC_BOTTOM,
    val pauseBarRight: Float = GameMenu.PAUSE_BAR_RIGHT,
    val footerLeft: Float = GameMenu.FOOTER_LEFT,
    val topBar: Float = GameMenu.TOP_BAR,
)

/** Peníze ([MoneyHud]): řádek začínající vpravo od [left] a nad [bottom] se nečte. */
data class MoneyArea(
    val left: Float = MoneyHud.ZONE_LEFT,
    val bottom: Float = MoneyHud.ZONE_BOTTOM,
)
