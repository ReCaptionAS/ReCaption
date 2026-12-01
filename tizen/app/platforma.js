/*
 * ReCaption v televizi – část jen pro televize Samsung (Tizen).
 *
 * app.js, style.css a index.html jsou stejné jako v aplikaci pro televize LG (webos/obchod/app);
 * sestavení APK hlídá, že se nerozešly. Tady je jen to, co se na Samsungu dělá jinak: údaje
 * o televizi a síti ze systému (tizen.systeminfo), obraz ze vstupu HDMI pod průhlednou stránkou
 * (tizen.tvwindow), tlačítko Zpět, ukončení, parametry spuštění a vypnutí spořiče obrazovky.
 * app.js volá jen členy window.ReCaptionTv – stejné jako na LG (bez „obchod“).
 *
 * VERZE musí být stejná jako version v config.xml (hlídá sestavení APK). Televize ji posílá
 * do Androidu ve zprávě „pripojeno“.
 *
 * Psáno postaru (ES5): starší televize mají prohlížeč Chromium 38. Žádné volání systému
 * nesmí vyhodit výjimku ven – při chybě nastoupí náhradní chování.
 */
(function () {
  'use strict';

  var VERZE = '1.6.19';

  var OBRAZOVKA = ['0px', '0px', '1920px', '1080px'];
  var ADRESA_IPV4 = /^\d+\.\d+\.\d+\.\d+$/;

  function tizenApi() { return window.tizen; }

  // Dotaz na vlastnost systému. hotovo(hodnota nebo null) se zavolá vždy přesně jednou,
  // nejpozději po 5 s.
  function vlastnost(nazev, hotovo) {
    var vyrizeno = false;
    function konec(hodnota) {
      if (vyrizeno) { return; }
      vyrizeno = true;
      hotovo(hodnota);
    }
    var t = tizenApi();
    if (!t || !t.systeminfo) {
      konec(null);
      return;
    }
    try {
      t.systeminfo.getPropertyValue(nazev,
        function (v) { konec(v); },
        function () { konec(null); });
    } catch (e) {
      konec(null);
      return;
    }
    setTimeout(function () { konec(null); }, 5000);
  }

  function platnaAdresa(v) {
    var ip = v && v.ipAddress;
    if (!ip) { return ''; }
    var text = String(ip);
    if (!ADRESA_IPV4.test(text) || text === '0.0.0.0') { return ''; }
    return ip;
  }

  // Maska sítě (od 1.6.10) ze Samsung Product API – systeminfo ji nedává; bez webapis prázdná (hledá se jen vlastní /24).
  function maskaSite() {
    try {
      var w = window.webapis;
      var m = w && w.network && w.network.getSubnetMask ? String(w.network.getSubnetMask() || '') : '';
      return ADRESA_IPV4.test(m) ? m : '';
    } catch (e) { return ''; }
  }

  function najdiVstup(seznam, cislo) {
    if (!seznam) { return null; }
    for (var i = 0; i < seznam.length; i++) {
      var z = seznam[i];
      if (z && z.type === 'HDMI' && Number(z.number) === cislo) { return z; }
    }
    return null;
  }

  // Spořič obrazovky: Samsung Product API (webapis) a zvlášť Tizen power. Každá cesta sama za sebe.
  function neusinat() {
    var w = window.webapis;
    try {
      var ac = w && w.appcommon;
      if (ac && ac.setScreenSaver) {
        var vypnuto = ac.AppCommonScreenSaverState ? ac.AppCommonScreenSaverState.SCREEN_SAVER_OFF : 0;
        ac.setScreenSaver(vypnuto, function () {}, function () {});
      }
    } catch (e) { /* bez webapis řídí spořič televize */ }
    try {
      var t = tizenApi();
      if (t && t.power) { t.power.request('SCREEN', 'SCREEN_NORMAL'); }
    } catch (e) { /* bez oprávnění */ }
  }

  // Knihovna webapis není v televizi načtená sama; cestu $WEBAPIS rozloží televize.
  (function nactiWebapis() {
    if (!tizenApi() || window.webapis) {
      neusinat();
      return;
    }
    try {
      var s = document.createElement('script');
      s.setAttribute('src', '$WEBAPIS/webapis/webapis.js');
      s.onload = neusinat;
      s.onerror = neusinat;
      var kam = document.head || document.body || document.documentElement;
      kam.appendChild(s);
    } catch (e) { /* bez knihovny zůstane jen tizen.power */ }
    neusinat();
  })();

  // Každý požadavek na obraz (ukázat i schovat) dostane nové číslo; odpovědi ke staršímu se zahodí.
  var poradi = 0;

  function ukazVstup(cislo, obal, chyba) {
    var moje = ++poradi;
    var nahlaseno = false;
    function selhalo() {
      if (nahlaseno || moje !== poradi) { return; }
      nahlaseno = true;
      chyba();
    }
    var t = tizenApi();
    if (!t || !t.tvwindow) {
      selhalo();
      return;
    }
    vlastnost('VIDEOSOURCE', function (info) {
      if (moje !== poradi) { return; }
      var zdroj = info ? (najdiVstup(info.connected, cislo) || najdiVstup(info.supported, cislo)) : null;
      if (!zdroj) {
        selhalo();
        return;
      }
      try {
        t.tvwindow.setSource(zdroj, function () {
          if (moje !== poradi) { return; }
          try {
            t.tvwindow.show(function () {}, selhalo, OBRAZOVKA, 'MAIN', 'BEHIND');
          } catch (e) {
            selhalo();
          }
        }, selhalo, 'MAIN');
      } catch (e) {
        selhalo();
      }
    });
  }

  function skryjVstup() {
    poradi++;
    var t = tizenApi();
    if (!t || !t.tvwindow) { return; }
    try {
      t.tvwindow.hide(function () {}, function () {}, 'MAIN');
    } catch (e) { /* nic */ }
  }

  window.ReCaptionTv = {
    platforma: 'tizen',
    verze: VERZE,

    // hotovo(model, system) – jen když televize odpoví a zná model
    zjistiTelevizi: function (hotovo) {
      vlastnost('BUILD', function (b) {
        if (!b || !b.model) { return; }
        var verze = '';
        try {
          verze = window.tizen.systeminfo.getCapability('http://tizen.org/feature/platform.version');
        } catch (e) {
          verze = '';
        }
        hotovo(String(b.model), 'Tizen ' + (verze || '?') + ' (' + (b.buildVersion || '?') + ')');
      });
    },

    // Jen kvůli stejnému rozhraní jako LG (výchozí video proti spořiči od webOS 4, app.js ho volá jen na LG).
    verzeWebOS: function (hotovo) { hotovo(0, 'tizen'); },

    // hotovo(kód jazyka nabídky televize nebo '')
    jazykTelevize: function (hotovo) {
      vlastnost('LOCALE', function (l) {
        hotovo(l && l.language ? String(l.language) : '');
      });
    },

    // Obraz HDMI přes celou obrazovku pod stránkou; obal se tu nepoužívá. chyba() = vstup nejde otevřít.
    ukazVstup: ukazVstup,

    skryjVstup: skryjVstup,

    // hotovo(adresa IPv4 nebo '', odpovedela) – odpovedela = systém o síti něco řekl
    adresaSite: function (hotovo) {
      vlastnost('ETHERNET_NETWORK', function (kabel) {
        var ip = platnaAdresa(kabel);
        if (ip) {
          hotovo(ip, true, maskaSite());
          return;
        }
        vlastnost('WIFI_NETWORK', function (wifi) {
          hotovo(platnaAdresa(wifi), !!(kabel || wifi), maskaSite());
        });
      });
    },

    // Host PC IP z režimu vývojáře (od 1.6.17, Adam 1. 12. 2026): Tizen pro webové aplikace žádné API nemá, ale TV ji
    // hlásí ve vlastním REST API na portu 8001 (`/api/v2/`, pole device.developerIP – totéž čte pomocník v telefonu,
    // core/SamsungSetup). Jestli aplikace na TV smí na 127.0.0.1:8001, na skutečné TV neověřeno – bez odpovědi do 2 s
    // hotovo(null) a nic se neukáže. hotovo(adresa IPv4 nebo null) se zavolá přesně jednou.
    hostPcIp: function (hotovo) {
      var vyrizeno = false, x = null;
      function konec(ip) {
        if (vyrizeno) { return; }
        vyrizeno = true;
        try { if (x) { x.onreadystatechange = null; } } catch (e) { /* nic */ }
        hotovo(ip);
      }
      try {
        x = new XMLHttpRequest();
        x.open('GET', 'http://127.0.0.1:8001/api/v2/', true);
        x.onreadystatechange = function () {
          var j = null, ip;
          if (x.readyState !== 4) { return; }
          try { j = JSON.parse(x.responseText); } catch (e) { j = null; }
          ip = j && j.device && typeof j.device.developerIP === 'string' ? j.device.developerIP : '';
          konec(ADRESA_IPV4.test(ip) && ip !== '0.0.0.0' && String(j.device.developerMode) === '1' ? ip : null);
        };
        x.send();
      } catch (e) { konec(null); return; }
      setTimeout(function () { try { x.abort(); } catch (e) { /* nic */ } konec(null); }, 2000);
    },

    // Služba na pozadí s adresou telefonu je zatím jen v TV LG (webos/obchod/sluzba); Samsung hledá jen sám.
    telefonZeSite: function () {},

    // 10009 = Return na ovladači Samsung; Esc a Backspace pro zkoušení v počítači
    jeZpet: function (klavesa) { return klavesa === 10009 || klavesa === 27 || klavesa === 8; },

    ukonci: function () {
      try {
        window.tizen.application.getCurrentApplication().exit();
      } catch (e) {
        try { window.close(); } catch (e2) { /* nic dalšího nejde */ }
      }
    },

    // Parametry spuštění (jen pro zkoušky): klíče „titulky“ a „hdmi“ z appControl.
    parametry: function (fn) {
      var p = {};
      try {
        var data = window.tizen.application.getCurrentApplication().getRequestedAppControl().appControl.data || [];
        for (var i = 0; i < data.length; i++) {
          var d = data[i];
          if ((d.key === 'titulky' || d.key === 'hdmi') && d.value && d.value.length) {
            p[d.key] = String(d.value[0]);
          }
        }
      } catch (e) { /* mimo televizi nebo bez parametrů */ }
      fn(p);
    }
  };

  // Při přepnutí na jinou aplikaci obraz schovat; po návratu televize stav spořiče vrací – vypnout znovu.
  document.addEventListener('visibilitychange', function () {
    if (document.hidden) {
      window.ReCaptionTv.skryjVstup();
    } else {
      neusinat();
    }
  });
})();
