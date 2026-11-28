// Spárování s PS5 (díl 2, viz ios/CTI-ME.md): vrstva nad plchiaki.h (C), stejný postup jako core Ps5Pairing.kt
// a Ps5Host na Androidu. Adresa ručně nebo z Najít PS5 (Ps5Hledani – po jednotlivých adresách, bez multicastu);
// osmimístný kód se opisuje z obrazovky PS5.

import Foundation
import Security
import PlChiaki

/// Spárovaná PS5 (totéž, co potřebuje spojení – core Ps5Host na Androidu nese navíc jméno a MAC, tady jen to,
/// co pl_session_create skutečně chce).
struct Ps5Host: Codable {
    let ip: String
    let nazev: String
    let registKey: Data   // rp_regist_key, 16 bajtů
    let morning: Data     // rp_key, 16 bajtů
}

/// Běžící spárování; [zrusit] zastaví knihovnu (dokončení pak přijde s výsledkem „canceled“).
final class Ps5ParovaniUkol {
    fileprivate var regist: OpaquePointer?
    func zrusit() { if let r = regist { pl_regist_stop(r) } }
}

private final class Kontext {
    let host: String
    /// Kód z PS5 – jen aby se jeho řádky ze záznamu knihovny nedostaly do hlášení.
    var pin: UInt32 = 0
    let dokonceno: (Ps5Pairing.Vysledek) -> Void
    var hotovo = false
    weak var ukol: Ps5ParovaniUkol?
    init(host: String, dokonceno: @escaping (Ps5Pairing.Vysledek) -> Void) { self.host = host; self.dokonceno = dokonceno }
}

enum Ps5Pairing {
    /// ChiakiTarget PS5_1 – stejná hodnota jako Target.PS5_1 na Androidu (com/metallic/chiaki/lib/Chiaki.kt).
    private static let target: Int32 = 1_000_100

    enum Vysledek { case uspech(Ps5Host); case selhani(String) }

    /// Spáruje s PS5 na dané adrese. [accountIdBase64] je Ps5Auth.Ucet.id, [pin] osmimístný kód z obrazovky PS5
    /// (core.ps5ParsePin). Dokončení přijde na hlavním vlákně, přesně jednou.
    @discardableResult
    static func spárovat(host: String, accountIdBase64: String, pin: UInt32,
                          dokonceno: @escaping (Vysledek) -> Void) -> Ps5ParovaniUkol? {
        _ = Ps5Knihovna.pripravena
        guard let accountId = Data(base64Encoded: accountIdBase64), accountId.count == 8 else {
            dokonceno(.selhani("account")); return nil
        }
        let ukol = Ps5ParovaniUkol()
        let kontext = Kontext(host: host, dokonceno: dokonceno)
        kontext.ukol = ukol
        kontext.pin = pin
        let ukazatel = Unmanaged.passRetained(kontext).toOpaque()
        let bajty = [UInt8](accountId)

        var chyba: Int32 = 0
        // záznam knihovny o spárování – po skončení jde jeho konec do hlášení (Poslat vývojáři), ať je vidět, kde to stojí
        try? FileManager.default.removeItem(at: zaznamKnihovny)
        Zaznam.pis("PAIR|start \(host)")
        let regist: OpaquePointer? = host.withCString { hostC in
            bajty.withUnsafeBufferPointer { acc in
                zaznamKnihovny.path.withCString { logC in
                pl_regist_start(target, hostC, false, nil, acc.baseAddress, acc.count, pin, logC, { typ, hostPtr, ctxPtr in
                    guard let ctxPtr else { return }
                    let kontext = Unmanaged<Kontext>.fromOpaque(ctxPtr).takeUnretainedValue()
                    // PL_REGIST_* jsou (staré, bez typedef) importované do Swiftu jako Int, ne Int32 jako typ.
                    let vysledek: Vysledek
                    if Int(typ) == PL_REGIST_SUCCESS, let h = hostPtr?.pointee {
                        let nazev = withUnsafeBytes(of: h.server_nickname) { raw in
                            String(cString: raw.bindMemory(to: CChar.self).baseAddress!)
                        }
                        let registKey = withUnsafeBytes(of: h.rp_regist_key) { Data($0) }
                        let morning = withUnsafeBytes(of: h.rp_key) { Data($0) }
                        vysledek = .uspech(Ps5Host(ip: kontext.host, nazev: nazev, registKey: registKey, morning: morning))
                    } else {
                        vysledek = .selhani(Int(typ) == PL_REGIST_CANCELED ? "canceled" : "failed")
                    }
                    DispatchQueue.main.async {
                        guard !kontext.hotovo else { return }
                        Ps5Pairing.zapisKnihovnu(pin: kontext.pin, vysledek: vysledek)
                        kontext.hotovo = true
                        kontext.dokonceno(vysledek)
                        if let r = kontext.ukol?.regist { pl_regist_free(r) }
                        Unmanaged<Kontext>.fromOpaque(ctxPtr).release()
                    }
                }, ukazatel, &chyba)
                }
            }
        }
        guard let regist else {
            Zaznam.pis("PAIR|knihovna nespustila spárování: " + Ps5Knihovna.popisChyby(chyba))
            Unmanaged<Kontext>.fromOpaque(ukazatel).release()
            dokonceno(.selhani(Ps5Knihovna.popisChyby(chyba)))
            return nil
        }
        ukol.regist = regist
        return ukol
    }

    private static let zaznamKnihovny = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
        .appendingPathComponent("ps5-parovani.txt")

    /// Výsledek a posledních 25 řádků záznamu knihovny do záznamu událostí (bez řádků s kódem z PS5 a s klíči – Ps5ZaznamFiltr; dál ještě Redact).
    fileprivate static func zapisKnihovnu(pin: UInt32, vysledek: Vysledek) {
        switch vysledek {
        case .uspech: Zaznam.pis("PAIR|ok")
        case .selhani(let d): Zaznam.pis("PAIR|chyba \(d)")
        }
        guard let data = try? Data(contentsOf: zaznamKnihovny) else { return }
        let kod = String(format: "%08u", pin)
        let radky = String(decoding: data.suffix(16 * 1024), as: UTF8.self)
            .split(separator: "\n").map(String.init).filter { !$0.contains(kod) && Ps5ZaznamFiltr.bezpecny($0) }.suffix(25)
        for r in radky { Zaznam.pis("PAIR|knihovna: " + String(r.prefix(200))) }
    }
}

/// Uložení spárované PS5: klíče (citlivé) v Keychain, adresa a jméno v UserDefaults – stejné rozdělení jako
/// LgVault / Prefs na Androidu.
enum Ps5Ulozeni {
    private static let klicIp = "ps5_ip"
    private static let klicNazev = "ps5_nazev"
    private static let klicUcet = "ps5_ucet"
    private static let klicUcetJmeno = "ps5_ucet_jmeno"
    private static let keychainSluzba = "cz.recaption.ps5"

    static func uloz(_ host: Ps5Host) {
        let d = UserDefaults.standard
        d.set(host.ip, forKey: klicIp)
        d.set(host.nazev, forKey: klicNazev)
        keychainUloz("registKey", host.registKey)
        keychainUloz("morning", host.morning)
    }

    static func nacti() -> Ps5Host? {
        let d = UserDefaults.standard
        guard let ip = d.string(forKey: klicIp), let nazev = d.string(forKey: klicNazev),
              let registKey = keychainNacti("registKey"), let morning = keychainNacti("morning") else { return nil }
        return Ps5Host(ip: ip, nazev: nazev, registKey: registKey, morning: morning)
    }

    /// Klíče uložené PS5 (RegistKey, morning) v podobách, jak je může vypsat knihovna – do hlášení jako tajné hodnoty
    /// (Redact je smaže, kdyby se přes Ps5ZaznamFiltr nějaký řádek přece jen dostal). Čte Keychain – jen při sestavení hlášení.
    static var tajne: [String] {
        guard let h = nacti() else { return [] }
        return [h.registKey, h.morning].filter { !$0.isEmpty }.flatMap { d -> [String] in
            let hex = d.map { String(format: "%02x", $0) }.joined()
            return [hex, hex.uppercased(), d.base64EncodedString()]
        }
    }

    /// host-id spárované PS5 (z odpovědi na hledání) – podle něj se pozná na nové adrese. Prázdné = zatím neznámé.
    static var hostId: String {
        get { UserDefaults.standard.string(forKey: "ps5_host_id") ?? "" }
        set { UserDefaults.standard.set(newValue, forKey: "ps5_host_id") }
    }

    /// PS5 dostala od routeru jinou adresu – klíče zůstávají, mění se jen adresa.
    static func zmenAdresu(_ host: Ps5Host, ip: String) -> Ps5Host {
        UserDefaults.standard.set(ip, forKey: klicIp)
        return Ps5Host(ip: ip, nazev: host.nazev, registKey: host.registKey, morning: host.morning)
    }

    static func zapomenout() {
        let d = UserDefaults.standard
        d.removeObject(forKey: klicIp); d.removeObject(forKey: klicNazev); d.removeObject(forKey: "ps5_host_id")
        keychainSmaz("registKey"); keychainSmaz("morning")
    }

    /// Ověřený účet pro ReCaption (od přihlášení Sony) – ať se párování nemusí opakovat při každém spuštění.
    static func ulozUcet(_ ucet: Ps5Auth.Ucet) {
        let d = UserDefaults.standard
        d.set(ucet.jmeno, forKey: klicUcetJmeno)
        keychainUloz(klicUcet, Data(ucet.id.utf8))
    }

    static func nactiUcet() -> Ps5Auth.Ucet? {
        guard let data = keychainNacti(klicUcet), let id = String(data: data, encoding: .utf8) else { return nil }
        return Ps5Auth.Ucet(id: id, jmeno: UserDefaults.standard.string(forKey: klicUcetJmeno) ?? "")
    }

    private static func keychainUloz(_ klic: String, _ data: Data) {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: keychainSluzba, kSecAttrAccount as String: klic]
        SecItemDelete(dotaz as CFDictionary)
        var pridat = dotaz
        pridat[kSecValueData as String] = data
        SecItemAdd(pridat as CFDictionary, nil)
    }

    private static func keychainNacti(_ klic: String) -> Data? {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: keychainSluzba, kSecAttrAccount as String: klic,
                                     kSecReturnData as String: true, kSecMatchLimit as String: kSecMatchLimitOne]
        var vysledek: AnyObject?
        guard SecItemCopyMatching(dotaz as CFDictionary, &vysledek) == errSecSuccess else { return nil }
        return vysledek as? Data
    }

    private static func keychainSmaz(_ klic: String) {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                     kSecAttrService as String: keychainSluzba, kSecAttrAccount as String: klic]
        SecItemDelete(dotaz as CFDictionary)
    }
}
