package cz.recaption

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * Otevření webové stránky. Verze z webu: vždy prohlížeč, beze změny. Verze z Google Play na televizi ([Obchod.play]
 * a [NetInfo.isTvDevice]): prohlížeč se neotevírá (požadavek Googlu na aplikace pro TV, „TV-WB“ – televize ho často
 * nemá), místo toho okno se čtverečkem a adresou pro telefon. Týká se jen adres http(s); odkazy do jiných aplikací
 * (apps2samsung:, recaption:) jdou dál jako dřív.
 */
object WebOdkaz {
    /** Pojistka pro všechna místa najednou – i ta, která na TV ukazují čtvereček sama a sem se nedostanou. */
    fun bezProhlizece(a: Activity, url: String): Boolean =
        Obchod.play && (url.startsWith("http://") || url.startsWith("https://")) && NetInfo.isTvDevice(a)

    /** Otevře [url]; chyby (žádný prohlížeč) hází dál jako dřív `startActivity`, ať volající zachová svou reakci. */
    fun otevrit(a: Activity, url: String, flags: Int = 0) {
        if (bezProhlizece(a, url)) { ukazat(a, url); return }
        a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(flags))
    }

    private fun ukazat(a: Activity, url: String) {
        val ui = Ui(a)
        val box = ui.vbox().apply { setBackgroundColor(Theme.BG); setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(8)) }
        QrImage.bitmap(url)?.let { qr ->
            box.addView(ImageView(a).apply { setImageBitmap(qr); setBackgroundColor(android.graphics.Color.WHITE); setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8)) },
                LinearLayout.LayoutParams(ui.dp(220), ui.dp(220)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
        box.addView(ui.text(a.tx("web_qr_note"), 16f, Theme.TEXT), ui.lp(top = 12))
        box.addView(ui.text(url, 13f, Theme.MUTED), ui.lp(top = 6))
        try {
            AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setView(box)
                .setPositiveButton(a.tx("ok")) { d, _ -> d.dismiss() }.show()
        } catch (_: Exception) {}
    }
}
