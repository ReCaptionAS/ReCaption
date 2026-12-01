// Zprávy mezi iPhonem a aplikací ReCaption v TV LG / Samsung.
// Stejný tvar jako na Androidu (app/src/main/java/cz/recaption/core/TvSender.kt) – aplikace v TV
// nepozná, jestli jí věty posílá Android, nebo iPhone. Bez UIKitu a sítě, ať jde vyzkoušet v testech.

import Foundation

enum TvZpravy {
    /// Port, na kterém aplikace v TV hledá čtečku (`PORT` v app.js, `TvSender.PORT`).
    static let port: UInt16 = 8787

    /// První zpráva po připojení – podle ní TV pozná ReCaption.
    static let vitej = "{\"typ\":\"vitej\"}"

    /// Titulek do pruhu (`{"typ":"ukaz","id":1,"text":"…"}`); [vzhled] = hotový objekt JSON (VzhledNastaveni.vzhled),
    /// nepovinný jako na Androidu – starší TV ho přeskočí.
    /// [casti] = řádky pruhu s barvami jmen (BarvyJmen.casti), také nepovinné – pořadí polí jako TvSender na Androidu.
    static func ukaz(id: Int, text: String, casti: String? = nil, vzhled: String? = nil) -> String {
        var z = "{\"typ\":\"ukaz\",\"id\":\(id),\"text\":\(json(text))"
        if let casti { z += ",\"casti\":" + casti }
        if let vzhled { z += ",\"vzhled\":" + vzhled }
        return z + "}"
    }

    /// Schování pruhu.
    static func skryj(id: Int) -> String {
        "{\"typ\":\"skryj\",\"id\":\(id)}"
    }

    /// Text jako řetězec JSON (stejné escapování jako `RemoteSetup.json` na Androidu).
    static func json(_ s: String) -> String {
        var out = "\""
        for ch in s.unicodeScalars {
            switch ch {
            case "\"": out += "\\\""
            case "\\": out += "\\\\"
            case "\n": out += "\\n"
            case "\r": out += "\\r"
            case "\t": out += "\\t"
            default:
                if ch.value < 0x20 { out += String(format: "\\u%04x", ch.value) } else { out.unicodeScalars.append(ch) }
            }
        }
        return out + "\""
    }

    /// Ohlášení aplikace z TV (`{"typ":"pripojeno","televize":"…","platforma":"webos","verze":"1.5.38"}`).
    struct Ohlaseni: Equatable {
        var televize: String
        var platforma: String?
        var verze: String?

        /// „LG OLED55B7“ / „Samsung …“ – krátký název do stavového řádku.
        var nazev: String {
            let t = televize.trimmingCharacters(in: .whitespaces)
            if !t.isEmpty { return t }
            switch platforma {
            case "webos": return "TV LG"
            case "tizen": return "TV Samsung"
            case "recaption": return "Android TV"   // ReCaption TV v režimu Jen zobrazovat (core/DisplayClient.kt)
            default: return "TV"
            }
        }
    }

    /// Přečte zprávu od TV; jen `pripojeno` je zajímavé, ostatní (`hotovo`, `zaznam`, `zmen`) zatím nil.
    static func ohlaseni(_ text: String) -> Ohlaseni? {
        guard text.count <= 16 * 1024,
              let data = text.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              obj["typ"] as? String == "pripojeno" else { return nil }
        let tv = (obj["televize"] as? String) ?? ""
        return Ohlaseni(televize: String(tv.prefix(60)),
                        platforma: obj["platforma"] as? String,
                        verze: obj["verze"] as? String)
    }

    /// Zkouška TV (aplikace v TV 1.6.18): `{"typ":"schopnosti","poslat":true,"udaje":{…}}` → řádek `TVSCHOP|klíč=hodnota|…`
    /// do záznamu (stejné klíče a čištění jako `core/TvSchop.kt` na Androidu). Jiná zpráva = nil. iPhone výsledek sám
    /// neodesílá ani nevrací kód – TV po 15 s bez odpovědi pošle hlášení sama.
    static let schopnostiKlice = ["zdroj", "platforma", "tv", "system", "aplikace", "chromium", "jader", "pamet", "wasm", "simd", "vlakna",
        "vd264", "vd265", "mse264", "mse265", "js", "sluzba", "node", "arch", "jaderSluzba", "pametSluzba", "wasmSluzba",
        "udp", "dek", "dekMs", "ocr", "ocrNacteniMs", "ocrMs", "ocrShoda", "stazeniKB", "stazeniMs", "ms", "konec"]

    static func schopnosti(_ text: String) -> String? {
        guard text.count <= 16 * 1024, text.contains("\"schopnosti\""),
              let data = text.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              obj["typ"] as? String == "schopnosti",
              let u = obj["udaje"] as? [String: Any] else { return nil }
        let casti: [String] = schopnostiKlice.compactMap { k in
            guard let v = u[k] else { return nil }
            var s: String
            if let n = v as? NSNumber {
                s = CFGetTypeID(n) == CFBooleanGetTypeID() ? (n.boolValue ? "ano" : "ne")
                    : (n.doubleValue == n.doubleValue.rounded() && abs(n.doubleValue) < 1e15 ? String(n.int64Value) : n.stringValue)
            } else if let t = v as? String { s = t } else { return nil }
            if k != "aplikace" {   // verze aplikace („1.4.3.6“) vypadá jako adresa
                s = s.replacingOccurrences(of: #"\b\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}\b"#, with: "•••", options: .regularExpression)
            }
            s = String(s.unicodeScalars.map { c in
                CharacterSet.letters.contains(c) || CharacterSet.decimalDigits.contains(c) || " ._()/+:,?–-•".unicodeScalars.contains(c) ? Character(c) : " "
            })
            s = s.split(separator: " ").joined(separator: " ")
            s = String(s.prefix(k == "tv" || k == "system" ? 60 : 40)).trimmingCharacters(in: .whitespaces)
            return s.isEmpty ? nil : "\(k)=\(s)"
        }
        return casti.isEmpty ? nil : "TVSCHOP|" + casti.joined(separator: "|")
    }

    /// Titulky patří jen do domácí sítě (jako `PhoneLogin.isHomeAddress` + loopback na Androidu).
    static func jeDomaci(_ adresa: String) -> Bool {
        var a = adresa
        if let i = a.firstIndex(of: "%") { a = String(a[..<i]) }          // fe80::1%en0
        if a.lowercased().hasPrefix("::ffff:") { a = String(a.dropFirst(7)) }
        let p = a.split(separator: ".", omittingEmptySubsequences: false)
        if p.count == 4 {
            let n = p.compactMap { $0.count <= 3 && $0.allSatisfy(\.isNumber) ? Int($0) : nil }
            guard n.count == 4, n.allSatisfy({ $0 <= 255 }) else { return false }
            return n[0] == 10 || n[0] == 127 || (n[0] == 172 && (16...31).contains(n[1])) ||
                (n[0] == 192 && n[1] == 168) || (n[0] == 169 && n[1] == 254)
        }
        let l = a.lowercased()
        return l == "::1" || l.hasPrefix("fe80:") || l.hasPrefix("fc") || l.hasPrefix("fd")
    }
}
