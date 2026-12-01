# ReCaption pro Mac (zkušební)

Mac může dělat čtečku pro **TV LG nebo Samsung** místo telefonu s Androidem – hodí se hlavně
s iPhonem. Hra jde z PS5 kabelem do TV a hraje se 🟢 herním účtem jako vždy. Mac se k PS5 připojí
přes Remote Play 🔵 účtem pro ReCaption, čte obraz, překládá a hotové věty posílá do ReCaptionu v TV.
Hrát jde i přímo na Macu (bez TV).

Potřeba: **Mac s Apple Silicon (M1 a novější), macOS 12 nebo novější** ve stejné domácí síti jako PS5 a TV,
asi 2 GB místa. Mac s procesorem Intel zatím ne. Jen PS5 (Xbox zatím ne).
Windows: **[ReCaption pro počítač s Windows](pc.md)** – stejná aplikace (verze 0.8), stejné kroky.
Krok za krokem: **[průvodce nastavením – Mac](pruvodce.html#tv=lg&na=pc&ko=ps5&os=mac)**.

<a id="stazeni"></a>
## 1. Stáhnout a spustit

1. **[Stáhnout ReCaption-Mac.dmg](https://recaption.pages.dev/stahnout/mac)**.
2. Soubor otevřít a **ReCaption přetáhnout do složky Aplikace**, pak ho tam spustit.
   Nová verze: Domů ukáže „ReCaption · nová …“ s tlačítkem **Stáhnout** – přetáhnout znovu do Aplikací
   (nahradit), nastavení zůstává.
3. Aplikace není podepsaná u Applu, macOS ji proto poprvé odmítne:
   **Nastavení systému → Soukromí a zabezpečení →** dole u „ReCaption“ **Přesto otevřít**.
   (Starší macOS: pravé tlačítko na ReCaption → **Otevřít** → **Otevřít**.)

<a id="povoleni"></a>
## 2. Povolení (jen poprvé)

- **Místní síť** a **příchozí spojení** – na dotaz macOS **Povolit** (PS5 a TV se hledají v domácí síti,
  TV a telefon se k Macu připojují).
- **Nahrávání obrazovky** čtečka pro TV ani hraní na Macu nepotřebují – ReCaption se k PS5 připojuje sám.
  Chce ho jen volba **⚙ → Hra běží v · Jiný program** (čtení okna jiné aplikace): Domů pak ukáže
  „Nahrávání obrazovky · chybí povolení“ → **Povolit**, v Nastavení systému zapnout ReCaption a aplikaci
  otevřít znovu. Po stažení nové verze ReCaptionu se povolení dává znovu.

<a id="priprava"></a>
## 3. Příprava (jen poprvé)

Při prvním spuštění vede průvodce v aplikaci (Jazyk → Použití → Příprava → …). Na stránce **Domů** pak:

- **Překlad · chybí → Připravit** – stáhne překladový model pro zvolený jazyk (asi minuta).
  Spojení s PS5 je v aplikaci, nic dalšího se nestahuje.

<a id="ctecka"></a>
## 4. Čtečka pro TV

1. **⚙ Nastavení → Použití → Čtečka pro TV** (na Macu je výchozí, obvykle není co měnit).
2. **PS5 · nespárováno → Spárovat** – 🔵 účet pro ReCaption (druhý uživatel na PS5, viz [návod k PS5](ps5.md#ucet)):
   přihlásit se telefonem (i iPhonem) přes čtvereček, pak na PS5 pod 🔵 uživatelem **Nastavení → Systém →
   Remote Play → Spárovat zařízení** (ve starším systému Propojit zařízení) a osmimístné číslo opsat do ReCaptionu.
   Potom na PS5 zpět na 🟢 herní účet.
3. ReCaption do TV:
   - **LG přímo z Macu:** ⚙ → Televize LG → **Nahrát ReCaption do TV LG** (nebo tlačítko na Domů). Okno provede
     vývojářským režimem a Key Serverem v TV, adresu TV najde samo, stačí opsat **Passphrase** z aplikace Developer Mode
     → **Nahrát do TV**. Volba **Prodlužovat vývojářský režim** ho pak jednou denně prodlouží (Mac musí aspoň občas běžet).
     Náhradní cesta: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung pro počítač](samsung.md#pocitac) (v **Host PC IP** v TV adresa Macu: Nastavení systému →
     Wi‑Fi → u sítě **Podrobnosti** → TCP/IP → **Adresa IP**), nebo z telefonu s Androidem podle [Samsung](samsung.md).
4. V TV spustit **ReCaption** a vybrat HDMI s PS5 – TV najde Mac v síti sama.
5. **Spustit.** Pak PS5 zapnout ovladačem – Mac se připojí sám, PS5 sám nebudí (jde zapnout
   ⚙ → **Probouzet PlayStation**). Obraz z PS5 se na Macu neukazuje, jen se z něj čtou titulky.
   Když PS5 chce kód účtu (4 číslice), zeptá se okno ReCaptionu.
6. Mac nesmí usnout: na napájení s otevřeným víkem a v ReCaptionu **⚙ → Použití → Nezhasínat Mac při překladu · Ano**
   (dokud běží překlad, Mac neusne a displej nezhasne; po Zastavit platí zase nastavení macOS).

Na Domů: **❚❚ Pozastavit** (překlad stojí, spojení s PS5 a TV zůstává) a **≡ Titulky ke čtení** (všechny repliky v pořadí).

<a id="hrani"></a>
## 5. Hraní přímo na Macu

**⚙ → Použití → Hraji na Macu** a tlačítko **Hrát**: hra běží v okně ReCaptionu na Macu 🟢 herním účtem, se zvukem
(⚙ → Hlasitost hry), a překlad se ukáže v pruhu přes okno hry (⚙ → Výstup: pruh na Macu, TV, nebo obojí).
Ovladač DualSense, DualShock 4 nebo Xbox (kabelem nebo přes Bluetooth: Nastavení systému → Bluetooth; na dotaz macOS
na Bluetooth **Povolit**), nebo klávesnice:
WASD levá páčka, šipky směrový kříž, IJKL pravá páčka, Enter ×, Backspace ○, Q □, E △, Tab touchpad, P tlačítko PS.
**⌃⌘F** nebo dvojklik = celá obrazovka.

Hraní na Macu je zatím málo vyzkoušené – když něco nejde, pomůže hlášení (níž).

---

## Společné pro Windows i Mac

- **[Který účet PlayStation (podle použití)](pc.md#ucet)** – čtečka pro TV 🔵 účtem pro ReCaption, hraní na Macu
  🟢 herním účtem; obě spárování zůstávají vedle sebe (⚙ → **Účty PlayStation**).
- **[Když něco nejde](pc.md#hlaseni)** – ⚙ → O aplikaci → **Poslat vývojáři**.
- **[Windows a Mac – v čem se liší](pc.md#rozdily)**.

---
*[English version →](en/mac.md)*
