// Vlastní spojení s PS5 pro iPhone (náhrada knihovny chiaki-ng): stroj relace a spárování z core/rp (RpMachine,
// RpPairMachine, šifrování RpSoftCrypto) a tady jen převod bajtů na NSData pro Swift a náhoda od systému.
// Síť dělá Swift (ios/ReCaption/RpSpojeni.swift) přes RpSitIos; všechno se volá z jedné fronty.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
package cz.recaption.ios

import cz.recaption.core.Ps5
import cz.recaption.core.rp.PairError
import cz.recaption.core.rp.Ps5Registered
import cz.recaption.core.rp.RpBytes
import cz.recaption.core.rp.RpEnd
import cz.recaption.core.rp.RpIo
import cz.recaption.core.rp.RpMachine
import cz.recaption.core.rp.RpPairMachine
import cz.recaption.core.rp.RpResolution
import cz.recaption.core.rp.RpSoftCrypto
import cz.recaption.core.rp.RpVideoProfile
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault
import platform.posix.memcpy

internal fun ByteArray.naData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

internal fun NSData.naBajty(): ByteArray {
    val n = length.toInt()
    val b = ByteArray(n)
    if (n > 0) b.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return b
}

/** Kryptograficky bezpečná náhoda od systému. */
internal fun nahodaSystemu(n: Int): ByteArray {
    val b = ByteArray(n)
    if (n == 0) return b
    val r = b.usePinned { SecRandomCopyBytes(kSecRandomDefault, n.convert(), it.addressOf(0)) }
    check(r == 0) { "SecRandomCopyBytes $r" }
    return b
}

/** Síť pro relaci a spárování – implementuje Swift (RpSit). Výsledky vrací přes metody RpRelaceIos / RpParovaniIos. */
interface RpSitIos {
    fun tcpOtevrit(id: Int, port: Int)
    fun tcpPoslat(id: Int, data: NSData)
    fun tcpZavrit(id: Int)
    fun udpOtevrit(port: Int): Boolean
    fun udpPoslat(data: NSData): Boolean
    fun udpZavrit()
}

private class IoMost(private val sit: RpSitIos) : RpIo {
    override fun tcpOpen(id: Int, port: Int) = sit.tcpOtevrit(id, port)
    override fun tcpSend(id: Int, data: ByteArray) = sit.tcpPoslat(id, data.naData())
    override fun tcpClose(id: Int) = sit.tcpZavrit(id)
    override fun udpOpen(port: Int): Boolean = sit.udpOtevrit(port)
    override fun udpSend(data: ByteArray): Boolean = sit.udpPoslat(data.naData())
    override fun udpClose() = sit.udpZavrit()
}

/** Události relace pro Swift (Ps5Connection). */
interface RpRelacePosluchac {
    fun pripojeno()
    fun zadostOKod(spatny: Boolean)
    /** Snímek H.264 s počátečními kódy; false = dekodér ho nepřijal. */
    fun snimek(data: NSData, ztraceno: Int, obnoveno: Boolean): Boolean
    /**
     * Konec (přesně jednou). [duvod] = text konzole nebo popis důvodu, [odmitnuti] = Ps5.Refusal (ACCOUNT, IN_USE…)
     * když konzole spojení odmítla dřív, než se připojilo, jinak "", [jineZarizeni] = Remote Play převzalo jiné zařízení.
     */
    fun konec(duvod: String, odmitnuti: String, jineZarizeni: Boolean, kod: Int)
    /** Řádek záznamu (bez klíčů a PINu); [milnik] = důležitý (do hlášení). */
    fun zaznam(radek: String, milnik: Boolean)
}

/**
 * Jedna relace s PS5 (RpMachine). [rozliseni]: 1 = 360p, 2 = 540p, 3 = 720p, 4 = 1080p; [fps] 30 nebo 60.
 * Všechny metody volat z fronty sítě (RpSit.fronta).
 */
class RpRelaceIos(
    ip: String, registKey: NSData, morning: NSData, rozliseni: Int, fps: Int,
    sit: RpSitIos, private val posluchac: RpRelacePosluchac,
) {
    private var pripojeno = false
    private val m: RpMachine

    init {
        val res = when (rozliseni) { 1 -> RpResolution.P360; 2 -> RpResolution.P540; 4 -> RpResolution.P1080; else -> RpResolution.P720 }
        val l = object : RpMachine.Listener {
            override fun onConnected() { pripojeno = true; posluchac.pripojeno() }
            override fun onLoginPinRequest(incorrect: Boolean) = posluchac.zadostOKod(incorrect)
            override fun onVideoFrame(frame: ByteArray, framesLost: Int, recovered: Boolean): Boolean =
                posluchac.snimek(frame.naData(), framesLost, recovered)
            override fun onEnd(end: RpEnd) {
                val duvod = end.text?.takeIf { it.isNotBlank() } ?: end.reason.text
                val odm = if (pripojeno) "" else (Ps5.refusalOf(end)?.name ?: "")
                posluchac.konec(duvod, odm, Ps5.otherDevice(end.reason.code, end.text), end.reason.code)
            }
        }
        m = RpMachine(registKey.naBajty(), morning.naBajty(), ip, RpVideoProfile.preset(res, if (fps == 60) 60 else 30),
            RpSoftCrypto(::nahodaSystemu), IoMost(sit), l,
            log = { posluchac.zaznam(it, false) }, milestone = { posluchac.zaznam(it, true) },
            // odolnost na Wi-Fi jako PC 0.4: klíčový snímek při rozpadu obrazu, strop hlášené ztráty 5 %,
            // verze protokolu podle konzole, prvních 20 s po prvním snímku nulová hlášená ztráta
            idrPriZtrate = true, stropZtrat = 0.05, jinaVerze = true, bezZtratNaStartuMs = 20_000)
    }

    fun start() = m.start()
    fun stop() = m.stop()
    fun kod(pin: String) = m.setLoginPin(pin)
    fun klicovySnimek(): Boolean = m.requestIdr()
    val skoncila: Boolean get() = m.state == cz.recaption.core.rp.RpMachineState.ENDED

    fun tcpPripojeno(id: Int) = m.onTcpConnected(id)
    fun tcpData(id: Int, data: NSData) = m.onTcpData(id, data.naBajty())
    fun tcpKonec(id: Int, chyba: String?, odmitnuto: Boolean) = m.onTcpClosed(id, chyba, odmitnuto)
    fun udpData(data: NSData) = m.onUdpData(data.naBajty())
    fun udpChyba(text: String, @Suppress("UNUSED_PARAMETER") odmitnuto: Boolean) = m.onUdpError(text)
    /** Čas pro stroj; vrací, za kolik ms zavolat znovu. */
    fun cas(): Long { m.onTime(); return m.nextWakeMs() }
    fun dalsiCasMs(): Long = m.nextWakeMs()
}

/** Výsledek spárování pro Swift. */
interface RpParovaniPosluchac {
    /** [registKey] a [morning] po 16 B – ukládá se do Klíčenky stejně jako dřív z knihovny. */
    fun sparovano(nazev: String, registKey: NSData, morning: NSData, mac: String)
    /** [chyba] = PairError (WRONG_PIN, NO_RESPONSE, PAIRING_SCREEN_CLOSED, CANCELED…). */
    fun chyba(chyba: String, kod: String)
    fun zaznam(radek: String)
}

/** Jedno spárování (RpPairMachine). [accountId] 8 B (číslo účtu z přihlášení Sony), [pin] osmimístný kód z PS5. */
class RpParovaniIos(ip: String, accountId: NSData, pin: Int, sit: RpSitIos, private val posluchac: RpParovaniPosluchac) {
    private val m = RpPairMachine(ip, accountId.naBajty(), pin, RpSoftCrypto(::nahodaSystemu), IoMost(sit),
        { posluchac.zaznam(it) }) { r: Ps5Registered?, e: PairError?, code: Long? ->
        if (r != null) posluchac.sparovano(r.name, r.registKey.naData(), r.morning.naData(), RpBytes.hex(r.mac))
        else posluchac.chyba((e ?: PairError.NETWORK).name, code?.let { RpBytes.hex(RpBytes.be32(it.toInt())) } ?: "")
    }

    fun start() = m.start()
    fun stop() = m.stop()
    fun tcpPripojeno(id: Int) = m.onTcpConnected(id)
    fun tcpData(id: Int, data: NSData) = m.onTcpData(id, data.naBajty())
    fun tcpKonec(id: Int, chyba: String?, odmitnuto: Boolean) = m.onTcpClosed(id, chyba, odmitnuto)
    fun udpData(data: NSData) = m.onUdpData(data.naBajty())
    fun udpChyba(text: String, odmitnuto: Boolean) = m.onUdpError(text, odmitnuto)
    fun cas(): Long { m.onTime(); return m.nextWakeMs() }
}
