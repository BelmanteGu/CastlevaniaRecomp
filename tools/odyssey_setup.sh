#!/bin/bash
# Brings Super Mario Odyssey up on the Mac from the data pack of the Android build (docs/nvn/ODYSSEY.md). HEAVY: it
# extracts ~6 GB, recompiles two modules (minutes, a few GB of memory) and builds. Run it only when you mean to.
#
# usage: tools/odyssey_setup.sh [step ...]     steps: extract nso gen build   (no step: all of them)
#   extract  unzip "Super Mario Odyssey.zip" into private/odyssey (analysis/, extract/romfs/, spirv/)
#   nso      rebuild an NSO from each flat analysis/<module>.bin (tools/flat_to_nso.py) into private/odyssey/nso/
#   gen      recompile main and sdk into private/odyssey/gen/ (subsdk0, the movie player, is not loaded)
#   build    cmake + ninja -> private/odyssey/build/odyssey
# ZIP overrides the pack's path (default ~/Downloads/Mario/Super Mario Odyssey.zip).
set -e
cd "$(dirname "$0")/.."
ZIP=${ZIP:-$HOME/Downloads/Mario/Super Mario Odyssey.zip}
ROOT=private/odyssey
PY=private/venv/bin/python
steps=${*:-extract nso gen build}

for s in $steps; do
    echo "== $s"
    case $s in
    extract)
        mkdir -p "$ROOT"
        tmp=$(mktemp -d)
        unzip -q -o "$ZIP" -d "$tmp"
        cp -R "$tmp/Super Mario Odyssey/." "$ROOT/"
        rm -rf "$tmp"
        ;;
    nso)
        mkdir -p "$ROOT/nso"
        for m in main sdk; do $PY tools/flat_to_nso.py "$ROOT/analysis/$m.bin" "$ROOT/nso/$m"; done
        ;;
    gen)
        NX_HOOKS=0x4b44cc,0x4b4a68 $PY -m recomp "$ROOT/nso/main" "$ROOT/gen/main" --name main --base 0x4000000000
        $PY -m recomp "$ROOT/nso/sdk" "$ROOT/gen/sdk" --name sdk --base 0x4010000000
        ;;
    build)
        cmake -S . -B "$ROOT/build" -G Ninja -DNX_GAME=odyssey -DCMAKE_BUILD_TYPE=Release
        ninja -C "$ROOT/build" -j6 odyssey
        ;;
    *) echo "unknown step $s"; exit 2 ;;
    esac
done
echo "done. Run: NX_MEM_LIMIT_GB=6 $ROOT/build/odyssey"
