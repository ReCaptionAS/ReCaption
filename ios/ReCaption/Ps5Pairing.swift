// Spárování s PS5: vlastní kód bez knihovny chiaki-ng (RpParovaniIos z Jadra – core/rp/RpPairMachine, stejné kroky
// jako Ps5Register na Androidu; síť RpSit v RpSpojeni.swift). Adresa ručně nebo z Najít PS5 (Ps5Hledani – po
// jednotlivých adresách, bez multicastu); osmimístný kód se opisuje z obrazovky PS5. Uložení (Ps5Ulozeni, Klíčenka)
// se nemění – PS5 spárované dřív s knihovnou fungují dál bez nového párování.

import Foundation
import Security
import Jadro

/// Spárovaná PS5 (totéž, co potřebuje spojení – core Ps5Host na Androidu nese navíc jméno a MAC).
struct Ps5Host: Codable {
    let ip: String
    let nazev: String
    let registKey: Data   // rp_regist_key, 16 bajtů
    let morning: Data     // rp_key, 16 bajtů
}

/// Běžící spárování; [zrusit] ho zastaví (dokončení pak přijde s výsledkem „canceled“).
final class Ps5ParovaniUkol: NSObject, RpParovaniPosluchac, RpSitCil, @unchecked Sendable {
    fileprivate let sit: RpSit
    fileprivate var parovani: RpParovaniIos?
    fileprivate let host: String
    fileprivate var hotovo = false
    fileprivate var dokonceno: ((Ps5Pairing.Vysledek) -> Void)?

    fileprivate init(host: String) {
        self.host = host
        sit = RpSit(ip: host, nazev: "tp-rp-pair")
        super.init()
        sit.cil = self
    }

    func zrusit() { sit.fronta.async { [self] in parovani?.stop() } }

    // RpSitCil (fronta sítě)
    func tcpPripojeno(_ id: Int32) { parovani?.tcpPripojeno(id: id) }
    func tcpData(_ id: Int32, _ data: Data) { parovani?.tcpData(id: id, data: data) }
    func tcpKonec(_ id: Int32, _ chyba: String?, _ odmitnuto: Bool) { parovani?.tcpKonec(id: id, chyba: chyba, odmitnuto: odmitnuto) }
    func udpData(_ data: Data) { parovani?.udpData(data: data) }
    func udpChyba(_ text: String, _ odmitnuto: Bool) { parovani?.udpChyba(text: text, odmitnuto: odmitnuto) }
    func cas() -> Int64 { parovani?.cas() ?? 100 }

    // RpParovaniPosluchac (fronta sítě)
    func sparovano(nazev: String, registKey: Data, morning: Data, mac: String) {
        dokoncit(.uspech(Ps5Host(ip: host, nazev: nazev, registKey: registKey, morning: morning)))
    }
    func chyba(chyba: String, kod: String) {
        Zaznam.pis("PAIR|chyba \(chyba)" + (kod.isEmpty ? "" : " kód \(kod)"))
        // „failed“ jako dřív z knihovny (Ps5Screen pak zjišťuje, zda PS5 na adrese vůbec odpovídá), zrušení „canceled“
        dokoncit(.selhani(chyba == "CANCELED" ? "canceled" : "failed", chyba))
    }
    func zaznam(radek: String) {
        // jen bezpečné řádky (bez kódu z PS5 a klíčů – stroj je sám nevypisuje, filtr pro jistotu)
        if Ps5ZaznamFiltr.bezpecny(radek) { Zaznam.pis("PAIR|" + String(radek.prefix(200))) }
    }

    private func dokoncit(_ v: Ps5Pairing.Vysledek) {
        guard !hotovo else { return }
        hotovo = true
        sit.zavritVse()
        parovani = nil   // přeruší cyklus jádro → posluchač
        let d = dokonceno
        dokonceno = nil
        DispatchQueue.main.async {
            if case .uspech = v { Zaznam.pis("PAIR|ok") }
            d?(v)
        }
    }
}

enum Ps5Pairing {
    /// Výsledek; u selhání krátký kód („failed“ / „canceled“) a důvod (PairError: WRONG_PIN, NO_RESPONSE…).
    enum Vysledek { case uspech(Ps5Host); case selhani(String, String) }

    /// Spáruje s PS5 na dané adrese. [accountIdBase64] je Ps5Auth.Ucet.id, [pin] osmimístný kód z obrazovky PS5
    /// (core.ps5ParsePin). Dokončení přijde na hlavním vlákně, přesně jednou.
    @discardableResult
    static func spárovat(host: String, accountIdBase64: String, pin: UInt32,
                          dokonceno: @escaping (Vysledek) -> Void) -> Ps5ParovaniUkol? {
        guard let accountId = Data(base64Encoded: accountIdBase64), accountId.count == 8 else {
            dokonceno(.selhani("account", "ACCOUNT")); return nil
        }
        Zaznam.pis("PAIR|start \(host)")
        let ukol = Ps5ParovaniUkol(host: host)
        ukol.dokonceno = dokonceno
        ukol.parovani = RpParovaniIos(ip: host, accountId: accountId, pin: Int32(bitPattern: pin), sit: ukol.sit, posluchac: ukol)
        ukol.sit.fronta.async {
            ukol.parovani?.start()
            ukol.sit.spustitCas()
        }
        return ukol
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
