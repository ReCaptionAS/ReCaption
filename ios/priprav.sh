#!/bin/bash
# Příprava pro Xcode na Macu (GitHub i ručně): společná logika z Androidu (ios/jadro → Jadro.xcframework, od 29. 11. 2026
# i vlastní spojení s PS5 – knihovna původního spojení se už nepřekládá) a projekt pro Xcode (XcodeGen).
# Potřebuje Xcode, Javu 17 (Kotlin) a brew (xcodegen se doinstaluje).
set -euo pipefail
cd "$(dirname "$0")/.."

command -v xcodegen >/dev/null || brew install xcodegen

# RECAPTION_JADRO_HOTOVE=1 (úloha „ipa“ v ios.yml): společná logika už je přeložená z téhož commitu v úloze „zkouska“
if [ -n "${RECAPTION_JADRO_HOTOVE:-}" ] && [ -f ios/jadro/build/XCFrameworks/release/Jadro.xcframework/Info.plist ]; then
  echo "Společná logika (Jadro.xcframework) hotová z předchozí úlohy – nepřekládá se."
else
  bash ./gradlew -p ios/jadro assembleJadroReleaseXCFramework --console=plain
fi
(cd ios && xcodegen generate)
