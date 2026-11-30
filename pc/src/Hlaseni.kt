package cz.recaption.pc

import cz.recaption.core.I18n
import cz.recaption.core.Lang
import cz.recaption.core.Redact
import cz.recaption.core.ReportThrottle
import cz.recaption.core.ReportUpload
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JDialog
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.SwingUtilities
import javax.swing.border.EmptyBorder
import kotlin.concurrent.thread

/**
 * Poslat vývojáři z počítače – stejná schránka a tvar balíku jako `ReportSender` v aplikaci pro Android:
 * ZIP s `hlaseni.txt` a `info.json`, adresa serveru z `pomoc/hlaseni.json`, výsledek kód „K7M2-QX9P“.
 * Jen hlášení (snímky PC posílat neumí). Všechno jde přes [Redact] s uloženými účty a klíčem DeepL.
 */
object HlaseniPc {
    /** Co se ví o počítači a čtení – skládá okno aplikace. */
    class Obsah(val text: String, val tajne: List<String>, val hra: String?, val typTv: String?, val tv: String?)

    private fun t(k: String) = I18n.t(TextyPc.lang, k)

    /** Delší věta v okně zalomená na šířku formuláře (JLabel jinak okno roztáhne). */
    private fun zalomit(text: String) = "<html><div style='width:420px'>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</div></html>"

    /** Text hlášení: aplikace a počítač, stav Domů, nastavení, záznam, chyby čtení a konec výpisu chiaki-ng. */
    fun text(stavDomu: List<String>, nastaveni: String, zaznam: String): String = buildString {
        appendLine("=== ReCaption pro ${Os.POCITAC} ===")
        appendLine("verze: ${VerzePc.NAZEV} (${VerzePc.KOD})")
        appendLine("systém: ${System.getProperty("os.name")} ${System.getProperty("os.version")} · ${System.getProperty("os.arch")}")
        appendLine("Java: ${System.getProperty("java.version")}")
        appendLine("přibalený Python: ${if (Nastroje.pribaleny.exists()) "ano" else "ne"} · chiaki-ng: ${Chiaki.exe()?.path ?: "chybí"}")
        appendLine("vestavěné spojení s PS5: " + (RemotePlay.soubor()?.let { f -> "knihovna ${f.name} (${f.length() / 1024} kB)" +
            (RemotePlay.chyba?.let { " · chyba: $it" } ?: "") } ?: "knihovna chybí") + " · jazyk okna: ${TextyPc.jazyk}")
        val r = Runtime.getRuntime()
        appendLine("paměť: ${(r.totalMemory() - r.freeMemory()) / 1_048_576} / ${r.maxMemory() / 1_048_576} MB")
        appendLine("čas: ${java.time.LocalDateTime.now().withNano(0)}")
        appendLine()
        appendLine("=== Domů ===")
        stavDomu.forEach { appendLine(it) }
        appendLine()
        appendLine("=== nastavení ===")
        appendLine(nastaveni)
        appendLine()
        appendLine("=== záznam ===")
        appendLine(zaznam.takeLast(60_000))
        konec(Nastroje.chyby, "chyby čtení", 80)
        konec(File(Nastroje.slozka, "chiaki-vystup.txt"), "chiaki-ng", 80)
        konec(pady, "pády", 120)
        konec(File(Nastroje.slozka, "rp-spojeni.txt"), "vestavěné spojení s PS5", 80)
    }

    private fun StringBuilder.konec(f: File, nadpis: String, radku: Int) {
        if (!f.isFile) return
        appendLine()
        appendLine("=== $nadpis (konec ${f.name}) ===")
        runCatching { f.readLines(Charsets.UTF_8).takeLast(radku).forEach { appendLine(it.take(500)) } }
    }

    private fun get(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10000; c.readTimeout = 10000
            if (c.responseCode != 200) null else precti(c.inputStream)
        } finally { c.disconnect() }
    }.getOrNull()

    private fun precti(s: java.io.InputStream?): String? = s?.use { inp ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (out.size() <= ReportUpload.MAX_ANSWER) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
        out.toString("UTF-8")
    }

    private fun hlavicka(s: String?): String? =
        s?.replace(Regex("[\\r\\n\\t]"), " ")?.trim()?.take(ReportUpload.HEADER_MAX)?.takeIf { it.isNotEmpty() }

    /** Sbalí a pošle hlášení; [postup] dostává 0..1 během odesílání. Vrací kód, nebo klíč chyby `snd_e_…` / `snd_off`. */
    /** Poslední záznam hry se snímky (⚙ → Ladění → Záznam hry do složky): složka `pc-<čas>`, nebo null. */
    fun posledniZaznam(): File? = Nastroje.zaznamy().listFiles()
        ?.filter { it.isDirectory && it.name.startsWith("pc-") && snimky(it).isNotEmpty() }?.maxByOrNull { it.name }

    private fun snimky(slozka: File): List<File> =
        (slozka.listFiles() ?: emptyArray()).filter { it.isFile && it.name.startsWith("snimek-") && it.name.endsWith(".jpg") }.sortedBy { it.name }

    /** Snímek zmenšený na šířku [ReportUpload.SHRINK_W] a JPEG [ReportUpload.SHRINK_QUALITY] (jako dávka z telefonu). */
    private fun zmensi(f: File): ByteArray? = runCatching {
        val img = javax.imageio.ImageIO.read(f) ?: return null
        val w = minOf(ReportUpload.SHRINK_W, img.width)
        val h = (img.height.toLong() * w / img.width).toInt().coerceAtLeast(1)
        val maly = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB)
        maly.createGraphics().apply {
            setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(img, 0, 0, w, h, null); dispose()
        }
        val out = ByteArrayOutputStream()
        val wr = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next()
        val p = wr.defaultWriteParam.apply {
            compressionMode = javax.imageio.ImageWriteParam.MODE_EXPLICIT; compressionQuality = ReportUpload.SHRINK_QUALITY / 100f
        }
        wr.output = javax.imageio.ImageIO.createImageOutputStream(out)
        wr.write(null, javax.imageio.IIOImage(maly, null, null), p)
        wr.dispose()
        out.toByteArray()
    }.getOrNull()

    fun posli(o: Obsah, popis: String?, kategorie: Set<ReportUpload.Category>, postup: (Float) -> Unit, duvod: String? = null,
              davka: File? = null): ReportUpload.Answer {
        val cfg = ReportUpload.config(get(ReportUpload.CONFIG_URL)) ?: return ReportUpload.error(ReportUpload.E_OFF)
        val popisCisty = popis?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }?.let { Redact.clean(it, o.tajne) }
        val text = Redact.clean((popisCisty?.let { "Popis od testera: $it\n\n" } ?: "") + o.text, o.tajne)
        val info = ReportUpload.infoJson(listOf(
            "format" to ReportUpload.FORMAT,
            "druh" to (if (davka != null) ReportUpload.KIND_SNAPS else ReportUpload.KIND_REPORT),
            "davka" to davka?.name,
            "verze" to "${Os.POCITAC} ${VerzePc.NAZEV}",
            "verzeKod" to VerzePc.KOD,
            "cas" to java.time.OffsetDateTime.now().withNano(0).toString(),
            "zarizeni" to zarizeni(),
            "platforma" to (if (Os.mac) "mac" else "windows"),
            "jazykAplikace" to "cs",
            "hra" to o.hra,
            "typTv" to o.typTv,
            "tvPlatforma" to o.tv,
            "kategorie" to ReportUpload.Category.serialize(kategorie),
            "popis" to popisCisty,
            "auto" to (duvod != null),
            "duvod" to duvod,
        ))
        val zip = ByteArrayOutputStream()
        try {
            ZipOutputStream(zip).use { z ->
                z.putNextEntry(ZipEntry(ReportUpload.ZIP_REPORT)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry()
                z.putNextEntry(ZipEntry(ReportUpload.ZIP_INFO)); z.write(info.toByteArray(Charsets.UTF_8)); z.closeEntry()
                if (davka != null) {
                    // záznam čtení jako index dávky (stejné místo jako index.txt dávky z telefonu)
                    File(davka, "zaznam.txt").takeIf { it.isFile }?.let { zt ->
                        z.putNextEntry(ZipEntry(ReportUpload.ZIP_SNAPS + "index.txt"))
                        z.write(Redact.clean(zt.readText(Charsets.UTF_8).takeLast(2_000_000), o.tajne).toByteArray(Charsets.UTF_8)); z.closeEntry()
                    }
                    // každý n-tý snímek zmenšený, ať se vejde do limitu serveru (ReportUpload.plan)
                    val vse = snimky(davka)
                    val vzorek = vse.take(3).mapNotNull { f -> zmensi(f)?.let { f.length() to it.size.toLong() } }
                    val pomer = ReportUpload.ratio(vzorek.map { it.first }, vzorek.map { it.second })
                    val plan = ReportUpload.plan(vse.map { it.length() }, (text.length + info.length + 200_000).toLong(), cfg.maxBytes, pomer)
                    var zapsano = 0L
                    for (i in plan.picked) {
                        val b = zmensi(vse[i]) ?: continue
                        if (!ReportUpload.fits(zapsano, b.size.toLong(), cfg.maxBytes)) break
                        z.putNextEntry(ZipEntry(ReportUpload.ZIP_SNAPS + vse[i].name)); z.write(b); z.closeEntry()
                        zapsano += b.size
                    }
                }
            }
        } catch (_: Throwable) { return ReportUpload.error(ReportUpload.E_PACK) }
        val data = zip.toByteArray()
        if (data.size > cfg.maxBytes) return ReportUpload.error(ReportUpload.E_BIG)
        val h = try { URL(cfg.uploadUrl).openConnection() as HttpURLConnection } catch (_: Throwable) { return ReportUpload.error(ReportUpload.E_NET) }
        return try {
            h.requestMethod = "POST"; h.doOutput = true; h.useCaches = false; h.instanceFollowRedirects = false
            h.connectTimeout = 15000; h.readTimeout = 90000
            h.setFixedLengthStreamingMode(data.size)
            h.setRequestProperty("Content-Type", "application/zip")
            h.setRequestProperty(ReportUpload.HEADER_VERSION, VerzePc.KOD.toString())
            h.setRequestProperty(ReportUpload.HEADER_KIND, if (davka != null) ReportUpload.KIND_SNAPS else ReportUpload.KIND_REPORT)
            hlavicka(zarizeni())?.let { h.setRequestProperty(ReportUpload.HEADER_DEVICE, it) }
            hlavicka(o.typTv)?.let { h.setRequestProperty(ReportUpload.HEADER_TV_TYPE, it) }
            hlavicka(o.tv)?.let { h.setRequestProperty(ReportUpload.HEADER_TV_INFO, it) }
            hlavicka(o.hra)?.let { h.setRequestProperty(ReportUpload.HEADER_GAME, it) }
            hlavicka(ReportUpload.Category.serialize(kategorie))?.let { h.setRequestProperty(ReportUpload.HEADER_CATEGORY, it) }
            if (duvod != null) { h.setRequestProperty(ReportUpload.HEADER_AUTO, "1"); h.setRequestProperty(ReportUpload.HEADER_REASON, duvod) }
            h.outputStream.use { out ->
                var i = 0
                while (i < data.size) {
                    val n = minOf(64 * 1024, data.size - i)
                    out.write(data, i, n); i += n
                    postup(i.toFloat() / data.size)
                }
            }
            val status = h.responseCode
            val body = try { precti(if (status < 400) h.inputStream else h.errorStream) } catch (_: IOException) { null }
            ReportUpload.answer(status, body)
        } catch (_: Throwable) {
            ReportUpload.error(ReportUpload.E_NET)
        } finally { h.disconnect() }
    }

    /**
     * Automatické hlášení vybrané chyby bez stisknutí tlačítka (jako `AutoReportSender` na Androidu od 1.3.5): jen s volbou
     * (výchozí zapnuto), nejvýš 1× za den a se stejným důvodem 1× za týden (`AutoReport.allowed`, počítá se od pokusu).
     * Co se nepovede, tiše zahodí. Volat mimo okno.
     */
    fun automaticky(nast: Nastaveni, duvod: String, obsah: () -> Obsah, log: (String) -> Unit) {
        if (!nast.autoHlaseni) return
        val ted = System.currentTimeMillis()
        if (!cz.recaption.core.AutoReport.allowed(ted, nast.autoPosledni, nast.autoPosledniDuvod(duvod))) return
        nast.autoPosledni = ted
        nast.autoPosledniDuvod(duvod, ted)
        val a = runCatching { posli(obsah(), null, emptySet(), {}, duvod) }.getOrNull()
        // i k automatickému hlášení může vývojář odpovědět (OdpovediPc)
        a?.code?.let { OdpovediPc.pamatuj(nast, it) }
        log(if (a?.code != null) "Automatické hlášení ($duvod) odesláno · ${ReportUpload.display(a.code!!)}" else "Automatické hlášení ($duvod) se nepodařilo poslat.")
    }

    /** Pád aplikace (nezachycená chyba) – zapíše se do `pady.txt`; po dalším spuštění se pošle automatické hlášení. */
    val pady = File(Nastroje.slozka, "pady.txt")

    fun zapisPad(t: Throwable, vlakno: String) {
        runCatching {
            pady.parentFile?.mkdirs()
            val text = "=== ${java.time.LocalDateTime.now().withNano(0)} · vlákno $vlakno · ${Os.POCITAC} ${VerzePc.NAZEV} ===\n" + t.stackTraceToString().take(8000) + "\n"
            // jen posledních pár pádů
            val staré = if (pady.isFile) pady.readText(Charsets.UTF_8).takeLast(30_000) else ""
            pady.writeText(staré + text, Charsets.UTF_8)
        }
    }

    /** „ReCaption PC · Windows 11“ – do sloupce Zařízení na stránce hlášení. */
    private fun zarizeni() = "ReCaption ${Os.POCITAC} · ${System.getProperty("os.name")}"

    // ---------------- okno ----------------

    /**
     * Okno „Poslat vývojáři“: popis (nepovinný), Týká se (výchozí nic, nahoře Vše), Poslat → průběh → kód s Kopírovat.
     * Opakované odesílání brzdí [ReportThrottle] jako na Androidu (nad limit se ukáže kód naposledy odeslaného).
     */
    /** [predvyplnit] = předvyplněný popis (Odpovědět na odpověď vývojáře: „Re: K7M2-QX9P“). */
    fun otevri(okno: JFrame, nast: Nastaveni, obsah: () -> Obsah, predvyplnit: String? = null) {
        val d = JDialog(okno, t("snd_btn"), true)
        val telo = JPanel(BorderLayout()).apply { background = B.BG; border = EmptyBorder(22, 26, 20, 26) }
        d.contentPane = telo
        val vybrane = LinkedHashSet<ReportUpload.Category>()

        fun stranka(vararg deti: Component, tlacitka: List<Tlacitko>) {
            telo.removeAll()
            telo.add(sloupec(*deti), BorderLayout.CENTER)
            telo.add(JPanel(FlowLayout(FlowLayout.RIGHT, 10, 0)).apply {
                isOpaque = false; border = EmptyBorder(16, 0, 0, 0); tlacitka.forEach { add(it) }
            }, BorderLayout.SOUTH)
            telo.revalidate(); telo.repaint()
            d.pack()
            d.setLocationRelativeTo(okno)
            tlacitka.firstOrNull()?.requestFocusInWindow()
        }

        fun hotovo(kod: String, dni: Int) {
            val k = ReportUpload.display(kod)
            stranka(
                popisek(t("snd_done"), 16, B.MUTED).vlevo(), Box.createVerticalStrut(8),
                popisek(k, 40, B.OK, true).vlevo(), Box.createVerticalStrut(6),
                popisek(t("snd_valid").replace("%d", dni.toString()), 14, B.MUTED).vlevo(),
                Box.createVerticalStrut(4), popisek(zalomit(t("snd_reply")), 14, B.MUTED).vlevo(),
                tlacitka = listOf(
                    Tlacitko("Kopírovat", hlavni = true) {
                        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(k), null); d.dispose()
                    },
                    Tlacitko("Zavřít") { d.dispose() },
                ),
            )
        }

        lateinit var formular: () -> Unit
        fun chyba(klic: String) = stranka(
            popisek(t(klic), 17, B.WARN).vlevo(),
            tlacitka = listOf(Tlacitko(t("snd_retry"), hlavni = true) { formular() }, Tlacitko("Zavřít") { d.dispose() }),
        )

        val popisPole = JTextArea(4, 40).apply {
            font = pismo(15); background = B.CARD2; foreground = B.TEXT; caretColor = B.TEXT
            lineWrap = true; wrapStyleWord = true; border = EmptyBorder(8, 10, 8, 10)
            if (predvyplnit != null) text = predvyplnit
        }
        // snímky ze hry: poslední záznam hry (jako „Hlášení + snímky“ z telefonu), výchozí přidat
        val zaznam = posledniZaznam()
        var sSnimky = zaznam != null
        formular = {
            val znacky = ArrayList<Radek>()
            fun radekKategorie(nazev: String, je: () -> Boolean, prepni: () -> Unit) =
                Radek(nazev, { if (je()) "●" else "○" }) { prepni(); znacky.forEach { it.obnov() } }.also { znacky += it }
            val vse = ReportUpload.Category.ALL
            val kategorie = Karta().apply {
                add(radekKategorie(t("snd_cat_all"), { vybrane.containsAll(vse) }) {
                    if (vybrane.containsAll(vse)) vybrane.clear() else vybrane.addAll(vse)
                })
                ReportUpload.Category.values().forEach { c ->
                    add(radekKategorie(t("snd_cat_" + c.key), { c in vybrane }) { if (!vybrane.remove(c)) vybrane += c })
                }
            }
            stranka(
                popisek(t("snd_confirm"), 16).vlevo(), Box.createVerticalStrut(12),
                JScrollPane(popisPole).apply {
                    border = BorderFactory.createLineBorder(B.CARD2); alignmentX = Component.LEFT_ALIGNMENT
                    maximumSize = Dimension(Int.MAX_VALUE, 110)
                },
                popisek(t("snd_desc_hint"), 13, B.MUTED).vlevo().apply { border = EmptyBorder(4, 2, 12, 0) },
                popisek(t("snd_cat_h"), 14, B.MUTED, true).vlevo(), Box.createVerticalStrut(6), kategorie,
                if (zaznam != null) Karta().apply {
                    add(radekKategorie("Snímky ze hry · ${zaznam.name.removePrefix("pc-")} · ${snimky(zaznam).size} ks", { sSnimky }) { sSnimky = !sSnimky })
                }.let { sloupec(Box.createVerticalStrut(10), it) } else Box.createVerticalStrut(1),
                Box.createVerticalStrut(10),
                popisek(t("snd_private"), 13, B.MUTED).vlevo(),
                Box.createVerticalStrut(4), popisek(zalomit(t("snd_reply")), 13, B.MUTED).vlevo(),
                tlacitka = listOf(
                    Tlacitko(t("snd_send"), hlavni = true) { odeslat(d, nast, obsah, popisPole.text, vybrane.toSet(), ::stranka, ::hotovo, ::chyba, zaznam?.takeIf { sSnimky }) },
                    Tlacitko("Zrušit") { d.dispose() },
                ),
            )
        }
        formular()
        // jen pro snímky při ladění: -Drecaption.hlaseni=1 -Drecaption.snimek=<složka> → hlaseni.png a zavřít
        System.getProperty("recaption.snimek")?.takeIf { System.getProperty("recaption.hlaseni") == "1" }?.let { slozka ->
            javax.swing.Timer(1500) {
                val c = d.contentPane
                val img = java.awt.image.BufferedImage(c.width, c.height, java.awt.image.BufferedImage.TYPE_INT_RGB)
                c.paint(img.graphics)
                File(slozka).mkdirs()
                javax.imageio.ImageIO.write(img, "png", File(slozka, "hlaseni.png"))
                d.dispose()
            }.apply { isRepeats = false; start() }
        }
        d.isVisible = true
    }

    private fun odeslat(
        d: JDialog, nast: Nastaveni, obsah: () -> Obsah, popis: String, kategorie: Set<ReportUpload.Category>,
        stranka: (Array<out Component>, List<Tlacitko>) -> Unit, hotovo: (String, Int) -> Unit, chyba: (String) -> Unit,
        davka: File? = null,
    ) {
        val ted = System.currentTimeMillis()
        if (!ReportThrottle.allowed(nast.hlaseniOdeslano, ted) && nast.hlaseniKod.isNotEmpty()) {
            hotovo(nast.hlaseniKod, ReportUpload.DEFAULT_DAYS); return
        }
        val pruh = JProgressBar(0, 100).apply {
            foreground = B.ACCENT; background = B.CARD2; border = null
            alignmentX = Component.LEFT_ALIGNMENT; maximumSize = Dimension(Int.MAX_VALUE, 8); preferredSize = Dimension(380, 8)
        }
        val radek = popisek(t("snd_packing"), 16).apply { alignmentX = Component.LEFT_ALIGNMENT }
        stranka(arrayOf(radek, Box.createVerticalStrut(12), pruh), listOf(Tlacitko("Zavřít") { d.dispose() }))
        val o = obsah()
        thread(isDaemon = true, name = "pc-hlaseni") {
            val a = posli(o, popis, kategorie, davka = davka, postup = { f ->
                SwingUtilities.invokeLater {
                    pruh.value = (f * 100).toInt()
                    radek.text = t("snd_sending").replace("%p", (f * 100).toInt().toString())
                }
            })
            SwingUtilities.invokeLater {
                if (!d.isVisible) return@invokeLater
                val kod = a.code
                if (kod != null) {
                    nast.hlaseniOdeslano = ReportThrottle.record(nast.hlaseniOdeslano, ted)
                    nast.hlaseniKod = kod
                    // kód si aplikace pamatuje kvůli odpovědi vývojáře (OdpovediPc – ptá se jen na své kódy)
                    OdpovediPc.pamatuj(nast, kod)
                    hotovo(kod, a.days)
                } else chyba(a.error ?: ReportUpload.E_FAIL)
            }
        }
    }
}
