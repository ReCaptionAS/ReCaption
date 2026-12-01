# ReCaption pro počítač s Windows (zkušební)

Počítač může dělat čtečku pro **TV LG nebo Samsung** místo telefonu s Androidem – hodí se hlavně
s iPhonem. Hra jde z PS5 kabelem do TV a hraje se 🟢 herním účtem jako vždy. Počítač se k PS5 připojí
přes Remote Play 🔵 účtem pro ReCaption, čte obraz, překládá a hotové věty posílá do ReCaptionu v TV.

Potřeba: **Windows 10 nebo 11 (64 bit)** ve stejné domácí síti jako PS5 a TV, asi 1,5 GB místa.
Mac (Apple Silicon): **[ReCaption pro Mac](mac.md)** – stejná aplikace, vlastní kroky pro stažení a povolení.
Krok za krokem: **[průvodce nastavením – Windows](pruvodce.html#tv=lg&na=pc&ko=ps5&os=win)**.

<a id="stazeni"></a>
## 1. Stáhnout a spustit

1. **[Stáhnout ReCaption-PC.zip](https://recaption.pages.dev/stahnout/pc)** (asi 250 MB).
2. ZIP rozbalit (pravé tlačítko → **Extrahovat vše**) třeba do Dokumentů a ve složce spustit **ReCaption.exe**.
   Nic se neinstaluje; smazáním složky ReCaption zmizí. Nová verze: Domů ukáže „ReCaption · nová …“ s tlačítkem **Stáhnout** – rozbalit znovu, nastavení zůstává.
3. Aplikace není podepsaná, Windows proto může ukázat „Systém Windows ochránil váš počítač“ –
   **Další informace → Přesto spustit**.

<a id="povoleni"></a>
## 2. Povolení (jen poprvé)

- **Brána firewall** – na dotaz Windows **Povolit přístup** (PS5 a TV se hledají v domácí síti, TV a telefon
  se k počítači připojují).
- Nic dalšího není potřeba – ReCaption se k PS5 připojuje sám.

<a id="priprava"></a>
## 3. Příprava (jen poprvé)

Při prvním spuštění vede průvodce v aplikaci (Jazyk → Použití → Příprava → …). Na stránce **Domů** pak:

- **Překlad · chybí → Připravit** – stáhne překladový model pro zvolený jazyk (asi minuta).
  Spojení s PS5 je v aplikaci, nic dalšího se nestahuje.

<a id="ctecka"></a>
## 4. Čtečka pro TV

1. **⚙ Nastavení → Použití → Čtečka pro TV** (ve Windows je výchozí Hraji na PC).
2. **PS5 · nespárováno → Spárovat** – 🔵 účet pro ReCaption (druhý uživatel na PS5, viz [návod k PS5](ps5.md#ucet)):
   přihlásit se telefonem (i iPhonem) přes čtvereček, pak na PS5 pod 🔵 uživatelem **Nastavení → Systém →
   Remote Play → Spárovat zařízení** (ve starším systému Propojit zařízení) a osmimístné číslo opsat do ReCaptionu.
   Potom na PS5 zpět na 🟢 herní účet.
3. ReCaption do TV:
   - **LG přímo z počítače:** ⚙ → Televize LG → **Nahrát ReCaption do TV LG** (nebo tlačítko na Domů). Okno provede
     vývojářským režimem a Key Serverem v TV, adresu TV najde samo, stačí opsat **Passphrase** z aplikace Developer Mode
     → **Nahrát do TV**. Volba **Prodlužovat vývojářský režim** ho pak jednou denně prodlouží (počítač musí aspoň občas běžet).
     Náhradní cesta: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung pro počítač](samsung.md#pocitac) (v **Host PC IP** v TV adresa počítače: Nastavení → Síť
     a internet → Vlastnosti → **Adresa IPv4**), nebo z telefonu s Androidem podle [Samsung](samsung.md).
4. V TV spustit **ReCaption** a vybrat HDMI s PS5 – TV najde počítač v síti sama.
5. **Spustit.** Pak PS5 zapnout ovladačem – počítač se připojí sám, PS5 sám nebudí (jde zapnout
   ⚙ → **Probouzet PlayStation**). Obraz z PS5 se na počítači neukazuje, jen se z něj čtou titulky.
   Když PS5 chce kód účtu (4 číslice), zeptá se okno ReCaptionu.
6. Počítač nesmí usnout: na napájení a v ReCaptionu **⚙ → Použití → Nezhasínat PC při překladu · Ano** (dokud běží překlad,
   PC neusne a displej nezhasne; po Zastavit platí zase nastavení Windows).

Na Domů: **❚❚ Pozastavit** (překlad stojí, spojení s PS5 a TV zůstává) a **≡ Titulky ke čtení** (všechny repliky v pořadí).

<a id="hrani"></a>
## 5. Hraní přímo na počítači

**⚙ → Použití → Hraji na PC** a tlačítko **Hrát**: hra běží v okně ReCaptionu na počítači 🟢 herním účtem, se zvukem
(⚙ → Hlasitost hry), a překlad se ukáže v pruhu přes okno hry (⚙ → Výstup: pruh na PC, TV, nebo obojí).
Ovladač Xbox, DualSense nebo DualShock 4 (i vibrace; ⚙ → Vibrace ovladače), nebo klávesnice: WASD levá páčka, šipky
směrový kříž, IJKL pravá páčka, Enter ×, Backspace ○, Q □, E △, Tab touchpad, P tlačítko PS. **F11** nebo dvojklik = celá obrazovka.
Herní handheld s Windows (Legion Go, ROG Ally…) ReCaption pozná sám (⚙ → Herní handheld).

Co dalšího umí okno (stejně jako aplikace v telefonu): Nápověda, Titulky → Hra (menu, tipy, telefon ve hře, menu vpravo dole,
pokyny u předmětů), vlastní slovník, ⚙ → O aplikaci → Jazyk aplikace.

---

## Společné pro Windows i Mac

<a id="ucet"></a>
### Který účet PlayStation (podle použití)

Obě použití mají vlastní spárování a vlastní účet – přepnutí v ⚙ → Použití nic nesmaže.

| ⚙ → Použití | Kde se hraje | Účet při spárování | Na PS5 při spárování |
|---|---|---|---|
| **Čtečka pro TV** | na PS5, obraz kabelem do TV | 🔵 **účet pro ReCaption** (druhý uživatel na PS5, [návod](ps5.md#ucet)) | přepnout na 🔵, Remote Play → Spárovat zařízení; pak zpět na 🟢 |
| **Hraji na PC / na Macu** | v okně ReCaptionu na počítači | 🟢 **herní účet** – druhý účet tu není potřeba | pod 🟢 herním uživatelem Povolit aplikaci Remote Play a Spárovat zařízení |

- E-mail a heslo se píšou jen na stránce Sony – v telefonu přes čtvereček z okna ReCaptionu, nebo tlačítkem
  **Přihlásit v prohlížeči** na tomto počítači. Do ReCaptionu se heslo nepíše.
- **Pozor u Čtečky pro TV:** prohlížeč v počítači bývá přihlášený 🟢 herním účtem (z hraní nebo z PlayStation Store)
  a Sony se pak na heslo nezeptá a vezme ten. Proto se přihlásit v anonymním okně nebo telefonem. (Herní účet, kterým
  už bylo spárováno Hraji na PC / na Macu, ReCaption pozná sám: „Účet · herní účet“.)
- Ve hře na PS5 (Čtečka pro TV) se hraje dál 🟢 herním účtem. Spárovaný 🔵 účet se k PS5 připojuje sám po Spustit.

<a id="hlaseni"></a>
### Když něco nejde

**⚙ → O aplikaci → Poslat vývojáři**: krátce napsat, co se stalo, a Poslat. ReCaption pošle hlášení o stavu
(bez hesel, klíčů a čísel účtu) a ukáže kód, třeba `K7M2-QX9P` – ten poslat vývojáři.

<a id="rozdily"></a>
### Windows a Mac

Okno aplikace, stránky Domů / Titulky / ⚙ Nastavení, čtení, překlad, DeepL, profily her i posílání do TV jsou stejné.
Liší se jen to, co dovolí systém:

| | Windows | Mac |
|---|---|---|
| Počítač | Windows 10 / 11, 64 bit | Apple Silicon (M1 a novější), macOS 12+ |
| Balíček | `ReCaption-PC.zip` → ReCaption.exe | `ReCaption-Mac.dmg` → složka Aplikace |
| Výchozí použití | Hraji na PC | Čtečka pro TV |
| Povolení | brána firewall | Místní síť (Nahrávání obrazovky jen s ⚙ → Hra běží v · Jiný program; Bluetooth pro ovladač) |
| Celá obrazovka při hraní | F11 nebo dvojklik | ⌃⌘F nebo dvojklik |
| Klíč DeepL | zašifrovaný přes Windows | Klíčenka |
| Nezhasínat při překladu | ⚙ → Nezhasínat PC (PC neusne, displej nezhasne) | ⚙ → Nezhasínat Mac (navíc víko nechat otevřené) |
| Záznam hry do složky | `zaznamy` vedle složky ReCaption | `~/Library/Application Support/ReCaptionTools/zaznamy` |

---
*[English version →](en/pc.md)*
