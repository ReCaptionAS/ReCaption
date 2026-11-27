---
lang: sk
---
# Začať s ReCaptionom

ReCaption číta anglické titulky z hry na PlayStatione 5 (alebo Xboxe), prekladá ich a ukazuje v pruhu cez obraz.
Po odpovedi na dve otázky sa ukážu len kroky, ktoré sa danej zostavy týkajú – rovnako rozdelené ako v sprievodcovi
aplikácie, pri každom krátke video.

<style>
.volby{display:flex;flex-wrap:wrap;gap:8px;margin:8px 0 18px}
.volby button{font:600 16px system-ui,sans-serif;padding:10px 14px;border-radius:10px;border:2px solid #d0d7de;background:#f6f8fa;cursor:pointer}
.volby button.on{border-color:#f2c14e;background:#fff5d6}

/* kroky ako v appke (zhodné s index.html) */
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

/* prehrávač videa */
.prehravac{position:fixed;inset:0;z-index:50;background:rgba(0,0,0,.86);display:grid;place-items:center;padding:16px}
.prehravac[hidden]{display:none}
.prehravac-obal{position:relative;width:min(1000px,100%)}
.prehravac video{width:100%;max-height:80vh;border-radius:12px;background:#000;display:block}
.prehravac-nazev{color:#fff;font-weight:600;margin-top:10px}
.zavrit{position:absolute;right:0;top:-46px;width:38px;height:38px;border-radius:50%;border:0;background:#1a1f2b;color:#eef1f6;font-size:18px;cursor:pointer}
</style>

**Poradie v aplikácii:** sprievodca ReCaptionu začína vždy krokom **Jazyky** (jazyk aplikácie, Prekladať z, Jazyk prekladu),
potom **Zariadenie a TV**, **Konzola**, **Preklad**, (pri Android TV) **Zobrazenie titulkov** a **Pripojenie**. Tu stačí
odpovedať, aký TV a na čom sa nastavuje.

**Vopred na PS5:** ReCaption sa k PS5 pripája **🔵 druhým účtom** (účet pre ReCaption), nie 🟢 herným.
Založiť ho a zapnúť pod ním Remote Play: [návod k PS5](ps5.md#ucet) (asi 5 minút). Xbox: [návod k Xboxu](xbox.md).

**1. Aký TV nastaviť?**
<div class="volby" id="tv">
<button data-v="atv">Android TV / Google TV<br><small>Sony, Philips, TCL, Chromecast, Shield…</small></button>
<button data-v="lg">LG (webOS)</button>
<button data-v="samsung">Samsung (Tizen)</button>
</div>

**2. Na čom nastavovať?**
<div class="volby" id="na">
<button data-v="pc">💻 Počítač</button>
<button data-v="android">📱 Telefón s Androidom</button>
<button data-v="iphone">📱 iPhone</button>
<button data-v="tv"><!--f:na_ovladac-->📺 Len ovládač TV<!--/f--></button>
</div>

<p id="vyber" style="color:#57606a">Stačí vybrať oboje vyššie.</p>

<div id="vysledek"></div>

<div class="prehravac" id="prehravac" hidden>
  <div class="prehravac-obal">
    <button class="zavrit" aria-label="Zavrieť">✕</button>
    <video id="prehravac-video" controls playsinline preload="none"></video>
    <div class="prehravac-nazev" id="prehravac-nazev"></div>
  </div>
</div>

<script>
(function () {
  // Kroky ako v appke (core/VideoSteps): klipy pomoc/videa/krok-…-cs.mp4 (slovenčina používa české videá),
  // dĺžky z videa/kroky.json. Tento objekt je obdoba KROKY v index.html, len rozpísaný po jednotlivých krokoch
  // sprievodcu a so znením podľa toho, na čom sa nastavuje (telefón / počítač / iPhone / len ovládač TV).
  var DELKY = {};
  function vj(id) { return 'cs'; }

  var CESTY = [
    { tv: ['atv'], na: ['pc'], nazev: 'Android TV + 💻 počítač',
      popis: 'ReCaption beží priamo v televízore. Nastavuje sa z počítača v rovnakej sieti – adresu ukáže TV.',
      kroky: [
        { n: 'ReCaption do TV', kde: 'TV', t: 'V TV aplikácia <b>Downloader</b> a kód <b>7251949</b> – <a href="android-tv.html#downloader">návod krok za krokom</a>. (S nástrojom <code>adb</code>: <code>adb connect &lt;adresa TV&gt;</code> a <code>adb install ReCaption-TV.apk</code>.)', v: 'krok-instalace-downloader' },
        { n: 'Jazyky', kde: 'TV', t: 'Sprievodca začne jazykmi a pod nimi voľbami <b><!--f:na_telefon-->📱 Pomocník v telefóne s Androidom<!--/f--></b> (odporúčané), <b><!--f:na_jine-->🌐 Web v prehliadači<!--/f--></b> a <b><!--f:na_ovladac-->📺 Len ovládač TV<!--/f--></b>.', v: 'krok-jazyky' },
        { n: 'Nastaviť z počítača', kde: 'počítač', t: 'V rovnakej sieti v prehliadači adresa, ktorú TV ukáže pod štvorčekom (💻 http://192.168…). Na stránke: 1 · prihlásenie 🔵 účtom pre ReCaption (adresa skoro prázdnej stránky „redirect“ sa skopíruje a vloží späť na stránku ReCaption), 2 · osemmiestne číslo z PS5, 3 · kľúč DeepL (nepovinné). TV sa spáruje sama a zoznam v TV sa odškrtá.' },
        { n: 'Offline preklad', kde: 'TV', t: 'Pokračovať na TV → stiahnutie jazyka → Lepší preklad (DeepL, dá sa preskočiť).', v: 'krok-preklad' },
        { n: 'Zobrazenie titulkov', kde: 'TV', t: 'Otvoriť nastavenia TV → Dostupnosť → ReCaption TV → zapnúť, tlačidlom Späť naspäť do aplikácie (<a href="android-tv.html#zobrazeni">kde to je</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Hrať', kde: 'PS5', t: 'Na PS5 prepnúť späť na 🟢 herný účet, TV na HDMI s PS5, v hre zapnúť anglické titulky, v ReCaptione Spustiť.' }
      ] },
    { tv: ['atv'], na: ['android'], nazev: 'Android TV + 📱 Android',
      popis: 'ReCaption do TV aj do telefónu – telefón len pomáha s nastavením a prihlásením.',
      kroky: [
        { n: 'ReCaption do telefónu', kde: 'telefón', t: '<a href="https://recaption.pages.dev/stahnout/telefon">Stiahnuť ReCaption.apk</a> a nainštalovať (<a href="telefon.html#android">povoliť inštaláciu</a>). V telefóne sa otvorí <b>Prihlásenie pre TV</b> (pomocník).' },
        { n: 'ReCaption do TV z telefónu', kde: 'telefón + TV', t: 'V pomocníkovi dole v karte tlačidlo <b>Nahrať ReCaption do Android TV</b> – v TV raz zapnúť ladenie cez sieť a potvrdiť „Povoliť ladenie?“ (<a href="android-tv.html#telefon">návod</a>). Alebo bez telefónu cez <a href="android-tv.html#downloader">Downloader</a>.' },
        { n: 'Jazyky', kde: 'TV', t: 'Zvoliť <b><!--f:na_telefon-->📱 Pomocník v telefóne s Androidom<!--/f--></b> → naskenovať štvorček fotoaparátom telefónu → v „Ako pokračovať?“ zvoliť <b>V aplikácii ReCaption</b> (nič sa nekopíruje, číslo z PS5 prečíta kamerou) alebo <b>Pokračovať v prehliadači</b>.', v: 'krok-jazyky' },
        { n: 'Offline preklad', kde: 'TV', t: 'Pokračovať na TV → stiahnutie jazyka → Lepší preklad (DeepL, dá sa preskočiť).', v: 'krok-preklad' },
        { n: 'Zobrazenie titulkov', kde: 'TV', t: 'Dostupnosť → ReCaption TV → zapnúť (<a href="android-tv.html#zobrazeni">kde to je</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Hrať', kde: 'PS5', t: 'Na PS5 späť na 🟢 herný účet, TV na HDMI s PS5.' }
      ] },
    { tv: ['atv'], na: ['iphone'], nazev: 'Android TV + 📱 iPhone',
      popis: 'ReCaption pre iPhone nie je a nie je potrebný – iPhone len pomáha s prihlásením.',
      kroky: [
        { n: 'ReCaption do TV', kde: 'TV', t: 'Aplikácia <b>Downloader</b> v TV a kód <b>7251949</b> – <a href="android-tv.html#downloader">návod</a>.', v: 'krok-instalace-downloader' },
        { n: 'Jazyky', kde: 'TV', t: 'Zvoliť <b><!--f:na_jine-->🌐 Web v prehliadači<!--/f--></b> → naskenovať štvorček Fotoaparátom iPhonu (rovnaká Wi-Fi). V Safari sa otvorí stránka <b>ReCaption · nastavenie TV</b>.', v: 'krok-jazyky' },
        { n: 'Prihlásenie a PS5', kde: 'iPhone', t: 'Prihlásenie 🔵 účtom pre ReCaption (na stránke „redirect“ ťuknúť na adresu → <b>Kopírovať</b> → späť na kartu ReCaption), číslo z PS5 (podržať prst v políčku → <b>Skenovať text</b>) a kľúč DeepL. Bez kopírovania adresy „redirect“: <a href="zkratka.html">skratka ReCaption pre iPhone</a>.' },
        { n: 'Offline preklad', kde: 'TV', t: 'Pokračovať na TV → stiahnutie jazyka → Lepší preklad (DeepL, dá sa preskočiť).', v: 'krok-preklad' },
        { n: 'Zobrazenie titulkov', kde: 'TV', t: 'Dostupnosť → ReCaption TV → zapnúť (<a href="android-tv.html#zobrazeni">kde to je</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Hrať', kde: 'PS5', t: 'Na PS5 späť na 🟢 herný účet, TV na HDMI s PS5.' }
      ] },
    { tv: ['atv'], na: ['tv'], nazev: 'Android TV + 📺 len ovládač',
      popis: 'Bez telefónu alebo počítača – celý sprievodca (<!--f:kroky_atv-->6 krokov<!--/f-->) ide ovládačom TV.',
      kroky: [
        { n: 'ReCaption do TV', kde: 'TV', t: 'Aplikácia <b>Downloader</b> a kód <b>7251949</b> – <a href="android-tv.html#downloader">návod</a>.', v: 'krok-instalace-downloader' },
        { n: 'Jazyky', kde: 'TV', t: 'Nechať <b>Nastaviť priamo na TV</b> a Pokračovať.', v: 'krok-jazyky' },
        { n: 'Konzola', kde: 'TV', t: 'Voľba PlayStation alebo Xbox.', v: 'krok-konzole' },
        { n: 'Offline preklad', kde: 'TV', t: 'Stiahnutie jazyka a Lepší preklad (DeepL, dá sa preskočiť).', v: 'krok-preklad' },
        { n: 'Zobrazenie titulkov', kde: 'TV', t: 'Dostupnosť → ReCaption TV → zapnúť (<a href="android-tv.html#zobrazeni">kde to je</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Pripojenie PlayStationu', kde: 'PS5 + telefón', t: 'Len na prihlásenie 🔵 účtom PlayStation je raz potrebný telefón alebo počítač (Sony prihlásenie v TV nepustí) – TV ukáže štvorček, telefón ho naskenuje fotoaparátom. Osemmiestne číslo z PS5.', v: 'krok-pripojeni-android-ps', ps5: true },
        { n: 'Hrať', kde: 'PS5', t: 'Na Domov Spustiť, na PS5 späť na 🟢 herný účet, TV na HDMI s PS5.' }
      ] },
    { tv: ['lg'], na: ['android'], nazev: 'LG + 📱 Android',
      popis: 'TV LG si obraz hry sama neprečíta – číta a prekladá ReCaption v telefóne a do TV posiela hotové vety.',
      kroky: [
        { n: 'ReCaption do telefónu', kde: 'telefón', t: '<a href="https://recaption.pages.dev/stahnout/telefon">Stiahnuť ReCaption.apk</a> a nainštalovať (<a href="telefon.html#android">povoliť inštaláciu</a>).' },
        { n: 'Vývojársky režim v TV LG', kde: 'TV', t: 'Zadarmo, raz: účet LG pre vývojárov, aplikácia <b>Developer Mode</b> v TV, <b>Dev Mode Status</b> a <b>Key Server</b> – <a href="lg.html">návod</a>.' },
        { n: 'Prihlásenie pre TV', kde: 'telefón', t: 'V pomocníkovi zvoliť <b>Čítať pre TV</b> – otvorí sa sprievodca (<!--f:kroky_ctecka-->5 krokov<!--/f-->).' },
        { n: 'Jazyky', kde: 'telefón', t: 'Jazyk aplikácie, z čoho sa prekladá, do čoho.', v: 'krok-jazyky-lg' },
        { n: 'Zariadenie a TV', kde: 'telefón + TV', t: 'V kroku Televízor tlačidlo <b>Nahrať ReCaption do TV LG</b> (adresu a Passphrase prečíta kamerou z obrazovky TV).', v: 'krok-zarizeni-lg' },
        { n: 'Konzola', kde: 'telefón', t: 'Voľba PlayStation alebo Xbox.', v: 'krok-konzole-lg' },
        { n: 'Offline preklad', kde: 'telefón', t: 'Stiahnutie jazyka a Lepší preklad (DeepL, dá sa preskočiť).', v: 'krok-preklad-lg' },
        { n: 'Pripojenie PlayStationu', kde: 'telefón + PS5', t: 'Prihlásenie 🔵 účtom pre ReCaption a osemmiestne číslo z PS5.', v: 'krok-pripojeni-lg-ps', ps5: true },
        { n: 'Hrať', kde: 'PS5', t: 'V TV spustiť ReCaption a vybrať HDMI s PS5, v telefóne na Domov Spustiť; telefón na nabíjačke.' }
      ] },
    { tv: ['samsung'], na: ['android'], nazev: 'Samsung + 📱 Android',
      popis: 'TV Samsung si obraz hry sama neprečíta – číta a prekladá ReCaption v telefóne a do TV posiela hotové vety.',
      kroky: [
        { n: 'ReCaption do telefónu', kde: 'telefón', t: '<a href="https://recaption.pages.dev/stahnout/telefon">Stiahnuť ReCaption.apk</a> a nainštalovať (<a href="telefon.html#android">povoliť inštaláciu</a>).' },
        { n: 'Prihlásenie pre TV', kde: 'telefón', t: 'Zvoliť <b>Čítať pre TV</b> – otvorí sa sprievodca (<!--f:kroky_ctecka-->5 krokov<!--/f-->).' },
        { n: 'Jazyky', kde: 'telefón', t: 'Jazyk aplikácie, z čoho sa prekladá, do čoho.', v: 'krok-jazyky-samsung' },
        { n: 'Zariadenie a TV', kde: 'telefón + TV', t: 'V kroku Televízor tlačidlo <b>Nahrať ReCaption do TV Samsung</b>: vývojársky režim v TV a nahranie cez <b>Apps2Samsung</b> – <a href="samsung.html">návod</a>.', v: 'krok-zarizeni-samsung' },
        { n: 'Konzola', kde: 'telefón', t: 'Voľba PlayStation alebo Xbox.', v: 'krok-konzole-samsung' },
        { n: 'Offline preklad', kde: 'telefón', t: 'Stiahnutie jazyka a Lepší preklad (DeepL, dá sa preskočiť).', v: 'krok-preklad-samsung' },
        { n: 'Pripojenie PlayStationu', kde: 'telefón + PS5', t: 'Prihlásenie 🔵 účtom pre ReCaption a osemmiestne číslo z PS5.', v: 'krok-pripojeni-samsung-ps', ps5: true },
        { n: 'Hrať', kde: 'PS5', t: 'V TV spustiť ReCaption a vybrať HDMI s PS5, v telefóne na Domov Spustiť; telefón na nabíjačke.' }
      ] },
    { tv: ['lg', 'samsung'], na: ['iphone'], nazev: 'LG / Samsung + <!--f:na_iphone-->📱 iPhone (skúšobný)<!--/f-->',
      popis: 'iPhone číta titulky pre TV namiesto telefónu s Androidom (PlayStation 5 aj Xbox). Do iPhonu sa nahráva z počítača programom Sideloadly a platí 7 dní.',
      kroky: [
        { n: 'Sprievodca pre iPhone', kde: 'počítač + iPhone', t: 'Celý postup krok za krokom v <a href="../pruvodce.html?lang=sk#tv=lg&na=iphone&k=0&p=0">sprievodcovi</a> – hore zvoliť TV a <b><!--f:na_iphone-->📱 iPhone (skúšobný)<!--/f--></b>.' }
      ],
      pozn: 'TV Samsung: ReCaption do TV je potrebné raz nahrať z telefónu s Androidom alebo z počítača.' },
    { tv: ['lg', 'samsung'], na: ['pc'], nazev: 'LG / Samsung + 💻 počítač s Windows (skúšobne)',
      popis: 'TV LG a Samsung si obraz hry samy neprečítajú – číta a prekladá zariadenie vedľa nich. Bez telefónu s Androidom to môže byť počítač s Windows v rovnakej sieti (verzia pre Mac sa pripravuje).',
      kroky: [
        { n: 'ReCaption do počítača', kde: 'počítač', t: 'Windows: ZIP a spustiť ReCaption.exe (<a href="pc.html">návod</a>). Mac sa pripravuje. Na Domov Pripraviť a Stiahnuť, potom ⚙ Nastavenia → Použitie → <b>Čítačka pre TV</b>.' },
        { n: 'Spárovať PS5', kde: 'počítač + PS5', t: 'Pri riadku <b>PS5 · nespárované</b> zvoliť <b>Spárovať</b> – 🔵 účet pre ReCaption (prihlásenie telefónom cez štvorček, aj iPhonom) a osemmiestne číslo z PS5.', ps5: true },
        { n: 'ReCaption do TV z počítača', kde: 'počítač + TV', t: 'LG – vývojársky režim a webOS Dev Manager (<a href="lg.html#pocitac">návod</a>) / Samsung – Apps2Samsung pre počítač (<a href="samsung.html#pocitac">návod</a>).' },
        { n: 'Hrať', kde: 'PS5', t: 'V TV spustiť ReCaption, v počítači Spustiť a PS5 zapnúť ovládačom.' }
      ],
      pozn: 'S telefónom s Androidom (stačí aj starší, Android 8+) je to jednoduchšie – cesta 📱 Android.' },
    { tv: ['lg', 'samsung'], na: ['tv'], nazev: 'LG / Samsung len s ovládačom',
      popis: 'TV LG a Samsung si obraz hry samy neprečítajú a ReCaption sa do nich nahráva z iného zariadenia – samotným ovládačom to nejde.',
      kroky: [
        { n: 'Potrebné druhé zariadenie', kde: 'telefón / box / počítač', t: 'Čítať a prekladať musí <b>telefón s Androidom</b> (stačí aj starší, Android 8+), box s Android TV, alebo počítač s <a href="pc.html">Windows</a> (Mac sa pripravuje) v rovnakej sieti. Potom platí ich cesta: hore zvoliť 📱 Android, alebo 💻 Počítač.' }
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
      if (s.ps5) { var a5 = el('a', 'maly', 'Ako pripraviť PS5 →'); a5.href = 'ps5.html'; txt.appendChild(a5); }
      li.appendChild(txt);
      if (s.v) {
        var a = el('a', 'klip'); a.href = '../videa/' + s.v + '-' + vj(s.v) + '.mp4'; a.setAttribute('data-video', s.v);
        a.setAttribute('data-nazev', s.n); a.style.backgroundImage = 'url(../videa/' + s.v + '-' + vj(s.v) + '.jpg)';
        if (DELKY[s.v]) a.appendChild(el('span', null, DELKY[s.v]));
        li.appendChild(a);
      } else li.appendChild(el('div', 'bez', s.n === 'Hrať' ? '🎮' : ''));
      ol.appendChild(li);
    }
    box.appendChild(ol);
    if (c.pozn) box.appendChild(el('p', 'vybrano-pozn', c.pozn));
  }

  try {
    var dreq = new XMLHttpRequest();
    dreq.open('GET', '../videa/kroky.json');
    dreq.onload = function () { try { DELKY = JSON.parse(dreq.responseText).klipy || {}; if (vyber.tv && vyber.na) kresli(vyber.tv, vyber.na); } catch (e) {} };
    dreq.send();
  } catch (e) {}

  // dve otázky → vyhľadanie a vykreslenie cesty; jedno hlásenie serveru na kombináciu za návštevu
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

  // prehrávač videa (odkaz funguje aj bez skriptu – otvorí video)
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

## Viac TV alebo PlayStationov

- **Dva Android TV:** ReCaption do každého zvlášť – každý má vlastné nastavenie aj štvorček **Nastaviť z telefónu / tabletu**
  (⚙ Nastavenia → Všeobecné, alebo stránka Konzola).
- **Dva TV LG / Samsung, jeden telefón:** telefón si pamätá vzhľad titulkov pre každý TV zvlášť.
- **Dva PlayStationy:** v ReCaptione na stránke Konzola **Spárovať ďalšiu PS5**, prepínanie riadkom **Aktívna PS5**.

## Všetky návody

- [PlayStation 5 – 🔵 účet pre ReCaption a nastavenie](ps5.md)
- [Android TV / Google TV – prvá inštalácia ReCaptionu](android-tv.md)
- [Televízory LG – vývojársky režim](lg.md)
- [Televízory Samsung](samsung.md)
- [Telefón (Android aj iPhone)](telefon.md) · [iPhone: skratka ReCaption](zkratka.md)
- Počítač – čítačka pre TV LG / Samsung (skúšobne): [Windows](pc.md) · Mac sa pripravuje
- [Xbox](xbox.md)
- [DeepL – lepší preklad](deepl.md)

Na tieto stránky vedú aj štvorčeky (QR kódy) z aplikácie. Keď LG, Sony alebo Samsung svoje stránky presunú,
opraví sa odkaz tu a aplikácia sa meniť nemusí.
