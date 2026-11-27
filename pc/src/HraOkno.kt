package cz.recaption.pc

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Structure
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.image.BufferedImage
import java.awt.image.DataBufferByte
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.concurrent.thread

/**
 * Hraní přímo na PC bez chiaki-ng (zkušební): okno s obrazem z PS5 ze sdílené paměti ([RemotePlay.Obraz] – tentýž obraz
 * čte i čtení titulků) a ovladač Xbox / kompatibilní přes XInput (Windows). F11 nebo dvojklik = celá obrazovka, Esc = z ní ven.
 * Titulek okna [TITULEK] hledá pruh s překladem ([OknoHry]) – musí zůstat jedinečný.
 */
internal class HraOkno(private val ovladac: (Ovladac.Stav) -> Unit, private val zavreno: () -> Unit,
                       /** Uložená poloha okna „x,y,š,v,cela“ (prázdné = výchozí) a uložení při zavření. */
                       private val poloha: String = "", private val ulozPolohu: (String) -> Unit = {}) {
    companion object { const val TITULEK = "ReCaption · hra na PC" }

    private val okno = JFrame(TITULEK).also { Ikona.nastav(it) }
    @Volatile private var obraz: BufferedImage? = null
    private var seq = -1L
    private val platno = object : JPanel() {
        override fun paintComponent(g: Graphics) {
            g.color = Color.BLACK
            g.fillRect(0, 0, width, height)
            val o = obraz ?: return
            // poměr stran 16 : 9, černé okraje
            val sk = minOf(width.toDouble() / o.width, height.toDouble() / o.height)
            val w = (o.width * sk).toInt(); val h = (o.height * sk).toInt()
            (g as Graphics2D).setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(o, (width - w) / 2, (height - h) / 2, w, h, null)
            kresleno = java.awt.Rectangle((width - w) / 2, (height - h) / 2, w, h)
        }
    }
    private val obnova = Timer(8) { nactiSnimek() }
    @Volatile private var bezi = true
    private var celaObrazovka = false
    private var predtim: java.awt.Rectangle? = null
    /** Kde v plátně leží obraz hry (bez černých okrajů) – podle toho se klade pruh s překladem. */
    @Volatile private var kresleno: java.awt.Rectangle? = null
    /** Stisknuté klávesy v okně hry (ovládání bez ovladače) – před init, čte je vlákno ovladače spuštěné v init. */
    private val stisknute: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    init {
        okno.defaultCloseOperation = JFrame.DISPOSE_ON_CLOSE
        okno.contentPane.add(platno)
        platno.preferredSize = Dimension(1280, 720)
        okno.pack()
        okno.setLocationRelativeTo(null)
        // minulá velikost a poloha (jen když je ještě na některé obrazovce)
        poloha.split(',').mapNotNull { it.toIntOrNull() }.takeIf { it.size >= 4 }?.let { p ->
            val r = java.awt.Rectangle(p[0], p[1], p[2], p[3])
            val vidi = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.intersects(r) }
            if (vidi && p[2] >= 320 && p[3] >= 180) okno.bounds = r
        }
        okno.addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent) = ulozit()
            override fun windowClosed(e: WindowEvent) { zastav(); zavreno() }
        })
        val klavesy = object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                // Mac: celá obrazovka ⌃⌘F (jako v ostatních aplikacích)
                if (Os.mac && e.keyCode == KeyEvent.VK_F && e.isMetaDown && e.isControlDown) { prepniCelou(); return }
                when (e.keyCode) {
                    KeyEvent.VK_F11 -> prepniCelou()
                    KeyEvent.VK_ESCAPE -> if (celaObrazovka) prepniCelou()
                    else -> stisknute += e.keyCode
                }
            }
            override fun keyReleased(e: KeyEvent) { stisknute -= e.keyCode }
        }
        okno.addWindowFocusListener(object : java.awt.event.WindowAdapter() {
            override fun windowLostFocus(e: WindowEvent) { stisknute.clear() }
        })
        okno.addKeyListener(klavesy)
        okno.focusTraversalKeysEnabled = false   // Tab = touchpad, ne přechod mezi prvky
        platno.addMouseListener(object : java.awt.event.MouseAdapter() {
            override fun mouseClicked(e: java.awt.event.MouseEvent) { if (e.clickCount == 2) prepniCelou() }
        })
        okno.isVisible = true
        if (poloha.endsWith(",1")) SwingUtilities.invokeLater { prepniCelou() }
        obnova.start()
        // ovladač ~250× za sekundu, do PS5 jen změna
        thread(isDaemon = true, name = "pc-ovladac") {
            var minule: Ovladac.Stav? = null
            while (bezi) {
                val s = Ovladac.slouc(Ovladac.cti(), klavesnice())
                if (s != null && s != minule) { minule = s; ovladac(s) }
                Thread.sleep(4)
            }
        }
    }

    /**
     * Klávesnice místo ovladače: WASD levá páčka, šipky = směrový kříž, IJKL pravá páčka, Enter / mezerník = ×, Backspace = ○,
     * Q = □, E = △, 1 / 3 = L1 / R1, Z / C = L2 / R2, Tab = touchpad, O = Options, P = PS. null = nic nestisknuto.
     */
    private fun klavesnice(): Ovladac.Stav? {
        if (stisknute.isEmpty()) return null
        fun k(vararg c: Int) = c.any { it in stisknute }
        fun osa(minus: Int, plus: Int): Short = when { k(minus) && !k(plus) -> -32767; k(plus) && !k(minus) -> 32767; else -> 0 }.toShort()
        var t = 0
        fun b(stisk: Boolean, bit: Int) { if (stisk) t = t or (1 shl bit) }
        b(k(KeyEvent.VK_ENTER, KeyEvent.VK_SPACE), 0); b(k(KeyEvent.VK_BACK_SPACE), 1); b(k(KeyEvent.VK_Q), 2); b(k(KeyEvent.VK_E), 3)
        b(k(KeyEvent.VK_LEFT), 4); b(k(KeyEvent.VK_RIGHT), 5); b(k(KeyEvent.VK_UP), 6); b(k(KeyEvent.VK_DOWN), 7)
        b(k(KeyEvent.VK_1), 8); b(k(KeyEvent.VK_3), 9); b(k(KeyEvent.VK_O), 12); b(k(KeyEvent.VK_TAB), 14); b(k(KeyEvent.VK_P), 15)
        return Ovladac.Stav(t, if (k(KeyEvent.VK_Z)) 255 else 0, if (k(KeyEvent.VK_C)) 255 else 0,
            osa(KeyEvent.VK_A, KeyEvent.VK_D), osa(KeyEvent.VK_W, KeyEvent.VK_S), osa(KeyEvent.VK_J, KeyEvent.VK_L), osa(KeyEvent.VK_I, KeyEvent.VK_K))
    }

    private fun prepniCelou() {
        celaObrazovka = !celaObrazovka
        MacCelaObrazovka.prepni(celaObrazovka)   // Mac: schovat / vrátit horní lištu a Dock (Windows nic)
        val zarizeni = okno.graphicsConfiguration.device
        okno.dispose()
        okno.isUndecorated = celaObrazovka
        if (celaObrazovka) { predtim = okno.bounds; okno.bounds = zarizeni.defaultConfiguration.bounds }
        else predtim?.let { okno.bounds = it }
        okno.isVisible = true
        okno.toFront()
    }

    /** Nový snímek ze sdílené paměti (jen když se změnil). */
    private fun nactiSnimek() {
        val m = RemotePlay.Obraz.mapa()?.duplicate()?.order(java.nio.ByteOrder.LITTLE_ENDIAN) ?: return
        val s = m.getLong(16)
        if (s == seq || s % 2L == 1L) return
        val w = m.getInt(4); val h = m.getInt(8)
        if (w <= 0 || h <= 0 || w > 1920 || h > 1080) return
        val o = obraz?.takeIf { it.width == w && it.height == h } ?: BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR)
        val data = (o.raster.dataBuffer as DataBufferByte).data
        m.position(32)
        m.get(data, 0, w * h * 3)
        seq = s
        obraz = o
        platno.repaint()
    }

    /**
     * Obraz hry na obrazovce v bodech obrazovky (jako `OknoHry.oblast`, i se zvětšením Windows) – pruh s překladem se položí
     * přes obraz, ne přes černé okraje okna. null = okno není vidět.
     */
    fun obraz(): Obdelnik? = runCatching {
        val k = kresleno ?: return null
        if (!platno.isShowing) return null
        val p = platno.locationOnScreen
        val m = meritko()
        Obdelnik(((p.x + k.x) * m).toInt(), ((p.y + k.y) * m).toInt(), (k.width * m).toInt(), (k.height * m).toInt())
    }.getOrNull()

    /** Velikost, poloha a celá obrazovka pro příště. */
    private fun ulozit() {
        if (!okno.isDisplayable) return
        val b = if (celaObrazovka) predtim ?: okno.bounds else okno.bounds
        ulozPolohu("${b.x},${b.y},${b.width},${b.height},${if (celaObrazovka) 1 else 0}")
    }

    fun zastav() {
        if (celaObrazovka) MacCelaObrazovka.prepni(false)
        SwingUtilities.invokeLater { ulozit() }
        bezi = false
        obnova.stop()
        SwingUtilities.invokeLater { if (okno.isDisplayable) okno.dispose() }
    }
}

/**
 * Ovladač přes XInput (Xbox a kompatibilní, Windows). Tlačítka na PS5: A = ×, B = ○, X = □, Y = △, LB/RB = L1/R1,
 * LT/RT = L2/R2, páčky a jejich stisk = L3/R3, Start = Options, Back = touchpad (mapa), Back + Start = tlačítko PS.
 */
internal object Ovladac {
    data class Stav(val tlacitka: Int, val l2: Int, val r2: Int, val lx: Short, val ly: Short, val rx: Short, val ry: Short)

    /** Ovladač a klávesnice dohromady (tlačítka sečtená, páčka podle toho, co je vychýlené víc). */
    fun slouc(a: Stav?, b: Stav?): Stav? {
        if (a == null) return b
        if (b == null) return a
        fun v(x: Short, y: Short): Short = if (kotlin.math.abs(x.toInt()) >= kotlin.math.abs(y.toInt())) x else y
        return Stav(a.tlacitka or b.tlacitka, maxOf(a.l2, b.l2), maxOf(a.r2, b.r2), v(a.lx, b.lx), v(a.ly, b.ly), v(a.rx, b.rx), v(a.ry, b.ry))
    }

    @Suppress("PropertyName", "unused")
    @Structure.FieldOrder("dwPacketNumber", "wButtons", "bLeftTrigger", "bRightTrigger", "sThumbLX", "sThumbLY", "sThumbRX", "sThumbRY")
    class XInputState : Structure() {
        @JvmField var dwPacketNumber = 0
        @JvmField var wButtons: Short = 0
        @JvmField var bLeftTrigger: Byte = 0
        @JvmField var bRightTrigger: Byte = 0
        @JvmField var sThumbLX: Short = 0
        @JvmField var sThumbLY: Short = 0
        @JvmField var sThumbRX: Short = 0
        @JvmField var sThumbRY: Short = 0
    }

    @Suppress("FunctionName")
    interface XInput : Library { fun XInputGetState(index: Int, state: XInputState): Int }

    private val xinput: XInput? by lazy {
        if (!Os.windows) null else listOf("xinput1_4", "xinput9_1_0", "xinput1_3").firstNotNullOfOrNull { n ->
            runCatching { Native.load(n, XInput::class.java) }.getOrNull()
        }
    }
    private val stav = XInputState()

    private val tl = com.sun.jna.ptr.IntByReference()
    private val l2r = com.sun.jna.ptr.ByteByReference(); private val r2r = com.sun.jna.ptr.ByteByReference()
    private val lxr = com.sun.jna.ptr.ShortByReference(); private val lyr = com.sun.jna.ptr.ShortByReference()
    private val rxr = com.sun.jna.ptr.ShortByReference(); private val ryr = com.sun.jna.ptr.ShortByReference()
    @Volatile private var sdl: Boolean? = null
    /** Jméno ovladače z SDL (Domů), prázdné = žádný / jen XInput. */
    @Volatile var jmeno = ""
        private set

    /**
     * Stav prvního ovladače: napřed SDL v knihovně pro spojení s PS5 (DualSense, DualShock 4, Xbox…), když nejde, XInput.
     * Volat vždy z jednoho vlákna (SDL). null = žádný ovladač.
     */
    fun cti(): Stav? {
        val k = RemotePlay.knihovna()
        if (k != null && sdl != false) {
            if (sdl == null) sdl = runCatching { k.rp_pad_start() == 0 }.getOrDefault(false)
            if (sdl == true) {
                val r = k.rp_pad_cti(tl, l2r, r2r, lxr, lyr, rxr, ryr)
                if (r == 1) {
                    jmeno = k.rp_pad_jmeno()
                    return Stav(tl.value, l2r.value.toInt() and 0xFF, r2r.value.toInt() and 0xFF, lxr.value, lyr.value, rxr.value, ryr.value)
                }
                jmeno = ""
            }
        }
        return ctiXInput()
    }

    private fun ctiXInput(): Stav? {
        val x = xinput ?: return null
        (0 until 4).firstOrNull { x.XInputGetState(it, stav) == 0 } ?: return null
        val b = stav.wButtons.toInt() and 0xFFFF
        fun m(xb: Int, cb: Int) = if (b and xb != 0) cb else 0
        val back = b and 0x0020 != 0; val start = b and 0x0010 != 0
        var t = m(0x1000, 1 shl 0) or m(0x2000, 1 shl 1) or m(0x4000, 1 shl 2) or m(0x8000, 1 shl 3) or
            m(0x0004, 1 shl 4) or m(0x0008, 1 shl 5) or m(0x0001, 1 shl 6) or m(0x0002, 1 shl 7) or
            m(0x0100, 1 shl 8) or m(0x0200, 1 shl 9) or m(0x0040, 1 shl 10) or m(0x0080, 1 shl 11)
        t = if (back && start) t or (1 shl 15) else t or (if (start) 1 shl 12 else 0) or (if (back) 1 shl 14 else 0)
        // osa Y: XInput nahoru kladně, PS5 (jako SDL v chiaki-ng) dolů kladně
        fun inv(v: Short): Short = (-(v.toInt())).coerceIn(-32768, 32767).toShort()
        val l2 = stav.bLeftTrigger.toInt() and 0xFF; val r2 = stav.bRightTrigger.toInt() and 0xFF
        return Stav(t, l2, r2,
            stav.sThumbLX, inv(stav.sThumbLY), stav.sThumbRX, inv(stav.sThumbRY))
    }
}
