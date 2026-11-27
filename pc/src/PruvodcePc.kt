package cz.recaption.pc

import cz.recaption.core.Deepl
import cz.recaption.core.HelpLinks
import cz.recaption.core.Lang
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import javax.swing.Box
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.Timer
import javax.swing.border.EmptyBorder

/**
 * Průvodce prvním spuštěním ReCaptionu pro PC / Mac (zkušební, větev `pc-pruvodce`, přání majitele 27. 11. 2026).
 * Kroky jako průvodce v aplikaci pro Android (šablona `core/Pruvodce.kt`), jen s tím, co má počítač:
 * Jazyk → Použití (hraji na PC / čtečka pro TV) → Příprava (překladový model + chiaki-ng) → Výstup / TV → PS5 → DeepL → Hotovo.
 * Co jde udělat samo (stažení, spárování), dělají stávající části okna – průvodce je jen spouští a ukazuje stav.
 * Až majitel postup schválí, texty se přesunou do šablony (`beh = "pc"`).
 */
internal class PruvodcePc(private val nast: Nastaveni, private val a: Akce) : JPanel(BorderLayout()) {

    /** Co průvodce potřebuje od okna aplikace (stávající funkce [Aplikace]). */
    class Akce(
        val zmenJazyk: (String) -> Unit,
        val zmenPouziti: (String) -> Unit,
        val zmenVystup: (String) -> Unit,
        val pripraveno: () -> Boolean,
        val pripravuje: () -> Boolean,
        val pripravaChyba: () -> Boolean,
        val pripravit: () -> Unit,
        val chiaki: () -> Boolean,
        val stahovani: () -> Int?,
        val stahnoutChiaki: () -> Unit,
        /** Jméno spárované PS5 pro zvolené použití, nebo null. */
        val konzole: () -> String?,
        val sparovat: () -> Unit,
        val zadatKlic: () -> Unit,
        /** Čtečka jede přes vestavěné spojení s PS5 – chiaki-ng potřeba není. */
        val vestavene: () -> Boolean = { false },
        /** Konec průvodce; [spustit] = rovnou Spustit / Hrát. */
        val hotovo: (spustit: Boolean) -> Unit,
    )

    private enum class Krok(val nazev: String) {
        JAZYK("Jazyk překladu"), POUZITI("Použití"), PRIPRAVA("Příprava"), VYSTUP("Výstup"), TV("ReCaption do TV"),
        PS5("PlayStation"), DEEPL("Lepší překlad (DeepL)"), HOTOVO("Hotovo"),
    }

    /** Kroky podle použití: hraní na PC volí výstup, čtečka místo toho nahraje ReCaption do TV. */
    private fun kroky() = Krok.values().filter { if (nast.ctecka) it != Krok.VYSTUP else it != Krok.TV }

    private var krok = Krok.JAZYK
    private var podpis = ""
    private val telo = JPanel(BorderLayout()).apply { isOpaque = false }
    private val casovac = Timer(1000) { if (isShowing && stavPodpis() != podpis) ukaz() }

    init {
        isOpaque = true
        background = B.BG
        border = EmptyBorder(28, 40, 24, 40)
        add(telo, BorderLayout.CENTER)
        casovac.start()
    }

    /** Otevřít od začátku (z Nastavení „Průvodce nastavením“ nebo při prvním spuštění). */
    fun zacni(odKroku: Int = 0) { krok = kroky().getOrElse(odKroku) { Krok.JAZYK }; ukaz() }

    /** Všechny kroky po řadě (jen pro snímky při ladění). */
    val pocet: Int get() = kroky().size

    /** Stav, který se mění sám (stahování, spárování) – při změně se krok překreslí. */
    private fun stavPodpis() = listOf(a.pripraveno(), a.pripravuje(), a.pripravaChyba(), a.chiaki(), a.stahovani(),
        a.konzole(), DeeplPc.ma(), nast.deepl, nast.jazyk, nast.pouziti, nast.vystup).joinToString("|")

    private fun dalsi(o: Int) {
        val k = kroky()
        val i = (k.indexOf(krok) + o).coerceIn(0, k.size - 1)
        krok = k[i]; ukaz()
    }

    private fun ukaz() {
        podpis = stavPodpis()
        val k = kroky()
        val i = k.indexOf(krok)
        val hlava = sloupec(
            popisek(if (krok == Krok.HOTOVO) TextyPc.t("Hotovo") else TextyPc.krok(i + 1, k.size - 1) + " · " + TextyPc.t(krok.nazev), 15, B.MUTED, true).vlevo(),
            Box.createVerticalStrut(8),
            JProgressBar(0, k.size - 1).apply {
                value = i; foreground = B.ACCENT; background = B.CARD2; border = null
                alignmentX = Component.LEFT_ALIGNMENT; maximumSize = Dimension(Int.MAX_VALUE, 6); preferredSize = Dimension(400, 6)
            },
            Box.createVerticalStrut(22),
        )
        val (obsah, hlavni) = when (krok) {
            Krok.JAZYK -> jazyk()
            Krok.POUZITI -> pouziti()
            Krok.PRIPRAVA -> priprava()
            Krok.VYSTUP -> vystup()
            Krok.TV -> tv()
            Krok.PS5 -> ps5()
            Krok.DEEPL -> deepl()
            Krok.HOTOVO -> hotovo()
        }
        val tlacitka = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(hlavni)
            if (i > 0) { add(Box.createHorizontalStrut(12)); add(Tlacitko("Zpět") { dalsi(-1) }) }
        }
        val dole = sloupec(
            Box.createVerticalStrut(22), tlacitka,
            Box.createVerticalStrut(14),
            // průvodce jde kdykoli zavřít – všechno je i na Domů a v Nastavení
            if (krok != Krok.HOTOVO) popisek("<html><u>Přeskočit průvodce</u></html>", 14, B.MUTED).vlevo().apply {
                cursor = java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)
                addMouseListener(object : java.awt.event.MouseAdapter() {
                    override fun mouseClicked(e: java.awt.event.MouseEvent) = a.hotovo(false)
                })
            } else Box.createVerticalStrut(1),
        )
        telo.removeAll()
        telo.add(hlava, BorderLayout.NORTH)
        telo.add(JScrollPane(sloupec(obsah, dole, Box.createVerticalGlue())).apply {
            border = null; isOpaque = false; viewport.isOpaque = false
            verticalScrollBar.unitIncrement = 24
            horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        }, BorderLayout.CENTER)
        telo.revalidate(); telo.repaint()
        hlavni.requestFocusInWindow()
    }

    private fun pokracovat(text: String = "Pokračovat") = Tlacitko(text, hlavni = true) { dalsi(1) }

    /** Řádek se stavem: ✔ hotovo zeleně / ○ chybí oranžově, s tlačítkem pod sebou. */
    private fun stavRadek(hotovo: Boolean, text: String, tlacitko: String? = null, akce: (() -> Unit)? = null) =
        StavRadek().apply { nastav(if (hotovo) B.OK else B.WARN, text, tlacitko, akce) }

    private fun volba(nazev: String, popis: String, vybrano: Boolean, akce: () -> Unit): JComponent =
        Radek("<html><b>$nazev</b><br><font color='#9AA4AE'>$popis</font></html>", { if (vybrano) "●" else "○" }) { akce() }

    private fun odkaz(text: String, adresa: String) = Radek(text, { "" }) {
        runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(adresa)) }
    }

    // ---- kroky ----

    private fun jazyk(): Pair<JComponent, Tlacitko> {
        val jazyky = Lang.targets.filter { it.ui }
        val karta = Karta()
        karta.add(Radek("Jazyk překladu", { Lang.of(nast.jazyk).label }) { r ->
            vyber(r, jazyky.map { it.label }, jazyky.indexOfFirst { it.code == nast.jazyk }) { i -> a.zmenJazyk(jazyky[i].code); ukaz() }
        })
        return sloupec(
            popisek("Do čeho se titulky ze hry překládají. Titulky ve hře mají být anglicky.", 16).vlevo(),
            Box.createVerticalStrut(14), karta,
        ) to pokracovat()
    }

    private fun pouziti(): Pair<JComponent, Tlacitko> {
        val karta = Karta().apply {
            add(volba(Os.text("Hraji na PC"), Os.text("Hra běží v okně na PC · ${Parovani.ZELENA} herní účet · překlad v pruhu přes okno hry"),
                !nast.ctecka) { a.zmenPouziti("pc"); ukaz() })
            add(volba("Čtečka pro TV LG / Samsung",
                Os.text("Hra jde z PS5 do TV · PC se připojí ${Parovani.MODRA} účtem pro ReCaption · překlad do aplikace v TV"),
                nast.ctecka) { a.zmenPouziti("ctecka"); ukaz() })
        }
        return sloupec(popisek("Kde se hraje?", 16).vlevo(), Box.createVerticalStrut(14), karta) to pokracovat()
    }

    private fun priprava(): Pair<JComponent, Tlacitko> {
        val model = a.pripraveno()
        val chiaki = a.chiaki()
        val p = a.stahovani()
        val karta = Karta().apply {
            add(when {
                model -> stavRadek(true, "Překlad · připravený")
                a.pripravuje() -> stavRadek(false, "Překlad · stahování… (asi minuta)")
                a.pripravaChyba() -> stavRadek(false, "Překlad · nepovedlo se", "Zkusit znovu", a.pripravit)
                else -> stavRadek(false, "Překlad · chybí", "Připravit", a.pripravit)
            })
            add(when {
                a.vestavene() -> stavRadek(true, "Spojení s PS5 · vestavěné")
                chiaki -> stavRadek(true, "chiaki-ng · připravený")
                p != null -> stavRadek(false, "chiaki-ng · stahování $p %")
                else -> stavRadek(false, "chiaki-ng · chybí", "Stáhnout", a.stahnoutChiaki)
            })
        }
        val prace = a.pripravuje() || p != null
        // obojí chybí a nic se nestahuje → hlavní tlačítko stáhne obojí naráz (stahování běží dál i po Pokračovat)
        val hlavni = if (!prace && (!model || !chiaki)) Tlacitko("Stáhnout", hlavni = true) {
            if (!model) a.pripravit()
            if (!chiaki) a.stahnoutChiaki()
            ukaz()
        } else pokracovat()
        return sloupec(
            popisek(Os.text("<html>Jednou stáhnout překladový model (bez internetu pak překládá PC samo)<br>" +
                "a chiaki-ng – program, přes který se PC připojí k PS5 (asi 120 MB).</html>"), 16).vlevo(),
            Box.createVerticalStrut(14), karta,
            if (prace) JProgressBar().apply {
                isIndeterminate = true; foreground = B.ACCENT; background = B.CARD2; border = null
                alignmentX = Component.LEFT_ALIGNMENT; maximumSize = Dimension(Int.MAX_VALUE, 3)
            }.let { sloupec(Box.createVerticalStrut(10), it) } else Box.createVerticalStrut(1),
            // jde i dál bez stažení (třeba bez internetu) – dokončit se dá na Domů
            if (!prace && (!model || !chiaki)) Karta().apply { add(Radek("Pokračovat bez stažení", { "" }) { dalsi(1) }) }
                .let { sloupec(Box.createVerticalStrut(10), it) } else Box.createVerticalStrut(1),
        ) to hlavni
    }

    private fun vystup(): Pair<JComponent, Tlacitko> {
        val karta = Karta().apply {
            Nastaveni.VYSTUPY.forEach { (id, nazev) ->
                val popis = when (id) {
                    "pc" -> Os.text("Pruh přes okno hry na PC")
                    "tv" -> "Do aplikace ReCaption v TV LG / Samsung"
                    else -> Os.text("Pruh na PC a zároveň do TV")
                }
                add(volba(nazev, popis, nast.vystup == id) { a.zmenVystup(id); ukaz() })
            }
        }
        return sloupec(popisek("Kam s překladem?", 16).vlevo(), Box.createVerticalStrut(14), karta) to pokracovat()
    }

    private fun tv(): Pair<JComponent, Tlacitko> {
        val karta = Karta().apply {
            add(odkaz("ReCaption do TV LG", HelpLinks.BASE + "lg.html"))
            add(odkaz("ReCaption do TV Samsung", HelpLinks.SAMSUNG))
            add(odkaz(Os.text("Bez telefonu s Androidem: z PC"), HelpLinks.BASE + "pc.html#ctecka"))
        }
        return sloupec(
            popisek(Os.text("<html>V TV musí být aplikace ReCaption – nahraje se jednou, nejsnáz telefonem s Androidem.<br>" +
                "Pak v TV spustit ReCaption a vybrat HDMI s PS5 – TV najde PC v síti sama.</html>"), 16).vlevo(),
            Box.createVerticalStrut(14), karta,
        ) to pokracovat()
    }

    private fun ps5(): Pair<JComponent, Tlacitko> {
        val k = a.konzole()
        val karta = Karta().apply {
            add(if (k != null) stavRadek(true, "$k · spárováno", "Spárovat znovu", a.sparovat)
                else stavRadek(false, "PS5 · nespárováno", "Spárovat", a.sparovat))
            if (nast.ctecka) add(odkaz("Jak na PS5 založit účet pro ReCaption", HelpLinks.PS5_PREP))
        }
        val text = if (nast.ctecka)
            "<html>Spárovat se ${Parovani.MODRA} <b>účtem pro ReCaption</b> – druhým uživatelem na PS5.<br>" +
                "Herním účtem by PS5 vypnula ovladač a zhasla obraz.<br>" +
                "PS5 musí být zapnutá (ne v klidovém režimu).</html>"
        else "<html>Spárovat ${Parovani.ZELENA} <b>herním účtem</b> – tím, na kterém se hraje.<br>" +
            "PS5 musí být zapnutá (ne v klidovém režimu).</html>"
        return sloupec(popisek(text, 16).vlevo(), Box.createVerticalStrut(14), karta) to
            pokracovat(if (k != null) "Pokračovat" else "Spárovat později")
    }

    private fun deepl(): Pair<JComponent, Tlacitko> {
        val ma = DeeplPc.ma()
        val podporuje = Deepl.target(Lang.of(nast.jazyk)) != null
        val karta = Karta().apply {
            add(if (ma) stavRadek(true, "DeepL · " + (DeeplPc.klic()?.let { Deepl.masked(it) } ?: "nastavený"), "Změnit klíč", a.zadatKlic)
                else stavRadek(false, "DeepL · bez klíče", "Vložit klíč", a.zadatKlic))
            add(odkaz("Klíč zdarma na webu DeepL", Deepl.SIGNUP_URL))
            add(odkaz("Kde je klíč v účtu DeepL", Deepl.KEYS_URL))
        }
        return sloupec(
            popisek("<html>Nepovinné. DeepL online překládá přirozeněji; zdarma 1 000 000 znaků.<br>" +
                "Bez klíče zůstává offline překlad.</html>", 16).vlevo(),
            if (!podporuje) popisek("DeepL tento jazyk neumí – zůstane offline překlad.", 15, B.WARN).vlevo() else Box.createVerticalStrut(1),
            Box.createVerticalStrut(14), karta,
        ) to pokracovat(if (ma) "Pokračovat" else "Přeskočit – zůstat u offline překladu")
    }

    private fun hotovo(): Pair<JComponent, Tlacitko> {
        val k = a.konzole()
        val karta = Karta().apply {
            add(stavRadek(true, "${Lang.of(nast.jazyk).label} · " + if (nast.deepl && DeeplPc.ma()) "DeepL online + offline" else "offline"))
            add(stavRadek(true, if (nast.ctecka) "Čtečka pro TV LG / Samsung" else Os.text("Hraji na PC")))
            add(stavRadek(a.pripraveno(), if (a.pripraveno()) "Překlad · připravený" else "Překlad · chybí"))
            add(if (a.vestavene()) stavRadek(true, "Spojení s PS5 · vestavěné")
                else stavRadek(a.chiaki(), if (a.chiaki()) "chiaki-ng · připravený" else "chiaki-ng · chybí"))
            add(stavRadek(k != null, k?.let { "$it · spárováno" } ?: "PS5 · nespárováno"))
        }
        val vse = a.pripraveno() && a.chiaki() && k != null
        val text = when {
            !vse -> "Co chybí, jde dokončit na Domů."
            nast.ctecka -> "<html>Spustit a pak PS5 zapnout ovladačem – PC se připojí samo.<br>Okno chiaki-ng nechat otevřené, ne minimalizované.</html>"
            else -> "<html>Hrát: PC najde PS5 a spustí hru v okně chiaki-ng.</html>"
        }
        return sloupec(popisek(text, 16).vlevo(), Box.createVerticalStrut(14), karta) to
            Tlacitko(if (!vse) "Na Domů" else if (nast.ctecka) "Spustit" else "Hrát", hlavni = true) { a.hotovo(vse) }
    }
}
