#!/bin/bash
# Runs the Linux build of Castlevania with the log in private/castlevania/nx.log.
#   tools/run_castlevania.sh [seconds]        seconds: stop after that many (0 or none: until the window is closed)
# NX_* switches pass through (NX_INPUT_SCRIPT, NX_SNAPSHOT_AT, NX_HEADLESS, ...). Defaults: the integrated GPU,
# a 6 GB memory guard.
cd "$(dirname "$0")/.."
SECS=${1:-0}
export NX_GPU=${NX_GPU:-integrated}  # tests run on the integrated GPU (the weak-GPU proxy for phones)
export NX_MEM_LIMIT_GB=${NX_MEM_LIMIT_GB:-6}
export NX_LOG=${NX_LOG:-private/castlevania/nx.log}
BIN=private/castlevania/build/castlevania
if [ "$SECS" -gt 0 ]; then
    timeout --signal=INT "$SECS" "$BIN" 2> private/castlevania/stderr.log
else
    "$BIN" 2> private/castlevania/stderr.log
fi
echo "exit $?; log: $NX_LOG"
