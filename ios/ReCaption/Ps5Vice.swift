// Víc spárovaných PlayStationů (jako core/Ps5Hosts.kt na Androidu, od 0.97.67): aktivní PS5 zůstává ve starém uložení
// (Ps5Ulozeni – spojení ho čte jako dřív), seznam všech spárovaných je navíc v Keychain pod „seznam“ (klíče PS5 jsou
// citlivé). Kdo seznam ještě nemá, má v něm jen aktivní. Stejná konzole = stejné host-id z hledání v síti, bez něj stejná
// adresa (iPhone MAC konzole nezná). Nejvýš 6, poslední použitá nahoře. Texty mp_… ze společných textů (všechny jazyky).

import SwiftUI
import Security
import Jadro

struct Ps5Ulozena: Codable, Equatable {
    var host: Ps5Host
    var id: String

    static func == (a: Ps5Ulozena, b: Ps5Ulozena) -> Bool { Ps5Seznam.stejna(a, b) }
}

enum Ps5Seznam {
    static let max = 6
    private static let sluzba = "cz.recaption.ps5"
    private static let ucet = "seznam"

    static func stejna(_ a: Ps5Ulozena, _ b: Ps5Ulozena) -> Bool {
        if !a.id.isEmpty, !b.id.isEmpty { return a.id == b.id }
        return a.host.ip == b.host.ip
    }

    /// Aktivní PS5 ze starého uložení.
    static var aktivni: Ps5Ulozena? {
        Ps5Ulozeni.nacti().map { Ps5Ulozena(host: $0, id: Ps5Ulozeni.hostId) }
    }

    /// Uložený seznam doplněný o aktivní (Ps5Hosts.withActive), aktivní první.
    static func vse() -> [Ps5Ulozena] {
        var s = nactiSeznam()
        if let a = aktivni {
            s.removeAll { stejna($0, a) }
            s.insert(a, at: 0)
        }
        return Array(s.prefix(max))
    }

    /// Nové spárování / nová adresa – nahoru (Ps5Hosts.upsert).
    static func pridat(_ host: Ps5Host, id: String) {
        let h = Ps5Ulozena(host: host, id: id)
        var s = vse()
        s.removeAll { stejna($0, h) }
        s.insert(h, at: 0)
        ulozSeznam(Array(s.prefix(max)))
    }

    static func odebrat(_ h: Ps5Ulozena) {
        ulozSeznam(nactiSeznam().filter { !stejna($0, h) })
    }

    // MARK: Keychain

    private static func nactiSeznam() -> [Ps5Ulozena] {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: sluzba,
                                     kSecAttrAccount as String: ucet, kSecReturnData as String: true,
                                     kSecMatchLimit as String: kSecMatchLimitOne]
        var vysledek: AnyObject?
        guard SecItemCopyMatching(dotaz as CFDictionary, &vysledek) == errSecSuccess, let data = vysledek as? Data else { return [] }
        return (try? JSONDecoder().decode([Ps5Ulozena].self, from: data)) ?? []
    }

    private static func ulozSeznam(_ s: [Ps5Ulozena]) {
        let dotaz: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: sluzba,
                                     kSecAttrAccount as String: ucet]
        SecItemDelete(dotaz as CFDictionary)
        guard !s.isEmpty, let data = try? JSONEncoder().encode(s) else { return }
        var pridat = dotaz
        pridat[kSecValueData as String] = data
        SecItemAdd(pridat as CFDictionary, nil)
    }
}

extension Ps5Model {
    /// Přepnout aktivní PS5 (řádek Aktivní PS5); běží-li spojení, spojí se znovu s novou (jako switchPs5 na Androidu).
    func prepnoutPs5(_ h: Ps5Ulozena) {
        guard let a = Ps5Seznam.aktivni, !Ps5Seznam.stejna(a, h) else { return }
        let bezelo = spojeniStav != nil
        if bezelo { odpojit(kdo: "přepnutí PS5") }
        Ps5Seznam.pridat(a.host, id: a.id)        // ať dosavadní nezmizí ze seznamu
        Ps5Ulozeni.uloz(h.host)
        Ps5Ulozeni.hostId = h.id
        Ps5Seznam.pridat(h.host, id: h.id)
        host = h.host
        Zaznam.pis("PS5|aktivní " + (h.host.nazev.isEmpty ? h.host.ip : h.host.nazev))
        if bezelo { pripojit() }
    }

    /// Zrušit spárování jen aktivní PS5; aktivní je pak další ze seznamu (Prefs.forgetPs5Host).
    func zapomenoutAktivniPs5() {
        let vse = Ps5Seznam.vse()
        guard let a = vse.first else { zapomenoutPs5(); return }
        if spojeniStav != nil { odpojit(kdo: "zapomenutí PS5") }
        Ps5Seznam.odebrat(a)
        if let dalsi = vse.dropFirst().first {
            Ps5Ulozeni.uloz(dalsi.host)
            Ps5Ulozeni.hostId = dalsi.id
            host = dalsi.host
        } else {
            zapomenoutPs5()
        }
    }
}

/// Řádky pod spárovanou PS5: Aktivní PS5 (jen s víc konzolemi) a Spárovat další PS5.
struct Ps5ViceSekce: View {
    @ObservedObject var model: Ps5Model

    private func t(_ k: String) -> String { ReCaptionJadro.shared.text(lang: Texty.jazyk, key: k) }

    var body: some View {
        let vse = Ps5Seznam.vse()
        if vse.count > 1, let aktivni = vse.first {
            Picker(t("mp_active"), selection: Binding(
                get: { aktivni.host.ip + "|" + aktivni.id },
                set: { klic in if let h = vse.first(where: { $0.host.ip + "|" + $0.id == klic }) { model.prepnoutPs5(h) } }
            )) {
                ForEach(vse, id: \.host.ip) { h in
                    Text((h.host.nazev.isEmpty ? "PS5" : h.host.nazev) + " · " + h.host.ip).tag(h.host.ip + "|" + h.id)
                }
            }
            .pickerStyle(.navigationLink)
        }
        Button(t("mp_pair_more")) {
            model.adresa = ""; model.kod = ""; model.nalezenePs5 = []; model.hledaniHotovo = false
            model.parovatDalsi = true
        }
    }

    /// „spárováno“ u nalezené PS5, která už v seznamu je.
    static func znama(ip: String, id: String) -> Bool {
        Ps5Seznam.vse().contains { (!id.isEmpty && $0.id == id) || $0.host.ip == ip }
    }
}
