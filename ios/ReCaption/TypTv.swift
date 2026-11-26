// Typ TV na iPhonu (díl 4, 26. 11. 2026) – jako Prefs.tvType na Androidu, ale jen pro to, co iPhone dělá:
//  - TV LG / TV Samsung: aplikace ReCaption v TV, iPhone čte a posílá (jako dosud),
//  - Android TV (jen zobrazuje): ReCaption TV v režimu Jen zobrazovat (core/DisplayClient.kt) – iPhone čte a posílá
//    stejnými zprávami jako do TV LG, TV se k iPhonu připojí sama (TvServer, platforma „recaption“),
//  - Android TV (čte sama): celá ReCaption TV čte titulky sama, iPhone jen pomáhá s nastavením – stránka z TV
//    (čtvereček v ⚙ → Obecné → Nastavit z telefonu) v Safari, přihlášení účtem v aplikaci (PomocnikPrihlaseni).
// Volba nic nepřepíná, jen popisuje (krátký řádek na Domů, popis v Nastavení a v průvodci). Nezvolený = „TV“ jako dřív.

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

/// Výběr typu TV (Nastavení a průvodce).
struct TypTvVolba: View {
    @AppStorage(TypTv.klic) private var ulozeny = ""

    var body: some View {
        Picker(Texty.t("tv_type"), selection: $ulozeny) {
            if TypTv(rawValue: ulozeny) == nil { Text("–").tag(ulozeny) }
            ForEach(TypTv.allCases) { Text($0.nazev).tag($0.rawValue) }
        }
        .accessibilityIdentifier("typtv")
    }
}

/// Popis zvolené Android TV pod výběrem (u LG / Samsungu nic).
struct TypTvPopis: View {
    @AppStorage(TypTv.klic) private var ulozeny = ""

    var body: some View {
        if let popis = TypTv(rawValue: ulozeny)?.popis {
            Text(popis).font(.footnote).foregroundColor(Color(white: 0.55))
        }
    }
}
