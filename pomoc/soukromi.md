# Zásady ochrany osobních údajů – ReCaption

Platí od 27. 11. 2026 pro aplikaci ReCaption v TV, v Androidu (telefon, tablet, box s Android TV) a v počítači
(Windows, Mac). ReCaption je zdarma, nemá reklamy, nemá vlastní účty ani přihlášení a nic neprodává.

<a id="tv"></a>
## Aplikace ReCaption v TV

- **Nesbírá osobní údaje** a nic neposílá do internetu. Nemá reklamy ani analytiku.
- Připojuje se **jen do domácí sítě**: na portu 8787 hledá aplikaci ReCaption v telefonu, boxu nebo počítači
  hráče a přijímá od ní hotové přeložené věty a vzhled pruhu.
- **Obraz ze vstupu HDMI jen ukazuje** – nečte ho, neukládá ani nikam neposílá.
- V TV si pamatuje jen volby: vstup HDMI, jazyk aplikace a vzhled titulků.
- Aplikaci v telefonu / počítači posílá krátký technický záznam (spuštění, verze, model TV, stav spojení,
  u titulků jen jejich délku – **nikdy text**). Ten zůstává v zařízení hráče a vývojáři se dostane jen
  v hlášení (viz níž).

<a id="ctecka"></a>
## Aplikace ReCaption v telefonu, boxu nebo počítači

**Čtení a překlad běží v zařízení.** Obraz hry se čte a překládá v zařízení hráče, snímky obrazovky
nikam neodcházejí (výjimky níž, vždy jen na pokyn hráče).

**Účet PlayStation / Xbox.** Přihlášení probíhá přímo na stránkách Sony / Microsoftu. ReCaption si uloží jen
číslo účtu a jméno hráče (u Xboxu obnovovací přihlašovací údaj, zašifrovaný v zařízení). Heslo nevidí ani neukládá.

**Spojení s konzolí** jde přes Remote Play / vzdálené hraní po domácí síti (u Xboxu přes služby Microsoftu).

**Jazykové balíčky pro offline překlad** se stahují od Googlu (ML Kit). Text titulků se při offline překladu
nikam neposílá.

**DeepL (volitelné).** Kdo vloží vlastní klíč DeepL a zapne ho, tomu se rozpoznaný text titulků posílá k překladu
do DeepL (DeepL SE, Německo) podle jejích podmínek. Klíč je uložený zašifrovaně v zařízení.

**Anonymní počítadlo uživatelů.** Během překladu nejvýš jednou za 10 minut a při otevření aplikace nejvýš jednou
za 6 hodin odejde na server ReCaptionu: náhodné číslo instalace (není spojené s osobou ani zařízením), verze
aplikace, druh zařízení (telefon / TV / PC / Mac) a pokud jsou známé: typ televize, jestli je zapnutý DeepL,
jazyk překladu, jestli je vybraná hra, nejdál dosažený krok průvodce, několik zapnutých voleb a názvy změněných
voleb (bez hodnot). Slouží jen ke zjištění, kolik lidí aplikaci používá a kde v nastavení končí.

**Texty ze hry (sběr pro lepší překlad).** Výchozí zapnuto, jen u her s profilem; lze kdykoli vypnout v Nastavení
→ Čtení a překlad → Sbírání replik ze hry (vypnutím se smaže i vše nasbírané v zařízení). Občas se odešlou anglické
texty, které hra ukázala (titulky, pokyny, úkoly, menu, tipy, texty telefonu ve hře), s druhem textu, jménem mluvčího
z titulku i s jeho barvou, barevnou částí úkolu, hrou, jazykem titulků, počtem výskytů a pořadím v rozhovoru. K odeslání se přidá jen verze aplikace – žádné
údaje o zařízení ani televizi. Bez snímků, zvuku, překladů, účtů a jména hráče.
Slouží k přesnějšímu překladu her; na serveru se po 30 dnech smažou.

**Hlášení chyb.**

- *Poslat vývojáři* (tlačítko): hráč sám odešle hlášení o stavu aplikace (verze, model zařízení a TV, stav
  spojení, záznam událostí aplikace), případně s dávkou snímků obrazovky ze hry, pokud je sám nahrál a vybral,
  a s popisem, který sám napíše.
- *Automatické hlášení vybraných chyb* – viz níž.
- Z hlášení se před odesláním odstraní klíče, přihlašovací údaje, čísla účtů a PIN. Hlášení se na serveru
  maže nejpozději po 30 dnech.
- *Odpověď vývojáře:* aplikace si pamatuje kódy posledních odeslaných hlášení (nejvýš 30, 60 dní) a při otevření
  se nejvýš jednou za 30 minut zeptá serveru, jestli k nim vývojář napsal odpověď. Posílají se jen tyto kódy –
  žádné jiné údaje; vývojář na hráče žádný kontakt nemá. Odpověď se na serveru maže po 60 dnech.

<a id="automaticke"></a>
**Automatické hlášení chyb.** Aby šlo opravit i chyby, o kterých hráč neví nebo je nenahlásí, aplikace u vybraných
chyb sama pošle krátký technický záznam chyby. Výchozí zapnuto, vypíná se v Nastavení → Experimentální → Ladění
a hlášení → Automatické hlášení vybraných chyb.

- *Kdy:* pád aplikace, zamrznutí aplikace, pád části pro spojení s konzolí (pád a zamrznutí se zjistí až při dalším
  spuštění), zaseknuté čtení titulků a opakované výpadky spojení s konzolí.
- *Jak často:* pád a zamrznutí hned, aspoň 10 minut od minulého hlášení, nejvýš 6 za den; stejná chyba (stejné místo
  v kódu) nejvýš jednou za den. Zaseknuté čtení a výpadky spojení nejvýš jednou za den, stejný druh nejvýš jednou za týden.
- *Co se posílá (nic jiného):* druh chyby a čas; verze aplikace; verze systému (Android / iOS); model zařízení
  (např. „Pixel 8“, „iPhone15,2“); typ TV (Android TV / LG / Samsung, bez modelu TV); výpis chyby (místa v kódu
  aplikace, kde chyba nastala, a technická chybová hláška); posledních nejvýš 50 technických řádků záznamu aplikace
  (spojení s konzolí, síť, dekodér videa, rychlost čtení, paměť); varianta aplikace (telefon / TV), typ procesoru a použitý dekodér videa; u pádu navíc nejvýš 40 takových řádků těsně před pádem.
- *Co se neposílá:* jméno konzole, TV ani účtu, čísla účtů, adresy v síti (IP, MAC), přihlašovací údaje a klíče,
  texty ze hry a titulky, hra, nastavení, snímky obrazovky ani žádný popis. Řádky záznamu, které by takové údaje
  mohly obsahovat, se vynechají celé, ostatní se před odesláním ještě projdou a jména a adresy se v nich skryjí.
- *Komu a jak dlouho:* jen na server hlášení ReCaptionu (Cloudflare), vidí ho jen vývojář; maže se nejpozději
  po 30 dnech. Slouží jen k opravě chyb.

**Seznam her a aktualizace.** Aplikace si ze serveru ReCaptionu stahuje seznam podporovaných her a kontroluje
novou verzi. Posílá se jen běžný požadavek bez údajů o hráči.

**Kde jsou data.** Server ReCaptionu běží na Cloudflare (Cloudflare, Inc.); soubory aplikace se stahují z GitHubu
a Cloudflare. Tyto služby jako každý web vidí adresu IP, ze které požadavek přišel. Údaje se neprodávají ani
nepředávají dalším stranám.

<a id="prava"></a>
## Práva a kontakt

Kdo chce vědět, co o něm ReCaption má, nebo chce data smazat: sběr textů ze hry se vypíná a maže v Nastavení,
počítadlo pracuje jen s náhodným číslem. Ostatní dotazy: [ReCaptionAS@gmail.com](mailto:ReCaptionAS@gmail.com).

Aplikace není produktem společností Sony Interactive Entertainment ani Microsoft.

---
*[English version →](en/soukromi.md)*
