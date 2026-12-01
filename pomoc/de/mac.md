---
lang: de
---
# ReCaption für Mac (experimentell)

Ein Mac kann das Lesegerät für einen **LG- oder Samsung-TV** statt eines Android-Handys sein – praktisch vor allem
mit einem iPhone. Das Spiel geht von der PS5 per Kabel zum TV und man spielt wie immer mit dem 🟢 Spielkonto. Der Mac verbindet sich
über Remote Play mit dem 🔵 Konto für ReCaption mit der PS5, liest das Bild, übersetzt und schickt die fertigen Sätze an ReCaption auf dem TV.
Man kann auch direkt am Mac spielen (ohne TV).

Nötig: **ein Mac mit Apple Silicon (M1 und neuer), macOS 12 oder neuer** im selben Heimnetz wie PS5 und TV,
etwa 2 GB Speicher. Macs mit Intel-Prozessor noch nicht. Nur PS5 (Xbox noch nicht).
Windows: **[ReCaption für einen Windows-Computer](pc.md)** – dieselbe App (Version 0.8), dieselben Schritte.
Schritt für Schritt: **[Einrichtungsassistent – Mac](../pruvodce.html?lang=de#tv=lg&na=pc&ko=ps5&os=mac)**.

<a id="stazeni"></a>
## 1. Herunterladen und starten

1. **[ReCaption-Mac.dmg herunterladen](https://recaption.pages.dev/stahnout/mac)**.
2. Die Datei öffnen und **ReCaption in den Ordner Programme ziehen**, dann dort starten.
   Neue Version: Start zeigt „ReCaption · neu …“ mit der Schaltfläche **Herunterladen** – erneut in Programme ziehen
   (ersetzen), die Einstellungen bleiben.
3. Die App ist nicht von Apple signiert, deshalb lehnt macOS sie beim ersten Mal ab:
   **Systemeinstellungen → Datenschutz & Sicherheit →** unten bei „ReCaption“ **Dennoch öffnen**.
   (Älteres macOS: Rechtsklick auf ReCaption → **Öffnen** → **Öffnen**.)

<a id="povoleni"></a>
## 2. Berechtigungen (nur beim ersten Mal)

- **Lokales Netzwerk** und **eingehende Verbindungen** – auf die Frage von macOS **Erlauben** (PS5 und TV werden im Heimnetz gesucht,
  TV und Handy verbinden sich mit dem Mac).
- **Bildschirmaufnahme** brauchen weder das Lesegerät für den TV noch das Spielen am Mac – ReCaption verbindet sich selbst mit der PS5.
  Nur die Option **⚙ → Spiel läuft in · Anderes Programm** (Fenster einer anderen App lesen) braucht sie: Start zeigt dann
  „Bildschirmaufnahme · Berechtigung fehlt“ → **Erlauben**, in den Systemeinstellungen ReCaption einschalten und die App
  erneut öffnen. Nach dem Herunterladen einer neuen ReCaption-Version wird die Berechtigung erneut erteilt.

<a id="priprava"></a>
## 3. Vorbereitung (nur beim ersten Mal)

Beim ersten Start führt der Assistent in der App (Sprache → Verwendung → Vorbereitung → …). Dann auf der Seite **Start**:

- **Übersetzung · fehlt → Vorbereiten** – lädt das Übersetzungsmodell für die gewählte Sprache (etwa eine Minute).
  Die Verbindung zur PS5 ist in der App, sonst wird nichts heruntergeladen.

<a id="ctecka"></a>
## 4. Lesegerät für den TV

1. **⚙ Einstellungen → Verwendung → Lesegerät für den TV** (auf dem Mac voreingestellt, meist ist nichts zu ändern).
2. **PS5 · nicht gekoppelt → Koppeln** – 🔵 Konto für ReCaption (zweiter Benutzer auf der PS5, siehe [Anleitung zur PS5](ps5.md#ucet)):
   mit dem Handy (auch iPhone) über den QR-Code anmelden, dann auf der PS5 unter dem 🔵 Benutzer **Einstellungen → System →
   Remote Play → Gerät koppeln** (in älterer Systemsoftware Gerät verbinden) und die achtstellige Zahl in ReCaption eintippen.
   Danach auf der PS5 zurück zum 🟢 Spielkonto.
3. ReCaption auf den TV:
   - **LG direkt vom Mac:** ⚙ → LG-TV → **ReCaption auf LG-TV installieren** (oder die Schaltfläche auf Start). Das Fenster führt
     durch den Entwicklermodus und den Key Server auf dem TV, findet die Adresse des TV selbst, nur die **Passphrase** aus der App
     Developer Mode eintippen → **Auf TV installieren**. Die Option **Entwicklermodus verlängern** verlängert ihn dann einmal täglich
     (der Mac muss ab und zu laufen). Ersatzweg: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung für Computer](samsung.md#pocitac) (in **Host PC IP** auf dem TV die Adresse des Macs: Systemeinstellungen →
     WLAN → beim Netzwerk **Details** → TCP/IP → **IP-Adresse**), oder vom Android-Handy nach [Samsung](samsung.md).
4. Auf dem TV **ReCaption** starten und den HDMI-Eingang mit der PS5 wählen – der TV findet den Mac im Netz selbst.
5. **Starten.** Dann die PS5 mit dem Controller einschalten – der Mac verbindet sich selbst, weckt die PS5 aber nicht von sich aus (einschaltbar unter
   ⚙ → **PlayStation wecken**). Das Bild der PS5 wird auf dem Mac nicht gezeigt, es werden nur die Untertitel daraus gelesen.
   Wenn die PS5 den Kontocode (4 Ziffern) will, fragt das ReCaption-Fenster danach.
6. Der Mac darf nicht in den Ruhezustand gehen: am Netzteil mit offenem Deckel und in ReCaption **⚙ → Verwendung → Mac beim Übersetzen wach halten · Ja**
   (solange übersetzt wird, schläft der Mac nicht ein und der Bildschirm bleibt an; nach Stopp gelten wieder die macOS-Einstellungen).

Auf Start: **❚❚ Pause** (Übersetzung steht, Verbindung zu PS5 und TV bleibt) und **≡ Untertitel zum Lesen** (alle Sätze der Reihe nach).

<a id="hrani"></a>
## 5. Direkt am Mac spielen

**⚙ → Verwendung → Spielen am Mac** und die Schaltfläche **Spielen**: Das Spiel läuft im ReCaption-Fenster auf dem Mac mit dem 🟢 Spielkonto, mit Ton
(⚙ → Spiellautstärke), und die Übersetzung erscheint in einer Leiste über dem Spielfenster (⚙ → Ausgabe: Leiste am Mac, TV oder beides).
Controller DualSense, DualShock 4 oder Xbox (per Kabel oder Bluetooth: Systemeinstellungen → Bluetooth; auf die Frage von macOS
nach Bluetooth **Erlauben**), oder die Tastatur: WASD linker Stick, Pfeile Steuerkreuz, IJKL rechter Stick, Enter ×, Backspace ○,
Q □, E △, Tab Touchpad, P PS-Taste. **⌃⌘F** oder Doppelklick = Vollbild.

Spielen am Mac ist noch wenig erprobt – wenn etwas nicht geht, hilft eine Meldung (unten).

---

## Gemeinsam für Windows und Mac

- **[Welches PlayStation-Konto (je nach Verwendung)](pc.md#ucet)** – Lesegerät für den TV mit dem 🔵 Konto für ReCaption, Spielen am Mac
  mit dem 🟢 Spielkonto; beide Kopplungen bleiben nebeneinander bestehen (⚙ → **PlayStation-Konten**).
- **[Wenn etwas nicht geht](pc.md#hlaseni)** – ⚙ → Über die App → **An Entwickler senden**.
- **[Windows und Mac – die Unterschiede](pc.md#rozdily)**.
