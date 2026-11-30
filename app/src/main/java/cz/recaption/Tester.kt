package cz.recaption

import android.content.Context
import android.content.pm.PackageManager
import cz.recaption.core.UpdateCheck

/**
 * Zkušební verze jen pro testery (od 1.00-rc7, přání majitele): kdo nainstaluje APK ze zkušebního kanálu
 * (`recaption.pages.dev/d/zkusebni/ReCaption.apk`, sestavené z větví s `-Pkanal=zkusebni`, meta-data `recaption.kanal`
 * v manifestu), je tester – aplikace mu nabízí zkušební verze i vydání pro všechny (vyšší z nich). Status se pamatuje,
 * takže tester zůstane testerem i po aktualizaci na vydání z `main`. Vypnout jde řádkem Zkušební verze (vidí ho jen
 * tester); nová instalace testerského APK ho zapne znovu. APK z `main` nikomu zkušební kanál nenabídne.
 *
 * Pokusník (od 29. 11. 2026, přání majitele): APK sestavené s `-Pkanal=pokusna` (pokusné přepisy, např. vlastní spojení
 * s PS5) zapne navíc příznak pokusníka – aplikace mu nabízí i pokusný kanál `pokusna` (nejvyšší verze ze všech tří).
 * Pokusník je vždy i tester. Vypnout jde řádkem Pokusná verze (vidí ho jen pokusník); vypnutí testera vypne i pokusníka.
 */
object Tester {
    private const val FILE = "tester"
    @Volatile private var channel: String? = null

    /** Kanál, ze kterého je tohle APK („pokusna“ / „zkusebni“ / „latest“); čte se jednou. */
    fun apkChannel(c: Context): String = channel ?: try {
        val ai = c.packageManager.getApplicationInfo(c.packageName, PackageManager.GET_META_DATA)
        ai.metaData?.getString("recaption.kanal") ?: "latest"
    } catch (_: Throwable) { "latest" }.also { channel = it }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Při spuštění: první běh každé verze testerského APK = tester (i když to dřív vypnul a nainstaloval ho znovu). */
    fun refresh(c: Context) {
        val ch = apkChannel(c)
        if (ch != "zkusebni" && ch != "pokusna") return
        val p = prefs(c)
        if (p.getInt("kod", 0) != BuildInfo.VERSION_CODE) p.edit().putBoolean("tester", true)
            .apply { if (ch == "pokusna") putBoolean("pokusnik", true) }.putInt("kod", BuildInfo.VERSION_CODE).apply()
    }

    fun active(c: Context): Boolean = prefs(c).getBoolean("tester", false)
    /** Vypnutí testera vypne i pokusníka (jinak by bral pokusné verze bez zkušebních). */
    fun set(c: Context, on: Boolean) = prefs(c).edit().putBoolean("tester", on).apply { if (!on) putBoolean("pokusnik", false) }.apply()

    /** Pokusník = bere i pokusný kanál; je vždy i tester. */
    fun experimenter(c: Context): Boolean = active(c) && prefs(c).getBoolean("pokusnik", false)
    fun setExperimenter(c: Context, on: Boolean) = prefs(c).edit().putBoolean("pokusnik", on).apply { if (on) putBoolean("tester", true) }.apply()

    /** Kanály nových verzí pro tohle zařízení (latest, u testera i zkusebni, u pokusníka i pokusna). */
    fun channels(c: Context): List<UpdateCheck.Channel> = UpdateCheck.channels(active(c), experimenter(c))

    /** Nejpokusnější kanál zařízení – odkud brát APK pro jiné zařízení hráče. */
    fun channel(c: Context): UpdateCheck.Channel = UpdateCheck.ownChannel(channels(c))
}
