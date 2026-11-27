package cz.recaption.pc

import cz.recaption.core.ReportUpload
import cz.recaption.core.TvSender
import cz.recaption.core.UsageCount
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Anonymní počítadlo uživatelů jako `UsagePing` v aplikaci pro Android (nejde vypnout): náhodné id, verze, typ (pc / mac)
 * a pár nepovinných polí (`core/UsageCount.kt`). Během překladu nejvýš 1× za 10 min, otevření aplikace nejvýš 1× za 6 h.
 * Adresa serveru z `pomoc/hlaseni.json` (stejná schránka jako hlášení). Chyby se tiše zahodí.
 */
internal object PingPc {
    private val typ = if (Os.mac) UsageCount.TYPE_MAC else UsageCount.TYPE_PC

    private fun id(nast: Nastaveni): String {
        nast.pingId.takeIf { UsageCount.validId(it) }?.let { return it }
        val r = java.security.SecureRandom()
        return UsageCount.newId { r.nextInt(it) }.also { nast.pingId = it }
    }

    /** Typ TV podle posledního ohlášení aplikace v TV (webOS = LG, Tizen = Samsung). */
    private fun tv(): String? = when (TvSender.lastSeen?.announce?.platform) {
        "webos" -> UsageCount.TARGET_LG
        "tizen" -> UsageCount.TARGET_SAMSUNG
        cz.recaption.core.TvAnnounce.RECAPTION_DISPLAY -> UsageCount.TARGET_ATV
        else -> null
    }

    /** Volat každou sekundu z okna (levné – jen porovná čas); [prekladBezi] = běží čtení (ne ukázka). */
    fun tik(nast: Nastaveni, prekladBezi: Boolean, deepl: Boolean) {
        val ted = System.currentTimeMillis()
        if (prekladBezi && UsageCount.due(nast.pingPosledni, ted)) {
            nast.pingPosledni = ted
            posli(nast, otevreni = false, deepl = deepl)
        } else if (UsageCount.openDue(nast.pingOtevreni, ted)) {
            nast.pingOtevreni = ted
            posli(nast, otevreni = true, deepl = deepl)
        }
    }

    private fun posli(nast: Nastaveni, otevreni: Boolean, deepl: Boolean) {
        val telo = runCatching {
            UsageCount.body(id(nast), VerzePc.KOD, typ, tvTarget = tv(), deeplActive = deepl,
                lang = nast.jazyk.takeIf { Regex("[a-z]{2}").matches(it) }, hasGame = nast.hra != "all", open = otevreni)
        }.getOrNull() ?: return
        thread(isDaemon = true, name = "pc-ping") {
            runCatching {
                val cfg = ReportUpload.config(stahni(ReportUpload.CONFIG_URL)) ?: return@thread
                val c = URL(UsageCount.url(cfg.url)).openConnection() as HttpURLConnection
                try {
                    c.requestMethod = "POST"; c.doOutput = true
                    c.connectTimeout = UsageCount.TIMEOUT_MS; c.readTimeout = UsageCount.TIMEOUT_MS
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(telo.toByteArray(Charsets.UTF_8)) }
                    c.responseCode
                } finally { c.disconnect() }
            }
        }
    }

    private fun stahni(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 8000
            if (c.responseCode != 200) null else c.inputStream.use { String(it.readNBytes(ReportUpload.MAX_ANSWER), Charsets.UTF_8) }
        } finally { c.disconnect() }
    }.getOrNull()
}
