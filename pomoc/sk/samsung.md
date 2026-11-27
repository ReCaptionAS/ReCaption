---
lang: sk
---
# Televízor Samsung

TV Samsung si obraz hry sama neprečíta: číta a prekladá **ReCaption v telefóne s Androidom** (alebo box s Androidom,
skúšobne počítač – [Windows](pc.md) / [Mac](mac.md)) a do TV posiela hotové vety. Do TV sa nahráva len malá aplikácia ReCaption.

Samsung pustí do televízora vlastnú aplikáciu len vo vývojárskom režime a len podpísanú pre daný
televízor. Oboje zariadi zadarmo aplikácia **Apps2Samsung** v telefóne s Androidom – bez počítača,
asi 10 minút. V ReCaptione v telefóne: sprievodca, krok **Televízor** (zvolený Samsung) → tlačidlo
**Nahrať ReCaption do TV Samsung** (neskôr aj Domov alebo Inštalácia → kapitola 3). Stránka prevedie všetkým
a sama spozná, keď sa ReCaption z televízora ozve.

<a id="vyvojarsky"></a>
## 1. Vývojársky režim v televízore

Na ovládači **Domov** (Home) → dlaždica **Aplikácie** (Apps) → v nej na ovládači zadať **1 2 3 4 5** (ovládač bez čísel:
tlačidlo **123** a čísla na obrazovke) → okno Developer mode: **On** → do **Host PC IP** napísať adresu **telefónu**,
v ktorom bude Apps2Samsung (nie počítača). Adresu ukáže stránka ReCaptionu v telefóne (riadok **Host PC IP · …**),
inak je v telefóne: Nastavenia → Wi‑Fi → pripojená sieť → podrobnosti (Adresa IP). **OK** a televízor reštartovať:
podržať vypínač na ovládači, kým TV nezhasne a znova nenabehne. Po reštarte je v Aplikáciách hore nápis
**Developer mode**.

<a id="apps2samsung"></a>
## 2. Apps2Samsung do telefónu (Android)

👉 [Stiahnuť Apps2Samsung (stránka vydaní, súbor `…-android.apk`)](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)

Záložné cesty:
- [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Apps2Samsung/Apps2Samsung) – sám stráži aktualizácie,
- F-Droid / Droid-ify / Neo Store: pridať repozitár `https://apps2samsung.com/fdroid/repo`,
- domovská stránka: [apps2samsung.com](https://apps2samsung.com) · zdroj: [github.com/Apps2Samsung/Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung).

Je potrebná verzia **3.3.1 alebo novšia** (vie odkaz na pridanie ReCaptionu). Na iPhone ide Apps2Samsung
len cez SideStore (raz s počítačom a káblom) – návod je na stránke Apps2Samsung.

<a id="zdroj"></a>
## 3. ReCaption do Apps2Samsungu

V sprievodcovi ReCaptionu stlačiť **Pridať ReCaption do Apps2Samsungu** (na televízore načítať štvorček
telefónom) a v Apps2Samsungu pridanie potvrdiť. Alebo tento odkaz:

👉 [Pridať ReCaption do Apps2Samsungu](https://apps2samsung.com/source?url=https%3A%2F%2Fgithub.com%2FReCaptionAS%2FReCaption%2Freleases%2Ftag%2Flatest)

Ručne: v Apps2Samsungu **⋯ → Add a source** a vložiť adresu
`https://github.com/ReCaptionAS/ReCaption`

<a id="instalace"></a>
## 4. Nainštalovať

V Apps2Samsungu vybrať televízor a pri ReCaptione dať **Install**. Prvýkrát je potrebné prihlásenie účtom
Samsung (zadarmo) – Apps2Samsung tým vyrobí podpis pre tento televízor a nabudúce ho použije znova.
Potom v televízore spustiť ReCaption; sprievodca v ReCaptione ukáže „hotovo“.

**Aktualizácia:** keď ReCaption hlási staršiu aplikáciu v televízore, stačí v Apps2Samsungu pri ReCaptione dať
**Update** (rovnaký účet Samsung ako minule).

Keď niečo nejde, Apps2Samsung sám napíše, čo v televízore chýba (vývojársky režim, Host PC IP…).

<a id="dal"></a>
## 5. Čo ďalej

1. V sprievodcovi ReCaptionu v telefóne **Pokračovať**: Offline preklad, Lepší preklad (DeepL, nepovinné) a v kroku
   **Pripojenie PlayStationu** spárovanie PS5 🔵 účtom pre ReCaption ([návod k PS5](ps5.md#ucet)).
2. Pri hraní: v TV spustiť **ReCaption** (Domov → Aplikácie) a v ňom vybrať HDMI s PS5; v telefóne na Domov
   **Spustiť**. Telefón nájde TV sám, stačí rovnaká Wi‑Fi.
3. **Displej telefónu nesmie zhasnúť.** So zhasnutým displejom telefón (hlavne Samsung) číta titulky až 10× pomalšie a preklad
   skoro stojí. V ReCaptione **⚙ Nastavenia → Všeobecné → Nezhasínať displej telefónu** (displej zostane stlmený; aplikácia sa na to
   opýta pri prvom Spustiť). Telefón ideálne na nabíjačke.

<a id="pocitac"></a>
## Bez telefónu s Androidom: počítač (Tizen Studio)

Čítačkou potom je ReCaption v počítači ([Windows](pc.md) / [Mac](mac.md), skúšobne), alebo box s Androidom.

1. Vývojársky režim ako v bode 1, do **Host PC IP** ale adresu **počítača** (Windows: Nastavenia → Sieť a internet →
   Wi‑Fi alebo Ethernet → Vlastnosti → Adresa IPv4; Mac: Nastavenia systému → Wi‑Fi → Podrobnosti → TCP/IP → Adresa IP).
2. Najjednoduchšie: [Apps2Samsung pre počítač](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)
   (Windows, macOS, Linux) – zdroj ReCaption pridať ako v bode 3 (**⋯ → Add a source** a adresa
   `https://github.com/ReCaptionAS/ReCaption`) a ďalej ako v bode 4.
3. Inak Tizen Studio: stiahnuť [ReCaption-Samsung.wgt](https://recaption.pages.dev/d/latest/ReCaption-Samsung.wgt)
   (v ReCaptione pre Android aj sprievodca Samsung → **Bez telefónu s Androidom: počítač** → Uložiť súbor) a
   👉 [nainštalovať Tizen Studio (Samsung)](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html)
   – keď odkaz nefunguje, hľadať **„Tizen Studio install TV SDK“**. V Tizen Studiu súbor podpísať
   certifikátom Samsung a nahrať do televízora (prvýkrát zaberie 30–60 minút).
