package cz.recaption

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import cz.recaption.core.AtvAction
import cz.recaption.core.AtvError
import cz.recaption.core.AtvException
import cz.recaption.core.AtvInstall
import cz.recaption.core.AtvPhase
import cz.recaption.core.UpdateCheck
import dadb.AdbAuthException
import dadb.AdbKeyPair
import dadb.Dadb
import dadb.InstallResult
import okio.Buffer
import okio.ForwardingSource
import okio.source
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Nahraje ReCaption z tohoto telefonu do Android TV / Google TV / boxu přes ladění po síti (ADB, port 5555) –
 * totéž, co na počítači `adb install`, bez aplikace v televizi.
 *
 * Od 1.3.3 (dvě varianty appky kvůli Play Protectu) se do TV nahrává varianta „box“ – telefon má variantu
 * „telefon“, která pruh přes hru nakreslit neumí. Stáhne se stejná verze jako v telefonu, pro procesor TV
 * ([AtvInstall.boxFile]), a před nahráním se ověří (stejný balíček, verze, podpis a oprávnění pro pruh).
 *
 *  1. spojení s televizí klíčem ADB tohoto telefonu ([AtvVault]); poprvé se televize zeptá „Povolit ladění?“,
 *  2. verze ReCaptionu v televizi (`dumpsys package`): stejná nebo novější → jen spustit (nikdy nic staršího);
 *     stejná, ale varianta pro telefon ([AtvInstall.phoneVariant]) → nahradit,
 *  3. jinak stažení varianty pro TV, `cmd package install -r` (přes knihovnu dadb), kontrola verze a spuštění.
 *
 * Nic neodinstalovává. Celé to má limit 8 minut a jde zrušit. Volat mimo hlavní vlákno.
 * Rozhodování a čtení odpovědí: core/AtvInstall.kt (testy AtvInstallTest).
 */
class AtvInstaller(private val context: Context) {
    class Result(val action: AtvAction, val version: String, val launched: Boolean, val model: String?)

    private val vault = AtvVault(context)
    @Volatile private var cancelled = false
    @Volatile private var adb: Dadb? = null
    @Volatile private var timedOut = false
    private var phase = AtvPhase.PACKAGE

    fun cancel() {
        cancelled = true
        Thread { runCatching { adb?.close() } }.apply { isDaemon = true }.start()
    }

    private fun check() {
        if (cancelled) throw AtvException(AtvError.CANCELLED)
        if (timedOut) throw AtvException(AtvError.TIMEOUT)
    }

    /**
     * Klíč, který se TV pošle při spuštění ReCaptionu ([MainActivity.EXTRA_PHONE_KEY]); telefon se pak připojí k její
     * stránce nastavení sám ([AtvInstallActivity]). Null = spustit bez klíče jako dřív.
     */
    var phoneKey: String? = null

    /**
     * TV jako zobrazovač (od 1.3.3): ReCaption v TV se spustí rovnou v roli „Jen zobrazovat“ s adresou tohoto telefonu
     * ([MainActivity.EXTRA_DISPLAY_HOST]) – jako aplikace v TV LG/Samsung po nahrání. Null = celá appka.
     */
    var displayHost: String? = null

    /** [progress]: krok a u přenosu podíl 0..1 (null = nevíme). */
    fun run(address: String, progress: (AtvPhase, Float?) -> Unit): Result {
        val timer = java.util.Timer(true)
        timer.schedule(object : java.util.TimerTask() {
            override fun run() { timedOut = true; runCatching { adb?.close() } }
        }, AtvInstall.TIMEOUT_MS)
        fun step(p: AtvPhase, f: Float? = null) { check(); phase = p; progress(p, f) }
        var target: AtvInstall.Target? = null
        try {
            val t = AtvInstall.address(address).also { target = it }
            step(AtvPhase.PACKAGE)
            val own = context.packageManager.getPackageInfo(context.packageName, 0)
            val ownCode = code(own)
            val ownName = own.versionName ?: ownCode.toString()

            step(AtvPhase.CONNECT)
            if (!LgFinder.open(t.ip, t.port, 4000)) throw AtvException(AtvError.CONNECT)
            val (priv, pub) = vault.adbKey()
            // dadb čte adbkey.pub včetně koncové nuly
            val keys = AdbKeyPair(priv, pub.toByteArray(Charsets.US_ASCII) + 0.toByte())
            val d = Dadb.create(t.ip, t.port, keys, 8000, AtvInstall.ANSWER_MS).also { adb = it }
            // první dotaz naváže spojení; neznámý klíč = televize se zeptá „Povolit ladění?“ a čeká na hráče
            if (!vault.allowed(t.ip)) step(AtvPhase.CONFIRM)
            val hello = d.shell("echo recaption")
            if (!hello.output.contains("recaption")) throw AtvException(AtvError.CONNECT)
            vault.setAllowed(t.ip, true)
            vault.lastIp = t.ip
            val model = runCatching {
                AtvInstall.model(d.shell("getprop ro.product.manufacturer").output, d.shell("getprop ro.product.model").output)
            }.getOrNull()
            model?.let { vault.setModel(t.ip, it) }

            step(AtvPhase.CHECK)
            val dump = d.shell("dumpsys package ${AtvInstall.PACKAGE}").output
            val before = AtvInstall.installed(dump)
            val action = AtvInstall.decide(before?.code, ownCode, wrongVariant = before != null && AtvInstall.phoneVariant(dump))
            before?.let { vault.setTvVersion(t.ip, it.name ?: it.code.toString(), it.code) }
            if (action == AtvAction.LAUNCH || action == AtvAction.LAUNCH_NEWER) {
                step(AtvPhase.LAUNCH)
                val have = before!!
                return Result(action, have.name ?: have.code.toString(), launch(d), model)
            }

            step(AtvPhase.DOWNLOAD, 0f)
            val abis = runCatching { d.shell("getprop ro.product.cpu.abilist").output }.getOrDefault("")
            val apk = boxApk(AtvInstall.boxFile(abis), ownCode, ownName) { f -> progress(AtvPhase.DOWNLOAD, f) }

            step(AtvPhase.INSTALL, 0f)
            val total = apk.length()
            var sent = 0L
            var shown = -1
            val src = object : ForwardingSource(apk.source()) {
                override fun read(sink: Buffer, byteCount: Long): Long {
                    check()
                    val n = super.read(sink, byteCount)
                    if (n > 0) {
                        sent += n
                        // pruh po 2 % – víc překreslování nemá smysl
                        val pct = (sent * 50 / total).toInt()
                        if (pct != shown) { shown = pct; progress(AtvPhase.INSTALL, (sent.toFloat() / total).coerceAtMost(1f)) }
                    }
                    return n
                }
            }
            val result = src.use { d.install(it, total, "-r") }
            check()
            if (result is InstallResult.Failure) throw AtvInstall.installError(result.reason)

            step(AtvPhase.VERIFY)
            val after = AtvInstall.installed(d.shell("dumpsys package ${AtvInstall.PACKAGE}").output)
            if (after?.code != ownCode) throw AtvException(AtvError.VERIFY)
            vault.setTvVersion(t.ip, after.name ?: ownName, after.code)
            step(AtvPhase.LAUNCH)
            return Result(action, ownName, launch(d), model)
        } catch (e: Exception) {
            if (cancelled) throw AtvException(AtvError.CANCELLED)
            if (timedOut) throw AtvException(AtvError.TIMEOUT)
            if (e is AtvException) throw e
            throw AtvException(classify(e, target))
        } finally {
            timer.cancel()
            runCatching { adb?.close() }
            adb = null
        }
    }

    @Suppress("DEPRECATION")
    private fun code(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()

    /**
     * Varianta pro TV stejné verze jako tento telefon: z mezipaměti, jinak stažená – z kanálu (testeři zkušební, pokusníci i pokusný),
     * když v něm je tatáž verze, jinak z vydání pod číslem verze; pro procesor TV, v nouzi celé APK.
     */
    private fun boxApk(file: String, ownCode: Long, ownName: String, progress: (Float?) -> Unit): File {
        val dir = File(context.cacheDir, "atv").apply { mkdirs() }
        dir.listFiles()?.filter { !it.name.endsWith("-$ownCode.apk") }?.forEach { it.delete() }   // starší verze pryč
        val files = listOf(file, AtvInstall.BOX_UNIVERSAL).distinct()
        for (f in files) {
            val cached = File(dir, f.removeSuffix(".apk") + "-$ownCode.apk")
            if (cached.isFile && verified(cached, ownCode)) return cached
        }
        // kanály zařízení (tester i zkušební, pokusník i pokusný), ve kterých je právě tatáž verze – nejpokusnější napřed
        val same = Tester.channels(context).reversed()
            .filter { AtvInstall.versionCode(fetchText(UpdateCheck.url(it, "version.txt"))) == ownCode }
        for (f in files) {
            val urls = same.map { UpdateCheck.url(it, f) } +
                "https://github.com/ReCaptionAS/ReCaption/releases/download/v$ownName/$f"
            val cached = File(dir, f.removeSuffix(".apk") + "-$ownCode.apk")
            for (u in urls) {
                check()
                if (download(u, cached, progress) && verified(cached, ownCode)) return cached
                cached.delete()
            }
        }
        throw AtvException(AtvError.DOWNLOAD)
    }

    /** Stažené APK je ReCaption téže verze a se stejným podpisem jako tento telefon, a umí kreslit pruh (varianta pro TV). */
    @Suppress("DEPRECATION")
    private fun verified(apk: File, ownCode: Long): Boolean = try {
        val pm = context.packageManager
        val sigFlag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val a = pm.getPackageArchiveInfo(apk.path, sigFlag or PackageManager.GET_PERMISSIONS)
        val o = pm.getPackageInfo(context.packageName, sigFlag)
        fun sigs(p: PackageInfo): Set<String> = (if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures)
            ?.map { it.toCharsString() }?.toSet() ?: emptySet()
        a != null && a.packageName == context.packageName && code(a) == ownCode &&
            sigs(a).isNotEmpty() && sigs(a) == sigs(o) &&
            a.requestedPermissions?.contains(android.Manifest.permission.SYSTEM_ALERT_WINDOW) == true
    } catch (_: Exception) { false }

    private fun fetchText(url: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000; c.useCaches = false
        try { if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText().take(200) } else null } finally { c.disconnect() }
    } catch (_: Exception) { null }

    /** Stáhne [url] do [to] (nejvýš 150 MB); [progress] podíl 0..1, null = velikost neznámá. */
    private fun download(url: String, to: File, progress: (Float?) -> Unit): Boolean = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 30_000; c.instanceFollowRedirects = true
        try {
            if (c.responseCode != 200) false
            else {
                val total = c.contentLengthLong
                val part = File(to.path + ".part")
                var got = 0L
                var shown = -1
                c.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            check()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            got += n
                            if (got > 150L * 1024 * 1024) throw IOException("moc velké")
                            val pct = if (total > 0) (got * 50 / total).toInt() else -1
                            if (pct != shown) { shown = pct; progress(if (total > 0) (got.toFloat() / total).coerceAtMost(1f) else null) }
                        }
                    }
                }
                (total <= 0 || got == total) && part.renameTo(to)
            }
        } finally { c.disconnect() }
    } catch (e: AtvException) { throw e } catch (_: Exception) { false }

    /** Výjimka ze spojení → co říct hráči (podle kroku, ve kterém nastala). */
    private fun classify(e: Exception, t: AtvInstall.Target?): AtvError {
        val chain = generateSequence<Throwable>(e) { it.cause }.take(8).toList()
        val timeout = chain.any { it is SocketTimeoutException }
        val early = phase == AtvPhase.CONNECT || phase == AtvPhase.CONFIRM
        if (chain.any { it is AdbAuthException }) return AtvError.REFUSED
        if (chain.any { it is ConnectException || it is NoRouteToHostException }) return AtvError.CONNECT
        if (early) return when {
            // čekali jsme na „Povolit ladění?“ v televizi a nikdo nepotvrdil
            timeout && phase == AtvPhase.CONFIRM -> AtvError.NO_ANSWER
            timeout -> AtvError.CONNECT
            // port odpověděl, ale ne jako ladění přes síť: nejspíš Bezdrátové ladění (Android 11+, TLS s párováním)
            t != null && t.port != AtvInstall.ADB_PORT -> AtvError.WIRELESS
            // televize spojení při prvním dotazu zavřela = hráč zvolil Zrušit
            phase == AtvPhase.CONFIRM -> AtvError.REFUSED
            else -> AtvError.CONNECT
        }
        if (timeout) return AtvError.TIMEOUT
        return when (phase) {
            AtvPhase.PACKAGE -> AtvError.PACKAGE
            AtvPhase.DOWNLOAD -> AtvError.DOWNLOAD
            AtvPhase.INSTALL -> AtvError.INSTALL
            else -> if (e is IOException) AtvError.CONNECT else AtvError.VERIFY
        }
    }

    private fun launch(d: Dadb): Boolean = runCatching {
        val extra = displayHost?.let { " --es ${MainActivity.EXTRA_DISPLAY_HOST} $it" }
            ?: phoneKey?.let { " --es ${MainActivity.EXTRA_PHONE_KEY} $it" } ?: ""
        AtvInstall.launched(d.shell("am start -n ${AtvInstall.ACTIVITY}$extra").allOutput)
    }.getOrDefault(false)
}
