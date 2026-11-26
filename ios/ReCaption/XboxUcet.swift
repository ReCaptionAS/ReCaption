// Účet Microsoft pro vzdálené hraní z Xboxu (díl 8) – stejný postup jako XboxAccount na Androidu: kód na
// microsoft.com/link → token Microsoft → Xbox Live → XSTS → streamovací token xHome. Uložený je jen obnovovací token
// (v Keychain, nikam se nevypisuje), jméno hráče a vybraný Xbox; přístupový a streamovací token žijí jen v paměti.
// Odhlásit se smí jen tehdy, když to Microsoft výslovně řekne (XboxIos.obnova = 1), výpadek sítě nikdy.

import Foundation
import Security
import Jadro

/// Chyba s důvodem jako XboxFail na Androidu (AUTH, PROFILE, NOT_FOUND, OFFLINE, …).
struct XboxChyba: Error {
    let duvod: String
    let popis: String
    init(_ duvod: String, _ popis: String) { self.duvod = duvod; self.popis = popis }
}

actor XboxUcet {
    static let shared = XboxUcet()

    // ---------------- uložené údaje (bez čekání, z kteréhokoli vlákna) ----------------

    private static let sluzba = "cz.recaption.xbox"
    private static let klicJmeno = "xbox_jmeno"
    private static let klicKonzole = "xbox_konzole_id"
    private static let klicJmenoKonzole = "xbox_konzole_jmeno"

    /// Přihlášen = obnovovací token v Keychain; zjistí se jednou a pamatuje (Domů se překresluje často).
    static var prihlasen: Bool {
        zamek.lock(); let znamo = _prihlasen; zamek.unlock()
        if let znamo { return znamo }
        let je = nactiObnovovaci() != nil
        zamek.lock(); _prihlasen = je; zamek.unlock()
        return je
    }
    private static var _prihlasen: Bool?
    static var pripraveno: Bool { prihlasen && idKonzole != nil }
    static var jmenoHrace: String { UserDefaults.standard.string(forKey: klicJmeno) ?? "" }
    static var idKonzole: String? { UserDefaults.standard.string(forKey: klicKonzole) }
    static var jmenoKonzole: String { UserDefaults.standard.string(forKey: klicJmenoKonzole) ?? "Xbox" }

    static func vybratKonzoli(id: String, jmeno: String) {
        UserDefaults.standard.set(id, forKey: klicKonzole)
        UserDefaults.standard.set(jmeno, forKey: klicJmenoKonzole)
    }

    /// Tokeny v paměti – do hlášení jako tajné hodnoty (Redact je smaže).
    private static let zamek = NSLock()
    private static var _tajne: [String] = []
    static var tajne: [String] {
        zamek.lock()
        let t = _tajne
        zamek.unlock()
        return t + [nactiObnovovaci()].compactMap { $0 }
    }

    static func zaznam(_ text: String) {
        zamek.lock(); let t = _tajne; zamek.unlock()
        Zaznam.pis("XBOX|" + HlaseniIos.shared.ocistit(text: text, tajne: t))
    }

    private static func nactiObnovovaci() -> String? {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                    kSecAttrService as String: sluzba, kSecAttrAccount as String: "rt",
                                    kSecReturnData as String: true, kSecMatchLimit as String: kSecMatchLimitOne]
        var vysledek: AnyObject?
        guard SecItemCopyMatching(dotaz as CFDictionary, &vysledek) == errSecSuccess,
              let d = vysledek as? Data, let s = String(data: d, encoding: .utf8), !s.isEmpty else { return nil }
        return s
    }

    private static func ulozObnovovaci(_ rt: String?) {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                    kSecAttrService as String: sluzba, kSecAttrAccount as String: "rt"]
        SecItemDelete(dotaz as CFDictionary)
        zamek.lock(); _prihlasen = rt != nil; zamek.unlock()
        guard let rt else { return }
        var pridat = dotaz
        pridat[kSecValueData as String] = Data(rt.utf8)
        pridat[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(pridat as CFDictionary, nil)
    }

    // ---------------- tokeny v paměti ----------------

    private var pristup: XboxIos.Tokeny?
    private var proudTok: XboxIos.Proud?
    /// Obal pro probíhající získávání tokenu (Task chce výsledek bezpečný mezi vlákny).
    private final class ProudObal: @unchecked Sendable { let p: XboxIos.Proud; init(_ p: XboxIos.Proud) { self.p = p } }
    private var probihajici: Task<ProudObal, Error>?

    private static func nyni() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    private func zapamatovat() {
        let t = [pristup?.pristup, proudTok?.token].compactMap { $0 }
        Self.zamek.lock(); Self._tajne = t; Self.zamek.unlock()
    }

    func odhlasit() {
        Self.ulozObnovovaci(nil)
        for k in [Self.klicJmeno, Self.klicKonzole, Self.klicJmenoKonzole] { UserDefaults.standard.removeObject(forKey: k) }
        pristup = nil; proudTok = nil; probihajici?.cancel(); probihajici = nil
        zapamatovat()
        Self.zaznam("signed out")
    }

    // ---------------- přihlášení kódem zařízení ----------------

    func pozadatKod() async throws -> XboxIos.Kod {
        let (st, text) = await Self.http("POST", XboxIos.shared.urlKodu, XboxIos.shared.formKodu(), typ: Self.formular)
        Self.zaznam("kód zařízení: odpověď \(st)")
        guard st == 200, let k = XboxIos.shared.kod(json: text, nyni: Self.nyni()) else { throw XboxChyba("NETWORK", "devicecode \(st)") }
        return k
    }

    /// true = přihlášeno, false = nepovedlo se / kód vypršel, nil = zrušeno ([zruseno] se ptá na hlavním vlákně).
    func cekatNaPrihlaseni(_ kod: XboxIos.Kod, zruseno: @escaping @MainActor () -> Bool) async -> Bool? {
        var interval = Int(kod.intervalS)
        while Self.nyni() < kod.platiDo {
            for _ in 0..<(interval * 10) {
                try? await Task.sleep(nanoseconds: 100_000_000)
                if await zruseno() { return nil }
            }
            let (st, text) = await Self.http("POST", XboxIos.shared.urlTokenu, XboxIos.shared.formCekani(kodZarizeni: kod.zarizeni), typ: Self.formular)
            if st == 200 {
                guard let t = XboxIos.shared.tokeny(json: text, nyni: Self.nyni()), let rt = t.obnovovaci else {
                    Self.zaznam("login: odpověď bez tokenu"); return false
                }
                Self.ulozObnovovaci(rt)
                pristup = t; proudTok = nil; zapamatovat()
                Self.zaznam("signed in")
                do { _ = try await proud() } catch let e as XboxChyba { Self.zaznam("po přihlášení: \(e.duvod)") } catch {}
                return true
            }
            switch XboxIos.shared.cekani(json: text) {
            case 0: continue
            case 1: interval += 5
            default: Self.zaznam("login: konec (\(st))"); return false
            }
        }
        if await zruseno() { return nil }
        Self.zaznam("login: kód vypršel")
        return false
    }

    // ---------------- tokeny ----------------

    private func pristupovy() async throws -> String {
        if let p = pristup, XboxIos.shared.platny(platiDo: p.platiDo, nyni: Self.nyni()) { return p.pristup }
        guard let rt = Self.nactiObnovovaci() else { throw XboxChyba("AUTH", "nepřihlášeno") }
        let (st, text) = await Self.http("POST", XboxIos.shared.urlTokenu, XboxIos.shared.formObnovy(obnovovaci: rt), typ: Self.formular)
        switch XboxIos.shared.obnova(stav: Int32(st), json: text) {
        case 1:
            Self.zaznam("refresh \(st) → přihlášení neplatí")
            Self.ulozObnovovaci(nil)
            pristup = nil; proudTok = nil; zapamatovat()
            throw XboxChyba("AUTH", "refresh \(st)")
        case 2:
            Self.zaznam("refresh \(st)")
            throw XboxChyba("NETWORK", "refresh \(st)")
        default:
            guard let t = XboxIos.shared.tokeny(json: text, nyni: Self.nyni()) else { throw XboxChyba("NETWORK", "refresh \(st)") }
            if let novy = t.obnovovaci { Self.ulozObnovovaci(novy) }
            pristup = t; zapamatovat()
            return t.pristup
        }
    }

    /// Platný streamovací token xHome (z paměti, jinak celé přihlášení Xbox Live znovu). Souběžná volání čekají na jedno.
    func proud() async throws -> XboxIos.Proud {
        if let p = proudTok, XboxIos.shared.platny(platiDo: p.platiDo, nyni: Self.nyni()) { return p }
        if let t = probihajici { return try await t.value.p }
        let t = Task { ProudObal(try await self.ziskatProud()) }
        probihajici = t
        defer { probihajici = nil }
        return try await t.value.p
    }

    func obnovitProud() async throws -> XboxIos.Proud {
        proudTok = nil
        return try await proud()
    }

    private func ziskatProud() async throws -> XboxIos.Proud {
        let access = try await pristupovy()
        let x = XboxIos.shared
        let (st1, t1) = await Self.http("POST", x.urlUzivatele, x.teloUzivatele(pristup: access), hlavicky: x.hlavickyXbl)
        guard st1 == 200, let user = x.uzivatelskyToken(json: t1) else {
            Self.zaznam("user auth \(st1)")
            throw XboxChyba(st1 == 401 ? "AUTH" : "NETWORK", "user auth \(st1)")
        }
        let (st2, t2) = await Self.http("POST", x.urlXsts, x.teloXsts(uzivatelsky: user), hlavicky: x.hlavickyXbl)
        guard st2 == 200, let xsts = x.xsts(json: t2) else {
            Self.zaznam("xsts \(st2)")
            throw XboxChyba(st2 == 200 ? "NETWORK" : x.chybaXsts(stav: Int32(st2), json: t2), "xsts \(st2)")
        }
        if let jmeno = xsts.jmeno, !jmeno.isEmpty { UserDefaults.standard.set(jmeno, forKey: Self.klicJmeno) }
        let (st3, t3) = await Self.http("POST", x.urlXhome, x.teloXhome(xsts: xsts.token), hlavicky: x.hlavickyXhome)
        guard st3 == 200, let p = x.proud(json: t3, nyni: Self.nyni()) else {
            Self.zaznam("xhome login \(st3)")
            throw XboxChyba(st3 == 401 || st3 == 403 ? "PROFILE" : "NETWORK", "xhome login \(st3)")
        }
        proudTok = p; zapamatovat()
        Self.zaznam("region " + x.oblast(adresa: p.adresa))
        return p
    }

    func prenosovyToken() async throws -> String {
        _ = try await pristupovy()
        guard let rt = Self.nactiObnovovaci() else { throw XboxChyba("AUTH", "nepřihlášeno") }
        let (st, text) = await Self.http("POST", XboxIos.shared.urlPrenosu, XboxIos.shared.formPrenosu(obnovovaci: rt), typ: Self.formular)
        guard st == 200, let t = XboxIos.shared.tokeny(json: text, nyni: Self.nyni()) else {
            Self.zaznam("transfer \(st)")
            throw XboxChyba("AUTH", "transfer \(st)")
        }
        return t.pristup
    }

    func konzole() async throws -> [XboxIos.Konzole] {
        let p = try await proud()
        let (st, text) = await Self.http("GET", p.adresa + "/v6/servers/home?mr=50", nil, hlavicky: XboxIos.shared.hlavickyRelace(gsToken: p.token))
        if st == 401 || st == 403 {
            if proudTok === p { proudTok = nil }
            throw XboxChyba("AUTH", "servers \(st)")
        }
        guard st == 200, let seznam = XboxIos.shared.konzole(json: text) else {
            Self.zaznam("servers \(st)")
            throw XboxChyba("NETWORK", "servers \(st)")
        }
        return seznam
    }

    // ---------------- síť ----------------

    static let formular = "application/x-www-form-urlencoded"

    /// Jeden požadavek; chyba sítě = stav 0 a prázdný text (nikdy výjimka).
    static func http(_ metoda: String, _ adresa: String, _ telo: String?, typ: String = "application/json",
                     hlavicky: [String: String] = [:]) async -> (Int, String) {
        guard let url = URL(string: adresa) else { return (0, "") }
        var r = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 15)
        r.httpMethod = metoda
        r.setValue("application/json", forHTTPHeaderField: "Accept")
        for (k, v) in hlavicky { r.setValue(v, forHTTPHeaderField: k) }
        if let telo {
            r.setValue(typ, forHTTPHeaderField: "Content-Type")
            r.httpBody = Data(telo.utf8)
        }
        do {
            let (data, odpoved) = try await URLSession.shared.data(for: r)
            return ((odpoved as? HTTPURLResponse)?.statusCode ?? 0, String(decoding: data, as: UTF8.self))
        } catch {
            zaznam("síť: \((error as NSError).code)")
            return (0, "")
        }
    }
}
