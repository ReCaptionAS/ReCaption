// Nastavení Android TV z iPhonu (1. 12. 2026): v režimu „Android TV samostatně“ (TV box čte titulky sám) nastaví iPhone
// všechno, co jde nastavit v TV – stejně jako telefon s Androidem v režimu „Nastavuji TV“ (RemoteClient). TV je hlavní:
// po spojení si iPhone stáhne její nastavení (op=stav), ukáže ho a každou změnu pošle hned jako rozdíl (op=zmen).
// Jazyky, hra, písmo, pruh, oblasti a čtení popisuje most NastaveniTv.kt (texty společné s Androidem), DeepL (op=deepl),
// spárování PS5 osmimístným číslem (op=kod, TV spáruje sama) a 🔵 účet (PomocnikPrihlaseni) jsou tady zvlášť.
// Kde TV je, iPhone pozná ze čtverečku v TV (⚙ Nastavení → Obecné → Nastavit z telefonu) – načte ho tady kamerou,
// nebo Fotoaparátem a tlačítkem „Otevřít v aplikaci ReCaption“ na stránce z TV. Jen adresy domácí sítě.

import SwiftUI
import Network
import VisionKit
import Jadro

@MainActor
final class NastaveniTvModel: ObservableObject {
    static let shared = NastaveniTvModel()
    private static let klicCile = "ntv_cil"

    struct Cil: Equatable {
        let host: String
        let port: UInt16
        let klic: String
        var jmeno: String
    }

    @Published private(set) var cil: Cil?
    @Published private(set) var tv: NastaveniTv?
    @Published private(set) var radky: [RadekTv] = []
    @Published private(set) var pripojuje = false
    /// Potíž k zobrazení oranžově (TV nedostupná, starší ReCaption v TV, změnu odmítla…); nil = v pořádku.
    @Published private(set) var potiz: String?
    @Published private(set) var info: (ucet: String?, parovani: String, ps5: String, deepl: Bool)?
    @Published var deeplOdmitnut = false

    private init() {
        if let s = UserDefaults.standard.string(forKey: NastaveniTvModel.klicCile) { cil = NastaveniTvModel.rozeber(s) }
    }

    private static func rozeber(_ s: String) -> Cil? {
        let d = s.split(separator: "|", omittingEmptySubsequences: false).map(String.init)
        guard d.count >= 3, let port = UInt16(d[1]) else { return nil }
        return Cil(host: d[0], port: port, klic: d[2], jmeno: d.count > 3 ? d[3] : "")
    }

    /// Čtvereček z TV nebo odkaz ze stránky z TV → zapamatovat a připojit; cizí adresa → false.
    @discardableResult
    func pouzij(odkaz: String) -> Bool {
        guard let s = NastaveniTvMost.shared.cil(odkaz: odkaz), let c = Self.rozeber(s) else { return false }
        UserDefaults.standard.set(s, forKey: Self.klicCile)
        cil = c
        Zaznam.pis("NASTAVENI_TV|cíl z odkazu")
        pripojit()
        return true
    }

    /// Odkaz z přihlášení účtem (stránka z TV) – jen zapamatovat TV, nepřipojovat (hráč zrovna přihlašuje účet).
    func zapamatuj(odkaz: String) {
        guard cil == nil, let s = NastaveniTvMost.shared.cil(odkaz: odkaz), let c = Self.rozeber(s) else { return }
        UserDefaults.standard.set(s, forKey: Self.klicCile)
        cil = c
    }

    func odpojit() {
        UserDefaults.standard.removeObject(forKey: Self.klicCile)
        cil = nil; tv = nil; radky = []; potiz = nil; info = nil
    }

    /// Stáhne celé nastavení TV (TV je hlavní) a stav účtu / spárování.
    func pripojit() {
        guard let cil, !pripojuje else { return }
        pripojuje = true
        Task {
            let odpoved = await Self.posli(cil, NastaveniTvMost.shared.teloStav())
            pripojuje = false
            guard let odpoved else { potiz = ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "sp_off"); return }
            if odpoved.stav == 200, odpoved.telo.trimmingCharacters(in: .whitespacesAndNewlines) == "VERZE" {
                potiz = ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "rs_st_version"); return
            }
            guard odpoved.stav == 200, let n = NastaveniTvMost.shared.nacti(snimek: odpoved.telo) else {
                potiz = ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "rs_st_version"); return
            }
            potiz = nil
            tv = n
            if self.cil?.jmeno.isEmpty ?? false { self.cil?.jmeno = n.jmeno }
            radky = n.radky(jazykKod: Texty.jazyk)
            Zaznam.pis("NASTAVENI_TV|připojeno")
            obnovInfo()
        }
    }

    /// Hráč změnil volbu → hned v iPhonu a rozdíl do TV. Když TV změnu nevezme, načte se znovu, co TV opravdu má.
    func zvol(_ radek: RadekTv, _ index: Int) {
        guard let tv, let cil, let data = tv.zvol(klic: radek.klic, index: Int32(index)) else { return }
        radky = tv.radky(jazykKod: Texty.jazyk)
        Task {
            let o = await Self.posli(cil, NastaveniTvMost.shared.teloZmen(data: data))
            vyhodnot(o)
        }
    }

    func deeplKlic(_ klic: String) {
        guard let cil, !klic.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        deeplOdmitnut = false
        Task {
            let o = await Self.posli(cil, NastaveniTvMost.shared.teloDeeplKlic(klic: klic))
            if o?.telo.trimmingCharacters(in: .whitespacesAndNewlines) == "REJECTED" { deeplOdmitnut = true; return }
            if vyhodnot(o) { tv?.maKlicDeepl = true; tv?.deeplZapnuty = true; objectWillChange.send(); obnovInfo() }
        }
    }

    func deeplZapnout(_ zap: Bool) {
        guard let cil else { return }
        tv?.deeplZapnuty = zap; objectWillChange.send()
        Task { vyhodnot(await Self.posli(cil, NastaveniTvMost.shared.teloDeeplZapnout(zapnout: zap))) }
    }

    /// Osmimístné číslo z PS5 → TV spáruje sama; false = číslo nemá 8 číslic.
    func sparovat(_ cislo: String) -> Bool {
        guard let cil, let telo = NastaveniTvMost.shared.teloKod(cislo: cislo) else { return false }
        Task {
            _ = await Self.posli(cil, telo)
            obnovInfo()
            // párování trvá – stav se ještě chvíli doptává
            for _ in 0..<15 {
                try? await Task.sleep(nanoseconds: 2_000_000_000)
                obnovInfo()
                if info?.parovani != "busy" { break }
            }
        }
        return true
    }

    func obnovInfo() {
        guard let cil else { return }
        Task {
            guard let o = await Self.posli(cil, NastaveniTvMost.shared.teloInfo()), o.stav == 200,
                  let s = NastaveniTvMost.shared.info(telo: o.telo) else { return }
            let d = s.split(separator: "|", omittingEmptySubsequences: false).map(String.init)
            guard d.count >= 4 else { return }
            let ucet: String? = d[0] == "-" ? nil : d[0]
            info = (ucet: ucet, parovani: d[1], ps5: d[2], deepl: d[3] == "true")
        }
    }

    /// Odpověď TV na změnu → stav; true = přijato.
    @discardableResult
    private func vyhodnot(_ o: (stav: Int, telo: String)?) -> Bool {
        let r = NastaveniTvMost.shared.odpoved(stav: Int32(o?.stav ?? 0), telo: o?.telo)
        let j = Texty.jazyk
        switch r {
        case "OK": potiz = nil; return true
        case "UNREACHABLE": potiz = ReCaptionJadro.shared.text(lang: j, key: "sp_off")
        case "VERSION": potiz = ReCaptionJadro.shared.text(lang: j, key: "rs_st_version")
        default: potiz = ReCaptionJadro.shared.text(lang: j, key: "rs_st_bad")
        }
        Zaznam.pis("NASTAVENI_TV|změna: \(r)")
        // iPhone ukáže zase to, co TV opravdu má
        if r != "UNREACHABLE" { pripojit() }
        return false
    }

    /// Jednoduchý požadavek HTTP přímo po TCP (jako PomocnikPrihlaseni.post / LoginClient.request na Androidu) – po domácí
    /// síti, bez ATS. nil = TV nedostupná.
    nonisolated static func posli(_ cil: Cil, _ telo: String) async -> (stav: Int, telo: String)? {
        await withCheckedContinuation { (pokracovani: CheckedContinuation<(stav: Int, telo: String)?, Never>) in
            guard let p = NWEndpoint.Port(rawValue: cil.port) else { pokracovani.resume(returning: nil); return }
            let spojeni = NWConnection(host: NWEndpoint.Host(cil.host), port: p, using: .tcp)
            let fronta = DispatchQueue(label: "nastaveni-tv")
            let stav = NastaveniTvPozadavek()
            func konec(_ v: (stav: Int, telo: String)?) {
                guard !stav.skonceno else { return }
                stav.skonceno = true
                spojeni.cancel()
                pokracovani.resume(returning: v)
            }
            let data = Data(telo.utf8)
            let cesta = NastaveniTvMost.shared.cesta(klic: cil.klic)
            let hlava = "POST \(cesta) HTTP/1.1\r\nHost: \(cil.host):\(cil.port)\r\n" +
                "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: \(data.count)\r\nConnection: close\r\n\r\n"
            func cti() {
                spojeni.receive(minimumIncompleteLength: 1, maximumLength: 65536) { kus, _, jeKonec, chyba in
                    if let kus { stav.prijato.append(kus) }
                    if jeKonec || chyba != nil {
                        if stav.prijato.isEmpty { konec(nil); return }
                        let text = String(decoding: stav.prijato, as: UTF8.self)
                        let kod = text.components(separatedBy: "\r\n").first?.split(separator: " ").dropFirst().first.flatMap { Int($0) } ?? 0
                        let odpoved = text.components(separatedBy: "\r\n\r\n").dropFirst().joined(separator: "\r\n\r\n")
                        konec((kod, odpoved))
                    } else { cti() }
                }
            }
            spojeni.stateUpdateHandler = { s in
                switch s {
                case .ready:
                    spojeni.send(content: Data(hlava.utf8) + data, completion: .contentProcessed { chyba in
                        if chyba != nil { konec(nil) } else { cti() }
                    })
                case .failed, .waiting: konec(nil)
                default: break
                }
            }
            spojeni.start(queue: fronta)
            // DeepL si TV ověřuje u DeepL – delší čekání
            fronta.asyncAfter(deadline: .now() + 15) { konec(nil) }
        }
    }
}

/// Stav jednoho požadavku NastaveniTvModel.posli (čte a píše jen fronta toho požadavku).
private final class NastaveniTvPozadavek: @unchecked Sendable {
    var skonceno = false
    var prijato = Data()
}

private func tj(_ klic: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: klic) }
/// Společný text s jedním „%s“ (Kotlin) – String(format:) by u %s čekal řetězec z C.
private func tjs(_ klic: String, _ hodnota: String) -> String { tj(klic).replacingOccurrences(of: "%s", with: hodnota) }

/// Obrazovka Nastavení TV (z Nastavení → Typ TV → Android TV · Samostatně).
struct NastaveniTvScreen: View {
    @ObservedObject private var model = NastaveniTvModel.shared
    @State private var ctverecek = false
    @State private var cislo = ""
    @State private var spatneCislo = false
    @State private var deepl = ""

    var body: some View {
        Form {
            if let cil = model.cil {
                Section {
                    HStack {
                        Text(cil.jmeno.isEmpty ? "Android TV" : cil.jmeno).font(.headline)
                        Spacer()
                        if model.pripojuje { ProgressView() }
                    }
                    if let potiz = model.potiz {
                        Text(potiz).foregroundColor(.orange)
                        Button(Texty.t("ntv_znovu")) { model.pripojit() }
                    } else if model.tv != nil {
                        Text(tj("rs_st_ok")).foregroundColor(.green)
                    }
                    if model.tv?.pruh == 0 { Text(Texty.t("ntv_pruh_ne")).font(.footnote).foregroundColor(.orange) }
                    if NastaveniTvCtecka.dostupna { Button(Texty.t("ntv_jina")) { ctverecek = true } }
                    Button(Texty.t("ntv_odpojit"), role: .destructive) { model.odpojit() }
                }
            } else {
                Section {
                    Text(Texty.t("ntv_jak")).foregroundColor(.secondary)
                    if NastaveniTvCtecka.dostupna {
                        Button(Texty.t("ntv_nacist")) { ctverecek = true }.accessibilityIdentifier("ntv_nacist")
                    }
                    Text(Texty.t("ntv_fotoaparat")).font(.footnote).foregroundColor(.secondary)
                }
            }

            if let tv = model.tv {
                // jazyky, hra, písmo, pruh, oblasti, čtení – pořadí a texty jako na Androidu (most NastaveniTv.kt)
                ForEach(skupiny) { skupina in
                    Section(skupina.nazev) {
                        ForEach(skupina.radky, id: \.klic) { radek($0) }
                    }
                }

                Section(tj("wz_tr")) {
                    if tv.maKlicDeepl {
                        Toggle("DeepL", isOn: Binding(get: { tv.deeplZapnuty }, set: { model.deeplZapnout($0) }))
                    }
                    SecureField(Texty.t("ntv_deepl_klic"), text: $deepl)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                    Button(Texty.t("ntv_deepl_poslat")) { model.deeplKlic(deepl); deepl = "" }
                        .disabled(deepl.trimmingCharacters(in: .whitespaces).isEmpty)
                    if model.deeplOdmitnut { Text(tj("sp_deepl_bad")).foregroundColor(.orange) }
                    else if model.info?.deepl == true { Text(tj("sp_deepl_ok")).foregroundColor(.green) }
                }

                Section(Texty.t("pp_nadpis")) {
                    if let ucet = model.info?.ucet {
                        Text(tjs("sp_acc_ok", ucet.isEmpty ? "?" : ucet)).foregroundColor(.green)
                    } else {
                        Text(tj("sp_acc_none")).foregroundColor(.secondary)
                    }
                    Button(Texty.t("ntv_ucet")) {
                        if let c = model.cil { PomocnikPrihlaseni.shared.otevriPro(host: c.host, port: c.port, klic: c.klic) }
                    }
                }

                Section("PlayStation 5") {
                    let ucet = model.info?.ucet ?? "?"
                    switch model.info?.parovani {
                    case "ok": Text(tjs("sp_pair_ok", model.info?.ps5 ?? "")).foregroundColor(.green)
                    case "busy": HStack { ProgressView(); Text(tj("sp_pair_busy")) }
                    case "fail": Text(tjs("sp_pair_fail", ucet)).foregroundColor(.orange)
                    default: EmptyView()
                    }
                    Text(tjs("sp_ps5_how", ucet)).font(.footnote).foregroundColor(.secondary)
                    TextField("1234 5678", text: $cislo).keyboardType(.numberPad)
                    KameraTlacitko(rezim: .ps5Kod) { cislo = $0.hodnota }
                    Button(tj("sp_pair_btn")) { spatneCislo = !model.sparovat(cislo) }
                    if spatneCislo { Text(tj("sp_bad_pin")).foregroundColor(.orange) }
                }
            }
        }
        .navigationTitle(Texty.t("ntv_nadpis"))
        .onAppear { if model.cil != nil, model.tv == nil { model.pripojit() } else { model.obnovInfo() } }
        .refreshable { model.pripojit() }
        .fullScreenCover(isPresented: $ctverecek) {
            NastaveniTvCtecka { odkaz in
                ctverecek = false
                if let odkaz { model.pouzij(odkaz: odkaz) }
            }
        }
    }

    /// Řádky po skupinách v pořadí, jak je poslal most.
    private struct Skupina: Identifiable {
        let nazev: String
        var radky: [RadekTv]
        var id: String { nazev }
    }

    private var skupiny: [Skupina] {
        var out: [Skupina] = []
        for r in model.radky {
            if let i = out.firstIndex(where: { $0.nazev == r.skupina }) { out[i].radky.append(r) } else { out.append(Skupina(nazev: r.skupina, radky: [r])) }
        }
        return out
    }

    @ViewBuilder private func radek(_ r: RadekTv) -> some View {
        if r.prepinac {
            Toggle(r.nazev, isOn: Binding(get: { r.vybrano > 0 }, set: { model.zvol(r, $0 ? 1 : 0) }))
        } else if r.vybrano < 0 {
            Text(r.nazev).font(.footnote).foregroundColor(.secondary)
        } else {
            Picker(r.nazev, selection: Binding(get: { Int(r.vybrano) }, set: { model.zvol(r, $0) })) {
                ForEach(Array(r.moznosti.enumerated()), id: \.offset) { Text($0.element).tag($0.offset) }
            }
            .pickerStyle(.navigationLink)
        }
    }
}

/// Čtečka čtverečku z TV (VisionKit, iOS 16+, jako Kamera.swift). Vrátí přečtený odkaz, nil = zavřeno.
struct NastaveniTvCtecka: View {
    let hotovo: (String?) -> Void

    static var dostupna: Bool {
        if #available(iOS 16.0, *) { return DataScannerViewController.isSupported }
        return false
    }

    var body: some View {
        ZStack(alignment: .topTrailing) {
            if #available(iOS 16.0, *) {
                NastaveniTvSkener { hotovo($0) }.ignoresSafeArea()
            }
            Button(Texty.t("ps5_zavrit")) { hotovo(nil) }
                .padding(12).background(Color.black.opacity(0.6)).cornerRadius(10).padding()
        }
        .background(Color.black.ignoresSafeArea())
    }
}

@available(iOS 16.0, *)
private struct NastaveniTvSkener: UIViewControllerRepresentable {
    let hotovo: (String) -> Void

    func makeCoordinator() -> Koordinator { Koordinator(hotovo: hotovo) }

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let v = DataScannerViewController(recognizedDataTypes: [.barcode(symbologies: [.qr])], qualityLevel: .balanced,
                                          isHighlightingEnabled: true)
        v.delegate = context.coordinator
        // spustit až po vložení do okna (jako Kamera.swift) – hned v makeUIViewController se čtení nespustí
        DispatchQueue.main.async { try? v.startScanning() }
        return v
    }

    func updateUIViewController(_ v: DataScannerViewController, context: Context) {}

    static func dismantleUIViewController(_ v: DataScannerViewController, coordinator: Koordinator) {
        v.stopScanning()
    }

    @MainActor final class Koordinator: NSObject, DataScannerViewControllerDelegate {
        let hotovo: (String) -> Void
        private var hotovoUz = false

        init(hotovo: @escaping (String) -> Void) { self.hotovo = hotovo }

        func dataScanner(_ v: DataScannerViewController, didAdd polozky: [RecognizedItem], allItems: [RecognizedItem]) {
            for p in polozky {
                // jen čtvereček z TV s adresou domácí sítě; cizí kód se přeskočí a čte se dál
                if case .barcode(let kod) = p, let text = kod.payloadStringValue, !hotovoUz,
                   NastaveniTvMost.shared.cil(odkaz: text) != nil {
                    hotovoUz = true
                    hotovo(text)
                    return
                }
            }
        }
    }
}
