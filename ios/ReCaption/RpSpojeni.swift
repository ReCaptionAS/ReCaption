// Vlastní spojení s PS5 bez knihovny chiaki-ng (od 29. 11. 2026, jako Android v pokusné verzi): protokol dělá
// společné jádro (core/rp: RpMachine, RpPairMachine – v Jadru RpRelaceIos, RpParovaniIos), tady je jen síť:
// TCP přes Network.framework, UDP přes soket BSD (odeslání hned s výsledkem, velký příjmový buffer) a časovač.
// Všechno – síť, časovač i volání jádra – běží na jedné sériové frontě [fronta].

import Foundation
import Network
import Darwin
import Jadro

/// Kam RpSit předává, co přišlo ze sítě (relace nebo spárování).
protocol RpSitCil: AnyObject {
    func tcpPripojeno(_ id: Int32)
    func tcpData(_ id: Int32, _ data: Data)
    func tcpKonec(_ id: Int32, _ chyba: String?, _ odmitnuto: Bool)
    func udpData(_ data: Data)
    func udpChyba(_ text: String, _ odmitnuto: Bool)
    /// Čas pro stroj; vrací, za kolik ms zavolat znovu.
    func cas() -> Int64
}

final class RpSit: NSObject, RpSitIos, @unchecked Sendable {
    let fronta: DispatchQueue
    private let ip: String
    weak var cil: RpSitCil?
    private var tcp: [Int32: NWConnection] = [:]
    private var udpFd: Int32 = -1
    private var udpZdroj: DispatchSourceRead?
    private var udpBuffer = [UInt8](repeating: 0, count: 2048)
    private var casovac: DispatchSourceTimer?
    private var konec = false

    init(ip: String, nazev: String) {
        self.ip = ip
        fronta = DispatchQueue(label: nazev, qos: .userInitiated)
        super.init()
    }

    // ---- časovač (jen z fronty) ----

    /// Spustí časovač; první volání cil.cas() hned.
    func spustitCas() {
        let t = DispatchSource.makeTimerSource(queue: fronta)
        t.setEventHandler { [weak self] in self?.tikni() }
        casovac = t
        t.schedule(deadline: .now())
        t.resume()
    }

    private func tikni() {
        guard !konec, let cil else { return }
        let za = max(1, min(100, cil.cas()))
        casovac?.schedule(deadline: .now() + .milliseconds(Int(za)), leeway: .milliseconds(1))
    }

    /// Po události ze sítě: stroj mohl posunout termín – naplánovat podle něj.
    private func preplanuj() { tikni() }

    /// Zavře všechno (jen z fronty). Další události se zahodí.
    func zavritVse() {
        konec = true
        casovac?.cancel(); casovac = nil
        for (_, c) in tcp { c.cancel() }
        tcp.removeAll()
        udpZavrit()
    }

    // ---- TCP ----

    private static func odmitnuto(_ e: NWError) -> Bool {
        if case .posix(let kod) = e { return kod == .ECONNREFUSED }
        return false
    }

    func tcpOtevrit(id: Int32, port: Int32) {
        guard let p = NWEndpoint.Port(rawValue: UInt16(truncatingIfNeeded: port)) else {
            fronta.async { [weak self] in self?.cil?.tcpKonec(id, "port", false) }
            return
        }
        let volby = NWProtocolTCP.Options()
        volby.noDelay = true
        volby.connectionTimeout = 5
        let c = NWConnection(host: NWEndpoint.Host(ip), port: p, using: NWParameters(tls: nil, tcp: volby))
        tcp[id] = c
        c.stateUpdateHandler = { [weak self] stav in
            guard let self, !self.konec, self.tcp[id] === c else { return }
            switch stav {
            case .ready:
                self.cil?.tcpPripojeno(id)
                self.cti(id, c)
                self.preplanuj()
            case .waiting(let e), .failed(let e):
                // čekání = konzole nedostupná / odmítla – jako chyba připojení v Javě (stroj má i vlastní limit 5 s)
                self.tcp[id] = nil
                c.cancel()
                self.cil?.tcpKonec(id, "\(e)", Self.odmitnuto(e))
                self.preplanuj()
            default: break
            }
        }
        c.start(queue: fronta)
    }

    private func cti(_ id: Int32, _ c: NWConnection) {
        c.receive(minimumIncompleteLength: 1, maximumLength: 65536) { [weak self] data, _, hotovo, chyba in
            guard let self, !self.konec, self.tcp[id] === c else { return }
            if let data, !data.isEmpty { self.cil?.tcpData(id, data) }
            guard self.tcp[id] === c else { self.preplanuj(); return }   // stroj spojení mezitím zavřel
            if let chyba {
                self.tcp[id] = nil; c.cancel()
                self.cil?.tcpKonec(id, "\(chyba)", false)
            } else if hotovo {
                self.tcp[id] = nil; c.cancel()
                self.cil?.tcpKonec(id, nil, false)
            } else {
                self.cti(id, c)
            }
            self.preplanuj()
        }
    }

    func tcpPoslat(id: Int32, data: Data) {
        guard let c = tcp[id] else { return }
        c.send(content: data, completion: .contentProcessed { [weak self] chyba in
            guard let self, let chyba, !self.konec, self.tcp[id] === c else { return }
            self.tcp[id] = nil; c.cancel()
            self.cil?.tcpKonec(id, "zápis \(chyba)", false)
            self.preplanuj()
        })
    }

    func tcpZavrit(id: Int32) {
        tcp.removeValue(forKey: id)?.cancel()
    }

    // ---- UDP ----

    func udpOtevrit(port: Int32) -> Bool {
        udpZavrit()
        let fd = socket(AF_INET, SOCK_DGRAM, Int32(IPPROTO_UDP))
        guard fd >= 0 else { return false }
        // 1 MiB: obraz 15 Mb/s nepřeteče, když fronta zaváhá (místní spec díl 3 § 1)
        var velikost: Int32 = 1 << 20
        _ = setsockopt(fd, SOL_SOCKET, SO_RCVBUF, &velikost, socklen_t(MemoryLayout<Int32>.size))
        var adresa = sockaddr_in()
        adresa.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        adresa.sin_family = sa_family_t(AF_INET)
        adresa.sin_port = in_port_t(UInt16(truncatingIfNeeded: port).bigEndian)
        guard inet_pton(AF_INET, ip, &adresa.sin_addr) == 1 else { close(fd); return false }
        let pripojeno = withUnsafePointer(to: &adresa) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { connect(fd, $0, socklen_t(MemoryLayout<sockaddr_in>.size)) }
        }
        guard pripojeno == 0 else { close(fd); return false }
        let priznaky = fcntl(fd, F_GETFL, 0)
        _ = fcntl(fd, F_SETFL, priznaky | O_NONBLOCK)
        udpFd = fd
        let zdroj = DispatchSource.makeReadSource(fileDescriptor: fd, queue: fronta)
        zdroj.setEventHandler { [weak self] in self?.prectiUdp(fd) }
        zdroj.setCancelHandler { close(fd) }
        udpZdroj = zdroj
        zdroj.resume()
        return true
    }

    private func prectiUdp(_ fd: Int32) {
        guard !konec, fd == udpFd else { return }
        while true {
            let n = udpBuffer.withUnsafeMutableBytes { recv(fd, $0.baseAddress, $0.count, 0) }
            if n > 0 {
                cil?.udpData(Data(udpBuffer[0..<n]))
                if konec || fd != udpFd { break }
                continue
            }
            if n == 0 { continue }
            let e = errno
            if e == EINTR { continue }
            if e == EAGAIN || e == EWOULDBLOCK { break }
            // ECONNREFUSED = konzole na portu neposlouchá (ICMP) – u spárování „obrazovka s kódem zavřená“
            let text = String(cString: strerror(e))
            udpZavrit()
            cil?.udpChyba(text, e == ECONNREFUSED)
            break
        }
        preplanuj()
    }

    func udpPoslat(data: Data) -> Bool {
        guard udpFd >= 0 else { return false }
        let fd = udpFd
        let n = data.withUnsafeBytes { send(fd, $0.baseAddress, data.count, 0) }
        return n == data.count
    }

    func udpZavrit() {
        udpFd = -1
        udpZdroj?.cancel()
        udpZdroj = nil
    }
}

/// Jedna relace s PS5 (RpRelaceIos) pro Ps5Connection: posluchač jádra + předání ze sítě.
final class RpSpojeniPs5: NSObject, RpRelacePosluchac, RpSitCil, @unchecked Sendable {
    let sit: RpSit
    private var relace: RpRelaceIos?
    private let onPripojeno: () -> Void
    private let onKod: (Bool) -> Void
    private let onSnimek: (Data) -> Bool
    private let onKonec: (String, String, Bool) -> Void
    private var soubor: FileHandle?

    /// [onSnimek] a ostatní se volají z fronty sítě (snímek synchronně – vrací, zda ho dekodér přijal).
    init(host: Ps5Host, rozliseni: Int32, fps: Int32, souborZaznamu: URL,
         onPripojeno: @escaping () -> Void, onKod: @escaping (Bool) -> Void,
         onSnimek: @escaping (Data) -> Bool, onKonec: @escaping (String, String, Bool) -> Void) {
        sit = RpSit(ip: host.ip, nazev: "tp-rp-relace")
        self.onPripojeno = onPripojeno; self.onKod = onKod; self.onSnimek = onSnimek; self.onKonec = onKonec
        FileManager.default.createFile(atPath: souborZaznamu.path, contents: nil)
        soubor = try? FileHandle(forWritingTo: souborZaznamu)
        super.init()
        sit.cil = self
        relace = RpRelaceIos(ip: host.ip, registKey: host.registKey, morning: host.morning, rozliseni: rozliseni, fps: fps,
                             sit: sit, posluchac: self)
    }

    func start() { sit.fronta.async { [self] in relace?.start(); sit.spustitCas() } }
    func stop() { sit.fronta.async { [self] in relace?.stop() } }
    func kod(_ pin: String) { sit.fronta.async { [self] in relace?.kod(pin: pin) } }
    /// Jen z fronty sítě (z onSnimek).
    func klicovySnimek() -> Bool { relace?.klicovySnimek() ?? false }

    // RpSitCil
    func tcpPripojeno(_ id: Int32) { relace?.tcpPripojeno(id: id) }
    func tcpData(_ id: Int32, _ data: Data) { relace?.tcpData(id: id, data: data) }
    func tcpKonec(_ id: Int32, _ chyba: String?, _ odmitnuto: Bool) { relace?.tcpKonec(id: id, chyba: chyba, odmitnuto: odmitnuto) }
    func udpData(_ data: Data) { relace?.udpData(data: data) }
    func udpChyba(_ text: String, _ odmitnuto: Bool) { relace?.udpChyba(text: text, odmitnuto: odmitnuto) }
    func cas() -> Int64 { relace?.cas() ?? 100 }

    // RpRelacePosluchac (z fronty sítě)
    func pripojeno() { onPripojeno() }
    func zadostOKod(spatny: Bool) { onKod(spatny) }
    func snimek(data: Data, ztraceno: Int32, obnoveno: Bool) -> Bool { onSnimek(data) }
    func konec(duvod: String, odmitnuti: String, jineZarizeni: Bool, kod: Int32) {
        sit.zavritVse()
        try? soubor?.close()
        soubor = nil
        let r = relace
        relace = nil
        _ = r
        onKonec(duvod, odmitnuti, jineZarizeni)
    }
    func zaznam(radek: String, milnik: Bool) {
        if let d = (Self.formatCasu.string(from: Date()) + " " + radek + "\n").data(using: .utf8) { soubor?.write(d) }
        // důležité řádky (milníky, souhrny à 30 s, konec) i do záznamu událostí → hlášení (jako „PS5|rp …“ na Androidu)
        if milnik { Zaznam.pis("PS5|rp " + radek) }
    }

    private static let formatCasu: DateFormatter = { let f = DateFormatter(); f.dateFormat = "HH:mm:ss.SSS"; return f }()
}
