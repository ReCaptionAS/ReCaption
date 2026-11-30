---
lang: pl
---
# Polityka prywatności – ReCaption

Obowiązuje od 27.11.2026 dla aplikacji ReCaption na TV, na Androidzie (telefon, tablet, przystawka z Android TV) i na komputerze
(Windows, Mac). ReCaption jest bezpłatny, nie ma reklam, nie ma własnych kont ani logowania i niczego nie sprzedaje.

<a id="tv"></a>
## Aplikacja ReCaption na TV

- **Nie zbiera danych osobowych** i niczego nie wysyła do internetu. Nie ma reklam ani analityki.
- Łączy się **tylko z siecią domową**: na porcie 8787 szuka aplikacji ReCaption w telefonie, przystawce lub komputerze
  gracza i odbiera od niej gotowe przetłumaczone zdania oraz wygląd paska.
- **Obraz z wejścia HDMI tylko wyświetla** – nie odczytuje go, nie zapisuje ani nigdzie nie wysyła.
- Na TV zapamiętuje tylko ustawienia: wejście HDMI, język aplikacji i wygląd napisów.
- Aplikacji w telefonie / komputerze wysyła krótki dziennik techniczny (uruchomienie, wersja, model TV, stan połączenia,
  przy napisach tylko ich długość – **nigdy tekst**). Pozostaje on w urządzeniu gracza, a do twórcy trafia tylko
  w zgłoszeniu (zob. niżej).

<a id="ctecka"></a>
## Aplikacja ReCaption w telefonie, przystawce lub komputerze

**Czytanie i tłumaczenie odbywa się w urządzeniu.** Obraz gry jest odczytywany i tłumaczony w urządzeniu gracza, zrzuty ekranu
nigdzie nie trafiają (wyjątki niżej, zawsze tylko na polecenie gracza).

**Konto PlayStation / Xbox.** Logowanie odbywa się bezpośrednio na stronach Sony / Microsoftu. ReCaption zapisuje tylko
numer konta i nazwę gracza (przy Xboxie dane odświeżania logowania, zaszyfrowane w urządzeniu). Hasła nie widzi ani nie zapisuje.

**Połączenie z konsolą** odbywa się przez Remote Play / granie zdalne w sieci domowej (przy Xboxie przez usługi Microsoftu).

**Pakiety językowe do tłumaczenia offline** są pobierane od Google (ML Kit). Tekst napisów przy tłumaczeniu offline
nigdzie nie jest wysyłany.

**DeepL (opcjonalnie).** Gdy gracz wpisze własny klucz DeepL i go włączy, rozpoznany tekst napisów jest wysyłany do tłumaczenia
do DeepL (DeepL SE, Niemcy) zgodnie z jego warunkami. Klucz jest przechowywany w urządzeniu w postaci zaszyfrowanej.

**Anonimowy licznik użytkowników.** Podczas tłumaczenia najwyżej raz na 10 minut i przy otwarciu aplikacji najwyżej raz
na 6 godzin na serwer ReCaption trafia: losowy numer instalacji (niepowiązany z osobą ani urządzeniem), wersja
aplikacji, rodzaj urządzenia (telefon / TV / PC / Mac), a jeśli są znane: typ telewizora, czy DeepL jest włączony,
język tłumaczenia, czy wybrano grę, najdalszy osiągnięty krok kreatora, kilka włączonych opcji i nazwy zmienionych
ustawień (bez wartości). Służy tylko do ustalenia, ile osób używa aplikacji i gdzie kończą konfigurację.

**Teksty z gry (zbieranie dla lepszego tłumaczenia).** Domyślnie włączone, tylko przy grach z profilem; można w każdej chwili wyłączyć w Ustawienia
→ Czytanie i tłumaczenie → Zbieranie kwestii z gry (wyłączenie usuwa też wszystko zebrane w urządzeniu). Od czasu do czasu wysyłane są angielskie
teksty, które pokazała gra (napisy, polecenia, zadania, menu, wskazówki, teksty telefonu w grze), z rodzajem tekstu, imieniem mówiącego
z napisu wraz z kolorem, kolorową częścią zadania, grą, językiem napisów, liczbą wystąpień i kolejnością w rozmowie. Do wysyłki dołączana jest tylko wersja aplikacji – żadnych
danych o urządzeniu ani telewizorze. Bez zrzutów ekranu, dźwięku, tłumaczeń, kont i imienia gracza.
Służy do dokładniejszego tłumaczenia gier; na serwerze są usuwane po 30 dniach.

**Zgłoszenia błędów.**

- *Wysłać do twórcy* (przycisk): gracz sam wysyła zgłoszenie o stanie aplikacji (wersja, model urządzenia i TV, stan
  połączenia, dziennik zdarzeń aplikacji), ewentualnie z pakietem zrzutów ekranu z gry, jeśli sam je nagrał i wybrał,
  oraz z opisem, który sam napisze.
- *Automatyczne zgłaszanie wybranych błędów* – zob. niżej.
- Przed wysłaniem ze zgłoszenia usuwane są klucze, dane logowania, numery kont i PIN. Zgłoszenia są na serwerze
  usuwane najpóźniej po 30 dniach.
- *Odpowiedź dewelopera:* aplikacja pamięta kody ostatnio wysłanych zgłoszeń (najwyżej 30, przez 60 dni) i po otwarciu
  najwyżej raz na 30 minut pyta serwer, czy deweloper na nie odpowiedział. Wysyłane są tylko te kody – żadne inne
  dane; deweloper nie ma żadnego kontaktu do gracza. Odpowiedź jest usuwana z serwera po 60 dniach.

<a id="automaticke"></a>
**Automatyczne zgłoszenia błędów.** Aby dało się naprawić także błędy, o których gracz nie wie albo ich nie zgłasza, aplikacja przy wybranych
błędach sama wysyła krótki techniczny zapis błędu. Domyślnie włączone, wyłącza się w Ustawienia → Eksperymentalne → Debugowanie
i zgłoszenia → Automatyczne zgłaszanie wybranych błędów.

- *Kiedy:* awaria aplikacji, zawieszenie aplikacji, awaria części odpowiedzialnej za połączenie z konsolą (awarię i zawieszenie wykrywa się dopiero przy następnym
  uruchomieniu), zablokowane czytanie napisów i powtarzające się zerwania połączenia z konsolą.
- *Jak często:* awaria i zawieszenie od razu, co najmniej 10 minut od poprzedniego zgłoszenia, najwyżej 6 dziennie; ten sam błąd (to samo miejsce
  w kodzie) najwyżej raz dziennie. Zablokowane czytanie i zerwania połączenia najwyżej raz dziennie, ten sam rodzaj najwyżej raz w tygodniu.
- *Co jest wysyłane (nic więcej):* rodzaj błędu i czas; wersja aplikacji; wersja systemu (Android / iOS); model urządzenia
  (np. „Pixel 8”, „iPhone15,2”); typ TV (Android TV / LG / Samsung, bez modelu TV); zapis błędu (miejsca w kodzie
  aplikacji, w których wystąpił błąd, i techniczny komunikat o błędzie); co najwyżej ostatnie 50 technicznych wierszy dziennika aplikacji
  (połączenie z konsolą, sieć, dekoder wideo, szybkość czytania, pamięć); wariant aplikacji (telefon / TV), typ procesora i używany dekoder wideo; po awarii dodatkowo co najwyżej 40 takich wierszy tuż przed awarią.
- *Co nie jest wysyłane:* nazwa konsoli, TV ani konta, numery kont, adresy w sieci (IP, MAC), dane logowania i klucze,
  teksty z gry i napisy, gra, ustawienia, zrzuty ekranu ani żaden opis. Wiersze dziennika, które mogłyby zawierać takie dane,
  są pomijane w całości, pozostałe są przed wysłaniem jeszcze raz sprawdzane, a nazwy i adresy są w nich ukrywane.
- *Komu i na jak długo:* tylko na serwer zgłoszeń ReCaption (Cloudflare), widzi go tylko twórca; usuwany najpóźniej
  po 30 dniach. Służy tylko do naprawy błędów.

**Lista gier i aktualizacje.** Aplikacja pobiera z serwera ReCaption listę obsługiwanych gier i sprawdza
nową wersję. Wysyłane jest tylko zwykłe żądanie bez danych o graczu.

**Gdzie są dane.** Serwer ReCaption działa na Cloudflare (Cloudflare, Inc.); pliki aplikacji są pobierane z GitHuba
i Cloudflare. Te usługi, jak każda strona internetowa, widzą adres IP, z którego przyszło żądanie. Dane nie są sprzedawane ani
przekazywane innym podmiotom.

<a id="prava"></a>
## Prawa i kontakt

Aby dowiedzieć się, jakie dane ma ReCaption, albo je usunąć: zbieranie tekstów z gry wyłącza się i usuwa w Ustawieniach,
licznik działa tylko z losowym numerem. Inne pytania: [ReCaptionAS@gmail.com](mailto:ReCaptionAS@gmail.com).

Aplikacja nie jest produktem firm Sony Interactive Entertainment ani Microsoft.

---
*[Wersja czeska →](../soukromi.md)*
