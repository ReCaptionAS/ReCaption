// Průvodce prvním spuštěním (díl 4) – stejné hlavní kroky jako průvodce na Androidu pro telefon jako čtečku pro TV LG / Samsung:
// Jazyky · TV · Konzole · Překlad · Hotovo. Jen tlačítka Pokračovat / Zpět (žádné odškrtávání „Hotovo“ – zásady průvodce),
// kroky, které se dají zjistit (TV připojená, PS5 spárovaná, offline jazyk), ukazují stav tečkou. Ukáže se jednou
// (UserDefaults „pruvodce_hotovo“), znovu ho jde otevřít v Nastavení. Zkouška v simulátoru (-zkouska) ho přeskočí.

import SwiftUI
import Jadro

private let zluta = Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255)
private let zelena = Color(red: 0.36, green: 0.80, blue: 0.45)
private let oranzova = Color(red: 0.98, green: 0.62, blue: 0.25)
private let seda = Color(white: 0.55)
private let pozadi = Color(red: 20 / 255, green: 23 / 255, blue: 29 / 255)

enum PruvodceStav {
    static let klic = "pruvodce_hotovo"
    /// Má se průvodce ukázat? (ne po dokončení a ne při zkoušce v simulátoru)
    static var ukazat: Bool {
        !UserDefaults.standard.bool(forKey: klic) && !ProcessInfo.processInfo.arguments.contains("-zkouska")
    }
}

struct Pruvodce: View {
    @ObservedObject var model: Model
    @ObservedObject private var ps5 = Ps5Model.shared
    let hotovo: () -> Void

    @State private var krok = 0
    @AppStorage("jazyk_prekladu") private var jazykPrekladu = ""
    @State private var offline: OfflinePreklad.Stav?

    private let pocet = 5

    private var jazykyAplikace: [(kod: String, nazev: String)] {
        ReCaptionJadro.shared.languages().map {
            let d = $0.split(separator: "|", maxSplits: 1).map(String.init)
            return (d.first ?? "", d.count > 1 ? d[1] : $0)
        }
    }

    private var jazykyPrekladu: [(kod: String, nazev: String)] {
        ReCaptionJadro.shared.targetLanguages().map {
            let d = $0.split(separator: "|", maxSplits: 1).map(String.init)
            return (d.first ?? "", d.count > 1 ? d[1] : $0)
        }
    }

    private var cil: String { jazykPrekladu.isEmpty ? Texty.vychoziPreklad : jazykPrekladu }

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                // „Krok 2 z 5“ s pruhem na dílky (ui.steps na Androidu)
                Text(Texty.t("pr_krok", krok + 1, pocet)).font(.footnote).foregroundColor(seda)
                HStack(spacing: 4) {
                    ForEach(0..<pocet, id: \.self) { i in
                        Capsule().fill(i <= krok ? zluta : Color(white: 0.25)).frame(height: 6)
                    }
                }
                Text(Texty.t("pr_n\(krok)")).font(.title2.bold()).foregroundColor(.white)

                ScrollView {
                    VStack(alignment: .leading, spacing: 14) { obsah }
                        .frame(maxWidth: .infinity, alignment: .leading)
                }

                HStack(spacing: 10) {
                    if krok > 0 {
                        Button { krok -= 1 } label: {
                            Text(Texty.t("pr_zpet")).frame(maxWidth: .infinity, minHeight: 52)
                                .background(Color(white: 0.2)).foregroundColor(.white).cornerRadius(12)
                        }
                    }
                    Button {
                        if krok + 1 < pocet { krok += 1 } else { hotovo() }
                    } label: {
                        Text(Texty.t(krok + 1 < pocet ? "pr_dal" : "pr_hotovo")).font(.headline)
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(zluta).foregroundColor(.black).cornerRadius(12)
                    }
                    .accessibilityIdentifier("wnext")
                }
            }
            .padding(20)
            .background(pozadi.ignoresSafeArea())
            .task(id: "\(krok)|\(cil)") {
                if krok == 3 { offline = await OfflinePreklad.stav(kod: cil) }
            }
        }
    }

    @ViewBuilder private var obsah: some View {
        switch krok {
        case 0:
            Text(Texty.t("pr_t0")).foregroundColor(seda)
            radekVolby(Texty.t("nastaveni_jazyk")) {
                Picker(Texty.t("nastaveni_jazyk"), selection: Binding(get: { Texty.jazyk }, set: { model.zmenitJazyk($0) })) {
                    ForEach(jazykyAplikace, id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
            }
            radekVolby(Texty.t("titulky_jazyk")) {
                Picker(Texty.t("titulky_jazyk"), selection: Binding(get: { cil }, set: { jazykPrekladu = $0 })) {
                    ForEach(jazykyPrekladu, id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
            }
        case 1:
            Text(Texty.t("pr_t1")).foregroundColor(seda)
            radekVolby(Texty.t("tv_type")) { TypTvVolba().labelsHidden() }
            TypTvPopis()
            if model.tv.pripojeno > 0 {
                Bod(barva: zelena, text: (model.tv.televize.first?.nazev ?? "TV") + " · " + Texty.t("tv_st_on"))
                Button(Texty.t("test")) { model.zkusebniVeta() }.foregroundColor(zluta)
            } else {
                Bod(barva: oranzova, text: "TV · " + Texty.t("tv_st_off"))
                ProgressView().progressViewStyle(.linear).tint(oranzova.opacity(0.5)).padding(.leading, 22)
            }
        case 2:
            Text(Texty.t("pr_t2")).foregroundColor(seda)
            if let host = ps5.host {
                Bod(barva: zelena, text: Texty.t("home_ps5_paired", host.nazev.isEmpty ? "PS5" : host.nazev))
            } else {
                Bod(barva: oranzova, text: Texty.t("home_ps5_none"))
                NavigationLink(destination: Ps5Screen(appModel: model)) {
                    Text(Texty.t("home_parovat") + " ›").foregroundColor(zluta)
                }
            }
        case 3:
            Text(Texty.t("pr_t3")).foregroundColor(seda)
            switch offline {
            case .pripraveno: Bod(barva: zelena, text: Texty.t("off_ok"))
            case .kestazeni:
                Bod(barva: oranzova, text: Texty.t("off_ke_stazeni"))
                Button(Texty.t("off_stahnout")) { Task { await OfflinePreklad.shared.pripravit() } }.foregroundColor(zluta)
            case .neumi: Bod(barva: oranzova, text: Texty.t("off_neumi"))
            case .staryIos: Bod(barva: oranzova, text: Texty.t("off_stary"))
            case nil: ProgressView()
            }
            NavigationLink(destination: TitulkyScreen()) {
                Text(Texty.t("deepl_sekce") + " ›").foregroundColor(zluta)
            }
        default:
            Text(Texty.t("pr_t4")).foregroundColor(seda)
        }
    }

    private func radekVolby<V: View>(_ nazev: String, @ViewBuilder _ volba: () -> V) -> some View {
        HStack {
            Text(nazev).foregroundColor(.white)
            Spacer()
            volba().tint(zluta)
        }
        .padding(.vertical, 10).padding(.horizontal, 14)
        .background(Color(white: 0.16)).cornerRadius(12)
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
