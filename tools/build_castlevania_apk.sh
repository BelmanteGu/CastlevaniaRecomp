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
build="$root/private/$game/build-android"
out="$root/private/apk"
# VARIANT=otimizado|desbloqueado|debug: the APK's own defaults (assets/variant.txt, read by platform_android.cpp after
# config.txt, so a key the player set still wins) and the file name. otimizado: the S23-measured settings only;
# desbloqueado: the same plus NX_TARGET_FPS=120 (frame rate above the game's 30/60, game speed kept: fps-unlock-1510.md).
variant="${VARIANT:-}"
apk_name="$game${variant:+-$variant}"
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
                -DNX_GEN_DIR="$root/private/$game/gen" -DNX_VULKAN_SDK="$root/private/third_party/vulkan-sdk-android"
        fi
        flock private/locks/build ninja -C "$build" -j"$jobs" $game
        ;;
    importer)
        mkdir -p "$stage/lib/arm64-v8a"
        "$llvm/clang++" --target=aarch64-linux-android30 -std=c++17 -O2 -fPIC -shared -static-libstdc++ \
            -fvisibility=hidden -Wl,-z,max-page-size=16384 -Wl,--gc-sections -ffunction-sections \
            -o "$stage/lib/arm64-v8a/libnximport.so" android/castlevania/importer/nximport_jni.cpp \
            android/castlevania/importer/nximport.cpp android/castlevania/importer/nxcrypto.cpp -llog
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
        # The driver probe/hook libraries of the original launcher (the owner's own build), when its APK is around.
        old="${OLD_APK:-$HOME/Downloads/Castlevania-options-arm64.apk}"
        if [ -f "$old" ]; then
            unzip -o -q -j "$old" 'lib/arm64-v8a/libcastleprobe.so' 'lib/arm64-v8a/libhook_impl.so' \
                'lib/arm64-v8a/libmain_hook.so' 'lib/arm64-v8a/libfile_redirect_hook.so' \
                'lib/arm64-v8a/libgsl_alloc_hook.so' -d "$stage/lib/arm64-v8a" || true
        fi
        # assets: launcher art + the phone config + the translated shaders (zip) and their id
        rm -rf "$stage/assets"
        cp -r android/castlevania/assets "$stage/assets"
        cp android/castlevania/config.txt "$stage/assets/config.txt"
        case "$variant" in
            "") ;;
            otimizado) printf '%s\n' "NX_PIPELINED=2" "NX_AFFINITY=3" "NX_VIDEO=1" > "$stage/assets/variant.txt" ;;
            desbloqueado) printf '%s\n' "NX_PIPELINED=2" "NX_AFFINITY=3" "NX_VIDEO=1" "NX_TARGET_FPS=120" > "$stage/assets/variant.txt" ;;
            # debug: what the game does by default (the desbloqueado settings) plus everything that helps to find why a phone
            # fails: NX_DEBUG=1 FIRST (it must be in the environment before the first log line is written) turns on the
            # timestamps, the log of every session, the memory/thermal sampler, the full Vulkan report, the crash and hang
            # context; the launcher then saves the zip to Download/CastlevaniaDebug after a bad exit (DebugReports.java).
            debug) printf '%s\n' "NX_DEBUG=1" "NX_PIPELINED=2" "NX_AFFINITY=3" "NX_VIDEO=1" "NX_TARGET_FPS=120" > "$stage/assets/variant.txt" ;;
            *) echo "unknown VARIANT $variant" >&2; exit 2 ;;
        esac
        # The merged pipeline manifest (tools/merge_manifests.py): private/$game/pipelines.apk.manifest if present, else the
        # game's own pipelines.manifest. The runtime copies it to the data folder on a first run (platform_android.cpp).
        for m in "$root/private/$game/pipelines.apk.manifest" "$root/private/$game/pipelines.manifest"; do
            if [ -f "$m" ]; then cp "$m" "$stage/assets/pipelines.manifest"; echo "pipelines.manifest: $(du -h "$m" | cut -f1) from $(basename "$m")"; break; fi
        done
        spirv="$root/private/$game/spirv"
        if [ -f "$spirv/results.tsv" ]; then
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
        "$bt/aapt2" link -o "$stage/base.apk" -I "$jar" --manifest android/castlevania/AndroidManifest.xml \
            --rename-manifest-package $pkg --java "$stage/gen" -A "$stage/assets" --min-sdk-version 30 \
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
        ks="$HOME/.android/debug.keystore"
        if [ ! -f "$ks" ]; then
            mkdir -p "$HOME/.android"
            "$jdk/bin/keytool" -genkeypair -keystore "$ks" -storepass android -keypass android -alias androiddebugkey \
                -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
        fi
        mkdir -p "$out"
        JAVA_HOME="$jdk" PATH="$jdk/bin:$PATH" "$bt/apksigner" sign --ks "$ks" --ks-pass pass:android \
            --key-pass pass:android --out "$out/$apk_name.apk" "$stage/aligned.apk"
        JAVA_HOME="$jdk" PATH="$jdk/bin:$PATH" "$bt/apksigner" verify "$out/$apk_name.apk"
        "$bt/aapt2" dump badging "$out/$apk_name.apk" | head -3
        echo "APK: $out/$apk_name.apk ($(du -h "$out/$apk_name.apk" | cut -f1)); install: $sdk/platform-tools/adb install -r $out/$apk_name.apk"
        ;;
    *) echo "unknown step $step" >&2; exit 2 ;;
    esac
done
