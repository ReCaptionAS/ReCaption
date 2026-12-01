---
lang: en
---
# Samsung TV

A Samsung TV can't read the game picture by itself: **ReCaption on an Android phone** (or an Android box,
or experimentally a computer – [Windows](pc.md) / [Mac](mac.md)) reads and translates, and sends the finished lines to the TV. Only a small ReCaption app is put onto the TV.

Samsung only lets your own app onto the TV in developer mode, and only when it's signed for that particular
TV. The free **Apps2Samsung** app on an Android phone takes care of both – no computer needed,
about 10 minutes. In ReCaption on the phone: the guide, step **TV** (Samsung selected) → button
**Install ReCaption on Samsung TV** (later also from Home or Setup → chapter 3). The page walks you through everything
and recognises by itself when ReCaption on the TV reports in.

<a id="vyvojarsky"></a>
## 1. Developer mode on the TV

On the remote press **Home** → the **Apps** tile → there, enter **1 2 3 4 5** on the remote (remote without numbers:
the **123** button and the numbers on screen) → Developer mode window: **On** → in **Host PC IP** enter the address of the **phone**
that will run Apps2Samsung (not a computer). The ReCaption page on the phone shows the address (the line **Host PC IP · …**);
otherwise it's on the phone under: Settings → Wi‑Fi → connected network → details (IP address). **OK** and restart the TV:
hold the power button on the remote until the TV turns off and starts again. After the restart, Apps shows
**Developer mode** at the top.

<a id="apps2samsung"></a>
## 2. Apps2Samsung on the phone (Android)

👉 [Download Apps2Samsung (releases page, the `…-android.apk` file)](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)

Fallback options:
- [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Apps2Samsung/Apps2Samsung) – keeps track of updates itself,
- F-Droid / Droid-ify / Neo Store: add the repository `https://apps2samsung.com/fdroid/repo`,
- home page: [apps2samsung.com](https://apps2samsung.com) · source: [github.com/Apps2Samsung/Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung).

You need version **3.3.1 or newer** (it supports the link for adding ReCaption). From an iPhone ReCaption cannot be installed on a Samsung TV – see [iPhone](#iphone).

<a id="zdroj"></a>
## 3. ReCaption into Apps2Samsung

In the ReCaption guide press **Add ReCaption to Apps2Samsung** (on a TV, scan the square
with the phone) and confirm adding it in Apps2Samsung. Or use this link:

👉 [Add ReCaption to Apps2Samsung](https://apps2samsung.com/source?url=https%3A%2F%2Frecaption.pages.dev%2Fd%2Flatest%2Fapps2samsung.json)

Manually: in Apps2Samsung **⋯ → Add a source** and paste the address
`https://recaption.pages.dev/d/latest/apps2samsung.json`

<a id="instalace"></a>
## 4. Install

In Apps2Samsung select the TV and choose **Install** next to ReCaption. The first time you need to sign in with a Samsung
account (free) – Apps2Samsung uses it to create a signature for this TV and reuses it next time.
Then start ReCaption on the TV; the guide in ReCaption shows "done".

👉 [Open ReCaption in Apps2Samsung](https://apps2samsung.com/install?app=ReCaption) – opens ReCaption in Apps2Samsung straight away (works after step 3).

**Updates:** when ReCaption reports an older app on the TV, just choose **Update** next to ReCaption in Apps2Samsung
(same Samsung account as last time).

<a id="nejde"></a>
## Not working?

Check in this order (the page on the phone shows it by itself in the step **ReCaption installed on the TV** → **Not working? Check**):

1. **Phone and TV on the same home Wi‑Fi** – not a guest network, VPN on the phone off.
2. **TV switched on**, not asleep – ReCaption on the phone then shows it as “Samsung TV on the network”.
3. **Developer mode on for this phone**: Host PC IP on the TV = address of the phone with Apps2Samsung, and the TV
   **restarted after switching it on** (hold the power button ~5 s).

The most common Apps2Samsung messages:

- **No TV found** – points 1 and 2. In Apps2Samsung you can tap the TV list and enter the TV's address by hand.
- **Fix Developer Mode** or **IP doesn't match** – Host PC IP on the TV is another device (often after the phone's address
  changed, see [Fixed phone address](#pevna-adresa)). On the TV: Apps → 1 2 3 4 5 → Host PC IP = phone address → OK → restart the TV.
- **Restart the TV first** – hold the power button ~5 s, or unplug the TV for a minute.
- **This source is already in the list** – ReCaption is already in Apps2Samsung, continue with step 4.
- **Author Certificate mismatch** – ReCaption on the TV came from another source or Samsung account: uninstall it on the TV
  and install again.
- **Invalid certificate chain** / **Invalid format of certificate** – the TV needs internet (it checks the signature online);
  in Apps2Samsung settings choose the **Samsung** certificate (not Tizen) and sign in with a Samsung account.
- **insufficient space** – unplug the TV for a minute and try again.
- **connection reset by peer** – turn off VPN, ad blocking and private DNS on the phone.

<a id="pevna-adresa"></a>
## Fixed phone address

The TV only accepts an app update from the address saved in it as **Host PC IP**. The router sometimes gives the phone
a different address (after a router restart, after a longer time away from home) – then **Update** in Apps2Samsung fails
and the TV reports a different Host PC IP. The older app in the TV keeps working normally, it just can't be updated.

The safest fix is to **reserve** the phone's address in the router: in the router admin (usually at `192.168.1.1` or
`192.168.0.1`, login on the label) find **DHCP** → **Address Reservation** / **Static DHCP**, pick the phone and save.
The phone then always gets the same address. Without access to the router, set the address as static in the phone:
Settings → Wi‑Fi → connected network → **IP settings: Static** (an address outside the range the router hands out,
copy the other values from the network details).

If the address has already changed: on the TV open the Developer mode window again (Apps → **1 2 3 4 5**), enter the
phone's new address as **Host PC IP** (shown by ReCaption on the TV and by the page in the phone) and restart the TV.

<a id="dal"></a>
## 5. What's next

1. In the ReCaption guide on the phone choose **Continue**: Offline translation, Better translation (DeepL, optional) and in the
   **Connecting the PlayStation** step pair the PS5 with the 🔵 account for ReCaption ([PS5 guide](ps5.md#ucet)).
2. When playing: on the TV start **ReCaption** (Home → Apps) and select the HDMI input with the PS5 in it; on the phone on Home choose
   **Start translation**. The phone finds the TV by itself – the same Wi‑Fi is enough.
3. **The phone's screen must not turn off.** With the screen off, a phone (especially Samsung) reads subtitles up to 10× slower and translation
   almost stops. In ReCaption: **⚙ Settings → General → Keep phone screen on** (the screen stays dimmed; the app asks about this
   the first time you start). Ideally keep the phone on a charger.

<a id="iphone"></a>
## iPhone

ReCaption cannot be installed on a Samsung TV from an iPhone (Apple does not allow an app that installs onto a TV). It is
enough to do it **once from a computer or from an Android phone** (even a borrowed one) – after that ReCaption on the
iPhone reads and translates the subtitles and the Android phone is not needed.

- **From an Android phone:** install [ReCaption for Android](https://recaption.pages.dev/stahnout/telefon) and go through
  steps 1–4 (Host PC IP = that phone's address).
- **From a computer:** Apps2Samsung for Windows / Mac – [guide below](#pocitac) (Host PC IP = the computer's address).

<a id="pocitac"></a>
## Without an Android phone: computer (Tizen Studio)

The reader is then ReCaption on a computer ([Windows](pc.md) / [Mac](mac.md), experimental), or an Android box.

1. Developer mode as in step 1, but in **Host PC IP** enter the address of the **computer** (Windows: Settings → Network & internet →
   Wi‑Fi or Ethernet → Properties → IPv4 address; Mac: System Settings → Wi‑Fi → Details → TCP/IP → IP address).
2. Easiest: [Apps2Samsung for computers](https://github.com/Apps2Samsung/Apps2Samsung/releases/latest)
   (Windows, macOS, Linux) – add the ReCaption source as in step 3 (**⋯ → Add a source** and the address
   `https://recaption.pages.dev/d/latest/apps2samsung.json`) and continue as in step 4.
3. Otherwise Tizen Studio: download [ReCaption-Samsung.wgt](https://recaption.pages.dev/d/latest/ReCaption-Samsung.wgt)
   (in ReCaption for Android also via the Samsung guide → **No Android phone: computer** → Save file) and
   👉 [install Tizen Studio (Samsung)](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html)
   – if the link doesn't work, search for **"Tizen Studio install TV SDK"**. In Tizen Studio sign the file with
   a Samsung certificate and install it on the TV (the first time takes 30–60 minutes).
