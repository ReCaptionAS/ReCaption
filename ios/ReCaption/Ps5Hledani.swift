// Hledání PS5 po celé domácí síti (jako Ps5Pairing.discover na Androidu): dotaz „SRCH“ (UDP 9302) na každou adresu
// sítě zvlášť. Bez vysílání na všechny (broadcast/multicast) – to iPhone dovolí jen se zvláštním svolením Applu, které
// ReCaption nemá; jednotlivé adresy stačí svolení „Místní síť“ (NSLocalNetworkUsageDescription), které appka už chce kvůli TV.
// Použití: tlačítko Najít PS5 při spárování a nová adresa spárované PS5, když na staré neodpovídá (Ps5Model.spustit).

import Foundation
import Darwin
import Jadro

enum Ps5Hledani {
    /// Nalezená PS5: adresa, jméno, host-id (pozná se jí spárovaná PS5 na nové adrese) a klidový režim.
    struct Nalezena {
        let ip: String
        let nazev: String
        let id: String
        let spi: Bool
    }

    /// Poslední hledání nemohlo nic odeslat (iOS odmítl každý dotaz) = nejspíš vypnutá „Místní síť“ pro ReCaption
    /// (Nastavení iPhonu → ReCaption). Podle toho stránka ukáže radu s cestou do Nastavení.
    private(set) static var mistniSitOdeprena = false

    /// Projde síť Wi-Fi a vrátí PS5, které odpověděly do [cekat] sekund (seřazené podle adresy). Bez Wi-Fi prázdné.
    static func najdi(cekat: Double = 2) async -> [Nalezena] {
        guard let sit = Sit.wifi() else {
            Zaznam.pis("PS5|hledání: bez Wi-Fi")
            return []
        }
        let cile = ReCaptionJadro.shared.ps5AdresyHledani(mojeIp: sit.ip, prefix: Int32(sit.prefix))
        guard !cile.isEmpty else {
            Zaznam.pis("PS5|hledání: žádné adresy (síť /\(sit.prefix))")
            return []
        }
        return await Task.detached(priority: .utility) { hledat(cile: cile, cekat: cekat, sit: sit) }.value
    }

    /// Dotaz na jednu adresu (zadanou ručně): odpoví na ní PS5? Do záznamu jde, co se stalo.
    static func zkus(ip: String, cekat: Double = 1.5) async -> Nalezena? {
        await Task.detached(priority: .utility) { hledat(cile: [ip], cekat: cekat, sit: nil) }.value.first
    }

    /// Dotazy se pošlou dvakrát (hned a v polovině čekání): první dávku po instalaci iOS zahodí, dokud hráč
    /// neodpoví na dotaz „Místní síť“. Počty odeslaných, odmítnutých a odpovědí jdou do záznamu (Poslat vývojáři).
    private static func hledat(cile: [String], cekat: Double, sit: Sit.Wifi?) -> [Nalezena] {
        let s = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        guard s >= 0 else { Zaznam.pis("PS5|hledání: soket nejde otevřít (\(errno))"); return [] }
        defer { close(s) }
        var tv = timeval(tv_sec: 0, tv_usec: 200_000)
        setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))
        let zprava = Array(ReCaptionJadro.shared.ps5HledaciZprava().utf8)
        let port = UInt16(ReCaptionJadro.shared.ps5PortHledani())
        var odeslano = 0, odmitnuto = 0
        var chyby: [Int32: Int] = [:]
        func posli() {
            for (i, c) in cile.enumerated() {
                var a = sockaddr_in()
                a.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
                a.sin_family = sa_family_t(AF_INET)
                a.sin_port = port.bigEndian
                guard inet_pton(AF_INET, c, &a.sin_addr) == 1 else { continue }
                let n = withUnsafePointer(to: &a) { p in
                    p.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                        sendto(s, zprava, zprava.count, 0, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
                    }
                }
                if n < 0 { odmitnuto += 1; chyby[errno, default: 0] += 1 } else { odeslano += 1 }
                if i % 32 == 31 { usleep(5_000) }   // ať se nepřeplní vyrovnávací paměť Wi-Fi
            }
        }
        posli()
        var znovu = true
        var vysledky: [String: Nalezena] = [:]
        let konec = Date().addingTimeInterval(cekat)
        let polovina = Date().addingTimeInterval(cekat / 2)
        let velikost = 2048
        var buf = [UInt8](repeating: 0, count: velikost)
        while Date() < konec {
            if znovu, Date() >= polovina { znovu = false; posli() }
            var od = sockaddr_in()
            var delka = socklen_t(MemoryLayout<sockaddr_in>.size)
            let n = withUnsafeMutablePointer(to: &od) { p in
                p.withMemoryRebound(to: sockaddr.self, capacity: 1) { recvfrom(s, &buf, velikost, 0, $0, &delka) }
            }
            guard n > 0 else { continue }
            var adr = [CChar](repeating: 0, count: Int(INET_ADDRSTRLEN))
            var sinAddr = od.sin_addr
            inet_ntop(AF_INET, &sinAddr, &adr, socklen_t(INET_ADDRSTRLEN))
            let ip = String(cString: adr)
            let text = String(decoding: buf[0..<n], as: UTF8.self)
            guard let o = ReCaptionJadro.shared.ps5Odpoved(text: text) else { continue }
            let d = o.split(separator: "|", omittingEmptySubsequences: false).map(String.init)
            guard d.count >= 3 else { continue }
            vysledky[ip] = Nalezena(ip: ip, nazev: d[1], id: d[2], spi: d[0] == "1")
        }
        mistniSitOdeprena = odeslano == 0 && odmitnuto > 0
        let ch = chyby.sorted { $0.key < $1.key }.map { "\($0.key)×\($0.value)" }.joined(separator: ",")
        Zaznam.pis("PS5|hledání: adres \(cile.count)" + (sit.map { " · iPhone \($0.ip)/\($0.prefix)" } ?? "") +
                   " · odesláno \(odeslano), odmítnuto \(odmitnuto)" + (ch.isEmpty ? "" : " (errno \(ch))") +
                   " · PS5 \(vysledky.count)" + (mistniSitOdeprena ? " · Místní síť nejspíš vypnutá" : ""))
        return vysledky.values.sorted { $0.ip < $1.ip }
    }
}
