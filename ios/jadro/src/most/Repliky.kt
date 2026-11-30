// Sbírání replik ze hry z iPhonu (jako LineCollector na Androidu, od 1.00 výchozí zapnuto bez dotazu – kdo vypne, nesbírá):
// jen s profilem hry (ne univerzální), texty, které ReCaption ukázal (repliky, pokyny, úkol). Logika a tvar souboru jsou
// společné (core/LineBank.kt), Swift jen ukládá text do souboru a posílá ZIP do schránky hlášení jako druh „repliky“.
// Popis pro hráče je text ln_help (core/I18nLines.kt) – musí odpovídat tomu, co se tady ukládá a posílá.
package cz.recaption.ios

import cz.recaption.core.LineBank
import cz.recaption.core.MiniJson
import cz.recaption.core.NameColor
import cz.recaption.core.ObjectiveColors
import cz.recaption.core.ReportUpload
import cz.recaption.core.TextLogic

class SberReplik {
    private val bank = LineBank()
    private var balik: List<LineBank.Entry> = emptyList()
    private var balikPocty: List<Int> = emptyList()

    /** Načte uložený soubor z minula (prázdný / poškozený = začne se znovu). */
    fun nacist(text: String) { bank.load(text.ifEmpty { null }) }

    /**
     * Ukázaný text hry [hraId] (titulek po mluvčích; pokyn pod titulkem jako druh pokyn) v čase [nyni] ms.
     * [druh] = „replika“ nebo „ukol“. Vrací true, když se seznam změnil (pak uložit).
     */
    fun pridat(hraId: String, text: String, druh: String, nyni: Long): Boolean {
        if (hraId.isEmpty() || text.isBlank()) return false
        if (druh != LineBank.REPLIKA) return bank.add(hraId, "en", null, text, nyni, druh)
        var zmena = false
        for (s in TextLogic.segments(text)) {
            val k = if (s.prompt) LineBank.POKYN else LineBank.REPLIKA
            // mluvčí i s barvou jména naučenou z obrazu („Lena «#E8C33A»“, jako Android) – nic se kvůli tomu nečte navíc
            val kdo = if (s.prompt) null else s.speaker?.let { LineBank.speakerWithColor(it, NameColor.learned(it)) }
            if (bank.add(hraId, "en", kdo, s.body, nyni, k)) zmena = true
        }
        return zmena
    }

    /** Je co uložit? Po [ulozit] se příznak smaže. */
    val zmeneno: Boolean get() = bank.dirty

    /** Text souboru (jen v zařízení). */
    fun ulozit(): String { bank.dirty = false; return bank.save() }

    val pocet: Int get() = bank.size
    val kOdeslani: Int get() = bank.pendingCount

    /** Je čas poslat? [serverUmi] = schránka má pro repliky vlastní meze (jinak nejvýš 1× denně), časy v ms. */
    fun casOdeslat(odeslanoV: Long, pokusV: Long, nyni: Long, serverUmi: Boolean): Boolean =
        LineBank.due(bank.pendingCount, odeslanoV, pokusV, nyni, if (serverUmi) 0L else LineBank.DAY_MS)

    /** Připraví balík k odeslání: ZIP (repliky.tsv + info.json) jako base64; null = není co poslat. */
    fun pripravit(verze: String, sestaveni: String): String? {
        val list = bank.pendingEntries()
        if (list.isEmpty()) return null
        balik = list
        balikPocty = list.map { it.count }
        val tsv = LineBank.upload(list)
        val info = ReportUpload.infoJson(listOf(
            "druh" to ReportUpload.KIND_LINES,
            "format" to 1,
            "verze" to verze,
            "sestaveni" to sestaveni,
            "hra" to list.map { it.game }.distinct().joinToString(","),
            "replik" to list.size,
            "cteni" to balikPocty.sum(),
        ))
        return java.util.Base64.getEncoder().encodeToString(HlaseniIos.zipBajty(listOf(
            ReportUpload.ZIP_LINES to tsv.encodeToByteArray(), ReportUpload.ZIP_INFO to info.encodeToByteArray())))
    }

    /** Balík z [pripravit] dorazil – odeslaná čtení se už znovu neposílají. */
    fun odeslano() { if (balik.isNotEmpty()) bank.markSent(balik, balikPocty); balik = emptyList(); balikPocty = emptyList() }

    /** Vypnutí: vše nasbírané pryč. */
    fun smazat() { bank.clear(); balik = emptyList(); balikPocty = emptyList() }

    /** Pro Swift bez konstant z Kotlinu: titulek (repliky a pokyny) a úkol pod titulky. */
    fun pridatTitulek(hraId: String, text: String, nyni: Long): Boolean = pridat(hraId, text, LineBank.REPLIKA, nyni)
    fun pridatUkol(hraId: String, text: String, nyni: Long): Boolean = pridat(hraId, text, LineBank.UKOL, nyni)

    /**
     * Úkol a barvy jeho slov z obrazu ([slova], [barvy] 0xRRGGBB, -1 = bílé): uloží se se značkami kolem barevné části
     * („Go to «Dunk's trailer».“, ObjectiveColors.marked → LineBank.mark – tatáž položka, jako Android).
     */
    fun pridatUkolBarevne(hraId: String, text: String, slova: List<String>, barvy: List<Int>, nyni: Long): Boolean {
        val zmena = pridat(hraId, text, LineBank.UKOL, nyni)
        if (slova.isEmpty()) return zmena
        val oznaceny = ObjectiveColors.marked(text.trim(), slova, barvy.map { if (it < 0) null else it }) ?: return zmena
        return bank.mark(hraId, "en", oznaceny, LineBank.UKOL) || zmena
    }
}
