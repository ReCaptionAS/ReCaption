package cz.recaption.core

/**
 * Cesta do nastavení Usnadnění pro tlačítko „Opravit“ u povolení pruhu (od 1.4.4, tester s projektorem / levnou krabičkou):
 * na některých zařízeních systémový intent „projde“ bez chyby a nic se neotevře. Proto se každá cesta před otevřením ověří
 * (nějaká aktivita ho vezme a je exportovaná), jinak se zkusí další. Když nejde žádná, nebo se hráč vrátí a pruh pořád
 * povolený není, ukáže `MainActivity` okno s ručním postupem (texty `a11y_man_*` v `I18nAtv.kt`).
 * Bez Androidu, ať jde vyzkoušet (testy `A11yRouteTest` v datech).
 */
object A11yRoute {
    /** Cesty v pořadí od nejpřesnější: stránka služby s vypínačem (Android 11+), seznam služeb, celé Nastavení. */
    enum class Way(val action: String) {
        DETAILS("android.settings.ACCESSIBILITY_DETAILS_SETTINGS"),
        LIST("android.settings.ACCESSIBILITY_SETTINGS"),
        SETTINGS("android.settings.SETTINGS"),
    }

    /** Co systém pro cestu našel: aktivita a jestli ji smí otevřít jiná aplikace. null = žádná aktivita ji nevezme. */
    data class Target(val pkg: String, val exported: Boolean)

    fun ways(sdk: Int): List<Way> = if (sdk >= 30) listOf(Way.DETAILS, Way.LIST, Way.SETTINGS) else listOf(Way.LIST, Way.SETTINGS)

    /** Okno výběru aplikace (balík „android“) se otevře vždy, i když se nehlásí jako exportované. */
    fun usable(t: Target?): Boolean = t != null && (t.exported || t.pkg == "android")

    /** Cesty, které jde v zařízení otevřít, v pořadí, v jakém se zkoušejí; prázdné = rovnou ruční postup. */
    fun candidates(sdk: Int, probe: (Way) -> Target?): List<Way> = ways(sdk).filter { usable(probe(it)) }

    /** Android 13+: služba z APK mimo obchod má vypínač šedý, dokud se u aplikace nepovolí omezená nastavení. */
    fun restrictedStep(sdk: Int): Boolean = sdk >= 33

    /**
     * Hlídání návratu z nastavení: [opened] po otevření, [returned] v onResume → true = ukázat okno s ručním postupem.
     * Jen jednou za návrat (po [returned] se hlídání zruší), takže okno se neukazuje ve smyčce.
     */
    class Watch {
        var pending: Boolean = false
            private set

        fun opened() { pending = true }

        fun returned(barAllowed: Boolean): Boolean {
            if (!pending) return false
            pending = false
            return !barAllowed
        }
    }
}
