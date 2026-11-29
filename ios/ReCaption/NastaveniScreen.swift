// Stránka Nastavení (⚙, díl 4, začátek): zatím jen jazyk aplikace – zbytek (televize, Experimentální…)
// přijde, až budou hotové věci, které nastavuje (viz ios/CTI-ME.md).

import SwiftUI
import Jadro

@MainActor
final class GameListModel: ObservableObject {
    @Published var verze = Int(GameListBridge.shared.verze())
    @Published var pocet = Int(GameListBridge.shared.pocetHer())
    @Published var aktualizuje = false

    func aktualizovat() {
        aktualizuje = true
        DispatchQueue.global(qos: .utility).async { [weak self] in
            _ = GameList.stahnoutSynchronne()
            DispatchQueue.main.async {
                self?.verze = Int(GameListBridge.shared.verze())
                self?.pocet = Int(GameListBridge.shared.pocetHer())
                self?.aktualizuje = false
            }
        }
    }
}

struct NastaveniScreen: View {
    @ObservedObject var appModel: Model
    @StateObject private var hry = GameListModel()
    @State private var pruvodce = false
    @ObservedObject private var snimky = ZaznamSnimku.shared
    @State private var snimkyDomu = ZaznamSnimku.naDomu
    @State private var autoHlaseni = true
    /// Jen kvůli překreslení po přepnutí sbírání replik (hodnota je v UserDefaults).
    @State private var repliky = false

    private var jazyky: [(kod: String, nazev: String)] {
        ReCaptionJadro.shared.languages().map {
            let d = $0.split(separator: "|", maxSplits: 1).map(String.init)
            return (d.first ?? "", d.count > 1 ? d[1] : $0)
        }
    }

    var body: some View {
        Form {
            Section(Texty.t("nastaveni_jazyk")) {
                Picker(Texty.t("nastaveni_jazyk"), selection: Binding(
                    get: { Texty.jazyk },
                    set: { appModel.zmenitJazyk($0) }
                )) {
                    ForEach(jazyky, id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
                .pickerStyle(.navigationLink)
            }

            Section {
                Button(Texty.t("pr_znovu")) { pruvodce = true }
            }

            // typ TV: LG / Samsung / Android TV jen zobrazuje / Android TV čte sama (TypTv.swift)
            Section { TypTvVolba(); TypTvPopis() }

            // Nahrání ReCaptionu do TV LG ve vývojářském režimu (jako LgInstallActivity na Androidu)
            Section {
                NavigationLink(Texty.t("lg_open"), destination: LgNahraniScreen())
                // ReCaption TV do Android TV přes ladění po síti (jako AtvInstallActivity na Androidu)
                NavigationLink(Texty.t("at_open"), destination: AtvNahraniScreen())
            }

            HlaseniSekce(appModel: appModel)
            // odpovědi vývojáře na odeslaná hlášení (i přečtené) – jen když nějaká je
            OdpovediSekce(appModel: appModel)

            // pro vývojáře: hlášení o stavu ke stažení z počítače ve stejné síti (2 h, jako Android)
            ZaznamVSitiSekce()

            // automatické hlášení vybraných chyb (jako Android: výchozí zapnuto, opakované výpadky spojení)
            Section {
                Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "asend_row"), isOn: Binding(
                    get: { UserDefaults.standard.object(forKey: "auto_hlaseni") as? Bool ?? true },
                    set: { UserDefaults.standard.set($0, forKey: "auto_hlaseni"); autoHlaseni = $0 }))
            }

            // Záznam snímků ze hry (jako Android: ⚙ → Experimentální → Snímky na Domů, výchozí vypnuto)
            Section {
                Toggle(Texty.t("sn_domu"), isOn: Binding(get: { ZaznamSnimku.naDomu },
                                                         set: { ZaznamSnimku.naDomu = $0; snimkyDomu = $0 }))
                if !snimky.davky.isEmpty {
                    NavigationLink(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "snap_row"), destination: UlozitSnimkyScreen())
                    Button(Texty.t("sn_smazat", "\(snimky.davky.count)"), role: .destructive) {
                        for d in snimky.davky { snimky.smazat(d) }
                    }
                }
            } footer: {
                Text(Texty.t("sn_help")).font(.footnote)
            }

            // Sbírání replik ze hry (jako Android): výchozí zapnuto, popis ln_help ze společných textů
            Section {
                Toggle(Texty.t("ln_row"), isOn: Binding(get: { Repliky.zapnuto },
                                                        set: { Repliky.zapnuto = $0; repliky.toggle() }))
                if Repliky.zapnuto {
                    Text(Texty.t("ln_status").replacingOccurrences(of: "%n", with: "\(Repliky.pocet)")
                        .replacingOccurrences(of: "%p", with: "\(Repliky.kOdeslani)"))
                        .font(.footnote).foregroundColor(.secondary)
                }
            } footer: {
                Text(Texty.t("ln_help")).font(.footnote)
            }

            // Statistika a Historie (jako ⚙ → Čtení a překlad na Androidu)
            StatistikaSekce()

            Section(Texty.t("hry_sekce")) {
                HStack {
                    Text(Texty.t("hry_seznam", hry.verze, hry.pocet))
                    Spacer()
                    if hry.aktualizuje { ProgressView() }
                }
                Button(Texty.t("hry_aktualizovat")) { hry.aktualizovat() }
                    .disabled(hry.aktualizuje)
            }

            // AGPL-3.0 (§5d): licence, bez záruky, zdrojový kód – jako ⚙ → Obecné „Licence a zdrojový kód“ na Androidu
            Section {
                NavigationLink(Texty.t("lic_row"), destination: LicenceScreen())
            }

            Section {
                Text(Texty.t("ver", appModel.verze))
                    .foregroundColor(.secondary)
            }
        }
        .navigationTitle(Texty.t("nastaveni_nadpis"))
        .fullScreenCover(isPresented: $pruvodce) {
            Pruvodce(model: appModel) {
                UserDefaults.standard.set(true, forKey: PruvodceStav.klic)
                pruvodce = false
            }
        }
    }
}

/// Licence a zdrojový kód (texty lic_row / lic_text jako na Androidu); adresy jdou otevřít klepnutím.
struct LicenceScreen: View {
    var body: some View {
        ScrollView {
            Text(LicenceScreen.sOdkazy(Texty.t("lic_text")))
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding()
        }
        .navigationTitle(Texty.t("lic_row"))
    }

    static func sOdkazy(_ text: String) -> AttributedString {
        var a = AttributedString(text)
        for adresa in ["github.com/ReCaptionAS/ReCaption", "recaption.pages.dev/licence.html"] {
            if let r = a.range(of: adresa), let url = URL(string: "https://" + adresa) { a[r].link = url }
        }
        return a
    }
}
