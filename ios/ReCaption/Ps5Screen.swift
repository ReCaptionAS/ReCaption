// Stránka Konzole (díl 2): přihlášení účtem pro ReCaption a spárování s PS5 ruční adresou + kódem z obrazovky.
// Stejný krok jako Připojení konzole na Androidu; Najít PS5 prochází síť po adresách (Ps5Hledani).

import SwiftUI
import Jadro

@MainActor
final class Ps5Model: ObservableObject {
    /// Jediný pro celou aplikaci – spojení s PS5 běží dál i po odchodu ze stránky Konzole (jako služba na Androidu).
    static let shared = Ps5Model()

    @Published var ucet: Ps5Auth.Ucet? = Ps5Ulozeni.nactiUcet()
    @Published var host: Ps5Host? = Ps5Ulozeni.nacti()
    @Published var adresa = ""
    @Published var kod = ""
    @Published var probihaPrihlaseni = false
    @Published var probihaParovani = false
    @Published var chyba: String?
    @Published var spojeniStav: Ps5SpojeniStav?
    @Published var snimku = 0
    /// Čtení titulků v ms a velikost obrazu z PS5 – řádek dole na Domů (jako h_speed na Androidu).
    @Published var rychlostCteni = 0
    @Published var velikostObrazu = ""
    @Published var dekodovanychSnimku = 0
    @Published var posledniTitulek = ""
    @Published var posledniPreklad: String?
    @Published var deeplKlic = DeeplUlozeni.nactiKlic() ?? ""
    @Published var ucetKod = ""
    /// Proč PS5 naposledy spojení odmítla (Ps5.refusal: ACCOUNT, IN_USE…; "" = nevíme) – řádek pod konzolí na Domů.
    @Published var odmitnuti = ""
    /// Zpomalilo čtení (ReadSlowdown, jako Android) – oranžový řádek ve stavu TV.
    @Published var pomaleCteni = false
    /// Obraz z konzole opakovaně vypadává (VypadkyObrazu = NetTrouble na Androidu) – oranžový řádek na Domů a v TV.
    @Published var vypadkyObrazuVarovani = false
    private let vypadkyObrazu = VypadkyObrazu()
    /// Kdy naposledy šel do záznamu souhrn PERF| (ms od spuštění, [ms]).
    private var perfV: Int64 = 0
    private let pomale = PomaleCteni()
    /// Kdy spojení skončilo (s) – opakované výpadky (3 za 90 s, Ps5.flapping) pošlou automatické hlášení.
    private var konceSpojeni: [TimeInterval] = []
    /// Krátké výpadky dat během spojení (ms, kdy začaly) a jestli právě jeden trvá – jako stallTimes / stallLogged na Androidu.
    private var vypadky: [Int64] = []
    private var vypadekTrva = false
    /// Počet přečtených snímků při poslední změně a kdy se naposledy změnil (ms) – pozná úplné zastavení čtení.
    private var poslednePrecteno: Int64 = 0
    private var zmenaCteni: Int64 = 0
    private var cteniStoji = false

    /// Pošle hotový text do TV (Model.posliTitulek) – nastaví Ps5Screen, ať Ps5Model nemusí znát celou appku.
    var naTv: ((String, String?) -> Void)?
    /// Pošle do TV hotovou zprávu úkolu (UkolHry.zprava / schovat) – nastaví ReCaptionApp.
    var naTvUkol: ((String) -> Void)?
    private var poradiUkolu = 0
    private var poradiTipu = 0
    /// Odhad hry z titulků (OdhadHry v Jadro.kt) – Domů nabídne Přepnout / Nechat, nic se nepřepíná samo.
    private let odhadHry = OdhadHry()
    @Published var navrhHry: (id: String, nazev: String)?

    /// Přepnout na odhadnutou hru (Domů).
    func prijmoutNavrh() {
        guard let n = navrhHry else { return }
        UserDefaults.standard.set(n.id, forKey: "hra_id")
        navrhHry = nil
    }

    /// Nechat vybranou hru – tento odhad se už nenabídne (jako Prefs.dismissGameGuess na Androidu).
    func odmitnoutNavrh() {
        guard let n = navrhHry else { return }
        UserDefaults.standard.set(n.id, forKey: "hra_odhad_ne")
        navrhHry = nil
    }

    private func zkusitOdhad(_ text: String) {
        odhadHry.text(t: text)
        guard let o = odhadHry.hra() else { return }
        let d = o.split(separator: "|", maxSplits: 1).map(String.init)
        guard d.count == 2 else { return }
        // hotové překlady odhadnuté hry i s univerzálním profilem (i když hráč nabídku odmítl – jako Android)
        if UserDefaults.standard.string(forKey: GameList.klicOdhadu) != d[0] {
            UserDefaults.standard.set(d[0], forKey: GameList.klicOdhadu)
            GameList.hotoveHlidat(hra: UserDefaults.standard.string(forKey: "hra_id") ?? "", cil: JazykTitulku.cil)
        }
        guard navrhHry == nil else { return }
        let vybrana = UserDefaults.standard.string(forKey: "hra_id") ?? ""
        let odmitnuta = UserDefaults.standard.string(forKey: "hra_odhad_ne") ?? ""
        if d[0] != vybrana && d[0] != odmitnuta {
            navrhHry = (d[0], d[1])
            Zaznam.pis("GAME|guess \(d[0])")
        }
    }

    private var poradiTitulku = 0
    private var ukol: Ps5ParovaniUkol?
    private var spojeni: SpojeniKonzole?
    private var sledovaniSnimku: Timer?
    /// Hráč chce být spojený (Připojit) – po pádu se spojení obnovuje samo, dokud nestiskne Odpojit.
    private var chceSpojeni = false
    private let opakovani = Ps5Opakovani()
    private var dalsiPokus: Task<Void, Never>?
    /// Fronta titulků pro TV (Nejkratší doba titulku, Nechat déle – FrontaTitulku v Jadro.kt) a čekání na další krok.
    private let fronta = FrontaTitulku(minMs: Int32(Ps5Model.minZobrazeni))
    private var frontaKrok: DispatchWorkItem?
    /// Pořadí změny menu – pozdní překlad staršího menu se zahodí.
    private var poradiMenu = 0
    private var poradiTelefonu = 0
    private var poradiUpozorneni = 0
    private var poradiRohu = 0
    /// Tatáž replika = tentýž překlad (StalyPreklad / core RecentLines, jako Android).
    private let staly = StalyPreklad()
    static var minZobrazeni: Int {
        get { UserDefaults.standard.object(forKey: "min_show_ms") as? Int ?? Int(FrontaVolby.shared.MIN_VYCHOZI) }
        set { UserDefaults.standard.set(newValue, forKey: "min_show_ms") }
    }
    static var nechatDele: Int {
        get { UserDefaults.standard.object(forKey: "hold_ms") as? Int ?? Int(FrontaVolby.shared.DELE_VYCHOZI) }
        set { UserDefaults.standard.set(newValue, forKey: "hold_ms") }
    }
    /// Kdy se naposledy hledala PS5 po síti, protože na své adrese neodpověděla (nejvýš 1× za minutu).
    private var posledniHledani: Date?
    /// Najít PS5 při spárování: hledá se / nalezené PS5 (víc = hráč vybere).
    @Published var hledaPs5 = false
    @Published var nalezenePs5: [Ps5Hledani.Nalezena] = []
    @Published var hledaniHotovo = false
    private var pripojenoOd: Date?
    private var posledniSnimky = 0
    private var posledniDekodovane = 0
    private var zmenaDat = Date()
    private var zmenaObrazu = Date()
    /// Už bylo v tomto Připojit spojeno? Probouzí se jen na začátku – když PS5 pak usne, vypnul ji hráč (jako Android).
    private var bylPripojen = false
    /// Volba „Probouzet PlayStation“ (výchozí vypnuto jako na Androidu – probudí se na spárovaném druhém účtu).
    static var probouzet: Bool {
        get { UserDefaults.standard.bool(forKey: "ps5_probouzet") }
        set { UserDefaults.standard.set(newValue, forKey: "ps5_probouzet") }
    }

    private static func ms() -> Int64 { Int64(ProcessInfo.processInfo.systemUptime * 1000) }

    /// 1080p se s touto PS5 neosvědčilo (krátká spojení po sobě) – dál jen 720p.
    static let klic1080Selhalo = "ps5_1080_selhalo"

    /// Obraz 1080p? Silný iPhone (paměť), ne úsporný režim ani přehřátí, 1080p dřív neselhalo (ReCaptionJadro.ps5Rozliseni).
    static var vysokeRozliseni: Bool {
        let p = ProcessInfo.processInfo
        let nizky = p.isLowPowerModeEnabled || p.thermalState == .serious || p.thermalState == .critical
        return ReCaptionJadro.shared.ps5Rozliseni(pametMb: Int64(p.physicalMemory / 1_048_576), nizkyVykon: nizky,
                                                  selhalo: UserDefaults.standard.bool(forKey: klic1080Selhalo)) == 4
    }

    func prihlasitHotovo(_ kodZOdpovedi: String) {
        probihaPrihlaseni = true
        Ps5Auth.ucet(proKod: kodZOdpovedi) { [weak self] vysledek in
            guard let self else { return }
            self.probihaPrihlaseni = false
            switch vysledek {
            case .success(let u): self.ucet = u; Ps5Ulozeni.ulozUcet(u); self.chyba = nil
            case .failure: self.chyba = Texty.t("ps5_prihlaseni_chyba")
            }
        }
    }

    func jinyUcet() {
        ucet = nil
        Ps5Ulozeni.zapomenout(); host = nil
    }

    func sparovat() {
        guard let ucet else { return }
        let pin = ReCaptionJadro.shared.ps5ParsePin(input: kod)
        guard pin >= 0 else { chyba = Texty.t("ps5_kod_chyba"); return }
        guard ReCaptionJadro.shared.ps5ValidHost(s: adresa) else { chyba = Texty.t("ps5_adresa_chyba"); return }
        chyba = nil
        probihaParovani = true
        ukol = Ps5Pairing.spárovat(host: adresa, accountIdBase64: ucet.id, pin: UInt32(pin)) { [weak self] vysledek in
            guard let self else { return }
            self.probihaParovani = false
            switch vysledek {
            case .uspech(let h):
                // jiná konzole než dosud aktivní (Spárovat další) = host-id jen z hledání, staré by k ní nepatřilo
                let jina = self.parovatDalsi && self.host.map { $0.ip != h.ip } ?? false
                if jina { self.odpojit(kdo: "přepnutí PS5"); Ps5Ulozeni.hostId = "" }
                self.host = h; Ps5Ulozeni.uloz(h)
                if let n = self.nalezenePs5.first(where: { $0.ip == h.ip }), !n.id.isEmpty { Ps5Ulozeni.hostId = n.id }
                Ps5Seznam.pridat(h, id: Ps5Ulozeni.hostId)
                self.parovatDalsi = false
            case .selhani(let d, let duvod):
                self.chyba = Texty.t("ps5_parovani_chyba") + " (\(duvod))"
                // proč: odpoví na adrese vůbec PS5? (do záznamu; vypnutá Místní síť = rada s cestou do Nastavení)
                let ip = self.adresa
                Task { @MainActor [weak self] in
                    let n = await Ps5Hledani.zkus(ip: ip)
                    Zaznam.pis("PAIR|PS5 na \(ip) " + (n.map { $0.spi ? "spí" : "odpověděla" } ?? "neodpověděla"))
                    guard let self, d == "failed" else { return }
                    if Ps5Hledani.mistniSitOdeprena { self.chyba = (self.chyba ?? "") + "\n" + Texty.t("sit_odepreno") }
                    else if n == nil { self.chyba = (self.chyba ?? "") + "\n" + Texty.t("ps5_nenalezena") }
                }
            }
        }
    }

    /// Najít PS5 (spárování): jediná nalezená se rovnou vyplní, víc = seznam k výběru.
    func najitPs5() {
        guard !hledaPs5 else { return }
        hledaPs5 = true
        hledaniHotovo = false
        Task { @MainActor in
            let n = await Ps5Hledani.najdi()
            self.nalezenePs5 = n
            self.hledaPs5 = false
            self.hledaniHotovo = true
            if n.count == 1 { self.adresa = n[0].ip }
        }
    }

    func zrusitParovani() {
        ukol?.zrusit()
        probihaParovani = false
    }

    func zapomenoutPs5() {
        host = nil
        Ps5Ulozeni.zapomenout()
    }

    /// Připojit (tlačítko): od teď se spojení drží a po pádu obnovuje samo. [odklad] s = první pokus až za chvíli
    /// (návrat do aplikace krátce po odpojení – PS5 starou relaci ještě drží).
    func pripojit(odklad: Double = 0) {
        guard konzolePripravena else { return }
        chceSpojeni = true
        bylPripojen = false
        opakovani.reset()
        vypadkyObrazu.reset()
        vypadkyObrazuVarovani = false
        // ▶ krátce po ■: PS5 drží starou relaci ještě 7–8 s – hned by spojení odmítla jako obsazené
        // a další pokus by přišel až za 20 s (hlášení iPhonu 28. 11. 2026); takhle se počká jen pár sekund
        var odklad = odklad
        var poZastaveni = false
        if odklad == 0, !Konzole.jeXbox, let z = zastavenoKdy {
            let o = opakovani.odkladPoOdpojeni(odpojeno: z, nyni: Self.ms())
            if o > 0 { odklad = Double(o) / 1000; poZastaveni = true }
        }
        if odklad > 0 {
            if spojeniStav == nil { spojeniStav = .pripojovani }
            Zaznam.pis("PS5|" + (poZastaveni ? "po zastavení" : "po návratu do aplikace") + " · pokus za \(Int(odklad * 1000)) ms")
            naplanovat(za: odklad)
        } else {
            spustit()
        }
    }

    /// Další pokus: napřed zjistit, jestli PS5 nespí – spící se nebudí (Android Ps5Link.connectWhenAwake).
    private func spustit() {
        // Xbox: stav konzole (vypnutá / zapnutá) zjišťuje XboxSpojeni samo ze seznamu konzolí účtu
        if Konzole.jeXbox {
            guard chceSpojeni, spojeni == nil else { return }
            dalsiPokus?.cancel()
            noveSpojeni(nil)
            return
        }
        guard chceSpojeni, spojeni == nil, let host else { return }
        dalsiPokus?.cancel()
        if spojeniStav == nil { spojeniStav = .pripojovani }
        dalsiPokus = Task { @MainActor [weak self] in
            var host = host
            var spi = await Ps5Sonda.spi(ip: host.ip)
            guard let self, !Task.isCancelled, self.chceSpojeni, self.spojeni == nil else { return }
            Zaznam.pis("PS5|sonda " + (spi.map { $0 ? "spí" : "zapnutá" } ?? "neodpověděla"))
            // na své adrese neodpověděla: router jí mohl dát jinou – projít síť (nejvýš 1× za minutu)
            if spi == nil, self.posledniHledani.map({ Date().timeIntervalSince($0) > 60 }) ?? true {
                self.posledniHledani = Date()
                let nalezene = await Ps5Hledani.najdi()
                guard !Task.isCancelled, self.chceSpojeni, self.spojeni == nil else { return }
                if let ip = ReCaptionJadro.shared.ps5Vybrat(nalezene: nalezene.map { $0.ip + "|" + $0.id }, znameId: Ps5Ulozeni.hostId),
                   ip != host.ip, let n = nalezene.first(where: { $0.ip == ip }) {
                    Zaznam.pis("PS5|nová adresa " + ip)
                    host = Ps5Ulozeni.zmenAdresu(host, ip: ip)
                    self.host = host
                    Ps5Seznam.pridat(host, id: Ps5Ulozeni.hostId)
                    if Ps5Ulozeni.hostId.isEmpty, !n.id.isEmpty { Ps5Ulozeni.hostId = n.id }
                    spi = n.spi
                } else {
                    Zaznam.pis("PS5|hledání v síti: \(nalezene.count)")
                }
            }
            if spi == true, Self.probouzet, !self.bylPripojen,
               let zprava = ReCaptionJadro.shared.ps5ProbouzeciZprava(registKeyBase64: host.registKey.base64EncodedString()) {
                // probudit jen na začátku (Připojit), pak se připojit jako obvykle – PS5 nabíhá, spojení se zkusí znovu samo
                Zaznam.pis("PS5|probuzení")
                Ps5Sonda.probudit(ip: host.ip, zprava: zprava)
                self.noveSpojeni(host)
            } else if spi == true {
                self.spojeniStav = .spi
                self.naplanovat(za: 8)
            } else {
                self.noveSpojeni(host)
            }
        }
    }

    private func naplanovat(za sekund: Double) {
        dalsiPokus?.cancel()
        dalsiPokus = Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(sekund * 1_000_000_000))
            guard let self, !Task.isCancelled else { return }
            self.spustit()
        }
    }

    private func zmenaStavu(_ stav: Ps5SpojeniStav) {
        Zaznam.pis("PS5|\(stav)")
        // Xbox po konci už znovu nezkouší (přihlášení, chybějící konzole, moc neúspěchů – XboxRetry jako Android)
        if case .konec = stav, spojeni is XboxSpojeni { chceSpojeni = false }
        switch stav {
        case .pripojeno:
            bylPripojen = true
            odmitnuti = ""
            opakovani.pripojeno(nyni: Self.ms())
            let ted = Date()
            pripojenoOd = ted; zmenaDat = ted; zmenaObrazu = ted
            posledniSnimky = 0; posledniDekodovane = 0
            vypadky = []; vypadekTrva = false
            zmenaCteni = Self.ms(); cteniStoji = false
            spojeniStav = stav
        case .konec(let duvod):
            skoncilo(duvod)
        default:
            spojeniStav = stav
        }
    }

    /// Spojení skončilo (PS5, síť, hlídání obrazu): uvolnit a – chce-li hráč spojení – naplánovat další pokus.
    private func skoncilo(_ duvod: String) {
        // spojení skončilo samo, zatímco se drželo na pozadí (iOS přiškrtil síť, PS5 ho ukončila): žádné pokusy na pozadí,
        // po návratu spojit znovu jako po odchodu z aplikace
        if drziNaPozadi {
            konecLhuty("spojení skončilo samo (\(duvod))")
            return
        }
        if let s = spojeni as? Ps5Connection, pripojenoOd != nil {
            // proč obraz nešel: kolik dat přišlo a co z nich dekodér udělal (Poslat vývojáři)
            Zaznam.pis("PS5|obraz: " + s.poctyObrazu)
        }
        let bezObrazu = pripojenoOd != nil && dekodovanychSnimku == 0
        let bylaPs5 = spojeni is Ps5Connection
        spojeni?.odpojit()
        spojeni = nil
        pripojenoOd = nil
        snimku = 0
        dekodovanychSnimku = 0
        rychlostCteni = 0
        TitulkyCteni.vynulovatRychlost()
        naTv?("", nil)
        schovatUkol()
        Repliky.ulozitTed()
        guard chceSpojeni else { spojeniStav = .konec(duvod: duvod); return }
        // Remote Play používá jiné zařízení: nepočítá se mezi krátká spojení – čeká se, až se uvolní (jako PC 0.4)
        let obsazeno = bylaPs5 && (Ps5Connection.posledniOdmitnuti == "IN_USE" || ReCaptionJadro.shared.ps5JineZarizeni(duvod: duvod))
        let za = obsazeno ? opakovani.konecObsazeno(nyni: Self.ms()) : opakovani.konec(nyni: Self.ms())
        if opakovani.snizitKvalitu {
            // dvě krátká spojení po sobě s 1080p → od teď 720p (jako Prefs.highResFailed na Androidu)
            opakovani.snizitKvalitu = false
            UserDefaults.standard.set(true, forKey: Self.klic1080Selhalo)
            Zaznam.pis("PS5|nestabilní s 1080p → dál 720p")
        }
        // opakované výpadky → automatické hlášení (jako AutoReport.REASON_FLAPPING na Androidu)
        let t = ProcessInfo.processInfo.systemUptime
        let okno = Double(HlaseniIos.shared.oknoVypadku) / 1000
        konceSpojeni = konceSpojeni.filter { t - $0 <= okno } + [t]
        if konceSpojeni.count >= Int(HlaseniIos.shared.vypadkuNaHlaseni) {
            Zaznam.pis("PS5|flapping: \(konceSpojeni.count) konců za \(Int(okno)) s")
            konceSpojeni = []
            vypadkyObrazu.vypadek(nyni: Self.ms(), flapping: true)
            // za 1 s, ať je v hlášení i důvod ze záznamu knihovny
            Task { @MainActor in
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                HlaseniModel.automaticky(duvod: HlaseniIos.shared.duvodVypadky, appModel: Model.posledni)
            }
        }
        Zaznam.pis("PS5|konec \(duvod) · další pokus za \(za) ms")
        // řádky z konce záznamu spojení – za chvíli, ať se stihnou dopsat (jako Android, 200 ms)
        let bylPripojenTed = bylPripojen
        DispatchQueue.global().asyncAfter(deadline: .now() + 0.2) { [weak self] in
            let konec = Ps5Connection.konecZaznamu()
            // důvod odmítnutí nese přímo konec relace (vlastní spojení – záznam se už nečte, jako na Androidu)
            var kod = Ps5Connection.posledniOdmitnuti
            if kod.isEmpty, ReCaptionJadro.shared.ps5JineZarizeni(duvod: duvod) { kod = "IN_USE" }
            // spojeno, ale bez obrazu: víc řádků (Takion / StreamConnection / Senkusha…), ať je vidět, kde se zastavilo
            let radky = konec.split(separator: "\n").filter {
                $0.contains("[E]") || $0.contains("[W]") || $0.lowercased().contains("fail") ||
                    (bezObrazu && ($0.contains("Takion") || $0.contains("Stream") || $0.contains("Video") || $0.contains("Senkusha") || $0.contains("BANG")))
            }.filter { !$0.contains("offset 0  1  2") && !$0.contains("[W]      ") && Ps5ZaznamFiltr.bezpecny(String($0)) }.suffix(bezObrazu ? 20 : 4)
            DispatchQueue.main.async {
                guard let self else { return }
                for r in radky { Zaznam.pis("PS5|spojení: " + String(r.suffix(200))) }
                if !kod.isEmpty { Zaznam.pis("PS5|refusal \(kod)" + (bylPripojenTed ? " (po spojení)" : "")) }
                self.odmitnuti = kod
                // PS5 ještě drží minulou relaci: krátce po konci našeho spojení ji pustí za pár sekund (změřeno na PC:
                // 7–8 s, odmítnuté pokusy to neprodlužují) – zkusit za 3 s; jinak (jiné zařízení) až za 20 s jako dřív
                if kod == "IN_USE", self.chceSpojeni, self.spojeni == nil, case .znovu? = self.spojeniStav {
                    let od = self.zastavenoKdy.map { Self.ms() - $0 } ?? -1
                    let za = self.opakovani.poObsazeno(odZastaveniMs: od)
                    Zaznam.pis("PS5|PS5 drží minulé spojení · další pokus za \(za) ms")
                    self.naplanovat(za: Double(za) / 1000)
                }
            }
        }
        if za < 0 {
            // čtyři krátká spojení po sobě – opakované připojování ruší hráče u konzole, dál jen ručně
            chceSpojeni = false
            spojeniStav = .konec(duvod: duvod + " · " + Texty.t("ps5_nestabilni"))
            return
        }
        spojeniStav = .znovu(duvod: duvod)
        naplanovat(za: Double(za) / 1000)
    }

    /// Každou sekundu: počty snímků na obrazovku a hlídání obrazu (Ps5.watchdog jako na Androidu).
    private func kontrolaSnimku() {
        guard let s = spojeni else { return }
        snimku = s.snimku
        dekodovanychSnimku = s.dekodovanychSnimku
        rychlostCteni = TitulkyCteni.rychlostMs
        let v = s.poslednaVelikost
        velikostObrazu = v.width > 0 ? "\(Int(v.width))×\(Int(v.height))" : ""
        let ted0 = Self.ms()
        // na pozadí (krátký odchod, spojení se drží) se nečte ani nehlídá obraz – iOS dekodér nedá, nejde o výpadek
        if drziNaPozadi {
            _ = pomale.vzorek(nyni: ted0, pocet: TitulkyCteni.precteno, aktivni: false, videt: false)
            zmenaCteni = ted0
            return
        }
        let varovani = chceSpojeni && vypadkyObrazu.upozornit(nyni: ted0)
        if varovani != vypadkyObrazuVarovani {
            vypadkyObrazuVarovani = varovani
            Zaznam.pis("NET|" + (varovani ? "upozornění: výpadky obrazu" : "výpadky obrazu odezněly"))
        }
        let cteSe = spojeniStav == .pripojeno && !pozastaveno
        let pom = pomale.vzorek(nyni: ted0, pocet: TitulkyCteni.precteno, aktivni: cteSe, videt: true)
        // úplné zastavení čtení: obraz se dekóduje, ale smyčka čtení přes 10 s nic nezpracovala (hlášení 28. 11. 2026: čtení
        // stálo do konce spuštění a hlídání zpomalení po 90 s ohlásilo „v pořádku“, protože pomalou rychlost vzalo za obvyklou)
        let precteno = TitulkyCteni.precteno
        if precteno != poslednePrecteno || !cteSe { poslednePrecteno = precteno; zmenaCteni = ted0 }
        let stoji = cteSe && ted0 - zmenaCteni > 10_000 && Date().timeIntervalSince(zmenaObrazu) < 3
        if stoji != cteniStoji {
            cteniStoji = stoji
            Zaznam.pis("SLOW|" + (stoji ? "čtení stojí \((ted0 - zmenaCteni) / 1000) s, obraz chodí" : "čtení zase běží"))
        }
        let pomalu = pom || stoji
        if pomalu != pomaleCteni {
            pomaleCteni = pomalu
            Zaznam.pis("SLOW|" + (pomaleCteni ? "čtení zpomalilo" : "čtení zase v pořádku"))
        }
        // jednou za půl minuty souhrn rychlosti (jako PERF| na Androidu) – jen čísla, která už jsou spočítaná
        if ted0 - perfV >= 30_000, spojeniStav == .pripojeno {
            perfV = ted0
            let p = ProcessInfo.processInfo
            Zaznam.pis("PERF|čtení=\(TitulkyCteni.precteno)|menu=\(TitulkyCteni.menuKol)|zaseknutí=\(TitulkyCteni.zaseknuti)" +
                "|průměr=\(TitulkyCteni.rychlostMs)ms|snímků=\(snimku)|dekódováno=\(dekodovanychSnimku)" +
                "|obraz=\(velikostObrazu)|teplota=\(p.thermalState.rawValue)|úspora=\(p.isLowPowerModeEnabled)")
        }
        // Xbox si obraz hlídá sám (XboxSpojeni: bez snímku do 25 s spojení znovu)
        if s is XboxSpojeni { return }
        guard case .pripojeno = spojeniStav, let od = pripojenoOd else { return }
        let ted = Date()
        if snimku != posledniSnimky { posledniSnimky = snimku; zmenaDat = ted }
        // první obraz z dekodéru po spojení – v hlášení je pak vidět, že obraz šel a za jak dlouho (s parametry obrazu)
        if posledniDekodovane == 0, dekodovanychSnimku > 0, let p = s as? Ps5Connection {
            Zaznam.pis("PS5|první obraz po \(Int(ted.timeIntervalSince(od) * 1000)) ms · " + p.poctyObrazu)
        }
        if dekodovanychSnimku != posledniDekodovane { posledniDekodovane = dekodovanychSnimku; zmenaObrazu = ted }
        func ms(_ d: Date) -> Int64 { Int64(ted.timeIntervalSince(d) * 1000) }
        // krátké výpadky dat (každý pod 45 s) v řadě: spojení se nikdy úplně nezhroutí, jen „škytá“ – 3 za 90 s = obnovit
        // ho samo (TranslatorService.watchLink na Androidu, Ps5.flapping)
        let j = ReCaptionJadro.shared
        let bezDat = ms(zmenaDat)
        if bezDat > j.ps5VypadekMs, !vypadekTrva {
            vypadekTrva = true
            Zaznam.pis("PS5|stall: z konzole nic nepřichází \(bezDat / 1000) s")
            let t = Self.ms()
            vypadkyObrazu.vypadek(nyni: t, flapping: false)
            vypadky = vypadky.filter { t - $0 <= HlaseniIos.shared.oknoVypadku } + [t]
            if j.ps5Kolisani(vypadku: Int32(vypadky.count)) {
                Zaznam.pis("PS5|flapping: \(vypadky.count)× výpadek za \(HlaseniIos.shared.oknoVypadku / 1000) s, spojení se obnoví samo")
                vypadky = []
                vypadkyObrazu.vypadek(nyni: t, flapping: true)
                Task { @MainActor in
                    try? await Task.sleep(nanoseconds: 1_000_000_000)
                    HlaseniModel.automaticky(duvod: HlaseniIos.shared.duvodVypadky, appModel: Model.posledni)
                }
                skoncilo("flapping")
                return
            }
        } else if bezDat < j.ps5VypadekMs, vypadekTrva {
            vypadekTrva = false
            Zaznam.pis("PS5|stall: data zase chodí")
        }
        let r = ReCaptionJadro.shared.ps5Hlidani(spojenoMs: ms(od), bezObrazuMs: ms(zmenaObrazu), bezDatMs: ms(zmenaDat))
        if r != 0 {
            vypadkyObrazu.vypadek(nyni: Self.ms(), flapping: false)
            skoncilo(Texty.t(r == 1 ? "ps5_obraz_stoji" : "ps5_data_nechodi"))
        }
    }

    private func noveSpojeni(_ host: Ps5Host?) {
        let s: SpojeniKonzole
        if Konzole.jeXbox, let id = XboxUcet.idKonzole {
            s = XboxSpojeni(konzoleId: id) { [weak self] stav in self?.zmenaStavu(stav) }
        } else {
            s = Ps5Connection { [weak self] stav in self?.zmenaStavu(stav) }
        }
        // úkol pod titulky: přeložit jako rozkaz offline (UkolHry) a poslat do TV; pozdní překlad staršího úkolu se zahodí
        s.onUkol = { [weak self] en, t, ukol in
            guard let self else { return }
            self.poradiUkolu += 1
            let poradi = self.poradiUkolu
            guard !en.isEmpty else { self.naTvUkol?(ukol.schovat()); return }
            // barvy slov úkolu se čtou i kvůli sběru (rozhodnutí 30. 11. 2026) – do sběru vždy, ukazují se jen s barevnými slovy
            let barevne = UkolBarvy.vezmi()
            Repliky.ukol(en, slova: barevne.slova, barvy: barevne.barvy)
            let ukazatBarvy = UkolVolba.barvy
            let cil = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
            let anglicky = JazykTitulku.anglicky
            let vstup = ukol.offlineTextZ(en: en, langCode: cil, anglicky: anglicky)
            let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
            // DeepL jako u titulků, jen úkol-rozkaz offline („Jeď k jachtě“, ne „Cesta autem k jachtě“ – jako Android)
            let deepl = !(DeeplUlozeni.nactiKlic() ?? "").isEmpty && !ukol.jeRozkaz(en: en, langCode: cil, anglicky: anglicky)
            // hotový překlad úkolu ze souboru hry (ručně přeložený rozkaz) má přednost před DeepL i offline překladem
            let hotovy = GameListBridge.shared.hotovy(text: en, hraId: hra, zdroj: JazykTitulku.kod, cil: cil, druh: "u")
            Task { @MainActor [weak self] in
                let hotovo: String
                if let hotovy {
                    hotovo = hotovy
                } else if deepl {
                    let p = await DeeplClient.preloz(en, do: cil, hra: hra)
                    hotovo = ukol.poDeepl(en: en, langCode: cil, preklad: p)
                } else {
                    let preklad = await OfflinePreklad.shared.preloz([vstup]).first ?? ""
                    hotovo = ukol.hotovoZ(en: en, langCode: cil, preklad: preklad, anglicky: anglicky)
                }
                guard let self, poradi == self.poradiUkolu else { return }
                let zprava = { (casti: String) in
                    ukol.zpravaBarevna(text: hotovo, vlevo: t.ukolVlevo, nahore: t.ukolNahore, vpravo: t.ukolVpravo, dole: t.ukolDole,
                                       pismo: Int32(UkolVolba.pismo), poloha: Int32(UkolVolba.poloha),
                                       pozadi: Int32(UkolVolba.pozadi), casti: casti)
                }
                // úkol hned bez barev (kvůli barvám se nezdrží), obarví se, až se přeloží barevné kusy – jako Android
                self.naTvUkol?(zprava(""))
                let barvy = barevne.barvy.map { KotlinInt(int: Int32($0)) }
                let kusy = ukol.kusy(slova: barevne.slova, barvy: barvy)
                guard ukazatBarvy, !kusy.isEmpty, hotovo != en else { return }
                let prekladyKusu = await OfflinePreklad.shared.preloz(kusy.map { ukol.jadroKusu(kus: $0) })
                guard poradi == self.poradiUkolu else { return }
                let casti = ukol.casti(preklad: hotovo, kusy: kusy, barvy: ukol.barvyKusu(slova: barevne.slova, barvy: barvy),
                                       prekladyKusu: prekladyKusu)
                Zaznam.pis("OBJ|colors|" + (casti.isEmpty ? "0" : "\(kusy.count)"))
                if !casti.isEmpty { self.naTvUkol?(zprava(casti)) }
            }
        }
        // tip hry: přeložit stejně jako titulek (DeepL / offline) a poslat do TV pod anglický tip; pozdní překlad se zahodí
        s.onTip = { [weak self] en, tipy in
            guard let self else { return }
            self.poradiTipu += 1
            let poradi = self.poradiTipu
            guard !en.isEmpty else { self.naTvUkol?(tipy.schovat()); return }
            let cil = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
            let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
            Zaznam.pis("TIP|show|" + String(en.prefix(60)))
            DeeplClient.preloz(en, do: cil, hra: hra, druh: "i") { [weak self] preklad in
                guard let self, poradi == self.poradiTipu else { return }
                self.naTvUkol?(tipy.zprava(preklad: preklad))
            }
        }
        // menu hry: titulky a úkol pryč, popisky menu přeložit (offline, jako menuTranslate(deepl = false)) a poslat do TV
        s.onMenu = { [weak self] zmena, menu in
            guard let self else { return }
            self.poradiMenu += 1
            let poradi = self.poradiMenu
            guard zmena == 1 else { self.naTvUkol?(MenuVolba.shared.SKRYT); self.naTvUkol?(MenuVolba.shared.POPIS_SKRYT); return }
            self.frontaVymazat()
            self.naTv?("", nil)
            self.schovatUkol()
            let cil = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
            let en = menu.kPrekladu(langCode: cil)
            Task { @MainActor [weak self] in
                let tr = en.isEmpty ? [] : await OfflinePreklad.shared.preloz(en)
                guard let self, poradi == self.poradiMenu else { return }
                self.naTvUkol?(menu.zprava(langCode: cil, en: en, tr: tr))
                // Nastavení / Fotostudio: nadpis a popis vybrané volby ve vlastním okně (jinde schovat)
                self.naTvUkol?(menu.zpravaPopis(langCode: cil, en: en, tr: tr, velikost: Int32(VzhledNastaveni.velikost)))
            }
        }
        // telefon ve hře: odstavce přeložit (offline) a panel poslat do TV; pozdní překlad staršího obsahu se zahodí
        s.onTelefon = { [weak self] zmena, telefon in
            guard let self else { return }
            self.poradiTelefonu += 1
            let poradi = self.poradiTelefonu
            if zmena == 3 {
                // telefon se pohnul: tatáž zpráva posunutá (bez nového překladu); pozdní posun staršího obsahu se nepošle
                let z = telefon.posunutaZprava()
                if !z.isEmpty { self.naTvUkol?(z) }
                self.poradiTelefonu -= 1
                return
            }
            guard zmena == 1 else { self.naTvUkol?(TelefonVolba.shared.SKRYT); return }
            let cil = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
            let en = telefon.kPrekladu(langCode: cil)
            let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
            Task { @MainActor [weak self] in
                // odstavce souběžně: DeepL (je-li klíč), jinak offline; příchozí zprávy s rodem podle kontaktu
                let tr = en.isEmpty ? [] : await DeeplClient.prelozVse(en, do: cil, hra: hra) { telefon.mluvci(text: $0) }
                guard let self, poradi == self.poradiTelefonu else { return }
                telefon.tvar = TelefonNastaveni.tvar(hra: hra)
                self.naTvUkol?(telefon.zpravaUmisteni(langCode: cil, en: en, tr: tr, umisteni: Int32(TelefonNastaveni.umisteni)))
            }
        }
        // upozornění vpravo dole: přeložit (SMS s rodem podle odesílatele) a ukázat na jeho místě
        s.onUpozorneni = { [weak self] zmena, u in
            guard let self else { return }
            self.poradiUpozorneni += 1
            let poradi = self.poradiUpozorneni
            guard zmena == 1, !u.text.isEmpty else { self.naTvUkol?(UpozorneniVolba.shared.SKRYT); return }
            let cil = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
            let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
            let text = u.text, mluvci = u.mluvci
            Task { @MainActor [weak self] in
                let tr = await DeeplClient.preloz(text, do: cil, hra: hra, mluvci: mluvci, druh: "t")
                guard let self, poradi == self.poradiUpozorneni else { return }
                self.naTvUkol?(u.zprava(preklad: tr))
            }
        }
        // menu vpravo dole: položky, které profil hry nezná, přeložit offline (jako menuTranslate) a poslat do TV na jejich místo
        s.onRoh = { [weak self] zmena, roh in
            guard let self else { return }
            self.poradiRohu += 1
            let poradi = self.poradiRohu
            guard zmena == 1 else { self.naTvUkol?(RohVolba.shared.SKRYT); return }
            let cil = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
            let en = roh.kPrekladu(langCode: cil)
            Task { @MainActor [weak self] in
                let tr = en.isEmpty ? [] : await OfflinePreklad.shared.preloz(en)
                guard let self, poradi == self.poradiRohu else { return }
                self.naTvUkol?(roh.zprava(langCode: cil, en: en, tr: tr, pruhlednost: Int32(VzhledNastaveni.pruhlednost)))
            }
        }
        s.onTitulek = { [weak self] text in
            guard let self else { return }
            self.posledniTitulek = text
            self.posledniPreklad = nil
            // Pořadí titulku: pozdní odpověď DeepL k už vystřídanému nebo schovanému titulku se zahodí
            // (na Androidu presentedSeq / hiddenSeq) – jinak by starý překlad visel v TV přes nový titulek.
            self.poradiTitulku += 1
            let poradi = self.poradiTitulku
            guard !text.isEmpty else {
                // anglický titulek zmizel: překlad zůstane ještě „Nechat déle“ a aspoň nejkratší dobu (fronta)
                self.staly.konec(nyni: Self.ms())
                self.fronta.schovatV(cas: Self.ms() + Int64(Self.nechatDele))
                self.frontaDal()
                return
            }
            Repliky.titulek(text)
            self.zkusitOdhad(text)
            let cil = UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad
            let hra = UserDefaults.standard.string(forKey: "hra_id") ?? ""
            DeeplClient.preloz(text, do: cil, hra: hra) { [weak self] puvodni in
                guard let self, poradi == self.poradiTitulku else { return }
                let preklad = puvodni == text ? puvodni : self.staly.ustal(original: text, preklad: puvodni, nyni: Self.ms())
                self.posledniPreklad = preklad == text ? nil : preklad
                self.fronta.nastavMin(ms: Int32(Self.minZobrazeni))
                if self.fronta.vloz(preklad: preklad, original: text, nyni: Self.ms()) {
                    self.ukazatTitulek(preklad, original: text)
                } else {
                    Zaznam.pis("QUEUE|wait")
                    self.frontaDal()
                }
            }
        }
        spojeni = s
        if let x = s as? XboxSpojeni {
            x.pripojit()
        } else if let p = s as? Ps5Connection, let host {
            // 1080p na silném iPhonu jako na Androidu (drobné titulky a menu se čtou líp), po nestabilním 1080p jen 720p
            let vysoke = Self.vysokeRozliseni
            opakovani.vysoke = vysoke
            Zaznam.pis("PS5|obraz " + (vysoke ? "1080p" : "720p"))
            p.pripojit(host: host, resolution: vysoke ? 4 : 3)
        }
        if sledovaniSnimku == nil {
            sledovaniSnimku = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
                Task { @MainActor in self?.kontrolaSnimku() }
            }
        }
    }

    func zadatKodKonzole(_ pin: String) { spojeni?.zadatKod(pin) }

    private func ukazatTitulek(_ preklad: String, original: String) {
        naTv?(preklad, original)
        CteniTitulku.shared.pridat(preklad: preklad, original: original)
        Historie.shared.pridat(original: original, preklad: preklad)
    }

    /// Další krok fronty (další titulek z fronty / schovat), naplánovaný podle FrontaTitulku.zaKolik.
    private func frontaDal() {
        frontaKrok?.cancel()
        let nyni = Self.ms()
        if let a = fronta.dalsi(nyni: nyni) {
            if a == "H" {
                naTv?("", nil)
            } else {
                let d = String(a.dropFirst()).components(separatedBy: FrontaVolby.shared.SEP)
                Zaznam.pis("QUEUE|next")
                ukazatTitulek(d.first ?? "", original: d.count > 1 ? d[1] : "")
            }
        }
        let za = fronta.zaKolik(nyni: Self.ms())
        guard za >= 0 else { return }
        let krok = DispatchWorkItem { [weak self] in Task { @MainActor in self?.frontaDal() } }
        frontaKrok = krok
        DispatchQueue.main.asyncAfter(deadline: .now() + .milliseconds(Int(max(za, 20))), execute: krok)
    }

    /// Fronta pryč (konec spojení): nic nečeká, nic se neschovává později.
    private func frontaVymazat() {
        frontaKrok?.cancel(); frontaKrok = nil
        fronta.vymazat()
    }

    private func schovatUkol() {
        poradiRohu += 1
        naTvUkol?(RohVolba.shared.SKRYT)
        poradiUpozorneni += 1
        naTvUkol?(UpozorneniVolba.shared.SKRYT)
        poradiTelefonu += 1
        naTvUkol?(TelefonVolba.shared.SKRYT)
        poradiUkolu += 1
        naTvUkol?(UkolHry(hraId: "").schovat())
        poradiTipu += 1
        naTvUkol?(TipyHry(hraId: "").schovat())
    }

    /// ❚❚ Pozastaveno (spojení drží, nic se nečte ani neposílá do TV) – jako paused na Androidu.
    @Published private(set) var pozastaveno = false
    /// Spárovat další PS5 (Ps5Vice): ukázat párování, i když už je nějaká spárovaná.
    @Published var parovatDalsi = false

    /// ❚❚ / ▶: pozastavit čtení a schovat vše v TV, nebo pokračovat.
    func pozastavit(_ ano: Bool) {
        guard ano != pozastaveno else { return }
        if ano {
            schovatUkol()
            frontaVymazat()
            poradiTitulku += 1
            naTv?("", nil)
            posledniTitulek = ""
            posledniPreklad = nil
        }
        Pozastaveni.aktivni = ano
        pozastaveno = ano
        Zaznam.pis("PAUSE|" + (ano ? "pozastaveno" : "pokračuje"))
    }

    /// Ukončí spojení. [kdo] jde do záznamu (Poslat vývojáři): „tlačítko“ (■ Zastavit), „pozadí“ (odchod z aplikace),
    /// „přepnutí PS5“ / „přepnutí konzole“ – dřív se Zastavit v hlášení nedalo odlišit od pádu spojení.
    func odpojit(kdo: String = "tlačítko") {
        // konec běžícího spojení s PS5: od teď PS5 relaci ještě pár sekund drží (pripojit pak počká)
        if spojeni is Ps5Connection, pripojenoOd != nil { zastavenoKdy = Self.ms() }
        if chceSpojeni {
            let trvalo = pripojenoOd.map { " · spojeno \(Int(Date().timeIntervalSince($0))) s" } ?? " · ještě nespojeno"
            Zaznam.pis("PS5|zastaveno: \(kdo)" + trvalo)
        }
        pozastavit(false)
        schovatUkol()
        frontaVymazat()
        chceSpojeni = false
        dalsiPokus?.cancel()
        dalsiPokus = nil
        pripojenoOd = nil
        spojeni?.odpojit()
        spojeni = nil
        spojeniStav = nil
        snimku = 0
        dekodovanychSnimku = 0
        posledniTitulek = ""
        posledniPreklad = nil
        sledovaniSnimku?.invalidate()
        sledovaniSnimku = nil
        // až po odeslání konce spojení: na pozadí iOS po vrácení času smí aplikaci hned uspat
        konecPozadi()
    }

    /// Spojení přerušené odchodem z aplikace – po návratu se obnoví samo.
    private var obnovitPoNavratu = false
    /// Kdy se při odchodu z aplikace ukončilo běžící spojení s PS5 (ms, nil = nebylo) – další pokus až po 9 s.
    private var odpojenoOdchodem: Int64?
    /// Kdy naposledy ReCaption sám čistě ukončil navázané spojení s PS5 (Zastavit, odchod z aplikace; ms, nil = nebylo)
    /// – PS5 relaci pak ještě 7–8 s drží, další Připojit proto počká (Ps5Opakovani.odkladPoOdpojeni) a „obsazeno“
    /// zkusí brzy znovu. Po pádu spojení se nenastavuje: tam PS5 drží relaci déle a platí dosavadní 15 s / 20 s.
    private var zastavenoKdy: Int64?

    /// Krátký odchod z aplikace (od 30. 11. 2026, hlášení iPhonu 28. 11.: 7 z 9 odchodů trvalo do 30 s, a přesto se pokaždé
    /// spojení zrušilo a PS5 hráči hlásila odpojení): navázané spojení s PS5 se při odchodu neruší hned. Aplikace si od iOS
    /// vyžádá čas na dokončení (beginBackgroundTask, obvykle ~30 s), během něj se nic nečte ani neposílá do TV a spojení se
    /// čistě ukončí až po [lhutaPozadi] s, když iOS ohlásí konec času, nebo když spojení samo skončí. Návrat dřív = spojení
    /// běží dál (dekodér si vyžádá klíčový snímek).
    static let lhutaPozadi: Double = 25
    /// Aplikace je na pozadí a spojení s PS5 se drží (čeká se na návrat nebo na konec lhůty).
    private var drziNaPozadi = false
    private var ukolPozadi: UIBackgroundTaskIdentifier = .invalid
    private var casovacPozadi: Task<Void, Never>?

    /// Aplikace jde na pozadí. Navázané spojení s PS5 se drží nejvýš [lhutaPozadi] s (viz výš); jinak (připojuje se,
    /// čeká na další pokus, Xbox) se ukončí hned čistě jako dřív – iOS aplikaci brzy zastaví a PS5 by čekala na mrtvé spojení.
    func doPozadi() {
        guard chceSpojeni else { return }
        if spojeni is Ps5Connection, pripojenoOd != nil, case .pripojeno? = spojeniStav, !drziNaPozadi {
            let ukol = UIApplication.shared.beginBackgroundTask(withName: "ReCaption PS5") {
                // iOS ohlásil konec času na pozadí: odpojit hned na hlavním vlákně a čas vrátit (bez odkladu), ať iOS aplikaci
                // neukončí; běžně to nenastane – lhůta 25 s doběhne dřív než ~30 s od iOS
                Task { @MainActor in Ps5Model.shared.konecLhuty("iOS ukončil čas na pozadí", vratitCasZa: 0) }
            }
            if ukol != .invalid {
                ukolPozadi = ukol
                drziNaPozadi = true
                Pozastaveni.naPozadi = true
                Zaznam.pis("PS5|pozadí: spojení drží nejvýš \(Int(Self.lhutaPozadi)) s · čas od iOS \(Int(min(UIApplication.shared.backgroundTimeRemaining, 999))) s")
                casovacPozadi?.cancel()
                casovacPozadi = Task { @MainActor [weak self] in
                    try? await Task.sleep(nanoseconds: UInt64(Self.lhutaPozadi * 1_000_000_000))
                    guard !Task.isCancelled else { return }
                    self?.konecLhuty("\(Int(Self.lhutaPozadi)) s na pozadí")
                }
                return
            }
            Zaznam.pis("PS5|pozadí: iOS nedal čas – odpojit hned")
        }
        odpojitNaPozadi()
    }

    /// Lhůta na pozadí vypršela (nebo ji ukončil iOS / konec spojení): odpojit čistě a po návratu spojit znovu.
    /// [vratitCasZa] s: čas od iOS se vrátí až chvíli po odpojení, ať zpráva o konci spojení stihne odejít do PS5
    /// (při vypršení času od iOS hned – jinak by iOS aplikaci ukončil).
    private func konecLhuty(_ duvod: String, vratitCasZa: Double = 1.5) {
        guard drziNaPozadi else { konecPozadi(); return }
        Zaznam.pis("PS5|pozadí: \(duvod)")
        konecPozadi(vratitCasZa: vratitCasZa)
        odpojitNaPozadi()
        Zaznam.ulozit()
    }

    private func odpojitNaPozadi() {
        odpojenoOdchodem = spojeni is Ps5Connection && pripojenoOd != nil ? Self.ms() : nil
        odpojit(kdo: "pozadí")
        obnovitPoNavratu = true
    }

    /// Konec držení na pozadí: čtení zase smí běžet, iOS se vrátí čas (endBackgroundTask) – hned, nebo za [vratitCasZa] s.
    private func konecPozadi(vratitCasZa: Double = 0) {
        casovacPozadi?.cancel()
        casovacPozadi = nil
        drziNaPozadi = false
        Pozastaveni.naPozadi = false
        let ukol = ukolPozadi
        ukolPozadi = .invalid
        guard ukol != .invalid else { return }
        if vratitCasZa > 0 {
            DispatchQueue.main.asyncAfter(deadline: .now() + vratitCasZa) { UIApplication.shared.endBackgroundTask(ukol) }
        } else {
            UIApplication.shared.endBackgroundTask(ukol)
        }
    }

    /// Zpět v aplikaci: spojení drženo na pozadí = běží dál; jinak spojit znovu, bylo-li spojeno před odchodem (napřed
    /// dotaz, jestli PS5 nespí). Po spojení, které odchod ukončil, aspoň 9 s od odpojení (PS5 drží relaci 7–8 s,
    /// Ps5Opakovani.odkladPoOdpojeni).
    func zPozadi() {
        if drziNaPozadi {
            konecPozadi()
            Zaznam.pis("PS5|zpět z pozadí · spojení běží dál")
            // hlídání obrazu nepočítá dobu na pozadí (na pozadí se nedekóduje); dekodér si vyžádá klíčový snímek sám
            let ted = Date()
            zmenaDat = ted; zmenaObrazu = ted
            return
        }
        guard obnovitPoNavratu else { return }
        obnovitPoNavratu = false
        let odklad = odpojenoOdchodem.map { opakovani.odkladPoOdpojeni(odpojeno: $0, nyni: Self.ms()) } ?? 0
        odpojenoOdchodem = nil
        pripojit(odklad: Double(odklad) / 1000)
    }
}

struct Ps5Screen: View {
    @ObservedObject var appModel: Model
    @ObservedObject private var model = Ps5Model.shared
    @State private var zobrazitPrihlaseni = false
    @AppStorage(Konzole.klic) private var konzole = "ps"

    /// iOS odmítl každý dotaz do domácí sítě = vypnutá „Místní síť“ pro ReCaption: cesta do Nastavení s tlačítkem.
    @ViewBuilder private var mistniSitRada: some View {
        if Ps5Hledani.mistniSitOdeprena {
            Text(Texty.t("sit_odepreno")).foregroundColor(.orange)
            if let url = URL(string: UIApplication.openSettingsURLString) {
                Link(Texty.t("sit_nastaveni"), destination: url)
            }
        }
    }

    var body: some View {
        if konzole == "xbox" { XboxScreen(appModel: appModel) } else { ps5Formular }
    }

    private var ps5Formular: some View {
        Form {
            KonzoleVolba()
            Section(Texty.t("ps5_sekce_ucet")) {
                if let ucet = model.ucet {
                    Text(Texty.t("ps5_ucet_pouzit", ucet.jmeno))
                    Button(Texty.t("ps5_jiny_ucet")) { model.jinyUcet() }
                } else if model.probihaPrihlaseni {
                    HStack { ProgressView(); Text(Texty.t("ps5_prihlasovani")) }
                } else {
                    // v aplikaci / ve výchozím prohlížeči s vložením adresy „redirect“ (PrihlaseniSony.swift)
                    PrihlaseniSonyVolby(velka: false) { kod in model.prihlasitHotovo(kod) }
                }
            }

            if model.ucet != nil {
                Section(Texty.t("ps5_sekce_parovani")) {
                    if let host = model.host, !model.parovatDalsi {
                        Text(Texty.t("ps5_sparovano", host.nazev.isEmpty ? host.ip : host.nazev))
                        Ps5ViceSekce(model: model)
                        Button(Texty.t("ps5_zapomenout"), role: .destructive) { model.zapomenoutAktivniPs5() }
                    } else {
                        if let host = model.host {
                            Button(ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "mp_cancel")
                                .replacingOccurrences(of: "%s", with: host.nazev.isEmpty ? host.ip : host.nazev)) {
                                model.zrusitParovani(); model.parovatDalsi = false
                            }
                        }
                        TextField(Texty.t("ps5_adresa"), text: $model.adresa)
                            .keyboardType(.numbersAndPunctuation)
                            .textInputAutocapitalization(.never)
                        // adresa z obrazovky PS5 (Nastavení → Síť → Stav připojení) kamerou, jako na Androidu
                        KameraTlacitko(rezim: .ps5Ip) { model.adresa = $0.hodnota }
                        if model.hledaPs5 {
                            HStack { ProgressView(); Text(Texty.t("ps5_hledam")) }
                        } else {
                            Button(Texty.t("ps5_najit")) { model.najitPs5() }
                        }
                        if model.nalezenePs5.count > 1 {
                            ForEach(model.nalezenePs5, id: \.ip) { n in
                                Button { model.adresa = n.ip } label: {
                                    HStack {
                                        Text(n.nazev + " · " + n.ip + (Ps5ViceSekce.znama(ip: n.ip, id: n.id)
                                            ? " · " + ReCaptionJadro.shared.text(lang: Texty.jazyk, key: "mp_known") : ""))
                                        Spacer()
                                        if model.adresa == n.ip { Image(systemName: "checkmark") }
                                    }
                                }
                            }
                        } else if model.hledaniHotovo, model.nalezenePs5.isEmpty, !model.hledaPs5 {
                            Text(Texty.t("ps5_nenalezena")).foregroundColor(.orange)
                            mistniSitRada
                            Text(Texty.t("ps5_rucne")).font(.footnote).foregroundColor(.secondary)
                        }
                        TextField(Texty.t("ps5_kod"), text: $model.kod)
                            .keyboardType(.numberPad)
                        // osmimístný kód z obrazovky PS5 kamerou – po přečtení se rovnou spáruje (autoPairOk na Androidu)
                        if !model.probihaParovani {
                            KameraTlacitko(rezim: .ps5Kod) { v in
                                model.kod = v.hodnota
                                model.sparovat()
                            }
                        }
                        if model.probihaParovani {
                            HStack { ProgressView(); Text(Texty.t("ps5_parovani_probiha")) }
                            Button(Texty.t("ps5_zrusit")) { model.zrusitParovani() }
                        } else {
                            Button(Texty.t("ps5_sparovat")) { model.sparovat() }
                        }
                    }
                }
            }

            if let host = model.host {
                Section(Texty.t("ps5_sekce_spojeni")) {
                    spojeniObsah(host: host)
                    Toggle(Texty.t("ps5_probouzet"), isOn: Binding(get: { Ps5Model.probouzet },
                                                                   set: { Ps5Model.probouzet = $0; model.objectWillChange.send() }))
                }
            }

            if let chyba = model.chyba {
                Section { Text(chyba).foregroundColor(.red) }
            }
        }
        .navigationTitle(Texty.t("ps5_nadpis"))
        .sheet(isPresented: $zobrazitPrihlaseni) {
            PrihlaseniWrapper { kod in model.prihlasitHotovo(kod) }
        }
        .onAppear { model.naTv = { [weak appModel] text, original in appModel?.posliTitulek(text, original: original) } }
    }

    @ViewBuilder private func spojeniObsah(host: Ps5Host) -> some View {
        switch model.spojeniStav {
        case nil:
            Button(Texty.t("ps5_pripojit")) { model.pripojit() }
        case .pripojovani:
            HStack { ProgressView(); Text(Texty.t("ps5_pripojovani")) }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { model.odpojit() }
        case .pripojeno:
            Text(Texty.t("ps5_pripojeno"))
            Text(Texty.t("ps5_snimku", model.snimku))
            Text(Texty.t("ps5_snimku_dekodovano", model.dekodovanychSnimku))
            if !model.posledniTitulek.isEmpty {
                VStack(alignment: .leading, spacing: 2) {
                    Text(Texty.t("ps5_titulky")).font(.caption).foregroundColor(.secondary)
                    Text(model.posledniTitulek)
                    if let preklad = model.posledniPreklad {
                        Text(preklad).foregroundColor(.yellow)
                    }
                }
            }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { model.odpojit() }
        case .zadostOKod(let spatny):
            TextField(Texty.t("ps5_ucet_kod"), text: $model.ucetKod)
                .keyboardType(.numberPad)
            if spatny { Text(Texty.t("ps5_ucet_kod_spatny")).foregroundColor(.red) }
            Button(Texty.t("ps5_potvrdit")) { model.zadatKodKonzole(model.ucetKod) }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { model.odpojit() }
        case .konec(let duvod):
            Text(Texty.t("ps5_konec", duvod))
            Button(Texty.t("ps5_pripojit")) { model.pripojit() }
        case .spi:
            Text(Texty.t("ps5_spi")).foregroundColor(.orange)
            Button(Texty.t("ps5_odpojit"), role: .destructive) { model.odpojit() }
        case .znovu(let duvod):
            HStack { ProgressView(); Text(Texty.t("ps5_znovu", duvod)) }
            Button(Texty.t("ps5_odpojit"), role: .destructive) { model.odpojit() }
        }
    }
}

/// SwiftUI obal nad PrihlaseniView (UIKit WKWebView) – stránka Sony se do SwiftUI nedá napsat přímo.
private struct PrihlaseniWrapper: UIViewControllerRepresentable {
    let naKod: (String) -> Void

    func makeUIViewController(context: Context) -> PrihlaseniView {
        let vc = PrihlaseniView()
        vc.naKod = naKod
        return vc
    }

    func updateUIViewController(_ uiViewController: PrihlaseniView, context: Context) {}
}
