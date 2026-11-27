// Jazyk webu (od 27. 11. 2026 jedenáct jazyků jako aplikace – core/Lang.kt uiLangs). Společné pro index.html, pruvodce.html
// a návody (_layouts/default.html); načítá se synchronně v <head>, starý zápis JavaScriptu (ES5).
// Volba: ?lang=xx > uložená volba (localStorage recaption_lang) > jazyk prohlížeče (první známý) > angličtina.
// Úvodní stránka a průvodce jsou ve všech jazycích; návody (*.md) jen v jazycích NAVODY (čeština v kořeni, ostatní ve složce
// <kód>/) – jiné jazyky dostanou anglické návody (en/).
// Výběr jazyka (přání majitele): rozbalovací okno v liště s vlajkami (vlastní SVG v obrazky/vlajky/ – emoji vlajky Windows
// nevykreslí) a jménem jazyka v něm samém, nahoře pole „Hledat jazyk“ (hledá i český a anglický název). Vlajka není jazyk:
// angličtina = GB, hindština = Indie, španělština = Španělsko.
(function () {
  var K = 'recaption_lang';
  // kód, zkratka v liště, vlastní jméno, česky, anglicky, vlajka (soubor obrazky/vlajky/<vlajka>.svg)
  var JAZYKY = [
    ['cs', 'CZ', 'Čeština', 'čeština', 'Czech', 'cz'],
    ['sk', 'SK', 'Slovenčina', 'slovenština', 'Slovak', 'sk'],
    ['en', 'EN', 'English', 'angličtina', 'English', 'gb'],
    ['pl', 'PL', 'Polski', 'polština', 'Polish', 'pl'],
    ['de', 'DE', 'Deutsch', 'němčina', 'German', 'de'],
    ['hu', 'HU', 'Magyar', 'maďarština', 'Hungarian', 'hu'],
    ['uk', 'UA', 'Українська', 'ukrajinština', 'Ukrainian', 'ua'],
    ['es', 'ES', 'Español', 'španělština', 'Spanish', 'es'],
    ['fr', 'FR', 'Français', 'francouzština', 'French', 'fr'],
    ['it', 'IT', 'Italiano', 'italština', 'Italian', 'it'],
    ['hi', 'HI', 'हिन्दी', 'hindština', 'Hindi', 'in']
  ];
  var NAVODY = ['cs', 'en', 'sk', 'pl', 'de'];
  var HLEDAT = { cs: 'Hledat jazyk', sk: 'Hľadať jazyk', en: 'Search language', pl: 'Szukaj języka', de: 'Sprache suchen',
    hu: 'Nyelv keresése', uk: 'Пошук мови', es: 'Buscar idioma', fr: 'Rechercher une langue', it: 'Cerca lingua', hi: 'भाषा खोजें' };
  var NIC = { cs: 'Nic nenalezeno', sk: 'Nič sa nenašlo', en: 'Nothing found', pl: 'Nic nie znaleziono', de: 'Nichts gefunden',
    hu: 'Nincs találat', uk: 'Нічого не знайдено', es: 'Sin resultados', fr: 'Aucun résultat', it: 'Nessun risultato', hi: 'कुछ नहीं मिला' };
  var KODY = [];
  for (var i = 0; i < JAZYKY.length; i++) KODY.push(JAZYKY[i][0]);
  // složka webu (kde leží jazyk.js) – vlajky se berou odtud, ať funguje z kořene i z en/, sk/…
  var cs0 = typeof document !== 'undefined' && document.currentScript;
  var KOREN = cs0 && cs0.src ? cs0.src.replace(/[^\/]*$/, '') : '';
  function znam(l) { return KODY.indexOf(l) >= 0; }
  function jazyk(l) { for (var i = 0; i < JAZYKY.length; i++) if (JAZYKY[i][0] === l) return JAZYKY[i]; return JAZYKY[2]; }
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
  function vlajka(l) { return '<img class="jz-vl" src="' + KOREN + 'obrazky/vlajky/' + jazyk(l)[5] + '.svg" alt="" width="21" height="14">'; }
  // hledání bez diakritiky a velikosti písmen
  function bez(s) {
    s = String(s).toLowerCase();
    return s.normalize ? s.normalize('NFD').replace(/[̀-ͯ]/g, '') : s;
  }
  var CSS = '.jazyk.jz{position:relative;display:inline-block;padding:0!important;border:0!important}' +
    '.jz-tl{display:inline-flex;align-items:center;gap:6px;background:none;border:1px solid var(--cara,#2a3142);border-radius:8px;padding:4px 8px;color:var(--slaby,#9aa3b5);font-weight:600;font-size:14px;line-height:1.2;font-family:inherit;cursor:pointer;white-space:nowrap}' +
    '.jz-tl:hover,.jz-tl[aria-expanded=true]{color:var(--text,#eef1f6);border-color:var(--zluta,#f2c14e)}' +
    '.jz-vl{width:21px;height:14px;border-radius:2px;border:0!important;display:block;box-shadow:0 0 0 1px rgba(255,255,255,.15);flex:none}' +
    '.jz-okno{position:absolute;right:0;top:calc(100% + 8px);width:250px;max-width:calc(100vw - 24px);background:var(--karta,#1a1f2b);border:1px solid var(--cara,#2a3142);border-radius:12px;box-shadow:0 14px 40px rgba(0,0,0,.55);padding:8px;z-index:50}' +
    '.jz-okno[hidden]{display:none}' +
    '@media (max-width:600px){.jz-okno{position:fixed;left:12px;right:12px;top:64px;width:auto;max-width:none}}' +
    '.jz-hl{width:100%;box-sizing:border-box;background:var(--bg,#0d0f14);color:var(--text,#eef1f6);border:1px solid var(--cara,#2a3142);border-radius:8px;padding:8px 10px;font-size:15px;font-family:inherit;outline:none;margin-bottom:6px}' +
    '.jz-hl:focus{border-color:var(--zluta,#f2c14e)}' +
    '.jz-sez{list-style:none;margin:0;padding:0;max-height:320px;overflow:auto}' +
    '.jz-sez li{display:flex;align-items:center;gap:10px;padding:7px 8px;border-radius:8px;cursor:pointer;color:var(--text,#eef1f6);font-size:15px;margin:0}' +
    '.jz-sez li small{margin-left:auto;color:var(--slaby,#9aa3b5);font-size:12px}' +
    '.jz-sez li.akt,.jz-sez li:hover{background:#262d3d}' +
    '.jz-sez li[aria-selected=true]{color:var(--zluta,#f2c14e)}' +
    '.jz-sez li[hidden],.jz-nic[hidden]{display:none!important}' +
    '.jz-nic{color:var(--slaby,#9aa3b5);font-size:14px;padding:6px 8px}';
  function styl() {
    if (document.getElementById('jz-styl')) return;
    var s = document.createElement('style'); s.id = 'jz-styl'; s.textContent = CSS;
    (document.head || document.documentElement).appendChild(s);
  }
  // Výběr jazyka do prvku el (<span class="jazyk">): tlačítko s vlajkou a zkratkou, rozbalovací okno s hledáním.
  // Klávesnice: Enter / mezerník / šipka dolů otevře, psaní filtruje, šipky vybírají, Enter potvrdí, Esc zavře.
  function prepinac(el, j, zmena) {
    if (!el) return;
    var h = '<button type="button" class="jz-tl" aria-haspopup="listbox" aria-expanded="false" aria-label="Language / ' + jazyk(j)[2] + '">' +
      vlajka(j) + '<span class="jz-kod">' + jazyk(j)[1] + '</span> ▾</button>' +
      '<div class="jz-okno" hidden><input class="jz-hl" type="search" autocomplete="off" placeholder="' + (HLEDAT[j] || HLEDAT.en) + '" aria-label="' + (HLEDAT[j] || HLEDAT.en) + '">' +
      '<ul class="jz-sez" role="listbox">';
    for (var i = 0; i < JAZYKY.length; i++) {
      var x = JAZYKY[i];
      h += '<li role="option" data-l="' + x[0] + '" lang="' + x[0] + '" aria-selected="' + (x[0] === j) + '" data-h="' + bez(x[2] + ' ' + x[3] + ' ' + x[4] + ' ' + x[0] + ' ' + x[1]) + '">' +
        vlajka(x[0]) + '<span>' + x[2] + '</span><small>' + x[1] + '</small></li>';
    }
    el.innerHTML = h + '</ul><div class="jz-nic" hidden>' + (NIC[j] || NIC.en) + '</div></div>';
    el.className += ' jz';
    if (!el.querySelector) return;
    styl();
    var tl = el.querySelector('.jz-tl'), okno = el.querySelector('.jz-okno'), hl = el.querySelector('.jz-hl'),
      nic = el.querySelector('.jz-nic'), li = el.querySelectorAll('.jz-sez li'), akt = -1;
    function viditelne() { var v = []; for (var i = 0; i < li.length; i++) if (!li[i].hidden) v.push(li[i]); return v; }
    function oznac(n) {
      var v = viditelne();
      for (var i = 0; i < li.length; i++) li[i].className = '';
      if (!v.length) { akt = -1; return; }
      akt = (n + v.length) % v.length;
      v[akt].className = 'akt';
      if (v[akt].scrollIntoView) v[akt].scrollIntoView({ block: 'nearest' });
    }
    function filtr() {
      var q = bez(hl.value).replace(/^\s+|\s+$/g, ''), n = 0;
      for (var i = 0; i < li.length; i++) { li[i].hidden = q !== '' && li[i].getAttribute('data-h').indexOf(q) < 0; if (!li[i].hidden) n++; }
      nic.hidden = n > 0;
      oznac(0);
    }
    function otevri() {
      okno.hidden = false; tl.setAttribute('aria-expanded', 'true'); hl.value = ''; filtr();
      for (var i = 0; i < li.length; i++) if (li[i].getAttribute('data-l') === j) oznac(i);
      hl.focus();
    }
    function zavri(fokus) { okno.hidden = true; tl.setAttribute('aria-expanded', 'false'); if (fokus) tl.focus(); }
    function vyber(l) {
      zavri(true);
      if (l === j) return;
      j = l; uloz(l);
      tl.innerHTML = vlajka(l) + '<span class="jz-kod">' + jazyk(l)[1] + '</span> ▾';
      for (var i = 0; i < li.length; i++) li[i].setAttribute('aria-selected', String(li[i].getAttribute('data-l') === l));
      zmena(l);
    }
    tl.onclick = function () { if (okno.hidden) otevri(); else zavri(true); };
    tl.onkeydown = function (e) { if (e.key === 'ArrowDown' && okno.hidden) { e.preventDefault(); otevri(); } };
    hl.oninput = filtr;
    okno.onkeydown = function (e) {
      if (e.key === 'ArrowDown') { e.preventDefault(); oznac(akt + 1); }
      else if (e.key === 'ArrowUp') { e.preventDefault(); oznac(akt - 1); }
      else if (e.key === 'Enter') { e.preventDefault(); var v = viditelne(); if (v[akt]) vyber(v[akt].getAttribute('data-l')); }
      else if (e.key === 'Escape') { e.preventDefault(); zavri(true); }
      else if (e.key === 'Tab') zavri(false);
    };
    for (var k = 0; k < li.length; k++) li[k].onclick = function () { vyber(this.getAttribute('data-l')); };
    document.addEventListener('click', function (e) { if (!okno.hidden && !el.contains(e.target)) zavri(false); });
  }
  window.RecaptionJazyk = { JAZYKY: JAZYKY, NAVODY: NAVODY, KODY: KODY, zjisti: zjisti, zParametru: zParametru, slozka: slozka, uloz: uloz, bezLang: bezLang, prepinac: prepinac };
})();
