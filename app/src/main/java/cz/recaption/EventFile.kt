package cz.recaption

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Záznam důležitých událostí (spojení s konzolí, dekodér, rychlost) do souboru. Přežije i vypnutí
 * aplikace, takže v hlášení je vidět, co se dělo PŘED tím, než ji uživatel kvůli chybě zavřel.
 */
object EventFile {
    /**
     * Do 1.4-rc12 48 000 B: řádky VIDEO (každých 5 s) a PERF / VEDLE (každých 30 s) soubor zaplnily za ~25 min
     * a odpojení z dřívějška se do hlášení nevešlo (dávky 26. 11. 2026). Teď 200 000 B (zkrácení na polovinu
     * jednou za ~100 kB zápisu) a časté řádky jdou do souboru řidčeji (`TranslatorService.tp`).
     */
    private const val MAX = 200_000L
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    @Volatile private var file: File? = null

    fun init(ctx: Context) { if (file == null) file = File(ctx.applicationContext.filesDir, "udalosti.txt") }

    @Synchronized fun add(line: String) {
        val f = file ?: return
        try {
            if (f.length() > MAX) f.writeText(f.readText().takeLast((MAX / 2).toInt()).substringAfter('\n'))
            f.appendText(fmt.format(Date()) + " " + line.take(300) + "\n")
        } catch (_: Exception) {}
    }

    @Synchronized fun tail(lines: Int): String {
        val f = file ?: return ""
        return try { f.readLines().takeLast(lines).joinToString("\n") } catch (_: Exception) { "" }
    }
}
