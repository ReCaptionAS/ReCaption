---
lang: de
---
# Fernseher von LG – Entwicklermodus (nur beim ersten Mal)

Ein TV von LG kann das Spielbild nicht selbst lesen: Es liest und übersetzt **ReCaption auf einem Android-Handy** (oder einer Android-Box,
experimentell einem Computer – [Windows](pc.md) / [Mac](mac.md)) und schickt fertige Sätze an den TV. Auf den TV kommt daher nur eine kleine App
ReCaption – vom Handy aus, und dafür braucht der TV den eingeschalteten **Entwicklermodus** (kostenlos).

Wo das in ReCaption auf dem Handy geht: Einrichtungsassistent, Schritt **Fernseher** → Schaltfläche **ReCaption auf LG-Fernseher installieren**
(später auch auf Start oder in Einrichtung → Kapitel 3). Die Seite auf dem Handy zeigt dieselben Schritte wie hier und hakt erledigte selbst ab.

<a id="ucet"></a>
## 1. LG-Entwicklerkonto (kostenlos)

👉 **[Entwicklerseite von LG öffnen](https://webostv.developer.lge.com/)** → oben rechts **Sign In**
→ **Create Account** (LG-Konto anlegen). E-Mail und Passwort genügen; das Konto ist kostenlos.

Wenn der Link nicht funktioniert:
- [Anleitung von LG zur App Developer Mode](https://webostv.developer.lge.com/develop/getting-started/developer-mode-app)
- [Community-Anleitung von webOS Brew](https://www.webosbrew.org/devmode/)
- oder suchen nach: **„LG webOS TV developer account sign up“**

E-Mail und Passwort am besten notieren – am Fernseher werden sie mit der Fernbedienung eingegeben.

<a id="aplikace"></a>
## 2. App Developer Mode auf dem Fernseher

1. Auf der Fernbedienung **Home** (Häuschen) drücken und den **LG Content Store** öffnen (auf neueren TVs die Kachel **Apps**).
2. Mit der Lupe nach **Developer Mode** suchen und **Installieren** wählen.
3. Die App starten (Home → App-Liste → **Developer Mode**) und mit dem Konto aus Schritt 1 anmelden.
4. **Dev Mode Status** einschalten und den Neustart bestätigen. Der Fernseher startet neu.

<a id="key-server"></a>
## 3. Key Server

Nach dem Neustart die App **Developer Mode** erneut öffnen und **Key Server** einschalten. Auf ihrem Bildschirm stehen die Adresse des Fernsehers
(**IP**) und die **Passphrase** (6 Zeichen). Auf dem Handy liest ReCaption sie mit den Schaltflächen **📷** unter den Feldern per Kamera – nichts
muss abgeschrieben werden (manuell geht es auch).

## 4. ReCaption installieren

Auf der Seite **ReCaption auf dem LG-TV** auf dem Handy **Auf Fernseher installieren** wählen (bei einer älteren Version **Auf Fernseher aktualisieren**). ReCaption
wird auf dem TV installiert und gestartet. Beim nächsten Mal ist die Passphrase nicht mehr nötig.

## 5. Wie es weitergeht

1. Im Assistenten auf dem Handy **Weiter**: Offline-Übersetzung, Bessere Übersetzung (DeepL, optional) und im Schritt
   **PlayStation-Anschluss** die PS5 mit dem 🔵 Konto für ReCaption koppeln ([Anleitung zur PS5](ps5.md#ucet)).
2. Beim Spielen: am TV **ReCaption** starten (Home → App-Liste) und darin den HDMI-Eingang mit der PS5 wählen; auf dem Handy auf Start
   **Übersetzung starten**. Das Handy findet den TV selbst, dasselbe WLAN genügt.
3. **Der Bildschirm des Handys darf nicht ausgehen.** Mit ausgeschaltetem Bildschirm liest das Handy (vor allem Samsung) die Untertitel bis zu 10× langsamer und die Übersetzung
   steht fast still. In ReCaption **⚙ Einstellungen → Allgemein → Telefonbildschirm anlassen** (der Bildschirm bleibt gedimmt; die App fragt danach
   beim ersten Start). Das Handy am besten am Ladegerät.

<a id="pocitac"></a>
## Ohne Android-Handy: Computer (experimentell)

**Am einfachsten (ab Version 0.8):** ReCaption für [Windows](pc.md) und [Mac](mac.md) installiert die App selbst auf dem TV –
⚙ → LG-TV → **ReCaption auf LG-TV installieren** (nur die Passphrase aus der App Developer Mode nötig), und mit der Option
**Entwicklermodus verlängern** verlängert es ihn auch. Der folgende Weg mit webOS Dev Manager ist ein Ersatzweg.

Wenn ReCaption auf dem Computer ([Windows](pc.md) / [Mac](mac.md)) das Lesegerät ist und kein Android-Handy vorhanden ist (etwa nur ein iPhone), wird die App
vom Computer aus mit dem kostenlosen Community-Programm **webOS Dev Manager** (Windows / macOS / Linux) auf den TV geladen:

1. Schritte 1–3 oben (LG-Konto, Developer Mode, Dev Mode Status, Key Server).
2. Die App für den TV herunterladen: [ReCaption-LG.ipk](https://recaption.pages.dev/d/latest/ReCaption-LG.ipk) (z. B. auf den Desktop).
3. 👉 [webOS Dev Manager herunterladen](https://github.com/webosbrew/dev-manager-desktop/releases/latest)
   (Windows: Datei `…_x64_en-US.msi`, Mac: `….dmg`) und installieren.
4. Im webOS Dev Manager den TV hinzufügen (**Add device**: Adresse aus der App Developer Mode, Passphrase vom selben Bildschirm),
   dann **Apps** → **Install** → `ReCaption-LG.ipk` auswählen. Auf dem TV erscheint die App **ReCaption**.

Aktualisierungen genauso (`ReCaption-LG.ipk` erneut herunterladen und installieren). Der Weg mit webOS Dev Manager wurde mit ReCaption
noch nicht ausprobiert – falls er nicht klappt, hilft die [Anleitung von webOS Brew](https://www.webosbrew.org/devmode/).

## Gut zu wissen
- Der Entwicklermodus läuft nach einiger Zeit ab (ReCaption zeigt, wie viel Zeit bleibt). Verlängert wird er am Fernseher:
  App Developer Mode → **Extend**, oder ReCaption verlängert ihn selbst einmal täglich mit der Option
  ⚙ → Allgemein → **Entwicklermodus verlängern** (standardmäßig aus). Läuft er ganz ab, verschwindet ReCaption vom TV – dann Schritte 2–4 wiederholen.
- Mit einem LG-Konto kann der Entwicklermodus nur auf einem Fernseher gleichzeitig aktiv sein.
