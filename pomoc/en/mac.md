---
lang: en
---
# ReCaption for Mac (experimental)

A Mac can be the reader for an **LG or Samsung TV** instead of an Android phone – handy especially
if you have an iPhone. The game goes from the PS5 to the TV by cable and you play on your 🟢 gaming account as always. The Mac connects to the PS5
via Remote Play with the 🔵 account for ReCaption, reads the picture, translates and sends the finished lines to ReCaption on the TV.
You can also play directly on the Mac (without a TV).

You need: **a Mac with Apple Silicon (M1 and newer), macOS 12 or newer** on the same home network as the PS5 and the TV,
about 2 GB of space. Macs with an Intel processor aren't supported yet. PS5 only (no Xbox yet).
Windows: **[ReCaption for a Windows computer](pc.md)** – the same app (version 0.8), the same steps.
Step by step: **[setup guide – Mac](../pruvodce.html?lang=en#tv=lg&na=pc&ko=ps5&os=mac)**.

<a id="stazeni"></a>
## 1. Download and start

1. **[Download ReCaption-Mac.dmg](https://recaption.pages.dev/stahnout/mac)**.
2. Open the file and **drag ReCaption to the Applications folder**, then start it from there.
   New version: Home shows "ReCaption · new …" with a **Download** button – drag it into Applications again
   (replace), the settings stay.
3. The app isn't signed by Apple, so macOS refuses it the first time:
   **System Settings → Privacy & Security →** at the bottom next to "ReCaption" **Open Anyway**.
   (Older macOS: right-click ReCaption → **Open** → **Open**.)

<a id="povoleni"></a>
## 2. Permissions (first time only)

- **Local Network** and **incoming connections** – when macOS asks, **Allow** (the PS5 and the TV are searched for on the home network,
  the TV and the phone connect to the Mac).
- **Screen Recording** isn't needed for the TV reader or for playing on the Mac – ReCaption connects to the PS5 by itself.
  Only the option **⚙ → Game runs in · Other program** (reading another app's window) needs it: Home then shows
  "Screen recording · permission missing" → **Allow**, turn ReCaption on in System Settings and open the app
  again. After downloading a new version of ReCaption, the permission has to be given again.

<a id="priprava"></a>
## 3. Setup (first time only)

On the first start the guide in the app leads the way (Language → Usage → Setup → …). Then on the **Home** page:

- **Translation · missing → Prepare** – downloads the translation model for the chosen language (about a minute).
  The PS5 connection is part of the app, nothing else is downloaded.

<a id="ctecka"></a>
## 4. TV reader

1. **⚙ Settings → Usage → TV reader** (the default on a Mac, usually nothing to change).
2. **PS5 · not paired → Pair** – the 🔵 account for ReCaption (a second user on the PS5, see the [PS5 guide](ps5.md#ucet)):
   sign in with a phone (an iPhone works too) via the QR code, then on the PS5 under the 🔵 user **Settings → System →
   Remote Play → Pair Device** (Link Device on older system software) and type the eight-digit number into ReCaption.
   Then switch the PS5 back to the 🟢 gaming account.
3. ReCaption on the TV:
   - **LG straight from the Mac:** ⚙ → LG TV → **Install ReCaption on LG TV** (or the button on Home). The window guides you
     through Developer Mode and Key Server on the TV, finds the TV's address by itself, you only type in the **Passphrase**
     from the Developer Mode app → **Install on TV**. The option **Extend Developer Mode** then extends it once a day
     (the Mac has to run now and then). Fallback: [webOS Dev Manager](lg.md#pocitac).
   - **Samsung:** [Apps2Samsung for computers](samsung.md#pocitac) (in **Host PC IP** on the TV the Mac's address: System Settings →
     Wi‑Fi → **Details** next to the network → TCP/IP → **IP address**), or from an Android phone following [Samsung](samsung.md).
4. On the TV start **ReCaption** and pick the HDMI input with the PS5 – the TV finds the Mac on the network by itself.
5. **Start.** Then turn the PS5 on with the controller – the Mac connects by itself; it doesn't wake the PS5 on its own (can be turned on in
   ⚙ → **Wake the PlayStation**). The PS5 picture isn't shown on the Mac, only the subtitles are read from it.
   If the PS5 asks for the account code (4 digits), the ReCaption window asks for it.
6. The Mac must not sleep: on power with the lid open, and in ReCaption **⚙ → Usage → Keep Mac awake while translating · Yes**
   (while translating, the Mac won't sleep and the display won't turn off; after Stop the macOS settings apply again).

On Home: **❚❚ Pause** (translation stops, the connection to the PS5 and the TV stays) and **≡ Subtitles to read** (all lines in order).

<a id="hrani"></a>
## 5. Playing directly on the Mac

**⚙ → Usage → Playing on Mac** and the **Play** button: the game runs in the ReCaption window on the Mac with the 🟢 gaming account, with sound
(⚙ → Game volume), and the translation appears in a bar over the game window (⚙ → Output: bar on the Mac, TV, or both).
A DualSense, DualShock 4 or Xbox controller (by cable or Bluetooth: System Settings → Bluetooth; when macOS asks
about Bluetooth, **Allow**), or the keyboard: WASD left stick, arrows d-pad, IJKL right stick, Enter ×, Backspace ○, Q □, E △,
Tab touchpad, P PS button. **⌃⌘F** or double-click = full screen.

Playing on the Mac hasn't been tried much yet – if something doesn't work, a report helps (below).

---

## Common to Windows and Mac

- **[Which PlayStation account (by usage)](pc.md#ucet)** – TV reader with the 🔵 account for ReCaption, playing on the Mac
  with the 🟢 gaming account; both pairings are kept side by side (⚙ → **PlayStation accounts**).
- **[When something doesn't work](pc.md#hlaseni)** – ⚙ → About → **Send to developer**.
- **[Windows and Mac – how they differ](pc.md#rozdily)**.
