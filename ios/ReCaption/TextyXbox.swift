// Texty Xboxu, které má zatím jen iPhone (díl 8) – ve všech 11 jazycích aplikace; ostatní texty Xboxu (xb_…, c_…)
// jsou společné s Androidem (core/I18nXbox.kt, I18nHi.kt) a bere je Texty.t ze Jadra. Bez tykání.

enum TextyXbox {
    static let tabulky: [String: [String: String]] = [
        "cs": ["xbi_btn": "Přihlásit Xbox", "xbi_off": "%@ · vypnutý", "xbi_none": "Xbox · nepřihlášeno"],
        "sk": ["xbi_btn": "Prihlásiť Xbox", "xbi_off": "%@ · vypnutý", "xbi_none": "Xbox · neprihlásené"],
        "en": ["xbi_btn": "Sign in to Xbox", "xbi_off": "%@ · off", "xbi_none": "Xbox · not signed in"],
        "pl": ["xbi_btn": "Zalogować Xbox", "xbi_off": "%@ · wyłączony", "xbi_none": "Xbox · niezalogowano"],
        "de": ["xbi_btn": "Bei Xbox anmelden", "xbi_off": "%@ · aus", "xbi_none": "Xbox · nicht angemeldet"],
        "hu": ["xbi_btn": "Xbox bejelentkezés", "xbi_off": "%@ · kikapcsolva", "xbi_none": "Xbox · nincs bejelentkezve"],
        "uk": ["xbi_btn": "Вхід до Xbox", "xbi_off": "%@ · вимкнено", "xbi_none": "Xbox · вхід не виконано"],
        "es": ["xbi_btn": "Iniciar sesión en Xbox", "xbi_off": "%@ · apagada", "xbi_none": "Xbox · sin iniciar sesión"],
        "fr": ["xbi_btn": "Se connecter à Xbox", "xbi_off": "%@ · éteinte", "xbi_none": "Xbox · non connecté"],
        "it": ["xbi_btn": "Accedere a Xbox", "xbi_off": "%@ · spenta", "xbi_none": "Xbox · accesso non effettuato"],
        "hi": ["xbi_btn": "Xbox साइन-इन", "xbi_off": "%@ · बंद", "xbi_none": "Xbox · साइन इन नहीं"],
    ]
}
