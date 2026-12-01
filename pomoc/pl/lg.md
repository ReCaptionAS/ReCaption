---
lang: pl
---
# Telewizor LG – tryb deweloperski (tylko za pierwszym razem)

Telewizor LG sam nie odczyta obrazu gry: czyta i tłumaczy **ReCaption w telefonie z Androidem** (albo przystawka z Androidem,
testowo komputer – [Windows](pc.md) / [Mac](mac.md)) i wysyła do TV gotowe zdania. Na TV wgrywa się więc tylko mała aplikacja
ReCaption – z telefonu, a telewizor potrzebuje do tego włączonego **trybu deweloperskiego** (za darmo).

Gdzie to się robi w ReCaption w telefonie: kreator, krok **Telewizor** → przycisk **Zainstalować ReCaption na telewizorze LG**
(później także Start albo Instalacja → rozdział 3). Strona w telefonie pokazuje te same kroki co tutaj i sama odhacza ukończone.

<a id="ucet"></a>
## 1. Konto deweloperskie LG (za darmo)

👉 **[Otworzyć stronę LG dla deweloperów](https://webostv.developer.lge.com/)** → w prawym górnym rogu **Sign In**
→ **Create Account** (założenie konta LG). Wystarczy e-mail i hasło; konto jest darmowe.

Jeśli link nie działa:
- [Poradnik LG do aplikacji Developer Mode](https://webostv.developer.lge.com/develop/getting-started/developer-mode-app)
- [Poradnik społeczności webOS Brew](https://www.webosbrew.org/devmode/)
- albo wyszukać: **„LG webOS TV developer account sign up”**

Warto zanotować e-mail i hasło – w telewizorze wpisuje się je pilotem.

<a id="aplikace"></a>
## 2. Aplikacja Developer Mode w telewizorze

1. Na pilocie nacisnąć **Home** (domek) i otworzyć sklep **LG Content Store** (na nowszych TV kafelek **Apps**).
2. Lupą wyszukać **Developer Mode** i wybrać **Install**.
3. Uruchomić ją (Home → lista aplikacji → **Developer Mode**) i zalogować się kontem z kroku 1.
4. Włączyć **Dev Mode Status** i potwierdzić ponowne uruchomienie. Telewizor uruchomi się ponownie.

<a id="key-server"></a>
## 3. Key Server

Po ponownym uruchomieniu znowu otworzyć aplikację **Developer Mode** i włączyć **Key Server**. Na jej ekranie jest adres telewizora
(**IP**) i **Passphrase** (6 znaków). W telefonie ReCaption odczyta je kamerą przyciskami **📷** pod polami – niczego
nie trzeba przepisywać (można też ręcznie).

## 4. Wgrać ReCaption

Na stronie **ReCaption na TV LG** w telefonie wybrać **Zainstalować na telewizorze** (przy starszej wersji **Zaktualizować na telewizorze**). ReCaption
zostanie zainstalowany na TV i uruchomiony. Następnym razem Passphrase nie jest już potrzebny.

## 5. Co dalej

1. W kreatorze w telefonie **Dalej**: Tłumaczenie offline, Lepsze tłumaczenie (DeepL, opcjonalnie) i w kroku
   **Podłączenie PlayStation** sparowanie PS5 🔵 kontem dla ReCaption ([poradnik do PS5](ps5.md#ucet)).
2. Podczas gry: na TV uruchomić **ReCaption** (Home → lista aplikacji) i wybrać w nim HDMI z PS5; w telefonie na ekranie Start
   **Uruchomić tłumaczenie**. Telefon sam znajdzie TV, wystarczy ta sama sieć Wi‑Fi.
3. **Ekran telefonu nie może zgasnąć.** Przy wygaszonym ekranie telefon (zwłaszcza Samsung) czyta napisy nawet 10× wolniej, a tłumaczenie
   prawie stoi. W ReCaption **⚙ Ustawienia → Ogólne → Nie wygaszać ekranu telefonu** (ekran pozostaje przyciemniony; aplikacja zapyta o to
   przy pierwszym uruchomieniu). Najlepiej trzymać telefon na ładowarce.

<a id="pocitac"></a>
## Bez telefonu z Androidem: komputer (testowo)

**Najprościej (od wersji 0.8):** ReCaption na [Windows](pc.md) i [Maca](mac.md) sam wgra aplikację do TV –
⚙ → Telewizor LG → **Wgraj ReCaption do TV LG** (wystarczy Passphrase z aplikacji Developer Mode), a opcją
**Przedłużaj tryb dewelopera** także go przedłuża. Poniższy sposób z webOS Dev Managerem to droga zapasowa.

Gdy czytnikiem jest ReCaption na komputerze ([Windows](pc.md) / [Mac](mac.md)), a telefonu z Androidem nie ma (np. jest tylko iPhone), aplikację
wgrywa się na TV z komputera darmowym programem społeczności **webOS Dev Manager** (Windows / macOS / Linux):

1. Kroki 1–3 powyżej (konto LG, Developer Mode, Dev Mode Status, Key Server).
2. Pobrać aplikację na TV: [ReCaption-LG.ipk](https://recaption.pages.dev/d/latest/ReCaption-LG.ipk) (np. na pulpit).
3. 👉 [Pobrać webOS Dev Manager](https://github.com/webosbrew/dev-manager-desktop/releases/latest)
   (Windows: plik `…_x64_en-US.msi`, Mac: `….dmg`) i zainstalować.
4. W webOS Dev Managerze dodać TV (**Add device**: adres z aplikacji Developer Mode, Passphrase z tego samego ekranu),
   potem **Apps** → **Install** → wybrać `ReCaption-LG.ipk`. Na TV pojawi się aplikacja **ReCaption**.

Aktualizacja tak samo (ponownie pobrać `ReCaption-LG.ipk` i zainstalować). Sposób z webOS Dev Managerem nie był jeszcze
wypróbowany z ReCaption – gdyby nie działał, pomoże [poradnik webOS Brew](https://www.webosbrew.org/devmode/).

## Warto wiedzieć
- Tryb deweloperski po pewnym czasie wygasa (ReCaption pokazuje, ile zostało). Przedłuża się go w telewizorze:
  aplikacja Developer Mode → **Extend**, albo ReCaption przedłuży go sam raz dziennie z opcją
  ⚙ → Ogólne → **Przedłużanie trybu deweloperskiego** (domyślnie wyłączone). Gdy wygaśnie całkiem, ReCaption zniknie z TV – wtedy ponownie kroki 2–4.
- Na jednym koncie LG tryb deweloperski może być włączony tylko na jednym telewizorze naraz.
