// Odpovědi vývojáře na hlášení (jako DevReplyCheck na Androidu, logika v core/DevReplies.kt přes OdpovediIos v Jadro):
// aplikace si pamatuje kódy odeslaných hlášení (Poslat vývojáři i automatické hlášení, nejvýš 30, 60 dní) a při otevření
// se nejvýš 1× za 30 min zeptá serveru jen na ně – nic jiného se neposílá. Nová odpověď je na Domů (oranžově do přečtení),
// okno s textem a Odpovědět (Poslat vývojáři s „Re: KÓD“); všechny v Nastavení „Odpovědi vývojáře“.

import Foundation
import SwiftUI
import Jadro

/// Kódy odeslaných hlášení – volá se po odeslání odkudkoli (i mimo hlavní vlákno).
enum OdpovediKody {
    static let klic = "odp_kody"
    private static let zamek = NSLock()

    static func pamatuj(_ kod: String) {
        zamek.lock(); defer { zamek.unlock() }
        let d = UserDefaults.standard
        let nyni = Int64(Date().timeIntervalSince1970 * 1000)
        d.set(OdpovediIos.shared.pamatuj(ulozeneKody: d.string(forKey: klic) ?? "", kod: kod, nyni: nyni), forKey: klic)
    }
}

@MainActor
final class OdpovediVyvojare: ObservableObject {
    static let shared = OdpovediVyvojare()
    private let kOdpovedi = "odp_odpovedi"
    private let kDotaz = "odp_dotaz"
    private let kChyba = "odp_chyba"

    /// Všechny uložené odpovědi, nejnovější první.
    @Published private(set) var vse: [OdpovedIos] = []
    private var bezi = false

    init() { nacist() }

    var neprectene: [OdpovedIos] { vse.filter { !$0.prectena } }

    private func nacist() {
        vse = OdpovediIos.shared.odpovedi(ulozeneOdpovedi: UserDefaults.standard.string(forKey: kOdpovedi) ?? "")
    }

    func prectena(_ o: OdpovedIos) {
        guard !o.prectena else { return }
        let d = UserDefaults.standard
        d.set(OdpovediIos.shared.prectena(ulozeneOdpovedi: d.string(forKey: kOdpovedi) ?? "", kod: o.kod), forKey: kOdpovedi)
        nacist()
    }

    /// Při otevření aplikace: zeptat se serveru, když jsou kódy a je čas (rozhoduje jádro – 30 min, po chybě 10).
    func zjistit() {
        let d = UserDefaults.standard
        let o = OdpovediIos.shared
        let nyni = Int64(Date().timeIntervalSince1970 * 1000)
        let kody = d.string(forKey: OdpovediKody.klic) ?? ""
        guard !bezi, o.zeptatSe(ulozeneKody: kody, posledniDotaz: Int64(d.double(forKey: kDotaz)), chyba: d.bool(forKey: kChyba), nyni: nyni) else { return }
        bezi = true
        d.set(Double(nyni), forKey: kDotaz)
        let telo = o.dotaz(ulozeneKody: kody, nyni: nyni)
        Task { @MainActor [weak self] in
            let odpoved = await Self.stahnout(telo)
            guard let self else { return }
            self.bezi = false
            let stare = d.string(forKey: self.kOdpovedi) ?? ""
            guard let odpoved, let nove = o.sloucit(ulozeneOdpovedi: stare, telo: odpoved, ulozeneKody: kody,
                                                     nyni: Int64(Date().timeIntervalSince1970 * 1000)) else {
                d.set(true, forKey: self.kChyba)
                Zaznam.pis("REPLY|dotaz se nepovedl")
                return
            }
            d.set(false, forKey: self.kChyba)
            d.set(nove, forKey: self.kOdpovedi)
            Zaznam.pis("REPLY|nových \(o.novych(stare: stare, nove: nove))")
            self.nacist()
        }
    }

    /// Adresa schránky z hlaseni.json → POST s kódy → tělo odpovědi (jen 200), nebo nil.
    private static func stahnout(_ telo: String) async -> String? {
        let h = HlaseniIos.shared
        guard let url = URL(string: h.konfiguraceUrl()) else { return nil }
        var zadost = URLRequest(url: url)
        zadost.cachePolicy = .reloadIgnoringLocalCacheData
        zadost.timeoutInterval = 10
        guard let stazeno = try? await URLSession.shared.data(for: zadost),
              let konfigurace = String(data: stazeno.0, encoding: .utf8),
              let adresa = OdpovediIos.shared.adresa(konfigurace: konfigurace), let cil = URL(string: adresa) else { return nil }
        var req = URLRequest(url: cil)
        req.httpMethod = "POST"
        req.timeoutInterval = 10
        req.cachePolicy = .reloadIgnoringLocalCacheData
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "0", forHTTPHeaderField: h.hlavickaVerze)
        guard let vysledek = try? await URLSession.shared.upload(for: req, from: Data(telo.utf8)),
              let http = vysledek.1 as? HTTPURLResponse, http.statusCode == 200,
              vysledek.0.count <= Int(OdpovediIos.shared.nejvyssiOdpoved) else { return nil }
        return String(data: vysledek.0, encoding: .utf8)
    }
}

/// Vybraná odpověď pro .sheet(item:).
struct OdpovedVyber: Identifiable {
    let odpoved: OdpovedIos
    var id: String { odpoved.kod }
}

/// Okno s odpovědí: kód hlášení, text, Odpovědět (Poslat vývojáři s „Re: KÓD“) a OK. Otevřením je přečtená.
struct OdpovedView: View {
    let odpoved: OdpovedIos
    @ObservedObject var appModel: Model
    let zavrit: () -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text(odpoved.text).textSelection(.enabled)
                }
                Section {
                    NavigationLink(Texty.t("dr_answer"), destination: Form {
                        HlaseniSekce(appModel: appModel, predvyplnit: OdpovediIos.shared.predvyplnit(kod: odpoved.kod))
                    }.navigationTitle(Texty.t("hl_sekce")))
                }
            }
            .navigationTitle(Texty.t("dr_row") + " · " + odpoved.zobrazeny)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button(Texty.t("ok")) { zavrit() } }
            }
        }
        .preferredColorScheme(.dark)
        .onAppear { OdpovediVyvojare.shared.prectena(odpoved) }
    }
}

/// Skupina v Nastavení: všechny odpovědi (i přečtené) – jen když nějaká je.
struct OdpovediSekce: View {
    @ObservedObject var appModel: Model
    @ObservedObject private var odpovedi = OdpovediVyvojare.shared
    @State private var otevrena: OdpovedVyber?

    var body: some View {
        if !odpovedi.vse.isEmpty {
            Section(Texty.t("dr_list")) {
                ForEach(odpovedi.vse, id: \.kod) { o in
                    Button(o.popisek) { otevrena = OdpovedVyber(odpoved: o) }
                        .foregroundColor(o.prectena ? .primary : .orange)
                }
                Text(Texty.t("dr_help")).font(.footnote).foregroundColor(.secondary)
            }
            .sheet(item: $otevrena) { v in OdpovedView(odpoved: v.odpoved, appModel: appModel) { otevrena = nil } }
        }
    }
}
