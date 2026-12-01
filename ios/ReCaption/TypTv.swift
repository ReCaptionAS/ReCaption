// Typ TV na iPhonu (díl 4, 26. 11. 2026) – jako Prefs.tvType na Androidu, ale jen pro to, co iPhone dělá:
//  - TV LG / TV Samsung: aplikace ReCaption v TV, iPhone čte a posílá (jako dosud),
//  - Android TV (jen zobrazuje): ReCaption TV v režimu Jen zobrazovat (core/DisplayClient.kt) – iPhone čte a posílá
//    stejnými zprávami jako do TV LG, TV se k iPhonu připojí sama (TvServer, platforma „recaption“),
//  - Android TV (čte sama): celá ReCaption TV čte titulky sama, iPhone jen pomáhá s nastavením – stránka z TV
//    (čtvereček v ⚙ → Obecné → Nastavit z telefonu) v Safari, přihlášení účtem v aplikaci (PomocnikPrihlaseni).
// Volba nic nepřepíná, jen popisuje (krátký řádek na Domů, popis v Nastavení a v průvodci). Nezvolený = „TV“ jako dřív.
// Od 1. 12. 2026 v Nastavení: TV LG / Samsung / Android TV a u Android TV dvě možnosti s jednou větou (Samostatně / Jen
// zobrazovat); u Samostatně vstup do Nastavení TV z iPhonu (NastaveniTv.swift).

import SwiftUI
import Jadro

enum TypTv: String, CaseIterable, Identifiable {
    case lg
    case samsung
    case androidZobrazuje = "android_display"
    case androidCte = "android"

    static let klic = "typ_tv"
    var id: String { rawValue }

    static var ulozeny: TypTv? {
        UserDefaults.standard.string(forKey: klic).flatMap(TypTv.init(rawValue:))
    }

    /// Název v nabídce – společné texty Androidu (tv_type_…), „čte sama“ jen iPhone.
    var nazev: String {
        switch self {
        case .lg: return Texty.t("tv_type_lg")
        case .samsung: return Texty.t("tv_type_samsung")
        case .androidZobrazuje: return Texty.t("tv_type_android_display")
        case .androidCte: return Texty.t("atv_cte")
        }
    }

    /// Krátké jméno do stavového řádku na Domů („TV LG · nepřipojeno“).
    var kratky: String {
        switch self {
        case .lg: return "TV LG"
        case .samsung: return "TV Samsung"
        case .androidZobrazuje, .androidCte: return "Android TV"
        }
    }

    /// Popis pod volbou (jen u Android TV – u LG / Samsungu je postup v Nahrání do TV a v Nápovědě).
    var popis: String? {
        switch self {
        case .androidZobrazuje: return Texty.t("atv_zobr_d")
        case .androidCte: return Texty.t("atv_cte_d")
        default: return nil
        }
    }
}

/// Výběr typu TV (Nastavení): TV LG / TV Samsung / Android TV. U Android TV hned pod tím dvě jasné možnosti, jak s ní
/// iPhone pracuje, každá s jednou větou (1. 12. 2026, převzato od Slávy): Samostatně (TV box čte sám, iPhone ho jen nastaví)
/// a Jen zobrazovat (iPhone čte, TV ukazuje). Uložené hodnoty zůstávají („android“ / „android_display“).
struct TypTvVolba: View {
    @AppStorage(TypTv.klic) private var ulozeny = ""

    private var typ: TypTv? { TypTv(rawValue: ulozeny) }
    private var android: Bool { typ == .androidCte || typ == .androidZobrazuje }

    var body: some View {
        Picker(Texty.t("tv_type"), selection: Binding(
            get: { android ? "android_tv" : ulozeny },
            set: { v in
                if v == "android_tv" { if !android { ulozeny = TypTv.androidCte.rawValue } } else { ulozeny = v }
            })) {
            if typ == nil { Text("–").tag(ulozeny) }
            Text(TypTv.lg.nazev).tag(TypTv.lg.rawValue)
            Text(TypTv.samsung.nazev).tag(TypTv.samsung.rawValue)
            Text("Android TV").tag("android_tv")
        }
        .accessibilityIdentifier("typtv")
        if android {
            moznost(.androidCte, nazev: Texty.t("atv_sam"), veta: Texty.t("atv_sam_d"))
            moznost(.androidZobrazuje, nazev: Texty.t("atv_zobr"), veta: Texty.t("atv_zobr_kr"))
        }
    }

    private func moznost(_ t: TypTv, nazev: String, veta: String) -> some View {
        Button { ulozeny = t.rawValue } label: {
            HStack(alignment: .center, spacing: 12) {
                Image(systemName: typ == t ? "largecircle.fill.circle" : "circle")
                    .foregroundColor(typ == t ? .accentColor : .secondary)
                VStack(alignment: .leading, spacing: 2) {
                    Text(nazev).foregroundColor(.primary)
                    Text(veta).font(.footnote).foregroundColor(.secondary)
                }
                Spacer(minLength: 0)
            }
        }
        .accessibilityIdentifier("typtv_" + t.rawValue)
        .accessibilityAddTraits(typ == t ? .isSelected : [])
    }
}

/// Pod výběrem: u „Samostatně“ vstup do Nastavení TV z iPhonu (všechno, co jde nastavit v TV), u „Jen zobrazovat“ co
/// zvolit v TV. U LG / Samsungu nic.
struct TypTvPopis: View {
    @AppStorage(TypTv.klic) private var ulozeny = ""

    var body: some View {
        switch TypTv(rawValue: ulozeny) {
        case .androidCte:
            NavigationLink(destination: NastaveniTvScreen()) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(Texty.t("ntv_otevrit"))
                    Text(Texty.t("ntv_otevrit_d")).font(.footnote).foregroundColor(.secondary)
                }
            }
            .accessibilityIdentifier("ntv_otevrit")
        case .androidZobrazuje:
            Text(Texty.t("atv_zobr_d")).font(.footnote).foregroundColor(Color(white: 0.55))
        default:
            EmptyView()
        }
    }
}
