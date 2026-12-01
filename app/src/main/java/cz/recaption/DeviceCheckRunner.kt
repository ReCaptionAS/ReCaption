package cz.recaption

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import cz.recaption.core.DeviceCheck
import cz.recaption.core.DeviceCheck.Outcome
import cz.recaption.core.DeviceCheck.Result
import cz.recaption.core.DeviceCheck.Step
import cz.recaption.core.DiagLog
import cz.recaption.core.Lang
import cz.recaption.core.NativeTrace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Kroky zkoušky zařízení na skutečném zařízení (logika a pořadí v [DeviceCheck], obrazovka [DeviceCheckActivity]).
 * Každý krok volá tytéž knihovny jako hra (dekodér přes [StreamReader], čtení textu ML Kit, offline překlad ML Kit) –
 * když některá na zařízení shodí aplikaci, deník ([Files]) při dalším otevření řekne, ve kterém kroku to bylo.
 * Nic nepovoluje ani nemění nastavení; jazykový balíček stáhne jen po dotazu ([ask]).
 */
class DeviceCheckRunner(
    private val c: Context,
    /** Dotaz na stažení jazykového balíčku (true = stáhnout). */
    private val ask: suspend (Lang) -> Boolean,
    /** Postup dlouhého kroku 0..1 (souběh jako ve hře). */
    private val progress: (Float) -> Unit,
) {
    companion object {
        /** Věta vzorku videa i připraveného obrázku (DemoGame – ukázková hra ji má taky). */
        const val SENTENCE = "Get on your horse, we ride at dawn."
        /** Co čtení textu naposledy přečetlo (souhrn schopností na konci zkoušky, od 1.6.18). */
        @Volatile var lastOcrText = ""
        private const val W = 1280
        private const val H = 720
        private const val AVC = "video/avc"
        private const val HEVC = "video/hevc"
        /** Jak dlouho běží souběh dekodéru, čtení a překladu (TV TCL padaly 1–35 s po prvním snímku – rozhodnutí 60 s). */
        const val PLAY_MS = 60_000L
        /** Jak dlouho je vidět zkušební pruh přes obraz. */
        const val BAR_MS = 2_000L
        /** Jako `TranslatorService.OCR_TIMEOUT_MS` – déle visící čtení = zaseknuté. */
        private const val OCR_TIMEOUT_MS = 8_000L

        /** Nejvýš tolik smí krok trvat, pak se počítá jako chyba (zaseknutí je taky výsledek). */
        fun limitMs(s: Step): Long = when (s) {
            Step.TRANSLATE -> 240_000L          // i se stažením balíčku
            Step.PLAY -> PLAY_MS + 20_000L
            Step.OVERLAY -> BAR_MS + 10_000L
            else -> 25_000L
        }
    }

    /** Deník a seznam kroků, které spadly (soubory v `filesDir`, přežijí pád aplikace). */
    object Files {
        fun journal(c: Context) = File(c.filesDir, "zkouska-denik.txt")
        fun crashed(c: Context) = File(c.filesDir, "zkouska-pady.txt")

        fun read(f: File): String? = try { if (f.exists()) f.readText() else null } catch (_: Throwable) { null }

        /** Řádek do deníku hned na disk (sync) – po pádu aplikace v dalším kroku musí být už zapsaný. */
        @Synchronized fun append(c: Context, line: String) {
            try {
                FileOutputStream(journal(c), true).use { o ->
                    o.write((line + "\n").toByteArray(Charsets.UTF_8))
                    o.flush()
                    try { o.fd.sync() } catch (_: Throwable) {}
                }
            } catch (_: Throwable) {}
        }

        /** Nový běh: deník od začátku. */
        fun start(c: Context) {
            try { journal(c).writeText(DeviceCheck.startLine(System.currentTimeMillis(), android.os.Process.myPid()) + "\n") } catch (_: Throwable) {}
        }

        fun crashedSteps(c: Context): Set<Step> = DeviceCheck.parseCrashed(read(crashed(c)))
        fun setCrashed(c: Context, s: Set<Step>) { try { crashed(c).writeText(DeviceCheck.crashedText(s)) } catch (_: Throwable) {} }

        /** Spadla minulá zkouška a obrazovka to ještě neukázala? (levné – soubor existuje jen po spuštění zkoušky) */
        fun crashPending(c: Context): Boolean {
            val f = journal(c)
            return f.exists() && DeviceCheck.parse(read(f))?.crashed != null
        }
    }

    /** Výsledek do záznamu (`ZKOUSKA|…` v událostech i v hlášení) – deník zapisuje obrazovka. */
    fun log(r: Result) {
        val l = DeviceCheck.line(r)
        try { Log.i("TP_TEST", l) } catch (_: Throwable) {}
        DiagLog.add(l); EventFile.add(l)
    }

    private var sample264: ByteArray? = null
    private var sample265: ByteArray? = null
    private fun asset(name: String): ByteArray = c.assets.open("zkouska/$name").use { it.readBytes() }
    private fun units(hevc: Boolean): List<ByteArray> {
        val d = if (hevc) sample265 ?: asset("vzorek.h265").also { sample265 = it } else sample264 ?: asset("vzorek.h264").also { sample264 = it }
        return DeviceCheck.accessUnits(d, hevc)
    }

    /** Výsledek překladu pro souběh: jde offline překlad (balíček je)? */
    private var translateOk = false
    /** Přeložená věta (pro zkušební pruh), null = překlad nešel. */
    private var translated: String? = null

    /** Jeden krok; výjimka i překročení [limitMs] = chyba s popisem. Pád aplikace pozná až obrazovka z deníku. */
    suspend fun run(s: Step): Result {
        val t0 = SystemClock.uptimeMillis()
        val r = try {
            withTimeoutOrNull(limitMs(s)) { withContext(Dispatchers.Default) { step(s) } }
                ?: Result(s, Outcome.FAIL, -1, "nedoběhlo do ${limitMs(s) / 1000} s")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Throwable) { Result(s, Outcome.FAIL, -1, err(e)) }
        return if (r.ms >= 0) r else r.copy(ms = SystemClock.uptimeMillis() - t0)
    }

    private fun err(e: Throwable) = e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": " + it.take(100) } ?: "")

    private suspend fun step(s: Step): Result = when (s) {
        Step.DEVICE -> device()
        Step.H264 -> {
            // dekodér, který by vybrala hra: šetrný režim = softwarový napřed, jinak výchozí dekodér zařízení
            val sw = if (Prefs.gentleTv(c)) softwareDecoders(AVC).firstOrNull() else null
            decode(s, AVC, sw)
        }
        Step.H264_SW -> softwareDecoders(AVC).firstOrNull()?.let { decode(s, AVC, it) } ?: Result(s, Outcome.SKIP, 0, "–")
        Step.H265 -> if (decoders(HEVC).isEmpty()) Result(s, Outcome.SKIP, 0, "–") else decode(s, HEVC, null)
        Step.FRAMES -> frames()
        Step.OCR -> ocr()
        Step.TRANSLATE -> translate()
        Step.PLAY -> play()
        Step.OVERLAY -> overlay()
        Step.NETWORK -> network()
    }

    // ---------------- zařízení ----------------

    private fun device(): Result {
        val am = try { c.getSystemService(ActivityManager::class.java) } catch (_: Throwable) { null }
        val mi = ActivityManager.MemoryInfo()
        val mem = try { am?.getMemoryInfo(mi); "RAM ${mi.totalMem / 1_048_576} MB (${mi.availMem / 1_048_576} MB)" + if (am?.isLowRamDevice == true) " low" else "" } catch (_: Throwable) { "RAM ?" }
        val bits = try { if (android.os.Process.is64Bit()) "64-bit" else "32-bit" } catch (_: Throwable) { "?" }
        val libs = try { File(c.applicationInfo.nativeLibraryDir).name } catch (_: Throwable) { "?" }
        val cpu = try { DeviceCheck.cpuSummary(File("/proc/cpuinfo").readText()) } catch (_: Throwable) { "?" }
        val soc = if (Build.VERSION.SDK_INT >= 31) try { " · SoC ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" } catch (_: Throwable) { "" } else ""
        val d = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
            "$bits ($libs) · ABI ${Build.SUPPORTED_ABIS.joinToString("/")} · $mem$soc · $cpu"
        return Result(Step.DEVICE, Outcome.OK, -1, d)
    }

    // ---------------- dekodér ----------------

    private fun decoders(mime: String): List<String> = try {
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, ignoreCase = true) } }
            .map { it.name }
    } catch (_: Throwable) { emptyList() }

    private fun isSoftware(n: String) = n.startsWith("OMX.google.", true) || n.startsWith("c2.android.", true)
    private fun softwareDecoders(mime: String) = decoders(mime).filter { isSoftware(it) }

    /** Dekóduje vložený vzorek dekodérem [name] (null = výchozí pro [mime]) s přímým výstupem jako hra; počet obrázků. */
    private suspend fun decode(s: Step, mime: String, name: String?): Result {
        val aus = units(mime == HEVC)
        val codec = if (name == null) MediaCodec.createDecoderByType(mime) else MediaCodec.createByCodecName(name)
        val real = try { codec.name } catch (_: Throwable) { name ?: "?" }
        var frames = 0
        try {
            val f = MediaFormat.createVideoFormat(mime, W, H)
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, W * H)
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            codec.configure(f, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var next = 0; var pts = 0L; var eos = false
            val deadline = SystemClock.uptimeMillis() + 8_000
            while (SystemClock.uptimeMillis() < deadline && kotlin.coroutines.coroutineContext.isActive) {
                if (!eos) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        if (next < aus.size) {
                            val ib = codec.getInputBuffer(i) ?: throw IllegalStateException("vstup")
                            ib.clear(); ib.put(aus[next])
                            codec.queueInputBuffer(i, 0, aus[next].size, pts, 0)
                            pts += 33_333; next++
                        } else { codec.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); eos = true }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    if (info.size > 0) {
                        // obraz z paměti dekodéru jako při hře (stopa pro hlášení pádu)
                        NativeStopa.run(NativeTrace.Part.DECODE, "zkouska") {
                            val img = codec.getOutputImage(o)
                            if (img != null) { img.planes[0].buffer.get(0); img.close() }
                        }
                        frames++
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            try { codec.stop() } catch (_: Throwable) {}
            try { codec.release() } catch (_: Throwable) {}
        }
        return Result(s, if (frames > 0) Outcome.OK else Outcome.FAIL, -1, "$real · $frames/${aus.size}")
    }

    // ---------------- obraz z dekodéru (stejná cesta jako hra) ----------------

    private fun reader(): StreamReader {
        val gentle = Prefs.gentleTv(c)
        return StreamReader(W, H, softwareFirst = gentle, gentle = gentle)
    }

    private suspend fun frames(): Result {
        val r = reader()
        try {
            if (!r.start()) return Result(Step.FRAMES, Outcome.FAIL, -1, r.lastError ?: "start")
            val aus = units(false)
            for (au in aus) { r.feed(au); delay(33) }
            var waited = 0
            while (r.decoded == 0L && waited < 3000) { r.feed(aus.first()); delay(100); waited += 100 }
            val crop = r.grab(0f, 0.66f, 1f, 1f)
            var lo = 255; var hi = 0
            crop?.bmp?.let { b ->
                val px = IntArray(b.width)
                for (y in 0 until b.height step 8) {
                    b.getPixels(px, 0, b.width, 0, y, b.width, 1)
                    for (p in px) { val v = p and 0xFF; if (v < lo) lo = v; if (v > hi) hi = v }
                }
            }
            val ok = r.decoded > 0 && crop != null && hi - lo > 60
            return Result(Step.FRAMES, if (ok) Outcome.OK else Outcome.FAIL, -1,
                "${r.decoderName} · ${r.decoded}/${r.fed} · ${r.frameWidth}×${r.frameHeight} · Y $lo–$hi" + (r.lastError?.let { " · $it" } ?: ""))
        } finally { r.stop() }
    }

    // ---------------- čtení textu ----------------

    private fun prepared(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also {
        TestCard.draw(Canvas(it), W.toFloat(), H.toFloat(), SENTENCE)
    }

    private suspend fun ocr(): Result {
        val bmp = prepared()
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val times = ArrayList<Long>()
            var best = 0
            for (k in 0 until 3) {
                val t0 = SystemClock.uptimeMillis()
                val text = withTimeoutOrNull(OCR_TIMEOUT_MS * 2) {
                    NativeStopa.task(NativeTrace.Part.READ, "zkouska") { rec.process(InputImage.fromBitmap(bmp, 0)) }.await().text
                } ?: return Result(Step.OCR, Outcome.FAIL, -1, "čtení visí > ${OCR_TIMEOUT_MS * 2 / 1000} s")
                times += SystemClock.uptimeMillis() - t0
                best = maxOf(best, DeviceCheck.match(SENTENCE, text))
                lastOcrText = text.replace('\n', ' ').trim().take(120)
            }
            return Result(Step.OCR, if (best >= DeviceCheck.MATCH_OK) Outcome.OK else Outcome.FAIL, -1,
                "$best % · ${times.joinToString(" / ") { "$it ms" }}")
        } finally { try { rec.close() } catch (_: Throwable) {} }
    }

    // ---------------- offline překlad ----------------

    private fun client(lang: Lang): Translator = Translation.getClient(
        TranslatorOptions.Builder().setSourceLanguage("en").setTargetLanguage(lang.mlkit).build())

    private suspend fun tr(t: Translator, lang: Lang, s: String): String =
        NativeStopa.task(NativeTrace.Part.TRANSLATE, "zkouska ${lang.code}") { t.translate(s) }.await()

    private suspend fun translate(): Result {
        val lang = Prefs.lang(c)
        val t = client(lang)
        try {
            var dl = ""
            val t0 = SystemClock.uptimeMillis()
            val first = try { tr(t, lang, SENTENCE) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                // balíček chybí (nebo překlad nejde) – stáhnout jen s dotazem
                if (!withContext(Dispatchers.Main) { ask(lang) }) return Result(Step.TRANSLATE, Outcome.SKIP, 0, "${lang.code} · " + err(e).take(60))
                val d0 = SystemClock.uptimeMillis()
                t.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                dl = " · ↓ ${(SystemClock.uptimeMillis() - d0) / 1000} s"
                tr(t, lang, SENTENCE)
            }
            val t1 = SystemClock.uptimeMillis()
            tr(t, lang, "Wait here.")
            val t2 = SystemClock.uptimeMillis()
            translateOk = first.isNotBlank()
            if (translateOk) translated = first
            return Result(Step.TRANSLATE, if (translateOk) Outcome.OK else Outcome.FAIL, -1,
                "${lang.code} · „${first.take(60)}“ · ${t1 - t0} / ${t2 - t1} ms$dl")
        } finally { try { t.close() } catch (_: Throwable) {} }
    }

    // ---------------- souběh jako ve hře ----------------

    /**
     * Dekodér dostává vzorek dokola (30 snímků/s), čtení textu čte výřez titulků z dekódovaného obrazu a každé třetí
     * přečtení jde do offline překladu – všechno najednou jako při hře, [PLAY_MS] dlouho.
     */
    private suspend fun play(): Result {
        val r = reader()
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val lang = Prefs.lang(c)
        val t = if (translateOk) client(lang) else null
        var reads = 0; var matched = 0; var translated = 0; var hangs = 0; var maxRead = 0L
        try {
            if (!r.start()) return Result(Step.PLAY, Outcome.FAIL, -1, r.lastError ?: "start")
            val aus = units(false)
            coroutineScope {
                val feeder = launch(Dispatchers.IO) {
                    var k = 0
                    while (isActive) { r.feed(aus[k % aus.size]); k++; delay(33) }
                }
                val t0 = SystemClock.uptimeMillis()
                while (SystemClock.uptimeMillis() - t0 < PLAY_MS) {
                    progress((SystemClock.uptimeMillis() - t0).toFloat() / PLAY_MS)
                    val crop = r.grab(0f, 0.6f, 1f, 1f)
                    if (crop == null) { delay(30); continue }
                    val s0 = SystemClock.uptimeMillis()
                    val text = withTimeoutOrNull(OCR_TIMEOUT_MS) {
                        NativeStopa.task(NativeTrace.Part.READ, "soubeh") { rec.process(InputImage.fromBitmap(crop.bmp, 0)) }.await().text
                    }
                    maxRead = maxOf(maxRead, SystemClock.uptimeMillis() - s0)
                    if (text == null) { hangs++; continue }
                    reads++
                    if (DeviceCheck.match(SENTENCE, text) >= DeviceCheck.MATCH_OK) matched++
                    if (t != null && reads % 3 == 1 && text.isNotBlank()) { tr(t, lang, text); translated++ }
                }
                feeder.cancel()
            }
            progress(1f)
            val ok = r.decoded > 0 && reads > 0 && matched > 0 && hangs == 0
            return Result(Step.PLAY, if (ok) Outcome.OK else Outcome.FAIL, -1,
                "${r.decoderName} · ${r.decoded}/${r.fed} · OCR ${reads}× ($matched ✓, max $maxRead ms" + (if (hangs > 0) ", visí $hangs×" else "") +
                    ") · ${if (t != null) "→ ${lang.code} ${translated}×" else "→ –"}")
        } finally {
            r.stop()
            try { rec.close() } catch (_: Throwable) {}
            try { t?.close() } catch (_: Throwable) {}
        }
    }

    // ---------------- pruh přes obraz ----------------

    /**
     * Jestli je zobrazení povolené (Usnadnění / přes jiné aplikace) – nic se nepovoluje. Když je, nakreslí na [BAR_MS]
     * zkušební pruh s ukázkovou větou stejným druhem okna jako hra ([SubtitleOverlay]) a zase ho skryje.
     */
    private suspend fun overlay(): Result {
        val a11y = TitulkyAccessibility.instance
        val acc = a11y != null
        val over = try { Settings.canDrawOverlays(c) } catch (_: Throwable) { false }
        fun yn(b: Boolean) = if (b) "✓" else "✗"
        val allowed = c.tx("zk_d_acc") + " " + yn(acc) + " · " + c.tx("zk_d_over") + " " + yn(over)
        if (!acc && !over) return Result(Step.OVERLAY, Outcome.SKIP, 0, allowed)
        val drawn = withContext(Dispatchers.Main) { drawBar(a11y) }
        return Result(Step.OVERLAY, if (drawn) Outcome.OK else Outcome.FAIL, -1, allowed + " · " + c.tx("zk_d_bar") + " " + yn(drawn))
    }

    /** Zkušební pruh dole přes obraz na [BAR_MS] (hlavní vlákno); true = okno se přidalo a vykreslilo. */
    private suspend fun drawBar(a11y: TitulkyAccessibility?): Boolean {
        val host: Context = a11y ?: c.applicationContext
        val wm = host.getSystemService(android.view.WindowManager::class.java)
        val d = host.resources.displayMetrics.density
        val v = android.widget.TextView(host).apply {
            text = translated ?: SENTENCE
            textSize = 22f
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(android.graphics.Color.argb(220, 0, 0, 0))
            gravity = android.view.Gravity.CENTER
            setPadding((24 * d).toInt(), (10 * d).toInt(), (24 * d).toInt(), (10 * d).toInt())
        }
        val lp = android.view.WindowManager.LayoutParams(
            android.view.WindowManager.LayoutParams.WRAP_CONTENT, android.view.WindowManager.LayoutParams.WRAP_CONTENT,
            if (a11y != null) android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            else android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
            y = (host.resources.displayMetrics.heightPixels * 0.12f).toInt()
        }
        if (!OverlayWindows.add(wm, host, v, lp)) return false
        try {
            delay(BAR_MS)
            return v.isAttachedToWindow && v.width > 0 && v.height > 0
        } finally { OverlayWindows.remove(wm, v) }
    }

    // ---------------- síť ----------------

    private fun network(): Result {
        val kind = when (NetInfo.kind(c)) {
            cz.recaption.core.Ps5.Net.CABLE -> "Ethernet"
            cz.recaption.core.Ps5.Net.WIFI_5 -> "Wi-Fi 5 GHz"
            cz.recaption.core.Ps5.Net.WIFI_24 -> "Wi-Fi 2,4 GHz"
            else -> "?"
        }
        val t0 = SystemClock.uptimeMillis()
        return try {
            val conn = URL(cz.recaption.core.ReportUpload.CONFIG_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 6000; conn.readTimeout = 6000; conn.useCaches = false
            val code = conn.responseCode
            val n = try { conn.inputStream.use { it.readBytes().size } } finally { conn.disconnect() }
            val ms = SystemClock.uptimeMillis() - t0
            Result(Step.NETWORK, if (code in 200..299) Outcome.OK else Outcome.FAIL, -1, "$kind · server $ms ms · HTTP $code · $n B")
        } catch (e: Exception) {
            Result(Step.NETWORK, Outcome.FAIL, -1, "$kind · server ✗ " + err(e).take(80))
        }
    }

    // ---------------- po pádu ----------------

    /**
     * Proč skončil proces [pid] minulé zkoušky (Android 11+, `getHistoricalProcessExitReasons`): signál slovy u pádu
     * v nativní části a co v tu chvíli běželo ([NativeStopa]). Na starších Androidech prázdné.
     */
    fun exitDetail(pid: Int): String {
        if (Build.VERSION.SDK_INT < 30) return ""
        if (pid <= 0) return ""
        return try {
            val am = c.getSystemService(ActivityManager::class.java) ?: return ""
            val e = am.getHistoricalProcessExitReasons(c.packageName, pid, 1).firstOrNull() ?: return ""
            val what = when (e.reason) {
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "pád v nativní části · signál ${e.status}" +
                    (NativeTrace.signalName(e.status)?.let { " ($it)" } ?: "")
                ApplicationExitInfo.REASON_CRASH -> "pád (Java)"
                ApplicationExitInfo.REASON_ANR -> "aplikace neodpovídá"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "málo paměti"
                ApplicationExitInfo.REASON_SIGNALED -> "ukončeno signálem ${e.status}"
                ApplicationExitInfo.REASON_USER_REQUESTED -> "ukončeno hráčem / systémem"
                else -> "konec ${e.reason}"
            }
            val trace = if (e.reason == ApplicationExitInfo.REASON_CRASH_NATIVE)
                NativeTrace.describe(NativeStopa.previous, pid, e.timestamp).joinToString(" · ") else ""
            listOf(what, trace).filter { it.isNotBlank() }.joinToString(" · ")
        } catch (_: Throwable) { "" }
    }
}
