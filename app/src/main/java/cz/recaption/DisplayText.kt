package cz.recaption

import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LineHeightSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import cz.recaption.core.DisplayPart

/**
 * Text pruhu zobrazovače na Android TV ze zprávy `ukaz` – stejně jako aplikace v TV LG/Samsung (`app.js`, `pruhCasti`
 * a `puvodniRadky`, `style.css` `#titulek`): jméno mluvčího tučně v jeho barvě (bez barvy bílé jako text), volby odpovědí
 * s oranžovou odrážkou zarovnané vlevo, pokyn pro hráče menší a šedý, vybraná položka menu černě na bílém
 * a anglický originál pod překladem menší a šedý se jmény v barvách z překladu.
 */
internal object DisplayBarText {
    private val GREY = Color.rgb(0xA8, 0xB0, 0xB8)
    private val BULLET = Color.rgb(0xF2, 0xC1, 0x4E)
    private val NAME = Regex("^([^:]{1,40}):\\s*(.*)$")

    /** [lineHeight] > 0 = pevná výška řádku v px (překlad menu hry řádek proti řádku). */
    fun build(text: String, parts: List<DisplayPart>, original: String?, originalPercent: Int, lineHeight: Int = 0): CharSequence {
        val sb = SpannableStringBuilder()
        if (parts.isEmpty()) sb.append(text)
        else parts.forEachIndexed { i, p ->
            if (i > 0) sb.append('\n')
            val start = sb.length
            when {
                p.selected -> {
                    sb.append(' ').append(p.text).append(' ')
                    sb.span(BackgroundColorSpan(Color.WHITE), start)
                    sb.span(ForegroundColorSpan(Color.BLACK), start)
                }
                p.prompt -> {
                    sb.append(p.text)
                    sb.span(RelativeSizeSpan(0.75f), start)
                    sb.span(ForegroundColorSpan(GREY), start)
                }
                p.choice -> {
                    sb.append("• ")
                    sb.span(ForegroundColorSpan(BULLET), start)
                    sb.append(p.text)
                    sb.span(AlignmentSpan.Standard(Layout.Alignment.ALIGN_NORMAL), start)
                }
                else -> {
                    if (p.speaker != null) {
                        sb.append(p.speaker).append(": ")
                        if (p.color != null) {
                            sb.span(ForegroundColorSpan(p.color!!), start)
                            sb.span(StyleSpan(Typeface.BOLD), start)
                        }
                    }
                    sb.append(p.text)
                }
            }
        }
        if (!original.isNullOrBlank()) {
            sb.append('\n')
            val start = sb.length
            val names = ArrayList<Triple<Int, Int, Int>>()
            original.split('\n').forEachIndexed { i, line ->
                if (i > 0) sb.append('\n')
                val m = NAME.find(line)
                val color = m?.let { colorOf(parts, it.groupValues[1]) }
                if (m != null && color != null) {
                    val s = sb.length
                    sb.append(m.groupValues[1]).append(": ")
                    names += Triple(s, sb.length, color)
                    sb.append(m.groupValues[2])
                } else sb.append(line)
            }
            sb.span(RelativeSizeSpan(originalPercent.coerceIn(30, 100) / 100f), start)
            // šedý originál; jméno v barvě se nastaví až potom (později přidaná barva má přednost)
            sb.span(ForegroundColorSpan(GREY), start)
            for ((a, b, c) in names) {
                sb.setSpan(ForegroundColorSpan(c), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (lineHeight > 0 && sb.isNotEmpty()) sb.setSpan(FixedLineHeight(lineHeight), 0, sb.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        return sb
    }

    /** Barva jména z částí překladu pro řádek originálu – stejné jméno, stejná barva (`barvaPodleJmena`). */
    private fun colorOf(parts: List<DisplayPart>, name: String): Int? =
        parts.firstOrNull { it.speaker != null && it.speaker.equals(name, ignoreCase = true) }?.color

    private fun SpannableStringBuilder.span(what: Any, start: Int) {
        if (length > start) setSpan(what, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

/** Pevná výška řádku (API 26 nemá `TextView.lineHeight`) – menu hry řádek proti řádku. */
internal class FixedLineHeight(private val px: Int) : LineHeightSpan {
    override fun chooseHeight(text: CharSequence?, start: Int, end: Int, spanstartv: Int, lineHeight: Int,
                              fm: android.graphics.Paint.FontMetricsInt) {
        val h = fm.descent - fm.ascent
        if (h <= 0) return
        val extra = px - h
        fm.descent += extra / 2
        fm.ascent = fm.descent - px
        fm.top = fm.ascent
        fm.bottom = fm.descent
    }
}

/**
 * Ikona tlačítka ovladače v textu (ovládání vpravo dole, úkol, patička menu) – kopie kreslení ze [SubtitleOverlay]
 * (tam je soukromá): bílý kotouč se znakem z čar (× ○ □ △), L1 / R1 / L2 / R2 bílý zaoblený obdélník s textem, páčka
 * L / R se čtyřmi šipkami. [dim] = neaktivní položka – podklad jako v aplikaci v TV (#8C7C4C).
 */
internal class DisplayIconSpan(private val icons: List<String>, private val dim: Boolean) : android.text.style.ReplacementSpan() {
    private val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL }
    private val line = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
    }
    private val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val face = if (dim) Color.rgb(0x8C, 0x7C, 0x4C) else Color.WHITE

    private fun shoulder(icon: String) = icon.length == 2 && !cz.recaption.core.ButtonIcons.stick(icon)
    private fun width(icon: String, d: Float) = if (shoulder(icon)) d * 1.6f else d

    override fun getSize(paint: android.graphics.Paint, text: CharSequence?, start: Int, end: Int, fm: android.graphics.Paint.FontMetricsInt?): Int {
        val d = paint.textSize * 1.05f
        return Math.ceil(icons.sumOf { (paint.textSize * 0.4f + width(it, d)).toDouble() }).toInt()
    }

    override fun draw(canvas: android.graphics.Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int,
                      paint: android.graphics.Paint) {
        val d = paint.textSize * 1.05f
        val cy = y - paint.textSize * 0.36f
        val dark = Color.rgb(0x1A, 0x1A, 0x1A)
        fill.color = face
        line.color = dark
        line.strokeWidth = maxOf(1.5f, d * 0.11f)
        var left = x
        for (icon in icons) {
            left += paint.textSize * 0.4f
            val w = width(icon, d)
            val cx = left + w / 2f
            if (shoulder(icon)) {
                val h = d * 0.84f
                canvas.drawRoundRect(android.graphics.RectF(left, cy - h / 2f, left + w, cy + h / 2f), h * 0.3f, h * 0.3f, fill)
                label.color = dark
                label.textSize = d * 0.58f
                canvas.drawText(icon, cx, cy + label.textSize * 0.36f, label)
            } else {
                canvas.drawCircle(cx, cy, d / 2f, fill)
                val r = d * 0.23f
                when (icon) {
                    "x" -> { canvas.drawLine(cx - r, cy - r, cx + r, cy + r, line); canvas.drawLine(cx - r, cy + r, cx + r, cy - r, line) }
                    "o" -> canvas.drawCircle(cx, cy, d * 0.26f, line)
                    "s" -> canvas.drawRect(cx - d * 0.235f, cy - d * 0.235f, cx + d * 0.235f, cy + d * 0.235f, line)
                    "t" -> canvas.drawPath(android.graphics.Path().apply {
                        moveTo(cx, cy - d * 0.27f); lineTo(cx + d * 0.26f, cy + d * 0.18f); lineTo(cx - d * 0.26f, cy + d * 0.18f); close()
                    }, line)
                    cz.recaption.core.ButtonIcons.LEFT_STICK, cz.recaption.core.ButtonIcons.RIGHT_STICK -> {
                        label.color = dark
                        label.textSize = d * 0.5f
                        canvas.drawText(icon.substring(0, 1), cx, cy + label.textSize * 0.36f, label)
                        fill.color = dark
                        val a = d * 0.42f; val s = d * 0.075f
                        for (k in 0 until 4) {
                            val (ux, uy) = when (k) { 0 -> 0f to -1f; 1 -> 1f to 0f; 2 -> 0f to 1f; else -> -1f to 0f }
                            val tx = cx + ux * a; val ty = cy + uy * a
                            canvas.drawPath(android.graphics.Path().apply {
                                moveTo(tx, ty)
                                lineTo(tx - ux * s * 1.4f - uy * s * 1.4f, ty - uy * s * 1.4f + ux * s * 1.4f)
                                lineTo(tx - ux * s * 1.4f + uy * s * 1.4f, ty - uy * s * 1.4f - ux * s * 1.4f)
                                close()
                            }, fill)
                        }
                        fill.color = face
                    }
                }
            }
            left += w
        }
    }
}
