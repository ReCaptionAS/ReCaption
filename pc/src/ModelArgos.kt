package cz.recaption.pc

import java.io.File

/**
 * Překladový model Argos po rozbalení (`modely/en_<jazyk>/<balík>/`): je úplný? Hlášení SYNE-GT35 (28. 11. 2026):
 * ve staženém modelu chyběl `bpe.model`, chiaki-ng se připojil, ale čtení se nespustilo. Neúplný model se smaže
 * a příprava ho stáhne znovu. Stejný seznam souborů kontrolují `priprava.ps1` a `priprava.sh`.
 */
object ModelArgos {
    /** Soubory, které otevírá `Prekladac` v `cteni.py`; žádný nesmí být prázdný. */
    val SOUBORY = listOf("bpe.model", "model/model.bin")

    /** Co v balíku chybí nebo je prázdné (prázdný seznam = model je úplný). */
    fun chybi(balik: File): List<String> {
        val chybi = SOUBORY.filter { File(balik, it).let { f -> !f.isFile || f.length() == 0L } }
        // slovník CTranslate2: shared_vocabulary.txt / .json (nebo source_/target_vocabulary)
        val slovnik = File(balik, "model").listFiles()?.any { it.isFile && "vocabulary" in it.name && it.length() > 0 } == true
        return if (slovnik) chybi else chybi + "model/*vocabulary*"
    }

    fun uplny(balik: File) = chybi(balik).isEmpty()

    /** Balík ve složce jazyka (první podsložka), i neúplný. */
    fun balik(slozkaJazyka: File): File? = slozkaJazyka.listFiles()?.firstOrNull { it.isDirectory }

    /** Složka jazyka existuje, ale úplný model v ní není (přerušené stažení, chybějící soubor). */
    fun neuplny(slozkaJazyka: File): Boolean = slozkaJazyka.exists() && balik(slozkaJazyka)?.let(::uplny) != true
}
