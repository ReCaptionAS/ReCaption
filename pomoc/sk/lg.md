---
lang: sk
---
# Televízor LG – vývojársky režim (len prvýkrát)

TV LG si obraz hry sama neprečíta: číta a prekladá **ReCaption v telefóne s Androidom** (alebo box s Androidom,
skúšobne počítač – [Windows](pc.md) / [Mac](mac.md)) a do TV posiela hotové vety. Do TV sa preto nahráva len malá aplikácia
ReCaption – z telefónu, a TV na to potrebuje zapnutý **vývojársky režim** (zadarmo).

Kde sa to v ReCaptione v telefóne robí: sprievodca, krok **Televízor** → tlačidlo **Nahrať ReCaption do TV LG**
(neskôr aj Domov alebo Inštalácia → kapitola 3). Stránka v telefóne ukazuje rovnaké kroky ako tu a hotové sama odškrtne.

<a id="ucet"></a>
## 1. Účet LG pre vývojárov (zadarmo)

👉 **[Otvoriť stránku LG pre vývojárov](https://webostv.developer.lge.com/)** → vpravo hore **Sign In**
→ **Create Account** (založenie účtu LG). Stačí e-mail a heslo; účet je zadarmo.

Keď odkaz nefunguje:
- [Návod LG k aplikácii Developer Mode](https://webostv.developer.lge.com/develop/getting-started/developer-mode-app)
- [Komunitný návod webOS Brew](https://www.webosbrew.org/devmode/)
- alebo hľadať: **„LG webOS TV developer account sign up“**

E-mail a heslo je dobré si poznačiť – v televízore sa píšu ovládačom.

<a id="aplikace"></a>
## 2. Aplikácia Developer Mode v televízore

1. Na ovládači stlačiť **Domov** (domček) a otvoriť obchod **LG Content Store** (na novších TV dlaždica **Apps**).
2. Lupou vyhľadať **Developer Mode** a zvoliť **Inštalovať** (Install).
3. Spustiť ju (Domov → zoznam aplikácií → **Developer Mode**) a prihlásiť sa účtom z kroku 1.
4. Zapnúť **Dev Mode Status** a potvrdiť reštart. Televízor sa reštartuje.

<a id="key-server"></a>
## 3. Key Server

Po reštarte znova otvoriť aplikáciu **Developer Mode** a zapnúť **Key Server**. Na jej obrazovke je adresa televízora
(**IP**) a **Passphrase** (6 znakov). V telefóne ich ReCaption prečíta tlačidlami **📷** pod políčkami kamerou – nič
sa neodpisuje (ide to aj ručne).

## 4. Nahrať ReCaption

Na stránke **ReCaption v TV LG** v telefóne zvoliť **Nahrať do TV** (pri staršej verzii **Aktualizovať v TV**). ReCaption
sa v TV nainštaluje a spustí. Nabudúce už Passphrase potrebná nie je.

## 5. Čo ďalej

1. V sprievodcovi v telefóne **Pokračovať**: Offline preklad, Lepší preklad (DeepL, nepovinné) a v kroku
   **Pripojenie PlayStationu** spárovanie PS5 🔵 účtom pre ReCaption ([návod k PS5](ps5.md#ucet)).
2. Pri hraní: v TV spustiť **ReCaption** (Domov → zoznam aplikácií) a v ňom vybrať HDMI s PS5; v telefóne na Domov
   **Spustiť**. Telefón nájde TV sám, stačí rovnaká Wi‑Fi.
3. **Displej telefónu nesmie zhasnúť.** So zhasnutým displejom telefón (hlavne Samsung) číta titulky až 10× pomalšie a preklad
   skoro stojí. V ReCaptione **⚙ Nastavenia → Všeobecné → Nezhasínať displej telefónu** (displej zostane stlmený; aplikácia sa na to
   opýta pri prvom Spustiť). Telefón ideálne na nabíjačke.

<a id="pocitac"></a>
## Bez telefónu s Androidom: počítač (skúšobne)

**Najjednoduchšie (od verzie 0.8):** ReCaption pre [Windows](pc.md) aj [Mac](mac.md) nahrá aplikáciu do TV sám –
⚙ → Televízor LG → **Nahrať ReCaption do TV LG** (stačí Passphrase z aplikácie Developer Mode) a voľbou
**Predlžovať vývojársky režim** ho aj predlžuje. Nasledujúci postup s webOS Dev Managerom je náhradná cesta.

Keď je čítačkou ReCaption v počítači ([Windows](pc.md) / [Mac](mac.md)) a telefón s Androidom nie je (napríklad len iPhone), nahrá sa aplikácia
do TV z počítača komunitným programom **webOS Dev Manager** (zadarmo, Windows / macOS / Linux):

1. Kroky 1–3 vyššie (účet LG, Developer Mode, Dev Mode Status, Key Server).
2. Stiahnuť aplikáciu pre TV: [ReCaption-LG.ipk](https://recaption.pages.dev/d/latest/ReCaption-LG.ipk) (napríklad na plochu).
3. 👉 [Stiahnuť webOS Dev Manager](https://github.com/webosbrew/dev-manager-desktop/releases/latest)
   (Windows: súbor `…_x64_en-US.msi`, Mac: `….dmg`) a nainštalovať.
4. Vo webOS Dev Manageri pridať TV (**Add device**: adresa z aplikácie Developer Mode, Passphrase z tej istej obrazovky),
   potom **Apps** → **Install** → vybrať `ReCaption-LG.ipk`. V TV sa objaví aplikácia **ReCaption**.

Aktualizácia rovnako (stiahnuť znova `ReCaption-LG.ipk` a nainštalovať). Postup s webOS Dev Managerom zatiaľ nebol
s ReCaptionom vyskúšaný – keby nešiel, poradí [návod webOS Brew](https://www.webosbrew.org/devmode/).

## Dobré vedieť
- Vývojársky režim po čase vyprší (ReCaption ukáže, koľko zostáva). Predlžuje sa v televízore:
  aplikácia Developer Mode → **Extend**, alebo ho ReCaption predĺži sám raz denne s voľbou
  ⚙ → Všeobecné → **Predlžovať vývojársky režim** (predvolene vypnuté). Keď vyprší úplne, ReCaption z TV zmizne – potom znova krok 2–4.
- Jedným účtom LG možno mať vývojársky režim len na jednom televízore naraz.
