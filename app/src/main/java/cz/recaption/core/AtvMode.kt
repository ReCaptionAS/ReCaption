package cz.recaption.core

/**
 * Režim Android TV / boxu: celá aplikace (čte sama) nebo jen zobrazovač (čte telefon / iPhone / PC, TV ukazuje pruh).
 *
 * Od 1.4.3.11 (majitel 1. 12. 2026: „dám v TV ‚Instalace pro‘ → ‚Android jen zobrazuje‘ a nepřepne se to“): výběr
 * v Nápovědě → „Instalace pro“ přímo na Android TV režim přepne, když jde o tuto TV – „Android TV (jen zobrazuje)“
 * do zobrazovače, „Android TV“ zpět na celou aplikaci. Ostatní typy (LG, Samsung) jen ukážou návod jako dřív.
 * V režimu „Nastavuji TV“ (telefon nastavuje TV) ani na telefonu se nic nepřepíná.
 */
object AtvMode {
    enum class Switch { NONE, TO_DISPLAY, TO_FULL }

    /**
     * Co udělat po výběru [picked] v „Instalace pro“.
     * @param tvDevice aplikace běží na Android TV / boxu
     * @param remote telefon nastavuje TV (režim „Nastavuji TV“)
     * @param reader zařízení je zvolené jako čtečka (telefon jako čtečka – na boxu jen ten, kdo ho dřív zvolil)
     * @param display teď je zobrazovač
     */
    fun afterHelpPick(picked: TvType, tvDevice: Boolean, remote: Boolean, reader: Boolean, display: Boolean): Switch = when {
        !tvDevice || remote || reader -> Switch.NONE
        picked == TvType.ANDROID_DISPLAY && !display -> Switch.TO_DISPLAY
        picked == TvType.ANDROID && display -> Switch.TO_FULL
        else -> Switch.NONE
    }

    /** Řádek „Jen zobrazovat překlad“ na Domů celé aplikace: jen na Android TV / boxu, ne v „Nastavuji TV“ a ne u čtečky. */
    fun homeOffersDisplay(tvDevice: Boolean, remote: Boolean, reader: Boolean): Boolean = tvDevice && !remote && !reader
}
