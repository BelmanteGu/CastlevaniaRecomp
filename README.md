# Castlevania: Belmont's Curse Demo Recomp

Static recompilation of the **Nintendo Switch build of Castlevania: Belmont's Curse Demo** (Unity 2022.3.62f2 IL2CPP,
NVN 19.3.16, SDK 19, title ID `0100D1D027E96000`) to native code. No emulator runs: the game's AArch64 machine code
becomes C++ compiled for the host, its system calls are answered by a small Horizon runtime, and its graphics calls
(NVN, Nintendo's own API) are implemented on **Vulkan**. The Unity player, the IL2CPP game code, Burst and FMOD all run
natively on a PC.

> [!IMPORTANT]
> **This repository contains no game code or assets.** No executables, keys, firmware, extracted RomFS, shaders,
> recompiled C++ or captures of the game's data. Everything derived from the game stays in `private/` (gitignored).
> To build it you need **your own legally dumped copy** of the demo and your own keys.

> [!NOTE]
> **Rebuild in progress (2026-10-15).** The original port (05/10-08/10: title, menus, loading, the Prologue cutscene,
> water, widescreen and FSR 1 + FXAA on PC, the title on a Galaxy S23) lived on two `SwitchGamesRecomp` branches that
> were never pushed and are lost. This repository rebuilds it from the shared Switch runtime of
> [SuperMarioOdysseyRecomp](https://github.com/BelmanteGu/SuperMarioOdysseyRecomp) and the project's notes. **It runs
> natively on Linux (RTX 3050) since 15/10: the Evil Empire splash and the title card render.** The full account is in
> [docs/castlevania/REBUILD.md](docs/castlevania/REBUILD.md).

Sister projects: [SuperMarioWonderRecomp](https://github.com/BelmanteGu/SuperMarioWonderRecomp),
[SuperMarioOdysseyRecomp](https://github.com/BelmanteGu/SuperMarioOdysseyRecomp) (the runtime this repository was cut
from), [SwitchGamesRecomp](https://github.com/BelmanteGu/SwitchGamesRecomp) (the shared Switch runtime, see
[docs/FRAMEWORK.md](docs/FRAMEWORK.md)).

<p align="center">
  <img src="docs/media/17-timeline.jpg" alt="Timeline of the original port in 14 screenshots" width="900">
  <br>
  <em>The original port: five days in 14 pictures, from the first menu to widescreen with FSR 1 + FXAA (full list below).</em>
</p>

## Status

### Where the original port ended (2026-10-08, code lost)

| Area | State on 08/10 |
|---|---|
| Boot, title, menus, loading, Prologue cutscene | worked on PC (55-60 fps in a window, RTX 3050) |
| Memory | 3.1 GB peak in 5 minutes (was 8-9.7 GB: command lists never dropped) |
| 2D / UI (uGUI, TextMeshPro, sprites) | fixed (`CopyBufferToBuffer` was a logging stub) |
| Settings | complete; 9 pause-menu fragment shaders still without SPIR-V |
| Water | fixed (buffer-to-texture uploads, depth mode 0..1) |
| Android (Galaxy S23) | boots to the title |
| Widescreen 2340x1080, FSR 1 + FXAA | worked on PC for the title and the cutscene |
| Video, garbage collector | video stubbed (clips not decoded); Boehm GC kept off |

### The rebuild (2026-10-15, this repository)

State: **runs on Linux**: boot, IL2CPP, 1,900 asset files and bundles loaded, FMOD, the Evil Empire splash and the title
card ("Iniciar"), 60 s without a crash, no managed exception. Not yet driven past the title (no input script run).
**Rebuilt** = committed here (commit id); **To redo** = not written yet. The rows are the fix table of the
[playbook](docs/castlevania/studies/UNITY-SWITCH-PLAYBOOK.md), then what the rebuild found that the original did not need.

| # | Fix (original port) | State here |
|---|---|---|
| 1 | Extraction: modules `main`, `sdk`, `subsdk0`; `main.npdm` (16 MiB system resource, VAMM) | **Rebuilt** differently: NSOs rebuilt from the surviving flat images with `tools/flat_to_nso.py`; game info in `games/castlevania/game.cpp` (`61ce342`) |
| 2 | Instructions never used before (`sqshl`, `sqabs`, `saddlv`, `bfc`, `umnegl`, `sli`, `sri`, `addhn`, vector `rbit`...) | **Rebuilt** `82b8d55` (`recomp/emit_sat.py`); difftest clean on sdk/subsdk0 |
| 3 | `DT_RELR` packed relocations (~622k in `main`) | **Rebuilt** `811604f` (`recomp/nso.py`) |
| 4 | A size-0 FDE made a function call itself | **Rebuilt** `82b8d55` (`recomp/ehframe.py`) |
| 5 | Jump-table target in another function (`goto` to an undeclared label) | **Rebuilt** `82b8d55` (`recomp/emit.py`) |
| 6 | `svcGetInfo` 24/28; null `GetFreeSpaceSize` | **Rebuilt** `66fd18c` (svc); `GetFreeSpaceSize` HLE inherited from the base |
| 7 | Shaders: Maxwell code inside Unity's `Shader.compressedBlob` -> SPIR-V | the output **survived** (5,397 `.spv` in the data pack); `unity_shaders.py` to redo only if the set is regenerated |
| 8 | Variants 0x100 bytes shorter (`aliases.tsv`); misses translated by hand | the hand-translated `.spv` survived; alias lookup **to check** |
| 9 | Command memory: Unity's `SetMemoryCallback` made every list erase the one before (77% unknown handles) | **Rebuilt** `66fd18c` (`nvn_cmd.cpp`) |
| 10 | Null `BindProgram` of unused stages cleared the real program | **Rebuilt** `66fd18c` (`nvn_state.cpp`) |
| 11 | Render targets persist between submits | **Rebuilt** `66fd18c` (`nvn_vk.cpp`) |
| 12 | Freeze: lost wake-up in `svcWaitProcessWideKey` | **Rebuilt** (inherited: base commit `fc73803`) |
| 13 | Boehm GC crash at the first present | **Rebuilt** `66fd18c`: `GC_DONT_GC=1` through the guest's `setenv`; stop-the-world svcs not redone (only needed with `NX_GC=1`) |
| 14 | Image far too dark (sRGB window textures into a UNORM swapchain) | **Rebuilt** `66fd18c` (sRGB swapchain) |
| 15 | Log flooded by missing profiler/TLS imports | **To redo** |
| 16 | Fatal at the first managed exception | **Rebuilt** `82b8d55` (`--hook-wrap`) + `97b9ecd` (`managed_exceptions.cpp`); page-aligned `.text`/`.rodata` to check |
| 17 | Abort in `nn::movie::Decoder` (nvdrv) | **Rebuilt** `4a1214b` (`video_stub.cpp`) |
| 18 | Memory 2.4 -> 9 GB in 150 s | **Rebuilt** `66fd18c` (keep 8192 lists) |
| 19 | Black water bands | **Rebuilt** `fce799e` (`CopyBufferToTexture` read at record time, `nvnDeviceSetDepthMode` 0..1 honoured) |
| 20 | Stretched UI quads | follows #23 |
| 21 | TextMeshPro repeated indices | follows #23 |
| 22 | Boat dialogue at 29 fps (inline replay) | **To redo** (replay thread on by default for Castlevania); `NX_REPLAY_THREAD=1` meanwhile |
| 23 | All 2D wrong: `CopyBufferToBuffer` was a stub | **Rebuilt** `97b9ecd` (`nvn_state.cpp`) |
| - | Widescreen (`NX_DISPLAY_RES`, `display_size.cpp`) | **To redo**; the `0xd37234` hook is in place as a pass-through |
| - | FSR 1 + FXAA 3.11 | **To redo** (the FSR 1 present stage can be ported from Wonder's `nvn_present.cpp`) |
| - | Android: texture structs below the module base, packaging, launcher | **To redo** |
| - | Linux host (SDL3, SDL Vulkan surface, memory guard, libatomic) | **New** `61ce342`, `5f7d73e` (the original port ran on Windows and Android) |
| R1 | `Could not open rom:/Data/Managed/Metadata/global-metadata.dat`: musl `open()` asks `nn::fs::IsPathMounted`, then `GetPathLengthMax`/`GetUtf16PathLengthMax`, which knew nothing of the HLE mounts | **New** `5f7d73e` (`hle_fs.cpp`) |
| R2 | Crash in `nn::hid::GetTouchScreenStates<16>` (SDK 19 forms: touch, six-axis, controller colour) | **New** `5f7d73e` (`hle_hid.cpp`) |
| R3 | Every material drawn with Unity's magenta error shader | **New** `5f7d73e`: the base answered `nvnDeviceGetInteger` from the NVN 53 (Odyssey) table; NVN 55 games now get the SDK 16 driver's |
| R4 | Every sampled texture black, then the wrong one (a LUT in every blit) | **New** `5f7d73e`, `b3df033`: separate texture/sampler handles (`nvnDeviceGetSeparate*Handle`, `BindSeparateTexture/Sampler`), Ryujinx's packed names `t_cb196610_<offsets>` decoded, c[2] words 90 + 2n (textures) and 346 + 2n (samplers) |
| R5 | Title background black (the menu over black), solid red quads on the title | **New** `9e1815a`: 506 separate pairs in 293 shaders name the sampler first; accepted in either order (URP's colour-grading LUT read 0 and mapped everything to black). [Study](docs/castlevania/studies/title-background-1510.md) |
| R6 | Crash right after New Game ("call to 317373", lr `main+126e540`) | **New** `9e1815a`: `movie::Extractor` constructor (libmovie not loaded) gets a vtable whose every call fails |
| R7 | No bats in the transitions | **New** `10d0f74`: the bats are a BC1 Texture2DArray 512x288x16 (48 frames, one per channel); `WriteTexels` ignored the view's first layer and all 16 layers landed on layer 0. [Study](docs/castlevania/studies/bats-1510.md) (not yet seen in a run) |

## Evolution in pictures (the rebuild, Linux)

<p align="center">
  <img src="docs/media/rebuild/r01-linux-first-title-card.jpg" alt="First picture on Linux" width="290">
  <img src="docs/media/rebuild/r02-linux-evil-empire-splash.jpg" alt="Evil Empire splash" width="290">
  <img src="docs/media/rebuild/r03-linux-title-card.jpg" alt="Title card" width="290">
  <br>
  <em>15/10, native Linux build. Left: the first picture, once the NVN 55 device table stopped Unity from replacing
  every shader with its magenta error shader: the title card's shape, sampled from the wrong textures (separate handles
  read 2 words too early). Middle: the Evil Empire splash. Right: the title card and "Iniciar" (Start) with the separate
  texture/sampler handles at c[2] words 90 + 2n / 346 + 2n.</em>
</p>

<p align="center">
  <img src="docs/media/rebuild/home-before-menu-black.jpg" alt="Menu over black" width="290">
  <img src="docs/media/rebuild/home-after-title.jpg" alt="Title over Notre-Dame" width="290">
  <img src="docs/media/rebuild/r04-linux-loading-screen.jpg" alt="Loading screen" width="290">
  <br>
  <em>Left: the menu over black. 506 separate texture/sampler pairs in 293 shaders name the sampler first; rejected,
  URP's colour-grading LUT builder read 0 from its curves and the LUT mapped every colour to black, and the title's
  particles drew solid red quads. Middle: with the pair accepted in either order (`9e1815a`), the title as on the
  Switch. Right: the loading screen after New Game, right (its glyphs and artwork were a defect of the original port).
  Study: <a href="docs/castlevania/studies/title-background-1510.md">title-background-1510.md</a>.</em>
</p>

<p align="center">
  <img src="docs/media/rebuild/bats-expected-simulated.jpg" alt="Bat transition frames (decoded offline)" width="440">
  <img src="docs/media/rebuild/bats-before-fix-simulated.jpg" alt="What the collapsed layers showed" width="440">
  <br>
  <em>The bat transition, decoded offline from the game's texture (not screenshots): a 16-layer BC1 array, each RGB
  channel one frame. Left: frames 0-47 as the shader shows them. Right: what reached the GPU before `10d0f74`, every
  layer written onto layer 0: nearly every frame empty. Study:
  <a href="docs/castlevania/studies/bats-1510.md">bats-1510.md</a>.</em>
</p>

<p align="center">
  <img src="docs/media/rebuild/full-01-menu.jpg" alt="Full game menu" width="290">
  <img src="docs/media/rebuild/full-02-boat-cutscene-3d.jpg" alt="Boat cutscene in 3D" width="290">
  <img src="docs/media/rebuild/full-03-dialogue-rose.jpg" alt="Dialogue" width="290">
  <br>
  <em>15/10, the FULL GAME (the user's own dump, base + update 1.1.0) on Linux: menu, then the in-engine 3D cutscene on
  the boat (Paris on fire, the water) and the Trevor/Rose dialogue, at ~50 fps. Two fixes got it there: the game's own
  catch/finally now run (recompiler <code>--landing-pads</code> + the SDK's unwinder: the NullReferenceExceptions are
  caught where the game catches them), and module regions run up to the next segment (the full game's .text is not a
  page multiple: <code>nn::ro::GetExceptionInfo</code> aborted at the first throw). Whole run:
  <a href="docs/media/rebuild/full-00-run-sheet.jpg">contact sheet</a>.</em>
</p>

## Evolution in pictures (original port)

### 1. First frames (PC)

<p align="center">
  <img src="docs/media/01-first-menu.jpg" alt="First menu" width="440">
  <img src="docs/media/02-title-renders.jpg" alt="Title renders" width="440">
  <br>
  <em>Left: the first menu (05/10): no background, very dark. Right: the title once command lists and shaders were
  replayed correctly (06/10).</em>
</p>

<p align="center">
  <img src="docs/media/04-title-gamma-fixed.jpg" alt="Title after the gamma fix" width="440">
  <img src="docs/media/05-cutscene-video-stub.jpg" alt="Cutscene running" width="440">
  <br>
  <em>Left: colours right after the sRGB swapchain fix. Right: the Prologue cutscene running, with the video player
  stubbed out (nvdrv is not emulated, so no hardware decoder).</em>
</p>

### 2. All of 2D was wrong: one missing copy

<p align="center">
  <img src="docs/media/03-broken-2d-loading.jpg" alt="Broken 2D on the loading screen" width="600">
  <br>
  <em>The loading screen with the 2D broken: no artwork, garbled glyphs and a stretched quad.</em>
</p>

<p align="center">
  <img src="docs/media/06-loading-before.jpg" alt="Loading screen before" width="440">
  <img src="docs/media/07-loading-after.jpg" alt="Loading screen after" width="440">
  <br>
  <em>08/10: the loading screen. Left: garbage text and a canvas-sized quad. Right: the real artwork, with "LOADING"
  and the icon at the bottom right. Unity writes dynamic UI geometry into a CPU staging ring and copies it into the
  real vertex buffer with <code>nvnCommandBufferCopyBufferToBuffer</code>; the runtime logged the call and copied
  nothing, so every buffer that changes per frame kept its first contents. Static 3D never noticed.
  <a href="docs/castlevania/studies/copybuffer-0610.md">Study</a>.</em>
</p>

### 3. Settings had no text: shaders without SPIR-V

<p align="center">
  <img src="docs/media/08-settings-before.jpg" alt="Settings before" width="440">
  <img src="docs/media/09-settings-after.jpg" alt="Settings after" width="440">
  <br>
  <em>08/10: Settings. Left: only the button icons. Right: every action name, slider and value. The list text used
  two fragment shaders that were missing from the translated set; the runtime drops a stage with no SPIR-V and draws
  with the vertex shader alone. The health report did not count the <code>no .spv</code> lines and said 0 missing.</em>
</p>

### 4. Water

<p align="center">
  <img src="docs/media/15-water-before-after-eden.jpg" alt="Water: before, uploads restored, depth fixed, oracle" width="480">
  <br>
  <em>06/10: black water bands (top) came from two causes: ignored buffer-to-texture uploads (second) and a depth mode
  the pipeline forced to -1..1 while the device asked for 0..1 (third). Bottom: the Eden emulator, used as an oracle.
  <a href="docs/castlevania/studies/water-0610.md">Study</a>.</em>
</p>

### 5. Android (Galaxy S23)

<p align="center">
  <img src="docs/media/10-android-grey.jpg" alt="Android grey screen" width="440">
  <img src="docs/media/11-android-title.jpg" alt="Android title screen" width="440">
  <br>
  <em>07/10. Left: the app ran at 60 fps with a flat grey frame. Two causes: a first run with an empty save never
  leaves the boot (reproduced on the PC), and a guard that dropped texture structs below the module base (on Android
  the guest alias region is mapped below the modules). Right: the title on the phone.
  <a href="docs/castlevania/studies/android-s23-0610.md">Notes</a>.</em>
</p>

### 6. Widescreen at the phone's aspect (2340x1080)

<p align="center">
  <img src="docs/media/12-wide-title.jpg" alt="Widescreen title" width="900">
  <br>
  <img src="docs/media/13-wide-cutscene.jpg" alt="Widescreen cutscene" width="900">
  <br>
  <em>08/10: 19.5:9. The Unity-Switch player does not ask the system for its size: a fixed table in
  <code>main+0xD37234</code> says 1280x720 or 1920x1080. The function is recompiled with <code>--hook-wrap</code> and
  rewritten, the window textures are resized, and the engine does the rest: more scenery at the sides, the UI scaled by
  width. Left to do: the title art leaves a dark strip at the right edge, and the gameplay camera was not checked.
  <a href="docs/castlevania/studies/widescreen-0610.md">Study</a>.</em>
</p>

### 7. FSR 1 and FXAA

<p align="center">
  <img src="docs/media/14-fsr-fxaa-compare.jpg" alt="Base, FSR, FXAA, FSR + FXAA" width="900">
  <br>
  <em>08/10: the same crop, left to right: bilinear blit, FSR 1, FXAA, FSR 1 + FXAA. The game draws its scene at 0.7 of
  the window and has no anti-aliasing at all. EASU replaces the scene blit, FXAA runs on the scene before the upscale,
  and the UI is drawn after, untouched (1.0-2.0 ms on an RTX 3050). FSR 2/3 and frame generation are not possible: the
  URP 2D renderer has no motion vectors. <a href="docs/castlevania/studies/fsr-aa-0610.md">Study</a>.</em>
</p>

### The oracle: an emulator with the same data

<p align="center">
  <img src="docs/media/16-eden-oracle-sheet.jpg" alt="Eden captures" width="900">
  <br>
  <em>Captures of the Eden emulator (same Switch data) opened in RenderDoc were the reference for every 2D and water
  comparison: draw lists, vertices, uniforms and textures, diffed against the snapshot of our own frame.</em>
</p>

## Timeline

### The original port (code lost; details in [docs/castlevania/PROGRESS.md](docs/castlevania/PROGRESS.md))

| Date | What happened |
|---|---|
| 05/10 | Unity IL2CPP on PC (x86 build) abandoned for the Switch build and the AArch64 -> C++ pipeline of Hades, Wonder and Odyssey; NVN 19.3.16 confirmed. New instructions, `DT_RELR`, size-0 FDEs, cross-function jump tables. Boot to the title and the main menu |
| 06/10 | Command lists, program binds and shaders replayed: the title renders. Gamma (sRGB swapchain). Freeze (lost wake-up). Managed exceptions (`--hook-wrap 0x558490`, HLE `__cxa_throw`). Video stub. Memory 9 -> 3.1 GB (keep 8192 lists). Snapshot tool, RenderDoc dump, Eden oracle. Water |
| 07/10 | Android APK (1,704 recompiled units, ~85 min the first time) on a Galaxy S23: a grey screen (empty save; texture structs below the module base), then the title |
| 08/10 | `CopyBufferToBuffer`: loading, UI and sprites right. Settings shaders translated. Widescreen (`main+0xD37234`, `NX_DISPLAY_RES`). FSR 1 + FXAA 3.11. A new APK with all of it, never installed |

### The loss and the rebuild ([docs/castlevania/REBUILD.md](docs/castlevania/REBUILD.md))

| Date | What happened |
|---|---|
| after 08/10 | The branches `feat/castlevania` and `android/stall-0710` of `SwitchGamesRecomp` turn out never to have been pushed; the working trees are gone. Survivors: the project log, the CRC-verified Android data pack (7,340 files: `analysis/*.bin`, RomFS, `spirv/` with the hand-translated shaders, `user/save`, `config.txt`) and the newest APK (stripped `libcastlevania.so` with its log strings and ~248 `NX_*` names, 15 embedded FSR/FXAA SPIR-V, a ~40-class Java launcher), kept as references only |
| 14/10 | This repository cut from SuperMarioOdysseyRecomp `4b1db77` (`cf4d2c0`), which already carries the condvar fix. `DT_RELR` (`811604f`). New instructions, `--hook-wrap`, jump tables, size-0 FDEs, difftest clean (`82b8d55`) |
| 15/10 | Linux host and `games/castlevania` (`61ce342`). Command memory, 8192 lists, null `BindProgram`, persistent targets, sRGB swapchain, `svcGetInfo` 24/28, GC off (`66fd18c`). Managed exceptions, `CopyBufferToBuffer`, setup/run scripts (`97b9ecd`). Video stub (`4a1214b`). Water (`fce799e`). `main` regenerating; not run yet |

## Building and running (Linux)

Requirements: clang, CMake, Ninja, [uv](https://github.com/astral-sh/uv) (or any Python 3 venv), a Vulkan driver and
loader, and a data folder made from **your own dump** of the demo: `analysis/{main,sdk,subsdk0}.bin` (flat module
images), `extract/romfs/`, `spirv/` (translated shaders), `user/` (a played save: an empty one never leaves the boot)
and `config.txt`. Recompiling `main` (20.7 M instructions, 401k functions) takes about 10 minutes and 5 GB of memory;
the first build is long (~1,800 translation units).

`tools/castlevania_setup.sh [link nso gen build]` runs steps 1, 3, 4 and 6 below (`DATA=<data folder>`,
`JOBS=<n>`); `tools/run_castlevania.sh [seconds]` runs the game with the log in `private/castlevania/nx.log`.
By hand:

```bash
# 1. Game data: link your data folder into private/castlevania (never committed)
D="/path/to/Castlevania Belmont's Curse Demo"
mkdir -p private/castlevania
for x in analysis extract spirv user config.txt; do ln -sfn "$D/$x" "private/castlevania/$x"; done

# 2. Python for the recompiler and the difftest
uv venv private/venv
uv pip install --python private/venv/bin/python capstone lz4 unicorn
PY=private/venv/bin/python

# 3. NSOs rebuilt from the flat images (the recompiler reads NSOs; the runtime loads analysis/*.bin)
mkdir -p private/castlevania/nso
for m in main sdk subsdk0; do $PY tools/flat_to_nso.py private/castlevania/analysis/$m.bin private/castlevania/nso/$m; done

# 4. Recompile. main needs BOTH wrapped hooks, or nx_hook_main_* are undefined at link time
$PY -m recomp private/castlevania/nso/main    private/castlevania/gen/main    --name main    --base 0x4000000000 --hook-wrap 0x558490 0xd37234
$PY -m recomp private/castlevania/nso/sdk     private/castlevania/gen/sdk     --name sdk     --base 0x4010000000
$PY -m recomp private/castlevania/nso/subsdk0 private/castlevania/gen/subsdk0 --name subsdk0 --base 0x4020000000  # not linked
$PY -m tests.difftest private/castlevania/nso/sdk private/castlevania/difftest-sdk   # optional: emitter vs Unicorn

# 5. SDL3 (built from source, 3.2.10 here) and Vulkan-Headers 1.4.357 (the release tools/gen_vk.py generated from;
#    distribution headers are older) in private/third_party
cmake -S private/third_party/SDL3/SDL3-3.2.10 -B private/third_party/SDL3/build -G Ninja \
      -DCMAKE_BUILD_TYPE=Release -DCMAKE_INSTALL_PREFIX="$PWD/private/third_party/SDL3/install"
ninja -C private/third_party/SDL3/build install
#    Vulkan-Headers v1.4.357 unpacked as private/third_party/Vulkan-Headers-1.4.357 (or -DNX_VULKAN_INCLUDE=<dir>)

# 6. Build
cmake -S . -B private/castlevania/build -G Ninja -DNX_GAME=castlevania -DCMAKE_BUILD_TYPE=Release \
      -DCMAKE_C_COMPILER=clang -DCMAKE_CXX_COMPILER=clang++
ninja -C private/castlevania/build -j"$(nproc)" castlevania

# 7. Run from the repository root (data root: private/castlevania, or NX_DATA_ROOT)
NX_LOG=private/castlevania/nx.log NX_MEM_LIMIT_GB=6 private/castlevania/build/castlevania
```

Step 7 has not been done yet on Linux. In the original port `NX_INPUT_SCRIPT="15:A:1;30:A:1;40:A:1;50:A:1;60:A:1"`
started a new game (`"15:A:1"` alone stays in the menu). The Windows and Android commands of the original port are in
[docs/castlevania/HOWTO.md](docs/castlevania/HOWTO.md); the scripts they call were lost.

## Switches

Environment variables (on Android, `NX_*` lines of `config.txt`). "Here" says whether the switch exists in this
repository's code today.

| Variable | Effect | Here |
|---|---|---|
| `NX_DATA_ROOT=<dir>` | data folder (default `private/castlevania`) | yes |
| `NX_LOG=<file>` | runtime log | yes |
| `NX_MEM_LIMIT_GB=<n>` | memory guard: the process ends past this resident size (default 8) | yes (Linux: `/proc/self/statm`) |
| `NX_HEADLESS=1`, `NX_MUTE=1` | no window / no audio device | yes |
| `NX_GPU=<discrete\|integrated\|index\|name>` | the Vulkan device | yes |
| `NX_INPUT_SCRIPT="<s>:<button>:<hold s>;..."` | reproducible input | yes |
| `NX_HANDHELD=1` | handheld mode (1280x720) | yes |
| `NX_PIPELINED=0..4`, `NX_REPLAY_THREAD=0\|1` | pipelined fences / dedicated replay thread (the original port defaulted the replay on for Castlevania; here it is off unless `=1`) | yes |
| `NX_KEEP_HANDLES=<n>` | live command-list limit (8192 for Castlevania) | yes |
| `NX_CMD_ESTIMATE_OLD=1` | the old clamped command-memory region key | yes |
| `NX_TARGETS_FRESH=1` | render targets reset at each submit (old behaviour) | yes |
| `NX_SC_SRGB=0\|1` | sRGB swapchain off/on (default on for Castlevania) | yes |
| `NX_GC=1` | leave the Boehm GC on (default: `GC_DONT_GC=1` set in the guest) | yes |
| `NX_NO_EXC_CAPTURE=1` | no managed-exception capture around `il2cpp_runtime_invoke` | yes |
| `NX_NO_VIDEO_STUB=1`, `NX_VIDEO_STUB_MS=<ms>` | video stub off / time before a clip "ends" (1500) | yes |
| `NX_CASTLEVANIA_BUFFER_COPY=0` | `CopyBufferToBuffer` implementation off (the 2D breaks again) | yes |
| `NX_DUMP_SHADER_MISSES=1` | write shader blocks without SPIR-V, for `spirv_harness` | yes |
| `NX_THREAD_DUMP_AT=<s>` | every guest thread's call chain, once | yes |
| `NX_CASTLEVANIA_BUFFER_TEXTURE=0`, `NX_CASTLEVANIA_DEPTH_MODE=0` | water fixes off (`NX_DEPTH_ZERO_ONE=1`: honour the depth mode for any game) | yes |
| `NX_DISPLAY_RES=<w>x<h>` | the size the Unity-Switch player uses (widescreen) | not yet |
| `NX_FSR=1`, `NX_FSR_SCENE=0`, `NX_FSR_SHARPNESS=<0..2\|off>`, `NX_FSR_TIME=1` | FSR 1 (EASU on the scene, RCAS in the present), options, GPU time | not yet |
| `NX_FXAA=1`, `NX_FXAA_SUBPIX`, `NX_FXAA_EDGE`, `NX_FXAA_EDGE_MIN` | FXAA 3.11 on the scene before the upscale | not yet |
| `NX_SNAPSHOT_AT=<n>`, `NX_SNAPSHOT_AFTER_INPUT`, `NX_SNAPSHOT_LIGHT`, numpad `*` | frame snapshot (every draw of one frame) | not yet |
| `NX_HEAP_TRACE=1`, `NX_VK_MEMTRACE=1`, `NX_WRAP=<symbol>` | memory and guest-call tracing | not yet |

The full switch list of the original port is in
[docs/castlevania/studies/SWITCHES.md](docs/castlevania/studies/SWITCHES.md); the shared runtime is described in
[docs/FRAMEWORK.md](docs/FRAMEWORK.md) and [docs/RUNTIME.md](docs/RUNTIME.md).

## Documentation

| Document | What it has |
|---|---|
| [docs/castlevania/REBUILD.md](docs/castlevania/REBUILD.md) | The loss, what survived, what was redone (commit ids), the remaining checklist |
| [docs/castlevania/PROGRESS.md](docs/castlevania/PROGRESS.md) | Dated timeline of the original port |
| [docs/castlevania/BUGS.md](docs/castlevania/BUGS.md) | Symptom, cause, fix, how it was diagnosed |
| [docs/castlevania/HOWTO.md](docs/castlevania/HOWTO.md) | Commands of the original port (Windows, Android) |
| [docs/castlevania/OPEN.md](docs/castlevania/OPEN.md) | What was left when the code was lost, in order |
| [docs/castlevania/studies/UNITY-SWITCH-PLAYBOOK.md](docs/castlevania/studies/UNITY-SWITCH-PLAYBOOK.md) | Porting a Unity IL2CPP Switch game: the method, the 23-row fix table, a checklist |
| [docs/castlevania/studies/CASTLEVANIA.md](docs/castlevania/studies/CASTLEVANIA.md) | Modules, addresses, exceptions, video, memory, sound |
| [docs/castlevania/studies/](docs/castlevania/studies/) | The individual studies: crash, freeze, abort, black render, memory, water, 2D, widescreen, FSR, Android... |
| [docs/FRAMEWORK.md](docs/FRAMEWORK.md), [docs/RECOMP.md](docs/RECOMP.md), [docs/RUNTIME.md](docs/RUNTIME.md), [docs/NVN.md](docs/NVN.md) | The shared recompiler and runtime |

The files under `docs/castlevania/` other than `REBUILD.md` are copied unchanged from the project log: their commit
ids, branch names, paths and PowerShell commands belong to the lost `SwitchGamesRecomp` branches.

## Layout

| Path | What |
|---|---|
| `games/castlevania/` | what the runtime needs to know about the game: info, wrapped hooks, GC setting, managed exceptions, video stub |
| `runtime/` | the shared runtime: CPU helpers, kernel, services, NVN over Vulkan, hosts (Windows, macOS, Linux, Android) |
| `recomp/` | the recompiler (Python): AArch64 NSO to C++ |
| `tools/flat_to_nso.py`, `tools/castlevania_setup.sh`, `tools/run_castlevania.sh` | NSO from a flat module image; the whole pipeline; a run |
| `tests/difftest.py` | the emitter against Unicorn, per instruction shape |
| `private/` | your data, the venv, generated code, builds, third-party builds (gitignored) |

## Credits and tools

- **[Ryujinx](https://github.com/Ryujinx/Ryujinx)** (MIT): reference for Switch behaviour and its shader translator,
  used offline (`spirv_harness`) to turn Maxwell shaders into SPIR-V.
- **[LASRecomp](https://github.com/peiikai/LASRecomp)** (MIT): the base of the runtime's NVN device-info table.
- **AMD FidelityFX FSR 1** (MIT) and **NVIDIA FXAA 3.11** (Lottes): the original port's picture options.
- **[SDL3](https://libsdl.org)**, **Vulkan** and **Vulkan-Headers** (Khronos), **[Capstone](https://www.capstone-engine.org)**,
  **[Unicorn](https://www.unicorn-engine.org)**, **lz4**, **CMake**, **Ninja**, **clang**.
- **Eden** (Switch emulator) and **RenderDoc**: the oracle of the original port.
- **Konami**: Castlevania is theirs. This project contains none of its code or assets.

Rules kept: only your own dumps and keys; no leaked NVN headers; no GPL code.
