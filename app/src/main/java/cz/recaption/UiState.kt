package cz.recaption

/**
 * Je právě vidět některá obrazovka této aplikace (hlavní menu, nastavení oblastí)?
 * Služba pak obrazovku nečte – nepřekládala by vlastní menu a nepřepsala si snímek ze hry.
 */
object UiState {
    /** Je vidět ukázková „herní“ obrazovka? Tu aplikace čte jako hru. */
    @Volatile var testCard = false

    /**
     * Stojí o barevný náhled hry jen stránka Konzole a nastavení oblastí (od 0.97.14). Dřív se náhled
     * počítal každé 1,5 s na jakékoli obrazovce aplikace – i na Domů, kde vidět není (telefon jako čtečka
     * mívá aplikaci otevřenou celou hru).
     */
    @Volatile var previewWanted = false

    @Volatile private var screens = 0
    @Volatile private var hiddenAt = 0L

    /** Obrazovka aplikace je vidět, nebo teprve před chvilkou zmizela (přechod ještě může být ve snímku). */
    val visible: Boolean get() = screens > 0 || android.os.SystemClock.uptimeMillis() - hiddenAt < 900

    /**
     * Je vidět jiná naše obrazovka, přes kterou se nemá kreslit stav přes hru (pomocník v telefonu na TV).
     * Čtení ani spojení s TV neovlivní – jen [StatusPanel] (revize snímků 1.4-rc2: stav ležel přes nadpis pomocníka).
     */
    @Volatile var otherScreen = 0

    /**
     * Zavolá se, když zmizela poslední obrazovka aplikace (hned v onPause, bez prodlevy [visible]) – šetrný režim
     * pro slabší TV tu uvolní hardwarový dekodér, protože TV nejspíš přepíná na vstup HDMI ([StreamReader.releaseFor]).
     */
    @Volatile var onAllHidden: (() -> Unit)? = null

    @Synchronized fun shown() { screens++ }
    fun hidden() {
        val last = synchronized(this) {
            screens = maxOf(0, screens - 1)
            if (screens == 0) hiddenAt = android.os.SystemClock.uptimeMillis()
            screens == 0
        }
        if (last) try { onAllHidden?.invoke() } catch (_: Throwable) {}
    }
}
