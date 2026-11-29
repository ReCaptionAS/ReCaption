package cz.recaption.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipInputStream

/**
 * Balíček .wgt aplikace ReCaption pro TV Samsung (Tizen): obyčejný ZIP s pevným datem
 * a pevným pořadím souborů, takže stejné soubory dají vždy stejné bajty.
 * Jen standardní knihovna – překládá se i při sestavení (buildSrc).
 */
object SamsungWgt {
    const val PACKAGE = "ReCaption1"
    const val APP_ID = "$PACKAGE.ReCaption"

    /** Soubory, které jsou stejné v aplikaci pro LG i Samsung. */
    val SHARED: List<String> = listOf("app.js", "index.html", "style.css")

    /** Složky, které jsou stejné v aplikaci pro LG i Samsung. */
    val SHARED_DIRS: List<String> = listOf("fonty/")

    private const val DOS_TIME = 0x0000
    private const val DOS_DATE = 0x0021 // 1. 1. 1980
    private const val NEEDED = 20
    private const val MADE_BY = 0x0314
    private const val FILE_ATTRS = 0x81A40000L.toInt()
    private const val DEFLATE = 8

    private val SIGNATURE = Regex("signature[0-9]+\\.xml")
    private val VERSION_RE = Regex("<widget[^>]*?\\sversion=\"([^\"]*)\"")
    private val APP_ID_RE = Regex("<tizen:application[^>]*?\\sid=\"([^\"]*)\"")
    private val PACKAGE_RE = Regex("<tizen:application[^>]*?\\spackage=\"([^\"]*)\"")
    private val VERSION_FORM = Regex("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}")
    private val PACKAGE_FORM = Regex("[0-9A-Za-z]{10}")
    private val APP_NAME_FORM = Regex("[0-9A-Za-z]{1,52}")
    private val PLATFORM_VERSION = Regex("(?:VERZE\\s*=|verze\\s*:)\\s*'([^']*)'")

    fun fileName(version: String): String = "ReCaption-Samsung-$version-nepodepsany.wgt"

    /** Je to jméno souboru s podpisem (author-signature.xml, signatureN.xml)? */
    fun isSignature(name: String): Boolean =
        name == "author-signature.xml" || SIGNATURE.matches(name)

    /** Z config.xml: id aplikace a verze. */
    fun config(xml: String): Pair<String, String> {
        val version = VERSION_RE.find(xml)?.groupValues?.get(1)
        require(version != null) { "config.xml: chybí verze" }
        val id = APP_ID_RE.find(xml)?.groupValues?.get(1)
        require(id != null) { "config.xml: chybí tizen:application id" }
        val pkg = PACKAGE_RE.find(xml)?.groupValues?.get(1)
        require(pkg != null) { "config.xml: chybí package" }
        require(VERSION_FORM.matches(version)) { "config.xml: neplatná verze $version" }
        require(PACKAGE_FORM.matches(pkg)) { "config.xml: balíček musí mít 10 písmen/číslic: $pkg" }
        require(id.startsWith("$pkg.") && APP_NAME_FORM.matches(id.substring(pkg.length + 1))) {
            "config.xml: id aplikace $id"
        }
        return id to version
    }

    /** Verze zapsaná v platforma.js (Samsung `var VERZE = '…'`, LG `verze: '…'`). */
    fun platformVersion(js: String): String {
        val v = PLATFORM_VERSION.find(js)?.groupValues?.get(1)
        require(v != null) { "platforma.js: chybí verze" }
        return v
    }

    /** Společné soubory, které se v aplikaci pro LG a pro Samsung liší (prázdné = v pořádku). */
    fun sharedDiff(webos: Map<String, ByteArray>, tizen: Map<String, ByteArray>): List<String> {
        val out = ArrayList<String>()
        for (name in SHARED) {
            val a = webos[name]
            val b = tizen[name]
            if (a == null || b == null || lf(a) != lf(b)) out += name
        }
        val inDirs = (webos.keys + tizen.keys)
            .filter { n -> SHARED_DIRS.any { n.startsWith(it) } }
            .distinct()
            .sorted()
        for (name in inDirs) {
            val a = webos[name]
            val b = tizen[name]
            if (a == null || b == null || !a.contentEquals(b)) out += name
        }
        return out
    }

    private fun lf(data: ByteArray): String = String(data, Charsets.UTF_8).replace("\r\n", "\n")

    /** Sestaví nepodepsaný .wgt. */
    fun build(files: Map<String, ByteArray>): ByteArray {
        val cfg = files["config.xml"]
        require(cfg != null) { "chybí config.xml" }
        config(String(cfg, Charsets.UTF_8))
        val names = files.keys.sorted()
        for (name in names) checkPath(name)

        val out = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()
        for (name in names) {
            val data = files.getValue(name)
            val packed = deflate(data)
            val crc = CRC32().apply { update(data) }.value.toInt()
            val nameBytes = name.toByteArray(Charsets.US_ASCII)
            val offset = out.size()

            out.int32(0x04034b50)
            out.int16(NEEDED); out.int16(0); out.int16(DEFLATE)
            out.int16(DOS_TIME); out.int16(DOS_DATE)
            out.int32(crc); out.int32(packed.size); out.int32(data.size)
            out.int16(nameBytes.size); out.int16(0)
            out.write(nameBytes)
            out.write(packed)

            central.int32(0x02014b50)
            central.int16(MADE_BY); central.int16(NEEDED); central.int16(0); central.int16(DEFLATE)
            central.int16(DOS_TIME); central.int16(DOS_DATE)
            central.int32(crc); central.int32(packed.size); central.int32(data.size)
            central.int16(nameBytes.size); central.int16(0); central.int16(0)
            central.int16(0); central.int16(0)
            central.int32(FILE_ATTRS)
            central.int32(offset)
            central.write(nameBytes)
        }
        val centralStart = out.size()
        val centralBytes = central.toByteArray()
        out.write(centralBytes)
        out.int32(0x06054b50)
        out.int16(0); out.int16(0)
        out.int16(names.size); out.int16(names.size)
        out.int32(centralBytes.size)
        out.int32(centralStart)
        out.int16(0)
        return out.toByteArray()
    }

    private fun checkPath(name: String) {
        val parts = name.split('/')
        require(name.isNotEmpty() && !name.startsWith("/") && parts.none { it.isEmpty() || it == "." || it == ".." }) {
            "neplatná cesta $name"
        }
        require(name.all { it.code in 0x21..0x7E }) { "název souboru jen anglickými písmeny: $name" }
        require(!isSignature(parts.last())) { "podpis do balíčku nepatří: $name" }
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

    private fun ByteArrayOutputStream.int16(v: Int) {
        write(v and 0xFF); write((v ushr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.int32(v: Int) {
        write(v and 0xFF); write((v ushr 8) and 0xFF); write((v ushr 16) and 0xFF); write((v ushr 24) and 0xFF)
    }

    /** Obsah .wgt v pořadí, v jakém je v souboru. */
    fun read(wgt: ByteArray): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(wgt)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(!name.endsWith("/")) { "složka v balíčku: $name" }
                require(name !in out) { "soubor v balíčku dvakrát: $name" }
                out[name] = zip.readBytes()
            }
        }
        require(out.isNotEmpty()) { "prázdný nebo poškozený balíček" }
        return out
    }

    /** Jména souborů v .wgt; poškozený balíček = prázdný seznam. */
    fun names(wgt: ByteArray): List<String> =
        try { read(wgt).keys.toList() } catch (e: Exception) { emptyList() }

    /** Ověří, že .wgt obsahuje přesně dané soubory; vrátí (id, verze) z config.xml. */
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

    /** Text receiver-manifest.json k balíčku. */
    fun manifest(id: String, version: String, wgt: ByteArray): String =
        "{\n" +
            "  \"schema\": 1,\n" +
            "  \"platform\": \"tizen\",\n" +
            "  \"id\": \"$id\",\n" +
            "  \"package\": \"${id.substringBefore('.')}\",\n" +
            "  \"version\": \"$version\",\n" +
            "  \"file\": \"${fileName(version)}\",\n" +
            "  \"size\": ${wgt.size},\n" +
            "  \"sha256\": \"${LgIpk.sha256(wgt)}\",\n" +
            "  \"signed\": false\n" +
            "}\n"
}
