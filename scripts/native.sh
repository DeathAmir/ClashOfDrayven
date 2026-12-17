#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
L=third_party/lua54/src
src=()
for name in lapi lcode lctype ldebug ldo ldump lfunc lgc llex lmem lobject lopcodes lparser lstate lstring ltable ltm lundump lvm lzio lauxlib; do src+=("$PWD/$L/$name.c"); done
out="${OUT:-$PWD/build-native}"
mkdir -p "$out/host"
(cd "$out/host"; gcc -O1 -c "${src[@]}")
g++ -DDAWN_TEST -I"$L" engine/engine.cpp "$out"/host/*.o -lm -lz -o "$out/check"
"$out/check" <engine/rules.lua
tools="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
for spec in arm64-v8a:aarch64-linux-android armeabi-v7a:armv7a-linux-androideabi x86_64:x86_64-linux-android; do
  abi=${spec%:*}
  target=${spec#*:}24
  mkdir -p "$out/$abi" "$out/lib/$abi"
  flags=(--target="$target" -Oz -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden)
  (cd "$out/$abi"; "$tools/clang" "${flags[@]}" -c "${src[@]}")
  "$tools/clang++" "${flags[@]}" -std=c++17 -fno-exceptions -fno-rtti -I"$L" -shared -static-libstdc++ engine/engine.cpp "$out/$abi"/*.o -Wl,--gc-sections,-z,max-page-size=16384,--build-id=none -s -lz -lm -o "$out/lib/$abi/libIrAutoX.so"
done
