package cz.recaption.core

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.Base64

/*
 * Nahrání do TV LG – čisté kousky spojení bez Androidu a bez knihovny SSH: co se posílá (požadavek na
 * Key Server, příkazy luna-send-pub), jak se čte odpověď, otisk klíče TV, předpona uložených údajů
 * a převod chyby na kód. Spojení samo dělá cz.recaption.LgInstaller.
 */
object LgWire {
    /** Jméno identity v knihovně SSH a úložiště známých klíčů TV. */
    const val IDENTITY = "recaption-lg"
    const val HOST_STORE_ID = "ReCaption LG"

    const val INSTALL_URI = "luna://com.webos.appInstallService/dev/install"
    const val LAUNCH_URI = "luna://com.webos.applicationManager/launch"
    const val LUNA = "/usr/bin/luna-send-pub"

    /** Nejvyšší velikosti čtení (bajty / znaky). */
    const val KEY_MAX = 24_576
    const val APPINFO_MAX = 16_384
    const val SESSION_MAX = 1024
    const val LUNA_MAX = 65_536
    const val BLOCK = 4096

    /** Předpona klíčů jedné TV v nastavení: 24 hex znaků SHA-256 z textu adresy. */
    fun prefix(ip: String): String = LgIpk.sha256(ip.toByteArray(Charsets.UTF_8)).take(24)

    /** Otisk klíče TV ve tvaru OpenSSH: „SHA256:“ + Base64 bez „=“. */
    fun fingerprint(blob: ByteArray): String =
        "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(blob))

    fun keyRequest(ip: String): ByteArray =
        "GET /webos_rsa HTTP/1.0\r\nHost: $ip:${LgInstall.KEY_PORT}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII)

    /** Příkaz pro TV: odběr (`-i`, běží, dokud je otevřený vstup) nebo jedna odpověď (`-n 1`). */
    fun luna(uri: String, json: String, subscribe: Boolean): String =
        "$LUNA ${if (subscribe) "-i" else "-n 1"} '$uri' '$json'"

    fun tempPath(uuid: String) = "${LgInstall.TEMP_DIR}/recaption-$uuid.ipk"

    fun installPayload(path: String) = "{\"id\":\"${LgInstall.APP_ID}\",\"ipkUrl\":\"$path\",\"subscribe\":true}"

    fun launchPayload() = "{\"id\":\"${LgInstall.APP_ID}\"}"

    /** Odpověď na spuštění: true = spuštěno, false = nespuštěno, null = čekat na další řádek. */
    fun launchAnswer(line: String): Boolean? = when (MiniJson.obj(line)?.get("returnValue")) {
        true -> true
        false -> false
        else -> null
    }

    /** Smazat dočasný balíček? Ne, když TV instalaci dostala a hotovo nepotvrdila (může ho ještě číst). */
    fun removeTemp(requested: Boolean, confirmed: Boolean) = !requested || confirmed

    /** Kód chyby podle toho, co se právě dělalo. */
    fun failure(cancelled: Boolean, e: Throwable, phase: LgPhase, late: Boolean): LgException = when {
        cancelled -> LgException(LgError.CANCELLED)
        e is LgException -> e
        e is SocketTimeoutException || late -> LgException(LgError.TIMEOUT)
        else -> LgException(when (phase) {
            LgPhase.PACKAGE -> LgError.PACKAGE
            LgPhase.KEY -> LgError.KEY_SERVER
            LgPhase.CONNECT -> LgError.SSH
            LgPhase.CHECK -> LgError.VERIFY
            LgPhase.UPLOAD -> LgError.TRANSFER
            LgPhase.INSTALL -> LgError.INSTALL
            LgPhase.VERIFY, LgPhase.LAUNCH -> LgError.VERIFY
        })
    }

    /** Přečte proud do konce po blocích; [before] před každým blokem, víc než [max] bajtů = [tooBig]. */
    fun readCapped(input: InputStream, max: Int, before: () -> Unit, tooBig: () -> Exception): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(BLOCK)
        while (true) {
            before()
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > max) { buf.fill(0); throw tooBig() }
            out.write(buf, 0, n)
        }
        buf.fill(0)
        return out.toByteArray()
    }

    /**
     * Výstup luna-send-pub po znacích: řádky dělené `\n`, řádek s textem dostane [judge] beze změny
     * (true = hotovo); řádek jen z bílých znaků se přeskočí. Víc než [LUNA_MAX] znaků = chyba instalace.
     */
    class Lines(private val judge: (String) -> Boolean) {
        private val line = StringBuilder()
        private var total = 0

        /** true = hotovo. */
        fun feed(ch: Char): Boolean {
            if (++total > LUNA_MAX) throw LgException(LgError.INSTALL)
            if (ch != '\n') { line.append(ch); return false }
            return take()
        }

        /** Proud skončil: rozhodne ještě nedokončený řádek, jinak chyba. */
        fun finish() { if (!take()) throw LgException(LgError.INSTALL) }

        private fun take(): Boolean {
            val text = line.toString()   // posuzuje se přesně, jak přišel (i s CR a mezerami)
            line.setLength(0)
            return text.isNotBlank() && judge(text)
        }
    }
}
