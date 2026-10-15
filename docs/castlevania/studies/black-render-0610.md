# Castlevania menu renders only logo and buttons on black: decision document (2026-10-06)

Scope: study only (no runtime code changed). Build used: `private/castlevania/build/castlevania.exe`, built 2026-10-05 23:55:50,
which is the tree of `ef4f9cd` (committed 23:56:44; `8d53e32` at 23:43 is older, so both are in). `nx_q.log`..`nx_t.log`
(23:57-00:01) are runs of this exe. `nx_t1.log` (23:29, build `b38c392`) predates both fixes and the 7 missing `.spv`
(added 23:32). Own runs (2 of the 3 allowed, 60 s, `NX_GPU=NVIDIA`, headless):

* `studies/r1_tex_fs_zero.log`: `NX_TRACE_TEXTURES=1 NX_TRACE_FS=1 NX_ZERO_DRAWS=1`
* `studies/r2_cmd_drops.log`: `NX_CMD_DROPS=1 NX_NVN_LISTS=1`

## 1. Executive summary

What the two "fixes" changed (measured): `ef4f9cd` removed the no-program and no-vertex-shader draws entirely
(`nx_q.log`: `87884 total, 87884 done, 0 no program, 0 no vertex shader`; was `75439 total, 48604 done, 7103 no program,
19732 no vertex shader` in `nx_t1.log`). The 7 shaders without SPIR-V are no longer missing (see H3). The picture did
**not** become the real menu: `shot8_55s.png` (nx_q run) shows only a dim ornate card with a "Start" button on pure black;
`shot9_*` is fully black. So the remaining cause is elsewhere.

Ranked causes:

| # | Cause | Confidence | Fix cost |
|---|---|---|---|
| 1 | **Command lists are dropped before they are submitted**: our command-memory usage estimate saturates, then every list of a command buffer "overlaps" the previous one and erases it (`nvn_cmd.cpp:248-264`). 62-77% of submitted handles are unknown. Unity registers `SetMemoryCallback`, which the runtime never calls | 70% that it explains the missing draws; 55% that it alone brings the background | 2-4 h |
| 2 | A second, separate defect hidden behind #1 (translated-shader/driver-constant problems, e.g. `drawParameters` vertex shaders and VFX particle pairs that never produce a pixel) | 20% | 4-8 h |
| 3 | Large background texture(s) never created or never sampled (Addressables streaming/IO, ASTC path) | 15% | 2-6 h, needs a trace first |

Disproved or weak: separate texture/sampler handles (implemented and working, H2); the 7 shaders (already fixed, H3);
"empty descriptor sets skipped" (not texture misses, H2); render-target/blend (H4: low).

Recommended order (hours): step 1 (0.5 h) one diagnostic counter in `CommandBufferEndRecording`; step 2 (1-2 h) stop
estimate saturation from dropping unsubmitted lists; step 3 (0.5 h incremental build `nvn_cmd.cpp` + 1 run + screenshot);
step 4 only if still black: draw-level trace of the last frame (H5/H7).

## 2. Hypotheses

### H1. Lists dropped by the overlap rule before submit (rank 1)

Symptom <-> mechanism: Unity records one small list per batch (about 40-70 commands, 1-3 draws: `r2` `nvn list: end ...
handle 20001: 42 cmds, 3 draws ... 0 calls`), rotating over a handful of command buffers (`594df04d58`, `5948a90678`,
`5912d82f28`...), and **submits the handles directly** (`0 CallCommands`). Logo and buttons survive only when their
list is still live at submit; the background, panel and scenery lists are the ones lost.

Evidence for:
* `nvn draws: 192766 recorded, 87884 replayed` (nx_q, 46%); `148743 / 75439` (nx_t1, 51%). Marios had recorded ≈ replayed.
* `nvn: 32768 handles submitted, 25378 unknown` (r2, 77%); `nvn: 7168 handles submitted, 4456 unknown` (nx_t, 62%).
* `nvn: handles: 1079 live, 3648 queued, 43977 dropped by overlap, 0 with their pool, 0 by the safety net` (r2): the
  drops are all the overlap rule; `0` cross-pool drops (`grep 'dropped by list'` = 0 lines), so the clashes are inside one pool.
* Early unknown handles are `0x312, 0x316, 0x31b, 0x320, 0x325` (every 5th handle, same as the 5 rotating command buffers):
  one command buffer's successive lists replace each other.
* Mechanism in code: `nvn_cmd.cpp:43-45` `used()` clamps usage to `size-64`; `:202-205` `start = command_memory +
  command_base`, `end = max(command_memory + command_base, start+1)`; once `command_base` reaches `size-64` every
  following list gets the same `[start,end)` and `:248-264` erases the previous handle from `g_handles`. Only
  `AddCommandMemory` (`:151-158`) resets `command_base = 0`. A real driver, when memory runs low, calls the callback
  registered with `nvnCommandBufferSetMemoryCallback` (OutOfCommandMemory) and the game supplies fresh memory. The runtime
  has **no** implementation (grep: nothing in `runtime/src/nvn`), only the generic trace (`nvn_trace.cpp:74`:
  `nvn: first call of nvnCommandBufferSetMemoryCallback (lr main+d2db8c)` and `...CallbackData (lr main+d4ee40)`).
  The 16 bytes per command estimate (`kCommandBytes`) is also only a guess.
* Precedents: DEBUG.md #26 (lists lost to handle limits, characters never drawn), DEBUG-2 #77/#90/#91 (overlap/safety-net
  drops, map "black wedges").

Evidence against / unknown: not proven that the background lists are among the dropped ones; the dropped count
(44k lists) is large but no per-list content was inspected. The `explain_handle` text (`nvn_cmd.cpp:548`) is only printed
for `CallList` (`nvn_replay.cpp:74`), never for submits, so `NX_CMD_DROPS=1` told nothing here.

Cost to verify: log-only after a 5-line edit (see step 1). Cost to fix: `nvn_cmd.cpp` only (see section 4). Risk
for Wonder/Odyssey/Hades: the change must apply only after saturation, which never happens for them (their overlap
logic is documented as working), so keep behaviour identical below saturation. Low-medium risk; gate with an env switch
at first (`NX_CMD_ESTIMATE_OLD=1` restores).

### H2. Separate texture/sampler handles; "empty descriptor sets skipped" (rank low, mostly disproved)

* The runtime implements them: `nvn_objects.cpp:699-700` (`GetSeparateTextureHandle` = `id & 0xFFFFF`;
  `GetSeparateSamplerHandle` = `(id & 0xFFF) << 20`), `nvn_binds.cpp:77-90` (record kind 1/2), `nvn_draw_state.cpp:66-68`
  (`sep_textures`/`sep_samplers`), `nvn_sets.cpp:628-631` (combine `tex & 0xFFFFF | smp & 0xFFF00000`). That is the NVN
  definition (combined handle = texture id | sampler id << 20), so the composition is right.
* `empty descriptor sets skipped` is **not** a texture miss: `nvn_sets.cpp:593-596` counts, per draw, the null entries
  among sets 0..3 of `d.sets[4]` that the program layout does not use (sets 0 buffers, 1, 2 textures, 3 images).
  `240 skipped / 120 draws = 2 per draw` (first window), `3754/2986 draws` later: about 1-2 unused sets per draw. Texture
  resolution is counted by `texture handles: N from the submit's cache, M looked up` (`:702`), which is a cache hit rate.
* Textures do resolve: `shot8_55s.png` shows the card's gold frame, sun and "Start" button (textured, alpha-blended),
  and `nvn passes: textures not ready: 4 no image` in a 60-frame window (`r1`: 63 no image, 4 not uploaded over the run)
  is a small residue, not 100%.
* Residual risk: `HandleSlot` lookup for ids registered after the pool's `RegisterTexture` of a recycled slot (DEBUG #50);
  the "63 no image" count is worth one `NX_TRACE_DRAWS` check (H5).
Cost to verify: log-only (already done). Fix: none needed.

### H3. The 7 shaders without SPIR-V (resolved)

* Runtime hash: `shader_hash(code, c.code_size) = sha1(code[0:code_size])[:16]` (`nvn_shaders.cpp:100,254`); looks for
  `spirv/<hash>.spv`.
* Root cause of the 7 misses: each is a **0x100-byte-shorter prefix** of a shader that `unity_shaders.py` extracted (e.g.
  `19b6fd6cc9101322`: runtime code_size 0x1700, extracted `27ace8a78ad10c51` 0x1800 with identical first 0x1700 bytes;
  likewise 2ad7.., 7fa7.., 91f1.., c22a.., d97a.., e07100..). I verified byte-prefix equality for all 7 against
  `shaders_extracted/code_*.bin`. The Unity blob stores the code with `const_off` rounded up one 0x100 block more than the
  driver's control section says for these variants, so extractor hash != runtime hash.
* Already handled: `spirv_miss/` holds the 7 translations (6 vertex, 1 fragment, all `ok`) and `spirv/` has all 7 `.spv`
  since 23:32; the later runs show `0 no vertex shader`. Remaining to-do (cheap, 0.5 h): make `unity_shaders.py` also emit
  the hash of the control-section-derived size so a rerun never misses (the 7 were found by `NX_DUMP_SHADER_MISSES`).
* But see H6: 5 of the 7 are used by VFX pairs that produce no pixel.

### H4. Render targets / final composition / blend / sRGB (low)

* `8d53e32` (targets persist between submits) and `ef4f9cd` change which program binds, not the presented target. The
  card shot shows the compositing chain works end to end (colour, alpha, final blit). The menu is dim because the art is
  dark (card with low alpha) and because the full-screen layers are absent, not because of gamma (the logo in
  `docs/media/castlevania/01-main-menu.png` has the correct saturated orange).
* Not verified: clear colour / depth (`NX_TRACE_DRAWS` prints `clear ... to r g b a`). Cost 1 run. Risk none.

### H5. Background art textures not created/uploaded (medium-low)

* Menu art is a 1920x1080-class illustration plus panel frame; GPU sampled images at the end of nx_q: `compressed 4/27,
  other sampled 79/28 MB/count` (about 28 textures, 83 MB total), nx_t1: `31/15 MB`. A 1080p RGBA8 texture is 8 MB, so
  one is possible but not proven. `r1`: `ASTC decoded on the CPU: 1 textures, 0.3 MB, 0 invalid blocks` (the driver lacks
  `textureCompressionASTC_LDR`, so ASTC is CPU-decoded: an alert for big art, 0.5 ms for the small one, but 1080p ASTC
  on the CPU would take 50-200 ms: acceptable). BCn textures go through `compressed N/M` (4 MB/27).
* Streaming: `r1` with `NX_TRACE_FS=1` opens 1818 bundle files at boot (Addressables opens them all), so the file layer
  is exercised; whether the menu art bundle is read cannot be told from OpenFile alone.
* Test (log-only with existing switches, 1 run not executed): `NX_TRACE_TEXTURES=1` already ran in `r1` but this build
  printed nothing for that variable (no `nvnTextureInitialize` lines were found by my greps), so the switch may be
  stale in this build; verify with `NX_TRACE_DRAWS=<last frame draw>` that lists sampled textures with sizes.
* Fix cost 2-6 h, depends on finding; risk low.

### H6. Draws that never produce a pixel (medium-low, possible second bug)

* `r1` `NX_ZERO_DRAWS=1`: `4 of 14 shader pairs produced no pixel` per 300 frames: `1798 x 7fa765aa.. cfadb08a..`,
  `894 x 2ad7e251.. d465c3b4..`, `708 x 91f1228b.. b1b2c40d..`, `263 x e07100d4.. eb83e302..` (and d97a.. fc2c051a..).
  These fragment shaders are `RedWine/Gradient Mapping/VFX/VFX_GradientMappingVFXParticleUnlit` (manifest.tsv): menu dust
  particles (`T_UI_MainMenu_Dust_Particle`), plausible as invisible at the given alpha, but all six vertex shaders use
  `drawParameters` (results.tsv column "draw_time_queries": base instance / draw id fed by the driver) which the
  runtime must supply (c[1] driver constants). A wrong base instance gives degenerate quads and exactly "zero samples".
* This does not explain the background (particles), but is the first thing a re-trace would show if H1 is fixed and
  particles stay absent. Cost 3-6 h (DEBUG.md #63-#64 approach); risk Wonder/Odyssey low if only for the VS path used by
  Unity.

### H7. Other (depth/stencil, scissor/viewport, SRP batcher cbuffers, alpha, URP 2D camera)

* No direct evidence. `0 no pipeline`, `0 no indices`; the card renders, so viewport/scissor are valid for UI. A zeroed
  SRP-batcher cbuffer would collapse a quad (the same "zero pixel" symptom as H6). Check last with
  `NX_TRACE_DRAWS` + `c[1]` contents (switch prints fragment `c3`).

### H8. Hang at ~60 s (not the same cause, probably)

* End of `nx_t1.log`: main thread in `nn::os::AcquireSemaphore` (sdk+13c83c) with a worker waiting a condvar and another in
  `TimedWaitEvent`; that is a loader/job-system wait and appears after frame 3078. The runs here are killed at 60 s and
  did not reach it each time. It looks like the main thread waiting for a worker that needs a drained queue; possibly a
  consequence of H1 (the game's frame-fence/jobs wait on GPU work completion; lost lists never signal a fence). Treat as
  "re-check after H1", no work now.

## 3. Decisive tests

| Test | Result |
|---|---|
| T1 (executed, `r2`): `NX_CMD_DROPS=1 NX_NVN_LISTS=1`; are unknown handles overlap drops? | 43,977 lists dropped by overlap, 0 cross-pool, 0 safety net; 77% of submitted handles unknown; pattern every 5th handle: supports H1 mechanism (same command buffer, same pool). Does not prove which draws are lost |
| T2 (executed, `r1`): `NX_ZERO_DRAWS=1 NX_TRACE_FS=1` | 4/14 VFX pairs produce no pixel (H6); bundles opened at boot, no per-file proof (H5) |
| T3 (not run, needs a 5-line edit to `nvn_cmd.cpp:248-264`): log `start/end/size/command_base` of the first 20 overlap drops, with the cb | accept H1 if `command_base == size-64` for them (saturation); reject if bases are small (then Unity truly reuses memory and lists were never submitted in time) |

## 4. Plans

**Plan A (recommended, 3-5 h)**: fix H1.
1. `nvn_cmd.cpp` `CommandBufferEndRecording`: add a diagnostic for the first N overlap drops (cb, size, base, start, end).
2. Implement the saturation fix: keep a per-command-buffer **virtual** usage counter that grows without clamping for the
   region key (`start/end`), while `memory_query` (`:169-181`) keeps returning the clamped values to the game. A drop then
   happens only after `AddCommandMemory` resets the base (the genuine "recorded over" case). Alternatively, implement
   `nvnCommandBufferSetMemoryCallback(Data)` and invoke the guest callback when the estimate hits the size (more faithful,
   needs a guest call from the host thread: higher risk). Choose the virtual counter first.
3. Cap `g_regions`/`g_handles` growth: already protected by the `kKeepHandles` safety net (`nvn_cmd.cpp:79`).
4. Incremental build (`ninja -C private\castlevania\build castlevania`: one TU, minutes), run 60 s, screenshot.
5. Regress Wonder/Odyssey/Hades by a short run each (`handles: ... dropped by overlap` must not change).

**Plan B (parallel, 2 h, no risk)**: extend `unity_shaders.py` to emit the control-derived-size hash (H3), re-run
`NX_DUMP_SHADER_MISSES`; add a switch-gated `NX_TRACE_DRAWS` last-frame trace for H5/H6/H7.

**Plan C (if A leaves the background missing, 6-12 h)**: trace the menu frame draw by draw (textures, sizes, `c[1]`),
fix `drawParameters` (H6) and any texture/ASTC issue (H5).

Done criterion: a 60 s screenshot similar to `private/castlevania/ref/pc-main-menu.png`: full-screen Notre-Dame
illustration, dark gold-framed panel behind the buttons, larger bright selected button, `handles submitted ... unknown` near 0
and `recorded ≈ replayed`.

Not worth doing now: audio (`NX_MUTE`), performance, gameplay/input, the 60 s hang (re-check after A), FSR.

## 5. Open questions

* Do the Unity lists ever submit before the next list of the same command buffer ends? (T3 answers.)
* Is the real driver's per-command size (16 bytes assumed) close to Unity's chosen command memory size? The first
  `AddCommandMemory` sizes for Unity buffers are not logged.
* Which bundle/texture is the menu illustration, and is it ASTC or BCn at 1920x1080? (catalog internal id not found by
  name search; needs the scene prefab.)
* Why does the "Start" card screen appear in the nx_q run while earlier builds showed the "New Game/Saves" menu: input
  timing of the screenshot script, or a different first screen?
* The `NX_TRACE_TEXTURES` output was empty in this build (checked by grep only): confirm the switch.

## 6. Result (2026-10-06, plan A applied and tested)

* **T3 confirmed H1.** `NX_CMD_ESTIMATE_OLD=1 NX_CMD_T3=1`: the first overlap drops are all `cb 5912d82f28 size 524288 base
  524224 (size-64 = 524224)`, new and old region `[10567ffc0,10567ffc1)`: usage saturated at size-64 (512 KB command memory),
  every following list of that command buffer erased the previous one.
* **Fix** (`nvn_cmd.cpp`, commit 987e365): a virtual usage counter `command_virt` without the clamp is the region key; a
  list past the end of the memory really added gets no region (nothing to overlap), `memory_query` still returns the
  clamped values, `AddCommandMemory` resets it. Default on only when `game::kInfo.id == "castlevania"`;
  `NX_CMD_ESTIMATE_OLD=1` restores the old rule, `NX_CMD_ESTIMATE_NEW=1` turns it on for other games (Wonder/Odyssey/Hades
  take the old branch, identical by construction; no regression run done, see pending). The `SetMemoryCallback`
  implementation was not needed.
* **Numbers** (60-75 s window runs, RTX 3050): handles submitted/unknown `12288/0 ... 41984/0` (before 62-77% unknown);
  dropped by overlap 0 (before 43,977); draws `186,776 recorded, 202,691 replayed` (before 192,766 / 87,884; replayed
  includes lists called several times); 51-58 fps.
* **Picture:** at 30 s `docs/media/castlevania/02-title-background-after-cmd-fix.png` shows the Notre-Dame/moon background,
  the gold-framed card panel with the sun and the "Start" button (before: logo and buttons on black). Remaining versus
  `ref/pc-main-menu.png`: it is the title screen (card + Start), not the list menu (New Game / Saved Games ...); darker overall;
  no logo. Nothing presses Start (no input script in the run).
* **New blocker: the hang.** About 45 s in (`hang: no frame for 5 s after frame 1910`) the main thread waits forever in
  `nn::os::AcquireSemaphore` (called from `main+84e100`, caller `main+84f0f0`); all ~20 job workers (`main+8b3468`) idle
  on their semaphores, thread 54 waits an event in `nnMain+87a4`, thread 55 a timed semaphore (`main+5bc3bc`). The last
  presented frame stays on screen forever: a transition frame with garbled text glyphs (a font atlas drawn wrong, white
  box, tilted gold card segments), `03-frozen-frame-after-hang.png`. It is the same hang as `nx_t1.log` (frame 3078), so
  it is **not** caused by H1. Presumably the game waits on something (async loading of the next scene, a readback or a
  fence) that never signals; the garbled frame may also be a second rendering defect (font atlas) of the transition.
* **Plan B**: the premise was a little off. `unity_shaders.py` already hashes the control field `+0x704`, the same one the
  runtime reads; for the 7 the game binds a variant whose field is 0x100 smaller than the extracted block with the same
  prefix (not a rounding of `const_off`: only 1 of 7 matches that rule). The tool now writes `aliases.tsv` (sha1 of
  `code[:size-0x100]` -> canonical) for each distinct block (3,737 aliases; the 7 requested hashes are all in it,
  checked by a rerun into a temporary folder) and all 7 `.spv` exist in `private/castlevania/spirv` (translated from
  `NX_DUMP_SHADER_MISSES`). The translation of an alias is not automatic.
* **Next:** (1) the hang: find what the main thread waits on (`main+84e100`; semaphore address, who posts it; the event
  of thread 54); (2) a scripted Start press (`NX_INPUT_SCRIPT`) to reach the real menu and compare with the ref; (3) the
  font glyphs of the transition frame; (4) Plan C only if the menu still misses layers.
