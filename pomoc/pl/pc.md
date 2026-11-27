---
lang: pl
---
# ReCaption na komputer z Windows (testowo)

Komputer może być czytnikiem dla **TV LG lub Samsung** zamiast telefonu z Androidem – przydaje się zwłaszcza
przy iPhonie. Gra idzie z PS5 kablem do TV i gra się 🟢 kontem do gry jak zawsze. Komputer łączy się z PS5
przez Remote Play 🔵 kontem dla ReCaption, czyta obraz, tłumaczy i gotowe zdania wysyła do ReCaption na TV.

Potrzebne: **Windows 10 lub 11 (64-bit)** w tej samej sieci domowej co PS5 i TV, ok. 1,5 GB miejsca.
Mac: wersja na Maca jest w przygotowaniu, na razie nie można jej pobrać ([co będzie potrzebne](mac.md)).

<a id="stazeni"></a>
## 1. Pobrać i uruchomić

1. **[Pobrać ReCaption-PC.zip](https://recaption.pages.dev/d/pc/ReCaption-PC.zip)**
   (ok. 250 MB).
2. Rozpakować ZIP (prawy przycisk → **Wyodrębnij wszystkie**) np. do Dokumentów i w folderze uruchomić **ReCaption.exe**.
   Nic się nie instaluje; po usunięciu folderu ReCaption znika. Nowa wersja = pobrać i rozpakować ponownie, ustawienia zostają.
3. Aplikacja nie jest podpisana, dlatego Windows może pokazać „System Windows ochronił ten komputer” –
   **Więcej informacji → Uruchom mimo to**.

<a id="povoleni"></a>
## 2. Uprawnienia (tylko za pierwszym razem)

- **Zapora** – na pytanie Windows **Zezwól na dostęp** (PS5 i TV są wyszukiwane w sieci domowej, TV i telefon
  łączą się z komputerem).
- Obraz okna gry Windows udostępnia bez dodatkowego uprawnienia.

<a id="priprava"></a>
## 3. Przygotowanie (tylko za pierwszym razem)

Na stronie **Start**:

- **Tłumaczenie · brak → Przygotuj** – pobiera model tłumaczenia dla wybranego języka (ok. minuty).
- **chiaki-ng · brak → Pobierz** – program do Remote Play, przez który komputer łączy się z PS5 (ok. 120 MB).

<a id="ctecka"></a>
## 4. Czytnik dla TV

1. **⚙ Ustawienia → Użycie → Czytnik dla TV** (w Windows domyślnie jest Gram na PC).
2. **PS5 · niesparowane → Sparuj** – 🔵 konto dla ReCaption (drugi użytkownik na PS5, zob. [poradnik do PS5](ps5.md#ucet)):
   zalogować się telefonem (także iPhone’em) przez kod QR, potem na PS5 pod 🔵 użytkownikiem **Settings → System →
   Remote Play → Pair Device** (w starszym systemie Link Device) i przepisać ośmiocyfrowy numer do ReCaption.
   Potem na PS5 wrócić na 🟢 konto do gry.
3. ReCaption na TV: z telefonem z Androidem według [LG](lg.md) / [Samsung](samsung.md); tylko z komputera
   [LG przez webOS Dev Manager](lg.md#pocitac) / [Samsung przez Apps2Samsung na komputer](samsung.md#pocitac).
4. Na TV uruchomić **ReCaption** i wybrać HDMI z PS5 – TV sam znajdzie komputer w sieci.
5. **Uruchomić.** Potem włączyć PS5 kontrolerem – komputer połączy się sam, PS5 sam nie budzi. Okno chiaki-ng może zostać
   za innymi oknami, tylko go **nie minimalizować** (zminimalizowane okno ReCaption zgłosi na ekranie Start z przyciskiem Przywróć okno).
   Dźwięk z komputera jest wyłączony.
6. Komputer nie może zasnąć: podłączony do zasilania, a w ReCaption **⚙ → Użycie → Nie usypiać PC podczas tłumaczenia · Tak** (dopóki trwa tłumaczenie,
   PC nie zaśnie, a ekran nie zgaśnie; po Zatrzymaj znowu obowiązują ustawienia Windows).

<a id="hrani"></a>
## 5. Gra bezpośrednio na komputerze

**⚙ → Użycie → Gram na PC** i przycisk **Graj**: gra działa w oknie chiaki-ng na komputerze 🟢 kontem do gry,
a tłumaczenie pojawia się w pasku nad oknem gry (⚙ → Wyjście: pasek na PC, TV albo jedno i drugie).

---

## Wspólne dla Windows i Maca

<a id="ucet"></a>
### Które konto PlayStation (według użycia)

Oba użycia mają własne sparowanie i własne konto – przełączenie w ⚙ → Użycie niczego nie usuwa.

| ⚙ → Użycie | Gdzie się gra | Konto przy parowaniu | Na PS5 przy parowaniu |
|---|---|---|---|
| **Czytnik dla TV** | na PS5, obraz kablem do TV | 🔵 **konto dla ReCaption** (drugi użytkownik na PS5, [poradnik](ps5.md#ucet)) | przełączyć na 🔵, Remote Play → Pair Device; potem z powrotem na 🟢 |
| **Gram na PC / na Macu** | w oknie chiaki-ng na komputerze | 🟢 **konto do gry** – drugie konto nie jest tu potrzebne | pod 🟢 użytkownikiem do gry Enable Remote Play i Pair Device |

- E-mail i hasło wpisuje się tylko na stronie Sony – w telefonie przez kod QR z okna ReCaption albo przyciskiem
  **Zaloguj w przeglądarce** na tym komputerze. Hasła nie wpisuje się ani do ReCaption, ani do chiaki-ng.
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
| Uprawnienia | zapora | Nagrywanie ekranu, Sieć lokalna |
| Zminimalizowane okno chiaki-ng | ReCaption rozpozna, przycisk Przywróć okno | nie rozpozna – okno zostawić otwarte |
| Klucz DeepL | szyfrowany przez Windows | Pęk kluczy |
| Nie usypiać podczas tłumaczenia | ⚙ → Nie usypiać PC (PC nie zaśnie, ekran nie zgaśnie) | ⚙ → Nie usypiać Maca (dodatkowo zostawić otwartą pokrywę) |
| Zapis gry do folderu | `zaznamy` obok folderu ReCaption | `~/Library/Application Support/ReCaptionTools/zaznamy` |
