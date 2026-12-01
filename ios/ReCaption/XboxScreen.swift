// Stránka Konzole, když je vybraný Xbox (díl 8) – jako XboxForm na Androidu: přihlášení účtem Microsoft kódem
// na microsoft.com/link (v iPhonu tlačítko na stránku a kopírování kódu), seznam Xboxů na účtu, výběr a spojení.
// Texty xb_… a c_… jsou společné s Androidem (core/I18nXbox.kt).

import SwiftUI
import UIKit
import Jadro

@MainActor
final class XboxModel: ObservableObject {
    static let shared = XboxModel()

    @Published var kod: XboxIos.Kod?
    @Published var zadaKod = false
    @Published var zprava: String?
    @Published var konzole: [XboxIos.Konzole]?
    @Published var nacita = false
    private var pokus = 0

    /// Změna přihlášení / výběru – Domu a Ps5Screen se překreslí (řádek konzole, ▶).
    private func zmeneno() {
        objectWillChange.send()
        Ps5Model.shared.objectWillChange.send()
    }

    func prihlasit() {
        zadaKod = true; zprava = nil
        pokus += 1
        let muj = pokus
        Task { @MainActor in
            guard let k = try? await XboxUcet.shared.pozadatKod() else {
                if muj == pokus { zadaKod = false; zprava = Texty.t("xb_e_network") }
                return
            }
            guard muj == pokus else { return }
            zadaKod = false; kod = k
            UIApplication.shared.isIdleTimerDisabled = true
            let ok = await XboxUcet.shared.cekatNaPrihlaseni(k) { [weak self] in self?.pokus != muj }
            guard let ok, muj == pokus else { return }
            kod = nil
            UIApplication.shared.isIdleTimerDisabled = false
            if ok { zprava = nil; konzole = nil; nacist() } else { zprava = Texty.t("xb_login_fail") }
            zmeneno()
        }
    }

    func zrusit() {
        pokus += 1
        kod = nil; zadaKod = false
        UIApplication.shared.isIdleTimerDisabled = false
    }

    func nacist() {
        guard !nacita else { return }
        nacita = true
        Task { @MainActor in
            do {
                let l = try await XboxUcet.shared.konzole()
                konzole = l
                // jediný Xbox na účtu: rovnou vybrat
                if l.count == 1, XboxUcet.idKonzole == nil { XboxUcet.vybratKonzoli(id: l[0].id, jmeno: l[0].jmeno) }
            } catch let e as XboxChyba {
                konzole = []
                zprava = Texty.t(XboxIos.shared.textChyby(chyba: e.duvod))
            } catch {
                konzole = []
                zprava = Texty.t("xb_e_network")
            }
            nacita = false
            zmeneno()
        }
    }

    func vybrat(_ k: XboxIos.Konzole) {
        let jina = k.id != XboxUcet.idKonzole
        XboxUcet.vybratKonzoli(id: k.id, jmeno: k.jmeno)
        // běží spojení s jiným Xboxem → ukončit, příští ▶ vezme nový
        if jina, Konzole.jeXbox, Ps5Model.shared.spojeniStav != nil { Ps5Model.shared.odpojit(kdo: "přepnutí konzole") }
        zprava = nil
        zmeneno()
    }

    func odhlasit() {
        if Konzole.jeXbox, Ps5Model.shared.spojeniStav != nil { Ps5Model.shared.odpojit(kdo: "přepnutí konzole") }
        Task { @MainActor in
            await XboxUcet.shared.odhlasit()
            konzole = nil; zprava = nil
            zmeneno()
        }
    }
}

/// Volba konzole nahoře na stránce Konzole (PlayStation / Xbox, jako krok Konzole na Androidu).
struct KonzoleVolba: View {
    @AppStorage(Konzole.klic) private var konzole = "ps"

    var body: some View {
        Section {
            Picker(Texty.t("c_console"), selection: Binding(get: { konzole }, set: { nova in
                guard nova != konzole else { return }
                // běžící spojení patří k předchozí konzoli
                if Ps5Model.shared.spojeniStav != nil { Ps5Model.shared.odpojit(kdo: "přepnutí konzole") }
                konzole = nova
                Ps5Model.shared.objectWillChange.send()
            })) {
                Text(Texty.t("c_ps")).tag("ps")
                Text(Texty.t("c_xbox")).tag("xbox")
            }
        }
    }
}

struct XboxScreen: View {
    @ObservedObject var appModel: Model
    @ObservedObject private var model = XboxModel.shared
    @ObservedObject private var ps5 = Ps5Model.shared
    @Environment(\.openURL) private var openURL

    private static let zelena = Color(red: 0.30, green: 0.80, blue: 0.45)

    var body: some View {
        Form {
            KonzoleVolba()
            Section { Text(Texty.t("xb_intro")).foregroundColor(.secondary) }

            if let k = model.kod {
                kodSekce(k)
            } else if !XboxUcet.prihlasen {
                if let z = model.zprava { Section { Text(z).foregroundColor(.red).bold() } }
                Section(Texty.t("xb_prep_h")) {
                    Text(Texty.t("xb_prep"))
                    if model.zadaKod {
                        HStack { ProgressView(); Text(Texty.t("xb_login_wait")) }
                    } else {
                        Button(Texty.t("xb_login_btn")) { model.prihlasit() }
                    }
                }
            } else {
                ucetSekce
            }
        }
        .navigationTitle("Xbox")
        .onAppear { ps5.naTv = { [weak appModel] text, original in appModel?.posliTitulek(text, original: original) } }
    }

    @ViewBuilder private func kodSekce(_ k: XboxIos.Kod) -> some View {
        Section {
            Text(Texty.t("xb_login_code").replacingOccurrences(of: "%s", with: k.kratkaAdresa))
            Text(k.uzivatelsky)
                .font(.system(size: 40, weight: .bold, design: .monospaced))
                .foregroundColor(.yellow)
                .textSelection(.enabled)
                .accessibilityIdentifier("xcode")
            Text(Texty.t("xb_login_qr")).font(.footnote).foregroundColor(.secondary)
            let zbyva = max(0, (k.platiDo - Int64(Date().timeIntervalSince1970 * 1000)) / 60_000)
            Text(Texty.t("xb_login_waiting").replacingOccurrences(of: "%d", with: "\(zbyva)")).foregroundColor(.secondary)
            ProgressView().progressViewStyle(.linear)
            Button(Texty.t("zz_copy")) { UIPasteboard.general.string = k.uzivatelsky }
            Button(Texty.t("xb_login_open")) {
                UIPasteboard.general.string = k.uzivatelsky
                if let u = URL(string: k.adresa) { openURL(u) }
            }
            Button(Texty.t("xb_login_cancel"), role: .cancel) { model.zrusit() }
        }
    }

    @ViewBuilder private var ucetSekce: some View {
        let jmeno = XboxUcet.jmenoHrace
        Section {
            Text(Texty.t("xb_login_ok") + (jmeno.isEmpty ? "" : "  " + Texty.t("xb_signed").replacingOccurrences(of: "%s", with: jmeno)))
                .foregroundColor(Self.zelena).bold()
            if XboxUcet.idKonzole != nil {
                Text(Texty.t("xb_chosen").replacingOccurrences(of: "%s", with: XboxUcet.jmenoKonzole))
                    .foregroundColor(Self.zelena).bold()
            }
            if let z = model.zprava { Text(z).foregroundColor(.red).bold() }
        }

        Section(Texty.t("xb_consoles_h")) {
            if model.nacita {
                HStack { ProgressView(); Text(Texty.t("xb_consoles_load")) }
            } else if let l = model.konzole {
                if l.isEmpty {
                    Text(Texty.t("xb_consoles_none")).foregroundColor(.orange)
                } else {
                    if XboxUcet.idKonzole == nil { Text(Texty.t("xb_choose_hint")).foregroundColor(.secondary) }
                    ForEach(l, id: \.id) { k in
                        Button { model.vybrat(k) } label: {
                            HStack {
                                Text((k.id == XboxUcet.idKonzole ? "✔ " : "") + k.jmeno).foregroundColor(.primary)
                                Spacer()
                                Text(Texty.t(k.zapnuta ? "xb_on" : "xb_off")).foregroundColor(k.zapnuta ? Self.zelena : .secondary)
                            }
                        }
                    }
                }
            }
            Button(Texty.t("xb_consoles_reload")) { model.konzole = nil; model.nacist() }
        }
        .onAppear { if model.konzole == nil { model.nacist() } }

        if XboxUcet.idKonzole != nil {
            Section(Texty.t("ps5_sekce_spojeni")) { spojeni }
        }

        Section {
            Button(Texty.t("xb_logout"), role: .destructive) { model.odhlasit() }
        }
    }

    @ViewBuilder private var spojeni: some View {
        switch ps5.spojeniStav {
        case nil:
            Button(Texty.t("ps5_pripojit")) { ps5.pripojit() }
        case .pripojovani, .zadostOKod:
            HStack { ProgressView(); Text(Texty.t("ps5_pripojovani")) }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { ps5.odpojit() }
        case .pripojeno:
            Text(Texty.t("ps5_pripojeno")).foregroundColor(Self.zelena)
            Text(Texty.t("ps5_snimku", ps5.snimku))
            if !ps5.posledniTitulek.isEmpty {
                VStack(alignment: .leading, spacing: 2) {
                    Text(Texty.t("ps5_titulky")).font(.caption).foregroundColor(.secondary)
                    Text(ps5.posledniTitulek)
                    if let p = ps5.posledniPreklad { Text(p).foregroundColor(.yellow) }
                }
            }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { ps5.odpojit() }
        case .spi:
            HStack { ProgressView(); Text(Texty.t("xb_e_offline")).foregroundColor(.orange) }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { ps5.odpojit() }
        case .znovu(let duvod):
            HStack { ProgressView(); Text(Texty.t("ps5_znovu", duvod)) }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { ps5.odpojit() }
        case .konec(let duvod):
            Text(duvod).foregroundColor(.red)
            Button(Texty.t("ps5_pripojit")) { ps5.pripojit() }
        }
    }
}
