package cz.recaption

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import cz.recaption.core.DiagLog
import cz.recaption.core.DisplayClient
import cz.recaption.core.DisplayEvent
import cz.recaption.core.DisplayFinder
import cz.recaption.core.DisplaySearchPlan
import cz.recaption.core.I18n
import cz.recaption.core.TvSender

/**
 * Služba pro „jen displej" ([cz.recaption.core.TvType.ANDROID_DISPLAY], `android-tv-jako-displej.md`):
 * místo čtení a OCR ([TranslatorService]) jen [DisplayClient] (WebSocket klient) a [DisplayOverlay]
 * (pruh přes hru). Samostatná služba, ne režim [TranslatorService] – nic ze čtení konzole, párování
 * ani jazykového balíčku se tu nepoužívá.
 */
class DisplayService : Service() {
    companion object {
        private const val CHANNEL = "recaption_display"
        private const val NOTIF_ID = 2
        const val ACTION_STOP = "cz.recaption.display.STOP"
        const val ACTION_QUIT = "cz.recaption.display.QUIT"

        @Volatile var running = false
            private set
        @Volatile var status: DisplayClient.Status = DisplayClient.Status.CONNECTING
            private set
        /** Telefon, ke kterému je zobrazovač připojený (null = žádný). */
        @Volatile var phone: String? = null
            private set
        /**
         * Hráč dal Zastavit v notifikaci – otevřené Domů zobrazovače ho pak samo znovu nespustí (dřív se do ~1 s vrátil).
         * Platí jako Zastavit na Domů: do Spustit, přepnutí režimu nebo nového otevření appky ([MainActivity]).
         */
        @Volatile var stoppedByUser = false
    }

    /** Kdy prohledat celou síť (přestávky po neúspěchu, ne při zhasnuté obrazovce). */
    private val search = DisplaySearchPlan()

    private var client: DisplayClient? = null
    private var overlay: DisplayOverlay? = null
    /** Úkol, menu, telefon a další texty hry mimo pruh ([DisplayLayers]). */
    private var layers: DisplayLayers? = null
    /** Poslední zpráva každé vrstvy – po přestavění oken ([a11yTick]) se hned ukáže znovu (telefon ji pošle až při změně). */
    private val lastLayers = java.util.concurrent.ConcurrentHashMap<Class<*>, DisplayEvent>()
    /** Běželo Usnadnění, když se [overlay] vytvořil – viz [a11yHandler] a stejná poznámka u `TranslatorService.overlayA11y`. */
    private var overlayA11y = false
    private val a11yHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val a11yTick = object : Runnable {
        override fun run() {
            if (!running) return
            val now = TitulkyAccessibility.instance != null
            if (now != overlayA11y) {
                DiagLog.add("DISPLAY|A11Y|" + (if (now) "usnadnění znovu běží" else "usnadnění zmizelo") + "|pruh se vytváří znovu")
                val dm = resources.displayMetrics
                overlay?.destroy()
                overlay = DisplayOverlay(this@DisplayService, dm.widthPixels, dm.heightPixels)
                layers?.destroy()
                layers = DisplayLayers(this@DisplayService, dm.widthPixels, dm.heightPixels).also { l -> lastLayers.values.forEach { l.handle(it) } }
                overlayA11y = now
            }
            a11yHandler.postDelayed(this, 2000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stoppedByUser = true; stopSelf(); return START_NOT_STICKY }
        if (intent?.action == ACTION_QUIT) { stoppedByUser = true; AppQuit.quit(this, "ukončit v notifikaci zobrazovače"); return START_NOT_STICKY }
        if (running) return START_STICKY
        running = true
        startForegroundCompat(buildNotification())
        val dm = resources.displayMetrics
        overlay = DisplayOverlay(this, dm.widthPixels, dm.heightPixels)
        layers = DisplayLayers(this, dm.widthPixels, dm.heightPixels)
        overlayA11y = TitulkyAccessibility.instance != null
        a11yHandler.postDelayed(a11yTick, 2000)
        val app = applicationContext
        client = DisplayClient(
            // jako aplikace v TV LG/Samsung: minulá adresa, a když dvakrát po sobě nejde (nebo žádná není), celá síť
            // (1.4-rc3) celá síť jen s přestávkami po neúspěchu a ne při zhasnuté obrazovce – uložená adresa se zkouší dál
            // každé ~3 s; vlastní adresa zařízení se nebere (cizí appka v TV by si jinak port 8787 otevřela sama)
            hostFor = { failures ->
                val own = NetInfo.homeAddress(app)
                val saved = Prefs.displayHost(app)?.takeIf { it != own && it != "127.0.0.1" && it != "localhost" }
                val screenOn = try { getSystemService(android.os.PowerManager::class.java)?.isInteractive != false } catch (_: Throwable) { true }
                if (!search.shouldSearch(saved != null, failures, System.currentTimeMillis(), screenOn)) saved
                else {
                    status = DisplayClient.Status.FINDING
                    DiagLog.add("DISPLAY|hledám telefon v síti")
                    val found = DisplayFinder.find(DisplayFinder.candidates(own, saved), isCancelled = { !running })
                    search.searched(found != null, System.currentTimeMillis())
                    found?.also { Prefs.setDisplayHost(app, it); DiagLog.add("DISPLAY|telefon nalezen: $it") }
                        ?: saved.also { DiagLog.add("DISPLAY|telefon nenalezen, další hledání za chvíli") }
                }
            },
            port = TvSender.PORT,
            model = Build.MODEL ?: "Android TV", version = DisplayFinder.announceVersion(BuildConfig.VERSION_NAME),
            // vždy aktuální overlay – [a11yTick] ho za běhu může přestavět ([overlayA11y])
            onEvent = { e ->
                when (e) {
                    is DisplayEvent.Shown -> overlay?.show(e)
                    is DisplayEvent.Hidden -> overlay?.hide()
                    is DisplayEvent.Disconnected -> { lastLayers.clear(); layers?.clear() }
                    else -> { lastLayers[e.javaClass] = e; layers?.handle(e) }
                }
            },
            onStatus = { s ->
                status = s; phone = client?.connectedHost; DiagLog.add("DISPLAY|${s.name}")
                if (s == DisplayClient.Status.CONNECTED) search.connected()
            },
            log = { DiagLog.add(it) },
        ).also { it.start() }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        phone = null
        a11yHandler.removeCallbacks(a11yTick)
        client?.stop(); client = null
        overlay?.destroy(); overlay = null
        layers?.destroy(); layers = null
        lastLayers.clear()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val l = Prefs.uiLang(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "ReCaption", NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val stopPi = PendingIntent.getService(this, 11, Intent(this, DisplayService::class.java).setAction(ACTION_STOP), flags)
        val openPi = PendingIntent.getActivity(this, 12, Intent(this, MainActivity::class.java), flags)
        val noIcon: android.graphics.drawable.Icon? = null
        return Notification.Builder(this, CHANNEL)
            .setContentTitle(I18n.t(l, "ds_title"))
            .setContentText(I18n.t(l, "n_text"))
            .setSmallIcon(R.drawable.ic_notify)
            .setContentIntent(openPi)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(noIcon, I18n.t(l, "b_stop"), stopPi).build())
            .addAction(Notification.Action.Builder(noIcon, I18n.t(l, "b_quit"),
                PendingIntent.getService(this, 13, Intent(this, DisplayService::class.java).setAction(ACTION_QUIT), flags)).build())
            .build()
    }

    private fun startForegroundCompat(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NOTIF_ID, n)
    }
}
