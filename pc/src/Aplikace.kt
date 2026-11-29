@file:JvmName("AplikaceKt")
package cz.recaption.pc

import cz.recaption.core.Deepl
import cz.recaption.core.Glossary
import cz.recaption.core.GameProfiles
import cz.recaption.core.HelpLinks
import cz.recaption.core.I18n
import cz.recaption.core.TvSettings
import cz.recaption.core.TvAnnounce
import cz.recaption.core.TvSender
import cz.recaption.core.Lang
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.UIManager
import javax.swing.border.EmptyBorder
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import kotlin.concurrent.thread

/**
 * ReCaption pro počítač – okno aplikace ve stejném duchu jako aplikace pro telefon a TV:
 * vlevo menu (Domů, Titulky, ⚙ Nastavení), Domů = velký stav, Spustit/Zastavit a stavové řádky
 * „Popis · hodnota“ s tečkou (zelená = jede, oranžová = je potřeba zásah, šedá = informace).
 *
 * Čtení a překlad dělá [Ctecka], pruh přes hru [Pruh]. Spouští se `ReCaption.cmd`.
 */

/** Barvy aplikace – stejné jako `Theme` v aplikaci pro Android. */
internal object B {
    val BG = Color(0x0E, 0x10, 0x14)
    val SIDEBAR = Color(0x14, 0x17, 0x1D)
    val CARD = Color(0x1B, 0x1F, 0x27)
    val CARD2 = Color(0x24, 0x29, 0x33)
    val FOCUS = Color(0x4A, 0x40, 0x22)
    val ACCENT_FOCUS = Color(0xFF, 0xE3, 0x8F)
    val TEXT = Color(0xF2, 0xF2, 0xF2)
    val MUTED = Color(0x9A, 0xA4, 0xAE)
    val ACCENT = Color(0xF2, 0xC1, 0x4E)
    val ACCENT_DARK = Color(0x1A, 0x14, 0x05)
    val OK = Color(0x4A, 0xDE, 0x80)
    val WARN = Color(0xF5, 0x9E, 0x0B)
}

internal fun pismo(size: Int, tucne: Boolean = false) = Font(Os.PISMO, if (tucne) Font.BOLD else Font.PLAIN, size)

internal fun Graphics.hladce(): Graphics2D = (this as Graphics2D).apply {
    setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
}

internal fun popisek(text: String, size: Int = 16, barva: Color = B.TEXT, tucne: Boolean = false): JLabel =
    PopisekPc(text).apply { font = pismo(size, tucne); foreground = barva }

/** Popisek, který každý text přeloží do jazyka okna ([TextyPc]) – i texty měněné za běhu (stav na Domů). */
internal class PopisekPc(text: String) : JLabel(TextyPc.t(text)) {
    override fun setText(text: String?) { super.setText(text?.let { TextyPc.t(it) }) }
}

/** Svislý sloupec bez pozadí. */
internal fun sloupec(vararg deti: Component) = JPanel().apply {
    isOpaque = false
    layout = BoxLayout(this, BoxLayout.Y_AXIS)
    deti.forEach { add(it) }
}

internal fun JComponent.vlevo() = apply { alignmentX = Component.LEFT_ALIGNMENT }

/** Karta se zaoblenými rohy jako `ui.card()` na Androidu. */
internal class Karta : JPanel() {
    init {
        isOpaque = false
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        border = EmptyBorder(10, 14, 10, 14)
        alignmentX = Component.LEFT_ALIGNMENT
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.hladce()
        g2.color = B.CARD
        g2.fillRoundRect(0, 0, width, height, 24, 24)
    }

    override fun getMaximumSize(): Dimension = Dimension(Int.MAX_VALUE, preferredSize.height)
}

/** Tlačítko – hlavní (žluté) nebo obyčejné; vybrané ovladačem/klávesnicí má zlatý rámeček. */
internal class Tlacitko(text: String, private val hlavni: Boolean = false, akce: () -> Unit) : JButton(TextyPc.t(text)) {
    override fun setText(text: String?) { super.setText(text?.let { TextyPc.t(it) }) }
    init {
        isContentAreaFilled = false
        isFocusPainted = false
        isBorderPainted = false
        isRolloverEnabled = true
        font = pismo(if (hlavni) 18 else 15, true)
        foreground = if (hlavni) B.ACCENT_DARK else B.TEXT
        border = EmptyBorder(if (hlavni) 12 else 7, if (hlavni) 34 else 16, if (hlavni) 12 else 7, if (hlavni) 34 else 16)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addActionListener { akce() }
        addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent) = repaint()
            override fun focusLost(e: FocusEvent) = repaint()
        })
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.hladce()
        val aktivni = model.isRollover || isFocusOwner
        g2.color = when {
            hlavni && aktivni -> B.ACCENT_FOCUS
            hlavni -> B.ACCENT
            aktivni -> B.FOCUS
            else -> B.CARD2
        }
        g2.fillRoundRect(0, 0, width, height, 20, 20)
        if (isFocusOwner) {
            g2.color = if (hlavni) Color.WHITE else B.ACCENT
            g2.stroke = BasicStroke(3f)
            g2.drawRoundRect(1, 1, width - 3, height - 3, 20, 20)
        }
        super.paintComponent(g)
    }
}

/** Řádek nastavení: název vlevo, hodnota a „›“ vpravo; klik / Enter = [akce]. */
internal class Radek(nazev: String, private val hodnota: () -> String, private val akce: (Radek) -> Unit) : JPanel(BorderLayout()) {
    private val vpravo = popisek("", 16, B.ACCENT)
    private val vlevo = popisek(nazev, 16)
    private var nad = false
    /** Popisek řádku (mění se jen u řádku, který závisí na hře). */
    var nazev: String get() = vlevo.text; set(v) { vlevo.text = v }

    init {
        isOpaque = false
        isFocusable = true
        border = EmptyBorder(11, 12, 11, 12)
        alignmentX = Component.LEFT_ALIGNMENT
        add(vlevo, BorderLayout.WEST)
        add(vpravo, BorderLayout.EAST)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        obnov()
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) { requestFocusInWindow(); akce(this@Radek) }
            override fun mouseEntered(e: MouseEvent) { nad = true; repaint() }
            override fun mouseExited(e: MouseEvent) { nad = false; repaint() }
        })
        addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                if (e.keyCode == KeyEvent.VK_ENTER || e.keyCode == KeyEvent.VK_SPACE) akce(this@Radek)
            }
        })
        addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent) { repaint(); scrollRectToVisible(bounds.let { java.awt.Rectangle(0, 0, width, height) }) }
            override fun focusLost(e: FocusEvent) = repaint()
        })
    }

    fun obnov() { vpravo.text = TextyPc.t(hodnota()).let { if (it == "▼" || it == "▲" || it == "●" || it == "○") it else "$it  ›" } }

    override fun paintComponent(g: Graphics) {
        if (!nad && !isFocusOwner) return
        val g2 = g.hladce()
        g2.color = B.FOCUS
        g2.fillRoundRect(0, 0, width, height, 18, 18)
        if (isFocusOwner) {
            g2.color = B.ACCENT
            g2.stroke = BasicStroke(3f)
            g2.drawRoundRect(1, 1, width - 3, height - 3, 18, 18)
        }
    }

    override fun getMaximumSize(): Dimension = Dimension(Int.MAX_VALUE, preferredSize.height)
}

/** Stavový řádek: tečka + „Popis · hodnota“ + případně tlačítko pod tím. */
internal class StavRadek : JPanel() {
    private val tecka = object : JComponent() {
        var barva = B.MUTED
        init { preferredSize = Dimension(14, 14); maximumSize = preferredSize }
        override fun paintComponent(g: Graphics) {
            val g2 = g.hladce(); g2.color = barva; g2.fillOval(1, 1, 12, 12)
        }
    }
    private val text = popisek("", 17)
    private val tlacitka = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply { isOpaque = false }
    private var akce: (() -> Unit)? = null

    init {
        isOpaque = false
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        alignmentX = Component.LEFT_ALIGNMENT
        border = EmptyBorder(7, 4, 7, 4)
        val horni = JPanel().apply {
            isOpaque = false
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            alignmentX = Component.LEFT_ALIGNMENT
            add(tecka); add(Box.createHorizontalStrut(12)); add(text)
        }
        add(horni)
        tlacitka.alignmentX = Component.LEFT_ALIGNMENT
        tlacitka.border = EmptyBorder(8, 26, 0, 0)
        add(tlacitka)
    }

    /** [tlacitko] = popisek tlačítka pod řádkem (jen u oranžových, kde je potřeba zásah). */
    /** Text řádku (do hlášení pro vývojáře). */
    val obsah: String get() = text.text

    fun nastav(barva: Color, obsah: String, tlacitko: String? = null, akce: (() -> Unit)? = null) {
        tecka.barva = barva; tecka.repaint()
        text.text = obsah
        isVisible = obsah.isNotEmpty()
        if (tlacitko?.let { TextyPc.t(it) } != (tlacitka.components.firstOrNull() as? JButton)?.text) {
            tlacitka.removeAll()
            if (tlacitko != null) tlacitka.add(Tlacitko(tlacitko) { this.akce?.invoke() })
            tlacitka.isVisible = tlacitko != null
            revalidate()
        }
        this.akce = akce
    }

    override fun getMaximumSize(): Dimension = Dimension(Int.MAX_VALUE, preferredSize.height)
}

/** Nabídka možností pod řádkem (jako výběr na Androidu). */
internal fun vyber(kde: Component, moznosti: List<String>, aktualni: Int, vybrano: (Int) -> Unit) {
    val menu = JPopupMenu().apply {
        background = B.CARD2
        border = BorderFactory.createLineBorder(B.ACCENT, 2)
    }
    moznosti.forEachIndexed { i, m ->
        menu.add(JMenuItem((if (i == aktualni) "✔  " else "     ") + TextyPc.t(m)).apply {
            font = Font(Os.PISMO_ZNAKY, if (i == aktualni) Font.BOLD else Font.PLAIN, 16)
            background = B.CARD2
            foreground = if (i == aktualni) B.ACCENT else B.TEXT
            border = EmptyBorder(8, 12, 8, 24)
            addActionListener { vybrano(i) }
        })
    }
    menu.show(kde, kde.width - menu.preferredSize.width, kde.height)
}

private class Aplikace {
    private val nast = Nastaveni()
    private val okno = JFrame("ReCaption").also { Ikona.nastav(it) }
    private val obsah = JPanel(CardLayout()).apply { background = B.BG }
    private val polozkyMenu = ArrayList<Pair<String, JComponent>>()
    private var stranka = "Domů"

    // čtení
    private var hra = OknoHry(nast.okno)
    // u hraní na PC bez chiaki-ng přes obraz v okně ReCaptionu (bez černých okrajů), jinak přes okno hry
    private val pruh = Pruh { if (nast.ukazka) celaObrazovka() else hraOkno?.obraz() ?: hra.oblast() }
    /** Zkušební pruh, když okno hry není otevřené – přes celou obrazovku (dřív se pak neukázalo nic, 23. 11. 2026). */
    private val pruhBezHry by lazy { Pruh { celaObrazovka() } }

    /** Ukázka pruhu (Titulky → Zkušební pruh): nad oknem hry, a když hra neběží, přes celou obrazovku. */
    private fun zkusebniPruh() {
        if (nast.ukazka || this.hra.oblast() != null) { pruh.zkouska(); return }
        pruhBezHry.vzhled = pruh.vzhled
        pruhBezHry.zkouska()
    }
    /** Pruh s přeloženým úkolem pod titulky – přes anglický úkol. */
    /** Pruh s přeloženým tipem hry (GTA VI vlevo nahoře) – při hraní na PC. */
    private val pruhTipu = Pruh(naMiste = true) { if (nast.ukazka) celaObrazovka() else hraOkno?.obraz() ?: hra.oblast() }
    /** Pruh s menu vpravo dole a pokyny u předmětů – při hraní na PC. */
    private val pruhVedle = Pruh(naMiste = true) { if (nast.ukazka) celaObrazovka() else hraOkno?.obraz() ?: hra.oblast() }
    private val pruhUkolu = Pruh(naMiste = true) { if (nast.ukazka) celaObrazovka() else hraOkno?.obraz() ?: hra.oblast() }

    /** Vzhled z Nastavení do obou pruhů (titulky i úkol). */
    private fun novyVzhled() { nast.vzhled().let { pruh.vzhled = it; pruhUkolu.vzhled = it; pruhTipu.vzhled = it; pruhVedle.vzhled = it } }
    private var ctecka: Ctecka? = null
    private var vlakno: Thread? = null
    @Volatile private var stav = Stav(Stav.Faze.STOJI)
    /** Zpomalené čtení (PC uspané, přetížené) → oranžový řádek v TV, jako u telefonu (`ReadSlowdown`, `tvs_slow`). */
    private val zpomaleni = cz.recaption.core.ReadSlowdown()
    @Volatile private var priprava: Process? = null
    private var pripravaChyba = false
    /** Překladový model se nestáhl celý ani na druhý pokus (hlášení SYNE-GT35) – Domů to řekne oranžově. */
    private var modelNestazen = false
    private var oknoNalezeno = false

    // chiaki-ng (zdroj „chiaki“): hra spuštěná ReCaptionem
    @Volatile private var chiaki: Process? = null
    /** Co se právě chystá před hrou („Hledání PS5…“, „Probouzení PS5…“, „Spouštění hry…“). */
    @Volatile private var krok: String? = null
    /** Stahování chiaki-ng v % (null = nestahuje se). */
    @Volatile private var stahovani: Int? = null
    @Volatile private var konzoleSeznam: List<Chiaki.Konzole> = emptyList()
    @Volatile private var ps5: Chiaki.Nalez? = null
    @Volatile private var ps5Hledano = false
    private var tiku = 0

    // čtečka pro TV (Použití = čtečka): PS5 v TV, PC čte obraz z chiaki-ng a posílá překlad do TV
    @Volatile private var cteckaTv: CteckaTv? = null
    private var cteckaVlakno: Thread? = null
    /** Okno chiaki-ng čtečky je minimalizované (hlídá se každou sekundu, čte i vlákno čtení pro stav v TV). */
    @Volatile private var chiakiMinim = false
    private fun cteckaBezi() = cteckaVlakno?.isAlive == true
    /** Nezhasínat počítač při překladu – volá se jen z vlákna okna (stav Windows patří vláknu). */
    private val nezhasinat = Nezhasinat(::zapis)
    /** Řádky Nastavení jen pro hraní na PC (schovávají se ve čtečce). */
    private val jenPc = ArrayList<JComponent>()
    /** Řádky Nastavení jen pro čtečku pro TV. */
    private val jenCtecka = ArrayList<JComponent>()
    private val zaznam = JTextArea().apply {
        isEditable = false; background = B.CARD; foreground = B.MUTED
        font = Font(Os.PISMO_ZAZNAM, Font.PLAIN, 13); border = EmptyBorder(10, 12, 10, 12); lineWrap = true
    }

    // Domů
    private val velkyStav = popisek("", 34, B.TEXT, true)
    private val hlavniTlacitko = Tlacitko("Spustit", hlavni = true) { spustitNeboZastavit() }
    private val postup = JProgressBar().apply {
        isIndeterminate = true; isVisible = false; foreground = B.ACCENT; background = B.CARD2
        border = null; maximumSize = Dimension(360, 6); preferredSize = Dimension(360, 6); alignmentX = Component.LEFT_ALIGNMENT
    }
    private val rPouziti = StavRadek()
    /** Jen Mac: chybějící povolení „Nahrávání obrazovky“ (bez něj systém nevydá obraz okna hry). */
    private val rPovoleni = StavRadek()
    private val rOkno = StavRadek()
    private val rPs5 = StavRadek()
    private val rPreklad = StavRadek()
    private val rHra = StavRadek()
    private val rVystup = StavRadek()
    private val rCteni = StavRadek()
    private val rTitulek = StavRadek()
    /** Novější vydaná verze ReCaptionu pro PC / Mac (jen když je; tlačítko Stáhnout otevře prohlížeč). */
    private val rVerze = StavRadek()
    /** Nepřečtená odpověď vývojáře na hlášení (OdpovediPc) – oranžově do přečtení, jako na Androidu. */
    private val rOdpoved = StavRadek()
    /** Uložené odpovědi vývojáře – načtené jednou, ne při každém obnovení Domů (null = načíst znovu). */
    private var odpovediCache: List<cz.recaption.core.DevReplies.Reply>? = null
    private var odpovediRadek: Radek? = null
    @Volatile private var novaVerze: Pair<Int, String>? = null
    private val radky = ArrayList<Radek>()
    private val levyPanel by lazy { menu() }

    /** ❚❚ Pozastavit / ▶ Pokračovat (jen při běžícím čtení): překlad stojí, spojení s PS5 a TV zůstává. */
    private val pauzaTlacitko by lazy {
        Tlacitko("❚❚ Pozastavit") {
            val c = ctecka ?: return@Tlacitko
            c.pauza = !c.pauza
            zapis(if (c.pauza) "Překlad pozastaven." else "Překlad pokračuje.")
            obnovPauzu()
        }.apply { isVisible = false }
    }

    private fun obnovPauzu() {
        val c = ctecka
        val bezi = vlakno?.isAlive == true && c != null
        pauzaTlacitko.isVisible = bezi
        pauzaTlacitko.text = if (c?.pauza == true) "▶ Pokračovat" else "❚❚ Pozastavit"
    }


    /** Průvodce prvním spuštěním (`PruvodcePc`): stávající funkce okna, průvodce je jen spouští a ukazuje stav. */
    private val pruvodce by lazy {
        PruvodcePc(nast, PruvodcePc.Akce(
            zmenJazyk = { nast.jazyk = it; pripravaChyba = false; modelNestazen = false; restart(); obnovDomu(); radky.forEach { r -> r.obnov() } },
            zmenPouziti = { id -> Nastaveni.POUZITI.indexOfFirst { it.first == id }.takeIf { it >= 0 }?.let { zmenPouziti(it, dialog = false) } },
            zmenVystup = { nast.vystup = it; restart(); obnovDomu(); radky.forEach { r -> r.obnov() } },
            pripraveno = { Nastroje.pripraveno(nast.jazyk) },
            pripravuje = { priprava?.isAlive == true },
            pripravaChyba = { pripravaChyba },
            pripravit = { pripravit() },
            chiaki = { Chiaki.exe() != null || vestaveneSpojeni() },
            stahovani = { stahovani },
            stahnoutChiaki = { stahnoutChiaki() },
            konzole = { vybranaKonzole()?.jmeno },
            sparovat = { sparovat() },
            zadatKlic = { zadatKlic() },
            vestavene = { vestaveneSpojeni() },
            hotovo = { spustit -> zavriPruvodce(); if (spustit) spustitNeboZastavit() },
        ))
    }

    private fun otevriPruvodce(odKroku: Int = 0) {
        levyPanel.isVisible = false
        prepni("Průvodce")
        pruvodce.zacni(odKroku)
    }

    private fun zavriPruvodce() {
        nast.pruvodceHotovo = true
        levyPanel.isVisible = true
        prepni("Domů")
        obnovDomu()
        hlavniTlacitko.requestFocusInWindow()
    }

    init {
        novyVzhled()
        okno.defaultCloseOperation = JFrame.DO_NOTHING_ON_CLOSE
        okno.addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent) = konec()
        })
        okno.contentPane.background = B.BG
        okno.layout = BorderLayout()
        obsah.add(svislePosuvne(domu()), "Domů")
        obsah.add(svislePosuvne(titulky()), "Titulky")
        obsah.add(svislePosuvne(nastaveni()), "Nastavení")
        obsah.add(svislePosuvne(stranka(*NapovedaPc.stranka().toTypedArray())), "Nápověda")
        obsah.add(pruvodce, "Průvodce")
        okno.add(levyPanel, BorderLayout.WEST)
        okno.add(obsah, BorderLayout.CENTER)
        okno.size = Dimension(1000, 680)
        okno.minimumSize = Dimension(760, 520)
        okno.setLocationRelativeTo(null)
        obnovDomu()
        Timer(1000) { hlidejOkno() }.start()
        // nová verze: hned po spuštění a pak každých 6 h (jeden malý soubor pc-verze.txt), ne při snímcích pro ladění
        if (System.getProperty("recaption.snimek") == null) {
            val zjistit = { thread(isDaemon = true) { VerzePc.novejsi()?.let { n -> novaVerze = n; SwingUtilities.invokeLater { obnovDomu() } } } }
            zjistit()
            Timer(6 * 3600_000) { zjistit() }.start()
            // odpovědi vývojáře na odeslaná hlášení: po spuštění a pak kontrola každých 5 min (sama se ptá nejvýš 1× za 30 min)
            zjistitOdpovedi()
            Timer(5 * 60_000) { zjistitOdpovedi() }.start()
        }
        // pád při minulém běhu → automatické hlášení (jako REASON_CRASH na Androidu)
        HlaseniPc.pady.length().let { velikost ->
            // ne při snímcích pro ladění (zkušební spuštění vývojáře by jinak poslala hlášení o vlastních pádech)
            if (velikost > nast.padyNahlaseno && System.getProperty("recaption.snimek") == null) {
                nast.padyNahlaseno = velikost
                thread(isDaemon = true) { HlaseniPc.automaticky(nast, cz.recaption.core.AutoReport.REASON_CRASH, ::obsahHlaseni, ::zapis) }
            } else if (velikost < nast.padyNahlaseno) nast.padyNahlaseno = velikost
        }
        // ověřit uložený klíč DeepL (zbytek znaků do Nastavení), bez čekání
        if (DeeplPc.ma()) thread(isDaemon = true) { DeeplPc.over(); SwingUtilities.invokeLater { radky.forEach { it.obnov() } } }
        // jen pro snímky při ladění: -Drecaption.stranka=Titulky, -Drecaption.autostart=1 (jako Spustit)
        System.getProperty("recaption.stranka")?.let { prepni(it) }
        if (System.getProperty("recaption.autostart") == "1" && Nastroje.pripraveno(nast.jazyk)) spustit()
        okno.isVisible = true
        hlavniTlacitko.requestFocusInWindow()
        // jen pro snímky při ladění: -Drecaption.pruvodce=1 s recaption.snimek uloží všechny kroky průvodce (pruvodce-1….png)
        if (System.getProperty("recaption.pruvodce") == "1") System.getProperty("recaption.snimek")?.let { slozka ->
            otevriPruvodce()
            Timer(2500) {
                java.io.File(slozka).mkdirs()
                for (i in 0 until pruvodce.pocet) {
                    pruvodce.zacni(i)
                    okno.contentPane.validate()
                    val c = okno.contentPane
                    val img = java.awt.image.BufferedImage(c.width, c.height, java.awt.image.BufferedImage.TYPE_INT_RGB)
                    c.paint(img.graphics)
                    javax.imageio.ImageIO.write(img, "png", java.io.File(slozka, "pruvodce-${i + 1}.png"))
                }
                konec()
            }.apply { isRepeats = false; start() }
        }
        // jen pro snímky při ladění: -Drecaption.parovani=1 otevře průvodce spárováním
        else if (System.getProperty("recaption.parovani") == "1") sparovat()
        // -Drecaption.hlaseni=1 otevře okno Poslat vývojáři (s recaption.snimek uloží hlaseni.png)
        else if (System.getProperty("recaption.hlaseni") == "1") { poslatVyvojari(); konec() }
        // jinak -Drecaption.snimek=<složka> uloží po 3 s stránky okna (Domů, Titulky, Nastavení) a zavře ho
        else if (System.getProperty("recaption.snimek") == null && System.getProperty("recaption.stranka") == null &&
            !nast.pruvodceHotovo) otevriPruvodce()
        else System.getProperty("recaption.snimek")?.let { slozka ->
            Timer(3000) {
                java.io.File(slozka).mkdirs()
                for (s in listOf("Domů", "Titulky", "Nastavení", "Nápověda")) {
                    prepni(s)
                    okno.contentPane.validate()
                    val c = okno.contentPane
                    val img = java.awt.image.BufferedImage(c.width, c.height, java.awt.image.BufferedImage.TYPE_INT_RGB)
                    c.paint(img.graphics)
                    javax.imageio.ImageIO.write(img, "png", java.io.File(slozka, "okno-$s.png"))
                }
                // zkušební pruh přes celou obrazovku – vyfotí se jen jeho obdélník
                val zkusebni = Pruh { celaObrazovka() }.apply { vzhled = nast.vzhled().copy(original = true); zkouska() }
                Timer(1200) {
                    zkusebni.obdelnik()?.let { b ->
                        javax.imageio.ImageIO.write(java.awt.Robot().createScreenCapture(b), "png", java.io.File(slozka, "pruh.png"))
                    }
                    konec()
                }.apply { isRepeats = false; start() }
            }.apply { isRepeats = false; start() }
        }
    }

    private fun svislePosuvne(c: JComponent) = JScrollPane(c).apply {
        border = null
        viewport.background = B.BG
        verticalScrollBar.unitIncrement = 24
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    }

    // zbylé místo dole, ať se řádky nerozjedou po výšce okna
    private fun stranka(vararg deti: Component) = sloupec(*deti, Box.createVerticalGlue()).apply {
        isOpaque = true; background = B.BG; border = EmptyBorder(28, 32, 28, 32)
    }

    // ---- menu vlevo ----

    private fun menu(): JComponent {
        val panel = object : JPanel() {
            override fun paintComponent(g: Graphics) { g.color = B.SIDEBAR; g.fillRect(0, 0, width, height) }
        }
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
        panel.border = EmptyBorder(24, 14, 20, 14)
        panel.preferredSize = Dimension(220, 0)
        panel.add(popisek("ReCaption", 26, B.ACCENT, true).vlevo().apply { border = EmptyBorder(0, 12, 26, 0) })
        listOf("Domů", "Titulky", "Nápověda").forEach { panel.add(polozkaMenu(it, it)) }
        panel.add(Box.createVerticalGlue())
        panel.add(polozkaMenu("⚙  Nastavení", "Nastavení"))
        return panel
    }

    private fun polozkaMenu(text: String, cil: String): JComponent {
        val p = object : JPanel(BorderLayout()) {
            var nad = false
            override fun paintComponent(g: Graphics) {
                val vybrana = stranka == cil
                if (!vybrana && !nad && !isFocusOwner) return
                val g2 = g.hladce()
                g2.color = if (vybrana || isFocusOwner) B.FOCUS else B.CARD
                g2.fillRoundRect(0, 0, width, height, 18, 18)
                if (vybrana) { g2.color = B.ACCENT; g2.fillRoundRect(0, 8, 5, height - 16, 4, 4) }
                if (isFocusOwner) {
                    g2.color = B.ACCENT; g2.stroke = BasicStroke(3f); g2.drawRoundRect(1, 1, width - 3, height - 3, 18, 18)
                }
            }
            override fun getMaximumSize() = Dimension(Int.MAX_VALUE, preferredSize.height)
        }
        p.isOpaque = false
        p.isFocusable = true
        p.alignmentX = Component.LEFT_ALIGNMENT
        p.border = EmptyBorder(12, 18, 12, 12)
        p.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        // ozubené kolo v písmu Segoe UI není
        p.add(popisek(text, 18, B.TEXT, true).apply { if ('⚙' in text) font = Font(Os.PISMO_ZNAKY, Font.BOLD, 18) })
        val otevri = { prepni(cil) }
        p.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) = otevri()
            override fun mouseEntered(e: MouseEvent) { p.nad = true; p.repaint() }
            override fun mouseExited(e: MouseEvent) { p.nad = false; p.repaint() }
        })
        p.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) { if (e.keyCode == KeyEvent.VK_ENTER || e.keyCode == KeyEvent.VK_SPACE) otevri() }
        })
        p.addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent) = p.repaint()
            override fun focusLost(e: FocusEvent) = p.repaint()
        })
        polozkyMenu += cil to p
        return sloupec(p, Box.createVerticalStrut(6)).vlevo()
    }

    private fun prepni(cil: String) {
        stranka = cil
        (obsah.layout as CardLayout).show(obsah, cil)
        polozkyMenu.forEach { it.second.repaint() }
        radky.forEach { it.obnov() }
    }

    // ---- Domů ----

    private fun domu(): JComponent {
        val karta = Karta().apply { listOf(rVerze, rOdpoved, rPouziti, rPovoleni, rOkno, rPs5, rPreklad, rHra, rVystup, rCteni, rTitulek).forEach { add(it) } }
        return stranka(
            velkyStav.vlevo(),
            Box.createVerticalStrut(10),
            postup,
            Box.createVerticalStrut(18),
            object : JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)) {
                override fun getMaximumSize() = Dimension(Int.MAX_VALUE, preferredSize.height)
            }.apply {
                isOpaque = false; add(hlavniTlacitko); add(Box.createHorizontalStrut(14))
                // titulky ke čtení (jako ≡ na Domů v telefonu) – i bez běžícího překladu, ať jde dočíst
                add(pauzaTlacitko); add(Box.createHorizontalStrut(14))
                add(Tlacitko("≡ Titulky ke čtení") { titulkyKeCteni() })
            }.vlevo(),
            Box.createVerticalStrut(26),
            karta,
        )
    }

    private fun jazyk() = Lang.of(nast.jazyk)

    private fun obnovDomu() {
        obnovPauzu()
        val nova = novaVerze
        if (nova == null) rVerze.nastav(B.MUTED, "")
        else rVerze.nastav(B.WARN, "ReCaption ${VerzePc.NAZEV} · nová ${nova.second}", "Stáhnout") {
            runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(VerzePc.STAHNOUT)) }
        }
        // odpověď vývojáře na hlášení: nejnovější nepřečtená (otevřením se přečte)
        val odp = cz.recaption.core.DevReplies.unread(odpovedi())
        if (odp.isEmpty()) rOdpoved.nastav(B.MUTED, "")
        else rOdpoved.nastav(B.WARN, I18n.t(TextyPc.lang, "dr_row") + " · " + cz.recaption.core.ReportUpload.display(odp.first().code) +
            (if (odp.size > 1) " · +${odp.size - 1}" else ""), "Přečíst") { ukazOdpoved(odp.first()) }
        if (nast.ctecka) { obnovDomuCtecka(); return }
        val s = stav
        val bezi = vlakno?.isAlive == true
        val hraje = chiaki?.isAlive == true || hraSpoj != null
        val k = krok
        val pripravuje = priprava?.isAlive == true
        val pripraveno = Nastroje.pripraveno(nast.jazyk)
        val sChiaki = nast.zdroj == "chiaki"
        // vestavěné spojení (pokus) chiaki-ng nepotřebuje
        val exe = if (sChiaki && vestaveneHra()) java.io.File(".") else if (sChiaki) Chiaki.exe() else null
        val konzole = vybranaKonzole()
        velkyStav.text = when {
            pripravuje -> "Příprava…"
            k != null -> k
            stahovani != null -> "Stahování chiaki-ng…"
            !pripraveno -> "Chybí příprava"
            !bezi -> if (s.faze == Stav.Faze.CHYBA) "Chyba" else "Připraveno"
            s.faze == Stav.Faze.NACITANI -> "Načítání…"
            s.faze == Stav.Faze.BEZ_OKNA -> "Čeká na okno hry"
            else -> "Běží"
        }
        obarviStav()
        postup.isVisible = pripravuje || k != null || stahovani != null || (bezi && s.faze == Stav.Faze.NACITANI)
        postup.isIndeterminate = stahovani == null
        stahovani?.let { postup.value = it }
        val zaneprazdneno = bezi || hraje || k != null
        hlavniTlacitko.text = when {
            zaneprazdneno -> "Zastavit"
            sChiaki -> "Hrát"
            else -> "Spustit"
        }
        hlavniTlacitko.isEnabled = !pripravuje && (zaneprazdneno ||
            (pripraveno && (!sChiaki || (exe != null && konzole != null && stahovani == null))))
        rPouziti.nastav(B.MUTED, "Použití · " + nazevPouziti())
        obnovPovoleni()

        // zdroj obrazu
        when (nast.zdroj) {
            "ukazka" -> { rOkno.nastav(B.MUTED, "Zdroj · ukázková hra"); rPs5.nastav(B.MUTED, "") }
            "okno" -> {
                rPs5.nastav(B.MUTED, "")
                if (bezi && s.faze == Stav.Faze.BEZI || oknoNalezeno) rOkno.nastav(B.OK, "Okno hry · ${nast.okno} · nalezeno")
                else rOkno.nastav(B.WARN, "Okno hry · ${nast.okno} · nenalezeno", "Vybrat okno") { vyberOkno(rOkno) }
            }
            else -> {
                when {
                    vestaveneHra() -> rOkno.nastav(if (hraje) B.OK else B.MUTED,
                        if (hraje) "Hra na PC · vestavěné spojení · " + (Ovladac.jmeno.ifEmpty { "ovladač" } + " · " + (if (hraOkno != null) "připojen" else ""))
                        else "Vestavěné spojení s PS5 · bez chiaki-ng")
                    stahovani != null -> rOkno.nastav(B.MUTED, "chiaki-ng · stahování ${stahovani} %")
                    exe == null -> rOkno.nastav(B.WARN, "chiaki-ng · chybí", "Stáhnout") { stahnoutChiaki() }
                    hraje -> rOkno.nastav(B.OK, "chiaki-ng · hraje se")
                    else -> rOkno.nastav(B.OK, "chiaki-ng · připraveno")
                }
                val n = ps5
                when {
                    exe == null -> rPs5.nastav(B.MUTED, "")
                    konzole == null -> rPs5.nastav(B.WARN, "PS5 · nespárováno", "Spárovat") { sparovat() }
                    n?.pripravena == true -> rPs5.nastav(B.OK, "PS5 · ${konzole.jmeno} · zapnutá")
                    n?.klid == true -> rPs5.nastav(B.MUTED, "PS5 · ${konzole.jmeno} · klidový režim")
                    ps5Hledano -> rPs5.nastav(B.WARN, "PS5 · ${konzole.jmeno} · nenalezena", "Hledat") { hledatPs5() }
                    else -> rPs5.nastav(B.MUTED, "PS5 · ${konzole.jmeno} · hledání")
                }
            }
        }

        obnovPreklad(s, pripravuje, pripraveno)

        // výstup
        val nazevVystupu = Nastaveni.VYSTUPY.firstOrNull { it.first == nast.vystup }?.second ?: Os.text("Pruh na PC")
        when {
            nast.vystup == "pc" -> rVystup.nastav(B.OK, "Výstup · $nazevVystupu")
            (tv?.connected ?: 0) > 0 || (bezi && s.televize > 0) -> rVystup.nastav(B.OK, "TV · připojeno")
            !bezi -> rVystup.nastav(B.MUTED, "Výstup · $nazevVystupu")
            else -> rVystup.nastav(B.WARN, "TV · nepřipojeno")
        }

        obnovCteni(s, bezi, null)
        okno.contentPane.revalidate()
    }

    private fun obarviStav() {
        velkyStav.foreground = when (velkyStav.text) {
            "Běží" -> B.OK
            "Chybí příprava", "Čeká na okno hry", "Chyba", "Čeká na zapnutí PS5", "Čeká na PS5" -> B.WARN
            else -> B.TEXT
        }
    }

    /** Překlad a hra – stejné řádky pro hraní na PC i čtečku pro TV. */
    private fun obnovPreklad(s: Stav, pripravuje: Boolean, pripraveno: Boolean) {
        val rezim = if (deeplZapnuty()) "DeepL online + offline" else "offline"
        when {
            pripravuje -> rPreklad.nastav(B.MUTED, "Překlad · ${jazyk().label} · stahování")
            pripraveno && deeplZapnuty() && s.deeplChyba == Deepl.Problem.BAD_KEY ->
                rPreklad.nastav(B.WARN, "DeepL · neplatný klíč", "Zadat klíč") { zadatKlic() }
            pripraveno && deeplZapnuty() && s.deeplChyba == Deepl.Problem.QUOTA ->
                rPreklad.nastav(B.WARN, "DeepL · vyčerpaný limit · offline")
            pripraveno && deeplZapnuty() && s.deeplChyba != null ->
                rPreklad.nastav(B.MUTED, "Překlad · ${jazyk().label} · DeepL nedostupný · offline")
            pripraveno -> rPreklad.nastav(B.OK, "Překlad · ${jazyk().label} · $rezim")
            pripravaChyba && modelNestazen ->
                rPreklad.nastav(B.WARN, "Překlad · ${jazyk().label} · model se nestáhl", "Zkusit znovu") { pripravit() }
            pripravaChyba -> rPreklad.nastav(B.WARN, "Překlad · ${jazyk().label} · chyba přípravy", "Zkusit znovu") { pripravit() }
            Nastroje.modelNeuplny(nast.jazyk) ->
                rPreklad.nastav(B.WARN, "Překlad · ${jazyk().label} · neúplný", "Připravit") { pripravit() }
            else -> rPreklad.nastav(B.WARN, "Překlad · ${jazyk().label} · chybí", "Připravit") { pripravit() }
        }

        // hra (univerzální profil = řádek není, jako na Androidu); odhad z jmen v titulcích s nabídkou přepnout
        val g = odhadHry
        val auto = nast.hraAuto
        if (auto != null) rHra.nastav(B.OK, "Hra · " + nazevHry(auto) + " · " + I18n.t(TextyPc.lang, "gp_auto"),
            I18n.t(TextyPc.lang, "gp_auto_undo")) { nast.hra = "all"; nast.odhadNe = auto; radky.forEach { it.obnov() }; restart() }
        else if (nast.hra != "all") rHra.nastav(B.OK, "Hra · " + nazevHry(nast.hra))
        else if (g != null) rHra.nastav(B.MUTED, g.title + "?", I18n.t(TextyPc.lang, "gp_switch")) { nabidniOdhad(g) }
        else rHra.nastav(B.MUTED, "")
    }

    /** Rychlost čtení a poslední titulek (nebo chyba; [chybaNavic] = chyba čtečky pro TV). */
    private var pomaleCteni = false

    private fun obnovCteni(s: Stav, bezi: Boolean, chybaNavic: String?) {
        if (bezi && s.ms > 0) {
            // jako na telefonu (`speedWarn`): oranžově od 450 ms, zpět zeleně pod 350 ms
            pomaleCteni = if (pomaleCteni) s.ms >= 350 else s.ms >= 450
            rCteni.nastav(if (pomaleCteni) B.WARN else B.OK, "Čtení · ${s.ms} ms" + if (deeplZapnuty() && s.deeplMs > 0) " · DeepL ${s.deeplMs} ms" else "")
        } else rCteni.nastav(B.MUTED, "")
        when {
            chybaNavic != null -> rTitulek.nastav(B.WARN, "Chyba · $chybaNavic")
            s.faze == Stav.Faze.CHYBA && s.chyba.isNotEmpty() -> rTitulek.nastav(B.WARN, "Chyba · ${s.chyba}")
            s.preklad.isNotEmpty() -> rTitulek.nastav(B.MUTED, "Titulek · ${s.preklad}")
            else -> rTitulek.nastav(B.MUTED, "")
        }
    }

    /** Mac: řádek jen když povolení chybí; po povolení v Nastavení systému se ReCaption otevírá znovu. */
    private fun obnovPovoleni() {
        // s vestavěným spojením se obraz čte ze sdílené paměti – Nahrávání obrazovky není potřeba (Mac)
        if (!Os.mac || nast.ukazka && !nast.ctecka || vestaveneSpojeni() || vestaveneHra() || MacOkna.povoleno()) rPovoleni.nastav(B.MUTED, "")
        else rPovoleni.nastav(B.WARN, "Nahrávání obrazovky · chybí povolení", "Povolit") { MacOkna.pozadej() }
    }

    private fun nazevPouziti() = Nastaveni.POUZITI.firstOrNull { it.first == nast.pouziti }?.second?.substringBefore(" (") ?: Os.text("Hraji na PC")

    /** „LG OLED55B7“ / „Samsung …“ z ohlášení aplikace v TV. */
    private fun nazevTv(a: TvAnnounce): String {
        // Android TV v režimu „Jen zobrazovat“ se ohlašuje stejně jako aplikace v TV LG / Samsung (TvAnnounce.RECAPTION_DISPLAY)
        val znacka = when (a.platform) { TvAnnounce.WEBOS -> "LG"; TvAnnounce.TIZEN -> "Samsung"; TvAnnounce.RECAPTION_DISPLAY -> "Android TV"; else -> "TV" }
        return znacka + (a.model?.let { " $it" } ?: "")
    }

    /**
     * Domů ve čtečce pro TV: PS5 (spárovaná účtem pro ReCaption, nebudí se), chiaki-ng v okně bez zvuku,
     * TV LG / Samsung podle ohlášení, překlad. Stejné krátké stavy jako čtečka na Androidu.
     */
    private fun obnovDomuCtecka() {
        val s = stav
        val bezi = vlakno?.isAlive == true
        val tBezi = cteckaBezi()
        val t = cteckaTv
        val faze = t?.faze
        val pripravuje = priprava?.isAlive == true
        val pripraveno = Nastroje.pripraveno(nast.jazyk)
        val vest = vestaveneSpojeni()
        // s vestavěným spojením chiaki-ng potřeba není
        val exe = if (vest) java.io.File(".") else Chiaki.exe()
        val konzole = vybranaKonzole()
        val chybaTv = t?.takeIf { it.faze == CteckaTv.Faze.CHYBA }?.chyba?.ifEmpty { null }
        velkyStav.text = when {
            pripravuje -> "Příprava…"
            stahovani != null -> "Stahování chiaki-ng…"
            !pripraveno -> "Chybí příprava"
            !tBezi && !bezi -> if (chybaTv != null || s.faze == Stav.Faze.CHYBA) "Chyba" else "Připraveno"
            faze == CteckaTv.Faze.KLID -> "Čeká na zapnutí PS5"
            faze == CteckaTv.Faze.NENALEZENA -> "Čeká na PS5"
            faze == CteckaTv.Faze.HLEDANI -> "Hledání PS5…"
            faze == CteckaTv.Faze.PRIPOJOVANI -> "Připojování k PS5…"
            s.faze == Stav.Faze.NACITANI -> "Načítání…"
            chiakiMinim || s.faze == Stav.Faze.BEZ_OKNA -> "Čeká na okno hry"
            else -> "Běží"
        }
        obarviStav()
        postup.isVisible = pripravuje || stahovani != null || (bezi && s.faze == Stav.Faze.NACITANI) ||
            (tBezi && (faze == CteckaTv.Faze.HLEDANI || faze == CteckaTv.Faze.PRIPOJOVANI))
        postup.isIndeterminate = stahovani == null
        stahovani?.let { postup.value = it }
        val zaneprazdneno = bezi || tBezi
        hlavniTlacitko.text = if (zaneprazdneno) "Zastavit" else "Spustit"
        hlavniTlacitko.isEnabled = !pripravuje && (zaneprazdneno ||
            (pripraveno && exe != null && konzole != null && stahovani == null))
        rPouziti.nastav(B.MUTED, "Použití · " + nazevPouziti())
        obnovPovoleni()

        // chiaki-ng: okno smí být za jinými, ne minimalizované
        val spojeno = tBezi && faze == CteckaTv.Faze.BEZI
        when {
            vest -> {
                val sp = t?.spojeni
                if (spojeno && sp != null) rOkno.nastav(if (rpObrazFps > 0) B.OK else B.WARN,
                    if (rpObrazFps > 0) "Obraz z PS5 · $rpObrazFps snímků/s" else "Obraz z PS5 · nechodí")
                else rOkno.nastav(B.MUTED, "Vestavěné spojení s PS5 · bez chiaki-ng")
            }
            stahovani != null -> rOkno.nastav(B.MUTED, "chiaki-ng · stahování ${stahovani} %")
            exe == null -> rOkno.nastav(B.WARN, "chiaki-ng · chybí", "Stáhnout") { stahnoutChiaki() }
            spojeno && chiakiMinim -> rOkno.nastav(B.WARN, "chiaki-ng · minimalizované", "Obnovit okno") {
                thread(isDaemon = true) { cteckaTv?.okno?.obnov() }
            }
            // např. „okno je moc malé“ (z cteni.py)
            spojeno && bezi && s.faze == Stav.Faze.BEZ_OKNA && s.chyba.isNotEmpty() && !s.chyba.contains(CEKA_NA_OKNO) ->
                rOkno.nastav(B.WARN, "chiaki-ng · ${s.chyba}")
            spojeno -> rOkno.nastav(B.OK, "chiaki-ng · bez zvuku · připojeno")
            else -> rOkno.nastav(B.OK, "chiaki-ng · připraveno")
        }

        // PS5 – spárovaná účtem pro ReCaption; nebudí se
        val n = ps5
        val herni = konzole != null && nast.ucetId.isNotEmpty() && nast.ucetParovani("ctecka", konzole.jmeno) == nast.ucetId
        when {
            exe == null -> rPs5.nastav(B.MUTED, "")
            konzole == null -> rPs5.nastav(B.WARN, "PS5 · nespárováno", "Spárovat") { sparovat() }
            herni -> rPs5.nastav(B.WARN, "PS5 · spárováno herním účtem", "Spárovat znovu") { sparovat() }
            tBezi -> when (faze) {
                CteckaTv.Faze.BEZI -> rPs5.nastav(B.OK, "PS5 · ${konzole.jmeno} · připojeno")
                CteckaTv.Faze.KLID -> rPs5.nastav(B.WARN, "PS5 · ${konzole.jmeno} · v klidovém režimu")
                CteckaTv.Faze.NENALEZENA -> rPs5.nastav(B.WARN, "PS5 · ${konzole.jmeno} · nenalezena")
                CteckaTv.Faze.PRIPOJOVANI -> rPs5.nastav(B.MUTED, "PS5 · ${konzole.jmeno} · připojování")
                else -> rPs5.nastav(B.MUTED, "PS5 · ${konzole.jmeno} · hledání" + (t?.posledniKonec?.let { " · minule: $it" } ?: ""))
            }
            n?.pripravena == true -> rPs5.nastav(B.OK, "PS5 · ${konzole.jmeno} · zapnutá")
            n?.klid == true -> rPs5.nastav(B.MUTED, "PS5 · ${konzole.jmeno} · v klidovém režimu")
            ps5Hledano -> rPs5.nastav(B.WARN, "PS5 · ${konzole.jmeno} · nenalezena", "Hledat") { hledatPs5() }
            else -> rPs5.nastav(B.MUTED, "PS5 · ${konzole.jmeno} · hledání")
        }

        obnovPreklad(s, pripravuje, pripraveno)

        // TV LG / Samsung podle ohlášení aplikace v TV
        val tvJmeno = nast.tvNazev.ifEmpty { "TV LG / Samsung" }
        when {
            (tv?.connected ?: 0) > 0 || (bezi && s.televize > 0) -> rVystup.nastav(B.OK, "$tvJmeno · připojeno")
            else -> rVystup.nastav(B.WARN, "$tvJmeno · nepřipojeno")
        }

        obnovCteni(s, bezi && spojeno, chybaTv)
        okno.contentPane.revalidate()
    }

    /** Je okno hry otevřené? Hlídá se i před Spustit, ať Domů hned ukáže, jestli ho aplikace vidí. */
    // ---- spojení s TV i mimo čtení (jako TvIdle na Androidu) ----

    /** TV LG / Samsung zůstane připojená k PC, dokud je ReCaption otevřený – i před Spustit a po Zastavit. */
    private var tv: TvSender? = null
    private var tvStavAt = 0L

    /** Spojení s TV (otevře port, když ještě není); null = port obsazený (běží jiná čtečka). */
    private fun tvSpojeni(): TvSender? {
        tv?.let { return it }
        val s = TvSender { zapis("televize: $it") }
        if (!s.start(TvSender.PORT, retry = true)) return null
        tv = s
        return s
    }

    /** Každou sekundu: bez čtení posílá TV stav (PC · překlad neběží) a volby vzhledu, s čtením to dělá čtení samo. */
    private fun tvTik() {
        val chceTv = nast.ctecka || nast.vystup != "pc"
        if (!chceTv) { tv?.let { it.stop(); tv = null }; return }
        if (System.getProperty("recaption.snimek") != null) return
        val s = tvSpojeni() ?: return
        if (vlakno?.isAlive == true) return
        s.onChange = { ch -> zmenaZTv(ch) }
        val ted = System.currentTimeMillis()
        if (ted - tvStavAt < 2000) return
        tvStavAt = ted
        val v = nast.vzhled()
        s.sendSettings(TvSettings.message(v.pozadi, if (v.pismo > 0) v.pismo else 22, v.pismo == 0, v.poloha.tv, v.original,
            pad = v.okraj, coloredNames = v.jmena, origSp = v.origPismo, colorIndex = Nastaveni.BARVY.indexOfFirst { it.second == (v.barva.rgb and 0xFFFFFF) }.coerceAtLeast(0)))
        s.sendStatus(TvSender.statusMessage(stavProTv()))
    }

    private fun hlidejOkno() {
        rpTik()
        tvTik()
        // anonymní počítadlo (ne při snímcích pro ladění ani v ukázce)
        if (System.getProperty("recaption.snimek") == null)
            PingPc.tik(nast, vlakno?.isAlive == true && !nast.ukazka && stav.faze == Stav.Faze.BEZI, deeplZapnuty())
        oknoNalezeno = !nast.ctecka && nast.zdroj == "okno" && hra.oblast() != null
        // u chiaki-ng: spárované konzole hned, PS5 v síti každých 10 s (jen když se nehraje / čtečka nehledá sama)
        if ((nast.ctecka || nast.zdroj == "chiaki") && tiku++ % 10 == 0 && chiaki?.isAlive != true && krok == null && !cteckaBezi()) hledatPs5()
        chiakiMinim = cteckaTv?.okno?.minimalizovane() == true
        // poslední ohlášená TV („LG OLED55B7“) – na Domů i před dalším spuštěním
        TvSender.lastSeen?.announce?.let { a -> nazevTv(a).let { if (it != nast.tvNazev) nast.tvNazev = it } }
        hlidejSpanek()
        obnovDomu()
    }

    /** Nezhasínat počítač, dokud běží překlad (hraní na PC i čtečka pro TV) – jen s volbou. */
    private fun hlidejSpanek() =
        nezhasinat.drzet(nast.nezhasinat && (vlakno?.isAlive == true || chiaki?.isAlive == true || cteckaBezi()))

    private fun spustitNeboZastavit() {
        when {
            vlakno?.isAlive == true || chiaki?.isAlive == true || krok != null || cteckaBezi() || hraSpoj != null -> zastavit()
            nast.ctecka -> cistProTv()
            nast.zdroj == "chiaki" -> hrat()
            else -> spustit()
        }
    }

    // ---- chiaki-ng ----

    private fun vybranaKonzole(): Chiaki.Konzole? {
        val jmeno = if (nast.ctecka) nast.konzoleCtecka else nast.konzole
        return konzoleSeznam.firstOrNull { it.jmeno == jmeno } ?: konzoleSeznam.firstOrNull()
    }

    /** Profil chiaki-ng: čtečka pro TV má vlastní (spárování účtem pro ReCaption), hraní na PC výchozí. */
    private fun profilChiaki() = if (nast.ctecka) Chiaki.PROFIL_CTECKY else null

    /** Kód účtu na PS5 (4 číslice): uložený, a když nesedí nebo chybí, dotaz v okně (z vlákna knihovny, okno čeká). */
    private fun kodUctuPs5(spatny: Boolean): String? {
        if (!spatny && nast.kodUctu.length == 4) return nast.kodUctu
        var pin: String? = null
        SwingUtilities.invokeAndWait {
            okno.toFront()
            pin = javax.swing.JOptionPane.showInputDialog(okno,
                (if (spatny) "Kód nesedí. " else "") + "PS5 chce kód účtu pro ReCaption (4 číslice):", "ReCaption",
                javax.swing.JOptionPane.PLAIN_MESSAGE)?.filter { it.isDigit() }?.takeIf { it.length == 4 }
        }
        pin?.let { nast.kodUctu = it }
        return pin
    }

    /** Hraní na PC přes vestavěné spojení (pokus): okno ReCaptionu s obrazem, zvuk a ovladač – bez chiaki-ng. */
    private fun vestaveneHra() = !nast.ctecka && nast.zdroj == "chiaki" && nast.vestavene && RemotePlay.soubor() != null

    @Volatile private var hraOkno: HraOkno? = null
    @Volatile private var hraSpoj: RemotePlay.Spojeni? = null

    /** Z vlákna „hrat“: herním účtem (spárování pro hraní na PC), obraz do okna i do čtení titulků. Vrací po konci hry. */
    private fun hratVestavene(k: Chiaki.Konzole, n: Chiaki.Nalez) {
        val klice = Chiaki.klice(k.jmeno, null) ?: return selhalo("spárování · klíče nenalezeny")
        val konecHry = java.util.concurrent.CountDownLatch(1)
        SwingUtilities.invokeAndWait {
            hraOkno = HraOkno({ st -> hraSpoj?.ovladac(st) }, { konecHry.countDown() }, nast.hraOkno, { nast.hraOkno = it })
        }
        val s = RemotePlay.Spojeni(n.adresa, klice.first, klice.second, { t -> zapis("PS5 · $t"); SwingUtilities.invokeLater { obnovDomu() } },
            ::zapis, sObrazem = true, kodUctu = ::kodUctuPs5, hrani = true)
        s.hlasitost = nast.hlasitost
        hraSpoj = s
        if (!s.spust()) { hraSpoj = null; hraOkno?.zastav(); hraOkno = null; return selhalo("spojení s PS5 se nepovedlo") }
        for (i in 1..150) { if (s.pripojeno || s.konec != null || hraSpoj == null) break; Thread.sleep(200) }
        if (!s.pripojeno) { s.zastav(); hraSpoj = null; hraOkno?.zastav(); hraOkno = null; return selhalo("PS5 · ${s.konec ?: "nepřipojeno"}") }
        zapis("Hraní na PC (vestavěné spojení): ${k.jmeno} (${n.adresa})")
        hra = OknoHry(HraOkno.TITULEK)
        krok = null
        SwingUtilities.invokeLater { spustit(RemotePlay.Obraz.zdroj) }
        while (s.konec == null && hraSpoj != null && konecHry.count > 0) Thread.sleep(300)
        zapis("Hraní skončilo.")
        hraSpoj = null
        s.zastav()
        hraOkno?.zastav(); hraOkno = null
        ctecka?.zastav()
        SwingUtilities.invokeLater { obnovDomu() }
    }

    /** Čtečka pro TV jede přes vestavěné spojení (volba + knihovna je v balíčku). */
    private fun vestaveneSpojeni() = nast.ctecka && nast.vestavene && RemotePlay.soubor() != null

    // ---- vestavěné spojení s PS5 (pokus, krok 1: spojení bez obrazu, jen čtečka pro TV) ----

    @Volatile private var rp: RemotePlay.Spojeni? = null
    // může být null: řádek v Nastavení se vytváří v init dřív, než se tahle vlastnost nastaví (pořadí v třídě)
    @Volatile private var rpStav: String? = "vypnuto"
    private var rpSnimku = 0L
    private var rpFps = 0L
    private var rpRadek: Radek? = null

    /** Každou sekundu: snímků za sekundu a obnova řádku v Nastavení. */
    /** Dekódované snímky za sekundu ve čtečce s vestavěným spojením (Domů). */
    private var rpObrazFps = 0L
    private var rpObrazMinule = 0L

    private fun rpTik() {
        cteckaTv?.spojeni?.let { sp -> val d = sp.dekodovano; rpObrazFps = (d - rpObrazMinule).coerceAtLeast(0); rpObrazMinule = d }
            ?: run { rpObrazFps = 0; rpObrazMinule = 0 }
        val s = rp ?: return
        rpFps = s.snimku - rpSnimku
        rpSnimku = s.snimku
        rpRadek?.obnov()
    }

    private fun rpPopis(): String {
        val s = rp ?: return rpStav ?: "vypnuto"
        return if (s.pripojeno) "připojeno · $rpFps snímků/s" else rpStav ?: ""
    }

    /** Spustí / zastaví vestavěné spojení s PS5 účtem pro ReCaption (stejně jako čtečka na Androidu, bez obrazu). */
    private fun rpPrepni() {
        rp?.let { s ->
            rp = null; rpStav = "vypnuto"; rpRadek?.obnov()
            thread(isDaemon = true) { s.zastav(); zapis("Vestavěné spojení ukončeno.") }
            return
        }
        if (!nast.ctecka) {
            javax.swing.JOptionPane.showMessageDialog(okno, TextyPc.dlg("<html>Zatím jen pro <b>Čtečku pro TV</b> (⚙ → Použití).<br>" +
                "Herním účtem by spojení PS5 vzalo ovladač.</html>", "<html>For now only for the <b>TV reader</b> (⚙ → Use).<br>" +
                "With the gaming account the connection would take the PS5 controller.</html>"), "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
            return
        }
        val k = vybranaKonzole() ?: run { sparovat(); return }
        val klice = Chiaki.klice(k.jmeno, profilChiaki()) ?: run { rpStav = "spárování · klíče nenalezeny"; rpRadek?.obnov(); return }
        // jen jedno spojení s PS5 naráz – čtečka přes chiaki-ng se zastaví
        if (cteckaBezi() || chiaki?.isAlive == true) zastavit()
        rpStav = "hledání PS5"; rpRadek?.obnov()
        thread(isDaemon = true, name = "rp-start") {
            val nalez = najdiPs5(k)
            if (nalez == null || nalez.klid) {
                rpStav = if (nalez == null) "PS5 · nenalezena" else "PS5 · v klidovém režimu"
                SwingUtilities.invokeLater { rpRadek?.obnov() }
                return@thread
            }
            val s = RemotePlay.Spojeni(nalez.adresa, klice.first, klice.second,
                { t -> rpStav = t; SwingUtilities.invokeLater { rpRadek?.obnov() } }, ::zapis)
            rp = s; rpSnimku = 0
            if (!s.spust()) rp = null
            SwingUtilities.invokeLater { rpRadek?.obnov() }
        }
    }

    private fun najdiPs5(k: Chiaki.Konzole): Chiaki.Nalez? {
        val nalezene = Chiaki.hledej()
        return nalezene.firstOrNull { it.jmeno.equals(k.jmeno, ignoreCase = true) } ?: nalezene.singleOrNull()
    }

    @Volatile private var hledaSe = false

    private fun hledatPs5() {
        if (hledaSe) return
        hledaSe = true
        thread(isDaemon = true) {
            try {
                konzoleSeznam = Chiaki.konzole(profilChiaki())
                ps5 = vybranaKonzole()?.let { najdiPs5(it) }
                ps5Hledano = true
            } finally { hledaSe = false }
            SwingUtilities.invokeLater { obnovDomu(); radky.forEach { it.obnov() } }
        }
    }

    private fun stahnoutChiaki() {
        if (stahovani != null) return
        stahovani = 0
        obnovDomu()
        thread(isDaemon = true) {
            val chyba = Chiaki.stahni({ p -> stahovani = p; SwingUtilities.invokeLater { obnovDomu() } }, ::zapis)
            stahovani = null
            zapis(chyba?.let { "chiaki-ng: $it" } ?: "chiaki-ng připraven.")
            if (chyba != null) stav = Stav(Stav.Faze.CHYBA, chyba = "chiaki-ng · $chyba")
            SwingUtilities.invokeLater { obnovDomu(); radky.forEach { it.obnov() } }
            hledatPs5()
        }
    }

    /** Spárování s PS5 v průvodci ReCaptionu ([Parovani]); výsledek si chiaki-ng vezme z registru. */
    private var parovani: Parovani? = null

    private fun sparovat() {
        if (parovani != null) return
        val ctecka = nast.ctecka
        parovani = Parovani(okno, nast, ::zapis, ctecka = ctecka, zavreno = { parovani = null }) { jmeno ->
            if (ctecka) nast.konzoleCtecka = jmeno else nast.konzole = jmeno
            ps5 = null
            hledatPs5()
        }
    }

    private fun selhalo(proc: String) {
        zapis(proc)
        stav = Stav(Stav.Faze.CHYBA, chyba = proc)
    }

    /** Hrát: najít PS5, případně probudit, spustit hru v chiaki-ng přes celou obrazovku a číst titulky. */
    private fun hrat() {
        val exe = Chiaki.exe()
        if (exe == null && !vestaveneHra()) return
        val k = vybranaKonzole() ?: return
        krok = "Hledání PS5…"
        stav = Stav(Stav.Faze.STOJI)
        obnovDomu()
        thread(name = "hrat", isDaemon = true) {
            fun ui() = SwingUtilities.invokeLater { obnovDomu() }
            try {
                var n = najdiPs5(k) ?: return@thread selhalo("PS5 · nenalezena v síti")
                if (!n.pripravena) {
                    val cislo = k.probuzeni ?: return@thread selhalo("PS5 · klidový režim · zapni ji ovladačem")
                    krok = "Probouzení PS5…"; ui()
                    Chiaki.probud(n.adresa, cislo)
                    for (i in 1..20) {
                        if (krok == null) return@thread
                        Thread.sleep(1500)
                        n = najdiPs5(k) ?: n
                        if (n.pripravena) break
                        if (i % 4 == 0) Chiaki.probud(n.adresa, cislo)
                    }
                    if (!n.pripravena) return@thread selhalo("PS5 · neprobudila se")
                }
                if (krok == null) return@thread
                ps5 = n
                krok = "Spouštění hry…"; ui()
                if (vestaveneHra()) { hratVestavene(k, n); return@thread }
                val p = Chiaki.hraj(exe!!, k.jmeno, n.adresa)
                chiaki = p
                zapis("chiaki-ng: ${k.jmeno} (${n.adresa})")
                val oknoChiaki = OknoHry("pid:${p.pid()}")
                for (i in 1..60) {
                    if (oknoChiaki.oblast() != null || !p.isAlive || krok == null) break
                    Thread.sleep(500)
                }
                if (!p.isAlive) {
                    // poslední řádky výpisu chiaki-ng do Záznamu (bez klíčů – ty chiaki-ng nevypisuje)
                    runCatching { java.io.File(Nastroje.slozka, "chiaki-vystup.txt").readLines().takeLast(5).forEach { zapis("chiaki-ng: $it") } }
                    return@thread selhalo("chiaki-ng · spojení s PS5 se nepovedlo")
                }
                if (krok == null) { p.destroy(); return@thread }
                hra = oknoChiaki
                krok = null
                SwingUtilities.invokeLater { spustit("pid:${p.pid()}") }
                p.waitFor()
                zapis("Hraní skončilo.")
                ctecka?.zastav()
            } finally {
                krok = null
                chiaki = null
                ui()
            }
        }
    }

    /**
     * Čtečka pro TV: čtení běží hned (TV se připojí, modely se načtou) a čeká na okno chiaki-ng;
     * [CteckaTv] hlídá PS5, připojí se, až je zapnutá, a předá čtení okno.
     */
    private fun cistProTv() {
        val k = vybranaKonzole() ?: return
        // vestavěné spojení (zkušební): bez chiaki-ng, obraz jde rovnou do čtení
        val vestavene = vestaveneSpojeni()
        val exe = if (vestavene) null else (Chiaki.exe() ?: return)
        val klice = if (vestavene) Chiaki.klice(k.jmeno, Chiaki.PROFIL_CTECKY) else null
        if (cteckaBezi()) return
        spustit(CEKA_NA_OKNO)
        // okno chiaki-ng se otevře přes celou plochu – ReCaption zpět dopředu při každém (znovu)připojení,
        // ne jen 12 s po zapnutí čtečky: PS5 může být v klidovém režimu a připojit se mnohem později
        var bylBezi = false
        val t = CteckaTv(exe, k, { ctecka }, ::zapis, klice = klice, kodUctu = ::kodUctuPs5, probouzet = { nast.probouzet }, zmena = {
            SwingUtilities.invokeLater {
                obnovDomu()
                val bezi = cteckaTv?.faze == CteckaTv.Faze.BEZI
                // opakované krátké výpadky spojení s PS5 → pokusy zastaveny → automatické hlášení (REASON_FLAPPING)
                if (cteckaTv?.faze == CteckaTv.Faze.CHYBA) thread(isDaemon = true) {
                    HlaseniPc.automaticky(nast, cz.recaption.core.AutoReport.REASON_FLAPPING, ::obsahHlaseni, ::zapis)
                }
                if (bezi && !bylBezi && !vestavene) Timer(12_000) { if (cteckaTv?.faze == CteckaTv.Faze.BEZI) okno.toFront() }.apply { isRepeats = false; start() }
                bylBezi = bezi
            }
        })
        cteckaTv = t
        cteckaVlakno = thread(name = "ctecka-tv", isDaemon = true) {
            t.bez()
            SwingUtilities.invokeLater { obnovDomu() }
        }
        obnovDomu()
    }

    private fun spustit(oknoHry: String? = null) {
        if (vlakno?.isAlive == true) return
        stav = Stav(Stav.Faze.NACITANI)
        // čtečka pro TV: výstup jen do TV, pruh na PC ne
        val vystup = if (nast.ctecka) "tv" else nast.vystup
        val c = Ctecka(
            jazyk = nast.jazyk,
            okno = when {
                nast.ukazka -> ""
                oknoHry != null -> oknoHry
                else -> nast.okno
            },
            vystup = vystup,
            pruh = if (vystup == "tv") null else pruh,
            pruhUkolu = if (vystup == "tv") null else pruhUkolu,
            log = ::zapis,
            zmena = { s -> stav = s; SwingUtilities.invokeLater { obnovDomu() } },
            chyby = Nastroje.chyby,
            deepl = deeplZapnuty(),
            zaznamy = if (nast.zaznamHry) Nastroje.zaznamy() else null,
            hra = nast.hra,
            pokyny = nast.pokyny,
            ukol = nast.ukol,
            menu = nast.menuHry,
            vzhled = { pruh.vzhled },
            zmenaZTv = ::zmenaZTv,
            stavTv = ::stavProTv,
            minDoba = { nast.minDoba.toLong() },
            nechatDele = { nast.nechatDele.toLong() },
            tipy = nast.tipy,
            sber = { druh, mluvci, text -> if (!nast.ukazka) SberPc.pridej(nast, nast.hra, mluvci, text, druh) },
            sdilenyTv = if (vystup != "pc") tvSpojeni() else null,
            pruhTipu = if (vystup == "tv") null else pruhTipu,
            pruhVedle = if (vystup == "tv") null else pruhVedle,
            naTitulek = ::odhadZTitulku,
            telefon = nast.telefon,
            roh = nast.roh,
            vlastniSlovnik = nast.slovnik(nast.jazyk),
            pocitej = { nast.pricti(it) },
            predmety = nast.predmety,
            rychle = nast.rychle,
            oblastOd = if (nast.oblast == "polovina") 0.5f else 2f / 3f,
        )
        ctecka = c
        vlakno = thread(name = "ctecka", isDaemon = true) {
            c.bez()
            // čtečka pro TV bez čtení nemá smysl (např. port pro TV obsazený) – nepřipojovat se k PS5
            if (stav.faze == Stav.Faze.CHYBA) cteckaTv?.zastav()
            // čtení skončilo chybou (spadlý pomocník cteni.py, chybějící model…) → automatické hlášení (důvod „cteni“, 1× týdně)
            if (stav.faze == Stav.Faze.CHYBA && !nast.ukazka && Nastroje.pripraveno(nast.jazyk)) HlaseniPc.automaticky(nast, "cteni", ::obsahHlaseni, ::zapis)
            SwingUtilities.invokeLater { obnovDomu() }
        }
        obnovDomu()
    }

    private fun zastavit() {
        SberPc.uloz()
        nast.ulozStatistiku()
        krok = null
        ctecka?.zastav()
        chiaki?.destroy()
        cteckaTv?.zastav()
        hraOkno?.zastav(); hraOkno = null
        hraSpoj?.let { s -> hraSpoj = null; thread(isDaemon = true) { s.zastav() } }
        thread(isDaemon = true) {
            vlakno?.join(3000)
            SwingUtilities.invokeLater { obnovDomu() }
        }
    }

    /** Po změně okna, jazyka nebo výstupu se běžící čtení spustí znovu s novým nastavením. */
    private fun restart(predStartem: () -> Unit = {}) {
        if (vlakno?.isAlive != true) { obnovDomu(); return }
        // hra v chiaki-ng běží dál, jen čtení se rozjede znovu nad jejím oknem
        val hraOkno = chiaki?.takeIf { it.isAlive }?.let { "pid:${it.pid()}" }
        ctecka?.zastav()
        thread(isDaemon = true) {
            vlakno?.join(5000)
            predStartem()
            // čtečka pro TV: okno chiaki-ng ví CteckaTv (spojení s PS5 se kvůli novému nastavení nepřeruší)
            SwingUtilities.invokeLater { spustit(if (cteckaBezi()) cteckaTv?.oknoNazev ?: CEKA_NA_OKNO else hraOkno) }
        }
    }

    private fun zapis(m: String) {
        val radek = "${LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))} $m\n"
        SwingUtilities.invokeLater {
            zaznam.append(radek)
            val navic = zaznam.lineCount - 400
            if (navic > 0) zaznam.replaceRange("", 0, zaznam.getLineStartOffset(navic))
        }
    }

    // ---- příprava (stažení knihoven a překladového modelu) ----

    /** [pokus] 2 = druhý pokus sám po nepovedeném stažení modelu. */
    private fun pripravit(pokus: Int = 1) {
        if (priprava?.isAlive == true) return
        pripravaChyba = false
        modelNestazen = false
        zapis(if (pokus == 1) "Příprava pro jazyk ${nast.jazyk}…" else "Příprava pro jazyk ${nast.jazyk} · pokus $pokus…")
        // neúplný model (chybí soubor, přerušené stažení) smazat – příprava stáhne celý znovu
        if (Nastroje.modelNeuplny(nast.jazyk)) {
            val b = ModelArgos.balik(Nastroje.slozkaModelu(nast.jazyk))
            zapis("Překladový model je neúplný (${b?.let { ModelArgos.chybi(it).joinToString() } ?: "prázdná složka"}) – stáhne se znovu.")
            Nastroje.slozkaModelu(nast.jazyk).deleteRecursively()
        }
        val p = runCatching {
            // balíček ke stažení má Python s knihovnami s sebou – příprava pak stáhne jen překladový model
            val pribaleny = Nastroje.pribaleny.exists()
            (if (Os.windows) ProcessBuilder(
                "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", Nastroje.priprava.path,
                "-Jazyk", nast.jazyk, "-BezSestaveni",
                *(if (pribaleny) arrayOf("-Python", Nastroje.pribaleny.path) else emptyArray()),
            ) else ProcessBuilder(
                // Mac: priprava.sh <jazyk> <složka nástrojů> [přibalený Python]
                "/bin/bash", Nastroje.priprava.path, nast.jazyk, Nastroje.slozka.path,
                *(if (pribaleny) arrayOf(Nastroje.pribaleny.path) else emptyArray()),
            )).redirectErrorStream(true).start()
        }.getOrElse { zapis("Příprava se nespustila: ${it.message}"); pripravaChyba = true; obnovDomu(); return }
        priprava = p
        obnovDomu()
        thread(isDaemon = true) {
            p.inputStream.bufferedReader().forEachLine { if (it.isNotBlank()) zapis(it) }
            val kod = p.waitFor()
            val chyba = kod != 0 || !Nastroje.pripraveno(nast.jazyk)
            // Python je, ale úplný model ne: stažení modelu se nepovedlo (přerušené, neúplný balík)
            val model = chyba && Nastroje.python.exists() && Nastroje.model(nast.jazyk) == null
            if (model && pokus == 1) {
                zapis("Překladový model se nestáhl celý ($kod) – zkouší se znovu.")
                SwingUtilities.invokeLater { pripravit(2) }
                return@thread
            }
            pripravaChyba = chyba
            modelNestazen = model
            zapis(when {
                model -> "PŘEKLADOVÝ MODEL SE NESTÁHL: jazyk ${nast.jazyk}, $pokus pokusy, kód $kod" +
                    (ModelArgos.balik(Nastroje.slozkaModelu(nast.jazyk))?.let { " · chybí ${ModelArgos.chybi(it).joinToString()}" } ?: "")
                chyba -> "Příprava skončila chybou ($kod)."
                else -> "Příprava hotová."
            })
            SwingUtilities.invokeLater { obnovDomu() }
        }
    }

    // ---- Titulky ----

    private fun titulky(): JComponent {
        fun zmenaVzhledu() { novyVzhled(); radky.forEach { it.obnov() } }
        val hra = Karta()
        val profily = GameProfiles.ALL
        // co se překládá navíc k titulkům: každý text hry má vlastní přepínač (jako na Androidu od 0.97.59, dřív jedna
        // volba „Rozsah čtení“); řádek se ukáže jen u her, jejichž profil ten text zná
        val anoNe = listOf("Zapnuto", "Vypnuto")
        val rPokyny = volba("Pokyny pod titulky", anoNe, { if (nast.pokyny) 0 else 1 }) { nast.pokyny = it == 0; zmenaVzhledu() }
        val rUkol = volba("Úkol pod titulky", anoNe, { if (nast.ukol) 0 else 1 }) { nast.ukol = it == 0; restart() }
        val rMenu = volba("Překlad menu hry", anoNe, { if (nast.menuHry) 0 else 1 }) { nast.menuHry = it == 0; restart() }
        val rTipy = volba("Tipy hry", anoNe, { if (nast.tipy) 0 else 1 }) { nast.tipy = it == 0; restart() }
        val rPredmety = volba("Pokyny u předmětů", anoNe, { if (nast.predmety) 0 else 1 }) { nast.predmety = it == 0; restart() }
        val rRoh = volba("Menu vpravo dole", listOf("Vypnuto", "Nad seznamem", "Přes text"), { nast.roh }) { nast.roh = it; restart() }
        val rTelefon = volba("Překlad telefonu ve hře", anoNe, { if (nast.telefon) 0 else 1 }) { nast.telefon = it == 0; restart() }
        // rada, jak hru nastavit, aby se titulky četly: pozadí titulků) – texty z aplikace pro Android
        val rRada = Radek("", { GameProfiles.of(nast.hra).hint?.let { I18n.t(TextyPc.lang, it + "_val") } ?: "" }) { _ ->
            GameProfiles.of(nast.hra).hint?.let { h ->
                javax.swing.JOptionPane.showMessageDialog(okno, I18n.t(TextyPc.lang, h + "_desc"), I18n.t(TextyPc.lang, h),
                    javax.swing.JOptionPane.PLAIN_MESSAGE)
            }
        }
        fun podleHry() {
            val g = GameProfiles.of(nast.hra)
            rRada.isVisible = g.hint != null
            g.hint?.let { h -> rRada.nazev = I18n.t(TextyPc.lang, h); rRada.obnov() }
            rPokyny.isVisible = g.prompts
            rUkol.isVisible = g.prompts
            rMenu.isVisible = g.menuSpec != null
            rTipy.isVisible = g.cornerSpec != null
            rTelefon.isVisible = g.cornerSpec != null
            rRoh.isVisible = g.cornerSpec != null
            rPredmety.isVisible = g.cornerSpec != null
            hra.revalidate(); hra.repaint()
        }
        hra.add(volba("Hra", profily.map { nazevHry(it.id) }, { profily.indexOfFirst { p -> p.id == nast.hra }.coerceAtLeast(0) }) {
            nast.hra = profily[it].id; podleHry(); restart()
        })
        hra.add(rRada)
        hra.add(rPokyny)
        hra.add(rMenu)
        hra.add(rTipy)
        hra.add(rTelefon)
        hra.add(rRoh)
        hra.add(rPredmety)
        hra.add(rUkol)
        podleHry()
        val karta = Karta()
        karta.add(volba("Velikost písma", listOf("Podle titulků") + Nastaveni.PISMA.map { "$it" },
            { if (nast.pismo == 0) 0 else Nastaveni.PISMA.indexOf(nast.pismo) + 1 }) {
            nast.pismo = if (it == 0) 0 else Nastaveni.PISMA[it - 1]; zmenaVzhledu()
        })
        karta.add(volba("Barva textu", Nastaveni.BARVY.map { it.first }, { nast.barva }) { nast.barva = it; zmenaVzhledu() })
        // velikost originálu jen se zapnutým originálem (jako na Androidu)
        val rOrigVel = volba("Velikost originálu", listOf("Automaticky") + Nastaveni.PISMA.map { "$it" },
            { if (nast.origPismo == 0) 0 else Nastaveni.PISMA.indexOf(nast.origPismo) + 1 }) {
            nast.origPismo = if (it == 0) 0 else Nastaveni.PISMA[it - 1]; zmenaVzhledu()
        }.also { it.isVisible = nast.original; karta.add(it) }
        karta.add(volba("Barevná jména", listOf("Ano", "Ne"), { if (nast.jmena) 0 else 1 }) { nast.jmena = it == 0; zmenaVzhledu() })
        karta.add(volba("Tučné písmo", listOf("Ano", "Ne"), { if (nast.tucne) 0 else 1 }) { nast.tucne = it == 0; zmenaVzhledu() })
        karta.add(volba("Neprůhlednost pozadí", Nastaveni.POZADI.map { "$it %" },
            { Nastaveni.POZADI.indexOf(nast.pozadi).coerceAtLeast(0) }) { nast.pozadi = Nastaveni.POZADI[it]; zmenaVzhledu() })
        karta.add(volba("Okraj pruhu", (0..3).map { "$it" }, { nast.okraj }) { nast.okraj = it; zmenaVzhledu() })
        karta.add(volba("Poloha", Poloha.values().map { it.nazev }, { nast.poloha.ordinal }) { nast.poloha = Poloha.values()[it]; zmenaVzhledu() })
        karta.add(volba("Originál pod překladem", listOf("Ne", "Ano"), { if (nast.original) 1 else 0 }) { nast.original = it == 1; rOrigVel.isVisible = nast.original; karta.revalidate(); zmenaVzhledu() })
        karta.add(volba("Nejkratší doba titulku", Nastaveni.MIN_DOBY.map { if (it == 0) "Vypnuto" else (if (it % 1000 == 0) "${it / 1000} s" else "${it / 1000},5 s") },
            { Nastaveni.MIN_DOBY.indexOf(nast.minDoba).coerceAtLeast(0) }) { nast.minDoba = Nastaveni.MIN_DOBY[it] })
        karta.add(volba("Nechat déle", Nastaveni.NECHAT_DELE.map { if (it == 0) "Ne" else if (it % 1000 == 0) "+${it / 1000} s" else "+${it / 1000},${it % 1000 / 100} s" },
            { Nastaveni.NECHAT_DELE.indexOf(nast.nechatDele).coerceAtLeast(0) }) { nast.nechatDele = Nastaveni.NECHAT_DELE[it] })
        karta.add(Radek("Zkušební pruh", { "" }) { zkusebniPruh() }.also { radky += it })
        karta.add(Radek("Obnovit výchozí vzhled", { "" }) { nast.obnovVzhled(); zmenaVzhledu() }.also { radky += it })
        return stranka(
            popisek("Hra", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), hra,
            Box.createVerticalStrut(20),
            popisek("Pruh s překladem", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), karta,
        )
    }

    private fun nazevHry(id: String) = GameProfiles.of(id).let { if (it.id == "all") "Univerzální" else it.title }

    /** Vzhled změněný ovladačem TV (OK při hře) – uloží se jako z okna PC (`TvLookPrefs.apply` na Androidu). */
    private fun zmenaZTv(ch: TvSettings.Change) = SwingUtilities.invokeLater {
        when (ch) {
            is TvSettings.Change.Opacity -> nast.pozadi = ch.percent
            is TvSettings.Change.TextSize -> nast.pismo = ch.sp
            is TvSettings.Change.Position -> nast.poloha = Poloha.zTv(ch.position)
            is TvSettings.Change.Original -> nast.original = ch.show
            is TvSettings.Change.Pad -> nast.okraj = ch.pad
            is TvSettings.Change.TextColor -> nast.barva = ch.index
            is TvSettings.Change.Names -> nast.jmena = ch.colored
            is TvSettings.Change.OrigSize -> nast.origPismo = if (ch.sp == 0 || ch.sp in Nastaveni.PISMA) ch.sp else 0
        }
        novyVzhled()
        radky.forEach { it.obnov() }
    }

    /** Stav pro TV vlevo nahoře – stejné body jako Domů (konzole, překlad, hra). */
    private fun stavProTv(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        // první řádek jako telefon (tvs_dev_phone · tvs_run / tvs_off): běží překlad na PC?
        val prekladBezi = vlakno?.isAlive == true
        out += (if (prekladBezi) "ok" else "pozor") to Os.text("PC · ") + I18n.t(TextyPc.lang, if (prekladBezi) "tvs_run" else "tvs_off")
        val st = stav
        if (zpomaleni.sample(System.currentTimeMillis(), st.snimky, prekladBezi && st.faze == Stav.Faze.BEZI && ctecka?.pauza != true, okno.isActive))
            out += "pozor" to Os.text("PC · ") + I18n.t(TextyPc.lang, "tvs_slow")
        if (nast.ctecka) vybranaKonzole()?.let { k ->
            val t = cteckaTv
            out += when (t?.faze) {
                CteckaTv.Faze.BEZI -> if (chiakiMinim) "pozor" to "chiaki-ng · minimalizované" else "ok" to "${k.jmeno} · připojeno"
                CteckaTv.Faze.KLID -> "pozor" to "${k.jmeno} · v klidovém režimu"
                CteckaTv.Faze.NENALEZENA -> "pozor" to "${k.jmeno} · nenalezena"
                CteckaTv.Faze.CHYBA -> "pozor" to "${k.jmeno} · spojení selhalo"
                CteckaTv.Faze.PRIPOJOVANI -> "info" to "${k.jmeno} · připojování"
                else -> "info" to "${k.jmeno} · hledání"
            }
        } else if (nast.zdroj == "chiaki") vybranaKonzole()?.let { k ->
            out += (if (chiaki?.isAlive == true) "ok" to "${k.jmeno} · hraje se" else "info" to "${k.jmeno} · spárováno")
        }
        val s = stav
        out += when {
            deeplZapnuty() && s.deeplChyba == Deepl.Problem.BAD_KEY -> "pozor" to "DeepL · neplatný klíč"
            deeplZapnuty() && s.deeplChyba == Deepl.Problem.QUOTA -> "pozor" to "DeepL · vyčerpaný limit · offline"
            deeplZapnuty() -> "ok" to "${jazyk().label} · DeepL online + offline"
            else -> "ok" to "${jazyk().label} · offline"
        }
        if (nast.hra != "all") out += "ok" to nazevHry(nast.hra) + if (nast.hraAuto != null) " · " + I18n.t(TextyPc.lang, "gp_auto") else ""
        return out
    }

    private fun volba(nazev: String, moznosti: List<String>, aktualni: () -> Int, nastav: (Int) -> Unit): Radek =
        Radek(nazev, { moznosti.getOrElse(aktualni()) { "" } }) { r ->
            vyber(r, moznosti, aktualni()) { nastav(it); r.obnov(); obnovDomu() }
        }.also { radky += it }

    // ---- Nastavení ----

    private fun nastaveni(): JComponent {
        val pole = JTextField(nast.okno).apply {
            font = pismo(16); background = B.CARD2; foreground = B.TEXT; caretColor = B.TEXT
            border = EmptyBorder(9, 12, 9, 12); columns = 18
            maximumSize = Dimension(320, preferredSize.height)
        }
        // název okna se uloží chvilku po psaní (ne po každém písmenu restart čtení)
        val ulozit = Timer(900) {
            val t = pole.text.trim()
            if (t.isNotEmpty() && t != nast.okno) { nast.okno = t; if (chiaki?.isAlive != true) hra = OknoHry(t); restart() }
        }.apply { isRepeats = false }
        pole.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent) = ulozit.restart()
            override fun removeUpdate(e: DocumentEvent) = ulozit.restart()
            override fun changedUpdate(e: DocumentEvent) = ulozit.restart()
        })
        poleOkna = pole
        val oknoRadek = JPanel().apply {
            isOpaque = false
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            alignmentX = Component.LEFT_ALIGNMENT
            border = EmptyBorder(8, 12, 8, 12)
            add(popisek("Okno hry", 16)); add(Box.createHorizontalGlue()); add(pole); add(Box.createHorizontalStrut(10))
            add(Tlacitko("Vybrat") { vyberOkno(this) })
        }
        val pouziti = Karta().apply {
            add(volba("Použití", Nastaveni.POUZITI.map { it.second },
                { Nastaveni.POUZITI.indexOfFirst { z -> z.first == nast.pouziti }.coerceAtLeast(0) }) { zmenPouziti(it) })
            // obě použití; popis v dialogu při zapnutí (jako confirmOn na Androidu)
            // čtečka pro TV bez chiaki-ng (zkušební, výchozí vypnuto): spojení s PS5 přímo z ReCaptionu jako telefon
            add(volba("Spojení s PS5", listOf("chiaki-ng", "Vestavěné (pokus)"), { if (nast.vestavene) 1 else 0 }) {
                val nove = it == 1
                if (nove && RemotePlay.soubor() == null) {
                    javax.swing.JOptionPane.showMessageDialog(okno, "Tento balíček vestavěné spojení nemá.", "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
                    return@volba
                }
                if (cteckaBezi()) zastavit()
                nast.vestavene = nove
                if (nove) javax.swing.JOptionPane.showMessageDialog(okno, Os.text(
                    "<html><b>Vestavěné spojení s PS5</b> (zkušební)<br><br>" +
                        "ReCaption se k PS5 připojí sám, bez programu chiaki-ng. Spárování zůstává stejné.<br><br>" +
                        "Čtečka pro TV: jako telefon – obraz se na PC neukazuje, jen se z něj čtou titulky.<br>" +
                        "Hraji na PC: hra v okně ReCaptionu se zvukem, ovladač Xbox (XInput).<br>" +
                        "F11 nebo dvojklik = celá obrazovka · Back = touchpad (mapa) · Back + Start = tlačítko PS.</html>").let { cs -> TextyPc.dlg(cs, Os.text(
                    "<html><b>Built-in PS5 connection</b> (experimental)<br><br>ReCaption connects to the PS5 by itself, without chiaki-ng. " +
                        "Pairing stays the same.<br><br>TV reader: like a phone – the picture is not shown on the PC, subtitles are only read from it.<br>" +
                        "Playing on PC: the game in a ReCaption window with sound; Xbox controller, DualSense or DualShock 4.<br>" +
                        "F11 or double-click = full screen · Back = touchpad (map) · Back + Start = PS button.</html>")) }.let { MacTexty.vestavene(it) }, "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
                obnovDomu()
            })
            // hlasitost zvuku z PS5 – jen hraní na PC s vestavěným spojením (čtečka zvuk nepouští)
            add(volba("Hlasitost hry", listOf(0, 25, 50, 75, 100).map { if (it == 0) "Ztlumeno" else "$it %" },
                { listOf(0, 25, 50, 75, 100).indexOf(nast.hlasitost).let { if (it < 0) 4 else it } }) {
                nast.hlasitost = listOf(0, 25, 50, 75, 100)[it]; hraSpoj?.hlasitost = nast.hlasitost
            }.also { jenPc += it })
            add(volba("Probouzet PlayStation", listOf("Ne", "Ano"), { if (nast.probouzet) 1 else 0 }) {
                nast.probouzet = it == 1
                if (nast.probouzet) javax.swing.JOptionPane.showMessageDialog(okno, TextyPc.dlg("<html><b>Probouzet PlayStation</b><br><br>" +
                    "Čtečka PS5 z klidového režimu probudí sama. PS5 se pak zapne na účtu pro ReCaption –<br>" +
                    "pro hraní je potřeba přepnout na herní účet. Bez volby se čeká na zapnutí ovladačem.</html>",
                    "<html><b>Wake the PlayStation</b><br><br>The reader wakes the PS5 from rest mode by itself. The PS5 then turns on with the " +
                    "account for ReCaption –<br>switch to the gaming account to play. Without this option it waits for the controller.</html>"), "ReCaption",
                    javax.swing.JOptionPane.PLAIN_MESSAGE)
            }.also { jenCtecka += it })
            add(volba(Os.text("Nezhasínat PC při překladu"), listOf("Ne", "Ano"), { if (nast.nezhasinat) 1 else 0 }) {
                nast.nezhasinat = it == 1
                if (nast.nezhasinat) javax.swing.JOptionPane.showMessageDialog(okno, Os.text(
                    "<html><b>Nezhasínat PC při překladu</b><br><br>" +
                        "Dokud běží překlad, PC neusne a displej nezhasne ani se nezamkne.<br>" +
                        "Jinak se čtení okna chiaki-ng zastaví nebo zpomalí.<br>" +
                        "Po zastavení překladu nebo zavření ReCaptionu platí zase nastavení systému.</html>").let { cs -> TextyPc.dlg(cs, Os.text(
                    "<html><b>Keep PC awake while translating</b><br><br>While translating, the PC does not sleep and the screen does not turn off or lock.<br>" +
                        "Otherwise reading the chiaki-ng window stops or slows down.<br>" +
                        "After stopping or closing ReCaption the system settings apply again.</html>")) },
                    "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
                hlidejSpanek()
            })
        }
        val zdroj = Karta().apply {
            add(volba("Hra běží v", Nastaveni.ZDROJE.map { it.second },
                { Nastaveni.ZDROJE.indexOfFirst { z -> z.first == nast.zdroj }.coerceAtLeast(0) }) {
                if (vlakno?.isAlive == true || chiaki?.isAlive == true) zastavit()
                nast.zdroj = Nastaveni.ZDROJE[it].first
                if (nast.zdroj == "chiaki") hledatPs5() else hra = OknoHry(nast.okno)
            }.also { jenPc += it })
            add(Radek("Konzole", { vybranaKonzole()?.jmeno ?: "nespárováno" }) { r ->
                val jmena = konzoleSeznam.map { it.jmeno }
                if (jmena.isEmpty()) sparovat()
                else vyber(r, jmena, jmena.indexOf(vybranaKonzole()?.jmeno)) {
                    if (nast.ctecka) nast.konzoleCtecka = jmena[it] else nast.konzole = jmena[it]
                    ps5 = null; hledatPs5(); r.obnov()
                }
            }.also { radky += it })
            add(Radek("Spárovat PS5", { "" }) { sparovat() }.also { radky += it })
            add(Radek("chiaki-ng", { if (stahovani != null) "stahování" else if (Chiaki.exe() != null) "připraveno" else "chybí" }) {
                if (Chiaki.exe() == null) stahnoutChiaki() else Chiaki.exe()?.parentFile?.let { runCatching { java.awt.Desktop.getDesktop().open(it) } }
            }.also { radky += it })
            add(oknoRadek.also { jenPc += it })
        }
        jenPc.forEach { it.isVisible = !nast.ctecka }
        jenCtecka.forEach { it.isVisible = nast.ctecka }
        val preklad = Karta().apply {
            // jen jazyky s texty aplikace: offline modely Argos (priprava.ps1/.sh) pro jazyky jen pro překlad
            // (Lang.ui = false) zatím nikdo neověřil – chorvatštinu, srbštinu ani makedonštinu Argos nejspíš nemá
            val jazyky = Lang.targets.filter { it.ui }
            add(volba("Jazyk překladu", jazyky.map { it.label }, { jazyky.indexOf(jazyk()).coerceAtLeast(0) }) {
                nast.jazyk = jazyky[it].code; pripravaChyba = false; modelNestazen = false; restart()
            })
            // čtečka pro TV posílá jen do TV (uložená volba pro hraní na PC se nemění)
            add(Radek("Výstup", {
                if (nast.ctecka) "TV LG / Samsung"
                else Nastaveni.VYSTUPY.firstOrNull { v -> v.first == nast.vystup }?.second ?: Os.text("Pruh na PC")
            }) { r ->
                if (!nast.ctecka) vyber(r, Nastaveni.VYSTUPY.map { it.second },
                    Nastaveni.VYSTUPY.indexOfFirst { v -> v.first == nast.vystup }.coerceAtLeast(0)) {
                    nast.vystup = Nastaveni.VYSTUPY[it].first; r.obnov(); obnovDomu(); restart()
                }
            }.also { radky += it })
            add(volba("Oblast čtení", listOf("Spodní třetina", "Spodní polovina"), { if (nast.oblast == "polovina") 1 else 0 }) {
                nast.oblast = if (it == 1) "polovina" else "tretina"; novyVzhled(); restart()
            })
            add(volba("Rychlejší čtení", listOf("Ano", "Ne"), { if (nast.rychle) 0 else 1 }) {
                nast.rychle = it == 0
                if (nast.rychle) javax.swing.JOptionPane.showMessageDialog(okno, TextyPc.dlg("<html><b>Rychlejší čtení</b><br><br>" +
                    "Čte se jen pás s textem místo celé spodní třetiny obrazu – čtení je rychlejší,<br>" +
                    "ale může být chybovější a u delších řádků občas vynechá překlad.</html>", "<html><b>Faster reading</b><br><br>" +
                    "Only the band with text is read instead of the whole bottom third – reading is faster,<br>" +
                    "but it can make more mistakes and with longer lines sometimes skip a translation.</html>"), "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
                restart()
            })
            add(Radek("Vlastní slovník", { Glossary.parseUser(nast.slovnik(nast.jazyk)).size.let { if (it == 0) "prázdný" else "$it" } }) { r ->
                vlastniSlovnikDialog(); r.obnov()
            }.also { radky += it })
            add(Radek("Příprava", { if (Nastroje.pripraveno(nast.jazyk)) "hotová" else "chybí" }) { pripravit() }.also { radky += it })
            // statistika jako na telefonu (texty přímo z aplikace pro Android, všechny jazyky)
            fun ti(k: String) = cz.recaption.core.I18n.t(TextyPc.lang, k)
            add(Radek(ti("t_lines"), { nast.statPreklady.toString() }) { }.also { radky += it })
            add(Radek(ti("t_hits"), { nast.statPamet.toString() }) { }.also { radky += it })
            add(Radek(ti("t_reset_stats"), { "↺" }) { nast.vynulujStatistiku(); radky.forEach { it.obnov() } }.also { radky += it })
            add(Radek(ti("t_clear_memory"), { "↺" }) { smazPametPrekladu() }.also { radky += it })
        }
        val deeplKarta = Karta().apply {
            add(volba("DeepL online", listOf("Ne", "Ano"), { if (nast.deepl) 1 else 0 }) {
                nast.deepl = it == 1
                if (nast.deepl && !DeeplPc.ma()) zadatKlic() else restart()
            })
            add(Radek("Klíč DeepL", { popisKlice() }) { zadatKlic() }.also { radky += it })
            add(Radek("Klíč na webu DeepL", { "" }) {
                runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(Deepl.KEYS_URL)) }
            }.also { radky += it })
        }
        val zaznamOtevreny = booleanArrayOf(false)
        val zaznamPosuv = JScrollPane(zaznam).apply {
            border = null; preferredSize = Dimension(600, 260); maximumSize = Dimension(Int.MAX_VALUE, 260)
            alignmentX = Component.LEFT_ALIGNMENT; isVisible = false
        }
        val zaznamKarta = Karta()
        zaznamKarta.add(Radek("Záznam", { if (zaznamOtevreny[0]) "▲" else "▼" }) { r ->
            zaznamOtevreny[0] = !zaznamOtevreny[0]; zaznamPosuv.isVisible = zaznamOtevreny[0]; r.obnov(); zaznamKarta.revalidate()
        })
        zaznamKarta.add(zaznamPosuv)
        zaznamKarta.add(volba("Záznam hry do složky", listOf("Ne", "Ano"), { if (nast.zaznamHry) 1 else 0 }) {
            nast.zaznamHry = it == 1; restart()
        })
        // vestavěné spojení s PS5 bez chiaki-ng (pokus, krok 1 – jen spojení, obraz zatím ne)
        zaznamKarta.add(Radek("Vestavěné spojení s PS5", { rpPopis() }) { rpPrepni() }.also { rpRadek = it; radky += it })
        zaznamKarta.add(Radek("Složka záznamů", { "" }) {
            val f = Nastroje.zaznamy().apply { mkdirs() }
            runCatching { java.awt.Desktop.getDesktop().open(f) }
        }.also { radky += it })
        // AGPL-3.0 §5d (od 1.4): licence, bez záruky, kde je zdrojový kód – stejný text jako v aplikaci pro Android
        val oAplikaci = Karta().apply {
            add(Radek("Průvodce nastavením", { "" }) { otevriPruvodce() }.also { radky += it })
            // jako „Nová verze“ na telefonu: nová = stáhnout, jinak zjistit hned
            add(Radek("Verze", { novaVerze?.let { "${VerzePc.NAZEV} · nová ${it.second}" } ?: VerzePc.NAZEV }) { r ->
                if (novaVerze != null) runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(VerzePc.STAHNOUT)) }
                else thread(isDaemon = true) {
                    val n = VerzePc.novejsi()
                    SwingUtilities.invokeLater {
                        if (n != null) { novaVerze = n; r.obnov(); obnovDomu() }
                        else javax.swing.JOptionPane.showMessageDialog(okno, TextyPc.dlg("ReCaption ${VerzePc.NAZEV} · novější verze se nenašla.", "ReCaption ${VerzePc.NAZEV} · no newer version found."),
                            "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
                    }
                }
            }.also { radky += it })
            // jazyk okna (zatím čeština, slovenština, angličtina – ostatní jazyky aplikace mají angličtinu); po novém spuštění
            add(volba("Jazyk aplikace", Nastaveni.JAZYKY_OKNA.map { it.second }, { Nastaveni.JAZYKY_OKNA.indexOfFirst { j -> j.first == nast.jazykAplikace }.coerceAtLeast(0) }) {
                val novy = Nastaveni.JAZYKY_OKNA[it].first
                if (novy != nast.jazykAplikace) {
                    nast.jazykAplikace = novy
                    javax.swing.JOptionPane.showMessageDialog(okno, if (novy == "cs") "Projeví se po novém spuštění ReCaptionu." else if (novy == "sk")
                        "Prejaví sa po novom spustení ReCaptionu." else "Takes effect after restarting ReCaption.", "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
                }
            })
            add(Radek(I18n.t(TextyPc.lang, "snd_btn"), { "" }) { poslatVyvojari() }.also { radky += it })
            // odpovědi vývojáře na odeslaná hlášení (i přečtené) – jen když nějaká je
            add(Radek(I18n.t(TextyPc.lang, "dr_list"), { odpovedi().size.toString() }) { r ->
                val seznam = odpovedi()
                vyber(r, OdpovediPc.popisky(seznam), -1) { i -> seznam.getOrNull(i)?.let { ukazOdpoved(it) } }
            }.also { radky += it; odpovediRadek = it; it.isVisible = odpovedi().isNotEmpty() })
            add(Radek(I18n.t(TextyPc.lang, "ln_row"), { if (nast.sber) "zapnuto" else "vypnuto" }) { r -> sberDialog(r) }.also { radky += it })
            add(volba(I18n.t(TextyPc.lang, "asend_row"), listOf("Ano", "Ne"), { if (nast.autoHlaseni) 0 else 1 }) { nast.autoHlaseni = it == 0 })
            add(Radek(I18n.t(TextyPc.lang, "lic_row"), { "" }) { licence() }.also { radky += it })
        }
        return stranka(
            popisek("Použití", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), pouziti,
            Box.createVerticalStrut(20),
            popisek("Hra", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), zdroj,
            Box.createVerticalStrut(20),
            popisek("Překlad", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), preklad,
            Box.createVerticalStrut(20),
            popisek("DeepL", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), deeplKarta,
            Box.createVerticalStrut(20),
            popisek("Ladění", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), zaznamKarta,
            Box.createVerticalStrut(20),
            popisek("O aplikaci", 15, B.MUTED, true).vlevo(), Box.createVerticalStrut(8), oAplikaci,
        )
    }

    /** Poslat vývojáři: hlášení se stavem Domů, nastavením a záznamem (`HlaseniPc`, stejná schránka jako Android). */
    private fun poslatVyvojari(predvyplnit: String? = null) { HlaseniPc.otevri(okno, nast, ::obsahHlaseni, predvyplnit) }

    private fun odpovedi(): List<cz.recaption.core.DevReplies.Reply> = odpovediCache ?: OdpovediPc.vse(nast).also { odpovediCache = it }

    /** Po změně odpovědí (nová ze serveru, přečtená): Domů a řádek v Nastavení. */
    private fun obnovOdpovedi() {
        odpovediCache = null
        odpovediRadek?.let { it.isVisible = odpovedi().isNotEmpty(); it.obnov(); it.parent?.revalidate() }
        obnovDomu()
    }

    /** Okno s odpovědí vývojáře (Odpovědět = Poslat vývojáři s „Re: KÓD“). */
    private fun ukazOdpoved(r: cz.recaption.core.DevReplies.Reply) {
        OdpovediPc.ukaz(okno, nast, r, odpovedet = { poslatVyvojari(it) }, potom = { obnovOdpovedi() })
    }

    /** Dotaz na odpovědi vývojáře: rozhoduje DevReplies.shouldAsk (jen s kódy, nejvýš 1× za 30 min). */
    private fun zjistitOdpovedi() {
        OdpovediPc.moznaZjisti(nast) { SwingUtilities.invokeLater { obnovOdpovedi() } }
    }

    /** Obsah hlášení (ruční i automatické): stav Domů, nastavení, záznam. Volat z vlákna okna nebo jen číst texty. */
    private fun obsahHlaseni(): HlaseniPc.Obsah {
        run {
            val domuRadky = listOf(rPouziti, rPovoleni, rOkno, rPs5, rPreklad, rHra, rVystup, rCteni, rTitulek)
                .filter { it.isVisible }.map { "· " + it.obsah }
            val text = HlaseniPc.text(listOf("stav: " + velkyStav.text) + domuRadky, nast.vypis(), zaznam.text)
            val tajne = listOfNotNull(nast.ucetId, nast.ucetCteckaId, DeeplPc.klic(), nast.kodUctu).filter { it.isNotBlank() }
            val doTv = nast.ctecka || nast.vystup != "pc"
            val obsah = HlaseniPc.Obsah(text, tajne, nast.hra.takeIf { it != "all" },
                if (doTv) "tv" else null, nast.tvNazev.takeIf { doTv && it.isNotBlank() })
            return obsah
        }
    }

    // ---- odhad hry z jmen v titulcích (jako GameGuess na Androidu: jistá hra se zapne sama, jinak nabídka) ----

    private var odhad = cz.recaption.core.GameGuess()
    @Volatile private var odhadHry: cz.recaption.core.GameProfile? = null

    /** Z vlákna čtení: anglický titulek → odhad hry (jen s univerzálním profilem a odhad, který hráč neodmítl). */
    private fun odhadZTitulku(text: String) {
        val (g0, jista) = synchronized(this) { odhad.onText(text); odhad.guess() to odhad.sure() }
        // jistě rozpoznaná hra se zapne sama (šetří DeepL) – jen bez vlastní volby hráče a ne odmítnutá (Nastaveni.smiAutoHru)
        if (jista != null && nast.smiAutoHru(jista.id)) {
            nast.autoHra(jista.id); zapis("GAME|auto ${jista.id}")
            synchronized(this) { odhad = cz.recaption.core.GameGuess() }
            odhadHry = null
            SwingUtilities.invokeLater { radky.forEach { it.obnov() }; restart() }
            return
        }
        if (nast.hra != "all") return
        val g = g0 ?: return
        if (g.id == nast.odhadNe || g.id == odhadHry?.id) return
        odhadHry = g
        zapis("GAME|guess ${g.id}")
        SwingUtilities.invokeLater { obnovDomu() }
    }

    private fun nabidniOdhad(g: cz.recaption.core.GameProfile) {
        val volby = arrayOf(I18n.t(TextyPc.lang, "gp_switch"), I18n.t(TextyPc.lang, "gp_keep"))
        val i = javax.swing.JOptionPane.showOptionDialog(okno, "<html><body style='width:380px'>" +
            I18n.t(TextyPc.lang, "gp_guess_desc").replace("%s", g.title) + "</body></html>", g.title + "?",
            javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, volby, volby[0])
        if (i == 0) { nast.hra = g.id; restart() } else if (i == 1) nast.odhadNe = g.id
        odhadHry = null
        odhad = cz.recaption.core.GameGuess()
        radky.forEach { it.obnov() }
        obnovDomu()
    }

    private var cteniOkno: CteniOkno? = null

    /** Okno Titulky ke čtení (jedno; podruhé jen do popředí). */
    private fun titulkyKeCteni() {
        cteniOkno?.takeIf { it.otevrene }?.let { it.doPopredi(); return }
        cteniOkno = CteniOkno { nast.original }
    }

    /**
     * Vlastní slovník (jako na Androidu): jeden výraz na řádek „anglicky = překlad“ pro jazyk překladu. Má přednost i před
     * jmény a pojmy z profilu hry; celá věta se nahradí celá.
     */
    /** Smazat paměť překladů (jako na telefonu): stejné věty se pak přeloží znovu. Běžící čtení se rozjede znovu bez ní. */
    private fun smazPametPrekladu() {
        val ano = javax.swing.JOptionPane.showConfirmDialog(okno,
            TextyPc.dlg("Smazat paměť překladů? Stejné věty se pak přeloží znovu.", "Clear the translation memory? The same lines will then be translated again."),
            "ReCaption", javax.swing.JOptionPane.OK_CANCEL_OPTION) == javax.swing.JOptionPane.OK_OPTION
        if (!ano) return
        val smaz = { Nastroje.slozka.listFiles { f -> f.name.startsWith("pamet-") && f.name.endsWith(".txt") }?.forEach { it.delete() }; Unit }
        if (vlakno?.isAlive == true) restart(smaz) else smaz()
    }

    private fun vlastniSlovnikDialog() {
        val m = Glossary.parseUser(nast.slovnik(nast.jazyk))
        val pole = javax.swing.JTextArea(m.entries.joinToString("\n") { "${it.key} = ${it.value}" }, 14, 44).apply { font = pismo(15) }
        val r = javax.swing.JOptionPane.showConfirmDialog(okno, arrayOf<Any>(
            "Vlastní slovník · ${jazyk().label} – jeden výraz na řádek: anglicky = překlad", javax.swing.JScrollPane(pole)),
            "ReCaption", javax.swing.JOptionPane.OK_CANCEL_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE)
        if (r != javax.swing.JOptionPane.OK_OPTION) return
        val novy = LinkedHashMap<String, String>()
        pole.text.lines().forEach { l ->
            val i = l.indexOf('=')
            if (i > 0) { val k = l.substring(0, i).trim(); val v = l.substring(i + 1).trim(); if (k.isNotEmpty() && v.isNotEmpty()) novy[k] = v }
        }
        nast.slovnik(nast.jazyk, if (novy.isEmpty()) null else Glossary.serializeUser(novy))
        restart()
    }

    /** Sbírání textů ze hry: popis (`ln_help`), stav, Odeslat teď / Vypnout a smazat, nebo Zapnout. */
    private fun sberDialog(r: Radek) {
        val (n, p) = SberPc.souhrn()
        val text = "<html><body style='width:440px'>" + I18n.t(TextyPc.lang, "ln_help") + (if (nast.sber) "<br><br>" +
            I18n.t(TextyPc.lang, "ln_status").replace("%n", "$n").replace("%p", "$p") else "") + "</body></html>"
        val volby = if (nast.sber) arrayOf(I18n.t(TextyPc.lang, "ln_send"), I18n.t(TextyPc.lang, "ln_off"), "Zavřít") else arrayOf("Zapnout", "Zavřít")
        val i = javax.swing.JOptionPane.showOptionDialog(okno, text, I18n.t(TextyPc.lang, "ln_row"), javax.swing.JOptionPane.DEFAULT_OPTION,
            javax.swing.JOptionPane.PLAIN_MESSAGE, null, volby, volby.last())
        when {
            !nast.sber && i == 0 -> nast.sber = true
            nast.sber && i == 0 -> SberPc.odesliTed(nast) { e -> zapis(if (e == null) I18n.t(TextyPc.lang, "ln_sent") else "Texty ze hry: " + I18n.t(TextyPc.lang, e)) }
            nast.sber && i == 1 -> SberPc.vypni(nast)
        }
        r.obnov()
    }

    /** Licence a zdrojový kód (AGPL-3.0): text jako na Androidu (`lic_text`), tlačítka otevřou zdrojový kód a stránku licencí. */
    private fun licence() {
        val text = I18n.t(TextyPc.lang, "lic_text").replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>")
        val volby = arrayOf("Zdrojový kód", "Licence na webu", "Zavřít")
        val i = javax.swing.JOptionPane.showOptionDialog(okno,
            "<html><body style='width:460px'><b>" + I18n.t(TextyPc.lang, "lic_row") + "</b><br><br>" + text + "</body></html>",
            "ReCaption", javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE, null, volby, volby[2])
        val adresa = when (i) { 0 -> "https://github.com/ReCaptionAS/ReCaption"; 1 -> HelpLinks.LICENCE; else -> return }
        runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(adresa)) }
    }

    private var poleOkna: JTextField? = null

    /**
     * Použití: hraní na PC / čtečka pro TV. Spárování je pro každé zvlášť (čtečka má vlastní profil
     * chiaki-ng s účtem pro ReCaption), takže přepnutí nic nemaže; popis čtečky v dialogu při zapnutí.
     */
    private fun zmenPouziti(i: Int, dialog: Boolean = true) {
        val nove = Nastaveni.POUZITI[i].first
        if (nove == nast.pouziti) return
        if (vlakno?.isAlive == true || chiaki?.isAlive == true || krok != null || cteckaBezi()) zastavit()
        nast.pouziti = nove
        konzoleSeznam = emptyList()
        ps5 = null
        ps5Hledano = false
        cteckaTv = null
        jenPc.forEach { it.isVisible = !nast.ctecka }
        jenCtecka.forEach { it.isVisible = nast.ctecka }
        hledatPs5()
        radky.forEach { it.obnov() }
        obnovDomu()
        okno.contentPane.revalidate()
        if (nast.ctecka && dialog) javax.swing.JOptionPane.showMessageDialog(okno, Os.text(
            "<html><b>Čtečka pro TV LG / Samsung</b><br><br>" +
                "Hra jde z PS5 do TV a hraje se dál ${Parovani.ZELENA} herním účtem.<br>" +
                "PC se připojí přes Remote Play ${Parovani.MODRA} účtem pro ReCaption (druhý uživatel na PS5)<br>" +
                "a překlad pošle do aplikace ReCaption v TV.<br><br>" +
                "PS5 se pro čtečku páruje zvlášť tímto druhým účtem · spárování pro hraní na PC zůstává.<br>" +
                "PS5 se nebudí · připojení až po zapnutí ovladačem.<br>" +
                "Okno chiaki-ng smí být za jinými okny, ne minimalizované · zvuk z PC vypnutý.</html>").let { cs -> TextyPc.dlg(cs, Os.text(
            "<html><b>TV reader for LG / Samsung</b><br><br>The game goes from the PS5 to the TV and you keep playing on the " +
                "${Parovani.ZELENA} gaming account.<br>The PC connects via Remote Play with the ${Parovani.MODRA} account for ReCaption " +
                "(second user on the PS5)<br>and sends the translation to the ReCaption app on the TV.<br><br>" +
                "The PS5 is paired separately for the reader with this second account · pairing for playing on PC stays.<br>" +
                "The PS5 is not woken · it connects after you turn it on with the controller.</html>")) },
            "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
    }

    // ---- DeepL ----

    private fun deeplZapnuty() = nast.deepl && DeeplPc.ma() && Deepl.target(jazyk()) != null

    /** „1a2b…:fx · zbývá 950 000 znaků“ – klíč jen zkráceně. */
    private fun popisKlice(): String {
        val k = DeeplPc.klic() ?: return "chybí"
        val u = DeeplPc.vyuziti ?: return Deepl.masked(k)
        return Deepl.masked(k) + " · zbývá " + String.format("%,d", u.left).replace(',', ' ') + " znaků"
    }

    private fun zadatKlic() {
        val vlozeno = javax.swing.JOptionPane.showInputDialog(okno, "Klíč DeepL (prázdné = smazat)", "ReCaption",
            javax.swing.JOptionPane.PLAIN_MESSAGE) ?: run { radky.forEach { it.obnov() }; obnovDomu(); return }
        if (!DeeplPc.uloz(vlozeno)) {
            javax.swing.JOptionPane.showMessageDialog(okno, "Tohle klíč DeepL není.", "ReCaption", javax.swing.JOptionPane.PLAIN_MESSAGE)
            return
        }
        if (DeeplPc.ma()) nast.deepl = true
        radky.forEach { it.obnov() }
        restart()
        thread(isDaemon = true) {
            val p = DeeplPc.over()
            zapis(when (p) {
                null -> "DeepL: klíč ověřen."
                Deepl.Problem.BAD_KEY -> "DeepL: klíč neplatí."
                Deepl.Problem.QUOTA -> "DeepL: vyčerpaný limit."
                Deepl.Problem.NETWORK -> "DeepL: bez spojení."
                else -> "DeepL: chyba ověření ($p)."
            })
            if (p != null) stav = stav.copy(deeplChyba = p)
            SwingUtilities.invokeLater { radky.forEach { it.obnov() }; obnovDomu() }
        }
    }

    /** Nabídka otevřených oken; z titulku se vezme krátké slovo, které vydrží i změnu titulku. */
    private fun vyberOkno(kde: Component) {
        val okna = otevrenaOkna().filter { it != okno.title }.take(20)
        if (okna.isEmpty()) return
        vyber(kde, okna, -1) { i ->
            val t = okna[i]
            val kratce = listOf("chiaki", "PS Remote Play", "Xbox").firstOrNull { t.contains(it, ignoreCase = true) } ?: t
            nast.okno = kratce
            nast.zdroj = "okno"
            hra = OknoHry(kratce)
            poleOkna?.text = kratce
            radky.forEach { it.obnov() }
            restart()
        }
    }

    private fun konec() {
        nezhasinat.uvolnit()
        ctecka?.zastav()
        chiaki?.destroy()
        cteckaTv?.zastav()
        rp?.zastav()
        priprava?.destroy()
        tv?.stop()
        SberPc.uloz()
        okno.isVisible = false
        thread {
            vlakno?.join(3000)
            cteckaVlakno?.join(2000)
            System.exit(0)
        }
    }
}

fun main() {
    Thread.setDefaultUncaughtExceptionHandler { t, e -> e.printStackTrace(); HlaseniPc.zapisPad(e, t.name) }
    // jazyk okna ještě před stavbou okna
    TextyPc.jazyk = Nastaveni().jazykAplikace
    // titulky ke čtení: soubor ve složce nástrojů (posledních 3000 replik), načte se na pozadí
    cz.recaption.core.ReadFeed.file = java.io.File(Nastroje.slozka, cz.recaption.core.ReadFeed.FILE)
    cz.recaption.core.ReadFeed.load()
    // příkazy z příkazové řádky i z hotové aplikace (ReCaption.app nemá vlastní java):
    // JAVA_TOOL_OPTIONS=-Drecaption.prikaz=--zkouska-mac,--nechat (slova dělí čárka nebo mezera) … viz Main.kt
    System.getProperty("recaption.prikaz")?.let { main(it.split(' ', ',').filter { c -> c.isNotEmpty() }.toTypedArray()); return }
    // seznam her (jména, postavy, menu) ze serveru – bez uloženého se na něj chvilku počká, ať je v nabídce her
    SeznamHer.priprav()
    // Okno aplikace se zvětšuje podle Windows (na handheldu bývá 150–200 %); pruh si polohu okna
    // hry ze skutečných bodů přepočítá sám (Pruh.obnov).
    System.setProperty("awt.useSystemAAFontSettings", "on")
    SwingUtilities.invokeLater {
        UIManager.put("PopupMenu.background", B.CARD2)
        UIManager.put("MenuItem.selectionBackground", B.FOCUS)
        UIManager.put("MenuItem.selectionForeground", B.ACCENT_FOCUS)
        UIManager.put("ScrollBar.thumb", B.CARD2)
        UIManager.put("ScrollBar.track", B.BG)
        UIManager.put("ScrollBar.width", 12)
        UIManager.put("ProgressBar.foreground", B.ACCENT)
        UIManager.put("ProgressBar.background", B.CARD2)
        UIManager.put("Button.disabledText", B.MUTED)
        UIManager.put("OptionPane.background", B.CARD)
        UIManager.put("Panel.background", B.CARD)
        UIManager.put("OptionPane.messageForeground", B.TEXT)
        UIManager.put("OptionPane.messageFont", Font(Os.PISMO, Font.PLAIN, 16))
        UIManager.put("TextField.background", B.CARD2)
        UIManager.put("TextField.foreground", B.TEXT)
        UIManager.put("TextField.caretForeground", B.TEXT)
        UIManager.put("Button.background", B.CARD2)
        UIManager.put("Button.foreground", B.TEXT)
        Aplikace()
    }
}
