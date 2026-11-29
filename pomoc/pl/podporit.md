---
lang: pl
---
# Wesprzyj ReCaption ☕

ReCaption jest bezpłatny. Wsparcie jest dobrowolne, a aplikacja działa tak samo również bez niego –
za wsparcie nic się nie odblokowuje. Pomaga opłacić czas na rozwój, testowanie na kolejnych
telewizorach i grach oraz utrzymanie tych stron. Dziękujemy!

<style>
.platba-tl{display:flex;flex-wrap:wrap;gap:10px;margin:10px 0 16px}
.platba-tl a{background:var(--zluta);color:#1a1300;padding:10px 18px;border-radius:10px;font-weight:700;text-decoration:none}
.sdilet button{background:var(--zluta);color:#1a1300;border:0;padding:10px 18px;border-radius:10px;font:inherit;font-weight:700;cursor:pointer}
.kopie{display:inline-flex;align-items:center;gap:8px;flex-wrap:wrap}
.kopie button{background:var(--karta);color:var(--text);border:1px solid var(--cara);border-radius:8px;padding:4px 12px;font:inherit;cursor:pointer}
</style>

<a id="eur"></a>
## 🏦 Inne banki (EUR, SEPA)

Przelew bankowy **w EUR (SEPA)** na IBAN **CZ70 3030 0000 0023 2901 7042**, BIC **AIRACZPP**, tytuł: ReCaption.
Konto prowadzone jest w euro. Dziękujemy!

Zeskanować kod QR w **aplikacji banku** (EPC QR / GiroCode, odczytuje go wiele banków w strefie euro), nie aparatem, i wpisać kwotę w euro.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-eur.png" data-nazev="EPC-QR-ReCaption.png">Zapłać w aplikacji banku</button></p>

![EPC QR (GiroCode)](../obrazky/qr-platba-eur.png)

<a id="prevod"></a>
## 🏦 Płatność z czeskiego banku

Płatność QR otwiera się od razu w **aplikacji banku**, nie aparatem:

- zeskanować kod czytnikiem QR w aplikacji banku (Płatność → kod QR),
- albo na telefonie przytrzymać palec na obrazku i wybrać „Otwórz w aplikacji bankowej”, ewentualnie zapisać obrazek i wczytać go w banku z galerii.

Kwotę w koronach wpisać w banku. Pieniądze dotrą w całości, bez opłat.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-cz.png" data-nazev="QR-platba-ReCaption.png">Zapłać w aplikacji banku</button></p>

![Płatność QR dla czeskich banków](../obrazky/qr-platba-cz.png)

Bez kodu QR: w aplikacji banku nowy przelew na numer konta:

Numer konta: <span class="kopie"><b>2329017034/3030</b> <button type="button" data-kopie="2329017034/3030" data-ok="Skopiowano">Kopiuj</button></span> · odbiorca: Bohuslav Chlubna · tytuł: ReCaption

<a id="slovensko"></a>
## 🏦 Płatność ze słowackiego banku

Na telefonie: wybrać kwotę – **payme.sk** otworzy płatność w aplikacji banku (konto prowadzone jest w euro):

<div class="platba-tl">
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=2&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">2 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=5&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">5 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=10&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">10 €</a>
</div>

Na innym urządzeniu: zeskanować kod QR w **aplikacji banku** (PAY by square), **nie aparatem**, i wpisać kwotę w euro.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-sk.png" data-nazev="PAY-by-square-ReCaption.png">Zapłać w aplikacji banku</button></p>

![PAY by square dla słowackich banków](../obrazky/qr-platba-sk.png)

IBAN: <span class="kopie"><b>CZ70 3030 0000 0023 2901 7042</b> <button type="button" data-kopie="CZ7030300000002329017042" data-ok="Skopiowano">Kopiuj</button></span> · BIC: **AIRACZPP** · odbiorca: Bohuslav Chlubna · tytuł: ReCaption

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
