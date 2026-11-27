// Nahrání ReCaptionu do TV LG ve vývojářském režimu z iPhonu – obrazovka a její model (jako LgInstallActivity
// na Androidu): adresa TV, Passphrase, kroky přípravy, které se samy odškrtávají, průběh a výsledek. Samotný přenos
// (balíček, klíč, SSH, instalace) je v LgTvPrenos.swift. Na skutečné TV LG zatím neověřeno.

import SwiftUI
import Jadro

@MainActor
final class LgNahraniModel: ObservableObject {
    @Published var ip = LgUlozeni.posledniIp
    @Published var passphrase = ""
    @Published var bezi = false
    /// Krok, který právě běží (lg_p_<krok>); prázdné = nic neběží.
    @Published var krok = ""
    @Published var hotovo = ""
    @Published var chyba = ""
    /// Na adrese je jiná TV než minule – nabídnout „Spárovat znovu“ (jen s Passphrase).
    @Published var jinaTv = false
    /// TV nalezené v síti (LG i Samsung) a jestli se právě hledá (LgHledani – projití adres sítě).
    @Published var nalezene: [LgHledani.Tv] = []
    @Published var hleda = false
    @Published var hledano = false
    /// Co se ví o TV LG na zadané adrese (každé 3 s, jen když je stránka vidět) – kroky se podle toho samy odškrtnou.
    @Published var stav = LgHledani.StavLg()
    /// Po prvním úspěšném nahrání jednou nabídnout prodlužování vývojářského režimu.
    @Published var nabidnoutProdlouzeni = false
    /// Adresa a Passphrase přečtené kamerou – porovnat s TV (km_filled).
    @Published var zKamery = false

    private var hlidani: Task<Void, Never>?

    private var instalator: LgInstalator?
    private var ukol: Task<Void, Never>?

    /// Jen podle otisku v UserDefaults (levné při každém překreslení); klíč v Keychain se ověří až při nahrání.
    var sparovano: Bool { !LgUlozeni.otisk(ip.trimmingCharacters(in: .whitespaces)).isEmpty }

    func nahrat(znovu: Bool = false) {
        guard !bezi else { return }
        let inst = LgInstalator()
        instalator = inst
        bezi = true; chyba = ""; hotovo = ""; jinaTv = false; krok = ""
        let ip = self.ip, pass = self.passphrase
        Zaznam.pis("LG|nahrání do TV" + (znovu ? " (spárovat znovu)" : ""))
        ukol = Task.detached(priority: .userInitiated) { [model = self] in
            do {
                let r = try await inst.spustit(ipText: ip, passphrase: pass, znovu: znovu) { k in
                    Task { @MainActor in model.krok = k }
                }
                Zaznam.pis("LG|hotovo \(r.akce) \(r.verze) spuštěno=\(r.spusteno)")
                await model.dokonceno(r)
            } catch {
                let e = error as? LgChyba ?? LgChyba(kod: "verify")
                Zaznam.pis("LG|chyba \(e.kod)")
                await model.selhalo(e)
            }
        }
    }

    func zrusit() {
        instalator?.zrusit()
        ukol?.cancel()
    }

    /// Krok přípravy na řadě (LgSetup): find_tv, dev_mode, key_server, passphrase, ready.
    var krokPripravy: String {
        LgPomoc.shared.krok(tvNalezena: stav.nalezena, devMode: stav.devMode, keyServer: stav.keyServer,
                            sparovano: sparovano, passphrase: passphrase)
    }

    /// Projít síť (jednou při otevření a tlačítkem ⟳ Hledat znovu). Jediná TV LG a prázdná adresa = vyplní se sama.
    func hledat() {
        guard !hleda else { return }
        hleda = true
        Task {
            let tv = await LgHledani.najdi()
            nalezene = tv
            hleda = false; hledano = true
            let lg = tv.filter { $0.druh == .lg }
            if ip.trimmingCharacters(in: .whitespaces).isEmpty, lg.count == 1 { ip = lg[0].ip }
            Zaznam.pis("LG|hledání v síti: LG \(lg.count), Samsung \(tv.count - lg.count)")
        }
    }

    /// Stav TV na zadané adrese každé 3 s, dokud je stránka vidět (a nic se nenahrává).
    func hlidat() {
        hlidani?.cancel()
        hlidani = Task { [weak self] in
            while !Task.isCancelled {
                guard let self else { return }
                let a = LgTv.shared.adresa(text: self.ip)
                if !self.bezi {
                    var s = LgHledani.StavLg()
                    if a.ok { s = await LgHledani.stavLg(a.hodnota) }
                    if !Task.isCancelled { self.stav = s }
                }
                try? await Task.sleep(nanoseconds: 3_000_000_000)
            }
        }
    }

    func prestatHlidat() { hlidani?.cancel(); hlidani = nil }

    private func dokonceno(_ r: LgInstalator.Vysledek) {
        bezi = false; krok = ""; passphrase = ""
        let klic: String
        switch r.akce {
        case "INSTALL": klic = "lg_r_install"
        case "UPDATE": klic = "lg_r_update"
        case "LAUNCH": klic = "lg_r_same"
        default: klic = "lg_r_newer"
        }
        hotovo = Texty.t(klic).replacingOccurrences(of: "%s", with: r.verze) + "\n" +
            Texty.t(r.spusteno ? "lg_r_launched" : "lg_r_nolaunch")
        zKamery = false
        if !LgRezim.nabidnuto { LgRezim.nabidnuto = true; nabidnoutProdlouzeni = true }
        LgRezim.shared.zjistit(rucne: true)
    }

    private func selhalo(_ e: LgChyba) {
        bezi = false; krok = ""
        jinaTv = e.kod == "host_changed"
        // balíček se na iPhonu stahuje (Android ho má v APK) – vlastní text
        let text = e.kod == "package" ? Texty.t("lgi_e_stazeni") : Texty.t("lg_e_" + e.kod)
        chyba = e.podrobnost.isEmpty ? text : text + "\n" + e.podrobnost
    }
}

struct LgNahraniScreen: View {
    @StateObject private var model = LgNahraniModel()
    @ObservedObject private var rezim = LgRezim.shared

    private let kroky = LgTv.shared.kroky()
    /// Kroky přípravy v seznamu (bez „ready“) a jejich texty (lg_s_<…>, návod lg_s_<…>_how) jako na Androidu.
    private let pripravy: [(String, String)] = [("find_tv", "lg_s_find"), ("dev_mode", "lg_s_dev"),
                                                 ("key_server", "lg_s_key"), ("passphrase", "lg_s_pass")]

    var body: some View {
        Form {
            // chyba a výsledek nahoře (zásady vzhledu), ne pod políčky
            if !model.chyba.isEmpty {
                Section {
                    Text(model.chyba).foregroundColor(.red)
                    if model.jinaTv {
                        Button(Texty.t("lg_repair")) { model.nahrat(znovu: true) }
                            .disabled(model.passphrase.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                }
            }
            if !model.hotovo.isEmpty {
                Section { Text(model.hotovo).foregroundColor(.green) }
            }

            if !model.bezi { nalezeneSekce }

            Section {
                HStack {
                    TextField(Texty.t("lg_ip_hint"), text: $model.ip)
                        .keyboardType(.decimalPad)
                        .disabled(model.bezi)
                        // česká číselná klávesnice má čárku místo tečky (IpField na Androidu)
                        .onChange(of: model.ip) { v in
                            let o = v.replacingOccurrences(of: ",", with: ".").replacingOccurrences(of: " ", with: "")
                            if o != v { model.ip = o }
                        }
                    // stav hned vedle políčka (addrStatus na Androidu)
                    if let s = stavAdresy {
                        Text(s.0).font(.footnote).foregroundColor(s.1)
                    }
                }
                if !model.bezi {
                    KameraTlacitko(rezim: .lg) { v in
                        if !v.ip.isEmpty { model.ip = v.ip }
                        if !v.passphrase.isEmpty { model.passphrase = v.passphrase }
                        model.zKamery = true
                    }
                }
            } header: {
                Text(Texty.t("lg_ip"))
            } footer: {
                if model.zKamery { Text(Texty.t("km_filled")) }
            }

            Section {
                TextField(Texty.t("lg_pass_hint"), text: $model.passphrase)
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
                    .textContentType(.oneTimeCode)
                    .disabled(model.bezi)
            } header: {
                Text(Texty.t("lg_pass"))
            } footer: {
                if model.sparovano { Text(Texty.t("lg_pass_paired")) }
            }

            // kroky přípravy, které se samy odškrtávají (LgSetup) – u spárované a připravené TV zbytečné
            if !model.bezi, !(model.sparovano && model.krokPripravy == "ready") { pripravaSekce }

            Section {
                if model.bezi {
                    Button(Texty.t("lg_cancel"), role: .destructive) { model.zrusit() }
                } else {
                    Button(Texty.t("lg_go")) { model.nahrat() }
                        .disabled(model.ip.trimmingCharacters(in: .whitespaces).isEmpty ||
                                  (model.passphrase.trimmingCharacters(in: .whitespaces).isEmpty && !model.sparovano))
                        .accessibilityIdentifier("lg_nahrat")
                }
            } header: {
                // jedna věta, co je na řadě (nextLine na Androidu)
                if !model.bezi { Text(Texty.t("lg_next_" + model.krokPripravy)).textCase(nil) }
            } footer: {
                if model.bezi { Text(Texty.t("lg_run_hint")) }
            }

            // průběh po krocích ✔ / ➜ / ○ (jako phaseList na Androidu)
            if model.bezi {
                Section {
                    let aktualni = kroky.firstIndex(of: model.krok) ?? -1
                    ForEach(Array(kroky.enumerated()), id: \.offset) { i, k in
                        HStack(spacing: 10) {
                            Text(i < aktualni ? "✔" : (i == aktualni ? "➜" : "○"))
                                .foregroundColor(i < aktualni ? .green : (i == aktualni ? .yellow : .secondary))
                                .frame(width: 20)
                            Text(Texty.t("lg_p_" + k))
                                .foregroundColor(i <= aktualni ? .primary : .secondary)
                        }
                        if i == aktualni {
                            ProgressView().progressViewStyle(.linear).tint(.yellow.opacity(0.5))
                        }
                    }
                }
            }

            // zbývající dny vývojářského režimu a prodlužování (výchozí vypnuto) – jen když je klíč relace z TV
            if rezim.maRelaci {
                Section(Texty.t("lg_dev_h")) {
                    HStack {
                        Text(rezim.text).foregroundColor(rezim.brzy ? .orange : .primary)
                        if rezim.zjistuje { Spacer(); ProgressView() }
                    }
                    if rezim.brzy { Text(Texty.t("lg_dev_warn")).font(.footnote).foregroundColor(.orange) }
                    Toggle(Texty.t("lg_renew"), isOn: Binding(get: { LgRezim.prodluzovat },
                                                              set: { LgRezim.prodluzovat = $0; rezim.objectWillChange.send()
                                                                     if $0 { rezim.prodlouzitKdyzTreba() } }))
                    if LgRezim.prodluzovat, rezim.prodlouzeniSelhalo {
                        Text(Texty.t("lg_renew_fail")).font(.footnote).foregroundColor(.orange)
                    }
                }
            }
        }
        .navigationTitle(Texty.t("lg_title"))
        .alert(Texty.t("lg_renew_ask"), isPresented: $model.nabidnoutProdlouzeni) {
            Button(Texty.t("lg_renew_yes")) { LgRezim.prodluzovat = true; rezim.prodlouzitKdyzTreba() }
            Button(Texty.t("lg_renew_no"), role: .cancel) {}
        } message: {
            Text(Texty.t("lg_renew_short"))
        }
        .onAppear {
            if !model.hledano { model.hledat() }
            model.hlidat()
            rezim.zjistit()
        }
        .onDisappear {
            model.prestatHlidat()
            if model.bezi { model.zrusit() }
        }
    }

    /// Seznam TV v síti se stavem; TV LG klepnutím vyplní adresu, Samsung jen pro informaci (nahrání do Samsungu je přes Android).
    @ViewBuilder private var nalezeneSekce: some View {
        Section(Texty.t("lg_s_found")) {
            ForEach(model.nalezene) { tv in
                if tv.druh == .lg {
                    Button { model.ip = tv.ip } label: {
                        HStack {
                            Text("LG · " + tv.ip).foregroundColor(.primary)
                            Spacer()
                            let s = stavLg(devMode: tv.devMode, keyServer: tv.keyServer, ip: tv.ip)
                            Text(s.0).font(.footnote).foregroundColor(s.1)
                            if model.ip.trimmingCharacters(in: .whitespaces) == tv.ip {
                                Image(systemName: "checkmark").foregroundColor(.green)
                            }
                        }
                    }
                } else {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Samsung " + tv.nazev + " · " + tv.ip).foregroundColor(.secondary)
                        if !tv.stavKlic.isEmpty {
                            Text(Texty.t(tv.stavKlic)).font(.footnote).foregroundColor(.secondary)
                        }
                    }
                }
            }
            if model.hleda {
                HStack(spacing: 10) { ProgressView(); Text(Texty.t("lg_found_wait")).foregroundColor(.secondary) }
            } else {
                if model.hledano, !model.nalezene.contains(where: { $0.druh == .lg }) {
                    Text(Texty.t("lg_wait_tv")).foregroundColor(.orange)
                }
                Button("⟳ " + Texty.t("lg_search_again")) { model.hledat() }
                    .accessibilityIdentifier("lg_hledat")
            }
        }
    }

    /// Kroky ✔ / ➜ / ○; rozepsaný je jen ten na řadě (u vývojářského režimu odkaz na účet vývojáře LG).
    @ViewBuilder private var pripravaSekce: some View {
        let poradi = LgPomoc.shared.kroky()
        let naRade = poradi.firstIndex(of: model.krokPripravy) ?? 0
        Section {
            ForEach(Array(pripravy.enumerated()), id: \.offset) { _, k in
                let i = poradi.firstIndex(of: k.0) ?? 0
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 10) {
                        Text(i < naRade ? "✔" : (i == naRade ? "➜" : "○"))
                            .foregroundColor(i < naRade ? .green : (i == naRade ? .yellow : .secondary))
                            .frame(width: 20)
                        Text(Texty.t(k.1)).foregroundColor(i <= naRade ? .primary : .secondary)
                    }
                    if i == naRade {
                        Text(Texty.t(k.1 + "_how")).font(.footnote).foregroundColor(.secondary)
                        if k.0 == "find_tv" || k.0 == "dev_mode" {
                            ProgressView().progressViewStyle(.linear).tint(.yellow.opacity(0.5))
                        }
                        if k.0 == "dev_mode", let url = URL(string: LgPomoc.shared.uctLg) {
                            Link(Texty.t("lg_s_account"), destination: url)
                        }
                    }
                }
            }
        } header: {
            Text(Texty.t("lg_steps_h")).textCase(nil)
        }
    }

    /// Stav vedle políčka adresy podle zkoušky portů každé 3 s; neplatná / prázdná adresa = nic.
    private var stavAdresy: (String, Color)? {
        guard LgTv.shared.adresa(text: model.ip).ok else { return nil }
        if !model.stav.nalezena { return (Texty.t("lg_found_off"), .orange) }
        return stavLg(devMode: model.stav.devMode, keyServer: model.stav.keyServer, ip: model.ip.trimmingCharacters(in: .whitespaces))
    }

    private func stavLg(devMode: Bool, keyServer: Bool, ip: String) -> (String, Color) {
        if !devMode { return (Texty.t("lg_found_nodev"), .orange) }
        if !keyServer && LgUlozeni.otisk(ip).isEmpty { return (Texty.t("lg_found_nokey"), .orange) }
        return (Texty.t("lg_found_ready"), .green)
    }
}
