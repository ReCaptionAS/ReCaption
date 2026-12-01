---
lang: en
---
# ReCaption for Windows PCs (experimental)

A computer can be the reader for an **LG or Samsung TV** instead of an Android phone – handy especially
if you have an iPhone. The game goes from the PS5 to the TV by cable and you play on your 🟢 gaming account as always. The computer connects to the PS5
via Remote Play with the 🔵 account for ReCaption, reads the picture, translates and sends the finished lines to ReCaption on the TV.

You need: **Windows 10 or 11 (64-bit)** on the same home network as the PS5 and the TV, about 1.5 GB of space.
Mac (Apple Silicon): **[ReCaption for Mac](mac.md)** – the same app, its own steps for downloading and permissions.
Step by step: **[setup guide – Windows](../pruvodce.html?lang=en#tv=lg&na=pc&ko=ps5&os=win)**.

<a id="stazeni"></a>
## 1. Download and run

1. **[Download ReCaption-PC.zip](https://recaption.pages.dev/stahnout/pc)** (about 250 MB).
2. Extract the ZIP (right-click → **Extract All**), e.g. into Documents, and start **ReCaption.exe** in the folder.
   Nothing gets installed; deleting the ReCaption folder removes it. New version: Home shows "ReCaption · new …" with a **Download** button – extract again, the settings stay.
3. The app isn't signed, so Windows may show "Windows protected your PC" –
   **More info → Run anyway**.

<a id="povoleni"></a>
## 2. Permissions (first time only)

- **Firewall** – when Windows asks, **Allow access** (the PS5 and the TV are searched for on the home network, the TV and the phone
  connect to the computer).
- Nothing else is needed – ReCaption connects to the PS5 by itself.

<a id="priprava"></a>
## 3. Preparation (first time only)

On the first start the guide in the app leads the way (Language → Usage → Setup → …). Then on the **Home** page:

- **Translation · missing → Prepare** – downloads the translation model for the chosen language (about a minute).
  The PS5 connection is part of the app, nothing else is downloaded.

<a id="ctecka"></a>
## 4. TV reader

1. **⚙ Settings → Usage → TV reader** (on Windows the default is Playing on PC).
2. **PS5 · not paired → Pair** – the 🔵 account for ReCaption (a second user on the PS5, see the [PS5 guide](ps5.md#ucet)):
   sign in with a phone (an iPhone works too) via the QR code, then on the PS5 under the 🔵 user **Settings → System →
   Remote Play → Pair Device** (Link Device on older system software) and type the eight-digit number into ReCaption.
   Then switch the PS5 back to the 🟢 gaming account.
3. ReCaption on the TV:
   - **LG straight from the computer:** ⚙ → LG TV → **Install ReCaption on LG TV** (or the button on Home). The window guides you
     through Developer Mode and Key Server on the TV, finds the TV's address by itself, you only type in the **Passphrase**
     from the Developer Mode app → **Install on TV**. The option **Extend Developer Mode** then extends it once a day
     (the computer has to run now and then). Fallback: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung for computers](samsung.md#pocitac) (in **Host PC IP** on the TV the computer's address: Settings → Network
     & internet → Properties → **IPv4 address**), or from an Android phone following [Samsung](samsung.md).
4. On the TV start **ReCaption** and pick the HDMI input with the PS5 – the TV finds the computer on the network by itself.
5. **Start.** Then turn the PS5 on with the controller – the computer connects by itself; it doesn't wake the PS5 on its own (can be turned on in
   ⚙ → **Wake the PlayStation**). The PS5 picture isn't shown on the computer, only the subtitles are read from it.
   If the PS5 asks for the account code (4 digits), the ReCaption window asks for it.
6. The computer must not sleep: on power, and in ReCaption **⚙ → Usage → Keep PC awake while translating · Yes** (while translating,
   the PC won't sleep and the display won't turn off; after Stop the Windows settings apply again).

On Home: **❚❚ Pause** (translation stops, the connection to the PS5 and the TV stays) and **≡ Subtitles to read** (all lines in order).

<a id="hrani"></a>
## 5. Playing directly on the computer

**⚙ → Usage → Playing on PC** and the **Play** button: the game runs in the ReCaption window on the computer with the 🟢 gaming account, with sound
(⚙ → Game volume), and the translation appears in a bar over the game window (⚙ → Output: bar on the PC, TV, or both).
An Xbox, DualSense or DualShock 4 controller (vibration too; ⚙ → Controller vibration), or the keyboard: WASD left stick, arrows
d-pad, IJKL right stick, Enter ×, Backspace ○, Q □, E △, Tab touchpad, P PS button. **F11** or double-click = full screen.
ReCaption recognises a Windows gaming handheld (Legion Go, ROG Ally…) by itself (⚙ → Gaming handheld).

What else the window can do (like the phone app): Help, Subtitles → Game (menu, tips, in-game phone, bottom-right menu,
item prompts), your own glossary, ⚙ → About → App language.

---

## Common to Windows and Mac

<a id="ucet"></a>
### Which PlayStation account (by usage)

Each usage has its own pairing and its own account – switching in ⚙ → Usage deletes nothing.

| ⚙ → Usage | Where you play | Account when pairing | On the PS5 when pairing |
|---|---|---|---|
| **TV reader** | on the PS5, picture by cable to the TV | 🔵 **account for ReCaption** (second user on the PS5, [guide](ps5.md#ucet)) | switch to 🔵, Remote Play → Pair Device; then back to 🟢 |
| **Play on PC / on Mac** | in the ReCaption window on the computer | 🟢 **gaming account** – no second account needed here | under the 🟢 gaming user: Enable Remote Play and Pair Device |

- E-mail and password are typed only on Sony's page – on a phone via the square from the ReCaption window, or with the
  **Sign in in browser** button on this computer. The password is never typed into ReCaption.
- **Watch out with TV reader:** the computer's browser is often signed in with the 🟢 gaming account (from playing or from PlayStation Store)
  and Sony then doesn't ask for a password and takes that one. So sign in in a private/incognito window or with a phone. (A gaming account that
  has already been paired for Play on PC / on Mac is recognised by ReCaption itself: "Account · gaming account".)
- In the game on the PS5 (TV reader) you keep playing on your 🟢 gaming account. The paired 🔵 account connects to the PS5 by itself after Start.

<a id="hlaseni"></a>
### When something doesn't work

**⚙ → About → Send to developer** (the PC app is in Czech for now: *O aplikaci → Poslat vývojáři*): describe briefly what
happened and send. ReCaption sends a status report (no passwords, keys or account numbers) and shows a code such as
`K7M2-QX9P` – send that code to the developer.

<a id="rozdily"></a>
### Windows and Mac

The app window, the Home / Subtitles / ⚙ Settings pages, reading, translation, DeepL, game profiles and sending to the TV are the same.
Only what the system allows differs:

| | Windows | Mac |
|---|---|---|
| Computer | Windows 10 / 11, 64-bit | Apple Silicon (M1 and newer), macOS 12+ |
| Package | `ReCaption-PC.zip` → ReCaption.exe | `ReCaption-Mac.dmg` → Applications folder |
| Default usage | Play on PC | TV reader |
| Permissions | firewall | Local Network (Screen Recording only with ⚙ → Game runs in · Other program; Bluetooth for the controller) |
| Full screen while playing | F11 or double-click | ⌃⌘F or double-click |
| DeepL key | encrypted by Windows | Keychain |
| Stay awake while translating | ⚙ → Keep PC awake (PC won't sleep, display won't turn off) | ⚙ → Keep Mac awake (also keep the lid open) |
| Game recording to a folder | `zaznamy` next to the ReCaption folder | `~/Library/Application Support/ReCaptionTools/zaznamy` |
