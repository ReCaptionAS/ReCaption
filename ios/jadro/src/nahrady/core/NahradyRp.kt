// Náhrady pro balíček cz.recaption.core.rp (vlastní spojení s PS5) – stejné jako v NahradyJavy.kt pro cz.recaption.core,
// jen v balíčku rp (Kotlin nadřazený balíček sám nevidí). Soubory z Androidu se tak překládají beze změny.
@file:Suppress("PackageDirectoryMismatch")
package cz.recaption.core.rp

import cz.recaption.core.toByteArray as coreToByteArray

typealias Volatile = kotlin.concurrent.Volatile
typealias Synchronized = cz.recaption.core.Synchronized
typealias Charset = cz.recaption.core.Charset
typealias Charsets = cz.recaption.core.Charsets
typealias Character = cz.recaption.core.Character

/** Na iPhonu relaci volá aplikace z jedné fronty – zámek nic nedělá (jako v cz.recaption.core). */
inline fun <R> synchronized(@Suppress("UNUSED_PARAMETER") lock: Any, block: () -> R): R = block()

object System {
    fun nanoTime(): Long = cz.recaption.core.System.nanoTime()
    fun currentTimeMillis(): Long = cz.recaption.core.System.currentTimeMillis()
    fun arraycopy(src: ByteArray, srcPos: Int, dest: ByteArray, destPos: Int, length: Int) {
        src.copyInto(dest, destPos, srcPos, srcPos + length)
    }
    fun arraycopy(src: IntArray, srcPos: Int, dest: IntArray, destPos: Int, length: Int) {
        src.copyInto(dest, destPos, srcPos, srcPos + length)
    }
    fun arraycopy(src: LongArray, srcPos: Int, dest: LongArray, destPos: Int, length: Int) {
        src.copyInto(dest, destPos, srcPos, srcPos + length)
    }
    fun <T> arraycopy(src: Array<T>, srcPos: Int, dest: Array<T>, destPos: Int, length: Int) {
        src.copyInto(dest, destPos, srcPos, srcPos + length)
    }
}

fun String.toByteArray(charset: Charset): ByteArray = this.coreToByteArray(charset)

fun String(bytes: ByteArray): String = cz.recaption.core.String(bytes)
fun String(bytes: ByteArray, charset: Charset): String = cz.recaption.core.String(bytes, charset)
fun String(bytes: ByteArray, offset: Int, length: Int, charset: Charset): String = cz.recaption.core.String(bytes, offset, length, charset)

fun String.format(vararg args: Any?): String = cz.recaption.core.jformat(this, args)
fun String.Companion.format(format: String, vararg args: Any?): String = cz.recaption.core.jformat(format, args)
