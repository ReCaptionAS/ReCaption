# SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
# ReCaption pro PC / Mac: knihovna chiaki-ng (spojení s PS5) + tenká vrstva jako jedna sdílená knihovna
# (Windows recaption_rp.dll, Mac librecaption_rp.dylib), kterou okno aplikace volá přes JNA (pc/src/RemotePlay.kt).
# Podle ios/chiaki/CMakeLists.txt: bez GUI a testů, místo OpenSSL mbedtls, curl bez TLS (jen hraní přes internet,
# které ReCaption nepotřebuje). Vrstvu pro spojení a spárování (ios/chiaki/plchiaki.c) sdílí s iPhonem – needitovat
# kvůli PC, PC věci patří do rp_pc.c. Sestavení: ./sestav.sh (pc.yml, Windows v MSYS2 UCRT64).
cmake_minimum_required(VERSION 3.16)
project(recaption_rp C CXX)

# vše statické a přemístitelné → do jedné sdílené knihovny bez dalších DLL vedle
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
# libevent 2.1 si jinak v některých souborech nastaví Windows XP (_WIN32_WINNT 0x0501) a novější hlavičky MinGW
# (iphlpapi.h: TCP_ESTATS_TYPE, PMIB_TCP6ROW) pak nejdou přeložit – Windows 7 a novější
if(WIN32)
	add_compile_definitions(_WIN32_WINNT=0x0601 WINVER=0x0601)
endif()

set(CHIAKI_ENABLE_TESTS OFF CACHE BOOL "" FORCE)
set(CHIAKI_ENABLE_CLI OFF CACHE BOOL "" FORCE)
set(CHIAKI_ENABLE_GUI OFF CACHE BOOL "" FORCE)
set(CHIAKI_ENABLE_SETSU OFF CACHE STRING "" FORCE)
set(CHIAKI_ENABLE_FFMPEG_DECODER OFF CACHE STRING "" FORCE)
set(CHIAKI_ENABLE_PI_DECODER OFF CACHE STRING "" FORCE)
set(CHIAKI_LIB_ENABLE_OPUS OFF CACHE BOOL "" FORCE)
set(CHIAKI_ENABLE_SPEEX OFF CACHE STRING "" FORCE)
set(CHIAKI_LIB_ENABLE_MBEDTLS ON CACHE BOOL "" FORCE)
set(CHIAKI_LIB_MBEDTLS_EXTERNAL_PROJECT ON CACHE BOOL "" FORCE)
set(MBEDTLS_FATAL_WARNINGS OFF CACHE BOOL "" FORCE)
set(CHIAKI_LIB_JSONC_EXTERNAL_PROJECT ON CACHE BOOL "" FORCE)
set(CHIAKI_LIB_MINIUPNPC_EXTERNAL_PROJECT ON CACHE BOOL "" FORCE)
set(CHIAKI_ENABLE_STEAM_SHORTCUT OFF CACHE BOOL "" FORCE)
set(CHIAKI_ENABLE_STEAMDECK_NATIVE OFF CACHE STRING "" FORCE)
set(CHIAKI_USE_SYSTEM_CURL OFF CACHE STRING "" FORCE)
set(CURL_ENABLE_SSL OFF CACHE BOOL "" FORCE)
set(CURL_USE_OPENSSL OFF CACHE BOOL "" FORCE)
set(CURL_USE_SCHANNEL OFF CACHE BOOL "" FORCE)
set(CURL_USE_LIBPSL OFF CACHE BOOL "" FORCE)
set(CURL_USE_LIBSSH2 OFF CACHE BOOL "" FORCE)
set(USE_LIBIDN2 OFF CACHE BOOL "" FORCE)
set(USE_NGHTTP2 OFF CACHE BOOL "" FORCE)
set(USE_WIN32_IDN OFF CACHE BOOL "" FORCE)
set(CURL_ZLIB OFF CACHE STRING "" FORCE)
set(CURL_BROTLI OFF CACHE STRING "" FORCE)
set(CURL_ZSTD OFF CACHE STRING "" FORCE)
set(BUILD_CURL_EXE OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)

find_package(PkgConfig QUIET)

# libevent: chiaki-ng ho mimo Android vyžaduje (jen hraní přes internet – holepunch.c); sestaví se tady staticky
include(FetchContent)
set(EVENT__LIBRARY_TYPE STATIC CACHE STRING "" FORCE)
set(EVENT__DISABLE_OPENSSL ON CACHE BOOL "" FORCE)
set(EVENT__DISABLE_MBEDTLS ON CACHE BOOL "" FORCE)
set(EVENT__DISABLE_BENCHMARK ON CACHE BOOL "" FORCE)
set(EVENT__DISABLE_TESTS ON CACHE BOOL "" FORCE)
set(EVENT__DISABLE_REGRESS ON CACHE BOOL "" FORCE)
set(EVENT__DISABLE_SAMPLES ON CACHE BOOL "" FORCE)
set(EVENT__DISABLE_DEBUG_MODE ON CACHE BOOL "" FORCE)
FetchContent_Declare(libevent
	GIT_REPOSITORY https://github.com/libevent/libevent.git
	GIT_TAG release-2.1.12-stable
	GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(libevent)
set(PL_LIBEVENT_INCLUDE_DIRS "${libevent_SOURCE_DIR}/include;${libevent_BINARY_DIR}/include")
set(libevent_DIR "${CMAKE_CURRENT_SOURCE_DIR}/cmake" CACHE PATH "" FORCE)

# Mac: chiaki-ng na Apple Silicon vnutí CMAKE_OSX_DEPLOYMENT_TARGET = verze macOS stroje do cache (jako u iPhonu, ios/chiaki) –
# knihovna by pak chtěla macOS 26. Běžná proměnná s CMP0126 NEW má přednost; balíček je pro macOS 12 a novější.
if(APPLE)
	set(CMAKE_POLICY_DEFAULT_CMP0126 NEW)
	set(CMAKE_OSX_DEPLOYMENT_TARGET 12.0)
endif()
add_subdirectory(../../third_party/chiaki-ng chiaki-ng EXCLUDE_FROM_ALL)

# Opus: zvuk z PS5 pro hraní přímo na PC (rp_pc.c dekóduje sám – knihovna chiaki-ng zůstává bez Opusu jako na Androidu)
set(OPUS_BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(OPUS_BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(OPUS_INSTALL_PKG_CONFIG_MODULE OFF CACHE BOOL "" FORCE)
set(OPUS_INSTALL_CMAKE_CONFIG_MODULE OFF CACHE BOOL "" FORCE)
FetchContent_Declare(opus
	GIT_REPOSITORY https://github.com/xiph/opus.git
	GIT_TAG v1.5.2
	GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(opus)

# SDL2 jen kvůli ovladačům (DualSense, DualShock 4, Xbox…) pro hraní přímo na PC – staticky, bez obrazu a zvuku SDL
set(SDL_SHARED OFF CACHE BOOL "" FORCE)
set(SDL_STATIC ON CACHE BOOL "" FORCE)
set(SDL_STATIC_PIC ON CACHE BOOL "" FORCE)
set(SDL_TEST OFF CACHE BOOL "" FORCE)
set(SDL2_DISABLE_SDL2MAIN ON CACHE BOOL "" FORCE)
set(SDL2_DISABLE_INSTALL ON CACHE BOOL "" FORCE)
set(SDL_AUDIO OFF CACHE BOOL "" FORCE)
set(SDL_RENDER OFF CACHE BOOL "" FORCE)
set(SDL_POWER OFF CACHE BOOL "" FORCE)
set(SDL_FILESYSTEM OFF CACHE BOOL "" FORCE)
set(SDL_LOCALE OFF CACHE BOOL "" FORCE)
set(SDL_MISC OFF CACHE BOOL "" FORCE)
FetchContent_Declare(sdl2
	GIT_REPOSITORY https://github.com/libsdl-org/SDL.git
	GIT_TAG release-2.30.9
	GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(sdl2)

add_library(recaption_rp SHARED ../../ios/chiaki/plchiaki.c rp_pc.c)
set_target_properties(recaption_rp PROPERTIES PREFIX "" OUTPUT_NAME recaption_rp)
if(APPLE)
	set_target_properties(recaption_rp PROPERTIES PREFIX "lib")
endif()
target_link_libraries(recaption_rp PRIVATE chiaki-lib opus SDL2::SDL2-static)
# FFmpeg jen s dekodérem H.264 / H.265 (sestav.sh ho sestaví staticky do RP_FFMPEG)
set(RP_FFMPEG "" CACHE PATH "složka sestaveného FFmpeg (include, lib)")
target_include_directories(recaption_rp PRIVATE "${RP_FFMPEG}/include")
target_link_libraries(recaption_rp PRIVATE "${RP_FFMPEG}/lib/libavcodec.a" "${RP_FFMPEG}/lib/libavutil.a")
if(NOT WIN32)
	target_link_libraries(recaption_rp PRIVATE m pthread)
endif()
if(APPLE)
	# zvuk při hraní na Macu (AudioQueue v rp_pc.c)
	target_link_libraries(recaption_rp PRIVATE "-framework AudioToolbox" "-framework CoreFoundation")
endif()
target_compile_definitions(recaption_rp PRIVATE CHIAKI_LIB_ENABLE_MBEDTLS)
target_include_directories(recaption_rp PRIVATE "${CMAKE_CURRENT_BINARY_DIR}/chiaki-ng/lib/include" ../../ios/chiaki)
if(WIN32)
	# bez DLL běhového prostředí MinGW vedle (libgcc, winpthread) – jen systémové knihovny Windows
	target_link_options(recaption_rp PRIVATE -static -static-libgcc -Wl,--export-all-symbols)
	target_link_libraries(recaption_rp PRIVATE ws2_32 iphlpapi bcrypt advapi32 winmm)
endif()
