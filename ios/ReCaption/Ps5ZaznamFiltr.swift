// Co ze záznamu spojení s PS5 (spárování i spojení; dřív knihovna, od 29. 11. 2026 vlastní kód) smí do záznamu událostí a do hlášení (Poslat vývojáři,
// záznam v síti). Knihovna v podrobných řádcích ([V]) a při spárování / BANG vypisuje klíče (RegistKey, RP-Key,
// morning, klíče relace) a kód z PS5 – takové řádky se vynechají celé. Zbytek jde dál ještě přes Redact
// (HlaseniIos.ocistit) s klíči uložené PS5 mezi tajnými hodnotami (Ps5Ulozeni.tajne).
// Rozpoznání důvodu odmítnutí (ps5Odmitnuti) dál čte celý soubor – ten zůstává jen v zařízení.

import Foundation

enum Ps5ZaznamFiltr {
    /// Slova, kvůli kterým se řádek vynechá (malými písmeny).
    private static let slova = ["key", "morning", "secret", "nonce", "regist_key", "registkey", "rp-key", "rp_key", "rpkey",
                                "password", "token", "ecdh", "handshake", "credential"]

    /// Výrazy, kvůli kterým se řádek vynechá: slovo PIN, dlouhý šestnáctkový řetězec, výpis bajtů (hexdump),
    /// dlouhý base64 (aspoň s jednou číslicí, ať nepadají dlouhá slova) a osmimístné číslo (kód z PS5).
    private static let vzory: [NSRegularExpression] = [
        "(?i)\\bpin\\b",
        "[0-9A-Fa-f]{16,}",
        "(?:\\b[0-9A-Fa-f]{2}\\b[ :]){6,}",
        "(?=[A-Za-z0-9+/]*[0-9+])[A-Za-z0-9+/]{20,}={0,2}",
        "(?<![0-9])[0-9]{8}(?![0-9])",
    ].compactMap { try? NSRegularExpression(pattern: $0) }

    /// Smí řádek knihovny do záznamu / hlášení?
    static func bezpecny(_ radek: String) -> Bool {
        if radek.contains("[V]") { return false }
        let maly = radek.lowercased()
        if slova.contains(where: { maly.contains($0) }) { return false }
        let rozsah = NSRange(radek.startIndex..., in: radek)
        return !vzory.contains { $0.firstMatch(in: radek, range: rozsah) != nil }
    }

    /// Jen bezpečné řádky textu (oddělené \n), pořadí zůstává.
    static func bezpecne(_ text: String) -> String {
        text.split(separator: "\n", omittingEmptySubsequences: false).map(String.init).filter(bezpecny).joined(separator: "\n")
    }
}
