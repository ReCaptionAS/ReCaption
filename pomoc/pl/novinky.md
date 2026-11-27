---
lang: pl
---
# Nowości

Co zmienia się w ReCaption, wersja po wersji – tę samą listę gracz widzi w aplikacji obok przycisku
**Aktualizuj** (tylko od swojej wersji do oferowanej).

<div id="novinky-seznam">Wczytywanie…</div>

<script>
(function () {
  var jazyk = 'en';
  var cil = document.getElementById('novinky-seznam');
  fetch('../novinky.json', { cache: 'no-cache' }).then(function (r) { return r.json(); }).then(function (data) {
    var z = (data.zaznamy || []).slice().sort(function (a, b) { return b.vc - a.vc; });
    if (!z.length) { cil.textContent = 'Na razie nic tu nie ma.'; return; }
    var html = '';
    for (var i = 0; i < z.length; i++) {
      var body = (z[i].pl || z[i][jazyk] || z[i].cs || []);
      html += '<h3>' + z[i].verze + '</h3><ul>';
      for (var j = 0; j < body.length; j++) html += '<li>' + body[j].replace(/&/g, '&amp;').replace(/</g, '&lt;') + '</li>';
      html += '</ul>';
    }
    cil.innerHTML = html;
  }).catch(function () { cil.textContent = 'Nie udało się wczytać listy.'; });
})();
</script>

---
*[Wersja czeska →](../novinky.html)*
