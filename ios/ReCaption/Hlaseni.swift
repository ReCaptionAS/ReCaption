// Poslat vývojáři (díl 5, jako ReportSender na Androidu): hlášení o stavu aplikace se záznamem událostí do schránky
// hlášení (core/ReportUpload.kt přes HlaseniIos v Jadro), tester dostane krátký kód a řekne ho majiteli.
// Nepovinné políčko „Co se stalo?“ jako na Androidu od 1.3.7. Vše prochází Redact (žádné klíče, čísla účtu, PIN).

import Foundation
import SwiftUI
import UIKit
import Network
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

    /// Soubor se záznamem z minulého spuštění (od 1.4-rc12: dřív se záznam po zavření aplikace ztratil celý –
    /// na Androidu ho drží udalosti.txt). Ukládá se jen při přechodu do pozadí a při nedostatku paměti, ne za každý řádek.
    private static var soubor: URL? {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first?.appendingPathComponent("udalosti.txt")
    }

    /// Záznam, jak byl uložený před tímto spuštěním (načte se jednou při startu, další uložení ho nepřepíše).
    static let minuleSpusteni: String = {
        guard let f = soubor else { return "" }
        let text = (try? String(contentsOf: f, encoding: .utf8)) ?? ""
        // řádky knihovny uložené staršími verzemi mohly obsahovat klíče – projdou stejným filtrem jako nové
        return text.split(separator: "\n", omittingEmptySubsequences: false).map(String.init)
            .filter { !$0.contains("knihovna: ") || Ps5ZaznamFiltr.bezpecny($0) }.joined(separator: "\n")
    }()

    static func ulozit() {
        guard let f = soubor else { return }
        _ = minuleSpusteni
        try? vse.write(to: f, atomically: true, encoding: .utf8)
    }

    /// Změny sítě (Wi-Fi / mobilní / žádná) do záznamu – jako NET| na Androidu. Fronta monitoru je sériová.
    private static let sit = NWPathMonitor()
    private static var posledniSit = ""
    private static func hlidatSit() {
        sit.pathUpdateHandler = { path in
            let druh = path.status != .satisfied ? "bez sítě"
                : path.usesInterfaceType(.wifi) ? "Wi-Fi" : path.usesInterfaceType(.cellular) ? "mobilní data" : "jiná"
            let text = druh + (path.isConstrained ? " (úsporný režim dat)" : "")
            if text != Zaznam.posledniSit { Zaznam.posledniSit = text; Zaznam.pis("NET|\(text)") }
        }
        sit.start(queue: DispatchQueue(label: "recaption.zaznam.sit"))
    }

    private static var pametHlidana = false
    /// Varování systému o nedostatku paměti do záznamu (jako MEM| na Androidu); stačí zavolat jednou (hlavní vlákno).
    static func hlidatPamet() {
        if pametHlidana { return }
        pametHlidana = true
        _ = minuleSpusteni
        hlidatSit()
        NotificationCenter.default.addObserver(forName: UIApplication.didReceiveMemoryWarningNotification, object: nil, queue: .main) { _ in
            Zaznam.pis("MEM|iOS hlásí nedostatek paměti")
            Zaznam.ulozit()
        }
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
    /// Kategorie situace (titulky, ovládání, menu…), výchozí žádná, „Vše“ nahoře (jako Android).
    @Published var kategorie: Set<String> = []   // výchozí nic (neoznačené = „-“), „Vše“ označí / odznačí všechny

    /// Skrytá hvězdička (27. 11. 2026, přání majitele): podržení „Poslat“ 2 s (jako Android) a Ano pošle hlášení jako důležité.
    /// Nikde se nenabízí; takové odeslání nebrzdí pojistka proti zahlcení.
    func poslat(appModel: Model, dulezite: Bool = false) {
        guard !posila else { return }
        posila = true; kod = nil; chyba = nil
        // pojistka proti zahlcení (ReportThrottle, od 1.4-rc22): nad limit se jen tváří odeslaně – kód naposledy odeslaného
        let ud = UserDefaults.standard
        let ted = Int64(Date().timeIntervalSince1970 * 1000)
        // dávka snímků bez limitu (přání majitele 27. 11. 2026) – brzdí se jen hlášení bez snímků
        let sDavkouTed = sDavkou && !ZaznamSnimku.shared.nahrava && ZaznamSnimku.shared.davky.first != nil
        if !sDavkouTed, !dulezite, let posledni = ud.string(forKey: "hl_posledni_kod"),
           !HlaseniIos.shared.smiRucne(historie: ud.string(forKey: "hl_historie") ?? "", nyni: ted) {
            Zaznam.pis("SEND|omezeno – nic se neposlalo")
            Task { @MainActor [weak self] in
                try? await Task.sleep(nanoseconds: 2_500_000_000)
                guard let self else { return }
                self.posila = false; self.kod = posledni; self.popis = ""
            }
            return
        }
        let tajne = [DeeplUlozeni.nactiKlic(), Ps5Model.shared.ucet?.id].compactMap { $0 } + XboxUcet.tajne + Ps5Ulozeni.tajne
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
            let vysledek = await Self.odeslat(zip, druh: davka != nil ? HlaseniIos.shared.druhSnimky : HlaseniIos.shared.druh, kategorie: kat, dulezite: dulezite)
            guard let self else { return }
            self.posila = false
            if vysledek.hasPrefix("!") { self.chyba = Texty.t(String(vysledek.dropFirst())) } else {
                self.kod = vysledek; self.popis = ""
                let u = UserDefaults.standard
                if davka == nil { u.set(HlaseniIos.shared.zapsatRucne(historie: u.string(forKey: "hl_historie") ?? "",
                                                    nyni: Int64(Date().timeIntervalSince1970 * 1000)), forKey: "hl_historie") }
                u.set(vysledek, forKey: "hl_posledni_kod")
                // kód si aplikace pamatuje kvůli odpovědi vývojáře (OdpovediVyvojare – ptá se jen na své kódy)
                OdpovediKody.pamatuj(vysledek)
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
        let hotove = GameList.hotoveZaznam(hra: d.string(forKey: "hra_id") ?? "", cil: d.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad)
        r.append("Hotové překlady: " + (hotove.isEmpty ? "žádné" : hotove))
        // volby hráče: jen přepínače a čísla (názvy klíčů a hodnoty, žádné texty – ty můžou být účty nebo adresy)
        // jen vlastní klíče ReCaptionu (začínají malým písmenem, bez teček: hra_id, tipy@…, tv_barvaPisma) – systémové klíče
        // iOS (INNext…, ActivePrototyping…, Apple…, NS…, com.apple.…, kCF…) jsou v hlášení jen šum
        let volby = d.dictionaryRepresentation().compactMap { k, v -> String? in
            guard k.range(of: "^[a-z][A-Za-z0-9_@\\-]*$", options: .regularExpression) != nil, !k.hasPrefix("kCF") else { return nil }
            // NSNumber jde převést na Bool vždy – přepínač se pozná podle typu CFBoolean
            guard let n = v as? NSNumber else { return nil }
            if CFGetTypeID(n) == CFBooleanGetTypeID() { return "\(k)=\(n.boolValue ? "ano" : "ne")" }
            return "\(k)=\(n)"
        }.sorted()
        if !volby.isEmpty { r.append("Volby: " + volby.joined(separator: ", ")) }
        r.append("TV: připojeno \(m.tv.pripojeno) · " + m.tv.televize.map { "\($0.nazev) \($0.platforma ?? "") \($0.verze ?? "")" }.joined(separator: ", "))
        if let h = ps5.host { r.append("PS5: \(h.nazev) \(h.ip)") } else { r.append("PS5: nespárováno") }
        r.append("Spojení: \(ps5.spojeniStav.map { "\($0)" } ?? "neběží") · snímků \(ps5.snimku) · dekódováno \(ps5.dekodovanychSnimku)")
        if let dni = Platnost.zbyvaDni() { r.append("Platnost: zbývá dní \(dni)") }
        r.append("")
        r.append("=== události ===")
        r.append(Zaznam.vse)
        if !Zaznam.minuleSpusteni.isEmpty {
            r.append("")
            r.append("=== události z minulého spuštění (uložené při přechodu do pozadí) ===")
            r.append(String(Zaznam.minuleSpusteni.suffix(30_000)))
        }
        // konec záznamu vlastního spojení s PS5 – jako ps5-spojeni.txt v hlášení z Androidu
        // jen bezpečné řádky – bez klíčů, kódu z PS5 a podrobných řádků [V] (Ps5ZaznamFiltr)
        let predchozi = Ps5ZaznamFiltr.bezpecne(Ps5Connection.konecZaznamu(radku: 120, predchozi: true))
        if !predchozi.isEmpty {
            r.append("")
            r.append("=== předchozí pokus o spojení s PlayStationem (vlastní spojení) ===")
            r.append(predchozi)
        }
        let knihovna = Ps5ZaznamFiltr.bezpecne(Ps5Connection.konecZaznamu(radku: 120))
        if !knihovna.isEmpty {
            r.append("")
            r.append("=== spojení s PlayStationem (vlastní spojení) ===")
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
                     XboxUcet.jmenoHrace, XboxUcet.jmenoKonzole == "Xbox" ? nil : XboxUcet.jmenoKonzole].compactMap { $0 } + XboxUcet.tajne + Ps5Ulozeni.tajne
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
            // i k automatickému hlášení může vývojář odpovědět
            if !vysledek.hasPrefix("!") { OdpovediKody.pamatuj(vysledek) }
            Zaznam.pis("AUTOSEND|\(duvod)|" + (vysledek.hasPrefix("!") ? vysledek : "ok \(vysledek)"))
        }
        #endif
    }

    /// Adresa schránky z hlaseni.json → POST ZIPu → „KÓD“ nebo „!klíč chyby“.

    private static func odeslat(_ zip: Data, druh: String, auto: String? = nil, kategorie: String = "", dulezite: Bool = false) async -> String {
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
        if dulezite { req.setValue("1", forHTTPHeaderField: "X-ReCaption-Dulezite") }
        guard let vysledek = try? await URLSession.shared.upload(for: req, from: zip),
              let http = vysledek.1 as? HTTPURLResponse else { return "!" + h.chybaSite }
        return h.odpoved(stav: Int32(http.statusCode), telo: String(data: vysledek.0, encoding: .utf8) ?? "")
    }
}

/// Skupina v Nastavení: popis, Poslat, výsledek (kód s Kopírovat).
struct HlaseniSekce: View {
    /// Jak dlouho podržet Poslat pro dotaz „Odeslat jako důležité?“ – stejně jako Android (2 s).
    static let drzeni: Double = 2
    @ObservedObject var appModel: Model
    /// Předvyplněný popis (Odpovědět na odpověď vývojáře: „Re: K7M2-QX9P“).
    var predvyplnit: String? = nil
    @StateObject private var model = HlaseniModel()
    @ObservedObject private var snimky = ZaznamSnimku.shared
    @State private var dotazDulezite = false
    /// Tlačítko Poslat bylo podržené 2 s – puštění prstu pak neposílá.
    @State private var podrzeno = false

    var body: some View {
        Section(Texty.t("hl_sekce")) {
            TextField(Texty.t("hl_popis"), text: $model.popis, axis: .vertical)
                .lineLimit(2...5)
            // čeho se hlášení týká (výchozí nic, „Vše“ označí/odznačí všechny) – texty snd_cat_… jako na Androidu
            Toggle(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "snd_cat_all"), isOn: Binding(
                get: { model.kategorie.count == HlaseniIos.shared.kategorie.count },
                set: { model.kategorie = $0 ? Set(HlaseniIos.shared.kategorie) : [] }))
                .font(.body.bold())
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
                // Podržení 2 s (jako Android, ReportSender.IMPORTANT_HOLD_MS) = dotaz „Odeslat jako důležité?“ (skrytá hvězdička),
                // klepnutí = odeslat jako dřív. Dřívější onTapGesture + onLongPressGesture(3 s) ve Form nefungovalo (řádek seznamu
                // dotyk převzal a dlouhé podržení se zrušilo) – teď Button s vlastním stylem, který měří, jak dlouho je stisknutý.
                Button {
                    // po podržení už puštění prstu nic neposílá – rozhodne dotaz
                    if podrzeno { podrzeno = false; return }
                    model.poslat(appModel: appModel)
                } label: {
                    Text(Texty.t("hl_poslat"))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .buttonStyle(PodrzeniStyl {
                    podrzeno = true
                    UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
                    dotazDulezite = true
                })
            }
            if let kod = model.kod {
                Text(Texty.t("hl_kod", kod)).foregroundColor(.green)
                Button(Texty.t("hl_kopirovat")) { UIPasteboard.general.string = kod }
            }
            if let chyba = model.chyba { Text(chyba).foregroundColor(.red) }
            Text(Texty.t("hl_soukromi")).font(.footnote).foregroundColor(.secondary)
            Text(Texty.t("snd_reply")).font(.footnote).foregroundColor(.secondary)
        }
        .alert(Texty.t("hl_dulezite_dotaz"), isPresented: $dotazDulezite) {
            Button(Texty.t("hl_dulezite_odeslat")) { podrzeno = false; model.poslat(appModel: appModel, dulezite: true) }
            Button(Texty.t("hl_dulezite_ne"), role: .cancel) { podrzeno = false }
        }
        .onAppear { if let p = predvyplnit, model.popis.isEmpty, model.kod == nil { model.popis = p } }
    }
}

/// Styl tlačítka, který po [HlaseniSekce.drzeni] stisku zavolá [podrzeno] (podržení Poslat = skrytá hvězdička).
struct PodrzeniStyl: ButtonStyle {
    let podrzeno: () -> Void

    func makeBody(configuration: Configuration) -> some View {
        PodrzeniObsah(stisknuto: configuration.isPressed, podrzeno: podrzeno) { configuration.label }
    }
}

private struct PodrzeniObsah<Obsah: View>: View {
    let stisknuto: Bool
    let podrzeno: () -> Void
    @ViewBuilder let obsah: () -> Obsah
    @State private var casovac: DispatchWorkItem?

    var body: some View {
        obsah()
            .foregroundColor(.accentColor)
            .opacity(stisknuto ? 0.5 : 1)
            .onChange(of: stisknuto) { ted in
                casovac?.cancel()
                casovac = nil
                guard ted else { return }
                let w = DispatchWorkItem { podrzeno() }
                casovac = w
                DispatchQueue.main.asyncAfter(deadline: .now() + HlaseniSekce.drzeni, execute: w)
            }
    }
}
