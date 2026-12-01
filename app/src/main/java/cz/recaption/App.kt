package cz.recaption

import android.app.Application
import cz.recaption.core.TvLog
import java.io.File

/**
 * Aplikace jako celek – vzniká jako první, ještě před obrazovkou, službou překladu i Usnadněním.
 * Proto se tu hned zapíná zápis pádů ([CrashLog]), ať se zachytí pád v kterékoli části.
 * Taky sem patří soubor se záznamem z televize ([TvLog]) a obnovení záznamu v síti
 * ([NetLogShare]), když ho uživatel zapnul a ještě nevypršel.
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // stopa „co běží v nativní části“ (NativeStopa): přečíst tu z minulého procesu dřív, než se začne nová
        NativeStopa.init(this)
        // pád v nativní části / zamrznutí od minulého spuštění (Android 11+) → automatické hlášení, na pozadí
        try { ExitReasons.check(this) } catch (_: Throwable) {}
        if (android.os.Build.VERSION.SDK_INT >= 35) registerActivityLifecycleCallbacks(SystemBarsPadding)
        TvLog.file = File(filesDir, TvLog.FILE)
        val appCtx = this
        // Zkouška TV (aplikace v TV 1.6.18) a Zkouška zařízení: soubor s posledními výsledky a řádek do záznamu událostí
        cz.recaption.core.TvSchop.file = File(filesDir, cz.recaption.core.TvSchop.FILE)
        cz.recaption.core.TvSchop.onLine = { l -> cz.recaption.core.DiagLog.add(l); EventFile.init(appCtx); EventFile.add(l) }
        // Poslat ve Zkoušce TV: telefon výsledek hned odešle do schránky a TV vrátí kód (na vlastním vlákně – volá se ze spojení s TV)
        cz.recaption.core.TvSchop.onSend = { line, done ->
            Thread({ done(AutoReportSender.sendCheck(appCtx, line)) }, "tp-zkouska-tv").apply { isDaemon = true; start() }
        }
        // titulky ke čtení v telefonu: historie v souboru, posledních pár do paměti na pozadí
        cz.recaption.core.ReadFeed.file = File(filesDir, cz.recaption.core.ReadFeed.FILE)
        cz.recaption.core.ReadFeed.load()
        // testerské APK ze zkušebního kanálu zapne testera (Tester.kt)
        try { Tester.refresh(this) } catch (_: Throwable) {}
        // verze z Google Play se sama neaktualizuje (Obchod.kt); ve verzi z webu se tím nic nemění
        Obchod.init(this)
        // z čeho se překládá (volba „Překládat z“, výchozí angličtina) – offline překladač ho potřebuje od začátku
        try { OfflineTranslator.source = Prefs.sourceLang(this) } catch (_: Throwable) {}
        try { NetLogShare.resume(this) } catch (_: Throwable) {}
        // stažený seznam her (profily), když je novější než vestavěný – jinak zůstává vestavěný
        GameListUpdate.load(this)
        // „tady je telefon“ pro službu v TV LG (TvHint): minulá připojená TV a TV LG z nahrávání; nová připojená TV se uloží
        val app = this
        cz.recaption.core.TvHint.knownHosts = {
            listOfNotNull(Prefs.tvLastHost(app), try { LgVault(app).lastIp.takeIf { it.isNotEmpty() } } catch (_: Throwable) { null })
        }
        cz.recaption.core.TvHint.onTvHost = { h -> try { Prefs.setTvLastHost(app, h) } catch (_: Throwable) {} }
        refreshSupport(this)
    }

    companion object {
        /**
         * Čtvereček „Podpořit ReCaption“ pro aplikaci v TV LG/Samsung (zpráva podpora): rovnou QR platba podle jazyka
         * aplikace (slovenština PAY by square na účet v eurech, jinak česká QR platba) – lidé ho skenují v aplikaci banky,
         * odkaz na stránku by na témže telefonu nešel naskenovat. Na pozadí; znovu po změně jazyka aplikace.
         */
        fun refreshSupport(c: android.content.Context) {
            val text = try { cz.recaption.core.SupportPayment.qrText(Prefs.uiLang(c)) } catch (_: Throwable) { return }
            Thread({
                try {
                    val bmp = QrImage.bitmap(text) ?: return@Thread
                    val out = java.io.ByteArrayOutputStream()
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                    cz.recaption.core.TvSender.support = cz.recaption.core.TvSender.supportMessage("data:image/png;base64," +
                        android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP))
                } catch (_: Throwable) {}
            }, "tp-kafe").start()
        }
    }
}
