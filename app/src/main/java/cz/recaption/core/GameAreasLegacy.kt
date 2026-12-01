package cz.recaption.core

/**
 * Přechodná pojistka pro starší seznam her (do verze 34) – jediné místo v kódu aplikace s čísly konkrétní hry (GTA VI):
 * místa textů ([GameAreas]) a tvar menu a ovládání vpravo dole ([MenuShape], [CornerShape]). Všechno ostatní bere čísla
 * jen z profilu hry ze seznamu her. Až seznam 35+ bude všude (a iPhone / PC volají menu s oblastí), soubor se smaže
 * i s [GameAreas.legacy] a přechodnými obaly v [GameMenu] (`under`, `pauseGate`, `missionGate`, `WATCH`, `watchChanged`).
 */
object GameAreasLegacy {
    /**
     * Pojistka pro starší seznam her (verze pod [FIRST_LIST], uložený v mezipaměti nebo zatím jediný na serveru): hra
     * z něj bez pole `oblasti` dostane místa, která do té doby platila v kódu – jinak by GTA VI po aktualizaci aplikace
     * přišlo o úkol, tipy, ovládání vpravo dole, menu, peníze a telefon, dokud se nestáhne seznam 35. Stejná čísla
     * jako `GTA6_AREAS` v datech her (hlídá test tam), od seznamu 35 i s tvarem menu a rohu. Novější seznam se řídí jen sám sebou.
     */
    val LEGACY: Map<String, GameAreas> = mapOf("gta6" to GameAreas(
        objectiveTop = 0.915f,
        tip = TipArea(AreaBox(0f, 0.03f, 0.34f, 0.55f), maxLeft = 0.10f, maxRight = 0.36f, belowLimit = 0.74f),
        corner = CornerArea(left = 0.60f, top = 0.60f, reservedLeft = 0.78f, leftLimit = 0.55f, bottomFrom = 0.94f, bottomTo = 0.975f,
            iconLeft = 0.962f, iconRight = 0.984f, iconBottom = 0.960f, iconStep = 0.048f,
            shape = CornerShape(mapOf(
                "vyskaOd" to 0.011f, "vyskaDo" to 0.040f, "vpravoKonciOd" to 0.92f, "vpravoKonciDo" to 0.99f, "vyrezVpravoOd" to 0.5f, "verzalkyPodil" to 0.8f, "slovNejvys" to 4f, "listaMezera" to 1.5f,
                "pokynPismenAspon" to 3f, "pokynSlovNejvys" to 5f, "pokynPredIkonami" to 0.062f, "sedaDo" to 190f, "polozekNejvys" to 8f, "krok" to 0.048f,
                "krokOd" to 0.040f, "krokDo" to 0.070f, "dvojKrokOd" to 0.085f, "dvojKrokDo" to 0.135f, "nadSebou" to 0.02f, "zarovnaniDo" to 0.03f, "ikonaPred" to 0.01f, "ikonaZa" to 0.05f, "listaVlevoOd" to 0.55f,
                "kotoucPresah" to 0.010f, "kotoucSirka" to 0.020f, "branaPulVysky" to 0.012f, "otiskOd" to 0.162f, "otiskStred" to 0.082f, "otiskDo" to 0.002f, "branaZmena" to 20f,
                "znackaOd" to 0.022f, "znackaDo" to 0.004f, "znackaPulVysky" to 0.005f, "znackaCervenaOd" to 190f, "znackaModraOd" to 130f, "znackaCervenaNadZelenou" to 80f, "znackaModraNadZelenou" to 35f,
            ), setOf("BACK", "SELECT", "EXIT"))),
        menu = MenuArea(bodyBottom = 0.85f, descBottom = 0.88f, pauseBarRight = 0.262f, footerLeft = 0.025f, topBar = 0.06f,
            pauseGate = AreaBox(0.17f, 0.18f, 0.25f, 0.652f), missionGate = AreaBox(0.775f, 0.20f, 0.835f, 0.462f),
            shape = MenuShape(mapOf(
                "zlevaVlevoDo" to 0.25f, "zlevaNahoreOd" to 0.15f, "zlevaNahoreDo" to 0.7f, "polozekAspon" to 3f, "podmenuNahoreOd" to 0.12f, "podmenuAspon" to 2f, "podmenuNadpisVlevoDo" to 0.1f, "podmenuNadpisNahoreDo" to 0.15f, "prekladOdsazeni" to 0.03f, "prekladSloupecOd" to 0.3f, "prekladSloupecDo" to 0.6f, "pruhZaTextem" to 0.01f, "pruhSirka" to 0.05f, "pruhAspon" to 0.03f, "pruhDo" to 0.25f, "pruhOkraj" to 0.03f, "vyberJasOd" to 130f, "vyberRozdilOd" to 40f, "vyberPruhOd" to 150f,
                "zalozkyNahoreDo" to 0.12f, "bilaJasOd" to 190f, "bilaNadMedian" to 70f, "podPismemOd" to 0.08f, "podPismemDo" to 0.38f, "listaBilaOd" to 215f, "listaTmavsiO" to 35f,
                "popisVlevoOd" to 0.5f, "popisNahoreOd" to 0.05f, "popisNahoreDo" to 0.5f, "popisOdchylka" to 0.06f, "popisSloupec" to 0.55f, "popisVyska" to 0.34f, "nadpisPrekladOd" to 0.11f, "seznamOdsazeni" to 0.012f, "briefVlevoOd" to 0.4f, "briefNahoreOd" to 0.07f,
                "patickaNahoreOd" to 0.9f, "patickaVlevoOd" to 0.5f, "mapaNahoreOd" to 0.72f, "mapaVlevoOd" to 0.78f,
                "fotoNadpisVlevoDo" to 0.08f, "fotoNadpisNahoreDo" to 0.2f, "fotoPanelDo" to 0.75f, "fotoPanelVlevoDo" to 0.15f, "fotoPanelVpravoDo" to 0.4f, "fotoVolbyVlevoDo" to 0.08f, "fotoTlacitkaVlevoOd" to 0.7f, "fotoTlacitkaNahoreOd" to 0.5f, "fotoPopisVpravoDo" to 0.45f, "fotoSloupec" to 0.296f, "fotoPrekladDo" to 0.62f, "fotoKrok" to 0.04f,
                "znakKrok" to 0.03f, "znakVyska" to 0.022f, "znakPolicekAspon" to 8f, "znakPozadiAspon" to 6f, "znakSvetlyOd" to 150f, "znakTmavyDo" to 110f, "znakRozptylDo" to 25f, "znakRozdilOd" to 90f,
                "misePolicekAspon" to 6f, "misePozadiAspon" to 4f, "miseTmavyDo" to 120f, "miseRozdilOd" to 70f, "miseVlevoOd" to 0.6f, "miseNahoreOd" to 0.04f, "miseDoleDo" to 0.5f, "misePruhOd" to 0.765f, "misePruhSirka" to 0.07f, "misePruhMezera" to 0.015f, "misePruhAspon" to 0.02f,
                "ovladacNahoreOd" to 0.18f, "ovladacDoleDo" to 0.82f, "ovladacVlevoOd" to 0.3f, "ovladacLevyDo" to 0.62f, "ovladacPravyOd" to 0.72f, "ovladacAspon" to 3f,
                "volbyVlevoDo" to 0.06f, "volbyVpravoDo" to 0.4f, "volbyNahoreOd" to 0.18f, "volbyDoleDo" to 0.78f,
                "hlidatPocet" to 20f, "hlidatOd" to 0.15f, "hlidatKrok" to 0.035f, "hlidatVlevo" to 0.02f, "hlidatVpravo" to 0.48f, "hlidatVyska" to 0.03f, "hlidatZmena" to 35f,
            ), linkedMapOf(
            "RESTORE ALL" to "t",
            "RESTORE DEFAULT" to "s",
            "RESTORE DEFAULTS" to "s",
            "BACK" to "o",
            "SELECT" to "x",
            "CONFIRM" to "x",
            "CANCEL" to "o",
            "APPLY" to "",
            "RESET" to "",
            "EXIT" to "o",
            "DELETE" to "",
            "CHANGE" to "",
            "PAUSE PREVIEW" to "R3",
            "RESUME PREVIEW" to "R3",
            "PHOTO STUDIO" to "s",
            "RECENTER" to "L3",
            "2D VIEW" to "R3",
            "3D VIEW" to "R3",
            "ADD MARKER" to "s",
            "REMOVE MARKER" to "s",
            "SET DESTINATION" to "x",
            "REMOVE DESTINATION" to "x",
            ))),
        money = MoneyArea(left = 0.75f, bottom = 0.14f),
        phone = PhoneArea(band = AreaBox(0.28f, 0.10f, 0.985f, 0.99f), notice = AreaBox(0.74f, 0.78f, 0.995f, 0.995f),
            smsLeft = 0.74f, smsTop = 0.70f, displayMinH = 0.38f, displayMinW = 0.12f, displayMaxW = 0.27f,
            tallTop = 0.21f, tallBottom = 0.84f, panelSide = 0.63f, panelBottom = 0.88f),
    ))


    /** Tvar menu GTA VI z pojistky – jen pro přechodné obaly starých volání bez oblasti (iPhone, PC). */
    internal val MENU: MenuShape get() = LEGACY.getValue("gta6").menu!!.shape
}
