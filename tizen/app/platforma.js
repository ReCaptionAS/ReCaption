/*
 * ReCaption pro TV Samsung (Tizen) – část aplikace, která je jen pro Samsung.
 * Společný app.js (stejný jako v TV LG) volá jen window.ReCaptionTv.
 * Starý zápis JavaScriptu (ES5) – prohlížeč v TV je starý.
 */
(function () {
  'use strict';

  var VERZE = '1.6.10';
  var LIMIT_MS = 5000;
  var pozadavek = 0;

  function vlastnost(nazev, hotovo) {
    var konec = false;
    function jednou(v) {
      if (konec) return;
      konec = true;
      hotovo(v);
    }
    var t = window.tizen;
    if (!t || !t.systeminfo) { jednou(null); return; }
    setTimeout(function () { jednou(null); }, LIMIT_MS);
    try {
      t.systeminfo.getPropertyValue(nazev,
        function (v) { jednou(v); },
        function () { jednou(null); });
    } catch (e) {
      jednou(null);
    }
  }

  function platnaAdresa(v) {
    var ip = v && v.ipAddress;
    if (typeof ip !== 'string') return '';
    if (!/^\d+\.\d+\.\d+\.\d+$/.test(ip)) return '';
    if (ip === '0.0.0.0') return '';
    return ip;
  }

  function najdiVstup(seznam, cislo) {
    if (!seznam) return null;
    for (var i = 0; i < seznam.length; i++) {
      var z = seznam[i];
      if (z && z.type === 'HDMI' && Number(z.number) === Number(cislo)) return z;
    }
    return null;
  }

  function neusinat() {
    try {
      var ac = window.webapis && window.webapis.appcommon;
      if (ac && ac.setScreenSaver) {
        var stav = ac.AppCommonScreenSaverState ? ac.AppCommonScreenSaverState.SCREEN_SAVER_OFF : 0;
        ac.setScreenSaver(stav, function () {}, function () {});
      }
    } catch (e) { /* bez Samsung API */ }
    try {
      if (window.tizen && window.tizen.power) {
        window.tizen.power.request('SCREEN', 'SCREEN_NORMAL');
      }
    } catch (e2) { /* bez oprávnění */ }
  }

  function nactiWebapis() {
    if (!window.tizen || window.webapis) { neusinat(); return; }
    try {
      var s = document.createElement('script');
      s.setAttribute('src', '$WEBAPIS/webapis/webapis.js');
      s.onload = neusinat;
      s.onerror = neusinat;
      var kam = document.head || document.body || document.documentElement;
      kam.appendChild(s);
    } catch (e) { /* bez dokumentu */ }
    neusinat();
  }

  nactiWebapis();

  function zjistiTelevizi(hotovo) {
    vlastnost('BUILD', function (b) {
      if (!b || !b.model) return;
      var verze = '';
      try {
        verze = window.tizen.systeminfo.getCapability('http://tizen.org/feature/platform.version');
      } catch (e) { verze = ''; }
      hotovo(String(b.model), 'Tizen ' + (verze || '?') + ' (' + (b.buildVersion || '?') + ')');
    });
  }

  function jazykTelevize(hotovo) {
    vlastnost('LOCALE', function (l) {
      hotovo(l && l.language ? String(l.language) : '');
    });
  }

  function ukazVstup(cislo, obal, chyba) {
    var moje = ++pozadavek;
    var ohlaseno = false;
    function selhalo() {
      if (moje !== pozadavek || ohlaseno) return;
      ohlaseno = true;
      chyba();
    }
    var t = window.tizen;
    if (!t || !t.tvwindow) { selhalo(); return; }
    vlastnost('VIDEOSOURCE', function (info) {
      if (moje !== pozadavek) return;
      var zdroj = info ? (najdiVstup(info.connected, cislo) || najdiVstup(info.supported, cislo)) : null;
      if (!zdroj) { selhalo(); return; }
      try {
        window.tizen.tvwindow.setSource(zdroj, function () {
          if (moje !== pozadavek) return;
          try {
            window.tizen.tvwindow.show(function () {}, selhalo,
              ['0px', '0px', '1920px', '1080px'], 'MAIN', 'BEHIND');
          } catch (e2) {
            selhalo();
          }
        }, selhalo, 'MAIN');
      } catch (e) {
        selhalo();
      }
    });
  }

  function skryjVstup() {
    pozadavek++;
    try {
      if (window.tizen && window.tizen.tvwindow) {
        window.tizen.tvwindow.hide(function () {}, function () {}, 'MAIN');
      }
    } catch (e) { /* nic */ }
  }

  function adresaSite(hotovo) {
    vlastnost('ETHERNET_NETWORK', function (eth) {
      var ip = platnaAdresa(eth);
      if (ip) { hotovo(ip, true); return; }
      vlastnost('WIFI_NETWORK', function (wifi) {
        hotovo(platnaAdresa(wifi), !!(eth || wifi));
      });
    });
  }

  function jeZpet(k) {
    return k === 10009 || k === 27 || k === 8;
  }

  function ukonci() {
    try {
      window.tizen.application.getCurrentApplication().exit();
    } catch (e) {
      try { window.close(); } catch (e2) { /* nic */ }
    }
  }

  function parametry(fn) {
    var p = {};
    try {
      var ac = window.tizen.application.getCurrentApplication().getRequestedAppControl().appControl;
      var data = ac.data || [];
      for (var i = 0; i < data.length; i++) {
        var d = data[i];
        if ((d.key === 'titulky' || d.key === 'hdmi') && d.value && d.value.length) {
          p[d.key] = String(d.value[0]);
        }
      }
    } catch (e) { /* mimo TV */ }
    fn(p);
  }

  window.ReCaptionTv = {
    platforma: 'tizen',
    verze: VERZE,
    zjistiTelevizi: zjistiTelevizi,
    jazykTelevize: jazykTelevize,
    ukazVstup: ukazVstup,
    skryjVstup: skryjVstup,
    adresaSite: adresaSite,
    // Služba na pozadí, která přijme adresu telefonu, je jen v TV LG – na Samsungu se nic neděje.
    telefonZeSite: function () {},
    jeZpet: jeZpet,
    ukonci: ukonci,
    parametry: parametry
  };

  document.addEventListener('visibilitychange', function () {
    if (document.hidden) {
      window.ReCaptionTv.skryjVstup();
    } else {
      neusinat();
    }
  });
})();
