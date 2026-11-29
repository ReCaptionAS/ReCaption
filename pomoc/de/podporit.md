---
lang: de
---
# ReCaption unterstützen ☕

ReCaption ist kostenlos. Ein Beitrag ist freiwillig und die App funktioniert ohne ihn genauso –
durch einen Beitrag wird nichts freigeschaltet. Er hilft, die Zeit für die Entwicklung, Tests auf weiteren
Fernsehern und Spielen und den Betrieb dieser Seiten zu bezahlen. Vielen Dank!

<style>
.platba-tl{display:flex;flex-wrap:wrap;gap:10px;margin:10px 0 16px}
.platba-tl a{background:var(--zluta);color:#1a1300;padding:10px 18px;border-radius:10px;font-weight:700;text-decoration:none}
.sdilet button{background:var(--zluta);color:#1a1300;border:0;padding:10px 18px;border-radius:10px;font:inherit;font-weight:700;cursor:pointer}
.kopie{display:inline-flex;align-items:center;gap:8px;flex-wrap:wrap}
.kopie button{background:var(--karta);color:var(--text);border:1px solid var(--cara);border-radius:8px;padding:4px 12px;font:inherit;cursor:pointer}
</style>

<a id="eur"></a>
## 🏦 Andere Banken (EUR, SEPA)

Banküberweisung **in EUR (SEPA)** an IBAN **CZ70 3030 0000 0023 2901 7042**, BIC **AIRACZPP**, Verwendungszweck: ReCaption.
Das Konto wird in Euro geführt. Vielen Dank!

Den QR-Code in der **Banking-App** scannen (GiroCode / EPC-QR, von vielen Banken im Euroraum gelesen), nicht mit der Kamera, und den Betrag in Euro eingeben.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-eur.png" data-nazev="EPC-QR-ReCaption.png">In der Banking-App bezahlen</button></p>

![EPC QR (GiroCode)](../obrazky/qr-platba-eur.png)

<a id="prevod"></a>
## 🏦 Zahlung von einer tschechischen Bank

Die QR-Zahlung öffnet sich direkt in der **Banking-App**, nicht mit der Kamera:

- den Code mit dem QR-Scanner der Banking-App scannen (Zahlung → QR-Code),
- oder auf dem Handy lange auf das Bild drücken und „In Banking-App öffnen“ wählen, bzw. das Bild speichern und in der Bank aus der Galerie laden.

Den Betrag in Kronen in der Bank eingeben. Der volle Betrag kommt an, ohne Gebühr.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-cz.png" data-nazev="QR-platba-ReCaption.png">In der Banking-App bezahlen</button></p>

![QR-Zahlung für tschechische Banken](../obrazky/qr-platba-cz.png)

Ohne QR-Code: in der Banking-App eine neue Zahlung an die Kontonummer:

Kontonummer: <span class="kopie"><b>2329017034/3030</b> <button type="button" data-kopie="2329017034/3030" data-ok="Kopiert">Kopieren</button></span> · Empfänger: Bohuslav Chlubna · Verwendungszweck: ReCaption

<a id="slovensko"></a>
## 🏦 Zahlung von einer slowakischen Bank

Auf dem Handy: Betrag wählen – **payme.sk** öffnet die Zahlung in der Banking-App (das Konto wird in Euro geführt):

<div class="platba-tl">
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=2&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">2 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=5&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">5 €</a>
  <a href="https://payme.sk/?V=1&IBAN=CZ7030300000002329017042&AM=10&CC=EUR&MSG=ReCaption&CN=Bohuslav+Chlubna" target="_blank" rel="noopener">10 €</a>
</div>

Auf einem anderen Gerät: den QR-Code in der **Banking-App** scannen (PAY by square), **nicht mit der Kamera**, und den Betrag in Euro eingeben.

<p class="sdilet" hidden><button type="button" data-sdilet="../obrazky/qr-platba-sk.png" data-nazev="PAY-by-square-ReCaption.png">In der Banking-App bezahlen</button></p>

![PAY by square für slowakische Banken](../obrazky/qr-platba-sk.png)

IBAN: <span class="kopie"><b>CZ70 3030 0000 0023 2901 7042</b> <button type="button" data-kopie="CZ7030300000002329017042" data-ok="Kopiert">Kopieren</button></span> · BIC: **AIRACZPP** · Empfänger: Bohuslav Chlubna · Verwendungszweck: ReCaption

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
