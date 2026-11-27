package cz.recaption.core

/**
 * Paměť překladů úkolu z DeepL (od 1.4-rc20, přání majitele: úkol bývá na obrazovce celou misi, mizí a vrací se,
 * ale text se nemění – nemá pokaždé platit znaky DeepL). Ukládá se do souboru, takže platí i po novém spuštění.
 *
 * Klíč je zjednodušený anglický text ([TextLogic.simplify] – bez velkých písmen a interpunkce), takže „Go to the car.“
 * a „Go to the car“ jsou jeden úkol. Čtení s drobnou chybou ve stejném úkolu („Destroy the ambulanoe“) vezme překlad
 * uloženého úkolu, jen když se liší jediné stejně dlouhé slovo, to slovo má aspoň 6 písmen a liší se o 1 písmeno (od 9 písmen o 2) –
 * „go to the car“ / „go to the bar“ jsou dva úkoly. Víc podobných uložených úkolů = nic (zeptá se DeepL).
 */
class ObjectiveMemory(private val maxSize: Int = 400) {

    private val map = LinkedHashMap<String, String>()

    /** Počet nových záznamů od posledního uložení. */
    var dirty: Int = 0
        private set

    /** Překlad úkolu [english] do jazyka [pair] (např. „en>cs“) z paměti; null = není. */
    @Synchronized fun get(pair: String, english: String): String? {
        val k = TextLogic.simplify(english)
        if (k.length < 3) return null
        map["$pair|$k"]?.let { return it }
        val words = k.split(' ')
        var best: String? = null
        for ((key, v) in map) {
            if (!key.startsWith("$pair|")) continue
            if (near(key.substring(pair.length + 1).split(' '), words)) { if (best != null) return null; best = v }
        }
        return best
    }

    private fun near(a: List<String>, b: List<String>): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            if (a[i] == b[i]) continue
            if (++diff > 1) return false
            // stejně dlouhé slovo (chyba čtení písmeno zaměňuje) – „package“ / „packages“ jsou dva úkoly
            val n = a[i].length
            if (n != b[i].length || n < 6 || TextLogic.levenshtein(a[i], b[i]) > (if (n >= 9) 2 else 1)) return false
        }
        return diff == 1
    }

    @Synchronized fun put(pair: String, english: String, translation: String) {
        val k = TextLogic.simplify(english)
        if (k.length < 3 || translation.isBlank()) return
        val key = "$pair|$k"
        val old = map.remove(key)
        map[key] = translation
        if (old != translation) dirty++
        while (map.size > maxSize) map.remove(map.keys.first())
    }

    @Synchronized fun size(): Int = map.size

    @Synchronized fun clear() { map.clear(); dirty = 0 }

    /** Jeden úkol na řádek „en>cs|klíč<TAB>překlad“. */
    @Synchronized fun dump(): String {
        dirty = 0
        val sb = StringBuilder()
        for ((k, v) in map) sb.append(TranslationCache.esc(k)).append('\t').append(TranslationCache.esc(v)).append('\n')
        return sb.toString()
    }

    @Synchronized fun load(data: String) {
        for (line in data.split('\n')) {
            val i = line.indexOf('\t')
            if (i <= 0) continue
            val k = TranslationCache.unesc(line.substring(0, i))
            val v = TranslationCache.unesc(line.substring(i + 1))
            if (k.contains('|') && v.isNotEmpty()) map[k] = v
        }
        while (map.size > maxSize) map.remove(map.keys.first())
        dirty = 0
    }
}
