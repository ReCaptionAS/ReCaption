// Balíček .ipk pro televize LG (webOS): sestavení, čtení a kontrola.
//
// Balíček je archiv ar se třemi členy (debian-binary, control.tar.gz, data.tar.gz), stejné rozložení
// jako dává nástroj ares-package. Výstup je deterministický: pevný čas 1. 1. 2000 (webOS 5 rok 1970
// odmítá), vlastník 0/0, práva 644/755, položky seřazené. Překládá se i v sestavení Gradle (buildSrc),
// proto jen standardní knihovna Kotlinu a Javy.
package cz.recaption.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream

object LgIpk {
    const val TIME = 946684800L
    const val APP_ID = "cz.recaption.tv"

    /** Jedna položka taru. */
    class Entry(val name: String, val mode: Int, val uid: Int, val gid: Int, val mtime: Long, val dir: Boolean, val data: ByteArray)

    /** Přečtený balíček. */
    class Contents(
        val members: List<String>,
        val control: String,
        val data: List<Entry>,
        val controlEntries: List<Entry>,
        val arTimes: List<Long>,
    ) {
        fun file(name: String): ByteArray? = data.firstOrNull { !it.dir && it.name == name }?.data
    }

    private const val AR_MAGIC = "!<arch>\n"
    private val ID_RE = Regex("[a-z0-9.+-]+")
    private val VERSION_RE = Regex("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}")
    private val VALUE_RE = Regex("\\s*:\\s*\"([^\"]*)\"")
    private const val ASCII_WS = "[ \\t\\n\\x0B\\f\\r]"
    private val MEMBERS =listOf("debian-binary", "control.tar.gz", "data.tar.gz")

    // ---------- malé funkce ----------

    fun appInfo(json: String): Pair<String, String> {
        val id = firstString(json, "id")
        val version = firstString(json, "version")
        require(ID_RE.matches(id)) { "neplatné id" }
        require(VERSION_RE.matches(version)) { "neplatná verze" }
        return id to version
    }

    /** Hodnota prvního výskytu "klíč": "řetězec" v textu (bez parseru JSON). */
    private fun firstString(json: String, key: String): String {
        val m = Regex("\"" + Regex.escape(key) + "\"$ASCII_WS*:$ASCII_WS*\"([^\"]*)\"").find(json)
        requireNotNull(m) { "chybí $key" }
        return m.groupValues[1]
    }

    fun fileName(id: String, version: String): String = "${id}_${version}_all.ipk"

    /** packageinfo.json; se službou na pozadí (od aplikace v TV 1.6.11) navíc seznam "services" jako u ares-package. */
    fun packageInfo(id: String, version: String, services: Collection<String> = emptyList()): String =
        if (services.isEmpty()) "{\n  \"id\": \"$id\",\n  \"version\": \"$version\",\n  \"app\": \"$id\"\n}\n"
        else "{\n  \"id\": \"$id\",\n  \"version\": \"$version\",\n  \"app\": \"$id\",\n  \"services\": [" +
            services.sorted().joinToString(", ") { "\"$it\"" } + "]\n}\n"

    /** Obsah balíčku (cesta → soubor): aplikace v usr/palm/applications, služby v usr/palm/services, packageinfo. */
    private fun content(id: String, version: String, files: Map<String, ByteArray>, services: Map<String, Map<String, ByteArray>>): Map<String, ByteArray> {
        val content = LinkedHashMap<String, ByteArray>()
        for ((path, bytes) in files) content["usr/palm/applications/$id/$path"] = bytes
        for ((service, sf) in services) {
            // služba webOS musí mít jméno začínající id aplikace (jinak ji systém nepustí)
            require(service.startsWith("$id.") && ID_RE.matches(service)) { "špatné jméno služby: $service" }
            for ((path, bytes) in sf) { checkPath(path); content["usr/palm/services/$service/$path"] = bytes }
        }
        content["usr/palm/packages/$id/packageinfo.json"] = packageInfo(id, version, services.keys).toByteArray(Charsets.UTF_8)
        return content
    }

    fun control(id: String, version: String, installedSize: Long): String = buildString {
        append("Package: ").append(id).append('\n')
        append("Version: ").append(version).append('\n')
        append("Section: misc\n")
        append("Priority: optional\n")
        append("Architecture: all\n")
        append("Installed-Size: ").append(installedSize).append('\n')
        append("Maintainer: N/A <nobody@example.com>\n")
        append("Description: This is a webOS application.\n")
        append("webOS-Package-Format-Version: 2\n")
        append("webOS-Packager-Version: x.y.x\n")
    }

    fun sha256(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it.toInt() and 0xff) }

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

    fun build(files: Map<String, ByteArray>, services: Map<String, Map<String, ByteArray>> = emptyMap()): ByteArray {
        val info = requireNotNull(files["appinfo.json"]) { "chybí appinfo.json" }
        val (id, version) = appInfo(String(info, Charsets.UTF_8))
        files.keys.forEach(::checkPath)

        val content = content(id, version, files, services)

        val dirs = sortedSetOf<String>()
        for (path in content.keys) {
            var i = path.indexOf('/')
            while (i >= 0) {
                dirs += path.substring(0, i + 1)
                i = path.indexOf('/', i + 1)
            }
        }

        val dataTar = Tar()
        dirs.forEach { dataTar.dir(it) }
        content.keys.sorted().forEach { dataTar.file(it, content.getValue(it)) }

        val size = content.values.sumOf { it.size.toLong() }
        val controlTar = Tar()
        controlTar.file("control", control(id, version, size).toByteArray(Charsets.UTF_8))

        val out = ByteArrayOutputStream()
        out.write(AR_MAGIC.toByteArray(Charsets.US_ASCII))
        arMember(out, "debian-binary", "2.0\n".toByteArray(Charsets.US_ASCII))
        arMember(out, "control.tar.gz", gzip(controlTar.finish()))
        arMember(out, "data.tar.gz", gzip(dataTar.finish()))
        return out.toByteArray()
    }

    private fun checkPath(path: String) {
        require(path.isNotEmpty()) { "prázdná cesta" }
        require(!path.startsWith("/")) { "absolutní cesta" }
        for (part in path.split('/')) require(part.isNotEmpty() && part != "." && part != "..") { "neplatná cesta $path" }
        require(path.all { it.code in 0x21..0x7e }) { "nepovolený znak v cestě" }
    }

    private fun pad(text: String, width: Int): String = text.padEnd(width, ' ')

    private fun arMember(out: ByteArrayOutputStream, name: String, body: ByteArray) {
        val header = pad(name, 16) + pad(TIME.toString(), 12) + pad("0", 6) + pad("0", 6) +
            pad("100644", 8) + pad(body.size.toString(), 10) + "`\n"
        check(header.length == 60) { "hlavička ar nemá 60 znaků" }
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(body)
        if (body.size % 2 == 1) out.write('\n'.code)
    }

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1f, 0x8b.toByte(), 8, 0, 0, 0, 0, 0, 2, 0xff.toByte()))
        val deflater = Deflater(9, true)
        try {
            deflater.setInput(data)
            deflater.finish()
            val buf = ByteArray(16384)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                out.write(buf, 0, n)
            }
        } finally {
            deflater.end()
        }
        val crc = CRC32().apply { update(data) }.value
        writeLe32(out, crc)
        writeLe32(out, data.size.toLong())
        return out.toByteArray()
    }

    private fun writeLe32(out: ByteArrayOutputStream, v: Long) {
        for (shift in 0 until 32 step 8) out.write(((v ushr shift) and 0xff).toInt())
    }

    /** Zapisovač taru (ustar). */
    private class Tar {
        private val out = ByteArrayOutputStream()

        fun dir(name: String) = out.write(header(name, "0000755", 0, '5'))

        fun file(name: String, data: ByteArray) {
            out.write(header(name, "0000644", data.size.toLong(), '0'))
            out.write(data)
            val rest = data.size % 512
            if (rest != 0) out.write(ByteArray(512 - rest))
        }

        fun finish(): ByteArray {
            out.write(ByteArray(1024))
            val rest = out.size() % 10240
            if (rest != 0) out.write(ByteArray(10240 - rest))
            return out.toByteArray()
        }

        private fun header(fullName: String, mode: String, size: Long, type: Char): ByteArray {
            var name = fullName
            var prefix = ""
            if (fullName.length > 100) {
                val slash = fullName.lastIndexOf('/', fullName.length - 2)
                require(slash in 1..155) { "cesta je moc dlouhá" }
                prefix = fullName.substring(0, slash)
                name = fullName.substring(slash + 1)
                require(name.length <= 100) { "jméno je moc dlouhé" }
            }
            val h = ByteArray(512)
            put(h, 0, name)
            put(h, 100, mode + "\u0000")
            put(h, 108, "0000000\u0000")
            put(h, 116, "0000000\u0000")
            put(h, 124, size.toString(8).padStart(11, '0') + "\u0000")
            put(h, 136, TIME.toString(8).padStart(11, '0') + "\u0000")
            h[156] = type.code.toByte()
            put(h, 257, "ustar\u0000")
            put(h, 263, "00")
            put(h, 345, prefix)
            for (i in 148 until 156) h[i] = ' '.code.toByte()
            val sum = h.sumOf { it.toInt() and 0xff }
            put(h, 148, sum.toString(8).padStart(6, '0') + "\u0000 ")
            return h
        }

        private fun put(h: ByteArray, at: Int, text: String) {
            val b = text.toByteArray(Charsets.US_ASCII)
            System.arraycopy(b, 0, h, at, b.size)
        }
    }

    // ---------- čtení ----------

    fun read(ipk: ByteArray): Contents {
        require(ipk.size > 8 && ascii(ipk, 0, 8) == AR_MAGIC) { "není archiv ar" }
        val names = ArrayList<String>()
        val times = ArrayList<Long>()
        var control: List<Entry>? = null
        var data: List<Entry>? = null
        var pos = 8
        while (pos < ipk.size) {
            require(ipk.size - pos >= 60) { "useknutá hlavička ar" }
            val header = ascii(ipk, pos, 60)
            require(header.endsWith("`\n")) { "špatná hlavička ar" }
            val name = header.substring(0, 16).trim(' ').removeSuffix("/")
            val time = header.substring(16, 28).trim(' ').toLong()
            val length = header.substring(48, 58).trim(' ').toInt()
            val start = pos + 60
            require(length >= 0 && length <= ipk.size - start) { "useknutý člen ar" }
            val body = ipk.copyOfRange(start, start + length)
            when (name) {
                "debian-binary" -> require(String(body, Charsets.ISO_8859_1) == "2.0\n") { "špatné debian-binary" }
                "control.tar.gz" -> control = readTar(gunzip(body))
                "data.tar.gz" -> data = readTar(gunzip(body))
            }
            names += name
            times += time
            pos = start + length + length % 2
        }
        require(names == MEMBERS) { "špatné členy ar" }
        val controlEntries = control!!
        val controlFile = requireNotNull(controlEntries.firstOrNull { it.name == "control" }) { "chybí control" }
        return Contents(names, String(controlFile.data, Charsets.UTF_8), data!!, controlEntries, times)
    }

    private fun ascii(b: ByteArray, at: Int, len: Int) = String(b, at, len, Charsets.ISO_8859_1)

    private fun gunzip(body: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(body)).use { it.readBytes() }

    private fun readTar(tar: ByteArray): List<Entry> {
        val entries = ArrayList<Entry>()
        var pos = 0
        while (tar.size - pos >= 512) {
            if ((pos until pos + 512).all { tar[it] == 0.toByte() }) break
            val h = tar.copyOfRange(pos, pos + 512)
            val stored = number(h, 148, 8)
            for (i in 148 until 156) h[i] = ' '.code.toByte()
            require(stored == h.sumOf { (it.toInt() and 0xff).toLong() }) { "špatný kontrolní součet taru" }
            val prefix = field(h, 345, 155)
            val name = ((if (prefix.isNotEmpty()) "$prefix/" else "") + field(h, 0, 100)).removeSuffix("/")
            val type = h[156].toInt()
            require(type == '0'.code || type == '5'.code || type == 0) { "nepodporovaný typ položky taru" }
            val size = number(h, 124, 12)
            val start = pos + 512
            require(size >= 0) { "záporná velikost položky taru" }
            if (size > tar.size - start) throw IndexOutOfBoundsException("useknutá položka taru")
            val body = tar.copyOfRange(start, start + size.toInt())
            entries += Entry(
                name,
                number(h, 100, 8).toInt(),
                number(h, 108, 8).toInt(),
                number(h, 116, 8).toInt(),
                number(h, 136, 12),
                type == '5'.code,
                body,
            )
            pos = start + ((size + 511) / 512 * 512).toInt()
        }
        return entries
    }

    private fun field(h: ByteArray, at: Int, len: Int): String {
        var end = at
        while (end < at + len && h[end] != 0.toByte()) end++
        return String(h, at, end - at, Charsets.ISO_8859_1)
    }

    private fun number(h: ByteArray, at: Int, len: Int): Long {
        val text = field(h, at, len).trim()
        return if (text.isEmpty()) 0L else text.toLong(8)
    }

    // ---------- kontrola ----------

    fun verify(ipk: ByteArray, files: Map<String, ByteArray>, services: Map<String, Map<String, ByteArray>> = emptyMap()): Pair<String, String> {
        val (id, version) = appInfo(String(files.getValue("appinfo.json"), Charsets.UTF_8))
        val c = read(ipk)
        for (e in c.data + c.controlEntries) {
            require(e.mtime == TIME && e.uid == 0 && e.gid == 0) { "špatný čas nebo vlastník: ${e.name}" }
        }
        require(c.arTimes.all { it == TIME }) { "špatný čas v ar" }
        val fileNames = c.data.filter { !it.dir }.map { it.name }
        require(fileNames.size == fileNames.toSet().size) { "soubor v balíčku dvakrát" }

        val expected = content(id, version, files, services)
        require(fileNames.toSet() == expected.keys) { "jiné soubory v balíčku" }
        for ((name, bytes) in expected) require(c.file(name)!!.contentEquals(bytes)) { "jiný obsah: $name" }

        val lines = c.control.lines()
        require("Package: $id" in lines && "Version: $version" in lines) { "špatný soubor control" }
        return id to version
    }
}
