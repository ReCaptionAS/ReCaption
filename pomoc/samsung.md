# Televize Samsung

TV Samsung si obraz hry sama nepřečte: čte a překládá **ReCaption v telefonu s Androidem** (nebo box s Androidem,
zkušebně počítač – [Windows](pc.md) / [Mac](mac.md)) a do TV posílá hotové věty. Do TV se nahrává jen malá aplikace ReCaption.

Samsung pustí do televize vlastní aplikaci jen ve vývojářském režimu a jen podepsanou pro danou
televizi. Obojí zařídí zdarma aplikace **Apps2Samsung** v telefonu s Androidem – bez počítače,
asi 10 minut. V ReCaptionu v telefonu: průvodce, krok **Televize** (zvolená Samsung) → tlačítko
**Nahrát ReCaption do TV Samsung** (později také Domů nebo Instalace → kapitola 3). Stránka provede vším
a sama pozná, až se ReCaption z televize ozve.

<a id="vyvojarsky"></a>
## 1. Vývojářský režim v televizi

Na ovladači **Domů** → dlaždice **Aplikace** (Apps) → v ní na ovladači zadat **1 2 3 4 5** (ovladač bez čísel:
tlačítko **123** a čísla na obrazovce) → okno Developer mode: **On** → do **Host PC IP** napsat adresu **telefonu**,
ve kterém bude Apps2Samsung (ne počítače). Adresu ukáže stránka ReCaptionu v telefonu (řádek **Host PC IP · …**),
jinak je v telefonu: Nastavení → Wi‑Fi → připojená síť → podrobnosti (Adresa IP). **OK** a televizi restartovat:
podržet vypínač na ovladači, dokud TV nezhasne a znovu nenaběhne. Po restartu je v Aplikacích nahoře nápis
**Developer mode**.

<a id="apps2samsung"></a>
## 2. Apps2Samsung do telefonu (Android)

👉 [Stáhnout Apps2Samsung (stránka vydání, soubor `…-android.apk`)](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)

Záložní cesty:
- [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Apps2Samsung/Apps2Samsung) – sám hlídá aktualizace,
- F-Droid / Droid-ify / Neo Store: přidat repozitář `https://apps2samsung.com/fdroid/repo`,
- domovská stránka: [apps2samsung.com](https://apps2samsung.com) · zdroj: [github.com/Apps2Samsung/Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung).

Je potřeba verze **3.3.1 nebo novější** (umí odkaz pro přidání ReCaptionu). Z iPhonu ReCaption do TV Samsung nahrát nejde – viz [iPhone](#iphone).

<a id="zdroj"></a>
## 3. ReCaption do Apps2Samsungu

V průvodci ReCaptionu stisknout **Přidat ReCaption do Apps2Samsungu** (na televizi načíst čtvereček
telefonem) a v Apps2Samsungu přidání potvrdit. Nebo tento odkaz:

👉 [Přidat ReCaption do Apps2Samsungu](https://apps2samsung.com/source?url=https%3A%2F%2Frecaption.pages.dev%2Fd%2Flatest%2Fapps2samsung.json)

Ručně: v Apps2Samsungu **⋯ → Add a source** a vložit adresu
`https://recaption.pages.dev/d/latest/apps2samsung.json`

<a id="instalace"></a>
## 4. Nainstalovat

V Apps2Samsungu vybrat televizi a u ReCaptionu dát **Install**. Napoprvé je potřeba přihlášení účtem
Samsung (zdarma) – Apps2Samsung tím vyrobí podpis pro tuto televizi a příště ho použije znovu.
Pak v televizi spustit ReCaption; průvodce v ReCaptionu ukáže „hotovo“.

👉 [Otevřít ReCaption v Apps2Samsungu](https://apps2samsung.com/install?app=ReCaption) – otevře v Apps2Samsungu rovnou ReCaption (funguje po bodu 3).

**Aktualizace:** když ReCaption hlásí starší aplikaci v televizi, stačí v Apps2Samsungu u ReCaptionu dát
**Update** (stejný účet Samsung jako minule).

<a id="nejde"></a>
## Nejde to?

Postupně zkontrolovat (stránka v telefonu to ukazuje sama v kroku **ReCaption nahraný do TV** → **Nejde to? Kontrola**):

1. **Telefon i TV ve stejné domácí Wi‑Fi** – ne síť pro hosty, v telefonu vypnutá VPN.
2. **TV zapnutá**, ne uspaná – ReCaption v telefonu ji pak ukáže jako „TV Samsung v síti“.
3. **Vývojářský režim zapnutý pro tento telefon**: Host PC IP v TV = adresa telefonu s Apps2Samsungem, a TV **po zapnutí
   restartovaná** (podržet vypínač ~5 s).

Nejčastější hlášky Apps2Samsungu (anglicky i česky):

- **No TV found** (Nenalezen žádný televizor) – body 1 a 2. V Apps2Samsungu jde ťuknout na seznam TV a zadat adresu TV ručně.
- **Fix Developer Mode** (Opravit vývojářský režim) nebo **IP doesn't match** – Host PC IP v TV je jiné zařízení (často po
  změně adresy telefonu, viz [Pevná adresa telefonu](#pevna-adresa)). V TV: Aplikace → 1 2 3 4 5 → Host PC IP = adresa
  telefonu → OK → restart TV.
- **Restart the TV first** (Nejprve restartujte televizor) – podržet vypínač ~5 s, nebo TV na minutu odpojit ze zásuvky.
- **This source is already in the list** (Tento zdroj je již v seznamu) – ReCaption už v Apps2Samsungu je, pokračovat bodem 4.
- **Author Certificate mismatch** – ReCaption v TV je z jiného zdroje nebo jiného účtu Samsung: v TV ho odinstalovat a
  nainstalovat znovu.
- **Invalid certificate chain** / **Invalid format of certificate** – TV potřebuje internet (podpis ověřuje online);
  v nastavení Apps2Samsungu zvolit certifikát **Samsung** (ne Tizen) a přihlásit se účtem Samsung.
- **insufficient space** (nedostatek místa) – TV na minutu odpojit ze zásuvky a zkusit znovu.
- **connection reset by peer** – v telefonu vypnout VPN, blokování reklam a soukromé DNS.

<a id="pevna-adresa"></a>
## Pevná adresa telefonu

Televize pustí aktualizaci aplikace jen z adresy, která je v ní zapsaná jako **Host PC IP**. Router ale telefonu
adresu občas změní (po restartu routeru, po delší době mimo domov) – pak **Update** v Apps2Samsungu neprojde a TV
hlásí jinou Host PC IP. Starší aplikace v TV dál normálně funguje, jen ji nejde aktualizovat.

Nejjistější je adresu telefonu v routeru **rezervovat**: ve správě routeru (bývá na `192.168.1.1` nebo `192.168.0.1`,
přihlašovací údaje na štítku) najít **DHCP** → **Rezervace adres** / **Statická DHCP** / **Address Reservation**, vybrat
telefon a uložit. Telefon pak dostává pořád stejnou adresu. Kdo do routeru nemůže, nastaví adresu pevně přímo
v telefonu: Nastavení → Wi‑Fi → připojená síť → **Nastavení IP: Statické** (adresa mimo rozsah, který rozdává
router, ostatní údaje opsat z podrobností sítě).

Když se adresa už změnila: v TV znovu otevřít okno Developer mode (Aplikace → **1 2 3 4 5**), do **Host PC IP**
napsat novou adresu telefonu (ukáže ji ReCaption v TV i stránka v telefonu) a TV restartovat.

<a id="dal"></a>
## 5. Co dál

1. V průvodci ReCaptionu v telefonu **Pokračovat**: Offline překlad, Lepší překlad (DeepL, nepovinné) a v kroku
   **Připojení PlayStationu** spárování PS5 🔵 účtem pro ReCaption ([návod k PS5](ps5.md#ucet)).
2. Při hraní: v TV spustit **ReCaption** (Domů → Aplikace) a v něm vybrat HDMI s PS5; v telefonu na Domů
   **Spustit**. Telefon najde TV sám, stačí stejná Wi‑Fi.
3. **Displej telefonu nesmí zhasnout.** Se zhasnutým displejem telefon (hlavně Samsung) čte titulky až 10× pomaleji a překlad
   skoro stojí. V ReCaptionu **⚙ Nastavení → Obecné → Nezhasínat displej telefonu** (displej zůstane ztlumený; aplikace se na to
   zeptá při prvním Spustit). Telefon ideálně na nabíječce.

<a id="iphone"></a>
## iPhone

Z iPhonu ReCaption do TV Samsung nahrát nejde (aplikaci, která nahrává do TV, Apple na iPhone nepustí). Stačí to **jednou
z počítače nebo z telefonu s Androidem** (i půjčeného) – pak už titulky čte a překládá ReCaption v iPhonu a telefon
s Androidem není potřeba.

- **Z telefonu s Androidem:** nainstalovat [ReCaption pro Android](https://recaption.pages.dev/stahnout/telefon) a projít
  body 1–4 (Host PC IP = adresa toho telefonu).
- **Z počítače:** Apps2Samsung pro Windows / Mac – [návod níž](#pocitac) (Host PC IP = adresa počítače).

<a id="pocitac"></a>
## Bez telefonu s Androidem: počítač (Tizen Studio)

Čtečkou pak je ReCaption v počítači ([Windows](pc.md) / [Mac](mac.md), zkušební), nebo box s Androidem.

1. Vývojářský režim jako v bodu 1, do **Host PC IP** ale adresu **počítače** (Windows: Nastavení → Síť a internet →
   Wi‑Fi nebo Ethernet → Vlastnosti → Adresa IPv4; Mac: Nastavení systému → Wi‑Fi → Podrobnosti → TCP/IP → Adresa IP).
2. Nejjednodušší: [Apps2Samsung pro počítač](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)
   (Windows, macOS, Linux) – zdroj ReCaption přidat jako v bodu 3 (**⋯ → Add a source** a adresa
   `https://recaption.pages.dev/d/latest/apps2samsung.json`) a dál jako v bodu 4.
3. Jinak Tizen Studio: stáhnout [ReCaption-Samsung.wgt](https://recaption.pages.dev/d/latest/ReCaption-Samsung.wgt)
   (v ReCaptionu pro Android také průvodce Samsung → **Bez telefonu s Androidem: počítač** → Uložit soubor) a
   👉 [nainstalovat Tizen Studio (Samsung)](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html)
   – když odkaz nefunguje, hledat **„Tizen Studio install TV SDK“**. V Tizen Studiu soubor podepsat
   certifikátem Samsung a nahrát do televize (poprvé zabere 30–60 minut).

---
*[English version →](en/samsung.md)*
