#!/usr/bin/env bash
# One round of filling the full game's SPIR-V pack on the PC: run the game headless (muted, with the input script that
# starts a new game) for SECS seconds with NX_DUMP_SHADER_MISSES=1, translate every shader it found missing with the
# harness (tools/maxwell/spirv_harness, Ryujinx's translator; docs/nvn/TRANSLATOR.md) and merge the result into
# <data>/spirv (the .spv files and results.tsv). Repeat until a round reports 0 missing.
#
#   tools/castlevania_shader_round.sh [SECS]      (default 150; data: private/castlevania-full)
# Needs: the PC build (private/castlevania-full/build/castlevania-full), the harness built, private/venv.
set -euo pipefail
cd "$(dirname "$0")/.."
R=private/castlevania-full
SECS=${1:-150}
DOTNET_ROOT="$PWD/private/third_party/dotnet"
HARNESS=private/build/spirv_harness/bin/Release/net10.0/spirv_harness.dll
SCRIPT=${NX_INPUT_SCRIPT:-"15:A:1;30:A:1;40:A:1;50:A:1;60:A:1"}
mkdir -p "$R/spirv" "$R/user"
rm -rf "$R/shader_misses"
systemd-run --user --collect --wait --pipe -q -p MemoryHigh=7G -p MemoryMax=8G --working-directory="$PWD" \
    -E NX_DATA_ROOT=$R -E NX_LOG=$R/nx_round.log -E NX_HEADLESS=1 -E NX_MUTE=1 -E NX_DUMP_SHADER_MISSES=1 \
    -E NX_MEM_LIMIT_GB=6 -E "NX_INPUT_SCRIPT=$SCRIPT" \
    timeout -k 10 "$SECS" "$R/build/castlevania-full" > "$R/round.out" 2>&1 || true
if [ ! -d "$R/shader_misses" ]; then
    echo "round: 0 shaders missing"
    exit 0
fi
private/venv/bin/python -I tools/maxwell/misses_manifest.py "$R/shader_misses"
rm -rf "$R/spirv.new"
systemd-run --user --collect --wait --pipe -q -p MemoryMax=6G -E DOTNET_ROOT="$DOTNET_ROOT" -E DOTNET_CLI_TELEMETRY_OPTOUT=1 \
    --working-directory="$PWD" "$DOTNET_ROOT/dotnet" "$HARNESS" --batch "$R/shader_misses" --out "$R/spirv.new" --jobs 6 \
    --spirv-val /usr/bin/spirv-val > "$R/harness_round.log" 2>&1
sed -n '/^status/,/^$/p' "$R/spirv.new/summary.txt"
# merge: the .spv files, and the result lines (results.tsv's header kept once)
cp "$R"/spirv.new/*.spv "$R/spirv/"
if [ -f "$R/spirv/results.tsv" ]; then tail -n +2 "$R/spirv.new/results.tsv" >> "$R/spirv/results.tsv"
else cp "$R/spirv.new/results.tsv" "$R/spirv/results.tsv"; fi
echo "round: $(ls "$R"/spirv/*.spv | wc -l) shaders in the pack"
rm -rf "$R/spirv.new" "$R/shader_misses"
