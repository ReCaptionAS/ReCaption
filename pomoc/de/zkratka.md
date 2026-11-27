---
lang: de
---
# iPhone: der Kurzbefehl „ReCaption“ – ohne Kopieren der Adresse

<p id="stav" style="font-weight:600"></p>

Bei der Anmeldung mit dem 🔵 **Konto für ReCaption** landet Sony auf einer fast leeren Seite „redirect“. Deren Adresse
müsste sonst kopiert und eingefügt werden. Mit dem Kurzbefehl genügt es, auf dieser Seite auf **Teilen → ReCaption** zu tippen,
und die Adresse gelangt von selbst zum TV.

<a id="pridat"></a>
## 1. Kurzbefehl hinzufügen (nur einmal)

<p id="icloud"></p>

Fehlt oben die Schaltfläche, wird der Kurzbefehl von Hand erstellt (etwa eine Minute):

1. Die App **Kurzbefehle** öffnen → **+** (neuer Kurzbefehl) und ihn **ReCaption** nennen.
2. Auf **ⓘ** (Details) tippen → **Im Share-Sheet anzeigen** einschalten → nur **URLs** annehmen.
3. Die Aktion **URL codieren** (URL Encode) hinzufügen – Eingabe: **Kurzbefehleingabe**.
4. Die Aktion **URL öffnen** hinzufügen und als Adresse
   `https://recaption.pages.dev/zkratka.html?u=` eingeben und direkt dahinter die Variable **Codierter Text** einfügen.
5. Fertig – sichern.

<a id="tv"></a>
## 2. Kurzbefehl mit dem TV verbinden (nur einmal)

Auf der Seite **ReCaption · TV-Einstellungen** (QR-Code am TV, Android TV) auf **iPhone ohne Kopieren:
Kurzbefehl ReCaption** tippen. Diese Seite öffnet sich und oben erscheint „✔ TV gespeichert“.

## 3. Bei der Anmeldung

1. Auf der Seite von ReCaption auf **Bei PlayStation anmelden** tippen und mit dem 🔵 Konto für ReCaption anmelden
   (nicht mit dem 🟢 Spielkonto).
2. Auf der fast leeren Seite „redirect“ auf **Teilen** (Quadrat mit Pfeil) → **ReCaption** tippen.
3. Die Seite vom TV öffnet sich und das Konto wird von selbst bestätigt.

<script>
(function () {
  var KEY = 'recaption_tv';
  var stav = document.getElementById('stav');
  function q(name) {
    var m = new RegExp('[?&]' + name + '=([^&]+)').exec(location.search);
    return m ? decodeURIComponent(m[1]) : null;
  }
  function domaci(url) {
    // nur die Seite vom TV im Heimnetz (http://192.168.x.x:port/p/schluessel) – die Adresse geht nirgendwo anders hin
    return /^http:\/\/(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)[0-9.]+:\d+\/p\/[A-Za-z0-9]+$/.test(url || '');
  }
  var store = null;
  try { store = window.localStorage; } catch (e) {}
  var tv = q('tv');
  if (tv && domaci(tv)) {
    try { store.setItem(KEY, tv); } catch (e) {}
    stav.textContent = '✔ TV gespeichert – der Kurzbefehl sendet die Adresse jetzt dorthin.';
  }
  var u = q('u');
  if (u) {
    var saved = null;
    try { saved = store.getItem(KEY); } catch (e) {}
    if (saved && domaci(saved) && u.indexOf('code=') >= 0) {
      stav.textContent = '⏳ Wird an den TV gesendet…';
      location.replace(saved + '?u=' + encodeURIComponent(u));
    } else if (!saved) {
      stav.textContent = '○ Der Kurzbefehl kennt den TV noch nicht – zuerst Schritt 2.';
    } else {
      stav.textContent = '○ Das ist keine Adresse der Seite „redirect“.';
    }
  }
  // Link zum fertigen Kurzbefehl in iCloud – trägt der Inhaber ein, sobald es ihn gibt
  var ICLOUD = '';
  if (ICLOUD) document.getElementById('icloud').innerHTML = '<a href="' + ICLOUD + '"><b>➕ Kurzbefehl ReCaption hinzufügen</b></a>';
})();
</script>
