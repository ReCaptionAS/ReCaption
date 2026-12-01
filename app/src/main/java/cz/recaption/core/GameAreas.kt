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

        /** První seznam her, který místa textů nese v poli `oblasti` (do 34 byla čísla GTA VI napevno v kódu aplikace). */
        const val FIRST_LIST = 35

        /**
         * Pojistka pro starší seznam her (verze pod [FIRST_LIST], uložený v mezipaměti nebo zatím jediný na serveru): hra
         * z něj bez pole `oblasti` dostane místa, která do té doby platila v kódu – jinak by GTA VI po aktualizaci aplikace
         * přišlo o úkol, tipy, ovládání vpravo dole, menu, peníze a telefon, dokud se nestáhne seznam 35. Stejná čísla
         * jako `GTA6_AREAS` v datech her (hlídá test tam). Novější seznam se řídí jen sám sebou.
         */
        val LEGACY: Map<String, GameAreas> = mapOf("gta6" to GameAreas(
            objectiveTop = 0.915f,
            tip = TipArea(AreaBox(0f, 0.03f, 0.34f, 0.55f), maxLeft = 0.10f, maxRight = 0.36f, belowLimit = 0.74f),
            corner = CornerArea(left = 0.60f, top = 0.60f, reservedLeft = 0.78f, leftLimit = 0.55f, bottomFrom = 0.94f, bottomTo = 0.975f,
                iconLeft = 0.962f, iconRight = 0.984f, iconBottom = 0.960f, iconStep = 0.048f),
            menu = MenuArea(bodyBottom = 0.85f, descBottom = 0.88f, pauseBarRight = 0.262f, footerLeft = 0.025f, topBar = 0.06f,
                pauseGate = AreaBox(0.17f, 0.18f, 0.25f, 0.652f), missionGate = AreaBox(0.775f, 0.20f, 0.835f, 0.462f)),
            money = MoneyArea(left = 0.75f, bottom = 0.14f),
            phone = PhoneArea(band = AreaBox(0.28f, 0.10f, 0.985f, 0.99f), notice = AreaBox(0.74f, 0.78f, 0.995f, 0.995f),
                smsLeft = 0.74f, smsTop = 0.70f, displayMinH = 0.38f, displayMinW = 0.12f, displayMaxW = 0.27f,
                tallTop = 0.21f, tallBottom = 0.84f, panelSide = 0.63f, panelBottom = 0.88f),
        ))

        /** Místa hry [id] ze seznamu verze [listVersion], který je v profilu nemá: pojistka [LEGACY] jen pro seznamy pod [FIRST_LIST]. */
        fun legacy(id: String, listVersion: Int): GameAreas? = if (listVersion < FIRST_LIST) LEGACY[id] else null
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
 * změna seznamu bez čtení ([CornerPrompts.gate]).
 */
data class CornerArea(
    val left: Float, val top: Float, val reservedLeft: Float, val leftLimit: Float, val bottomFrom: Float, val bottomTo: Float,
    val iconLeft: Float, val iconRight: Float, val iconBottom: Float, val iconStep: Float,
)

/**
 * Menu hry ([GameMenu]): popis volby se čte do [bodyBottom], překlad popisu nejníž do [descBottom], pravý okraj pruhu
 * vybrané položky menu zleva [pauseBarRight], levý okraj překladu patičky v Nastavení [footerLeft], lišta záložek
 * nahoře uprostřed nad [topBar]. Sloupce políček jasu, podle kterých se pozná otevřené menu zleva ([pauseGate]) a výběr
 * v panelu mise ([missionGate]) – políčka po 0,03 výšky ([GameMenu.pauseCells]).
 */
data class MenuArea(
    val bodyBottom: Float, val descBottom: Float, val pauseBarRight: Float, val footerLeft: Float, val topBar: Float,
    val pauseGate: AreaBox, val missionGate: AreaBox,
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
