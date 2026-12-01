// iPhone jako pomocník přihlášení pro ReCaption TV (díl 7, 26. 11. 2026) – obdoba pomocníka v telefonu s Androidem
// (PhoneHelperActivity + LoginClient). Stránka z Android TV (přihlášení při párování i nastavení z telefonu) má pro iPhone
// tlačítko „Otevřít v aplikaci ReCaption“ s odkazem recaption://login?h=…&p=…&k=…. Aplikace ho tu přijme, přihlásí
// 🔵 (druhý) účet u Sony a pošle ho TV sama – adresa „redirect“ se nekopíruje. Rozbor odkazu (jen adresy domácí sítě)
// a tělo požadavku jsou společné s Androidem (PrihlaseniBridge → core/PhoneLogin). Účet se do iPhonu neukládá.

import SwiftUI
import Network
import Jadro

private let zluta = Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255)
private let zelena = Color(red: 0.36, green: 0.80, blue: 0.45)
private let cervena = Color(red: 0.94, green: 0.33, blue: 0.33)
private let seda = Color(white: 0.55)

@MainActor
final class PomocnikPrihlaseni: ObservableObject {
    static let shared = PomocnikPrihlaseni()

    struct Cil: Identifiable, Equatable {
        let host: String
        let port: UInt16
        let klic: String
        var id: String { "\(host):\(port)/\(klic)" }
    }

    enum Stav: Equatable { case ceka, prihlasovani, posilani, hotovo(String), chyba(String) }

    @Published var cil: Cil?
    @Published var stav: Stav = .ceka

    /// Odkaz z onOpenURL; cizí odkaz (jiná adresa než domácí síť, jiný tvar) se potichu zahodí.
    func otevri(_ url: URL) {
        let s = url.absoluteString
        guard s.hasPrefix("recaption://login"),
              let d = PrihlaseniBridge.shared.odkaz(link: s)?.split(separator: "|", omittingEmptySubsequences: false).map(String.init),
              d.count >= 3, let port = UInt16(d[1]) else { return }
        Zaznam.pis("POMOCNIK|odkaz z TV")
        stav = .ceka
        cil = Cil(host: d[0], port: port, klic: d[2])
    }

    /// Přihlášení účtem pro TV otevřené z Nastavení TV (TV už iPhone zná ze čtverečku).
    func otevriPro(host: String, port: UInt16, klic: String) {
        stav = .ceka
        cil = Cil(host: host, port: port, klic: klic)
    }

    func zavri() { cil = nil; stav = .ceka }

    /// Kód z přihlášení Sony → účet → TV.
    func kodZPrihlaseni(_ kod: String) {
        stav = .prihlasovani
        Ps5Auth.ucet(proKod: kod) { [weak self] v in
            guard let self else { return }
            switch v {
            case .success(let ucet): self.posli(ucet)
            case .failure: self.stav = .chyba(Texty.t("ps5_prihlaseni_chyba"))
            }
        }
    }

    func posli(_ ucet: Ps5Auth.Ucet) {
        guard let cil else { return }
        stav = .posilani
        let telo = PrihlaseniBridge.shared.telo(id: ucet.id, jmeno: ucet.jmeno)
        let cesta = PrihlaseniBridge.shared.cesta(klic: cil.klic)
        Self.post(host: cil.host, port: cil.port, cesta: cesta, telo: telo) { [weak self] vysledek in
            guard let self else { return }
            switch vysledek {
            case .ok:
                Zaznam.pis("POMOCNIK|účet v TV")
                self.stav = .hotovo(ucet.jmeno.isEmpty ? "?" : ucet.jmeno)
            case .odmitnuto: self.stav = .chyba(Texty.t("pp_odmitnuto"))
            case .nedostupna: self.stav = .chyba(Texty.t("pp_nedostupna"))
            }
        }
    }

    enum Vysledek { case ok, odmitnuto, nedostupna }

    /// Jednoduchý požadavek HTTP přímo po TCP (jako LoginClient.request na Androidu) – po domácí síti, bez ATS.
    nonisolated static func post(host: String, port: UInt16, cesta: String, telo: String,
                                 hotovo: @escaping @MainActor (Vysledek) -> Void) {
        guard let p = NWEndpoint.Port(rawValue: port) else { Task { @MainActor in hotovo(.nedostupna) }; return }
        let spojeni = NWConnection(host: NWEndpoint.Host(host), port: p, using: .tcp)
        let fronta = DispatchQueue(label: "pomocnik-prihlaseni")
        // stav v objektu, ne v zachycených proměnných – zpětná volání Network jsou @Sendable (vše běží na [fronta])
        let pozadavek = PomocnikPozadavek()
        func konec(_ v: Vysledek) {
            guard !pozadavek.skonceno else { return }
            pozadavek.skonceno = true
            spojeni.cancel()
            Task { @MainActor in hotovo(v) }
        }
        let data = Data(telo.utf8)
        let hlava = "POST \(cesta) HTTP/1.1\r\nHost: \(host):\(port)\r\n" +
            "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: \(data.count)\r\nConnection: close\r\n\r\n"
        func cti() {
            spojeni.receive(minimumIncompleteLength: 1, maximumLength: 65536) { kus, _, jeKonec, chyba in
                if let kus { pozadavek.prijato.append(kus) }
                if jeKonec || chyba != nil {
                    let prijato = pozadavek.prijato
                    let text = String(decoding: prijato, as: UTF8.self)
                    let stavKod = text.components(separatedBy: "\r\n").first?.split(separator: " ").dropFirst().first
                    let odpoved = text.components(separatedBy: "\r\n\r\n").dropFirst().joined(separator: "\r\n\r\n")
                    if prijato.isEmpty { konec(.nedostupna) }
                    else { konec(stavKod == "200" && odpoved.trimmingCharacters(in: .whitespacesAndNewlines) == "OK" ? .ok : .odmitnuto) }
                } else { cti() }
            }
        }
        spojeni.stateUpdateHandler = { s in
            switch s {
            case .ready:
                spojeni.send(content: Data(hlava.utf8) + data, completion: .contentProcessed { chyba in
                    if chyba != nil { konec(.nedostupna) } else { cti() }
                })
            case .failed, .waiting: konec(.nedostupna)
            default: break
            }
        }
        spojeni.start(queue: fronta)
        fronta.asyncAfter(deadline: .now() + 8) { konec(.nedostupna) }
    }
}

/// Stav jednoho požadavku PomocnikPrihlaseni.post (čte a píše jen fronta toho požadavku).
private final class PomocnikPozadavek: @unchecked Sendable {
    var skonceno = false
    var prijato = Data()
}

/// Obrazovka pomocníka (sheet nad Domů): účet uložený v iPhonu, nebo přihlášení Sony; výsledek nahoře.
struct PomocnikPrihlaseniView: View {
    @ObservedObject var pomocnik = PomocnikPrihlaseni.shared
    @State private var jiny = false
    private let ulozeny = Ps5Ulozeni.nactiUcet()

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                switch pomocnik.stav {
                case .hotovo(let jmeno):
                    Bod(barva: zelena, text: Texty.t("pp_hotovo", jmeno))
                case .chyba(let text):
                    Bod(barva: cervena, text: text)
                default:
                    EmptyView()
                }
                Text(Texty.t("pp_text")).foregroundColor(seda)

                switch pomocnik.stav {
                case .prihlasovani, .posilani:
                    HStack { ProgressView(); Text(Texty.t(pomocnik.stav == .posilani ? "pp_posilam" : "ps5_prihlasovani")) }
                        .foregroundColor(.white)
                case .hotovo:
                    tlacitko(Texty.t("ps5_zavrit"), hlavni: true) { pomocnik.zavri() }
                default:
                    if let u = ulozeny, !jiny {
                        tlacitko(Texty.t("ps5_ucet_pouzit", u.jmeno.isEmpty ? "?" : u.jmeno), hlavni: true) { pomocnik.posli(u) }
                        tlacitko(Texty.t("ps5_jiny_ucet"), hlavni: false) { jiny = true }
                    } else {
                        // v aplikaci / ve výchozím prohlížeči (PrihlaseniSony.swift)
                        PrihlaseniSonyVolby(velka: true) { kod in pomocnik.kodZPrihlaseni(kod) }
                    }
                }
                Spacer()
            }
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(red: 20 / 255, green: 23 / 255, blue: 29 / 255).ignoresSafeArea())
            .navigationTitle(Texty.t("pp_nadpis"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(Texty.t("ps5_zavrit")) { pomocnik.zavri() }.foregroundColor(zluta)
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    private func tlacitko(_ text: String, hlavni: Bool, akce: @escaping () -> Void) -> some View {
        Button(action: akce) {
            Text(text).font(.headline).frame(maxWidth: .infinity, minHeight: 52)
                .background(hlavni ? zluta : Color(white: 0.2))
                .foregroundColor(hlavni ? .black : .white).cornerRadius(12)
        }
    }
}

private struct Bod: View {
    let barva: Color
    let text: String

    var body: some View {
        HStack(spacing: 12) {
            Circle().fill(barva).frame(width: 10, height: 10)
            Text(text).foregroundColor(.white)
        }
    }
}
