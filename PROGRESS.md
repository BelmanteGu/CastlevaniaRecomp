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
