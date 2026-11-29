package cz.recaption

import android.content.Context
import android.content.pm.PackageManager

/**
 * Odkud aplikace je: z webu (výchozí – aktualizuje se sama, [Updater]), nebo z Google Play (sestavení s `-Pobchod=play`,
 * meta-data `recaption.obchod` v `app/src/play/AndroidManifest.xml`). Verzi z obchodu aktualizuje obchod: aplikace
 * sama novou verzi nehledá, nestahuje ani neinstaluje a nenabízí výměnu varianty (obchod dává variantu podle zařízení).
 */
object Obchod {
    /** Sestavení pro Google Play. Nastaví [init] při startu aplikace; do té doby (a ve verzi z webu vždy) false. */
    @Volatile var play = false; private set

    fun init(c: Context) {
        play = try {
            c.packageManager.getApplicationInfo(c.packageName, PackageManager.GET_META_DATA)
                .metaData?.getString("recaption.obchod") == "play"
        } catch (_: Throwable) { false }
    }
}
