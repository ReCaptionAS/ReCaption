package cz.recaption.core

import java.nio.ByteBuffer

/**
 * Stopa „co právě běží v nativní části“ pro hlášení pádu v nativní části (od 30. 11. 2026, hlášení z TV TCL HD94-7AZP,
 * VXNU-TP2M, CAU8-S7P9, 7PUT-82CK, TVFB-USFF…). Android 11 u pádu v nativní části nevydá stopu, ze které by šlo poznat
 * knihovnu – jen číslo signálu. Appka proto do malého souboru namapovaného do paměti (`NativeStopa`) zapisuje, které
 * nativní práce právě běží (čtení textu ML Kit, offline překlad, dekodér obrazu), od kdy a kolik jich už doběhlo.
 * Soubor v paměti systému přežije i pád procesu; po dalším spuštění se přečte a přidá do automatického hlášení.
 * Chování aplikace se tím nemění. Tady jen rozložení souboru a text do hlášení (čisté funkce, testy `NativeTraceTest`).
 *
 * Rozložení: hlavička [HEADER] bajtů (značka [MAGIC], číslo procesu), pak [Part.entries] po [SLOT] bajtech:
 * začátek poslední rozběhnuté práce (ms od 1970, 0 = nikdy), kolik jich právě běží, kolik doběhlo, krátký popis ASCII.
 */
object NativeTrace {
    const val MAGIC = 0x52435354   // „RCST“
    const val HEADER = 16
    const val SLOT = 40
    const val LABEL = SLOT - 16
    val SIZE = HEADER + Part.entries.size * SLOT

    /** Části s vlastní nativní knihovnou, které běží ve stejném procesu jako appka. */
    enum class Part(val title: String) {
        READ("čtení titulků"),
        SIDE("vedlejší čtení textu"),
        TRANSLATE("offline překlad"),
        DECODE("výdej obrazu z dekodéru"),
    }

    data class Mark(val part: Part, val start: Long, val running: Int, val done: Int, val label: String)

    data class Snapshot(val pid: Int, val marks: List<Mark>)

    /** Nová prázdná stopa pro proces [pid]. */
    fun reset(b: ByteBuffer, pid: Int) {
        for (i in 0 until SIZE) b.put(i, 0)
        b.putInt(0, MAGIC); b.putInt(4, pid)
    }

    private fun off(p: Part) = HEADER + p.ordinal * SLOT

    /** Práce [p] začala v čase [now] (ms od 1970); [running] = kolik jich teď běží (včetně této). */
    fun begin(b: ByteBuffer, p: Part, now: Long, running: Int, label: String) {
        val o = off(p)
        b.putLong(o, now); b.putInt(o + 8, running)
        val ascii = label.filter { it.code in 0x20..0x7e }.take(LABEL)
        for (i in 0 until LABEL) b.put(o + 16 + i, if (i < ascii.length) ascii[i].code.toByte() else 0)
    }

    /** Práce [p] doběhla; [running] = kolik jich ještě běží, [done] = kolik jich celkem doběhlo. */
    fun end(b: ByteBuffer, p: Part, running: Int, done: Int) {
        val o = off(p)
        b.putInt(o + 8, running); b.putInt(o + 12, done)
    }

    /** Přečte stopu ze souboru; null = soubor chybí, je krátký nebo cizí. */
    fun read(bytes: ByteArray?): Snapshot? {
        if (bytes == null || bytes.size < SIZE) return null
        val b = ByteBuffer.wrap(bytes)
        if (b.getInt(0) != MAGIC) return null
        val marks = Part.entries.map { p ->
            val o = off(p)
            val sb = StringBuilder()
            for (i in 0 until LABEL) { val c = bytes[o + 16 + i].toInt(); if (c == 0) break; sb.append(c.toChar()) }
            Mark(p, b.getLong(o), b.getInt(o + 8).coerceAtLeast(0), b.getInt(o + 12).coerceAtLeast(0), sb.toString())
        }
        return Snapshot(b.getInt(4), marks)
    }

    /**
     * Řádky do hlášení: co v okamžiku pádu [crashAt] (ms od 1970) běželo a kolik prací předtím doběhlo.
     * Prázdné = stopa nepatří k tomuto pádu (jiný proces [pid]).
     */
    fun describe(s: Snapshot?, pid: Int, crashAt: Long): List<String> {
        if (s == null || s.pid != pid) return emptyList()
        val busy = s.marks.filter { it.running > 0 }
        val out = ArrayList<String>()
        out += if (busy.isEmpty()) "při pádu neběželo čtení textu, překlad ani výdej obrazu (spíš spojení s konzolí)"
        else "při pádu běželo: " + busy.joinToString(" · ") { m ->
            val ms = if (m.start > 0) crashAt - m.start else -1
            m.part.title + (if (m.label.isNotEmpty()) " (${m.label})" else "") +
                (if (ms >= 0) " ${ms} ms" else "") + (if (m.running > 1) " ×${m.running}" else "")
        }
        out += "doběhlo předtím: " + s.marks.joinToString(" · ") { "${it.part.title} ${it.done}" }
        return out
    }

    /** Signál pádu v nativní části (`ApplicationExitInfo.status`) slovy; null = neznámý. */
    fun signalName(sig: Int): String? = when (sig) {
        4 -> "SIGILL – nedovolená instrukce procesoru"
        5 -> "SIGTRAP"
        6 -> "SIGABRT – knihovna sama skončila"
        7 -> "SIGBUS – chybný přístup do paměti"
        8 -> "SIGFPE"
        11 -> "SIGSEGV – přístup do nepřidělené paměti"
        else -> null
    }
}
