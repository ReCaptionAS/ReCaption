---
lang: sk
---
# iPhone: skratka „ReCaption“ – bez kopírovania adresy

<p id="stav" style="font-weight:600"></p>

Pri prihlásení účtom 🔵 **pre ReCaption** skončí Sony na skoro prázdnej stránke „redirect“. Jej adresa
by sa inak musela skopírovať a vložiť. So skratkou stačí na tej stránke ťuknúť na **Zdieľať → ReCaption**
a adresa príde do TV sama.

<a id="pridat"></a>
## 1. Pridať skratku (len raz)

<p id="icloud"></p>

Keď tlačidlo vyššie chýba, skratka sa vytvorí ručne (asi minúta):

1. Otvoriť aplikáciu **Skratky** (Shortcuts) → **+** (nová skratka) a pomenovať ju **ReCaption**.
2. Ťuknúť na **ⓘ** (podrobnosti) → zapnúť **Zobraziť v hárku zdieľania** (Show in Share Sheet) → prijímať len **URL adresy**.
3. Pridať akciu **Zakódovať URL** (URL Encode) – vstup: **Vstup skratky** (Shortcut Input).
4. Pridať akciu **Otvoriť URL** (Open URL) a ako adresu napísať
   `https://recaption.pages.dev/zkratka.html?u=` a za ňu vložiť premennú **Zakódovaný text** (Encoded Text).
5. Hotovo – uložiť.

<a id="tv"></a>
## 2. Prepojiť skratku s TV (len raz)

Na stránke **ReCaption · nastavenie TV** (štvorček v TV, Android TV) ťuknúť na **iPhone bez kopírovania:
skratka ReCaption**. Otvorí sa táto stránka a hore sa ukáže „✔ TV je uložená“.

## 3. Pri prihlásení

1. Na stránke ReCaption ťuknúť na **Prihlásiť sa do PlayStation** a prihlásiť sa 🔵 účtom pre ReCaption
   (nie 🟢 herným).
2. Na skoro prázdnej stránke „redirect“ ťuknúť na **Zdieľať** (štvorček so šípkou) → **ReCaption**.
3. Otvorí sa stránka z TV a účet sa overí sám.

<script>
(function () {
  var KEY = 'recaption_tv';
  var stav = document.getElementById('stav');
  function q(name) {
    var m = new RegExp('[?&]' + name + '=([^&]+)').exec(location.search);
    return m ? decodeURIComponent(m[1]) : null;
  }
  function domaci(url) {
    // len stránka z TV v domácej sieti (http://192.168.x.x:port/p/kluc) – nikam inam adresu nepošleme
    return /^http:\/\/(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)[0-9.]+:\d+\/p\/[A-Za-z0-9]+$/.test(url || '');
  }
  var store = null;
  try { store = window.localStorage; } catch (e) {}
  var tv = q('tv');
  if (tv && domaci(tv)) {
    try { store.setItem(KEY, tv); } catch (e) {}
    stav.textContent = '✔ TV je uložená – skratka teraz pošle adresu do nej.';
  }
  var u = q('u');
  if (u) {
    var saved = null;
    try { saved = store.getItem(KEY); } catch (e) {}
    if (saved && domaci(saved) && u.indexOf('code=') >= 0) {
      stav.textContent = '⏳ Posielam do TV…';
      location.replace(saved + '?u=' + encodeURIComponent(u));
    } else if (!saved) {
      stav.textContent = '○ Skratka ešte nepozná TV – najprv krok 2.';
    } else {
      stav.textContent = '○ To nie je adresa stránky „redirect“.';
    }
  }
  // odkaz na hotovú skratku z iCloudu – doplní ho majiteľ, keď ju vytvorí
  var ICLOUD = '';
  if (ICLOUD) document.getElementById('icloud').innerHTML = '<a href="' + ICLOUD + '"><b>➕ Pridať skratku ReCaption</b></a>';
})();
</script>
