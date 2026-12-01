@file:Suppress("PackageDirectoryMismatch")
package java.io

/** Jen tvar výjimky (java.io.IOException) pro testy, které ji používají k nasimulování síťové chyby. */
open class IOException(message: String? = null) : Exception(message)

/** Náhrada java.io.ByteArrayOutputStream (core/rp: Proto, RpSliceReader). */
class ByteArrayOutputStream(initial: Int = 64) {
    private var buf = ByteArray(maxOf(1, initial))
    private var count = 0
    private fun ensure(n: Int) { if (count + n > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, count + n)) }
    fun write(b: Int) { ensure(1); buf[count++] = b.toByte() }
    fun write(b: ByteArray) = write(b, 0, b.size)
    fun write(b: ByteArray, off: Int, len: Int) { ensure(len); b.copyInto(buf, count, off, off + len); count += len }
    fun toByteArray(): ByteArray = buf.copyOf(count)
    fun size(): Int = count
    fun reset() { count = 0 }
}
