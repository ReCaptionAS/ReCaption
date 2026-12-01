---
lang: de
---
# Fernseher von Samsung

Ein TV von Samsung kann das Spielbild nicht selbst lesen: Es liest und übersetzt **ReCaption auf einem Android-Handy** (oder einer Android-Box,
experimentell einem Computer – [Windows](pc.md) / [Mac](mac.md)) und schickt fertige Sätze an den TV. Auf den TV kommt nur eine kleine App ReCaption.

Samsung lässt eine eigene App nur im Entwicklermodus auf den Fernseher und nur, wenn sie für genau diesen
Fernseher signiert ist. Beides erledigt kostenlos die App **Apps2Samsung** auf einem Android-Handy – ohne Computer,
in etwa 10 Minuten. In ReCaption auf dem Handy: Einrichtungsassistent, Schritt **Fernseher** (Samsung gewählt) → Schaltfläche
**ReCaption auf Samsung-Fernseher installieren** (später auch auf Start oder in Einrichtung → Kapitel 3). Die Seite führt durch alles
und erkennt selbst, sobald sich ReCaption vom Fernseher meldet.

<a id="vyvojarsky"></a>
## 1. Entwicklermodus auf dem Fernseher

Auf der Fernbedienung **Home** → Kachel **Apps** → dort auf der Fernbedienung **1 2 3 4 5** eingeben (Fernbedienung ohne Zahlen:
Taste **123** und die Zahlen auf dem Bildschirm) → Fenster Developer mode: **On** → bei **Host PC IP** die Adresse des **Handys** eingeben,
auf dem Apps2Samsung laufen wird (nicht eines Computers). Die Adresse zeigt die Seite von ReCaption auf dem Handy (Zeile **Host PC IP · …**),
sonst steht sie auf dem Handy unter: Einstellungen → WLAN → verbundenes Netz → Details (IP-Adresse). **OK** und den Fernseher neu starten:
die Ein/Aus-Taste der Fernbedienung gedrückt halten, bis der TV ausgeht und wieder hochfährt. Nach dem Neustart steht in Apps oben
**Developer mode**.

<a id="apps2samsung"></a>
## 2. Apps2Samsung auf das Handy (Android)

👉 [Apps2Samsung herunterladen (Release-Seite, Datei `…-android.apk`)](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)

Alternative Wege:
- [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Apps2Samsung/Apps2Samsung) – überwacht Aktualisierungen selbst,
- F-Droid / Droid-ify / Neo Store: das Repository `https://apps2samsung.com/fdroid/repo` hinzufügen,
- Startseite: [apps2samsung.com](https://apps2samsung.com) · Quelle: [github.com/Apps2Samsung/Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung).

Nötig ist Version **3.3.1 oder neuer** (sie kennt den Link zum Hinzufügen von ReCaption). Vom iPhone lässt sich ReCaption nicht auf den Samsung-TV installieren – siehe [iPhone](#iphone).

<a id="zdroj"></a>
## 3. ReCaption in Apps2Samsung

Im Assistenten von ReCaption **ReCaption zu Apps2Samsung hinzufügen** drücken (auf einem Fernseher den QR-Code
mit dem Handy scannen) und das Hinzufügen in Apps2Samsung bestätigen. Oder dieser Link:

👉 [ReCaption zu Apps2Samsung hinzufügen](https://apps2samsung.com/source?url=https%3A%2F%2Frecaption.pages.dev%2Fd%2Flatest%2Fapps2samsung.json)

Manuell: in Apps2Samsung **⋯ → Add a source** und die Adresse einfügen
`https://recaption.pages.dev/d/latest/apps2samsung.json`

<a id="instalace"></a>
## 4. Installieren

In Apps2Samsung den Fernseher wählen und bei ReCaption **Install** antippen. Beim ersten Mal ist eine Anmeldung mit einem Samsung-Konto
nötig (kostenlos) – Apps2Samsung erstellt damit die Signatur für diesen Fernseher und verwendet sie beim nächsten Mal wieder.
Dann am Fernseher ReCaption starten; der Assistent in ReCaption zeigt „fertig“.

👉 [ReCaption in Apps2Samsung öffnen](https://apps2samsung.com/install?app=ReCaption) – öffnet in Apps2Samsung direkt ReCaption (klappt nach Schritt 3).

**Aktualisierung:** Meldet ReCaption eine ältere App auf dem Fernseher, genügt in Apps2Samsung bei ReCaption
**Update** (dasselbe Samsung-Konto wie beim letzten Mal).

<a id="nejde"></a>
## Klappt es nicht?

Der Reihe nach prüfen (die Seite im Handy zeigt das selbst im Schritt **ReCaption auf dem TV installiert** → **Klappt es nicht? Prüfung**):

1. **Handy und TV im selben heimischen WLAN** – kein Gastnetz, VPN am Handy aus.
2. **TV eingeschaltet**, nicht im Standby – ReCaption im Handy zeigt ihn dann als „Samsung-TV im Netz“.
3. **Entwicklermodus für dieses Handy an**: Host PC IP im TV = Adresse des Handys mit Apps2Samsung, und der TV **nach dem
   Einschalten neu gestartet** (Ein/Aus-Taste ~5 s halten).

Die häufigsten Meldungen von Apps2Samsung:

- **No TV found** – Punkte 1 und 2. In Apps2Samsung kann man auf die TV-Liste tippen und die Adresse des TV von Hand eingeben.
- **Fix Developer Mode** oder **IP doesn't match** – Host PC IP im TV ist ein anderes Gerät (oft nachdem sich die Adresse des
  Handys geändert hat, siehe [Feste Adresse des Handys](#pevna-adresa)). Am TV: Apps → 1 2 3 4 5 → Host PC IP = Adresse des
  Handys → OK → TV neu starten.
- **Restart the TV first** – Ein/Aus-Taste ~5 s halten oder den TV eine Minute vom Strom trennen.
- **This source is already in the list** – ReCaption ist schon in Apps2Samsung, weiter mit Schritt 4.
- **Author Certificate mismatch** – ReCaption im TV stammt aus einer anderen Quelle oder von einem anderen Samsung-Konto:
  im TV deinstallieren und neu installieren.
- **Invalid certificate chain** / **Invalid format of certificate** – der TV braucht Internet (er prüft die Signatur online);
  in den Einstellungen von Apps2Samsung das **Samsung**-Zertifikat (nicht Tizen) wählen und mit einem Samsung-Konto anmelden.
- **insufficient space** – den TV eine Minute vom Strom trennen und erneut versuchen.
- **connection reset by peer** – am Handy VPN, Werbeblocker und privates DNS ausschalten.

<a id="pevna-adresa"></a>
## Feste Adresse des Handys

Der TV nimmt ein App-Update nur von der Adresse an, die in ihm als **Host PC IP** gespeichert ist. Der Router gibt dem
Handy aber manchmal eine andere Adresse (nach einem Router-Neustart, nach längerer Zeit außer Haus) – dann schlägt
**Update** in Apps2Samsung fehl und der TV meldet eine andere Host PC IP. Die ältere App im TV funktioniert normal weiter,
sie lässt sich nur nicht aktualisieren.

Am sichersten die Adresse des Handys im Router **reservieren**: in der Router-Verwaltung (meist `192.168.1.1` oder
`192.168.0.1`, Zugangsdaten auf dem Aufkleber) **DHCP** → **Adressreservierung** / **Statisches DHCP** / **Address
Reservation** öffnen, das Handy wählen und speichern. Das Handy bekommt dann immer dieselbe Adresse. Ohne Zugang zum
Router die Adresse im Handy fest einstellen: Einstellungen → WLAN → verbundenes Netz → **IP-Einstellungen: Statisch**
(eine Adresse außerhalb des Bereichs, den der Router vergibt, die übrigen Werte aus den Netzdetails übernehmen).

Wenn sich die Adresse schon geändert hat: am TV das Fenster Developer mode erneut öffnen (Apps → **1 2 3 4 5**), als
**Host PC IP** die neue Adresse des Handys eintragen (zeigt ReCaption im TV und die Seite im Handy) und den TV neu starten.

<a id="dal"></a>
## 5. Wie es weitergeht

1. Im Assistenten von ReCaption auf dem Handy **Weiter**: Offline-Übersetzung, Bessere Übersetzung (DeepL, optional) und im Schritt
   **PlayStation-Anschluss** die PS5 mit dem 🔵 Konto für ReCaption koppeln ([Anleitung zur PS5](ps5.md#ucet)).
2. Beim Spielen: am TV **ReCaption** starten (Home → Apps) und darin den HDMI-Eingang mit der PS5 wählen; auf dem Handy auf Start
   **Übersetzung starten**. Das Handy findet den TV selbst, dasselbe WLAN genügt.
3. **Der Bildschirm des Handys darf nicht ausgehen.** Mit ausgeschaltetem Bildschirm liest das Handy (vor allem Samsung) die Untertitel bis zu 10× langsamer und die Übersetzung
   steht fast still. In ReCaption **⚙ Einstellungen → Allgemein → Telefonbildschirm anlassen** (der Bildschirm bleibt gedimmt; die App fragt danach
   beim ersten Start). Das Handy am besten am Ladegerät.

<a id="iphone"></a>
## iPhone

Vom iPhone lässt sich ReCaption nicht auf einen Samsung-TV installieren (eine App, die auf den TV installiert, lässt Apple
auf dem iPhone nicht zu). Es reicht, das **einmal vom Computer oder von einem Android-Handy** (auch einem geliehenen) zu
erledigen – danach liest und übersetzt ReCaption auf dem iPhone die Untertitel, das Android-Handy wird nicht mehr gebraucht.

- **Vom Android-Handy:** [ReCaption für Android](https://recaption.pages.dev/stahnout/telefon) installieren und die Schritte
  1–4 durchgehen (Host PC IP = Adresse dieses Handys).
- **Vom Computer:** Apps2Samsung für Windows / Mac – [Anleitung unten](#pocitac) (Host PC IP = Adresse des Computers).

<a id="pocitac"></a>
## Ohne Android-Handy: Computer (Tizen Studio)

Lesegerät ist dann ReCaption auf dem Computer ([Windows](pc.md) / [Mac](mac.md), experimentell) oder eine Android-Box.

1. Entwicklermodus wie in Punkt 1, bei **Host PC IP** aber die Adresse des **Computers** (Windows: Einstellungen → Netzwerk und Internet →
   WLAN oder Ethernet → Eigenschaften → IPv4-Adresse; Mac: Systemeinstellungen → WLAN → Details → TCP/IP → IP-Adresse).
2. Am einfachsten: [Apps2Samsung für Computer](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)
   (Windows, macOS, Linux) – die Quelle ReCaption wie in Punkt 3 hinzufügen (**⋯ → Add a source** und die Adresse
   `https://recaption.pages.dev/d/latest/apps2samsung.json`) und weiter wie in Punkt 4.
3. Sonst Tizen Studio: [ReCaption-Samsung.wgt](https://recaption.pages.dev/d/latest/ReCaption-Samsung.wgt) herunterladen
   (in ReCaption für Android auch über den Samsung-Assistenten → **Ohne Android-Handy: Computer** → Datei speichern) und
   👉 [Tizen Studio installieren (Samsung)](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html)
   – wenn der Link nicht funktioniert, nach **„Tizen Studio install TV SDK“** suchen. In Tizen Studio die Datei mit einem
   Samsung-Zertifikat signieren und auf den Fernseher laden (beim ersten Mal 30–60 Minuten).
