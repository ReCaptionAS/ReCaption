---
lang: sk
---
# Novinky

Čo sa v ReCaptione mení, verziu po verzii – rovnaký zoznam vidí hráč v appke vedľa tlačidla
**Aktualizovať** (len od jeho verzie po tú ponúkanú).

<div id="novinky-seznam">Načítavam…</div>

<script>
(function () {
  var jazyk = (document.documentElement.lang || 'cs').indexOf('en') === 0 ? 'en' : 'cs';
  var cil = document.getElementById('novinky-seznam');
  fetch('../novinky.json', { cache: 'no-cache' }).then(function (r) { return r.json(); }).then(function (data) {
    var z = (data.zaznamy || []).slice().sort(function (a, b) { return b.vc - a.vc; });
    if (!z.length) { cil.textContent = 'Zatiaľ tu nič nie je.'; return; }
    var html = '';
    for (var i = 0; i < z.length; i++) {
      var body = (z[i].sk || z[i][jazyk] || z[i].cs || []);
      html += '<h3>' + z[i].verze + '</h3><ul>';
      for (var j = 0; j < body.length; j++) html += '<li>' + body[j].replace(/&/g, '&amp;').replace(/</g, '&lt;') + '</li>';
      html += '</ul>';
    }
    cil.innerHTML = html;
  }).catch(function () { cil.textContent = 'Zoznam sa nepodarilo načítať.'; });
})();
</script>

---
*[Česká verzia →](../novinky.html)*
