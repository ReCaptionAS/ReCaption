// Jazyk titulků ve hře („Překládat z“, jako Prefs.sourceLang na Androidu): uložená volba „jazyk_zdroje“, výchozí angličtina;
// stejný jako jazyk překladu = angličtina (SourceLang.effective v Jadro). Čte ho čtení (Vision), DeepL i offline překladač.

import Foundation
import Jadro

enum JazykTitulku {
    static let klic = "jazyk_zdroje"

    static var cil: String { UserDefaults.standard.string(forKey: "jazyk_prekladu") ?? Texty.vychoziPreklad }

    /// Kód skutečného jazyka titulků („en“, „de“…).
    static var kod: String {
        ReCaptionJadro.shared.zdrojEfektivni(zdrojKod: UserDefaults.standard.string(forKey: klic) ?? "en", cilKod: cil)
    }

    static var anglicky: Bool { ReCaptionJadro.shared.zdrojAnglicky(zdrojKod: kod) }

    /// Jazyk pro čtení Apple Vision (BCP 47).
    static var vision: String {
        let mapa = ["en": "en-US", "de": "de-DE", "fr": "fr-FR", "es": "es-ES", "it": "it-IT", "pt": "pt-BR", "nl": "nl-NL",
                    "pl": "pl-PL", "cs": "cs-CZ", "sk": "sk-SK", "hu": "hu-HU", "sv": "sv-SE", "da": "da-DK", "fi": "fi-FI",
                    "ro": "ro-RO", "tr": "tr-TR"]
        return mapa[kod] ?? "en-US"
    }
}
