---
lang: sk
---
# ReCaption pre Mac (skúšobne)

Mac môže robiť čítačku pre **TV LG alebo Samsung** namiesto telefónu s Androidom – hodí sa hlavne
s iPhonom. Hra ide z PS5 káblom do TV a hrá sa 🟢 herným účtom ako vždy. Mac sa k PS5 pripojí
cez Remote Play 🔵 účtom pre ReCaption, číta obraz, prekladá a hotové vety posiela do ReCaptionu v TV.
Hrať sa dá aj priamo na Macu (bez TV).

Potrebné: **Mac s Apple Silicon (M1 a novší), macOS 12 alebo novší** v rovnakej domácej sieti ako PS5 a TV,
asi 2 GB miesta. Mac s procesorom Intel zatiaľ nie. Len PS5 (Xbox zatiaľ nie).
Windows: **[ReCaption pre počítač s Windows](pc.md)** – rovnaká aplikácia (verzia 0.8), rovnaké kroky.
Krok za krokom: **[sprievodca nastavením – Mac](../pruvodce.html?lang=sk#tv=lg&na=pc&ko=ps5&os=mac)**.

<a id="stazeni"></a>
## 1. Stiahnuť a spustiť

1. **[Stiahnuť ReCaption-Mac.dmg](https://recaption.pages.dev/stahnout/mac)**.
2. Súbor otvoriť a **ReCaption pretiahnuť do priečinka Aplikácie**, potom ho tam spustiť.
   Nová verzia: Domov ukáže „ReCaption · nová …“ s tlačidlom **Stiahnuť** – pretiahnuť znova do Aplikácií
   (nahradiť), nastavenie zostáva.
3. Aplikácia nie je podpísaná u Applu, macOS ju preto prvýkrát odmietne:
   **Nastavenia systému → Súkromie a bezpečnosť →** dole pri „ReCaption“ **Napriek tomu otvoriť** (Open Anyway).
   (Starší macOS: pravé tlačidlo na ReCaption → **Otvoriť** → **Otvoriť**.)

<a id="povoleni"></a>
## 2. Povolenia (len prvýkrát)

- **Lokálna sieť** a **prichádzajúce spojenia** – na otázku macOS **Povoliť** (PS5 a TV sa hľadajú v domácej sieti,
  TV a telefón sa k Macu pripájajú).
- **Nahrávanie obrazovky** čítačka pre TV ani hranie na Macu nepotrebujú – ReCaption sa k PS5 pripája sám.
  Chce ho len voľba **⚙ → Hra beží v · Iný program** (čítanie okna inej aplikácie): Domov potom ukáže
  „Nahrávanie obrazovky · chýba povolenie“ → **Povoliť**, v Nastaveniach systému zapnúť ReCaption a aplikáciu
  otvoriť znova. Po stiahnutí novej verzie ReCaptionu sa povolenie dáva znova.

<a id="priprava"></a>
## 3. Príprava (len prvýkrát)

Pri prvom spustení vedie sprievodca v aplikácii (Jazyk → Použitie → Príprava → …). Na stránke **Domov** potom:

- **Preklad · chýba → Pripraviť** – stiahne prekladový model pre zvolený jazyk (asi minúta).
  Spojenie s PS5 je v aplikácii, nič ďalšie sa nesťahuje.

<a id="ctecka"></a>
## 4. Čítačka pre TV

1. **⚙ Nastavenia → Použitie → Čítačka pre TV** (na Macu je predvolená, obvykle nie je čo meniť).
2. **PS5 · nespárované → Spárovať** – 🔵 účet pre ReCaption (druhý používateľ na PS5, pozri [návod k PS5](ps5.md#ucet)):
   prihlásiť sa telefónom (aj iPhonom) cez štvorček, potom na PS5 pod 🔵 používateľom **Nastavenia → Systém →
   Remote Play → Spárovať zariadenie** (v staršom systéme Prepojiť zariadenie) a osemmiestne číslo opísať do ReCaptionu.
   Potom na PS5 späť na 🟢 herný účet.
3. ReCaption do TV:
   - **LG priamo z Macu:** ⚙ → Televízor LG → **Nahrať ReCaption do TV LG** (alebo tlačidlo na Domov). Okno prevedie
     vývojárskym režimom a Key Serverom v TV, adresu TV nájde samo, stačí opísať **Passphrase** z aplikácie Developer Mode
     → **Nahrať do TV**. Voľba **Predlžovať vývojársky režim** ho potom raz denne predĺži (Mac musí aspoň občas bežať).
     Náhradná cesta: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung pre počítač](samsung.md#pocitac) (v **Host PC IP** v TV adresa Macu: Nastavenia systému →
     Wi‑Fi → pri sieti **Podrobnosti** → TCP/IP → **Adresa IP**), alebo z telefónu s Androidom podľa [Samsung](samsung.md).
4. V TV spustiť **ReCaption** a vybrať HDMI s PS5 – TV nájde Mac v sieti sama.
5. **Spustiť.** Potom PS5 zapnúť ovládačom – Mac sa pripojí sám, PS5 sám nebudí (dá sa zapnúť
   ⚙ → **Prebúdzať PlayStation**). Obraz z PS5 sa na Macu neukazuje, len sa z neho čítajú titulky.
   Keď PS5 chce kód účtu (4 číslice), opýta sa okno ReCaptionu.
6. Mac nesmie zaspať: na napájaní s otvoreným vekom a v ReCaptione **⚙ → Použitie → Nezhasínať Mac pri preklade · Áno**
   (kým beží preklad, Mac nezaspí a displej nezhasne; po Zastaviť platí zase nastavenie macOS).

Na Domov: **❚❚ Pozastaviť** (preklad stojí, spojenie s PS5 a TV zostáva) a **≡ Titulky na čítanie** (všetky repliky v poradí).

<a id="hrani"></a>
## 5. Hranie priamo na Macu

**⚙ → Použitie → Hrám na Macu** a tlačidlo **Hrať**: hra beží v okne ReCaptionu na Macu 🟢 herným účtom, so zvukom
(⚙ → Hlasitosť hry), a preklad sa ukáže v pruhu cez okno hry (⚙ → Výstup: pruh na Macu, TV, alebo oboje).
Ovládač DualSense, DualShock 4 alebo Xbox (káblom alebo cez Bluetooth: Nastavenia systému → Bluetooth; na otázku macOS
na Bluetooth **Povoliť**), alebo klávesnica: WASD ľavá páčka, šípky smerový kríž, IJKL pravá páčka, Enter ×, Backspace ○,
Q □, E △, Tab touchpad, P tlačidlo PS. **⌃⌘F** alebo dvojklik = celá obrazovka.

Hranie na Macu je zatiaľ málo vyskúšané – keď niečo nejde, pomôže hlásenie (nižšie).

---

## Spoločné pre Windows aj Mac

- **[Ktorý účet PlayStation (podľa použitia)](pc.md#ucet)** – čítačka pre TV 🔵 účtom pre ReCaption, hranie na Macu
  🟢 herným účtom; obe spárovania zostávajú vedľa seba (⚙ → **Účty PlayStation**).
- **[Keď niečo nejde](pc.md#hlaseni)** – ⚙ → O aplikácii → **Poslať vývojárovi**.
- **[Windows a Mac – v čom sa líšia](pc.md#rozdily)**.
