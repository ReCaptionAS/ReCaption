package cz.recaption.pc

import cz.recaption.core.DevReplies
import cz.recaption.core.I18n
import cz.recaption.core.ReportUpload
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Odpovědi vývojáře na hlášení z počítače (Windows i Mac stejně) – totéž chování jako `DevReplyCheck` na Androidu,
 * logika ve společném [DevReplies]: kódy odeslaných hlášení (Poslat vývojáři i automatické hlášení, nejvýš 30, 60 dní),
 * dotaz na server nejvýš 1× za 30 min (po chybě 10) jen s těmito kódy, nic jiného se neposílá. Bez odeslaného hlášení
 * se neptá vůbec. Ukládá se do [Nastaveni] (`odpovediKody`, `odpovedi`, …).
 */
object OdpovediPc {
    private val bezi = AtomicBoolean(false)

    /** Po úspěšném odeslání hlášení: zapamatovat kód. */
    fun pamatuj(nast: Nastaveni, kod: String?) {
        runCatching { synchronized(this) { nast.odpovediKody = DevReplies.remember(nast.odpovediKody, kod, System.currentTimeMillis()) } }
    }

    /** Uložené odpovědi, nejnovější první. */
    fun vse(nast: Nastaveni): List<DevReplies.Reply> = runCatching { DevReplies.replies(nast.odpovedi) }.getOrDefault(emptyList())

    fun neprectene(nast: Nastaveni): List<DevReplies.Reply> = DevReplies.unread(vse(nast))

    fun precteno(nast: Nastaveni, kod: String) {
        synchronized(this) { nast.odpovedi = DevReplies.serializeReplies(DevReplies.markRead(vse(nast), kod)) }
    }

    /**
     * Zeptat se serveru, když je čas (volá se při spuštění a pak pravidelně – rozhoduje [DevReplies.shouldAsk]).
     * [noveOdpovedi] (z vlákna na pozadí) jen když přibyla nepřečtená odpověď.
     */
    fun moznaZjisti(nast: Nastaveni, noveOdpovedi: () -> Unit) {
        val ted = System.currentTimeMillis()
        val kody = DevReplies.active(DevReplies.codes(nast.odpovediKody), ted)
        if (!DevReplies.shouldAsk(kody, nast.odpovediDotaz, nast.odpovediChyba, ted)) return
        if (!bezi.compareAndSet(false, true)) return
        nast.odpovediDotaz = ted
        thread(isDaemon = true, name = "pc-odpovedi") {
            var ok = false
            try {
                val cfg = ReportUpload.config(get(ReportUpload.CONFIG_URL))
                if (cfg != null) {
                    val stazene = DevReplies.parse(post(cfg.url + DevReplies.PATH, DevReplies.request(kody)), kody.map { it.code })
                    if (stazene != null) {
                        ok = true
                        val pred: Set<Pair<String, String>>
                        val po: List<DevReplies.Reply>
                        synchronized(this) {
                            val stare = vse(nast)
                            pred = DevReplies.unread(stare).map { it.code to it.time }.toSet()
                            po = DevReplies.merge(stare, stazene, System.currentTimeMillis())
                            nast.odpovedi = DevReplies.serializeReplies(po)
                        }
                        if (DevReplies.unread(po).any { (it.code to it.time) !in pred }) noveOdpovedi()
                    }
                }
            } catch (_: Throwable) {
            } finally {
                nast.odpovediChyba = !ok
                bezi.set(false)
            }
        }
    }

    // ---------------- okna ----------------

    private fun t(k: String) = I18n.t(TextyPc.lang, k)

    /** Okno s odpovědí: text, kód hlášení, Odpovědět (Poslat vývojáři s „Re: KÓD“) a OK. Otevřením je přečtená. */
    fun ukaz(okno: javax.swing.JFrame, nast: Nastaveni, r: DevReplies.Reply, odpovedet: (String) -> Unit, potom: () -> Unit) {
        if (!r.read) precteno(nast, r.code)
        val text = javax.swing.JTextArea(r.text, 0, 44).apply {
            isEditable = false; lineWrap = true; wrapStyleWord = true; font = pismo(15)
            background = B.CARD2; foreground = B.TEXT; border = javax.swing.border.EmptyBorder(10, 12, 10, 12)
            rows = minOf(16, maxOf(3, r.text.length / 50 + r.text.count { it == '\n' } + 1))
        }
        val volby = arrayOf(t("dr_answer"), t("ok"))
        val v = javax.swing.JOptionPane.showOptionDialog(okno, javax.swing.JScrollPane(text).apply { border = null },
            t("dr_row") + " · " + ReportUpload.display(r.code), javax.swing.JOptionPane.DEFAULT_OPTION,
            javax.swing.JOptionPane.PLAIN_MESSAGE, null, volby, volby[1])
        potom()
        if (v == 0) odpovedet(DevReplies.prefill(r.code))
    }

    /** Popisky odpovědí do nabídky v Nastavení (● = nepřečtená), jako seznam na Androidu. */
    fun popisky(seznam: List<DevReplies.Reply>): List<String> =
        seznam.map { (if (it.read) "" else "● ") + ReportUpload.display(it.code) + " · " + it.text.lineSequence().first().take(60) }

    // ---------------- síť ----------------

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000; c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        return try { if (c.responseCode != 200) null else precti(c.inputStream, ReportUpload.MAX_ANSWER) } finally { c.disconnect() }
    }

    private fun post(url: String, telo: String): String? {
        val data = telo.toByteArray(Charsets.UTF_8)
        val h = URL(url).openConnection() as HttpURLConnection
        return try {
            h.requestMethod = "POST"; h.doOutput = true; h.useCaches = false; h.instanceFollowRedirects = false
            h.connectTimeout = 8000; h.readTimeout = 10000
            h.setFixedLengthStreamingMode(data.size)
            h.setRequestProperty("Content-Type", "application/json")
            h.setRequestProperty(ReportUpload.HEADER_VERSION, VerzePc.KOD.toString())
            h.outputStream.use { it.write(data) }
            if (h.responseCode != 200) null else precti(h.inputStream, DevReplies.MAX_ANSWER)
        } finally { h.disconnect() }
    }

    private fun precti(s: InputStream?, max: Int): String? = s?.use { inp ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (out.size() <= max) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
        if (out.size() > max) null else out.toString("UTF-8")
    }
}
