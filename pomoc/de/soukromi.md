---
lang: de
---
# Datenschutzerklärung – ReCaption

Gültig ab 27. 11. 2026 für die App ReCaption auf dem Fernseher, unter Android (Handy, Tablet, Box mit Android TV) und auf dem Computer
(Windows, Mac). ReCaption ist kostenlos, hat keine Werbung, keine eigenen Konten oder Anmeldungen und verkauft nichts.

<a id="tv"></a>
## App ReCaption auf dem Fernseher

- **Erhebt keine personenbezogenen Daten** und sendet nichts ins Internet. Keine Werbung, keine Analyse.
- Verbindet sich **nur mit dem Heimnetz**: Auf Port 8787 sucht sie die App ReCaption auf dem Handy, der Box oder dem Computer
  des Spielers und empfängt von ihr fertig übersetzte Sätze und das Aussehen des Untertitelbalkens.
- **Zeigt das Bild vom HDMI-Eingang nur an** – sie liest es nicht, speichert es nicht und sendet es nirgendwohin.
- Auf dem Fernseher speichert sie nur Einstellungen: HDMI-Eingang, Sprache der App und Aussehen der Untertitel.
- Der App auf dem Handy / Computer schickt sie ein kurzes technisches Protokoll (Start, Version, TV-Modell, Verbindungsstatus,
  bei Untertiteln nur deren Länge – **nie den Text**). Es bleibt auf dem Gerät des Spielers und gelangt nur
  in einem Bericht zum Entwickler (siehe unten).

<a id="ctecka"></a>
## App ReCaption auf Handy, Box oder Computer

**Lesen und Übersetzen laufen auf dem Gerät.** Das Spielbild wird auf dem Gerät des Spielers gelesen und übersetzt, Bildschirmfotos
werden nirgendwohin gesendet (Ausnahmen unten, immer nur auf Veranlassung des Spielers).

**PlayStation- / Xbox-Konto.** Die Anmeldung erfolgt direkt auf den Seiten von Sony / Microsoft. ReCaption speichert nur
die Kontonummer und den Spielernamen (bei der Xbox einen Aktualisierungs-Anmeldenachweis, verschlüsselt auf dem Gerät). Das Passwort sieht und speichert es nicht.

**Die Verbindung mit der Konsole** läuft über Remote Play / Remote-Spielen im Heimnetz (bei der Xbox über Dienste von Microsoft).

**Sprachpakete für die Offline-Übersetzung** werden von Google (ML Kit) heruntergeladen. Der Untertiteltext wird bei der Offline-Übersetzung
nirgendwohin gesendet.

**DeepL (optional).** Wer einen eigenen DeepL-Schlüssel einfügt und einschaltet, bei dem wird der erkannte Untertiteltext zur Übersetzung
an DeepL (DeepL SE, Deutschland) gemäß deren Bedingungen gesendet. Der Schlüssel ist verschlüsselt auf dem Gerät gespeichert.

**Anonymer Nutzerzähler.** Während der Übersetzung höchstens einmal alle 10 Minuten und beim Öffnen der App höchstens einmal
alle 6 Stunden gehen an den Server von ReCaption: eine zufällige Installationsnummer (nicht mit einer Person oder einem Gerät verknüpft), App-Version,
Geräteart (Handy / TV / PC / Mac) und, falls bekannt: TV-Typ, ob DeepL eingeschaltet ist, Übersetzungssprache, ob ein Spiel gewählt ist,
der am weitesten erreichte Schritt des Assistenten, einige eingeschaltete Optionen und die Namen geänderter Einstellungen (ohne Werte).
Das dient nur dazu, festzustellen, wie viele Menschen die App nutzen und wo sie bei der Einrichtung aufhören.

**Texte aus dem Spiel (Sammlung für bessere Übersetzung).** Standardmäßig eingeschaltet, nur bei Spielen mit Profil; jederzeit abschaltbar unter Einstellungen
→ Lesen und Übersetzung → Sammeln von Spieltexten (beim Ausschalten wird auch alles auf dem Gerät Gesammelte gelöscht). Gelegentlich werden die englischen
Texte gesendet, die das Spiel gezeigt hat (Untertitel, Hinweise, Aufgaben, Menüs, Tipps, Texte des Handys im Spiel), mit der Art des Textes, dem Namen des Sprechers
aus dem Untertitel samt Farbe, dem farbigen Teil einer Aufgabe, dem Spiel, der Sprache der Untertitel, der Häufigkeit und der Reihenfolge im Gespräch. Zum Versand kommt nur die App-Version hinzu – keine
Angaben zu Gerät oder Fernseher. Keine Bildschirmfotos, kein Ton, keine Übersetzungen, Konten oder Spielernamen.
Dient der genaueren Übersetzung von Spielen; auf dem Server wird nach 30 Tagen gelöscht.

**Fehlerberichte.**

- *An Entwickler senden* (Schaltfläche): Der Spieler sendet selbst einen Bericht über den Zustand der App (Version, Modell von Gerät und TV,
  Verbindungsstatus, Ereignisprotokoll der App), gegebenenfalls mit einem Stapel von Bildschirmfotos aus dem Spiel, falls er sie selbst aufgenommen und ausgewählt hat,
  und mit einer Beschreibung, die er selbst schreibt.
- *Automatische Berichte ausgewählter Fehler* – siehe unten.
- Vor dem Senden werden Schlüssel, Anmeldedaten, Kontonummern und PIN aus dem Bericht entfernt. Berichte werden auf dem Server
  spätestens nach 30 Tagen gelöscht.
- *Antwort des Entwicklers:* Die App merkt sich die Codes der zuletzt gesendeten Meldungen (höchstens 30, 60 Tage) und
  fragt beim Öffnen höchstens alle 30 Minuten den Server, ob der Entwickler darauf geantwortet hat. Gesendet werden nur
  diese Codes – keine anderen Daten; der Entwickler hat keinen Kontakt zum Spieler. Die Antwort wird nach 60 Tagen gelöscht.

<a id="automaticke"></a>
**Automatische Fehlerberichte.** Damit sich auch Fehler beheben lassen, die der Spieler nicht bemerkt oder nicht meldet, sendet die App bei ausgewählten
Fehlern selbst einen kurzen technischen Fehlereintrag. Standardmäßig eingeschaltet, abschaltbar unter Einstellungen → Experimentell → Debugging
und Berichte → Ausgewählte Fehler automatisch melden.

- *Wann:* Absturz der App, Einfrieren der App, Absturz des Teils für die Verbindung mit der Konsole (Absturz und Einfrieren werden erst beim nächsten
  Start erkannt), hängendes Lesen der Untertitel und wiederholte Verbindungsabbrüche zur Konsole.
- *Wie oft:* Absturz und Einfrieren sofort, mindestens 10 Minuten nach dem letzten Bericht, höchstens 6 pro Tag; derselbe Fehler (dieselbe Stelle
  im Code) höchstens einmal pro Tag. Hängendes Lesen und Verbindungsabbrüche höchstens einmal pro Tag, dieselbe Art höchstens einmal pro Woche.
- *Was gesendet wird (sonst nichts):* Art des Fehlers und Zeit; App-Version; Systemversion (Android / iOS); Gerätemodell
  (z. B. „Pixel 8“, „iPhone15,2“); TV-Typ (Android TV / LG / Samsung, ohne TV-Modell); Fehlerausgabe (die Stellen im Code
  der App, an denen der Fehler auftrat, und die technische Fehlermeldung); höchstens die letzten 50 technischen Zeilen des App-Protokolls
  (Verbindung mit der Konsole, Netzwerk, Videodecoder, Lesegeschwindigkeit, Speicher); App-Variante (Telefon / TV), Prozessortyp und verwendeter Videodecoder; nach einem Absturz zusätzlich höchstens 40 solcher Zeilen kurz vor dem Absturz.
- *Was nicht gesendet wird:* der Name von Konsole, TV oder Konto, Kontonummern, Netzwerkadressen (IP, MAC), Anmeldedaten und Schlüssel,
  Texte aus dem Spiel und Untertitel, das Spiel, Einstellungen, Bildschirmfotos und keinerlei Beschreibung. Protokollzeilen, die solche Angaben
  enthalten könnten, werden ganz weggelassen; die übrigen werden vor dem Senden nochmals geprüft und Namen und Adressen darin verborgen.
- *An wen und wie lange:* nur an den Berichtsserver von ReCaption (Cloudflare), nur der Entwickler sieht ihn; gelöscht spätestens
  nach 30 Tagen. Dient nur der Behebung von Fehlern.

**Spieleliste und Aktualisierungen.** Die App lädt vom Server von ReCaption die Liste der unterstützten Spiele herunter und prüft auf
eine neue Version. Gesendet wird nur eine gewöhnliche Anfrage ohne Angaben zum Spieler.

**Wo die Daten sind.** Der Server von ReCaption läuft auf Cloudflare (Cloudflare, Inc.); die Dateien der App werden von GitHub
und Cloudflare heruntergeladen. Diese Dienste sehen wie jede Website die IP-Adresse, von der die Anfrage kam. Daten werden weder verkauft noch
an Dritte weitergegeben.

<a id="prava"></a>
## Rechte und Kontakt

Wer wissen möchte, was ReCaption über ihn hat, oder Daten löschen möchte: Das Sammeln von Spieltexten wird in den Einstellungen abgeschaltet und gelöscht,
der Zähler arbeitet nur mit einer Zufallszahl. Andere Fragen: [ReCaptionAS@gmail.com](mailto:ReCaptionAS@gmail.com).

Die App ist kein Produkt von Sony Interactive Entertainment oder Microsoft.

---
*[Česká verze →](../soukromi.md)*
