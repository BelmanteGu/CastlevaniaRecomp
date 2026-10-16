# Resolution and anti-aliasing: what decides them, the options, and a plan (2026-10-16)

Complaint (Galaxy S23, full game APK): "the game looks very jagged". Asked: a higher internal resolution and
anti-aliasing, phone first (Adreno 740), the PC too.

This is a study: the levers below are proven from the binaries and the data (capstone on `analysis/main.bin`, the
IL2CPP method map from `global-metadata.dat` v31 + the CodeGenModule pointers, UnityPy on the data pack). Some PC runs
on the integrated GPU were made on 15-16/10 before the "no runs" rule; they are cited as evidence where they settle a
question (marked **run**), and no new run was made for this document. Nothing here changes a default: all the code
written for it is opt-in and builds (PC `castlevania-full`, Android `build_castlevania_apk.sh lib`).

## 1. What decides each resolution today

There are three sizes: the **frame** the game draws (window textures), the **scene** (the 3D camera's render target,
a fraction of the frame), and the **screen** the frame is shown on.

### 1.1 The frame: the Unity-Switch size table and the operation mode

* `svc_am.cpp` answers `GetOperationMode` / `GetDefaultDisplayResolution`: handheld (1280x720) when `NX_HANDHELD` is
  set, docked (1920x1080) otherwise. Android sets `NX_HANDHELD=1` (`platform_android.cpp`, `setenv(..., 0)`) and the
  shipped `config.txt` writes `NX_HANDHELD=1`. Until this change **`NX_HANDHELD=0` also meant handheld** (only the
  variable's presence was tested, `svc_am.cpp` and `svc_misc.cpp`); now `0` is docked.
* The game reacts in `NSHandleTvMode.UpdateOperationMode` (`main+0x1F5CBA0`): `cbz w0` -> `Screen.SetResolution(0x500,
  0x2D0)` (1280x720) or `SetResolution(0x780, 0x438)` (1920x1080); `NSHandleTvModeComp.OnEnable` (`main+0x1F5CBE0`)
  does the same from `Switch.Operation.get_mode`. That is all the mode changes in managed code (no quality switch).
* The player's own size table (`main+0xD3A574`, 1280x720 / 1920x1080 from immediates), the window textures
  (`SetSize2D(0x780, 0x438)` from immediates), the backbuffer surface and the screen object's getters are the four
  pieces `display_size.cpp` maps (`widescreen-1510.md`). With `display_res` auto (the Android default) the 16:9 sizes
  are scaled by `W/1920, H/1080` for the screen's aspect.

Result: **phone (handheld + auto) 1560x720**; PC (docked, widescreen off) 1920x1080.

### 1.2 The scene: URP renderScale 0.7, from an Addressables asset

URP reads the render scale of the pipeline asset in use every frame:
`UniversalRenderPipeline.InitializeStackedCameraData` (`main+0x4CAF250`) does `ldr s0, [x24, #0x60]` at
`main+0x4CAF684` on `GraphicsSettings.currentRenderPipeline`, compares `|1 - s|` with 0.05 (`0x3D4CCCCD`) and stores the
scale in `CameraData+0x14C`; `+0x64` (`m_UpscalingFilter`) goes to `ResolveUpscalingFilterSelection`
(`main+0x4CAF6C8`), `+0x68`/`+0x6C` are `m_FsrOverrideSharpness`/`m_FsrSharpness`. The getter
`UniversalRenderPipelineAsset.get_renderScale` (`main+0x4C3F3F0`, `ldr s0, [x0, #0x60]`) has no caller: it is inlined.

Which asset is in use is **not** the obvious one:

* `QualitySettings` (globalgamemanagers): `m_CurrentQuality 0`, levels Low / Medium / High with
  `RedWine_URP_Settings_Low/Medium/High` (globalgamemanagers.assets path ids 7658/7659, default 7657 = High).
* The boot scene (Addressables bundle `afm_scenes_scenes_boot_*`, MonoBehaviour 23) holds an
  `AddressableProjectSettings` with two AssetReferences: `_defaultRenderPipelineReference` = GUID `92ea2831...`
  (`RedWine_URP_Settings_High.asset`) and `_switchRenderPipelineReference` = GUID `c951b952...`
  (`RedWine_URP_Settings_Low.asset`) - GUIDs resolved through `aa/catalog.json` (key -> bucket -> internal id).
* `AddressableProjectSettings.Start` (`main+0x1B91480`) loads the reference at `this+0x28` (the second one, the Switch
  asset) and its completion lambda `<>c.<Start>b__2_0` (`main+0x1B916E0`) logs, then calls
  `GraphicsSettings.set_defaultRenderPipeline` (`bl 0x4E7AB90` at `0x1B91808`) and `QualitySettings.set_renderPipeline`
  (`bl 0x4E06280` at `0x1B9181C`) with the loaded object. These are the only callers of either setter.
* The Addressables copy of `RedWine_URP_Settings_Low` (bundle `settings_assets_redwine_urp_settings_low_*`, typetree):
  `m_RenderScale 0.7`, `m_MSAA 1`, `m_UpscalingFilter 0` (auto), `m_FsrSharpness 0.92`, `m_SupportsHDR 0`,
  `m_RequireDepthTexture 1`, `m_RequireOpaqueTexture 1` (full resolution, `m_OpaqueDownsampling 0`).
  Medium/High/Default are `m_RenderScale 1.0`.
* The game's `RenderScaleManager` (`Init` `main+0x1F31670`, `SetRenderScale` `main+0x1F31B30`, statics `+0x4..+0x10`
  read from `QualitySettings.GetRenderPipelineAssetAt`) only re-applies those values (`ResetRenderScale`,
  `SetLow/Medium/HighRenderScale`, the overlay/world coroutines `main+0x1F33E2C`/`0x1F342FC`).
* **run** b1-b7 (iGPU, 15-16/10): setting `RenderScaleManager`'s statics, `SetRenderScale` and every QualitySettings
  asset to 0.5 or 1.0 left the scene target at 1344x756; a probe in `UniversalRenderPipeline.Render` (b7) showed the
  asset in use was a different object (`58fc0973c0`, scale 0.70) from the QualitySettings ones (`5906...`). Writing
  that object's `+0x60` before each frame (b8) gave a 1920x1080 scene (the FXAA stage logged a 1920x1080 image).

Result: **phone scene 1092x504** (0.7 x 1560x720), stretched to 2340x1080 (2.14x per axis); **PC scene 1344x756**.
No anti-aliasing anywhere: `m_MSAA 1` in every URP asset, and every camera's `UniversalAdditionalCameraData` in the
scene bundles has `m_Antialiasing 0` (player scene: post-processing on, AA none).

### 1.3 The screen

Android: swapchain = screen x `render_scale` (default 1 on Adreno 7xx), at most 1080 lines -> 2340x1080 on the S23;
the present pass (`nvn_present.cpp`) scales the frame into it (bilinear). PC: the window (vk_present.cpp).

| | frame | scene | screen | scene px |
|---|---|---|---|---|
| Phone today (handheld, auto widescreen, URP 0.7) | 1560x720 | 1092x504 | 2340x1080 | 0.55 M |
| PC today (docked, widescreen off) | 1920x1080 | 1344x756 | window | 1.02 M |

## 2. Options to raise the resolution

Memory: each RGBA8 or D24S8 target at 2340x1080 is 10.1 MB (1092x504: 2.2 MB). URP keeps about five targets at
scene size (colour, depth, the depth copy and opaque copy it requires, a post intermediate) and the window has colour,
depth and a second colour: 2340x1080 everywhere is about +60 MB of GPU memory over today, against 1.0-1.2 GB of kgsl
memory measured with Wonder (mobile-performance-1510.md 1.2). Not a concern.

GPU cost, from **run** A vs b8 on the UHD (ADL-S GT0.5), same build and route, averages over the whole runs (title,
boat cutscene): game default (scene 1344x756) 53.1 fps, fence wait 12.0 ms; scene 1920x1080 + FXAA 42.0 fps, fence
19.6 ms. FXAA alone at 1344x756 measured ~1.2 ms (**run** a2, timestamps; NVIDIA was asked but the RTX was in a failed state
(`nvidia-smi`: GPU requires reset), so the runtime fell back to the only device, the iGPU; the timestamps include the
wait for the scene to finish, an upper bound). So the scene costs **about 5.5 ms per
extra Mpx on the iGPU**; the Adreno 740 is ~5-6x the iGPU in ALU (mobile-performance-1510.md) -> **~1 ms per Mpx on
the S23 (estimate)**, which the measured S23 profile can absorb (main thread CPU-bound at ~83%, GPU fence ~0.05 ms with
turbo, 1.5 ms without; mobile-performance-1510.md 1.1). Tile-based costs (pass loads/stores at a larger size) are not
seen on the iGPU and are part of the phone test.

| # | Option | What changes | Where | Proof it is the lever | Phone result | Risks |
|---|---|---|---|---|---|---|
| R1 | Docked on the phone: `NX_HANDHELD=0` | the game asks 1920x1080; widescreen maps it to 2340x1080 | `svc_am.cpp`/`svc_misc.cpp` (now parses `0`); `config.txt` line | 1.1: the mode only picks `SetResolution(1920,1080)` vs `(1280,720)` and the size table | frame 2340x1080, scene 1638x756 (1.24 M, 2.25x) | `GetPerformanceMode` says boost (no managed reader found besides Unity's own); the existing `config.txt` has `NX_HANDHELD=1` (first key wins) |
| R2 | `render_height` (launcher "Internal resolution", `NX_RENDER_HEIGHT`) | every 16:9 size the game names (both modes) becomes `height x aspect` | `display_size.cpp` (`Target.fixed`) | the same four mapped pieces as widescreen; independent of the mode | 1080: frame 2340x1080, scene 1638x756; 720: today's 1560x720 | above 1080 lines: `Screen.SetResolution` clamps to 1920x1080 internally (`main+0xCA6A74`), the getters are mapped, so it should hold, but 1440/2160 are untested; UI is laid out for the mapped size like any widescreen size |
| R3 | URP render scale (`scene_scale`, `NX_SCENE_SCALE`) | `m_RenderScale` of the asset in use, every frame | `scene_scale.cpp`: wraps `UniversalRenderPipeline.Render` (`main+0x4CA8E40`/`+0x4CA8EE0`, virtual -> table entries) and writes `get_asset()+0x60`; also `RenderScaleManager.Init` (statics) so its later `SetRenderScale` calls agree | 1.2 and **run** b8 | with R1/R2 and 1.0: scene 2340x1080 (2.53 M, 4.6x today) | one icall + compare per frame; >1.0 supersamples (URP downsamples in its final blit, bilinear) |
| R4 | Patch the data instead (the Low asset's `m_RenderScale` in the bundle) | 0.7 -> 1.0 in `settings_assets_redwine_urp_settings_low_*.bundle` | the data pack | 1.2 | as R3 at 1.0 | edits the user's own game files, bundle CRC/hash in the catalog; not recommended (R3 does it at run time) |
| R5 | Screen-size frame without mapping (`render_scale`) | swapchain size only | `platform_android.cpp` | 1.3 | nothing: the frame stays 1560x720 | it is the present target, not the game's resolution |

Cheaper middle ground for weaker phones: R2 at 1080 with the game's 0.7 (scene 1638x756) or R2 at 720 with scale 1.0
(scene 1560x720, 1.12 M).

## 3. Anti-aliasing options

| # | Option | Where it runs | Cost | Proof / status | Risks |
|---|---|---|---|---|---|
| A1 | **FXAA 3.11 on the scene before the UI** (ours) | `nvn_aa.cpp`: at the CoreBlit draw (fs `cc04943a2f30a966`) into the window texture (a target with depth), the scene is run through FXAA (preset 15) into an image of its size and the blit samples that image instead (`g_sampled_override`, `nvn_sets.cpp`); same uv, so the blit's orientation and mapping are kept | iGPU 1.2 ms at 1.02 M (**run** a2); est. ~0.6 ms at 2.53 M on the Adreno 740 | **run** b8: the stage found the blit at both 0.7 and 1.0 scale (1344x756 and 1920x1080 images); the blit hash is the same in the full game (trace of draw 259+) | text is untouched (UI drawn after); the stage ends an open pass before the blit (a pass break on tilers: one extra load of the window texture) |
| A2 | **FSR 1 (EASU + RCAS) on the scene** (ours, `fsr`) | same stage: FXAA -> EASU to the size the blit draws (only when the scene is smaller) -> RCAS (`fsr_sharpness`, stops 0..2 or off) | EASU ~2-3x FXAA per output px (old port: 0.75-1.17 ms on the RTX at 2340x1080) | EASU/RCAS shaders from Wonder's `tools/shaders/fsr`; only with a scene below the frame | with scene 1.0 only RCAS runs (sharpening; can show halos) |
| A3 | Wonder's present-stage FSR (EASU of the whole frame to the screen) | `nvn_present.cpp` | as A2 at screen size | not ported: only useful when the frame is smaller than the screen (render_height < 1080), and it sharpens the UI too | UI halos |
| A4 | **URP's own FSR 1** (`NX_URP_UPSCALE=fsr`) | URP's EASU pass + `FinalPost` `_RCAS`, before the UI | URP's cost, same algorithm | `m_UpscalingFilter` is `asset+0x64` (1.2); the build contains `Hidden/Universal Render Pipeline/Edge Adaptive Spatial Upsampling`, `Scaling Setup` (`_FXAA`, `_FXAA_AND_GAMMA_20`) and `FinalPost` variants with `_RCAS` (48 variants, UnityPy on globalgamemanagers.assets); written by the same Render wrap | the variants' SPIR-V must be in the pack (`spirv/` is the offline translation; a miss would show in `NX_DUMP_SHADER_MISSES`) |
| A5 | **URP's own camera FXAA / SMAA** (`NX_URP_AA=fxaa|smaa[:quality]`) | `FinalPost _FXAA` or the 3-pass SMAA, inside URP before the UI | FXAA as A1; SMAA ~2-3x (edge, blend weights, neighbourhood + stencil) | `UniversalAdditionalCameraData +0x50/+0x54` (`get_antialiasing` `main+0x4C9F370` = `ldr w0, [x0, #0x50]`), copied by `InitializeStackedCameraData` at `main+0x4CAF4FC` (`ldr d0, [x21, #0x50]`); FinalPost has `_FXAA` variants, SMAA has its 3 presets | the only caller of `0x4CAF250` is a direct `bl` (`main+0x4CABFE0`): needs **main regenerated with `--hook-wrap 0x4caf250`** (the hook is written, weak-linked, inert until then) |
| A6 | MSAA (`m_MSAA` 2/4) | the GPU, in the scene passes | cheap on Adreno (on-chip resolve) | the field exists | **not possible today**: the NVN layer has no multisampled textures or resolves |
| A7 | Supersampling (`scene_scale` > 1) | URP renders bigger and its final blit downsamples | 1.5x scale = 2.25x the pixels | R3 | bilinear downsample is a weak filter; costly |

Why the game's own AA (A4/A5) is attractive: it is the engine's code path, applied to the scene only, and costs no
work in our layer; FXAA in URP runs in `FinalPost` at the final size. Why A1 is ready first: it needs no regeneration,
it is independent of URP's choices (works at any scale), and it is already built.

## 4. Recommendation

Phone (S23, mobile-first; GPU idle most of the frame, main thread CPU-bound):

1. **R2 `render_height=1080`** (or R1 docked) -> frame 2340x1080 = the screen, 1:1.
2. **R3 `scene_scale=1.0`** -> scene 2340x1080 (4.6x today's pixels; est. +2 ms GPU on the Adreno 740).
3. **A1 FXAA on** (est. ~0.6 ms). FSR off (nothing to upscale).
4. Fallback tiers: weaker GPUs `scene_scale=0.7` + A1 (+ A2 `fsr=1` for EASU of the 0.7 scene); or `render_height=720`.

Make these the Android defaults only after the test in section 5 (today all are opt-in). The user's current phone
`config.txt` (`render_height=1080`, `fsr=1`) already turns on R2 and A2 with this build: scene 1638x756 at the game's
0.7, FXAA off, EASU to 2340x1080 + RCAS 0.25 stops.

PC: keep the defaults (frame 1920x1080, scene 0.7) until measured; offer `NX_SCENE_SCALE=1.0 NX_FXAA=1` (on the iGPU it
cost ~11 fps in run b8: 53 -> 42 average). With main regenerated, compare A5 (`NX_URP_AA=fxaa`) against A1.

What the launcher options control with this code (keys without `NX_` in `config.txt`, read by `plat::setting`):

| Option | Key | Read by | Effect |
|---|---|---|---|
| Internal resolution | `render_height` | `display_size.cpp` | frame height (both modes), width from the aspect |
| Scene scale | `scene_scale` | `scene_scale.cpp` | URP render scale of the asset in use |
| FSR 1 | `fsr` | `nvn_aa.cpp` | EASU (scene below the frame) + RCAS on the scene |
| FSR sharpness | `fsr_sharpness` | `nvn_aa.cpp` | RCAS stops 0..2, `off` |
| FXAA | `fxaa` | `nvn_aa.cpp` | FXAA on the scene (launcher label says "on by default": runtime default is off until tested) |
| Screen size told to the game | `NX_DISPLAY_RES` | `display_size.cpp` | aspect (auto / WxH / 0 = 16:9) |
| Window scale | `render_scale` | `platform_android.cpp` | swapchain size only |
| (new, no launcher row) | `urp_upscale`, `urp_fsr_sharpness`, `urp_aa`, `fxaa_subpix`, `fxaa_edge`, `fxaa_edge_min` | `scene_scale.cpp`, `nvn_aa.cpp` | A4, A5, FXAA tuning |

## 5. Test plan (after approval; PC on the integrated GPU only, `NX_GPU=integrated`)

Route: `NX_INPUT_SCRIPT="15:A:3;30:A:3;45:A:3;60:A:3;75:A:3;90:A:3"` (title -> boat cutscene), 90 s, `NX_PIPELINED=2`,
`NX_DUMP_FRAMES=600`, `NX_AA_TIME=1`, one run each, the same build:

| Run | Switches | Check in nx.log | Picture |
|---|---|---|---|
| P0 | none | `display size: off`, scene 1344x756 | base crops |
| P1 | `NX_SCENE_SCALE=1.0` | `URP asset ... renderScale 0.70 -> 1.00` | scene sharper, no AA |
| P2 | `NX_SCENE_SCALE=1.0 NX_FXAA=1` | `nvn/aa: FXAA image 1920x1080`, stage ms | edges smoothed, UI text identical to P1 |
| P3 | `NX_FXAA=1` | FXAA image 1344x756 | cheap tier |
| P4 | `NX_FSR=1` | `EASU -> 1920x1080`, `RCAS` | EASU tier |
| P5 | `NX_RENDER_HEIGHT=1080 NX_DISPLAY_RES=2340x1080 NX_SCENE_SCALE=1.0 NX_FXAA=1` | target 2340x1080, scene 2340x1080 | the phone's picture on the PC |
| P6 | `NX_URP_UPSCALE=fsr` | filter 0 -> 3 | URP's own FSR at 0.7 |
| P7 (needs regen) | `NX_URP_AA=fxaa`, then `smaa` | `URP camera anti-aliasing` | URP's AA vs A1 |

Numbers: average fps and fence wait over the gameplay windows only (after the boat starts), stage GPU ms
(`NX_AA_TIME`). Pictures: frames 1800/2400 of each run, crops of the character's cape/sword and a UI text line at 4x
nearest, side by side in `docs/media/rebuild/aa-*.jpg`. Health: no `draw without program` / shader misses
(`NX_DUMP_SHADER_MISSES=1` for P6/P7). Phone (by the lead): P0, P5 and the P5 tier with `scene_scale=0.7`, 5 min each
with cool-down; GPU busy (KGSL) and fence wait, MemAvailable, thermals; then pick the Android defaults.

## 6. Results of the test plan (2026-10-16, PC, Intel UHD ADL-S GT0.5 only, `NX_GPU=integrated`)

Build `0f62b3e` plus one fix found by these runs (below). Each run: the section 5 route, 90 s, `NX_PIPELINED=2`, the
game's own 60 cap (no `NX_TARGET_FPS`). "Gameplay" = the 60-frame windows of the boat cutscene (the windows that
upload >= 5 MB a frame: only the 3D gameplay does), "title" = the rest. Fence wait = how long the CPU waited for the GPU
per frame (the GPU-bound share). Stage = `NX_AA_TIME` GPU time of the scene stage (timestamps around it; includes the
wait for the scene to finish, an upper bound). Runs with a letter suffix are repeats; single 90 s runs vary by
2-4 fps (P0 vs P0b, P1 vs P1b).

| Run | Switches | Frame / scene (log) | Gameplay fps | Gameplay fence ms | Title fps | Stage ms |
|---|---|---|---|---|---|---|
| P0b | none (game default) | 1920x1080 / 1344x756 | **52.8** | 3.7 | 53.6 | - |
| P1, P1b | `NX_SCENE_SCALE=1.0` | 1920x1080 / 1920x1080 (`URP asset 58fc0973c0 in use: renderScale 0.70 -> 1.00`) | 37.9, 37.0 | 6.7, 14.9 | 44.7, 43.3 | - |
| P2, P2b, P2c | `NX_SCENE_SCALE=1.0 NX_FXAA=1` | `FXAA image 1920x1080`, `blit ... reads the scene stage: 1920x1080 FXAA` | 34.2, 38.4, 34.2 | 15.0, 12.3, 7.3 | 41.6-43.8 | 2.0-2.5 |
| P3c | `NX_FXAA=1` | `FXAA image 1344x756` | **50.4** (P3/P3b: 51.2, 51.7) | 0.5 | 53.9 | 1.2-1.3 |
| P4 | `NX_FSR=1` | `1344x756 EASU RCAS -> 1920x1080` | 41.8 | 5.4 | 45.4 | **8.1-8.3** |
| P5, P5b | `NX_RENDER_HEIGHT=1080 NX_DISPLAY_RES=2340x1080 NX_SCENE_SCALE=1.0 NX_FXAA=1` | `target 2340x1080`, `FXAA image 2340x1080` | 26.2, 30.0 | 28.6, 16.3 | 40.1, 40.6 | 1.8-3.2 |
| P5d | the same without `NX_SCENE_SCALE` (scene 0.7) | `target 2340x1080`, `FXAA image 1638x756` | **45.1** | 1.3 | 50.7 | 1.4-1.5 |
| P6 | `NX_URP_UPSCALE=fsr` | `upscaling filter 0 -> 3` | 41.5 | 14.7 | 45.7 | - |
| P7 | `NX_URP_AA=fxaa/smaa` | not run: needs main regenerated with `--hook-wrap 0x4caf250` | | | | |

Health: every run 0 draws without a program / vertex shader / pipeline, no crash, all reached the boat cutscene except
P0 (a cold start: the first run after the build sat on the loading screen at 90 s; P0b repeats it).

Findings:

* **The scene scale lever works** (R3): the asset in use goes 0.70 -> 1.00 and the scene target follows (1920x1080,
  2340x1080 with R2). On the iGPU it is the expensive part: scene 1.0 costs ~15 fps in gameplay at 1920x1080 (52.8 ->
  ~37.5, +2.0 M px) and ~23 at 2340x1080 (P5: 26-30), the fence wait rising to 15-29 ms: **~5-6 ms of iGPU per extra
  Mpx**, as estimated in section 2. The iGPU is GPU-bound here; the S23 profile is not (section 2).
* **FXAA on the scene (A1) works and is cheap**: 1.2-1.3 ms at 1344x756, 1.4-1.5 ms at 1638x756, 2.0-2.5 ms at
  1920x1080 on the iGPU, ~2 fps in gameplay (52.8 -> 50.4-51.7). The UI text is untouched (`aa-text-4x.jpg`: the
  "INICIAR" glyphs are the same pixels in every run; the P5d row sits lower because the widescreen layout moves it).
* **Bug found and fixed** (`nvn_draw.cpp`): the stage binds its own pipeline, sets, viewport and scissor, but the
  replay's `g_bound` cache still remembered the previous draw's; when the blit's viewport equalled the remembered one
  it was not re-emitted and the blit drew at the stage's last viewport, so with the scene below the frame (0.7) the
  whole scene came out in the top-left 70% corner (P3, P3b, P5c; `aa-bug-viewport-cache.jpg`, before | after). Runs at
  scale 1.0 or with EASU (last stage at the blit's size) were not affected. Fix: `g_bound = Bound{}` after the stage.
  P3c/P5d/P2c are the runs after the fix.
* **Our FSR 1 (A2) is too heavy on the iGPU**: EASU (fp32, 12 texel fetches per output pixel) + RCAS at 1920x1080 cost
  ~8 ms; the picture is sharper than the bilinear 0.7 (`aa-character-4x.jpg`, P4) but a full-resolution scene with FXAA
  looks better for a similar frame rate. Keep it opt-in for weak GPUs only after an FP16 EASU (the Adreno has FP16).
* **URP's own FSR (A4, P6) is broken in our layer**: the 3D scene is black (only the UI shows on the title);
  the URP EASU / FinalPost `_RCAS` path needs its own investigation. Do not offer `NX_URP_UPSCALE`.
* The game's 60 cap hides headroom on the title (53-54 fps in every cheap run); gameplay on the PC is also CPU-bound by
  the replay (9-12 ms/frame) in the cheap runs, which is why FXAA costs only ~2 fps there.

Pictures (`docs/media/rebuild/`): `aa-character-4x.jpg` (the title's hero, cape and sword, 4x nearest, 6 runs; the
title background is animated, so the hero moves a few pixels between runs), `aa-text-4x.jpg` (the "INICIAR" button,
4x), `aa-fullframe.jpg` (P0b today, P2c scene 1.0 + FXAA, P5d the 2340x1080 phone tier), `aa-bug-viewport-cache.jpg`.

### Recommendation after the runs

Phone (S23): **frame 2340x1080 (`render_height=1080`, R2) + FXAA on (A1)** as the default, with **`scene_scale`
1.0** if the phone test shows the GPU absorbs it (the S23 waits ~0.05-1.5 ms on the GPU per frame today, against
~5-6 ms per extra Mpx on this iGPU and an estimated ~1 ms on the Adreno 740: 1.0 adds ~2 Mpx). If the phone test
shows GPU time rising past the frame budget, ship scene 0.7 at 2340x1080 + FXAA (the P5d tier: the iGPU kept 45 fps
there, 85% of today). FSR off by default. The user's current `config.txt` (`render_height=1080`, `fsr=1`) gives the
P4-like path (EASU 1638x756 -> 2340x1080 + RCAS): on the iGPU that is the most expensive option; suggest
`fsr=0`, `fxaa=1` instead.

PC: keep the frame and scene defaults; turning **FXAA on by default on PC is reasonable** (-2 fps on the iGPU, the
picture loses the stair-steps of the 0.7 scene), scene 1.0 stays an option for discrete GPUs (`NX_SCENE_SCALE=1.0`).
Defaults are not changed in the code by this test: that is for the lead to decide.

## Files

`runtime/src/nvn/nvn_aa.{cpp,h}`, `runtime/src/nvn/nvn_aa_spirv.inc` (generated by `tools/gen_aa_shaders.py` from
`runtime/shaders/aa/`: `fullscreen.vert`, `fxaa.frag`, `easu.frag` and `rcas.frag` after AMD FidelityFX FSR 1 (MIT)
via Wonder), hooks in `nvn_draw.cpp` (the scene stage before the blit's sets) and `nvn_sets.cpp` (the sampled-view
override), `games/castlevania-full/scene_scale.cpp` (R3, A4, A5), `display_size.cpp` (R2), `svc_am.cpp` /
`svc_misc.cpp` (`NX_HANDHELD=0`), CMakeLists.txt (`nvn_aa.cpp`).
