# Frame snapshot and the loading screen (2026-10-06)

## What was built

`runtime/src/nvn/nvn_snapshot.inl` (draw recording, triggers, summary) and `nvn_snapshot_img.inl` (image readback, BC decode, PNG writer), both included at the end of `nvn_debug.cpp` (a new `.cpp` would have to be listed in `CMakeLists.txt`: a full rebuild). Hooks: `snap_draw_call` (nvn_draw_state.cpp, instead of `draw_call`), `snap_event` (clears and copies, nvn_replay.cpp), `snap_present` (before each present, nvn_queue.cpp), `snapshot_first_buttons` (hle_hid.cpp). Switches and files: [SWITCHES.md](../SWITCHES.md). Report page: `python tools/snap_report.py private/castlevania/captures/snap_NN`.

Costs: a capture stalls the game for seconds (every distinct texture is read back, BC decoded on the CPU); `NX_SNAPSHOT_LIGHT=1` skips that. Because the stall is wall-clock, scripted input (`NX_INPUT_SCRIPT`) and `NX_SNAPSHOT_AT` drift against each other: capture once per run, or use the hotkey.

Not done: `NX_SNAPSHOT_SKIP` produces one image per run, not one per shader; ASTC textures are shown decoded only when the GPU lacks ASTC (NVIDIA: always decoded); mip levels and array layers other than 0/0 are not dumped.

## Findings

Control frames: the publisher splash (6 draws) and the title (105 draws) render correctly, with the same R8 glyph atlas path (VS e30266b3/FS f1e35748) and many all-zero 256x1 textures: those are not the defect.

Loading screen (user capture snap_04, 7 draws): see the report in the session; the draws that differ from the good frames are 3 and 4, the only ones using FS 3ace82aff6c33702 (TextMeshPro-like SDF shader, 8638 words, 5 textures: R8 atlas with texture swizzle 0,0,0,R, two 4x4 white, a 256x1 all-zero ramp, a BC 64x64) with VS a9a698b048459759 and a 512-byte vertex block c1 that the good frames do not use. The R8 atlas content is correct. The icon (32x32 R8) comes out as a 600x300 blurred white block: an SDF without its threshold. The first snapshot did not print the fragment uniform blocks (bound at stage 1, not 4); fixed afterwards, so the next capture shows fp_c1/c2/c3 (the SDF scale, weight and clip rect).