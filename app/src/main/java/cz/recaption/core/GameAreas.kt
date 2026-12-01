package cz.recaption.core

/**
 * Místa textů hry na obrazovce (zlomky obrazu 0–1) z profilu hry ([GameProfile.areas], pole `oblasti` v seznamu her) –
 * dají se doladit aktualizací seznamu her bez nové aplikace.
 *
 * Obecné jsou jen titulky ([subtitles], výchozí hodnoty v [AutoZone] platí pro všechny hry; profil je smí upravit).
 * Ostatní části – úkol, tip, ovládání vpravo dole, menu hry, peníze a telefon – jsou vždy jen konkrétní hry: bez oblasti
 * v profilu se daná část vůbec nečte a v kódu pro ně žádná čísla nejsou. Obecná zůstávají jen pravidla vzhledu překladu
 * (těsně vedle originálu, menší písmo podle řádku ve hře, mezery). Starší aplikace pole `oblasti` neznají a přeskočí ho.
 */
data class GameAreas(
    val subtitles: SubtitleArea = SubtitleArea(),
    /** Úkol pod titulky jen pod touto výškou (pás úkolu, titulky tam nejsou); null = úkol se nečte. */
    val objectiveTop: Float? = null,
    val tip: TipArea? = null,
    val corner: CornerArea? = null,
    val menu: MenuArea? = null,
    val money: MoneyArea? = null,
    val phone: PhoneArea? = null,
) {
    companion object {
        /** Hra bez oblastí v profilu: jen titulky (výchozí). */
        val DEFAULT = GameAreas()

        /**
         * První seznam her, který místa textů nese v poli `oblasti` (do 34 byla čísla GTA VI napevno v kódu aplikace); od téhož
         * seznamu i tvar menu a ovládání vpravo dole ([MenuShape], [CornerShape]).
         */
        const val FIRST_LIST = 35

        /**
         * Místa hry [id] ze seznamu verze [listVersion], který je v profilu nemá: pojistka [GameAreasLegacy.LEGACY] jen pro
         * seznamy pod [FIRST_LIST].
         */
        fun legacy(id: String, listVersion: Int): GameAreas? = if (listVersion < FIRST_LIST) GameAreasLegacy.LEGACY[id] else null
    }
}

/** Obdélník ve zlomcích obrazu. */
data class AreaBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /** Jako pole [vlevo, nahoře, vpravo, dole] – vždy totéž (porovnává se i totožností, nesmí se měnit). */
    val array: FloatArray by lazy { floatArrayOf(left, top, right, bottom) }
    val valid: Boolean get() = left in 0f..1f && right in 0f..1f && top in 0f..1f && bottom in 0f..1f && left < right && top < bottom
}

/**
 * Pás titulků ([AutoZone]) – jediná obecná oblast: hledání od [scanTop], místo titulků jen se středem pod [learnFrom],
 * zapamatovaný pás nejníž od [bandTop].
 */
data class SubtitleArea(
    val scanTop: Float = AutoZone.SCAN.top,
    val learnFrom: Float = AutoZone.LEARN_FROM,
    val bandTop: Float = AutoZone.BOTTOM_TOP,
)

/**
 * Tip / nápověda hry ([HelpTip]): pole čtení [box], levý okraj textu nejvýš [maxLeft], překlad nejvýš do šířky [maxRight],
 * pod originálem jen nad výškou [belowLimit].
 */
data class TipArea(val box: AreaBox, val maxLeft: Float, val maxRight: Float, val belowLimit: Float)

/**
 * Ovládání vpravo dole ([CornerPrompts]): výřez od [left] / [top], roh vyhrazený ovládání od [reservedLeft] (a od [top]),
 * překlad doleva nejdál k [leftLimit], spodní položka se středem v [bottomFrom]–[bottomTo]. Sloupec ikon tlačítek
 * [iconLeft]–[iconRight], ikona spodní položky ve výšce [iconBottom] a další po [iconStep] výš – podle jasu v nich se pozná
 * změna seznamu bez čtení ([CornerPrompts.gate]). [shape] = tvar seznamu (rozestupy, jas, verzálky…) – bez něj se roh nečte.
 */
data class CornerArea(
    val left: Float, val top: Float, val reservedLeft: Float, val leftLimit: Float, val bottomFrom: Float, val bottomTo: Float,
    val iconLeft: Float, val iconRight: Float, val iconBottom: Float, val iconStep: Float,
    val shape: CornerShape,
)

/**
 * Menu hry ([GameMenu]): popis volby se čte do [bodyBottom], překlad popisu nejníž do [descBottom], pravý okraj pruhu
 * vybrané položky menu zleva [pauseBarRight], levý okraj překladu patičky v Nastavení [footerLeft], lišta záložek
 * nahoře uprostřed nad [topBar]. Sloupce políček jasu, podle kterých se pozná otevřené menu zleva ([pauseGate]) a výběr
 * v panelu mise ([missionGate]) – políčka podle tvaru ([MenuShape.cellStep], [GameMenu.pauseCells]). [shape] = tvar menu
 * (sloupce, rozestupy, jas…) – bez něj se menu nečte.
 */
data class MenuArea(
    val bodyBottom: Float, val descBottom: Float, val pauseBarRight: Float, val footerLeft: Float, val topBar: Float,
    val pauseGate: AreaBox, val missionGate: AreaBox,
    val shape: MenuShape,
)

/** Peníze ([MoneyHud]): řádek začínající vpravo od [left] a nad [bottom] se nečte. */
data class MoneyArea(val left: Float, val bottom: Float)

/**
 * Telefon ve hře ([PhoneScreen], [PhoneZone], [PhoneGate], [PhoneNotice]): [band] = široký pás, kde se telefon hledá,
 * když poloha není známá; [notice] = upozornění (náhled zprávy) bez telefonu v ruce, SMS bublina jen z řádků od [smsLeft]
 * × [smsTop]; displej telefonu je vysoký aspoň [displayMinH] a široký [displayMinW]–[displayMaxW], výřez kolem displeje
 * sahá aspoň od [tallTop] do [tallBottom] (celý telefon na výšku); panel překladu vedle displeje vpravo, když střed
 * displeje je vlevo od [panelSide], dole nejníž [panelBottom].
 */
data class PhoneArea(
    val band: AreaBox, val notice: AreaBox, val smsLeft: Float, val smsTop: Float,
    val displayMinH: Float, val displayMinW: Float, val displayMaxW: Float, val tallTop: Float, val tallBottom: Float,
    val panelSide: Float, val panelBottom: Float,
)
