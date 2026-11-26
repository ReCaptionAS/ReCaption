// Texty jen pro iPhone k drobnostem (díl 5: Pozastavit, víc PS5, vzhled pro každou TV, Statistika a Historie, Uložit snímky,
// záznam v síti, počítadlo) – ve všech 11 jazycích aplikace. Většina textů těchto funkcí je společná s Androidem (Jadro);
// tady jen to, co iPhone říká jinak. Texty.t() se sem dívá po tabulkách v Texty.swift. Bez tykání (zásady vzhledu).

enum TextyDrobnosti {
    static let tabulky: [String: [String: String]] = [
        "cs": [
            "sn_fotky": "Uložit snímky do Fotek",
            "sn_fotky_ok": "Uloženo · Fotky",
            "nap_7_t": "Další volby",
            "nap_7": "❚❚ na Domů pozastaví čtení – spojení s PS5 zůstane, pruh v TV zmizí, ▶ pokračuje. Víc PlayStationů: Konzole → Spárovat další PS5, mezi spárovanými se přepíná řádkem Aktivní PS5. Vzhled pruhu se pamatuje zvlášť pro každou TV. Nastavení → Statistika a Historie: přeložené titulky. Uložit snímky do telefonu: dávka snímků jako ZIP (Sdílet) nebo do Fotek. Zpřístupnit záznam v domácí síti: hlášení o stavu jde 2 hodiny stáhnout z počítače ve stejné Wi-Fi, pak se to samo vypne.",
        ],
        "sk": [
            "sn_fotky": "Uložiť snímky do Fotiek",
            "sn_fotky_ok": "Uložené · Fotky",
            "nap_7_t": "Ďalšie voľby",
            "nap_7": "❚❚ na Domov pozastaví čítanie – spojenie s PS5 zostane, pruh v TV zmizne, ▶ pokračuje. Viac PlayStationov: Konzola → Spárovať ďalšiu PS5, medzi spárovanými sa prepína riadkom Aktívna PS5. Vzhľad pruhu sa pamätá zvlášť pre každú TV. Nastavenia → Štatistika a História: preložené titulky. Uložiť snímky do telefónu: dávka snímok ako ZIP (Zdieľať) alebo do Fotiek. Sprístupniť záznam v domácej sieti: hlásenie o stave pôjde 2 hodiny stiahnuť z počítača v tej istej Wi-Fi, potom sa to samo vypne.",
        ],
        "en": [
            "sn_fotky": "Save snapshots to Photos",
            "sn_fotky_ok": "Saved · Photos",
            "nap_7_t": "More options",
            "nap_7": "❚❚ on Home pauses reading – the PS5 connection stays, the bar on the TV disappears, ▶ resumes. More PlayStations: Console → Pair another PS5, switch between paired ones with the Active PS5 row. The bar look is remembered separately for each TV. Settings → Statistics and History: translated subtitles. Save snapshots to the phone: a snapshot batch as a ZIP (Share) or to Photos. Share log on home network: the status report can be downloaded for 2 hours from a computer on the same Wi-Fi, then it turns off by itself.",
        ],
        "pl": [
            "sn_fotky": "Zapisać zrzuty w Zdjęciach",
            "sn_fotky_ok": "Zapisano · Zdjęcia",
            "nap_7_t": "Inne opcje",
            "nap_7": "❚❚ na ekranie głównym wstrzymuje czytanie – połączenie z PS5 zostaje, pasek w TV znika, ▶ wznawia. Więcej konsol PlayStation: Konsola → Sparuj kolejną PS5, przełączanie między sparowanymi wierszem Aktywna PS5. Wygląd paska jest zapamiętywany osobno dla każdego TV. Ustawienia → Statystyka i Historia: przetłumaczone napisy. Zapisać zrzuty w telefonie: seria zrzutów jako ZIP (Udostępnij) lub w Zdjęciach. Udostępnianie zapisu w sieci domowej: raport o stanie można przez 2 godziny pobrać z komputera w tej samej sieci Wi-Fi, potem wyłącza się samo.",
        ],
        "de": [
            "sn_fotky": "Bilder in Fotos speichern",
            "sn_fotky_ok": "Gespeichert · Fotos",
            "nap_7_t": "Weitere Optionen",
            "nap_7": "❚❚ auf Start pausiert das Lesen – die Verbindung zur PS5 bleibt, der Balken im TV verschwindet, ▶ setzt fort. Mehrere PlayStations: Konsole → Weitere PS5 koppeln, zwischen gekoppelten wird über die Zeile Aktive PS5 gewechselt. Das Aussehen des Balkens wird für jeden TV getrennt gespeichert. Einstellungen → Statistik und Verlauf: übersetzte Untertitel. Bilder aufs Telefon speichern: eine Bilderserie als ZIP (Teilen) oder in Fotos. Protokoll im Heimnetz freigeben: der Statusbericht lässt sich 2 Stunden lang von einem Computer im selben WLAN herunterladen, danach schaltet es sich selbst ab.",
        ],
        "hu": [
            "sn_fotky": "Képek mentése a Fotókba",
            "sn_fotky_ok": "Mentve · Fotók",
            "nap_7_t": "További beállítások",
            "nap_7": "A ❚❚ a Kezdőlapon szünetelteti az olvasást – a PS5-kapcsolat megmarad, a TV-n a sáv eltűnik, a ▶ folytatja. Több PlayStation: Konzol → Újabb PS5 párosítása, a párosítottak között az Aktív PS5 sorral lehet váltani. A sáv kinézete minden TV-hez külön megmarad. Beállítások → Statisztika és Előzmények: lefordított feliratok. Képek mentése a telefonra: képsorozat ZIP-ként (Megosztás) vagy a Fotókba. Napló megosztása az otthoni hálózaton: az állapotjelentés 2 óráig letölthető egy számítógépről ugyanazon a Wi-Fin, utána magától kikapcsol.",
        ],
        "uk": [
            "sn_fotky": "Зберегти знімки у Фото",
            "sn_fotky_ok": "Збережено · Фото",
            "nap_7_t": "Інші параметри",
            "nap_7": "❚❚ на головній призупиняє читання – з’єднання з PS5 лишається, смуга в TV зникає, ▶ продовжує. Кілька PlayStation: Консоль → Сполучити ще одну PS5, між сполученими перемикає рядок Активна PS5. Вигляд смуги запам’ятовується окремо для кожного TV. Налаштування → Статистика та Історія: перекладені субтитри. Зберегти знімки в телефоні: серія знімків як ZIP (Поділитися) або у Фото. Доступ до журналу в домашній мережі: звіт про стан можна 2 години завантажувати з комп’ютера в тій самій Wi-Fi, потім вимикається само.",
        ],
        "es": [
            "sn_fotky": "Guardar capturas en Fotos",
            "sn_fotky_ok": "Guardado · Fotos",
            "nap_7_t": "Más opciones",
            "nap_7": "❚❚ en Inicio pausa la lectura: la conexión con la PS5 se mantiene, la barra de la TV desaparece y ▶ continúa. Varias PlayStation: Consola → Emparejar otra PS5; entre las emparejadas se cambia con la fila PS5 activa. El aspecto de la barra se recuerda por separado para cada TV. Ajustes → Estadísticas e Historial: subtítulos traducidos. Guardar capturas en el teléfono: una serie de capturas como ZIP (Compartir) o en Fotos. Compartir el registro en la red doméstica: el informe de estado se puede descargar durante 2 horas desde un ordenador en la misma Wi-Fi; después se desactiva solo.",
        ],
        "fr": [
            "sn_fotky": "Enregistrer les captures dans Photos",
            "sn_fotky_ok": "Enregistré · Photos",
            "nap_7_t": "Autres options",
            "nap_7": "❚❚ sur Accueil met la lecture en pause : la connexion à la PS5 reste, la barre sur la TV disparaît, ▶ reprend. Plusieurs PlayStation : Console → Associer une autre PS5, passage entre les consoles associées par la ligne PS5 active. L’apparence de la barre est mémorisée séparément pour chaque TV. Réglages → Statistiques et Historique : sous-titres traduits. Enregistrer les captures sur le téléphone : une série en ZIP (Partager) ou dans Photos. Partager le journal sur le réseau domestique : le rapport d’état peut être téléchargé pendant 2 heures depuis un ordinateur sur le même Wi-Fi, puis cela se désactive tout seul.",
        ],
        "it": [
            "sn_fotky": "Salvare le istantanee in Foto",
            "sn_fotky_ok": "Salvato · Foto",
            "nap_7_t": "Altre opzioni",
            "nap_7": "❚❚ nella Home mette in pausa la lettura: la connessione con la PS5 resta, la barra sulla TV scompare, ▶ riprende. Più PlayStation: Console → Associa un’altra PS5, tra quelle associate si passa con la riga PS5 attiva. L’aspetto della barra viene ricordato separatamente per ogni TV. Impostazioni → Statistiche e Cronologia: sottotitoli tradotti. Salvare le istantanee sul telefono: una serie come ZIP (Condividi) o in Foto. Condividere il registro sulla rete di casa: il rapporto di stato si può scaricare per 2 ore da un computer sulla stessa Wi-Fi, poi si disattiva da solo.",
        ],
        "hi": [
            "sn_fotky": "स्नैपशॉट Photos में सहेजें",
            "sn_fotky_ok": "सहेजा गया · Photos",
            "nap_7_t": "अन्य विकल्प",
            "nap_7": "होम पर ❚❚ पढ़ना रोकता है – PS5 से कनेक्शन बना रहता है, TV पर पट्टी हट जाती है, ▶ फिर से शुरू करता है। एक से अधिक PlayStation: कंसोल → एक और PS5 जोड़ें, जोड़े गए कंसोल के बीच सक्रिय PS5 पंक्ति से बदलें। पट्टी का रूप हर TV के लिए अलग याद रहता है। सेटिंग्स → आँकड़े और इतिहास: अनुवादित उपशीर्षक। स्नैपशॉट फ़ोन में सहेजें: स्नैपशॉट का बैच ZIP (शेयर) के रूप में या Photos में। होम नेटवर्क पर लॉग उपलब्ध कराएँ: स्थिति रिपोर्ट 2 घंटे तक उसी Wi-Fi के कंप्यूटर से डाउनलोड की जा सकती है, फिर यह अपने-आप बंद हो जाता है।",
        ],
    ]
}
