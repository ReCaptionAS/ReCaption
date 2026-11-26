// Nahrání ReCaptionu do TV LG z iPhonu (vývojářský režim) – část bez sítě pro Swift (LgNahrani.swift): totéž rozhodování
// jako LgInstaller na Androidu (core/LgInstall: adresa, Passphrase, odpověď Key Serveru, verze, nikdy nesnižovat, události
// instalace, otisk klíče TV) a navíc to, co na Androidu dělá JSch: rozbor zašifrovaného klíče PEM (DEK-Info) a převod
// odemčeného klíče PKCS#1 (DER) do tvaru openssh-key-v1, který umí načíst knihovna SSH pro iPhone (Citadel).
// Výjimky Kotlinu do Swiftu nejdou – chyby jsou kódy LgError malými písmeny (texty lg_e_<kód> ze společných textů).
package cz.recaption.ios

import cz.recaption.core.LgError
import cz.recaption.core.LgException
import cz.recaption.core.LgInstall
import cz.recaption.core.LgPhase
import cz.recaption.core.MiniJson

/** Výsledek pro Swift: [ok] = [hodnota] platí, jinak [chyba] = kód LgError malými písmeny ([podrobnost] od TV, smí do záznamu). */
class LgVysledek(val ok: Boolean, val hodnota: String, val chyba: String, val podrobnost: String)

/**
 * Zašifrovaný klíč z Key Serveru TV: šifra z DEK-Info ([algoritmus] „AES-128-CBC“, „AES-192-CBC“, „AES-256-CBC“,
 * „DES-EDE3-CBC“), délka klíče šifry v bajtech, IV a zašifrovaná data (obojí base64). Klíč šifry = EVP_BytesToKey (MD5,
 * jedno kolo, sůl = prvních 8 bajtů IV) z Passphrase – to počítá Swift (CommonCrypto), v jádru MD5 ani AES nejsou.
 */
class LgPem(val algoritmus: String, val delkaKlice: Int, val ivBase64: String, val dataBase64: String)

object LgTv {
    val appId: String get() = LgInstall.APP_ID
    val appinfoCesta: String get() = LgInstall.APPINFO_PATH
    val docasnaSlozka: String get() = LgInstall.TEMP_DIR
    val klicPort: Int get() = LgInstall.KEY_PORT
    val sshPort: Int get() = LgInstall.SSH_PORT
    val sshUzivatel: String get() = LgInstall.SSH_USER
    val limitMs: Long get() = LgInstall.TIMEOUT_MS
    /** Balíček pro TV ke stažení (vydání latest přes Cloudflare, jako TvPackages na Androidu) a jeho verze. */
    val balicekAdresa: String get() = "https://recaption.pages.dev/d/latest/ReCaption-LG.ipk"
    val verzeAdresa: String get() = "https://recaption.pages.dev/d/latest/tv-verze.txt"
    /** Největší balíček, který se stáhne (jako TvUpdate na Androidu). */
    val balicekMax: Int get() = 4 * 1024 * 1024

    /** Kroky průběhu v pořadí (texty lg_p_<krok>). */
    fun kroky(): List<String> = LgPhase.values().map { it.name.lowercase() }

    private fun chyba(e: LgException) = LgVysledek(false, "", e.code.name.lowercase(), e.detail.orEmpty())
    private fun ok(h: String) = LgVysledek(true, h, "", "")

    /** IP adresa TV v domácí síti (LgInstall.address), jinak chyba „address“. */
    fun adresa(text: String): LgVysledek = try { ok(LgInstall.address(text)) } catch (e: LgException) { chyba(e) }

    /**
     * Podoby Passphrase k vyzkoušení (LgInstall.passphrase) oddělené „\n“; prázdné hodnota = Passphrase nezadaná
     * (použije se uložený klíč z minula), chyba „passphrase“ = neplatný tvar.
     */
    fun passphrase(text: String): LgVysledek = try { ok(LgInstall.passphrase(text).joinToString("\n")) } catch (e: LgException) { chyba(e) }

    /** Verze balíčku z tv-verze.txt („1.5.50“), jinak chyba „package“. */
    fun verzeBalicku(text: String): LgVysledek {
        val v = text.trim()
        return if (Regex("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}").matches(v)) ok(v) else LgVysledek(false, "", "package", "")
    }

    /** Odpověď Key Serveru (celá odpověď HTTP v base64) → text klíče PEM (LgInstall.keyFromHttp), jinak chyba „key_server“. */
    fun klicZOdpovedi(odpovedBase64: String): LgVysledek = try {
        val data = java.util.Base64.getDecoder().decode(odpovedBase64)
        ok(LgInstall.keyFromHttp(data).decodeToString())
    } catch (e: LgException) { chyba(e) } catch (e: IllegalArgumentException) { LgVysledek(false, "", "key_server", "") }

    /** Hlavičky a data zašifrovaného klíče RSA (PKCS#1 PEM s Proc-Type 4,ENCRYPTED); nezašifrovaný či neznámá šifra = null. */
    fun pem(text: String): LgPem? {
        val radky = text.replace("\r", "").split('\n').map { it.trim() }
        val zacatek = radky.indexOf("-----BEGIN RSA PRIVATE KEY-----")
        val konec = radky.indexOf("-----END RSA PRIVATE KEY-----")
        if (zacatek < 0 || konec <= zacatek) return null
        val uvnitr = radky.subList(zacatek + 1, konec)
        val hlavicky = uvnitr.takeWhile { it.contains(':') }
        if (hlavicky.none { it.replace(" ", "").equals("Proc-Type:4,ENCRYPTED", ignoreCase = true) }) return null
        val dek = hlavicky.firstOrNull { it.startsWith("DEK-Info:", ignoreCase = true) }?.substringAfter(':')?.trim() ?: return null
        val alg = dek.substringBefore(',').trim().uppercase()
        val ivHex = dek.substringAfter(',', "").trim()
        val (delka, blok) = when (alg) {
            "AES-128-CBC" -> 16 to 16
            "AES-192-CBC" -> 24 to 16
            "AES-256-CBC" -> 32 to 16
            "DES-EDE3-CBC" -> 24 to 8
            else -> return null
        }
        val iv = hex(ivHex) ?: return null
        if (iv.size != blok) return null
        val telo = uvnitr.drop(hlavicky.size).joinToString("")
        val data = try { java.util.Base64.getDecoder().decode(telo) } catch (e: IllegalArgumentException) { return null }
        if (data.isEmpty() || data.size % blok != 0 || data.size > 16384) return null
        return LgPem(alg, delka, java.util.Base64.getEncoder().encodeToString(iv), java.util.Base64.getEncoder().encodeToString(data))
    }

    private fun hex(s: String): ByteArray? {
        if (s.isEmpty() || s.length % 2 != 0) return null
        val out = ByteArray(s.length / 2)
        for (i in out.indices) {
            val h = s[2 * i].digitToIntOrNull(16) ?: return null
            val l = s[2 * i + 1].digitToIntOrNull(16) ?: return null
            out[i] = (h * 16 + l).toByte()
        }
        return out
    }

    /**
     * Odemčený klíč PKCS#1 (DER v base64: SEQUENCE verze 0, n, e, d, p, q, dp, dq, qinv) → nezašifrovaný klíč
     * „-----BEGIN OPENSSH PRIVATE KEY-----“ pro Citadel (Insecure.RSA.PrivateKey(sshRsa:)). null = data nejsou klíč RSA
     * (po odemčení špatnou Passphrase vyjde nesmysl – tak se špatná Passphrase pozná).
     */
    fun openssh(derBase64: String): String? {
        val der = try { java.util.Base64.getDecoder().decode(derBase64) } catch (e: IllegalArgumentException) { return null }
        val cisla = rsaDer(der) ?: return null
        val ver = cisla[0]
        if (ver.size != 1 || ver[0] != 0.toByte()) return null
        val n = cisla[1]; val e = cisla[2]; val d = cisla[3]; val p = cisla[4]; val q = cisla[5]; val iqmp = cisla[8]
        // klíč v tvaru OpenSSH: veřejná část (e, n), soukromá (kontrola, n, e, d, iqmp, p, q, komentář, výplň 1, 2, 3…)
        val verejny = Zapis().apply { text("ssh-rsa"); cislo(e); cislo(n) }.bajty()
        val soukromy = Zapis().apply {
            val kontrola = byteArrayOf(0x52, 0x43, 0x4c, 0x47) // pevná – klíč se nikam neukládá v tomto tvaru zašifrovaný
            surove(kontrola); surove(kontrola)
            text("ssh-rsa"); cislo(n); cislo(e); cislo(d); cislo(iqmp); cislo(p); cislo(q); text("recaption")
            var i = 1
            while (delka() % 8 != 0) { surove(byteArrayOf(i.toByte())); i++ }
        }.bajty()
        val vse = Zapis().apply {
            surove("openssh-key-v1".encodeToByteArray()); surove(byteArrayOf(0))
            text("none"); text("none"); retezec(ByteArray(0))
            u32(1); retezec(verejny); retezec(soukromy)
        }.bajty()
        val b64 = java.util.Base64.getEncoder().encodeToString(vse)
        return "-----BEGIN OPENSSH PRIVATE KEY-----\n" + b64.chunked(70).joinToString("\n") + "\n-----END OPENSSH PRIVATE KEY-----\n"
    }

    /** Rozbor DER PKCS#1: 9 celých čísel (verze, n, e, d, p, q, dp, dq, qinv) jako bajty INTEGER, nebo null. */
    internal fun rsaDer(der: ByteArray): List<ByteArray>? {
        var pos = 0
        fun delka(): Int? {
            if (pos >= der.size) return null
            val b = der[pos++].toInt() and 0xff
            if (b < 0x80) return b
            val pocet = b and 0x7f
            if (pocet == 0 || pocet > 3 || pos + pocet > der.size) return null
            var d = 0
            repeat(pocet) { d = (d shl 8) or (der[pos++].toInt() and 0xff) }
            return d
        }
        if (der.size < 16 || der[pos++] != 0x30.toByte()) return null
        val celkem = delka() ?: return null
        if (pos + celkem != der.size) return null
        val cisla = ArrayList<ByteArray>()
        repeat(9) {
            if (pos >= der.size || der[pos++] != 0x02.toByte()) return null
            val d = delka() ?: return null
            if (d == 0 || pos + d > der.size) return null
            val c = der.copyOfRange(pos, pos + d)
            pos += d
            if (c[0] < 0) return null // záporné číslo v klíči RSA není
            cisla.add(c)
        }
        if (pos != der.size) return null
        // n aspoň 512 bitů, e a d nenulové
        if (cisla[1].dropWhile { it == 0.toByte() }.size < 64 || cisla[2].all { it == 0.toByte() } || cisla[3].all { it == 0.toByte() }) return null
        return cisla
    }

    /** Zápis v pořadí bajtů SSH (uint32, string, mpint). */
    private class Zapis {
        private val b = ArrayList<Byte>()
        fun surove(x: ByteArray) { for (v in x) b.add(v) }
        fun u32(v: Int) { surove(byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())) }
        fun retezec(x: ByteArray) { u32(x.size); surove(x) }
        fun text(s: String) = retezec(s.encodeToByteArray())
        /** mpint: INTEGER z DER už má tvar dvojkového doplňku s nulou navíc, když je horní bit 1 – stačí ubrat nadbytečné nuly. */
        fun cislo(x: ByteArray) {
            var i = 0
            while (i < x.size - 1 && x[i] == 0.toByte() && x[i + 1] >= 0) i++
            val c = x.copyOfRange(i, x.size)
            if (c.size == 1 && c[0] == 0.toByte()) retezec(ByteArray(0)) else retezec(c)
        }
        fun delka() = b.size
        fun bajty() = b.toByteArray()
    }

    /** Verze ReCaptionu v TV z appinfo.json (LgInstall.installedVersion), jinak chyba (unknown_version / verify). */
    /**
     * Sedí balíček s verzí z tv-verze.txt? (jako TvUpdate.checkLg na Androidu) [control] = soubor control z control.tar.gz,
     * [appinfo] = usr/palm/applications/cz.recaption.tv/appinfo.json z data.tar.gz (rozbalí Swift). Jinak se nenahraje –
     * Cloudflare chvíli po vydání může podávat starší balíček a v TV by se verze snížila.
     */
    fun balicekSedi(control: String, appinfo: String, verze: String): Boolean {
        val radky = control.lines().map { it.trim() }
        if ("Package: ${LgInstall.APP_ID}" !in radky || "Version: $verze" !in radky) return false
        val o = MiniJson.obj(appinfo) ?: return false
        return o["id"] == LgInstall.APP_ID && o["version"] == verze
    }

    /** Cesta k appinfo.json v data.tar.gz balíčku. */
    val appinfoVBalicku: String get() = "usr/palm/applications/${LgInstall.APP_ID}/appinfo.json"

    fun nainstalovanaVerze(appinfo: String): LgVysledek = try { ok(LgInstall.installedVersion(appinfo)) } catch (e: LgException) { chyba(e) }

    /**
     * Co udělat (LgInstall.decide): [vTv] prázdné = ReCaption v TV není. Hodnota „INSTALL“ / „UPDATE“ / „LAUNCH“ /
     * „LAUNCH_NEWER“ (stejná nebo novější v TV = jen spustit, nikdy nesnižovat).
     */
    fun rozhodnout(vTv: String, balicek: String): LgVysledek = try {
        ok(LgInstall.decide(vTv.ifEmpty { null }, balicek).name)
    } catch (e: LgException) { chyba(e) }

    /** Příkaz instalace balíčku [cesta] v TV (jako LgInstaller.install → luna). Cesta jen námi vytvořená, nic od uživatele. */
    fun prikazInstalace(cesta: String): String? {
        if (!Regex("/media/developer/temp/recaption-[0-9A-Fa-f-]{36}\\.ipk").matches(cesta)) return null
        return "/usr/bin/luna-send-pub -i 'luna://com.webos.appInstallService/dev/install' " +
            "'{\"id\":\"${LgInstall.APP_ID}\",\"ipkUrl\":\"$cesta\",\"subscribe\":true}'"
    }

    /** Příkaz spuštění ReCaptionu v TV (jako LgInstaller.launch). */
    fun prikazSpusteni(): String =
        "/usr/bin/luna-send-pub -n 1 'luna://com.webos.applicationManager/launch' '{\"id\":\"${LgInstall.APP_ID}\"}'"

    /** Řádek z instalace (LgInstall.installEvent): hodnota „1“ hotovo, „0“ běží; chyba „install“ s důvodem od LG. */
    fun udalostInstalace(radek: String): LgVysledek = try {
        ok(if (LgInstall.installEvent(radek) == true) "1" else "0")
    } catch (e: LgException) { chyba(e) }

    /** Odpověď na spuštění: 1 spuštěno, -1 TV odmítla, 0 ještě nic (jako LgInstaller.launch). */
    fun spusteni(radek: String): Int = when (MiniJson.obj(radek)?.get("returnValue")) {
        true -> 1
        false -> -1
        else -> 0
    }

    /** Otisk klíče TV: [ulozeny] prázdný = první spojení (zapamatuje se), jiný = odmítnout (LgInstall.hostKeyOk). */
    fun otiskOk(ulozeny: String, videny: String): Boolean = LgInstall.hostKeyOk(ulozeny.ifEmpty { null }, videny)
}
