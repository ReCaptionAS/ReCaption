# ReCaption

**Nejnovější APK ke stažení:** https://github.com/ReCaptionAS/ReCaption/releases/download/latest/ReCaption.apk  
Číslo verze je vidět v aplikaci v sekci Nápověda.  
**Pomoc krok za krokem (i pro iPhone):** https://recaption.pages.dev (zdroj stránek ve složce `pomoc/`) – první instalace do Android TV, televize LG, PS5, telefon.

Aplikace pro Android TV: sama se po domácí síti připojí k PlayStationu 5 (nebo přes vzdálené hraní k Xboxu), přečte anglické
titulky hry a v reálném čase je ukáže přeložené (čeština, slovenština a mnoho dalších jazyků)
v černém pruhu přes obraz. Hra jde do televize dál kabelem HDMI. Překlad je offline a zdarma.

- `app/src/main/java/cz/recaption/core` – logika bez Androidu (čtení jen titulků, stabilizace, oblasti, slovník, paměť překladů, texty), pokrytá testy
- `app/src/main/java/cz/recaption` – Android část (spojení s PlayStationem, dekódování videa, ML Kit OCR, offline překlad, překryv, obrazovky)
- `app/src/main/java/com/metallic/chiaki/lib`, `app/src/main/cpp`, `third_party/chiaki-ng` – spojení s PlayStationem (knihovna chiaki-ng, AGPL-3.0; naše úpravy jsou popsané v hlavičkách souborů)
- unit testy (včetně simulace hraní) jsou v soukromém repu vývojáře; ke složení aplikace nejsou potřeba
- `.github/workflows/build.yml`, `ci/emulator-test.sh` – sestavení APK a automatická zkouška v emulátoru Android TV (Android 9, 11, 13, 14); zkouška je jen pro informaci, vydání na ni nečeká
- `webos` – ReCaption pro televize LG (`webos/obchod/app`): televize ukazuje hru s pruhem, titulky jí posílá ReCaption na Androidu
- `tizen` – totéž pro televize Samsung (`tizen/app`, společný kód s LG, nepodepsaný balíček .wgt v APK)
- `pc` – zkušební ReCaption pro počítač s Windows a Mac
- `ios` – zkušební ReCaption pro iPhone (čtečka pro TV LG / Samsung)

Návod pro hráče: https://recaption.pages.dev

## Sestavení

- Android: `./gradlew assembleTelefonRelease assembleBoxRelease` (Java 17, Android SDK a NDK, submodul `third_party/chiaki-ng`:
  `git submodule update --init`); stejně sestavuje `.github/workflows/build.yml`. Aplikace pro TV LG/Samsung se při tom
  zabalí do APK (úlohy `lgBalicek`, `samsungBalicek`).
- PC/Mac: `./gradlew -p pc installDist` (`.github/workflows/pc.yml`, `mac.yml`), iPhone: `ios/project.yml` (XcodeGen, `ios.yml`, `codemagic.yaml`).
- Vydaná verze odpovídá značce `v<verze>` v tomto repozitáři.

## Licence a poděkování

- Aplikace je pod AGPL-3.0 (kvůli knihovně chiaki-ng), zdrojový kód zůstává veřejný. Přehled použitých projektů
  a jejich licencí je v souboru `NOTICE` a na stránce https://recaption.pages.dev/licence.html.
- Některé části vycházejí z nápadů a postupů jiných open-source projektů, mimo jiné PlayCaption, Overlingo, GlossaSub, GamesSub Caption, Translumo. Děkujeme jejich autorům.
- Spojení SSH/SFTP s televizí: knihovna JSch (https://github.com/mwiede/jsch, licence BSD).
- Xbox – přihlášení účtem Microsoft a spojení přes vzdálené hraní: postup protokolu odpovídá projektům **xbox-xcloud-player** (https://github.com/unknownskl/xbox-xcloud-player,
  unknownskl, MIT) a **XStreaming** (https://github.com/Geocld/XStreaming, Geocld, AGPL-3.0); kód je vlastní.
- Přenos obrazu z Xboxu: **WebRTC** (https://webrtc.org/), Android sestavení stream-webrtc-android
  (https://github.com/GetStream/webrtc-android, BSD/Apache 2.0).

Aplikace není produktem společnosti Sony Interactive Entertainment. „PlayStation“ a „PS5“ jsou jejich ochranné známky.
Aplikace není ani produktem společnosti Microsoft. „Xbox“ je ochranná známka společnosti Microsoft.
