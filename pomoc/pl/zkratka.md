---
lang: pl
---
# iPhone: skrót „ReCaption” – bez kopiowania adresu

<p id="stav" style="font-weight:600"></p>

Przy logowaniu kontem 🔵 **dla ReCaption** Sony kończy na prawie pustej stronie „redirect”. Jej adres
trzeba by inaczej skopiować i wkleić. Ze skrótem wystarczy na tej stronie stuknąć **Udostępnij → ReCaption**,
a adres sam trafi do TV.

<a id="pridat"></a>
## 1. Dodać skrót (tylko raz)

<p id="icloud"></p>

Gdy przycisku powyżej brak, skrót tworzy się ręcznie (ok. minuty):

1. Otworzyć aplikację **Skróty** → **+** (nowy skrót) i nazwać go **ReCaption**.
2. Stuknąć **ⓘ** (szczegóły) → włączyć **Pokazuj w arkuszu udostępniania** → przyjmować tylko **adresy URL**.
3. Dodać czynność **Koduj URL** (URL Encode) – wejście: **Dane wejściowe skrótu**.
4. Dodać czynność **Otwórz URL** i jako adres wpisać
   `https://recaption.pages.dev/zkratka.html?u=`, a zaraz za nim wstawić zmienną **Zakodowany tekst**.
5. Gotowe – zapisać.

<a id="tv"></a>
## 2. Połączyć skrót z TV (tylko raz)

Na stronie **ReCaption · ustawienia TV** (kod QR na TV, Android TV) stuknąć **iPhone bez kopiowania:
skrót ReCaption**. Otworzy się ta strona, a u góry pojawi się „✔ TV zapisany”.

## 3. Przy logowaniu

1. Na stronie ReCaption stuknąć **Zaloguj się do PlayStation** i zalogować się 🔵 kontem dla ReCaption
   (nie 🟢 kontem do gry).
2. Na prawie pustej stronie „redirect” stuknąć **Udostępnij** (kwadrat ze strzałką) → **ReCaption**.
3. Otworzy się strona z TV, a konto zostanie zweryfikowane samo.

<script>
(function () {
  var KEY = 'recaption_tv';
  var stav = document.getElementById('stav');
  function q(name) {
    var m = new RegExp('[?&]' + name + '=([^&]+)').exec(location.search);
    return m ? decodeURIComponent(m[1]) : null;
  }
  function domaci(url) {
    // only the TV page on the home network (http://192.168.x.x:port/p/key) – the address is never sent anywhere else
    return /^http:\/\/(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)[0-9.]+:\d+\/p\/[A-Za-z0-9]+$/.test(url || '');
  }
  var store = null;
  try { store = window.localStorage; } catch (e) {}
  var tv = q('tv');
  if (tv && domaci(tv)) {
    try { store.setItem(KEY, tv); } catch (e) {}
    stav.textContent = '✔ TV zapisany – skrót wyśle teraz adres do niego.';
  }
  var u = q('u');
  if (u) {
    var saved = null;
    try { saved = store.getItem(KEY); } catch (e) {}
    if (saved && domaci(saved) && u.indexOf('code=') >= 0) {
      stav.textContent = '⏳ Wysyłanie do TV…';
      location.replace(saved + '?u=' + encodeURIComponent(u));
    } else if (!saved) {
      stav.textContent = '○ Skrót jeszcze nie zna TV – najpierw krok 2.';
    } else {
      stav.textContent = '○ To nie jest adres strony „redirect”.';
    }
  }
  // link to the ready-made shortcut on iCloud – the owner fills it in once it exists
  var ICLOUD = '';
  if (ICLOUD) document.getElementById('icloud').innerHTML = '<a href="' + ICLOUD + '"><b>➕ Dodać skrót ReCaption</b></a>';
})();
</script>
