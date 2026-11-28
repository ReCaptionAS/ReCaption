// Zpřístupnit záznam v domácí síti (jako NetLogShare + core/LogShare.kt na Androidu): hlášení o stavu (HlaseniModel.stav,
// přes Redact – žádné klíče, PIN ani čísla účtu) jde 2 hodiny stáhnout z počítače ve stejné síti:
// GET http://<iPhone>:8789/zaznam?k=<kód> (text) a /zaznam.json?k=<kód> ({"text":…}) – stejně jako stahni-zaznam.ps1.
// Odpovídá jen loopbacku a soukromým adresám, nic nepřijímá; 30 špatných kódů = vypne se. Konec platnosti a kód se pamatují,
// takže po návratu do aplikace (iOS server na pozadí zastaví) běží dál se stejným kódem, ale jen do konce 2 hodin.

import SwiftUI
import Network
import UIKit
import Jadro

@MainActor
final class ZaznamVSiti: ObservableObject {
    static let shared = ZaznamVSiti()
    static let port: UInt16 = 8789
    static let platnost: TimeInterval = 2 * 3600
    static let maxSpatnych = 30

    @Published private(set) var adresa: String?
    @Published private(set) var konec: Date?
    @Published private(set) var chyba: String?

    private var listener: NWListener?
    private var spatnych = 0
    private let fronta = DispatchQueue(label: "cz.recaption.zaznam-sit")
    private let d = UserDefaults.standard

    var zapnuto: Bool { konec.map { $0 > Date() } ?? false }

    private var kod: String { d.string(forKey: "zaznam_sit_kod") ?? "" }

    func zapnout() {
        let znaky = Array("abcdefghijkmnpqrstuvwxyz23456789")
        d.set(String((0..<6).map { _ in znaky.randomElement()! }), forKey: "zaznam_sit_kod")
        d.set(Date().addingTimeInterval(Self.platnost).timeIntervalSince1970, forKey: "zaznam_sit_konec")
        spatnych = 0
        spustit()
    }

    func vypnout() {
        d.removeObject(forKey: "zaznam_sit_konec")
        zastavit()
        konec = nil; adresa = nil; chyba = nil
    }

    /// Po návratu do aplikace: běží-li ještě platnost, otevřít znovu se stejným kódem.
    func obnovit() {
        let k = d.double(forKey: "zaznam_sit_konec")
        guard k > 0 else { return }
        if Date(timeIntervalSince1970: k) <= Date() { vypnout(); return }
        if listener == nil { spustit() }
    }

    private func spustit() {
        zastavit()
        konec = Date(timeIntervalSince1970: d.double(forKey: "zaznam_sit_konec"))
        guard let ip = Sit.adresaWifi() else { chyba = "zz_nonet"; adresa = nil; return }
        do {
            let l = try NWListener(using: .tcp, on: NWEndpoint.Port(rawValue: Self.port)!)
            l.newConnectionHandler = { [weak self] c in self?.prijmout(c) }
            l.stateUpdateHandler = { [weak self] s in
                if case .failed = s { Task { @MainActor in self?.chyba = "zz_fail"; self?.adresa = nil } }
            }
            l.start(queue: fronta)
            listener = l
            chyba = nil
            adresa = "http://\(ip):\(Self.port)/zaznam?k=\(kod)"
            Zaznam.pis("LOGSHARE|zapnuto")
        } catch {
            chyba = "zz_fail"; adresa = nil
        }
    }

    private func zastavit() {
        listener?.cancel()
        listener = nil
    }

    nonisolated private func prijmout(_ c: NWConnection) {
        guard Self.domaci(c.endpoint) else { c.cancel(); return }
        c.start(queue: DispatchQueue(label: "cz.recaption.zaznam-sit.spojeni"))
        c.receive(minimumIncompleteLength: 1, maximumLength: 4096) { data, _, _, _ in
            let radek = data.flatMap { String(data: $0, encoding: .utf8) }?.components(separatedBy: "\r\n").first ?? ""
            Task { @MainActor [weak self] in
                let (stav, typ, telo) = self?.odpoved(radek) ?? (404, "text/plain", "")
                Self.posli(c, stav: stav, typ: typ, telo: telo)
            }
        }
    }

    /// „GET /zaznam?k=… HTTP/1.1“ → stav, typ obsahu, tělo.
    private func odpoved(_ radek: String) -> (Int, String, String) {
        guard zapnuto else { vypnout(); return (404, "text/plain; charset=utf-8", "") }
        let casti = radek.split(separator: " ")
        guard casti.count >= 2, casti[0] == "GET", let u = URLComponents(string: String(casti[1])) else {
            return (404, "text/plain; charset=utf-8", "")
        }
        guard u.path == "/zaznam" || u.path == "/zaznam.json" else { return (404, "text/plain; charset=utf-8", "") }
        guard u.queryItems?.first(where: { $0.name == "k" })?.value == kod, !kod.isEmpty else {
            spatnych += 1
            if spatnych >= Self.maxSpatnych { Zaznam.pis("LOGSHARE|moc špatných kódů"); vypnout() }
            return (403, "text/plain; charset=utf-8", "")
        }
        guard let m = Model.posledni else { return (404, "text/plain; charset=utf-8", "") }
        let tajne = [DeeplUlozeni.nactiKlic(), Ps5Model.shared.ucet?.id].compactMap { $0 } + XboxUcet.tajne + Ps5Ulozeni.tajne
        let text = HlaseniIos.shared.ocistit(text: HlaseniModel.stav(m), tajne: tajne)
        if u.path == "/zaznam.json" {
            let json = (try? JSONSerialization.data(withJSONObject: ["text": text])).flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
            return (200, "application/json; charset=utf-8", json)
        }
        return (200, "text/plain; charset=utf-8", text)
    }

    nonisolated private static func posli(_ c: NWConnection, stav: Int, typ: String, telo: String) {
        let nazvy = [200: "OK", 403: "Forbidden", 404: "Not Found"]
        let data = Data(telo.utf8)
        let hlavicka = "HTTP/1.1 \(stav) \(nazvy[stav] ?? "Error")\r\nContent-Type: \(typ)\r\nContent-Length: \(data.count)\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        c.send(content: Data(hlavicka.utf8) + data, completion: .contentProcessed { _ in c.cancel() })
    }

    /// Jen loopback a soukromé adresy domácí sítě (jako LogShare.allowed).
    nonisolated static func domaci(_ e: NWEndpoint) -> Bool {
        guard case let .hostPort(host, _) = e else { return false }
        switch host {
        case .ipv4(let a):
            let b = [UInt8](a.rawValue)
            guard b.count == 4 else { return false }
            return b[0] == 127 || b[0] == 10 || (b[0] == 172 && (16...31).contains(b[1])) ||
                (b[0] == 192 && b[1] == 168) || (b[0] == 169 && b[1] == 254)
        case .ipv6(let a):
            let b = [UInt8](a.rawValue)
            guard b.count == 16 else { return false }
            if a == .loopback { return true }
            if b[0] == 0xFE && (b[1] & 0xC0) == 0x80 { return true }          // fe80::/10
            if (b[0] & 0xFE) == 0xFC { return true }                          // fc00::/7
            if b[0...9].allSatisfy({ $0 == 0 }) && b[10] == 0xFF && b[11] == 0xFF { // ::ffff:a.b.c.d
                return domaci(.hostPort(host: .ipv4(IPv4Address(Data(b[12...15]))!), port: 0))
            }
            return false
        default:
            return false
        }
    }
}

/// Řádek v Nastavení: Zpřístupnit záznam v domácí síti, pod ním adresa (Kopírovat) a kolik zbývá.
struct ZaznamVSitiSekce: View {
    @ObservedObject private var z = ZaznamVSiti.shared

    private func t(_ k: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: k) }

    var body: some View {
        Section {
            Toggle(t("zz_toggle"), isOn: Binding(get: { z.zapnuto }, set: { $0 ? z.zapnout() : z.vypnout() }))
            if z.zapnuto, let a = z.adresa {
                Text(t("zz_url").replacingOccurrences(of: "%s", with: a))
                    .font(.footnote).textSelection(.enabled)
                Button(t("zz_copy")) { UIPasteboard.general.string = a }
                if let k = z.konec {
                    Text(t("zz_left").replacingOccurrences(of: "%s", with: "\(max(1, Int(k.timeIntervalSinceNow / 60)))"))
                        .font(.footnote).foregroundColor(.secondary)
                }
            }
            if let ch = z.chyba {
                Text(t(ch)).font(.footnote).foregroundColor(.orange)
            }
        } footer: {
            Text(t("zz_desc")).font(.footnote)
        }
    }
}
