// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Rozebraná hlavička odpovědi HTTP (díl 2, § 2.3; stejně i odpověď registrace, díl 1 § 3.5). */
class RpHttpHead(val code: Int, val headers: List<Pair<String, String>>) {
    fun get(name: String, ignoreCase: Boolean = false): String? =
        headers.firstOrNull { it.first.equals(name, ignoreCase) }?.second

    companion object {
        /** Bajty hlavičky (bez nebo s koncovým prázdným řádkem) → hlavička; null = chyba rozboru. */
        fun parse(head: ByteArray): RpHttpHead? = parse(String(head, Charsets.ISO_8859_1))

        fun parse(text: String): RpHttpHead? {
            val lines = text.split('\r', '\n').filter { it.isNotEmpty() }
            if (lines.isEmpty()) return null
            val first = lines[0]
            if (!first.startsWith("HTTP/1.1 ")) return null
            val digits = first.substring(9).takeWhile { it in '0'..'9' }
            val code = digits.toIntOrNull() ?: return null
            if (code == 0) return null
            val headers = ArrayList<Pair<String, String>>()
            for (l in lines.drop(1)) {
                val c = l.indexOf(':')
                if (c < 0) return null
                var v = l.substring(c + 1)
                if (v.startsWith(" ")) v = v.substring(1)
                if (v.isEmpty()) return null
                headers.add(l.substring(0, c) to v)
            }
            return RpHttpHead(code, headers)
        }

        /** Šestnáctkové číslo, smí mít předponu 0x, čte se do prvního nehex znaku; žádná číslice → null. */
        fun hexNumber(s: String): Long? {
            var t = s.trim()
            if (t.startsWith("0x") || t.startsWith("0X")) t = t.substring(2)
            val d = t.takeWhile { Character.digit(it, 16) >= 0 }
            if (d.isEmpty() || d.length > 16) return null
            return java.lang.Long.parseUnsignedLong(d, 16)
        }

        /** Index za koncem hlavičky (za prvním \r\n\r\n) v prvních [len] bajtech, nebo -1. */
        fun headEnd(b: ByteArray, len: Int): Int {
            var i = 0
            while (i + 3 < len) {
                if (b[i] == 13.toByte() && b[i + 1] == 10.toByte() && b[i + 2] == 13.toByte() && b[i + 3] == 10.toByte()) return i + 4
                i++
            }
            return -1
        }
    }
}
