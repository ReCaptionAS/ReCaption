---
lang: sk
---
# Android TV / Google TV – prvá inštalácia ReCaptionu

ReCaption sa do televízora alebo boxu s Androidom nahrá len **raz**. Ďalšie verzie sa už inštalujú
samy z aplikácie: na stránke Domov sa ukáže **Aktualizovať**, stačí ho zvoliť a inštaláciu potvrdiť.
Spárovanie aj nastavenie zostanú.

**Kód pre Downloader:** **7251949** · krátka adresa (záloha): `recaption.pages.dev/tv`
**Priamy odkaz na aplikáciu ReCaption TV:** https://recaption.pages.dev/stahnout/tv
(Do Android TV patrí **ReCaption TV**, do telefónu **ReCaption**. Appka pre telefón sa do TV nehodí – nevie ukazovať
titulky cez hru. Kto ju v TV omylom má, uvidí na Domov riadok s tlačidlom **Opraviť**, ktoré správnu appku nainštaluje samo.)

Tri cesty, stačí jedna: [Downloader v TV](#downloader) (len ovládač), [z telefónu s Androidom](#telefon),
[USB flash disk](#usb). Potom [prvé spustenie](#prvni-spusteni).

**Kde čo v TV nájsť** (názvy sa medzi výrobcami trochu líšia):

| | Google TV (Chromecast, novšie Sony, TCL, Philips…) | Staršie Android TV (Shield, staršie Sony, Philips…) |
|---|---|---|
| Nastavenia | ozubené koliesko vpravo hore na Domov | ozubené koliesko vpravo hore na Domov |
| Číslo zostavy | Systém → Informácie → **Zostava OS Android TV** (Android TV OS build) | Predvoľby zariadenia → Informácie → **Zostava** (Build) |
| Pre vývojárov | Systém → **Možnosti pre vývojárov** | Predvoľby zariadenia → **Možnosti pre vývojárov** |
| Neznáme zdroje | Aplikácie → Zabezpečenie a obmedzenia → **Neznáme zdroje** | Predvoľby zariadenia → Zabezpečenie a obmedzenia → **Neznáme zdroje** |
| Dostupnosť (Accessibility) | Systém → **Dostupnosť** | Predvoľby zariadenia → **Dostupnosť** |
| Adresa TV (IP) | Sieť a internet → pripojená sieť → **Adresa IP** | Sieť → pripojená sieť → **Adresa IP** |

<a id="instalace"></a>
<a id="downloader"></a>
## Cesta 1: aplikácia Downloader (bez počítača a bez telefónu)

Bezplatná aplikácia **Downloader** (od AFTVnews, oranžová ikona so šípkou) stiahne ReCaption priamo
do televízora. Nič sa neposiela z telefónu ani nenahráva na flash disk.

### 1. Nainštalovať Downloader

1. Na ovládači stlačiť Domov a otvoriť **Google Play** (na Google TV: záložka **Aplikácie** → hľadať).
2. Vyhľadať **Downloader** – správna je tá od **AFTVnews** (nie podobne pomenované aplikácie).
3. Zvoliť **Inštalovať** a potom **Otvoriť**.
4. Pri prvom spustení sa Downloader môže opýtať na prístup k súborom / médiám → **Povoliť**.
   Úvodné okno s novinkami sa zavrie tlačidlom **OK**.

### 2. Stiahnuť ReCaption

1. V Downloaderi je vľavo vybraná položka **Home** a vpravo riadok pre adresu. Po jeho zvolení sa objaví
   klávesnica.
2. Napísať kód **7251949** a zvoliť **Go**. (Záloha, keby kód nešiel: adresa **`recaption.pages.dev/tv`**
   – bez `https://`, veľké písmená P a L nevadia.)
3. Sťahovanie sa rozbehne samo (ukazujú sa percentá). Trvá chvíľu – súbor má desiatky MB.
   - Keď sa namiesto sťahovania ukáže stránka s nápisom „Sťahujem ReCaption…“, zvoliť na nej žltý
     odkaz **ReCaption-TV.apk**.
   - Keď nič nejde, napísať namiesto krátkej adresy celý priamy odkaz vyššie.

### 3. Povoliť Downloaderu inštaláciu aplikácií (len prvýkrát)

Android nainštaluje aplikáciu len z aplikácie, ktorej to bolo dovolené. Po stiahnutí sa preto väčšinou ukáže
okno o zabezpečení:

- **Google TV** (Chromecast s Google TV, Google TV Streamer, novšie televízory Sony, TCL, Philips…):
  v okne zvoliť **Nastavenia**, v zozname „Inštalácia neznámych aplikácií“ prepnúť **Downloader** na
  **Povolené** a vrátiť sa tlačidlom Späť.
- **Staršie Android TV** (a keď sa okno neukáže): Nastavenia → Predvoľby zariadenia (na niektorých TV Aplikácie) →
  **Zabezpečenie a obmedzenia** → **Neznáme zdroje** → zapnúť pri **Downloader**.
- Keď tam položka nie je, je schovaná vo vývojárskych voľbách: sedemkrát po sebe zvoliť číslo zostavy
  (Google TV: Nastavenia → Systém → Informácie → **Zostava OS Android TV**; staršie Android TV:
  Nastavenia → Predvoľby zariadenia → Informácie → **Zostava**), kým sa ukáže „Teraz ste vývojár“. Potom znova
  Zabezpečenie a obmedzenia → Neznáme zdroje.

Názvy sa medzi výrobcami trochu líšia; stačí hľadať „neznáme aplikácie“ alebo „neznáme zdroje“.

### 4. Nainštalovať

1. Späť v Downloaderi sa ukáže otázka systému „Chcete nainštalovať túto aplikáciu?“ → **Inštalovať**.
   (Keby sa neukázala, stiahnuť súbor v Downloaderi znova – teraz sa už opýta.)
2. Môže sa objaviť okno **Play Protect** – pozri [Keď inštalácia nejde](#play-protect).
3. Po „Aplikácia bola nainštalovaná“ zvoliť **Otvoriť** – ReCaption sa spustí a prevedie prvým
   nastavením ([prvé spustenie](#prvni-spusteni)).
4. Downloader potom ponúkne zmazanie stiahnutého súboru → **Zmazať** (Delete; ušetrí miesto, už nie je potrebný).

### 5. Ako ReCaption otvoriť nabudúce

- **Google TV:** Domov → **Aplikácie** (alebo rad „Vaše aplikácie“) → **ReCaption TV**.
- **Staršie Android TV:** Domov → rad **Aplikácie** → **ReCaption TV**. Ikona sa tam dá presunúť
  dopredu (podržať OK → Presunúť).

Downloader už potom nie je potrebný – môže zostať, alebo sa odinštaluje. **Aktualizácie už idú
v ReCaptione samy** (Domov → Aktualizovať). Pri prvej aktualizácii sa televízor raz opýta na
povolenie inštalácie z ReCaptionu – povolí sa rovnako ako vyššie pri Downloaderi.

<a id="telefon"></a>
## Cesta 2: z telefónu s Androidom (bez Downloadera)

1. Do telefónu nainštalovať ReCaption: [ReCaption.apk](https://recaption.pages.dev/d/latest/ReCaption.apk)
   ([povoliť inštaláciu](telefon.md#android)). V telefóne sa otvorí **Prihlásenie pre TV**.
2. **V TV raz zapnúť ladenie cez sieť:** sedemkrát zvoliť číslo zostavy (Google TV: Nastavenia → Systém → Informácie →
   **Zostava OS Android TV**; staršie Android TV: Nastavenia → Predvoľby zariadenia → Informácie →
   **Zostava**), kým sa ukáže „Teraz ste vývojár“ → späť → **Možnosti pre vývojárov** (Systém, prípadne Predvoľby zariadenia) →
   zapnúť **Ladenie USB** (prípadne **Ladenie cez sieť** / **ADB**).
   Fire TV: Moje Fire TV → Možnosti pre vývojárov → **Ladenie ADB**.
3. V telefóne v **Prihlásení pre TV** dole v karte „Mám TV LG alebo Samsung“ zvoliť **Nahrať ReCaption do Android TV**.
   Telefón TV v sieti nájde sám (alebo sa adresa TV odpíše z TV: Nastavenia → Sieť a internet → pripojená sieť → Adresa IP).
4. TV sa opýta **„Povoliť ladenie?“** – zaškrtnúť **Vždy povoliť z tohto počítača** a **OK**. ReCaption sa nahrá
   a spustí. Potom sa ladenie v TV môže zase vypnúť – ďalšie verzie sa inštalujú z aplikácie samy.

Novšie Google TV, ktoré ponúkajú len **Bezdrôtové ladenie** s párovacím kódom, táto cesta zatiaľ nevie –
zostáva Downloader vyššie.

<a id="usb"></a>
## Cesta 3: USB flash disk

APK sa stiahne z priameho odkazu vyššie v telefóne alebo počítači, nahrá na flash disk, ten sa zapojí do
televízora a APK sa otvorí správcom súborov (napr. **File Commander** z Google Play). Povolenie
„Neznáme zdroje“ potom dostane správca súborov, nie Downloader. Aj tu sa môže objaviť okno **Play
Protect** – pozri [Keď inštalácia nejde](#play-protect).

<a id="prvni-spusteni"></a>
## Prvé spustenie – sprievodca v TV

Sprievodca má <!--f:kroky_atv-->6 krokov<!--/f--> (hore „Krok X z <!--f:kroky_atv_n-->6<!--/f-->“): **Jazyky** → Zariadenie a TV → Konzola → Preklad (offline balík, DeepL) →
Zobrazenie titulkov → Pripojenie → Hotovo.

- V kroku **Jazyky** sa pod jazykmi volí, ako ďalej: **<!--f:na_telefon-->📱 Pomocník v telefóne s Androidom<!--/f-->** (odporúčané) alebo
  **<!--f:na_jine-->🌐 Web v prehliadači<!--/f-->** – prihlásenie, spárovanie PS5 a DeepL v telefóne, iPhone alebo počítači – alebo **<!--f:na_ovladac-->📺 Len ovládač TV<!--/f-->**
  (všetko ovládačom).
  Ktorá cesta pre ktoré zariadenie: [Začať s ReCaptionom](zacit.md).
- **Zariadenie:** **Celá appka v TV** (odporúčané – TV sama číta, prekladá a ukazuje). **Len zobrazovať – číta telefón**
  len pre slabšie TV: číta a prekladá ReCaption v telefóne, TV ukazuje pruh ([sprievodca](../pruvodce.html?lang=sk#tv=atv_display)).
  Prepnúť sa dá kedykoľvek: ⚙ Nastavenia → Všeobecné → **Zariadenie**. Krok Televízor sa na Android TV preskočí.
- **Pripojenie PlayStationu:** vopred je potrebný 🔵 účet pre ReCaption na PS5 – [návod k PS5](ps5.md#ucet).

<a id="zobrazeni"></a>
### Zobrazenie titulkov (Dostupnosť)

Aby ReCaption mohol kresliť pruh cez hru, musí sa mu raz povoliť Dostupnosť (Accessibility):

1. V kroku **Zobrazenie titulkov** zvoliť **Otvoriť nastavenia TV** – otvorí sa zoznam Dostupnosť.
   (Ručne: Google TV Nastavenia → Systém → **Dostupnosť**; staršie Android TV Nastavenia → Predvoľby zariadenia →
   **Dostupnosť**.)
2. Dole v zozname zvoliť **ReCaption TV** → zapnúť → potvrdiť otázku systému (**OK** / **Povoliť**).
3. Tlačidlom **Späť** na ovládači sa vrátiť do ReCaptionu – riadok sa odškrtne a sprievodca pokračuje.

*Krok 7 sprievodcu (obrázok z anglickej verzie aplikácie): „Open TV settings“ = **Otvoriť nastavenia TV**,
„Continue without it“ = **Pokračovať bez toho**.*

Keď TV obrazovku Dostupnosť nemá, ReCaption skúsi **Zobrazenie cez iné aplikácie** (⚙ Nastavenia → Všeobecné).
Po aktualizácii ReCaptionu môže byť potrebné Dostupnosť pre **ReCaption TV** vypnúť a znova zapnúť.

<a id="play-protect"></a>
## Keď inštalácia nejde

- Okno **Play Protect** („Aplikácia bola zablokovaná“ / „Neznáma aplikácia“): zvoliť
  **Ďalšie podrobnosti** → **Napriek tomu nainštalovať**. ReCaption nie je v Google Play, preto ho Play Protect
  nepozná – je to v poriadku.
- Keď tam táto možnosť nie je, vypnúť kontrolu Play Protect – cesta sa líši podľa toho, či je to Google TV,
  alebo staršie Android TV:
  - **Google TV:** Nastavenia (ozubené koliesko) → **Ochrana súkromia** → **Zabezpečenie** → „Scan apps with Play
    Protect“ → vypnúť.
  - **Staršie Android TV:** Google Play → ikona účtu → **Play Protect** → ozubené koliesko → vypnúť
    „Kontrolovať aplikácie pomocou Play Protect“.

  Po inštalácii kontrolu zase zapnúť.
- **„Aplikácia nebola nainštalovaná“:** málo miesta – zmazať v televízore niečo nepotrebné (aj staré súbory
  v Downloaderi: vľavo **Files**). Pomáha aj reštart televízora.
- **„Aplikácia je v konflikte s existujúcim balíkom“:** v televízore je stará verzia s iným podpisom
  (verzie do 0.60). Odinštalovať ju (Nastavenia → Aplikácie → ReCaption TV → Odinštalovať) a nainštalovať znova.
- **Downloader ukazuje chybu sťahovania:** skontrolovať, že je televízor pripojený k internetu, a skúsiť
  priamy odkaz namiesto krátkej adresy.
