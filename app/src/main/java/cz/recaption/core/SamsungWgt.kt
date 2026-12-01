package cz.recaption.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipInputStream

/**
 * Balíček `.wgt` aplikace ReCaption pro televize Samsung (Tizen).
 *
 * `.wgt` je obyčejný ZIP se soubory ze složky `tizen/app`. Skládá se bez podpisu – podpis k němu přidá až
 * nástroj Samsung u hráče (Apps2Samsung, Tizen Studio). Balíček se skládá vždy stejně (pevné datum,
 * pevné pořadí souborů), takže ze stejných souborů vyjdou vždy stejné bajty.
 *
 * Používá ho sestavení APK (úloha `samsungBalicek` přes `buildSrc`), kontrola balíčku staženého
 * bez nové verze aplikace (`TvUpdate`) a kontrola přibaleného balíčku (`SamsungInstall`).
 * Proto jen standardní knihovna Javy a Kotlinu.
 */
object SamsungWgt {

    /** Balíček Tizenu – přesně 10 písmen/číslic. */
    const val PACKAGE = "ReCaption1"

    /** Id aplikace = balíček + tečka + název. Nemění se – podle něj TV i Apps2Samsung poznají nainstalovaný ReCaption. */
    const val APP_ID = "ReCaption1.ReCaption"

    /**
     * Id widgetu (atribut `id` u `<widget>` v `config.xml`) od aplikace v TV [WIDGET_ID_FROM] – adresa ReCaptionu
     * (rozhodnutí majitele 1. 12. 2026). Do 1.6.18 tam byla adresa starého repozitáře na GitHubu.
     * Balíček a [APP_ID] zůstávají, takže Apps2Samsung nabídne u ReCaptionu Update; když TV aplikaci s jiným id widgetu
     * přes starou nepřijme, hráč starou odinstaluje ([SamsungSetup.reinstall]).
     */
    const val WIDGET_ID = "https://recaption.pages.dev/tizen"

    /** První verze aplikace v TV s [WIDGET_ID]. */
    const val WIDGET_ID_FROM = "1.6.19"

    /** Soubory, které musí být stejné v `webos/obchod/app` i `tizen/app` (konce řádků se nepočítají). */
    val SHARED: List<String> = listOf("app.js", "index.html", "style.css")

    /** Složky, jejichž obsah musí být v obou aplikacích bajt po bajtu stejný. */
    val SHARED_DIRS: List<String> = listOf("fonty/")

    fun fileName(version: String): String = "ReCaption-Samsung-" + version + "-nepodepsany.wgt"

    private val signatureName = Regex("signature[0-9]+\\.xml")

    /** Je to soubor s podpisem (jen jméno bez cesty)? */
    fun isSignature(name: String): Boolean = name == "author-signature.xml" || signatureName.matches(name)

    // ---------------- config.xml a platforma.js ----------------

    private val widgetIdAttr = Regex("<widget[^>]*?\\sid=\"([^\"]*)\"")
    private val widgetVersion = Regex("<widget[^>]*?\\sversion=\"([^\"]*)\"")
    private val appId = Regex("<tizen:application[^>]*?\\sid=\"([^\"]*)\"")
    private val appPackage = Regex("<tizen:application[^>]*?\\spackage=\"([^\"]*)\"")
    private val versionShape = Regex("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}")
    private val packageShape = Regex("[0-9A-Za-z]{10}")
    private val appNameShape = Regex("[0-9A-Za-z]{1,52}")

    /** Z `config.xml` vrátí (id aplikace, verze). Hledá se jen textem, žádný parser XML. */
    fun config(xml: String): Pair<String, String> {
        val version = widgetVersion.find(xml)?.groupValues?.get(1)
        require(version != null) { "config.xml: chybí verze" }
        val id = appId.find(xml)?.groupValues?.get(1)
        require(id != null) { "config.xml: chybí tizen:application id" }
        val pkg = appPackage.find(xml)?.groupValues?.get(1)
        require(pkg != null) { "config.xml: chybí package" }
        require(versionShape.matches(version)) { "config.xml: neplatná verze $version" }
        require(packageShape.matches(pkg)) { "config.xml: balíček musí mít 10 písmen/číslic: $pkg" }
        require(id.startsWith("$pkg.") && appNameShape.matches(id.substring(pkg.length + 1))) { "config.xml: id aplikace $id" }
        return id to version
    }

    /** Id widgetu z `config.xml` (null = chybí). */
    fun widgetId(xml: String): String? = widgetIdAttr.find(xml)?.groupValues?.get(1)

    private val jsVersion = Regex("(?:VERZE\\s*=|verze\\s*:)\\s*'([^']*)'")

    /** Verze zapsaná v platforma.js (Samsung `var VERZE = '…'`, LG `verze: '…'`). */
    fun platformVersion(js: String): String {
        val m = jsVersion.find(js)
        require(m != null) { "platforma.js: chybí verze" }
        return m.groupValues[1]
    }

    // ---------------- shoda s aplikací pro LG ----------------

    private fun text(b: ByteArray): String = String(b, Charsets.UTF_8).replace("\r\n", "\n")

    /** Které společné soubory se mezi `webos/obchod/app` a `tizen/app` liší (prázdné = v pořádku). */
    fun sharedDiff(webos: Map<String, ByteArray>, tizen: Map<String, ByteArray>): List<String> {
        val out = ArrayList<String>()
        for (name in SHARED) {
            val a = webos[name]
            val b = tizen[name]
            if (a == null || b == null || text(a) != text(b)) out.add(name)
        }
        for (dir in SHARED_DIRS) {
            val inDir = (webos.keys + tizen.keys).filter { it.startsWith(dir) }.distinct().sorted()
            for (name in inDir) {
                val a = webos[name]
                val b = tizen[name]
                if (a == null || b == null || !a.contentEquals(b)) out.add(name)
            }
        }
        return out
    }

    // ---------------- sestavení ----------------

    private const val DOS_TIME = 0x0000
    private const val DOS_DATE = 0x0021            // 1. 1. 1980
    private const val NEEDED = 20
    private const val MADE_BY = 0x0314             // Unix, ZIP 2.0
    private const val DEFLATE = 8
    private const val FILE_ATTRS = 0x81A40000L     // běžný soubor, práva 0644

    private fun checkPath(path: String) {
        val bad = path.isEmpty() || path.startsWith("/") ||
            path.split("/").any { it.isEmpty() || it == "." || it == ".." }
        require(!bad) { "neplatná cesta $path" }
        require(path.all { it.code in 0x21..0x7E }) { "název souboru jen anglickými písmeny: $path" }
        require(!isSignature(path.substringAfterLast('/'))) { "podpis do balíčku nepatří: $path" }
    }

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater(9, true)
        try {
            d.setInput(data)
            d.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!d.finished()) {
                val n = d.deflate(buf)
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        } finally {
            d.end()
        }
    }

    private class Le {
        val out = ByteArrayOutputStream()
        fun u16(v: Int) { out.write(v and 0xff); out.write((v ushr 8) and 0xff) }
        fun u32(v: Long) { u16((v and 0xffff).toInt()); u16(((v ushr 16) and 0xffff).toInt()) }
        fun bytes(b: ByteArray) { out.write(b, 0, b.size) }
        val size: Int get() = out.size()
    }

    private class Entry(val name: ByteArray, val crc: Long, val packed: Int, val plain: Int, val offset: Int)

    /** Složí nepodepsaný `.wgt` ze souborů (relativní cesta s „/“ → obsah). */
    fun build(files: Map<String, ByteArray>): ByteArray {
        val cfg = files["config.xml"]
        require(cfg != null) { "chybí config.xml" }
        config(String(cfg, Charsets.UTF_8))
        val order = files.keys.sorted()
        for (path in order) checkPath(path)

        val w = Le()
        val entries = ArrayList<Entry>()
        for (path in order) {
            val data = files.getValue(path)
            val packed = deflate(data)
            val crc = CRC32().apply { update(data) }.value
            val name = path.toByteArray(Charsets.US_ASCII)
            entries.add(Entry(name, crc, packed.size, data.size, w.size))
            w.u32(0x04034b50L)
            w.u16(NEEDED); w.u16(0); w.u16(DEFLATE)
            w.u16(DOS_TIME); w.u16(DOS_DATE)
            w.u32(crc); w.u32(packed.size.toLong()); w.u32(data.size.toLong())
            w.u16(name.size); w.u16(0)
            w.bytes(name)
            w.bytes(packed)
        }
        val dirStart = w.size
        for (e in entries) {
            w.u32(0x02014b50L)
            w.u16(MADE_BY); w.u16(NEEDED); w.u16(0); w.u16(DEFLATE)
            w.u16(DOS_TIME); w.u16(DOS_DATE)
            w.u32(e.crc); w.u32(e.packed.toLong()); w.u32(e.plain.toLong())
            w.u16(e.name.size); w.u16(0); w.u16(0); w.u16(0); w.u16(0)
            w.u32(FILE_ATTRS)
            w.u32(e.offset.toLong())
            w.bytes(e.name)
        }
        val dirSize = w.size - dirStart
        w.u32(0x06054b50L)
        w.u16(0); w.u16(0)
        w.u16(entries.size); w.u16(entries.size)
        w.u32(dirSize.toLong()); w.u32(dirStart.toLong())
        w.u16(0)
        return w.out.toByteArray()
    }

    // ---------------- čtení a kontrola ----------------

    /** Obsah `.wgt` (jméno → rozbalené bajty) v pořadí, v jakém je v souboru. */
    fun read(wgt: ByteArray): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(wgt)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                require(!e.name.endsWith("/")) { "složka v balíčku: ${e.name}" }
                require(!result.containsKey(e.name)) { "soubor v balíčku dvakrát: ${e.name}" }
                result[e.name] = z.readBytes()
            }
        }
        require(result.isNotEmpty()) { "prázdný nebo poškozený balíček" }
        return result
    }

    /** Jména souborů v balíčku; poškozený balíček = prázdný seznam. */
    fun names(wgt: ByteArray): List<String> =
        try { read(wgt).keys.toList() } catch (e: Exception) { emptyList() }

    /** Ověří, že balíček obsahuje právě tyto soubory; vrátí (id aplikace, verze) z config.xml. */
    fun verify(wgt: ByteArray, files: Map<String, ByteArray>): Pair<String, String> {
        val inside = read(wgt)
        require(inside.keys == files.keys) {
            "jiné soubory v balíčku: " + (inside.keys - files.keys) + (files.keys - inside.keys)
        }
        for ((name, data) in files) {
            require(inside.getValue(name).contentEquals(data)) { "jiný obsah: $name" }
        }
        return config(String(files.getValue("config.xml"), Charsets.UTF_8))
    }

    /** Text `receiver-manifest.json` k přibalenému balíčku. */
    fun manifest(id: String, version: String, wgt: ByteArray): String =
        "{\n" +
            "  \"schema\": 1,\n" +
            "  \"platform\": \"tizen\",\n" +
            "  \"id\": \"" + id + "\",\n" +
            "  \"package\": \"" + id.substringBefore('.') + "\",\n" +
            "  \"version\": \"" + version + "\",\n" +
            "  \"file\": \"" + fileName(version) + "\",\n" +
            "  \"size\": " + wgt.size + ",\n" +
            "  \"sha256\": \"" + LgIpk.sha256(wgt) + "\",\n" +
            "  \"signed\": false\n" +
            "}\n"
}
