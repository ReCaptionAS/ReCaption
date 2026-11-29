---
lang: sk
---
# Podporiť ReCaption ☕

ReCaption je zadarmo. Príspevok je dobrovoľný a aplikácia funguje rovnako aj bez neho –
za príspevok sa nič neodomyká. Pomôže zaplatiť čas na vývoj, skúšanie na ďalších
televízoroch a hrách a prevádzku stránok. Ďakujeme!

<style>
.platba-tl{display:flex;flex-wrap:wrap;gap:10px;margin:10px 0 16px}
.platba-tl a{background:var(--zluta);color:#1a1300;padding:10px 18px;border-radius:10px;font-weight:700;text-decoration:none}
.kopie{display:inline-flex;align-items:center;gap:8px;flex-wrap:wrap}
.kopie button{background:var(--karta);color:var(--text);border:1px solid var(--cara);border-radius:8px;padding:4px 12px;font:inherit;cursor:pointer}
</style>

<a id="prevod"></a>
## 🏦 Platím z českej banky

QR platba sa otvára rovno v **aplikácii banky**, nie fotoaparátom:

- naskenovať štvorček čítačkou QR v aplikácii banky (Platba → QR kód),
- alebo na telefóne podržať prst na obrázku a zvoliť „Otvoriť v bankovej aplikácii“, prípadne obrázok uložiť a v banke ho načítať z galérie.

Sumu v korunách zadať v banke. Peniaze prídu celé, bez poplatku.

![QR platba pre české banky](../obrazky/qr-platba-cz.png)

Bez QR kódu: v aplikácii banky nová platba na číslo účtu:

Číslo účtu: <span class="kopie"><b>2329017034/3030</b> <button type="button" data-kopie="2329017034/3030" data-ok="Skopírované">Kopírovať</button></span> · príjemca: Bohuslav Chlubna · správa: ReCaption

<a id="slovensko"></a>
## 🏦 Platím zo slovenskej banky

Na telefóne: vybrať sumu – **payme.sk** otvorí platbu v aplikácii banky (účet je vedený v eurách):

<div class="platba-tl">
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=2&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">2 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=5&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">5 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=10&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">10 €</a>
</div>

Na inom zariadení: QR kód naskenovať v **aplikácii banky** (PAY by square), **nie fotoaparátom**, a zadať sumu v eurách.

![PAY by square pre slovenské banky](../obrazky/qr-platba-sk.png)

IBAN: <span class="kopie"><b>CZ70 3030 0000 0023 2901 7042</b> <button type="button" data-kopie="CZ7030300000002329017042" data-ok="Skopírované">Kopírovať</button></span> · BIC: **AIRACZPP** · príjemca: Bohuslav Chlubna · správa: ReCaption

<!-- QR kódy vyššie vyrába ReCaption-data/ci/qr-platba.py (pri zmene účtu spustiť znova). Platby kartou, Ko-fi ani PayPal zámerne nie – poplatky (želanie majiteľa). -->

<a id="eur"></a>
## 🏦 Iné banky (EUR, SEPA)

Bankový prevod **v EUR (SEPA)** na IBAN **CZ70 3030 0000 0023 2901 7042**, BIC **AIRACZPP**, správa: ReCaption.
Účet je vedený v eurách. Ďakujeme!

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
</script>
