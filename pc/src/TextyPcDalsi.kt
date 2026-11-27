package cz.recaption.pc

/**
 * Další jazyky okna ReCaptionu pro PC (zkušební, strojový překlad bez kontroly rodilým mluvčím – jako hindština v aplikaci):
 * nejviditelnější texty (menu, tlačítka, stavy na Domů, řádky Nastavení a Titulků). Co tu chybí, dostane angličtinu
 * z [TextyPc] (a nakonec češtinu). Pořadí sloupců: de, pl, hu, uk, es, fr, it, hi.
 */
internal object TextyPcDalsi {
    val JAZYKY = listOf("de", "pl", "hu", "uk", "es", "fr", "it", "hi")

    private val RADKY: List<Pair<String, List<String>>> = listOf(
        "Domů" to listOf("Start", "Start", "Kezdőlap", "Головна", "Inicio", "Accueil", "Home", "होम"),
        "Titulky" to listOf("Untertitel", "Napisy", "Feliratok", "Субтитри", "Subtítulos", "Sous-titres", "Sottotitoli", "उपशीर्षक"),
        "Nápověda" to listOf("Hilfe", "Pomoc", "Súgó", "Довідка", "Ayuda", "Aide", "Guida", "सहायता"),
        "⚙  Nastavení" to listOf("⚙  Einstellungen", "⚙  Ustawienia", "⚙  Beállítások", "⚙  Налаштування", "⚙  Ajustes", "⚙  Paramètres", "⚙  Impostazioni", "⚙  सेटिंग्स"),
        "Ano" to listOf("Ja", "Tak", "Igen", "Так", "Sí", "Oui", "Sì", "हाँ"),
        "Ne" to listOf("Nein", "Nie", "Nem", "Ні", "No", "Non", "No", "नहीं"),
        "Zapnuto" to listOf("An", "Wł.", "Be", "Увімк.", "Activado", "Activé", "Attivo", "चालू"),
        "Vypnuto" to listOf("Aus", "Wył.", "Ki", "Вимк.", "Desactivado", "Désactivé", "Disattivo", "बंद"),
        "Automaticky" to listOf("Automatisch", "Automatycznie", "Automatikus", "Автоматично", "Automático", "Automatique", "Automatico", "स्वचालित"),
        "Spustit" to listOf("Starten", "Uruchom", "Indítás", "Запустити", "Iniciar", "Démarrer", "Avvia", "शुरू करें"),
        "Zastavit" to listOf("Stoppen", "Zatrzymaj", "Leállítás", "Зупинити", "Detener", "Arrêter", "Ferma", "रोकें"),
        "Hrát" to listOf("Spielen", "Graj", "Játék", "Грати", "Jugar", "Jouer", "Gioca", "खेलें"),
        "Stáhnout" to listOf("Herunterladen", "Pobierz", "Letöltés", "Завантажити", "Descargar", "Télécharger", "Scarica", "डाउनलोड"),
        "Připravit" to listOf("Vorbereiten", "Przygotuj", "Előkészítés", "Підготувати", "Preparar", "Préparer", "Prepara", "तैयार करें"),
        "Spárovat" to listOf("Koppeln", "Sparuj", "Párosítás", "Під'єднати", "Emparejar", "Associer", "Associa", "जोड़ें"),
        "Zkusit znovu" to listOf("Erneut versuchen", "Spróbuj ponownie", "Újra", "Спробувати ще", "Reintentar", "Réessayer", "Riprova", "फिर से कोशिश करें"),
        "Pokračovat" to listOf("Weiter", "Dalej", "Tovább", "Далі", "Continuar", "Continuer", "Continua", "जारी रखें"),
        "Zpět" to listOf("Zurück", "Wstecz", "Vissza", "Назад", "Atrás", "Retour", "Indietro", "वापस"),
        "Zrušit" to listOf("Abbrechen", "Anuluj", "Mégse", "Скасувати", "Cancelar", "Annuler", "Annulla", "रद्द करें"),
        "Zavřít" to listOf("Schließen", "Zamknij", "Bezárás", "Закрити", "Cerrar", "Fermer", "Chiudi", "बंद करें"),
        "Kopírovat" to listOf("Kopieren", "Kopiuj", "Másolás", "Копіювати", "Copiar", "Copier", "Copia", "कॉपी करें"),
        "Připraveno" to listOf("Bereit", "Gotowe", "Kész", "Готово", "Listo", "Prêt", "Pronto", "तैयार"),
        "Běží" to listOf("Läuft", "Działa", "Fut", "Працює", "En marcha", "En cours", "In corso", "चल रहा है"),
        "Chyba" to listOf("Fehler", "Błąd", "Hiba", "Помилка", "Error", "Erreur", "Errore", "त्रुटि"),
        "Chybí příprava" to listOf("Vorbereitung fehlt", "Brak przygotowania", "Előkészítés hiányzik", "Бракує підготовки", "Falta preparación", "Préparation manquante", "Manca la preparazione", "तैयारी बाकी है"),
        "Použití" to listOf("Verwendung", "Użycie", "Használat", "Використання", "Uso", "Utilisation", "Uso", "उपयोग"),
        "Hraji na PC" to listOf("Spiele am PC", "Gram na PC", "PC-n játszom", "Граю на ПК", "Juego en PC", "Je joue sur PC", "Gioco su PC", "PC पर खेल रहा हूँ"),
        "Čtečka pro TV" to listOf("TV-Leser", "Czytnik dla TV", "TV-olvasó", "Зчитувач для ТБ", "Lector para TV", "Lecteur pour TV", "Lettore per TV", "TV रीडर"),
        "Hra" to listOf("Spiel", "Gra", "Játék", "Гра", "Juego", "Jeu", "Gioco", "गेम"),
        "Konzole" to listOf("Konsole", "Konsola", "Konzol", "Консоль", "Consola", "Console", "Console", "कंसोल"),
        "Spojení s PS5" to listOf("PS5-Verbindung", "Połączenie z PS5", "PS5-kapcsolat", "З'єднання з PS5", "Conexión con PS5", "Connexion PS5", "Connessione PS5", "PS5 कनेक्शन"),
        "Překlad" to listOf("Übersetzung", "Tłumaczenie", "Fordítás", "Переклад", "Traducción", "Traduction", "Traduzione", "अनुवाद"),
        "Jazyk překladu" to listOf("Zielsprache", "Język tłumaczenia", "Fordítás nyelve", "Мова перекладу", "Idioma de traducción", "Langue de traduction", "Lingua di traduzione", "अनुवाद की भाषा"),
        "Výstup" to listOf("Ausgabe", "Wyjście", "Kimenet", "Вивід", "Salida", "Sortie", "Uscita", "आउटपुट"),
        "Příprava" to listOf("Vorbereitung", "Przygotowanie", "Előkészítés", "Підготовка", "Preparación", "Préparation", "Preparazione", "तैयारी"),
        "O aplikaci" to listOf("Über", "O aplikacji", "Névjegy", "Про застосунок", "Acerca de", "À propos", "Informazioni", "ऐप के बारे में"),
        "Verze" to listOf("Version", "Wersja", "Verzió", "Версія", "Versión", "Version", "Versione", "संस्करण"),
        "Jazyk aplikace" to listOf("App-Sprache", "Język aplikacji", "Alkalmazás nyelve", "Мова застосунку", "Idioma de la app", "Langue de l'app", "Lingua dell'app", "ऐप की भाषा"),
        "Poslat vývojáři" to listOf("An Entwickler senden", "Wyślij twórcy", "Küldés a fejlesztőnek", "Надіслати розробнику", "Enviar al desarrollador", "Envoyer au développeur", "Invia allo sviluppatore", "डेवलपर को भेजें"),
        "Průvodce nastavením" to listOf("Einrichtungsassistent", "Kreator ustawień", "Beállítási varázsló", "Майстер налаштування", "Asistente", "Assistant", "Procedura guidata", "सेटअप गाइड"),
        "Pruh s překladem" to listOf("Übersetzungsleiste", "Pasek tłumaczenia", "Fordítási sáv", "Смуга перекладу", "Barra de traducción", "Barre de traduction", "Barra di traduzione", "अनुवाद पट्टी"),
        "Velikost písma" to listOf("Schriftgröße", "Rozmiar czcionki", "Betűméret", "Розмір шрифту", "Tamaño de letra", "Taille du texte", "Dimensione testo", "फ़ॉन्ट आकार"),
        "Poloha" to listOf("Position", "Położenie", "Pozíció", "Положення", "Posición", "Position", "Posizione", "स्थिति"),
        "Neprůhlednost pozadí" to listOf("Hintergrund-Deckkraft", "Krycie tło", "Háttér átlátszatlansága", "Непрозорість тла", "Opacidad del fondo", "Opacité du fond", "Opacità sfondo", "पृष्ठभूमि अपारदर्शिता"),
        "Originál pod překladem" to listOf("Original unter Übersetzung", "Oryginał pod tłumaczeniem", "Eredeti a fordítás alatt", "Оригінал під перекладом", "Original bajo la traducción", "Original sous la traduction", "Originale sotto la traduzione", "अनुवाद के नीचे मूल"),
        "≡ Titulky ke čtení" to listOf("≡ Untertitel zum Lesen", "≡ Napisy do czytania", "≡ Feliratok olvasásra", "≡ Субтитри для читання", "≡ Subtítulos para leer", "≡ Sous-titres à lire", "≡ Sottotitoli da leggere", "≡ पढ़ने के लिए उपशीर्षक"),
        "chybí" to listOf("fehlt", "brak", "hiányzik", "бракує", "falta", "manquant", "manca", "उपलब्ध नहीं"),
        "připraveno" to listOf("bereit", "gotowe", "kész", "готово", "listo", "prêt", "pronto", "तैयार"),
        "nespárováno" to listOf("nicht gekoppelt", "niesparowano", "nincs párosítva", "не під'єднано", "sin emparejar", "non associé", "non associato", "जोड़ा नहीं गया"),
        "připojeno" to listOf("verbunden", "połączono", "csatlakozva", "під'єднано", "conectado", "connecté", "connesso", "कनेक्टेड"),
        "nepřipojeno" to listOf("nicht verbunden", "nie połączono", "nincs csatlakozva", "не під'єднано", "no conectado", "non connecté", "non connesso", "कनेक्ट नहीं"),
        "v klidovém režimu" to listOf("im Ruhemodus", "w trybie spoczynku", "pihenő módban", "у режимі спокою", "en reposo", "en mode repos", "in modalità riposo", "रेस्ट मोड में"),
        "zapnutá" to listOf("an", "włączona", "bekapcsolva", "увімкнена", "encendida", "allumée", "accesa", "चालू"),
    )

    private val TAB: Map<String, Map<String, String>> = JAZYKY.mapIndexed { i, j -> j to RADKY.associate { it.first to it.second[i] } }.toMap()

    fun t(jazyk: String, text: String): String? = TAB[jazyk]?.get(text)
}
