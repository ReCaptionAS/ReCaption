---
lang: pl
---
# Zacząć z ReCaption

ReCaption czyta angielskie napisy z gry na PlayStation 5 (albo Xboxie), tłumaczy je i pokazuje w pasku nad obrazem.
Po odpowiedzi na dwa pytania pojawią się tylko kroki, które dotyczą danego zestawu – podzielone tak samo jak w kreatorze
aplikacji, przy każdym krótkie wideo.

<style>
.volby{display:flex;flex-wrap:wrap;gap:8px;margin:8px 0 18px}
.volby button{font:600 16px system-ui,sans-serif;padding:10px 14px;border-radius:10px;border:2px solid #d0d7de;background:#f6f8fa;cursor:pointer}
.volby button.on{border-color:#f2c14e;background:#fff5d6}

/* steps as in the app (same as index.html) */
.kroky{list-style:none;margin:0;padding:0;display:grid;gap:14px;counter-reset:k}
.krok{display:grid;grid-template-columns:auto 1fr 220px;gap:18px;align-items:center;background:var(--karta,#1a1f2b);border:1px solid var(--cara,#2a3142);border-radius:16px;padding:16px 18px;counter-increment:k}
.krok:before{content:counter(k);display:grid;place-items:center;width:38px;height:38px;border-radius:50%;background:rgba(242,193,78,.14);color:var(--zluta,#f2c14e);font-weight:800;flex-shrink:0}
.krok h4{margin:0 0 4px;font-size:17px}
.krok p{margin:0;color:var(--slaby,#9aa3b5)!important;font-size:15px}
.krok .kde{display:inline-block;font-size:12px;font-weight:600;color:#b9c4da;background:#263045;border-radius:99px;padding:1px 8px;margin-left:6px;vertical-align:middle}
.krok .klip{position:relative;display:block;aspect-ratio:16/9;border-radius:10px;overflow:hidden;background:#000 center/cover;border:1px solid var(--cara,#2a3142)}
.krok .klip:after{content:"▶";position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);width:38px;height:38px;border-radius:50%;background:rgba(242,193,78,.95);color:#1a1300;display:grid;place-items:center;font-size:13px;padding-left:3px}
.krok .klip span{position:absolute;right:6px;bottom:5px;font-size:12px;font-weight:600;background:rgba(0,0,0,.7);border-radius:5px;padding:0 6px;color:#fff}
.krok .bez{color:var(--slaby,#9aa3b5);font-size:13px;text-align:center}
@media (max-width:720px){.krok{grid-template-columns:auto 1fr}.krok .klip,.krok .bez{grid-column:1/-1}}
.krok a.maly{display:inline-block;margin-top:6px;font-size:14px;font-weight:600;text-decoration:none}
.vybrano-popis{color:var(--slaby,#9aa3b5);margin:0 0 18px}
.vybrano-pozn{color:var(--slaby,#9aa3b5);font-size:14px;margin:14px 0 0}

/* video player */
.prehravac{position:fixed;inset:0;z-index:50;background:rgba(0,0,0,.86);display:grid;place-items:center;padding:16px}
.prehravac[hidden]{display:none}
.prehravac-obal{position:relative;width:min(1000px,100%)}
.prehravac video{width:100%;max-height:80vh;border-radius:12px;background:#000;display:block}
.prehravac-nazev{color:#fff;font-weight:600;margin-top:10px}
.zavrit{position:absolute;right:0;top:-46px;width:38px;height:38px;border-radius:50%;border:0;background:#1a1f2b;color:#eef1f6;font-size:18px;cursor:pointer}
</style>

**Kolejność w aplikacji:** kreator ReCaption zawsze zaczyna się od kroku **Języki** (Język aplikacji, Tłumaczyć z, Język tłumaczenia),
potem **Urządzenie i TV**, **Konsola**, **Tłumaczenie**, (dla Android TV) **Wyświetlanie napisów** i **Połączenie**. Tutaj wystarczy
odpowiedzieć, jaki TV się konfiguruje i na czym.

**Najpierw na PS5:** ReCaption łączy się z PS5 **🔵 drugim kontem** (kontem dla ReCaption), nie 🟢 kontem do gry.
Założyć je i włączyć pod nim Remote Play: [poradnik do PS5](ps5.md#ucet) (ok. 5 minut). Xbox: [poradnik do Xboxa](xbox.md).

**1. Jaki TV skonfigurować?**
<div class="volby" id="tv">
<button data-v="atv">Android TV / Google TV<br><small>Sony, Philips, TCL, Chromecast, Shield…</small></button>
<button data-v="lg">LG (webOS)</button>
<button data-v="samsung">Samsung (Tizen)</button>
</div>

**2. Na czym konfigurować?**
<div class="volby" id="na">
<button data-v="pc">💻 Komputer</button>
<button data-v="android">📱 Telefon z Androidem</button>
<button data-v="iphone">📱 iPhone</button>
<button data-v="tv"><!--f:na_ovladac-->📺 Tylko pilot TV<!--/f--></button>
</div>

<p id="vyber" style="color:#57606a">Wystarczy wybrać obie rzeczy powyżej.</p>

<div id="vysledek"></div>

<div class="prehravac" id="prehravac" hidden>
  <div class="prehravac-obal">
    <button class="zavrit" aria-label="Zamknij">✕</button>
    <video id="prehravac-video" controls playsinline preload="none"></video>
    <div class="prehravac-nazev" id="prehravac-nazev"></div>
  </div>
</div>

<script>
(function () {
  // Steps as in the app (core/VideoSteps): clips pomoc/videa/krok-…-en.mp4 (Polish uses the English videos), durations from videa/kroky.json.
  // This object mirrors KROKY in index.html, only split into the individual setup-guide steps and
  // worded by what you set up with (phone / computer / iPhone / just the TV remote).
  var DELKY = {}, JENCS = [];   // clips only in Czech for now (kroky.json "jen_cs") – shown in Czech
  function vj(id) { return JENCS.indexOf(id) < 0 ? 'en' : 'cs'; }

  var CESTY = [
    { tv: ['atv'], na: ['pc'], nazev: 'Android TV + 💻 komputer',
      popis: 'ReCaption działa bezpośrednio na telewizorze. Konfiguruje się go z komputera w tej samej sieci – adres pokaże TV.',
      kroky: [
        { n: 'ReCaption na TV', kde: 'TV', t: 'Na TV aplikacja <b>Downloader</b> i kod <b>7251949</b> – <a href="android-tv.html#downloader">poradnik krok po kroku</a>. (Narzędziem <code>adb</code>: <code>adb connect &lt;adres TV&gt;</code> i <code>adb install ReCaption-TV.apk</code>.)', v: 'krok-instalace-downloader' },
        { n: 'Języki', kde: 'TV', t: 'Kreator zaczyna się od języków, a pod nimi są opcje <b><!--f:na_telefon-->📱 Pomocnik w telefonie z Androidem<!--/f--></b> (zalecane), <b><!--f:na_jine-->🌐 Strona w przeglądarce<!--/f--></b> i <b><!--f:na_ovladac-->📺 Tylko pilot TV<!--/f--></b>.', v: 'krok-jazyky' },
        { n: 'Konfiguracja z komputera', kde: 'komputer', t: 'W tej samej sieci otworzyć w przeglądarce adres, który TV pokazuje pod kodem QR (💻 http://192.168…). Na stronie: 1 · logowanie 🔵 kontem dla ReCaption (skopiować adres prawie pustej strony „redirect” i wkleić go z powrotem na stronie ReCaption), 2 · ośmiocyfrowy numer z PS5, 3 · klucz DeepL (opcjonalnie). TV sparuje się sam, a lista na TV zostanie odhaczona.' },
        { n: 'Tłumaczenie offline', kde: 'TV', t: 'Dalej na TV → pobrać język → Lepsze tłumaczenie (DeepL, można pominąć).', v: 'krok-preklad' },
        { n: 'Wyświetlanie napisów', kde: 'TV', t: 'Otworzyć ustawienia telewizora → Accessibility → ReCaption TV → włączyć, potem przyciskiem Wstecz wrócić do aplikacji (<a href="android-tv.html#zobrazeni">gdzie to znaleźć</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Grać', kde: 'PS5', t: 'Na PS5 przełączyć się z powrotem na 🟢 konto do gry, TV ustawić na wejście HDMI z PS5, w grze włączyć angielskie napisy i w ReCaption nacisnąć Uruchomić tłumaczenie.' }
      ] },
    { tv: ['atv'], na: ['android'], nazev: 'Android TV + 📱 Android',
      popis: 'ReCaption na TV i w telefonie – telefon pomaga tylko w konfiguracji i logowaniu.',
      kroky: [
        { n: 'ReCaption w telefonie', kde: 'telefon', t: '<a href="https://recaption.pages.dev/stahnout/telefon">Pobrać ReCaption.apk</a> i zainstalować (<a href="telefon.html#android">zezwolić na instalację</a>). Telefon otworzy <b>Logowanie dla telewizora</b> (pomocnika).' },
        { n: 'ReCaption na TV z telefonu', kde: 'telefon + TV', t: 'W pomocniku na dole karty przycisk <b>Wgrać ReCaption do Android TV</b> – na TV jednorazowo włączyć debugowanie przez sieć i potwierdzić „Allow debugging?” (<a href="android-tv.html#telefon">poradnik</a>). Albo bez telefonu przez <a href="android-tv.html#downloader">Downloader</a>.' },
        { n: 'Języki', kde: 'TV', t: 'Wybrać <b><!--f:na_telefon-->📱 Pomocnik w telefonie z Androidem<!--/f--></b> → zeskanować kod QR aparatem telefonu → w „Jak kontynuować?” wybrać <b>W aplikacji ReCaption</b> (nic się nie kopiuje, numer z PS5 odczytuje się kamerą) albo <b>Kontynuować w przeglądarce</b>.', v: 'krok-jazyky' },
        { n: 'Tłumaczenie offline', kde: 'TV', t: 'Dalej na TV → pobrać język → Lepsze tłumaczenie (DeepL, można pominąć).', v: 'krok-preklad' },
        { n: 'Wyświetlanie napisów', kde: 'TV', t: 'Accessibility → ReCaption TV → włączyć (<a href="android-tv.html#zobrazeni">gdzie to znaleźć</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Grać', kde: 'PS5', t: 'Na PS5 z powrotem na 🟢 konto do gry, TV na wejściu HDMI z PS5.' }
      ] },
    { tv: ['atv'], na: ['iphone'], nazev: 'Android TV + 📱 iPhone',
      popis: 'ReCaption na iPhone’a nie jest tu potrzebny – iPhone pomaga tylko w logowaniu.',
      kroky: [
        { n: 'ReCaption na TV', kde: 'TV', t: 'Aplikacja <b>Downloader</b> na TV i kod <b>7251949</b> – <a href="android-tv.html#downloader">poradnik</a>.', v: 'krok-instalace-downloader' },
        { n: 'Języki', kde: 'TV', t: 'Wybrać <b><!--f:na_jine-->🌐 Strona w przeglądarce<!--/f--></b> → zeskanować kod QR Aparatem iPhone’a (ta sama sieć Wi-Fi). W Safari otworzy się strona <b>ReCaption · ustawienia TV</b>.', v: 'krok-jazyky' },
        { n: 'Logowanie i PS5', kde: 'iPhone', t: 'Logowanie 🔵 kontem dla ReCaption (na stronie „redirect” stuknąć w adres → <b>Kopiuj</b> → z powrotem na kartę ReCaption), numer z PS5 (przytrzymać palec w polu → <b>Skanuj tekst</b>) i klucz DeepL. Bez kopiowania adresu „redirect”: <a href="zkratka.html">skrót ReCaption na iPhone’a</a>.' },
        { n: 'Tłumaczenie offline', kde: 'TV', t: 'Dalej na TV → pobrać język → Lepsze tłumaczenie (DeepL, można pominąć).', v: 'krok-preklad' },
        { n: 'Wyświetlanie napisów', kde: 'TV', t: 'Accessibility → ReCaption TV → włączyć (<a href="android-tv.html#zobrazeni">gdzie to znaleźć</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Grać', kde: 'PS5', t: 'Na PS5 z powrotem na 🟢 konto do gry, TV na wejściu HDMI z PS5.' }
      ] },
    { tv: ['atv'], na: ['tv'], nazev: 'Android TV + 📺 tylko pilot',
      popis: 'Bez telefonu i komputera – cały kreator (<!--f:kroky_atv-->6 kroków<!--/f-->) da się przejść pilotem TV.',
      kroky: [
        { n: 'ReCaption na TV', kde: 'TV', t: 'Aplikacja <b>Downloader</b> i kod <b>7251949</b> – <a href="android-tv.html#downloader">poradnik</a>.', v: 'krok-instalace-downloader' },
        { n: 'Języki', kde: 'TV', t: 'Zostawić <b>Konfigurację bezpośrednio na TV</b> i Dalej.', v: 'krok-jazyky' },
        { n: 'Konsola', kde: 'TV', t: 'Wybrać PlayStation albo Xbox.', v: 'krok-konzole' },
        { n: 'Tłumaczenie offline', kde: 'TV', t: 'Pobrać język i Lepsze tłumaczenie (DeepL, można pominąć).', v: 'krok-preklad' },
        { n: 'Wyświetlanie napisów', kde: 'TV', t: 'Accessibility → ReCaption TV → włączyć (<a href="android-tv.html#zobrazeni">gdzie to znaleźć</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Podłączenie PlayStation', kde: 'PS5 + telefon', t: 'Tylko do logowania 🔵 kontem PlayStation potrzebny jest raz telefon lub komputer (Sony nie pozwala logować się na TV) – TV pokaże kod QR, telefon zeskanuje go aparatem. Ośmiocyfrowy numer z PS5.', v: 'krok-pripojeni-android-ps', ps5: true },
        { n: 'Grać', kde: 'PS5', t: 'Uruchomić tłumaczenie na ekranie Start, na PS5 z powrotem na 🟢 konto do gry, TV na wejściu HDMI z PS5.' }
      ] },
    { tv: ['lg'], na: ['android'], nazev: 'LG + 📱 Android',
      popis: 'Telewizor LG sam nie odczyta obrazu gry – ReCaption w telefonie czyta i tłumaczy, a gotowe zdania wysyła do TV.',
      kroky: [
        { n: 'ReCaption w telefonie', kde: 'telefon', t: '<a href="https://recaption.pages.dev/stahnout/telefon">Pobrać ReCaption.apk</a> i zainstalować (<a href="telefon.html#android">zezwolić na instalację</a>).' },
        { n: 'Developer Mode na TV LG', kde: 'TV', t: 'Za darmo, raz: konto deweloperskie LG, aplikacja <b>Developer Mode</b> na TV, <b>Dev Mode Status</b> i <b>Key Server</b> – <a href="lg.html">poradnik</a>.' },
        { n: 'Logowanie dla telewizora', kde: 'telefon', t: 'W pomocniku wybrać <b>Czytać dla telewizora</b> – otworzy się kreator (<!--f:kroky_ctecka-->5 kroków<!--/f-->).' },
        { n: 'Języki', kde: 'telefon', t: 'Język aplikacji, z czego tłumaczyć, na co tłumaczyć.', v: 'krok-jazyky-lg' },
        { n: 'Urządzenie i TV', kde: 'telefon + TV', t: 'W kroku Telewizor przycisk <b>Zainstalować ReCaption na telewizorze LG</b> (adres i Passphrase odczytuje się kamerą z ekranu TV).', v: 'krok-zarizeni-lg' },
        { n: 'Konsola', kde: 'telefon', t: 'Wybrać PlayStation albo Xbox.', v: 'krok-konzole-lg' },
        { n: 'Tłumaczenie offline', kde: 'telefon', t: 'Pobrać język i Lepsze tłumaczenie (DeepL, można pominąć).', v: 'krok-preklad-lg' },
        { n: 'Podłączenie PlayStation', kde: 'telefon + PS5', t: 'Logowanie 🔵 kontem dla ReCaption i ośmiocyfrowy numer z PS5.', v: 'krok-pripojeni-lg-ps', ps5: true },
        { n: 'Grać', kde: 'PS5', t: 'Na TV uruchomić ReCaption i wybrać wejście HDMI z PS5, w telefonie na ekranie Start nacisnąć Uruchomić tłumaczenie; telefon trzymać na ładowarce.' }
      ] },
    { tv: ['samsung'], na: ['android'], nazev: 'Samsung + 📱 Android',
      popis: 'Telewizor Samsung sam nie odczyta obrazu gry – ReCaption w telefonie czyta i tłumaczy, a gotowe zdania wysyła do TV.',
      kroky: [
        { n: 'ReCaption w telefonie', kde: 'telefon', t: '<a href="https://recaption.pages.dev/stahnout/telefon">Pobrać ReCaption.apk</a> i zainstalować (<a href="telefon.html#android">zezwolić na instalację</a>).' },
        { n: 'Logowanie dla telewizora', kde: 'telefon', t: 'Wybrać <b>Czytać dla telewizora</b> – otworzy się kreator (<!--f:kroky_ctecka-->5 kroków<!--/f-->).' },
        { n: 'Języki', kde: 'telefon', t: 'Język aplikacji, z czego tłumaczyć, na co tłumaczyć.', v: 'krok-jazyky-samsung' },
        { n: 'Urządzenie i TV', kde: 'telefon + TV', t: 'W kroku Telewizor przycisk <b>Zainstalować ReCaption na telewizorze Samsung</b>: Developer Mode na TV i instalacja przez <b>Apps2Samsung</b> – <a href="samsung.html">poradnik</a>.', v: 'krok-zarizeni-samsung' },
        { n: 'Konsola', kde: 'telefon', t: 'Wybrać PlayStation albo Xbox.', v: 'krok-konzole-samsung' },
        { n: 'Tłumaczenie offline', kde: 'telefon', t: 'Pobrać język i Lepsze tłumaczenie (DeepL, można pominąć).', v: 'krok-preklad-samsung' },
        { n: 'Podłączenie PlayStation', kde: 'telefon + PS5', t: 'Logowanie 🔵 kontem dla ReCaption i ośmiocyfrowy numer z PS5.', v: 'krok-pripojeni-samsung-ps', ps5: true },
        { n: 'Grać', kde: 'PS5', t: 'Na TV uruchomić ReCaption i wybrać wejście HDMI z PS5, w telefonie na ekranie Start nacisnąć Uruchomić tłumaczenie; telefon trzymać na ładowarce.' }
      ] },
    { tv: ['lg', 'samsung'], na: ['iphone'], nazev: 'LG / Samsung + <!--f:na_iphone-->📱 iPhone (testowy)<!--/f-->',
      popis: 'iPhone czyta napisy dla TV zamiast telefonu z Androidem (PlayStation 5 i Xbox). Na iPhone’a wgrywa się go z komputera programem Sideloadly i jest ważny 7 dni.',
      kroky: [
        { n: 'Przewodnik dla iPhone’a', kde: 'komputer + iPhone', t: 'Wszystkie kroki w <a href="../pruvodce.html?lang=pl#tv=lg&na=iphone&k=0&p=0">przewodniku konfiguracji</a> – u góry wybrać TV i <b><!--f:na_iphone-->📱 iPhone (testowy)<!--/f--></b>.' }
      ],
      pozn: 'Telewizor Samsung: ReCaption trzeba raz wgrać na TV z telefonu z Androidem albo z komputera.' },
    { tv: ['lg', 'samsung'], na: ['pc'], nazev: 'LG / Samsung + 💻 komputer z Windows (testowo)',
      popis: 'Telewizory LG i Samsung same nie odczytają obrazu gry – czyta i tłumaczy urządzenie obok nich. Bez telefonu z Androidem może to być komputer z Windows w tej samej sieci (wersja na Maca jest w przygotowaniu).',
      kroky: [
        { n: 'ReCaption na komputerze', kde: 'komputer', t: 'Windows: ZIP, potem uruchomić ReCaption.exe (<a href="pc.html">poradnik</a>). Wersja na Maca jest w przygotowaniu. Na ekranie Start wybrać Przygotuj i Pobierz, potem ⚙ Ustawienia → Użycie → <b>Czytnik dla TV</b>.' },
        { n: 'Sparować PS5', kde: 'komputer + PS5', t: 'Przy wierszu <b>PS5 · niesparowane</b> wybrać <b>Sparuj</b> – 🔵 konto dla ReCaption (logowanie telefonem przez kod QR, może być też iPhone) i ośmiocyfrowy numer z PS5.', ps5: true },
        { n: 'ReCaption na TV z komputera', kde: 'komputer + TV', t: 'LG – Developer Mode i webOS Dev Manager (<a href="lg.html#pocitac">poradnik</a>) / Samsung – Apps2Samsung na komputer (<a href="samsung.html#pocitac">poradnik</a>).' },
        { n: 'Grać', kde: 'PS5', t: 'Na TV uruchomić ReCaption, na komputerze nacisnąć Uruchom i włączyć PS5 kontrolerem.' }
      ],
      pozn: 'Z telefonem z Androidem (nawet starszym, Android 8+) jest prościej – droga 📱 Android.' },
    { tv: ['lg', 'samsung'], na: ['tv'], nazev: 'LG / Samsung tylko z pilotem',
      popis: 'Telewizory LG i Samsung same nie odczytają obrazu gry, a ReCaption wgrywa się na nie z innego urządzenia – samym pilotem się nie da.',
      kroky: [
        { n: 'Potrzebne jest drugie urządzenie', kde: 'telefon / przystawka / komputer', t: 'Czytać i tłumaczyć musi <b>telefon z Androidem</b> (nawet starszy, Android 8+), przystawka z Android TV albo komputer z <a href="pc.html">Windows</a> (Mac w przygotowaniu) w tej samej sieci. Potem według jego drogi: powyżej wybrać 📱 Android albo 💻 Komputer.' }
      ] }
  ];

  function el(tag, cls, html) { var e = document.createElement(tag); if (cls) e.className = cls; if (html != null) e.innerHTML = html; return e; }

  function vyhledej(tv, na) {
    for (var i = 0; i < CESTY.length; i++) {
      var c = CESTY[i];
      if (c.tv.indexOf(tv) >= 0 && c.na.indexOf(na) >= 0) return c;
    }
    return null;
  }

  function kresli(tv, na) {
    var box = document.getElementById('vysledek');
    box.innerHTML = '';
    var c = vyhledej(tv, na);
    if (!c) return;
    box.appendChild(el('h3', null, c.nazev));
    box.appendChild(el('p', 'vybrano-popis', c.popis));
    var ol = el('ol', 'kroky');
    for (var i = 0; i < c.kroky.length; i++) {
      var s = c.kroky[i];
      var li = el('li', 'krok'), txt = el('div');
      var h = el('h4', null, s.n); h.appendChild(el('span', 'kde', s.kde)); txt.appendChild(h);
      txt.appendChild(el('p', null, s.t));
      if (s.ps5) { var a5 = el('a', 'maly', 'Jak przygotować PS5 →'); a5.href = 'ps5.html'; txt.appendChild(a5); }
      li.appendChild(txt);
      if (s.v) {
        var a = el('a', 'klip'); a.href = '../videa/' + s.v + '-' + vj(s.v) + '.mp4'; a.setAttribute('data-video', s.v);
        a.setAttribute('data-nazev', s.n); a.style.backgroundImage = 'url(../videa/' + s.v + '-' + vj(s.v) + '.jpg)';
        if (DELKY[s.v]) a.appendChild(el('span', null, DELKY[s.v]));
        li.appendChild(a);
      } else li.appendChild(el('div', 'bez', s.n === 'Grać' ? '🎮' : ''));
      ol.appendChild(li);
    }
    box.appendChild(ol);
    if (c.pozn) box.appendChild(el('p', 'vybrano-pozn', c.pozn));
  }

  try {
    var dreq = new XMLHttpRequest();
    dreq.open('GET', '../videa/kroky.json');
    dreq.onload = function () { try { var k = JSON.parse(dreq.responseText); DELKY = k.klipy || {}; JENCS = k.jen_cs || []; if (vyber.tv && vyber.na) kresli(vyber.tv, vyber.na); } catch (e) {} };
    dreq.send();
  } catch (e) {}

  // two questions → find and draw the path; one report to the server per combination per visit
  var vyber = { tv: null, na: null };
  var odeslano = {};
  function odeslatVolbu(tv, na) {
    var klic = tv + '|' + na;
    if (odeslano[klic]) return;
    odeslano[klic] = true;
    try {
      fetch('https://recaption-hlaseni.recaption.workers.dev/v1/krok', {
        method: 'POST',
        body: JSON.stringify({ tv: tv, na: na })
      }).catch(function () {});
    } catch (e) {}
  }
  function ukaz() {
    var hotovo = vyber.tv && vyber.na;
    document.getElementById('vyber').style.display = hotovo ? 'none' : '';
    if (hotovo) {
      kresli(vyber.tv, vyber.na);
      odeslatVolbu(vyber.tv, vyber.na);
    } else {
      document.getElementById('vysledek').innerHTML = '';
    }
  }
  ['tv', 'na'].forEach(function (id) {
    var tl = document.querySelectorAll('#' + id + ' button');
    for (var i = 0; i < tl.length; i++) tl[i].addEventListener('click', function () {
      for (var j = 0; j < tl.length; j++) tl[j].className = '';
      this.className = 'on';
      vyber[id] = this.getAttribute('data-v');
      ukaz();
    });
  });
  ukaz();

  // video player (the link works without the script too – it opens the video)
  var box = document.getElementById('prehravac'), vid = document.getElementById('prehravac-video');
  function zavri() { vid.pause(); vid.removeAttribute('src'); vid.load(); box.hidden = true; }
  document.addEventListener('click', function (e) {
    var a = e.target.closest ? e.target.closest('[data-video]') : null;
    if (!a) return;
    e.preventDefault();
    var id = a.getAttribute('data-video');
    vid.poster = '../videa/' + id + '-' + vj(id) + '.jpg';
    vid.src = '../videa/' + id + '-' + vj(id) + '.mp4';
    document.getElementById('prehravac-nazev').textContent = a.getAttribute('data-nazev') || (a.textContent || '').trim();
    box.hidden = false;
    var p = vid.play(); if (p && p.catch) p.catch(function () {});
  });
  box.addEventListener('click', function (e) { if (e.target === box || e.target.className === 'zavrit') zavri(); });
  document.addEventListener('keydown', function (e) { if (e.key === 'Escape' && !box.hidden) zavri(); });
})();
</script>

## Więcej telewizorów lub PlayStation

- **Dwa Android TV:** ReCaption zainstalować na każdym osobno – każdy ma własne ustawienia i własny kod QR **Ustawić z telefonu / tabletu**
  (⚙ Ustawienia → Ogólne albo strona Konsola).
- **Dwa telewizory LG / Samsung, jeden telefon:** telefon zapamiętuje wygląd napisów dla każdego TV osobno.
- **Dwie PlayStation:** w ReCaption na stronie Konsola **Sparuj kolejną PS5**, przełącza się wierszem **Aktywna PS5**.

## Wszystkie poradniki

- [PlayStation 5 – 🔵 konto dla ReCaption i ustawienia](ps5.md)
- [Android TV / Google TV – pierwsza instalacja ReCaption](android-tv.md)
- [Telewizory LG – tryb deweloperski](lg.md)
- [Telewizory Samsung](samsung.md)
- [Telefon (Android i iPhone)](telefon.md) · [iPhone: skrót ReCaption](zkratka.md)
- Komputer – czytnik dla TV LG / Samsung (testowo): [Windows](pc.md) · Mac w przygotowaniu
- [Xbox](xbox.md)
- [DeepL – lepsze tłumaczenie](deepl.md)

Kody QR w aplikacji też prowadzą na te strony. Gdy LG, Sony lub Samsung przeniosą swoje strony,
link poprawia się tutaj, a aplikacja nie musi się zmieniać.
