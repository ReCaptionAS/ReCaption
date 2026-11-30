// Sbírání replik ze hry (jako LineCollector na Androidu): výchozí zapnuto, jen s profilem hry, texty, které ReCaption ukázal.
// Logika je společná (SberReplik v Jadro.kt = core/LineBank.kt), tady jen soubor v telefonu a odeslání do schránky hlášení
// jako druh „repliky“ (stejná schránka jako Poslat vývojáři). Vše běží na vlastní frontě, nic na hlavním vlákně.
// Popis pro hráče je text ln_help (Nastavení) – musí odpovídat tomu, co se ukládá a posílá.

import Foundation
import Jadro

enum Repliky {
    private static let fronta = DispatchQueue(label: "cz.recaption.repliky", qos: .utility)
    private static let sber = SberReplik()
    private static var nacteno = false
    private static var ulozenoV = Date.distantPast
    private static var pokusV: Int64 = 0
    private static var posila = false
    /// Počty pro Nastavení (zapisuje fronta, čte hlavní vlákno – jen čísla).
    private(set) static var pocet = 0
    private(set) static var kOdeslani = 0

    private static var soubor: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("repliky.tsv")
    }

    /// Volba v Nastavení – výchozí zapnuto (jako Android od 1.00); vypnutím se smaže vše nasbírané.
    static var zapnuto: Bool {
        get { UserDefaults.standard.object(forKey: "repliky_zapnuto") as? Bool ?? true }
        set {
            UserDefaults.standard.set(newValue, forKey: "repliky_zapnuto")
            if !newValue { fronta.async { sber.smazat(); try? FileManager.default.removeItem(at: soubor); prepocitat() } }
        }
    }

    private static var odeslanoV: Int64 {
        get { (UserDefaults.standard.object(forKey: "repliky_odeslano") as? NSNumber)?.int64Value ?? 0 }
        set { UserDefaults.standard.set(NSNumber(value: newValue), forKey: "repliky_odeslano") }
    }
    private static var serverUmi: Bool {
        get { UserDefaults.standard.bool(forKey: "repliky_server") }
        set { UserDefaults.standard.set(newValue, forKey: "repliky_server") }
    }

    private static func ted() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    private static func nacistJednou() {
        guard !nacteno else { return }
        nacteno = true
        if let text = try? String(contentsOf: soubor, encoding: .utf8) { sber.nacist(text: text) }
        prepocitat()
    }

    private static func prepocitat() {
        let p = Int(sber.pocet), k = Int(sber.kOdeslani)
        DispatchQueue.main.async { pocet = p; kOdeslani = k }
    }

    /// Při spuštění aplikace: načíst soubor z minula (kvůli počtům v Nastavení).
    static func start() { fronta.async { nacistJednou() } }

    /// Ukázaný anglický titulek (repliky a pokyny pod ním).
    static func titulek(_ text: String) { pridat(text, ukol: false) }

    /// Ukázaný anglický úkol pod titulky; se slovy a jejich barvami z obrazu (-1 = bílé) i se značkami barevné části.
    static func ukol(_ text: String, slova: [String] = [], barvy: [Int] = []) { pridat(text, ukol: true, slova: slova, barvy: barvy) }

    private static func pridat(_ text: String, ukol: Bool, slova: [String] = [], barvy: [Int] = []) {
        guard zapnuto, !text.isEmpty else { return }
        let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
        guard !hra.isEmpty else { return }          // jen s profilem hry, ne univerzální
        fronta.async {
            nacistJednou()
            let nyni = ted()
            let zmena = ukol
                ? sber.pridatUkolBarevne(hraId: hra, text: text, slova: slova, barvy: barvy.map { KotlinInt(int: Int32($0)) }, nyni: nyni)
                : sber.pridatTitulek(hraId: hra, text: text, nyni: nyni)
            guard zmena else { return }
            prepocitat()
            if Date().timeIntervalSince(ulozenoV) > 30 { ulozit() }
            if !posila, sber.casOdeslat(odeslanoV: odeslanoV, pokusV: pokusV, nyni: nyni, serverUmi: serverUmi) { odeslat() }
        }
    }

    /// Uložit, co je v paměti (konec spojení, odchod z aplikace).
    static func ulozitTed() { fronta.async { if nacteno { ulozit() } } }

    private static func ulozit() {
        guard sber.zmeneno else { return }
        ulozenoV = Date()
        try? sber.ulozit().write(to: soubor, atomically: true, encoding: .utf8)
    }

    /// Odeslání na frontě: hlaseni.json → /v1/stav (umí server repliky?) → POST ZIPu jako druh repliky.
    private static func odeslat() {
        let i = Bundle.main.infoDictionary
        let verze = i?["CFBundleShortVersionString"] as? String ?? "?"
        let sestaveni = i?["CFBundleVersion"] as? String ?? "0"
        guard let b64 = sber.pripravit(verze: verze, sestaveni: sestaveni), let zip = Data(base64Encoded: b64) else { return }
        posila = true
        pokusV = ted()
        let h = HlaseniIos.shared
        Task {
            let vysledek = await poslat(zip, sestaveni: sestaveni, h: h)
            fronta.async {
                posila = false
                if vysledek.ok {
                    sber.odeslano()
                    odeslanoV = ted()
                    ulozit()
                    prepocitat()
                }
                Zaznam.pis("LINES|" + (vysledek.ok ? "odesláno" : "neodesláno \(vysledek.chyba)"))
            }
        }
    }

    private static func poslat(_ zip: Data, sestaveni: String, h: HlaseniIos) async -> (ok: Bool, chyba: String) {
        guard let url = URL(string: h.konfiguraceUrl()),
              let stazeno = try? await URLSession.shared.data(from: url),
              let konfigurace = String(data: stazeno.0, encoding: .utf8) else { return (false, h.chybaSite) }
        guard let adresa = h.adresa(konfigurace: konfigurace), let cil = URL(string: adresa) else { return (false, "snd_off") }
        // má schránka pro repliky vlastní meze? (jinak se posílá nejvýš 1× denně, ať repliky nezaberou místo hlášením testerů)
        if let zaklad = h.schranka(konfigurace: konfigurace), let stav = URL(string: zaklad + "/v1/stav"),
           let odpoved = try? await URLSession.shared.data(from: stav), let text = String(data: odpoved.0, encoding: .utf8),
           let umi = h.serverUmiRepliky(json: text) {
            serverUmi = umi.boolValue
        }
        var req = URLRequest(url: cil)
        req.httpMethod = "POST"
        req.timeoutInterval = 60
        req.setValue("application/zip", forHTTPHeaderField: "Content-Type")
        req.setValue(sestaveni, forHTTPHeaderField: h.hlavickaVerze)
        req.setValue(h.druhRepliky, forHTTPHeaderField: h.hlavickaDruh)
        guard let vysledek = try? await URLSession.shared.upload(for: req, from: zip),
              let http = vysledek.1 as? HTTPURLResponse else { return (false, h.chybaSite) }
        let o = h.odpoved(stav: Int32(http.statusCode), telo: String(data: vysledek.0, encoding: .utf8) ?? "")
        return o.hasPrefix("!") ? (false, String(o.dropFirst())) : (true, "")
    }
}
