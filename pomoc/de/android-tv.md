---
lang: de
---
# Android TV / Google TV – erste Installation von ReCaption

ReCaption wird nur **einmal** auf den Fernseher oder die Android-Box geladen. Weitere Versionen installieren sich
dann aus der App heraus: Auf der Seite Start erscheint **Aktualisieren** – auswählen und die Installation bestätigen.
Kopplung und Einstellungen bleiben erhalten.

**Code für Downloader:** **7251949** · Kurzadresse (Ausweichweg): `recaption.pages.dev/tv`
**Direkter Link zur App ReCaption TV:** https://recaption.pages.dev/stahnout/tv
(Auf Android TV gehört **ReCaption TV**, auf das Handy **ReCaption**. Die App für das Handy eignet sich nicht für den TV – sie kann keine
Untertitel über dem Spiel zeigen. Wer sie versehentlich auf dem TV hat, sieht auf Start eine Zeile mit der Schaltfläche **Beheben**, die die richtige App selbst installiert.)

Drei Wege, einer genügt: [Downloader auf dem TV](#downloader) (nur Fernbedienung), [vom Android-Handy](#telefon),
[USB-Stick](#usb). Danach der [erste Start](#prvni-spusteni).

**Wo sich was auf dem TV findet** (die Bezeichnungen unterscheiden sich je nach Hersteller etwas):

| | Google TV (Chromecast, neuere Sony, TCL, Philips…) | Ältere Android TV (Shield, ältere Sony, Philips…) |
|---|---|---|
| Einstellungen | Zahnrad oben rechts auf Home | Zahnrad oben rechts auf Home |
| Build-Nummer | System → About → **Android TV OS build** | Device Preferences → About → **Build** |
| Entwickleroptionen | System → **Developer options** | Device Preferences → **Developer options** |
| Unbekannte Quellen | Apps → Security & restrictions → **Unknown sources** | Device Preferences → Security & restrictions → **Unknown sources** |
| Bedienungshilfen | System → **Accessibility** | Device Preferences → **Accessibility** |
| Adresse des TV (IP) | Network & Internet → verbundenes Netz → **IP address** | Network → verbundenes Netz → **IP address** |

<a id="instalace"></a>
<a id="downloader"></a>
## Weg 1: die App Downloader (ohne Computer und ohne Handy)

Die kostenlose App **Downloader** (von AFTVnews, orangefarbenes Symbol mit Pfeil) lädt ReCaption direkt
auf den Fernseher. Es wird nichts vom Handy gesendet oder auf einen USB-Stick kopiert.

### 1. Downloader installieren

1. Auf der Fernbedienung Home drücken und **Google Play** öffnen (auf Google TV: Tab **Apps** → suchen).
2. Nach **Downloader** suchen – richtig ist die App von **AFTVnews** (nicht ähnlich benannte Apps).
3. **Install** und dann **Open** wählen.
4. Beim ersten Start fragt Downloader eventuell nach Zugriff auf Dateien / Medien → **Allow**.
   Das Begrüßungsfenster mit Neuigkeiten wird mit **OK** geschlossen.

### 2. ReCaption herunterladen

1. In Downloader ist links der Eintrag **Home** ausgewählt und rechts eine Zeile für die Adresse. Nach dem Auswählen erscheint
   eine Tastatur.
2. Den Code **7251949** eingeben und **Go** wählen. (Ausweichweg, falls der Code nicht geht: die Adresse **`recaption.pages.dev/tv`**
   – ohne `https://`, Großbuchstaben spielen keine Rolle.)
3. Der Download startet von selbst (Prozente werden angezeigt). Er dauert einen Moment – die Datei hat einige zehn MB.
   - Erscheint statt des Downloads eine Seite mit „ReCaption wird heruntergeladen…“, darauf den gelben
     Link **ReCaption-TV.apk** wählen.
   - Wenn nichts geht, statt der Kurzadresse den vollständigen direkten Link von oben eingeben.

### 3. Downloader die Installation von Apps erlauben (nur beim ersten Mal)

Android installiert eine App nur aus einer App, der das erlaubt wurde. Nach dem Download erscheint daher meist
ein Sicherheitsfenster:

- **Google TV** (Chromecast mit Google TV, Google TV Streamer, neuere Fernseher von Sony, TCL, Philips…):
  im Fenster **Settings** wählen, in der Liste „Install unknown apps“ **Downloader** auf
  **Allowed** stellen und mit Zurück zurückkehren.
- **Ältere Android TV** (und wenn das Fenster nicht erscheint): Settings → Device Preferences (auf manchen TVs Apps) →
  **Security & restrictions** → **Unknown sources** → bei **Downloader** einschalten.
- Fehlt der Eintrag, ist er in den Entwickleroptionen versteckt: siebenmal hintereinander die Build-Nummer wählen
  (Google TV: Settings → System → About → **Android TV OS build**; ältere Android TV:
  Settings → Device Preferences → About → **Build**), bis „You are now a developer“ erscheint. Dann erneut
  Security & restrictions → Unknown sources.

Die Bezeichnungen unterscheiden sich je nach Hersteller etwas; es genügt, nach „unbekannte Apps“ oder „unbekannte Quellen“ zu suchen.

### 4. Installieren

1. Zurück in Downloader fragt das System „Do you want to install this application?“ → **Install**.
   (Erscheint die Frage nicht, die Datei in Downloader erneut herunterladen – jetzt kommt sie.)
2. Es kann ein Fenster **Play Protect** erscheinen – siehe [Wenn die Installation nicht geht](#play-protect).
3. Nach „App installed“ **Open** wählen – ReCaption startet und führt durch die erste
   Einrichtung ([erster Start](#prvni-spusteni)).
4. Downloader bietet dann an, die heruntergeladene Datei zu löschen → **Delete** (spart Platz, sie wird nicht mehr gebraucht).

### 5. ReCaption beim nächsten Mal öffnen

- **Google TV:** Home → **Apps** (oder die Reihe „Your apps“) → **ReCaption TV**.
- **Ältere Android TV:** Home → Reihe **Apps** → **ReCaption TV**. Das Symbol lässt sich dort
  nach vorne verschieben (OK gedrückt halten → Move).

Downloader wird danach nicht mehr gebraucht – er kann bleiben oder deinstalliert werden. **Aktualisierungen laufen dann
in ReCaption von selbst** (Start → Aktualisieren). Bei der ersten Aktualisierung fragt der Fernseher einmal nach der
Erlaubnis zur Installation aus ReCaption – sie wird genauso erteilt wie oben bei Downloader.

<a id="telefon"></a>
## Weg 2: vom Android-Handy (ohne Downloader)

1. ReCaption auf dem Handy installieren: [ReCaption.apk](https://recaption.pages.dev/d/latest/ReCaption.apk)
   ([Installation erlauben](telefon.md#android)). Auf dem Handy öffnet sich **Anmeldung für den Fernseher**.
2. **Auf dem TV einmal das Debugging über das Netzwerk einschalten:** siebenmal die Build-Nummer wählen (Google TV: Settings → System → About →
   **Android TV OS build**; ältere Android TV: Settings → Device Preferences → About →
   **Build**), bis „You are now a developer“ erscheint → zurück → **Developer options** (System bzw. Device Preferences) →
   **USB debugging** einschalten (bzw. **Network debugging** / **ADB**).
   Fire TV: My Fire TV → Developer Options → **ADB debugging**.
3. Auf dem Handy in **Anmeldung für den Fernseher** unten in der Karte „Ich habe einen LG- oder Samsung-Fernseher“ **ReCaption auf Android TV installieren** wählen.
   Das Handy findet den TV im Netz selbst (oder die Adresse des TV vom TV abschreiben: Settings → Network & Internet → verbundenes Netz → IP address).
4. Der TV fragt **„Allow debugging?“** – **Always allow from this computer** ankreuzen und **OK**. ReCaption wird aufgespielt
   und gestartet. Danach kann das Debugging auf dem TV wieder ausgeschaltet werden – weitere Versionen installieren sich aus der App selbst.

Neuere Google TVs, die nur **Wireless debugging** mit Kopplungscode anbieten, unterstützt dieser Weg noch nicht –
bleibt Downloader oben.

<a id="usb"></a>
## Weg 3: USB-Stick

Die APK wird über den direkten Link oben auf dem Handy oder Computer heruntergeladen, auf einen USB-Stick kopiert, dieser wird an den
Fernseher angeschlossen und die APK mit einem Dateimanager geöffnet (z. B. **File Commander** aus Google Play). Die Erlaubnis
„Unknown sources“ bekommt dann der Dateimanager statt Downloader. Auch hier kann ein Fenster **Play
Protect** erscheinen – siehe [Wenn die Installation nicht geht](#play-protect).

<a id="prvni-spusteni"></a>
## Erster Start – der Assistent auf dem TV

Der Assistent hat <!--f:kroky_atv-->6 Schritte<!--/f--> (oben „Schritt X von <!--f:kroky_atv_n-->6<!--/f-->“): **Sprachen** → Gerät und TV → Konsole → Übersetzung (Offline-Paket, DeepL) →
Untertitel anzeigen → Verbindung → Fertig.

- Im Schritt **Sprachen** wird unter den Sprachen gewählt, wie es weitergeht: **<!--f:na_telefon-->📱 Helfer auf einem Android-Handy<!--/f-->** (empfohlen) oder
  **<!--f:na_jine-->🌐 Web im Browser<!--/f-->** – Anmeldung, Kopplung der PS5 und DeepL auf Handy, iPhone oder Computer – oder **<!--f:na_ovladac-->📺 Nur TV-Fernbedienung<!--/f-->**
  (alles mit der Fernbedienung).
  Welcher Weg für welches Gerät: [Mit ReCaption beginnen](zacit.md).
- **Gerät:** **Ganze App auf dem TV** (empfohlen – der TV liest, übersetzt und zeigt selbst). **Nur anzeigen – das Handy liest**
  nur für schwächere TVs: ReCaption auf dem Handy liest und übersetzt, der TV zeigt den Balken ([Assistent](../pruvodce.html?lang=de#tv=atv_display)).
  Umschalten geht jederzeit: ⚙ Einstellungen → Allgemein → **Gerät**. Der Schritt Fernseher wird auf Android TV übersprungen.
- **PlayStation-Anschluss:** Vorher wird das 🔵 Konto für ReCaption auf der PS5 benötigt – [Anleitung zur PS5](ps5.md#ucet).

<a id="zobrazeni"></a>
### Untertitel anzeigen (Bedienungshilfen)

Damit ReCaption den Balken über das Spiel zeichnen kann, muss es einmal in den Bedienungshilfen erlaubt werden:

1. Im Schritt **Untertitel anzeigen** **TV-Einstellungen öffnen** wählen – die Liste der Bedienungshilfen öffnet sich.
   (Manuell: Google TV Settings → System → **Accessibility**; ältere Android TV Settings → Device Preferences →
   **Accessibility**.)
2. Unten in der Liste **ReCaption TV** wählen → einschalten → die Frage des Systems bestätigen (**OK** / **Allow**).
3. Mit **Zurück** auf der Fernbedienung zu ReCaption zurückkehren – die Zeile wird abgehakt und der Assistent geht weiter.

*Schritt 7 des Assistenten (Bild aus der englischen Version der App): „Open TV settings“ = **TV-Einstellungen öffnen**,
„Continue without it“ = **Ohne das fortfahren**.*

Hat der TV keinen Bildschirm für Bedienungshilfen, versucht ReCaption **Über anderen Apps anzeigen** (⚙ Einstellungen → Allgemein).
Nach einer Aktualisierung von ReCaption kann es nötig sein, die Bedienungshilfe für **ReCaption TV** aus- und wieder einzuschalten.

<a id="play-protect"></a>
## Wenn die Installation nicht geht

- Fenster **Play Protect** („App blocked“ / „Unknown app“): **More details** → **Install anyway**
  wählen. ReCaption ist nicht in Google Play, deshalb kennt Play Protect es nicht –
  das ist in Ordnung.
- Fehlt diese Möglichkeit, die Prüfung durch Play Protect ausschalten – der Weg unterscheidet sich je nachdem, ob es Google TV
  oder ein älteres Android TV ist:
  - **Google TV:** Settings (Zahnrad) → **Privacy** → **Security** → „Scan apps with Play
    Protect“ → ausschalten.
  - **Ältere Android TV:** Google Play → Kontosymbol → **Play Protect** → Zahnrad → „Scan apps with Play Protect“
    ausschalten.

  Nach der Installation die Prüfung wieder einschalten.
- **„App not installed“:** zu wenig Speicher – auf dem Fernseher etwas Unnötiges löschen (auch alte Dateien
  in Downloader: links **Files**). Auch ein Neustart des Fernsehers hilft.
- **„App conflicts with an existing package“:** Auf dem Fernseher ist eine alte Version mit anderer Signatur
  (Versionen bis 0.60). Diese deinstallieren (Settings → Apps → ReCaption TV → Uninstall) und erneut installieren.
- **Downloader zeigt einen Fehler beim Herunterladen:** prüfen, ob der Fernseher mit dem Internet verbunden ist, und
  den direkten Link statt der Kurzadresse versuchen.
