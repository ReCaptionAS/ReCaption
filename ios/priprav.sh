#!/bin/bash
# Příprava pro Xcode na Macu (GitHub i ručně): knihovna pro spojení s PS5 (ios/chiaki → PlChiaki.xcframework),
# společná logika z Androidu (ios/jadro → Jadro.xcframework) a projekt pro Xcode (XcodeGen).
# Potřebuje Xcode, Javu 17 (Kotlin) a brew (protobuf, ninja, xcodegen se doinstalují).
set -euo pipefail
cd "$(dirname "$0")/.."

git submodule update --init --depth 1 third_party/chiaki-ng
git -C third_party/chiaki-ng submodule update --init --depth 1 \
  third-party/nanopb third-party/jerasure third-party/gf-complete third-party/curl

# Knihovna pro PS5 se překládá asi 4 minuty a mění se jen výjimečně: hotová se odkládá do skladu mimo repo
# (~/.recaption-chiaki/<klíč>; GitHub i Codemagic si tu složku berou do mezipaměti) a při stejném klíči se jen
# zkopíruje zpět. Klíč = verze chiaki-ng, všechny soubory ios/chiaki (i neuložené změny) a verze Xcode –
# po jakékoli změně některého z nich se překládá znovu. Vynutit překlad: RECAPTION_CHIAKI_ZNOVU=1.
SKLAD="${RECAPTION_CHIAKI_SKLAD:-$HOME/.recaption-chiaki}"
KLIC=$( { git rev-parse HEAD:third_party/chiaki-ng; git ls-files -s ios/chiaki; git diff HEAD -- ios/chiaki
          git ls-files --others --exclude-standard ios/chiaki; xcodebuild -version 2>/dev/null || true; } | git hash-object --stdin)
if [ -z "${RECAPTION_CHIAKI_ZNOVU:-}" ] && [ -f "$SKLAD/$KLIC/PlChiaki.xcframework/Info.plist" ]; then
  echo "Knihovna pro PS5 ze skladu ($KLIC) – nepřekládá se."
  rm -rf ios/chiaki/build/PlChiaki.xcframework
  mkdir -p ios/chiaki/build
  cp -R "$SKLAD/$KLIC/PlChiaki.xcframework" ios/chiaki/build/
else
  echo "Knihovna pro PS5 se překládá (klíč $KLIC ve skladu není)."
  for n in protobuf:protoc ninja:ninja; do
    command -v "${n#*:}" >/dev/null || brew install "${n%%:*}"
  done
  # generátor zpráv pro PS5 (nanopb) potřebuje Python s protobuf
  python3 -m venv "${TMPDIR:-/tmp}/recaption-venv"
  "${TMPDIR:-/tmp}/recaption-venv/bin/pip" -q install protobuf
  CMAKE_NAVIC="-DPYTHON_EXECUTABLE=${TMPDIR:-/tmp}/recaption-venv/bin/python -Wno-dev" ios/chiaki/sestav.sh
  # do skladu jen tahle jedna (starší klíče pryč, ať mezipaměť neroste)
  rm -rf "$SKLAD" && mkdir -p "$SKLAD/$KLIC"
  cp -R ios/chiaki/build/PlChiaki.xcframework "$SKLAD/$KLIC/"
fi
command -v xcodegen >/dev/null || brew install xcodegen

# RECAPTION_JADRO_HOTOVE=1 (úloha „ipa“ v ios.yml): společná logika už je přeložená z téhož commitu v úloze „zkouska“
if [ -n "${RECAPTION_JADRO_HOTOVE:-}" ] && [ -f ios/jadro/build/XCFrameworks/release/Jadro.xcframework/Info.plist ]; then
  echo "Společná logika (Jadro.xcframework) hotová z předchozí úlohy – nepřekládá se."
else
  bash ./gradlew -p ios/jadro assembleJadroReleaseXCFramework --console=plain
fi
(cd ios && xcodegen generate)
