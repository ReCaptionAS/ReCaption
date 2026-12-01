---
lang: pl
---
# ReCaption na Maca (testowo)

Mac może być czytnikiem dla **TV LG lub Samsung** zamiast telefonu z Androidem – przydaje się zwłaszcza
z iPhonem. Gra idzie z PS5 kablem do TV i gra się 🟢 kontem do gry jak zawsze. Mac łączy się z PS5
przez Remote Play 🔵 kontem dla ReCaption, czyta obraz, tłumaczy i gotowe zdania wysyła do ReCaption na TV.
Można też grać bezpośrednio na Macu (bez TV).

Potrzebne: **Mac z Apple Silicon (M1 i nowsze), macOS 12 lub nowszy** w tej samej sieci domowej co PS5 i TV,
ok. 2 GB miejsca. Mac z procesorem Intel na razie nie. Tylko PS5 (Xbox na razie nie).
Windows: **[ReCaption na komputer z Windows](pc.md)** – ta sama aplikacja (wersja 0.8), te same kroki.
Krok po kroku: **[przewodnik konfiguracji – Mac](../pruvodce.html?lang=pl#tv=lg&na=pc&ko=ps5&os=mac)**.

<a id="stazeni"></a>
## 1. Pobrać i uruchomić

1. **[Pobierz ReCaption-Mac.dmg](https://recaption.pages.dev/stahnout/mac)**.
2. Otworzyć plik i **przeciągnąć ReCaption do folderu Aplikacje**, potem tam go uruchomić.
   Nowa wersja: Start pokaże „ReCaption · nowa …” z przyciskiem **Pobierz** – przeciągnąć ponownie do Aplikacji
   (zastąpić), ustawienia zostają.
3. Aplikacja nie jest podpisana przez Apple, dlatego macOS za pierwszym razem ją odrzuci:
   **Ustawienia systemowe → Prywatność i ochrona →** na dole przy „ReCaption” **Otwórz mimo to**.
   (Starszy macOS: prawy przycisk na ReCaption → **Otwórz** → **Otwórz**.)

<a id="povoleni"></a>
## 2. Uprawnienia (tylko za pierwszym razem)

- **Sieć lokalna** i **połączenia przychodzące** – na pytanie macOS **Pozwól** (PS5 i TV są wyszukiwane w sieci domowej,
  TV i telefon łączą się z Makiem).
- **Nagrywania ekranu** czytnik dla TV ani gra na Macu nie potrzebują – ReCaption sam łączy się z PS5.
  Potrzebuje go tylko opcja **⚙ → Gra działa w · Inny program** (czytanie okna innej aplikacji): Start pokaże wtedy
  „Nagrywanie ekranu · brak uprawnienia” → **Zezwól**, w Ustawieniach systemowych włączyć ReCaption i otworzyć aplikację
  ponownie. Po pobraniu nowej wersji ReCaption uprawnienie daje się ponownie.

<a id="priprava"></a>
## 3. Przygotowanie (tylko za pierwszym razem)

Przy pierwszym uruchomieniu prowadzi przewodnik w aplikacji (Język → Użycie → Przygotowanie → …). Potem na stronie **Start**:

- **Tłumaczenie · brak → Przygotuj** – pobiera model tłumaczenia dla wybranego języka (ok. minuty).
  Połączenie z PS5 jest w aplikacji, nic więcej się nie pobiera.

<a id="ctecka"></a>
## 4. Czytnik dla TV

1. **⚙ Ustawienia → Użycie → Czytnik dla TV** (na Macu domyślne, zwykle nie ma czego zmieniać).
2. **PS5 · niesparowane → Sparuj** – 🔵 konto dla ReCaption (drugi użytkownik na PS5, zob. [poradnik do PS5](ps5.md#ucet)):
   zalogować się telefonem (także iPhonem) przez kod QR, potem na PS5 pod 🔵 użytkownikiem **Ustawienia → System →
   Remote Play → Sparuj urządzenie** (w starszym systemie Połącz urządzenie) i ośmiocyfrowy numer przepisać do ReCaption.
   Potem na PS5 z powrotem na 🟢 konto do gry.
3. ReCaption na TV:
   - **LG prosto z Maca:** ⚙ → Telewizor LG → **Wgraj ReCaption do TV LG** (albo przycisk na Start). Okno przeprowadzi
     przez tryb dewelopera i Key Server w TV, adres TV znajdzie samo, wystarczy przepisać **Passphrase** z aplikacji Developer Mode
     → **Wgraj do TV**. Opcja **Przedłużaj tryb dewelopera** przedłuży go potem raz dziennie (Mac musi choć czasem działać).
     Droga zapasowa: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung na komputer](samsung.md#pocitac) (w **Host PC IP** w TV adres Maca: Ustawienia systemowe →
     Wi‑Fi → przy sieci **Szczegóły** → TCP/IP → **Adres IP**), albo z telefonu z Androidem według [Samsung](samsung.md).
4. Na TV uruchomić **ReCaption** i wybrać HDMI z PS5 – TV sam znajdzie Maca w sieci.
5. **Uruchomić.** Potem włączyć PS5 kontrolerem – Mac połączy się sam, PS5 sam nie budzi (można włączyć
   ⚙ → **Budź PlayStation**). Obraz z PS5 nie jest pokazywany na Macu, czytane są z niego tylko napisy.
   Gdy PS5 chce kod konta (4 cyfry), zapyta okno ReCaption.
6. Mac nie może zasnąć: podłączony do zasilania z otwartą pokrywą, a w ReCaption **⚙ → Użycie → Nie usypiać Maca podczas tłumaczenia · Tak**
   (dopóki trwa tłumaczenie, Mac nie zaśnie i ekran nie zgaśnie; po Zatrzymaj obowiązują znowu ustawienia macOS).

Na Start: **❚❚ Wstrzymaj** (tłumaczenie stoi, połączenie z PS5 i TV zostaje) i **≡ Napisy do czytania** (wszystkie kwestie po kolei).

<a id="hrani"></a>
## 5. Gra bezpośrednio na Macu

**⚙ → Użycie → Gram na Macu** i przycisk **Graj**: gra działa w oknie ReCaption na Macu 🟢 kontem do gry, z dźwiękiem
(⚙ → Głośność gry), a tłumaczenie pojawia się w pasku nad oknem gry (⚙ → Wyjście: pasek na Macu, TV albo jedno i drugie).
Kontroler DualSense, DualShock 4 lub Xbox (kablem albo przez Bluetooth: Ustawienia systemowe → Bluetooth; na pytanie macOS
o Bluetooth **Pozwól**), albo klawiatura: WASD lewa gałka, strzałki krzyżak, IJKL prawa gałka, Enter ×, Backspace ○,
Q □, E △, Tab touchpad, P przycisk PS. **⌃⌘F** lub dwuklik = pełny ekran.

Gra na Macu jest na razie mało wypróbowana – gdy coś nie działa, pomoże zgłoszenie (niżej).

---

## Wspólne dla Windows i Maca

- **[Które konto PlayStation (według użycia)](pc.md#ucet)** – czytnik dla TV 🔵 kontem dla ReCaption, gra na Macu
  🟢 kontem do gry; oba sparowania zostają obok siebie (⚙ → **Konta PlayStation**).
- **[Gdy coś nie działa](pc.md#hlaseni)** – ⚙ → O aplikacji → **Wyślij do dewelopera**.
- **[Windows i Mac – czym się różnią](pc.md#rozdily)**.
