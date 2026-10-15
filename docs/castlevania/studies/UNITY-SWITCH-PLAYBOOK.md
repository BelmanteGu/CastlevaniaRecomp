# Porting a Unity IL2CPP Switch (NVN) game with the recompilation pipeline: what we learned

First port: Castlevania: Belmont's Curse Demo (Unity 2022.3 IL2CPP, NVN 19.3.16, SDK 19), branch `feat/castlevania`, 2026-10-05/06.
Organised by symptom -> cause -> fix -> how to diagnose. Commit ids are in the `feat/castlevania` history. This file is updated every round;
add new rows to the table first, then a paragraph if the story needs one. Study notes: `docs/nvn/castlevania-studies/`, journal:
`docs/nvn/DEBUG-2.md`, game notes: `docs/nvn/CASTLEVANIA.md`, switches: `docs/nvn/SWITCHES.md`.

## 0. How to work (the method)

1. Make the symptom measurable first (a log counter, a health report, a snapshot, a number), then ask WHERE before WHY.
2. Study before fixing: one hypothesis table (ranked, with a test that decides each), then the cheapest decisive test. Many 'fixes' of this
   port were found by instrumentation that took an hour and saved days (the memory leak: 4 instrumentation steps, one 3-line fix).
3. Every fix sits behind the game id or a switch; generic code only gets additive changes; keep the other games' behaviour byte-identical.
4. Use an oracle when one exists: the PC build of the same game + RenderDoc (shader/texture/render-target NAMES per draw), the Android build,
   the earlier game's solution to the same NVN problem.
5. Build with the Visual Studio ninja only (`. .\dev.ps1`); the WinGet ninja in PATH rewrites the build log in an incompatible format and the
   next build recompiles all ~1,800 generated units (35+ min). Never edit a common header or CMakeLists.txt without budgeting a full rebuild.

What comes out right vs wrong (our experience):

| Comes out right | Goes wrong |
|---|---|
| a counter + a table of categories before any theory | fixing the first plausible suspect (GC off was blamed for a leak it did not cause) |
| a decisive test per hypothesis, written down before running | many unrelated switches at once |
| classifying a tool's warnings (false positives list) | treating every SUSPECT line as a bug |
| resolving addresses with a linker map (`/MAP`) | guessing from raw `exe+RVA` frames |
| reading the other game's notes for the same symptom | re-deriving NVN semantics from scratch |

## 1. Symptom -> cause -> fix -> diagnose (table)

| # | Symptom | Cause | Fix (commit) | How to diagnose |
|---|---|---|---|---|
| 1 | Cannot extract / run | NSP + keys; 4 modules (rtld, main, sdk, subsdk0) | extraction notes in CASTLEVANIA.md | `nstool`; module list in `main.npdm` (VAMM, stack sizes) |
| 2 | Recompiler rejects or mis-emits code | NEON instructions earlier games never used (`sqshl`, `sqabs`, `saddlv`, `bfc`, `umnegl`, `sli`, `sri`, `addhn`, vector `rbit`...) | `recomp/emit_sat.py`, `emit_int.py`, `nx::sqshl` (b-series commits) | `difftest` (unicorn) must be clean per new instruction |
| 3 | Pointers in the data segment stay module-relative | `DT_RELR` (tag 36) packed relocations (625k) | 671a325 `recomp/nso.py` | static pointers (port name 'lm') wrong at run time |
| 4 | A function that does nothing calls itself | FDE of size 0 (folded functions) bounded the function | 37a1d5f | self-call in the recompiled output |
| 5 | `goto` to an undeclared label | jump table whose target lies in another function | `recomp/emit.py` falls to indirect call | compile error in generated code |
| 6 | `svcGetInfo` 24/28, `GetFreeSpaceSize` null | firmware 18+ svc types; SDK fs adapter null | b91682c, b38c392 | unhandled svc / null call in the log |
| 7 | Shaders unknown (no `.spv`) | Unity embeds Maxwell code in `Shader.compressedBlob`, not in a `.nsp` shader cache | 3311d46 `tools/maxwell/unity_shaders.py` extracts code+control; Ryujinx translator offline -> SPIR-V | `nvn: shader <hash>: no .spv` in the log |
| 8 | 7 (later 7 more) shaders still missing | the game binds a variant whose code size is 0x100 less than the extracted block (same prefix) | `aliases.tsv` (prefix hash 0x100 shorter) + `NX_DUMP_SHADER_MISSES` + translate with `spirv_harness` | grep `no .*\.spv`; skipped draw 'no vertex shader' in the snapshot |
| 9 | Menu: only logo and buttons on black; 77% of handles unknown | Unity registers `SetMemoryCallback` (never called) so every list got the same command-memory region and erased the previous one | 987e365 usage without clamp (`command_virt`), only for this game | `nvn: handles:` line, health 'unknown handles' |
| 10 | 10% of draws have no program | Unity binds null to geometry/tess/compute after every program bind; it cleared the real program | ef4f9cd null BindProgram of unused stages ignored | `NX_TRACE_NOPROG` |
| 11 | Targets empty at the start of each submit | render targets persist between submits on hardware | 8d53e32 (`NX_TARGETS_FRESH=1` = old) | draws 'sample before written' |
| 12 | Freeze after the title (main thread waits on a semaphore) | lost wake-up: the guest mutex word was released before the condition variable's 'has waiters' word was set; the SDK skips the svc when `*cv == 0` | d075c3b | thread dump (`hang:` report), disassembly of `Signal` in the sdk |
| 13 | Crash 0xc0000005 at the first present | Boehm GC ran without stop-the-world svcs (0x32/0x33) and `setjmp` did not save x19-x28 | 2ff0fd3 STW, 1e0d7c3 setjmp, 0448910 `GC_DONT_GC` default | study crash-0510.md; GC svc counters |
| 14 | Image far too dark (ref^2.2) | window textures are RGBA8_SRGB, blitted into a UNORM swapchain | 3600336 sRGB swapchain for this game | luma of a dump vs the PC reference |
| 15 | Log flooded (3,300 'missing import' lines/min) | unresolved profiler/TLS imports | b17608e silent no-ops | log size per minute |
| 16 | Fatal at the first managed exception | the sdk libunwind cannot unwind lifted code; Unity catches IL2CPP exceptions in `il2cpp_runtime_invoke` | 86c6a6c (page-aligned .text/.rodata so `nn::ro::GetExceptionInfo` works) + 7705056 option D+: HLE `__cxa_throw` + wrapped invoke, recompiler `--hook-wrap` | `NX_WRAP=__cxa_throw` logs class/message/frames |
| 17 | Abort in `nn::movie::Decoder` (cutscene) | libmovie opens nvdrv (`NvRmChannelOpen`, `nv::IsCapableNoVsyncForDebug`), not emulated | e0f37d3 video stub (Extractor reports no tracks, `VideoController.Update` raises the events) | abort frames; `PlayVideo` in the il2cpp dump |
| 18 | Memory 2.4 -> 9 GB in 150 s | command lists never dropped (Unity submits each once; the overlap rule has no region with #9) | 2ab49e6 keep 8192 live lists for this game | `NX_HEAP_TRACE=1`, `nvn: handles:` line, memory table |
| 19 | Black water bands / dark boat | Ignored buffer-to-texture uploads; device requests 0..1 depth, pipeline forces -1..1 | Castlevania staged RGBA8 copies and device depth mode (780fb2d, 4e38bda) | Same-build Eden oracle; exact LUT RGB comparison; see water-0610.md. PC reflection absence was not the cause |
| 20 | UI quad stretched (loading, Settings) | Same cause as 23: the dynamic UI vertex/index buffer kept its first contents, so quads were stale ones (not a uGUI sprite-fit problem) | 92c2143 (see 23) | PC vs our draw quad sizes; the correct vertices were in the buffer, at other vertex offsets |
| 21 | TMP repeated indices / suspicious huge float | Same cause as 23; RGBA8_UNORM misread as float was a false alarm | 92c2143 (see 23) | Decode declared formats, compare full CPU upload; the vertex buffer md5 was constant across runs; see tmp-indices-0610.md |
| 22 | Boat dialogue around 29 FPS | Replay executes inline on the guest render thread | Dedicated replay default for Castlevania (0744780), validated at 55.9 FPS | Compare the same scene before capture stalls; inspect water/UI/geometry and peak memory; see performance-0610.md |
| 23 | All 2D wrong (UI, TMP text, sprites, loading screen, lists), 3D right | `nvnCommandBufferCopyBufferToBuffer` was a logging stub: Unity writes dynamic geometry to a CPU staging ring and copies it into the real vertex/index buffer, so the buffer never changed after its first contents | 92c2143: read the source at record time, replay as an ordered write (`NX_CASTLEVANIA_BUFFER_COPY=0` = off) | List the `nvn: first call of nvnXxx` stubs; a defect that hits only what changes every frame points at a lost copy/upload; hash the vertex buffer across frames; see copybuffer-0610.md |

**Cross-platform audio diagnostics.** Confirm the actual `audio:` backend in the log before comparing muted runs; Android now honors opt-in `NX_MUTE` (e0b9559). A config switch without a host implementation is not a valid control test.

## 2. Paragraphs worth keeping

**Extraction and recompilation.** Four modules (rtld is not recompiled). `main` is huge (20.7 M instructions, 401k functions, ~9.5 min and
5 GB to recompile). Always regenerate with every hook (`--hook-wrap 0x558490`, the `il2cpp_runtime_invoke` body) or the build will not link
(`nx_hook_main_00558490` undefined). New instructions are caught by the recompiler's unknown-opcode list; each gets a difftest case.

**Shaders.** Unity on Switch ships Maxwell binaries inside the shader blob; `unity_shaders.py` extracts (code, control) pairs and writes
`manifest.tsv` and `aliases.tsv`; `spirv_harness` (Ryujinx translator + our patches: else-if, FMZ, NaN) emits `spirv/<hash>.spv` and
`results.tsv`. The runtime hash is `sha1(code[:control+0x704])[:16]`. Missing ones appear as `no .spv` lines; the miss-dump + harness loop
takes minutes. Build the harness with `dotnet build ... -o <dir>`, run `<dir>\spirv_harness.exe code ctrl -o x.spv`.

**Command lists.** NVN command buffers record into game memory; the runtime keeps each list by handle until it is overlapped by a newer one
(same GPU bytes) or the safety net drops the oldest. Engines differ: Wonder replays lists for minutes (keep them), Unity re-records and
submits once (keep a few thousand). Always watch `nvn: handles: N live, X dropped by overlap, Y by the safety net` and the process memory.

**Render targets and passes.** Targets persist across submits; a texture sampled before it is written in the frame is often by design (URP
depth copy after the opaque pass). The 'sampled before written' and 'all zero' suspects are mostly false positives on Unity (dummy textures
for undeclared slots, default white/black).

**Kernel.** Unity is built from nn::os semaphores and condition variables; ordering of the two guest words in `WaitProcessWideKeyAtomic`
matters. Freezes with all workers idle and the main thread in `AcquireSemaphore` = lost wake-up until proven otherwise.

**GC.** Boehm inside the game is stock (strings `GC_DONT_GC`, `GC_MAXIMUM_HEAP_SIZE`, `GC_FREE_SPACE_DIVISOR`, `GC_FULL_FREQUENCY` are honoured
through `set_guest_env`). With the GC off the guest heap is flat in the cutscene (1.4 GB); `NX_GC=1` frees ~290 MB and ran 2 minutes without a
crash, object lifetime not validated. Keep it off unless the guest heap grows in long play.

**Exceptions.** No C++ unwinder: a host `try/catch` around `il2cpp_runtime_invoke` (wrapped function) turns `__cxa_throw` into a host throw; the
host stack mirrors the guest call chain. Limits: `finally` blocks of skipped frames do not run; throws on threads without an invoke frame abort.

**Video.** The decoder needs nvdrv. Until nvdec is emulated, stub the track query and the controller events (clip not decoded, no audio).
Check `SequenceStepVideo` style direct `Play` paths for other clips.

**Memory.** The guard counts private bytes (guest commit + host heap + driver). Split by category: `memory:` line (commit per guest region,
Win32 heaps), `NX_VK_MEMTRACE`, `NX_HEAP_TRACE` (call stacks of live blocks; resolve with a linker map: relink to a scratch exe name with
`/MAP`, the layout is identical), external `tools/memrun.ps1` (working set / private bytes per N s).

**PC + RenderDoc as an oracle.** `tools/rdc_dump.py` (qrenderdoc python) dumps every draw: shader name, render target name, texture names and
formats, first vertices. Group by shader and render target to find which pass makes an effect, then check our side (pass list in
`snap.txt`, render-target classes in the `gpu memory` line).

## 3. Tools and switches

| Tool | Use |
|---|---|
| `tools/run_castlevania.ps1`, `tools/shot_castlevania.ps1` | run N seconds headless/window; window screenshots |
| `tools/memrun.ps1 -Seconds N -Log f` | process memory every 10 s while the game runs headless (env `NX_MEM_LIMIT_GB`) |
| `tools/nvn_health.py log` | verdict: draws, handles, textures, crash, hang, speed |
| frame snapshot (numpad `*`/F9, `NX_SNAPSHOT_AT`, `_STEPS`, `_STEP_FROM`, `_SKIP`, `_LIGHT`) + `snap_report.py` | every draw of one frame: state, textures as PNG, uniforms, suspects |
| `tools/rdc_dump.py` | PC RenderDoc captures to JSON |
| `NX_WRAP=<sym>`, `NX_WRAP_FRAMES`, `NX_THROW_DUMP` | log guest calls / exceptions |
| `NX_TRACE_QM` | svcQueryMemory (volume warning) |
| `NX_HEAP_TRACE`, `NX_VK_MEMTRACE`, `NX_KEEP_HANDLES` | memory work |
| `NX_INPUT_SCRIPT="15:A:1;30:A:1;..."` | reproducible input |

## 4. Checklist for the next Unity/Switch game

1. Extract (keys, nstool), list the modules and `main.npdm`; recompile sdk, subsdk0, main with all hooks; difftest clean.
2. Build with the VS ninja; first run: look for unhandled svc, missing imports, unknown handles.
3. Shaders: run `unity_shaders.py`, translate, then `NX_DUMP_SHADER_MISSES` -> translate -> repeat until `no .spv` is 0.
4. Command lists: check `handles:` (unknown%, overlap drops) and memory after 2 minutes.
5. Kernel: if it freezes, thread-dump and test the cv/mutex ordering.
6. GC: leave `GC_DONT_GC=1`; measure the guest heap; STW support is there if needed.
7. Exceptions: confirm wrapped invoke catches the first managed exception.
8. Video: expect the nn::movie abort; stub it.
9. Colour: compare luma with a PC reference (sRGB swapchain).
10. Memory budget: `memory:` line, `memrun.ps1`, a 5-minute run under the target limit.
11. Visual: snapshot + classify suspects, then compare with the PC build in RenderDoc by pass/shader/render-target names.
12. Record each finding in DEBUG-2.md and add a row here.

## Unity UI size defects (Castlevania, parked 2026-10-06)
Before chasing the CPU float path, diff the platform bundles: a UnityPy dump of all RectTransform/Canvas/CanvasScaler of the same prefab on both platforms (script pattern: iterate `env.objects`, print path + anchors/size/pivot) is equal in minutes and rules the asset out. Compare against the PC RenderDoc draw of the same element by texel-to-unit scale (quad size / UV box in texels) to see if the error is uniform (font scale) or per-element (layout). Pending: TMP font asset FaceInfo check.
