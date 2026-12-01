---
lang: de
---
# ReCaption für Windows-PCs (experimentell)

Ein Computer kann statt eines Android-Handys das Lesegerät für einen **TV von LG oder Samsung** sein – praktisch vor allem
mit einem iPhone. Das Spiel geht von der PS5 per Kabel zum TV und gespielt wird wie immer mit dem 🟢 Spielkonto. Der Computer verbindet sich
über Remote Play mit dem 🔵 Konto für ReCaption mit der PS5, liest das Bild, übersetzt und schickt fertige Sätze an ReCaption auf dem TV.

Benötigt: **Windows 10 oder 11 (64 Bit)** im selben Heimnetz wie PS5 und TV, etwa 1,5 GB Speicherplatz.
Mac (Apple Silicon): **[ReCaption für Mac](mac.md)** – dieselbe App, eigene Schritte für Download und Berechtigungen.

<a id="stazeni"></a>
## 1. Herunterladen und starten

1. **[ReCaption-PC.zip herunterladen](https://recaption.pages.dev/d/pc/ReCaption-PC.zip)**
   (etwa 250 MB).
2. Das ZIP entpacken (Rechtsklick → **Alle extrahieren**), z. B. in die Dokumente, und im Ordner **ReCaption.exe** starten.
   Es wird nichts installiert; durch Löschen des Ordners verschwindet ReCaption. Neue Version = erneut herunterladen und entpacken, die Einstellungen bleiben.
3. Die App ist nicht signiert, daher kann Windows „Der Computer wurde durch Windows geschützt“ anzeigen –
   **Weitere Informationen → Trotzdem ausführen**.

<a id="povoleni"></a>
## 2. Berechtigungen (nur beim ersten Mal)

- **Firewall** – auf die Frage von Windows **Zugriff zulassen** (PS5 und TV werden im Heimnetz gesucht, TV und Handy
  verbinden sich mit dem Computer).
- Das Bild des Spielfensters gibt Windows ohne weitere Berechtigung frei.

<a id="priprava"></a>
## 3. Vorbereitung (nur beim ersten Mal)

Beim ersten Start führt der Assistent in der App (Sprache → Verwendung → Vorbereitung → …). Dann auf der Seite **Start**:

- **Übersetzung · fehlt → Vorbereiten** – lädt das Übersetzungsmodell für die gewählte Sprache (etwa eine Minute).
  Die Verbindung zur PS5 ist in der App, sonst wird nichts heruntergeladen.

<a id="ctecka"></a>
## 4. Lesegerät für den TV

1. **⚙ Einstellungen → Verwendung → Lesegerät für den TV** (unter Windows ist Spielen am PC voreingestellt).
2. **PS5 · nicht gekoppelt → Koppeln** – 🔵 Konto für ReCaption (zweiter Benutzer auf der PS5, siehe [Anleitung zur PS5](ps5.md#ucet)):
   mit dem Handy (auch iPhone) über den QR-Code anmelden, dann auf der PS5 unter dem 🔵 Benutzer **Settings → System →
   Remote Play → Pair Device** (in älterer Systemsoftware Link Device) und die achtstellige Nummer in ReCaption eintippen.
   Danach auf der PS5 zurück zum 🟢 Spielkonto.
3. ReCaption auf den TV:
   - **LG direkt vom Computer:** ⚙ → LG-TV → **ReCaption auf LG-TV installieren** (oder die Schaltfläche auf Start). Das Fenster führt
     durch den Entwicklermodus und den Key Server auf dem TV, findet die Adresse des TV selbst, nur die **Passphrase** aus der App
     Developer Mode eintippen → **Auf TV installieren**. Die Option **Entwicklermodus verlängern** verlängert ihn dann einmal täglich
     (der Computer muss ab und zu laufen). Ersatzweg: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung für Computer](samsung.md#pocitac) (in **Host PC IP** auf dem TV die Adresse des Computers: Einstellungen →
     Netzwerk und Internet → Eigenschaften → **IPv4-Adresse**), oder vom Android-Handy nach [Samsung](samsung.md).
4. Am TV **ReCaption** starten und den HDMI-Eingang mit der PS5 wählen – der TV findet den Computer im Netz selbst.
5. **Starten.** Dann die PS5 mit dem Controller einschalten – der Computer verbindet sich selbst, weckt die PS5 aber nicht von sich aus (einschaltbar unter
   ⚙ → **PlayStation wecken**). Das Bild der PS5 wird auf dem Computer nicht gezeigt, es werden nur die Untertitel daraus gelesen.
   Wenn die PS5 den Kontocode (4 Ziffern) will, fragt das ReCaption-Fenster danach.
6. Der Computer darf nicht in den Ruhezustand gehen: am Netzteil lassen und in ReCaption **⚙ → Verwendung → PC beim Übersetzen wach halten · Ja** (solange die Übersetzung läuft,
   schläft der PC nicht ein und der Bildschirm bleibt an; nach Stopp gelten wieder die Einstellungen von Windows).

Auf Start: **❚❚ Pause** (Übersetzung steht, Verbindung zu PS5 und TV bleibt) und **≡ Untertitel zum Lesen** (alle Sätze der Reihe nach).

<a id="hrani"></a>
## 5. Direkt am Computer spielen

**⚙ → Verwendung → Spielen am PC** und die Schaltfläche **Spielen**: Das Spiel läuft im ReCaption-Fenster auf dem Computer mit dem 🟢 Spielkonto, mit Ton
(⚙ → Spiellautstärke), und die Übersetzung erscheint in einer Leiste über dem Spielfenster (⚙ → Ausgabe: Leiste am PC, TV oder beides).
Controller Xbox, DualSense oder DualShock 4 (auch Vibration), oder die Tastatur: WASD linker Stick, Pfeile Steuerkreuz, IJKL rechter Stick,
Enter ×, Backspace ○, Q □, E △, Tab Touchpad, P PS-Taste. **F11** oder Doppelklick = Vollbild.

---

## Gemeinsam für Windows und Mac

<a id="ucet"></a>
### Welches PlayStation-Konto (je nach Verwendung)

Beide Verwendungen haben eine eigene Kopplung und ein eigenes Konto – ein Wechsel in ⚙ → Verwendung löscht nichts.

| ⚙ → Verwendung | Wo gespielt wird | Konto beim Koppeln | Auf der PS5 beim Koppeln |
|---|---|---|---|
| **Lesegerät für den TV** | auf der PS5, Bild per Kabel zum TV | 🔵 **Konto für ReCaption** (zweiter Benutzer auf der PS5, [Anleitung](ps5.md#ucet)) | zu 🔵 wechseln, Remote Play → Pair Device; dann zurück zu 🟢 |
| **Spielen am PC / am Mac** | im ReCaption-Fenster auf dem Computer | 🟢 **Spielkonto** – ein zweites Konto ist hier nicht nötig | unter dem 🟢 Spielbenutzer Enable Remote Play und Pair Device |

- E-Mail und Passwort werden nur auf der Seite von Sony eingegeben – auf dem Handy über den QR-Code aus dem Fenster von ReCaption oder mit der Schaltfläche
  **Im Browser anmelden** auf diesem Computer. In ReCaption wird kein Passwort eingegeben.
- **Achtung beim Lesegerät für den TV:** Der Browser am Computer ist oft mit dem 🟢 Spielkonto angemeldet (vom Spielen oder vom PlayStation Store)
  und Sony fragt dann nicht nach dem Passwort und nimmt dieses Konto. Daher in einem privaten Fenster oder mit dem Handy anmelden. (Ein Spielkonto, mit dem
  bereits Spielen am PC / am Mac gekoppelt wurde, erkennt ReCaption selbst: „Konto · Spielkonto“.)
- Im Spiel auf der PS5 (Lesegerät für den TV) wird weiter mit dem 🟢 Spielkonto gespielt. Das gekoppelte 🔵 Konto verbindet sich nach Starten selbst mit der PS5.

<a id="hlaseni"></a>
### Wenn etwas nicht klappt

**⚙ → Über die App → An Entwickler senden** (die PC-App ist vorerst auf Tschechisch: *O aplikaci → Poslat vývojáři*): kurz
beschreiben, was passiert ist, und senden. ReCaption schickt einen Statusbericht (ohne Passwörter, Schlüssel und Kontonummern)
und zeigt einen Code wie `K7M2-QX9P` – diesen Code an den Entwickler schicken.

<a id="rozdily"></a>
### Windows und Mac

App-Fenster, die Seiten Start / Untertitel / ⚙ Einstellungen, Lesen, Übersetzung, DeepL, Spielprofile und das Senden an den TV sind gleich.
Unterschiedlich ist nur, was das System erlaubt:

| | Windows | Mac |
|---|---|---|
| Computer | Windows 10 / 11, 64 Bit | Apple Silicon (M1 und neuer), macOS 12+ |
| Paket | `ReCaption-PC.zip` → ReCaption.exe | `ReCaption-Mac.dmg` → Ordner Programme |
| Voreingestellte Verwendung | Spielen am PC | Lesegerät für den TV |
| Berechtigungen | Firewall | Lokales Netzwerk (Bildschirmaufnahme nur mit ⚙ → Spiel läuft in · Anderes Programm; Bluetooth für den Controller) |
| Vollbild beim Spielen | F11 oder Doppelklick | ⌃⌘F oder Doppelklick |
| DeepL-Schlüssel | von Windows verschlüsselt | Schlüsselbund |
| Beim Übersetzen wach halten | ⚙ → PC wach halten (PC schläft nicht, Bildschirm bleibt an) | ⚙ → Mac wach halten (zusätzlich Deckel offen lassen) |
| Spielaufzeichnung in einen Ordner | `zaznamy` neben dem Ordner ReCaption | `~/Library/Application Support/ReCaptionTools/zaznamy` |
