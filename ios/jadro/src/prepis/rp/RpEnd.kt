// Vlastní kód ReCaptionu. Postup protokolu odpovídá otevřenému projektu chiaki-ng.
package cz.recaption.core.rp

/** Důvod ukončení relace. Čísla = dnešní čísla důvodů (Ps5.kt porovnává 4 a 11); názvy jsou naše (díl 5, § 9). */
enum class RpQuitReason(val code: Int, val text: String) {
    INTERNAL(0, "vnitřní chyba"),
    STOPPED(1, "ukončeno aplikací"),
    REQUEST_FAILED(2, "žádost o relaci selhala"),
    REQUEST_REFUSED(3, "konzole odmítla spojení"),
    IN_USE(4, "Remote Play používá jiné zařízení"),
    CONSOLE_CRASH(5, "Remote Play na konzoli spadlo"),
    VERSION(6, "nesouhlasí verze Remote Play"),
    CTRL_FAILED(7, "chyba řídicího kanálu"),
    CTRL_NOT_CONNECTED(8, "řídicí kanál se nepřipojil"),
    CTRL_REFUSED(9, "řídicí kanál odmítnut"),
    STREAM_FAILED(10, "chyba proudu"),
    REMOTE_DISCONNECTED(11, "konzole spojení ukončila"),
    REMOTE_SHUTDOWN(12, "konzole vypnula Remote Play"),
    PSN_REGIST(13, "registrace přes PSN selhala");
    val isError: Boolean get() = this != STOPPED && this != REMOTE_SHUTDOWN
    override fun toString() = text
    companion object { fun of(code: Int): RpQuitReason = values().firstOrNull { it.code == code } ?: INTERNAL }
}

/** Kde a proč relace skončila (jemnější než důvod; z ní se důvod počítá – díl 5 § 9). Používají ji i díly 2 a 3. */
enum class RpCause {
    STOPPED, INTERNAL,
    REQUEST_REFUSED_TCP, REQUEST_CONNECT, REQUEST_SEND, REQUEST_NO_RESPONSE, REQUEST_BAD_RESPONSE,
    REQUEST_REJECTED,          // odpověď bez úspěchu; důvod podle RpEnd.appReason a RpEnd.serverVersion (§ 9)
    CTRL_CONNECT,              // řídicí kanál se nepřipojil (8)
    CTRL_LOST,                 // řídicí kanál selhal po odpovědi 200 (7)
    TAKION_HANDSHAKE, TAKION_BANG, TAKION_STREAMINFO, TAKION_RECEIVE,
    REMOTE_DISCONNECT,         // DISCONNECT od konzole (text v RpEnd.text)
}

class RpEnd(
    val cause: RpCause,
    /** Text od konzole (jen REMOTE_DISCONNECT), jinak null. */
    val text: String? = null,
    /** RP-Application-Reason ze žádosti o relaci (např. 0x80108b10), jinak null. */
    val appReason: Long? = null,
    /** Hodnota hlavičky RP-Version z odpovědi na žádost o relaci, jinak null. */
    val serverVersion: String? = null,
    /** Náš popis pro záznam (bez klíčů a PINu). */
    val detail: String = "",
) {
    val reason: RpQuitReason get() = RpEnds.reason(cause, appReason, serverVersion, text)
    fun rpCauseName(): String = cause.name
    override fun toString(): String = "RpEnd(${reason.code} $cause${appReason?.let { " 0x%08x".format(it) } ?: ""}" +
        "${text?.let { " „$it“" } ?: ""}${if (detail.isNotEmpty()) " – $detail" else ""})"
}

object RpEnds {
    const val SERVER_SHUTDOWN = "Server shutting down"

    /** Tabulka díl 5 § 9: příčina (+ kód konzole, verze, text) → důvod 0–13. */
    fun reason(cause: RpCause, appReason: Long?, serverVersion: String?, text: String?): RpQuitReason = when (cause) {
        RpCause.STOPPED -> RpQuitReason.STOPPED
        RpCause.INTERNAL -> RpQuitReason.INTERNAL
        RpCause.REQUEST_REFUSED_TCP -> RpQuitReason.REQUEST_REFUSED
        RpCause.REQUEST_CONNECT, RpCause.REQUEST_SEND, RpCause.REQUEST_NO_RESPONSE,
        RpCause.REQUEST_BAD_RESPONSE -> RpQuitReason.REQUEST_FAILED
        RpCause.REQUEST_REJECTED -> when {
            appReason == 0x80108b10L -> RpQuitReason.IN_USE
            appReason == 0x80108b15L -> RpQuitReason.CONSOLE_CRASH
            appReason == 0x80108b11L -> RpQuitReason.VERSION
            appReason == 0x80108bffL && serverVersion != null && serverVersion != "1.0" -> RpQuitReason.VERSION
            else -> RpQuitReason.REQUEST_FAILED
        }
        RpCause.CTRL_CONNECT -> RpQuitReason.CTRL_NOT_CONNECTED
        RpCause.CTRL_LOST -> RpQuitReason.CTRL_FAILED
        RpCause.TAKION_HANDSHAKE, RpCause.TAKION_BANG, RpCause.TAKION_STREAMINFO,
        RpCause.TAKION_RECEIVE -> RpQuitReason.STREAM_FAILED
        RpCause.REMOTE_DISCONNECT ->
            if (text == SERVER_SHUTDOWN) RpQuitReason.REMOTE_SHUTDOWN else RpQuitReason.REMOTE_DISCONNECTED
    }
}

/** Chyba kroků dílu 2; číslo důvodu z ní spočítá RpEnds.reason (díl 5, § 9).
 *  Pole se jmenuje rpCause (ne cause jako ve specifikaci), protože `cause` už má každá výjimka. */
class RpStartError(val rpCause: RpCause, val appReason: Long? = null, val serverVersion: String? = null,
                   val detail: String = "") : Exception(detail) {
    fun toEnd(): RpEnd = RpEnd(rpCause, null, appReason, serverVersion, detail)
}
