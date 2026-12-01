package cz.recaption

import cz.recaption.core.TvSettings

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import cz.recaption.core.Console
import cz.recaption.core.TvSender
import cz.recaption.core.TvType

/**
 * Typ televize na jednom místě, aby ho šlo nabídnout odkudkoli (Domů, Nastavení, průvodce prvním
 * spuštěním): Android TV (pruh ukazuje toto zařízení, výchozí), LG (webOS) nebo Samsung (Tizen) –
 * tam toto zařízení jen čte a překládá a věty posílá aplikaci ReCaption v televizi (core/TvSender.kt).
 *
 *  - [show] – nabídka typů; vybraný typ uloží ([set]) a zavolá `onPicked`,
 *  - [set] – uloží typ a pošle ho běžícímu překladu (i z voleb v průvodci),
 *  - [short] – televize do souhrnného řádku na Domů („LG OLED55B7 · připojeno“),
 *  - [needsInstall] – má se nabízet nahrání aplikace do televize (aplikace se z ní ještě nikdy neohlásila)?
 *  - [openInstall] – průvodce nahráním pro LG / Samsung.
 */
object TvChoice {
    fun label(c: Context, type: TvType): String = c.tx("tv_type_" + type.key)

    /** Uloží typ televize a hned ho pošle běžícímu překladu. */
    fun set(activity: Activity, t: TvType) {
        Prefs.setTvType(activity, t)
        if (TranslatorService.running) {
            activity.startService(Intent(activity, TranslatorService::class.java).setAction(TranslatorService.ACTION_RELOAD))
        }
    }

    /** Nabídka typů televize. Vybraný typ se hned uloží a projeví v běžícím překladu. */
    fun show(activity: Activity, onPicked: (TvType) -> Unit = {}) {
        val saved = Prefs.tvType(activity)
        val tvDevice = NetInfo.isTvDevice(activity)
        // Na Android TV (přání majitele 26. 11. 2026): televize sama (vstupy HDMI) dostane jen Android TV – LG ani Samsung
        // být nemůže; krabička vidí i LG/Samsung / jinou Android TV s popisem, proč (čte a posílá do té TV).
        // Dřív zvolený typ zůstává v nabídce vždy, ať o něj nikdo nepřijde.
        val types = if (tvDevice && NetInfo.isBuiltInTv(activity))
            TvType.values().filter { it == TvType.ANDROID || it == saved }
        else TvType.values().toList()
        fun name(t: TvType) = if (tvDevice && t.sends) activity.tx("tv_type_box_" + t.key) else label(activity, t)
        val current = types.indexOf(saved)
        fun pick(i: Int) {
            set(activity, types[i])
            onPicked(types[i])
        }
        try {
            AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(activity.tx("tv_type"))
                .setSingleChoiceItems(types.map { name(it) }.toTypedArray(), current) { d, i -> d.dismiss(); pick(i) }
                .show()
        } catch (_: Exception) {
            // nouzově: další možnost v pořadí
            pick((current + 1) % types.size)
        }
    }

    /**
     * Zapamatuje si, že se z televize daného typu někdy ohlásila aplikace ReCaption (model a verze),
     * aby Domů přestalo nabízet nahrání. Volá se při každém vykreslení – stačí levné čtení.
     */
    private fun remember(c: Context, type: TvType) {
        val a = TvSender.lastSeen?.announce ?: return
        val p = type.platform ?: return
        if (a.platform != p) return
        val v = listOfNotNull(a.model, a.version).joinToString(" · ")
        if (Prefs.tvSeen(c, p) != v) Prefs.setTvSeen(c, p, v)
    }

    /** Ohlásila se už někdy aplikace z televize tohoto typu? */
    fun seen(c: Context, type: TvType): Boolean {
        remember(c, type)
        return type.platform?.let { Prefs.tvSeen(c, it) } != null
    }

    // Android TV jako zobrazovač stejně jako LG/Samsung (od 1.3.3): nahrát, dokud se z TV ReCaption neohlásí
    fun needsInstall(c: Context, type: TvType = Prefs.tvType(c)): Boolean = type.sends && !seen(c, type)

    /**
     * Verze aplikace pro televizi, kterou telefon do TV nahraje: z APK (receiver-manifest.json), nebo novější stažená
     * z vydání (od 1.0.3, [TvPackages]); null = nejde zjistit. Android TV jako zobrazovač dostane ReCaption téže verze
     * jako tento telefon ([AtvInstaller], varianta pro TV), ohlašuje ji třemi čísly ([cz.recaption.core.DisplayFinder.announceVersion]).
     */
    fun bundledVersion(c: Context, type: TvType): String? =
        if (type == TvType.ANDROID_DISPLAY) cz.recaption.core.DisplayFinder.announceVersion(BuildConfig.VERSION_NAME)
        else bundled.getOrPut(type) { TvPackages.version(c, type) ?: "" }.ifEmpty { null }

    /** Čte se jen jednou (Domů ji potřebuje při každém překreslení); znovu až po stažení novějšího balíčku. */
    private val bundled = java.util.concurrent.ConcurrentHashMap<TvType, String>()

    /** Stažen novější balíček pro TV ([TvPackages]) → verzi přečíst znovu. */
    fun forgetBundled() = bundled.clear()

    /**
     * Verze z uloženého ohlášení: „model · verze“, nebo jen „verze“ (po nahrání do TV, která se od spuštění
     * aplikace ještě neohlásila – do 0.97.30 se to četlo jako „bez verze“ a Domů hlásilo „LG ? · nová …“);
     * null = aplikace v televizi před 1.1.0 verzi neposílala (jen model).
     */
    internal fun storedVersion(v: String): String? {
        val last = v.substringAfterLast(" · ").trim()
        return last.takeIf { VERSION.matches(it) }
    }
    private val VERSION = Regex("\\d+(\\.\\d+)+")

    /**
     * V televizi je starší ReCaption než to, které nese tohle APK → (verze v televizi, nová verze), jinak null.
     * Verzi v televizi bere z posledního ohlášení (i z dřívějška, `Prefs.tvSeen`).
     */
    fun outdated(c: Context, type: TvType = Prefs.tvType(c)): Pair<String, String>? {
        val p = type.platform ?: return null
        val bundled = bundledVersion(c, type) ?: return null
        val live = TvSender.lastSeen?.announce?.takeIf { it.platform == p }
        // uloženo „model · verze“; aplikace v televizi před 1.1.0 verzi neposílala → bez verze (= zastaralá)
        val seen = live ?: Prefs.tvSeen(c, p)?.let { cz.recaption.core.TvAnnounce(p, storedVersion(it), null, null, null) } ?: return null
        val check = cz.recaption.core.TvCheck.of(seen, p, bundled)
        return if (check == cz.recaption.core.TvCheck.OLDER || check == cz.recaption.core.TvCheck.NO_VERSION)
            (seen.version ?: "?") to bundled else null
    }

    /**
     * Co o aplikaci v TV ukázat ([cz.recaption.core.TvAppAdvice]): fungující aplikace v TV se nikdy nevynucuje
     * k novému nahrání; u TV Samsung se nová verze jen nabízí a dá se odložit ([postpone]).
     */
    fun advice(c: Context, type: TvType = Prefs.tvType(c)): cz.recaption.core.TvAppAdvice {
        val p = type.platform ?: return cz.recaption.core.TvAppAdvice.NONE
        val everSeen = seen(c, type)
        val bundled = bundledVersion(c, type)
        val live = TvSender.lastSeen?.announce?.takeIf { it.platform == p }
        val ann = live ?: Prefs.tvSeen(c, p)?.let { cz.recaption.core.TvAnnounce(p, storedVersion(it), null, null, null) }
        val check = if (bundled == null) cz.recaption.core.TvCheck.WAITING else cz.recaption.core.TvCheck.of(ann, p, bundled)
        return cz.recaption.core.TvAppAdvice.of(everSeen, check, bundled, quiet = type == TvType.SAMSUNG, postponed = Prefs.tvUpdLater(c, p))
    }

    /** „Později“ u nabídky nové verze aplikace v TV: tahle verze se už nenabízí (další novější ano). */
    fun postpone(c: Context, type: TvType) {
        val p = type.platform ?: return
        bundledVersion(c, type)?.let { Prefs.setTvUpdLater(c, p, it) }
    }

    /**
     * Verze ReCaptionu v televizi, když je stejná nebo novější než přibalená (= není co nahrávat);
     * null = televize se neohlásila, nebo je v ní starší verze.
     */
    fun upToDate(c: Context, type: TvType = Prefs.tvType(c)): String? {
        val p = type.platform ?: return null
        val bundled = bundledVersion(c, type) ?: return null
        val live = TvSender.lastSeen?.announce?.takeIf { it.platform == p }
        // uloženo „model · verze“; aplikace v televizi před 1.1.0 verzi neposílala → bez verze (= zastaralá)
        val seen = live ?: Prefs.tvSeen(c, p)?.let { cz.recaption.core.TvAnnounce(p, storedVersion(it), null, null, null) } ?: return null
        return if (cz.recaption.core.TvCheck.of(seen, p, bundled).ok) seen.version else null
    }

    /**
     * Televize do souhrnného řádku na Domů: „Android TV“, nebo u LG/Samsungu značka, model (když se
     * televize už ohlásila) a stav spojení („LG OLED55B7 · připojeno“). Druhá hodnota = připojeno.
     */
    fun short(c: Context): Pair<String, Boolean> {
        val type = Prefs.tvType(c)
        val name = when (type) { TvType.ANDROID -> "Android TV"; TvType.ANDROID_DISPLAY -> "Android TV"; TvType.LG -> "LG"; TvType.SAMSUNG -> "Samsung" }
        if (!type.sends) return name to false
        val model = TvSender.lastSeen?.announce?.takeIf { it.platform == type.platform }?.model
        val connected = TranslatorService.tvConnected > 0
        val state = when {
            connected -> c.tx("tv_st_on")
            seen(c, type) -> c.tx("tv_st_off")
            else -> c.tx("tv_st_never")
        }
        return (name + (model?.let { " $it" } ?: "") + " · " + state) to connected
    }

    /**
     * [update] = z Domů u starší aplikace v TV LG: rovnou aktualizovat, stránka s přípravou jen při chybě (od 0.97.39);
     * u TV Samsung krátká stránka „Update v Apps2Samsungu“ místo celého průvodce nahráním (1. 12. 2026).
     * [wizard] = z kroku Televize v průvodci: po úspěchu se stránka sama zavře (krok pak ukáže ✔).
     */
    fun openInstall(activity: Activity, type: TvType = Prefs.tvType(activity), update: Boolean = false, wizard: Boolean = false) {
        // varianta appky "box" neumí nahrát ReCaption do TV LG/Samsung (chybí SSH/ADB knihovny, 1.3.2 - Play Protect):
        // krabička jako čtečka pro LG/Samsung je od 26. 11. 2026 vždy "box", aplikaci do TV nahraje telefon nebo PC
        if (NetInfo.isBoxFlavor()) {
            if (type != TvType.ANDROID) try {
                AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setMessage(activity.tx("wv_upload_elsewhere"))
                    .setPositiveButton(activity.tx("ok")) { d, _ -> d.dismiss() }
                    .show()
            } catch (_: Exception) {}
            return
        }
        val cls = when (type) {
            TvType.LG -> LgInstallActivity::class.java
            TvType.SAMSUNG -> SamsungInstallActivity::class.java
            // Android TV jako zobrazovač: ReCaption (varianta pro TV) z telefonu přes ladění po síti, spustí se jako zobrazovač
            TvType.ANDROID_DISPLAY -> AtvInstallActivity::class.java
            TvType.ANDROID -> return
        }
        activity.startActivity(Intent(activity, cls).putExtra(LgInstallActivity.EXTRA_UPDATE, update && (type == TvType.LG || type == TvType.SAMSUNG))
            .putExtra(LgInstallActivity.EXTRA_WIZARD, wizard)
            .putExtra(AtvInstallActivity.EXTRA_DISPLAY, type == TvType.ANDROID_DISPLAY))
    }

    /** Popisek tlačítka k nahrání aplikace do televize daného typu; u LG se starší verzí „Aktualizovat…“. */
    fun installLabel(c: Context, type: TvType): String = c.tx(when {
        type == TvType.ANDROID_DISPLAY -> "at_open"
        type != TvType.LG -> "ss_open"
        outdated(c, type) != null -> "lg_open_upd"
        else -> "lg_open"
    })
}

/**
 * Spojení s aplikací v televizi LG/Samsung i tehdy, když překlad neběží (jen dokud je ReCaption vidět):
 * Domů pak ukazuje skutečný stav „LG … · připojeno“ ještě před Spustit. Při spuštění překladu se
 * zavře a port převezme služba ([TranslatorService] volá [stop] před vlastním TvSender).
 */
/** Volby vzhledu z ovladače televize ([TvSettings]) – stejně jako v Titulkách v telefonu. */
object TvLookPrefs {
    fun message(c: android.content.Context): String = TvSettings.message(Prefs.opacity(c), Prefs.textSize(c), Prefs.matchSize(c),
        Prefs.layout(c).position, Prefs.showOriginal(c), Prefs.barPad(c), Prefs.coloredSpeaker(c), Prefs.origSp(c), Prefs.textColorIndex(c),
        Prefs.sporicLuna(c), Prefs.sporicVideo(c), Prefs.sporicVideoDefault(c))

    fun apply(c: android.content.Context, ch: TvSettings.Change) {
        when (ch) {
            is TvSettings.Change.Opacity -> Prefs.setOpacity(c, ch.percent)
            is TvSettings.Change.TextSize -> if (ch.sp == 0) Prefs.setMatchSize(c, true)
                else { Prefs.setMatchSize(c, false); Prefs.setTextSize(c, ch.sp) }
            is TvSettings.Change.Position -> Prefs.setLayout(c, Prefs.layout(c).withPosition(ch.position))
            is TvSettings.Change.Original -> Prefs.setShowOriginal(c, ch.show)
            is TvSettings.Change.Pad -> Prefs.setBarPad(c, ch.pad)
            is TvSettings.Change.Names -> Prefs.setColoredSpeaker(c, ch.colored)
            is TvSettings.Change.OrigSize -> Prefs.setOrigSp(c, ch.sp)
            is TvSettings.Change.TextColor -> Prefs.setTextColorIndex(c, ch.index)
        }
    }
}

/**
 * Host PC IP z režimu vývojáře TV Samsung (od 1.4.5): REST API televize (`:8001/api/v2/`, [LgFinder.samsungInfo]) na poslední
 * adrese TV, ze které se připojila. Zjišťuje se na pozadí nejvýš jednou za 2 min; null = nevíme (TV neodpověděla).
 */
object SamsungDevCheck {
    @Volatile var hostPcIp: String? = null
        private set
    @Volatile private var host: String? = null
    @Volatile private var at = 0L
    @Volatile private var busy = false

    fun poke(c: android.content.Context) {
        val h = Prefs.tvLastHost(c) ?: return
        val now = android.os.SystemClock.elapsedRealtime()
        if (busy || (h == host && now - at < 120_000L)) return
        busy = true
        Thread {
            try { hostPcIp = LgFinder.samsungInfo(h)?.developerIp; host = h; at = now } catch (_: Throwable) {} finally { busy = false }
        }.start()
    }
}

object TvIdle {
    @Volatile private var sender: TvSender? = null

    /** Kolik televizí je připojeno k čekajícímu spojení; null = neběží. */
    val connected: Int? get() = sender?.takeIf { it.running }?.connected

    @Synchronized fun ensure(c: android.content.Context) {
        stopTimer.removeCallbacks(stopTask)
        if (TranslatorService.running || !Prefs.tvSend(c)) { stop(); return }
        if (sender?.running != true) {
            val s = TvSender { android.util.Log.i("TP_TEST", "TV|$it"); cz.recaption.core.DiagLog.add("TV|$it") }
            // „Vzhled titulků“ z televize i bez spuštěného překladu: uložit jako z telefonu a poslat zpět
            val app = c.applicationContext
            s.onChange = { ch -> android.os.Handler(android.os.Looper.getMainLooper()).post { TvLookPrefs.apply(app, ch); ensure(app) } }
            sender = if (s.start()) s else null
        }
        // stav pro televizi (překlad neběží, konzole, jazyk, hra) a volby vzhledu – posílá se jen změna
        if (sender != null) Ps5Probe.poke(c)
        sender?.sendStatus(TvStatus.message(c))
        sender?.sendSettings(TvLookPrefs.message(c))
    }

    @Synchronized fun stop() { stopTimer.removeCallbacks(stopTask); sender?.stop(); sender = null }

    /**
     * Aplikace se schovala (zavřená, jiná aplikace): spojení s TV ještě [GRACE_MS] drží (přání majitele 22. 11. 2026 – po
     * zavření a otevření aplikace byla TV zase „nepřipojeno“ a musela telefon v síti hledat znovu). Otevřený port nic nestojí,
     * stav se do TV mezitím neposílá; po návratu ([ensure]) se zavření zruší. Proces může systém ukončit dřív – pak se TV
     * připojí znovu jako dřív.
     */
    fun stopLater() { stopTimer.removeCallbacks(stopTask); stopTimer.postDelayed(stopTask, GRACE_MS) }

    private const val GRACE_MS = 10 * 60_000L
    private val stopTimer = android.os.Handler(android.os.Looper.getMainLooper())
    private val stopTask = Runnable { if (!UiState.visible && !TranslatorService.running) stop() }

    /**
     * Překlad se zastavil a aplikace je vidět: spojení služby s televizí převezme obrazovka aplikace (od 0.97.71, přání majitele) –
     * televize zůstane připojená a nemusí telefon znovu hledat („ReCaption · připojeno“, oranžová jen konzole).
     */
    @Synchronized fun adopt(c: android.content.Context, s: TvSender) {
        if (!s.running || TranslatorService.running || !Prefs.tvSend(c)) { s.stop(); return }
        sender?.takeIf { it !== s }?.stop()
        val app = c.applicationContext
        s.onChange = { ch -> android.os.Handler(android.os.Looper.getMainLooper()).post { TvLookPrefs.apply(app, ch); ensure(app) } }
        s.onAnnounce = { a -> TvProfile.onAnnounce(app, a) }
        sender = s
        s.sendStatus(TvStatus.message(c))
    }

    /** Spuštění překladu: služba si vezme otevřené spojení obrazovky aplikace (stejný port), televize se znovu nepřipojuje. */
    @Synchronized fun take(): TvSender? { val s = sender?.takeIf { it.running }; sender = null; return s }
}

/**
 * Stav pro aplikaci v televizi LG/Samsung (od 0.97.14, televize od 1.5.0): stejné body jako Domů –
 * konzole a obraz, překlad (běží / neběží), jazyk a DeepL, hra. Krátké stavové řádky, žádné věty.
 */
object TvStatus {
    // řádek „čtení je pomalé“ jde do TV s příznakem samostatně (aplikace v TV 1.6.7 ho ukáže sám v průhledném panelu)
    fun message(c: android.content.Context): String {
        val slow = setOf(c.tx("tvs_slow_bg"), c.tx("tvs_slow"), c.tx("tvs_slow_ss"))
        return TvSender.statusMessage(rows(c)) { t -> slow.any { t.contains(it) } }
    }

    /**
     * Má stav přes hru v režimu „dynamicky“ zůstat? Jen když hráč bez zásahu nic neuvidí: konzole spí, obraz nejde,
     * spojení selhalo, nebo chybí jazykový balíček. Jazyk, DeepL a odhad hry se ukážou jen na chvíli po změně.
     */
    fun sticky(c: android.content.Context): Boolean {
        if (!TranslatorService.running || TranslatorService.demo) return false
        if (Prefs.console(c) == Console.PLAYSTATION && Ps5Link.asleep) return true
        val st = TranslatorService.linkStatus().stage
        if (st == cz.recaption.core.LinkStatus.Stage.STALLED || st == cz.recaption.core.LinkStatus.Stage.NO_IMAGE ||
            st == cz.recaption.core.LinkStatus.Stage.FAILED) return true
        return !OfflineTranslator.isReady(Prefs.lang(c))
    }

    fun rows(c: android.content.Context): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val console = Prefs.console(c)
        val name = when (console) {
            Console.PLAYSTATION -> Prefs.ps5Host(c)?.name
            Console.XBOX -> if (XboxAccount.ready(c)) XboxAccount.consoleName(c) else null
        } ?: if (console == Console.XBOX) "Xbox" else "PS5"
        // první řádek: na čem ReCaption čte a jestli překládá (přání majitele 22. 11. 2026 – TV ukazovala jen
        // „ReCaption · připojeno“ a zelené řádky, takže to vypadalo, že všechno běží, i když překlad v telefonu stál)
        val running = TranslatorService.running && !TranslatorService.demo
        val device = c.tx(if (NetInfo.isHandheld(c)) "tvs_dev_phone" else "tvs_dev_box")
        // jen pro TV LG / Samsung – na Android TV čte a ukazuje totéž zařízení
        if (Prefs.tvSend(c)) out += (if (running) "ok" else "pozor") to "$device · " + c.tx(if (running) "tvs_run" else "tvs_off")
        // čtení náhle zpomalilo (24. 11. 2026, core/ReadSlowdown): typicky telefon přepnutý do jiné aplikace nebo zhasnutý –
        // Android pak čtení přibrzdí a hráč u TV neví proč. Oranžový řádek drží stav v TV na obrazovce, dokud se to nespraví.
        // Když obraz z konzole nejde vůbec a aplikace je vidět, stačí řádek konzole pod tím.
        if (running && Prefs.tvSend(c) && TranslatorService.readSlow) {
            val hidden = NetInfo.isHandheld(c) && !UiState.visible
            if (hidden || TranslatorService.linkStatus().stage == cz.recaption.core.LinkStatus.Stage.IMAGE)
                // telefon Samsung uspává aplikace na pozadí sám – krátce, co vypnout (podrobně pomoc/telefon.md#pozadi)
                out += "pozor" to "$device · " + c.tx(when {
                    hidden && NetInfo.isSamsungPhone(c) -> "tvs_slow_ss"
                    hidden -> "tvs_slow_bg"
                    else -> "tvs_slow"
                })
        }
        // výpadky obrazu s konkrétní příčinou (28. 11. 2026, core/NetTrouble) – stejně jako na Domů, jen informace v TV
        if (running) for (cause in TranslatorService.netCauses(c)) out += "pozor" to c.tx(if (console == Console.XBOX) "nt_img_xbox" else "nt_img_ps") +
            " · " + c.tx("nt_drops") + " (" + c.tx(when (cause) {
                cz.recaption.core.NetTrouble.Cause.SCREEN_OFF -> "nt_screen"
                cz.recaption.core.NetTrouble.Cause.WEAK_SIGNAL -> "nt_weak"
                cz.recaption.core.NetTrouble.Cause.WIFI_24 -> "nt_wifi24"
            }) + ")"
        if (running) {
            val (b, st) = if (console == Console.PLAYSTATION && Ps5Link.asleep) "pozor" to c.tx("h_con_sleep") else when (TranslatorService.linkStatus().stage) {
                cz.recaption.core.LinkStatus.Stage.IMAGE -> "ok" to c.tx("tv_st_on")
                cz.recaption.core.LinkStatus.Stage.STALLED, cz.recaption.core.LinkStatus.Stage.NO_IMAGE -> "pozor" to c.tx("h_con_noimg")
                cz.recaption.core.LinkStatus.Stage.FAILED -> "pozor" to c.tx("h_con_fail")
                cz.recaption.core.LinkStatus.Stage.PAUSED -> "info" to c.tx("st_paused").lowercase()
                else -> "info" to c.tx("h_con_wait")
            }
            out += b to "$name · $st"
        } else {
            // překlad neběží: řádek konzole oranžově (od 0.97.90 nad ním i „Telefon · překlad neběží“);
            // od 0.97.75 „spárováno“ / „v klidovém režimu“ / „zapnutá“ podle hledání v síti (Ps5Probe), ne „nepřipojeno“
            val probe = if (console == Console.PLAYSTATION) Ps5Probe.state else null
            // zapnutá PS5 zeleně jako na Domů (od 0.97.101 – dřív v TV oranžově, v aplikaci zeleně); že překlad neběží,
            // říká řádek „Telefon · překlad neběží“ nad tím
            out += (if (Prefs.consoleReady(c) && probe == Ps5Probe.State.ON) "ok" else "pozor") to "$name · " + c.tx(when {
                !Prefs.consoleReady(c) -> "sum_nopair"
                probe == Ps5Probe.State.ON -> "h_con_on"
                probe == Ps5Probe.State.REST -> "h_con_sleep"
                else -> "h_con_ready"
            })
        }
        // TV Samsung (od 1.4.5): při nabídce nové aplikace v TV a jiné Host PC IP než adresa telefonu – jakou adresu zadat
        // v režimu vývojáře (hned za prvním řádkem: TV ukáže nejvýš 6 řádků z telefonu)
        if (Prefs.tvSend(c) && Prefs.tvType(c) == TvType.SAMSUNG) {
            SamsungDevCheck.poke(c)
            val me = NetInfo.homeAddress(c)
            if (cz.recaption.core.SamsungHostIp.hint(TvChoice.advice(c, TvType.SAMSUNG), me, SamsungDevCheck.hostPcIp))
                out.add(minOf(1, out.size), "info" to c.tx("tvs_sam_ip").replace("%s", me ?: ""))
        }
        // bez běžícího překladu jsou jazyk a hra jen informace (šedě), ne zelené „jede“
        val okOrInfo = if (running) "ok" else "info"
        val lang = Prefs.lang(c)
        out += if (!OfflineTranslator.isReady(lang)) "pozor" to c.tx("w_model").replace("%s", Prefs.langPair(c))
            else okOrInfo to Prefs.langPair(c) + " · " + c.tx(if (DeeplTranslator.active(c)) "dl_mode_on" else "h_offline")
        // odhad jiné hry (GameGuess) se do televize neposílá – jen na telefonu, malou větou s Ano/Ne
        // (přání majitele 25. 11. 2026, rušilo to při hraní)
        val game = cz.recaption.core.GameProfiles.of(Prefs.gameId(c))
        // samočinně zapnutý profil „· rozpoznáno“ (Prefs.autoGame) – vrátit jde na Domů v aplikaci
        if (game.id != "all") out += okOrInfo to game.title + if (Prefs.autoGame(c) != null) " · " + c.tx("gp_auto") else ""
        return out
    }
}
