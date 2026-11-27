---
lang: pl
---
# ReCaption na Maca (testowo)

Mac może być czytnikiem dla **TV LG lub Samsung** zamiast telefonu z Androidem – przydaje się zwłaszcza
przy iPhonie. Gra idzie z PS5 kablem do TV i gra się 🟢 kontem do gry jak zawsze. Mac łączy się z PS5
przez Remote Play 🔵 kontem dla ReCaption, czyta obraz, tłumaczy i gotowe zdania wysyła do ReCaption na TV.

Potrzebne: **Mac z Apple Silicon (M1 i nowsze), macOS 12 lub nowszy** w tej samej sieci domowej co PS5 i TV,
ok. 2 GB miejsca. Mac z procesorem Intel na razie nie.
Windows: **[ReCaption na komputer z Windows](pc.md)** – ta sama aplikacja, te same kroki.

<a id="stazeni"></a>
## 1. Pobrać i uruchomić

1. **ReCaption-Mac.dmg nie jest jeszcze dostępny do pobrania** – wersja na Maca jest dopiero przygotowywana. Link pojawi się tutaj, gdy będzie gotowa.
   <!-- after the first "mac" release restore: **[Download ReCaption-Mac.dmg](https://recaption.pages.dev/d/mac/ReCaption-Mac.dmg)**. -->
2. Otworzyć plik i **przeciągnąć ReCaption do folderu Aplikacje**, potem go tam uruchomić.
   Nowa wersja = pobrać i przeciągnąć ponownie, ustawienia zostają.
3. Aplikacja nie jest podpisana przez Apple, dlatego macOS za pierwszym razem ją odrzuci:
   **Ustawienia systemowe → Prywatność i ochrona →** na dole przy „ReCaption” **Otwórz mimo to**.
   (Starszy macOS: prawy przycisk na ReCaption → **Otwórz** → **Otwórz**.)

<a id="povoleni"></a>
## 2. Uprawnienia (tylko za pierwszym razem)

- **Sieć lokalna** i **połączenia przychodzące** – na pytanie macOS **Pozwól** (PS5 i TV są wyszukiwane w sieci domowej,
  TV i telefon łączą się z Makiem).
- **Nagrywanie ekranu** – bez niego Mac nie udostępni obrazu okna gry. Na stronie Start wiersz
  „Nagrywanie ekranu · brak uprawnienia” → **Zezwól**, w Ustawieniach systemowych włączyć ReCaption i otworzyć aplikację
  ponownie. Po pobraniu nowej wersji ReCaption uprawnienie trzeba nadać ponownie.

<a id="priprava"></a>
## 3. Przygotowanie (tylko za pierwszym razem)

Na stronie **Start**:

- **Tłumaczenie · brak → Przygotuj** – pobiera model tłumaczenia dla wybranego języka (ok. minuty).
- **chiaki-ng · brak → Pobierz** – program do Remote Play, przez który Mac łączy się z PS5.

<a id="ctecka"></a>
## 4. Czytnik dla TV

1. **⚙ Ustawienia → Użycie → Czytnik dla TV** (na Macu domyślne, zwykle nie ma czego zmieniać).
2. **PS5 · niesparowane → Sparuj** – 🔵 konto dla ReCaption (drugi użytkownik na PS5, zob. [poradnik do PS5](ps5.md#ucet)):
   zalogować się telefonem (także iPhone’em) przez kod QR, potem na PS5 pod 🔵 użytkownikiem **Settings → System →
   Remote Play → Pair Device** (w starszym systemie Link Device) i przepisać ośmiocyfrowy numer do ReCaption.
   Potem na PS5 wrócić na 🟢 konto do gry.
3. ReCaption na TV: z telefonem z Androidem według [LG](lg.md) / [Samsung](samsung.md); tylko z Maca
   [LG przez webOS Dev Manager](lg.md#pocitac) / [Samsung przez Apps2Samsung na komputer](samsung.md#pocitac).
4. Na TV uruchomić **ReCaption** i wybrać HDMI z PS5 – TV sam znajdzie Maca w sieci.
5. **Uruchomić.** Potem włączyć PS5 kontrolerem – Mac połączy się sam, PS5 sam nie budzi. Okno chiaki-ng może zostać
   za innymi oknami, tylko go **nie minimalizować** (zminimalizowanego okna Mac nie rozpozna i ReCaption go nie zgłosi).
   Dźwięk z Maca jest wyłączony.
6. Mac nie może zasnąć: podłączony do zasilania z otwartą pokrywą, a w ReCaption **⚙ → Użycie → Nie usypiać Maca podczas tłumaczenia · Tak**
   (dopóki trwa tłumaczenie, Mac nie zaśnie, a ekran nie zgaśnie; po Zatrzymaj znowu obowiązują ustawienia macOS).

<a id="hrani"></a>
## 5. Gra bezpośrednio na Macu

**⚙ → Użycie → Gram na Macu** i przycisk **Graj**: gra działa w oknie chiaki-ng na Macu 🟢 kontem do gry,
a tłumaczenie pojawia się w pasku nad oknem gry (⚙ → Wyjście: pasek na Macu, TV albo jedno i drugie).

---

## Wspólne dla Windows i Maca

- **[Które konto PlayStation (według użycia)](pc.md#ucet)** – czytnik dla TV 🔵 kontem dla ReCaption, gra na Macu
  🟢 kontem do gry; oba sparowania zostają obok siebie.
- **[Windows i Mac – czym się różnią](pc.md#rozdily)**.
