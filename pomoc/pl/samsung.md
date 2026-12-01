---
lang: pl
---
# Telewizor Samsung

Telewizor Samsung sam nie odczyta obrazu gry: czyta i tłumaczy **ReCaption w telefonie z Androidem** (albo przystawka z Androidem,
testowo komputer – [Windows](pc.md) / [Mac](mac.md)) i wysyła do TV gotowe zdania. Na TV wgrywa się tylko mała aplikacja ReCaption.

Samsung wpuszcza na telewizor własną aplikację tylko w trybie deweloperskim i tylko podpisaną dla danego
telewizora. Jedno i drugie załatwia za darmo aplikacja **Apps2Samsung** w telefonie z Androidem – bez komputera,
w około 10 minut. W ReCaption w telefonie: kreator, krok **Telewizor** (wybrany Samsung) → przycisk
**Zainstalować ReCaption na telewizorze Samsung** (później także Start albo Instalacja → rozdział 3). Strona przeprowadzi przez wszystko
i sama rozpozna, kiedy ReCaption odezwie się z telewizora.

<a id="vyvojarsky"></a>
## 1. Tryb deweloperski w telewizorze

Na pilocie **Home** → kafelek **Apps** → w nim wpisać na pilocie **1 2 3 4 5** (pilot bez cyfr:
przycisk **123** i cyfry na ekranie) → okno Developer mode: **On** → w **Host PC IP** wpisać adres **telefonu**,
w którym będzie Apps2Samsung (nie komputera). Adres pokaże strona ReCaption w telefonie (wiersz **Host PC IP · …**),
w przeciwnym razie jest w telefonie: Ustawienia → Wi‑Fi → połączona sieć → szczegóły (Adres IP). **OK** i ponownie uruchomić telewizor:
przytrzymać przycisk zasilania na pilocie, aż TV zgaśnie i znowu się włączy. Po ponownym uruchomieniu w Apps u góry jest napis
**Developer mode**.

<a id="apps2samsung"></a>
## 2. Apps2Samsung w telefonie (Android)

👉 [Pobrać Apps2Samsung (strona wydań, plik `…-android.apk`)](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)

Drogi zapasowe:
- [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Apps2Samsung/Apps2Samsung) – sam pilnuje aktualizacji,
- F-Droid / Droid-ify / Neo Store: dodać repozytorium `https://apps2samsung.com/fdroid/repo`,
- strona domowa: [apps2samsung.com](https://apps2samsung.com) · źródło: [github.com/Apps2Samsung/Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung).

Potrzebna jest wersja **3.3.1 lub nowsza** (obsługuje link do dodania ReCaption). Z iPhone’a nie da się wgrać ReCaption na TV Samsung – zob. [iPhone](#iphone).

<a id="zdroj"></a>
## 3. ReCaption w Apps2Samsung

W kreatorze ReCaption nacisnąć **Dodać ReCaption do Apps2Samsung** (na telewizorze zeskanować kod QR
telefonem) i w Apps2Samsung potwierdzić dodanie. Albo ten link:

👉 [Dodać ReCaption do Apps2Samsung](https://apps2samsung.com/source?url=https%3A%2F%2Frecaption.pages.dev%2Fd%2Flatest%2Fapps2samsung.json)

Ręcznie: w Apps2Samsung **⋯ → Add a source** i wkleić adres
`https://recaption.pages.dev/d/latest/apps2samsung.json`

<a id="instalace"></a>
## 4. Zainstalować

W Apps2Samsung wybrać telewizor i przy ReCaption wybrać **Install**. Za pierwszym razem potrzebne jest logowanie kontem
Samsung (za darmo) – Apps2Samsung wytworzy nim podpis dla tego telewizora i następnym razem użyje go ponownie.
Potem na telewizorze uruchomić ReCaption; kreator w ReCaption pokaże „gotowe”.

👉 [Otworzyć ReCaption w Apps2Samsung](https://apps2samsung.com/install?app=ReCaption) – otwiera w Apps2Samsung od razu ReCaption (działa po kroku 3).

**Aktualizacja:** gdy ReCaption zgłasza starszą aplikację na telewizorze, wystarczy w Apps2Samsung przy ReCaption wybrać
**Update** (to samo konto Samsung co ostatnio).

<a id="nejde"></a>
## Nie działa?

Sprawdzić po kolei (strona w telefonie pokazuje to sama w kroku **ReCaption wgrany na TV** → **Nie działa? Sprawdzenie**):

1. **Telefon i TV w tym samym domowym Wi‑Fi** – nie sieć dla gości, VPN w telefonie wyłączony.
2. **TV włączony**, nie uśpiony – ReCaption w telefonie pokaże go wtedy jako „TV Samsung w sieci”.
3. **Tryb deweloperski włączony dla tego telefonu**: Host PC IP w TV = adres telefonu z Apps2Samsung, a TV **uruchomiony
   ponownie po włączeniu** (przytrzymać zasilanie ~5 s).

Najczęstsze komunikaty Apps2Samsung:

- **No TV found** – punkty 1 i 2. W Apps2Samsung można stuknąć listę TV i wpisać adres TV ręcznie.
- **Fix Developer Mode** lub **IP doesn't match** – Host PC IP w TV to inne urządzenie (często po zmianie adresu telefonu,
  zob. [Stały adres telefonu](#pevna-adresa)). W TV: Aplikacje → 1 2 3 4 5 → Host PC IP = adres telefonu → OK → restart TV.
- **Restart the TV first** – przytrzymać zasilanie ~5 s albo odłączyć TV na minutę z gniazdka.
- **This source is already in the list** – ReCaption już jest w Apps2Samsung, przejść do kroku 4.
- **Author Certificate mismatch** – ReCaption w TV pochodzi z innego źródła lub konta Samsung: odinstalować go w TV
  i zainstalować ponownie.
- **Invalid certificate chain** / **Invalid format of certificate** – TV potrzebuje internetu (sprawdza podpis online);
  w ustawieniach Apps2Samsung wybrać certyfikat **Samsung** (nie Tizen) i zalogować się kontem Samsung.
- **insufficient space** – odłączyć TV na minutę z gniazdka i spróbować ponownie.
- **connection reset by peer** – w telefonie wyłączyć VPN, blokowanie reklam i prywatny DNS.

<a id="pevna-adresa"></a>
## Stały adres telefonu

Telewizor przyjmie aktualizację aplikacji tylko z adresu zapisanego w nim jako **Host PC IP**. Router czasem nadaje
telefonowi inny adres (po restarcie routera, po dłuższym czasie poza domem) – wtedy **Update** w Apps2Samsung się nie
uda, a TV zgłasza inny Host PC IP. Starsza aplikacja w TV dalej normalnie działa, tylko nie da się jej zaktualizować.

Najpewniej **zarezerwować** adres telefonu w routerze: w panelu routera (zwykle `192.168.1.1` lub `192.168.0.1`, dane
logowania na naklejce) znaleźć **DHCP** → **Rezerwacja adresów** / **Statyczny DHCP** / **Address Reservation**, wybrać
telefon i zapisać. Telefon dostaje wtedy zawsze ten sam adres. Bez dostępu do routera ustawić adres na stałe w telefonie:
Ustawienia → Wi‑Fi → połączona sieć → **Ustawienia IP: Statyczne** (adres spoza zakresu, który rozdaje router, resztę
przepisać ze szczegółów sieci).

Gdy adres już się zmienił: w TV znów otworzyć okno Developer mode (Aplikacje → **1 2 3 4 5**), w **Host PC IP** wpisać
nowy adres telefonu (pokaże go ReCaption w TV i strona w telefonie) i uruchomić TV ponownie.

<a id="dal"></a>
## 5. Co dalej

1. W kreatorze ReCaption w telefonie **Dalej**: Tłumaczenie offline, Lepsze tłumaczenie (DeepL, opcjonalnie) i w kroku
   **Podłączenie PlayStation** sparowanie PS5 🔵 kontem dla ReCaption ([poradnik do PS5](ps5.md#ucet)).
2. Podczas gry: na TV uruchomić **ReCaption** (Home → Apps) i wybrać w nim HDMI z PS5; w telefonie na ekranie Start
   **Uruchomić tłumaczenie**. Telefon sam znajdzie TV, wystarczy ta sama sieć Wi‑Fi.
3. **Ekran telefonu nie może zgasnąć.** Przy wygaszonym ekranie telefon (zwłaszcza Samsung) czyta napisy nawet 10× wolniej, a tłumaczenie
   prawie stoi. W ReCaption **⚙ Ustawienia → Ogólne → Nie wygaszać ekranu telefonu** (ekran pozostaje przyciemniony; aplikacja zapyta o to
   przy pierwszym uruchomieniu). Najlepiej trzymać telefon na ładowarce.

<a id="iphone"></a>
## iPhone

Z iPhone’a nie da się wgrać ReCaption na TV Samsung (aplikacji, która wgrywa na TV, Apple na iPhone nie dopuści). Wystarczy
to zrobić **raz z komputera albo z telefonu z Androidem** (nawet pożyczonego) – potem napisy czyta i tłumaczy ReCaption
w iPhonie, a telefon z Androidem nie jest potrzebny.

- **Z telefonu z Androidem:** zainstalować [ReCaption na Androida](https://recaption.pages.dev/stahnout/telefon) i przejść
  kroki 1–4 (Host PC IP = adres tego telefonu).
- **Z komputera:** Apps2Samsung na Windows / Mac – [instrukcja niżej](#pocitac) (Host PC IP = adres komputera).

<a id="pocitac"></a>
## Bez telefonu z Androidem: komputer (Tizen Studio)

Czytnikiem jest wtedy ReCaption na komputerze ([Windows](pc.md) / [Mac](mac.md), testowo) albo przystawka z Androidem.

1. Tryb deweloperski jak w punkcie 1, ale w **Host PC IP** adres **komputera** (Windows: Ustawienia → Sieć i Internet →
   Wi‑Fi lub Ethernet → Właściwości → Adres IPv4; Mac: Ustawienia systemowe → Wi‑Fi → Szczegóły → TCP/IP → Adres IP).
2. Najprościej: [Apps2Samsung na komputer](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)
   (Windows, macOS, Linux) – źródło ReCaption dodać jak w punkcie 3 (**⋯ → Add a source** i adres
   `https://recaption.pages.dev/d/latest/apps2samsung.json`) i dalej jak w punkcie 4.
3. Inaczej Tizen Studio: pobrać [ReCaption-Samsung.wgt](https://recaption.pages.dev/d/latest/ReCaption-Samsung.wgt)
   (w ReCaption na Androida także kreator Samsung → **Bez telefonu z Androidem: komputer** → Zapisać plik) i
   👉 [zainstalować Tizen Studio (Samsung)](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html)
   – jeśli link nie działa, wyszukać **„Tizen Studio install TV SDK”**. W Tizen Studio podpisać plik
   certyfikatem Samsung i wgrać na telewizor (za pierwszym razem zajmuje to 30–60 minut).
