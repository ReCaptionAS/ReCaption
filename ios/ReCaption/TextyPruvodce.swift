// Texty průvodce prvním spuštěním, které nejsou ve společné šabloně (core/Pruvodce.kt) ani v textech Androidu –
// jen ovládací prvky iPhonu. Všech 11 jazyků aplikace, chybějící jazyk anglicky, pak Texty.t. Bez tykání.

import Foundation

enum TextyPruvodce {
    private static let tabulky: [String: [String: String]] = [
        "cs": ["pr_tv_otazka": "Jaká TV?", "pr_deepl_ano": "DeepL · klíč uložen", "pr_deepl_ne": "DeepL · bez klíče"],
        "sk": ["pr_tv_otazka": "Aká TV?", "pr_deepl_ano": "DeepL · kľúč uložený", "pr_deepl_ne": "DeepL · bez kľúča"],
        "en": ["pr_tv_otazka": "Which TV?", "pr_deepl_ano": "DeepL · key saved", "pr_deepl_ne": "DeepL · no key"],
        "pl": ["pr_tv_otazka": "Jaki telewizor?", "pr_deepl_ano": "DeepL · klucz zapisany", "pr_deepl_ne": "DeepL · bez klucza"],
        "de": ["pr_tv_otazka": "Welcher Fernseher?", "pr_deepl_ano": "DeepL · Schlüssel gespeichert", "pr_deepl_ne": "DeepL · ohne Schlüssel"],
        "hu": ["pr_tv_otazka": "Milyen TV?", "pr_deepl_ano": "DeepL · kulcs elmentve", "pr_deepl_ne": "DeepL · kulcs nélkül"],
        "uk": ["pr_tv_otazka": "Який телевізор?", "pr_deepl_ano": "DeepL · ключ збережено", "pr_deepl_ne": "DeepL · без ключа"],
        "es": ["pr_tv_otazka": "¿Qué televisor?", "pr_deepl_ano": "DeepL · clave guardada", "pr_deepl_ne": "DeepL · sin clave"],
        "fr": ["pr_tv_otazka": "Quel téléviseur ?", "pr_deepl_ano": "DeepL · clé enregistrée", "pr_deepl_ne": "DeepL · sans clé"],
        "it": ["pr_tv_otazka": "Quale TV?", "pr_deepl_ano": "DeepL · chiave salvata", "pr_deepl_ne": "DeepL · senza chiave"],
        "hi": ["pr_tv_otazka": "कौन-सा TV?", "pr_deepl_ano": "DeepL · कुंजी सहेजी गई", "pr_deepl_ne": "DeepL · बिना कुंजी"],
    ]

    static func t(_ klic: String) -> String {
        tabulky[Texty.jazyk]?[klic] ?? tabulky["en"]?[klic] ?? Texty.t(klic)
    }
}
