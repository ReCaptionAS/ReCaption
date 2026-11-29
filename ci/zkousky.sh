#!/usr/bin/env bash
# Místní zkoušky před odesláním (Windows / Git Bash i Linux). Bez parametrů vše, jinak jen vybrané:
#   bash ci/zkousky.sh                 # aplikace, hry, pc, web, tv
#   bash ci/zkousky.sh aplikace web    # jen vybrané
# Testy jsou od 26. 11. 2026 v soukromém repu ReCaption-data (složka testy/) a pouštějí se odtud proti tomuto repu.
# Soukromé repo: RECAPTION_DATA, jinak vedle tohoto repa, jinak C:\Users\veks\source\repos\Recaption-data.
# aplikace = <ReCaption-data>/testy (překlad celé aplikace se stuby + unit testy, AllLanguagesTest, PruvodceTest…)
# android  = testDebugUnitTest jako na GitHubu (Android SDK, bez nativní části) – po přesunu testů jen překlad
#            obou variant pro Android; potřebuje Android SDK (ANDROID_HOME nebo %LOCALAPPDATA%\Android\Sdk)
# hry      = testy s daty her ze soukromého repa (jen při změně čtení/překladu: core, TranslatorService)
# pc       = ReCaption pro PC (core se překládá i pro něj)
# web      = <ReCaption-data>/testy/web: pruvodce-web.test.js (všechny stránky průvodce) a web-jazyky.test.js (úplnost překladů webu)
# tv       = <ReCaption-data>/testy/tv/prijimac.test.js (aplikace v TV; časově citlivý – při selhání se jednou zopakuje)
# Výstupy do ci/build-zkousky/<název>.log; na konci souhrn a kód 1, když něco neprošlo.
# Každá pracovní kopie má vlastní výsledky: přeložené třídy a výsledky testů „aplikace“ a „hry“ jdou do
# ci/build-zkousky/testy a ci/build-zkousky/hry TÉTO kopie (nastavuje build.gradle.kts v ReCaption-data), ne do sdílené
# Recaption-data/testy/build – souběžná sezení si je dřív přepisovala. I pomocné soubory Gradle (--project-cache-dir).
set -uo pipefail
cd "$(dirname "$0")/.."
KOREN="$PWD"
DATA="${RECAPTION_DATA:-$KOREN/../Recaption-data}"
[ -d "$DATA/hry" ] || DATA="/c/Users/veks/source/repos/Recaption-data"
export RECAPTION_VEREJNE="$KOREN"   # zkoušky v soukromém repu čtou tenhle stav veřejného kódu
if [ ! -d "$DATA/testy" ]; then echo "Soukromé repo ReCaption-data s testy (složka testy/) nenalezeno v $DATA – nastav RECAPTION_DATA (aplikace, web a tv neprojdou)."; fi
if [ -z "${JAVA_HOME:-}" ] || ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"17'; then
  for j in "/c/Program Files/Eclipse Adoptium"/jdk-17* "/c/Program Files/Java"/jdk-17* /usr/lib/jvm/*17*; do
    [ -x "$j/bin/java" ] && { export JAVA_HOME="$j"; break; }
  done
fi
GW=./gradlew; [ -f gradlew.bat ] && [ "${OS:-}" = "Windows_NT" ] && GW=./gradlew.bat
LOGY="$KOREN/ci/build-zkousky"; mkdir -p "$LOGY"
CO=("$@"); [ ${#CO[@]} -eq 0 ] && CO=(aplikace android hry pc web tv)
SOUHRN=""; CHYBA=0
spust() { # název, příkaz…
  local n="$1"; shift
  if "$@" > "$LOGY/$n.log" 2>&1; then SOUHRN="$SOUHRN $n=OK"; else SOUHRN="$SOUHRN $n=CHYBA"; CHYBA=1; fi
}
for c in "${CO[@]}"; do
  case "$c" in
    aplikace) spust aplikace "$GW" -q -p "$DATA/testy" --project-cache-dir "$LOGY/gradle-testy" test -Pverejne="$KOREN" ;;
    android)
      [ -z "${ANDROID_HOME:-}" ] && [ -n "${LOCALAPPDATA:-}" ] && export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
      mkdir -p ci/build-zkousky/nativni/arm64-v8a
      NZ="$KOREN/ci/build-zkousky/nativni"; command -v cygpath >/dev/null && NZ=$(cygpath -w "$NZ")
      spust android "$GW" -q testTelefonDebugUnitTest testBoxDebugUnitTest "-PnativniZ=$NZ" -Pabis=arm64-v8a ;;
    hry) spust hry "$GW" -q -p "$DATA/hry" --project-cache-dir "$LOGY/gradle-hry" test -Pverejne="$KOREN" ;;
    pc) spust pc "$GW" -q -p pc installDist -Dorg.gradle.jvmargs=-Xmx3g ;;
    web) spust web bash -c 'node "$1/pruvodce-web.test.js" && node "$1/web-jazyky.test.js" && { [ ! -f "$1/pokusna.test.js" ] || node "$1/pokusna.test.js"; }' _ "$DATA/testy/web" ;;
    tv) spust tv bash -c 'node "$1" || node "$1"' _ "$DATA/testy/tv/prijimac.test.js" ;;
    *) echo "neznámá zkouška: $c"; CHYBA=1 ;;
  esac
done
echo "zkoušky:$SOUHRN"
if [ $CHYBA -ne 0 ]; then
  VYSL="$LOGY/testy/test-results/test"; [ -d "$VYSL" ] || VYSL="$DATA/testy/build/test-results/test"   # starší ReCaption-data
  echo "--- co neprošlo (konec logů; neúspěšné unit testy: $VYSL/*.xml) ---"
  for f in "$LOGY"/*.log; do n=$(basename "$f" .log); case "$SOUHRN" in *"$n=CHYBA"*) echo "## $n"; tail -15 "$f";; esac; done
  [ -d "$VYSL" ] && grep -h "<failure message" "$VYSL"/*.xml 2>/dev/null | cut -c1-300 | head -8
fi
exit $CHYBA
