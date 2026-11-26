// Vzhled pruhu zvlášť pro každou TV LG / Samsung (jako TvProfile + core/TvProfiles.kt na Androidu): nic se nevybírá –
// aktivní je TV, která se naposledy ohlásila (platforma + model). Při přechodu na jinou TV se dosavadní hodnoty uloží
// k té předchozí a načtou se hodnoty nové; TV, která ještě nic uloženého nemá, začne s kopií posledního nastavení.
// Hodnoty aktivní TV zůstávají v běžných klíčích (VzhledNastaveni čte je jako dřív), ostatní v UserDefaults „tv_profily“.
// TV bez modelu v ohlášení se nerozliší (vše společné, jako TvProfiles.id).

import Foundation

enum ProfilTv {
    /// Klíče vzhledu pruhu v TV (VzhledNastaveni) – jako TvProfiles.KEYS na Androidu, jen ty, které iPhone má.
    static let klice = ["tv_pruhlednost", "tv_velikost", "tv_poloha", "tv_original", "tv_okraj", "tv_jmena",
                        "tv_velikostOrig", "tv_barvaPisma", "cover_all"]
    private static let klicProfily = "tv_profily"
    private static let klicAktivni = "tv_profil_aktivni"
    private static let d = UserDefaults.standard

    /// „webos:OLED55B7“ – bez platformy nebo modelu nil (TvProfiles.id).
    static func id(_ o: TvZpravy.Ohlaseni) -> String? {
        guard let p = o.platforma, !p.isEmpty else { return nil }
        let model = o.televize.split(whereSeparator: { $0.isWhitespace }).joined(separator: " ")
        guard !model.isEmpty else { return nil }
        return p + ":" + String(model.prefix(60))
    }

    /// Název aktivní TV pro řádek v Titulkách („LG OLED55B7“), nil = zatím žádná.
    static var aktivniNazev: String? {
        guard let id = d.string(forKey: klicAktivni) else { return nil }
        let p = id.split(separator: ":", maxSplits: 1).map(String.init)
        let znacka = p.first == "webos" ? "LG" : p.first == "tizen" ? "Samsung" : p.first == "recaption" ? "Android TV" : (p.first ?? "")
        return p.count > 1 && !p[1].isEmpty ? znacka + " " + p[1] : znacka
    }

    /// Ohlásila se TV – true = přepnulo se na jinou a TV má dostat nové `nastaveni` (TvProfiles.decide).
    @discardableResult
    static func ohlaseni(_ o: TvZpravy.Ohlaseni) -> Bool {
        guard let dalsi = id(o) else { return false }
        let aktivni = d.string(forKey: klicAktivni)
        guard dalsi != aktivni else { return false }
        var profily = d.dictionary(forKey: klicProfily) ?? [:]
        if let aktivni { profily[aktivni] = soucasne() }
        if let ulozene = profily[dalsi] as? [String: Any] {
            for k in klice {
                if let v = ulozene[k] { d.set(v, forKey: k) } else { d.removeObject(forKey: k) }
            }
        }
        // bez uloženého profilu = kopie dosavadního nastavení (běžné klíče se nemění)
        d.set(profily, forKey: klicProfily)
        d.set(dalsi, forKey: klicAktivni)
        Zaznam.pis("TV|profil " + dalsi)
        return aktivni != nil
    }

    private static func soucasne() -> [String: Any] {
        var p: [String: Any] = [:]
        for k in klice { if let v = d.object(forKey: k) { p[k] = v } }
        return p
    }
}
