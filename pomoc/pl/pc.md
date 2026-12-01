---
lang: pl
---
# ReCaption na komputer z Windows (testowo)

Komputer może być czytnikiem dla **TV LG lub Samsung** zamiast telefonu z Androidem – przydaje się zwłaszcza
przy iPhonie. Gra idzie z PS5 kablem do TV i gra się 🟢 kontem do gry jak zawsze. Komputer łączy się z PS5
przez Remote Play 🔵 kontem dla ReCaption, czyta obraz, tłumaczy i gotowe zdania wysyła do ReCaption na TV.

Potrzebne: **Windows 10 lub 11 (64-bit)** w tej samej sieci domowej co PS5 i TV, ok. 1,5 GB miejsca.
Mac (Apple Silicon): **[ReCaption na Maca](mac.md)** – ta sama aplikacja, własne kroki pobierania i uprawnień.
Krok po kroku: **[przewodnik konfiguracji – Windows](../pruvodce.html?lang=pl#tv=lg&na=pc&ko=ps5&os=win)**.

<a id="stazeni"></a>
## 1. Pobrać i uruchomić

1. **[Pobierz ReCaption-PC.zip](https://recaption.pages.dev/stahnout/pc)** (ok. 250 MB).
2. Rozpakować ZIP (prawy przycisk → **Wyodrębnij wszystkie**) np. do Dokumentów i w folderze uruchomić **ReCaption.exe**.
   Nic się nie instaluje; usunięcie folderu ReCaption go usuwa. Nowa wersja: Start pokaże „ReCaption · nowa …” z przyciskiem **Pobierz** – rozpakować ponownie, ustawienia zostają.
3. Aplikacja nie jest podpisana, dlatego Windows może pokazać „System Windows ochronił ten komputer” –
   **Więcej informacji → Uruchom mimo to**.

<a id="povoleni"></a>
## 2. Uprawnienia (tylko za pierwszym razem)

- **Zapora** – na pytanie Windows **Zezwól na dostęp** (PS5 i TV są wyszukiwane w sieci domowej, TV i telefon
  łączą się z komputerem).
- Nic więcej nie jest potrzebne – ReCaption sam łączy się z PS5.

<a id="priprava"></a>
## 3. Przygotowanie (tylko za pierwszym razem)

Przy pierwszym uruchomieniu prowadzi przewodnik w aplikacji (Język → Użycie → Przygotowanie → …). Potem na stronie **Start**:

- **Tłumaczenie · brak → Przygotuj** – pobiera model tłumaczenia dla wybranego języka (ok. minuty).
  Połączenie z PS5 jest w aplikacji, nic więcej się nie pobiera.

<a id="ctecka"></a>
## 4. Czytnik dla TV

1. **⚙ Ustawienia → Użycie → Czytnik dla TV** (w Windows domyślnie Gram na PC).
2. **PS5 · niesparowane → Sparuj** – 🔵 konto dla ReCaption (drugi użytkownik na PS5, zob. [poradnik do PS5](ps5.md#ucet)):
   zalogować się telefonem (także iPhonem) przez kod QR, potem na PS5 pod 🔵 użytkownikiem **Ustawienia → System →
   Remote Play → Sparuj urządzenie** (w starszym systemie Połącz urządzenie) i ośmiocyfrowy numer przepisać do ReCaption.
   Potem na PS5 z powrotem na 🟢 konto do gry.
3. ReCaption na TV:
   - **LG prosto z komputera:** ⚙ → Telewizor LG → **Wgraj ReCaption do TV LG** (albo przycisk na Start). Okno przeprowadzi
     przez tryb dewelopera i Key Server w TV, adres TV znajdzie samo, wystarczy przepisać **Passphrase** z aplikacji Developer Mode
     → **Wgraj do TV**. Opcja **Przedłużaj tryb dewelopera** przedłuży go potem raz dziennie (komputer musi choć czasem działać).
     Droga zapasowa: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung na komputer](samsung.md#pocitac) (w **Host PC IP** w TV adres komputera: Ustawienia → Sieć
     i Internet → Właściwości → **Adres IPv4**), albo z telefonu z Androidem według [Samsung](samsung.md).
4. Na TV uruchomić **ReCaption** i wybrać HDMI z PS5 – TV sam znajdzie komputer w sieci.
5. **Uruchomić.** Potem włączyć PS5 kontrolerem – komputer połączy się sam, PS5 sam nie budzi (można włączyć
   ⚙ → **Budź PlayStation**). Obraz z PS5 nie jest pokazywany na komputerze, czytane są z niego tylko napisy.
   Gdy PS5 chce kod konta (4 cyfry), zapyta okno ReCaption.
6. Komputer nie może zasnąć: podłączony do zasilania, a w ReCaption **⚙ → Użycie → Nie usypiać PC podczas tłumaczenia · Tak** (dopóki trwa tłumaczenie,
   PC nie zaśnie i ekran nie zgaśnie; po Zatrzymaj obowiązują znowu ustawienia Windows).

Na Start: **❚❚ Wstrzymaj** (tłumaczenie stoi, połączenie z PS5 i TV zostaje) i **≡ Napisy do czytania** (wszystkie kwestie po kolei).

<a id="hrani"></a>
## 5. Gra bezpośrednio na komputerze

**⚙ → Użycie → Gram na PC** i przycisk **Graj**: gra działa w oknie ReCaption na komputerze 🟢 kontem do gry, z dźwiękiem
(⚙ → Głośność gry), a tłumaczenie pojawia się w pasku nad oknem gry (⚙ → Wyjście: pasek na PC, TV albo jedno i drugie).
Kontroler Xbox, DualSense lub DualShock 4 (także wibracje; ⚙ → Wibracje kontrolera), albo klawiatura: WASD lewa gałka, strzałki
krzyżak, IJKL prawa gałka, Enter ×, Backspace ○, Q □, E △, Tab touchpad, P przycisk PS. **F11** lub dwuklik = pełny ekran.
Konsolę przenośną z Windows (Legion Go, ROG Ally…) ReCaption rozpozna sam (⚙ → Konsola przenośna).

Co jeszcze potrafi okno (tak jak aplikacja w telefonie): Pomoc, Napisy → Gra (menu, wskazówki, telefon w grze, menu w prawym dolnym rogu,
podpowiedzi przy przedmiotach), własny słownik, ⚙ → O aplikacji → Język aplikacji.

---

## Wspólne dla Windows i Maca

<a id="ucet"></a>
### Które konto PlayStation (według użycia)

Oba użycia mają własne sparowanie i własne konto – przełączenie w ⚙ → Użycie niczego nie usuwa.

| ⚙ → Użycie | Gdzie się gra | Konto przy parowaniu | Na PS5 przy parowaniu |
|---|---|---|---|
| **Czytnik dla TV** | na PS5, obraz kablem do TV | 🔵 **konto dla ReCaption** (drugi użytkownik na PS5, [poradnik](ps5.md#ucet)) | przełączyć na 🔵, Remote Play → Pair Device; potem z powrotem na 🟢 |
| **Gram na PC / na Macu** | w oknie ReCaption na komputerze | 🟢 **konto do gry** – drugie konto nie jest tu potrzebne | pod 🟢 użytkownikiem do gry Enable Remote Play i Pair Device |

- E-mail i hasło wpisuje się tylko na stronie Sony – w telefonie przez kod QR z okna ReCaption albo przyciskiem
  **Zaloguj w przeglądarce** na tym komputerze. Hasła nie wpisuje się do ReCaption.
- **Uwaga przy Czytniku dla TV:** przeglądarka w komputerze bywa zalogowana 🟢 kontem do gry (z grania albo z PlayStation Store)
  i Sony wtedy nie zapyta o hasło, tylko weźmie to konto. Dlatego logować się w oknie incognito albo telefonem. (Konto do gry, którym
  już sparowano Gram na PC / na Macu, ReCaption rozpozna sam: „Konto · konto do gry”.)
- W grze na PS5 (Czytnik dla TV) gra się dalej 🟢 kontem do gry. Sparowane 🔵 konto łączy się z PS5 samo po Uruchom.

<a id="hlaseni"></a>
### Gdy coś nie działa

**⚙ → O aplikacji → Wyślij deweloperowi** (aplikacja na PC jest na razie po czesku: *O aplikaci → Poslat vývojáři*): krótko
opisać, co się stało, i wysłać. ReCaption wyśle raport o stanie (bez haseł, kluczy i numerów konta) i pokaże kod, np.
`K7M2-QX9P` – ten kod wysłać deweloperowi.

<a id="rozdily"></a>
### Windows i Mac

Okno aplikacji, strony Start / Napisy / ⚙ Ustawienia, czytanie, tłumaczenie, DeepL, profile gier i wysyłanie do TV są takie same.
Różni się tylko to, na co pozwala system:

| | Windows | Mac |
|---|---|---|
| Komputer | Windows 10 / 11, 64-bit | Apple Silicon (M1 i nowsze), macOS 12+ |
| Pakiet | `ReCaption-PC.zip` → ReCaption.exe | `ReCaption-Mac.dmg` → folder Aplikacje |
| Domyślne użycie | Gram na PC | Czytnik dla TV |
| Uprawnienia | zapora | Sieć lokalna (Nagrywanie ekranu tylko z ⚙ → Gra działa w · Inny program; Bluetooth dla kontrolera) |
| Pełny ekran podczas gry | F11 lub dwuklik | ⌃⌘F lub dwuklik |
| Klucz DeepL | szyfrowany przez Windows | Pęk kluczy |
| Nie usypiać podczas tłumaczenia | ⚙ → Nie usypiać PC (PC nie zaśnie, ekran nie zgaśnie) | ⚙ → Nie usypiać Maca (dodatkowo zostawić otwartą pokrywę) |
| Zapis gry do folderu | `zaznamy` obok folderu ReCaption | `~/Library/Application Support/ReCaptionTools/zaznamy` |
