// Nahrání ReCaption TV do Android TV z iPhonu přes ladění po síti (ADB, port 5555) – část bez sítě pro Swift
// (AtvNahrani.swift): stejné rozhodování jako AtvInstaller na Androidu (core/AtvInstall: adresa, kroky pomocníka, verze
// v TV, nikdy nesnižovat, varianta pro telefon v TV, odpověď instalace a spuštění, soubor podle procesoru TV, veřejný klíč
// ADB). Protokol ADB (rámce, podpis) je ve Swiftu (AdbProtokol.swift) – na Androidu ho dělá knihovna dadb.
// Výjimky Kotlinu do Swiftu nejdou – chyby jsou kódy AtvError malými písmeny (texty at_e_<kód> ze společných textů).
package cz.recaption.ios

import cz.recaption.core.AtvAction
import cz.recaption.core.AtvException
import cz.recaption.core.AtvInstall
import cz.recaption.core.AtvPhase
import cz.recaption.core.UpdateCheck
import java.math.BigInteger

/** Verze ReCaptionu v TV: [je] = ReCaption v TV je; [kod] rozhoduje, [nazev] jen k zobrazení. */
class AtvVerzeTv(val ok: Boolean, val je: Boolean, val kod: Long, val nazev: String, val chyba: String)

/** Co udělat: [akce] = INSTALL / UPDATE / LAUNCH / LAUNCH_NEWER, [verzeTv] = co v TV je (k zobrazení), [chyba] kód při nečitelné verzi. */
class AtvRozhodnuti(val ok: Boolean, val akce: String, val verzeTv: String, val chyba: String)

/** Verze ke stažení z vydání: [kanal] „latest“ / „zkusebni“, [kod] = versionCode, [nazev] = versionName. */
class AtvVydani(val kanal: String, val kod: Long, val nazev: String)

object AtvTv {
    val adbPort: Int get() = AtvInstall.ADB_PORT
    val remotePort: Int get() = AtvInstall.REMOTE_PORT
    val castPort: Int get() = AtvInstall.CAST_PORT
    val balicek: String get() = AtvInstall.PACKAGE
    val aktivita: String get() = AtvInstall.ACTIVITY
    val limitMs: Long get() = AtvInstall.TIMEOUT_MS
    val cekaniMs: Int get() = AtvInstall.ANSWER_MS
    val univerzalni: String get() = AtvInstall.BOX_UNIVERSAL
    /** Extra pro MainActivity v TV: spustit jako zobrazovač s adresou čtečky (MainActivity.EXTRA_DISPLAY_HOST). */
    val extraZobrazovac: String get() = "adresa_telefonu"
    /** Do této verze (1.3.1) byla jen jedna appka pro všechno (ReCaption.apk = i pro TV), varianty box/telefon až od 1.3.2. */
    val posledniBezVariant: Long get() = 318L

    /** Kroky průběhu v pořadí (texty at_p_<krok>). */
    fun kroky(): List<String> = AtvPhase.values().map { it.name.lowercase() }

    /** Adresa „192.168.1.40“ / „…:5555“ → hodnota „ip:port“, jinak chyba „address“. */
    fun adresa(text: String): LgVysledek = try {
        val t = AtvInstall.address(text)
        LgVysledek(true, t.ip + ":" + t.port, "", "")
    } catch (e: AtvException) {
        LgVysledek(false, "", e.code.name.lowercase(), "")
    }

    /** První krok pomocníka, který není hotový: find_tv / debug / confirm / ready. */
    fun krok(tvNalezena: Boolean, ladeni: Boolean, povoleno: Boolean): String =
        AtvInstall.step(AtvInstall.Probe(tvNalezena, ladeni, povoleno)).name.lowercase()

    /** Výpis `dumpsys package cz.recaption` → verze v TV. */
    fun verzeTv(dumpsys: String): AtvVerzeTv = try {
        val v = AtvInstall.installed(dumpsys)
        if (v == null) AtvVerzeTv(true, false, 0, "", "")
        else AtvVerzeTv(true, true, v.code, v.name ?: v.code.toString(), "")
    } catch (e: AtvException) {
        AtvVerzeTv(false, false, 0, "", e.code.name.lowercase())
    }

    /** Rozhodnutí podle výpisu `dumpsys` z TV a verze ke stažení [vlastni]; v TV varianta pro telefon = nahradit i stejnou verzi. */
    fun rozhodnout(dumpsys: String, vlastni: Long): AtvRozhodnuti {
        val v = verzeTv(dumpsys)
        if (!v.ok) return AtvRozhodnuti(false, "", "", v.chyba)
        val spatna = v.je && AtvInstall.phoneVariant(dumpsys)
        val a = AtvInstall.decide(if (v.je) v.kod else null, vlastni, wrongVariant = spatna)
        return AtvRozhodnuti(true, a.name, v.nazev, "")
    }

    /** V TV je po instalaci varianta pro telefon (bez kreslení přes jiné appky)? */
    fun variantaTelefon(dumpsys: String): Boolean = AtvInstall.phoneVariant(dumpsys)

    /** Odpověď `cmd package install` → "" = úspěch („Success“), jinak kód chyby (at_e_<kód>) a do záznamu kód Androidu. */
    fun chybaInstalace(odpoved: String): LgVysledek {
        if (odpoved.lineSequence().any { it.trim() == "Success" }) return LgVysledek(true, "", "", "")
        val e = AtvInstall.installError(odpoved)
        return LgVysledek(false, "", e.code.name.lowercase(), e.detail ?: "")
    }

    fun spusteno(vystup: String): Boolean = AtvInstall.launched(vystup)

    /** Soubory ke stažení v pořadí (pro procesor TV, pak celé APK pro TV; u verzí bez variant ReCaption.apk). */
    fun soubory(abilist: String, kod: Long): List<String> =
        if (kod <= posledniBezVariant) listOf("ReCaption.apk")
        else listOf(AtvInstall.boxFile(abilist), AtvInstall.BOX_UNIVERSAL).distinct()

    fun adresaSouboru(kanal: String, soubor: String): String =
        UpdateCheck.url(if (kanal == UpdateCheck.Channel.TEST.tag) UpdateCheck.Channel.TEST else UpdateCheck.Channel.STABLE, soubor)

    /**
     * Která verze se do TV nahraje: z `version.txt` kanálu latest, zkušební jen se [zkusebni] a jen když je novější
     * (jako UpdateCheck.pick). Null = nic čitelného.
     */
    fun vydani(latest: String?, zkusebniText: String?, zkusebni: Boolean): AtvVydani? {
        val s = latest?.let { UpdateCheck.parse(it) }
        val t = if (zkusebni) zkusebniText?.let { UpdateCheck.parse(it) } else null
        val o = UpdateCheck.pick(s, t, 0) ?: return null
        return AtvVydani(o.channel.tag, o.remote.code.toLong(), o.remote.name)
    }

    /**
     * Model TV z `getprop` – totéž co AtvInstall.model, jen bez regulárního výrazu `\p{L}\p{N}` (Kotlin na iPhonu ho
     * neumí – PatternSyntaxException): jen písmena, číslice a „ ._-+()“, nejvýš 40 znaků.
     */
    fun model(vyrobce: String, model: String): String {
        fun clean(s: String) = s.filter { it.isLetterOrDigit() || it in " ._-+()" }.trim().take(40)
        val m = clean(vyrobce)
        val d = clean(model)
        return when {
            d.isEmpty() -> m
            m.isEmpty() || d.lowercase().startsWith(m.lowercase()) -> d
            else -> "$m $d"
        }
    }

    /** Veřejný klíč ADB (adbkey.pub) z modulu RSA 2048 v šestnáctkové soustavě; "" = klíč není 2048 bitů. */
    fun verejnyKlic(modulHex: String, exponent: Long, jmeno: String): String = try {
        AtvInstall.adbPublicKey(BigInteger(modulHex, 16), BigInteger.valueOf(exponent), jmeno)
    } catch (_: Exception) {
        ""
    }

    /** Pro AtvAction z textu akce (jen kontrola, že Swift dostal platné jméno). */
    fun jeAkce(akce: String): Boolean = AtvAction.values().any { it.name == akce }
}
