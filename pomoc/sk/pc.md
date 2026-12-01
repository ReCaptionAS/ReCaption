---
lang: sk
---
# ReCaption pre počítač s Windows (skúšobne)

Počítač môže robiť čítačku pre **TV LG alebo Samsung** namiesto telefónu s Androidom – hodí sa hlavne
s iPhonom. Hra ide z PS5 káblom do TV a hrá sa 🟢 herným účtom ako vždy. Počítač sa k PS5 pripojí
cez Remote Play 🔵 účtom pre ReCaption, číta obraz, prekladá a hotové vety posiela do ReCaptionu v TV.

Potrebné: **Windows 10 alebo 11 (64 bit)** v rovnakej domácej sieti ako PS5 a TV, asi 1,5 GB miesta.
Mac (Apple Silicon): **[ReCaption pre Mac](mac.md)** – rovnaká aplikácia, vlastné kroky na stiahnutie a povolenia.
Krok za krokom: **[sprievodca nastavením – Windows](../pruvodce.html?lang=sk#tv=lg&na=pc&ko=ps5&os=win)**.

<a id="stazeni"></a>
## 1. Stiahnuť a spustiť

1. **[Stiahnuť ReCaption-PC.zip](https://recaption.pages.dev/stahnout/pc)** (asi 250 MB).
2. ZIP rozbaliť (pravé tlačidlo → **Extrahovať všetko**) napríklad do Dokumentov a v priečinku spustiť **ReCaption.exe**.
   Nič sa neinštaluje; zmazaním priečinka ReCaption zmizne. Nová verzia: Domov ukáže „ReCaption · nová …“ s tlačidlom **Stiahnuť** – rozbaliť znova, nastavenie zostáva.
3. Aplikácia nie je podpísaná, Windows preto môže ukázať „Systém Windows ochránil váš počítač“ –
   **Ďalšie informácie → Napriek tomu spustiť**.

<a id="povoleni"></a>
## 2. Povolenia (len prvýkrát)

- **Brána firewall** – na otázku Windows **Povoliť prístup** (PS5 a TV sa hľadajú v domácej sieti, TV a telefón
  sa k počítaču pripájajú).
- Nič ďalšie nie je potrebné – ReCaption sa k PS5 pripája sám.

<a id="priprava"></a>
## 3. Príprava (len prvýkrát)

Pri prvom spustení vedie sprievodca v aplikácii (Jazyk → Použitie → Príprava → …). Na stránke **Domov** potom:

- **Preklad · chýba → Pripraviť** – stiahne prekladový model pre zvolený jazyk (asi minúta).
  Spojenie s PS5 je v aplikácii, nič ďalšie sa nesťahuje.

<a id="ctecka"></a>
## 4. Čítačka pre TV

1. **⚙ Nastavenia → Použitie → Čítačka pre TV** (vo Windows je predvolené Hrám na PC).
2. **PS5 · nespárované → Spárovať** – 🔵 účet pre ReCaption (druhý používateľ na PS5, pozri [návod k PS5](ps5.md#ucet)):
   prihlásiť sa telefónom (aj iPhonom) cez štvorček, potom na PS5 pod 🔵 používateľom **Nastavenia → Systém →
   Remote Play → Spárovať zariadenie** (v staršom systéme Prepojiť zariadenie) a osemmiestne číslo opísať do ReCaptionu.
   Potom na PS5 späť na 🟢 herný účet.
3. ReCaption do TV:
   - **LG priamo z počítača:** ⚙ → Televízor LG → **Nahrať ReCaption do TV LG** (alebo tlačidlo na Domov). Okno prevedie
     vývojárskym režimom a Key Serverom v TV, adresu TV nájde samo, stačí opísať **Passphrase** z aplikácie Developer Mode
     → **Nahrať do TV**. Voľba **Predlžovať vývojársky režim** ho potom raz denne predĺži (počítač musí aspoň občas bežať).
     Náhradná cesta: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung pre počítač](samsung.md#pocitac) (v **Host PC IP** v TV adresa počítača: Nastavenia → Sieť
     a internet → Vlastnosti → **Adresa IPv4**), alebo z telefónu s Androidom podľa [Samsung](samsung.md).
4. V TV spustiť **ReCaption** a vybrať HDMI s PS5 – TV nájde počítač v sieti sama.
5. **Spustiť.** Potom PS5 zapnúť ovládačom – počítač sa pripojí sám, PS5 sám nebudí (dá sa zapnúť
   ⚙ → **Prebúdzať PlayStation**). Obraz z PS5 sa na počítači neukazuje, len sa z neho čítajú titulky.
   Keď PS5 chce kód účtu (4 číslice), opýta sa okno ReCaptionu.
6. Počítač nesmie zaspať: na napájaní a v ReCaptione **⚙ → Použitie → Nezhasínať PC pri preklade · Áno** (kým beží preklad,
   PC nezaspí a displej nezhasne; po Zastaviť platí zase nastavenie Windows).

Na Domov: **❚❚ Pozastaviť** (preklad stojí, spojenie s PS5 a TV zostáva) a **≡ Titulky na čítanie** (všetky repliky v poradí).

<a id="hrani"></a>
## 5. Hranie priamo na počítači

**⚙ → Použitie → Hrám na PC** a tlačidlo **Hrať**: hra beží v okne ReCaptionu na počítači 🟢 herným účtom, so zvukom
(⚙ → Hlasitosť hry), a preklad sa ukáže v pruhu cez okno hry (⚙ → Výstup: pruh na PC, TV, alebo oboje).
Ovládač Xbox, DualSense alebo DualShock 4 (aj vibrácie; ⚙ → Vibrácie ovládača), alebo klávesnica: WASD ľavá páčka, šípky
smerový kríž, IJKL pravá páčka, Enter ×, Backspace ○, Q □, E △, Tab touchpad, P tlačidlo PS. **F11** alebo dvojklik = celá obrazovka.
Herný handheld s Windows (Legion Go, ROG Ally…) ReCaption spozná sám (⚙ → Herný handheld).

Čo ďalšie vie okno (rovnako ako aplikácia v telefóne): Nápoveda, Titulky → Hra (menu, tipy, telefón v hre, menu vpravo dole,
pokyny pri predmetoch), vlastný slovník, ⚙ → O aplikácii → Jazyk aplikácie.

---

## Spoločné pre Windows aj Mac

<a id="ucet"></a>
### Ktorý účet PlayStation (podľa použitia)

Obe použitia majú vlastné spárovanie a vlastný účet – prepnutie v ⚙ → Použitie nič nezmaže.

| ⚙ → Použitie | Kde sa hrá | Účet pri spárovaní | Na PS5 pri spárovaní |
|---|---|---|---|
| **Čítačka pre TV** | na PS5, obraz káblom do TV | 🔵 **účet pre ReCaption** (druhý používateľ na PS5, [návod](ps5.md#ucet)) | prepnúť na 🔵, Remote Play → Pair Device; potom späť na 🟢 |
| **Hrám na PC / na Macu** | v okne ReCaptionu na počítači | 🟢 **herný účet** – druhý účet tu nie je potrebný | pod 🟢 herným používateľom povoliť Remote Play (Enable Remote Play) a Pair Device |

- E-mail a heslo sa píšu len na stránke Sony – v telefóne cez štvorček z okna ReCaptionu, alebo tlačidlom
  **Prihlásiť v prehliadači** na tomto počítači. Do ReCaptionu sa heslo nepíše.
- **Pozor pri Čítačke pre TV:** prehliadač v počítači býva prihlásený 🟢 herným účtom (z hrania alebo z PlayStation Store)
  a Sony sa potom na heslo neopýta a vezme ten. Preto sa prihlásiť v anonymnom okne alebo telefónom. (Herný účet, ktorým
  už bolo spárované Hrám na PC / na Macu, ReCaption spozná sám: „Účet · herný účet“.)
- V hre na PS5 (Čítačka pre TV) sa hrá ďalej 🟢 herným účtom. Spárovaný 🔵 účet sa k PS5 pripája sám po Spustiť.

<a id="hlaseni"></a>
### Keď niečo nejde

**⚙ → O aplikácii → Poslať vývojárovi** (aplikácia pre PC je zatiaľ po česky: *O aplikaci → Poslat vývojáři*): krátko napísať,
čo sa stalo, a Poslať. ReCaption pošle hlásenie o stave (bez hesiel, kľúčov a čísel účtu) a ukáže kód, napríklad
`K7M2-QX9P` – ten poslať vývojárovi.

<a id="rozdily"></a>
### Windows a Mac

Okno aplikácie, stránky Domov / Titulky / ⚙ Nastavenia, čítanie, preklad, DeepL, profily hier aj posielanie do TV sú rovnaké.
Líši sa len to, čo dovolí systém:

| | Windows | Mac |
|---|---|---|
| Počítač | Windows 10 / 11, 64 bit | Apple Silicon (M1 a novší), macOS 12+ |
| Balík | `ReCaption-PC.zip` → ReCaption.exe | `ReCaption-Mac.dmg` → priečinok Aplikácie |
| Predvolené použitie | Hrám na PC | Čítačka pre TV |
| Povolenia | brána firewall | Lokálna sieť (Nahrávanie obrazovky len s ⚙ → Hra beží v · Iný program; Bluetooth pre ovládač) |
| Celá obrazovka pri hraní | F11 alebo dvojklik | ⌃⌘F alebo dvojklik |
| Kľúč DeepL | zašifrovaný cez Windows | Kľúčenka |
| Nezhasínať pri preklade | ⚙ → Nezhasínať PC (PC nezaspí, displej nezhasne) | ⚙ → Nezhasínať Mac (navyše veko nechať otvorené) |
| Záznam hry do priečinka | `zaznamy` vedľa priečinka ReCaption | `~/Library/Application Support/ReCaptionTools/zaznamy` |
