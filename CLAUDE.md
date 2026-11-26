# ReCaption – pokyny pro Claude Code (krátké)

Veřejné repo `ReCaptionAS/ReCaption` obsahuje jen to, co chce licence AGPL-3.0: zdrojový kód všeho, co hráči dostávají
(Android `app/`, `buildSrc`, aplikace v TV `webos/obchod/app` a `tizen/app`, PC/Mac `pc/`, iPhone `ios/`), sestavení
a vydání (`build.gradle.kts`, `.github/workflows`, `codemagic.yaml`, `ci/`), web `pomoc/`, `LICENSE`, `NOTICE`, `README.md`.

**Plné pokyny, skilly, testy, nástroje a interní dokumenty jsou v soukromém `ReCaptionAS/ReCaption-data`:**
- plné pokyny: `ReCaption-data/CLAUDE-recaption.md` – **přečíst celé hned na začátku sezení**, pokud jejich text
  (nadpis „ReCaption – pokyny pro Claude Code (plné znění)“) už není v kontextu. Na PC majitele se načítají samy:
  `Recaption\CLAUDE.local.md` (mimo git) je odkaz na `C:\Users\veks\source\repos\Recaption-data\CLAUDE-recaption.md`
  a platí i pro pracovní kopie `Recaption\.claude\worktrees\…`.
- skilly (`vydani`, `nasadit-web`, `upravy-souboru`, `vydani-lg-obchod`): `ReCaption-data/.claude/skills`, na PC
  majitele jako uživatelské skilly `~/.claude/skills/<jméno>` (odkazy).
- testy `ReCaption-data/testy` (pouští `bash ci/zkousky.sh`), nástroje `ReCaption-data/ci`, `tv/`, `cloudflare/`,
  dokumenty `ReCaption-data/dokumenty` (`NAVOD.md`, `CTI-ME.md` pro webos, tizen, ios, pc).
- **Cloudové sezení** si soukromé repo připojí přes `add_repo` (`ReCaptionAS/ReCaption-data`) a pokyny si přečte odtud.
  Bez přístupu k němu platí aspoň pravidla níž.

## Základní pravidla

- Všechno česky: commity, komentáře, texty aplikace. Commit popisuje změnu z pohledu hráče.
  Uživateli odpovídat česky a bez programátorského žargonu.
- V aplikaci ani v návodech se netyká ani nevyká (infinitiv, „se“); překlad titulků ze hry tyká záměrně.
- Verzi, commit vydání a vydání dělá jen koordinační sezení (skill `vydani`). Ostatní sezení posílají větve;
  push na `main` jen se souhlasem majitele.
- Každá souběžná session má vlastní pracovní kopii: jen `Recaption\.claude\worktrees\<jméno>`
  (nikdy `git worktree add ../…` do kořene repos), hotovou po sobě odebrat.
- **Data her** (jména postav, místa, překlady menu, texty ze snímků her, testy s nimi) a **kód serveru** se píšou jen
  do `ReCaption-data`, nikdy sem. Nové testy a nástroje patří do `ReCaption-data` (testy do `testy/`).
- Klíče, hesla a tokeny nikam nekopírovat ani nevypisovat; podpisový klíč v repu není a nesmí být.
- Hlavičky převzatých souborů (AGPL – chiaki-ng a další) zachovat; `third_party/chiaki-ng` needitovat.
- Úpravy pokynů a skillů = commit do `ReCaption-data`, ne sem.
