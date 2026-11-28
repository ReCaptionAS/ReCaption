/*
 * ReCaption pro TV LG – služba na pozadí (od aplikace v TV 1.6.10).
 *
 * Aplikace v TV hledá ReCaption v telefonu sama (zkouší adresy své sítě, viz app.js). Když je telefon v jiném
 * rozsahu adres, nenajde ho. Telefon proto, dokud k němu žádná TV není připojená, posílá každých pár sekund
 * zprávu UDP „RECAPTION1 TELEFON <port>“ na port 8788 (core/TvHint.kt). Tahle služba ji přijme a aplikaci v TV
 * (odběr „poslouchej“) pošle adresu odesílatele: {"adresa":"ws://<adresa odesílatele>:<port>"}. Aplikace se
 * pak připojí obvyklým spojením – titulky touhle službou nechodí.
 *
 * Adresa se bere jen z odesílatele zprávy (nejde podvrhnout jinou) a jen z domácí sítě. Služba běží, jen dokud
 * má aplikace odběr otevřený (zavřená aplikace = služba zavře port a skončí).
 *
 * Schválně postaru (ES5, bez Buffer.from) – starší TV mají starý Node.
 */
'use strict';
var Service = require('webos-service');
var dgram = require('dgram');

var PORT = 8788;
var PREFIX = 'RECAPTION1 TELEFON ';
var service = new Service('cz.recaption.tv.sluzba');
var odberatele = {};
var soket = null;
var posledni = '';
var posledniCas = 0;

function bajty(text) {
  try { return Buffer.from(text, 'ascii'); } catch (e) { return new Buffer(text, 'ascii'); }
}

function oznam(zprava) {
  var k;
  for (k in odberatele) {
    if (Object.prototype.hasOwnProperty.call(odberatele, k)) {
      try { odberatele[k].respond(zprava); } catch (e) { /* odběr mezitím skončil */ }
    }
  }
}

// Stejné pravidlo jako core/PhoneLogin.isHomeAddress: 10.x, 172.16–31.x, 192.168.x
function domaci(ip) {
  var m = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(String(ip || ''));
  if (!m) { return false; }
  var a = Number(m[1]), b = Number(m[2]);
  return a === 10 || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168);
}

// Stejné pravidlo jako core/TvHint.parse
function port(text) {
  if (text.length > 40 || text.indexOf(PREFIX) !== 0) { return 0; }
  var p = Number(text.substring(PREFIX.length));
  return p >= 1 && p <= 65535 && text === PREFIX + p ? p : 0;
}

function zastav() {
  if (soket) { try { soket.close(); } catch (e) { /* už zavřený */ } }
  soket = null;
  posledni = '';
  posledniCas = 0;
}

function spust() {
  if (soket) { return; }
  var s = dgram.createSocket('udp4');
  soket = s;
  s.on('error', function (chyba) {
    if (soket !== s) { return; }
    oznam({ returnValue: true, chyba: String((chyba && chyba.code) || chyba) });
    zastav();
  });
  s.on('message', function (data, odkud) {
    var p, adresa, ted;
    if (soket !== s || !data || data.length > 40 || !odkud || !domaci(odkud.address)) { return; }
    p = port(data.toString('ascii'));
    if (!p) { return; }
    adresa = 'ws://' + odkud.address + ':' + p;
    // odpověď telefonu (jen pro jeho záznam), aplikaci stejnou adresu nejvýš jednou za 3 s
    try { s.send(bajty('RECAPTION1 TV'), 0, 13, odkud.port, odkud.address); } catch (e) { /* nevadí */ }
    ted = Date.now();
    if (adresa === posledni && ted - posledniCas < 3000) { return; }
    posledni = adresa;
    posledniCas = ted;
    oznam({ returnValue: true, adresa: adresa });
  });
  s.bind(PORT, function () {
    if (soket !== s) { return; }
    oznam({ returnValue: true, posloucha: true });
  });
}

service.register('poslouchej', function (zprava) {
  if (!zprava.isSubscription) {
    zprava.respond({ returnValue: false, errorText: 'chce subscribe: true' });
    return;
  }
  odberatele[zprava.uniqueToken] = zprava;
  zprava.respond({ returnValue: true, posloucha: !!soket });
  spust();
}, function (zprava) {
  var k, zbyva = false;
  delete odberatele[zprava.uniqueToken];
  for (k in odberatele) { if (Object.prototype.hasOwnProperty.call(odberatele, k)) { zbyva = true; } }
  if (!zbyva) { zastav(); }
});
