// ReCaption pro iPhone – čtečka pro TV LG / Samsung (zkušební).
// Díl 1: iPhone se ukáže aplikaci ReCaption v TV a pošle jí zkušební větu.
// Další díly (spojení s PS5, čtení a překlad) viz ios/CTI-ME.md.

import SwiftUI
import UIKit

@main
struct ReCaptionApp: App {
    @StateObject private var model = Model()
    @StateObject private var pomocnik = PomocnikPrihlaseni.shared
    @Environment(\.scenePhase) private var faze

    var body: some Scene {
        WindowGroup {
            NavigationStack {
                Domu(model: model)
            }
            // Po změně jazyka aplikace (Nastavení) se celý strom znovu vykreslí – Texty.t() čte Texty.jazyk
            // přímo, ne přes @Published, tohle je nejjednodušší způsob, jak to bez přepisu všech stránek promítnout.
            .id(model.jazykVerze)
            .preferredColorScheme(.dark)
            // relace offline překladače (iOS 18+) pro jazyk překladu z Titulků – OfflinePreklad.swift
            .modifier(OfflinePrekladUkol())
            // titulky z PS5 do TV – i když se spojí z Domů a stránka Konzole se neotevře
            // recaption://login?… ze stránky Android TV – přihlášení účtem pro TV (PomocnikPrihlaseni.swift)
            // tatáž TV se zapamatuje i pro Nastavení TV z iPhonu (NastaveniTv.swift); recaption://tv = rovnou Nastavení TV
            .onOpenURL { url in
                if url.absoluteString.hasPrefix("recaption://tv") {
                    NastaveniTvModel.shared.pouzij(odkaz: url.absoluteString)
                    UserDefaults.standard.set(TypTv.androidCte.rawValue, forKey: TypTv.klic)
                } else {
                    PomocnikPrihlaseni.shared.otevri(url)
                    if url.absoluteString.hasPrefix("recaption://login") { NastaveniTvModel.shared.zapamatuj(odkaz: url.absoluteString) }
                }
            }
            .sheet(item: $pomocnik.cil) { _ in PomocnikPrihlaseniView() }
            .onAppear {
                Zaznam.hlidatPamet()
                let m = model
                Ps5Model.shared.naTv = { [weak m] text, original in m?.posliTitulek(text, original: original) }
                Ps5Model.shared.naTvUkol = { [weak m] zprava in m?.posliZpravu(zprava) }
                // pády a zamrznutí z minulých spuštění (MetricKit) → automatické hlášení, jen technický otisk
                PadyIos.spustit()
            }
        }
        .onChange(of: faze) { f in
            switch f {
            case .active:
                // jak dlouho byla aplikace pryč (hlášení: krátké odchody rušily spojení s PS5)
                if let od = PobytNaPozadi.od {
                    Zaznam.pis("APP|popředí · na pozadí \(Int(Date().timeIntervalSince(od) * 1000)) ms")
                    PobytNaPozadi.od = nil
                } else {
                    Zaznam.pis("APP|popředí")
                }
                // telefon leží u TV celou hru – displej nezhasínat, jinak iOS aplikaci zastaví
                UIApplication.shared.isIdleTimerDisabled = true
                model.start()
                Ps5Model.shared.zPozadi()
                Repliky.start()
                NovaVerze.shared.zjistit()
                // odpovědi vývojáře na odeslaná hlášení: jen s nějakým kódem, nejvýš 1× za 30 min
                OdpovediVyvojare.shared.zjistit()
                Pocitadlo.start()
                ZaznamVSiti.shared.obnovit()
            case .background:
                PobytNaPozadi.od = Date()
                Zaznam.pis("APP|pozadí")
                Zaznam.ulozit()
                UIApplication.shared.isIdleTimerDisabled = false
                Ps5Model.shared.doPozadi()
                Repliky.ulozitTed()
                Task { await OfflinePreklad.shared.ulozitPamet() }
                Pocitadlo.stop()
                model.stop()
            case .inactive:
                // Ovládací centrum, notifikace, přepínání aplikací – spojení se tím neruší (jen do záznamu)
                Zaznam.pis("APP|neaktivní")
            default:
                break
            }
        }
    }
}

/// Kdy aplikace odešla na pozadí (nil = je vidět) – délka pobytu jde při návratu do záznamu.
enum PobytNaPozadi {
    static var od: Date?
}

final class Model: ObservableObject {
    @Published var tv = TvServer.Stav()
    @Published var adresa: String?
    @Published var jazykVerze = 0

    private let server = TvServer()
    /// Zkouška na GitHubu: aplikace spuštěná s `-zkouska` pošle zkušební větu hned po ohlášení TV.
    private let zkouska = ProcessInfo.processInfo.arguments.contains("-zkouska")
    private var skryti: DispatchWorkItem?
    /// Stav pro TV (TvStav) každé 2 s – posílá se jen změna, nebo když přibude připojená TV.
    private var stavCasovac: Timer?
    private var posledniStav = ""
    private var pripojenychTv = 0

    /// Poslední model aplikace – pro automatické hlášení z Ps5Model (stav TV v hlášení).
    static weak var posledni: Model?

    init() {
        Model.posledni = self
        server.onStav = { [weak self] s in
            guard let self else { return }
            self.tv = s
            if s.pripojeno > self.pripojenychTv { self.posledniStav = "" }   // nová TV dostane stav hned
            self.pripojenychTv = s.pripojeno
        }
        server.onOhlaseni = { [weak self] o in
            guard let self else { return }
            // jiná TV než naposledy = její vlastní vzhled pruhu (ProfilTv) → všem TV nové volby
            if ProfilTv.ohlaseni(o) { self.server.posliNastaveni() }
            guard self.zkouska else { return }
            self.zkusebniVeta()
        }
        // vzhled pruhu změněný v Titulkách → TV hned dostane nové volby
        NotificationCenter.default.addObserver(forName: VzhledNastaveni.zmeneno, object: nil, queue: .main) { [weak self] _ in
            self?.server.posliNastaveni()
        }
    }

    func start() {
        adresa = Sit.adresaWifi()
        server.start()
        GameList.spustit()
        stavCasovac?.invalidate()
        posledniStav = ""
        stavCasovac = Timer.scheduledTimer(withTimeInterval: 2, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.posliStav() }   // assumeIsolated až od iOS 17
        }
    }

    func stop() {
        stavCasovac?.invalidate(); stavCasovac = nil
        server.stop()
    }

    @MainActor private func posliStav() {
        guard tv.pripojeno > 0 else { return }
        let z = TvStav.zprava()
        guard z != posledniStav else { return }
        posledniStav = z
        server.posliZpravu(z)
    }

    func zkusebniVeta() {
        server.ukaz(Texty.t("test_text"))
        skryti?.cancel()
        let s = DispatchWorkItem { [weak self] in self?.server.skryj() }
        skryti = s
        DispatchQueue.main.asyncAfter(deadline: .now() + 5, execute: s)
    }

    /// Titulek z PS5 (díl 2/3, Ps5Screen) do TV – "" schová pruh; na rozdíl od zkusebniVeta se neschovává samo.
    /// [original] = anglický titulek (pod překladem, je-li v Titulkách zapnutý originál).
    func posliTitulek(_ text: String, original: String? = nil) {
        skryti?.cancel()
        if text.isEmpty || Pozastaveni.aktivni { server.skryj() } else { server.ukaz(text, original: original) }
    }

    /// Hotová zpráva pro TV (úkol pod titulky – UkolHry.zprava) všem připojeným TV.
    func posliZpravu(_ zprava: String) {
        server.posliZpravu(zprava)
    }

    /// Jazyk aplikace (Nastavení) – uloží se a překreslí celou obrazovku.
    func zmenitJazyk(_ kod: String) {
        Texty.jazyk = kod
        UserDefaults.standard.set(kod, forKey: "jazyk_aplikace")
        jazykVerze += 1
    }

    var verze: String {
        let i = Bundle.main.infoDictionary
        let v = i?["CFBundleShortVersionString"] as? String ?? "?"
        let b = i?["CFBundleVersion"] as? String ?? "?"
        return "\(v) (\(b))"
    }
}
