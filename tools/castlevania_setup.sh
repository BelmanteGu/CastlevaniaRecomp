#!/bin/bash
# Brings Castlevania: Belmont's Curse Demo up on Linux from the data pack of the Android build (analysis/*.bin,
# extract/romfs, spirv/, user/save). HEAVY: main recompiles in ~10 min (5 GB of memory) and builds in ~1.5 h cold.
#
# usage: tools/castlevania_setup.sh [step ...]     steps: link nso gen build   (no step: all of them)
#   link   private/castlevania/{analysis,extract,spirv,user,config.txt} -> the data pack (DATA=<pack folder>)
#   nso    rebuild an NSO from each flat analysis/<module>.bin (tools/flat_to_nso.py) into private/castlevania/nso/
#   gen    recompile sdk and main (with the wrapped hooks games/castlevania needs) into private/castlevania/gen/
#   build  cmake + ninja -> private/castlevania/build/castlevania (SDL3 and Vulkan-Headers in private/third_party)
set -e
cd "$(dirname "$0")/.."
DATA=${DATA:-$HOME/Downloads/Castlevania-data/Castlevania Belmont\'s Curse Demo}
ROOT=private/castlevania
PY=private/venv/bin/python
JOBS=${JOBS:-$(($(nproc) - 1))}
steps=${*:-link nso gen build}

for s in $steps; do
    echo "== $s"
    case $s in
    link)
        mkdir -p "$ROOT"
        for x in analysis extract spirv user config.txt; do ln -sfn "$DATA/$x" "$ROOT/$x"; done
        ;;
    nso)
        mkdir -p "$ROOT/nso"
        for m in main sdk; do $PY tools/flat_to_nso.py "$ROOT/analysis/$m.bin" "$ROOT/nso/$m"; done
        ;;
    gen)
        $PY -m recomp "$ROOT/nso/sdk" "$ROOT/gen/sdk" --name sdk --base 0x4010000000 --landing-pads
        $PY -m recomp "$ROOT/nso/main" "$ROOT/gen/main" --name main --base 0x4000000000 --hook-wrap 0x558490 0xd37234 --landing-pads
        ;;
    build)
        cmake -S . -B "$ROOT/build" -G Ninja -DNX_GAME=castlevania -DCMAKE_BUILD_TYPE=Release \
            -DCMAKE_C_COMPILER=clang -DCMAKE_CXX_COMPILER=clang++
        ninja -C "$ROOT/build" -j"$JOBS" castlevania
        ;;
    *) echo "unknown step $s"; exit 2 ;;
    esac
done
echo "done. Run: tools/run_castlevania.sh"
