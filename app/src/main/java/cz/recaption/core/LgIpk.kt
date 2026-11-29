package cz.recaption.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream

/**
 * Balíček .ipk aplikace ReCaption pro TV LG (webOS): archiv ar s debian-binary,
 * control.tar.gz a data.tar.gz, rozložený jako u nástroje LG, jen s pevným časem 1. 1. 2000,
 * vlastníkem 0/0 a pevným pořadím – stejné soubory dají vždy stejné bajty.
 * Jen standardní knihovna – překládá se i při sestavení (buildSrc).
 */
object LgIpk {
    const val TIME = 946684800L
    const val APP_ID = "cz.recaption.tv"

    class Entry(
        val name: String,
        val mode: Int,
        val uid: Int,
        val gid: Int,
        val mtime: Long,
        val dir: Boolean,
        val data: ByteArray,
    )

    class Contents(
        val members: List<String>,
        val control: String,
        val data: List<Entry>,
        val controlEntries: List<Entry>,
        val arTimes: List<Long>,
    ) {
        fun file(name: String): ByteArray? = data.firstOrNull { !it.dir && it.name == name }?.data
    }

    private const val WS = "[ \\t\\n\\x0B\\f\\r]*"
    private val ID_RE = Regex("\"id\"$WS:$WS\"([^\"]*)\"")
    private val VERSION_RE = Regex("\"version\"$WS:$WS\"([^\"]*)\"")
    private val ID_FORM = Regex("[a-z0-9.+-]+")
    private val VERSION_FORM = Regex("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}")
    private val MEMBERS = listOf("debian-binary", "control.tar.gz", "data.tar.gz")
    private const val AR_MAGIC = "!<arch>\n"
    private val DEBIAN_BINARY = "2.0\n".toByteArray(Charsets.US_ASCII)
    private val GZIP_HEADER = byteArrayOf(0x1f, 0x8b.toByte(), 8, 0, 0, 0, 0, 0, 2, 0xff.toByte())

    /** Z appinfo.json: id aplikace a verze. */
    fun appInfo(json: String): Pair<String, String> {
        val id = ID_RE.find(json)?.groupValues?.get(1)
        val version = VERSION_RE.find(json)?.groupValues?.get(1)
        require(id != null) { "appinfo.json: chybí id" }
        require(version != null) { "appinfo.json: chybí version" }
        require(ID_FORM.matches(id)) { "appinfo.json: neplatné id $id" }
        require(VERSION_FORM.matches(version)) { "appinfo.json: neplatná verze $version" }
        return id to version
    }

    fun fileName(id: String, version: String): String = "${id}_${version}_all.ipk"

    fun packageInfo(id: String, version: String): String =
        "{\n  \"id\": \"$id\",\n  \"version\": \"$version\",\n  \"app\": \"$id\"\n}\n"

    fun control(id: String, version: String, installedSize: Long): String =
        "Package: $id\n" +
            "Version: $version\n" +
            "Section: misc\n" +
            "Priority: optional\n" +
            "Architecture: all\n" +
            "Installed-Size: $installedSize\n" +
            "Maintainer: N/A <nobody@example.com>\n" +
            "Description: This is a webOS application.\n" +
            "webOS-Package-Format-Version: 2\n" +
            "webOS-Packager-Version: x.y.x\n"

    fun sha256(data: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256").digest(data)
        val sb = StringBuilder(64)
        for (b in d) {
            val v = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4]).append("0123456789abcdef"[v and 0xF])
        }
        return sb.toString()
    }

    fun manifest(id: String, version: String, ipk: ByteArray): String =
        "{\n" +
            "  \"schema\": 1,\n" +
            "  \"platform\": \"webos\",\n" +
            "  \"id\": \"$id\",\n" +
            "  \"version\": \"$version\",\n" +
            "  \"file\": \"${fileName(id, version)}\",\n" +
            "  \"size\": ${ipk.size},\n" +
            "  \"sha256\": \"${sha256(ipk)}\"\n" +
            "}\n"

    // ---------- sestavení ----------

    /** Soubory, které balíček obsahuje: cesta v balíčku → obsah. */
    private fun packageFiles(
        files: Map<String, ByteArray>,
        services: Map<String, Map<String, ByteArray>>,
    ): Triple<String, String, Map<String, ByteArray>> {
        val info = files["appinfo.json"]
        require(info != null) { "chybí appinfo.json" }
        val (id, version) = appInfo(String(info, Charsets.UTF_8))
        for (path in files.keys) checkPath(path)
        val out = HashMap<String, ByteArray>()
        for ((path, data) in files) out["usr/palm/applications/$id/$path"] = data
        for ((service, sfiles) in services) {
            require(service.startsWith("$id.") && ID_FORM.matches(service)) { "jméno služby $service" }
            for ((path, data) in sfiles) {
                checkPath(path)
                out["usr/palm/services/$service/$path"] = data
            }
        }
        out["usr/palm/packages/$id/packageinfo.json"] =
            packageInfo(id, version, services.keys.sorted()).toByteArray(Charsets.UTF_8)
        return Triple(id, version, out)
    }

    private fun packageInfo(id: String, version: String, services: List<String>): String =
        if (services.isEmpty()) packageInfo(id, version)
        else "{\n  \"id\": \"$id\",\n  \"version\": \"$version\",\n  \"app\": \"$id\",\n" +
            "  \"services\": [" + services.joinToString(", ") { "\"$it\"" } + "]\n}\n"

    private fun checkPath(path: String) {
        val parts = path.split('/')
        require(path.isNotEmpty() && !path.startsWith("/") && parts.none { it.isEmpty() || it == "." || it == ".." }) {
            "neplatná cesta $path"
        }
        require(path.all { it.code in 0x21..0x7e }) { "název souboru jen anglickými písmeny: $path" }
    }

    /** Sestaví balíček z obsahu složky aplikace (a případných služeb na pozadí). */
    fun build(files: Map<String, ByteArray>, services: Map<String, Map<String, ByteArray>> = emptyMap()): ByteArray {
        val (id, version, content) = packageFiles(files, services)
        val dirs = HashSet<String>()
        for (path in content.keys) {
            var i = path.indexOf('/')
            while (i >= 0) {
                dirs += path.substring(0, i + 1)
                i = path.indexOf('/', i + 1)
            }
        }
        val dataTar = Tar()
        for (d in dirs.sorted()) dataTar.dir(d)
        for (f in content.keys.sorted()) dataTar.file(f, content.getValue(f))
        val installed = content.values.sumOf { it.size.toLong() }
        val controlTar = Tar()
        controlTar.file("control", control(id, version, installed).toByteArray(Charsets.UTF_8))

        val out = ByteArrayOutputStream()
        out.write(AR_MAGIC.toByteArray(Charsets.US_ASCII))
        arMember(out, "debian-binary", DEBIAN_BINARY)
        arMember(out, "control.tar.gz", gzip(controlTar.finish()))
        arMember(out, "data.tar.gz", gzip(dataTar.finish()))
        return out.toByteArray()
    }

    private fun arMember(out: ByteArrayOutputStream, name: String, body: ByteArray) {
        val header = field(name, 16) + field(TIME.toString(), 12) + field("0", 6) + field("0", 6) +
            field("100644", 8) + field(body.size.toString(), 10) + "`\n"
        check(header.length == 60) { "hlavička ar" }
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(body)
        if (body.size % 2 == 1) out.write('\n'.code)
    }

    private fun field(text: String, width: Int): String = text.padEnd(width, ' ')

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(GZIP_HEADER)
        val d = Deflater(9, true)
        try {
            d.setInput(data)
            d.finish()
            val buf = ByteArray(8192)
            while (!d.finished()) {
                val n = d.deflate(buf)
                out.write(buf, 0, n)
            }
        } finally {
            d.end()
        }
        val crc = CRC32().apply { update(data) }.value
        le32(out, crc)
        le32(out, data.size.toLong())
        return out.toByteArray()
    }

    private fun le32(out: ByteArrayOutputStream, v: Long) {
        for (i in 0 until 4) out.write(((v ushr (8 * i)) and 0xFF).toInt())
    }

    /** Zápis taru ve tvaru POSIX ustar. */
    private class Tar {
        private val out = ByteArrayOutputStream()

        fun dir(name: String) = entry(name, ByteArray(0), dir = true)
        fun file(name: String, data: ByteArray) = entry(name, data, dir = false)

        private fun entry(fullName: String, data: ByteArray, dir: Boolean) {
            val h = ByteArray(512)
            var name = fullName
            var prefix = ""
            if (fullName.length > 100) {
                val slash = fullName.lastIndexOf('/', fullName.length - 2)
                require(slash in 1..155) { "dlouhá cesta $fullName" }
                prefix = fullName.substring(0, slash)
                name = fullName.substring(slash + 1)
                require(name.length <= 100) { "dlouhé jméno $fullName" }
            }
            put(h, 0, name)
            put(h, 100, if (dir) "0000755" else "0000644")
            put(h, 108, "0000000")
            put(h, 116, "0000000")
            put(h, 124, octal(if (dir) 0 else data.size.toLong(), 11))
            put(h, 136, octal(TIME, 11))
            h[156] = (if (dir) '5' else '0').code.toByte()
            put(h, 257, "ustar")
            put(h, 263, "00")
            put(h, 345, prefix)
            for (i in 148 until 156) h[i] = ' '.code.toByte()
            var sum = 0L
            for (b in h) sum += b.toInt() and 0xFF
            put(h, 148, octal(sum, 6))
            h[154] = 0
            h[155] = ' '.code.toByte()
            out.write(h)
            if (!dir && data.isNotEmpty()) {
                out.write(data)
                val rest = (512 - data.size % 512) % 512
                out.write(ByteArray(rest))
            }
        }

        fun finish(): ByteArray {
            val used = out.size() + 1024
            val total = (used + 10239) / 10240 * 10240
            out.write(ByteArray(total - out.size()))
            return out.toByteArray()
        }

        private fun put(h: ByteArray, at: Int, text: String) {
            val b = text.toByteArray(Charsets.US_ASCII)
            System.arraycopy(b, 0, h, at, b.size)
        }

        private fun octal(v: Long, digits: Int): String = java.lang.Long.toOctalString(v).padStart(digits, '0')
    }

    // ---------- čtení ----------

    fun read(ipk: ByteArray): Contents {
        require(ipk.size > 8 && String(ipk, 0, 8, Charsets.ISO_8859_1) == AR_MAGIC) { "není archiv ar" }
        val members = ArrayList<String>()
        val times = ArrayList<Long>()
        var control: List<Entry>? = null
        var data: List<Entry>? = null
        var pos = 8
        while (pos < ipk.size) {
            require(ipk.size - pos >= 60) { "neúplná hlavička ar" }
            val header = String(ipk, pos, 60, Charsets.ISO_8859_1)
            require(header.endsWith("`\n")) { "vadná hlavička ar" }
            val name = header.substring(0, 16).trim().removeSuffix("/")
            val time = header.substring(16, 28).trim().toLong()
            val size = header.substring(48, 58).trim().toInt()
            require(size >= 0) { "záporná délka člena $name" }
            val start = pos + 60
            require(size.toLong() <= (ipk.size - start).toLong()) { "člen $name přes konec" }
            val body = ipk.copyOfRange(start, start + size)
            when (name) {
                "debian-binary" -> require(body.contentEquals(DEBIAN_BINARY)) { "debian-binary" }
                "control.tar.gz" -> control = readTar(gunzip(body))
                "data.tar.gz" -> data = readTar(gunzip(body))
            }
            members += name
            times += time
            pos = start + size + size % 2
        }
        require(members == MEMBERS) { "členové balíčku $members" }
        val c = control!!
        val ctl = c.firstOrNull { it.name == "control" }
        require(ctl != null) { "chybí control" }
        return Contents(members, String(ctl.data, Charsets.UTF_8), data!!, c, times)
    }

    private fun gunzip(data: ByteArray): ByteArray =
        GZIPInputStream(ByteArrayInputStream(data)).use { it.readBytes() }

    private fun readTar(tar: ByteArray): List<Entry> {
        val out = ArrayList<Entry>()
        var pos = 0
        while (tar.size - pos >= 512) {
            var zero = true
            for (i in pos until pos + 512) if (tar[i].toInt() != 0) { zero = false; break }
            if (zero) break
            val sum = number(tar, pos + 148, 8)
            var actual = 0L
            for (i in 0 until 512) {
                actual += if (i in 148 until 156) 0x20 else (tar[pos + i].toInt() and 0xFF)
            }
            require(sum == actual) { "kontrolní součet taru" }
            val prefix = text(tar, pos + 345, 155)
            val base = text(tar, pos, 100)
            val name = (if (prefix.isNotEmpty()) "$prefix/$base" else base).removeSuffix("/")
            val type = tar[pos + 156].toInt()
            require(type == '0'.code || type == '5'.code || type == 0) { "typ položky taru $type" }
            val mode = number(tar, pos + 100, 8).toInt()
            val uid = number(tar, pos + 108, 8).toInt()
            val gid = number(tar, pos + 116, 8).toInt()
            val size = number(tar, pos + 124, 12)
            val mtime = number(tar, pos + 136, 12)
            require(size >= 0) { "záporná velikost v taru" }
            val start = pos + 512
            if (size > tar.size - start) throw IndexOutOfBoundsException("položka $name přes konec taru")
            val body = tar.copyOfRange(start, start + size.toInt())
            out += Entry(name, mode, uid, gid, mtime, type == '5'.code, body)
            pos = start + ((size + 511) / 512 * 512).toInt()
        }
        return out
    }

    private fun text(b: ByteArray, at: Int, len: Int): String {
        var end = at
        while (end < at + len && b[end].toInt() != 0) end++
        return String(b, at, end - at, Charsets.ISO_8859_1)
    }

    private fun number(b: ByteArray, at: Int, len: Int): Long {
        val t = text(b, at, len).trim()
        return if (t.isEmpty()) 0 else t.toLong(8)
    }

    // ---------- kontrola ----------

    /** Ověří sestavený balíček proti zdrojům; vrátí (id, verze). */
    fun verify(
        ipk: ByteArray,
        files: Map<String, ByteArray>,
        services: Map<String, Map<String, ByteArray>> = emptyMap(),
    ): Pair<String, String> {
        val (id, version) = appInfo(String(files.getValue("appinfo.json"), Charsets.UTF_8))
        val c = read(ipk)
        for (e in c.data + c.controlEntries) {
            require(e.mtime == TIME && e.uid == 0 && e.gid == 0) { "čas nebo vlastník ${e.name}" }
        }
        require(c.arTimes.all { it == TIME }) { "čas v ar" }
        val names = c.data.filter { !it.dir }.map { it.name }
        require(names.size == names.toSet().size) { "soubor v balíčku dvakrát" }
        val expected = packageFiles(files, services).third
        require(names.toSet() == expected.keys) { "jiné soubory v balíčku" }
        for ((name, data) in expected) {
            require(c.file(name)!!.contentEquals(data)) { "jiný obsah $name" }
        }
        val lines = c.control.lines()
        require("Package: $id" in lines && "Version: $version" in lines) { "control" }
        return id to version
    }
}
