package cz.recaption.core

/**
 * Tvar menu hry a ovládání vpravo dole z profilu hry (pole `tvar` v `oblasti.menu` a `oblasti.roh` seznamu her): čísla,
 * podle kterých se ta část na obrazovce pozná – rozestupy řádků, sloupce, mezní hodnoty jasu a barev, nejmenší počty – a slova
 * tlačítek. V kódu je jen obecný motor; čísla má jen hra, která tu část zná (u GTA VI změřená na snímcích, `GTA6_AREAS`
 * v datech her). Hra bez tvaru tu část nečte (oblast bez tvaru je neúplná). Obecná zůstávají pravidla vzhledu překladu
 * (písmo, podklad, mezery vedle originálu).
 *
 * Čísla jsou pojmenovaná ([MenuShape.KEYS], [CornerShape.KEYS]) – seznam her je nese pod stejnými názvy, každé musí být
 * vyplněné. Polohy jsou zlomky obrazu (0–1), jas 0–255, počty celá čísla.
 */
abstract class ShapeNumbers(val values: Map<String, Float>, keys: List<String>) {
    init {
        val missing = keys.filter { values[it]?.isFinite() != true }
        require(missing.isEmpty()) { "tvar bez: " + missing.joinToString() }
    }

    protected fun n(key: String): Float = values.getValue(key)
    protected fun i(key: String): Int = Math.round(values.getValue(key))

    override fun equals(other: Any?): Boolean = other is ShapeNumbers && other::class == this::class && other.values == values && extra() == other.extra()
    override fun hashCode(): Int = values.hashCode() * 31 + extra().hashCode()
    /** Další (ne číselné) části tvaru pro porovnání. */
    protected open fun extra(): Any = Unit
}

/**
 * Tvar menu hry ([GameMenu], [MenuTracker]): kde se hledají položky menu zleva, podmenu, Fotostudio, lišta záložek, nadpis
 * a popis volby, panel mise, schéma ovladače, volby Nastavení a patička; jas vybrané položky a znaku otevřeného menu.
 * [footer] = známá tlačítka patičky (název verzálkami → ikona tlačítka „x“, „o“, „s“, „t“, „R3“…, prázdné = bez ikony).
 */
class MenuShape(values: Map<String, Float>, val footer: Map<String, String>) : ShapeNumbers(values, KEYS) {
    // menu zleva a podmenu
    /** Položky menu zleva: levý okraj nejvýš, horní okraj od – do (zlomky). */
    val pauseLeft = n("zlevaVlevoDo"); val pauseTop = n("zlevaNahoreOd"); val pauseBottom = n("zlevaNahoreDo")
    /** Kolik známých položek / záložek musí být vidět, aby to bylo menu. */
    val minItems = i("polozekAspon")
    /** Podmenu: horní okraj položek od, kolik položek aspoň; nadpis podmenu vlevo do a nahoře do. */
    val subTop = n("podmenuNahoreOd"); val subMin = i("podmenuAspon"); val subHeadLeft = n("podmenuNadpisVlevoDo"); val subHeadTop = n("podmenuNadpisNahoreDo")
    /** Překlad menu zleva: odsazení vpravo od nejdelší položky, sloupec nejméně / nejvýš. */
    val boxGap = n("prekladOdsazeni"); val boxMin = n("prekladSloupecOd"); val boxMax = n("prekladSloupecDo")
    /** Místo měření bílého pruhu položky: mezera za textem, šířka, nejmenší šířka, pravý okraj pruhu. */
    val barGap = n("pruhZaTextem"); val barW = n("pruhSirka"); val barMinW = n("pruhAspon"); val barRight = n("pruhDo")
    /** Překlad položky začíná nejdál tolik před pravým okrajem pruhu ([MenuArea.pauseBarRight]). */
    val barMargin = n("pruhOkraj")
    /** Vybraná položka: nejsvětlejší aspoň a o tolik světlejší než druhá; pruh zmizel pod jasem [barLit]. */
    val selBright = i("vyberJasOd"); val selGap = i("vyberRozdilOd"); val barLit = i("vyberPruhOd")

    // lišta záložek Nastavení / mapy
    /** Záložky: horní okraj řádku do; bílý rámeček vybrané (jas aspoň a o tolik nad mediánem). */
    val tabsTop = n("zalozkyNahoreDo"); val whiteMin = i("bilaJasOd"); val whiteOverMedian = i("bilaNadMedian")
    /** Pás pod písmeny záložky (od – do jako podíl výšky písma). */
    val underFrom = n("podPismemOd"); val underTo = n("podPismemDo")
    /** Lišta mapy: vybraná záložka tmavší – ostatní aspoň [peakWhite], o [peakGap] světlejší. */
    val peakWhite = i("listaBilaOd"); val peakGap = i("listaTmavsiO")

    // nadpis a popis volby vpravo
    /** Nadpis popisu: levý okraj od, horní od – do; sloupec popisu (odchylka levého okraje); výchozí sloupec a výška překladu. */
    val headLeft = n("popisVlevoOd"); val headTop = n("popisNahoreOd"); val headBottom = n("popisNahoreDo"); val bodyCol = n("popisOdchylka")
    val descX = n("popisSloupec"); val descY = n("popisVyska")
    /** Překlad nadpisu nejvýš od (pod lištou záložek). */
    val titleTop = n("nadpisPrekladOd")
    /** Seznam pod popisem: odsazení od prvního řádku popisu. */
    val listIndent = n("seznamOdsazeni")
    /** Brief: text vpravo od, nahoře od. */
    val briefLeft = n("briefVlevoOd"); val briefTop = n("briefNahoreOd")

    // patička a seznam vpravo dole na mapě
    val footerTop = n("patickaNahoreOd"); val footerLeft = n("patickaVlevoOd"); val mapTop = n("mapaNahoreOd"); val mapLeft = n("mapaVlevoOd")

    // Fotostudio
    val photoHeadLeft = n("fotoNadpisVlevoDo"); val photoHeadTop = n("fotoNadpisNahoreDo")
    val photoPanelBottom = n("fotoPanelDo"); val photoPanelLeft = n("fotoPanelVlevoDo"); val photoPanelRight = n("fotoPanelVpravoDo")
    val photoOptLeft = n("fotoVolbyVlevoDo"); val photoBtnLeft = n("fotoTlacitkaVlevoOd"); val photoBtnTop = n("fotoTlacitkaNahoreOd")
    val photoDescRight = n("fotoPopisVpravoDo"); val photoCol = n("fotoSloupec"); val photoRight = n("fotoPrekladDo"); val photoStep = n("fotoKrok")

    // znak otevřeného menu a panel mise (políčka jasu)
    /** Políčka sloupce znaku: krok a výška. */
    val cellStep = n("znakKrok"); val cellH = n("znakVyska")
    /** Menu zleva: políček aspoň, pozadí (mimo pruh) aspoň; pruh aspoň, pozadí nejvýš, rozptyl pozadí nejvýš, rozdíl aspoň. */
    val gateCells = i("znakPolicekAspon"); val gateRest = i("znakPozadiAspon"); val gateLit = i("znakSvetlyOd"); val gateDark = i("znakTmavyDo")
    val gateSpread = i("znakRozptylDo"); val gateGap = i("znakRozdilOd")
    /** Panel mise: políček aspoň, pozadí aspoň, pozadí nejvýš, rozdíl aspoň. */
    val sideCells = i("misePolicekAspon"); val sideRest = i("misePozadiAspon"); val sideDark = i("miseTmavyDo"); val sideGap = i("miseRozdilOd")
    /** Panel mise: řádky vpravo od, nahoře od, dole do; místo pruhu (levý konec, šířka, mezera před textem, nejmenší šířka). */
    val sideLeft = n("miseVlevoOd"); val sideTop = n("miseNahoreOd"); val sideBottom = n("miseDoleDo")
    val sideBarFrom = n("misePruhOd"); val sideBarW = n("misePruhSirka"); val sideBarGap = n("misePruhMezera"); val sideBarMin = n("misePruhAspon")

    // schéma ovladače a volby Nastavení
    val ctlTop = n("ovladacNahoreOd"); val ctlBottom = n("ovladacDoleDo"); val ctlLeft = n("ovladacVlevoOd")
    val ctlLeftCol = n("ovladacLevyDo"); val ctlRightCol = n("ovladacPravyOd"); val ctlMin = i("ovladacAspon")
    val optLeft = n("volbyVlevoDo"); val optRight = n("volbyVpravoDo"); val optTop = n("volbyNahoreOd"); val optBottom = n("volbyDoleDo")
    /** Pásy seznamu voleb Nastavení hlídané na každém snímku: počet, první, krok, vlevo, vpravo, výška; změna jasu o víc než [watchChange]. */
    val watchN = i("hlidatPocet"); val watchTop = n("hlidatOd"); val watchStep = n("hlidatKrok"); val watchLeft = n("hlidatVlevo")
    val watchRight = n("hlidatVpravo"); val watchH = n("hlidatVyska"); val watchChange = i("hlidatZmena")

    /** Pásy seznamu voleb Nastavení ([GameMenu.watch]). */
    val watch: List<FloatArray> = (0 until watchN).map { k -> val y = watchTop + k * watchStep; floatArrayOf(watchLeft, y, watchRight, y + watchH) }

    internal val footerKeys = footer.keys.associateBy { TextLogic.simplify(it) }
    internal val footerLoose = footer.keys.associateBy { GameMenu.looseKey(it) }
    /** Ikona tlačítka patičky, nebo null. */
    fun footerIcon(name: String): String? = footer[name]?.ifEmpty { null }

    override fun extra(): Any = footer

    companion object {
        val KEYS = listOf(
            "zlevaVlevoDo", "zlevaNahoreOd", "zlevaNahoreDo", "polozekAspon", "podmenuNahoreOd", "podmenuAspon", "podmenuNadpisVlevoDo",
            "podmenuNadpisNahoreDo", "prekladOdsazeni", "prekladSloupecOd", "prekladSloupecDo", "pruhZaTextem", "pruhSirka", "pruhAspon",
            "pruhDo", "pruhOkraj", "vyberJasOd", "vyberRozdilOd", "vyberPruhOd",
            "zalozkyNahoreDo", "bilaJasOd", "bilaNadMedian", "podPismemOd", "podPismemDo", "listaBilaOd", "listaTmavsiO",
            "popisVlevoOd", "popisNahoreOd", "popisNahoreDo", "popisOdchylka", "popisSloupec", "popisVyska", "nadpisPrekladOd",
            "seznamOdsazeni", "briefVlevoOd", "briefNahoreOd",
            "patickaNahoreOd", "patickaVlevoOd", "mapaNahoreOd", "mapaVlevoOd",
            "fotoNadpisVlevoDo", "fotoNadpisNahoreDo", "fotoPanelDo", "fotoPanelVlevoDo", "fotoPanelVpravoDo", "fotoVolbyVlevoDo",
            "fotoTlacitkaVlevoOd", "fotoTlacitkaNahoreOd", "fotoPopisVpravoDo", "fotoSloupec", "fotoPrekladDo", "fotoKrok",
            "znakKrok", "znakVyska", "znakPolicekAspon", "znakPozadiAspon", "znakSvetlyOd", "znakTmavyDo", "znakRozptylDo", "znakRozdilOd",
            "misePolicekAspon", "misePozadiAspon", "miseTmavyDo", "miseRozdilOd", "miseVlevoOd", "miseNahoreOd", "miseDoleDo",
            "misePruhOd", "misePruhSirka", "misePruhMezera", "misePruhAspon",
            "ovladacNahoreOd", "ovladacDoleDo", "ovladacVlevoOd", "ovladacLevyDo", "ovladacPravyOd", "ovladacAspon",
            "volbyVlevoDo", "volbyVpravoDo", "volbyNahoreOd", "volbyDoleDo",
            "hlidatPocet", "hlidatOd", "hlidatKrok", "hlidatVlevo", "hlidatVpravo", "hlidatVyska", "hlidatZmena",
        )
    }
}

/**
 * Tvar ovládání vpravo dole ([CornerPrompts]): výška a pravý okraj řádku položky, verzálky, rozestup řádků, šedá položka,
 * značka mise před položkou, políčka brány a otisku a obecné položky, které samy seznam netvoří ([generic]).
 */
class CornerShape(values: Map<String, Float>, val generic: Set<String>) : ShapeNumbers(values, KEYS) {
    /** Výška rámečku řádku od – do (zlomek výšky); položka končí vpravo od – do (zlomek šířky). */
    val lineMin = n("vyskaOd"); val lineMax = n("vyskaDo"); val rightFrom = n("vpravoKonciOd"); val rightTo = n("vpravoKonciDo")
    /** Řádky výřezu jen s pravým okrajem vpravo od (zlomek šířky). */
    val zoneRight = n("vyrezVpravoOd")
    /** Podíl verzálek aspoň; slov v položce nejvýš; mezera mezi slovy (v rámečcích řádku) nad tolik výšek = vodorovná lišta. */
    val upper = n("verzalkyPodil"); val maxWords = i("slovNejvys"); val barGap = n("listaMezera")
    /** Řádek vypadá jako ovládání ([CornerPrompts.looksLikePrompt]): písmen aspoň, slov nejvýš, konec nejdál tolik před ikonami. */
    val promptLetters = i("pokynPismenAspon"); val promptWords = i("pokynSlovNejvys"); val promptRight = n("pokynPredIkonami")
    /** Šedá (neaktivní) položka: jas písma pod. */
    val dim = i("sedaDo")
    /** Položek nejvýš; rozestup, když je vidět jen jedna. */
    val maxItems = i("polozekNejvys"); val step = n("krok")
    /** Rozestup sousedních položek od – do, s jednou vynechanou od – do; o kolik výš musí být další; pravé okraje stejné do. */
    val stepFrom = n("krokOd"); val stepTo = n("krokDo"); val skipFrom = n("dvojKrokOd"); val skipTo = n("dvojKrokDo")
    val above = n("nadSebou"); val align = n("zarovnaniDo")
    /** Ikona tlačítka jako samostatný řádek: od tolik před koncem položky do tolik za ním (zlomky šířky). */
    val iconBefore = n("ikonaPred"); val iconAfter = n("ikonaZa")
    /** Vodorovná lišta: jiný text na stejném řádku vlevo od položky, začíná vpravo od. */
    val barLeft = n("listaVlevoOd")
    /** Kotouč ikony přilepený ke slovu: přesah aspoň a šířka. */
    val discMin = n("kotoucPresah"); val discW = n("kotoucSirka")
    /** Políčka brány ([CornerPrompts.gate]): polovina výšky; otisk – textová políčka od, střed, do (vlevo od ikon). */
    val gateHalf = n("branaPulVysky"); val printFrom = n("otiskOd"); val printMid = n("otiskStred"); val printTo = n("otiskDo")
    /** Změna jasu brány, od které se čte znovu. */
    val gateChange = i("branaZmena")
    /** Značka mise vlevo od položky: okno (vlevo od textu od – do, polovina výšky) a barva (R od, B od, R−G od, B−G od). */
    val markFrom = n("znackaOd"); val markTo = n("znackaDo"); val markHalf = n("znackaPulVysky")
    val markR = i("znackaCervenaOd"); val markB = i("znackaModraOd"); val markRG = i("znackaCervenaNadZelenou"); val markBG = i("znackaModraNadZelenou")

    override fun extra(): Any = generic

    companion object {
        val KEYS = listOf(
            "vyskaOd", "vyskaDo", "vpravoKonciOd", "vpravoKonciDo", "vyrezVpravoOd", "verzalkyPodil", "slovNejvys", "listaMezera",
            "pokynPismenAspon", "pokynSlovNejvys", "pokynPredIkonami", "sedaDo", "polozekNejvys", "krok",
            "krokOd", "krokDo", "dvojKrokOd", "dvojKrokDo", "nadSebou", "zarovnaniDo", "ikonaPred", "ikonaZa", "listaVlevoOd",
            "kotoucPresah", "kotoucSirka", "branaPulVysky", "otiskOd", "otiskStred", "otiskDo", "branaZmena",
            "znackaOd", "znackaDo", "znackaPulVysky", "znackaCervenaOd", "znackaModraOd", "znackaCervenaNadZelenou", "znackaModraNadZelenou",
        )
    }
}
