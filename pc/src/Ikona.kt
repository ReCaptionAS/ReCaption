package cz.recaption.pc

import java.awt.Color
import java.awt.Image
import java.awt.RenderingHints
import java.awt.Window
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage

/**
 * Ikona okna ReCaption (lišta okna, hlavní panel Windows, Dock na Macu při spuštění bez balíčku): stejný motiv
 * jako aplikace pro Android (`ic_logo.xml`) a v TV – žlutá dlaždice, tmavá bublina a v ní žlutý trojúhelník „přehrát“.
 * Soubory pro balíček (`ReCaption.ico`, `ReCaption.icns`) kreslí `pc/ikona.py` – při změně motivu upravit obojí.
 */
internal object Ikona {
    private val ZLUTA = Color(242, 193, 78)
    private val TMAVA = Color(20, 23, 29)

    val obrazky: List<Image> by lazy { listOf(16, 20, 24, 32, 40, 48, 64, 128, 256).map { nakresli(it) } }

    private fun nakresli(strana: Int): BufferedImage {
        val obr = BufferedImage(strana, strana, BufferedImage.TYPE_INT_ARGB)
        val g = obr.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val o = strana * 0.02
        val dl = strana - 2 * o
        g.color = ZLUTA
        g.fill(RoundRectangle2D.Double(o, o, dl, dl, dl * 0.4, dl * 0.4))
        val k = dl / 108.0   // souřadnice jako v ic_logo.xml (108 × 108)
        fun x(v: Double) = o + v * k
        g.color = TMAVA
        g.fill(RoundRectangle2D.Double(x(20.0), x(26.0), 68 * k, 46 * k, 20 * k, 20 * k))
        g.fill(Path2D.Double().apply { moveTo(x(50.0), x(71.0)); lineTo(x(36.0), x(84.0)); lineTo(x(36.0), x(71.0)); closePath() })
        g.color = ZLUTA
        g.fill(Path2D.Double().apply { moveTo(x(46.0), x(37.0)); lineTo(x(68.0), x(49.0)); lineTo(x(46.0), x(61.0)); closePath() })
        g.dispose()
        return obr
    }

    /** Ikonu dostane okno; na Macu i Dock (balíček .app má vlastní ReCaption.icns). */
    fun nastav(okno: Window) {
        runCatching { okno.iconImages = obrazky }
        if (Os.mac) runCatching {
            val t = java.awt.Taskbar.getTaskbar()
            if (t.isSupported(java.awt.Taskbar.Feature.ICON_IMAGE)) t.iconImage = obrazky.last()
        }
    }
}
