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
                    "V TV spustit ReCaption a vybrat HDMI s PS5 – TV najde PC v síti sama a ukáže „PC · překlad neběží / běží“.<br>" +
                    "Funguje i Android TV s aplikací ReCaption TV v režimu <b>Jen zobrazovat</b>.",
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
                    "Pád aplikace a opakované výpadky spojení se pošlou samy (⚙ → O aplikaci, lze vypnout).<br>" +
                    "Odpověď vývojáře na hlášení přijde přímo sem: oranžově na Domů, přečtené v ⚙ → O aplikaci → <b>Odpovědi vývojáře</b>.", "$web#hlaseni"),
        )
    }

    /** Angličtina pro jazyky okna kromě češtiny a slovenštiny (slovenština čte češtinu – jako průvodce v aplikaci). */
    private fun kapitolyEn(): List<Kapitola> {
        val web = HelpLinks.BASE + "en/" + (if (Os.mac) "mac.html" else "pc.html")
        val pc = Os.POCITAC
        return listOf(
            Kapitola("1. What ReCaption on $pc does",
                "Reads English subtitles from the game picture, translates them offline and shows them in a bar over the game on $pc " +
                    "or sends them to the ReCaption app on an LG / Samsung TV.<br><b>TV reader</b> – you play on the PS5 on the TV, the $pc only reads (like a phone).<br>" +
                    "<b>Playing on $pc</b> – the game runs in a window on the $pc (chiaki-ng, or experimentally inside ReCaption).", web),
            Kapitola("2. Setup (first time only)",
                "Home → <b>Translation · missing → Prepare</b> downloads the translation model (about a minute).<br>" +
                    "<b>chiaki-ng · missing → Download</b> – the program that connects to the PS5 (not needed with the built-in connection).<br>" +
                    "Windows asks about the firewall – <b>Allow access</b> (the PS5 and TV are found on the home network).", "$web#priprava"),
            Kapitola("3. Which PlayStation account",
                "${Parovani.MODRA} <b>TV reader</b>: a second user on the PS5 (account for ReCaption) – with the gaming account the PS5 would turn off the controller.<br>" +
                    "${Parovani.ZELENA} <b>Playing on $pc</b>: the gaming account you play on.<br>" +
                    "The password is typed only on Sony's page (on a phone via the QR code, or in this computer's browser).", "$web#ucet"),
            Kapitola("4. Pairing with the PS5",
                "Home → <b>PS5 · not paired → Pair</b>. The PS5 must be on (not in rest mode).<br>" +
                    "On the PS5: Settings → System → Remote Play → <b>Pair Device</b> and type the eight-digit number into ReCaption.", web),
            Kapitola("5. ReCaption on the TV",
                "The ReCaption app must be on the TV – it is installed once, most easily with an Android phone.<br>" +
                    "Start ReCaption on the TV and choose the PS5's HDMI – the TV finds the $pc on the network by itself.<br>" +
                    "An Android TV with ReCaption TV in <b>Display only</b> mode works too.", "$web#ctecka"),
            Kapitola("6. Playing and subtitles",
                "<b>Start</b> (TV reader) or <b>Play</b> (on $pc). The TV reader does not wake the PS5 – it connects once you turn it on with the controller.<br>" +
                    "Game: Subtitles → Game (game profile: names, character gender, menus, phone, tips). Bar look: Subtitles → Translation bar.<br>" +
                    "≡ <b>Subtitles to read</b> on Home – all lines in order, even after playing.", "$web#hrani"),
            Kapitola("7. Playing on $pc without chiaki-ng (experimental)",
                "⚙ → Use → Playing on $pc and <b>PS5 connection · Built-in</b>. The game in a ReCaption window with sound.<br>" +
                    "Xbox controller, DualSense or DualShock 4 (with rumble), or keyboard: WASD left stick, arrows d-pad, IJKL right stick, " +
                    "Enter ×, Backspace ○, Q □, E △, Tab touchpad, P PS button.<br>F11 / double-click = full screen.", null),
            Kapitola("8. DeepL (better translation)",
                "Optional: ⚙ → DeepL – a free key from the DeepL website (1,000,000 characters). Without a key the $pc translates offline.", HelpLinks.BASE + "en/deepl.html"),
            Kapitola("9. When something doesn't work",
                "⚙ → About → <b>Send to developer</b>: briefly describe what happened and send. Send the code (e.g. K7M2-QX9P) to the developer.<br>" +
                    "App crashes and repeated connection drops are sent automatically (⚙ → About, can be turned off).<br>" +
                    "The developer's reply to a report arrives right here: orange on Home, read ones in ⚙ → About → <b>Developer replies</b>.", "$web#hlaseni"),
        )
    }

    fun stranka(): List<Component> {
        val karta = Karta()
        for (k in (if (TextyPc.jazyk == "cs" || TextyPc.jazyk == "sk") kapitoly() else kapitolyEn())) {
            val text = JEditorPane("text/html", "<html><body style='font-family:${Os.PISMO};font-size:13pt;color:#C8D0D8'>${MacTexty.napoveda(k.text)}</body></html>").apply {
                isEditable = false; isOpaque = false; border = EmptyBorder(0, 14, 10, 14)
                alignmentX = Component.LEFT_ALIGNMENT; isVisible = false
                maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
            }
            val odkaz: JComponent? = k.odkaz?.let { url ->
                Radek("Návod na webu", { "" }) { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } }.apply { isVisible = false }
            }
            var otevreno = false
            karta.add(Radek(MacTexty.napoveda(k.nazev), { if (otevreno) "▲" else "▼" }) { r ->
                otevreno = !otevreno; text.isVisible = otevreno; odkaz?.isVisible = otevreno; r.obnov(); karta.revalidate()
            })
            karta.add(text)
            odkaz?.let { karta.add(it) }
        }
        return listOf(popisek("Nápověda", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), karta)
    }
}
