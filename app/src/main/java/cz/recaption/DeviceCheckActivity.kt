package cz.recaption

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import cz.recaption.core.DeviceCheck
import cz.recaption.core.DeviceCheck.Outcome
import cz.recaption.core.DeviceCheck.Result
import cz.recaption.core.DeviceCheck.Step
import cz.recaption.core.I18n
import cz.recaption.core.Lang
import cz.recaption.core.Redact
import cz.recaption.core.TvSchop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Zkouška zařízení (⚙ → Experimentální → Ladění a hlášení, od 30. 11. 2026 – pád TV TCL). Nadpis, pod ním stav
 * (pád minulé zkoušky červeně nahoře, „Krok 3 z 10“ s pruhem, nebo „Hotovo · 8 z 10 v pořádku“), řádky kroků
 * „Název · ✓ 120 ms“ s krátkým technickým popisem a dole tlačítka. Nic se neděje samo – zkouška běží jen po stisku
 * Spustit; jediná automatika je otevření téhle obrazovky po pádu během zkoušky (z [MainActivity]).
 * Kroky dělá [DeviceCheckRunner], pořadí, deník a formát [DeviceCheck].
 */
class DeviceCheckActivity : Activity() {

    private lateinit var ui: Ui
    private lateinit var runner: DeviceCheckRunner
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    private val results = LinkedHashMap<Step, Result>()
    private var crashed: Set<Step> = emptySet()
    private val retry = HashSet<Step>()
    private var current: Step? = null
    private var currentIndex = 0
    private var total = 0
    private var playProgress = 0f
    private var lastProgressDraw = 0L
    /** Krok, ve kterém minulá zkouška spadla, a proč (signál, co běželo). */
    private var crashStep: Step? = null
    private var crashDetail = ""
    /** Kdy začala zkouška, jejíž výsledky jsou vidět (0 = žádná). */
    private var shownAt = 0L
    private var finished = false
    private var note: Pair<String, Int>? = null

    private lateinit var head: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var buttons: LinearLayout
    private val rowViews = HashMap<Step, View>()
    private val phone get() = resources.configuration.screenWidthDp in 1 until 600

    private fun t(k: String) = tx(k)
    private fun name(s: Step) = t(s.key)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        runner = DeviceCheckRunner(this, ::askDownload) { f ->
            runOnUiThread {
                playProgress = f
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastProgressDraw > 500 || f >= 1f) { lastProgressDraw = now; render() }
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        load()

        val pad = ui.dp(if (phone) 16 else 48)
        val root = ui.vbox().apply {
            setBackgroundColor(Theme.BG)
            setPadding(pad, ui.dp(if (phone) 18 else 28), pad, ui.dp(if (phone) 12 else 22))
        }
        root.addView(ui.text(t("zk_row"), if (phone) 22f else 28f, Theme.TEXT, bold = true))
        head = ui.vbox()
        root.addView(head, ui.lp(top = 6))
        list = ui.vbox().apply { setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(12)) }
        scroll = ScrollView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            isScrollbarFadingEnabled = false
            addView(list)
            tag = "zktext"
        }
        // šipky posouvají seznam po kouscích; na konci šipka dolů pustí výběr na tlačítka (jako DiagActivity)
        scroll.setOnKeyListener { _, code, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            val step = scroll.height / 3
            when (code) {
                KeyEvent.KEYCODE_DPAD_DOWN -> if (!scroll.canScrollVertically(1)) false else { scroll.smoothScrollBy(0, step); true }
                KeyEvent.KEYCODE_DPAD_UP -> if (!scroll.canScrollVertically(-1)) false else { scroll.smoothScrollBy(0, -step); true }
                else -> false
            }
        }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = ui.dp(10) })
        buttons = ui.hbox()
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(buttons) }, ui.lp(top = 12))
        setContentView(root)
        render()
    }

    /** Výsledky minulé zkoušky z deníku; po pádu během zkoušky zapíše pád k jeho kroku a krok si zapamatuje. */
    private fun load() {
        crashed = DeviceCheckRunner.Files.crashedSteps(this)
        val f = DeviceCheckRunner.Files.journal(this)
        val text = DeviceCheckRunner.Files.read(f) ?: return
        val j = DeviceCheck.parse(text) ?: return
        shownAt = j.startedAt
        finished = true
        j.results.forEach { results[it.step] = it }
        val step = j.crashed
        if (step != null) {
            val detail = runner.exitDetail(j.pid)
            val r = Result(step, Outcome.CRASH, -1, detail)
            results[step] = r
            crashed = crashed + step
            DeviceCheckRunner.Files.setCrashed(this, crashed)
            try { f.writeText(DeviceCheck.closeCrashed(text, detail)) } catch (_: Throwable) {}
            runner.log(r)
        }
        results.values.firstOrNull { it.outcome == Outcome.CRASH }?.let { crashStep = it.step; crashDetail = it.detail }
    }

    private val running get() = job?.isActive == true

    private fun start() {
        if (running) return
        if (TranslatorService.running) { note = t("zk_busy") to Theme.WARN; render(); return }
        note = null
        results.clear(); crashStep = null; crashDetail = ""; finished = false
        shownAt = System.currentTimeMillis()
        DeviceCheckRunner.Files.start(this)
        val plan = DeviceCheck.plan(crashed, retry)
        total = plan.size
        job = scope.launch {
            for ((i, p) in plan.withIndex()) {
                val (step, go) = p
                current = step; currentIndex = i; playProgress = 0f
                render(); scrollTo(step)
                val r = if (!go) Result(step, Outcome.SKIP, 0, t("zk_was_crash")) else {
                    // před krokem na disk: spadne-li aplikace, příště je jasné, ve kterém kroku
                    DeviceCheckRunner.Files.append(this@DeviceCheckActivity, DeviceCheck.beginLine(step))
                    runner.run(step)
                }
                DeviceCheckRunner.Files.append(this@DeviceCheckActivity, DeviceCheck.line(r))
                runner.log(r)
                results[step] = r
                // krok, který minule spadl, teď doběhl – napříště se zase dělá
                if (go && step in crashed) { crashed = crashed - step; retry -= step; DeviceCheckRunner.Files.setCrashed(this@DeviceCheckActivity, crashed) }
            }
            DeviceCheckRunner.Files.append(this@DeviceCheckActivity, DeviceCheck.endLine())
            current = null; finished = true
            // souhrn schopností jako ze Zkoušky TV LG / Samsung (řádek TVSCHOP do záznamu a hlášení, od 1.6.18)
            capabilityLine()?.let { TvSchop.add(it) }
            render()
        }
    }

    private fun stop() {
        val j = job ?: return
        if (!j.isActive) return
        j.cancel()
        DeviceCheckRunner.Files.append(this, DeviceCheck.endLine("zastaveno"))
        current = null; finished = true
        note = t("zk_stopped") to Theme.WARN
        render()
    }

    /** Dotaz na stažení jazykového balíčku (hlavní vlákno); Zpět = nestahovat. */
    private suspend fun askDownload(lang: Lang): Boolean = suspendCancellableCoroutine { cont ->
        var done = false
        fun answer(b: Boolean) { if (!done) { done = true; if (cont.isActive) cont.resume(b) } }
        val d = try {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(t("zk_dl_title"))
                .setMessage(t("zk_dl_text").replace("%s", lang.label))
                .setPositiveButton(t("zk_dl_yes")) { _, _ -> answer(true) }
                .setNegativeButton(t("zk_dl_no")) { _, _ -> answer(false) }
                .setOnCancelListener { answer(false) }
                .show()
        } catch (_: Throwable) { answer(false); null }
        cont.invokeOnCancellation { try { d?.dismiss() } catch (_: Throwable) {} }
    }

    /** Paměť zařízení v GB (zaokrouhleno), nebo null. */
    private fun ramGb(): Long? = try {
        val mi = android.app.ActivityManager.MemoryInfo()
        getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(mi)
        if (mi.totalMem > 0) (mi.totalMem + 536_870_912L) / 1_073_741_824L else null
    } catch (_: Throwable) { null }

    /**
     * Řádek TVSCHOP ze zkoušky (od 1.6.18, Adam 1. 12. 2026): stejné klíče jako Zkouška TV v aplikaci pro TV LG / Samsung,
     * zdroj „androidtv“ (v telefonu po pádu „android“), ať jde všechno porovnat v jedné tabulce (ci/tv-schopnosti.py).
     */
    private fun capabilityLine(): String? = if (results.isEmpty()) null else TvSchop.fromDeviceCheck(results.values, mapOf(
        "zdroj" to if (NetInfo.isBoxFlavor() || NetInfo.isTvDevice(this)) "androidtv" else "android",
        "platforma" to "android",
        "tv" to "${Build.MANUFACTURER} ${Build.MODEL}",
        "system" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "aplikace" to BuildInfo.VERSION.removePrefix("verze "),
        "jader" to Runtime.getRuntime().availableProcessors(),
        "pamet" to ramGb(),
    ))

    /** Souhrn nahoře po zkoušce: zařízení, procesor, rozbalení obrázku, čtení textu a co se přečetlo. */
    private fun summary() {
        val line = capabilityLine() ?: return
        fun v(k: String) = TvSchop.value(line, k)
        head.addView(ui.text(t("zk_sum"), 17f, Theme.TEXT, bold = true), ui.lp(top = 10))
        val rows = mutableListOf<Pair<String, String>>()
        rows += t("zk_s_zarizeni") to listOfNotNull(v("tv"), v("system"),
            t("zk_sum_cores").replace("%1", v("jader") ?: "?").replace("%2", v("pamet") ?: "?")).joinToString(" · ")
        v("dek")?.let { d -> rows += t("zk_s_h264") to (if (d == "mediacodec") "MediaCodec" else "✗") + (v("dekMs")?.let { " · $it ms" } ?: "") }
        v("ocr")?.let { o ->
            rows += t("zk_s_cteni") to listOfNotNull(if (o == "mlkit") "ML Kit" else "✗", v("ocrMs")?.let { "$it ms" },
                v("ocrNacteniMs")?.let { t("zk_sum_load").replace("%s", it) }, v("ocrShoda")?.let { t("zk_sum_match").replace("%s", it) }).joinToString(" · ")
        }
        DeviceCheckRunner.lastOcrText.takeIf { it.isNotBlank() && v("ocr") != null }?.let { rows += t("zk_sum_read") to "„$it“" }
        for ((k, value) in rows) head.addView(ui.text("$k · $value", 14f, Theme.MUTED), ui.lp(top = 2))
    }

    /** Výsledek jako příloha hlášení přes „Poslat vývojáři“ (česky jako ostatní hlášení, vše přes [Redact]). */
    private fun send() {
        val date = SimpleDateFormat("d. M. yyyy HH:mm", Locale.US).format(Date(shownAt))
        val header = "ReCaption ${BuildInfo.VERSION} (${BuildInfo.VERSION_CODE}) · ${Build.MANUFACTURER} ${Build.MODEL} · " +
            "Android ${Build.VERSION.RELEASE} · zkouška $date"
        // řádek TVSCHOP (od 1.6.18) nahoře – rozbor ci/tv-schopnosti.py ho najde v hlášení
        val text = (capabilityLine()?.let { it + "\n\n" } ?: "") +
            DeviceCheck.report(header, results.values.toList(), crashStep, crashDetail) { I18n.t(Lang.CS, it.key) }
        val full = Redact.clean(text, DiagReport.secrets(this)) + "\n\n" + DiagReport.build(this).full
        ReportSender.open(this, ui, full, prefill = t("zk_row"))
    }

    // ---------------- vzhled ----------------

    private fun render() {
        if (isFinishing || isDestroyed) return
        val focusTag = currentFocus?.tag
        head.removeAllViews(); list.removeAllViews(); buttons.removeAllViews(); rowViews.clear()

        // chyba a výsledek nahoře (Zásady vzhledu)
        crashStep?.let { s ->
            head.addView(ui.text(t("zk_crashed_in").replace("%s", name(s)), 17f, Theme.BAD, bold = true), ui.lp(top = 4))
        }
        note?.let { (s, col) -> head.addView(ui.text(s, 16f, col, bold = true), ui.lp(top = 4)) }
        if (running) {
            head.addView(ui.steps(currentIndex + 1, total, t("steps_of").replace("%1", "${currentIndex + 1}").replace("%2", "$total")), ui.lp(top = 8))
        } else if (finished && results.isNotEmpty() && crashStep == null && note == null) {
            val ok = results.values.count { it.outcome == Outcome.OK }
            val all = results.size
            val bad = results.values.any { it.outcome == Outcome.FAIL || it.outcome == Outcome.CRASH }
            head.addView(ui.text(t("zk_done").replace("%a", "$ok").replace("%b", "$all"), 17f, if (bad) Theme.WARN else Theme.OK, bold = true), ui.lp(top = 4))
        }
        if (!running && shownAt > 0 && results.isNotEmpty()) {
            val d = SimpleDateFormat("d. M. yyyy HH:mm", Locale.US).format(Date(shownAt))
            head.addView(ui.text(t("zk_last").replace("%s", d), 14f, Theme.MUTED), ui.lp(top = 4))
            if (finished) summary()
        }
        // kroky, které minule spadly: dají se zkusit znovu (jinak se přeskočí)
        if (!running) for (s in Step.entries.filter { it in crashed }) {
            head.addView(ui.settingRow(t("zk_retry").replace("%s", name(s)), if (s in retry) t("on") else t("off")) {
                if (s in retry) retry -= s else retry += s
                render()
            }.apply { tag = "zkretry_" + s.id }, ui.lp(top = 8))
        }

        for (s in Step.entries) list.addView(row(s).also { rowViews[s] = it }, ui.lp(top = if (s.ordinal == 0) 0 else 8))

        fun gap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = ui.dp(12) }
        var primary: View? = null
        if (running) {
            buttons.addView(ui.button(t("zk_stop")) { stop() }.apply { tag = "zkstop"; primary = this })
        } else if (results.isEmpty()) {
            buttons.addView(ui.button(t("zk_start"), primary = true) { start() }.apply { tag = "zkstart"; primary = this })
        } else {
            buttons.addView(ui.button(t("snd_btn"), primary = true) { send() }.apply { tag = "zksend"; primary = this })
            buttons.addView(ui.button(t("zk_again")) { start() }.apply { tag = "zkstart" }, gap())
        }
        if (!running) buttons.addView(ui.button(t("dg_close")) { finish() }.apply { tag = "zkclose" }, gap())

        val keep = focusTag?.let { root().findViewWithTag<View>(it) }
        ui.restoringFocus()
        (keep ?: primary)?.requestFocus()
    }

    private fun root(): View = window.decorView

    /** Řádek kroku: název · stav (barevně), pod tím krátký technický popis; u běžícího souběhu pruh postupu. */
    private fun row(s: Step): View {
        val r = results[s]
        val (value, color) = when {
            s == current -> t("zk_running") to Theme.ACCENT
            r == null -> (if (s in crashed && s !in retry) t("zk_will_skip") else t("zk_waiting")) to Theme.MUTED
            r.outcome == Outcome.OK -> "✓ ${r.ms} ms" to Theme.OK
            r.outcome == Outcome.FAIL -> "✗ ${if (r.ms >= 0) "${r.ms} ms" else ""}".trim() to Theme.BAD
            r.outcome == Outcome.CRASH -> "✗ " + t("zk_crashed") to Theme.BAD
            else -> "– " + t("zk_skipped") to Theme.MUTED
        }
        // „current“ uvnitř GradientDrawable().apply by znamenalo Drawable.current, ne právě běžící krok zkoušky
        val probiha = s == current
        return ui.vbox().apply {
            background = GradientDrawable().apply {
                setColor(if (probiha) Theme.CARD else Color.TRANSPARENT)
                cornerRadius = ui.dp(12).toFloat()
                setStroke(ui.dp(1), Theme.CARD)
            }
            setPadding(ui.dp(18), ui.dp(10), ui.dp(18), ui.dp(10))
            addView(ui.hbox().apply {
                addView(ui.text(name(s), 16f, Theme.TEXT), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(ui.text(value, 16f, color, bold = true).apply { setPadding(ui.dp(14), 0, 0, 0) })
            })
            if (probiha && s == Step.PLAY) addView(ui.progress(playProgress), ui.lp(top = 8))
            else if (probiha) addView(ui.waiting(0).apply { (layoutParams as? LinearLayout.LayoutParams)?.topMargin = ui.dp(6) })
            r?.detail?.takeIf { it.isNotBlank() }?.let { addView(ui.text(it, 13f, Theme.MUTED), ui.lp(top = 4)) }
        }
    }

    private fun scrollTo(s: Step) {
        val v = rowViews[s] ?: return
        scroll.post { scroll.smoothScrollTo(0, maxOf(0, v.top - ui.dp(40))) }
    }

    override fun onResume() { super.onResume(); UiState.shown() }
    override fun onPause() { UiState.hidden(); super.onPause() }

    override fun onDestroy() {
        if (running) { job?.cancel(); DeviceCheckRunner.Files.append(this, DeviceCheck.endLine("zavreno")) }
        scope.cancel()
        ReportSender.closeFor(this)
        super.onDestroy()
    }
}
