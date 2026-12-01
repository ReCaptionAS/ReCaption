// Nastavení Android TV z iPhonu (1. 12. 2026, převzato od Slávy): iPhone v režimu „Android TV samostatně“ nastaví z telefonu
// totéž, co telefon s Androidem v režimu „Nastavuji TV“ (RemoteClient) – stejným protokolem core/RemoteSetup na stránku z TV
// (`/p/<klíč>`, op=stav / zmen / deepl, spárování PS5 op=kod, stav op=info). TV je hlavní: iPhone si stáhne její nastavení,
// ukáže ho a každou změnu pošle hned zpět jen jako rozdíl. Popis řádků (názvy, nabídky, výchozí hodnoty) je tady, ať Swift
// nemusí znát klíče Prefs; texty jsou společné s Androidem (I18n). Testy `NastaveniTvTest` (src/testy).
package cz.recaption.ios

import cz.recaption.core.GameOptions
import cz.recaption.core.GameProfiles
import cz.recaption.core.I18n
import cz.recaption.core.Lang
import cz.recaption.core.MiniJson
import cz.recaption.core.PhoneLogin
import cz.recaption.core.RemoteSetup
import cz.recaption.core.RemoteSync
import cz.recaption.core.ScreenLayout
import cz.recaption.core.SetupPage
import cz.recaption.core.SourceLang

/**
 * Jeden řádek obrazovky Nastavení TV. [moznosti] prázdné a [vybrano] 0/1 = přepínač, [vybrano] -1 = jen šedý text.
 * [skupina] = nadpis skupiny (už přeložený; prázdný = bez nadpisu).
 */
class RadekTv(val skupina: String, val klic: String, val nazev: String, val moznosti: List<String>, val vybrano: Int) {
    val prepinac: Boolean get() = moznosti.isEmpty() && vybrano >= 0
}

object NastaveniTvMost {
    // stejné hodnoty jako Prefs na Androidu (Prefs.TEXT_SIZES, OPACITIES, BAR_WIDTHS, HOLD_TIMES, MIN_SHOW_TIMES)
    val VELIKOSTI = listOf(12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 34, 36, 38, 40, 42, 44, 46, 48)
    val PRUHLEDNOSTI = listOf(0, 20, 40, 60, 80, 90, 100)
    val SIRKY = listOf(50, 60, 70, 84, 100)
    val DRZENI = listOf(0, 500, 1000, 2000)
    val NEJKRATSI = listOf(0, 500, 1000, 1500, 2000, 3000)
    val KVALITA = listOf("auto", "std", "high")
    val POLOHY = listOf(ScreenLayout.Position.OVER, ScreenLayout.Position.ABOVE_TEXT, ScreenLayout.Position.ABOVE, ScreenLayout.Position.TOP)

    /**
     * Odkud iPhone ví, kde TV je → "adresa|port|klíč|jméno TV" (jméno může být prázdné); null = cizí nebo neplatný.
     * Bere čtvereček z TV (adresa stránky `http://…/p/<klíč>`), odkaz `recaption://tv` (režim Nastavuji TV) i odkaz
     * `recaption://login` z tlačítka „Otevřít v aplikaci ReCaption“ na stránce z TV – všechny míří na tutéž stránku.
     * Jen adresy domácí sítě, ať cizí stránka nemůže poslat nastavení do internetu.
     */
    fun cil(odkaz: String): String? {
        val s = odkaz.trim()
        RemoteSetup.parseLink(s)?.let { return "${it.target.host}|${it.target.port}|${it.target.key}|${it.tvName}" }
        if (s.startsWith("recaption://login")) PhoneLogin.parseAppLink(s)?.let { return "${it.host}|${it.port}|${it.key}|" }
        if (!s.startsWith("http://")) return null
        val bezSchematu = s.removePrefix("http://")
        val hostPort = bezSchematu.substringBefore('/')
        val cesta = bezSchematu.substring(hostPort.length).substringBefore('?').substringBefore('#').trimEnd('/')
        val host = hostPort.substringBefore(':')
        val port = hostPort.substringAfter(':', "").toIntOrNull() ?: return null
        if (!cesta.startsWith("/p/")) return null
        val klic = cesta.removePrefix("/p/")
        if (!PhoneLogin.isHomeAddress(host) || port !in 1..65535 || !PhoneLogin.validKey(klic)) return null
        return "$host|$port|$klic|"
    }

    fun cesta(klic: String): String = PhoneLogin.path(klic)

    private fun telo(pole: Map<String, String>): String = PhoneLogin.form(pole + ("v" to RemoteSetup.VERSION.toString()))

    /** Celé nastavení TV. */
    fun teloStav(): String = telo(mapOf("op" to RemoteSetup.OP_SNAPSHOT))
    /** Změněné volby ([data] z [NastaveniTv.zvol]). */
    fun teloZmen(data: String): String = telo(mapOf("op" to RemoteSetup.OP_SET, "data" to data))
    /** Klíč DeepL (TV si ho ověří sama). */
    fun teloDeeplKlic(klic: String): String = telo(mapOf("op" to RemoteSetup.OP_DEEPL, "key" to klic.trim()))
    /** DeepL zapnout / vypnout (zapnout jde jen s klíčem v TV). */
    fun teloDeeplZapnout(zapnout: Boolean): String = telo(mapOf("op" to RemoteSetup.OP_DEEPL, "on" to if (zapnout) "1" else "0"))
    /** Stav účtu, spárování a DeepL v TV. */
    fun teloInfo(): String = telo(mapOf("op" to SetupPage.OP_INFO))
    /** Osmimístné číslo z PS5 → TV spáruje sama; null = číslo nemá 8 číslic. */
    fun teloKod(cislo: String): String? = SetupPage.pin(cislo)?.let { telo(mapOf("op" to SetupPage.OP_CODE, "pin" to cislo.filter { c -> c.isDigit() })) }

    /** Odpověď TV na změnu → "OK", "VERSION", "BAD", "REJECTED" nebo "UNREACHABLE" ([telo] null = spojení selhalo). */
    fun odpoved(stav: Int, telo: String?): String = RemoteSync.reply(stav, telo).name

    /** Snímek nastavení z TV → stav k úpravám; null = TV odpověděla něčím, co iPhone nezná (např. starší / novější verze). */
    fun nacti(snimek: String): NastaveniTv? {
        val s = RemoteSetup.parseSnapshot(snimek) ?: return null
        if (s.version > RemoteSetup.VERSION) return null
        return NastaveniTv(s)
    }

    /** Odpověď TV na `op=info` → "účet|spárování|PS5|deepl" (účet „-“ = žádný; spárování idle/busy/ok/fail). */
    fun info(telo: String): String? {
        val o = MiniJson.obj(telo) ?: return null
        val acc = if (o["acc"] == null) "-" else (o["acc"] as? String ?: "")
        return "${acc.replace("|", " ")}|${o["pair"] as? String ?: "idle"}|${(o["ps5"] as? String ?: "").replace("|", " ")}|${o["deepl"] == true}"
    }
}

/** Nastavení jedné TV v iPhonu (z [NastaveniTvMost.nacti]). Změny se drží tady a do TV jdou jako rozdíl ([zvol]). */
class NastaveniTv internal constructor(s: RemoteSetup.Snapshot) {
    val jmeno: String = RemoteSync.tvName("", s.tvName)
    var maKlicDeepl: Boolean = s.hasDeeplKey
    var deeplZapnuty: Boolean = s.deeplOn
    /** Povolené zobrazení titulků v TV: 1 ano, 0 ne, -1 neznámé (starší TV). */
    val pruh: Int = when (s.overlay) { true -> 1; false -> 0; null -> -1 }

    private val hodnoty = LinkedHashMap<String, Any?>(s.values)

    private fun str(k: String): String? = hodnoty[k] as? String
    private fun int(k: String, def: Int): Int = (hodnoty[k] as? Int) ?: (hodnoty[k] as? Long)?.toInt() ?: def
    private fun bool(k: String, def: Boolean): Boolean = hodnoty[k] as? Boolean ?: def

    private val jazyk: Lang get() = str("lang")?.let { Lang.of(it) } ?: Lang.ui(str("ui_lang"))?.takeIf { it.isTarget } ?: Lang.CS
    private val jazykAplikace: Lang get() = Lang.ui(str("ui_lang")) ?: str("lang")?.let { Lang.of(it) }?.takeIf { it.ui } ?: Lang.EN
    private val zdroj: SourceLang get() = SourceLang.effective(str("src_lang"), jazyk)
    private val hra: String get() = str("game") ?: GameOptions.UNIVERSAL
    private val rozlozeni: ScreenLayout get() = str("layout")?.let { ScreenLayout.parse(it) } ?: ScreenLayout().withPosition(ScreenLayout.Position.ABOVE_TEXT)
    private val stavPresHru: Int get() = int("stav_rezim", -1).let { if (it in 0..2) it else if (bool("stav_pres_hru", false)) 2 else 1 }

    private val sklad = object : GameOptions.Store {
        override fun contains(key: String) = hodnoty.containsKey(key) && hodnoty[key] != null
        override fun bool(key: String, def: Boolean) = this@NastaveniTv.bool(key, def)
        override fun int(key: String, def: Int) = this@NastaveniTv.int(key, def)
    }

    private fun volba(o: GameOptions.Option): Int = GameOptions.value(sklad, o, hra)

    /** Řádky obrazovky v jazyce aplikace [jazykKod] (stejné pořadí a texty jako Titulky a Nastavení na Androidu). */
    fun radky(jazykKod: String): List<RadekTv> {
        val l = Lang.ui(jazykKod) ?: Lang.EN
        fun t(k: String) = I18n.t(l, k)
        val vyp = t("off")
        fun cas(ms: Int, plus: Boolean): String {
            if (ms == 0) return vyp
            val oddelovac = if (l == Lang.EN || l.code == "hi") "." else ","
            val s = if (ms % 1000 == 0) "${ms / 1000}" else "${ms / 1000}$oddelovac${(ms % 1000) / 100}"
            return (if (plus) "+" else "") + "$s s"
        }
        val out = ArrayList<RadekTv>()
        fun volbaRadek(sk: String, id: String, nazev: String, moz: List<String>, vyb: Int) = out.add(RadekTv(sk, id, nazev, moz, vyb.coerceAtLeast(0)))
        fun prepinac(sk: String, id: String, nazev: String, zap: Boolean) = out.add(RadekTv(sk, id, nazev, emptyList(), if (zap) 1 else 0))

        // jazyky
        val sj = t("l_lang")
        volbaRadek(sj, "ui_lang", t("l_ui_lang"), Lang.uiLangs.map { it.label }, Lang.uiLangs.indexOf(jazykAplikace))
        volbaRadek(sj, "lang", t("l_lang"), Lang.targets.map { it.label }, Lang.targets.indexOf(jazyk))
        val zdroje = SourceLang.offered(jazyk)
        volbaRadek(sj, "src_lang", t("l_src_lang"), zdroje.map { it.label }, zdroje.indexOf(zdroj))

        // hra a co se v ní překládá navíc (každá hra zvlášť – GameOptions)
        val sh = t("t_game")
        val hry = GameProfiles.ALL
        val g = GameProfiles.of(hra)
        volbaRadek(sh, "game", t("gp_profile"), hry.map { if (it.id == GameOptions.UNIVERSAL) t("game_universal") else it.title }, hry.indexOfFirst { it.id == g.id })
        if (!GameOptions.hasOptions(g.id)) out.add(RadekTv(sh, "gp_only_subs", t("gp_only_subs"), emptyList(), -1))
        else {
            if (g.prompts) {
                prepinac(sh, "o:PROMPTS", t("gp_prompts"), volba(GameOptions.Option.PROMPTS) > 0)
                prepinac(sh, "o:OBJECTIVE", t("obj_row"), volba(GameOptions.Option.OBJECTIVE) > 0)
            }
            if (g.menuSpec != null) prepinac(sh, "o:MENU", t("gp_menu"), volba(GameOptions.Option.MENU) > 0)
            if (g.cornerSpec != null) {
                volbaRadek(sh, "o:CORNER", t("gp_corner"), listOf(vyp, t("gp_corner_above"), t("gp_corner_over")), volba(GameOptions.Option.CORNER))
                prepinac(sh, "o:WORLD", t("gp_world"), volba(GameOptions.Option.WORLD) > 0)
                prepinac(sh, "o:PHONE", t("gp_phone"), volba(GameOptions.Option.PHONE) > 0)
            }
        }

        // písmo
        val st = t("lk_text")
        val podleOriginalu = bool("match_size", false)
        prepinac(st, "match_size", t("l_size_auto"), podleOriginalu)
        if (!podleOriginalu) volbaRadek(st, "text_size", t("l_size"), NastaveniTvMost.VELIKOSTI.map { "$it" }, NastaveniTvMost.VELIKOSTI.indexOf(int("text_size", 14)).let { if (it < 0) 1 else it })
        volbaRadek(st, "text_color", t("l_color"), (0..3).map { t("color_$it") }, int("text_color", 0).coerceIn(0, 3))
        prepinac(st, "bold_text", t("l_bold"), bool("bold_text", false))
        val original = bool("show_original", false)
        prepinac(st, "show_original", t("l_original"), original)
        if (original) {
            val os = int("orig_sp", 0).let { v -> if (v <= 0) 0 else NastaveniTvMost.VELIKOSTI.minByOrNull { kotlin.math.abs(it - v) } ?: 0 }
            val vel = listOf(0) + NastaveniTvMost.VELIKOSTI
            volbaRadek(st, "orig_sp", t("l_orig_size"), vel.map { if (it == 0) t("orig_auto") else "$it" }, vel.indexOf(os))
        }

        // pruh s překladem
        val sp = t("lk_bar")
        val lay = rozlozeni
        val polohy = NastaveniTvMost.POLOHY.map { t("pos_" + it.name.lowercase()) }
        val vlastni = lay.position == ScreenLayout.Position.CUSTOM
        volbaRadek(sp, "poloha", t("l_pos"),
            if (vlastni) polohy + (t("pos_height") + " · " + kotlin.math.round(lay.barCenterY * 100).toInt() + " %") else polohy,
            if (vlastni) NastaveniTvMost.POLOHY.size else NastaveniTvMost.POLOHY.indexOf(lay.position))
        if (lay.position == ScreenLayout.Position.OVER) prepinac(sp, "cover_all", t("l_cover_all"), bool("cover_all", false))
        val sirka = kotlin.math.round(lay.barWidth * 100).toInt()
        volbaRadek(sp, "sirka", t("l_width"), NastaveniTvMost.SIRKY.map { "$it %" }, NastaveniTvMost.SIRKY.indexOf(NastaveniTvMost.SIRKY.minByOrNull { kotlin.math.abs(it - sirka) } ?: 84))
        volbaRadek(sp, "opacity", t("l_opacity"), NastaveniTvMost.PRUHLEDNOSTI.map { "$it %" }, NastaveniTvMost.PRUHLEDNOSTI.indexOf(int("opacity", 60)).let { if (it < 0) 3 else it })
        volbaRadek(sp, "bar_pad", t("l_pad"), (0..3).map { "$it" }, int("bar_pad", 1).coerceIn(0, 3))
        val drz = int("hold_ms", 1000).let { v -> NastaveniTvMost.DRZENI.minByOrNull { kotlin.math.abs(it - v) } ?: 1000 }
        volbaRadek(sp, "hold_ms", t("l_hold"), NastaveniTvMost.DRZENI.map { cas(it, true) }, NastaveniTvMost.DRZENI.indexOf(drz))
        val nej = int("min_show_ms", 1000).let { v -> NastaveniTvMost.NEJKRATSI.minByOrNull { kotlin.math.abs(it - v) } ?: 0 }
        volbaRadek(sp, "min_show_ms", t("l_min_show"), NastaveniTvMost.NEJKRATSI.map { cas(it, false) }, NastaveniTvMost.NEJKRATSI.indexOf(nej))

        // oblasti titulků a čtení
        val so = t("m_zones")
        prepinac(so, "auto_zone", t("z_auto"), bool("auto_zone", true))
        volbaRadek(so, "read_quality", t("s_quality"), NastaveniTvMost.KVALITA.map { t("q_$it") }, NastaveniTvMost.KVALITA.indexOf(str("read_quality") ?: "auto").coerceAtLeast(0))
        prepinac(so, "fast_read", t("fr_row"), bool("fast_read", true))
        prepinac(so, "jen_nove", t("nr_row"), bool("jen_nove", false))

        // zobrazení na Android TV (jako Android v režimu Nastavuji TV)
        volbaRadek(t("g_atv"), "stav_rezim", t("so_row"), listOf(vyp, t("so_dyn"), t("so_always")), stavPresHru)
        return out
    }

    /**
     * Hráč zvolil u řádku [klic] možnost [index] (u přepínače 1 = zapnout). Změna se hned započítá v iPhonu a vrátí se
     * zpráva pro TV (pole `data` k [NastaveniTvMost.teloZmen]); null = nic se nemění.
     */
    fun zvol(klic: String, index: Int): String? {
        val zmeny = LinkedHashMap<String, Any?>()
        val zap = index > 0
        when {
            klic == "ui_lang" -> Lang.uiLangs.getOrNull(index)?.let { zmeny["ui_lang"] = it.code }
            klic == "lang" -> Lang.targets.getOrNull(index)?.let { zmeny["lang"] = it.code }
            klic == "src_lang" -> SourceLang.offered(jazyk).getOrNull(index)?.let { zmeny["src_lang"] = it.code }
            // ručně zvolená hra = konec automatického výběru (jako Prefs.setGameId)
            klic == "game" -> GameProfiles.ALL.getOrNull(index)?.let { zmeny["game"] = it.id; zmeny["hra_auto"] = null }
            klic.startsWith("o:") -> {
                val o = GameOptions.Option.values().firstOrNull { it.name == klic.removePrefix("o:") } ?: return null
                if (!GameOptions.hasOptions(hra)) return null
                zmeny[GameOptions.key(o, hra)] = if (o == GameOptions.Option.CORNER) index.coerceIn(0, 2) else zap
            }
            klic in setOf("match_size", "bold_text", "show_original", "cover_all", "auto_zone", "fast_read", "jen_nove") -> zmeny[klic] = zap
            klic == "text_size" -> NastaveniTvMost.VELIKOSTI.getOrNull(index)?.let { zmeny["text_size"] = it }
            klic == "text_color" -> if (index in 0..3) zmeny["text_color"] = index
            klic == "orig_sp" -> (listOf(0) + NastaveniTvMost.VELIKOSTI).getOrNull(index)?.let { zmeny["orig_sp"] = it }
            klic == "poloha" -> NastaveniTvMost.POLOHY.getOrNull(index)?.let { zmeny["layout"] = rozlozeni.withPosition(it).serialize() }
            klic == "sirka" -> NastaveniTvMost.SIRKY.getOrNull(index)?.let { zmeny["layout"] = rozlozeni.withBarWidth(it / 100f).serialize() }
            klic == "opacity" -> NastaveniTvMost.PRUHLEDNOSTI.getOrNull(index)?.let { zmeny["opacity"] = it }
            klic == "bar_pad" -> if (index in 0..3) zmeny["bar_pad"] = index
            klic == "hold_ms" -> NastaveniTvMost.DRZENI.getOrNull(index)?.let { zmeny["hold_ms"] = it }
            klic == "min_show_ms" -> NastaveniTvMost.NEJKRATSI.getOrNull(index)?.let { zmeny["min_show_ms"] = it }
            klic == "read_quality" -> NastaveniTvMost.KVALITA.getOrNull(index)?.let { zmeny["read_quality"] = it }
            klic == "stav_rezim" -> if (index in 0..2) zmeny["stav_rezim"] = index
        }
        // jen skutečné změny (stejná hodnota nic neposílá)
        val skutecne = zmeny.filter { (k, v) -> hodnoty[k] != v || (v == null && hodnoty.containsKey(k)) }
        if (skutecne.isEmpty()) return null
        for ((k, v) in skutecne) if (v == null) hodnoty.remove(k) else hodnoty[k] = v
        return RemoteSetup.encode(skutecne)
    }

    /** Hodnota volby pro testy a záznam. */
    fun hodnota(klic: String): String = hodnoty[klic]?.toString() ?: ""
}
