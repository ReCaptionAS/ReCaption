#!/usr/bin/env bash
# Klíč mezipaměti stažených knihoven pro sestavení na GitHubu (actions/cache): otisk souborů, které říkají, jaké
# knihovny se stahují – BEZ řádků s číslem verze. Vestavěná mezipaměť (setup-java „cache: gradle“) brala celý
# app/build.gradle.kts, takže se klíč měnil s každou verzí: mezipaměť (560 MB) se pokaždé uložila a nikdy nepoužila
# a každé sestavení stahovalo všechno znovu (zjištěno 27. 11. 2026).
cd "$(dirname "$0")/.."
cat gradle/wrapper/gradle-wrapper.properties settings.gradle.kts build.gradle.kts gradle.properties \
    buildSrc/*.kts app/build.gradle.kts pc/*.kts ios/jadro/*.kts 2>/dev/null \
  | tr -d '\r' | grep -vE 'versionCode|versionName' | git hash-object --stdin | cut -c1-16
