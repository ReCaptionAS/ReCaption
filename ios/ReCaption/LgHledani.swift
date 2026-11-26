// Hledání TV v domácí síti pro nahrání do TV LG (jako LgFinder na Androidu). iPhone nesmí bez zvláštního svolení
// Applu vysílat na všechny (SSDP/multicast), proto se projdou jednotlivé adresy sítě (/24) a zkusí se pár portů:
// TV LG = port webOS 3000 / 3001 nebo SSH 9922 (vývojářský režim), Key Server 9991; TV Samsung = REST API 8001
// (odpověď ověří jádro – core/SamsungSetup.parseApi), port SDB 26101. Jen otevřít a hned zavřít, nic se neposílá
// (Samsungu jen dotaz GET /api/v2/). Svolení „Místní síť“ appka už má kvůli TV.

import Foundation
import Darwin
import Jadro

enum LgHledani {
    struct Tv: Identifiable, Equatable {
        enum Druh: Equatable { case lg, samsung }
        let ip: String
        let druh: Druh
        /// Jen LG: port SSH 9922 = vývojářský režim zapnutý; 9991 = Key Server zapnutý.
        var devMode = false
        var keyServer = false
        /// Jen Samsung: model / jméno z REST API a text stavu vývojářského režimu (sa_dm_…, prázdné = nic).
        var nazev = ""
        var stavKlic = ""
        var id: String { ip }
    }

    /// Stav jedné TV LG na adrese [ip] (pro kroky, které se samy odškrtávají – každé 3 s, jen 4 pokusy o spojení).
    struct StavLg: Equatable {
        var nalezena = false
        var devMode = false
        var keyServer = false
    }

    static func stavLg(_ ip: String) async -> StavLg {
        await Task.detached(priority: .utility) {
            let p = LgPomoc.shared
            let porty = [Int(p.webosPort), Int(p.webosSslPort), Int(p.sshPort), Int(p.klicPort)]
            let o = otevrene(porty.map { (ip, $0) }, cekatMs: 700)
            return StavLg(nalezena: o.contains(0) || o.contains(1) || o.contains(2), devMode: o.contains(2), keyServer: o.contains(3))
        }.value
    }

    /// Projde síť Wi-Fi: všechny TV LG a Samsung seřazené podle adresy. Bez Wi-Fi prázdné. Trvá pár sekund.
    static func najdi() async -> [Tv] {
        guard let sit = Sit.wifi() else { return [] }
        let cile = ReCaptionJadro.shared.ps5AdresyHledani(mojeIp: sit.ip, prefix: Int32(sit.prefix)).filter { $0 != sit.ip }
        guard !cile.isEmpty else { return [] }
        return await Task.detached(priority: .utility) { hledat(cile) }.value
    }

    private static func hledat(_ cile: [String]) -> [Tv] {
        let p = LgPomoc.shared
        let lgPorty = [Int(p.webosPort), Int(p.webosSslPort), Int(p.sshPort)]
        let api = Int(p.samsungApiPort)
        // 1. kolo: porty webOS / SSH / REST Samsung na všech adresách
        var dvojice: [(String, Int)] = []
        for ip in cile { for port in lgPorty + [api] { dvojice.append((ip, port)) } }
        let o = otevrene(dvojice, cekatMs: 450)
        var lg = Set<String>(), samsung = Set<String>()
        for i in o {
            let (ip, port) = dvojice[i]
            if port == api { samsung.insert(ip) } else { lg.insert(ip) }
        }
        samsung.subtract(lg)
        // 2. kolo jen u nalezených: Key Server a SSH u LG, port SDB u Samsungu
        var vysledek: [Tv] = []
        for ip in lg {
            let d = otevrene([(ip, Int(p.sshPort)), (ip, Int(p.klicPort))], cekatMs: 700)
            vysledek.append(Tv(ip: ip, druh: .lg, devMode: d.contains(0), keyServer: d.contains(1)))
        }
        for ip in samsung {
            guard let odpoved = dotazSamsung(ip) else { continue }
            let sdb = !otevrene([(ip, Int(p.samsungSdbPort))], cekatMs: 700).isEmpty
            guard let s = p.samsung(odpoved: odpoved, sdbOtevreny: sdb) else { continue }   // na 8001 je něco jiného než TV Samsung
            vysledek.append(Tv(ip: ip, druh: .samsung, nazev: s.nazev, stavKlic: s.stavKlic))
        }
        return vysledek.sorted { cislo($0.ip) < cislo($1.ip) }
    }

    private static func cislo(_ ip: String) -> UInt32 {
        ip.split(separator: ".").reduce(UInt32(0)) { ($0 << 8) | UInt32(UInt8($1) ?? 0) }
    }

    /// Které dvojice (adresa, port) přijaly spojení do [cekatMs] – neblokující connect po dávkách (iOS má málo souborů).
    static func otevrene(_ dvojice: [(String, Int)], cekatMs: Int) -> Set<Int> {
        var vysledek = Set<Int>()
        let davka = 96
        var od = 0
        while od < dvojice.count {
            let konec = min(od + davka, dvojice.count)
            var sokety: [(Int, Int32)] = []
            for i in od..<konec {
                let (ip, port) = dvojice[i]
                let s = socket(AF_INET, SOCK_STREAM, IPPROTO_TCP)
                guard s >= 0 else { continue }
                var ano: Int32 = 1
                setsockopt(s, SOL_SOCKET, SO_NOSIGPIPE, &ano, socklen_t(MemoryLayout<Int32>.size))
                _ = fcntl(s, F_SETFL, fcntl(s, F_GETFL, 0) | O_NONBLOCK)
                var a = sockaddr_in()
                a.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
                a.sin_family = sa_family_t(AF_INET)
                a.sin_port = UInt16(port).bigEndian
                guard inet_pton(AF_INET, ip, &a.sin_addr) == 1 else { close(s); continue }
                let r = withUnsafePointer(to: &a) { p in
                    p.withMemoryRebound(to: sockaddr.self, capacity: 1) { connect(s, $0, socklen_t(MemoryLayout<sockaddr_in>.size)) }
                }
                if r == 0 { vysledek.insert(i); close(s); continue }
                if errno != EINPROGRESS { close(s); continue }
                sokety.append((i, s))
            }
            let limit = Date().addingTimeInterval(Double(cekatMs) / 1000)
            var cekajici = sokety
            while !cekajici.isEmpty {
                let zbyva = Int32(max(0, limit.timeIntervalSinceNow * 1000))
                if zbyva <= 0 { break }
                var pfd = cekajici.map { pollfd(fd: $0.1, events: Int16(POLLOUT), revents: 0) }
                let n = poll(&pfd, nfds_t(pfd.count), zbyva)
                if n <= 0 { break }
                var dal: [(Int, Int32)] = []
                for (k, f) in pfd.enumerated() {
                    let (i, s) = cekajici[k]
                    if f.revents == 0 { dal.append((i, s)); continue }
                    var chyba: Int32 = 0
                    var delka = socklen_t(MemoryLayout<Int32>.size)
                    getsockopt(s, SOL_SOCKET, SO_ERROR, &chyba, &delka)
                    if chyba == 0 && (f.revents & Int16(POLLOUT)) != 0 { vysledek.insert(i) }
                    close(s)
                }
                cekajici = dal
            }
            for (_, s) in cekajici { close(s) }
            od = konec
        }
        return vysledek
    }

    /// GET /api/v2/ přímo ze soketu (bez ATS a výjimky pro HTTP), nejvýš 64 kB, 1,5 s.
    private static func dotazSamsung(_ ip: String) -> String? {
        let s = socket(AF_INET, SOCK_STREAM, IPPROTO_TCP)
        guard s >= 0 else { return nil }
        defer { close(s) }
        var ano: Int32 = 1
        setsockopt(s, SOL_SOCKET, SO_NOSIGPIPE, &ano, socklen_t(MemoryLayout<Int32>.size))
        var tv = timeval(tv_sec: 1, tv_usec: 500_000)
        setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))
        setsockopt(s, SOL_SOCKET, SO_SNDTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))
        var a = sockaddr_in()
        a.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        a.sin_family = sa_family_t(AF_INET)
        a.sin_port = UInt16(LgPomoc.shared.samsungApiPort).bigEndian
        guard inet_pton(AF_INET, ip, &a.sin_addr) == 1 else { return nil }
        let r = withUnsafePointer(to: &a) { p in
            p.withMemoryRebound(to: sockaddr.self, capacity: 1) { connect(s, $0, socklen_t(MemoryLayout<sockaddr_in>.size)) }
        }
        guard r == 0 else { return nil }
        let dotaz = Array(LgPomoc.shared.samsungDotaz(ip: ip).utf8)
        guard send(s, dotaz, dotaz.count, 0) == dotaz.count else { return nil }
        var data = [UInt8]()
        var buf = [UInt8](repeating: 0, count: 4096)
        while data.count < 65536 {
            let n = recv(s, &buf, buf.count, 0)
            if n <= 0 { break }
            data.append(contentsOf: buf[0..<n])
        }
        return data.isEmpty || data.count >= 65536 ? nil : String(decoding: data, as: UTF8.self)
    }
}
