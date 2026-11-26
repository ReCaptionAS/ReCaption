// Texty nahrání ReCaption TV do Android TV z iPhonu (AtvNahrani.swift), které má zatím jen iPhone – ve všech 11 jazycích
// aplikace. Ostatní (at_…, lg_…, dev_tv_…) jsou společné s Androidem (core/I18nAtv.kt, I18nLg.kt, I18nUi.kt přes Jadro).
// Bez tykání (zásady vzhledu).

import Foundation

enum TextyAtv {
    static let tabulky: [String: [String: String]] = [
        "cs": [
            "atvi_rezim": "ReCaption v TV",
            "atvi_zkusebni": "Zkušební verze ReCaption TV",
            "atvi_klic": "Klíč pro ladění v iPhonu nejde vytvořit · zkusit znovu",
        ],
        "sk": [
            "atvi_rezim": "ReCaption v TV",
            "atvi_zkusebni": "Skúšobná verzia ReCaption TV",
            "atvi_klic": "Kľúč na ladenie v iPhone sa nedá vytvoriť · skúsiť znova",
        ],
        "en": [
            "atvi_rezim": "ReCaption on the TV",
            "atvi_zkusebni": "ReCaption TV test version",
            "atvi_klic": "Could not create the debugging key on the iPhone · try again",
        ],
        "pl": [
            "atvi_rezim": "ReCaption w TV",
            "atvi_zkusebni": "Wersja testowa ReCaption TV",
            "atvi_klic": "Nie można utworzyć klucza debugowania w iPhonie · spróbować ponownie",
        ],
        "de": [
            "atvi_rezim": "ReCaption auf dem TV",
            "atvi_zkusebni": "Testversion von ReCaption TV",
            "atvi_klic": "Debugging-Schlüssel auf dem iPhone lässt sich nicht erstellen · erneut versuchen",
        ],
        "hu": [
            "atvi_rezim": "ReCaption a tévén",
            "atvi_zkusebni": "A ReCaption TV tesztverziója",
            "atvi_klic": "Az iPhone-on nem hozható létre a hibakeresési kulcs · újrapróbálni",
        ],
        "uk": [
            "atvi_rezim": "ReCaption на TV",
            "atvi_zkusebni": "Тестова версія ReCaption TV",
            "atvi_klic": "Не вдається створити ключ налагодження на iPhone · спробувати ще раз",
        ],
        "es": [
            "atvi_rezim": "ReCaption en la TV",
            "atvi_zkusebni": "Versión de prueba de ReCaption TV",
            "atvi_klic": "No se puede crear la clave de depuración en el iPhone · volver a intentarlo",
        ],
        "fr": [
            "atvi_rezim": "ReCaption sur la TV",
            "atvi_zkusebni": "Version de test de ReCaption TV",
            "atvi_klic": "Impossible de créer la clé de débogage sur l’iPhone · réessayer",
        ],
        "it": [
            "atvi_rezim": "ReCaption sulla TV",
            "atvi_zkusebni": "Versione di prova di ReCaption TV",
            "atvi_klic": "Impossibile creare la chiave di debug sull’iPhone · riprovare",
        ],
        "hi": [
            "atvi_rezim": "TV पर ReCaption",
            "atvi_zkusebni": "ReCaption TV का टेस्ट वर्ज़न",
            "atvi_klic": "iPhone पर डीबगिंग कुंजी नहीं बन सकी · फिर से कोशिश करें",
        ],
    ]

    /// Text v jazyce aplikace; klíč, který tady není, se bere ze společných textů (Texty.t).
    static func t(_ klic: String) -> String {
        if let s = tabulky[Texty.jazyk]?[klic] ?? (tabulky["cs"]?[klic] != nil ? tabulky["en"]?[klic] : nil) { return s }
        return Texty.t(klic)
    }
}
