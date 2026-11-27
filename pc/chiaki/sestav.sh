#!/bin/bash
# SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
# Knihovna pro spojení s PS5 pro ReCaption na PC / Macu: pc/chiaki/build/recaption_rp.dll (Windows, MSYS2 UCRT64)
# nebo librecaption_rp.dylib (Mac). Volá ji pc/src/RemotePlay.kt přes JNA. Na GitHubu: .github/workflows/pc.yml.
# Předtím: git submodule update --init third_party/chiaki-ng a v něm third-party/nanopb, jerasure, gf-complete a curl;
# Python s protobuf (generátor zpráv nanopb) – PYTHON=<cesta>.
set -euo pipefail
cd "$(dirname "$0")"
B=build
mkdir -p "$B"
# pkg-config nesmí najít knihovny počítače – vše potřebné se sestaví tady (jako ios/chiaki/sestav.sh)
export PKG_CONFIG_LIBDIR="$PWD/$B/zadne-balicky"
mkdir -p "$PKG_CONFIG_LIBDIR"
cmake -S . -B "$B/cmake" -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_POLICY_VERSION_MINIMUM=3.5 -Wno-dev \
  ${PYTHON:+-DPYTHON_EXECUTABLE="$PYTHON"} > "$B/cmake.log" 2>&1 || { tail -60 "$B/cmake.log"; exit 1; }
cmake --build "$B/cmake" --target recaption_rp > "$B/build.log" 2>&1 || { tail -80 "$B/build.log"; exit 1; }
find "$B/cmake" -maxdepth 1 \( -name 'recaption_rp.dll' -o -name 'librecaption_rp.dylib' \) -exec cp {} "$B/" \;
ls -la "$B"/*recaption_rp*
