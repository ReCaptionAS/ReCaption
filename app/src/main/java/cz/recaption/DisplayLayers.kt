package cz.recaption

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.ImageSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import cz.recaption.core.DisplayBox
import cz.recaption.core.DisplayCorner
import cz.recaption.core.DisplayEvent
import cz.recaption.core.DisplayMenuDesc
import cz.recaption.core.DisplayMenuLabel
import cz.recaption.core.DisplayObjective
import cz.recaption.core.DisplayPhone
import cz.recaption.core.DisplayPhoneMsg
import cz.recaption.core.DisplayPhoneOver
import cz.recaption.core.DisplayPiece
import cz.recaption.core.DisplayWorld

/**
 * Texty hry na zobrazovači (Android TV jako displej, [DisplayService]) mimo pruh s titulky: úkol, popis menu a tipy,
 * ovládání vpravo dole, popisky menu, pokyny u předmětů a telefon ve hře (hlášení AHME27A3 – zobrazovač je dřív
 * zahazoval). Kreslí totéž a stejně jako aplikace v TV LG/Samsung (`app.js` `ukolUkaz`, `popisUkaz`, `rohUkaz`,
 * `menuPolozkyUkaz`, `predmetyUkaz`, `telefonUkaz`, `telefonPres` a `style.css`): rozměry v bodech obrazu o 1080 řádcích
 * (přepočtené na skutečnou výšku obrazu), polohy jako zlomky obrazu ze zpráv.
 *
 * Všechno v jednom okně přes celou obrazovku (dotyk a ovladač projdou do hry), každá část ve vlastní vrstvě, ať se dá
 * schovat zvlášť. Okno je schované, když není co ukázat.
 */
class DisplayLayers(appContext: Context, private val screenW: Int, private val screenH: Int) {
    private val a11y = TitulkyAccessibility.instance
    private val host: Context = a11y ?: appContext
    private val windowType = if (a11y != null) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    private val wm = host.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    /** Bod obrazu 1080 řádků → skutečné body. */
    private val k = screenH / 1080f

    private var root: FrameLayout? = null
    private var world: FrameLayout? = null
    private var corner: FrameLayout? = null
    private var labels: FrameLayout? = null
    private var desc: FrameLayout? = null
    private var objective: FrameLayout? = null
    private var phoneOver: FrameLayout? = null
    private var phone: FrameLayout? = null
    /** Poslední poloha panelu telefonu – přesun na volnou stranu dojede plynule (`tel-volna`). */
    private var phoneLast: Pair<Int, Int>? = null

    init {
        main.post {
            val r = FrameLayout(host).apply { visibility = View.GONE; clipChildren = true }
            fun layer() = FrameLayout(host).also { r.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) }
            world = layer(); corner = layer(); labels = layer(); desc = layer(); objective = layer(); phoneOver = layer(); phone = layer()
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START }
            if (OverlayWindows.add(wm, host, r, lp)) root = r
        }
    }

    /** Událost ze zprávy telefonu, která patří sem (ostatní přeskočí). */
    fun handle(e: DisplayEvent) {
        when (e) {
            is DisplayEvent.Objective -> showObjective(e.objective)
            is DisplayEvent.MenuDesc -> showMenuDesc(e.desc)
            is DisplayEvent.Corner -> showCorner(e.corner)
            is DisplayEvent.MenuLabels -> showMenuLabels(e.items)
            is DisplayEvent.World -> showWorld(e.world)
            is DisplayEvent.Phone -> showPhone(e)
            is DisplayEvent.Disconnected -> clear()
            else -> {}
        }
    }

    fun clear() = main.post {
        listOf(world, corner, labels, desc, objective, phoneOver, phone).forEach { it?.removeAllViews() }
        phoneLast = null
        update()
    }

    fun destroy() = main.post {
        root?.let { OverlayWindows.remove(wm, it) }
        root = null; world = null; corner = null; labels = null; desc = null; objective = null; phoneOver = null; phone = null
    }

    private fun update() {
        val r = root ?: return
        val any = listOf(world, corner, labels, desc, objective, phoneOver, phone).any { (it?.childCount ?: 0) > 0 }
        r.visibility = if (any) View.VISIBLE else View.GONE
    }

    // ---- pomůcky ---------------------------------------------------------

    private fun W(f: Float) = f * screenW
    private fun H(f: Float) = f * screenH
    private fun alpha(percent: Int) = (255 * percent.coerceIn(0, 100) / 100f).toInt()
    private fun black(percent: Int) = Color.argb(alpha(percent), 0, 0, 0)
    private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color.argb((255 * a).toInt(), r, g, b)
    private fun withAlpha(rgb: Int, a: Float) = Color.argb((255 * a).toInt(), Color.red(rgb), Color.green(rgb), Color.blue(rgb))

    private fun round(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    /** Text se stínem jako `text-shadow: 0 0 3px #000, 0 2px 4px #000`. */
    private fun text(px: Float, color: Int, shadow: Boolean = true) = TextView(host).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
        setTextColor(color)
        includeFontPadding = false
        if (shadow) setShadowLayer(maxOf(2f, 4f * k), 0f, 1.5f * k, Color.BLACK)
    }

    /** Změří pohled v mezích a vrátí šířku a výšku. */
    private fun measure(v: View, maxW: Int, exactW: Boolean = false, exactH: Int = 0): Pair<Int, Int> {
        v.measure(View.MeasureSpec.makeMeasureSpec(maxW.coerceAtLeast(1), if (exactW) View.MeasureSpec.EXACTLY else View.MeasureSpec.AT_MOST),
            if (exactH > 0) View.MeasureSpec.makeMeasureSpec(exactH, View.MeasureSpec.EXACTLY) else View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        return v.measuredWidth to v.measuredHeight
    }

    private fun put(layer: FrameLayout, v: View, left: Int, top: Int, w: Int, h: Int) {
        layer.addView(v, FrameLayout.LayoutParams(w, h).apply { gravity = Gravity.TOP or Gravity.START; leftMargin = left; topMargin = top })
    }

    /** Ikony tlačítek za text ([DisplayIconSpan]). */
    private fun SpannableStringBuilder.icons(icons: List<String>, dim: Boolean) {
        if (icons.isEmpty()) return
        val s = length
        append('￼')
        setSpan(DisplayIconSpan(icons, dim), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun SpannableStringBuilder.span(what: Any, start: Int) {
        if (length > start) setSpan(what, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** Obrázek ze zprávy (`data:image/…;base64,…`); pár posledních se pamatuje (telefon a menu chodí znovu a znovu). */
    private val images = object : LinkedHashMap<Int, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?) = size > 24
    }
    private fun image(data: String?): Bitmap? {
        if (data == null) return null
        val key = data.hashCode() xor data.length
        images[key]?.let { return it }
        return try {
            val bytes = android.util.Base64.decode(data.substringAfter(','), android.util.Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { images[key] = it }
        } catch (_: Throwable) { null }
    }

    // ---- úkol (`ukolUkaz`) ------------------------------------------------

    fun showObjective(o: DisplayObjective?) = main.post {
        val l = objective ?: return@post
        l.removeAllViews()
        if (o != null) try {
            val font = o.fontPx * k
            val tv = text(font, o.color)
            tv.gravity = Gravity.CENTER
            tv.text = if (o.pieces.isEmpty()) o.text else SpannableStringBuilder().apply {
                for (p in o.pieces) {
                    if (p.button != null) { icons(listOf(p.button!!), false); continue }
                    val s = length
                    append(p.text)
                    p.color?.let { span(ForegroundColorSpan(it), s) }
                }
            }
            tv.bidiFor(o.text)
            tv.setPadding((0.5f * font).toInt(), (0.04f * font).toInt(), (0.5f * font).toInt(), (0.08f * font).toInt())
            tv.background = round(black(o.opacityPercent), 18f * k)
            val (w, h) = measure(tv, (0.9f * screenW).toInt())
            val (cx, cy) = o.center
            val left = (W(cx) - w / 2f).toInt().coerceIn(0, (screenW - w).coerceAtLeast(0))
            val top = (H(cy) - h / 2f).toInt().coerceIn(0, (screenH - h).coerceAtLeast(0))
            put(l, tv, left, top, w, h)
        } catch (_: Throwable) { l.removeAllViews() }
        update()
    }

    // ---- popis volby menu a tipy (`popisUkaz`, `nadpisUkaz`, `seznamUkaz`) --

    fun showMenuDesc(d: DisplayMenuDesc?) = main.post {
        val l = desc ?: return@post
        l.removeAllViews()
        if (d != null) try { menuDesc(l, d) } catch (_: Throwable) { l.removeAllViews() }
        update()
    }

    private fun menuDesc(l: FrameLayout, d: DisplayMenuDesc) {
        // seznam pod popisem (barvy v Color Adjustments): položky pod sebou, řádek = rozestup ve hře
        if (d.listBox != null && d.list.isNotEmpty()) {
            val step = (d.listStep * k).toInt().coerceAtLeast(1)
            val col = LinearLayout(host).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((0.4f * step * 0.6f).toInt(), 0, (0.4f * step * 0.6f).toInt(), 0)
                background = round(black(85), 8f * k)
            }
            for (item in d.list) col.addView(text(step * 0.6f, d.color).apply {
                text = item; gravity = Gravity.CENTER_VERTICAL; maxLines = 1; bidiFor(item)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, step))
            val left = W(d.listBox!!.left).toInt()
            val (w, h) = measure(col, maxOf((100 * k).toInt(), W(d.listBox!!.right - d.listBox!!.left).toInt()))
            put(l, col, left, H(d.listBox!!.top).toInt(), w, h)
        }
        var title = d.title
        // nadpis zvlášť nad anglickým nadpisem: dolní hrana na jeho spodek, větší písmo
        val tb = d.titleBox
        if (tb != null && title.isNotBlank()) {
            val font = d.titlePx * k
            val tv = text(font, d.color).apply {
                text = title; setTypeface(typeface, Typeface.BOLD); bidiFor(title)
                setPadding((0.4f * font).toInt(), (0.12f * font).toInt(), (0.4f * font).toInt(), (0.12f * font).toInt())
                background = round(black(d.opacityPercent), 12f * k)
            }
            val (w, h) = measure(tv, maxOf((200 * k).toInt(), W(tb.width).toInt()))
            val left = W(tb.left).toInt().coerceIn(0, (screenW - 100 * k).toInt().coerceAtLeast(0))
            val top = maxOf(H(tb.bottom).toInt() - h, H(tb.top).toInt() - h / 3).coerceAtLeast(0)
            put(l, tv, left, top, w, h)
            title = ""
        }
        if (d.text.isBlank() && title.isBlank()) return
        val font = d.fontPx * k
        val tv = text(font, d.color)
        tv.text = SpannableStringBuilder().apply {
            if (title.isNotBlank()) {
                append(title)
                span(StyleSpan(Typeface.BOLD), 0)
                if (d.text.isNotBlank()) append('\n')
            }
            if (d.text.isNotBlank()) append(d.text)
        }
        tv.bidiFor(title + d.text)
        tv.gravity = Gravity.START
        tv.setLineSpacing(0f, 1.07f)
        tv.setPadding((0.5f * font).toInt(), (0.3f * font).toInt(), (0.5f * font).toInt(), (0.35f * font).toInt())
        // podklad (tipy hry šedomodře), bez něj černý
        val under = d.under ?: Color.BLACK
        tv.background = round(Color.argb(alpha(d.opacityPercent), Color.red(under), Color.green(under), Color.blue(under)), 12f * k)
        val w = maxOf((200 * k).toInt(), W(d.box.width).toInt())
        val (_, h) = measure(tv, w, exactW = true)
        val left = W(d.box.left).toInt().coerceIn(0, (screenW - w).coerceAtLeast(0))
        // stálé písmo; když se nevejde, okno jde níž nejvýš k 96 % výšky a teprve pak nahoru
        val top = minOf(0.96f * screenH - h, H(d.box.top)).toInt().coerceAtLeast(0)
        put(l, tv, left, top, w, h)
    }

    // ---- ovládání vpravo dole (`rohUkaz`) ------------------------------------

    fun showCorner(c: DisplayCorner?) = main.post {
        val l = corner ?: return@post
        l.removeAllViews()
        if (c != null) try {
            val font = c.fontPx * k
            val narrow = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            for (item in c.items) {
                val tv = text(font, if (item.grey) Color.rgb(0x8C, 0x7C, 0x4C) else c.color)
                tv.typeface = narrow
                tv.letterSpacing = -0.02f
                tv.maxLines = 1
                tv.ellipsize = TextUtils.TruncateAt.END
                tv.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                tv.text = SpannableStringBuilder(item.text).apply { icons(item.icons, item.grey) }
                tv.bidiFor(item.text)
                tv.setPadding((0.35f * font).toInt(), 0, (0.35f * font).toInt(), 0)
                tv.background = round(black(c.opacityPercent), 6f * k)
                val right = W(item.box.right)
                val h = H(item.box.height).toInt().coerceAtLeast(1)
                val minW = (right - W(maxOf(item.box.left, 0.55f))).toInt()
                val maxW = (right - W(0.55f)).toInt().coerceAtLeast(1)
                val (mw, _) = measure(tv, maxW, exactH = h)
                val w = maxOf(mw, minW).coerceAtMost(maxW)
                put(l, tv, (right - w).toInt(), H(item.box.top).toInt(), w, h)
            }
        } catch (_: Throwable) { l.removeAllViews() }
        update()
    }

    // ---- pokyny u předmětů (`predmetyUkaz`) ----------------------------------

    fun showWorld(wd: DisplayWorld?) = main.post {
        val l = world ?: return@post
        l.removeAllViews()
        if (wd != null) try {
            val font = wd.fontPx * k
            for (item in wd.items) {
                val tv = text(font, wd.color)
                tv.maxLines = 1
                tv.ellipsize = TextUtils.TruncateAt.END
                tv.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                tv.text = item.text
                tv.bidiFor(item.text)
                tv.setPadding((0.35f * font).toInt(), 0, (0.35f * font).toInt(), 0)
                tv.background = round(black(wd.opacityPercent), 6f * k)
                val left = W(item.box.left).toInt()
                val h = H(item.box.height).toInt().coerceAtLeast(1)
                val maxW = ((0.97f * screenW) - left).toInt().coerceAtLeast(1)
                val (mw, _) = measure(tv, maxW, exactH = h)
                val w = maxOf(mw, W(item.box.width).toInt()).coerceAtMost(maxW)
                put(l, tv, left, H(item.box.top).toInt(), w, h)
            }
        } catch (_: Throwable) { l.removeAllViews() }
        update()
    }

    // ---- popisky menu hry (`menuPolozkyUkaz`) --------------------------------

    fun showMenuLabels(items: List<DisplayMenuLabel>) = main.post {
        val l = labels ?: return@post
        l.removeAllViews()
        try {
            for (it in items) menuLabel(l, it)
        } catch (_: Throwable) { l.removeAllViews() }
        update()
    }

    private fun menuLabel(l: FrameLayout, m: DisplayMenuLabel) {
        val font = m.fontPx * k
        val tv = text(font, if (m.selected) Color.BLACK else (m.color ?: Color.WHITE), shadow = !m.selected)
        tv.maxLines = 1
        tv.gravity = Gravity.CENTER_VERTICAL or (if (m.right) Gravity.END else Gravity.START)
        val sb = SpannableStringBuilder()
        // ikona položky ze hry před textem – bílá, u vybrané černě
        image(m.icon)?.let { bmp ->
            val d = BitmapDrawable(host.resources, bmp)
            val ih = (0.95f * font).toInt().coerceAtLeast(1)
            d.setBounds(0, 0, (bmp.width * ih / bmp.height.coerceAtLeast(1)).coerceAtLeast(1), ih)
            if (m.selected) d.colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
            sb.append('￼')
            sb.setSpan(ImageSpan(d, ImageSpan.ALIGN_BASELINE), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append(" ")
        }
        if (m.parts.isNotEmpty()) m.parts.forEachIndexed { i, p ->
            // patička: text a za ním ikona tlačítka jako ve hře
            if (i > 0) sb.append("   ")
            sb.append(p.text)
            p.button?.let { b -> sb.icons(listOf(b), false) }
        } else sb.append(m.text)
        tv.text = sb
        tv.bidiFor(m.text)
        tv.setPadding((0.25f * font).toInt(), 0, (0.25f * font).toInt(), 0)
        if (m.opacityPercent > 0) tv.background = round(
            if (m.selected) Color.argb(alpha(m.opacityPercent), 255, 226, 138) else black(m.opacityPercent), 4f * k)
        val h = (font * 1.25f).toInt().coerceAtLeast(1)
        val (w, _) = measure(tv, screenW, exactH = h)
        val center = H((m.box.top + m.box.bottom) / 2f)
        val top = (center - font * 0.625f).toInt()
        val left = if (m.right) (W(m.box.right) - w).toInt() else W(m.box.left).toInt()
        put(l, tv, left, top, w, h)
    }

    // ---- telefon ve hře (`telefonUkaz`, `telefonPres`, `telefonPevny`) ----------

    fun showPhone(e: DisplayEvent.Phone) = main.post {
        val p = phone ?: return@post
        val o = phoneOver ?: return@post
        p.removeAllViews(); o.removeAllViews()
        try {
            e.over?.let { phoneOverShow(o, it) }
            e.panel?.let { phonePanel(p, it) }
        } catch (_: Throwable) { p.removeAllViews(); o.removeAllViews() }
        if (e.panel == null) phoneLast = null
        update()
    }

    /** Překlad přímo přes text v telefonu: světlé pozadí a tmavé písmo; náhledy vedle telefonu průhledně tmavě. */
    private fun phoneOverShow(l: FrameLayout, o: DisplayPhoneOver) {
        val font = o.fontPx * k
        for (it in o.items) {
            val tv = text(font, if (o.beside) Color.WHITE else Color.rgb(0x16, 0x16, 0x18), shadow = o.beside)
            tv.text = it.text
            tv.bidiFor(it.text)
            tv.gravity = Gravity.START
            tv.setLineSpacing(0f, 1.05f)
            tv.setPadding((0.15f * font).toInt(), 0, (0.15f * font).toInt(), (0.1f * font).toInt())
            tv.background = round(if (o.beside) rgba(0, 0, 0, 0.4f) else Color.rgb(0xF4, 0xF4, 0xF6), 4f * k)
            val w = maxOf((60 * k).toInt(), W(it.box.width + 0.012f).toInt())
            val (_, h) = measure(tv, w, exactW = true)
            put(l, tv, W(it.box.left - 0.006f).toInt().coerceAtLeast(0), H(it.box.top - 0.004f).toInt().coerceAtLeast(0), w, h)
        }
    }

    private val blueish = Color.rgb(157, 178, 210)
    private val blue = Color.rgb(58, 120, 216)

    /** Jedna zpráva v panelu jako pohled; [bubble] = pohled, který se dá schovat, když se panel nevejde. */
    private fun phoneMsg(p: DisplayPhone, m: DisplayPhoneMsg, f: Float, panelW: Int, first: Boolean): View? {
        val gap = if (first) 0 else (0.4f * f).toInt()
        if (m.side == 'c') {
            val bmp = image(m.image)
            if (bmp != null) {
                return ImageView(host).apply {
                    setImageBitmap(bmp); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER
                    maxHeight = (9 * f).toInt()
                    clipToOutline = true
                    background = round(Color.TRANSPARENT, 0.5f * f)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { topMargin = (0.4f * f).toInt() }
                }
            }
            return View(host).apply {
                setBackgroundColor(rgba(255, 255, 255, 0.22f))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxOf(2, (2 * k).toInt())).apply {
                    val side = (panelW * 0.08f).toInt()
                    setMargins(side, (0.6f * f).toInt(), side, (0.6f * f).toInt())
                }
            }
        }
        val side = m.side
        val r = 14f * k
        val small = 4f * k
        fun bubbleBg(): GradientDrawable {
            val custom = if (side == 'p') p.ownColor else if (side == 'l') p.incomingColor else null
            val c = custom?.let { withAlpha(it, 0.4f) } ?: if (side == 'p') withAlpha(blue, 0.4f) else withAlpha(blueish, 0.4f)
            return GradientDrawable().apply {
                setColor(c)
                // tl, tr, br, bl – roh u strany odesílatele ostrý jako bublina ve hře
                cornerRadii = if (side == 'p') floatArrayOf(r, r, r, r, small, small, r, r) else floatArrayOf(r, r, r, r, r, r, small, small)
            }
        }
        val bubbleSide = side == 'l' || side == 'p'
        val lpW = if (bubbleSide) LinearLayout.LayoutParams.WRAP_CONTENT else LinearLayout.LayoutParams.MATCH_PARENT
        // bublina jen s emoji: obrázek ze hry
        if (m.text.isBlank() && m.image != null) {
            val bmp = image(m.image) ?: return null
            return FrameLayout(host).apply {
                setPadding((0.6f * f).toInt(), (0.35f * f).toInt(), (0.6f * f).toInt(), (0.35f * f).toInt())
                background = bubbleBg()
                addView(ImageView(host).apply { setImageBitmap(bmp); adjustViewBounds = true },
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, (1.6f * f).toInt()))
                layoutParams = LinearLayout.LayoutParams(lpW, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = gap; gravity = if (side == 'p') Gravity.END else Gravity.START
                }
            }
        }
        val tv = text(f, Color.WHITE)
        tv.setLineSpacing(0f, 1.07f)
        val sb = SpannableStringBuilder()
        // ikona druhu připomínky – barevná tečka před textem
        m.icon?.let { ic ->
            val c = when (ic) { "hovor" -> Color.rgb(0x34, 0xC7, 0x59); "zpravy" -> Color.rgb(0x4A, 0x8C, 0xF0)
                "sit" -> Color.rgb(0xFF, 0x8A, 0x00); else -> Color.rgb(0xE0, 0x40, 0x40) }
            sb.append("●")
            sb.span(ForegroundColorSpan(c), 0)
            sb.span(RelativeSizeSpan(0.8f), 0)
            sb.append(' ')
        }
        when {
            m.sender != null -> {
                // odesílatel ve skupině: jméno malým modrofialovým písmem nad textem
                val s = sb.length
                sb.append(m.sender)
                sb.span(StyleSpan(Typeface.BOLD), s); sb.span(RelativeSizeSpan(0.8f), s); sb.span(ForegroundColorSpan(Color.rgb(0xA9, 0xA8, 0xFF)), s)
                sb.append('\n').append(m.text.substring(m.sender!!.length + 2))
            }
            m.name != null -> {
                // seznam SMS: jméno tučně, náhled pod ním menší
                val s = sb.length
                sb.append(m.name)
                sb.span(StyleSpan(Typeface.BOLD), s)
                sb.append('\n')
                val q = sb.length
                sb.append(m.text.substring(m.name!!.length + 2))
                sb.span(RelativeSizeSpan(0.85f), q); sb.span(ForegroundColorSpan(Color.rgb(0xD4, 0xD8, 0xDE)), q)
            }
            else -> sb.append(m.text)
        }
        tv.text = sb
        tv.bidiFor(m.text)
        val lp = LinearLayout.LayoutParams(lpW, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = gap }
        when (side) {
            'l', 'p' -> {
                tv.setPadding((0.6f * f).toInt(), (0.35f * f).toInt(), (0.6f * f).toInt(), (0.35f * f).toInt())
                tv.background = bubbleBg()
                tv.maxWidth = (panelW * 0.82f).toInt()
                lp.gravity = if (side == 'p') Gravity.END else Gravity.START
            }
            'k' -> {
                tv.setPadding((0.6f * f).toInt(), (0.3f * f).toInt(), (0.6f * f).toInt(), (0.3f * f).toInt())
                tv.background = if (p.section == "pripominky" || p.section == "domov")
                    round(rgba(36, 38, 44, 0.6f), 10f * k, maxOf(1, k.toInt()), rgba(255, 255, 255, 0.22f))
                else round(withAlpha(blueish, 0.3f), 10f * k)
            }
            else -> {
                tv.setTextColor(Color.rgb(0xE6, 0xE8, 0xEC))
                if (p.section == "sit" && m.kind != "stitek") {
                    tv.setPadding((0.5f * f).toInt(), (0.3f * f).toInt(), (0.5f * f).toInt(), (0.3f * f).toInt())
                    tv.background = round(rgba(255, 255, 255, 0.18f), 8f * k)
                } else tv.setPadding((0.2f * f).toInt(), (0.1f * f).toInt(), (0.2f * f).toInt(), (0.1f * f).toInt())
            }
        }
        when (m.kind) {
            "stitek" -> {
                lp.width = LinearLayout.LayoutParams.WRAP_CONTENT; lp.gravity = Gravity.CENTER_HORIZONTAL
                tv.maxWidth = (panelW * 0.88f).toInt()
                tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 0.75f * f)
                tv.setTextColor(Color.rgb(0xC8, 0xD8, 0xFF)); tv.gravity = Gravity.CENTER
                tv.setPadding((0.45f * f).toInt(), (0.11f * f).toInt(), (0.45f * f).toInt(), (0.11f * f).toInt())
                tv.background = round(withAlpha(blue, 0.28f), 0.75f * f)
            }
            "priloha" -> tv.background = round(rgba(255, 255, 255, 0.27f), 10f * k)
            "odpoved" -> tv.background = round(Color.TRANSPARENT, 10f * k, maxOf(2, (2 * k).toInt()), blue)
            "mezititulek" -> { tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 0.8f * f); tv.setTypeface(tv.typeface, Typeface.BOLD); tv.setTextColor(Color.rgb(0xAE, 0xB4, 0xBE)) }
            "nadpis" -> { tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 1.12f * f); tv.setTypeface(tv.typeface, Typeface.BOLD); tv.setTextColor(Color.WHITE) }
            "podpis", "pocty" -> { tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 0.78f * f); tv.setTextColor(Color.rgb(0xB8, 0xBE, 0xC8)) }
        }
        tv.layoutParams = lp
        return tv
    }

    /** Panel telefonu s nadpisem a bublinami; vrací panel a jeho zprávy (pro schování nejstarších). */
    private fun buildPhone(p: DisplayPhone, f: Float, panelW: Int): Pair<LinearLayout, List<View>> {
        val panel = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((0.55f * f).toInt(), (0.5f * f).toInt(), (0.55f * f).toInt(), (0.6f * f).toInt())
            background = round(Color.argb(alpha(p.opacityPercent), 18, 20, 26), 18f * k, maxOf(2, (2 * k).toInt()), rgba(255, 255, 255, 0.12f))
        }
        if (p.title.isNotBlank()) {
            val sit = p.section == "sit"
            panel.addView(text(0.9f * f, Color.WHITE, shadow = false).apply {
                text = p.title; setTypeface(typeface, Typeface.BOLD); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                gravity = if (sit) Gravity.START else Gravity.CENTER_HORIZONTAL; bidiFor(p.title)
                setPadding(0, 0, 0, (0.35f * f).toInt())
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            if (!sit) panel.addView(View(host).apply { setBackgroundColor(rgba(255, 255, 255, 0.18f)) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxOf(1, k.toInt())))
            val under = (if (p.subtitle != null) 0.4f else 0.45f) * f
            (panel.getChildAt(panel.childCount - 1).layoutParams as LinearLayout.LayoutParams).bottomMargin = under.toInt()
            p.subtitle?.let { sub ->
                panel.addView(text(0.75f * f, Color.rgb(0xB8, 0xBE, 0xC8), shadow = false).apply {
                    text = sub; gravity = Gravity.CENTER_HORIZONTAL; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = (0.45f * f).toInt() })
            }
        }
        val inner = panelW - panel.paddingLeft - panel.paddingRight
        val bubbles = ArrayList<View>()
        for (m in p.msgs) phoneMsg(p, m, f, inner, bubbles.isEmpty())?.let { v ->
            v.setTag(R_Y, m.y)
            panel.addView(v); bubbles += v
        }
        if (p.loading) panel.addView(text(0.7f * f, rgba(230, 232, 236, 0.7f)).apply {
            text = "• • •"
            startAnimation(AlphaAnimation(1f, 0.3f).apply { duration = 700; repeatMode = Animation.REVERSE; repeatCount = Animation.INFINITE })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (0.2f * f).toInt() })
        return panel to bubbles
    }

    private fun phonePanel(l: FrameLayout, p: DisplayPhone) {
        val width = W(p.box.width).toInt().coerceAtLeast(1)
        val maxH = H(p.box.height).toInt().coerceAtLeast(1)
        val base = p.fontPx * k
        var (panel, bubbles) = buildPhone(p, base, width)
        var h = measure(panel, width, exactW = true).second
        // nevejde se: nejdřív menší písmo (nejvýš na 70 %), pak pryč nejstarší zprávy – poslední zůstane vždy
        var step = 9
        while (h > maxH && step >= 7) {
            val b = buildPhone(p, base * step / 10f, width)
            panel = b.first; bubbles = b.second
            h = measure(panel, width, exactW = true).second
            step--
        }
        var hidden = 0
        while (h > maxH && hidden < bubbles.size - 1) {
            bubbles[hidden].visibility = View.GONE
            hidden++
            h = measure(panel, width, exactW = true).second
        }
        val left = W(p.box.left).toInt()
        var top = H(p.box.top).toInt()
        var height = h
        if (p.fixed) {
            // telefon jako ve hře: panel přesně velký jako displej, každá zpráva zhruba ve své výšce „y“
            height = maxH
            var free = maxH - h
            var y = panel.paddingTop
            for (i in 0 until panel.childCount) {
                val c = panel.getChildAt(i)
                if (c.visibility == View.GONE) continue
                val lp = c.layoutParams as LinearLayout.LayoutParams
                val want = (c.getTag(R_Y) as? Float) ?: -1f
                if (free > 0 && want >= 0f && c in bubbles) {
                    val shift = ((want * maxH).toInt() - (y + lp.topMargin)).coerceAtMost(free)
                    if (shift > 0) { lp.topMargin += shift; free -= shift }
                }
                y += lp.topMargin + c.measuredHeight + lp.bottomMargin
            }
        } else if (h > maxH) {
            // delší poslední zpráva se nevejde ani s nejmenším písmem: okno smí být vyšší a posune se nahoru
            top = (top - (h - maxH)).coerceAtLeast(0)
        }
        put(l, panel, left, top, width, height)
        // panel na volné straně obrazu: přesun na druhou stranu dojede plynule
        val last = phoneLast
        if (p.free && last != null && (last.first != left || last.second != top)) {
            panel.translationX = (last.first - left).toFloat(); panel.translationY = (last.second - top).toFloat()
            panel.animate().translationX(0f).translationY(0f).setDuration(300).start()
        }
        phoneLast = left to top
    }

    private companion object {
        /** Klíč značky s výškou zprávy „y“ (vlastní id, aplikace žádné zdroje nepotřebuje). */
        const val R_Y = 0x7E0A0001
    }
}
