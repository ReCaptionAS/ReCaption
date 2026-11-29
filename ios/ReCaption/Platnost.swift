// Do kdy aplikace nahraná zdarma (Sideloadly / SideStore s běžným Apple ID) poběží: iOS ji po 7 dnech nespustí.
// Datum je v podpisu, který do aplikace při nahrání vloží Sideloadly (embedded.mobileprovision – podepsaný plist,
// pole ExpirationDate). Nepodepsané sestavení (simulátor, zkouška) soubor nemá → nic se neukazuje.

import Foundation

enum Platnost {
    /// Konec platnosti podpisu; nil = nevíme (soubor chybí nebo nejde přečíst).
    static let konec: Date? = {
        // z TestFlightu / App Storu se 7 dní netýká (Obchod.swift)
        guard !Obchod.zObchodu else { return nil }
        guard let url = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision"),
              let data = try? Data(contentsOf: url),
              let zacatek = data.range(of: Data("<?xml".utf8)),
              let konecPlistu = data.range(of: Data("</plist>".utf8), in: zacatek.lowerBound..<data.endIndex) else { return nil }
        let plist = data.subdata(in: zacatek.lowerBound..<konecPlistu.upperBound)
        guard let obj = try? PropertyListSerialization.propertyList(from: plist, format: nil) as? [String: Any] else { return nil }
        return obj["ExpirationDate"] as? Date
    }()

    /// Celé dny do konce platnosti (0 = dnes končí, záporné = už neplatí).
    static func zbyvaDni(od ted: Date = Date()) -> Int? {
        guard let konec else { return nil }
        let k = Calendar.current
        return k.dateComponents([.day], from: k.startOfDay(for: ted), to: k.startOfDay(for: konec)).day
    }

    /// Datum krátce („2. 12.“ / „Dec 2“) v jazyce aplikace.
    static func datum() -> String? {
        guard let konec else { return nil }
        let f = DateFormatter()
        f.locale = Locale(identifier: Texty.jazyk)
        f.setLocalizedDateFormatFromTemplate("dMMM")
        return f.string(from: konec)
    }
}
