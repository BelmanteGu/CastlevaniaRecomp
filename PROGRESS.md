# Progress: Castlevania: Belmont's Curse (demo and full game), Switch recompilation

Living log, newest first. Dates are 2026. The original port (05/10-08/10, code lost) is in
[docs/castlevania/PROGRESS.md](docs/castlevania/PROGRESS.md); the loss and the rebuild in
[docs/castlevania/REBUILD.md](docs/castlevania/REBUILD.md); every fix and switch in the [README](README.md) and
[docs/castlevania/studies/](docs/castlevania/studies/). Shared runtime history (Wonder, the base of Odyssey):
[docs/nvn/WONDER-PROGRESS.md](docs/nvn/WONDER-PROGRESS.md).

## Status (2026-10-15)

| Area | Demo (0100D1D027E96000) | Full game (0100BA4026E94000 + update 1.1.0) |
|---|---|---|
| Linux PC (RTX 3050) | splash, title over Notre-Dame, menu, loading screen, video skipped (stub); played by the user ("everything rendered nicely") at 14-23 fps while two builds ran | splash, title, menu, Prologue (stub), **3D boat cutscene with water, Trevor/Rose dialogue**, ~50 fps, 180 s without a crash |
| Managed exceptions | D+ capture in the running binary; landing-pad build regenerated, build stopped at 1,256/1,705 objects (the user moved the machine to the full game) | the game's own catch/finally run (`--landing-pads` + the SDK unwinder): `unwind #n: resume at ...` |
| Android (Galaxy S23) | the original APK of 08/10 (lost code) | **two APKs built** (`private/apk/castlevania-full-otimizado.apk` and `-desbloqueado.apk`, 123 MB each, arm64, minSdk 30): on-device NSP + keys importer, recovered launcher; **not run on a phone yet** |
| Video (story clips) | stub (skipped) | stub; `NX_VIDEO=1` decoder written (FFmpeg on PC, AMediaCodec on Android), not run |
| Widescreen | written (`NX_DISPLAY_RES`), not run | written; size-table hook in the regenerated main, not run |
| Frame rate | game targets 30 in gameplay; `NX_TARGET_FPS` unlock written, not run | **unlocked on the PC: ~80 fps (was 60), same game speed** (`NX_TARGET_FPS=120`) |
| Performance | replay thread default (written after the user's session), x86-64-v3 option, mobile plan | **60 fps steady on the PC** (replay thread; was ~50) |

## 19/10: the render thread is the phone's long pole (branch `il2cpp-names-optimization`)

- Real S23 data (`private/phone`): median 62 fps, heavy half 51.6, GPU idle (0.05 ms wait), the thread that presents at 84-91% CPU.
  simpleperf of that thread: `real_proc` 20.8% inclusive, a futex `syscall` 12.4% self (97% of those unlocks from `real_proc`), malloc/free ~4%.
  Fix: content memo of the NVN state decode (blob sizes calibrated from the driver) + a sane `real_proc` cache. 0 mismatches; PC state binds
  0.9 -> 0.6 ms/frame; phone effect not measured yet. APKs rebuilt (`Castlevania-v2-*.apk`).
  Also: `x86-64-v3` (PC only), per-shader GPU profile, `tools/auto_bench.py` (D held + Space x5/s route), `tools/spirv_variant.py`.
  Study: [docs/castlevania/studies/render-thread-1910.md](docs/castlevania/studies/render-thread-1910.md).

## 18/10: managed (C#) names for the lifted functions (branch `il2cpp-names-optimization`)

- Il2CppDumper on the full game's NSO + metadata (v31, not encrypted): 248,607 methods with addresses. 61.8% of the
  401,965 lifted functions get a C# name (every managed method); mscorlib is 29% of the lifted lines, the game itself 7.5%. `tools/il2cpp_names.py` builds the map;
  `android_profile_report.py --names` shows hot functions and aggregates by assembly/class. First PC profile captured: 70% of samples in native engine code, 5.2% in C#, libm `fmaf` 6.7%; an `floorf` override was
  tried and removed (no gain, wrong attribution; kept in the study as a wrong turn).
  x86-64-v3 rebuild of the generated code: 95-105 -> 119.7 fps (at the cap) on NVIDIA, PC only. Bottleneck on the integrated GPU:
  one 1344x756 scene pass = 73-76% of the GPU time; no translated shader keeps FP16.
  Study: [docs/castlevania/studies/il2cpp-names-1810.md](docs/castlevania/studies/il2cpp-names-1810.md).

## 16/10 (night): the S23 crash at a stage change

- The user's S23 closed the game after ~3 minutes, at a stage change. Tombstone: SIGSEGV on the `nvn replay` thread,
  inside `apply_texel_writes`. A ≥1 MB `CopyBufferToTexture`, deferred to the replay for the video, read a staging
  pool the game had already freed: the texture was not drawn again until later. Now the bytes are read on the next
  submit and before any pool is freed (`resolve_deferred_copies`; `docs/castlevania/studies/replay-crash-1610.md`).
  Both APKs rebuilt.

## 16/10: phone fixes, picture quality, the intro video, a new APK

- **Phone profile** (S23, simpleperf, gameplay): GPU fence wait 0.05 ms, the game's main thread ~83% busy on the X3
  core: CPU-bound. Fixed from it: the system tick reads the ARM counter (clock_gettime was 4.5% of the main thread),
  NVN proc names cached per thread (~3%), the 120 Hz panel request (symbols looked up in libandroid.so), the game code
  paged in ahead (14k major faults per 600 frames) (`c289dc9`, `15b5291`, `dbb2a93`).
- **Touch stick**: full tilt held Y (Wonder's dash; Y is attack here): pushing forward attacked (`75b479e`).
- **A friend's POCO F6** (Adreno 735, Android 15) went black at once: the HLE thunk range at 0x6F00000000 was already
  mapped and its reservation was fatal; it only names HLE calls, now a warning (`07bb33b`).
- **Font**: the Switch build picks Noto Sans by itself (switchFontRef); only that platform check now answers
  WindowsPlayer: the PC serif (IM FELL Great Primer) (`74f3c3f`, font-1510.md).
- **Launcher**: icons and fonts were looked up under the renamed app id (all lookups failed: empty squares, cut
  labels); every option traced (ANDROID-OPTIONS.md): fps cap and mute wired, 6 dead options hidden, new Console mode
  Handheld/Docked (`ebefba1`).
- **Resolution + AA** (all on the iGPU, resolution-aa-1610.md): the scene's 0.7 is the Switch URP asset; no AA at all
  in the Switch build. FXAA before the UI costs ~2 fps; scene 1.0 at 1080p -16 fps on the iGPU. Phone defaults: frame
  at 1080 lines (2340x1080), scene 0.7, FXAA on (`3a2c4b1`, `3a786f2`).
- **Intro video** (NX_VIDEO=1, video-playback-1610.md): the Prologue shows its picture on the PC: 5 shaders translated
  (incl. Unity's YUV->RGB blit), NVN QUADS, the frame copied into Unity's own buffer, deferred big texture copies
  (`767548c`). Still skips while the game is below 30 fps on the iGPU (skipOnDrop); on in the new APKs.
- **New APKs** (both variants, 5,403 shaders): all of the above; not yet run on the phone.

## 15/10 (evening): optimized and unlocked APKs

- PC, full game, same scene and input script, 120 s each (RTX 3050, nothing else running):

  | Run | fps (60-frame windows) |
  |---|---|
  | defaults (replay thread on) | 60 steady (was ~50 before the replay thread) |
  | `NX_PIPELINED=2` | 60 steady, no artefacts |
  | `NX_PIPELINED=2 NX_TARGET_FPS=120` | ~80 (78-81): the 60 cap is gone, the GPU/CPU now limit |

  With the unlock the game asks `Application.targetFrameRate = 30` at each room and gets -1; both runs reach the same
  line of the dialogue at the same input times: game speed unchanged (`docs/media/rebuild/full-04-60fps-vs-unlocked.jpg`,
  left 60 fps, right unlocked).
- APK variants: `assets/variant.txt` holds the variant's defaults, read by the runtime after `config.txt` (a key the
  player set still wins, so switching APKs over an install works): **otimizado** = `NX_PIPELINED=2 NX_AFFINITY=3` (the
  S23-measured defaults); **desbloqueado** = the same + `NX_TARGET_FPS=120` (the panel is asked for 120 Hz).
  `VARIANT=otimizado|desbloqueado tools/build_castlevania_apk.sh apk`.

## 15/10 (afternoon): full game in 3D on Linux, the APK

- **Full game** extracted from the user's NSPs with hactool built from source (the base program NCA is sparse:
  `sparse_section.py` rebuilds it; the update's BKTR patch RomFS on top). Its `sdk` is byte-identical to the demo's.
  Recompiled with `--hook-wrap 0x55b7d0 0xd3a574 --landing-pads`, built (`games/castlevania-full`).
- First runs: the first-run language screen (empty save: no hang, unlike the original port's Android start); its
  "Continue (A)" is a hold button (the input script now holds A 3 s).
- Abort at the game's first `NullReferenceException`: `nn::ro::GetExceptionInfo` walks the module's regions and the full
  game's `.text` (0x5133368) is not a page multiple, so a hole sat before `.rodata`. Loader: each segment's region runs up
  to the next segment (`aee0cb1`). Then the SDK's own unwinder resumes the game's catches (`unwind #1: resume at
  main+55b834`) and the game reaches the **3D boat cutscene and the dialogue** (`docs/media/rebuild/full-*.jpg`).
- **APK** (`ed90529`): the importer (PFS0, NCA3 AES-XTS/CTR, sparse base + BKTR update, SHA-256 hash trees, resumable)
  checked on the PC against the reference extraction: main/sdk/subsdk0 and main.npdm identical, RomFS 3,101 files /
  3.60 GB byte-identical. The launcher recovered from the user's own APK (47 decompile errors fixed, 11 methods
  rewritten), "Game files" -> folder with keys + NSPs, the JNI its game screen needs; arm64 build 1,935 steps, no errors.
  Install guide: [docs/castlevania/ANDROID.md](docs/castlevania/ANDROID.md).

## 15/10 (morning): studies in parallel (static, the game not launched)

| Study | Finding | Code |
|---|---|---|
| [demo-vs-full](docs/castlevania/studies/demo-vs-full-1510.md) | the demo references no missing file (1,886/1,886 bundles); it is a cut-down build of the same project (first biome only); same audio banks, same sdk | — |
| [error-skip](docs/castlevania/studies/error-skip-1510.md) | the "ignore and continue" is the game's own C# try/catch (95,623 landing pads in 4,070 methods); D+ skipped them | recomp `--landing-pads`, guest unwinder, adr/ldrsw jump-table fix, guest stdout (`20c4805`) |
| [video](docs/castlevania/studies/video-1510.md) | the Prologue is H.264 1080p30 + 2x AAC in a VideoClip resource; Unity drives libmovie (in subsdk0, not loaded) through 25 imports | libmovie answered on the host, FFmpeg / AMediaCodec, `NX_VIDEO=1` |
| [widescreen](docs/castlevania/studies/widescreen-1510.md) | the original four-piece design, demo and full addresses; gameplay camera Hor+, HUD 3840x2160 reference | `display_size.cpp`, `NX_DISPLAY_RES=WxH\|auto\|off` (auto on Android) |
| [performance](docs/castlevania/studies/performance-1510.md) | serial replay + GPU wait + present on Unity's main thread (25 ms of a 68 ms frame); baseline x86-64 makes 28k `fma` library calls | replay thread default, `NX_HOST_ARCH`, silent profiler imports, stats |
| [mobile-performance](docs/castlevania/studies/mobile-performance-1510.md) | the old APK's own option texts: pipelined 2 and the game on the prime core were the S23's measured defaults; art is BC3 (Adreno native) | `NX_AFFINITY=3`, `NX_FPS_CAP`, phone config without `NX_PIPELINED=0` |
| [fps-unlock](docs/castlevania/studies/fps-unlock-1510.md) | gameplay targets 30 fps; game logic runs on a fixed 1/30 step with interpolation, so higher rates keep game speed | `NX_TARGET_FPS=<hz>`, vsync period, targetFrameRate answered -1, `ANativeWindow_setFrameRate` |

## 15/10 (night): title background, bats, New Game

- Title over black: 506 separate texture/sampler pairs in 293 shaders name the sampler first; URP's colour-grading LUT
  read 0 and mapped everything to black, the title particles drew red quads. Pairs accepted in either order (`9e1815a`).
- Crash right after New Game: the `movie::Extractor` constructor was a missing import (no vtable); now an HLE whose
  virtuals all fail (`9e1815a`).
- Bats: a BC1 Texture2DArray 512x288x16 (48 frames, one per channel); WriteTexels ignored the view's first layer and all
  layers landed on layer 0 (`10d0f74`).
- The user played the demo: everything rendered; the story video is skipped (stub); very slow (two builds running).

## 14/10-15/10: the rebuild up to the first picture on Linux

- Lost: the `feat/castlevania` and `android/stall-0710` branches (never pushed). Survived: the data pack (5,398 SPIR-V
  incl. the hand-translated ones, a played save), the newest APK, this log, the sister repositories.
- Base: the Odyssey runtime. Recompiler: DT_RELR (`811604f`), the new NEON/integer instructions (difftest clean),
  `--hook-wrap`, cross-function jump tables, size-0 FDEs (`82b8d55`). New Linux host (SDL3, `61ce342`).
- The original fixes rewritten from the notes: command memory, 8192 lists, null BindProgram, persistent targets, sRGB
  swapchain, svcGetInfo 24/28, GC off, managed exceptions D+, CopyBufferToBuffer, video stub, water (`66fd18c`..`fce799e`).
- Found only in the rebuild: musl `open()` needs `IsPathMounted`/`GetPathLengthMax`; SDK 19 hid forms; the base's NVN 53
  device table sent every material to Unity's magenta error shader; Unity binds every texture through separate
  texture/sampler handles (c[2] words 90 + 2n / 346 + 2n) (`5f7d73e`, `b3df033`).

## Next

1. The APK on the S23: import, start, picture, touch, performance (needs the phone).
2. Run what is still only written: `NX_VIDEO=1` (story clips with sound), widescreen, `NX_TARGET_FPS`, the iGPU
   performance protocol, `NX_HOST_ARCH=x86-64-v3` rebuild.
3. Finish the demo's landing-pad build and play it past the cutscene; then gameplay in both.

- 2026-10-19: arena de blobs + reserva adaptativa em `nvn_cmd.cpp`/`nvn.h`, libc HLE (`libc_hle.cpp`). PC (NVIDIA, teto 144): gameplay 143,8 fps, 0 divergencias do memo. APK `Castlevania-v3-120fps-memo-libc-arena.apk`. NAO verificado no S23 (sem aparelho). Ver `docs/castlevania/studies/render-thread-1910.md`.
- 2026-10-19: pipelines pre-criados (`nvn_pipeline_warm.cpp`, manifesto `pipelines.manifest`): 179/203 criados antes do draw na integrada, fps igual. Ganho de engasgo so verificavel no celular. Integrada: gameplay 40 fps (base 38), presa pela GPU.
- 2026-10-19: Vulkan minimo 1.1 (era 1.3): apiVersion pelo loader, sem dynamic rendering usa render pass objects, shaderDrawParameters habilitado, NX_VULKAN_API. Testado forcando 1.1 na integrada (imagem correta); falta aparelho 1.1 real.
- 2026-10-19: integrated GPU at 120 fps with `NX_QUALITY=turbo` (720p frame, scene 0.4); `performance` 103, `balanced` 69 (default 37). FSR costs ~8 ms there. Vulkan conformance: spirv-val on 5,402 shaders (1 invalid, never run), interlock declaration unused in all 2,909 shaders (now stripped, extension enabled), validation layer 0 errors in pipelined and 1.1 modes, one fixed in the synchronous path. URP tiers per GPU. Study: `docs/castlevania/studies/compat-igpu-1910.md`. Green scene on the A56 still open (phone off adb).
- 2026-10-19: S23 stalls are scene loads on the Unity main thread (replay idle; shader load 215 ms of 14.7 s), not shaders; async pipeline compile (in-frame 1,011 -> 143 ms); host-phase stall report; APK-bundled pipelines.manifest (330 merged); Redmi SIGILL = LSE atomics from -march=armv8.2-a, now armv8-a+crypto (rebuild running). See compat-igpu-1910.md 6-8.
- 2026-10-19: POCO F6 diagnostics: the Adreno 735 shader compiler (libllvm-qgl) crashes deterministically on one pipeline (7/7 runs, v8); crash quarantine (journal + pipelines.bad, one compile worker). Study compat-igpu-1910 section 8.
- 2026-10-20: green scene on the A56 (Xclipse 540) fixed: a missing write-after-write barrier between the guest-memory upload and the texel writes of the 128x1 colour-grading curve textures zeroed four of eight, so the LUT lost R and B. Found with draw traces and texture dumps (RenderDoc reboots that phone). Study: `docs/castlevania/studies/compat-igpu-1910.md` section 10. Noisy band at the top left of the title background still open.
- 2026-10-29: Mali / Vulkan 1.1 readiness (study compat-igpu-1910 section 11): device limits and subgroup support logged with WARNING lines, uniform/storage ranges clamped to the device, unused GroupNonUniform capabilities stripped from 5,400 of 5,402 shaders (the other 2 and 251 keep what they use). PC iGPU: scene correct, 60 fps. Not tried on a Mali or a real 1.1 driver. Next: first-start pipeline precompile, BC to ASTC at import.
- 2026-10-29: pipeline warm-up from the first frames (study compat-igpu-1910 section 12): shaders of the manifest read from the .spv without waiting for the game (`shader_prebuild`, completed in place by `shader_for`), warm jobs queued behind the draws' own, at most 8 at a time. PC iGPU cold start: draws skipped for lack of a pipeline 132 -> 2, scene identical. Not tried on a phone.
- 2026-10-30: noise and missing layers on GPUs without BC fixed (study compat-igpu-1910 section 13): texel writes of compressed blocks were copied into the decoded RGBA8 image as texels; they are decoded first now. Title in full on the S23 FE (trellis, clouds, bats). Gameplay HUD and bat transitions not yet checked. APK `castlevania-full-desbloqueado.apk` built, the S23 FE had the previous build with extra logs when it left adb.
