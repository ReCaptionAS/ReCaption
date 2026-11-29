# Podpořit ReCaption ☕

ReCaption je zdarma. Příspěvek je dobrovolný a aplikace funguje stejně i bez něj –
za příspěvek se nic neodemyká. Pomůže zaplatit čas na vývoj, zkoušení na dalších
televizích a hrách a provoz stránek. Děkujeme!

<style>
.platba-tl{display:flex;flex-wrap:wrap;gap:10px;margin:10px 0 16px}
.platba-tl a{background:var(--zluta);color:#1a1300;padding:10px 18px;border-radius:10px;font-weight:700;text-decoration:none}
.sdilet button{background:var(--zluta);color:#1a1300;border:0;padding:10px 18px;border-radius:10px;font:inherit;font-weight:700;cursor:pointer}
.kopie{display:inline-flex;align-items:center;gap:8px;flex-wrap:wrap}
.kopie button{background:var(--karta);color:var(--text);border:1px solid var(--cara);border-radius:8px;padding:4px 12px;font:inherit;cursor:pointer}
</style>

<a id="prevod"></a>
## 🏦 Platím z české banky

QR platba se otevírá rovnou v **aplikaci banky**, ne fotoaparátem:

- naskenovat čtvereček čtečkou QR v aplikaci banky (Platba → QR kód),
- nebo na telefonu podržet prst na obrázku a zvolit „Otevřít v bankovní aplikaci“, případně obrázek uložit a v bance ho načíst z galerie.

Částku v korunách zadat v bance. Peníze dojdou celé, bez poplatku.

<p class="sdilet" hidden><button type="button" data-sdilet="obrazky/qr-platba-cz.png" data-nazev="QR-platba-ReCaption.png">Zaplatit v aplikaci banky</button></p>

![QR platba pro české banky](obrazky/qr-platba-cz.png)

Bez QR kódu: v aplikaci banky nová platba na číslo účtu:

Číslo účtu: <span class="kopie"><b>2329017034/3030</b> <button type="button" data-kopie="2329017034/3030" data-ok="Zkopírováno">Kopírovat</button></span> · příjemce: Bohuslav Chlubna · zpráva: ReCaption

<a id="slovensko"></a>
## 🏦 Platím zo slovenskej banky

Na telefóne: vybrať sumu – **payme.sk** otvorí platbu v aplikácii banky (účet je vedený v eurách):

<div class="platba-tl">
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=2&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">2 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=5&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">5 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=10&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">10 €</a>
</div>

Na inom zariadení: QR kód naskenovať v **aplikácii banky** (PAY by square), **nie fotoaparátom**, a zadať sumu v eurách.

<p class="sdilet" hidden><button type="button" data-sdilet="obrazky/qr-platba-sk.png" data-nazev="PAY-by-square-ReCaption.png">Zaplatiť v aplikácii banky</button></p>

![PAY by square pre slovenské banky](obrazky/qr-platba-sk.png)

IBAN: <span class="kopie"><b>CZ70 3030 0000 0023 2901 7042</b> <button type="button" data-kopie="CZ7030300000002329017042" data-ok="Skopírované">Kopírovať</button></span> · BIC: **AIRACZPP** · príjemca: Bohuslav Chlubna · správa: ReCaption

<!-- QR kódy výš vyrábí ReCaption-data/ci/qr-platba.py (při změně účtu spustit znovu a upravit i core/SupportPayment.kt – čtvereček v TV). Platby kartou, Ko-fi ani PayPal záměrně ne – poplatky (přání majitele). -->

<a id="eur"></a>
## 🏦 Other banks (EUR, SEPA)

**English:** ReCaption is free. Support is voluntary and the app works the same without it –
nothing gets unlocked. It helps pay for development, testing on more TVs and games, and these pages.
Bank transfer **in EUR (SEPA)** to IBAN **CZ70 3030 0000 0023 2901 7042**, BIC **AIRACZPP**, message: ReCaption. The account is held in euros. Thank you!

Scan the QR code in the **banking app** (EPC QR / GiroCode, read by many banks in the euro area), not with the camera, and enter the amount in euros.

<p class="sdilet" hidden><button type="button" data-sdilet="obrazky/qr-platba-eur.png" data-nazev="EPC-QR-ReCaption.png">Pay in the banking app</button></p>

![EPC QR (GiroCode)](obrazky/qr-platba-eur.png)


---
*[English version →](en/podporit.md)*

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
