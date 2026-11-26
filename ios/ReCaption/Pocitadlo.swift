// Anonymní počítadlo uživatelů (jako UsagePing + core/UsageCount.kt na Androidu, nejde vypnout): během spojení s PS5
// nejvýš 1× za 10 min `POST <server schránky>/v1/ping` s náhodným číslem zařízení, číslem sestavení a typem „iphone“;
// otevření aplikace nejvýš 1× za 6 h s "akt":"o". Nepovinně cílová TV (lg / samsung / atv), DeepL, jazyk překladu a jestli je
// vybraná hra. Žádné jméno, účet, adresa ani text ze hry (co se posílá, říká Nápověda – anon_desc). Ne v simulátoru a ve zkoušce.
// Tělo se skládá tady, ne přes UsageCount.body – ten typ „iphone“ nezná (server ho musí přijímat, viz PING_TYPY).

import Foundation
import Jadro

enum Pocitadlo {
    static let typ = "iphone"
    static let interval: TimeInterval = 10 * 60
    static let intervalOtevreni: TimeInterval = 6 * 3600

    private static let d = UserDefaults.standard
    private static var casovac: Timer?

    private static var vypnuto: Bool {
        #if targetEnvironment(simulator)
        return true
        #else
        return ProcessInfo.processInfo.arguments.contains("-zkouska")
        #endif
    }

    /// Náhodné číslo zařízení (24 znaků A–Z a–z 0–9), vznikne jednou.
    static var id: String {
        if let s = d.string(forKey: "pocitani_id"), s.count >= 16 { return s }
        let znaky = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789")
        let s = String((0..<24).map { _ in znaky.randomElement()! })
        d.set(s, forKey: "pocitani_id")
        return s
    }

    /// Aplikace je vidět (ReCaptionApp .active): ping „otevřeno“ a hlídání spojení každou minutu.
    @MainActor static func start() {
        guard !vypnuto else { return }
        if Date().timeIntervalSince1970 - d.double(forKey: "pocitani_otevreno") >= intervalOtevreni {
            d.set(Date().timeIntervalSince1970, forKey: "pocitani_otevreno")
            posli(otevreni: true)
        }
        casovac?.invalidate()
        casovac = Timer.scheduledTimer(withTimeInterval: 60, repeats: true) { _ in
            Task { @MainActor in kontrola() }
        }
    }

    @MainActor static func stop() {
        casovac?.invalidate(); casovac = nil
    }

    @MainActor private static func kontrola() {
        let ps5 = Ps5Model.shared
        guard ps5.spojeniStav == .pripojeno, !ps5.pozastaveno else { return }
        guard Date().timeIntervalSince1970 - d.double(forKey: "pocitani_posledni") >= interval else { return }
        d.set(Date().timeIntervalSince1970, forKey: "pocitani_posledni")   // i po chybě – neopakuje se hned
        posli(otevreni: false)
    }

    @MainActor private static func posli(otevreni: Bool) {
        var telo: [String: Any] = [
            "id": id,
            "v": Int(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "") ?? 0,
            "typ": typ,
            "predplatne": false,
        ]
        if otevreni { telo["akt"] = "o" }
        switch Model.posledni?.tv.televize.first?.platforma {
        case "webos": telo["tv"] = "lg"
        case "tizen": telo["tv"] = "samsung"
        case "recaption": telo["tv"] = "atv"
        default: break
        }
        let jazyk = d.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
        if jazyk.count == 2 { telo["jaz"] = jazyk }
        telo["dl"] = !Ps5Model.shared.deeplKlic.isEmpty && ReCaptionJadro.shared.deeplTarget(langCode: jazyk) != nil
        telo["hra"] = !(d.string(forKey: "hra_id") ?? "").isEmpty
        guard let data = try? JSONSerialization.data(withJSONObject: telo) else { return }
        Task.detached(priority: .utility) {
            let h = HlaseniIos.shared
            guard let url = URL(string: h.konfiguraceUrl()),
                  let k = try? await URLSession.shared.data(from: url),
                  let konfigurace = String(data: k.0, encoding: .utf8),
                  let server = h.schranka(konfigurace: konfigurace),
                  let cil = URL(string: server.trimmingCharacters(in: CharacterSet(charactersIn: "/")) + "/v1/ping") else {
                Zaznam.pis("PING|bez serveru"); return
            }
            var req = URLRequest(url: cil)
            req.httpMethod = "POST"
            req.timeoutInterval = 4
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            let stav = (try? await URLSession.shared.upload(for: req, from: data)).flatMap { ($0.1 as? HTTPURLResponse)?.statusCode }
            Zaznam.pis("PING|" + (otevreni ? "o " : "") + (stav.map { $0 < 300 ? "ok" : "\($0)" } ?? "síť"))
        }
    }
}
