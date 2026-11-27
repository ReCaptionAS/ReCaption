---
lang: de
---
# ReCaption für Mac (experimentell)

Ein Mac kann statt eines Android-Handys das Lesegerät für einen **TV von LG oder Samsung** sein – praktisch vor allem
mit einem iPhone. Das Spiel geht von der PS5 per Kabel zum TV und gespielt wird wie immer mit dem 🟢 Spielkonto. Der Mac verbindet sich
über Remote Play mit dem 🔵 Konto für ReCaption mit der PS5, liest das Bild, übersetzt und schickt fertige Sätze an ReCaption auf dem TV.

Benötigt: **ein Mac mit Apple Silicon (M1 und neuer), macOS 12 oder neuer** im selben Heimnetz wie PS5 und TV,
etwa 2 GB Speicherplatz. Macs mit Intel-Prozessor noch nicht.
Windows: **[ReCaption für Windows-PCs](pc.md)** – dieselbe App, dieselben Schritte.

<a id="stazeni"></a>
## 1. Herunterladen und starten

1. **ReCaption-Mac.dmg ist noch nicht zum Herunterladen verfügbar** – die Version für Mac wird noch vorbereitet. Hier erscheint der Link, sobald sie fertig ist.
   <!-- nach der ersten Veröffentlichung „mac“ wiederherstellen: **[ReCaption-Mac.dmg herunterladen](https://recaption.pages.dev/d/mac/ReCaption-Mac.dmg)**. -->
2. Die Datei öffnen und **ReCaption in den Ordner Programme ziehen**, dann dort starten.
   Neue Version = erneut herunterladen und hineinziehen, die Einstellungen bleiben.
3. Die App ist nicht bei Apple signiert, daher lehnt macOS sie beim ersten Mal ab:
   **Systemeinstellungen → Datenschutz & Sicherheit →** unten bei „ReCaption“ **Dennoch öffnen**.
   (Älteres macOS: Rechtsklick auf ReCaption → **Öffnen** → **Öffnen**.)

<a id="povoleni"></a>
## 2. Berechtigungen (nur beim ersten Mal)

- **Lokales Netzwerk** und **eingehende Verbindungen** – auf die Frage von macOS **Erlauben** (PS5 und TV werden im Heimnetz gesucht,
  TV und Handy verbinden sich mit dem Mac).
- **Bildschirmaufnahme** – ohne sie gibt der Mac das Bild des Spielfensters nicht frei. Auf der Seite Start die Zeile
  „Bildschirmaufnahme · Berechtigung fehlt“ → **Erlauben**, in den Systemeinstellungen ReCaption einschalten und die App
  erneut öffnen. Nach dem Herunterladen einer neuen Version von ReCaption muss die Berechtigung erneut erteilt werden.

<a id="priprava"></a>
## 3. Vorbereitung (nur beim ersten Mal)

Auf der Seite **Start**:

- **Übersetzung · fehlt → Vorbereiten** – lädt das Übersetzungsmodell für die gewählte Sprache herunter (etwa eine Minute).
- **chiaki-ng · fehlt → Herunterladen** – das Programm für Remote Play, über das sich der Mac mit der PS5 verbindet.

<a id="ctecka"></a>
## 4. Lesegerät für den TV

1. **⚙ Einstellungen → Verwendung → Lesegerät für den TV** (auf dem Mac voreingestellt, meist ist nichts zu ändern).
2. **PS5 · nicht gekoppelt → Koppeln** – 🔵 Konto für ReCaption (zweiter Benutzer auf der PS5, siehe [Anleitung zur PS5](ps5.md#ucet)):
   mit dem Handy (auch iPhone) über den QR-Code anmelden, dann auf der PS5 unter dem 🔵 Benutzer **Settings → System →
   Remote Play → Pair Device** (in älterer Systemsoftware Link Device) und die achtstellige Nummer in ReCaption eintippen.
   Danach auf der PS5 zurück zum 🟢 Spielkonto.
3. ReCaption auf den TV: mit einem Android-Handy nach [LG](lg.md) / [Samsung](samsung.md); nur vom Mac aus
   [LG über webOS Dev Manager](lg.md#pocitac) / [Samsung über Apps2Samsung für Computer](samsung.md#pocitac).
4. Am TV **ReCaption** starten und den HDMI-Eingang mit der PS5 wählen – der TV findet den Mac im Netz selbst.
5. **Starten.** Dann die PS5 mit dem Controller einschalten – der Mac verbindet sich selbst, weckt die PS5 aber nicht von sich aus. Das Fenster von chiaki-ng kann
   hinter anderen Fenstern bleiben, nur **nicht minimieren** (ein minimiertes Fenster erkennt der Mac nicht und ReCaption meldet es nicht).
   Der Ton vom Mac ist stumm.
6. Der Mac darf nicht in den Ruhezustand gehen: am Netzteil mit offenem Deckel und in ReCaption **⚙ → Verwendung → Mac beim Übersetzen wach halten · Ja**
   (solange die Übersetzung läuft, schläft der Mac nicht ein und der Bildschirm bleibt an; nach Stopp gelten wieder die Einstellungen von macOS).

<a id="hrani"></a>
## 5. Direkt am Mac spielen

**⚙ → Verwendung → Spielen am Mac** und die Schaltfläche **Spielen**: Das Spiel läuft im Fenster von chiaki-ng auf dem Mac mit dem 🟢 Spielkonto
und die Übersetzung erscheint in einem Balken über dem Spielfenster (⚙ → Ausgabe: Balken am Mac, TV oder beides).

---

## Gemeinsam für Windows und Mac

- **[Welches PlayStation-Konto (je nach Verwendung)](pc.md#ucet)** – Lesegerät für den TV mit dem 🔵 Konto für ReCaption, Spielen am Mac
  mit dem 🟢 Spielkonto; beide Kopplungen bleiben nebeneinander bestehen.
- **[Windows und Mac – die Unterschiede](pc.md#rozdily)**.
