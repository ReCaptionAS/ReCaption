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

Je potrebná verzia **3.3.1 alebo novšia** (vie odkaz na pridanie ReCaptionu). Z iPhonu ReCaption do TV Samsung nahrať nejde – pozri [iPhone](#iphone).

<a id="zdroj"></a>
## 3. ReCaption do Apps2Samsungu

V sprievodcovi ReCaptionu stlačiť **Pridať ReCaption do Apps2Samsungu** (na televízore načítať štvorček
telefónom) a v Apps2Samsungu pridanie potvrdiť. Alebo tento odkaz:

👉 [Pridať ReCaption do Apps2Samsungu](https://apps2samsung.com/source?url=https%3A%2F%2Frecaption.pages.dev%2Fd%2Flatest%2Fapps2samsung.json)

Ručne: v Apps2Samsungu **⋯ → Add a source** a vložiť adresu
`https://recaption.pages.dev/d/latest/apps2samsung.json`

<a id="instalace"></a>
## 4. Nainštalovať

V Apps2Samsungu vybrať televízor a pri ReCaptione dať **Install**. Prvýkrát je potrebné prihlásenie účtom
Samsung (zadarmo) – Apps2Samsung tým vyrobí podpis pre tento televízor a nabudúce ho použije znova.
Potom v televízore spustiť ReCaption; sprievodca v ReCaptione ukáže „hotovo“.

👉 [Otvoriť ReCaption v Apps2Samsungu](https://apps2samsung.com/install?app=ReCaption) – otvorí v Apps2Samsungu rovno ReCaption (funguje po bode 3).

**Aktualizácia:** keď ReCaption hlási staršiu aplikáciu v televízore, stačí v Apps2Samsungu pri ReCaptione dať
**Update** (rovnaký účet Samsung ako minule).

<a id="nejde"></a>
## Nejde to?

Postupne skontrolovať (stránka v telefóne to ukazuje sama v kroku **ReCaption nahraný do TV** → **Nejde to? Kontrola**):

1. **Telefón aj TV v rovnakej domácej Wi‑Fi** – nie sieť pre hostí, v telefóne vypnutá VPN.
2. **TV zapnutý**, nie uspaný – ReCaption v telefóne ho potom ukáže ako „TV Samsung v sieti“.
3. **Vývojársky režim zapnutý pre tento telefón**: Host PC IP v TV = adresa telefónu s Apps2Samsungom a TV **po zapnutí
   reštartovaný** (podržať vypínač ~5 s).

Najčastejšie hlášky Apps2Samsungu:

- **No TV found** – body 1 a 2. V Apps2Samsungu sa dá ťuknúť na zoznam TV a zadať adresu TV ručne.
- **Fix Developer Mode** alebo **IP doesn't match** – Host PC IP v TV je iné zariadenie (často po zmene adresy telefónu,
  pozri [Pevná adresa telefónu](#pevna-adresa)). V TV: Aplikácie → 1 2 3 4 5 → Host PC IP = adresa telefónu → OK → reštart TV.
- **Restart the TV first** – podržať vypínač ~5 s, alebo TV na minútu odpojiť zo zásuvky.
- **This source is already in the list** – ReCaption už v Apps2Samsungu je, pokračovať bodom 4.
- **Author Certificate mismatch** – ReCaption v TV je z iného zdroja alebo iného účtu Samsung: v TV ho odinštalovať
  a nainštalovať znova.
- **Invalid certificate chain** / **Invalid format of certificate** – TV potrebuje internet (podpis overuje online);
  v nastaveniach Apps2Samsungu zvoliť certifikát **Samsung** (nie Tizen) a prihlásiť sa účtom Samsung.
- **insufficient space** – TV na minútu odpojiť zo zásuvky a skúsiť znova.
- **connection reset by peer** – v telefóne vypnúť VPN, blokovanie reklám a súkromné DNS.

<a id="pevna-adresa"></a>
## Pevná adresa telefónu

Televízor pustí aktualizáciu aplikácie len z adresy, ktorá je v ňom zapísaná ako **Host PC IP**. Router však telefónu
adresu občas zmení (po reštarte routera, po dlhšom čase mimo domova) – potom **Update** v Apps2Samsungu neprejde a TV
hlási inú Host PC IP. Staršia aplikácia v TV ďalej normálne funguje, len ju nejde aktualizovať.

Najistejšie je adresu telefónu v routeri **rezervovať**: v správe routera (býva na `192.168.1.1` alebo `192.168.0.1`,
prihlasovacie údaje na štítku) nájsť **DHCP** → **Rezervácia adries** / **Statické DHCP** / **Address Reservation**, vybrať
telefón a uložiť. Telefón potom dostáva stále rovnakú adresu. Kto do routera nemôže, nastaví adresu pevne priamo
v telefóne: Nastavenia → Wi‑Fi → pripojená sieť → **Nastavenia IP: Statické** (adresa mimo rozsah, ktorý rozdáva router,
ostatné údaje odpísať z podrobností siete).

Keď sa adresa už zmenila: v TV znova otvoriť okno Developer mode (Aplikácie → **1 2 3 4 5**), do **Host PC IP** napísať
novú adresu telefónu (ukáže ju ReCaption v TV aj stránka v telefóne) a TV reštartovať.

<a id="dal"></a>
## 5. Čo ďalej

1. V sprievodcovi ReCaptionu v telefóne **Pokračovať**: Offline preklad, Lepší preklad (DeepL, nepovinné) a v kroku
   **Pripojenie PlayStationu** spárovanie PS5 🔵 účtom pre ReCaption ([návod k PS5](ps5.md#ucet)).
2. Pri hraní: v TV spustiť **ReCaption** (Domov → Aplikácie) a v ňom vybrať HDMI s PS5; v telefóne na Domov
   **Spustiť**. Telefón nájde TV sám, stačí rovnaká Wi‑Fi.
3. **Displej telefónu nesmie zhasnúť.** So zhasnutým displejom telefón (hlavne Samsung) číta titulky až 10× pomalšie a preklad
   skoro stojí. V ReCaptione **⚙ Nastavenia → Všeobecné → Nezhasínať displej telefónu** (displej zostane stlmený; aplikácia sa na to
   opýta pri prvom Spustiť). Telefón ideálne na nabíjačke.

<a id="iphone"></a>
## iPhone

Z iPhonu ReCaption do TV Samsung nahrať nejde (aplikáciu, ktorá nahráva do TV, Apple na iPhone nepustí). Stačí to **raz
z počítača alebo z telefónu s Androidom** (aj požičaného) – potom už titulky číta a prekladá ReCaption v iPhone a telefón
s Androidom nie je potrebný.

- **Z telefónu s Androidom:** nainštalovať [ReCaption pre Android](https://recaption.pages.dev/stahnout/telefon) a prejsť
  body 1–4 (Host PC IP = adresa toho telefónu).
- **Z počítača:** Apps2Samsung pre Windows / Mac – [návod nižšie](#pocitac) (Host PC IP = adresa počítača).

<a id="pocitac"></a>
## Bez telefónu s Androidom: počítač (Tizen Studio)

Čítačkou potom je ReCaption v počítači ([Windows](pc.md) / [Mac](mac.md), skúšobne), alebo box s Androidom.

1. Vývojársky režim ako v bode 1, do **Host PC IP** ale adresu **počítača** (Windows: Nastavenia → Sieť a internet →
   Wi‑Fi alebo Ethernet → Vlastnosti → Adresa IPv4; Mac: Nastavenia systému → Wi‑Fi → Podrobnosti → TCP/IP → Adresa IP).
2. Najjednoduchšie: [Apps2Samsung pre počítač](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)
   (Windows, macOS, Linux) – zdroj ReCaption pridať ako v bode 3 (**⋯ → Add a source** a adresa
   `https://recaption.pages.dev/d/latest/apps2samsung.json`) a ďalej ako v bode 4.
3. Inak Tizen Studio: stiahnuť [ReCaption-Samsung.wgt](https://recaption.pages.dev/d/latest/ReCaption-Samsung.wgt)
   (v ReCaptione pre Android aj sprievodca Samsung → **Bez telefónu s Androidom: počítač** → Uložiť súbor) a
   👉 [nainštalovať Tizen Studio (Samsung)](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html)
   – keď odkaz nefunguje, hľadať **„Tizen Studio install TV SDK“**. V Tizen Studiu súbor podpísať
   certifikátom Samsung a nahrať do televízora (prvýkrát zaberie 30–60 minút).
