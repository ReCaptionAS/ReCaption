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

    /// Jako při spuštění aplikace (uložený seznam) a pak jednou stažení na pozadí (i hotových překladů hry).
    static func spustit() {
        nactiUlozeny()
        DispatchQueue.global(qos: .utility).async {
            _ = stahnoutSynchronne()
            hotoveObnovit(hra: UserDefaults.standard.string(forKey: "hra_id") ?? "", cil: JazykTitulku.cil, stahnout: true)
        }
    }

    // ---- hotové překlady hry (core/ReadyLines, jako GameListUpdate na Androidu) ----
    // Soubor `hotove-<klíč>.txt` vedle `hry-profily.json`, klíč = hra-zdroj-cíl. Hra = vybraná, s univerzálním
    // profilem odhadnutá z titulků ([klicOdhadu]). Bez souboru na serveru vše jako dřív.

    /// Uložená odhadnutá hra (id) – i když hráč nabídku přepnout odmítl.
    static let klicOdhadu = "hra_odhad"
    private static let fronta = DispatchQueue(label: "cz.recaption.hotove")
    private static let zamek = NSLock()
    /// Klíč načtený do paměti (jen z [fronta]); "" = nic.
    private static var nactenyKlic: String?
    /// Klíč, pro který se už zkoušelo stažení v tomto spuštění (ať se při každém titulku nestahuje znovu).
    private static var stazenyKlic = ""
    /// Poslední hlídaná trojice z hlavního vlákna (levná kontrola při každém překladu).
    private static var hlidano = ""

    /// Hra pro hotové překlady: vybraná, jinak (univerzální profil) odhadnutá z titulků; "" = žádná.
    private static func hraHotovych(_ hra: String) -> String {
        let vybrana = GameListBridge.shared.hotoveKlic(hraId: hra, zdroj: "en", cil: "cs").isEmpty ? "" : hra
        return vybrana.isEmpty ? (UserDefaults.standard.string(forKey: klicOdhadu) ?? "") : vybrana
    }

    /// Volá překlad (DeeplClient): změnila-li se hra nebo jazyk, načte na pozadí jiný soubor (a případně stáhne).
    static func hotoveHlidat(hra: String, cil: String) {
        let h = hraHotovych(hra) + "|" + JazykTitulku.kod + "|" + cil
        zamek.lock(); defer { zamek.unlock() }
        guard h != hlidano else { return }
        hlidano = h
        hotoveObnovit(hra: hra, cil: cil, stahnout: true)
    }

    /// Načte uložený soubor hotových překladů pro hru a jazyky; [stahnout] = pak zkusit novější ze serveru.
    static func hotoveObnovit(hra: String, cil: String, stahnout: Bool) {
        let id = hraHotovych(hra), zdroj = JazykTitulku.kod
        fronta.async {
            let b = GameListBridge.shared
            let klic = b.hotoveKlic(hraId: id, zdroj: zdroj, cil: cil)
            if klic != nactenyKlic {
                let text = klic.isEmpty ? "" : ((try? String(contentsOf: souborHotovych(klic), encoding: .utf8)) ?? "")
                let ok = b.hotoveNacti(text: text, hraId: id, zdroj: zdroj, cil: cil)
                nactenyKlic = klic
                if ok { Zaznam.pis("PREKLAD|hotove nacteno \(klic)") }
            }
            guard stahnout, !klic.isEmpty, klic != stazenyKlic else { return }
            stazenyKlic = klic
            let v = b.hotoveStahnout(hraId: id, zdroj: zdroj, cil: cil, get: get)
            if let text = v.text {
                try? text.write(to: souborHotovych(klic), atomically: true, encoding: .utf8)
                Zaznam.pis("PREKLAD|hotove stazeno \(klic)")
            }
        }
    }

    /// Řádek do hlášení: kolik textů se vzalo z hotových překladů ("" = žádné načtené).
    static func hotoveZaznam(hra: String, cil: String) -> String {
        GameListBridge.shared.hotoveZaznam(hraId: hraHotovych(hra), zdroj: JazykTitulku.kod, cil: cil)
    }

    private static func souborHotovych(_ klic: String) -> URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("hotove-\(klic).txt")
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
