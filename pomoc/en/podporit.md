---
lang: en
---
# Support ReCaption ☕

ReCaption is free. Support is voluntary and the app works the same without it –
nothing gets unlocked by donating. It helps pay for development time, testing on more
TVs and games, and running these pages. Thank you!

<style>
.platba-tl{display:flex;flex-wrap:wrap;gap:10px;margin:10px 0 16px}
.platba-tl a{background:var(--zluta);color:#1a1300;padding:10px 18px;border-radius:10px;font-weight:700;text-decoration:none}
.sdilet button{background:var(--zluta);color:#1a1300;border:0;padding:10px 18px;border-radius:10px;font:inherit;font-weight:700;cursor:pointer}
.kopie{display:inline-flex;align-items:center;gap:8px;flex-wrap:wrap}
.kopie button{background:var(--karta);color:var(--text);border:1px solid var(--cara);border-radius:8px;padding:4px 12px;font:inherit;cursor:pointer}
</style>

<a id="eur"></a>
## 🏦 Other banks (EUR, SEPA)

Bank transfer **in EUR (SEPA)** to IBAN **CZ70 3030 0000 0023 2901 7042**, BIC **AIRACZPP**, message: ReCaption.
The account is held in euros. Thank you!

Scan the QR code in the **banking app** (EPC QR / GiroCode, read by many banks in the euro area), not with the camera, and enter the amount in euros.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-eur.png" data-nazev="EPC-QR-ReCaption.png">Pay in the banking app</button></p>

![EPC QR (GiroCode)](../obrazky/qr-platba-eur.png)

<a id="prevod"></a>
## 🏦 Paying from a Czech bank

The QR payment opens straight in the **banking app**, not with the camera:

- scan the code with the QR reader in the banking app (Payment → QR code),
- or on a phone, press and hold the image and choose “Open in banking app”, or save the image and load it in the bank from the gallery.

Enter the amount in Czech crowns in the bank. The full amount arrives, no fee.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-cz.png" data-nazev="QR-platba-ReCaption.png">Pay in the banking app</button></p>

![QR payment for Czech banks](../obrazky/qr-platba-cz.png)

Without the QR code: in the banking app, a new payment to account number:

Account number: <span class="kopie"><b>2329017034/3030</b> <button type="button" data-kopie="2329017034/3030" data-ok="Copied">Copy</button></span> · recipient: Bohuslav Chlubna · message: ReCaption

<a id="slovensko"></a>
## 🏦 Paying from a Slovak bank

On a phone: pick an amount – **payme.sk** opens the payment in the banking app (the account is held in euros):

<div class="platba-tl">
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=2&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">2 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=5&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">5 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=10&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">10 €</a>
</div>

On another device: scan the QR code in the **banking app** (PAY by square), **not with the camera**, and enter the amount in euros.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-sk.png" data-nazev="PAY-by-square-ReCaption.png">Pay in the banking app</button></p>

![PAY by square for Slovak banks](../obrazky/qr-platba-sk.png)

IBAN: <span class="kopie"><b>CZ70 3030 0000 0023 2901 7042</b> <button type="button" data-kopie="CZ7030300000002329017042" data-ok="Copied">Copy</button></span> · BIC: **AIRACZPP** · recipient: Bohuslav Chlubna · message: ReCaption

<!-- The QR codes above are made by ReCaption-data/ci/qr-platba.py (run it again if the account changes). No card payments, Ko-fi or PayPal on purpose – fees (owner's wish). -->


<script>
// Kopírovat číslo účtu / IBAN (na telefonu, kde čtvereček nejde naskenovat)
(function () {
  var b = document.querySelectorAll('button[data-kopie]');
  for (var i = 0; i < b.length; i++) b[i].onclick = function () {
    var t = this, text = t.getAttribute('data-kopie'), puv = t.textContent;
    function hotovo() { t.textContent = t.getAttribute('data-ok'); setTimeout(function () { t.textContent = puv; }, 2000); }
    function zaloha() {
      var a = document.createElement('textarea'); a.value = text; document.body.appendChild(a); a.select();
      try { document.execCommand('copy'); hotovo(); } catch (e) {} document.body.removeChild(a);
    }
    if (navigator.clipboard && navigator.clipboard.writeText) navigator.clipboard.writeText(text).then(hotovo, zaloha); else zaloha();
  };
})();
// Zaplatit v aplikaci banky: obrázek QR platby do nabídky Sdílet (Web Share API) – vybere se aplikace banky.
// Tlačítko jen tam, kde prohlížeč umí sdílet soubory (telefon); jinde zůstane čtvereček a Kopírovat.
(function () {
  if (!navigator.share || !navigator.canShare || !window.fetch || !window.File) return;
  var b = document.querySelectorAll('button[data-sdilet]');
  for (var i = 0; i < b.length; i++) (function (t) {
    fetch(t.getAttribute('data-sdilet')).then(function (r) { return r.blob(); }).then(function (blob) {
      var f = new File([blob], t.getAttribute('data-nazev'), { type: 'image/png' });
      if (!navigator.canShare({ files: [f] })) return;
      t.parentNode.hidden = false;
      t.onclick = function () { navigator.share({ files: [f] }).catch(function () {}); };
    }).catch(function () {});
  })(b[i]);
})();
</script>
