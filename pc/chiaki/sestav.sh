#!/bin/bash
# SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
# Knihovna pro spojení s PS5 pro ReCaption na PC / Macu: pc/chiaki/build/recaption_rp.dll (Windows, MSYS2 UCRT64)
# nebo librecaption_rp.dylib (Mac). Volá ji pc/src/RemotePlay.kt přes JNA. Na GitHubu: .github/workflows/pc.yml.
# Předtím: git submodule update --init third_party/chiaki-ng a v něm third-party/nanopb, jerasure, gf-complete a curl;
# Python s protobuf (generátor zpráv nanopb) – PYTHON=<cesta>. Pro FFmpeg make a nasm.
set -euo pipefail
cd "$(dirname "$0")"
B=build
mkdir -p "$B"
ROOT="$PWD/$B"

# FFmpeg jen s dekodérem H.264 / H.265 (obraz z PS5), staticky, bez dalších knihoven – asi 2 MB v knihovně
FF_VERZE=7.1.1
# Mac: FFmpeg pro macOS 12 a novější (jako zbytek knihovny, pc/chiaki/CMakeLists.txt)
MAC_MIN=""
[ "$(uname)" = Darwin ] && MAC_MIN="-mmacosx-version-min=12.0"
if [ ! -f "$ROOT/ffmpeg/lib/libavcodec.a" ]; then
  if [ ! -d "$ROOT/ffmpeg-$FF_VERZE" ]; then
    curl -fsSL "https://ffmpeg.org/releases/ffmpeg-$FF_VERZE.tar.xz" -o "$ROOT/ffmpeg.tar.xz"
    tar -xf "$ROOT/ffmpeg.tar.xz" -C "$ROOT"
  fi
  ( cd "$ROOT/ffmpeg-$FF_VERZE" && ./configure --prefix="$ROOT/ffmpeg" --enable-static --disable-shared --enable-pic \
      --disable-everything --disable-programs --disable-doc --disable-network --disable-autodetect \
      --disable-avdevice --disable-avformat --disable-avfilter --disable-swresample --disable-swscale \
      --enable-decoder=h264,hevc --enable-parser=h264,hevc ${MAC_MIN:+--extra-cflags=$MAC_MIN --extra-ldflags=$MAC_MIN} > "$ROOT/ffmpeg-configure.log" 2>&1 \
    || { tail -40 "$ROOT/ffmpeg-configure.log"; tail -40 ffbuild/config.log 2>/dev/null; exit 1; } )
  ( cd "$ROOT/ffmpeg-$FF_VERZE" && make -j"$(nproc 2>/dev/null || sysctl -n hw.ncpu)" install > "$ROOT/ffmpeg-make.log" 2>&1 \
    || { tail -60 "$ROOT/ffmpeg-make.log"; exit 1; } )
fi

# pkg-config nesmí najít knihovny počítače – vše potřebné se sestaví tady (jako ios/chiaki/sestav.sh)
export PKG_CONFIG_LIBDIR="$ROOT/zadne-balicky"
mkdir -p "$PKG_CONFIG_LIBDIR"
cmake -S . -B "$B/cmake" -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_POLICY_VERSION_MINIMUM=3.5 -Wno-dev \
  -DRP_FFMPEG="$ROOT/ffmpeg" ${PYTHON:+-DPYTHON_EXECUTABLE="$PYTHON"} > "$B/cmake.log" 2>&1 || { tail -60 "$B/cmake.log"; exit 1; }
cmake --build "$B/cmake" --target recaption_rp > "$B/build.log" 2>&1 || { grep -n "error" "$B/build.log" | head -30; tail -40 "$B/build.log"; exit 1; }
find "$B/cmake" -maxdepth 1 \( -name 'recaption_rp.dll' -o -name 'librecaption_rp.dylib' \) -exec cp {} "$B/" \;
ls -la "$B"/*recaption_rp*
