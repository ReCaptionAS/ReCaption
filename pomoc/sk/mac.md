---
lang: sk
---
# ReCaption pre Mac (skúšobne)

Mac môže robiť čítačku pre **TV LG alebo Samsung** namiesto telefónu s Androidom – hodí sa hlavne
s iPhonom. Hra ide z PS5 káblom do TV a hrá sa 🟢 herným účtom ako vždy. Mac sa k PS5 pripojí
cez Remote Play 🔵 účtom pre ReCaption, číta obraz, prekladá a hotové vety posiela do ReCaptionu v TV.

Potrebné: **Mac s Apple Silicon (M1 a novší), macOS 12 alebo novší** v rovnakej domácej sieti ako PS5 a TV,
asi 2 GB miesta. Mac s procesorom Intel zatiaľ nie.
Windows: **[ReCaption pre počítač s Windows](pc.md)** – rovnaká aplikácia, rovnaké kroky.

<a id="stazeni"></a>
## 1. Stiahnuť a spustiť

1. **ReCaption-Mac.dmg zatiaľ na stiahnutie nie je** – verzia pre Mac sa ešte pripravuje. Tu sa odkaz objaví, keď bude hotová.
   <!-- po prvom vydaní „mac“ vrátiť: **[Stiahnuť ReCaption-Mac.dmg](https://recaption.pages.dev/d/mac/ReCaption-Mac.dmg)**. -->
2. Súbor otvoriť a **ReCaption pretiahnuť do priečinka Aplikácie**, potom ho tam spustiť.
   Nová verzia = stiahnuť a pretiahnuť znova, nastavenie zostáva.
3. Aplikácia nie je podpísaná u Applu, macOS ju preto prvýkrát odmietne:
   **Nastavenia systému → Súkromie a bezpečnosť →** dole pri „ReCaption“ **Napriek tomu otvoriť** (Open Anyway).
   (Starší macOS: pravé tlačidlo na ReCaption → **Otvoriť** → **Otvoriť**.)

<a id="povoleni"></a>
## 2. Povolenia (len prvýkrát)

- **Lokálna sieť** a **prichádzajúce spojenia** – na otázku macOS **Povoliť** (PS5 a TV sa hľadajú v domácej sieti,
  TV a telefón sa k Macu pripájajú).
- **Nahrávanie obrazovky** – bez neho Mac obraz okna hry nevydá. Na stránke Domov riadok
  „Nahrávanie obrazovky · chýba povolenie“ → **Povoliť**, v Nastaveniach systému zapnúť ReCaption a aplikáciu
  otvoriť znova. Po stiahnutí novej verzie ReCaptionu sa povolenie dáva znova.

<a id="priprava"></a>
## 3. Príprava (len prvýkrát)

Na stránke **Domov**:

- **Preklad · chýba → Pripraviť** – stiahne prekladový model pre zvolený jazyk (asi minúta).
- **chiaki-ng · chýba → Stiahnuť** – program pre Remote Play, cez ktorý sa Mac k PS5 pripojí.

<a id="ctecka"></a>
## 4. Čítačka pre TV

1. **⚙ Nastavenia → Použitie → Čítačka pre TV** (na Macu je predvolená, obvykle nie je čo meniť).
2. **PS5 · nespárované → Spárovať** – 🔵 účet pre ReCaption (druhý používateľ na PS5, pozri [návod k PS5](ps5.md#ucet)):
   prihlásiť sa telefónom (aj iPhonom) cez štvorček, potom na PS5 pod 🔵 používateľom **Settings → System →
   Remote Play → Pair Device** (v staršom systéme Link Device) a osemmiestne číslo odpísať do ReCaptionu.
   Potom na PS5 späť na 🟢 herný účet.
3. ReCaption do TV: s telefónom s Androidom podľa [LG](lg.md) / [Samsung](samsung.md); len z Macu
   [LG cez webOS Dev Manager](lg.md#pocitac) / [Samsung cez Apps2Samsung pre počítač](samsung.md#pocitac).
4. V TV spustiť **ReCaption** a vybrať HDMI s PS5 – TV nájde Mac v sieti sama.
5. **Spustiť.** Potom PS5 zapnúť ovládačom – Mac sa pripojí sám, PS5 sám nebudí. Okno chiaki-ng môže zostať
   za inými oknami, len ho **neminimalizovať** (minimalizované okno Mac nespozná a ReCaption ho neohlási).
   Zvuk z Macu je vypnutý.
6. Mac nesmie zaspať: na napájaní s otvoreným vekom a v ReCaptione **⚙ → Použitie → Nezhasínať Mac pri preklade · Áno**
   (kým beží preklad, Mac nezaspí a displej nezhasne; po Zastaviť platí zase nastavenie macOS).

<a id="hrani"></a>
## 5. Hranie priamo na Macu

**⚙ → Použitie → Hrám na Macu** a tlačidlo **Hrať**: hra beží v okne chiaki-ng na Macu 🟢 herným účtom
a preklad sa ukáže v pruhu cez okno hry (⚙ → Výstup: pruh na Macu, TV, alebo oboje).

---

## Spoločné pre Windows aj Mac

- **[Ktorý účet PlayStation (podľa použitia)](pc.md#ucet)** – čítačka pre TV 🔵 účtom pre ReCaption, hranie na Macu
  🟢 herným účtom; obe spárovania zostávajú vedľa seba.
- **[Windows a Mac – v čom sa líšia](pc.md#rozdily)**.
