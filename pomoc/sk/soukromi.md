---
lang: sk
---
# Zásady ochrany osobných údajov – ReCaption

Platí od 27. 11. 2026 pre aplikáciu ReCaption v TV, v Androide (telefón, tablet, box s Android TV) a v počítači
(Windows, Mac). ReCaption je zadarmo, nemá reklamy, nemá vlastné účty ani prihlásenie a nič nepredáva.

<a id="tv"></a>
## Aplikácia ReCaption v TV

- **Nezbiera osobné údaje** a nič neposiela do internetu. Nemá reklamy ani analytiku.
- Pripája sa **len do domácej siete**: na porte 8787 hľadá aplikáciu ReCaption v telefóne, boxe alebo počítači
  hráča a prijíma od nej hotové preložené vety a vzhľad pruhu.
- **Obraz zo vstupu HDMI len ukazuje** – nečíta ho, neukladá ani nikam neposiela.
- V TV si pamätá len voľby: vstup HDMI, jazyk aplikácie a vzhľad titulkov.
- Aplikácii v telefóne / počítači posiela krátky technický záznam (spustenie, verzia, model TV, stav spojenia,
  pri titulkoch len ich dĺžku – **nikdy text**). Ten zostáva v zariadení hráča a k vývojárovi sa dostane len
  v hlásení (pozri nižšie).

<a id="ctecka"></a>
## Aplikácia ReCaption v telefóne, boxe alebo počítači

**Čítanie a preklad bežia v zariadení.** Obraz hry sa číta a prekladá v zariadení hráča, snímky obrazovky
nikam neodchádzajú (výnimky nižšie, vždy len na pokyn hráča).

**Účet PlayStation / Xbox.** Prihlásenie prebieha priamo na stránkach Sony / Microsoftu. ReCaption si uloží len
číslo účtu a meno hráča (pri Xboxe obnovovací prihlasovací údaj, zašifrovaný v zariadení). Heslo nevidí ani neukladá.

**Spojenie s konzolou** ide cez Remote Play / vzdialené hranie po domácej sieti (pri Xboxe cez služby Microsoftu).

**Jazykové balíky pre offline preklad** sa sťahujú od Googlu (ML Kit). Text titulkov sa pri offline preklade
nikam neposiela.

**DeepL (voliteľné).** Kto vloží vlastný kľúč DeepL a zapne ho, tomu sa rozpoznaný text titulkov posiela na preklad
do DeepL (DeepL SE, Nemecko) podľa jej podmienok. Kľúč je uložený zašifrovane v zariadení.

**Anonymné počítadlo používateľov.** Počas prekladu najviac raz za 10 minút a pri otvorení aplikácie najviac raz
za 6 hodín odíde na server ReCaptionu: náhodné číslo inštalácie (nie je spojené s osobou ani zariadením), verzia
aplikácie, druh zariadenia (telefón / TV / PC / Mac) a ak sú známe: typ televízora, či je zapnutý DeepL,
jazyk prekladu, či je vybraná hra, najďalej dosiahnutý krok sprievodcu, niekoľko zapnutých volieb a názvy zmenených
volieb (bez hodnôt). Slúži len na zistenie, koľko ľudí aplikáciu používa a kde v nastavení končia.

**Texty z hry (zber pre lepší preklad).** Predvolene zapnuté, len pri hrách s profilom; možno kedykoľvek vypnúť v Nastaveniach
→ Čítanie a preklad → Zbieranie replík z hry (vypnutím sa zmaže aj všetko nazbierané v zariadení). Občas sa odošlú anglické
texty, ktoré hra ukázala (titulky, pokyny, úlohy, menu, tipy, texty telefónu v hre), s druhom textu, menom hovoriaceho
z titulku aj s jeho farbou, farebnou časťou úlohy, hrou, jazykom titulkov, počtom výskytov a poradím v rozhovore. K odoslaniu sa pridá len verzia aplikácie – žiadne
údaje o zariadení ani televízore. Bez snímok, zvuku, prekladov, účtov a mena hráča.
Slúži na presnejší preklad hier; na serveri sa po 30 dňoch zmažú.

**Hlásenia chýb.**

- *Poslať vývojárovi* (tlačidlo): hráč sám odošle hlásenie o stave aplikácie (verzia, model zariadenia a TV, stav
  spojenia, záznam udalostí aplikácie), prípadne s dávkou snímok obrazovky z hry, ak ich sám nahral a vybral,
  a s popisom, ktorý sám napíše.
- *Automatické hlásenie vybraných chýb* – pozri nižšie.
- Z hlásenia sa pred odoslaním odstránia kľúče, prihlasovacie údaje, čísla účtov a PIN. Hlásenie sa na serveri
  maže najneskôr po 30 dňoch.
- *Odpoveď vývojára:* aplikácia si pamätá kódy posledných odoslaných hlásení (najviac 30, 60 dní) a pri otvorení
  sa najviac raz za 30 minút opýta servera, či k nim vývojár napísal odpoveď. Posielajú sa len tieto kódy –
  žiadne iné údaje; vývojár na hráča nemá žiadny kontakt. Odpoveď sa na serveri maže po 60 dňoch.

<a id="automaticke"></a>
**Automatické hlásenie chýb.** Aby bolo možné opraviť aj chyby, o ktorých hráč nevie alebo ich nenahlási, aplikácia pri vybraných
chybách sama pošle krátky technický záznam chyby. Predvolene zapnuté, vypína sa v Nastaveniach → Experimentálne → Ladenie
a hlásenia → Automatické hlásenie vybraných chýb.

- *Kedy:* pád aplikácie, zamrznutie aplikácie, pád časti pre spojenie s konzolou (pád a zamrznutie sa zistia až pri ďalšom
  spustení), zaseknuté čítanie titulkov a opakované výpadky spojenia s konzolou.
- *Ako často:* pád a zamrznutie hneď, aspoň 10 minút od minulého hlásenia, najviac 6 za deň; rovnaká chyba (rovnaké miesto
  v kóde) najviac raz za deň. Zaseknuté čítanie a výpadky spojenia najviac raz za deň, rovnaký druh najviac raz za týždeň.
- *Čo sa posiela (nič iné):* druh chyby a čas; verzia aplikácie; verzia systému (Android / iOS); model zariadenia
  (napr. „Pixel 8“, „iPhone15,2“); typ TV (Android TV / LG / Samsung, bez modelu TV); výpis chyby (miesta v kóde
  aplikácie, kde chyba nastala, a technická chybová hláška); posledných najviac 50 technických riadkov záznamu aplikácie
  (spojenie s konzolou, sieť, dekodér videa, rýchlosť čítania, pamäť); varianta aplikácie (telefón / TV), typ procesora a použitý dekodér videa; pri páde navyše najviac 40 takých riadkov tesne pred pádom.
- *Čo sa neposiela:* meno konzoly, TV ani účtu, čísla účtov, adresy v sieti (IP, MAC), prihlasovacie údaje a kľúče,
  texty z hry a titulky, hra, nastavenia, snímky obrazovky ani žiadny popis. Riadky záznamu, ktoré by také údaje
  mohli obsahovať, sa vynechajú celé, ostatné sa pred odoslaním ešte prejdú a mená a adresy sa v nich skryjú.
- *Komu a ako dlho:* len na server hlásení ReCaptionu (Cloudflare), vidí ho len vývojár; maže sa najneskôr
  po 30 dňoch. Slúži len na opravu chýb.

**Zoznam hier a aktualizácie.** Aplikácia si zo servera ReCaptionu sťahuje zoznam podporovaných hier a kontroluje
novú verziu. Posiela sa len bežná požiadavka bez údajov o hráčovi.

**Kde sú dáta.** Server ReCaptionu beží na Cloudflare (Cloudflare, Inc.); súbory aplikácie sa sťahujú z GitHubu
a Cloudflare. Tieto služby ako každý web vidia adresu IP, z ktorej požiadavka prišla. Údaje sa nepredávajú ani
neodovzdávajú ďalším stranám.

<a id="prava"></a>
## Práva a kontakt

Kto chce vedieť, čo o ňom ReCaption má, alebo chce dáta zmazať: zber textov z hry sa vypína a maže v Nastaveniach,
počítadlo pracuje len s náhodným číslom. Ostatné otázky: [ReCaptionAS@gmail.com](mailto:ReCaptionAS@gmail.com).

Aplikácia nie je produktom spoločností Sony Interactive Entertainment ani Microsoft.

---
*[Česká verzia →](../soukromi.md)*
