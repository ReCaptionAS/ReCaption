// Adresa iPhonu v domácí síti (Wi-Fi) – jen pro stavový řádek, TV si iPhone najde sama.

import Foundation

enum Sit {
    /// IPv4 adresa na Wi-Fi (en0), nebo nil bez Wi-Fi.
    static func adresaWifi() -> String? {
        var seznam: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&seznam) == 0, let prvni = seznam else { return nil }
        defer { freeifaddrs(seznam) }
        var vysledek: String?
        for p in sequence(first: prvni, next: { $0.pointee.ifa_next }) {
            let i = p.pointee
            guard let adr = i.ifa_addr, adr.pointee.sa_family == UInt8(AF_INET),
                  String(cString: i.ifa_name) == "en0" else { continue }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            if getnameinfo(adr, socklen_t(adr.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 {
                vysledek = String(cString: host)
            }
        }
        return vysledek
    }

    struct Wifi { let ip: String; let prefix: Int }

    /// Adresa na Wi-Fi a délka masky sítě (pro hledání PS5 po adresách), nebo nil bez Wi-Fi.
    static func wifi() -> Wifi? {
        var seznam: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&seznam) == 0, let prvni = seznam else { return nil }
        defer { freeifaddrs(seznam) }
        for p in sequence(first: prvni, next: { $0.pointee.ifa_next }) {
            let i = p.pointee
            guard let adr = i.ifa_addr, adr.pointee.sa_family == UInt8(AF_INET),
                  String(cString: i.ifa_name) == "en0" else { continue }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            guard getnameinfo(adr, socklen_t(adr.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 else { continue }
            var prefix = 24
            if let m = i.ifa_netmask {
                let maska = m.withMemoryRebound(to: sockaddr_in.self, capacity: 1) { UInt32(bigEndian: $0.pointee.sin_addr.s_addr) }
                prefix = maska.nonzeroBitCount
            }
            return Wifi(ip: String(cString: host), prefix: prefix)
        }
        return nil
    }
}
