#!/usr/bin/env bash
# Builds the Castlevania full-game APK for arm64 phones (the S23): the recovered launcher (android/castlevania/java),
# the on-device NSP importer (android/castlevania/importer -> libnximport.so), the game (lib castlevania-full ->
# libcastlevania.so), the translated SPIR-V (private/castlevania-full/spirv -> assets/spirv.zip) and the phone
# config.txt. The APK carries shaders derived from the game: it is for the owner's private use, never commit or share
# it. No game data, keys or NSP content goes into it.
#
# usage: tools/build_castlevania_apk.sh [step ...]      (no step: lib importer apk)
#   lib       configure (once) and build private/castlevania-full/build-android (NDK, arm64-v8a, android-30) under
#             flock private/locks/build; ~1,900 units, about 1.5 h at -j10 (JOBS=<n>)
#   importer  libnximport.so with the NDK's clang (seconds)
#   apk       javac + d8 + aapt2 + zipalign + apksigner -> private/apk/castlevania-full.apk
# VARIANT=bloqueio: the block-screen demonstration (a light APK signed with ANOTHER key, id ...full.teste, installs next
# to the real app): see docs/castlevania/SIGNATURE-BLOCK.md.
# Environment: ANDROID_SDK (default: the Diablo3 tool folder), JOBS (10), LAUNCHER_ONLY=1 (package without the game
# library, to test the launcher and the import only).
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
tools="${ANDROID_SDK:-$root/../Diablo3/tools/android-sdk}"
sdk="$tools/sdk"
jdk="$tools/jdk"
ndk="$sdk/ndk/28.2.13676358"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
llvm="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
game=castlevania-full
pkg=io.github.belmantegu.castlevaniarecomp.full
build="${BUILD_ANDROID:-$root/private/$game/build-android}"  # BUILD_ANDROID: another build folder (an A/B of NX_GEN_OPT)
out="$root/private/apk"
# VARIANT=otimizado|desbloqueado: the APK's own defaults (assets/variant.txt, read by platform_android.cpp after
# config.txt, so a key the player set still wins) and the file name. otimizado: the S23-measured settings only;
# desbloqueado: the same plus NX_TARGET_FPS=120 (frame rate above the game's 30/60, game speed kept: fps-unlock-1510.md).
variant="${VARIANT:-}"
# The app version (the manifest's versionName) is part of the file name: Castlevania-<version>-arm64[-<variant>].apk
version="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' android/castlevania/AndroidManifest.xml)"
apk_name="Castlevania-$version-arm64${variant:+-$variant}"
[ "$variant" = bloqueio ] && { apk_name="Castlevania-$version-TESTE-bloqueio"; pkg="$pkg.teste"; }
# The signing key (private/signing, never committed): the owner's installed apps carry the debug key of this machine, so a
# new APK installs over them; the block-screen demo uses another one. signing.properties: storeFile, storePassword, keyAlias, keyPassword.
sigprops="$root/private/signing/signing.properties"
[ "$variant" = bloqueio ] && sigprops="$root/private/signing/teste_bloqueio.properties"
stage="$out/stage-$game"
jobs=${JOBS:-10}
steps=${*:-lib importer apk}
for f in "$ndk/build/cmake/android.toolchain.cmake" "$bt/aapt2" "$jar" "$jdk/bin/javac"; do
    [ -e "$f" ] || { echo "missing $f (set ANDROID_SDK)" >&2; exit 2; }
done

for step in $steps; do
    echo "== $step"
    case $step in
    lib)
        # The Vulkan headers the runtime was generated from (tools/gen_vk.py), with the layout the ANDROID branch
        # expects (<sdk>/Include).
        mkdir -p private/third_party/vulkan-sdk-android private/locks
        ln -sfn ../Vulkan-Headers-1.4.357/include private/third_party/vulkan-sdk-android/Include
        if [ ! -f "$build/build.ninja" ]; then
            cmake -S . -B "$build" -G Ninja -DCMAKE_BUILD_TYPE=Release \
                -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a \
                -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_static -DNX_GAME=$game \
                -DNX_GEN_DIR="$root/private/$game/gen" -DNX_VULKAN_SDK="$root/private/third_party/vulkan-sdk-android" \
                -DNX_GEN_OPT="${NX_GEN_OPT:--O2}"
        fi
        flock private/locks/build ninja -C "$build" -j"$jobs" $game
        ;;
    importer)
        mkdir -p "$stage/lib/arm64-v8a"
        "$llvm/clang++" --target=aarch64-linux-android30 -std=c++17 -O2 -fPIC -shared -static-libstdc++ \
            -fvisibility=hidden -Wl,-z,max-page-size=16384 -Wl,--gc-sections -ffunction-sections -Iruntime/src \
            -o "$stage/lib/arm64-v8a/libnximport.so" android/castlevania/importer/nximport_jni.cpp \
            android/castlevania/importer/nximport.cpp android/castlevania/importer/nxcrypto.cpp runtime/src/sig_guard.cpp -llog
        "$llvm/llvm-strip" --strip-unneeded "$stage/lib/arm64-v8a/libnximport.so"
        ls -la "$stage/lib/arm64-v8a/libnximport.so"
        ;;
    apk)
        mkdir -p "$stage/lib/arm64-v8a" "$stage/assets" "$stage/gen" "$stage/classes"
        [ -f "$stage/lib/arm64-v8a/libnximport.so" ] || "$0" importer
        if [ -f "$build/lib$game.so" ]; then
            "$llvm/llvm-strip" --strip-unneeded -o "$stage/lib/arm64-v8a/libcastlevania.so" "$build/lib$game.so"
        elif [ "${LAUNCHER_ONLY:-0}" = 1 ]; then
            echo "LAUNCHER_ONLY: no game library (Play will not work)"; rm -f "$stage/lib/arm64-v8a/libcastlevania.so"
        else
            echo "no $build/lib$game.so: run the lib step first (or LAUNCHER_ONLY=1)" >&2; exit 2
        fi
        # The player's Vulkan drivers (Turnip): libadrenotools' hook libraries beside the game's (private/adrenotools,
        # BSD-2-Clause, built for the USFIV port), and the launcher's driver test, libcastleprobe.so
        # (android/castlevania/probe/castleprobe.cpp, linked with libadrenotools). Without them the launcher keeps the
        # system driver (DriverStore.nativeReady).
        adt="$root/private/adrenotools"
        if [ -f "$adt/lib/libadrenotools.a" ]; then
            cp "$adt"/hooks/lib*.so "$stage/lib/arm64-v8a/"
            "$llvm/clang++" --target=aarch64-linux-android30 -O2 -shared -fPIC -std=c++17 -static-libstdc++ \
                -fvisibility=hidden -Wl,-z,max-page-size=16384 -Wl,--gc-sections -ffunction-sections \
                -I"$adt/include" -I"$root/private/third_party/vulkan-sdk-android/Include" \
                -o "$stage/lib/arm64-v8a/libcastleprobe.so" android/castlevania/probe/castleprobe.cpp \
                "$adt/lib/libadrenotools.a" "$adt/lib/liblinkernsbypass.a" -ldl -llog
            "$llvm/llvm-strip" --strip-unneeded "$stage/lib/arm64-v8a/libcastleprobe.so"
        else
            echo "no $adt: the APK goes without custom-driver support"
        fi
        # assets: launcher art + the phone config + the translated shaders (zip) and their id
        rm -rf "$stage/assets"
        cp -r android/castlevania/assets "$stage/assets"
        cp android/castlevania/config.txt "$stage/assets/config.txt"
        # Station-Z's achievements list (tools/castlevania_achievements.py; achievements.cpp reads it from the APK)
        if [ -f "$root/private/$game/stationz/achievements.tsv" ]; then
            mkdir -p "$stage/assets/stationz" && cp "$root/private/$game/stationz/achievements.tsv" "$stage/assets/stationz/"
            # the icons (<id>.jpg, tools/castlevania_achievements.py --icons): the launcher's copy when it cannot download
            [ -d "$root/private/$game/stationz/icons" ] && cp -r "$root/private/$game/stationz/icons" "$stage/assets/stationz/"
        else
            echo "WARNING: no private/$game/stationz/achievements.tsv: conquistas.json will be empty (tools/castlevania_achievements.py)"
        fi
        case "$variant" in
            "" | bloqueio) ;;
            otimizado) printf '%s\n' "NX_PIPELINED=2" "NX_AFFINITY=3" "NX_VIDEO=1" > "$stage/assets/variant.txt" ;;
            desbloqueado) printf '%s\n' "NX_PIPELINED=2" "NX_AFFINITY=3" "NX_VIDEO=1" "NX_TARGET_FPS=120" > "$stage/assets/variant.txt" ;;
            *) echo "unknown VARIANT $variant" >&2; exit 2 ;;
        esac
        # The merged pipeline manifest (tools/merge_manifests.py): private/$game/pipelines.apk.manifest if present, else the
        # game's own pipelines.manifest. The runtime copies it to the data folder on a first run (platform_android.cpp).
        for m in "$root/private/$game/pipelines.apk.manifest" "$root/private/$game/pipelines.manifest"; do
            if [ -f "$m" ]; then cp "$m" "$stage/assets/pipelines.manifest"; echo "pipelines.manifest: $(du -h "$m" | cut -f1) from $(basename "$m")"; break; fi
        done
        spirv="$root/private/$game/spirv"
        if [ "$variant" = bloqueio ]; then
            echo "bloqueio: light APK, no shaders"
        elif [ -f "$spirv/results.tsv" ]; then
            python3 -I - "$spirv" "$stage/assets/spirv.zip" "$stage/assets/spirv.id" <<'EOF'
import hashlib, os, sys, zipfile
src, dst, idf = sys.argv[1:4]
names = sorted(n for n in os.listdir(src) if n.endswith('.spv') or n == 'results.tsv')
h = hashlib.sha256()
with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as z:
    for n in names:
        data = open(os.path.join(src, n), 'rb').read()
        h.update(n.encode() + b'\0' + data)
        z.writestr(n, data)
open(idf, 'w').write(h.hexdigest()[:16] + '\n')
print(f'spirv.zip: {len(names)} files, {os.path.getsize(dst) / 1e6:.1f} MB, id {h.hexdigest()[:16]}')
EOF
        else
            echo "WARNING: no $spirv/results.tsv: the APK has no shaders (the import will ask for a rebuilt APK)"
        fi
        # resources, R.java, the base APK with the assets
        rm -rf "$stage/gen" "$stage/classes" && mkdir -p "$stage/gen" "$stage/classes"
        "$bt/aapt2" compile --dir android/castlevania/res -o "$stage/res.zip"
        # The manifest gets the application id as its package so the resource table carries it too: the design system
        # looks strings up by getPackageName() (DsText), which a table left with the source package does not answer.
        # R.java keeps the Java package of the sources (--custom-package).
        sed -e "s/package=\"io.github.belmantegu.castlevaniarecomp\"/package=\"$pkg\"/" -e "s/APPLICATION_ID\./$pkg./" android/castlevania/AndroidManifest.xml > "$stage/AndroidManifest.xml"
        "$bt/aapt2" link -o "$stage/base.apk" -I "$jar" --manifest "$stage/AndroidManifest.xml" \
            --custom-package io.github.belmantegu.castlevaniarecomp --java "$stage/gen" -A "$stage/assets" --min-sdk-version 30 \
            --target-sdk-version 35 -0 zip "$stage/res.zip"
        # Java -> dex
        find android/castlevania/java "$stage/gen" -name '*.java' > "$stage/sources.txt"
        "$jdk/bin/javac" -nowarn -encoding UTF-8 --release 11 -cp "$jar" -d "$stage/classes" @"$stage/sources.txt"
        (cd "$stage/classes" && find . -name '*.class' > ../classes.txt)
        rm -f "$stage/classes.dex"
        (cd "$stage/classes" && JAVA_HOME="$jdk" PATH="$jdk/bin:$PATH" "$bt/d8" --release --min-api 30 --lib "$jar" --output .. @../classes.txt)
        cp "$stage/base.apk" "$stage/unsigned.apk"
        (cd "$stage" && zip -q -j unsigned.apk classes.dex && zip -q -r unsigned.apk lib)
        "$bt/zipalign" -f -p 4 "$stage/unsigned.apk" "$stage/aligned.apk"
        [ -f "$sigprops" ] || { echo "missing $sigprops (see docs/castlevania/SIGNATURE-BLOCK.md)" >&2; exit 2; }
        sigp() { sed -n "s/^$1=//p" "$sigprops"; }
        mkdir -p "$out"
        JAVA_HOME="$jdk" PATH="$jdk/bin:$PATH" "$bt/apksigner" sign --ks "$(sigp storeFile)" --ks-pass "pass:$(sigp storePassword)" \
            --ks-key-alias "$(sigp keyAlias)" --key-pass "pass:$(sigp keyPassword)" --out "$out/$apk_name.apk" "$stage/aligned.apk"
        JAVA_HOME="$jdk" PATH="$jdk/bin:$PATH" "$bt/apksigner" verify --print-certs "$out/$apk_name.apk" | grep -E "Signer #1 certificate SHA-256"
        "$bt/aapt2" dump badging "$out/$apk_name.apk" | head -3
        echo "APK: $out/$apk_name.apk ($(du -h "$out/$apk_name.apk" | cut -f1)); install: $sdk/platform-tools/adb install -r $out/$apk_name.apk"
        ;;
    *) echo "unknown step $step" >&2; exit 2 ;;
    esac
done
