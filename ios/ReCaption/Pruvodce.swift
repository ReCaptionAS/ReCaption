// Průvodce prvním spuštěním – stejné hlavní kroky jako průvodce na Androidu (MainActivity wizardGroups) a na webu:
// Jazyky · Zařízení a TV · Konzole · Překlad · Připojení · Hotovo. Kroky, podkroky, texty a klipy bere ze společné
// šablony (core/Pruvodce.kt přes PruvodceIphone v ios/jadro), ať se iPhone, Android a web nerozjíždějí; vlastní jsou
// jen ovládací prvky (jazyky, typ TV, offline jazyk, DeepL, spárování PS5 přímo v průvodci). Pod každým podkrokem
// s klipem řádek „▶ Video k tomuto kroku“ (pomoc/videa/kroky.json). Ukáže se jednou (UserDefaults „pruvodce_hotovo“),
// znovu ho jde otevřít v Nastavení. Zkouška v simulátoru (-zkouska) ho přeskočí; `-pruvodce N` ho otevře na kroku N (snímky).

import SwiftUI
import AVKit
import Jadro

private let zluta = Color(red: 242 / 255, green: 193 / 255, blue: 78 / 255)
private let zelena = Color(red: 0.36, green: 0.80, blue: 0.45)
private let oranzova = Color(red: 0.98, green: 0.62, blue: 0.25)
private let seda = Color(white: 0.55)
private let pozadi = Color(red: 20 / 255, green: 23 / 255, blue: 29 / 255)
private let karta = Color(white: 0.13)

enum PruvodceStav {
    static let klic = "pruvodce_hotovo"
    private static var argumenty: [String] { ProcessInfo.processInfo.arguments }

    /// Má se průvodce ukázat? (ne po dokončení a ne při zkoušce v simulátoru; `-pruvodce` vždy – snímky ze simulátoru)
    static var ukazat: Bool {
        if argumenty.contains("-pruvodce") { return true }
        return !UserDefaults.standard.bool(forKey: klic) && !argumenty.contains("-zkouska")
    }

    /// Krok, na kterém se otevře (`-pruvodce N`), jinak první.
    static var prvniKrok: Int {
        guard let i = argumenty.firstIndex(of: "-pruvodce"), i + 1 < argumenty.count else { return 0 }
        return Int(argumenty[i + 1]) ?? 0
    }
}

/// Seznam klipů (pomoc/videa/kroky.json) – stáhne se jednou za běh aplikace; bez něj se řádky s videem neukážou.
@MainActor
final class PruvodceKlipy: ObservableObject {
    static let shared = PruvodceKlipy()
    @Published private(set) var klipy: Set<String> = []
    private(set) var jenCesky: Set<String> = []
    private var stahuje = false

    func nacist() async {
        guard klipy.isEmpty, !stahuje, let url = URL(string: PruvodceIphone.shared.seznamKlipu()) else { return }
        stahuje = true
        defer { stahuje = false }
        guard let (data, _) = try? await URLSession.shared.data(from: url),
              let json = String(data: data, encoding: .utf8) else { return }
        jenCesky = Set(PruvodceIphone.shared.jenCesky(json: json))
        klipy = Set(PruvodceIphone.shared.klipy(json: json))
    }

    /// První kandidát ze šablony, který v seznamu je.
    func klip(_ kandidati: [String]) -> String? { kandidati.first { klipy.contains($0) } }

    func adresa(_ id: String) -> URL? {
        URL(string: PruvodceIphone.shared.video(id: id, lang: Texty.jazyk, jenCesky: jenCesky.contains(id)))
    }
}

private struct Klip: Identifiable { let id: String }

struct Pruvodce: View {
    @ObservedObject var model: Model
    @ObservedObject private var ps5 = Ps5Model.shared
    @ObservedObject private var klipy = PruvodceKlipy.shared
    let hotovo: () -> Void

    @State private var krok = PruvodceStav.prvniKrok
    @AppStorage("jazyk_prekladu") private var jazykPrekladu = ""
    @AppStorage(JazykTitulku.klic) private var zdroj = "en"
    /// Typ TV v průvodci (lg / samsung / atv_display); prázdné = podle připojené TV, jinak LG.
    @AppStorage("pruvodce_tv") private var tvVolba = ""
    /// Chce i DeepL („ano“ / „ne“); prázdné = podle toho, jestli je uložený klíč.
    @AppStorage("pruvodce_deepl") private var deeplVolba = ""
    /// Konzole jako na stránce Konzole (KonzoleVolba): „ps“ / „xbox“ – podle ní šablona ukáže kroky PS5 nebo Xboxu.
    @AppStorage(Konzole.klic) private var konzole = "ps"
    @State private var offline: OfflinePreklad.Stav?
    @State private var video: Klip?

    private var jazyk: String { _ = model.jazykVerze; return Texty.jazyk }

    private var cil: String { jazykPrekladu.isEmpty ? Texty.vychoziPreklad : jazykPrekladu }

    private var tv: String {
        if !tvVolba.isEmpty { return tvVolba }
        switch model.tv.televize.first?.platforma {
        case "tizen": return "samsung"
        case "recaption": return "atv_display"
        default: return "lg"
        }
    }

    private var deepl: Bool { deeplVolba == "ano" || (deeplVolba.isEmpty && !ps5.deeplKlic.isEmpty) }

    private var kroky: [IphoneKrok] { PruvodceIphone.shared.kroky(tv: tv, deepl: deepl, xbox: konzole == "xbox", lang: jazyk) }

    var body: some View {
        let vse = kroky
        let i = min(max(krok, 0), max(vse.count - 1, 0))
        let k = vse.isEmpty ? nil : vse[i]
        let hlavnich = vse.filter { $0.id != "hotovo" }.count
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                // „Krok 2 z 5“ s pruhem na dílky (ui.steps na Androidu); Hotovo mimo počet jako na Androidu
                if let k, k.id != "hotovo" {
                    Text(Texty.t("pr_krok", i + 1, hlavnich)).font(.footnote).foregroundColor(seda)
                    HStack(spacing: 4) {
                        ForEach(0..<hlavnich, id: \.self) { d in
                            Capsule().fill(d <= i ? zluta : Color(white: 0.25)).frame(height: 6)
                        }
                    }
                }
                Text(k?.nazev ?? "").font(.title2.bold()).foregroundColor(.white)

                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        if let k {
                            ovladani(k.id)
                            ForEach(Array(k.podkroky.enumerated()), id: \.offset) { n, p in
                                PodkrokKarta(podkrok: p, sNadpisem: !(n == 0 && p.nazev == k.nazev), klip: klipy.klip(p.klipy)) {
                                    video = Klip(id: $0)
                                }
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }

                HStack(spacing: 10) {
                    if i > 0 {
                        Button { krok = i - 1 } label: {
                            Text(Texty.t("pr_zpet")).frame(maxWidth: .infinity, minHeight: 52)
                                .background(Color(white: 0.2)).foregroundColor(.white).cornerRadius(12)
                        }
                    }
                    Button {
                        if i + 1 < vse.count { krok = i + 1 } else { hotovo() }
                    } label: {
                        Text(Texty.t(i + 1 < vse.count ? "pr_dal" : "pr_hotovo")).font(.headline)
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(zluta).foregroundColor(.black).cornerRadius(12)
                    }
                    .accessibilityIdentifier("wnext")
                }
            }
            .padding(20)
            .background(pozadi.ignoresSafeArea())
            .task { await klipy.nacist() }
            .task(id: "\(k?.id ?? "")|\(cil)") {
                if k?.id == "preklad" || k?.id == "hotovo" { offline = await OfflinePreklad.stav(kod: cil) }
                // Připojení: PS5 se zkusí najít sama (jako autoFindPs5 na Androidu)
                if k?.id == "pripojeni", ps5.ucet != nil, ps5.host == nil, ps5.adresa.isEmpty, !ps5.hledaniHotovo { ps5.najitPs5() }
            }
            .sheet(item: $video) { v in PruvodceVideo(adresa: klipy.adresa(v.id)) }
        }
    }

    // ---------------- ovládací prvky kroků ----------------

    @ViewBuilder private func ovladani(_ id: String) -> some View {
        switch id {
        case "jazyky": jazyky
        case "zarizeni": zarizeni
        case "konzole": konzoleVolba
        case "preklad": preklad
        case "pripojeni": PruvodceParovani(ps5: ps5)
        case "hotovo": souhrn
        default: EmptyView()
        }
    }

    private func dvojice(_ seznam: [String]) -> [(kod: String, nazev: String)] {
        seznam.map {
            let d = $0.split(separator: "|", maxSplits: 1).map(String.init)
            return (d.first ?? "", d.count > 1 ? d[1] : $0)
        }
    }

    private var jazyky: some View {
        VStack(spacing: 8) {
            radekVolby(Texty.t("nastaveni_jazyk")) {
                Picker(Texty.t("nastaveni_jazyk"), selection: Binding(get: { Texty.jazyk }, set: { model.zmenitJazyk($0) })) {
                    ForEach(dvojice(ReCaptionJadro.shared.languages()), id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
            }
            radekVolby(Texty.t("l_src_lang")) {
                Picker(Texty.t("l_src_lang"), selection: $zdroj) {
                    ForEach(dvojice(ReCaptionJadro.shared.zdroje(cilKod: cil)), id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
            }
            radekVolby(Texty.t("titulky_jazyk")) {
                Picker(Texty.t("titulky_jazyk"), selection: Binding(get: { cil }, set: { jazykPrekladu = $0 })) {
                    ForEach(dvojice(ReCaptionJadro.shared.targetLanguages()), id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
            }
        }
    }

    private var zarizeni: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(TextyPruvodce.t("pr_tv_otazka")).foregroundColor(seda)
            ForEach(["lg", "samsung", "atv_display"], id: \.self) { v in
                Volba(nazev: PruvodceIphone.shared.volba(klic: "tv", v: v, tv: tv, lang: jazyk), vybrana: tv == v) { tvVolba = v }
            }
            if model.tv.pripojeno > 0 {
                Bod(barva: zelena, text: (model.tv.televize.first?.nazev ?? "TV") + " · " + Texty.t("tv_st_on"))
                Button(Texty.t("test")) { model.zkusebniVeta() }.foregroundColor(zluta).padding(.leading, 22)
            } else {
                Bod(barva: oranzova, text: "TV · " + Texty.t("tv_st_off"))
                ProgressView().progressViewStyle(.linear).tint(oranzova.opacity(0.5)).padding(.leading, 22)
            }
            // Nahrání do TV dělá vlastní obrazovka (LgNahrani.swift); Android TV jako zobrazovač a Samsung zatím jen podle
            // podkroků šablony – až bude obrazovka nahrání do Android TV z iPhonu, odkaz patří sem.
            if tv == "lg" {
                NavigationLink(destination: LgNahraniScreen()) {
                    Text(Texty.t("lg_open") + " ›").foregroundColor(zluta)
                }
            }
            // Android TV jako zobrazovač: ReCaption TV z iPhonu po síti (AtvNahrani.swift), spustí se jako zobrazovač
            if tv == "atv_display" {
                NavigationLink(destination: AtvNahraniScreen(zobrazovac: true)) {
                    Text(Texty.t("at_open") + " ›").foregroundColor(zluta)
                }
            }
        }
    }

    /// Konzole: PS5 / Xbox jako na stránce Konzole; Xbox se přihlašuje tady (krok Připojení má jen PS5 – šablona).
    private var konzoleVolba: some View {
        VStack(alignment: .leading, spacing: 10) {
            KonzoleVolba()
            if konzole == "xbox" {
                NavigationLink(destination: XboxScreen(appModel: model)) {
                    Text(Texty.t("c_xbox") + " ›").foregroundColor(zluta)
                }
            }
        }
    }

    private var preklad: some View {
        VStack(alignment: .leading, spacing: 10) {
            offlineStav
            ForEach(["ne", "ano"], id: \.self) { v in
                Volba(nazev: PruvodceIphone.shared.volba(klic: "dl", v: v, tv: tv, lang: jazyk), vybrana: deepl == (v == "ano")) { deeplVolba = v }
            }
            if deepl {
                Bod(barva: ps5.deeplKlic.isEmpty ? oranzova : zelena,
                    text: TextyPruvodce.t(ps5.deeplKlic.isEmpty ? "pr_deepl_ne" : "pr_deepl_ano"))
                NavigationLink(destination: TitulkyScreen()) {
                    Text(Texty.t("deepl_sekce") + " ›").foregroundColor(zluta)
                }
            }
        }
    }

    @ViewBuilder private var offlineStav: some View {
        switch offline {
        case .pripraveno: Bod(barva: zelena, text: Texty.t("off_ok"))
        case .kestazeni:
            Bod(barva: oranzova, text: Texty.t("off_ke_stazeni"))
            Button(Texty.t("off_stahnout")) { Task { await OfflinePreklad.shared.pripravit() } }
                .foregroundColor(zluta).padding(.leading, 22)
        case .neumi: Bod(barva: oranzova, text: Texty.t("off_neumi"))
        case .staryIos: Bod(barva: oranzova, text: Texty.t("off_stary"))
        case nil: ProgressView()
        }
    }

    /// Hotovo: krátký stav toho, co je nastavené (jako Domů).
    private var souhrn: some View {
        VStack(alignment: .leading, spacing: 10) {
            if model.tv.pripojeno > 0 {
                Bod(barva: zelena, text: (model.tv.televize.first?.nazev ?? "TV") + " · " + Texty.t("tv_st_on"))
            } else {
                Bod(barva: oranzova, text: "TV · " + Texty.t("tv_st_off"))
            }
            if konzole != "xbox" {
                if let host = ps5.host {
                    Bod(barva: zelena, text: Texty.t("home_ps5_paired", host.nazev.isEmpty ? "PS5" : host.nazev))
                } else {
                    Bod(barva: oranzova, text: Texty.t("home_ps5_none"))
                }
            }
            offlineStav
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

// ---------------- Připojení: spárování PS5 přímo v průvodci ----------------

/// Účet pro ReCaption a spárování s PS5 – stejné kroky jako stránka Konzole (Ps5Model), jen v průvodci.
private struct PruvodceParovani: View {
    @ObservedObject var ps5: Ps5Model
    @State private var prihlaseni = false

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            // chyba nahoře (zásady vzhledu)
            if let chyba = ps5.chyba { Text(chyba).foregroundColor(.red) }

            if let ucet = ps5.ucet {
                Bod(barva: zelena, text: Texty.t("ps5_ucet_pouzit", ucet.jmeno))
                if ps5.host == nil {
                    Button(Texty.t("ps5_jiny_ucet")) { ps5.jinyUcet() }.font(.footnote).foregroundColor(zluta).padding(.leading, 22)
                }
            } else if ps5.probihaPrihlaseni {
                HStack { ProgressView(); Text(Texty.t("ps5_prihlasovani")).foregroundColor(.white) }
            } else {
                Bod(barva: oranzova, text: Texty.t("ps5_sekce_ucet"))
                Tlacitko(Texty.t("ps5_prihlasit")) { prihlaseni = true }
            }

            if ps5.ucet != nil {
                if let host = ps5.host {
                    Bod(barva: zelena, text: Texty.t("ps5_sparovano", host.nazev.isEmpty ? host.ip : host.nazev))
                } else {
                    pole(Texty.t("ps5_adresa"), text: $ps5.adresa, klavesnice: .numbersAndPunctuation)
                    if ps5.hledaPs5 {
                        HStack { ProgressView(); Text(Texty.t("ps5_hledam")).foregroundColor(.white) }
                    } else {
                        Button(Texty.t("ps5_najit")) { ps5.najitPs5() }.foregroundColor(zluta)
                    }
                    if ps5.nalezenePs5.count > 1 {
                        ForEach(ps5.nalezenePs5, id: \.ip) { n in
                            Volba(nazev: n.nazev + " · " + n.ip, vybrana: ps5.adresa == n.ip) { ps5.adresa = n.ip }
                        }
                    } else if ps5.hledaniHotovo, ps5.nalezenePs5.isEmpty, !ps5.hledaPs5 {
                        Bod(barva: oranzova, text: Texty.t("ps5_nenalezena"))
                    }
                    pole(Texty.t("ps5_kod"), text: $ps5.kod, klavesnice: .numberPad)
                    if ps5.probihaParovani {
                        HStack { ProgressView(); Text(Texty.t("ps5_parovani_probiha")).foregroundColor(.white) }
                        Button(Texty.t("ps5_zrusit")) { ps5.zrusitParovani() }.foregroundColor(zluta)
                    } else {
                        Tlacitko(Texty.t("ps5_sparovat")) { ps5.sparovat() }
                    }
                }
            }
        }
        .sheet(isPresented: $prihlaseni) {
            PruvodcePrihlaseni { kod in ps5.prihlasitHotovo(kod) }
        }
    }

    private func pole(_ nazev: String, text: Binding<String>, klavesnice: UIKeyboardType) -> some View {
        TextField(nazev, text: text)
            .keyboardType(klavesnice)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .padding(.vertical, 10).padding(.horizontal, 14)
            .background(Color(white: 0.16)).cornerRadius(12)
            .foregroundColor(.white)
    }
}

/// Přihlášení Sony (PrihlaseniView, WKWebView) v průvodci.
private struct PruvodcePrihlaseni: UIViewControllerRepresentable {
    let naKod: (String) -> Void

    func makeUIViewController(context: Context) -> PrihlaseniView {
        let vc = PrihlaseniView()
        vc.naKod = naKod
        return vc
    }

    func updateUIViewController(_ uiViewController: PrihlaseniView, context: Context) {}
}

// ---------------- prvky ----------------

/// Podkrok ze šablony: název, kde se dělá, body a řádek s videem.
private struct PodkrokKarta: View {
    let podkrok: IphonePodkrok
    let sNadpisem: Bool
    let klip: String?
    let prehrat: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if sNadpisem {
                Text(podkrok.nazev).font(.headline).foregroundColor(.white)
            }
            if !podkrok.kde.isEmpty {
                Text(podkrok.kde).font(.footnote).foregroundColor(seda)
            }
            if let klip {
                Button { prehrat(klip) } label: {
                    Text("▶ " + Texty.t("vs_row")).foregroundColor(zluta)
                }
                .accessibilityIdentifier("wvideo")
            }
            ForEach(Array(podkrok.radky.enumerated()), id: \.offset) { _, r in
                switch r.druh {
                case "ol":
                    HStack(alignment: .top, spacing: 8) {
                        Text("\(r.cislo).").foregroundColor(zluta).frame(minWidth: 18, alignment: .trailing)
                        Text(r.text).foregroundColor(.white)
                    }
                case "ul":
                    HStack(alignment: .top, spacing: 8) {
                        Text("•").foregroundColor(zluta).frame(minWidth: 18, alignment: .trailing)
                        Text(r.text).foregroundColor(.white)
                    }
                case "pozn":
                    Text(r.text).font(.footnote).foregroundColor(seda)
                default:
                    Text(r.text).foregroundColor(.white)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(karta).cornerRadius(12)
    }
}

/// Klip k podkroku – přehrávač přes celé okno, Zavřít nahoře.
private struct PruvodceVideo: View {
    let adresa: URL?
    @Environment(\.dismiss) private var zavrit
    @State private var prehravac: AVPlayer?

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Button(Texty.t("ps5_zavrit")) { zavrit() }.foregroundColor(zluta)
            if let prehravac {
                VideoPlayer(player: prehravac)
            } else {
                Text(Texty.t("vg_error") + "\n" + (adresa?.absoluteString ?? "")).foregroundColor(seda)
                Spacer()
            }
        }
        .padding(16)
        .background(Color.black.ignoresSafeArea())
        .onAppear {
            if let adresa { let p = AVPlayer(url: adresa); prehravac = p; p.play() }
        }
        .onDisappear { prehravac?.pause() }
    }
}

/// Volba z několika (typ TV, DeepL, nalezená PS5) – karta se žlutým rámečkem u vybrané.
private struct Volba: View {
    let nazev: String
    let vybrana: Bool
    let akce: () -> Void

    var body: some View {
        Button(action: akce) {
            HStack {
                Text(nazev).foregroundColor(.white)
                Spacer()
                if vybrana { Image(systemName: "checkmark").foregroundColor(zluta) }
            }
            .padding(.vertical, 12).padding(.horizontal, 14)
            .background(Color(white: 0.16)).cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(vybrana ? zluta : Color.clear, lineWidth: 2))
        }
    }
}

private struct Tlacitko: View {
    let nazev: String
    let akce: () -> Void
    init(_ nazev: String, akce: @escaping () -> Void) { self.nazev = nazev; self.akce = akce }

    var body: some View {
        Button(action: akce) {
            Text(nazev).font(.headline).frame(maxWidth: .infinity, minHeight: 46)
                .background(zluta).foregroundColor(.black).cornerRadius(12)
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
