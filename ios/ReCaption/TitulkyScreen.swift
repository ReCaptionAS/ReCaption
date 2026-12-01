// Stránka Titulky (díl 4, začátek): jazyk překladu a DeepL – stejné dvě věci jako nahoře stránky Titulky
// na Androidu (core/Lang.targets, core/Deepl.kt), jen bez vzhledu pruhu a oblastí (ty jsou TV, ne iPhone).

import SwiftUI
import Jadro

@MainActor
final class TitulkyModel: ObservableObject {
    private static let klicJazyka = "jazyk_prekladu"

    @Published var cilovyJazyk: String {
        didSet { UserDefaults.standard.set(cilovyJazyk, forKey: Self.klicJazyka); nacistSlovnik() }
    }

    /// Jazyk titulků ve hře (JazykTitulku) – nabídka podle jazyka překladu (bez něj samotného).
    @Published var zdroj: String = UserDefaults.standard.string(forKey: JazykTitulku.klic) ?? "en" {
        didSet { UserDefaults.standard.set(zdroj, forKey: JazykTitulku.klic) }
    }
    var zdroje: [(kod: String, nazev: String)] {
        ReCaptionJadro.shared.zdroje(cilKod: cilovyJazyk).map {
            let d = $0.split(separator: "|", maxSplits: 1).map(String.init)
            return (d.first ?? "", d.count > 1 ? d[1] : $0)
        }
    }

    // Vlastní slovník (VlastniSlovnik v Jadro.kt), každý jazyk překladu zvlášť – klíč dict_<jazyk> jako Prefs na Androidu
    @Published var slovnik: [String] = []
    @Published var novyAnglicky = ""
    @Published var novyPreklad = ""
    private var klicSlovniku: String { "dict_" + cilovyJazyk }

    private func nacistSlovnik() {
        slovnik = VlastniSlovnik.shared.polozky(data: UserDefaults.standard.string(forKey: klicSlovniku) ?? "")
    }

    func pridatDoSlovniku() {
        let data = VlastniSlovnik.shared.pridat(data: UserDefaults.standard.string(forKey: klicSlovniku) ?? "",
                                                anglicky: novyAnglicky, preklad: novyPreklad)
        UserDefaults.standard.set(data, forKey: klicSlovniku)
        novyAnglicky = ""; novyPreklad = ""
        nacistSlovnik()
    }

    func odebratZeSlovniku(_ anglicky: String) {
        let data = VlastniSlovnik.shared.odebrat(data: UserDefaults.standard.string(forKey: klicSlovniku) ?? "", anglicky: anglicky)
        UserDefaults.standard.set(data, forKey: klicSlovniku)
        nacistSlovnik()
    }
    @Published var deeplKlic = DeeplUlozeni.nactiKlic() ?? ""

    private static let klicHry = "hra_id"
    /// "" = univerzální profil (žádná konkrétní hra) – jako Prefs.gameId na Androidu.
    @Published var vybranaHra: String {
        didSet { UserDefaults.standard.set(vybranaHra, forKey: Self.klicHry) }
    }
    var hry: [(id: String, nazev: String)] { GameList.hry }

    let jazyky: [(kod: String, nazev: String)] = ReCaptionJadro.shared.targetLanguages().map {
        let d = $0.split(separator: "|", maxSplits: 1).map(String.init)
        return (d.first ?? "", d.count > 1 ? d[1] : $0)
    }

    init() {
        cilovyJazyk = UserDefaults.standard.string(forKey: Self.klicJazyka) ?? Texty.vychoziPreklad
        vybranaHra = UserDefaults.standard.string(forKey: Self.klicHry) ?? ""
        nacistSlovnik()
    }

    // Vzhled pruhu v TV (VzhledNastaveni) – každá změna se uloží a pošle TV
    let velikosti = VzhledTv.shared.velikosti().map { Int(truncating: $0) }
    let pruhlednosti = VzhledTv.shared.pruhlednosti().map { Int(truncating: $0) }
    let polohy = VzhledTv.shared.polohy()
    @Published var tvVelikost = VzhledNastaveni.velikost { didSet { VzhledNastaveni.velikost = tvVelikost; zmenaVzhledu() } }
    @Published var tvPruhlednost = VzhledNastaveni.pruhlednost { didSet { VzhledNastaveni.pruhlednost = tvPruhlednost; zmenaVzhledu() } }
    @Published var tvPoloha = VzhledNastaveni.poloha { didSet { VzhledNastaveni.poloha = tvPoloha; zmenaVzhledu() } }
    @Published var tvOriginal = VzhledNastaveni.original { didSet { VzhledNastaveni.original = tvOriginal; zmenaVzhledu() } }
    @Published var tvJmena = VzhledNastaveni.jmena { didSet { VzhledNastaveni.jmena = tvJmena; zmenaVzhledu() } }
    private func zmenaVzhledu() { NotificationCenter.default.post(name: VzhledNastaveni.zmeneno, object: nil) }

    /// Umí iPhone offline překládat do jazyka překladu? (OfflinePreklad.stav – jen ke zobrazení)
    @Published var offlineStav: OfflinePreklad.Stav?

    var offlineText: String {
        switch offlineStav {
        case .pripraveno: return Texty.t("off_ok")
        case .kestazeni: return Texty.t("off_ke_stazeni")
        case .neumi: return Texty.t("off_neumi")
        case .staryIos: return Texty.t("off_stary")
        case nil: return "…"
        }
    }

    func zjistitOffline() async {
        offlineStav = await OfflinePreklad.stav(kod: cilovyJazyk)
    }

    func stahnoutOffline() {
        Task { await OfflinePreklad.shared.pripravit() }
    }

    func ulozitDeeplKlic() {
        DeeplUlozeni.ulozKlic(deeplKlic)
        deeplKlic = DeeplUlozeni.nactiKlic() ?? ""
    }
}

struct TitulkyScreen: View {
    @StateObject private var model = TitulkyModel()

    var body: some View {
        Form {
            Section(Texty.t("titulky_jazyk")) {
                Picker(Texty.t("titulky_jazyk"), selection: $model.cilovyJazyk) {
                    ForEach(model.jazyky, id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
                .pickerStyle(.navigationLink)
                // jazyk titulků ve hře („Překládat z“, jako na Androidu) – výchozí angličtina
                Picker(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "l_src_lang"), selection: $model.zdroj) {
                    ForEach(model.zdroje, id: \.kod) { Text($0.nazev).tag($0.kod) }
                }
                .pickerStyle(.navigationLink)
            }

            Section(Texty.t("off_sekce")) {
                Text(model.offlineText)
                    .foregroundStyle(model.offlineStav == .pripraveno ? Color.green : Color.orange)
                if model.offlineStav == .kestazeni {
                    Button(Texty.t("off_stahnout")) { model.stahnoutOffline() }
                }
            }
            .task(id: model.cilovyJazyk) { await model.zjistitOffline() }

            Section(Texty.t("tvp_sekce")) {
                // vzhled se pamatuje zvlášť pro každou TV (ProfilTv) – šedý řádek jako na Androidu
                if let tv = ProfilTv.aktivniNazev {
                    Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "tv_profile_for").replacingOccurrences(of: "%s", with: tv))
                        .font(.footnote).foregroundColor(.secondary)
                }
                Picker(Texty.t("tvp_velikost"), selection: $model.tvVelikost) {
                    Text(Texty.t("tvp_podle_hry")).tag(0)
                    ForEach(model.velikosti, id: \.self) { Text("\($0)").tag($0) }
                }
                Picker(Texty.t("tvp_pruhlednost"), selection: $model.tvPruhlednost) {
                    ForEach(model.pruhlednosti, id: \.self) { Text("\($0) %").tag($0) }
                }
                Picker(Texty.t("tvp_poloha"), selection: $model.tvPoloha) {
                    ForEach(model.polohy, id: \.self) { Text(Texty.t("tvp_poloha_" + $0)).tag($0) }
                }
                // jen u polohy přes titulky (jako na Androidu): krýt celé pole, kde titulky naposledy byly
                if model.tvPoloha == "pres" {
                    Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "l_cover_all"), isOn: Binding(
                        get: { VzhledNastaveni.zakrytVse },
                        set: { VzhledNastaveni.zakrytVse = $0; model.objectWillChange.send() }))
                }
                Toggle(Texty.t("tvp_original"), isOn: $model.tvOriginal)
                // časování jako na Androidu: Nechat déle (+1 s) a Nejkratší doba titulku (1 s)
                Picker(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "l_hold"), selection: Binding(
                    get: { Ps5Model.nechatDele }, set: { Ps5Model.nechatDele = $0; model.objectWillChange.send() })) {
                    ForEach(FrontaVolby.shared.DELE.map { Int(truncating: $0) }, id: \.self) { ms in
                        Text(ms == 0 ? ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "off")
                             : (ms % 1000 == 0 ? "+\(ms / 1000) s" : "+\(ms / 1000),\(ms % 1000 / 100) s")).tag(ms)
                    }
                }
                Picker(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "l_min_show"), selection: Binding(
                    get: { Ps5Model.minZobrazeni }, set: { Ps5Model.minZobrazeni = $0; model.objectWillChange.send() })) {
                    ForEach(FrontaVolby.shared.MIN.map { Int(truncating: $0) }, id: \.self) { ms in
                        Text(ms == 0 ? ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "off")
                             : (ms % 1000 == 0 ? "\(ms / 1000) s" : "\(ms / 1000),\(ms % 1000 / 100) s")).tag(ms)
                    }
                }
            }

            Section(Texty.t("titulky_hra")) {
                Picker(Texty.t("titulky_hra"), selection: $model.vybranaHra) {
                    Text(Texty.t("titulky_hra_univerzalni")).tag("")
                    ForEach(model.hry, id: \.id) { Text($0.nazev).tag($0.id) }
                }
                .pickerStyle(.navigationLink)
                // rada, jak hru nastavit, aby se titulky četly (GTA VI: pozadí titulků zapnout) – jako na Androidu
                let rada = GameListBridge.shared.rada(hraId: model.vybranaHra)
                if !rada.isEmpty {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: rada))
                            Spacer()
                            Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: rada + "_val")).foregroundColor(.secondary)
                        }
                        Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: rada + "_desc")).font(.footnote).foregroundColor(.secondary)
                    }
                }
                // překlad telefonu ve hře – jen u hry s rohem ovládání v profilu každá hra zvlášť (telefon_preklad@<hra>)
                if TelefonVolba.shared.maTelefon(hraId: model.vybranaHra) {
                    Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_phone"), isOn: Binding(
                        get: { TelefonNastaveni.zapnuto(hra: model.vybranaHra) },
                        set: { TelefonNastaveni.nastavit($0, hra: model.vybranaHra); model.objectWillChange.send() }))
                    if TelefonNastaveni.zapnuto(hra: model.vybranaHra) {
                        Picker(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_phone_place"), selection: Binding(
                            get: { TelefonNastaveni.umisteni }, set: { TelefonNastaveni.umisteni = $0; model.objectWillChange.send() })) {
                            Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_phone_side")).tag(Int(TelefonVolba.shared.VEDLE))
                            Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_phone_over")).tag(Int(TelefonVolba.shared.PRES))
                            Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_phone_free")).tag(Int(TelefonVolba.shared.VOLNA))
                        }
                        // telefon jako ve hře (panel velký jako displej, řádky ve výšce jako v telefonu) – jen vedle telefonu, jako Android
                        if TelefonNastaveni.umisteni == Int(TelefonVolba.shared.VEDLE) {
                            Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_phone_shape"), isOn: Binding(
                                get: { TelefonNastaveni.tvar(hra: model.vybranaHra) },
                                set: { TelefonNastaveni.nastavitTvar($0, hra: model.vybranaHra); model.objectWillChange.send() }))
                            Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_phone_shape_desc")).font(.footnote).foregroundColor(.secondary)
                        }
                    }
                }
                // překlad menu hry – jen u hry, jejíž profil menu zná každá hra zvlášť (game_menu@<hra>, jako na Androidu)
                if MenuVolba.shared.maMenu(hraId: model.vybranaHra) {
                    Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_menu"), isOn: Binding(
                        get: { MenuNastaveni.zapnuto(hra: model.vybranaHra) },
                        set: { MenuNastaveni.nastavit($0, hra: model.vybranaHra); model.objectWillChange.send() }))
                }
                // menu vpravo dole (nápovědy tlačítek) – jen u hry, jejíž profil ho zná; každá hra zvlášť (corner_menu@<hra>),
                // výchozí vypnuto jako na Androidu; popis volby pod ní
                if RohVolba.shared.maRoh(hraId: model.vybranaHra) {
                    Picker(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_corner"), selection: Binding(
                        get: { RohNastaveni.rezim(hra: model.vybranaHra) },
                        set: { RohNastaveni.nastavit($0, hra: model.vybranaHra); model.objectWillChange.send() })) {
                        Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "off")).tag(0)
                        Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_corner_above")).tag(1)
                        Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_corner_over")).tag(2)
                    }
                    if RohNastaveni.rezim(hra: model.vybranaHra) > 0 {
                        Text(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "gp_corner_desc")).font(.footnote).foregroundColor(.secondary)
                    }
                }
                // tipy hry vlevo nahoře – jen u hry s rohem ovládání v profilu každá hra zvlášť (tipy@<hra>)
                if TipyVolba.shared.maTipy(hraId: model.vybranaHra) {
                    Toggle(Texty.t("gp_tip"), isOn: Binding(
                        get: { TipyNastaveni.zapnuto(hra: model.vybranaHra) },
                        set: { TipyNastaveni.nastavit($0, hra: model.vybranaHra); model.objectWillChange.send() }))
                }
                // jen u hry, jejíž profil úkol zná; každá hra si volbu pamatuje zvlášť (klíč ukol@<hra>, jako na Androidu)
                if GameListBridge.shared.maUkol(hraId: model.vybranaHra) {
                    Toggle(Texty.t("hra_ukol"), isOn: Binding(
                        get: { UkolVolba.zapnuto(hra: model.vybranaHra) },
                        set: { UkolVolba.nastavit($0, hra: model.vybranaHra); model.objectWillChange.send() }))
                    if UkolVolba.zapnuto(hra: model.vybranaHra) {
                        Picker(Texty.t("uk_pismo"), selection: Binding(get: { UkolVolba.pismo },
                                                                       set: { UkolVolba.pismo = $0; model.objectWillChange.send() })) {
                            ForEach(model.velikosti, id: \.self) { Text("\($0)").tag($0) }
                        }
                        Picker(Texty.t("uk_poloha"), selection: Binding(get: { UkolVolba.poloha },
                                                                        set: { UkolVolba.poloha = $0; model.objectWillChange.send() })) {
                            Text(Texty.t("uk_pod")).tag(Int(UkolVolby.shared.POD))
                            Text(Texty.t("uk_na_miste")).tag(Int(UkolVolby.shared.NA_MISTE))
                            Text(Texty.t("uk_nad")).tag(Int(UkolVolby.shared.NAD))
                            Text(Texty.t("uk_nahore")).tag(Int(UkolVolby.shared.NAHORE))
                        }
                        Picker(Texty.t("uk_pozadi"), selection: Binding(get: { UkolVolba.pozadi },
                                                                        set: { UkolVolba.pozadi = $0; model.objectWillChange.send() })) {
                            ForEach(model.pruhlednosti, id: \.self) { Text("\($0) %").tag($0) }
                        }
                        // barevná slova úkolu (jako Android, od 30. 11. 2026 výchozí zapnuto)
                        Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "obj_colors"), isOn: Binding(
                            get: { UkolVolba.barvy }, set: { UkolVolba.barvy = $0; model.objectWillChange.send() }))
                    }
                }
            }

            // Vlastní slovník pro zvolený jazyk překladu (jako na Androidu): výraz → vždy stejný překlad, věta → hotový překlad
            Section(Texty.t("sl_sekce")) {
                ForEach(model.slovnik, id: \.self) { radek in
                    let d = radek.split(separator: "\t", maxSplits: 1).map(String.init)
                    HStack {
                        Text(d.first ?? "")
                        Spacer()
                        Text(d.count > 1 ? d[1] : "").foregroundColor(.secondary)
                    }
                    .swipeActions { Button(role: .destructive) { model.odebratZeSlovniku(d.first ?? "") } label: { Text(Texty.t("sl_smazat")) } }
                }
                TextField(Texty.t("sl_anglicky"), text: $model.novyAnglicky).textInputAutocapitalization(.never)
                TextField(Texty.t("sl_preklad"), text: $model.novyPreklad)
                Button(Texty.t("sl_pridat")) { model.pridatDoSlovniku() }
                    .disabled(model.novyAnglicky.trimmingCharacters(in: .whitespaces).isEmpty || model.novyPreklad.trimmingCharacters(in: .whitespaces).isEmpty)
            }

            Section(Texty.t("deepl_sekce")) {
                SecureField(Texty.t("deepl_klic"), text: $model.deeplKlic)
                    .textInputAutocapitalization(.never)
                Button(Texty.t("deepl_ulozit")) { model.ulozitDeeplKlic() }
            }
        }
        .navigationTitle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "m_look"))
    }
}
