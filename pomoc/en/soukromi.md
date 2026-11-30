---
lang: en
---
# Privacy policy – ReCaption

Effective 27 November 2026 for the ReCaption app on TVs, on Android (phone, tablet, Android TV box) and on computers
(Windows, Mac). ReCaption is free, has no ads, no accounts or login of its own, and sells nothing.

<a id="tv"></a>
## ReCaption TV app

- **Collects no personal data** and sends nothing to the internet. No ads, no analytics.
- Connects **only to the home network**: on port 8787 it looks for the ReCaption app on the player's phone, box or
  computer and receives finished translated sentences and the look of the subtitle bar from it.
- **Only displays the HDMI input** – it does not read, store or send the picture anywhere.
- Stores only settings on the TV: HDMI input, app language and subtitle look.
- Sends a short technical log to the phone / computer app (start, version, TV model, connection state, for
  subtitles only their length – **never the text**). It stays on the player's device and reaches the developer
  only inside a report (see below).

<a id="ctecka"></a>
## ReCaption app on phone, box or computer

**Reading and translating happen on the device.** The game picture is read and translated on the player's device;
screenshots are not sent anywhere (exceptions below, always only at the player's request).

**PlayStation / Xbox account.** Sign-in happens directly on Sony's / Microsoft's pages. ReCaption keeps only the
account number and player name (for Xbox a refresh credential, encrypted on the device). It never sees or stores
the password.

**Console connection** uses Remote Play / remote play over the home network (for Xbox via Microsoft services).

**Language packs for offline translation** are downloaded from Google (ML Kit). Subtitle text is not sent anywhere
for offline translation.

**DeepL (optional).** If the player enters their own DeepL key and turns it on, the recognised subtitle text is sent
to DeepL (DeepL SE, Germany) for translation under DeepL's terms. The key is stored encrypted on the device.

**Anonymous user counter.** While translating at most once every 10 minutes, and when the app is opened at most
once every 6 hours, the ReCaption server receives: a random installation number (not linked to a person or device),
app version, device kind (phone / TV / PC / Mac) and, when known: TV type, whether DeepL is on, translation language,
whether a game is selected, the furthest setup step reached, a few enabled options and the names of changed
settings (without values). It is used only to know how many people use the app and where they stop during setup.

**Game texts (collected to improve translation).** On by default, only for games with a profile; can be turned off
at any time in Settings → Reading and translation → Collect game lines (turning it off also deletes everything
collected on the device). From time to time the English texts the game showed (subtitles, prompts, objectives, menus,
tips, in-game phone texts) are sent, with the kind of text, the speaker name from the subtitle with its colour, the coloured part of an objective, the game, subtitle
language, how often they appeared and their order in a conversation. Only the app version is added to the upload –
no device or TV details. No screenshots, audio, translations, accounts or
player name. Used for more accurate game translation; deleted from the server after 30 days.

**Error reports.**

- *Send to developer* (button): the player sends a report on the app's state (version, device and TV model,
  connection state, app event log), optionally with a batch of game screenshots they recorded and chose, and with
  a description they write.
- *Automatic reports of selected errors* – see below.
- Keys, credentials, account numbers and PINs are removed before sending. Reports are deleted from the server
  within 30 days.
- *Developer reply:* the app remembers the codes of recently sent reports (up to 30, for 60 days) and, when opened,
  asks the server at most once every 30 minutes whether the developer has replied to them. Only these codes are sent –
  no other data; the developer has no contact details of the player. The reply is deleted from the server after 60 days.

<a id="automaticke"></a>
**Automatic error reports.** So that errors the player does not notice or report can be fixed too, the app sends
a short technical error record on its own for selected errors. On by default; turn off in Settings → Experimental →
Debugging and reports → Automatically report selected errors.

- *When:* app crash, app freeze, crash of the console connection part (crashes and freezes are detected on the next
  start), stuck subtitle reading and repeated connection drops.
- *How often:* crashes and freezes right away, at least 10 minutes after the previous report, at most 6 a day; the
  same error (same place in the code) at most once a day. Stuck reading and connection drops at most once a day, the
  same kind at most once a week.
- *What is sent (nothing else):* kind of error and time; app version; system version (Android / iOS); device model
  (e.g. "Pixel 8", "iPhone15,2"); TV type (Android TV / LG / Samsung, without the TV model); the error output (the
  places in the app's code where the error happened and the technical error message); at most the last 50 technical
  lines of the app log (console connection, network, video decoder, reading speed, memory); app variant (phone / TV), processor type and the video decoder used; after a crash also at most 40 such lines from just before the crash.
- *What is not sent:* the name of the console, TV or account, account numbers, network addresses (IP, MAC),
  credentials and keys, game texts and subtitles, the game, settings, screenshots or any description. Log lines that
  could contain such data are left out entirely; the others are checked again before sending and names and
  addresses in them are hidden.
- *To whom and for how long:* only to the ReCaption report server (Cloudflare), seen only by the developer; deleted
  within 30 days at the latest. Used only to fix errors.

**Game list and updates.** The app downloads the list of supported games from the ReCaption server and checks for
new versions. Only a plain request without player data is sent.

**Where data is.** The ReCaption server runs on Cloudflare (Cloudflare, Inc.); app files are downloaded from GitHub
and Cloudflare. Like any website, these services see the IP address a request comes from. Data is not sold or
passed on to other parties.

<a id="prava"></a>
## Rights and contact

To find out what ReCaption has about you or to delete data: game-text collection is turned off and deleted in
Settings, the counter works only with a random number. Other questions: [ReCaptionAS@gmail.com](mailto:ReCaptionAS@gmail.com).

Not a product of Sony Interactive Entertainment or Microsoft.

---
*[Česká verze →](../soukromi.md)*
