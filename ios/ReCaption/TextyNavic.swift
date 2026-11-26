// Texty jen pro iPhone přidané kamerou / TV LG / hledáním PS5 (vlastní soubor, ať se souběžná sezení nekryjí ve velkém
// Texty.swift); Texty.t je bere před společnými texty z jádra. Všech 11 jazyků aplikace, bez tykání.

import Foundation

enum TextyNavic {
    static func najdi(_ jazyk: String, _ klic: String) -> String? {
        tabulky[jazyk]?[klic] ?? tabulky["en"]?[klic]
    }

    private static let tabulky: [String: [String: String]] = [
        "cs": [
            "sit_odepreno": "Místní síť pro ReCaption je vypnutá · Nastavení iPhonu → ReCaption → Místní síť",
            "sit_nastaveni": "Otevřít Nastavení",
            "ps5_rucne": "Adresu jde zadat ručně nebo načíst kamerou · na PS5 Nastavení → Síť → Stav připojení → Adresa IPv4",
        ],
        "sk": [
            "sit_odepreno": "Miestna sieť pre ReCaption je vypnutá · Nastavenia iPhonu → ReCaption → Miestna sieť",
            "sit_nastaveni": "Otvoriť Nastavenia",
            "ps5_rucne": "Adresu možno zadať ručne alebo načítať kamerou · na PS5 Nastavenia → Sieť → Stav pripojenia → Adresa IPv4",
        ],
        "en": [
            "sit_odepreno": "Local Network is off for ReCaption · iPhone Settings → ReCaption → Local Network",
            "sit_nastaveni": "Open Settings",
            "ps5_rucne": "Type the address or read it with the camera · on the PS5 Settings → Network → Connection Status → IPv4 Address",
        ],
        "pl": [
            "sit_odepreno": "Sieć lokalna dla ReCaption jest wyłączona · Ustawienia iPhone’a → ReCaption → Sieć lokalna",
            "sit_nastaveni": "Otworzyć Ustawienia",
            "ps5_rucne": "Adres można wpisać ręcznie lub odczytać aparatem · na PS5 Ustawienia → Sieć → Stan połączenia → Adres IPv4",
        ],
        "de": [
            "sit_odepreno": "Lokales Netzwerk für ReCaption ist aus · iPhone-Einstellungen → ReCaption → Lokales Netzwerk",
            "sit_nastaveni": "Einstellungen öffnen",
            "ps5_rucne": "Adresse von Hand eingeben oder mit der Kamera lesen · auf der PS5 Einstellungen → Netzwerk → Verbindungsstatus → IPv4-Adresse",
        ],
        "hu": [
            "sit_odepreno": "A helyi hálózat ki van kapcsolva a ReCaption számára · iPhone Beállítások → ReCaption → Helyi hálózat",
            "sit_nastaveni": "Beállítások megnyitása",
            "ps5_rucne": "A cím kézzel is megadható vagy kamerával beolvasható · a PS5-ön Beállítások → Hálózat → Kapcsolat állapota → IPv4-cím",
        ],
        "uk": [
            "sit_odepreno": "Локальну мережу для ReCaption вимкнено · Параметри iPhone → ReCaption → Локальна мережа",
            "sit_nastaveni": "Відкрити Параметри",
            "ps5_rucne": "Адресу можна ввести вручну або зчитати камерою · на PS5 Налаштування → Мережа → Стан з’єднання → Адреса IPv4",
        ],
        "es": [
            "sit_odepreno": "La red local está desactivada para ReCaption · Ajustes del iPhone → ReCaption → Red local",
            "sit_nastaveni": "Abrir Ajustes",
            "ps5_rucne": "La dirección se puede escribir a mano o leer con la cámara · en la PS5 Ajustes → Red → Estado de la conexión → Dirección IPv4",
        ],
        "fr": [
            "sit_odepreno": "Le réseau local est désactivé pour ReCaption · Réglages de l’iPhone → ReCaption → Réseau local",
            "sit_nastaveni": "Ouvrir les Réglages",
            "ps5_rucne": "Adresse à saisir à la main ou à lire avec l’appareil photo · sur la PS5 Paramètres → Réseau → État de la connexion → Adresse IPv4",
        ],
        "it": [
            "sit_odepreno": "La rete locale è disattivata per ReCaption · Impostazioni dell’iPhone → ReCaption → Rete locale",
            "sit_nastaveni": "Apri Impostazioni",
            "ps5_rucne": "L’indirizzo si può inserire a mano o leggere con la fotocamera · sulla PS5 Impostazioni → Rete → Stato della connessione → Indirizzo IPv4",
        ],
        "hi": [
            "sit_odepreno": "ReCaption के लिए लोकल नेटवर्क बंद है · iPhone Settings → ReCaption → Local Network",
            "sit_nastaveni": "Settings खोलें",
            "ps5_rucne": "पता हाथ से लिखा या कैमरे से पढ़ा जा सकता है · PS5 पर Settings → Network → Connection Status → IPv4 Address",
        ],
    ]
}
