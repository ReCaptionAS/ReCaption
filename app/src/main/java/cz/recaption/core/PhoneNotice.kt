package cz.recaption.core

/**
 * Upozornění telefonu ve hře vpravo dole: název aplikace a text upozornění, dávka testera 6WA3-ETJV #67–73,
 * 22. 11. 2026): tmavé zaoblené pole x 0,78–0,98 × y 0,90–0,975, vlevo barevná ikona, nahoře název aplikace (krátce,
 * skoro celé verzálkami), pod ním text upozornění (malá písmena), písmo ~1,7 % výšky, drží se ~7 s. Od 0.97.98 se
 * překládá s volbou „Překlad telefonu“; překlad přes anglický text upozornění, název aplikace zůstane.
 */
data class Notice(val app: String, val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float,
                  /** Upozornění na SMS (od 1.00-rc21): [app] = jméno odesílatele, nepřekládá se. */
                  val sms: Boolean = false,
                  /** Výška jednoho řádku zprávy (0 = [bottom]-[top], jako dřív) – u víceřádkové SMS (1.0.3, hlášení
                   *  845E-5DJ3: „obrovské písmo“) je jinak [bottom]-[top] výška CELÉ bubliny a písmo vyjde přes obrazovku. */
                  val lineH: Float = 0f)

object PhoneNotice {
    /** Písmo panelu s překladem (zlomek výšky obrazu) – stejné jako panel telefonu ([SubtitleOverlay.showPhone]). */
    const val PANEL_FONT = 0.021f
    /** Nejmenší šířka panelu (zlomek šířky). */
    const val PANEL_MIN_W = 0.2f
    /** Mezera mezi náhledem ve hře a panelem s překladem (zlomek výšky / šířky). */
    const val PANEL_GAP = 0.012f
    /** Panel nad náhledem jen tehdy, když se celý vejde pod tuto výšku (nahoře bývají peníze a ukazatele). */
    const val PANEL_TOP_MIN = 0.2f

    /**
     * Kam panel s překladem náhledu (od 1.4.2, přání majitele: „určitě ne přes něj – nad nebo nalevo, podle toho, kde bývá
     * místo“; dřív jeden řádek přímo přes originál, v TV uříznutý po 40 znacích): [left, top, right, bottom] zlomky obrazu.
     * Nad náhledem (zarovnaný k jeho pravému okraji), když tam nic není ([occupied] = položky ovládání vpravo dole ve hře)
     * a vejde se; jinak vlevo vedle náhledu, dole zarovnaný s ním. Výška = odhad podle délky překladu [chars] – panel ji
     * nepřeroste (písmo se případně zmenší), takže nepřekryje náhled ani ovládání.
     */
    fun panelBox(n: Notice, chars: Int, occupied: List<FloatArray>, aspect: Float = 16f / 9f): FloatArray {
        val px = PANEL_FONT
        val width = maxOf(n.right - n.left, PANEL_MIN_W)
        // vnitřní šířka v jednotkách výšky obrazu (okraje panelu a bubliny ~2,4 písma), průměrný znak ~0,55 písma
        val inner = width * aspect - px * 2.4f
        val perLine = maxOf(8, (inner / (px * 0.55f)).toInt())
        val lines = maxOf(1, (chars + perLine - 1) / perLine)
        val h = px * (3.8f + lines * 1.3f)
        val above = floatArrayOf(n.right - width, n.top - PANEL_GAP - h, n.right, n.top - PANEL_GAP)
        val free = occupied.none { o -> o.size >= 4 && o[0] < above[2] && o[2] > above[0] && o[1] < above[3] && o[3] > above[1] }
        if (above[1] >= PANEL_TOP_MIN && free) return above
        val r = n.left - PANEL_GAP
        return floatArrayOf((r - width).coerceAtLeast(0f), (n.bottom - h).coerceAtLeast(PANEL_TOP_MIN), r, n.bottom)
    }

    /** Mřížka pro poznání změny (3 × 3 políčka přes oblast upozornění [PhoneArea.notice]) – beze změny se znovu nečte. */
    fun grid(area: PhoneArea): List<FloatArray> {
        val z = area.notice
        val w = z.right - z.left; val h = z.bottom - z.top
        return (0 until 3).flatMap { r -> (0 until 3).map { c ->
            val x = z.left + w * (0.118f + c * 0.294f); val y = z.top + h * (0.14f + r * 0.256f)
            floatArrayOf(x, y, x + w * 0.196f, y + h * 0.14f)
        } }
    }

    private fun letters(t: String) = t.count { it.isLetter() }
    private fun upperShare(t: String): Float = letters(t).let { n -> if (n == 0) 0f else t.count { it.isUpperCase() }.toFloat() / n }

    /** Název aplikace: 1–2 slova, aspoň 3 písmena, aspoň 70 % verzálek („CHATAPP“). */
    fun appName(t: String): Boolean {
        val w = t.trim().split(Regex("\\s+"))
        return w.size in 1..2 && letters(t) >= 3 && upperShare(t) >= 0.7f
    }

    /**
     * Název aplikace velkými počátečními písmeny („Vice City Real Estate“, hlášení WTU27MHS – nová aplikace ve hře: tmavé pole,
     * ikona vlevo, název tučně a pod ním „Installed“): 1–4 slova, každé s velkým písmenem, aspoň 3 písmena.
     */
    fun titleName(t: String): Boolean {
        val w = t.trim().split(Regex("\\s+"))
        return w.size in 1..4 && letters(t) >= 3 && w.all { it.firstOrNull()?.isUpperCase() == true } && upperShare(t) < 0.7f
    }

    /** Jednoslovný stav pod názvem aplikace („Installed“, „Updated“): velké písmeno a pak malá, aspoň 5 písmen. */
    fun status(t: String): Boolean {
        val s = t.trim().trimEnd('.', '!')
        return letters(s) >= 5 && letters(s) == s.length && s[0].isUpperCase() && s.drop(1).all { it.isLowerCase() }
    }

    /** Text upozornění: aspoň 2 slova, malá písmena (ne verzálky menu vpravo dole), nejvýš 80 znaků. */
    fun message(t: String): Boolean {
        val s = t.trim()
        return s.split(Regex("\\s+")).size >= 2 && letters(s) >= 5 && s.any { it.isLowerCase() } && upperShare(s) < 0.6f && s.length <= 80
    }

    /**
     * Upozornění z řádků OCR (pixely celého obrazu): řádek s názvem aplikace a hned pod ním (mezera do 1,2 řádku,
     * levý okraj do 1 řádku) text upozornění. Poloha = text upozornění (to se překrývá). null = žádné.
     * Řádky ovládání vpravo dole (verzálky u sloupce ikon, [CornerPrompts.looksLikePrompt]) se neberou – seznam
     * „HOOK FISH / LURE FISH / RESET CAST / GRIP“ při rybaření vypadal jako SMS (jméno, zpráva, příjemce) a jeho
     * „překlad“ se kreslil přes ovládání (dávka 38K7-5K4G, od 1.0.04).
     */
    fun read(all: List<MenuLine>, fullW: Int, fullH: Int, area: PhoneArea, corner: CornerArea?): Notice? {
        if (fullW <= 0 || fullH <= 0) return null
        val lines = all.filterNot { corner != null && CornerPrompts.looksLikePrompt(it, fullW, fullH, corner) }
        sms(lines, fullW, fullH, area, corner)?.let { return it }
        val sorted = lines.sortedBy { it.top }
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]; val b = sorted[i + 1]
            val lh = (a.bottom - a.top).coerceAtLeast(1)
            if (a.left < fullW * (area.notice.left + 0.02f)) continue
            if (!(appName(a.text) && message(b.text)) && !(titleName(a.text) && status(b.text))) continue
            if (b.top - a.bottom > lh * 1.2f || kotlin.math.abs(b.left - a.left) > lh * 1.0f) continue
            return Notice(a.text.trim(), b.text.trim(), b.left.toFloat() / fullW, b.top.toFloat() / fullH,
                b.right.toFloat() / fullW, b.bottom.toFloat() / fullH)
        }
        return null
    }
}

/** Jméno odesílatele / příjemce bez ikony před ním (čtečka ji čte jako „&“, „@“, „→“…), nebo null. */
private fun smsName(t: String): String? {
    val n = t.trim().trimStart { !it.isLetter() }.trim().trimEnd { !it.isLetterOrDigit() }
    if (n.length !in 2..24 || n.split(' ').size > 3 || !n[0].isUpperCase() || n.any { it in ".!?,:" }) return null
    return n
}

/** Zpráva přes víc řádků bez řádku příjemce: věty malými písmeny (ne verzálky ovládání), aspoň 5 slov, první řádek aspoň 2 slova. */
private fun longMessage(first: String, all: String): Boolean {
    val letters = all.count { it.isLetter() }
    val upper = all.count { it.isUpperCase() }
    return first.trim().split(Regex("\\s+")).size >= 2 && all.trim().split(Regex("\\s+")).size >= 5 &&
        letters >= 15 && all.any { it.isLowerCase() } && upper * 2 < letters
}

/**
 * Upozornění na SMS vpravo dole bez telefonu v ruce (dávka N6CU-NTGR #0003, majitel chce překládat i náhledy SMS):
 * šedá bublina – nahoře ikona a jméno odesílatele (vpravo ✓✓), pod tím text zprávy (1–3 řádky), pod bublinou řádek
 * „→ příjemce“ s ikonou. Pozná se podle jména a hned pod ním zprávy, s řádkem příjemce pod nimi (šipku čtečka čte
 * různě, proto stačí krátké jméno pod zprávou). Zpráva přes víc řádků se bere i bez příjemce (ve skupinové konverzaci
 * pod bublinou není). Odesílatel ani příjemce se nepřekládají; poloha = text zprávy.
 */
fun PhoneNotice.sms(lines: List<MenuLine>, fullW: Int, fullH: Int, area: PhoneArea, corner: CornerArea?): Notice? {
    // jediný znak = ikona přečtená jako písmeno (fotka kontaktu vedle jména jako „N“, hlášení WTU27MHS) – do zprávy nepatří
    val sorted = lines.filter { it.left >= fullW * area.smsLeft && it.top >= fullH * area.smsTop && it.text.trim().length > 1 &&
        !(corner != null && CornerPrompts.looksLikePrompt(it, fullW, fullH, corner)) }.sortedBy { it.top }
    for (i in 0 until sorted.size - 2) {
        val a = sorted[i]
        val sender = smsName(a.text) ?: continue
        val lh = (a.bottom - a.top).coerceAtLeast(1)
        val body = ArrayList<MenuLine>()
        var j = i + 1
        while (j < sorted.size) {
            val b = sorted[j]
            val prev = body.lastOrNull() ?: a
            // na řádku se jménem (fotka kontaktu vlevo, ikona vpravo) zpráva ještě nezačíná
            if (body.isEmpty() && (b.top + b.bottom) / 2f < a.bottom) { j++; continue }
            if (b.top - prev.bottom > lh * 1.2f || b.left > a.left + lh * 0.5f || a.left - b.left > lh * 3f) break
            if (body.isNotEmpty() && smsName(b.text) != null && b.text.trim().split(' ').size <= 2 && b.top - prev.bottom > lh * 0.4f) break
            body += b; j++
        }
        if (body.isEmpty() || body.none { l -> l.text.count { it.isLetter() } >= 2 }) continue
        // příjemce pod bublinou: krátké jméno, zarovnané vpravo (končí u pravého okraje bubliny)
        val to = sorted.getOrNull(j)
        val hasTo = to != null && smsName(to.text) != null && to.top - body.last().bottom <= lh * 2.5f &&
            to.right >= body.maxOf { it.right } - lh * 3
        val text = body.joinToString(" ") { it.text.trim() }
        // bez řádku příjemce jen delší zpráva přes víc řádků (hlášení 6H4J-W9BD: bublina ve skupinové konverzaci má jen
        // jméno a pět řádků zprávy, příjemce pod ní není – nepřeložila se); jméno a jedna věta nad sebou můžou být cokoli
        if (!hasTo && !(body.size >= 2 && longMessage(body.first().text, text))) continue
        return Notice(sender, text, body.minOf { it.left }.toFloat() / fullW, body.first().top.toFloat() / fullH,
            body.maxOf { it.right }.toFloat() / fullW, body.last().bottom.toFloat() / fullH, sms = true, lineH = lh.toFloat() / fullH)
    }
    return null
}

/** Upozornění v čase: ukáže se po dvou stejných čteních (useknuté čtení se nebere jako jiné), zmizí po 2 bez něj. */
class NoticeTracker {
    private var shown: Notice? = null
    private var pending: Notice? = null
    private var misses = 0

    val current: Notice? get() = shown

    data class Result(val notice: Notice?, val changed: Boolean)

    private fun same(a: Notice?, b: Notice?) = a != null && b != null &&
        (a.text == b.text || TextLogic.similar(a.text, b.text) || a.text.startsWith(b.text) || b.text.startsWith(a.text))

    fun update(read: Notice?): Result {
        if (read == null) {
            pending = null
            if (shown == null) return Result(null, false)
            if (++misses < 2) return Result(shown, false)
            shown = null; misses = 0
            return Result(null, true)
        }
        misses = 0
        if (same(shown, read)) {
            // delší (celé) čtení téhož textu nahradí useknuté
            val s = shown!!
            if (read.text.length > s.text.length) { shown = read; return Result(read, true) }
            return Result(s, false)
        }
        // upozornění na SMS hned (drží se jen pár sekund; má jasný tvar – jméno, zpráva, příjemce)
        if (read.sms && shown == null) { pending = null; shown = read; return Result(read, true) }
        if (!same(pending, read)) { pending = read; return Result(shown, false) }
        pending = null
        shown = read
        return Result(read, true)
    }

    fun reset() { shown = null; pending = null; misses = 0 }
}
