# Castlevania 2D/UI geometry: nvnCommandBufferCopyBufferToBuffer was never implemented (2026-10-08)

Result: the loading screen, which was black with garbage geometry, now renders the full artwork with the "LOADING" text
and icon at the bottom right (same as the Eden oracle). Fix: commit 92c2143, `runtime/src/nvn/nvn_trace.cpp`, Castlevania only.

## Symptom (one cause for several defects)

All defects were 2D (uGUI, TextMeshPro SDF, sprites, UI particles); 3D meshes were always right:

- Loading screen: text and icon at the wrong size and place; TMP draw with repeated indices
  `0 1 2 2 3 0 0 1 2 2 3 0 ...` (max index 3 for 8 quads) and a canvas-sized quad.
- Settings: the lists were invisible although the draw sequence was identical to the Eden's (same index counts, same order).
- Equipment and System tabs: wrong sprites (to be rechecked after the fix; the System rectangles may be a separate VFX issue).

## Cause (proven for the loading screen)

Unity's NVN backend writes dynamic geometry (UI meshes, TMP text, sprites) into a CPU staging ring and then emits
`nvnCommandBufferCopyBufferToBuffer(cmd, src, dst, size, flags)` to move it into the real vertex/index buffer
(`main_00D31B84`, `gen/main/code_274.cpp:11111`; e.g. size 0x260 = 8 vertices x 76 B, 0x18 = 12 indices of 2 B, source
rotating over 6 ring slots). The runtime had no implementation: the call fell into `trace_stub` (`nvn_trace.cpp`), which
logs and returns without copying. The destination kept its first contents.

Why only 2D: a 3D mesh is static and uploaded once at load time; UI, text and sprites rewrite their buffers every frame.

Evidence (tmp_indices_manual snapshots, Eden dump `f2944`):

- The correct TMP text ("LOADING", uv0.w = 0.75, colour b75414ff, position 1513.2,-1023.2 = Eden eid 129) is present in the
  vertex buffer at vertices 56..91; the bad frame's draws read base vertex 16 and 20, which hold stale sprite quads.
- The 12160-byte vertex buffer had the same md5 (a73654fe) in 7 runs/frames: a buffer that is never rewritten.
- The first frame is right, the following ones are wrong: initial contents written once, later copies lost.
- `grep CopyBufferToBuffer` over `runtime/`, `games/`, `docs/` and the Codex and Odyssey branches: no implementation anywhere.

## Fix

In `trace_stub`, for the game id `castlevania` only (`NX_CASTLEVANIA_BUFFER_COPY=0` turns it off): resolve the source GPU
address to host memory (`pool_at_gpu`, `pool_host`), and record `Cmd::UpdateUniformBuffer` with `a[0] = dst`, `a[1] = size`
and a blob holding the source bytes read AT RECORD TIME (the ring is rewritten by the CPU afterwards; limit 16 MB). The
replay (`nvn_draw_state.cpp`) already writes such blobs in order, with `dedup_invalidate` and `written_cpu_write`.
No new command, no Vulkan work, no shared header edit.

## Verification

- PC, scripted new game, snapshots at presents 2400/3000/3600/4200: the loading screen shows the ornate artwork with
  "LOADING" and the icon at the bottom right; the cutscene and the Trevor dialogue box ("Rose...") are right.
- `nvn_health.py`: 0 of 1,767,619 draws without program/pipeline, 0 unknown handles, no crash, 55 fps. The "long wait"
  (thread 51, WaitSynchronization) report also appears in runs before the fix.
- Not yet checked: Settings lists, Equipment, System, Evil Empire logo, Android build.

## Limits and next steps

- A source written by the GPU (VFX Graph compute) would be copied with stale CPU contents because the source is read at
  record time. If a defect remains in the System tab particles, copy at replay time for those sources (see
  `nvn_written.cpp`).
- The four draws "no program (no shader stages bound)" in the Equipment snapshots (VFX particle quads, stride 68) are a
  separate issue (`NX_TRACE_NOPROG=1` tells whether the program is null or unknown).
- Other stubs that appear in the proc log (`IsRecording`, `SaveZCullData`, `RestoreZCullData`, `SetPointSize`,
  `SetConservativeRasterEnable`) had no visible effect; `IsRecording` returning 0 is worth a look.

## Lesson (general, Unity on NVN)

Check which NVN procs fall into the stub (`nvn: first call of nvnXxx` lines): a proc that is only logged is a silent
no-op. Unity's dynamic geometry depends on `CopyBufferToBuffer`; a defect that hits only what changes every frame and
spares what is static points at a lost copy or upload, not at shaders, textures or layout.
