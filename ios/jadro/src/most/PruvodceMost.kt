// Průvodce prvním spuštěním na iPhonu ze společné šablony (core/Pruvodce.kt) – stejné kroky, podkroky, texty a klipy
// jako web a Android, ať se nerozjíždějí. iPhone = čtečka (na = iphone), PS5 nebo Xbox, běží v aplikaci (beh = telefon).
package cz.recaption.ios

import cz.recaption.core.Lang
import cz.recaption.core.Pruvodce
import cz.recaption.core.VideoGuide
import cz.recaption.core.VideoSteps

/** Řádek podkroku: [druh] p / pozn / ol / ul, [cislo] pořadí v číslovaném seznamu (jinak 0). */
class IphoneRadek(val druh: String, val cislo: Int, val text: String)

/** Podkrok: [klipy] = kandidáti klipu od nejpřesnějšího (Swift vezme první, který je v kroky.json); prázdné = bez videa. */
class IphonePodkrok(val id: String, val nazev: String, val kde: String, val radky: List<IphoneRadek>, val klipy: List<String>)

class IphoneKrok(val id: String, val nazev: String, val podkroky: List<IphonePodkrok>)

object PruvodceIphone {
    private fun stav(tv: String, deepl: Boolean, xbox: Boolean = false) = Pruvodce.appStav(tv, "iphone", if (xbox) "xbox" else "ps5", deepl, "telefon")

    private fun text(html: String, s: Pruvodce.Stav, lang: String): String =
        Pruvodce.plain(html).replace("{tv}", Pruvodce.UI["tv_" + s.tv]?.get(lang) ?: "TV")
            .replace("{znacka}", if (s.tv == "lg") "LG" else "Samsung")

    /** Jméno TV v klipech: android / lg / samsung. */
    private fun tvKlipu(tv: String) = when (tv) { "lg" -> "lg"; "samsung" -> "samsung"; else -> "android" }

    /**
     * Hlavní kroky pro iPhone v pořadí šablony (Jazyky, Zařízení a TV, Konzole, Překlad, Připojení, Hotovo – Začínáme
     * je jen na webu, Zobrazení titulků jen u Android TV, Připojení jen u PS5). [tv] = lg / samsung / atv_display,
     * [deepl] = chce i DeepL, [xbox] = konzole Xbox (jinak PS5).
     */
    fun kroky(tv: String, deepl: Boolean, xbox: Boolean, lang: String): List<IphoneKrok> {
        val s = stav(tv, deepl, xbox)
        return Pruvodce.kroky(s).map { kr ->
            IphoneKrok(kr.id, text(kr.nazev.get(lang), s, lang), Pruvodce.podkroky(kr, s).map { pk ->
                val radky = mutableListOf<IphoneRadek>()
                for (b in pk.bloky) {
                    if (b.kdy?.plati(s) == false) continue
                    when (b.typ) {
                        "p", "pozn" -> b.text?.pro(s)?.let { radky += IphoneRadek(b.typ, 0, text(it.get(lang), s, lang)) }
                        "ol", "ul" -> b.polozky.filter { it.kdy?.plati(s) ?: true }.forEachIndexed { i, v ->
                            radky += IphoneRadek(b.typ, if (b.typ == "ol") i + 1 else 0, text(v.t.get(lang), s, lang))
                        }
                    }
                }
                val klip = pk.klip?.takeIf { it.kdy?.plati(s) ?: true }
                val klipy = if (klip == null) emptyList() else VideoSteps.candidates(kr.id, tvKlipu(tv), if (xbox) "xbox" else "ps", klip.pod)
                IphonePodkrok(pk.id, text(pk.nazev.pro(s)?.get(lang) ?: "", s, lang), text(pk.kde?.pro(s)?.get(lang) ?: "", s, lang), radky, klipy)
            })
        }
    }

    /** Název volby ze šablony ([klic] tv / dl, [v] hodnota) – stejný jako na webu. */
    fun volba(klic: String, v: String, tv: String, lang: String): String =
        Pruvodce.volba(klic, v, stav(tv, false), lang)?.first ?: v

    /** Adresa seznamu klipů (pomoc/videa/kroky.json). */
    fun seznamKlipu(): String = VideoSteps.LIST_URL

    /** Klipy ze seznamu (jen platná id). */
    fun klipy(json: String): List<String> = VideoSteps.parse(json).keys.toList()

    /** Klipy zatím jen česky („jen_cs“). */
    fun jenCesky(json: String): List<String> = VideoSteps.parseCsOnly(json).toList()

    /** Adresa videa podle jazyka aplikace (čeština pro cs / sk a pro klipy jen česky). */
    fun video(id: String, lang: String, jenCesky: Boolean): String = VideoGuide.video(id, Lang.ui(lang) ?: Lang.EN, jenCesky)
}
