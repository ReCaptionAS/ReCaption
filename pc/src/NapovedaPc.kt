package cz.recaption.pc

import cz.recaption.core.HelpLinks
import java.awt.Component
import java.awt.Dimension
import javax.swing.Box
import javax.swing.JComponent
import javax.swing.JEditorPane
import javax.swing.border.EmptyBorder

/**
 * Stránka Nápověda v okně PC (jako Nápověda v aplikaci pro Android): kapitoly jako řádky, OK / klik rozbalí krátký postup,
 * pod ním odkaz na celý návod na webu (`pomoc/pc.md`). Vysvětlení patří sem, ne mezi řádky Domů a Nastavení.
 */
internal object NapovedaPc {
    private class Kapitola(val nazev: String, val text: String, val odkaz: String?)

    private fun kapitoly(): List<Kapitola> {
        val web = HelpLinks.BASE + (if (Os.mac) "mac.html" else "pc.html")
        return listOf(
            Kapitola("1. Co ReCaption na PC dělá",
                Os.text("Čte anglické titulky z obrazu hry, bez internetu je přeloží a ukáže v pruhu přes hru na PC nebo pošle do " +
                    "aplikace ReCaption v TV LG / Samsung.<br><b>Čtečka pro TV</b> – hraje se na PS5 v TV, PC jen čte (jako telefon).<br>" +
                    "<b>Hraji na PC</b> – hra běží v okně na PC (chiaki-ng, nebo pokusně přímo v ReCaptionu)."), web),
            Kapitola("2. Příprava (jen poprvé)",
                Os.text("Domů → <b>Překlad · chybí → Připravit</b> stáhne překladový model (asi minuta).<br>" +
                    "<b>chiaki-ng · chybí → Stáhnout</b> – program pro spojení s PS5 (s vestavěným spojením netřeba).<br>" +
                    "Windows se zeptá na bránu firewall – <b>Povolit přístup</b> (PS5 a TV se hledají v domácí síti)."), "$web#priprava"),
            Kapitola("3. Který účet PlayStation",
                "${Parovani.MODRA} <b>Čtečka pro TV</b>: druhý uživatel na PS5 (účet pro ReCaption) – herním účtem by PS5 vypnula ovladač.<br>" +
                    "${Parovani.ZELENA} <b>Hraji na PC</b>: herní účet, na kterém se hraje.<br>" +
                    "Heslo se píše jen na stránce Sony (telefonem přes čtvereček, nebo v prohlížeči tohoto počítače).", "$web#ucet"),
            Kapitola("4. Spárování s PS5",
                "Domů → <b>PS5 · nespárováno → Spárovat</b>. PS5 musí být zapnutá (ne v klidovém režimu).<br>" +
                    "Na PS5: Nastavení → Systém → Remote Play → <b>Spárovat zařízení</b> a osmimístné číslo opsat do ReCaptionu.", web),
            Kapitola("5. ReCaption v TV",
                "V TV musí být aplikace ReCaption – nahraje se jednou, nejsnáz telefonem s Androidem.<br>" +
                    "V TV spustit ReCaption a vybrat HDMI s PS5 – TV najde PC v síti sama a ukáže „PC · překlad neběží / běží“.",
                "$web#ctecka"),
            Kapitola("6. Hraní a titulky",
                "<b>Spustit</b> (čtečka) nebo <b>Hrát</b> (na PC). PS5 se u čtečky nebudí – připojí se, až ji zapnete ovladačem.<br>" +
                    "Hra: Titulky → Hra (profil hry: jména, rod postav, menu, telefon, tipy). Vzhled pruhu: Titulky → Pruh s překladem.<br>" +
                    "≡ <b>Titulky ke čtení</b> na Domů – všechny repliky v pořadí, i po hře.", "$web#hrani"),
            Kapitola("7. Hraní přímo na PC bez chiaki-ng (pokus)",
                "⚙ → Použití → Hraji na PC a <b>Spojení s PS5 · Vestavěné</b>. Hra v okně ReCaptionu se zvukem.<br>" +
                    "Ovladač Xbox, DualSense nebo DualShock 4 (s vibracemi), nebo klávesnice: WASD levá páčka, šipky směrový kříž, " +
                    "IJKL pravá páčka, Enter ×, Backspace ○, Q □, E △, Tab touchpad, P tlačítko PS.<br>F11 / dvojklik = celá obrazovka.", null),
            Kapitola("8. DeepL (lepší překlad)",
                "Nepovinné: ⚙ → DeepL – klíč zdarma z webu DeepL (1 000 000 znaků). Bez klíče překládá PC offline.", HelpLinks.BASE + "deepl.html"),
            Kapitola("9. Když něco nejde",
                "⚙ → O aplikaci → <b>Poslat vývojáři</b>: krátce napsat, co se stalo, a poslat. Kód (např. K7M2-QX9P) poslat vývojáři.<br>" +
                    "Pád aplikace a opakované výpadky spojení se pošlou samy (⚙ → O aplikaci, lze vypnout).", "$web#hlaseni"),
        )
    }

    fun stranka(): List<Component> {
        val karta = Karta()
        for (k in kapitoly()) {
            val text = JEditorPane("text/html", "<html><body style='font-family:${Os.PISMO};font-size:13pt;color:#C8D0D8'>${k.text}</body></html>").apply {
                isEditable = false; isOpaque = false; border = EmptyBorder(0, 14, 10, 14)
                alignmentX = Component.LEFT_ALIGNMENT; isVisible = false
                maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
            }
            val odkaz: JComponent? = k.odkaz?.let { url ->
                Radek("Návod na webu", { "" }) { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } }.apply { isVisible = false }
            }
            var otevreno = false
            karta.add(Radek(k.nazev, { if (otevreno) "▲" else "▼" }) { r ->
                otevreno = !otevreno; text.isVisible = otevreno; odkaz?.isVisible = otevreno; r.obnov(); karta.revalidate()
            })
            karta.add(text)
            odkaz?.let { karta.add(it) }
        }
        return listOf(popisek("Nápověda", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), karta)
    }
}
