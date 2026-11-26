@file:Suppress("PackageDirectoryMismatch")
package java.io

/** Jen tvar výjimky (java.io.IOException) pro testy, které ji používají k nasimulování síťové chyby. */
open class IOException(message: String? = null) : Exception(message)
