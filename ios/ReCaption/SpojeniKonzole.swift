// Společné rozhraní zdroje obrazu (jako ConsoleLink na Androidu): PlayStation (Ps5Connection) a Xbox (XboxSpojeni).
// Ps5Model (Ps5Screen.swift) drží jedno z nich a obsluhuje titulky, úkol, menu… stejně pro obě konzole.

import Foundation
import CoreGraphics
import Jadro

@MainActor
protocol SpojeniKonzole: AnyObject {
    var onTitulek: ((String) -> Void)? { get set }
    var onUkol: ((String, SlozenyTitulek, UkolHry) -> Void)? { get set }
    var onTip: ((String, TipyHry) -> Void)? { get set }
    var onMenu: ((Int, MenuHry) -> Void)? { get set }
    var onTelefon: ((Int, TelefonHry) -> Void)? { get set }
    var onUpozorneni: ((Int, UpozorneniHry) -> Void)? { get set }
    var onRoh: ((Int, RohHry) -> Void)? { get set }
    var snimku: Int { get }
    var dekodovanychSnimku: Int { get }
    var poslednaVelikost: CGSize { get }
    func zadatKod(_ pin: String)
    func odpojit()
}

extension Ps5Connection: SpojeniKonzole {}

/// Vybraná konzole (jako Prefs.console na Androidu: „ps“ / „xbox“, výchozí PlayStation).
enum Konzole {
    static let klic = "konzole"
    static var jeXbox: Bool { UserDefaults.standard.string(forKey: klic) == "xbox" }
}

extension Ps5Model {
    /// Je s čím se spojit: spárovaná PS5, nebo přihlášený účet Microsoft s vybraným Xboxem.
    var konzolePripravena: Bool { Konzole.jeXbox ? XboxUcet.pripraveno : host != nil }

    /// Jméno konzole pro řádek na Domů (nil = nespárováno / nepřihlášeno).
    var jmenoKonzole: String? {
        if Konzole.jeXbox { return XboxUcet.pripraveno ? XboxUcet.jmenoKonzole : nil }
        return host.map { $0.nazev.isEmpty ? "PS5" : $0.nazev }
    }
}
