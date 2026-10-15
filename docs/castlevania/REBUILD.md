# The loss and the rebuild (2026-10-14/15)

This file is the precise account of how the Castlevania source was lost and how this repository rebuilds it. The other
files in this folder (`PROGRESS.md`, `BUGS.md`, `HOWTO.md`, `OPEN.md`, `studies/`) are copied unchanged from the
project log (`castlevania-recomp-log`): they describe the **original** port of 05/10-08/10, and the commit ids, branch
names, file paths and PowerShell commands in them refer to the lost `SwitchGamesRecomp` branches, not to this repository.

## 1. What was lost

The original port lived in the `SwitchGamesRecomp` repository on two local branches, worked on Windows (RTX 3050) and a
Galaxy S23:

| Branch | Content | Pushed? |
|---|---|---|
| `feat/castlevania` | 05/10-06/10: recompiler changes, kernel/NVN fixes, exceptions, video stub, memory, snapshot tool | no |
| `android/stall-0710` | 07/10-08/10: Android port, `CopyBufferToBuffer`, water, missing shaders, widescreen, FSR 1 + FXAA | no |

Neither branch was ever pushed, and the working trees are gone. Everything that was code (recompiler,
runtime, `games/castlevania/*.cpp`, tools such as `unity_shaders.py`, `nvn_health.py`, `rdc_dump.py`, the frame
snapshot, the Android packaging scripts) has to be written again. The design of each fix is not lost: the project log
records symptom, cause, fix, file, address and switch for every one of them (`BUGS.md`, `studies/UNITY-SWITCH-PLAYBOOK.md`
table rows 1-23, `studies/CASTLEVANIA.md`, `studies/*-0610.md`).

## 2. What survived

| Item | Where | What it gives the rebuild |
|---|---|---|
| Project log (notes, studies, 17 screenshots) | `castlevania-recomp-log` repository, copied here | the specification of every fix |
| Android data pack, **CRC-verified: 7,340 files** (`castlevania-data.index.json`) | `~/Downloads/Castlevania-data/Castlevania Belmont's Curse Demo/` | everything the runtime reads, without the NSP or keys |
| `analysis/{main,sdk,subsdk0}.bin` | in the pack | flat module images (116.6 MB / 12.1 MB / 5.7 MB): the runtime loads them, `tools/flat_to_nso.py` rebuilds NSOs from them for the recompiler |
| `extract/romfs/` | in the pack | the game's RomFS (Unity `Data/`, `global-metadata.dat`, Addressables bundles) |
| `spirv/` | in the pack | 5,397 `.spv` + `results.tsv`: the offline Maxwell -> SPIR-V translation, **including the 11 shaders translated by hand** with `spirv_harness` from miss dumps (7 early, 4 for Settings) |
| `user/save` | in the pack | a played profile (a first run with an empty save never leaves the boot, BUGS #10) |
| `config.txt` | in the pack | the Android settings of the last APK (`NX_HANDHELD=1`, `NX_MEM_LIMIT_GB=3.5`, `NX_PIPELINED=0`, `NX_CASTLEVANIA_BUFFER_TEXTURE=1`, `NX_CASTLEVANIA_DEPTH_MODE=1`) |
| Newest APK | `~/Downloads/Castlevania-options-arm64.apk` | see below |

### What the APK tells (reference only)

The APK is the last build of `android/stall-0710` (widescreen, FSR 1 and FXAA on by default). It is used as a
**reference for names, addresses and log lines**, never as a source of code:

- `libcastlevania.so` (arm64, stripped): the runtime's own log strings survive, so each fix's log line, switch name
  and default can be checked against what the lost code printed.
- about 248 `NX_*` strings: the complete switch list of the lost runtime (water, buffer copy, FSR/FXAA, snapshot,
  exceptions, video stub, display size).
- 15 embedded SPIR-V modules: the FSR 1 (EASU, RCAS) and FXAA 3.11 shader variants built from
  `runtime/shaders/fsr/*.frag` (names and variants: `lin`/`enc`, FP16 `_h`).
- about 40 Java classes: the Android launcher around the native library.

Nothing from the APK, the data pack or the recompiled output is copied into this repository (`private/` is gitignored).

### What was recovered from sibling repositories

| Fix | Source | State here |
|---|---|---|
| Lost wake-up in `svcWaitProcessWideKey` (BUGS #2, playbook #12) | SuperMarioOdysseyRecomp `fc73803` (14/10, written from the freeze study) | **inherited**: base commit `fc73803` (from SuperMarioOdysseyRecomp) |
| `GetFreeSpaceSize` / fs SDK spellings (playbook #6, second half) | Odyssey `3256a43` | inherited (HLE answers "plenty"); not yet exercised by Castlevania |
| FSR 1 (EASU + RCAS in the present pass, `NX_FSR`) | SuperMarioWonderRecomp `runtime/src/nvn/nvn_present.cpp` (`nvn_fsr_spirv.inc`) | **to port**: the Castlevania version replaced the scene blit inside the game's pass (EASU), see `studies/fsr-aa-0610.md` |
| `NX_HOOKS` (the game decides at the top of a recompiled function) | Odyssey `games/odyssey/game.cpp`, `recomp/emit.py` | present in the base; `--hook-wrap` was added next to it |
| Linux host | ported from `platform_mac.cpp` (same structure) | written in the rebuild (`61ce342`) |

## 3. What was redone (commits in this repository)

| Commit | Date | Change | Playbook row |
|---|---|---|---|
| `cf4d2c0` | 14/10 23:42 | Base: the shared Switch runtime of SuperMarioOdysseyRecomp at `4b1db77` (CPU, kernel, services, NVN over Vulkan; Wonder/Odyssey/Hades game folders) | (#12 inherited) |
| `811604f` | 14/10 23:49 | `recomp/nso.py`: `DT_RELR` (tags 35-37) packed RELATIVE relocations, about 622k in Castlevania's `main` (the original notes say 625k). Even entry = address, odd entry = 63-bit bitmap | #3 |
| `82b8d55` | 14/10 23:55 | `recomp/emit_sat.py` (new `SatOps` mixin) and `emit_int.py`: `sqshl`, `sqrshl`, `sqabs`, `sqneg`, `saddlv`, `sli`, `sri`, `(r)addhn(2)`/`(r)subhn(2)`, `bfc`, `umnegl`/`smnegl`, vector `rbit`, `csdb`/`stg` as no-ops, helpers in `runtime/include/nx/cpu.h`; difftest against Unicorn clean on sdk/subsdk0 (the one `stg` report is expected: Unicorn has no MTE). `--hook-wrap ADDR...` in `recomp/__main__.py` + `emit.py` (body emitted as `<fn>_orig`, `<fn>` calls `nx_hook_<fn>`; rejects an address that is not a function start). Jump-table targets outside the function fall to the `default:` indirect call. `recomp/ehframe.py`: size-0 FDEs (folded functions) ignored | #2, #4, #5, (#16 recompiler side) |
| `61ce342` | 15/10 00:02 | Linux host: `runtime/src/platform_linux.cpp` (mmap at fixed guest addresses, pthreads, SDL3 window + SDL Vulkan surface on X11/Wayland, SDL3 gamepad/keyboard/audio, signal crash handler, setjmp/longjmp), `memguard_linux.cpp` (`/proc/self/statm` every 250 ms, `NX_MEM_LIMIT_GB`, default 8), CMake `elseif(UNIX)` branch (SDL3 from `private/third_party/SDL3/install`, Vulkan-Headers 1.4.357, rpath), Linux font paths in `hle_pl.cpp`. `games/castlevania/game.cpp`: game info (16 MiB system resource) and the two wrapped hooks `0x558490`, `0xd37234` as pass-throughs | - |
| `66fd18c` | 15/10 00:07 | `nvn_cmd.cpp`: command memory usage without the clamp as the region key (`command_virt`; `NX_CMD_ESTIMATE_OLD=1` / `_NEW=1`) and 8192 kept lists for Castlevania (`NX_KEEP_HANDLES`). `nvn_state.cpp`: null `BindProgram` of stages without vertex/fragment ignored. `nvn_vk.cpp`: render targets persist between submits (`NX_TARGETS_FRESH=1` = old) and sRGB swapchain (`NX_SC_SRGB`). `svc_process.cpp`: `svcGetInfo` 24 (free thread count, 0x60) and 28 (alias region extra size, 0). `game.cpp`: `GC_DONT_GC=1` through the guest's own `setenv` (sdk symbol) in `after_init`, `NX_GC=1` leaves the GC on | #9, #18, #10, #11, #14, #6, #13 |
| `97b9ecd` | 15/10 00:09 | `games/castlevania/managed_exceptions.cpp`: option "D+" (the wrapped `Runtime::Invoke` at `main+0x558490` saves x19-x30, sp, v8-v15 and runs `main_00558490_orig` in a host `try`; HLE `__cxa_throw` throws a host `GuestThrow` for an `Il2CppExceptionWrapper` when such a frame is active; `NX_NO_EXC_CAPTURE=1` off). `nvn_state.cpp`: `nvnCommandBufferCopyBufferToBuffer` HLE, the source read at record time from its memory pool (up to 16 MB) and replayed as an ordered write; Castlevania only, `NX_CASTLEVANIA_BUFFER_COPY=0` off. `tools/castlevania_setup.sh` (steps `link nso gen build`) and `tools/run_castlevania.sh` | #16, #23 (and #20, #21) |
| `4a1214b` | 15/10 00:11 | `games/castlevania/video_stub.cpp`: `movie::Extractor::GetTrackCount`/`GetTrackConfiguration` fail; `VideoController.Update` (`main+0x1F66470`, function-table entry patched) calls `OnPrepareCompleted` (`main+0x1F66940`) in state 1 and, `NX_VIDEO_STUB_MS` (1500) later, `VideoPlayer.InvokeLoopPointReachedCallback_Internal` (`main+0x510BEC0`); `NX_NO_VIDEO_STUB=1` off | #17 |
| `fce799e` | 15/10 00:13 | Water: `nvnCommandBufferCopyBufferToTexture` HLE (`nvn_copy.cpp`), the source read at record time into the texture's pending writes (`NX_CASTLEVANIA_BUFFER_TEXTURE=0` off); `nvnDeviceSetDepthMode`/`GetDepthMode` HLE and depth mode 1 (0..1) honoured in `nvn_pipeline.cpp` (`NX_CASTLEVANIA_DEPTH_MODE=0` off, `NX_DEPTH_ZERO_ONE=1` for any game) | #19 |

Recompilation done today: `sdk` (40,112 functions, 136 files, 34 s) and `subsdk0` (14,173 functions, 18 s) recompiled;
the first pass listed the unhandled instructions that `82b8d55` then implemented (`sqshl`, `umnegl`, `stg`, `csdb`,
`bfc`, `saddlv`, `sqabs`, `sqrshl`). `libgame_sdk.a` builds with clang on Linux. `main` (401,102 functions, 3,047 jump
tables) was being regenerated with `--hook-wrap 0x558490 0xd37234` when this was written.

**State (HEAD `fce799e`): compiling. The game has not been run from this repository yet.** Nothing in the tables above has been
verified at run time here; each row is the re-implementation of a fix that was verified in the original port.

## 4. Remaining checklist, in order

Order: first boot, then the fixes that blocked the boot-to-cutscene path in the original port, then picture, then
platforms. Each item names the study that specifies it.

1. **Finish `main`, build, first boot on Linux** (`tools/castlevania_setup.sh gen build`, then
   `tools/run_castlevania.sh 120`). Expect the title and the menu: rows 1-14 are back.
2. **Verify what is written but never run**: managed exceptions (#16: the `NullReferenceException` of
   `HUDSetImagesParameters.Start` must be logged as caught; check that `.text`/`.rodata` are page-aligned so
   `nn::ro::GetExceptionInfo` works, `86c6a6c` in the lost history; `studies/abort-0610.md`), the video stub (#17: the
   Prologue cutscene must run), `CopyBufferToBuffer` (#23: loading screen and Settings, `studies/copybuffer-0610.md`), water (#19: the
   boat scene, `studies/water-0610.md`).
3. **Silent no-ops for the profiler/TLS imports** (#15): the log flood of 3,300 `missing import` lines per minute.
   Done 15/10: `games/castlevania*/silent_imports.cpp` (`studies/performance-1510.md`).
4. **Dedicated replay on by default for Castlevania** (#22): the base has it off for every game; `NX_REPLAY_THREAD=1`
   until then. `studies/performance-0610.md`. Done 15/10 in `nvn_worker.cpp` (`studies/performance-1510.md`).
5. **Shaders**: check whether the base needs the `aliases.tsv` lookup (variant 0x100 shorter than the extracted
   block) or whether the surviving `spirv/` already holds those files under the runtime hash (#8); then the 9
   pause-menu shaders with `NX_DUMP_SHADER_MISSES=1` + `spirv_harness`. Rewrite `tools/maxwell/unity_shaders.py`
   only if the set must be regenerated (#7).
6. **Diagnostics**: frame snapshot (`NX_SNAPSHOT_AT`, numpad `*`), `nvn_health.py` (count `no .spv` lines),
   `NX_HEAP_TRACE`/`NX_VK_MEMTRACE` equivalents for Linux. `studies/snapshot-0610.md`.
7. **Widescreen** (`NX_DISPLAY_RES`): `games/castlevania/display_size.cpp`, the four points of
    `studies/widescreen-0610.md` (size table `0xd37234`, `SetSize2D` of 1920x1080 builders, backbuffer slot +0x408
    called by `main+0xD37340`, size getters used by `main+0xD4C344`).
8. **FSR 1 + FXAA** (`NX_FSR`, `NX_FXAA`): port Wonder's `nvn_present.cpp` FSR, add the scene stage (EASU in place of
    the CoreBlit `cc04943a2f30a966` draw into a target with depth, flipped rows) and FXAA 3.11 preset 39.
    `studies/fsr-aa-0610.md`.
9. **Android**: the texture-struct lower bound `min(kAliasBase, kModuleBase)` (#10 of BUGS), `config.txt`, packaging
    and install scripts, the launcher; then the S23 checks of `OPEN.md` item 1.
10. **The open list of the original port** (`OPEN.md` items 2-10): pause-menu System particles, widescreen in gameplay,
    first-run save (`fsp-srv` 51/53), FP16 EASU, regression of Wonder/Odyssey/Hades, GC, performance.

GC stop-the-world support (svc 0x32/0x33, setjmp saving x19-x28, playbook #13) is not on the list: it matters only with
`NX_GC=1`, and the original port kept the GC off.

## 5. Lessons

- Push every working branch, the same day, to a private remote (this repository has one: `BelmanteGu/CastlevaniaRecomp`).
- Keep notes that are precise enough to rebuild from: this rebuild re-implemented the boot-to-cutscene fixes of the
  original port in one night because every fix had its address, file, switch and test written down.
