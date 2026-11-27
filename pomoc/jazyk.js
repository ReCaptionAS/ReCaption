// Jazyk webu (od 27. 11. 2026 jedenáct jazyků jako aplikace – core/Lang.kt uiLangs). Společné pro index.html, pruvodce.html
// a návody (_layouts/default.html); načítá se synchronně v <head>, starý zápis JavaScriptu (ES5).
// Volba: ?lang=xx > uložená volba (localStorage recaption_lang) > jazyk prohlížeče (první známý) > angličtina.
// Úvodní stránka a průvodce jsou ve všech jazycích; návody (*.md) jen v jazycích NAVODY (čeština v kořeni, ostatní ve složce
// <kód>/) – jiné jazyky dostanou anglické návody (en/).
(function () {
  var K = 'recaption_lang';
  var JAZYKY = [
    ['cs', 'CZ', 'Čeština'], ['sk', 'SK', 'Slovenčina'], ['en', 'EN', 'English'], ['pl', 'PL', 'Polski'], ['de', 'DE', 'Deutsch'],
    ['hu', 'HU', 'Magyar'], ['uk', 'UA', 'Українська'], ['es', 'ES', 'Español'], ['fr', 'FR', 'Français'], ['it', 'IT', 'Italiano'],
    ['hi', 'HI', 'हिन्दी']
  ];
  var NAVODY = ['cs', 'en', 'sk', 'pl', 'de'];
  var KODY = [];
  for (var i = 0; i < JAZYKY.length; i++) KODY.push(JAZYKY[i][0]);
  function znam(l) { return KODY.indexOf(l) >= 0; }
  function zParametru() { var m = /[?&]lang=([a-z]{2})(&|$)/.exec(location.search); return m && znam(m[1]) ? m[1] : null; }
  function zjisti() {
    var p = zParametru();
    if (p) { try { localStorage.setItem(K, p); } catch (e) {} return p; }
    try { var s = localStorage.getItem(K); if (znam(s)) return s; } catch (e) {}
    var n = navigator.languages && navigator.languages.length ? navigator.languages : [navigator.language || ''];
    for (var j = 0; j < n.length; j++) {
      var k = String(n[j] || '').toLowerCase().slice(0, 2);
      if (k === 'ua') k = 'uk';
      if (znam(k)) return k;
    }
    return 'en';
  }
  // složka s návody pro jazyk: čeština '' (kořen), jinak '<kód>/' nebo 'en/'
  function slozka(l) { return l === 'cs' ? '' : (NAVODY.indexOf(l) >= 0 ? l : 'en') + '/'; }
  function uloz(l) { try { localStorage.setItem(K, l); } catch (e) {} }
  // adresa bez ?lang=… (ostatní parametry a kotva zůstanou)
  function bezLang() { return location.pathname + location.search.replace(/[?&]lang=[a-z]{2}(?=&|$)/, '').replace(/^&/, '?') + location.hash; }
  // přepínač: <span class="jazyk"> s viditelným kódem a průhledným <select> přes něj (v telefonu nativní nabídka)
  function prepinac(el, j, zmena) {
    if (!el) return;
    var h = '<span class="jazyk-kod">' + kod(j) + ' ▾</span><select aria-label="Language / Jazyk">';
    for (var i = 0; i < JAZYKY.length; i++) h += '<option value="' + JAZYKY[i][0] + '" lang="' + JAZYKY[i][0] + '"' + (JAZYKY[i][0] === j ? ' selected' : '') + '>' + JAZYKY[i][2] + '</option>';
    el.innerHTML = h + '</select>';
    var s = el.getElementsByTagName('select')[0];
    s.onchange = function () { var l = s.value; uloz(l); el.firstChild.textContent = kod(l) + ' ▾'; zmena(l); };
  }
  function kod(l) { for (var i = 0; i < JAZYKY.length; i++) if (JAZYKY[i][0] === l) return JAZYKY[i][1]; return l.toUpperCase(); }
  window.RecaptionJazyk = { JAZYKY: JAZYKY, NAVODY: NAVODY, KODY: KODY, zjisti: zjisti, zParametru: zParametru, slozka: slozka, uloz: uloz, bezLang: bezLang, prepinac: prepinac };
})();
