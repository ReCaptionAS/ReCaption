// Seznam her (díl 5, začátek – viz ios/CTI-ME.md). Stejný postup jako core/GameListFetch.kt na Androidu
// (GameListUpdate.kt): GET hlaseni.json → adresa serveru → GET /v1/hry/verze → novější než uložená →
// GET /v1/hry/profily → core/GameListJson.parse. Síťová volání jsou tady (synchronní, přes semafor – GameListFetch
// volá [get] blokujícně, max 2×), business logika je sdílená přes core/GameListFetch.kt a core/GameProfiles.kt
// (bridge GameListBridge v jadro/src/most/Jadro.kt). Data her samotná (jména, menu…) jsou soukromá – sem jde
// jen JSON ze serveru, nikdy se nezapisují do repozitáře.

import Foundation
import Jadro

enum GameList {
    private static var soubor: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("hry-profily.json")
    }

    private static var appVerze: Int32 {
        Int32(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "") ?? 1
    }

    /// Načte uložený seznam z minula – volat jednou při spuštění aplikace, žádná síť.
    static func nactiUlozeny() {
        guard let text = try? String(contentsOf: soubor, encoding: .utf8) else { return }
        GameListBridge.shared.nactiUlozeny(text: text, appVerze: appVerze)
    }

    /// Stáhne nový seznam, je-li novější. Volá se mimo hlavní vlákno (blokuje na síti, nejvýš dva krátké GETy).
    @discardableResult
    static func stahnoutSynchronne() -> String {
        let vysledek = GameListBridge.shared.stahnout(aktualniVerze: GameListBridge.shared.verze(), appVerze: appVerze, get: get)
        if let text = vysledek.text {
            try? text.write(to: soubor, atomically: true, encoding: .utf8)
        }
        return vysledek.detail
    }

    /// Jako při spuštění aplikace (uložený seznam) a pak jednou stažení na pozadí.
    static func spustit() {
        nactiUlozeny()
        DispatchQueue.global(qos: .utility).async { _ = stahnoutSynchronne() }
    }

    /// Hry v seznamu (bez univerzálního profilu), jako Titulky → Hra na Androidu.
    static var hry: [(id: String, nazev: String)] {
        GameListBridge.shared.games().map {
            let d = $0.split(separator: "|", maxSplits: 1).map(String.init)
            return (d.first ?? "", d.count > 1 ? d[1] : $0)
        }
    }

    /// core/GameListFetch.run volá [get] blokujícně – URLSession proto čeká na semaforu, ne na dokončení.
    /// [max] je zabalené KotlinInt (core/GameListFetch.kt bere `get` jako Kotlin funkční typ – primitiv v téhle
    /// pozici se do Swiftu nepřevede přímo na Int32 jako u obyčejného parametru, ale na boxovaný wrapper).
    private static func get(_ url: String, _ max: KotlinInt) -> String? {
        guard let adresa = URL(string: url) else { return nil }
        var req = URLRequest(url: adresa)
        req.timeoutInterval = 10
        req.cachePolicy = .reloadIgnoringLocalCacheData

        let maxBajtu = Int(truncating: max)
        var vysledek: String?
        let semafor = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: req) { data, odpoved, _ in
            defer { semafor.signal() }
            guard (odpoved as? HTTPURLResponse)?.statusCode == 200, let data,
                  data.count <= maxBajtu, let text = String(data: data, encoding: .utf8) else { return }
            vysledek = text
        }.resume()
        _ = semafor.wait(timeout: .now() + 12)
        return vysledek
    }
}
