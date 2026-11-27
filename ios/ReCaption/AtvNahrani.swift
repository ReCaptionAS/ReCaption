// Nahrání ReCaption TV do Android TV / Google TV / boxu z iPhonu přes ladění po síti (ADB, port 5555) – stejný postup
// jako AtvInstaller.kt na Androidu (knihovna dadb), protokol ADB je v AdbProtokol.swift:
//  1. verze ke stažení: version.txt z vydání latest (tester se zkušební verzí i zkusebni, vyšší z nich),
//  2. spojení klíčem ADB tohoto iPhonu (Keychain); poprvé se TV zeptá „Povolit ladění?“ (čeká se až 120 s),
//  3. verze v TV (`dumpsys package cz.recaption`): stejná nebo novější → jen spustit (nikdy nic staršího); v TV varianta
//     pro telefon → nahradit i stejnou verzi,
//  4. jinak stažení varianty pro TV („box“) podle procesoru TV (`getprop ro.product.cpu.abilist`) přes
//     recaption.pages.dev/d/<kanál>/…, `cmd package install -r -S <velikost>`, kontrola verze a varianty, spuštění –
//     jako zobrazovač s adresou iPhonu (jako EXTRA_DISPLAY na Androidu) nebo celá appka.
// Nic neodinstalovává. Celé má limit 8 minut a jde zrušit. Rozhodování je ve společné logice (most AtvTv.kt →
// core/AtvInstall.kt). Bezdrátové ladění s párovacím kódem neumí (jako Android). Na skutečné Android TV zatím neověřeno.

import SwiftUI
import Foundation
import Jadro

/// Chyba nahrání: kód AtvError malými písmeny (texty at_e_<kód>) a do záznamu případně kód Androidu.
struct AtvChyba: Error {
    let kod: String
    var podrobnost: String = ""
}

/// Co si iPhone o Android TV pamatuje: poslední adresu a to, že TV klíč tohoto iPhonu přijala (UserDefaults).
enum AtvUlozeni {
    static var posledniIp: String {
        get { UserDefaults.standard.string(forKey: "atv_ip") ?? "" }
        set { UserDefaults.standard.set(newValue, forKey: "atv_ip") }
    }

    static func povoleno(_ ip: String) -> Bool { UserDefaults.standard.bool(forKey: "atv_povoleno_" + ip) }
    static func ulozPovoleno(_ ip: String) { UserDefaults.standard.set(true, forKey: "atv_povoleno_" + ip) }

    /// Zkušební verze ReCaption TV (jako zkušební kanál na Androidu) – výchozí vypnuto.
    static var zkusebni: Bool {
        get { UserDefaults.standard.bool(forKey: "atv_zkusebni") }
        set { UserDefaults.standard.set(newValue, forKey: "atv_zkusebni") }
    }

    /// Spustit v TV jako zobrazovač (čte iPhone) – výchozí; jinak celá appka v TV.
    static var zobrazovac: Bool {
        get { UserDefaults.standard.object(forKey: "atv_zobrazovac") as? Bool ?? true }
        set { UserDefaults.standard.set(newValue, forKey: "atv_zobrazovac") }
    }
}

/// Jedno nahrání do TV. Volat z úlohy na pozadí (async); [zrusit] jde odkudkoli.
final class AtvInstalator: @unchecked Sendable {
    struct Vysledek: Sendable { let akce: String; let verze: String; let spusteno: Bool; let model: String }

    private let zamek = NSLock()
    private var kanal: AdbTcp?
    private var stahovani: URLSessionDownloadTask?
    private var _zruseno = false
    private var _vyprselo = false
    private var faze = "package"

    private var zruseno: Bool { zamek.lock(); defer { zamek.unlock() }; return _zruseno }
    private var vyprselo: Bool { zamek.lock(); defer { zamek.unlock() }; return _vyprselo }

    func zrusit() {
        zamek.lock(); _zruseno = true; let k = kanal; let s = stahovani; zamek.unlock()
        k?.zavri()
        s?.cancel()
    }

    private func kontrola() throws {
        if zruseno { throw AtvChyba(kod: "cancelled") }
        if vyprselo { throw AtvChyba(kod: "timeout") }
    }

    /// [zobrazovac] = adresa iPhonu: ReCaption v TV se spustí rovnou jako „Jen zobrazovat“ (nil = celá appka).
    /// [krok]: krok (at_p_<krok>) a u stahování / nahrávání podíl 0…1.
    func spustit(adresaText: String, zobrazovac: String?, zkusebni: Bool,
                 krok: @escaping (String, Double?) -> Void) async throws -> Vysledek {
        let limit = UInt64(AtvTv.shared.limitMs) * 1_000_000
        let hlidac = Task { [weak self] in
            try? await Task.sleep(nanoseconds: limit)
            guard let self, !Task.isCancelled else { return }
            self.zamek.lock(); self._vyprselo = true; let k = self.kanal; let s = self.stahovani; self.zamek.unlock()
            k?.zavri()
            s?.cancel()
        }
        func step(_ f: String, _ podil: Double? = nil) throws {
            try kontrola()
            faze = f
            Zaznam.pis("ATV|krok \(f)")
            krok(f, podil)
        }
        defer {
            hlidac.cancel()
            zamek.lock(); let k = kanal; kanal = nil; zamek.unlock()
            k?.zavri()
        }
        var port = AtvTv.shared.adbPort
        do {
            let a = AtvTv.shared.adresa(text: adresaText)
            guard a.ok else { throw AtvChyba(kod: a.chyba) }
            let casti = a.hodnota.split(separator: ":")
            let ip = String(casti[0])
            port = Int32(casti.count > 1 ? Int(casti[1]) ?? 5555 : 5555)

            try step("package")
            let vydani = try await verzeKeStazeni(zkusebni: zkusebni)

            try step("connect")
            let tcp = AdbTcp(ip: ip, port: Int(port))
            zamek.lock(); kanal = tcp; zamek.unlock()
            do { try await tcp.otevri(limit: 5) } catch { throw AtvChyba(kod: "connect") }
            try kontrola()
            let klic: SecKey
            let verejny: String
            do {
                klic = try AdbKlic.nacti()
                verejny = AdbKlic.verejny(klic)
                guard !verejny.isEmpty else { throw AdbChyba.klic }
            } catch {
                throw AtvChyba(kod: "atvi_klic")
            }
            let adb = AdbKlient(kanal: tcp)
            adb.cekani = TimeInterval(AtvTv.shared.cekaniMs) / 1000
            do {
                try await adb.pripojit(klic: klic, verejny: verejny) {
                    // TV klíč nezná – teď se ptá hráče „Povolit ladění?“
                    try? step("confirm")
                }
            } catch let e as AdbChyba {
                throw prihlaseni(e, port: Int(port))
            }
            AtvUlozeni.ulozPovoleno(ip)
            AtvUlozeni.posledniIp = ip
            let vyrobce = try? await adb.shell("getprop ro.product.manufacturer")
            let oznaceni = try? await adb.shell("getprop ro.product.model")
            let model = AtvTv.shared.model(vyrobce: vyrobce ?? "", model: oznaceni ?? "")
            Zaznam.pis("ATV|TV \(model.isEmpty ? "?" : model) · \(adb.banner.prefix(60))")

            try step("check")
            let pred = try await adb.shell("dumpsys package " + AtvTv.shared.balicek)
            let r = AtvTv.shared.rozhodnout(dumpsys: pred, vlastni: vydani.kod)
            guard r.ok else { throw AtvChyba(kod: r.chyba) }
            Zaznam.pis("ATV|v TV \(r.verzeTv.isEmpty ? "nic" : r.verzeTv), ke stažení \(vydani.nazev) → \(r.akce)")
            if r.akce == "LAUNCH" || r.akce == "LAUNCH_NEWER" {
                try step("launch")
                return Vysledek(akce: r.akce, verze: r.verzeTv, spusteno: await spustitVTv(adb, zobrazovac), model: model)
            }

            try step("download", 0)
            let abiVystup = try? await adb.shell("getprop ro.product.cpu.abilist")
            let abi = abiVystup ?? ""
            let apk = try await stahnoutApk(soubory: AtvTv.shared.soubory(abilist: abi, kod: vydani.kod), vydani: vydani) { p in
                krok("download", p)
            }

            try step("install", 0)
            let vstup: AdbVstup
            do { vstup = try AdbVstup(soubor: apk) } catch { throw AtvChyba(kod: "download") }
            let odpoved = try await adb.exec("cmd package install -r -S \(vstup.velikost)", vstup: vstup) { p in
                krok("install", p)
            }
            try kontrola()
            let i = AtvTv.shared.chybaInstalace(odpoved: odpoved)
            if !i.ok {
                // poškozený soubor v mezipaměti příště stáhnout znovu
                if i.chyba == "install" { try? FileManager.default.removeItem(at: apk) }
                throw AtvChyba(kod: i.chyba, podrobnost: i.podrobnost)
            }

            try step("verify")
            let po = try await adb.shell("dumpsys package " + AtvTv.shared.balicek)
            let v = AtvTv.shared.verzeTv(dumpsys: po)
            guard v.ok, v.je, v.kod == vydani.kod, !AtvTv.shared.variantaTelefon(dumpsys: po) else {
                throw AtvChyba(kod: "verify")
            }
            try step("launch")
            return Vysledek(akce: r.akce, verze: v.nazev, spusteno: await spustitVTv(adb, zobrazovac), model: model)
        } catch {
            if zruseno { throw AtvChyba(kod: "cancelled") }
            if vyprselo { throw AtvChyba(kod: "timeout") }
            if let e = error as? AtvChyba { throw e }
            Zaznam.pis("ATV|chyba v kroku \(faze): \(error)")
            if let e = error as? AdbChyba {
                switch e {
                case .casVyprsel: throw AtvChyba(kod: "timeout")
                case .tls: throw AtvChyba(kod: "wireless")
                default: break
                }
            }
            switch faze {
            case "package", "download": throw AtvChyba(kod: "download")
            case "connect", "confirm": throw AtvChyba(kod: "connect")
            case "install": throw AtvChyba(kod: "install")
            case "check": throw AtvChyba(kod: "connect")
            default: throw AtvChyba(kod: "verify")
            }
        }
    }

    /// Chyba při přihlášení → co říct hráči (jako classify v AtvInstaller.kt).
    private func prihlaseni(_ e: AdbChyba, port: Int) -> AtvChyba {
        let potvrzovani = faze == "confirm"
        switch e {
        case .tls: return AtvChyba(kod: "wireless")
        case .odmitnuto: return AtvChyba(kod: "refused")
        case .casVyprsel: return AtvChyba(kod: potvrzovani ? "no_answer" : "connect")
        // TV spojení při dotazu zavřela = hráč zvolil Zrušit
        case .uzavreno: return AtvChyba(kod: potvrzovani ? "refused" : "connect")
        // port odpověděl, ale ne jako ladění přes síť: nejspíš Bezdrátové ladění (Android 11+, TLS s párováním)
        case .neniAdb: return AtvChyba(kod: port != Int(AtvTv.shared.adbPort) ? "wireless" : "connect")
        case .klic: return AtvChyba(kod: "atvi_klic")
        default: return AtvChyba(kod: "connect")
        }
    }

    // MARK: stažení

    private func text(_ adresa: String) async -> String? {
        guard let url = URL(string: adresa) else { return nil }
        var p = URLRequest(url: url)
        p.timeoutInterval = 10
        p.cachePolicy = .reloadIgnoringLocalCacheData
        guard let r = try? await URLSession.shared.data(for: p),
              (r.1 as? HTTPURLResponse)?.statusCode == 200, r.0.count <= 200 else { return nil }
        return String(decoding: r.0, as: UTF8.self)
    }

    private func verzeKeStazeni(zkusebni: Bool) async throws -> AtvVydani {
        let latest = await text(AtvTv.shared.adresaSouboru(kanal: "latest", soubor: "version.txt"))
        try kontrola()
        var test: String?
        if zkusebni { test = await text(AtvTv.shared.adresaSouboru(kanal: "zkusebni", soubor: "version.txt")) }
        guard let v = AtvTv.shared.vydani(latest: latest, zkusebniText: test, zkusebni: zkusebni) else {
            throw AtvChyba(kod: "download")
        }
        return v
    }

    /// ReCaption TV pro procesor TV (v nouzi celé APK pro TV) – z mezipaměti, jinak stažené. Jen kontrola tvaru (ZIP,
    /// velikost); verzi a variantu po instalaci ověří TV sama (dumpsys), podpis hlídá TV při aktualizaci.
    private func stahnoutApk(soubory: [String], vydani: AtvVydani, prubeh: @escaping (Double?) -> Void) async throws -> URL {
        let slozka = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("atv", isDirectory: true)
        try? FileManager.default.createDirectory(at: slozka, withIntermediateDirectories: true)
        let pripona = "-\(vydani.kanal)-\(vydani.kod).apk"
        // starší verze pryč
        for f in (try? FileManager.default.contentsOfDirectory(at: slozka, includingPropertiesForKeys: nil)) ?? []
        where !f.lastPathComponent.hasSuffix(pripona) {
            try? FileManager.default.removeItem(at: f)
        }
        for s in soubory {
            let cil = slozka.appendingPathComponent(s.replacingOccurrences(of: ".apk", with: "") + pripona)
            if Self.jeApk(cil) { return cil }
        }
        for s in soubory {
            try kontrola()
            let cil = slozka.appendingPathComponent(s.replacingOccurrences(of: ".apk", with: "") + pripona)
            guard let url = URL(string: AtvTv.shared.adresaSouboru(kanal: vydani.kanal, soubor: s)) else { continue }
            if await stahnout(url, do: cil, prubeh: prubeh), Self.jeApk(cil) {
                Zaznam.pis("ATV|staženo \(s) \(vydani.nazev)")
                return cil
            }
            try? FileManager.default.removeItem(at: cil)
        }
        try kontrola()
        throw AtvChyba(kod: "download")
    }

    /// Soubor vypadá jako APK: začíná jako ZIP a má 1–150 MB.
    static func jeApk(_ soubor: URL) -> Bool {
        guard let a = try? FileManager.default.attributesOfItem(atPath: soubor.path),
              let velikost = (a[.size] as? NSNumber)?.intValue, velikost > 1_000_000, velikost < 150_000_000,
              let h = try? FileHandle(forReadingFrom: soubor) else { return false }
        defer { try? h.close() }
        return (try? h.read(upToCount: 4)) == Data([0x50, 0x4b, 0x03, 0x04])
    }

    private func stahnout(_ url: URL, do cil: URL, prubeh: @escaping (Double?) -> Void) async -> Bool {
        let delegat = AtvStahovani(prubeh: prubeh)
        let relace = URLSession(configuration: .ephemeral, delegate: delegat, delegateQueue: nil)
        defer { relace.finishTasksAndInvalidate() }
        let docasny: URL? = await withCheckedContinuation { c in
            delegat.hotovo = { c.resume(returning: $0) }
            let ukol = relace.downloadTask(with: url)
            zamek.lock(); stahovani = ukol; let zrus = _zruseno || _vyprselo; zamek.unlock()
            if zrus { ukol.cancel() }
            ukol.resume()
        }
        zamek.lock(); stahovani = nil; zamek.unlock()
        guard let docasny else { return false }
        try? FileManager.default.removeItem(at: cil)
        do { try FileManager.default.moveItem(at: docasny, to: cil) } catch { return false }
        return true
    }

    // MARK: spuštění

    private func spustitVTv(_ adb: AdbKlient, _ zobrazovac: String?) async -> Bool {
        var prikaz = "am start -n " + AtvTv.shared.aktivita
        // jen číselná adresa domácí sítě (nic, co by šlo do příkazu jinak)
        if let z = zobrazovac, TvZpravy.jeDomaci(z), z.allSatisfy({ $0.isNumber || $0 == "." }) {
            prikaz += " --es " + AtvTv.shared.extraZobrazovac + " " + z
        }
        guard let vystup = try? await adb.shell(prikaz) else { return false }
        return AtvTv.shared.spusteno(vystup: vystup)
    }
}

/// Průběh stahování (URLSession) → podíl 0…1 (nil = velikost neznámá); hotovo = dočasný soubor, nebo nil.
private final class AtvStahovani: NSObject, URLSessionDownloadDelegate, @unchecked Sendable {
    let prubeh: (Double?) -> Void
    var hotovo: ((URL?) -> Void)?
    private var naposled = -1
    private var uz = false

    init(prubeh: @escaping (Double?) -> Void) { self.prubeh = prubeh }

    private func dokoncit(_ u: URL?) {
        guard !uz else { return }
        uz = true
        hotovo?(u)
    }

    func urlSession(_ s: URLSession, downloadTask: URLSessionDownloadTask, didWriteData _: Int64,
                    totalBytesWritten zapsano: Int64, totalBytesExpectedToWrite celkem: Int64) {
        if zapsano > 150_000_000 { downloadTask.cancel(); return }
        let pct = celkem > 0 ? Int(zapsano * 50 / celkem) : -2
        if pct != naposled { naposled = pct; prubeh(celkem > 0 ? min(Double(zapsano) / Double(celkem), 1) : nil) }
    }

    func urlSession(_ s: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        guard (downloadTask.response as? HTTPURLResponse)?.statusCode == 200 else { dokoncit(nil); return }
        // dočasný soubor po návratu zmizí – přesunout hned
        let kopie = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".apk")
        do { try FileManager.default.moveItem(at: location, to: kopie); dokoncit(kopie) } catch { dokoncit(nil) }
    }

    func urlSession(_ s: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        dokoncit(nil)
    }
}

// MARK: obrazovka

@MainActor
final class AtvNahraniModel: ObservableObject {
    @Published var ip = AtvUlozeni.posledniIp
    @Published var zobrazovac = AtvUlozeni.zobrazovac { didSet { AtvUlozeni.zobrazovac = zobrazovac } }
    @Published var zkusebni = AtvUlozeni.zkusebni { didSet { AtvUlozeni.zkusebni = zkusebni } }
    @Published var bezi = false
    /// Krok, který právě běží (at_p_<krok>); prázdné = nic neběží.
    @Published var krok = ""
    @Published var podil: Double?
    @Published var hotovo = ""
    @Published var chyba = ""
    /// Pomocník krok za krokem: find_tv / debug / confirm / ready.
    @Published var pomocnik = "find_tv"
    @Published var nalezene: [String] = []
    @Published var hleda = false

    private var instalator: AtvInstalator?
    private var ukol: Task<Void, Never>?
    private var hlidani: Task<Void, Never>?

    /// Každé 3 s (jen když je obrazovka vidět a nic neběží) zjistí, jak je TV daleko: v síti / ladění / povoleno.
    func zacitHlidat() {
        hlidani?.cancel()
        hlidani = Task { [weak self] in
            if self?.ip.trimmingCharacters(in: .whitespaces).isEmpty == true { await self?.hledat() }
            while !Task.isCancelled {
                await self?.zkontrolovat()
                try? await Task.sleep(nanoseconds: 3_000_000_000)
            }
        }
    }

    func prestatHlidat() { hlidani?.cancel(); hlidani = nil }

    private func zkontrolovat() async {
        guard !bezi else { return }
        let a = AtvTv.shared.adresa(text: ip)
        guard a.ok else { pomocnik = "find_tv"; return }
        let casti = a.hodnota.split(separator: ":")
        let adresa = String(casti[0])
        let port = casti.count > 1 ? Int(casti[1]) ?? 5555 : 5555
        let ladeni = await AdbTcp.otevreno(adresa, port)
        var tv = ladeni
        if !tv { tv = await AdbTcp.otevreno(adresa, Int(AtvTv.shared.remotePort)) }
        if !tv { tv = await AdbTcp.otevreno(adresa, Int(AtvTv.shared.castPort)) }
        guard !bezi, AtvTv.shared.adresa(text: ip).hodnota == a.hodnota else { return }
        pomocnik = AtvTv.shared.krok(tvNalezena: tv, ladeni: ladeni, povoleno: AtvUlozeni.povoleno(adresa))
    }

    /// Projde domácí síť (/24 kolem adresy iPhonu) na portech ladění a Android TV Remote; první TV s laděním vyplní.
    func hledat() async {
        guard !hleda, let w = Sit.wifi() else { return }
        let c = w.ip.split(separator: ".")
        guard c.count == 4 else { return }
        let zaklad = c.prefix(3).joined(separator: ".")
        hleda = true
        defer { hleda = false }
        var sLadenim: [String] = []
        var ostatni: [String] = []
        let adbPort = Int(AtvTv.shared.adbPort), remote = Int(AtvTv.shared.remotePort)
        for zacatek in stride(from: 1, through: 254, by: 32) {
            if Task.isCancelled || bezi { return }
            let rozsah = zacatek...min(zacatek + 31, 254)
            let vysledky = await withTaskGroup(of: (String, Bool, Bool).self) { g -> [(String, Bool, Bool)] in
                for n in rozsah {
                    let a = "\(zaklad).\(n)"
                    if a == w.ip { continue }
                    g.addTask {
                        let l = await AdbTcp.otevreno(a, adbPort, limit: 0.8)
                        var r = false
                        if !l { r = await AdbTcp.otevreno(a, remote, limit: 0.8) }
                        return (a, l, r)
                    }
                }
                var v: [(String, Bool, Bool)] = []
                for await x in g { v.append(x) }
                return v
            }
            for (a, l, r) in vysledky {
                if l { sLadenim.append(a) } else if r { ostatni.append(a) }
            }
        }
        nalezene = sLadenim + ostatni
        if ip.trimmingCharacters(in: .whitespaces).isEmpty, let prvni = nalezene.first { ip = prvni }
    }

    func nahrat() {
        guard !bezi else { return }
        let a = AtvTv.shared.adresa(text: ip)
        guard a.ok else { chyba = Texty.t("at_e_address"); hotovo = ""; return }
        let inst = AtvInstalator()
        instalator = inst
        bezi = true; chyba = ""; hotovo = ""; krok = "package"; podil = nil
        let ip = self.ip, zkusebni = self.zkusebni
        let zobrazovac = self.zobrazovac
        // zobrazovač: TV se spustí rovnou jako „Jen zobrazovat“ s adresou tohoto iPhonu (TV si ho pak najde i sama)
        let adresaIphonu = zobrazovac ? Sit.adresaWifi() : nil
        Zaznam.pis("ATV|nahrání do Android TV" + (zobrazovac ? " (zobrazovač)" : " (celá appka)") + (zkusebni ? " zkušební" : ""))
        ukol = Task.detached(priority: .userInitiated) { [model = self] in
            do {
                let r = try await inst.spustit(adresaText: ip, zobrazovac: adresaIphonu, zkusebni: zkusebni) { k, p in
                    Task { @MainActor in model.krok = k; model.podil = p }
                }
                Zaznam.pis("ATV|hotovo \(r.akce) \(r.verze) spuštěno=\(r.spusteno)")
                await model.dokonceno(r, zobrazovac: zobrazovac)
            } catch {
                let e = error as? AtvChyba ?? AtvChyba(kod: "connect")
                Zaznam.pis("ATV|chyba \(e.kod)" + (e.podrobnost.isEmpty ? "" : " · " + e.podrobnost))
                await model.selhalo(e)
            }
        }
    }

    func zrusit() {
        instalator?.zrusit()
        ukol?.cancel()
    }

    private func dokonceno(_ r: AtvInstalator.Vysledek, zobrazovac: Bool) {
        bezi = false; krok = ""; podil = nil
        pomocnik = "ready"
        let klic: String
        switch r.akce {
        case "INSTALL": klic = "at_r_install"
        case "UPDATE": klic = "at_r_update"
        case "LAUNCH": klic = "at_r_same"
        default: klic = "at_r_newer"
        }
        var t = Texty.t(klic).replacingOccurrences(of: "%s", with: r.verze) + "\n" +
            Texty.t(r.spusteno ? "lg_r_launched" : "at_r_nolaunch")
        // zobrazovač: v TV zbývá jen povolit pruh (Usnadnění) – k iPhonu se připojí sám
        if zobrazovac && r.spusteno { t += "\n" + Texty.t("ds_atv_done") }
        t += "\n" + Texty.t("at_r_off")
        hotovo = t
    }

    private func selhalo(_ e: AtvChyba) {
        bezi = false; krok = ""; podil = nil
        // podrobnost (kód Androidu) jen do záznamu – na obrazovku nepatří (jako na Androidu)
        chyba = e.kod == "cancelled" ? "" : (e.kod.hasPrefix("atvi_") ? TextyAtv.t(e.kod) : Texty.t("at_e_" + e.kod))
    }
}

/// Nahrání ReCaption TV do Android TV z iPhonu (jako AtvInstallActivity na Androidu). [zobrazovac] = výchozí režim
/// (průvodce pro „Android TV (jen zobrazuje)“ ho otevře s true); nil = co si hráč zvolil minule.
struct AtvNahraniScreen: View {
    @StateObject private var model = AtvNahraniModel()
    var zobrazovac: Bool? = nil

    // výslovně: se soukromými vlastnostmi (model, kroky…) by automatický init s parametrem byl soukromý (průvodce ho volá)
    init(zobrazovac: Bool? = nil) { self.zobrazovac = zobrazovac }

    private let kroky = AtvTv.shared.kroky()
    private let pomocnici = ["find_tv": "at_s_find", "debug": "at_s_debug", "confirm": "at_s_confirm"]
    private let poradi = ["find_tv", "debug", "confirm"]

    var body: some View {
        Form {
            // chyba a výsledek nahoře (zásady vzhledu), ne pod políčky
            if !model.chyba.isEmpty {
                Section { Text(model.chyba).foregroundColor(.red) }
            }
            if !model.hotovo.isEmpty {
                Section { Text(model.hotovo).foregroundColor(.green) }
            }

            // průběh po krocích ✔ / ➜ / ○ (jako na Androidu)
            if model.bezi {
                Section {
                    let aktualni = kroky.firstIndex(of: model.krok) ?? -1
                    ForEach(Array(kroky.enumerated()), id: \.offset) { i, k in
                        // potvrzení v TV jen když se TV opravdu ptá
                        if k != "confirm" || i == aktualni {
                            HStack(spacing: 10) {
                                Text(i < aktualni ? "✔" : (i == aktualni ? "➜" : "○"))
                                    .foregroundColor(i < aktualni ? .green : (i == aktualni ? .yellow : .secondary))
                                    .frame(width: 20)
                                Text(Texty.t("at_p_" + k))
                                    .foregroundColor(i <= aktualni ? .primary : .secondary)
                            }
                            if i == aktualni {
                                if let p = model.podil {
                                    ProgressView(value: p).progressViewStyle(.linear).tint(.yellow)
                                } else {
                                    ProgressView().progressViewStyle(.linear).tint(.yellow.opacity(0.5))
                                }
                            }
                        }
                    }
                } footer: {
                    Text(Texty.t("lg_run_hint"))
                }
            } else {
                // pomocník krok za krokem: rozepsaný je jen krok na řadě
                Section {
                    let na = poradi.firstIndex(of: model.pomocnik) ?? poradi.count
                    ForEach(Array(poradi.enumerated()), id: \.offset) { i, k in
                        HStack(spacing: 10) {
                            Text(i < na ? "✔" : "○")
                                .foregroundColor(i < na ? .green : (i == na ? .yellow : .secondary))
                                .frame(width: 20)
                            Text(Texty.t(pomocnici[k] ?? k))
                                .foregroundColor(i <= na ? .primary : .secondary)
                        }
                        if i == na {
                            Text(Texty.t(pomocnici[k].map { $0 + "_how" } ?? k))
                                .font(.footnote).foregroundColor(.secondary)
                        }
                    }
                    if model.pomocnik == "ready" {
                        Text("✔ " + Texty.t("at_s_ready")).foregroundColor(.green).bold()
                    }
                } header: {
                    Text(Texty.t("lg_steps_h"))
                }
            }

            Section {
                TextField(Texty.t("lg_ip_hint"), text: $model.ip)
                    .keyboardType(.numbersAndPunctuation)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .disabled(model.bezi)
                    // česká číselná klávesnice má čárku místo tečky (IpField na Androidu)
                    .onChange(of: model.ip) { v in
                        let o = v.replacingOccurrences(of: ",", with: ".").replacingOccurrences(of: " ", with: "")
                        if o != v { model.ip = o }
                    }
                if model.hleda {
                    ProgressView().progressViewStyle(.linear).tint(.yellow.opacity(0.4))
                }
                if !model.nalezene.isEmpty {
                    Text(Texty.t("at_s_found").replacingOccurrences(of: "%s", with: model.nalezene.joined(separator: ", ")))
                        .font(.footnote).foregroundColor(.secondary)
                    ForEach(model.nalezene, id: \.self) { a in
                        if a != model.ip {
                            Button("› " + a) { model.ip = a }.disabled(model.bezi)
                        }
                    }
                }
            } header: {
                Text(Texty.t("lg_ip"))
            }

            Section {
                Picker(TextyAtv.t("atvi_rezim"), selection: $model.zobrazovac) {
                    Text(Texty.t("dev_tv_display")).tag(true)
                    Text(Texty.t("dev_tv_full")).tag(false)
                }
                .disabled(model.bezi)
                Toggle(TextyAtv.t("atvi_zkusebni"), isOn: $model.zkusebni)
                    .disabled(model.bezi)
            } footer: {
                Text(Texty.t(model.zobrazovac ? "dev_tv_display_d" : "dev_tv_full_d"))
            }

            Section {
                if model.bezi {
                    Button(Texty.t("lg_cancel"), role: .destructive) { model.zrusit() }
                } else {
                    Button(Texty.t("lg_go")) { model.nahrat() }
                        .disabled(model.ip.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .navigationTitle(Texty.t("at_title"))
        .onAppear {
            if let z = zobrazovac { model.zobrazovac = z }
            model.zacitHlidat()
        }
        .onDisappear {
            model.prestatHlidat()
            if model.bezi { model.zrusit() }
        }
    }
}
