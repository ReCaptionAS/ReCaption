---
lang: de
---
# Neuigkeiten

Was sich in ReCaption ändert, Version für Version – dieselbe Liste erscheint in der App neben der Schaltfläche
**Aktualisieren** (nur von der installierten bis zur angebotenen Version).

<div id="novinky-seznam">Wird geladen…</div>

<script>
(function () {
  var cil = document.getElementById('novinky-seznam');
  fetch('../novinky.json', { cache: 'no-cache' }).then(function (r) { return r.json(); }).then(function (data) {
    var z = (data.zaznamy || []).slice().sort(function (a, b) { return b.vc - a.vc; });
    if (!z.length) { cil.textContent = 'Hier gibt es noch nichts.'; return; }
    var html = '';
    for (var i = 0; i < z.length; i++) {
      var body = (z[i].de || z[i].en || z[i].cs || []);
      html += '<h3>' + z[i].verze + '</h3><ul>';
      for (var j = 0; j < body.length; j++) html += '<li>' + body[j].replace(/&/g, '&amp;').replace(/</g, '&lt;') + '</li>';
      html += '</ul>';
    }
    cil.innerHTML = html;
  }).catch(function () { cil.textContent = 'Die Liste konnte nicht geladen werden.'; });
})();
</script>

---
*[Česká verze →](../novinky.html)*
