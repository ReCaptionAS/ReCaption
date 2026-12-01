/*
 * ReCaption v televizi – část jen pro televize LG (webOS).
 *
 * Všechno ostatní (app.js, style.css, index.html) je stejné i v aplikaci pro televize Samsung
 * (tizen/app); sestavení APK hlídá, že se soubory nerozešly (úloha samsungBalicek). Tady je jen
 * to, co se na LG dělá jinak: dotazy na systém televize, obraz ze vstupu HDMI, adresa v síti,
 * tlačítko Zpět, ukončení a parametry spuštění. app.js volá jen funkce z window.ReCaptionTv.
 *
 * Verze musí být stejná jako v appinfo.json (hlídá sestavení). Televize ji posílá do Androidu
 * ve zprávě „pripojeno“, aby průvodce poznal, co v televizi běží.
 *
 * Schválně psáno postaru (ES5), protože televize z let 2016–2017 mají prohlížeč Chromium 38.
 */
(function () {
  'use strict';

  // Zavolá službu televize. Odpověď (nebo chybu) vrátí vždy přesně jednou.
  function sluzba(adresa, parametry, hotovo, limit) {
    var Most = window.WebOSServiceBridge || window.PalmServiceBridge;
    var vyrizeno = false;
    function konec(odpoved) {
      if (vyrizeno) { return; }
      vyrizeno = true;
      hotovo(odpoved);
    }
    if (!Most) {
      konec({ returnValue: false, errorText: 'mimo televizi' });
      return;
    }
    try {
      var most = new Most();
      most.onservicecallback = function (zprava) {
        var o;
        try { o = JSON.parse(zprava); } catch (e) { o = { returnValue: false, errorText: String(zprava) }; }
        konec(o);
      };
      most.call(adresa, JSON.stringify(parametry));
    } catch (e) {
      konec({ returnValue: false, errorText: String(e && e.message || e) });
    }
    setTimeout(function () { konec({ returnValue: false, errorText: 'bez odpovědi' }); }, limit || 5000);
  }

  // Spořič obrazovky (od 1.5.44, přání majitele – testerovi LG pouštěla spořič přes hru, protože se ovladačem nic
  // nedělá): televize se před spuštěním spořiče zeptá aplikací, které se přihlásily, a ReCaption odpoví „ne“.
  // Odběr musí žít celou dobu běhu aplikace, proto vlastní most (odkaz na něm, ať ho nesmaže úklid paměti).
  (function neusinat() {
    var Most = window.WebOSServiceBridge || window.PalmServiceBridge;
    if (!Most) { return; }
    try {
      var most = new Most();
      window.ReCaptionSporic = most;
      most.onservicecallback = function (zprava) {
        var o;
        try { o = JSON.parse(zprava); } catch (e) { return; }
        // první odpověď = přijetí / odmítnutí odběru; app.js ji zapíše do záznamu TV (SPORIC|stale|televize: …)
        if (o && o.returnValue !== undefined && !window.ReCaptionSporicOdpoved) {
          window.ReCaptionSporicOdpoved = { returnValue: !!o.returnValue, errorCode: o.errorCode, errorText: o.errorText };
        }
        if (o && o.timestamp !== undefined) {
          sluzba('luna://com.webos.service.tvpower/power/responseScreenSaverRequest',
            { clientName: 'ReCaption', ack: false, timestamp: o.timestamp }, function () {});
        }
      };
      most.call('luna://com.webos.service.tvpower/power/registerScreenSaverRequest',
        JSON.stringify({ subscribe: true, clientName: 'ReCaption' }));
    } catch (e) { /* starší televize službu nemá – spořič pak řídí televize sama */ }
  })();

  function stavSite(hotovo) {
    sluzba('luna://com.palm.connectionmanager/getStatus', {}, function (a) {
      if (a && a.returnValue) { hotovo(a); return; }
      sluzba('luna://com.palm.connectionmanager/getstatus', {}, hotovo);
    });
  }

  window.ReCaptionTv = {
    platforma: 'webos',
    verze: '1.6.19',
    // Zvláštní balíček pro obchod LG (úloha :app:lgObchod) tu má true: bez čtverečku Podpořit.
    // V repu a v běžných vydáních (APK, tv.yml, nahrání z telefonu) vždy false. Neměnit ručně.
    obchod: false,

    // hotovo(model, system) – jen když televize odpoví
    zjistiTelevizi: function (hotovo) {
      sluzba('luna://com.webos.service.tv.systemproperty/getSystemInfo',
        { keys: ['modelName', 'firmwareVersion', 'sdkVersion'] },
        function (o) {
          if (o && o.modelName) {
            hotovo(o.modelName, 'webOS ' + (o.sdkVersion || '?') + ' (' + (o.firmwareVersion || '?') + ')');
          }
        });
    },

    // Hlavní číslo verze webOS (od 1.6.12, kvůli výchozímu videu proti spořiči jen od webOS 4). hotovo(číslo, odkud),
    // 0 = neznámé. 1. sdkVersion ze služby systemproperty („3.5.0“, „4.1.0“, „7.3.1“…), 2. deviceInfo systému
    // (platformVersionMajor), 3. verze prohlížeče: webOS 3.x má Chromium 38, webOS 4 Chromium 53 a novější víc.
    verzeWebOS: function (hotovo) {
      function zAgenta() {
        var m = /Chrome\/([0-9]+)/.exec(navigator.userAgent || '');
        var c = m ? parseInt(m[1], 10) : 0;
        if (c >= 53) { hotovo(4, 'prohlížeč Chrome ' + c); }
        else if (c >= 38) { hotovo(3, 'prohlížeč Chrome ' + c); }
        else { hotovo(0, 'neznámá'); }
      }
      function zeZarizeni() {
        try {
          var s = window.webOSSystem || window.PalmSystem;
          var info = s && s.deviceInfo ? JSON.parse(s.deviceInfo) : null;
          var n = info ? parseInt(info.platformVersionMajor, 10) : 0;
          if (n > 0) { hotovo(n, 'deviceInfo'); return; }
        } catch (e) { /* bez deviceInfo */ }
        zAgenta();
      }
      sluzba('luna://com.webos.service.tv.systemproperty/getSystemInfo', { keys: ['sdkVersion'] }, function (o) {
        var m = o && o.sdkVersion ? /^([0-9]+)/.exec(String(o.sdkVersion)) : null;
        var n = m ? parseInt(m[1], 10) : 0;
        if (n > 0) { hotovo(n, 'sdkVersion ' + o.sdkVersion); } else { zeZarizeni(); }
      });
    },

    // Jazyk nabídky televize je spolehlivější než jazyk prohlížeče. hotovo(kod nebo '')
    jazykTelevize: function (hotovo) {
      sluzba('luna://com.webos.settingsservice/getSystemSettings', { keys: ['localeInfo'] }, function (o) {
        var kod = o && o.settings && o.settings.localeInfo && o.settings.localeInfo.locales && o.settings.localeInfo.locales.UI;
        hotovo(kod || '');
      });
    },

    // Obraz ze vstupu HDMI přímo ve stránce (prvek video). chyba() = vstup nejde otevřít.
    ukazVstup: function (cislo, obal, chyba) {
      var video = document.createElement('video');
      var zdroj = document.createElement('source');
      video.setAttribute('autoplay', 'autoplay');
      zdroj.setAttribute('src', 'ext://hdmi:' + cislo);
      zdroj.setAttribute('type', 'service/webos-external');
      video.addEventListener('error', chyba);
      zdroj.addEventListener('error', chyba);
      video.appendChild(zdroj);
      obal.appendChild(video);
    },

    // Na LG stačí, že app.js vyprázdní obal s videem.
    skryjVstup: function () {},

    // hotovo(adresa IPv4 nebo '', odpovedela, maska nebo '') – odpovedela = televize odpověděla, jen nemá síť.
    // LG službu píše getStatus, televize z roku 2017 odpovídá na getstatus – zkusí se obojí.
    adresaSite: function (hotovo) {
      stavSite(function (o) {
        // maska (od 1.6.10) ze stejného rozhraní jako adresa – podle ní se hledá i v sousedních rozsazích
        var sit = o && ((o.wired && o.wired.ipAddress && o.wired) || (o.wifi && o.wifi.ipAddress && o.wifi));
        hotovo((sit && sit.ipAddress) || '', !!(o && o.returnValue), (sit && sit.netmask) || '');
      });
    },

    // Služba na pozadí v TV (od 1.6.10, webos/obchod/sluzba): když telefon pošle „tady je telefon“ (core/TvHint.kt),
    // dostane aplikace {adresa: "ws://…"}; dál {posloucha: true} nebo chybu. Odběr drží aplikace po celou dobu běhu.
    telefonZeSite: function (fn) {
      var Most = window.WebOSServiceBridge || window.PalmServiceBridge;
      if (!Most) { return; }
      try {
        var most = new Most();
        window.ReCaptionSluzba = most;   // odkaz drží odběr naživu
        most.onservicecallback = function (zprava) {
          var o;
          try { o = JSON.parse(zprava); } catch (e) { return; }
          fn(o);
        };
        most.call('luna://cz.recaption.tv.sluzba/poslouchej', JSON.stringify({ subscribe: true }));
      } catch (e) { fn({ returnValue: false, errorText: String(e) }); }
    },

    // Zkouška TV (od 1.6.18): služba na pozadí vrátí verzi Node, procesor, paměť a jestli jde otevřít
    // UDP (jen otevřít a zavřít, nic se neposílá). hotovo(odpověď služby) nejpozději do 3 s.
    schopnostiSluzby: function (hotovo) {
      sluzba('luna://cz.recaption.tv.sluzba/schopnosti', {}, hotovo, 3000);
    },

    // Zkouška TV (od 1.6.18): hlášení do schránky službou (Node nemá omezení CORS jako stránka z file://).
    // data = ZIP v base64; hotovo({returnValue, status, telo}) nejpozději do 25 s. Služba pošle jen na adresu schránky.
    odeslatSluzbou: function (adresa, data, hlavicky, hotovo) {
      sluzba('luna://cz.recaption.tv.sluzba/odeslat', { url: adresa, data: data, hlavicky: hlavicky }, hotovo, 25000);
    },

    jeZpet: function (klavesa) { return klavesa === 461 || klavesa === 27 || klavesa === 8; },

    // Úplné ukončení. Samotné platformBack aplikaci jen schová do pozadí, kde by dál hledala
    // čtečku v síti; window.close() ji zavře.
    ukonci: function () {
      try { window.close(); } catch (e) { /* jinak aspoň do pozadí */ }
      if (window.PalmSystem && window.PalmSystem.platformBack) { window.PalmSystem.platformBack(); }
    },

    // Parametry spuštění (jen pro zkoušky). Při startu je má PalmSystem, při spuštění už běžící
    // aplikace je nese událost webOSRelaunch.
    parametry: function (fn) {
      document.addEventListener('webOSRelaunch', function (udalost) { fn(udalost.detail); });
      fn(window.PalmSystem && window.PalmSystem.launchParams);
    }
  };
})();
