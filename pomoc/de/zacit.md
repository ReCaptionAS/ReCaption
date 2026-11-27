---
lang: de
---
# Mit ReCaption beginnen

ReCaption liest die englischen Untertitel aus einem Spiel auf der PlayStation 5 (oder Xbox), übersetzt sie und zeigt sie in einem Balken über dem Bild.
Nach der Antwort auf zwei Fragen erscheinen nur die Schritte, die die jeweilige Ausstattung betreffen – genauso aufgeteilt wie im Assistenten
der App, jeweils mit einem kurzen Video.

<style>
.volby{display:flex;flex-wrap:wrap;gap:8px;margin:8px 0 18px}
.volby button{font:600 16px system-ui,sans-serif;padding:10px 14px;border-radius:10px;border:2px solid #d0d7de;background:#f6f8fa;cursor:pointer}
.volby button.on{border-color:#f2c14e;background:#fff5d6}

/* Schritte wie in der App (wie index.html) */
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

/* Videoplayer */
.prehravac{position:fixed;inset:0;z-index:50;background:rgba(0,0,0,.86);display:grid;place-items:center;padding:16px}
.prehravac[hidden]{display:none}
.prehravac-obal{position:relative;width:min(1000px,100%)}
.prehravac video{width:100%;max-height:80vh;border-radius:12px;background:#000;display:block}
.prehravac-nazev{color:#fff;font-weight:600;margin-top:10px}
.zavrit{position:absolute;right:0;top:-46px;width:38px;height:38px;border-radius:50%;border:0;background:#1a1f2b;color:#eef1f6;font-size:18px;cursor:pointer}
</style>

**Reihenfolge in der App:** Der Einrichtungsassistent von ReCaption beginnt immer mit dem Schritt **Sprachen** (Sprache der App, Übersetzen aus, Übersetzungssprache),
dann **Gerät und TV**, **Konsole**, **Übersetzung**, (bei Android TV) **Untertitel anzeigen** und **Verbindung**. Hier genügt es
anzugeben, welcher TV eingerichtet wird und womit.

**Vorab auf der PS5:** ReCaption verbindet sich mit der PS5 über ein **🔵 zweites Konto** (Konto für ReCaption), nicht über das 🟢 Spielkonto.
Es anlegen und darunter Remote Play einschalten: [Anleitung zur PS5](ps5.md#ucet) (etwa 5 Minuten). Xbox: [Anleitung zur Xbox](xbox.md).

**1. Welcher TV wird eingerichtet?**
<div class="volby" id="tv">
<button data-v="atv">Android TV / Google TV<br><small>Sony, Philips, TCL, Chromecast, Shield…</small></button>
<button data-v="lg">LG (webOS)</button>
<button data-v="samsung">Samsung (Tizen)</button>
</div>

**2. Womit einrichten?**
<div class="volby" id="na">
<button data-v="pc">💻 Computer</button>
<button data-v="android">📱 Android-Handy</button>
<button data-v="iphone">📱 iPhone</button>
<button data-v="tv"><!--f:na_ovladac-->📺 Nur TV-Fernbedienung<!--/f--></button>
</div>

<p id="vyber" style="color:#57606a">Oben einfach beides auswählen.</p>

<div id="vysledek"></div>

<div class="prehravac" id="prehravac" hidden>
  <div class="prehravac-obal">
    <button class="zavrit" aria-label="Schließen">✕</button>
    <video id="prehravac-video" controls playsinline preload="none"></video>
    <div class="prehravac-nazev" id="prehravac-nazev"></div>
  </div>
</div>

<script>
(function () {
  // Schritte wie in der App (core/VideoSteps): Clips pomoc/videa/krok-…-en.mp4 (Deutsch nutzt die englischen Videos), Längen aus videa/kroky.json.
  // Dieses Objekt entspricht KROKY in index.html, nur aufgeteilt auf die einzelnen Schritte des Assistenten und
  // formuliert danach, womit eingerichtet wird (Handy / Computer / iPhone / nur TV-Fernbedienung).
  var DELKY = {}, JENCS = [];   // Clips vorerst nur auf Tschechisch (kroky.json "jen_cs") – werden tschechisch gezeigt
  function vj(id) { return JENCS.indexOf(id) < 0 ? 'en' : 'cs'; }

  var CESTY = [
    { tv: ['atv'], na: ['pc'], nazev: 'Android TV + 💻 Computer',
      popis: 'ReCaption läuft direkt auf dem Fernseher. Eingerichtet wird vom Computer im selben Netz aus – die Adresse zeigt der TV.',
      kroky: [
        { n: 'ReCaption auf den TV', kde: 'TV', t: 'Auf dem TV die App <b>Downloader</b> und der Code <b>7251949</b> – <a href="android-tv.html#downloader">Anleitung Schritt für Schritt</a>. (Mit dem Werkzeug <code>adb</code>: <code>adb connect &lt;Adresse des TV&gt;</code> und <code>adb install ReCaption-TV.apk</code>.)', v: 'krok-instalace-downloader' },
        { n: 'Sprachen', kde: 'TV', t: 'Der Assistent beginnt mit den Sprachen und darunter den Optionen <b><!--f:na_telefon-->📱 Helfer auf einem Android-Handy<!--/f--></b> (empfohlen), <b><!--f:na_jine-->🌐 Web im Browser<!--/f--></b> und <b><!--f:na_ovladac-->📺 Nur TV-Fernbedienung<!--/f--></b>.', v: 'krok-jazyky' },
        { n: 'Vom Computer einrichten', kde: 'Computer', t: 'Im selben Netz im Browser die Adresse öffnen, die der TV unter dem QR-Code zeigt (💻 http://192.168…). Auf der Seite: 1 · Anmeldung mit dem 🔵 Konto für ReCaption (die Adresse der fast leeren Seite „redirect“ kopieren und auf der Seite von ReCaption wieder einfügen), 2 · die achtstellige Nummer von der PS5, 3 · der DeepL-Schlüssel (optional). Der TV koppelt sich selbst und die Liste auf dem TV wird abgehakt.' },
        { n: 'Offline-Übersetzung', kde: 'TV', t: 'Am TV weiter → Sprache herunterladen → Bessere Übersetzung (DeepL, kann übersprungen werden).', v: 'krok-preklad' },
        { n: 'Untertitel anzeigen', kde: 'TV', t: 'TV-Einstellungen öffnen → Accessibility → ReCaption TV → einschalten, mit Zurück in die App zurückkehren (<a href="android-tv.html#zobrazeni">wo das ist</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Spielen', kde: 'PS5', t: 'Auf der PS5 zurück zum 🟢 Spielkonto wechseln, am TV den HDMI-Eingang mit der PS5 wählen, im Spiel englische Untertitel einschalten, in ReCaption Übersetzung starten.' }
      ] },
    { tv: ['atv'], na: ['android'], nazev: 'Android TV + 📱 Android',
      popis: 'ReCaption auf den TV und auf das Handy – das Handy hilft nur bei Einrichtung und Anmeldung.',
      kroky: [
        { n: 'ReCaption auf das Handy', kde: 'Handy', t: '<a href="https://recaption.pages.dev/stahnout/telefon">ReCaption.apk herunterladen</a> und installieren (<a href="telefon.html#android">Installation erlauben</a>). Auf dem Handy öffnet sich <b>Anmeldung für den Fernseher</b> (die Hilfe).' },
        { n: 'ReCaption vom Handy auf den TV', kde: 'Handy + TV', t: 'In der Hilfe unten in der Karte die Schaltfläche <b>ReCaption auf Android TV installieren</b> – auf dem TV einmal das Debugging über das Netzwerk einschalten und „Allow debugging?“ bestätigen (<a href="android-tv.html#telefon">Anleitung</a>). Oder ohne Handy über <a href="android-tv.html#downloader">Downloader</a>.' },
        { n: 'Sprachen', kde: 'TV', t: '<b><!--f:na_telefon-->📱 Helfer auf einem Android-Handy<!--/f--></b> wählen → den QR-Code mit der Kamera des Handys scannen → bei „Wie weiter?“ <b>In der App ReCaption</b> wählen (nichts wird kopiert, die Nummer von der PS5 liest die Kamera) oder <b>Im Browser weiter</b>.', v: 'krok-jazyky' },
        { n: 'Offline-Übersetzung', kde: 'TV', t: 'Am TV weiter → Sprache herunterladen → Bessere Übersetzung (DeepL, kann übersprungen werden).', v: 'krok-preklad' },
        { n: 'Untertitel anzeigen', kde: 'TV', t: 'Accessibility → ReCaption TV → einschalten (<a href="android-tv.html#zobrazeni">wo das ist</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Spielen', kde: 'PS5', t: 'Auf der PS5 zurück zum 🟢 Spielkonto, am TV den HDMI-Eingang mit der PS5.' }
      ] },
    { tv: ['atv'], na: ['iphone'], nazev: 'Android TV + 📱 iPhone',
      popis: 'ReCaption für iPhone wird hier nicht gebraucht – das iPhone hilft nur bei der Anmeldung.',
      kroky: [
        { n: 'ReCaption auf den TV', kde: 'TV', t: 'Die App <b>Downloader</b> auf dem TV und der Code <b>7251949</b> – <a href="android-tv.html#downloader">Anleitung</a>.', v: 'krok-instalace-downloader' },
        { n: 'Sprachen', kde: 'TV', t: '<b><!--f:na_jine-->🌐 Web im Browser<!--/f--></b> wählen → den QR-Code mit der Kamera des iPhones scannen (selbes WLAN). In Safari öffnet sich die Seite <b>ReCaption · TV-Einstellungen</b>.', v: 'krok-jazyky' },
        { n: 'Anmeldung und PS5', kde: 'iPhone', t: 'Anmeldung mit dem 🔵 Konto für ReCaption (auf der Seite „redirect“ auf die Adresse tippen → <b>Kopieren</b> → zurück zum Tab ReCaption), die Nummer von der PS5 (Finger im Feld gedrückt halten → <b>Text scannen</b>) und der DeepL-Schlüssel. Ohne Kopieren der Adresse „redirect“: <a href="zkratka.html">Kurzbefehl ReCaption für iPhone</a>.' },
        { n: 'Offline-Übersetzung', kde: 'TV', t: 'Am TV weiter → Sprache herunterladen → Bessere Übersetzung (DeepL, kann übersprungen werden).', v: 'krok-preklad' },
        { n: 'Untertitel anzeigen', kde: 'TV', t: 'Accessibility → ReCaption TV → einschalten (<a href="android-tv.html#zobrazeni">wo das ist</a>).', v: 'krok-zobrazeni-android' },
        { n: 'Spielen', kde: 'PS5', t: 'Auf der PS5 zurück zum 🟢 Spielkonto, am TV den HDMI-Eingang mit der PS5.' }
      ] },
    { tv: ['atv'], na: ['tv'], nazev: 'Android TV + 📺 nur Fernbedienung',
      popis: 'Ohne Handy oder Computer – der ganze Assistent (<!--f:kroky_atv-->6 Schritte<!--/f-->) geht mit der TV-Fernbedienung.',
      kroky: [
        { n: 'ReCaption auf den TV', kde: 'TV', t: 'Die App <b>Downloader</b> und der Code <b>7251949</b> – <a href="android-tv.html#downloader">Anleitung</a>.', v: 'krok-instalace-downloader' },
        { n: 'Sprachen', kde: 'TV', t: '<b>Direkt am TV einrichten</b> lassen und Weiter.', v: 'krok-jazyky' },
        { n: 'Konsole', kde: 'TV', t: 'PlayStation oder Xbox wählen.', v: 'krok-konzole' },
        { n: 'Offline-Übersetzung', kde: 'TV', t: 'Sprache herunterladen und Bessere Übersetzung (DeepL, kann übersprungen werden).', v: 'krok-preklad' },
        { n: 'Untertitel anzeigen', kde: 'TV', t: 'Accessibility → ReCaption TV → einschalten (<a href="android-tv.html#zobrazeni">wo das ist</a>).', v: 'krok-zobrazeni-android' },
        { n: 'PlayStation-Anschluss', kde: 'PS5 + Handy', t: 'Nur für die Anmeldung mit dem 🔵 PlayStation-Konto wird einmal ein Handy oder Computer gebraucht (Sony lässt die Anmeldung am TV nicht zu) – der TV zeigt einen QR-Code, das Handy scannt ihn mit der Kamera. Die achtstellige Nummer von der PS5.', v: 'krok-pripojeni-android-ps', ps5: true },
        { n: 'Spielen', kde: 'PS5', t: 'Auf Start Übersetzung starten, auf der PS5 zurück zum 🟢 Spielkonto, am TV den HDMI-Eingang mit der PS5.' }
      ] },
    { tv: ['lg'], na: ['android'], nazev: 'LG + 📱 Android',
      popis: 'Ein TV von LG kann das Spielbild nicht selbst lesen – ReCaption auf dem Handy liest und übersetzt und schickt fertige Sätze an den TV.',
      kroky: [
        { n: 'ReCaption auf das Handy', kde: 'Handy', t: '<a href="https://recaption.pages.dev/stahnout/telefon">ReCaption.apk herunterladen</a> und installieren (<a href="telefon.html#android">Installation erlauben</a>).' },
        { n: 'Entwicklermodus auf dem LG-TV', kde: 'TV', t: 'Kostenlos, einmalig: LG-Entwicklerkonto, App <b>Developer Mode</b> auf dem TV, <b>Dev Mode Status</b> und <b>Key Server</b> – <a href="lg.html">Anleitung</a>.' },
        { n: 'Anmeldung für den Fernseher', kde: 'Handy', t: 'In der Hilfe <b>Für den Fernseher lesen</b> wählen – der Assistent öffnet sich (<!--f:kroky_ctecka-->5 Schritte<!--/f-->).' },
        { n: 'Sprachen', kde: 'Handy', t: 'Sprache der App, woraus übersetzt wird, wohinein.', v: 'krok-jazyky-lg' },
        { n: 'Gerät und TV', kde: 'Handy + TV', t: 'Im Schritt Fernseher die Schaltfläche <b>ReCaption auf LG-Fernseher installieren</b> (Adresse und Passphrase liest die Kamera vom Bildschirm des TV).', v: 'krok-zarizeni-lg' },
        { n: 'Konsole', kde: 'Handy', t: 'PlayStation oder Xbox wählen.', v: 'krok-konzole-lg' },
        { n: 'Offline-Übersetzung', kde: 'Handy', t: 'Sprache herunterladen und Bessere Übersetzung (DeepL, kann übersprungen werden).', v: 'krok-preklad-lg' },
        { n: 'PlayStation-Anschluss', kde: 'Handy + PS5', t: 'Anmeldung mit dem 🔵 Konto für ReCaption und die achtstellige Nummer von der PS5.', v: 'krok-pripojeni-lg-ps', ps5: true },
        { n: 'Spielen', kde: 'PS5', t: 'Am TV ReCaption starten und den HDMI-Eingang mit der PS5 wählen, auf dem Handy auf Start Übersetzung starten; das Handy am Ladegerät.' }
      ] },
    { tv: ['samsung'], na: ['android'], nazev: 'Samsung + 📱 Android',
      popis: 'Ein TV von Samsung kann das Spielbild nicht selbst lesen – ReCaption auf dem Handy liest und übersetzt und schickt fertige Sätze an den TV.',
      kroky: [
        { n: 'ReCaption auf das Handy', kde: 'Handy', t: '<a href="https://recaption.pages.dev/stahnout/telefon">ReCaption.apk herunterladen</a> und installieren (<a href="telefon.html#android">Installation erlauben</a>).' },
        { n: 'Anmeldung für den Fernseher', kde: 'Handy', t: '<b>Für den Fernseher lesen</b> wählen – der Assistent öffnet sich (<!--f:kroky_ctecka-->5 Schritte<!--/f-->).' },
        { n: 'Sprachen', kde: 'Handy', t: 'Sprache der App, woraus übersetzt wird, wohinein.', v: 'krok-jazyky-samsung' },
        { n: 'Gerät und TV', kde: 'Handy + TV', t: 'Im Schritt Fernseher die Schaltfläche <b>ReCaption auf Samsung-Fernseher installieren</b>: Entwicklermodus auf dem TV und Installation über <b>Apps2Samsung</b> – <a href="samsung.html">Anleitung</a>.', v: 'krok-zarizeni-samsung' },
        { n: 'Konsole', kde: 'Handy', t: 'PlayStation oder Xbox wählen.', v: 'krok-konzole-samsung' },
        { n: 'Offline-Übersetzung', kde: 'Handy', t: 'Sprache herunterladen und Bessere Übersetzung (DeepL, kann übersprungen werden).', v: 'krok-preklad-samsung' },
        { n: 'PlayStation-Anschluss', kde: 'Handy + PS5', t: 'Anmeldung mit dem 🔵 Konto für ReCaption und die achtstellige Nummer von der PS5.', v: 'krok-pripojeni-samsung-ps', ps5: true },
        { n: 'Spielen', kde: 'PS5', t: 'Am TV ReCaption starten und den HDMI-Eingang mit der PS5 wählen, auf dem Handy auf Start Übersetzung starten; das Handy am Ladegerät.' }
      ] },
    { tv: ['lg', 'samsung'], na: ['iphone'], nazev: 'LG / Samsung + <!--f:na_iphone-->📱 iPhone (Test)<!--/f-->',
      popis: 'Das iPhone liest die Untertitel für den TV statt eines Android-Handys (PlayStation 5 und Xbox). Es wird vom Computer mit Sideloadly auf das iPhone geladen und ist 7 Tage gültig.',
      kroky: [
        { n: 'Assistent für das iPhone', kde: 'Computer + iPhone', t: 'Der ganze Ablauf Schritt für Schritt im <a href="../pruvodce.html?lang=de#tv=lg&na=iphone&k=0&p=0">Assistenten</a> – oben den TV und <b><!--f:na_iphone-->📱 iPhone (Test)<!--/f--></b> wählen.' }
      ],
      pozn: 'TV von Samsung: ReCaption muss einmal von einem Android-Handy oder einem Computer auf den TV geladen werden.' },
    { tv: ['lg', 'samsung'], na: ['pc'], nazev: 'LG / Samsung + 💻 Windows-PC (experimentell)',
      popis: 'TVs von LG und Samsung können das Spielbild nicht selbst lesen – ein Gerät daneben liest und übersetzt. Ohne Android-Handy kann das ein Windows-PC im selben Netz sein (die Version für Mac ist in Vorbereitung).',
      kroky: [
        { n: 'ReCaption auf den Computer', kde: 'Computer', t: 'Windows: das ZIP und ReCaption.exe starten (<a href="pc.html">Anleitung</a>). Mac ist in Vorbereitung. Auf Start Vorbereiten und Herunterladen, dann ⚙ Einstellungen → Verwendung → <b>Lesegerät für den TV</b>.' },
        { n: 'PS5 koppeln', kde: 'Computer + PS5', t: 'Bei der Zeile <b>PS5 · nicht gekoppelt</b> <b>Koppeln</b> wählen – 🔵 Konto für ReCaption (Anmeldung mit dem Handy über den QR-Code, auch mit dem iPhone) und die achtstellige Nummer von der PS5.', ps5: true },
        { n: 'ReCaption vom Computer auf den TV', kde: 'Computer + TV', t: 'LG – Entwicklermodus und webOS Dev Manager (<a href="lg.html#pocitac">Anleitung</a>) / Samsung – Apps2Samsung für Computer (<a href="samsung.html#pocitac">Anleitung</a>).' },
        { n: 'Spielen', kde: 'PS5', t: 'Am TV ReCaption starten, am Computer Starten und die PS5 mit dem Controller einschalten.' }
      ],
      pozn: 'Mit einem Android-Handy (auch ein älteres genügt, Android 8+) ist es einfacher – der Weg 📱 Android.' },
    { tv: ['lg', 'samsung'], na: ['tv'], nazev: 'LG / Samsung nur mit Fernbedienung',
      popis: 'TVs von LG und Samsung können das Spielbild nicht selbst lesen, und ReCaption wird von einem anderen Gerät auf sie geladen – mit der Fernbedienung allein geht es nicht.',
      kroky: [
        { n: 'Ein zweites Gerät ist nötig', kde: 'Handy / Box / Computer', t: 'Lesen und übersetzen muss ein <b>Android-Handy</b> (auch ein älteres genügt, Android 8+), eine Box mit Android TV oder ein Computer mit <a href="pc.html">Windows</a> (Mac in Vorbereitung) im selben Netz. Dann gilt deren Weg: oben 📱 Android-Handy oder 💻 Computer wählen.' }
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
      if (s.ps5) { var a5 = el('a', 'maly', 'PS5 vorbereiten →'); a5.href = 'ps5.html'; txt.appendChild(a5); }
      li.appendChild(txt);
      if (s.v) {
        var a = el('a', 'klip'); a.href = '../videa/' + s.v + '-' + vj(s.v) + '.mp4'; a.setAttribute('data-video', s.v);
        a.setAttribute('data-nazev', s.n); a.style.backgroundImage = 'url(../videa/' + s.v + '-' + vj(s.v) + '.jpg)';
        if (DELKY[s.v]) a.appendChild(el('span', null, DELKY[s.v]));
        li.appendChild(a);
      } else li.appendChild(el('div', 'bez', s.n === 'Spielen' ? '🎮' : ''));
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

  // zwei Fragen → Weg suchen und zeichnen; eine Meldung an den Server pro Kombination und Besuch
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

  // Videoplayer (der Link funktioniert auch ohne Skript – er öffnet das Video)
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

## Mehrere Fernseher oder PlayStations

- **Zwei Android TVs:** ReCaption auf jeden einzeln – jeder hat eigene Einstellungen und einen eigenen QR-Code **Vom Handy / Tablet einrichten**
  (⚙ Einstellungen → Allgemein oder Seite Konsole).
- **Zwei TVs von LG / Samsung, ein Handy:** Das Handy merkt sich das Aussehen der Untertitel für jeden TV einzeln.
- **Zwei PlayStations:** in ReCaption auf der Seite Konsole **Weitere PS5 koppeln**, umgeschaltet wird mit der Zeile **Aktive PS5**.

## Alle Anleitungen

- [PlayStation 5 – 🔵 Konto für ReCaption und Einstellungen](ps5.md)
- [Android TV / Google TV – erste Installation von ReCaption](android-tv.md)
- [Fernseher von LG – Entwicklermodus](lg.md)
- [Fernseher von Samsung](samsung.md)
- [Handy (Android und iPhone)](telefon.md) · [iPhone: Kurzbefehl ReCaption](zkratka.md)
- Computer – Lesegerät für TVs von LG / Samsung (experimentell): [Windows](pc.md) · Mac in Vorbereitung
- [Xbox](xbox.md)
- [DeepL – bessere Übersetzung](deepl.md)

Auf diese Seiten führen auch die QR-Codes aus der App. Wenn LG, Sony oder Samsung ihre Seiten verschieben,
wird der Link hier korrigiert und die App muss nicht geändert werden.
