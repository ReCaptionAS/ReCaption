package cz.recaption.pc

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import java.io.File

/**
 * Spojení s PS5 přímo z ReCaptionu (bez chiaki-ng) – zkušební, větev `pc-remoteplay`, krok 1: spojení bez obrazu.
 * Nativní knihovna `pc/chiaki` (chiaki-ng + vrstva `ios/chiaki/plchiaki.c`, stejná jako v iPhonu) přes JNA.
 * Spojení se chová jako na Androidu a iPhonu (čtečka 🔵 účtem: video H.264 30 snímků/s – s obrazem 1080p jako silnější zařízení na Androidu (`Perf`), jinak 720p; nic navíc se konzoli neposílá).
 * Spárovací údaje bere z místa, kam je ukládá spárování ReCaptionu (`Chiaki.klice`, registr / předvolby chiaki-ng).
 */
internal object RemotePlay {
    /** Funkce knihovny (`plchiaki.h`, `rp_pc.c`); size_t = Long (Windows x64 i Mac arm64 jsou 64bitové). */
    @Suppress("FunctionName")
    interface Knihovna : Library {
        fun pl_lib_init(): Int
        fun pl_error_string(err: Int): String
        fun pl_quit_reason_string(reason: Int): String
        fun rp_pc_version(): Int
        fun pl_session_create(
            ps5: Boolean, host: String, registKey: ByteArray, registKeyLen: Long, morning: ByteArray, morningLen: Long,
            resolution: Int, fps: Int, codec: Int, logFile: String?, logVerbose: Boolean,
            eventCb: Udalost, videoCb: Video, ctx: Pointer?, err: IntByReference,
        ): Pointer?
        fun pl_session_start(s: Pointer): Int
        fun pl_session_stop(s: Pointer): Int
        fun pl_session_join(s: Pointer): Int
        fun pl_session_free(s: Pointer)
        fun pl_session_request_idr(s: Pointer): Int
        fun pl_session_set_login_pin(s: Pointer, pin: String)
        /** Totéž s nativním video callbackem (rp_video_cb z knihovny – snímky nejdou přes Javu). */
        fun pl_session_create(
            ps5: Boolean, host: String, registKey: ByteArray, registKeyLen: Long, morning: ByteArray, morningLen: Long,
            resolution: Int, fps: Int, codec: Int, logFile: String?, logVerbose: Boolean,
            eventCb: Udalost, videoCb: Pointer, ctx: Pointer?, err: IntByReference,
        ): Pointer?
        fun rp_dekoder_novy(codec: Int, cil: Pointer, velikost: Long, odstupMs: Int): Pointer?
        fun rp_dekoder_snimku(d: Pointer): Long
        fun rp_dekoder_dekodovano(d: Pointer): Long
        fun rp_dekoder_chyb(d: Pointer): Long
        fun rp_dekoder_free(d: Pointer)
        fun rp_ovladac(s: Pointer, tlacitka: Int, l2: Byte, r2: Byte, lx: Short, ly: Short, rx: Short, ry: Short): Int
        fun rp_zvuk_pripoj(s: Pointer, hlasitost: Int): Pointer?
        fun rp_zvuk_free(z: Pointer)
        fun rp_zvuk_hlasitost(z: Pointer, hlasitost: Int)
        fun rp_pad_start(): Int
        fun rp_vibrace_pripoj(s: Pointer): Pointer?
        fun rp_vibrace_free(v: Pointer)
        fun rp_pad_jmeno(): String
        fun rp_pad_cti(tlacitka: com.sun.jna.ptr.IntByReference, l2: com.sun.jna.ptr.ByteByReference, r2: com.sun.jna.ptr.ByteByReference,
                       lx: com.sun.jna.ptr.ShortByReference, ly: com.sun.jna.ptr.ShortByReference,
                       rx: com.sun.jna.ptr.ShortByReference, ry: com.sun.jna.ptr.ShortByReference): Int
    }

    interface Udalost : Callback { fun invoke(typ: Int, hodnota: Int, text: String?, ctx: Pointer?) }
    interface Video : Callback { fun invoke(buf: Pointer?, len: Long, ztraceno: Int, obnoveno: Boolean, ctx: Pointer?): Boolean }

    const val UDALOST_PRIPOJENO = 1
    const val UDALOST_KOD_UCTU = 2
    const val UDALOST_KONEC = 3

    /** Soubor knihovny: v balíčku vedle jarů (`app`), z repozitáře `pc/chiaki/build`. */
    fun soubor(): File? {
        val jmeno = if (Os.mac) "librecaption_rp.dylib" else "recaption_rp.dll"
        return listOf(File(Nastroje.pc, jmeno), File(Nastroje.pc, "chiaki/build/$jmeno")).firstOrNull { it.isFile }
    }

    @Volatile private var nactena: Knihovna? = null
    /** Ukazatel na rp_video_cb v knihovně (předává se knihovně jako video callback). */
    @Volatile private var videoFunkce: Pointer? = null
    /** Proč se knihovna nenačetla (pro Záznam a stav). */
    @Volatile var chyba: String? = null
        private set

    /** Načte knihovnu a zavolá init (jednou); null = není nebo nejde načíst ([chyba]). */
    @Synchronized fun knihovna(): Knihovna? {
        nactena?.let { return it }
        val f = soubor() ?: run { chyba = "knihovna chybí"; return null }
        return try {
            val k = Native.load(f.absolutePath, Knihovna::class.java)
            videoFunkce = com.sun.jna.NativeLibrary.getInstance(f.absolutePath).getFunction("rp_video_cb")
            val e = k.pl_lib_init()
            if (e != 0) { chyba = "init: ${k.pl_error_string(e)}"; return null }
            chyba = null
            nactena = k
            k
        } catch (t: Throwable) {
            chyba = "${t.javaClass.simpleName}: ${t.message?.take(200)}"
            null
        }
    }

    /** Zkouška z příkazové řádky (`--rp-zkouska`, pc.yml): knihovna se načte a odpoví. */
    fun zkouska(): Int {
        val k = knihovna() ?: run { println("RP: ${chyba}"); return 1 }
        println("RP: knihovna ${soubor()} načtena, vrstva PC ${k.rp_pc_version()}, chyba 0 = „${k.pl_error_string(0)}“")
        return 0
    }

    /**
     * Sdílená paměť pro snímky z PS5 (soubor `ps5-obraz.raw` ve složce nástrojů, mapovaný do paměti): knihovna do ní
     * zapisuje dekódovaný obraz (hlavička 32 bajtů + BGR), pomocník `cteni.py` ji čte jako zdroj `sdilene:<soubor>`.
     */
    object Obraz {
        val soubor = File(Nastroje.slozka, "ps5-obraz.raw")
        const val VELIKOST = 32L + 1920L * 1080L * 3L
        private var mapa: java.nio.MappedByteBuffer? = null

        /** Zdroj pro čtení titulků (`Ctecka.okno`, `cteni.py`). */
        val zdroj: String get() = "sdilene:" + soubor.absolutePath

        /** Sdílená paměť pro okno hry ([HraOkno]) – null, dokud spojení s obrazem nezačalo. */
        @Synchronized fun mapa(): java.nio.MappedByteBuffer? = mapa

        @Synchronized fun ukazatel(): Pointer? = runCatching {
            val m = mapa ?: run {
                soubor.parentFile?.mkdirs()
                java.io.RandomAccessFile(soubor, "rw").use { f ->
                    f.setLength(VELIKOST)
                    f.channel.map(java.nio.channels.FileChannel.MapMode.READ_WRITE, 0, VELIKOST)
                }.also { mapa = it }
            }
            Native.getDirectBufferPointer(m)
        }.getOrNull()
    }

    /**
     * Jedno spojení. [stav] dostává krátké stavové texty („připojování“, „připojeno“, „ukončeno · důvod“) z vláken
     * knihovny; [snimky] počítá přijaté snímky videa (krok 1 je jen počítá – obraz se zatím nedekóduje).
     */
    class Spojeni(
        private val adresa: String,
        private val registKey: ByteArray,
        private val morning: ByteArray,
        private val stav: (String) -> Unit,
        private val log: (String) -> Unit,
        /** Dekódovat obraz do sdílené paměti ([Obraz]) pro čtení titulků; false = jen spojení a počet snímků. */
        private val sObrazem: Boolean = false,
        /** Čtyřmístný kód účtu na PS5, když o něj konzole požádá ([špatný] = minulý nesedí); null = nezadán. Volá se z vlákna knihovny. */
        private val kodUctu: (spatny: Boolean) -> String? = { null },
        /** Hraní přímo na PC: 60 snímků/s, každý snímek do obrazu, zvuk a ovladač ([ovladac]). */
        private val hrani: Boolean = false,
    ) {
        @Volatile private var zvuk: Pointer? = null
        @Volatile private var vibrace: Pointer? = null

        /** Hlasitost zvuku z PS5 0–100 (jen [hrani]). */
        @Volatile var hlasitost = 100
            set(v) { field = v.coerceIn(0, 100); zvuk?.let { nactena?.rp_zvuk_hlasitost(it, field) } }

        /** Stav ovladače do PS5 (jen [hrani]). */
        fun ovladac(s: Ovladac.Stav) {
            val r = relace ?: return
            nactena?.rp_ovladac(r, s.tlacitka, s.l2.toByte(), s.r2.toByte(), s.lx, s.ly, s.rx, s.ry)
        }
        @Volatile private var dekoder: Pointer? = null
        /** Snímků dekódovaných do obrazu (jen s [sObrazem]). */
        val dekodovano: Long get() = dekoder?.let { nactena?.rp_dekoder_dekodovano(it) } ?: 0L
        @Volatile private var snimkuJava = 0L
        val snimku: Long get() = dekoder?.let { nactena?.rp_dekoder_snimku(it) } ?: snimkuJava
        @Volatile var bajtu = 0L
            private set
        @Volatile var pripojeno = false
            private set
        @Volatile var konec: String? = null
            private set
        @Volatile private var relace: Pointer? = null

        // odkazy na callbacky musí žít, dokud žije spojení (jinak je JNA uvolní a knihovna by volala do prázdna)
        private val udalost = object : Udalost {
            override fun invoke(typ: Int, hodnota: Int, text: String?, ctx: Pointer?) {
                when (typ) {
                    UDALOST_PRIPOJENO -> { pripojeno = true; stav("připojeno"); log("RP|připojeno") }
                    UDALOST_KOD_UCTU -> {
                        stav(if (hodnota == 1) "kód účtu · špatný" else "kód účtu · PS5 ho chce"); log("RP|PS5 chce kód účtu")
                        // odpověď mimo vlákno knihovny (dialog v okně čeká na hráče)
                        Thread { kodUctu(hodnota == 1)?.let { pin -> relace?.let { s -> nactena?.pl_session_set_login_pin(s, pin) } } }.start()
                    }
                    UDALOST_KONEC -> {
                        pripojeno = false
                        val popis = text?.takeIf { it.isNotBlank() } ?: nactena?.pl_quit_reason_string(hodnota) ?: "$hodnota"
                        konec = popis
                        stav("ukončeno · $popis")
                        log("RP|konec: $popis ($hodnota)")
                    }
                }
            }
        }
        private val video = object : Video {
            override fun invoke(buf: Pointer?, len: Long, ztraceno: Int, obnoveno: Boolean, ctx: Pointer?): Boolean {
                snimkuJava++
                bajtu += len
                return true
            }
        }

        /** Spustí spojení; false = nepovedlo se ani začít (stav už ohlášen). */
        fun spust(): Boolean {
            val k = knihovna() ?: run { stav("knihovna · ${chyba}"); return false }
            val zaznam = File(Nastroje.slozka, "rp-spojeni.txt")
            runCatching { if (zaznam.isFile) zaznam.copyTo(File(Nastroje.slozka, "rp-spojeni-predchozi.txt"), overwrite = true) }
            val err = IntByReference()
            stav("připojování")
            log("RP|připojování k $adresa (${if (sObrazem) "1080p" else "720p"}30 H.264)")
            val fn = videoFunkce
            val cil = if (sObrazem) Obraz.ukazatel() else null
            val d = if (sObrazem && fn != null && cil != null) k.rp_dekoder_novy(0, cil, Obraz.VELIKOST, if (hrani) 0 else 80) else null
            if (sObrazem && d == null) log("RP|dekodér obrazu nejde vytvořit – jen spojení")
            dekoder = d
            val s = if (d != null && fn != null) k.pl_session_create(true, adresa, registKey, registKey.size.toLong(), morning, morning.size.toLong(),
                4, if (hrani) 60 else 30, 0, zaznam.path, false, udalost, fn, d, err)
            else k.pl_session_create(true, adresa, registKey, registKey.size.toLong(), morning, morning.size.toLong(),
                3, 30, 0, zaznam.path, false, udalost, video, null, err)
            if (s == null) {
                val popis = k.pl_error_string(err.value)
                stav("nespojeno · $popis"); log("RP|create selhal: $popis")
                dekoder?.let { k.rp_dekoder_free(it) }; dekoder = null
                return false
            }
            relace = s
            if (hrani) { zvuk = k.rp_zvuk_pripoj(s, hlasitost); vibrace = k.rp_vibrace_pripoj(s) }
            val e = k.pl_session_start(s)
            if (e != 0) { stav("nespojeno · ${k.pl_error_string(e)}"); log("RP|start selhal: ${k.pl_error_string(e)}"); uvolni(); return false }
            return true
        }

        fun kodUctu(pin: String) { relace?.let { nactena?.pl_session_set_login_pin(it, pin) } }

        /** Ukončí spojení a počká na vlákna knihovny (volat mimo okno – join chvíli trvá). */
        fun zastav() {
            val s = relace ?: return
            nactena?.pl_session_stop(s)
            uvolni()
        }

        @Synchronized private fun uvolni() {
            val s = relace ?: return
            relace = null
            val k = nactena ?: return
            k.pl_session_join(s)
            k.pl_session_free(s)
            dekoder?.let { k.rp_dekoder_free(it) }
            dekoder = null
            zvuk?.let { k.rp_zvuk_free(it) }
            zvuk = null
            vibrace?.let { k.rp_vibrace_free(it) }
            vibrace = null
        }
    }
}
