package cz.recaption

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import cz.recaption.core.PhoneLogin
import cz.recaption.core.Ps5

/** Jak je toto zařízení připojené k domácí síti (kabel, Wi-Fi 5 GHz, Wi-Fi 2,4 GHz). */
object NetInfo {
    /**
     * Varianta appky „box“ (1.3.2, Play Protect – telefon/box, navrhy/ v soukromém repu): bez kamery a bez
     * nahrání do TV LG/Samsung/Android TV (JSch, dadb) – appka je sama Android TV/box. Řádky a tlačítka,
     * co to potřebují, se podle tohohle schovávají (`isBoxFlavor`), ať appka nenabízí nic, co jen nefunguje.
     */
    fun isBoxFlavor(): Boolean = BuildConfig.FLAVOR == "box"

    /**
     * Appka je nainstalovaná jako nesprávná varianta (1.3.2, Play Protect). Jedno pravidlo (26. 11. 2026):
     * Android TV / Google TV / krabička = „box“ (ReCaption TV), telefon a tablet = „telefon“ – stejně
     * jako stahuje aktualizace [Updater.flavorPrefix]. Krabička jako čtečka pro TV LG/Samsung je tedy také „box“
     * (aplikaci do TV nahraje telefon nebo PC, [TvChoice.openInstall]).
     */
    fun wrongVariant(ctx: Context): Boolean = !Obchod.play && isBoxFlavor() != isTvDevice(ctx)

    fun kind(ctx: Context): Ps5.Net = try {
        val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        when {
            caps == null -> Ps5.Net.UNKNOWN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Ps5.Net.CABLE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val mhz = wm.connectionInfo?.frequency ?: 0
                when {
                    mhz in 2400..2500 -> Ps5.Net.WIFI_24
                    mhz >= 4900 -> Ps5.Net.WIFI_5
                    else -> Ps5.Net.WIFI_5
                }
            }
            else -> Ps5.Net.UNKNOWN
        }
    } catch (_: Throwable) { Ps5.Net.UNKNOWN }

    /**
     * Adresa tohoto zařízení v domácí síti (IPv4), nebo null. Přednost má síť, přes kterou je
     * zařízení právě připojené; jinak první domácí adresa, která se najde.
     */
    fun homeAddress(ctx: Context): String? {
        try {
            val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.getLinkProperties(cm.activeNetwork)?.linkAddresses
                ?.mapNotNull { (it.address as? java.net.Inet4Address)?.hostAddress }
                ?.firstOrNull { PhoneLogin.isHomeAddress(it) }?.let { return it }
        } catch (_: Throwable) {}
        return try {
            java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())
                .filter { it.isUp && !it.isLoopback }
                .flatMap { java.util.Collections.list(it.inetAddresses) }
                .mapNotNull { (it as? java.net.Inet4Address)?.hostAddress }
                .firstOrNull { PhoneLogin.isHomeAddress(it) }
        } catch (_: Throwable) { null }
    }

    /**
     * Je to telefon? Pak aplikace neslouží k překladu, ale jen jako pomocník pro přihlášení.
     * Televize a boxy se poznají bezpečně: nemají mobilní síť. Kdyby se přesto spletla,
     * dá se to v pomocníkovi jedním tlačítkem opravit ([Prefs.forceTv]). V režimu „Nastavuji TV“ ([RemoteClient])
     * běží v telefonu celá aplikace (nastavuje se v ní TV).
     */
    fun isPhone(ctx: Context): Boolean = isHandheld(ctx) && !Prefs.forceTv(ctx) && !RemoteClient.on(ctx)

    /**
     * Je to telefon – bez ohledu na to, jestli na něm zrovna běží pomocník, nebo celá aplikace
     * ([Prefs.forceTv])? Celá aplikace pak nabízí cestu zpět k pomocníkovi.
     */
    /** Telefon/tablet Samsung – má vlastní uspávání aplikací (návod „Nikdy neuspávané aplikace“). */
    fun isSamsungPhone(ctx: Context): Boolean = try {
        isHandheld(ctx) && android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    } catch (_: Throwable) { false }

    fun isHandheld(ctx: Context): Boolean = try {
        val pm = ctx.packageManager
        !isTvDevice(ctx) && pm.hasSystemFeature("android.hardware.telephony") && pm.hasSystemFeature("android.hardware.touchscreen")
    } catch (_: Throwable) { false }

    /**
     * Je tohle zařízení přímo televize s Android TV (Sony, Philips, TCL…), ne krabička u TV? Pozná se podle vstupů HDMI
     * v systému TV (TvInputManager, bez oprávnění) – krabička (Shield, Chromecast, Mi Box) žádný vstup HDMI nemá.
     * Jen odhad, když systém vstupy nehlásí, bere se jako krabička. Od 1.3.28 (přání majitele): televize sama
     * nemůže být LG ani Samsung, takže v Typu televize je nabídka LG/Samsung jen pro krabičky ([TvChoice.show]).
     */
    fun isBuiltInTv(ctx: Context): Boolean = builtInTv ?: (try {
        val tm = ctx.applicationContext.getSystemService(Context.TV_INPUT_SERVICE) as? android.media.tv.TvInputManager
        tm?.tvInputList?.any { it.type == android.media.tv.TvInputInfo.TYPE_HDMI } == true
    } catch (_: Throwable) { false }).also { builtInTv = it }

    @Volatile private var builtInTv: Boolean? = null

    /**
     * Televize, kde si hardwarový dekodér videa nesmí vzít aplikace, protože ho televize potřebuje pro obraz z HDMI
     * (Philips s Android TV, výrobce TPV: po návratu do hry černý obraz se zvukem, hlášení majitele 29. 11. 2026).
     * Od 1.4.3.2 se podle toho dekodér sám nevolí (softwarový dekodér zpomalil čtení na slabé TV na 3–8 s) – zůstává
     * jen pro případné budoucí použití (např. rada zapnout šetrný režim).
     */
    fun sharedHdmiDecoder(ctx: Context): Boolean = isBuiltInTv(ctx) && listOf(android.os.Build.MANUFACTURER, android.os.Build.BRAND)
        .any { it.contains("philips", ignoreCase = true) || it.contains("tpv", ignoreCase = true) }

    /** Emulátor (zkoušky na GitHubu) – nepočítá se do uživatelů a neposílá automatická hlášení. */
    val isEmulator: Boolean by lazy {
        val f = android.os.Build.FINGERPRINT ?: ""; val h = android.os.Build.HARDWARE ?: ""
        val p = android.os.Build.PRODUCT ?: ""; val m = android.os.Build.MODEL ?: ""
        f.startsWith("generic") || f.contains("emulator") || h == "goldfish" || h == "ranchu" ||
            p.startsWith("sdk_") || p.contains("_sdk_") || m.contains("AOSP", ignoreCase = true) && m.contains("x86")
    }

    /** Android TV / box (leanback, televizní režim) – na rozdíl od telefonu a tabletu. */
    fun isTvDevice(ctx: Context): Boolean = try {
        val pm = ctx.packageManager
        pm.hasSystemFeature("android.software.leanback") || pm.hasSystemFeature("android.software.leanback_only") ||
            pm.hasSystemFeature("android.hardware.type.television") || pm.hasSystemFeature("android.software.live_tv") ||
            ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
    } catch (_: Throwable) { false }
}
