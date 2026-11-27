package cz.recaption.pc

import cz.recaption.core.ReadFeed
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import javax.swing.JEditorPane
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.border.EmptyBorder

/**
 * Titulky ke čtení (jako `ReadFeedActivity` na telefonu, od 1.0.5): samostatné okno se všemi replikami v pořadí, jak šly
 * do pruhu / TV – jména tučně v barvách pruhu, nejnovější dole (samo dolů, když hráč neodroloval nahoru), originál menším
 * šedým jen s volbou Originál pod překladem. Data `core/ReadFeed.kt` (paměť + soubor `titulky-cteni.tsv` ve složce nástrojů,
 * plní ho čtení). Obnova jen při změně `ReadFeed.version`, nahoře „Starší titulky“ ze souboru.
 */
internal class CteniOkno(private val original: () -> Boolean) {
    private val okno = JFrame("ReCaption · titulky ke čtení").also { Ikona.nastav(it) }
    private val text = JEditorPane("text/html", "").apply {
        isEditable = false; background = B.BG; border = EmptyBorder(14, 18, 14, 18)
        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
        font = pismo(20); foreground = B.TEXT
    }
    private val posuv = JScrollPane(text).apply { border = null; verticalScrollBar.unitIncrement = 30 }
    private var verze = -1L
    private var starsi: List<ReadFeed.Entry> = emptyList()
    private val obnova = Timer(500) { obnov() }

    init {
        okno.defaultCloseOperation = JFrame.DISPOSE_ON_CLOSE
        okno.contentPane.background = B.BG
        okno.layout = BorderLayout()
        okno.add(JPanel(FlowLayout(FlowLayout.LEFT, 12, 8)).apply {
            background = B.SIDEBAR
            add(Tlacitko("▲ Starší titulky") {
                val prvni = (starsi + ReadFeed.all()).firstOrNull() ?: return@Tlacitko
                starsi = ReadFeed.older(prvni.id) + starsi
                verze = -1; obnov(dolu = false)
            })
        }, BorderLayout.NORTH)
        okno.add(posuv, BorderLayout.CENTER)
        okno.size = Dimension(720, 820)
        okno.setLocationByPlatform(true)
        okno.addWindowListener(object : java.awt.event.WindowAdapter() {
            override fun windowClosed(e: java.awt.event.WindowEvent) { obnova.stop() }
        })
        okno.isVisible = true
        obnov()
        obnova.start()
    }

    fun doPopredi() { okno.toFront(); okno.requestFocus() }
    val otevrene: Boolean get() = okno.isDisplayable

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    private fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)

    private fun obnov(dolu: Boolean = true) {
        if (ReadFeed.version == verze) return
        verze = ReadFeed.version
        val sb = posuv.verticalScrollBar
        val bylDole = sb.value + sb.visibleAmount >= sb.maximum - 40
        val orig = original()
        val html = StringBuilder("<html><body style='font-family:${Os.PISMO};font-size:16pt;color:#F2F2F2'>")
        for (e in starsi + ReadFeed.all()) {
            html.append("<p style='margin:0 0 14px 0'>")
            e.segments.forEachIndexed { i, s ->
                if (i > 0) html.append("<br>")
                s.speaker?.let { j -> html.append("<b style='color:${hex(e.colors[j] ?: 0xF2C14E)}'>${esc(j)}:</b> ") }
                html.append(esc(s.body))
            }
            if (orig && e.original.isNotBlank()) html.append("<br><span style='font-size:12pt;color:#9AA4AE'>${esc(e.original)}</span>")
            html.append("</p>")
        }
        html.append("</body></html>")
        text.text = html.toString()
        if (dolu && bylDole) SwingUtilities.invokeLater { sb.value = sb.maximum }
    }
}
