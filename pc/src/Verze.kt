package cz.recaption.pc

import java.net.HttpURLConnection
import java.net.URL

/**
 * Verze ReCaptionu pro počítač (Windows i Mac) – vlastní řada, nezávislá na aplikaci pro Android.
 * [KOD] jde do hlášení (server chce číslo) a do kontroly nové verze; při každé změně balíčku pro hráče zvýšit o 1
 * ([NAZEV] taky). `pc.yml` obojí přečte odsud a do vydání „pc“ přiloží `pc-verze.txt` (řádek kód, řádek název).
 */
object VerzePc {
    const val KOD = 3
    const val NAZEV = "0.3"

    /** Adresa ke stažení balíčku pro tento počítač (přes Cloudflare, ne GitHub – přání majitele). */
    val STAHNOUT = if (Os.mac) "https://recaption.pages.dev/stahnout/mac" else "https://recaption.pages.dev/stahnout/pc"
    private val SOUBOR_VERZE = "https://recaption.pages.dev/d/${if (Os.mac) "mac" else "pc"}/pc-verze.txt"

    /** Novější vydaná verze (kód, název), nebo null (stejná / starší / nejde zjistit). Jen malý dotaz, volat mimo okno. */
    fun novejsi(): Pair<Int, String>? = runCatching {
        val c = URL(SOUBOR_VERZE).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 8000; c.instanceFollowRedirects = true
            if (c.responseCode != 200) return null
            val radky = c.inputStream.use { String(it.readNBytes(200), Charsets.UTF_8) }.lines().map { it.trim() }
            precti(radky)
        } finally { c.disconnect() }
    }.getOrNull()

    /** `pc-verze.txt` → (kód, název), jen když je kód vyšší než [KOD]. */
    internal fun precti(radky: List<String>): Pair<Int, String>? {
        val kod = radky.getOrNull(0)?.toIntOrNull() ?: return null
        val nazev = radky.getOrNull(1)?.takeIf { Regex("[0-9][0-9.]{0,15}").matches(it) } ?: kod.toString()
        return if (kod > KOD) kod to nazev else null
    }
}
