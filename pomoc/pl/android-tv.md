---
lang: pl
---
# Android TV / Google TV – pierwsza instalacja ReCaption

ReCaption wgrywa się na telewizor lub przystawkę z Androidem tylko **raz**. Kolejne wersje instalują się już
same z aplikacji: na stronie Start pojawi się **Aktualizuj**, wystarczy to wybrać i potwierdzić instalację.
Sparowanie i ustawienia zostają.

**Kod do Downloadera:** **7251949** · krótki adres (zapasowo): `recaption.pages.dev/tv`
**Bezpośredni link do aplikacji ReCaption TV:** https://recaption.pages.dev/stahnout/tv
(Na Android TV należy **ReCaption TV**, na telefon **ReCaption**. Aplikacja na telefon nie nadaje się na TV – nie potrafi pokazywać
napisów nad grą. Kto ma ją na TV przez pomyłkę, zobaczy na ekranie Start wiersz z przyciskiem **Napraw**, który sam zainstaluje właściwą aplikację.)

Trzy drogi, wystarczy jedna: [Downloader na TV](#downloader) (tylko pilot), [z telefonu z Androidem](#telefon),
[pendrive USB](#usb). Potem [pierwsze uruchomienie](#prvni-spusteni).

**Gdzie co znaleźć na TV** (nazwy różnią się nieco między producentami):

| | Google TV (Chromecast, nowsze Sony, TCL, Philips…) | Starsze Android TV (Shield, starsze Sony, Philips…) |
|---|---|---|
| Ustawienia | koło zębate w prawym górnym rogu ekranu głównego | koło zębate w prawym górnym rogu ekranu głównego |
| Numer kompilacji | System → About → **Android TV OS build** | Device Preferences → About → **Build** |
| Opcje programisty | System → **Developer options** | Device Preferences → **Developer options** |
| Nieznane źródła | Apps → Security & restrictions → **Unknown sources** | Device Preferences → Security & restrictions → **Unknown sources** |
| Ułatwienia dostępu | System → **Accessibility** | Device Preferences → **Accessibility** |
| Adres TV (IP) | Network & Internet → połączona sieć → **IP address** | Network → połączona sieć → **IP address** |

<a id="instalace"></a>
<a id="downloader"></a>
## Droga 1: aplikacja Downloader (bez komputera i bez telefonu)

Darmowa aplikacja **Downloader** (od AFTVnews, pomarańczowa ikona ze strzałką) pobiera ReCaption bezpośrednio
na telewizor. Nic nie jest wysyłane z telefonu ani wgrywane na pendrive.

### 1. Zainstalować Downloader

1. Na pilocie nacisnąć Home i otworzyć **Google Play** (na Google TV: karta **Apps** → wyszukiwanie).
2. Wyszukać **Downloader** – właściwa jest ta od **AFTVnews** (nie aplikacje o podobnych nazwach).
3. Wybrać **Install**, a potem **Open**.
4. Przy pierwszym uruchomieniu Downloader może zapytać o dostęp do plików / multimediów → **Allow**.
   Okno powitalne z nowościami zamyka się przyciskiem **OK**.

### 2. Pobrać ReCaption

1. W Downloaderze po lewej jest wybrana pozycja **Home**, a po prawej pole na adres. Po jego wybraniu pojawi się
   klawiatura.
2. Wpisać kod **7251949** i wybrać **Go**. (Zapasowo, gdyby kod nie działał: adres **`recaption.pages.dev/tv`**
   – bez `https://`, wielkie litery nie przeszkadzają.)
3. Pobieranie ruszy samo (widać procenty). Trwa chwilę – plik ma kilkadziesiąt MB.
   - Gdy zamiast pobierania pojawi się strona z napisem „Pobieranie ReCaption…”, wybrać na niej żółty
     link **ReCaption-TV.apk**.
   - Gdy nic nie działa, zamiast krótkiego adresu wpisać pełny bezpośredni link powyżej.

### 3. Zezwolić Downloaderowi na instalowanie aplikacji (tylko za pierwszym razem)

Android zainstaluje aplikację tylko z aplikacji, która ma na to pozwolenie. Po pobraniu zwykle pojawia się więc
okno dotyczące bezpieczeństwa:

- **Google TV** (Chromecast z Google TV, Google TV Streamer, nowsze telewizory Sony, TCL, Philips…):
  w oknie wybrać **Settings**, na liście „Install unknown apps” przełączyć **Downloader** na
  **Allowed** i wrócić przyciskiem Wstecz.
- **Starsze Android TV** (oraz gdy okno się nie pojawi): Settings → Device Preferences (na niektórych TV Apps) →
  **Security & restrictions** → **Unknown sources** → włączyć przy **Downloader**.
- Gdy tej pozycji nie ma, jest ukryta w opcjach programisty: siedem razy z rzędu wybrać numer kompilacji
  (Google TV: Settings → System → About → **Android TV OS build**; starsze Android TV:
  Settings → Device Preferences → About → **Build**), aż pojawi się „You are now a developer”. Potem ponownie
  Security & restrictions → Unknown sources.

Nazwy różnią się nieco między producentami; wystarczy szukać „nieznane aplikacje” lub „nieznane źródła”.

### 4. Zainstalować

1. Z powrotem w Downloaderze pojawi się pytanie systemu „Czy chcesz zainstalować tę aplikację?” → **Install**.
   (Gdyby się nie pojawiło, pobrać plik w Downloaderze ponownie – teraz już zapyta.)
2. Może pojawić się okno **Play Protect** – zob. [Gdy instalacja nie działa](#play-protect).
3. Po „App installed” wybrać **Open** – ReCaption się uruchomi i przeprowadzi przez pierwszą
   konfigurację ([pierwsze uruchomienie](#prvni-spusteni)).
4. Downloader zaproponuje potem usunięcie pobranego pliku → **Delete** (oszczędza miejsce, nie jest już potrzebny).

### 5. Jak otworzyć ReCaption następnym razem

- **Google TV:** Home → **Apps** (albo rząd „Your apps”) → **ReCaption TV**.
- **Starsze Android TV:** Home → rząd **Apps** → **ReCaption TV**. Ikonę można tam przesunąć
  do przodu (przytrzymać OK → Move).

Downloader nie jest potem już potrzebny – może zostać albo można go odinstalować. **Aktualizacje odbywają się już
w ReCaption same** (Start → Aktualizuj). Przy pierwszej aktualizacji telewizor jednorazowo zapyta o
zgodę na instalację z ReCaption – udziela się jej tak samo jak powyżej przy Downloaderze.

<a id="telefon"></a>
## Droga 2: z telefonu z Androidem (bez Downloadera)

1. Zainstalować ReCaption w telefonie: [ReCaption.apk](https://recaption.pages.dev/d/latest/ReCaption.apk)
   ([zezwolić na instalację](telefon.md#android)). W telefonie otworzy się **Logowanie dla telewizora**.
2. **Na TV jednorazowo włączyć debugowanie przez sieć:** siedem razy wybrać numer kompilacji (Google TV: Settings → System → About →
   **Android TV OS build**; starsze Android TV: Settings → Device Preferences → About →
   **Build**), aż pojawi się „You are now a developer” → wstecz → **Developer options** (System albo Device Preferences) →
   włączyć **USB debugging** (ewentualnie **Network debugging** / **ADB**).
   Fire TV: My Fire TV → Developer Options → **ADB debugging**.
3. W telefonie w **Logowaniu dla telewizora** na dole w karcie „Mam TV LG lub Samsung” wybrać **Wgrać ReCaption do Android TV**.
   Telefon sam znajdzie TV w sieci (albo przepisać adres TV z telewizora: Settings → Network & Internet → połączona sieć → IP address).
4. TV zapyta **„Allow debugging?”** – zaznaczyć **Always allow from this computer** i **OK**. ReCaption zostanie wgrany
   i uruchomiony. Potem debugowanie na TV można znowu wyłączyć – kolejne wersje instalują się z aplikacji same.

Nowszych Google TV, które oferują tylko **Wireless debugging** z kodem parowania, ta droga jeszcze nie obsługuje –
zostaje Downloader powyżej.

<a id="usb"></a>
## Droga 3: pendrive USB

APK pobiera się z bezpośredniego linku powyżej w telefonie lub komputerze, wgrywa na pendrive, ten podłącza się do
telewizora, a APK otwiera menedżerem plików (np. **File Commander** z Google Play). Zgodę na
„Unknown sources” dostaje wtedy menedżer plików, a nie Downloader. Także tu może pojawić się okno **Play
Protect** – zob. [Gdy instalacja nie działa](#play-protect).

<a id="prvni-spusteni"></a>
## Pierwsze uruchomienie – kreator na TV

Kreator ma <!--f:kroky_atv-->6 kroków<!--/f--> (u góry „Krok X z <!--f:kroky_atv_n-->6<!--/f-->”): **Języki** → Urządzenie i TV → Konsola → Tłumaczenie (pakiet offline, DeepL) →
Wyświetlanie napisów → Połączenie → Gotowe.

- W kroku **Języki** pod językami wybiera się, jak dalej: **<!--f:na_telefon-->📱 Pomocnik w telefonie z Androidem<!--/f-->** (zalecane) albo
  **<!--f:na_jine-->🌐 Strona w przeglądarce<!--/f-->** – logowanie, parowanie PS5 i DeepL w telefonie, iPhonie lub komputerze – albo **<!--f:na_ovladac-->📺 Tylko pilot TV<!--/f-->**
  (wszystko pilotem).
  Która droga dla którego urządzenia: [Zacząć z ReCaption](zacit.md).
- **Urządzenie:** **Pełna aplikacja w TV** (zalecane – TV sam czyta, tłumaczy i pokazuje). **Tylko wyświetlanie – czyta telefon**
  tylko dla słabszych TV: czyta i tłumaczy ReCaption w telefonie, TV pokazuje pasek ([przewodnik](../pruvodce.html?lang=pl#tv=atv_display)).
  Przełączyć można w każdej chwili: ⚙ Ustawienia → Ogólne → **Urządzenie**. Krok Telewizor na Android TV jest pomijany.
- **Podłączenie PlayStation:** wcześniej potrzebne jest 🔵 konto dla ReCaption na PS5 – [poradnik do PS5](ps5.md#ucet).

<a id="zobrazeni"></a>
### Wyświetlanie napisów (ułatwienia dostępu)

Aby ReCaption mógł rysować pasek nad grą, trzeba mu jednorazowo zezwolić w ułatwieniach dostępu:

1. W kroku **Wyświetlanie napisów** wybrać **Otworzyć ustawienia telewizora** – otworzy się lista Accessibility.
   (Ręcznie: Google TV Settings → System → **Accessibility**; starsze Android TV Settings → Device Preferences →
   **Accessibility**.)
2. Na dole listy wybrać **ReCaption TV** → włączyć → potwierdzić pytanie systemu (**OK** / **Allow**).
3. Przyciskiem **Wstecz** na pilocie wrócić do ReCaption – wiersz zostanie odhaczony i kreator przejdzie dalej.

*Krok 7 kreatora: **Otworzyć ustawienia telewizora** i **Kontynuować bez tego**.*

Gdy TV nie ma ekranu ułatwień dostępu, ReCaption spróbuje **Wyświetlania nad innymi aplikacjami** (⚙ Ustawienia → Ogólne).
Po aktualizacji ReCaption może być potrzebne wyłączenie i ponowne włączenie ułatwień dostępu dla **ReCaption TV**.

<a id="play-protect"></a>
## Gdy instalacja nie działa

- Okno **Play Protect** („App blocked” / „Unknown app”): wybrać
  **More details** → **Install anyway**. ReCaption nie jest w Google Play, dlatego Play Protect
  go nie zna – to w porządku.
- Gdy tej możliwości nie ma, wyłączyć skanowanie Play Protect – droga różni się w zależności od tego, czy to Google TV,
  czy starsze Android TV:
  - **Google TV:** Settings (koło zębate) → **Privacy** → **Security** → „Scan apps with Play
    Protect” → wyłączyć.
  - **Starsze Android TV:** Google Play → ikona konta → **Play Protect** → koło zębate → wyłączyć
    „Scan apps with Play Protect”.

  Po instalacji skanowanie znowu włączyć.
- **„App not installed”:** za mało miejsca – usunąć na telewizorze coś niepotrzebnego (także stare pliki
  w Downloaderze: po lewej **Files**). Pomaga też ponowne uruchomienie telewizora.
- **„App conflicts with an existing package”:** na telewizorze jest stara wersja z innym podpisem
  (wersje do 0.60). Odinstalować ją (Settings → Apps → ReCaption TV → Uninstall) i zainstalować ponownie.
- **Downloader pokazuje błąd pobierania:** sprawdzić, czy telewizor jest połączony z internetem, i spróbować
  bezpośredniego linku zamiast krótkiego adresu.
