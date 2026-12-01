// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

import java.io.ByteArrayOutputStream

/** Minimální protobuf (díl 3, § 7): varint a pole s délkou; pole se píší v pořadí volání. */
object Proto {
    class Writer {
        private val out = ByteArrayOutputStream()
        private fun raw(v: Long) {
            var x = v
            while (true) {
                if (x and 0x7FL.inv() == 0L) { out.write(x.toInt()); return }
                out.write(((x and 0x7F) or 0x80).toInt())
                x = x ushr 7
            }
        }
        fun varint(field: Int, v: Long): Writer { raw((field.toLong() shl 3) or 0); raw(v); return this }
        fun bool(field: Int, v: Boolean): Writer = varint(field, if (v) 1 else 0)
        fun bytes(field: Int, b: ByteArray): Writer { raw((field.toLong() shl 3) or 2); raw(b.size.toLong()); out.write(b); return this }
        fun text(field: Int, s: String): Writer = bytes(field, s.toByteArray(Charsets.UTF_8))
        fun message(field: Int, inner: Writer): Writer = bytes(field, inner.toBytes())
        fun toBytes(): ByteArray = out.toByteArray()
    }

    /** Jedno pole: číslo, typ drátu, hodnota (varint) nebo bajty (typ 2); typ 1/5 jen přeskočí (bytes = null). */
    data class Field(val number: Int, val wire: Int, val varint: Long, val bytes: ByteArray?)

    /** Rozebere zprávu na pole v pořadí; null = poškozená. */
    fun fields(b: ByteArray): List<Field>? {
        val out = ArrayList<Field>()
        var i = 0
        fun readVarint(): Long? {
            var v = 0L; var shift = 0
            while (true) {
                if (i >= b.size || shift > 63) return null
                val x = b[i++].toInt() and 0xFF
                v = v or ((x and 0x7F).toLong() shl shift)
                if (x and 0x80 == 0) return v
                shift += 7
            }
        }
        while (i < b.size) {
            val key = readVarint() ?: return null
            val number = (key ushr 3).toInt()
            val wire = (key and 7).toInt()
            when (wire) {
                0 -> { val v = readVarint() ?: return null; out.add(Field(number, 0, v, null)) }
                1 -> { if (i + 8 > b.size) return null; i += 8; out.add(Field(number, 1, 0, null)) }
                2 -> {
                    val n = readVarint() ?: return null
                    if (n < 0 || n > b.size - i) return null
                    out.add(Field(number, 2, 0, b.copyOfRange(i, i + n.toInt()))); i += n.toInt()
                }
                5 -> { if (i + 4 > b.size) return null; i += 4; out.add(Field(number, 5, 0, null)) }
                else -> return null
            }
        }
        return out
    }
}
