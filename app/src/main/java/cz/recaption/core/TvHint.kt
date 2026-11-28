package cz.recaption.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * „Tady je telefon“ pro aplikaci v TV LG (od aplikace v TV 1.6.10, služba `webos/obchod/sluzba`).
 *
 * Aplikace v TV hledá telefon sama: zkouší adresy své sítě na portu [TvSender.PORT]. Když je telefon v jiném
 * rozsahu adres (mesh, oddělené pásmo Wi‑Fi, TV kabelem do jiného routeru), nenajde ho. Proto telefon, dokud
 * k němu žádná TV není připojená, posílá každých pár sekund krátkou zprávu UDP na port [PORT]: na adresy TV, které
 * zná (minulá připojená TV, TV LG z nahrávání), a do své sítě (broadcast). Služba v TV zprávu přijme a aplikaci
 * v TV řekne adresu odesílatele – ta se pak připojí obvyklým spojením. Titulky dál chodí stejně jako dřív.
 *
 * Zpráva je jen „RECAPTION1 TELEFON <port>“ – bez adresy (TV vezme adresu odesílatele, nejde podvrhnout jinou
 * adresu, než ze které zpráva přišla) a bez čehokoli o hráči. Starší TV bez služby zprávu potichu zahodí.
 */
object TvHint {
    const val PORT = 8788
    const val PREFIX = "RECAPTION1 TELEFON "

    fun message(wsPort: Int): ByteArray = (PREFIX + wsPort).toByteArray(Charsets.US_ASCII)

    /** Zpráva od telefonu → port spojení, jinak null (čte i služba v TV stejným pravidlem, viz service.js). */
    fun parse(data: String): Int? {
        if (data.length > 40 || !data.startsWith(PREFIX)) return null
        val p = data.substring(PREFIX.length).toIntOrNull() ?: return null
        return p.takeIf { it in 1..65535 && data == PREFIX + it }
    }

    /** Adresy TV, které telefon zná (nastavuje App: minulá připojená TV a TV LG z nahrávání). */
    @Volatile var knownHosts: () -> Collection<String> = { emptyList() }

    /** Adresa TV, která se právě připojila (App si ji uloží pro příště). */
    @Volatile var onTvHost: ((String) -> Unit)? = null

    /** Kam poslat: známé TV v domácí síti, broadcast sítí tohoto zařízení a 255.255.255.255 (bez opakování). */
    fun targets(known: Collection<String>, broadcasts: Collection<String>): List<String> =
        (known.filter { PhoneLogin.isHomeAddress(it) } + broadcasts + "255.255.255.255").distinct()

    /** Broadcast adresy IPv4 všech zapnutých rozhraní (Wi‑Fi, kabel), jinak prázdné. */
    fun broadcasts(): List<String> = try {
        java.util.Collections.list(NetworkInterface.getNetworkInterfaces())
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses }
            .filter { it.address is Inet4Address && PhoneLogin.isHomeAddress(it.address.hostAddress ?: "") }
            .mapNotNull { it.broadcast?.hostAddress }
    } catch (_: Throwable) { emptyList() }

    /** Pošle zprávu na všechny cíle; chyby (bez sítě, zakázaný broadcast) se potichu přeskočí. */
    fun send(wsPort: Int) {
        val data = message(wsPort)
        val known = try { knownHosts() } catch (_: Throwable) { emptyList() }
        try {
            DatagramSocket().use { s ->
                s.broadcast = true
                for (t in targets(known, broadcasts())) {
                    try { s.send(DatagramPacket(data, data.size, InetAddress.getByName(t), PORT)) } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {}
    }
}
