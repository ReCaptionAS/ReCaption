package cz.recaption

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import cz.recaption.core.DiagLog
import cz.recaption.core.ReportUpload
import cz.recaption.core.SnapBatches
import cz.recaption.core.TvSender
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * „Poslat vývojáři“: hlášení o stavu (a případně jedna dávka snímků ze hry) jako ZIP na úložiště vývojáře,
 * výsledkem je kód (`K7M2-QX9P`), který hráč pošle majiteli. Otevírá se z obrazovky hlášení ([DiagActivity])
 * a z ⚙ → Obecné (dávky snímků jen tester). Adresa serveru je na stránkách s pomocí (`hlaseni.json`,
 * [ReportUpload.CONFIG_URL]) a čte se až při otevření dialogu. Logika a smlouva se serverem: core/ReportUpload.kt.
 *
 * Jeden dialog, jehož obsah se mění po krocích: zjišťování → volba (jen hlášení / hlášení + dávka) → potvrzení
 * → průběh (příprava, odesílání podle bajtů) → kód s Kopírovat / Sdílet, nebo chyba se Zkusit znovu.
 * Všechno jde ovladačem (tlačítka a řádky jsou focusovatelné). Práce běží ve vlákně a jde zrušit
 * (Zrušit / Zpět zavře dialog). ZIP je jediný soubor v `cacheDir/odeslani`, po odeslání se smaže.
 */
class ReportSender private constructor(
    private val a: Activity, private val ui: Ui, private val reportText: String?,
    /** Zkratka z Domů: bez volby a potvrzení rovnou poslední hotová dávka s hlášením ([sendLatest]). */
    private val direct: Boolean = false,
    /** Po zavření dialogu (hlavní vlákno) – Domů se překreslí (odeslaná dávka je pryč). */
    private val onClose: (() -> Unit)? = null,
    /** Spuštěno podržením tlačítka ([holdImportant]) – odeslání s hvězdičkou. */
    startImportant: Boolean = false,
) {

    companion object {
        /** Jak dlouho smí odesílání stát bez jediného odeslaného bajtu, než se vzdá (chyba sítě, Zkusit znovu). */
        private const val STALL_MS = 45_000L
        /** Historie ručních odeslání a kód naposledy odeslaného ([cz.recaption.core.ReportThrottle]). */
        private const val THROTTLE_PREFS = "odesilani"
        const val IMPORTANT_HOLD_MS = 2000L

        /**
         * Skrytá hvězdička (28. 11. 2026, přání majitele – dřív jen podržení Odeslat v dialogu): podržení tlačítka, kterým
         * se odesílání spouští (Domů / ⚙ Odeslat, Poslat vývojáři, i Odeslat v dialogu), na [IMPORTANT_HOLD_MS] = krátké
         * zavibrování a [go] (odeslání jako důležité); obyčejné klepnutí pak už neproběhne. Krátké klepnutí beze změny.
         */
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        fun holdImportant(v: View, go: () -> Unit) {
            val main = Handler(Looper.getMainLooper())
            var held = false
            val hold = Runnable { held = true; v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); go() }
            v.setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { held = false; main.postDelayed(hold, IMPORTANT_HOLD_MS) }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        main.removeCallbacks(hold)
                        // po podržení klepnutí spolknout (jinak by se odeslání spustilo podruhé / otevřel dialog)
                        if (held) { held = false; v.isPressed = false; return@setOnTouchListener true }
                    }
                }
                false
            }
        }

        /** Právě otevřený dialog – druhý se neotevře (jeden soubor ZIP, jedno odesílání). */
        @Volatile private var open: ReportSender? = null

        /** Otevře dialog. [reportText] = už sestavené hlášení (obrazovka hlášení); null = sestaví se při odeslání. */
        /**
         * Je otevřený dialog této obrazovky? Dialog po zaniklé obrazovce (otočení telefonu, obrazovka vytvořená znovu)
         * se zavře a nepočítá – dřív blokoval nový („Odeslat nic nedělá“) a okna se hromadila až do pádu
         * „window count is over max“ (1.00-rc21, telefon na šířku).
         */
        private fun busy(a: Activity): Boolean {
            val o = open ?: return false
            if (o.a !== a || o.a.isFinishing || o.a.isDestroyed) { o.close(); if (open === o) open = null; return false }
            return o.dialog?.isShowing == true
        }

        /** Obrazovka zaniká: její dialog zavřít (jinak by po ní zůstalo viset okno). */
        fun closeFor(a: Activity) { open?.takeIf { it.a === a }?.let { it.close(); if (open === it) open = null } }

        /** [prefill] = předvyplněný popis (Odpovědět na odpověď vývojáře: „Re: K7M2-QX9P“). */
        fun open(a: Activity, ui: Ui, reportText: String? = null, important: Boolean = false, prefill: String? = null) {
            if (busy(a)) return
            ReportSender(a, ui, reportText, startImportant = important).also { open = it; if (prefill != null) it.descDraft = prefill }.start()
        }

        /**
         * Zkratka z Domů (řádek Snímky, přání majitele 22. 11. 2026 – „dělám to pořád dokola“): poslední hotová dávka
         * snímků s hlášením hned po zjištění serveru, bez volby a potvrzení; pak kód se Zkopírovat jako obvykle.
         * Bez hotové dávky jde jen hlášení. [onClose] = po zavření dialogu.
         */
        fun sendLatest(a: Activity, ui: Ui, important: Boolean = false, onClose: (() -> Unit)? = null) {
            if (busy(a)) return
            ReportSender(a, ui, null, direct = true, onClose = onClose, startImportant = important).also { open = it }.start()
        }

    }

    /** Vlastní soubor každého dialogu – úklid zavřeného dialogu nesmaže balík nově otevřeného (0.97.69). */
    private val zipName = "ReCaption-balik-${System.nanoTime()}.zip"
    private fun zipFile(c: Context) = File(File(c.cacheDir, "odeslani"), zipName)

    private val main = Handler(Looper.getMainLooper())
    private val cancel = AtomicBoolean(false)
    private val phone = a.resources.configuration.screenWidthDp in 1 until 600
    private val box = ui.vbox().apply {
        setBackgroundColor(Theme.BG)
        setPadding(ui.dp(22), ui.dp(18), ui.dp(22), ui.dp(14))
    }
    private var dialog: AlertDialog? = null
    @Volatile private var conn: HttpURLConnection? = null
    @Volatile private var cfg: ReportUpload.Config? = null
    private var batches: List<SnapBatches.Info> = emptyList()
    @Volatile private var lastBar = -1
    /** Nepovinný popis od testera (⚙ → Poslat vývojáři), ať se nezapomene při Zkusit znovu. */
    private var descDraft = ""
    /** Skrytá hvězdička (27. 11. 2026, přání majitele): podržení tlačítka odeslání 2 s ([holdImportant]) pošle hlášení
     *  jako důležité. Nikde se nenabízí – ví o ní jen majitel. Takové odeslání nebrzdí ani pojistka proti zahlcení. */
    private var important = startImportant.also { if (it) DiagLog.add("SEND|podrženo – s hvězdičkou") }
    /** Kategorie situace (multi-select, výchozí všechny), ať se nezapomenou při Zkusit znovu. */
    // výchozí nic (přání majitele 27. 11. 2026) – neoznačené = „-“; „Vše“ označí / odznačí všechny najednou
    private var categories: MutableSet<ReportUpload.Category> = mutableSetOf()

    private fun t(k: String) = a.tx(k)
    private val alive: Boolean get() = dialog?.isShowing == true && !a.isFinishing && !cancel.get()
    private fun onMain(f: () -> Unit) = main.post { if (alive) f() }

    private fun start() {
        dialog = try {
            AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setView(android.widget.ScrollView(a).apply { addView(box) })
                .setCancelable(true)
                .setOnDismissListener { stop() }
                .show()
                .also {
                    // políčko popisu přibude až po otevření: bez toho AlertDialog nastaví „bez klávesnice“
                    // a klepnutí do políčka klávesnici neotevře (Samsung S20 FE, 26. 11. 2026)
                    it.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                    it.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                }
        } catch (e: Throwable) {
            // dialog se neotevřel (např. plný strop oken procesu) – dřív tiše „nic se nestalo“; teď aspoň zpráva a řádek v záznamu
            open = null
            log("dialog se neotevřel: ${e.javaClass.simpleName} ${e.message ?: ""} · oken přes hru ${OverlayWindows.count()}".trim())
            try { Toast.makeText(a, t("snd_e_fail"), Toast.LENGTH_LONG).show() } catch (_: Throwable) {}
            return
        }
        check()
    }

    /** Dialog zavřený (Zrušit, Zavřít, Zpět): práce skončí, rozepsaný ZIP se smaže. */
    private fun stop() {
        cancel.set(true)
        conn?.let { c -> Thread({ try { c.disconnect() } catch (_: Throwable) {} }, "tp-odeslani-stop").start() }
        Thread({ try { zipFile(a).delete() } catch (_: Throwable) {} }, "tp-odeslani-uklid").start()
        if (open === this) open = null
        onClose?.let { f -> main.post { if (!a.isFinishing) f() } }
    }

    private fun close() { try { dialog?.dismiss() } catch (_: Throwable) {} }

    // ---------------- obsah dialogu ----------------

    /** Nový obsah: nadpis, řádky a dole tlačítka; [focus] dostane výběr ovladače. */
    private fun page(vararg rows: View, buttons: List<View>, focus: View? = null) {
        box.removeAllViews()
        box.addView(ui.text(t("snd_btn"), if (phone) 20f else 24f, Theme.TEXT, bold = true))
        rows.forEach { v -> box.addView(v, (v.layoutParams as? LinearLayout.LayoutParams) ?: ui.lp(top = 12)) }
        val bar = ui.hbox()
        buttons.forEachIndexed { i, b ->
            bar.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { if (i > 0) leftMargin = ui.dp(12) })
        }
        box.addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(bar) }, ui.lp(top = 18))
        (focus ?: buttons.firstOrNull())?.let { f -> f.post { f.requestFocus() } }
    }

    private fun line(text: String, size: Float = 16f, color: Int = Theme.TEXT, top: Int = 12) =
        ui.text(text, size, color).apply { layoutParams = ui.lp(top = top) }

    private fun bar(f: Float?) = ui.progress(f).apply { (layoutParams as? LinearLayout.LayoutParams)?.topMargin = ui.dp(14) }

    private fun cancelButton() = ui.button(t("lg_cancel")) { close() }
    private fun closeButton() = ui.button(t("dg_close")) { close() }

    // ---------------- 1. zjištění serveru a dávek ----------------

    private fun check() {
        page(line(t("snd_checking")), bar(null), buttons = listOf(cancelButton()))
        val ctx = a.applicationContext
        Thread({
            var problem: String? = null
            try {
                val text = get(ReportUpload.CONFIG_URL)
                cfg = ReportUpload.config(text)
                if (cfg == null) problem = ReportUpload.E_OFF
            } catch (_: IOException) { problem = ReportUpload.E_NET }
            catch (_: Throwable) { problem = ReportUpload.E_OFF }
            // těsně po Stop záznamu snímků může dávka ještě dopisovat poslední snímek a index – počkat (ukazatel „Zjišťování“ běží)
            try { SnapRecorder.settle() } catch (_: Throwable) {}
            if (cancel.get()) return@Thread
            // dávky snímků (záznam snímků je od 1.00-rc19 v Experimentální pro všechny)
            val list = try { ReportUpload.offered(SnapBatches.scan(SnapRecorder.root(ctx)), SnapRecorder.recording) } catch (_: Throwable) { emptyList() }
            val p = problem
            onMain {
                batches = list
                if (p != null) failed(p, retry = p == ReportUpload.E_NET) { check() }
                // zkratka z Domů: nejnovější dávka bez výběru, ale s popisem a výběrem oblastí (přání majitele 26. 11. 2026)
                else if (direct) confirm(list.firstOrNull())
                else choose()
            }
        }, "tp-odeslani-server").apply { isDaemon = true; start() }
    }

    /** Text z adresy (nejvýš [ReportUpload.MAX_ANSWER] znaků); null = soubor není (jiný stav než 200). */
    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        return try {
            if (c.responseCode != 200) null else readSome(c.inputStream)
        } finally { c.disconnect() }
    }

    private fun readSome(s: java.io.InputStream?): String? = s?.use { inp ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (out.size() <= ReportUpload.MAX_ANSWER) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
        if (out.size() > ReportUpload.MAX_ANSWER) null else out.toString("UTF-8")
    }

    // ---------------- 2. volba a potvrzení ----------------

    private fun batchLabel(b: SnapBatches.Info): String =
        t("snd_snaps").replace("%n", b.n.toString()).replace("%c", b.snaps.toString())
            .replace("%t", SimpleDateFormat("d. M. HH:mm", Locale.ROOT).format(Date(b.start)))

    private fun choose() {
        if (batches.isEmpty()) { confirm(null); return }
        val rows = mutableListOf<View>()
        rows += ui.settingRow(t("snd_only"), "›") { confirm(null) }.apply { layoutParams = ui.lp(top = 14) }
        batches.forEach { b -> rows += ui.settingRow(batchLabel(b), "›") { confirm(b) }.apply { layoutParams = ui.lp(top = 8) } }
        page(*rows.toTypedArray(), buttons = listOf(cancelButton()), focus = rows.first())
    }

    private fun confirm(b: SnapBatches.Info?) {
        // zkratka z Domů (direct) odesílá rovnou bez tohoto kroku - popis tam nejde napsat, kategorie zůstanou výchozí (všechny)
        val what = if (b == null) t("snd_confirm")
            else t("snd_confirm_snaps").replace("%n", b.n.toString()).replace("%c", b.snaps.toString())
        val desc = EditText(a).apply {
            setText(descDraft)
            hint = t("snd_desc_hint")
            minLines = 2; maxLines = 5
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setTextColor(Theme.TEXT)
            setHintTextColor(Theme.MUTED)
            textSize = 15f
            background = ui.focusBg(Theme.CARD)
            setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12))
            tag = "snddesc"
        }.apply { layoutParams = ui.lp(top = 10) }
        val marks = HashMap<ReportUpload.Category, TextView>()
        val catRows = ReportUpload.Category.values().map { categoryRow(it, marks) }
        val allRow = allCategoriesRow(marks)
        val send = ui.button(t("snd_send"), primary = true) { descDraft = desc.text.toString(); send(b) }
        holdImportant(send) { if (!important) { important = true; log("podrženo – s hvězdičkou") }; descDraft = desc.text.toString(); send(b) }
        page(line(what), desc, line(t("snd_cat_h"), 14f, Theme.MUTED, top = 14),
            allRow, *catRows.toTypedArray(), line(t("snd_private"), 14f, Theme.MUTED, top = 8),
            line(t("snd_reply"), 14f, Theme.MUTED, top = 4),
            buttons = listOf(send, cancelButton()), focus = desc)
    }

    /** Řádek kategorie situace (multi-select): klepnutím se zaškrtne/odškrtne, bez překreslení celé stránky. */
    private var allMark: TextView? = null

    private fun paintMark(mark: TextView, on: Boolean) {
        mark.text = if (on) "✔" else "○"
        mark.setTextColor(if (on) Theme.OK else Theme.MUTED)
    }

    /** „Vše“: když nejsou označené všechny, označí všechny, jinak všechny odznačí. */
    private fun allCategoriesRow(marks: Map<ReportUpload.Category, TextView>): LinearLayout {
        val all = ReportUpload.Category.ALL
        val mark = ui.text("", 16f).apply { layoutParams = LinearLayout.LayoutParams(ui.dp(26), LinearLayout.LayoutParams.WRAP_CONTENT) }
        paintMark(mark, categories.containsAll(all))
        allMark = mark
        val row = ui.hbox().apply {
            isFocusable = true; isClickable = true
            background = ui.focusBg(Theme.CARD)
            setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10))
            addView(mark)
            addView(ui.text(t("snd_cat_all"), 16f, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        row.setOnClickListener {
            if (categories.containsAll(all)) categories.clear() else categories.addAll(all)
            paintMark(mark, categories.containsAll(all))
            marks.forEach { (c, m) -> paintMark(m, c in categories) }
        }
        return row.apply { layoutParams = ui.lp(top = 4) }
    }

    private fun categoryRow(cat: ReportUpload.Category, marks: MutableMap<ReportUpload.Category, TextView>): LinearLayout {
        val mark = ui.text(if (cat in categories) "✔" else "○", 16f, if (cat in categories) Theme.OK else Theme.MUTED)
            .apply { layoutParams = LinearLayout.LayoutParams(ui.dp(26), LinearLayout.LayoutParams.WRAP_CONTENT) }
        marks[cat] = mark
        val label = ui.text(t("snd_cat_" + cat.key), 16f)
        val row = ui.hbox().apply {
            isFocusable = true; isClickable = true
            background = ui.focusBg(Theme.CARD)
            setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10))
            addView(mark)
            addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        row.setOnClickListener {
            if (cat in categories) categories.remove(cat) else categories.add(cat)
            paintMark(mark, cat in categories)
            allMark?.let { paintMark(it, categories.containsAll(ReportUpload.Category.ALL)) }
        }
        return row.apply { layoutParams = ui.lp(top = 4) }
    }

    // ---------------- 3. příprava a odeslání ----------------

    /** Hotový balík: soubor, druh a kolik snímků z kolika (zmenšené?). */
    private class Packed(val file: File, val kind: String, val sent: Int, val total: Int, val shrunk: Boolean, val batch: SnapBatches.Info? = null)

    private fun progress(key: String, f: Float?) {
        val pct = ((f ?: 0f) * 100).toInt()
        page(line(t(key).replace("%p", pct.toString())), bar(f), buttons = listOf(cancelButton()))
    }

    private fun send(b: SnapBatches.Info?) {
        val c = cfg ?: return
        lastBar = -1
        progress("snd_packing", if (b == null) null else 0f)
        val ctx = a.applicationContext
        // pojistka proti zahlcení (od 1.4-rc22): nad limit se jen tváří odeslaně – kód naposledy odeslaného hlášení
        val sp = ctx.getSharedPreferences(THROTTLE_PREFS, Context.MODE_PRIVATE)
        val lastCode = sp.getString("posledni_kod", null)
        // dávka snímků bez limitu (přání majitele 27. 11. 2026) – brzdí se jen hlášení bez snímků
        if (b == null && !important && lastCode != null && !cz.recaption.core.ReportThrottle.allowed(sp.getString("historie", null), System.currentTimeMillis())) {
            log("omezeno – nic se neposlalo")
            main.postDelayed({
                if (alive && !cancel.get()) done(ReportUpload.Answer(lastCode, ReportUpload.DEFAULT_DAYS, null),
                    Packed(File(""), ReportUpload.KIND_REPORT, 0, 0, false))
            }, 2500)
            return
        }
        Thread({
            val packed = try { pack(ctx, c, b) } catch (_: Throwable) { null }
            if (cancel.get()) { packed?.file?.delete(); return@Thread }
            if (packed == null) { log("chyba balíku"); onMain { failed(ReportUpload.E_PACK, retry = true) { again(b) } }; return@Thread }
            val ans = try { upload(c, packed.file, packed.kind) } catch (_: Throwable) { ReportUpload.error(ReportUpload.E_NET) }
            val size = packed.file.length()
            try { packed.file.delete() } catch (_: Throwable) {}
            if (cancel.get()) return@Thread
            log(if (ans.ok) "ok ${packed.kind} $size B · snímky ${packed.sent}/${packed.total}" else "chyba ${ans.error}")
            // kód si appka pamatuje kvůli odpovědi vývojáře (DevReplyCheck – ptá se jen na své kódy)
            if (ans.ok) DevReplyCheck.remember(ctx, ans.code)
            if (ans.ok && b == null) sp.edit().putString("historie", cz.recaption.core.ReportThrottle.record(sp.getString("historie", null),
                System.currentTimeMillis())).putString("posledni_kod", ans.code).apply()
            // odeslaná dávka v telefonu zůstávat nemá (přání majitele 22. 11. 2026) – vývojář ji má ve schránce
            val deleted = ans.ok && packed.kind == ReportUpload.KIND_SNAPS && b != null &&
                (try { SnapRecorder.delete(ctx, b.n) } catch (_: Throwable) { 0 }) > 0
            onMain {
                if (ans.ok) done(ans, packed, deleted)
                // moc velké → zpět na volbu (jen hlášení); ostatní → stejná volba znovu
                else failed(ans.error ?: ReportUpload.E_FAIL, retry = ans.error != ReportUpload.E_LIMIT) {
                    if (ans.error == ReportUpload.E_BIG) choose() else again(b)
                }
            }
        }, "tp-odeslani").apply { isDaemon = true; start() }
    }

    /** Zkusit znovu: ze zkratky rovnou odeslat, jinak zpět na potvrzení. */
    private fun again(b: SnapBatches.Info?) = confirm(b)

    private fun log(msg: String) = DiagLog.add("SEND|$msg")

    /** Průběh z vlákna – na hlavní vlákno jen po celých procentech. */
    private fun progressLater(key: String, f: Float) {
        val pct = (f * 100).toInt()
        if (pct == lastBar) return
        lastBar = pct
        onMain { progress(key, f) }
    }

    /** Počítá zapsané bajty (pojistka limitu). */
    private class Counting(out: OutputStream) : FilterOutputStream(out) {
        var count = 0L
        override fun write(b: Int) { out.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
    }

    /** Popis od testera (ořízlý na 1000 znaků; je to volný text, proto přes [cz.recaption.core.Redact] stejně jako zbytek hlášení). */
    private fun desc(ctx: Context): String? = descDraft.trim().take(1000).takeIf { it.isNotEmpty() }
        ?.let { cz.recaption.core.Redact.clean(it, DiagReport.secrets(ctx)) }

    private fun pack(ctx: Context, c: ReportUpload.Config, b: SnapBatches.Info?): Packed? {
        val base = reportText ?: DiagReport.build(ctx).full
        val descText = desc(ctx)
        val text = (descText?.let { "Popis od testera: $it\n\n$base" } ?: base).toByteArray(Charsets.UTF_8)
        val file = zipFile(ctx)
        file.parentFile?.mkdirs()
        // zbytky po spadlých odesláních (starší než hodina); balík jiného otevřeného dialogu ne
        val stale = System.currentTimeMillis() - 3_600_000L
        file.parentFile?.listFiles()?.forEach { if (it != file && it.lastModified() < stale) it.delete() }

        val dir = b?.let { SnapBatches.find(SnapRecorder.root(ctx), it.n) }
        val index = dir?.let { File(it, SnapBatches.INDEX) }?.takeIf { it.isFile }
        val snaps = (dir?.listFiles() ?: emptyArray()).filter { it.isFile && SnapBatches.isSnap(it.name) }.sortedBy { it.name }
        val sizes = snaps.map { it.length() }
        val fixed = text.size + (index?.length() ?: 0L) + 2048 + 3 * ReportUpload.ENTRY_OVERHEAD

        // plán: celé dávky beze změny → zmenšené snímky → každý n-tý (poměr zmenšení změřený na pár snímcích)
        var plan = ReportUpload.plan(sizes, fixed, c.maxBytes, null)
        if (!plan.all) {
            val sample = listOf(0, snaps.size / 2, snaps.size - 1).distinct().filter { it in snaps.indices }
            val shrunk = sample.mapNotNull { i -> shrink(snaps[i])?.let { sizes[i] to it.size.toLong() } }
            ReportUpload.ratio(shrunk.map { it.first }, shrunk.map { it.second })?.let { r -> plan = ReportUpload.plan(sizes, fixed, c.maxBytes, r) }
        }
        if (cancel.get()) return null

        var sent = 0
        var shrunkAny = false
        FileOutputStream(file).use { fos ->
            val counting = Counting(fos.buffered(64 * 1024))
            val z = ZipOutputStream(counting)
            fun put(name: String, data: ByteArray, compress: Boolean) {
                z.setLevel(if (compress) Deflater.DEFAULT_COMPRESSION else Deflater.NO_COMPRESSION)
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
            put(ReportUpload.ZIP_REPORT, text, true)
            if (index != null) put(ReportUpload.ZIP_SNAPS + SnapBatches.INDEX, index.readBytes(), true)
            plan.picked.forEachIndexed { k, i ->
                if (cancel.get()) return null
                val f = snaps[i]
                var data = if (plan.shrink) shrink(f) else null
                if (data == null || data.size >= sizes[i]) data = try { f.readBytes() } catch (_: IOException) { null } else shrunkAny = true
                z.flush()
                if (data != null && ReportUpload.fits(counting.count, data.size.toLong(), c.maxBytes)) {
                    put(ReportUpload.ZIP_SNAPS + f.name, data, false)
                    sent++
                }
                progressLater("snd_packing", (k + 1f) / plan.picked.size)
            }
            put(ReportUpload.ZIP_INFO, info(ctx, b, sent, snaps.size, shrunkAny, plan.step, descText).toByteArray(Charsets.UTF_8), true)
            z.finish()
            z.flush()
        }
        if (file.length() > c.maxBytes) { file.delete(); return null }
        return Packed(file, if (b != null && sent > 0) ReportUpload.KIND_SNAPS else ReportUpload.KIND_REPORT, sent, snaps.size, shrunkAny,
            b?.takeIf { sent > 0 })
    }

    /** Snímek zmenšený na delší stranu [ReportUpload.SHRINK_W] a JPEG [ReportUpload.SHRINK_QUALITY]; null = nejde. */
    private fun shrink(f: File): ByteArray? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        val long = maxOf(o.outWidth, o.outHeight)
        if (long <= 0) null else {
            var sample = 1
            while (long / (sample * 2) >= ReportUpload.SHRINK_W) sample *= 2
            val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            if (bmp == null) null else {
                val l = maxOf(bmp.width, bmp.height)
                val out = if (l > ReportUpload.SHRINK_W) {
                    val s = ReportUpload.SHRINK_W.toFloat() / l
                    Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * s).toInt()), maxOf(1, (bmp.height * s).toInt()), true)
                } else bmp
                val bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, ReportUpload.SHRINK_QUALITY, it) }.toByteArray()
                if (out !== bmp) out.recycle()
                bmp.recycle()
                bytes
            }
        }
    } catch (_: Throwable) { null }

    /** `info.json`: verze, zařízení, nastavení (nic osobního). */
    private fun info(c: Context, b: SnapBatches.Info?, sent: Int, total: Int, shrunk: Boolean, step: Int, popis: String?): String {
        val tv = TvSender.lastSeen?.announce
        return ReportUpload.infoJson(listOf(
            "popis" to popis,
            "verze" to BuildInfo.VERSION.removePrefix("verze "),
            "verzeKod" to BuildInfo.VERSION_CODE,
            "cas" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date()),
            "zarizeni" to (Build.MANUFACTURER + " " + Build.MODEL),
            "androidSdk" to Build.VERSION.SDK_INT,
            "jeTv" to Prefs.isTv(c),
            "typTv" to Prefs.tvType(c).key,
            "konzole" to Prefs.console(c).code,
            "hra" to Prefs.gameId(c),
            "jazykPrekladu" to Prefs.lang(c).code,
            "jazykAplikace" to Prefs.uiLang(c).code,
            "tvPlatforma" to tv?.platform,
            "tvVerze" to tv?.version,
            "davka" to b?.name,
            "snimkuPoslano" to sent,
            "snimkuCelkem" to total,
            "snimkyZmensene" to shrunk,
            "snimkyKazdyNty" to step.coerceAtMost(maxOf(1, total)),
            "kategorie" to ReportUpload.Category.serialize(categories),
        ))
    }

    /** Hodnota do hlavičky HTTP: bez konců řádků (hlavička by se tím rozbila) a oříznutá na [ReportUpload.HEADER_MAX]. */
    private fun headerSafe(s: String?): String? =
        s?.trim()?.filter { it.code >= 32 }?.take(ReportUpload.HEADER_MAX)?.takeIf { it.isNotEmpty() }

    private fun upload(c: ReportUpload.Config, file: File, kind: String): ReportUpload.Answer {
        val len = file.length()
        val h = URL(c.uploadUrl).openConnection() as HttpURLConnection
        conn = h
        try {
            h.requestMethod = "POST"
            h.doOutput = true
            h.useCaches = false
            h.instanceFollowRedirects = false
            h.connectTimeout = 15000
            h.readTimeout = 90000
            h.setFixedLengthStreamingMode(len)
            h.setRequestProperty("Content-Type", "application/zip")
            h.setRequestProperty(ReportUpload.HEADER_VERSION, BuildInfo.VERSION_CODE.toString())
            h.setRequestProperty(ReportUpload.HEADER_KIND, kind)
            val ctx = a.applicationContext
            val tv = TvSender.lastSeen?.announce
            headerSafe(Build.MANUFACTURER + " " + Build.MODEL)?.let { h.setRequestProperty(ReportUpload.HEADER_DEVICE, it) }
            headerSafe(Prefs.tvType(ctx).key)?.let { h.setRequestProperty(ReportUpload.HEADER_TV_TYPE, it) }
            headerSafe(listOfNotNull(tv?.platform, tv?.version).joinToString(" "))?.let { h.setRequestProperty(ReportUpload.HEADER_TV_INFO, it) }
            headerSafe(Prefs.gameId(ctx).takeIf { it != "all" })?.let { h.setRequestProperty(ReportUpload.HEADER_GAME, it) }
            headerSafe(ReportUpload.Category.serialize(categories))?.let { h.setRequestProperty(ReportUpload.HEADER_CATEGORY, it) }
            if (important) h.setRequestProperty(ReportUpload.HEADER_IMPORTANT, "1")
            progressLater("snd_sending", 0f)
            // zápis do sítě nemá časový limit (readTimeout platí jen pro odpověď): když se odesílání zadrhne (Wi-Fi zároveň nese
            // obraz hry), stálo by na stejném procentu klidně čtvrt hodiny. Po STALL_MS bez pohybu se spojení zavře → chyba sítě
            // se „Zkusit znovu“.
            val moved = java.util.concurrent.atomic.AtomicLong(android.os.SystemClock.elapsedRealtime())
            val sent = AtomicBoolean(false)
            Thread({
                while (conn === h && !sent.get() && !cancel.get()) {
                    try { Thread.sleep(2000) } catch (_: InterruptedException) { return@Thread }
                    if (conn === h && !sent.get() && android.os.SystemClock.elapsedRealtime() - moved.get() > STALL_MS) {
                        log("odesílání stojí ${STALL_MS / 1000} s – ruším")
                        try { h.disconnect() } catch (_: Throwable) {}
                        return@Thread
                    }
                }
            }, "tp-odeslani-hlidac").apply { isDaemon = true; start() }
            h.outputStream.use { out ->
                file.inputStream().use { inp ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        if (cancel.get()) throw IOException("zrušeno")
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        moved.set(android.os.SystemClock.elapsedRealtime())
                        progressLater("snd_sending", if (len > 0) done.toFloat() / len else 1f)
                    }
                }
            }
            sent.set(true)
            val status = h.responseCode
            val body = try { readSome(if (status < 400) h.inputStream else h.errorStream) } catch (_: IOException) { null }
            return ReportUpload.answer(status, body)
        } finally {
            conn = null
            h.disconnect()
        }
    }

    // ---------------- 4. výsledek ----------------

    private fun done(ans: ReportUpload.Answer, p: Packed, deleted: Boolean = false) {
        val code = ReportUpload.display(ans.code ?: return)
        val rows = mutableListOf<View>(
            line(t("snd_done"), 16f, Theme.MUTED),
            ui.text(code, if (phone) 34f else 44f, Theme.OK, bold = true).apply {
                letterSpacing = 0.08f
                setTextIsSelectable(false)
                layoutParams = ui.lp(top = 6)
            },
            line(t("snd_valid").replace("%d", ans.days.toString()), 14f, Theme.MUTED, top = 4),
        )
        // která dávka a kdy byla nahraná (od 0.97.130, přání majitele – „snímky nikde nepíšou čas“)
        p.batch?.let { rows += line(batchLabel(it), 14f, Theme.MUTED, top = 4) }
        if (p.kind == ReportUpload.KIND_SNAPS && (p.sent < p.total || p.shrunk)) {
            val part = t("snd_part").replace("%a", p.sent.toString()).replace("%b", p.total.toString()) +
                (if (p.shrunk) " · " + t("snd_small") else "")
            rows += line(part, 14f, Theme.MUTED, top = 4)
        }
        // zkopírovat = hotovo: okno se zavře (přání majitele 22. 11. 2026), kód je ve schránce a potvrdí ho krátká hláška
        if (deleted) rows += line(t("snd_deleted"), 14f, Theme.MUTED, top = 4)
        rows += line(t("snd_reply"), 14f, Theme.MUTED, top = 4)
        val copy = ui.button(t("zz_copy"), primary = true) { copy(code); close() }
        val share = ui.button(t("zz_share")) { share(code) }
        page(*rows.toTypedArray(), buttons = listOf(copy, share, closeButton()), focus = copy)
    }

    private fun failed(key: String, retry: Boolean, again: () -> Unit) {
        val buttons = mutableListOf<View>()
        if (retry) buttons += ui.button(t("snd_retry"), primary = true) { again() }
        buttons += closeButton()
        page(line(t(key), 17f, if (key == ReportUpload.E_OFF) Theme.MUTED else Theme.WARN), buttons = buttons)
    }

    private fun copy(code: String) {
        try {
            val cm = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("ReCaption", code))
            Toast.makeText(a, t("snd_copied"), Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
            Toast.makeText(a, t("zz_noshare"), Toast.LENGTH_LONG).show()
        }
    }

    private fun share(code: String) {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, t("snd_share_text").replace("%s", code))
            }
            a.startActivity(Intent.createChooser(send, t("zz_share")))
        } catch (_: Throwable) {
            Toast.makeText(a, t("zz_noshare"), Toast.LENGTH_LONG).show()
        }
    }
}
