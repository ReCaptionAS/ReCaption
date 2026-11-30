// Vzhled pruhu v TV LG / Samsung (díl 5): hodnoty v UserDefaults (klíče „tv_…“), zprávy pro TV skládá společná
// logika (VzhledTv v Jadro.kt = TvSettings + TvLook jako na Androidu). TV dostane `nastaveni` po připojení a po
// každé změně (z Titulků v iPhonu i z nabídky OK v TV) a u každého titulku pole `vzhled`.

import Foundation
import Jadro

enum VzhledNastaveni {
    /// Oznámení po změně z Titulků v iPhonu – Model pošle TV nové `nastaveni`.
    static let zmeneno = Notification.Name("cz.recaption.vzhledTv")

    private static let d = UserDefaults.standard
    private static func cislo(_ k: String, _ vychozi: Int) -> Int { d.object(forKey: "tv_" + k) as? Int ?? vychozi }
    private static func ano(_ k: String, _ vychozi: Bool) -> Bool { d.object(forKey: "tv_" + k) as? Bool ?? vychozi }

    static var pruhlednost: Int {
        get { cislo("pruhlednost", Int(VzhledTv.shared.PRUHLEDNOST)) }
        set { d.set(newValue, forKey: "tv_pruhlednost") }
    }
    static var velikost: Int {
        get { cislo("velikost", Int(VzhledTv.shared.VELIKOST)) }
        set { d.set(newValue, forKey: "tv_velikost") }
    }
    static var poloha: String {
        get { d.string(forKey: "tv_poloha") ?? VzhledTv.shared.POLOHA }
        set { d.set(newValue, forKey: "tv_poloha") }
    }
    static var original: Bool {
        get { ano("original", false) }
        set { d.set(newValue, forKey: "tv_original") }
    }
    static var okraj: Int {
        get { cislo("okraj", Int(VzhledTv.shared.OKRAJ)) }
        set { d.set(newValue, forKey: "tv_okraj") }
    }
    /// Barevná jména: od 30. 11. 2026 vždy zapnutá jako na Androidu (přání majitele); uložená hodnota se nečte.
    static var jmena: Bool {
        get { true }
        set { d.set(newValue, forKey: "tv_jmena") }
    }
    static var velikostOrig: Int {
        get { cislo("velikostOrig", 0) }
        set { d.set(newValue, forKey: "tv_velikostOrig") }
    }
    static var barvaPisma: Int {
        get { cislo("barvaPisma", 0) }
        set { d.set(newValue, forKey: "tv_barvaPisma") }
    }

    /// Zpráva `nastaveni` pro TV.
    static func zprava() -> String {
        VzhledTv.shared.nastaveni(pruhlednost: Int32(pruhlednost), velikost: Int32(velikost), poloha: poloha,
                                  original: original, okraj: Int32(okraj), jmena: jmena,
                                  velikostOrig: Int32(velikostOrig), barva: Int32(barvaPisma))
    }

    /// Pole `vzhled` k titulku; [original] = anglický text (pošle se jen se zapnutým originálem).
    static func vzhled(original text: String?) -> String {
        VzhledTv.shared.vzhledKryt(pruhlednost: Int32(pruhlednost), velikost: Int32(velikost), poloha: poloha,
                                   okraj: Int32(okraj), barva: Int32(barvaPisma), velikostOrig: Int32(velikostOrig),
                                   titulek: PolohaTitulku.posledni, original: original ? text : nil,
                                   zakrytVse: zakrytVse, nyni: Int64(ProcessInfo.processInfo.systemUptime * 1000))
    }

    /// „Zakrýt celou oblast titulků“ (jen u polohy přes titulky, výchozí vypnuto – klíč cover_all jako na Androidu).
    static var zakrytVse: Bool {
        get { UserDefaults.standard.bool(forKey: "cover_all") }
        set { UserDefaults.standard.set(newValue, forKey: "cover_all") }
    }

    /// Žádost TV o změnu (nabídka OK při hře) → uložit; true = něco se změnilo a TV má dostat nové `nastaveni`.
    static func zTv(_ text: String) -> Bool {
        guard text.contains("\"zmen\""), let z = VzhledTv.shared.zmena(text: text) else { return false }
        let n = Int(z.cislo)
        switch z.klic {
        case "pruhlednost": pruhlednost = n
        case "velikost": velikost = n
        case "poloha": poloha = z.text
        case "original": original = n == 1
        case "okraj": okraj = n
        case "jmena": jmena = n == 1
        case "velikostOrig": velikostOrig = n
        case "barvaPisma": barvaPisma = n
        default: return false
        }
        return true
    }
}

/// Kde byl na obrazovce poslední anglický titulek (z TitulkyCteni) – pro polohu „přes titulky“ / „těsně nad“ v TV.
enum PolohaTitulku {
    private static let zamek = NSLock()
    private static var hodnota: SlozenyTitulek?

    static var posledni: SlozenyTitulek? {
        get { zamek.lock(); defer { zamek.unlock() }; return hodnota }
        set { zamek.lock(); hodnota = newValue; zamek.unlock() }
    }
}
