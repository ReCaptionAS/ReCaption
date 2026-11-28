// Adresa iPhonu v domácí síti (Wi-Fi) – pro stavový řádek, hledání PS5 a TV po adresách.
//
// Hlášení 3FTQ-8467, F2YM-S34V, 5ZFZ-PPJ4 (iPhone 14 Pro, iOS 27, 28. 11. 2026): hledání PS5 hlásilo „bez Wi-Fi“,
// i když záznam sítě (NWPathMonitor) ukazoval Wi-Fi a spojení s PS5 fungovalo. Dřív se bralo jen rozhraní se jménem
// „en0“ – to už nemusí být Wi-Fi (nebo nemá IPv4). Teď se jméno rozhraní Wi-Fi bere ze systému (NWPathMonitor,
// bez povolení k poloze a bez názvu sítě), pak „en0“ a nakonec kterékoli rozhraní en* s adresou domácí sítě.

import Foundation
import Network

enum Sit {
    struct Wifi { let ip: String; let prefix: Int }

    /// IPv4 adresa na Wi-Fi, nebo nil bez Wi-Fi.
    static func adresaWifi() -> String? { wifi()?.ip }

    /// Adresa na Wi-Fi a délka masky sítě (pro hledání PS5 a TV po adresách), nebo nil bez Wi-Fi.
    static func wifi() -> Wifi? {
        Rozhrani.spustit()
        let kandidati = ipv4Rozhrani()
        let wifiJmena = Rozhrani.wifiJmena()
        // 1. rozhraní, které systém hlásí jako Wi-Fi, 2. en0 jako dřív, 3. jiné en* s adresou domácí sítě.
        if let k = kandidati.first(where: { wifiJmena.contains($0.jmeno) }) { return hlasit(k, "systém") }
        if let k = kandidati.first(where: { $0.jmeno == "en0" }) { return hlasit(k, "en0") }
        if let k = kandidati.first(where: { $0.jmeno.hasPrefix("en") && domaci($0.wifi.ip) }) { return hlasit(k, "en*") }
        let popis = kandidati.map { $0.jmeno }.joined(separator: ",")
        Rozhrani.zapisJednou("SIT|Wi-Fi nenalezena · rozhraní IPv4: \(popis.isEmpty ? "žádné" : popis) · Wi-Fi podle systému: \(wifiJmena.isEmpty ? "žádné" : wifiJmena.sorted().joined(separator: ","))")
        return nil
    }

    private struct Kandidat { let jmeno: String; let wifi: Wifi }

    private static func hlasit(_ k: Kandidat, _ zpusob: String) -> Wifi {
        if zpusob != "systém" || k.jmeno != "en0" {
            Rozhrani.zapisJednou("SIT|Wi-Fi na \(k.jmeno) (\(zpusob)) /\(k.wifi.prefix)")
        }
        return k.wifi
    }

    /// Všechna rozhraní s adresou IPv4 (kromě loopbacku a adres 169.254.x.x bez DHCP).
    private static func ipv4Rozhrani() -> [Kandidat] {
        var seznam: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&seznam) == 0, let prvni = seznam else { return [] }
        defer { freeifaddrs(seznam) }
        var vysledek: [Kandidat] = []
        for p in sequence(first: prvni, next: { $0.pointee.ifa_next }) {
            let i = p.pointee
            guard let adr = i.ifa_addr, adr.pointee.sa_family == UInt8(AF_INET) else { continue }
            let jmeno = String(cString: i.ifa_name)
            let priznaky = i.ifa_flags
            guard priznaky & UInt32(IFF_UP) != 0, priznaky & UInt32(IFF_LOOPBACK) == 0 else { continue }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            guard getnameinfo(adr, socklen_t(adr.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 else { continue }
            let ip = String(cString: host)
            if ip.hasPrefix("169.254.") { continue }
            var prefix = 24
            if let m = i.ifa_netmask {
                let maska = m.withMemoryRebound(to: sockaddr_in.self, capacity: 1) { UInt32(bigEndian: $0.pointee.sin_addr.s_addr) }
                if maska != 0 { prefix = maska.nonzeroBitCount }
            }
            vysledek.append(Kandidat(jmeno: jmeno, wifi: Wifi(ip: ip, prefix: prefix)))
        }
        return vysledek
    }

    /// Adresa domácí sítě (10.x, 172.16–31.x, 192.168.x).
    private static func domaci(_ ip: String) -> Bool {
        let c = ip.split(separator: ".").compactMap { Int($0) }
        guard c.count == 4 else { return false }
        return c[0] == 10 || (c[0] == 172 && (16...31).contains(c[1])) || (c[0] == 192 && c[1] == 168)
    }

    /// Jména rozhraní Wi-Fi podle systému (NWPathMonitor – bez povolení k poloze, název sítě se nečte).
    private enum Rozhrani {
        private static let zamek = NSLock()
        private static var monitor: NWPathMonitor?
        private static var jmena: Set<String> = []
        private static var zapsane: Set<String> = []

        static func spustit() {
            zamek.lock()
            defer { zamek.unlock() }
            guard monitor == nil else { return }
            let m = NWPathMonitor()
            m.pathUpdateHandler = { path in
                let nova = Set(path.availableInterfaces.filter { $0.type == .wifi }.map { $0.name })
                Rozhrani.zamek.lock()
                Rozhrani.jmena = nova
                Rozhrani.zamek.unlock()
            }
            m.start(queue: DispatchQueue(label: "recaption.sit.wifi"))
            monitor = m
            // První odpověď monitoru přijde až za chvilku – do té doby aspoň to, co ví hned.
            jmena = Set(m.currentPath.availableInterfaces.filter { $0.type == .wifi }.map { $0.name })
        }

        static func wifiJmena() -> Set<String> {
            zamek.lock()
            defer { zamek.unlock() }
            return jmena
        }

        /// Stejný řádek do záznamu jen jednou za běh (hledání se opakuje).
        static func zapisJednou(_ text: String) {
            zamek.lock()
            let nove = zapsane.insert(text).inserted
            zamek.unlock()
            if nove { Zaznam.pis(text) }
        }
    }
}
