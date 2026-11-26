// Je PS5 v klidovém režimu? (díl 5, jako Ps5Link.sleeping() na Androidu): dotaz „SRCH“ přímo na spárovanou adresu
// (UDP 9302) – jedna adresa, žádné hledání po celé síti, takže iPhone nepotřebuje svolení Applu k multicastu.
// Spící PS5 se nebudí: pokus o spojení by ji zapnul (testeři majitele, 20. 11. 2026). Neodpověděla = nevíme →
// spojení se zkusí jako dřív.

import Foundation
import Network
import Jadro

enum Ps5Sonda {
    /// true = v klidovém režimu, false = zapnutá, nil = neodpověděla do 1,5 s.
    static func spi(ip: String) async -> Bool? {
        await withCheckedContinuation { pokracovani in
            let jednou = Jednou { pokracovani.resume(returning: $0) }
            guard let port = NWEndpoint.Port(rawValue: UInt16(ReCaptionJadro.shared.ps5PortHledani())) else {
                jednou.dokoncit(nil); return
            }
            let fronta = DispatchQueue(label: "cz.recaption.sonda")
            let c = NWConnection(host: NWEndpoint.Host(ip), port: port, using: .udp)
            jednou.priKonci = { c.cancel() }
            c.stateUpdateHandler = { stav in
                switch stav {
                case .ready:
                    c.send(content: Data(ReCaptionJadro.shared.ps5HledaciZprava().utf8), completion: .contentProcessed { _ in })
                    c.receiveMessage { data, _, _, _ in
                        let text = data.flatMap { String(data: $0, encoding: .utf8) } ?? ""
                        let r = ReCaptionJadro.shared.ps5Spi(odpoved: text)
                        // host-id spárované PS5 – podle něj se najde, když jí router dá jinou adresu
                        if Ps5Ulozeni.hostId.isEmpty, let o = ReCaptionJadro.shared.ps5Odpoved(text: text) {
                            let id = o.split(separator: "|", omittingEmptySubsequences: false).last.map(String.init) ?? ""
                            if !id.isEmpty { Ps5Ulozeni.hostId = id }
                        }
                        jednou.dokoncit(r < 0 ? nil : r == 1)
                    }
                case .failed, .cancelled:
                    jednou.dokoncit(nil)
                default:
                    break
                }
            }
            c.start(queue: fronta)
            fronta.asyncAfter(deadline: .now() + 1.5) { jednou.dokoncit(nil) }
        }
    }

    /// Probudí PS5 z klidového režimu (zpráva WAKEUP z Jadra, jako Ps5Link.wake na Androidu) – jen odeslat, bez odpovědi.
    static func probudit(ip: String, zprava: String) {
        guard let port = NWEndpoint.Port(rawValue: UInt16(ReCaptionJadro.shared.ps5PortHledani())) else { return }
        let fronta = DispatchQueue(label: "cz.recaption.probuzeni")
        let c = NWConnection(host: NWEndpoint.Host(ip), port: port, using: .udp)
        c.stateUpdateHandler = { stav in
            switch stav {
            case .ready:
                c.send(content: Data(zprava.utf8), completion: .contentProcessed { _ in c.cancel() })
            case .failed:
                c.cancel()
            default:
                break
            }
        }
        c.start(queue: fronta)
        fronta.asyncAfter(deadline: .now() + 3) { c.cancel() }
    }

    /// Výsledek se předá jen jednou (odpověď, chyba nebo vypršení – co přijde dřív).
    private final class Jednou: @unchecked Sendable {
        private let zamek = NSLock()
        private var hotovo = false
        private let vysledek: (Bool?) -> Void
        var priKonci: (() -> Void)?

        init(_ vysledek: @escaping (Bool?) -> Void) { self.vysledek = vysledek }

        func dokoncit(_ v: Bool?) {
            zamek.lock()
            guard !hotovo else { zamek.unlock(); return }
            hotovo = true
            let konec = priKonci
            zamek.unlock()
            konec?()
            vysledek(v)
        }
    }
}
