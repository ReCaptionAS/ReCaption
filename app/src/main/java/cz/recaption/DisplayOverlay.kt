package cz.recaption

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import cz.recaption.core.DisplayLook

/**
 * Pruh s překladem na zařízení v roli „jen displej" ([cz.recaption.core.TvType.ANDROID_DISPLAY],
 * `android-tv-jako-displej.md`) – kreslí ho stejně jako [SubtitleOverlay] (okno přes hru přes
 * Usnadnění nebo „Zobrazení přes jiné aplikace"), ale podle zprávy ze sítě ([cz.recaption.core.DisplayClient])
 * místo podle vlastního čtení a OCR. Pruh jako aplikace v TV LG/Samsung (`app.js`, `pruhCasti`): jména mluvčích
 * v jejich barvách, volby odpovědí, pokyny, vybraná položka menu a originál pod překladem ([DisplayBarText]).
 * Úkol, menu, telefon, ovládání vpravo dole a pokyny u předmětů kreslí [DisplayLayers] ve vlastním okně.
 */
class DisplayOverlay(appContext: Context, private val screenW: Int, private val screenH: Int) {
    private val a11y = TitulkyAccessibility.instance
    private val host: Context = a11y ?: appContext
    private val windowType = if (a11y != null) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    private val wm = host.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val density = host.resources.displayMetrics.density

    private fun dp(v: Int) = (v * density).toInt()

    @Volatile private var bar: TextView? = null
    @Volatile private var barLp: WindowManager.LayoutParams? = null
    @Volatile var isShown = false
        private set

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, windowType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    init {
        main.post {
            val tv = TextView(host).apply {
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setShadowLayer(3f, 0f, 1f, Color.BLACK)
                visibility = View.GONE
            }
            val lp = params()
            if (OverlayWindows.add(wm, host, tv, lp)) { bar = tv; barLp = lp }
        }
    }

    /** Ukáže pruh ze zprávy `ukaz` (části, originál, pevné místo menu). */
    fun show(e: cz.recaption.core.DisplayEvent.Shown) = show(e.text, e.look, e.parts, e.original, e.originalPercent, e.place)

    /** Ukáže [text] podle [look] (null = výchozí vzhled – jako „nad oblastí čtení"). */
    fun show(text: String, look: DisplayLook?, parts: List<cz.recaption.core.DisplayPart> = emptyList(), original: String? = null,
             originalPercent: Int = 62, place: cz.recaption.core.DisplayPlace? = null) {
        main.post {
            val tv = bar ?: return@post
            val lp = barLp ?: return@post
            val d = look ?: DisplayLook()
            // velikosti jako v aplikaci pro TV LG/Samsung (app.js): písmo v bodech obrazu o 1080 řádcích, okraje podle písma.
            // Dřív písmo × hustota displeje (na TV 2× větší) a okraj jako zlomek výšky obrazu (pruh přes půl obrazovky,
            // hlášení majitele 29. 11. 2026, TV TCL).
            var font = d.fontPx * screenH / 1080f
            val pad = (d.padFraction * font).toInt()
            val side = (0.8f * font).toInt()
            // pevné místo (překlad menu hry hned vedle menu, `app.js` poloha „misto“): řádky vlevo, řádek proti řádku menu
            val step = if (d.poloha == "misto" && place != null) place.step * screenH else 0f
            if (step > 0f) font = minOf(font, step * 0.62f)
            val body = DisplayBarText.build(text.take(cz.recaption.core.DisplayClient.MAX_SHOW), parts, original, originalPercent,
                if (step > 0f) step.toInt() else 0)
            tv.text = body
            tv.bidiFor(body)
            tv.gravity = if (d.poloha == "misto" && place != null) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
            tv.textSize = 0f
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, font)
            tv.setTextColor(d.color)
            tv.setTypeface(null, if (d.bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            // průhledný pruh (pod 60 %): černý obrys písma jako v app.js, jinak jemný stín
            if (d.opacityPercent < 60) tv.setShadowLayer(0.12f * font, 0f, 0.04f * font, Color.BLACK) else tv.setShadowLayer(3f, 0f, 1f, Color.BLACK)
            if (step > 0f) tv.setPadding((0.6f * font).toInt(), 0, (0.6f * font).toInt(), 0)
            else tv.setPadding(side, pad, side, pad + (0.04f * font).toInt())
            val bgAlpha = (255 * d.opacityPercent / 100).coerceIn(0, 255)
            tv.background = GradientDrawable().apply { setColor(Color.argb(bgAlpha, 0, 0, 0)); cornerRadius = 18f * screenH / 1080f }

            val maxWidthPx = (screenW * d.sirka).toInt()
            tv.measure(View.MeasureSpec.makeMeasureSpec(maxWidthPx, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            val w = tv.measuredWidth.coerceAtLeast(dp(80))
            var h = tv.measuredHeight
            d.minHeightFraction()?.let { frac -> h = h.coerceAtLeast((frac * screenH).toInt()) }
            if (d.poloha == "misto" && place != null) {
                lp.x = (place.left * screenW).toInt().coerceIn(0, (screenW - w).coerceAtLeast(0))
                lp.y = (place.top * screenH - step * 0.25f).toInt().coerceIn(0, (screenH - h).coerceAtLeast(0))
            } else {
                val (leftFrac, topFrac) = d.topLeft(w.toFloat() / screenW, h.toFloat() / screenH)
                lp.x = (leftFrac * screenW).toInt(); lp.y = (topFrac * screenH).toInt()
            }
            lp.width = w; lp.height = h
            tv.visibility = View.VISIBLE
            isShown = true
            try { wm?.updateViewLayout(tv, lp) } catch (_: Exception) {}
        }
    }

    fun hide() {
        main.post {
            val tv = bar ?: return@post
            tv.visibility = View.GONE
            isShown = false
        }
    }

    fun destroy() {
        main.post { bar?.let { OverlayWindows.remove(wm, it) }; bar = null; barLp = null; isShown = false }
    }
}
