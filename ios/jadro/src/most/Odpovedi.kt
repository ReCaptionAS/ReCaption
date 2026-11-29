// Odpovědi vývojáře na hlášení z iPhonu – totéž chování jako DevReplyCheck na Androidu, logika ve společném
// core/DevReplies.kt: kódy odeslaných hlášení (nejvýš 30, 60 dní), dotaz `POST <schránka>/v1/odpovedi` nejvýš 1× za 30 min
// (po chybě 10) jen s těmito kódy, uložení a stav přečteno. Ukládá Swift (UserDefaults, uložený text odsud), síť dělá Swift.
package cz.recaption.ios

import cz.recaption.core.DevReplies
import cz.recaption.core.ReportUpload

/** Odpověď pro Swift: [kod] bez pomlčky (klíč), [zobrazeny] „K7M2-QX9P“, [cas] verze odpovědi ze serveru. */
class OdpovedIos(val kod: String, val zobrazeny: String, val text: String, val cas: String, val prectena: Boolean) {
    /** Řádek v seznamu odpovědí (● = nepřečtená), jako na Androidu. */
    val popisek: String get() = (if (prectena) "" else "● ") + zobrazeny + " · " + text.lineSequence().first().take(60)
}

object OdpovediIos {
    /** Po úspěšném odeslání hlášení: uložené kódy + nový kód ([kod] i ve tvaru „K7M2-QX9P“) → nový uložený text. */
    fun pamatuj(ulozeneKody: String, kod: String, nyni: Long): String = DevReplies.remember(ulozeneKody, kod, nyni)

    /** Zeptat se teď serveru? Jen s nějakými kódy, nejvýš 1× za 30 min (po chybě za 10). */
    fun zeptatSe(ulozeneKody: String, posledniDotaz: Long, chyba: Boolean, nyni: Long): Boolean =
        DevReplies.shouldAsk(DevReplies.active(DevReplies.codes(ulozeneKody), nyni), posledniDotaz, chyba, nyni)

    /** Tělo dotazu – jen kódy. */
    fun dotaz(ulozeneKody: String, nyni: Long): String = DevReplies.request(DevReplies.active(DevReplies.codes(ulozeneKody), nyni))

    /** Adresa dotazu z obsahu `hlaseni.json`; null = schránka není nastavená. */
    fun adresa(konfigurace: String): String? = ReportUpload.config(konfigurace)?.url?.let { it + DevReplies.PATH }

    val nejvyssiOdpoved: Int get() = DevReplies.MAX_ANSWER

    /**
     * Odpověď serveru [telo] sloučená s uloženými odpověďmi → nový uložený text, nebo null (neplatná odpověď = nic neměnit).
     * Na odpovědi jen k vlastním kódům ([ulozeneKody]).
     */
    fun sloucit(ulozeneOdpovedi: String, telo: String, ulozeneKody: String, nyni: Long): String? {
        val kody = DevReplies.active(DevReplies.codes(ulozeneKody), nyni).map { it.code }
        val stazene = DevReplies.parse(telo, kody) ?: return null
        return DevReplies.serializeReplies(DevReplies.merge(DevReplies.replies(ulozeneOdpovedi), stazene, nyni))
    }

    /** Kolik nepřečtených odpovědí je v [nove] navíc proti [stare] (nová nebo upravená odpověď). */
    fun novych(stare: String, nove: String): Int {
        val pred = DevReplies.unread(DevReplies.replies(stare)).map { it.code to it.time }.toSet()
        return DevReplies.unread(DevReplies.replies(nove)).count { (it.code to it.time) !in pred }
    }

    /** Uložené odpovědi, nejnovější první. */
    fun odpovedi(ulozeneOdpovedi: String): List<OdpovedIos> = DevReplies.replies(ulozeneOdpovedi).map {
        OdpovedIos(it.code, ReportUpload.display(it.code), it.text, it.time, it.read)
    }

    /** Odpověď [kod] přečtená → nový uložený text. */
    fun prectena(ulozeneOdpovedi: String, kod: String): String =
        DevReplies.serializeReplies(DevReplies.markRead(DevReplies.replies(ulozeneOdpovedi), kod))

    /** Předvyplněný popis k Poslat vývojáři: „Re: K7M2-QX9P“ a nový řádek. */
    fun predvyplnit(kod: String): String = DevReplies.prefill(kod)
}
