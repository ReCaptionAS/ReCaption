// Kamera a příprava TV LG z iPhonu – část bez sítě pro Swift (Kamera.swift, LgHledani.swift, LgRezim.swift):
// čtení textu z obrazovky TV / PS5 (core/LgScan, core/Ps5CodeScan s hlasováním přes víc snímků jako na Androidu),
// kroky přípravy TV LG (core/LgSetup), stav vývojářského režimu Samsung z REST API (core/SamsungSetup),
// zbývající doba vývojářského režimu LG a jeho prodloužení (core/LgDevTime) a porovnání verzí aplikace v TV.
package cz.recaption.ios

import cz.recaption.core.HelpLinks
import cz.recaption.core.LgDevTime
import cz.recaption.core.LgInstall
import cz.recaption.core.LgScanVote
import cz.recaption.core.LgSetup
import cz.recaption.core.LgScan
import cz.recaption.core.Ps5CodeScan
import cz.recaption.core.Ps5CodeVote
import cz.recaption.core.SamsungSetup

/** Co kamera zatím jistě přečetla z obrazovky Developer Mode (prázdné = ještě ne). */
class LgCteniVysledek(val ip: String, val passphrase: String, val opraveno: Boolean, val nejiste: Boolean)

/** Hlasování přes víc snímků kamery – údaj platí po dvou stejných čteních (LgScanVote / Ps5CodeVote). */
class KameraHlasovani {
    private val lg = LgScanVote()
    private val kod = Ps5CodeVote()
    private val ip = Ps5CodeVote()

    /** Řádky textu z jednoho snímku → co je u TV LG zatím jisté. */
    fun lg(radky: List<String>): LgCteniVysledek {
        lg.add(LgScan.parse(radky))
        val r = lg.current()
        return LgCteniVysledek(r.ip.orEmpty(), r.pass.orEmpty(), r.passFixed, r.passUnsure)
    }

    /** Osmimístné číslo z obrazovky PS5, až je jisté; jinak prázdné. */
    fun kodPs5(radky: List<String>): String = kod.add(Ps5CodeScan.parse(radky)).orEmpty()

    /** Adresa PS5 z obrazovky Stav připojení, až je jistá; jinak prázdné. */
    fun ipPs5(radky: List<String>): String = ip.add(Ps5CodeScan.ip(radky)).orEmpty()

    fun vymazat() { lg.clear(); kod.clear(); ip.clear() }
}

/** Samsung z odpovědi `/api/v2/`: [nazev] model či jméno, [stavKlic] text stavu vývojářského režimu (prázdné = nic). */
class SamsungTv(val nazev: String, val stavKlic: String, val pripraveno: Boolean)

object LgPomoc {
    val webosPort: Int get() = LgSetup.WEBOS_PORT
    val webosSslPort: Int get() = LgSetup.WEBOS_SSL_PORT
    val sshPort: Int get() = LgSetup.SSH_PORT
    val klicPort: Int get() = LgSetup.KEY_PORT
    val samsungApiPort: Int get() = SamsungSetup.API_PORT
    val samsungSdbPort: Int get() = SamsungSetup.SDB_PORT
    /** Návod k účtu vývojáře LG (stránka pomoci, jako u kroku vývojářského režimu na Androidu). */
    val uctLg: String get() = HelpLinks.LG_ACCOUNT

    /**
     * Krok přípravy TV LG, který je na řadě (LgSetup.step, malými písmeny: find_tv, dev_mode, key_server, passphrase, ready)
     * – texty lg_next_<krok>; kroky seznamu jsou hotové, když jsou v pořadí před ním.
     */
    fun krok(tvNalezena: Boolean, devMode: Boolean, keyServer: Boolean, sparovano: Boolean, passphrase: String): String =
        LgSetup.step(LgSetup.Probe(tvNalezena, devMode, keyServer, sparovano, LgSetup.passphraseLooksOk(passphrase))).name.lowercase()

    /** Pořadí kroků přípravy (pro odškrtnutí: krok je hotový, když je před krokem na řadě). */
    fun kroky(): List<String> = LgSetup.Step.values().map { it.name.lowercase() }

    fun passphraseOk(s: String): Boolean = LgSetup.passphraseLooksOk(s)

    /** Odpověď HTTP z `:8001/api/v2/` → TV Samsung, jinak null (není to TV Samsung). iPhone není Host PC (Apps2Samsung je jen Android). */
    fun samsung(odpoved: String, sdbOtevreny: Boolean): SamsungTv? {
        val info = SamsungSetup.parseApi(odpoved) ?: return null
        val stav = SamsungSetup.devState(info, sdbOtevreny, null)
        return SamsungTv(info.model ?: info.name ?: "Samsung", SamsungSetup.devStateKey(stav).orEmpty(), stav == SamsungSetup.DevState.READY)
    }

    fun samsungDotaz(ip: String): String = SamsungSetup.apiRequest(ip)

    /** Porovnání verzí aplikace v TV („1.5.44“): záporné = [a] starší. Neplatná verze = 0. */
    fun porovnat(a: String, b: String): Int = try { LgInstall.compare(a, b) } catch (e: Exception) { 0 }

    // vývojářský režim TV LG – klíč relace a služba LG (jako LgDevMode na Androidu)

    val cestaRelace: String get() = LgInstall.SESSION_PATH
    val adresaKontroly: String get() = LgInstall.CHECK_URL
    val adresaProdlouzeni: String get() = LgInstall.RESET_URL

    /** Klíč relace ze souboru v TV, jinak prázdné. */
    fun klicRelace(text: String): String = LgInstall.sessionToken(text).orEmpty()

    /** Odpověď kontroly → zbývající sekundy, -1 = nesrozumitelná / neúspěch. */
    fun zbyva(odpoved: String, ted: Long): Long = try { LgDevTime.parse(odpoved, ted).seconds } catch (e: Exception) { -1 }

    /** Zbývající sekundy z uloženého zjištění ([sekund] v čase [zjisteno]); -1 = nic čerstvého (starší než den). */
    fun zbyvaTed(sekund: Long, zjisteno: Long, ted: Long): Long {
        if (sekund < 0 || zjisteno <= 0) return -1
        val t = LgDevTime(sekund, zjisteno)
        return if (t.fresh(ted)) t.remaining(ted) else -1
    }

    fun brzyVyprsi(zbyva: Long): Boolean = zbyva in 0 until LgDevTime.WARN_SECONDS

    fun zjistit(posledniPokus: Long, ted: Long, rucne: Boolean): Boolean = LgDevTime.shouldRefresh(posledniPokus, ted, rucne)

    fun prodlouzit(posledniPokus: Long, ted: Long, sekund: Long, zjisteno: Long): Boolean {
        val known = if (sekund >= 0 && zjisteno > 0) LgDevTime(sekund, zjisteno) else null
        return LgDevTime.shouldRenew(posledniPokus, ted, known)
    }

    /** Čas „posledního pokusu“ po neúspěšném prodloužení – další pokus za 3 h. */
    fun neuspesnyPokus(ted: Long): Long = LgDevTime.failedTry(ted)

    fun prodlouzeno(odpoved: String): Boolean = try { LgDevTime.renewed(odpoved); true } catch (e: Exception) { false }
}
