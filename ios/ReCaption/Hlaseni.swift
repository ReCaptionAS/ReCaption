// Poslat vývojáři (díl 5, jako ReportSender na Androidu): hlášení o stavu aplikace se záznamem událostí do schránky
// hlášení (core/ReportUpload.kt přes HlaseniIos v Jadro), tester dostane krátký kód a řekne ho majiteli.
// Nepovinné políčko „Co se stalo?“ jako na Androidu od 1.3.7. Vše prochází Redact (žádné klíče, čísla účtu, PIN).

import Foundation
import SwiftUI
import UIKit
import Jadro

/// Záznam událostí pro hlášení (posledních 300 řádků, jen v paměti) – jako udalosti.txt / DiagLog na Androidu.
enum Zaznam {
    private static let zamek = NSLock()
    private static var radky: [String] = []
    /// Kolik řádků se celkem zapsalo (i těch, které už vypadly) – značka pro „co přibylo od minulého snímku“.
    private(set) static var celkem = 0
    private static let cas: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "HH:mm:ss"
        return f
    }()

    static func pis(_ text: String) {
        zamek.lock()
        radky.append(cas.string(from: Date()) + " " + text)
        celkem += 1
        if radky.count > 300 { radky.removeFirst(radky.count - 300) }
        zamek.unlock()
    }

    /// Řádky zapsané od značky [od] (Zaznam.celkem v tu chvíli) – co z nich ještě v paměti je.
    static func od(_ od: Int) -> [String] {
        zamek.lock(); defer { zamek.unlock() }
        let n = min(max(0, celkem - od), radky.count)
        return Array(radky.suffix(n))
    }

    static var vse: String {
        zamek.lock(); defer { zamek.unlock() }
        return radky.joined(separator: "\n")
    }
}

@MainActor
final class HlaseniModel: ObservableObject {
    @Published var popis = ""
    @Published var posila = false
    @Published var kod: String?
    @Published var chyba: String?
    /// Přidat nejnovější hotovou dávku snímků (jako „Hlášení + dávka snímků“ na Androidu).
    @Published var sDavkou = true
    /// Kategorie situace (titulky, ovládání, menu…), výchozí všechny zaškrtnuté – tester jen odškrtne (jako Android).
    @Published var kategorie: Set<String> = Set(HlaseniIos.shared.kategorie)

    func poslat(appModel: Model) {
        guard !posila else { return }
        posila = true; kod = nil; chyba = nil
        let tajne = [DeeplUlozeni.nactiKlic(), Ps5Model.shared.ucet?.id].compactMap { $0 } + XboxUcet.tajne
        let popis = HlaseniIos.shared.popis(text: self.popis, tajne: tajne)
        let text = HlaseniIos.shared.ocistit(text: HlaseniIos.shared.text(popis: popis, zaklad: Self.stav(appModel)), tajne: tajne)
        let kat = HlaseniIos.shared.kategorieText(kody: Array(kategorie))
        let info = Self.info(appModel, popis: popis, kategorie: kat)
        let davka = sDavkou && !ZaznamSnimku.shared.nahrava ? ZaznamSnimku.shared.davky.first : nil
        Task { @MainActor [weak self] in
            let zip: Data
            if let davka {
                // ZIP s dávkou se skládá mimo hlavní vlákno (desítky MB snímků)
                zip = await Task.detached(priority: .userInitiated) {
                    let h = HlaseniIos.shared
                    var soubory: [(String, Data)] = [(h.zipHlaseni, Data(text.utf8)), (h.zipInfo, Data(info.utf8))]
                    soubory += ZaznamSnimku.doZipu(davka, limit: 40 * 1024 * 1024)
                    return ZipBezKomprese.zip(soubory)
                }.value
            } else {
                zip = Data(base64Encoded: HlaseniIos.shared.zip(hlaseni: text, info: info)) ?? Data()
            }
            let vysledek = await Self.odeslat(zip, druh: davka != nil ? HlaseniIos.shared.druhSnimky : HlaseniIos.shared.druh, kategorie: kat)
            guard let self else { return }
            self.posila = false
            if vysledek.hasPrefix("!") { self.chyba = Texty.t(String(vysledek.dropFirst())) } else {
                self.kod = vysledek; self.popis = ""
                if let davka { ZaznamSnimku.shared.smazat(davka) }
            }
            Zaznam.pis("SEND|" + (vysledek.hasPrefix("!") ? vysledek : "ok"))
        }
    }

    private static var verze: (String, String) {
        let i = Bundle.main.infoDictionary
        return (i?["CFBundleShortVersionString"] as? String ?? "?", i?["CFBundleVersion"] as? String ?? "0")
    }

    private static var model: String {
        var u = utsname()
        uname(&u)
        return withUnsafeBytes(of: &u.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
    }

    /// Stav aplikace v krátkých řádcích (jako hlášení o stavu na Androidu, jen to, co iPhone má).
    /// I pro Záznam v síti (ZaznamVSiti).
    static func stav(_ m: Model) -> String {
        let (v, b) = verze
        let d = UserDefaults.standard
        let ps5 = Ps5Model.shared
        var r: [String] = []
        r.append("ReCaption pro iPhone \(v) (\(b))")
        r.append("iOS \(ProcessInfo.processInfo.operatingSystemVersionString) · \(model)")
        r.append("Jazyk aplikace: \(Texty.jazyk) · překladu: \(d.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad) · hra: \(d.string(forKey: "hra_id") ?? "")")
        r.append("DeepL: " + ((DeeplUlozeni.nactiKlic() ?? "").isEmpty ? "ne" : "ano"))
        r.append("TV: připojeno \(m.tv.pripojeno) · " + m.tv.televize.map { "\($0.nazev) \($0.platforma ?? "") \($0.verze ?? "")" }.joined(separator: ", "))
        if let h = ps5.host { r.append("PS5: \(h.nazev) \(h.ip)") } else { r.append("PS5: nespárováno") }
        r.append("Spojení: \(ps5.spojeniStav.map { "\($0)" } ?? "neběží") · snímků \(ps5.snimku) · dekódováno \(ps5.dekodovanychSnimku)")
        if let dni = Platnost.zbyvaDni() { r.append("Platnost: zbývá dní \(dni)") }
        r.append("")
        r.append("=== události ===")
        r.append(Zaznam.vse)
        // konec záznamu knihovny chiaki-ng (spojení s PS5) – jako ps5-spojeni.txt v hlášení z Androidu
        let predchozi = Ps5Connection.konecZaznamu(radku: 120, predchozi: true)
        if !predchozi.isEmpty {
            r.append("")
            r.append("=== předchozí pokus o spojení s PlayStationem (knihovna) ===")
            r.append(predchozi)
        }
        let knihovna = Ps5Connection.konecZaznamu(radku: 120)
        if !knihovna.isEmpty {
            r.append("")
            r.append("=== spojení s PlayStationem (knihovna) ===")
            r.append(knihovna)
        }
        return r.joined(separator: "\n")
    }

    private static func info(_ m: Model, popis: String, kategorie: String = "") -> String {
        let (v, b) = verze
        let d = UserDefaults.standard
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd HH:mm:ss Z"
        let tv = m.tv.televize.first
        return HlaseniIos.shared.info(popis: popis, verze: v, sestaveni: b, cas: f.string(from: Date()), zarizeni: model,
                                     ios: ProcessInfo.processInfo.operatingSystemVersionString, hra: d.string(forKey: "hra_id") ?? "",
                                     jazykPrekladu: d.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad, jazykAplikace: Texty.jazyk,
                                     tvPlatforma: tv?.platforma ?? "", tvVerze: tv?.verze ?? "", kategorie: kategorie)
    }

    /// Automatické hlášení vybrané chyby (jako AutoReportSender na Androidu) – jen technický otisk chyby (od 27. 11. 2026
    /// kvůli GDPR): verze aplikace a iOS, model iPhonu, typ TV, výpis chyby ([chyba]) a technické řádky záznamu, bez jmen,
    /// adres, titulků a snímků (HlaseniIos.automatickyText). Méně závažné nejvýš 1× denně a se stejným důvodem 1× týdně,
    /// závažné (pád, zamrznutí) i víckrát denně, stejná chyba 1× denně (počítá se od pokusu). Volba v Nastavení
    /// (auto_hlaseni), výchozí zapnuto jako Android. Popis pro hráče: pomoc/soukromi.md (#automaticke).
    static func automaticky(duvod: String, appModel: Model?, chyba: String = "") {
        #if targetEnvironment(simulator)
        return   // zkouška v simulátoru (ios.yml) nesmí plnit seznam hlášení od hráčů (jako emulátor na Androidu)
        #else
        guard UserDefaults.standard.object(forKey: "auto_hlaseni") as? Bool ?? true else { return }
        let d = UserDefaults.standard
        let nyni = Int64(Date().timeIntervalSince1970 * 1000)
        let h = HlaseniIos.shared
        if h.jeZavazne(duvod: duvod) {
            let otisk = h.otisk(duvod: duvod, chyba: chyba)
            let historie = d.string(forKey: "auto_vazne") ?? ""
            guard h.smiZavazne(nyni: nyni, historie: historie, otisk: otisk) else { return }
            d.set(h.pridejZavazne(historie: historie, nyni: nyni, otisk: otisk), forKey: "auto_vazne")
        } else {
            guard h.smiAutomaticky(nyni: nyni, posledniCokoli: Int64(d.double(forKey: "auto_posledni")),
                                   posledniDuvod: Int64(d.double(forKey: "auto_posledni_" + duvod))) else { return }
            d.set(Double(nyni), forKey: "auto_posledni"); d.set(Double(nyni), forKey: "auto_posledni_" + duvod)
        }
        let ps5 = Ps5Model.shared
        var jmena = [DeeplUlozeni.nactiKlic(), ps5.ucet?.id, ps5.ucet?.jmeno, ps5.host?.nazev,
                     XboxUcet.jmenoHrace, XboxUcet.jmenoKonzole == "Xbox" ? nil : XboxUcet.jmenoKonzole].compactMap { $0 } + XboxUcet.tajne
        jmena += appModel?.tv.televize.map { $0.nazev } ?? []
        let (v, b) = verze
        let typTv = appModel?.tv.televize.first?.platforma ?? ""
        let iosVerze = ProcessInfo.processInfo.operatingSystemVersionString
        let text = h.automatickyText(duvod: duvod, fakta: [
            "Aplikace|ReCaption pro iPhone \(v) (\(b))", "Systém|iOS \(iosVerze)", "Zařízení|\(model)", "Typ TV|\(typTv)",
        ], chyba: chyba, radky: Zaznam.vse.components(separatedBy: "\n"), jmena: jmena.filter { !$0.isEmpty })
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd HH:mm:ss Z"
        let info = h.automatickyInfo(verze: v, sestaveni: b, cas: f.string(from: Date()), zarizeni: model, ios: iosVerze,
                                     typTv: typTv, duvod: duvod)
        let zip = Data(base64Encoded: h.zip(hlaseni: text, info: info)) ?? Data()
        Task {
            let vysledek = await odeslat(zip, druh: h.druh, auto: duvod)
            Zaznam.pis("AUTOSEND|\(duvod)|" + (vysledek.hasPrefix("!") ? vysledek : "ok \(vysledek)"))
        }
        #endif
    }

    /// Adresa schránky z hlaseni.json → POST ZIPu → „KÓD“ nebo „!klíč chyby“.

    private static func odeslat(_ zip: Data, druh: String, auto: String? = nil, kategorie: String = "") async -> String {
        let h = HlaseniIos.shared
        guard let url = URL(string: h.konfiguraceUrl()),
              let stazeno = try? await URLSession.shared.data(from: url),
              let konfigurace = String(data: stazeno.0, encoding: .utf8) else { return "!" + h.chybaSite }
        guard let adresa = h.adresa(konfigurace: konfigurace), let cil = URL(string: adresa) else { return "!snd_off" }
        var req = URLRequest(url: cil)
        req.httpMethod = "POST"
        req.timeoutInterval = 180
        req.setValue("application/zip", forHTTPHeaderField: "Content-Type")
        req.setValue(verze.1, forHTTPHeaderField: h.hlavickaVerze)
        req.setValue(druh, forHTTPHeaderField: h.hlavickaDruh)
        if let auto { req.setValue("1", forHTTPHeaderField: h.hlavickaAuto); req.setValue(auto, forHTTPHeaderField: h.hlavickaDuvod) }
        if !kategorie.isEmpty { req.setValue(kategorie, forHTTPHeaderField: h.hlavickaKategorie) }
        guard let vysledek = try? await URLSession.shared.upload(for: req, from: zip),
              let http = vysledek.1 as? HTTPURLResponse else { return "!" + h.chybaSite }
        return h.odpoved(stav: Int32(http.statusCode), telo: String(data: vysledek.0, encoding: .utf8) ?? "")
    }
}

/// Skupina v Nastavení: popis, Poslat, výsledek (kód s Kopírovat).
struct HlaseniSekce: View {
    @ObservedObject var appModel: Model
    @StateObject private var model = HlaseniModel()
    @ObservedObject private var snimky = ZaznamSnimku.shared

    var body: some View {
        Section(Texty.t("hl_sekce")) {
            TextField(Texty.t("hl_popis"), text: $model.popis, axis: .vertical)
                .lineLimit(2...5)
            // čeho se hlášení týká (zaškrtnuté všechny, odškrtnout, co nesouvisí) – texty snd_cat_… jako na Androidu
            ForEach(HlaseniIos.shared.kategorie, id: \.self) { k in
                Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "snd_cat_" + k), isOn: Binding(
                    get: { model.kategorie.contains(k) },
                    set: { if $0 { model.kategorie.insert(k) } else { model.kategorie.remove(k) } }))
            }
            if let d = snimky.davky.first {
                Toggle(Texty.t("sn_pridat", d.lastPathComponent), isOn: $model.sDavkou)
            }
            if model.posila {
                HStack { ProgressView(); Text(Texty.t("hl_posila")) }
            } else {
                Button(Texty.t("hl_poslat")) { model.poslat(appModel: appModel) }
            }
            if let kod = model.kod {
                Text(Texty.t("hl_kod", kod)).foregroundColor(.green)
                Button(Texty.t("hl_kopirovat")) { UIPasteboard.general.string = kod }
            }
            if let chyba = model.chyba { Text(chyba).foregroundColor(.red) }
            Text(Texty.t("hl_soukromi")).font(.footnote).foregroundColor(.secondary)
        }
    }
}
