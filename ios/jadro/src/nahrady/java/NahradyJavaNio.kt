// Náhrada java.nio.ByteBuffer pro Kotlin na iPhonu – jen zápis čísel do pole pevné délky (core/AtvInstall.kt, klíč ADB).
// internal: do hlavičky pro Swift nesmí (LITTLE_ENDIAN / BIG_ENDIAN jsou tam makra systému).
@file:Suppress("PackageDirectoryMismatch")
package java.nio

internal class ByteOrder private constructor(private val name: String) {
    override fun toString() = name
    companion object {
        val BIG_ENDIAN = ByteOrder("BIG_ENDIAN")
        val LITTLE_ENDIAN = ByteOrder("LITTLE_ENDIAN")
    }
}

internal class ByteBuffer private constructor(private val data: ByteArray) {
    private var pos = 0
    private var little = false

    companion object {
        fun allocate(capacity: Int) = ByteBuffer(ByteArray(capacity))
        fun wrap(array: ByteArray) = ByteBuffer(array)
    }

    fun order(o: ByteOrder): ByteBuffer { little = o === ByteOrder.LITTLE_ENDIAN; return this }

    fun put(b: Byte): ByteBuffer {
        if (pos >= data.size) throw IndexOutOfBoundsException("BufferOverflow")
        data[pos++] = b
        return this
    }

    fun putInt(v: Int): ByteBuffer {
        if (pos + 4 > data.size) throw IndexOutOfBoundsException("BufferOverflow")
        for (i in 0 until 4) {
            val shift = if (little) i * 8 else (3 - i) * 8
            data[pos + i] = (v ushr shift).toByte()
        }
        pos += 4
        return this
    }

    fun getInt(): Int {
        if (pos + 4 > data.size) throw IndexOutOfBoundsException("BufferUnderflow")
        var v = 0
        for (i in 0 until 4) {
            val shift = if (little) i * 8 else (3 - i) * 8
            v = v or ((data[pos + i].toInt() and 0xff) shl shift)
        }
        pos += 4
        return v
    }

    fun position(): Int = pos
    fun array(): ByteArray = data
}
