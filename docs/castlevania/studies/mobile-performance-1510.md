# Castlevania on phones and weak GPUs: the performance plan, 2026-10-15

Goal (the user's words): "think of the integrated GPU, so that when we run on the S23 and other phones it runs
smoothly". Every performance decision is planned **mobile-first** (Galaxy S23 / Adreno 740, then weaker phones) and
checked on this laptop's **integrated Intel UHD (ADL-S GT0.5, Mesa anv)**, not on the RTX 3050.

Static study: no game was launched (the user was playing, builds were running). Sources: the code of this tree,
`private/castlevania/play.log` (RTX 3050 session of 15/10), the surviving APK
`~/Downloads/Castlevania-options-arm64.apk` (strings of `libcastlevania.so` and of the launcher's `classes.dex`), the
phone data pack (`config.txt`, the Unity assets), `vulkaninfo`, and the S23 measurements of the sister project
SuperMarioWonderRecomp (`docs/nvn/android-perf/*.md`, same runtime, same phone). Desktop breakdown:
[performance-1510.md](performance-1510.md).

## 0. What the lost Android port already knew (from the APK)

The newest APK is the last build of the lost `android/stall-0710` branch. Its launcher has an Options screen whose
texts state what was measured on the S23 (dex string table, decoded with a 20-line parser):

| Option (key) | Values | Launcher text (verbatim) | Runtime side (source path embedded in the dex) |
|---|---|---|---|
| GPU submits in flight (`NX_PIPELINED`) | 0 (synchronous), **2 (default)** | "0 is synchronous (slower on the S23, for comparison); 2 is the measured default." | `nvn_frames.cpp` |
| CPU cores (`NX_AFFINITY`) | 0 (system decides), 2 (not the small cores), **3 (default)** | "3 is Castlevania's default (game on the big core, replay on the middle ones)." | `frame_stats.cpp` |
| Frame rate limit (`fps_cap`) | 30, 40, 45, 60, No limit | "Spaces the frames at a fixed period. A steady 40 can feel better than 30-46 swinging." | `nvn_queue.cpp`, log `nvn: frame pacing at a fixed %.2f ms (NX_PACE_MS / NX_FPS_CAP)` |
| Internal resolution | 540p (light), **720p (default)**, 900p, 1080p (sharp) | - | handheld/docked size table |
| Render scale (`render_scale`) | 50% to 160%, steps of 5 | "Scales the render window against the screen before the internal resolution above caps it." | `platform_android.cpp` |
| Scene scale (`scene_scale`) | Game default, 0.5, 0.6, 0.67, 0.7, 0.75, 0.8, 0.9, 1.0 | "How much of the internal picture the 3D scene uses before the upscale (the interface is not scaled)." | `games/castlevania/display_size.cpp`, wraps Unity's `RenderScaleManager.Init` (log `scene scale %.2f -> %.2f (RenderScaleManager.Init ran; quality scales low/medium/high set, SetRenderScale called)`) |
| FSR 1 (`fsr`) | on/off | "Upscales with EASU and sharpens with RCAS. Costs GPU time: **on the Galaxy S23 at 720p it ran slower**; worth it with a low internal resolution." | `nvn_fsr.inl` |
| FXAA (`fxaa`) | on/off | "Cheap anti-aliasing on the scene (the interface is not smoothed). On by default on Android." | `nvn_fxaa.inl` |
| GPU turbo (`gpu_turbo`) | on/off | "Keeps the Adreno GPU clock high. Hotter and more battery; the game waits less for the GPU." | `perf_hint.cpp` |
| Pipeline cache | on/off, Clear | "On keeps the compiled GPU pipelines on disk so later starts stutter less." | `nvn_pipeline_cache.cpp` |
| Memory limit | Automatic (60% of RAM), 3-6 GB | "The game's own guard acts past this RAM use." | `memguard_android.cpp` |
| GPU driver | System, Turnip (AdrenoTools zip) | "...if the game fails twice with it, the system driver comes back by itself." | adrenotools |
| Frame percentiles (`frame_pctl`) | on/off | "Every 600 frames: p50/p90/p99/max and the share above 20/25/33 ms." | `frame_stats.cpp` |

So on the S23 the original port reached: **title 60 fps**, **gameplay 30-46 fps** swinging (hence the 40 cap
option), pipelined 2 faster than synchronous, game main thread on the prime core. The data pack's `config.txt`
(`NX_PIPELINED=0`) predates those options: it is the 06/10 config written during the grey-screen stall hunt
(android-s23-0610.md), and the first occurrence of a key wins, so **it would force synchronous submits**. A new
phone config must drop that line (or set 2 after the iGPU check of 3.2).

Other lost switches present in the APK strings and not yet in this tree: `NX_SCENE_SCALE`, `NX_FPS_CAP`/`NX_PACE_MS`
(added now, section 5), `NX_STAGING_BUDGET_MB`, `NX_STAGING_MIN`, `NX_FRAME_PCTL`, `NX_DISPLAY_RES`, `NX_FSR*`,
`NX_FXAA*`, `NX_MEM_PRESSURE_MB` (`nvn/vk: memory pressure level %d`).

## 1. The budget

### 1.1 Frame time on the Adreno 740

Measured on the same phone with the same runtime (Wonder, docs/nvn/android-perf/MEASUREMENTS.md):

- A new pipeline costs **15-20 ms** to compile on Adreno; 0.4-0.6 ms from a warm on-disk cache.
- The proprietary driver makes a framebuffer and render pass object per `vkCmdBeginRendering`: **~57 us per pass**
  of driver CPU (one pass = ~50 draws). Castlevania's ~25 passes a frame are ~1.4 ms of replay CPU.
- Present on the CPU: 0.4-0.5 ms. Swapchain: MAILBOX, 5 images at 2340x1080 (the driver gives 5 for 3 asked).
- CPU clocks follow load (DVFS): a synchronous replay measured 29 ms against 20 ms pipelined for the same work, and a
  30-fps lock made every frame slower (clocks drop) until the game never left 30.
- GPU turbo (KGSL power control off): GPU at 719 MHz instead of 220-295 MHz sampled, fence wait 1.5 -> 0.06 ms,
  SoC +10 C. Opt-in only.
- Thermals after 5 minutes: SoC 52.6 C, headroom 0.87 -> 0.83 over back-to-back runs (cool down between A/B runs).

Castlevania's own numbers (desktop, performance-1510.md): ~700 draws, ~510 descriptor sets made, ~25 render passes
and 4.4-7.4 MB of uploads a frame in gameplay; title/menus ~240 draws. Scene at 1344x756 (0.7 of 1920x1080) or
896x504 handheld (0.7 of 1280x720), URP 2D post-processing into one sRGB target, UI native on top.

**A 60 fps frame on the S23 (16.6 ms), split by thread, is the target:**

| Thread | Work | Budget | Where it was | Notes |
|---|---|---|---|---|
| Unity main (prime core X3, 3.36 GHz) | game logic, IL2CPP, NVN recording through the HLE | <= 14 ms | ~20-25 ms on the desktop under contention (performance-1510.md, 2.5) | **the long pole on phones**; the X3 is ~0.85-0.9x a Golden Cove P-core single-thread, and arm64 runs the recompiled arm64 code more directly (2.2) |
| Replay + present (A715/A710, 2.8 GHz) | replay ~700 draws, encode, present pass | <= 12 ms | 4.5-10 ms on the desktop | ~1 ms per 50 draws of driver work on Adreno; 25 passes = 1.4 ms of pass objects |
| GPU (Adreno 740) | 896x504 or 1344x756 scene + post + UI + present pass at 2340x1080 | <= 12 ms busy at sustained clock | not measured | the GPU must finish inside the frame with headroom for clock drops |
| Unity workers (A510/A715) | Burst jobs, audio (FMOD), loading | off the critical path | - | keep the small cores for them |

If 60 cannot be held sustained, the fallback is **a steady 30 or 40** with fixed pacing (NX_FPS_CAP, section 5),
not a swinging 30-46. 40 fps is a clean divisor of a 120 Hz panel (S23: adaptive 120 Hz) but judders on 60 Hz
phones: offer 40 only where the display runs at 120 Hz (ask it with `ANativeWindow_setFrameRate`, section 4 #9).

### 1.2 Memory

- `config.txt` of the pack: `NX_MEM_LIMIT_GB=3.5`. The S23 has 8 GB, ~6.9 GB visible; with Wonder in a course the
  phone kept only **0.93-1.1 GB MemAvailable**, 1.0-1.2 GB of it in GPU memory (kgsl), swap PSS ~1.9 GB.
- Castlevania on Linux: 1.82 -> 2.72 GB process in one session (GC off, `GC_DONT_GC=1`), Vulkan ~420 MB
  (memory-0610.md: images 150-200 MB, staging peak 97 MB, ring 256 MB reserved).
- On the phone ASTC stays compressed (native), so images are 4-8x smaller than on the NVIDIA where ASTC is decoded
  to RGBA8. The ring default is 128 MB off macOS (`NX_UPLOAD_RING_MB`).
- The memory guard must read `/proc/self/statm` (0.12 ms), never `smaps_rollup` (38-63 ms under mmap_lock: Wonder's
  periodic hitch). `memguard_android.cpp` in this tree: statm is the default (checked), `smaps`/`ab` modes only on request.
- What kills the app is the low-memory killer acting on MemAvailable, not our guard. Budget: process <= 3.0 GB,
  GPU <= 0.6 GB. Levers if a long session climbs: `GC_MAXIMUM_HEAP_SIZE` (the guest's Boehm honours it), the
  `NX_KEEP_HANDLES` 8192 cap (already), ring 64 MB.

### 1.3 Thermals and clocks

- The S23 holds full clocks for a few minutes; a 30-minute play session runs at the sustained level (assume ~70-80%
  of peak GPU clock, CPU prime core parked when hot: `frame_stats.cpp` already falls back to all big cores).
- ADPF (`perf_hint.cpp`, Android 13+) reports the frame threads' work against the target; with a frame cap the target
  must be the cap's period, or the phone raises clocks for frames that are on time (fixed now, section 5).
- `NX_GOVERNOR` is **Wonder's** (it hooks Wonder's `procFrame_` at main+e16ac); it does nothing for Castlevania.
  Unity's own pacing: it asks present interval 1 at frame 0 (`present interval 2 -> 1`, `0 of the last 600 presents
  at interval >= 2`), it never locks itself to 30, so the swing 30-46 is the game simply running late.
- Design rule: a stable lower load beats a peak that throttles. Measure every change with thermal headroom logged
  (the `threads:` line has it) and a cool-down between runs (Wonder's `tools/phone_thermal_wait.py`).

## 2. What transfers from the desktop study, and what does not

| Desktop finding (performance-1510.md) | On phones | Why |
|---|---|---|
| Serial replay + GPU wait on Unity's main thread (25 ms) -> **replay thread** (default now) | **transfers, bigger** | the phone's main thread is the long pole; the original port shipped it |
| Fence wait 11-13 ms in the synchronous path -> `NX_PIPELINED=2` | **transfers, much bigger** | Wonder on the S23: pipelined +13-20 fps over synchronous (sync 30.4, pipelined 43.8 fps mean); the lost port's measured default was 2 |
| Generated code at baseline x86-64 (std::fma/trunc/floor are libm calls) -> `NX_HOST_ARCH=x86-64-v3` | **already solved on arm64** | checked with clang 21: on `--target=aarch64-linux-android30 -march=armv8.2-a+crypto` `std::fma` -> one `fmadd`/`fnmsub`, a 4-lane loop -> `fmla v.4s`, `trunc/floor/ceil/nearbyint/round` -> `frintz/frintm/frintp/frinti/frinta`, `sqrt` -> `fsqrt`; on baseline x86-64 every one of them is `call fmaf@PLT` etc. The Android CMake branch already passes `-march=armv8.2-a+crypto` and hidden visibility. Only x86 desktops need the opt-in flag |
| Upload ring in system memory read over PCIe -> `NX_RING_DEVICE=1` | **irrelevant** | unified memory: on the iGPU every heap is DEVICE_LOCAL+HOST_VISIBLE; on Adreno the ring is already GPU-local, write-combined. Wonder: `NX_RING_CACHED=1` gave no gain on the S23. Never read the ring on the CPU (uncached) |
| Cold pipeline cache (84 pipelines = 1.2 s) | **transfers, worse** | 15-20 ms per pipeline on Adreno vs ~14 ms on NVIDIA; the first area entry stutters for seconds without a warm cache |
| CPU ASTC decode hitches (24-100 ms a texture) | **gone on Adreno and on the iGPU** | both report `textureCompressionASTC_LDR` (the S23 log: ASTC native, 0 decoded; `vulkaninfo` here: Intel true, NVIDIA false). The desktop hitch is NVIDIA-only |
| BC formats | **native on Adreno**, CPU-decoded on Mali | DEBUG #80: the S23 uploaded BC1/BC4/BC5/BC7 natively; `nvn_bc.cpp` decodes only where `textureCompressionBC` is false (Mali phones). The game's art is 1.6 GB of BC3 (3.5): on Mali that path is a memory wall, not only a hitch |
| Build contention (ninja on the same CPU) | n/a | but the phone equivalent is thermal throttling and Android moving threads between cpusets |
| Log flood (profiler heartbeat) silenced | transfers | logcat writes are dearer on Android |
| Present mode IMMEDIATE on NVIDIA/X11 | different | Android: MAILBOX (or FIFO); see 4 #9 |

## 3. Questions answered from the code and the assets

### 3.1 Which GPU is used, and how to pick the iGPU

`nvn_gpu_pick.cpp`: `NX_GPU=integrated` (or `NX_GPU=0`, or `NX_GPU=UHD`). Default is the first discrete GPU.
`vulkaninfo` on this laptop: GPU0 Intel UHD Graphics (ADL-S GT0.5), Mesa 26.0.8, **integrated**: one 11.1 GiB heap,
every type DEVICE_LOCAL (unified memory like a phone), `textureCompressionASTC_LDR = true`, `BC = true`, `ETC2 =
true`, `shaderFloat16 = true`, `VK_KHR_push_descriptor`. The RTX 3050: ASTC false.

How good a proxy it is: the ADL-S GT0.5 has 16 EUs at up to ~1.3 GHz, about 0.33 TFLOPS FP32 (estimate: 16 EU x
8 lanes x 2 x 1.3 GHz), on dual-channel system memory. The Adreno 740 is ~2 TFLOPS (estimate). So **the iGPU is
weaker than the S23 by ~5-6x in ALU** and close to a mid-range phone GPU (Adreno 618-642L class). Rule:

- **60 fps on the iGPU => large GPU headroom on the S23 and playable on mid-range phones.**
- What the iGPU does not show: tile-based (GMEM) costs of render pass loads/stores and pass breaks (Intel is an
  immediate renderer), Adreno driver CPU per pass, DVFS/thermals, BC decode (Intel has BC; force it with
  `NX_FORCE_BC_DECODE=1` to imitate a Mali phone). These are counted (passes, loads), not timed, on the laptop.
- The CPU side of the laptop is faster than a phone: a CPU win on the laptop is a bigger win on the phone, but a
  CPU budget that fits on the laptop may not fit on the S23. Use the `threads: game main` CPU % (section 6).

### 3.2 Why the phone config had `NX_PIPELINED=0`

The base runtime is synchronous by default off macOS since Wonder DEBUG-2 #76 (exploded meshes with pipelined
fences on Windows); the Android branch inherited that and `config.txt` was written with `NX_PIPELINED=0` on 06/10
while hunting the grey-screen stall (to remove one variable). The later Options screen says the S23 measured 2 as
the default, faster than 0. In this tree `pipelined()` is off unless `NX_PIPELINED>=1` (`nvn_frames.cpp`), so
nothing changes until the config says so. On the desktop, with the replay thread, pipelined lets the replay of
frame N+1 overlap the GPU of frame N: the replay thread's cost becomes max(replay, GPU) instead of the sum. On the
iGPU this is the first thing to measure (protocol 6, run B).

### 3.3 Render scale: what controls Castlevania's GPU load

- `platform_android.cpp` `default_render_scale()` (GPU tier from the device name: Adreno >= 700 / Mali-G710+ /
  Immortalis / Xclipse = 1.0; Adreno 6xx / Mali-G76+ = 0.85; older 2/3; log `gpu: %s -> default render scale %.2f`)
  feeds only `window_size()`, which is used when the surface has no fixed extent. On Android the surface has one
  (`currentExtent` = 2340x1080), and **Castlevania ignores the system size anyway** (widescreen-0610.md: it reads its
  own 1280x720 / 1920x1080 table at `main+0xD37234`). So the tier scale does nothing for this game today.
- The levers that do change Castlevania's pixels: (a) handheld (`NX_HANDHELD=1`, Android default: 1280x720 frame,
  scene 896x504) vs docked (1920x1080, scene 1344x756); (b) the game's **scene scale** 0.7 (URP render scale, set by
  `RenderScaleManager`); (c) the present pass at full panel size (2340x1080: the cost is fixed, ~2.5 Mpx of a
  bilinear blit); (d) widescreen `NX_DISPLAY_RES` (2340x1080 frame: +38% pixels, not rebuilt yet).
- Plan (4 #4): the GPU tier picks **handheld + scene scale** (S23: handheld, scene 0.7 = the game's default,
  optionally 1.0 for sharpness if the GPU has headroom; Adreno 6xx: handheld, scene 0.6; Mali-G57 class: handheld,
  scene 0.5 + FSR 1). FSR 1 only pays when the scene is small: the lost launcher states that FSR at 720p was **slower**
  on the S23. FXAA (0.3-0.6 ms on the RTX at 1344x756; ~0.5 ms estimated on the S23) was on by default on Android.
- The present pass upscales 1280x720 to 2340x1080 with bilinear. Cheaper alternative for weak phones: a smaller
  swapchain (`ANativeWindow_setBuffersGeometry` 1560x720, the display's hardware scaler does the rest): Wonder
  estimated -0.2 ms GPU and -20..35 MB.

### 3.4 Textures: ASTC and BC

Measured for this game's assets: see 3.5 (BC3 is the bulk of the art; ASTC is the UI). Code facts:

- `nvn_vk.cpp:202`: `set_astc_native(g_features.textureCompressionASTC_LDR)`; log `nvn/vk: ASTC native` or
  `decoded to RGBA8 at upload`. Adreno 740 and the Intel iGPU: native. `NX_ASTC_DECODE=1|linear|srgb|<hex>` forces
  the CPU path (to imitate the NVIDIA hitch on the iGPU).
- `nvn_bc.cpp:209`: BC1-5/BC7 decoded on the CPU **only** without `textureCompressionBC` (Mali; Adreno and Xclipse
  have BC, and so does Intel); `NX_FORCE_BC_DECODE=1` forces it. BC6H is never decoded. Cost of the CPU decode: a
  scalar loop, one block at a time, at upload, inside the replay; a 1024x1024 texture is ~65k blocks: ~3-7 ms for BC3/BC1 and
  more for BC7 on an A715 (estimate, to measure with `NX_FORCE_BC_DECODE=1`); and the decoded image is 4x (BC3/BC7) or 8x (BC1) bigger in GPU memory.

### 3.5 The game's texture formats (measured: all 1,891 Unity files of the demo's data pack)

Scan of every `.bundle`/`.assets` file of `extract/romfs/Data` with UnityPy (`m_TextureFormat`, `m_CompleteImageSize`;
0 read errors). Sizes are the stored (compressed) bytes for the whole demo, not what one scene keeps resident:

| Format (Unity) | Textures | Stored MB | Mpx | On Adreno 740 / Intel | On Mali (no BC) |
|---|---:|---:|---:|---|---|
| **DXT5 (BC3)** | **1,486** | **1,611** | **1,275** | native | CPU decode to RGBA8: 4x memory (~6.4 GB if all were resident) |
| Texture2DArray, GraphicsFormat 4/8 (RGBA8 sRGB/UNorm) | 6 | 120 | 1.5 | uncompressed | same |
| Alpha8 (font atlases, CJK 4096x4096/4096x2048) | 167 | 76 | 79 | uncompressed | same |
| ASTC 4x4..12x12 (UI atlases, portraits, some props) | 874 | 78 | 359 | native | native (Mali has ASTC) |
| RGBA32 / RGB24 / RFloat / RGBAHalf / RG32 | 233 | 72 | 18 | uncompressed | same |
| BC4 | 412 | 14 | 29 | native | decode to R8 (2x) |
| DXT1 (BC1) + Texture2DArray GF96 (DXT1 sRGB: the bats) | 99 | 15 | 19 | native | decode, 8x |
| DXT1/DXT5 Crunched | 61 | 1.4 | 24 | Unity itself decodes crunch on the CPU at load (every platform) | + our BC decode |
| BC5, BC6H, GF101/GF139 arrays | 15 | 7 | 2 | native | BC6H not decoded |

Conclusions:

- **The game's art is BC3** (1,486 textures, 1.6 GB stored, 1.3 Gpx), not ASTC: ASTC is the UI and portraits
  (874 textures, 78 MB). On Adreno and on the iGPU everything is sampled natively: **no CPU decode on the S23**.
- **Mali phones are the problem**: every BC3 texture is decoded on the CPU inside the replay (~3-7 ms per 1024x1024 on a
  big core, estimate) and stored 4x larger; a scene with 300 MB of BC3 resident becomes 1.2 GB of GPU memory. For
  Mali the real fix is a one-time **BC -> ASTC transcode at install** (BC3 -> ASTC 6x6/8x8: same or smaller; Wonder's
  ANDROID-PORT.md decision D1) or a compute-shader decode; the CPU decoder stays the fallback. Not a priority for the S23.
- The iGPU imitates a Mali phone with `NX_FORCE_BC_DECODE=1` (time and memory of the decode path).

## 4. The work list, ranked by gain per cost on phones

| # | Item | State | Expected gain on the S23 | Cost / risk | Weak-GPU (iGPU) check |
|---|---|---|---|---|---|
| 1 | **Replay thread** (Castlevania default) | done 15/10 (`nvn_worker.cpp`) | the biggest single one: replay + GPU wait + present leave Unity's main thread (desktop 29 -> 56 fps in the original) | low | protocol run A |
| 2 | **Pipelined submits `NX_PIPELINED=2`** | switch exists; phone config must drop `NX_PIPELINED=0` | Wonder S23: +13 fps (30.4 -> 43.8 mean); lost Castlevania port: measured default 2; with GPU-bound frames up to the whole GPU time off the replay thread | medium: Wonder's exploded meshes (#76) were never seen in Castlevania (the 06/10 desktop run B showed none); check geometry, UI, water, bats | run B vs A, visual checklist |
| 3 | **Warm pipeline cache** + pre-warm | cache exists (`pipelines_<vendor>_<device>.bin`); file per device | removes 1-4 s of stutter at each first area entry (15-20 ms per pipeline on Adreno) | low; ship a pre-warm pass later: replay the logged pipeline keys at the loading screen (Wonder PLAN P1) | run C (second run) |
| 4 | **Resolution by GPU tier for Castlevania**: handheld + scene scale (`NX_SCENE_SCALE`, wrap of `RenderScaleManager.Init`), FSR 1 + FXAA only when scene <= 0.6 | to rebuild (lost: `display_size.cpp`, `nvn_fsr.inl`, `nvn_fxaa.inl`); Wonder's present-pass FSR is ready to port | scene 0.7 -> 0.5 halves the scene pixels: ~30-45% of the GPU frame on fill-bound scenes | medium (find `RenderScaleManager` in script.json/global-metadata; addresses in the lost log line) | run D (`NX_SCENE_SCALE`) on the iGPU, which is fill-bound |
| 5 | **Affinity: game main on the prime core** (`NX_AFFINITY=3`) | **done now** (Castlevania default on Android) | the lost port's measured default; Unity's main thread is the long pole | low; `NX_AFFINITY=0` restores | n/a (Android only) |
| 6 | **Fixed frame pacing** `NX_FPS_CAP=30/40/45` + ADPF target | **done now** | a steady 40 instead of 30-46; lower, steadier clocks: cooler, longer sustained | none (opt-in) | run E (`NX_FPS_CAP=30`): present intervals all in 31-36 |
| 7 | **Replay CPU per draw**: push descriptors (present on Adreno 740 and Intel), larger per-submit set cache (~510 sets made a frame), fewer render passes (Adreno: 57 us each; cache VkRenderPass/VkFramebuffer objects `NX_RENDER_PASS_OBJECTS=1`) | future | 2-4 ms of the replay thread on the S23 | medium | count `descriptor sets ... made` and `passes ended` per frame |
| 8 | **Render-pass load/store on tilers**: `LOAD_OP_DONT_CARE`/`CLEAR` where the game clears, `STORE_OP_DONT_CARE` for depth, `VK_QCOM_render_pass_store_ops`/`load_store_op_none` (present on the S23) | future | GMEM traffic per pass (25 passes x 896x504-1344x756) | medium (correctness: only provable with snapshots) | iGPU cannot time it: count loads in the snapshot |
| 9 | **Display rate**: `ANativeWindow_setFrameRate(60, or 120 with a 40 cap)`, FIFO vs MAILBOX choice on Android | future (Hades has `apply_frame_rate` to copy) | power: a 120 Hz panel showing 60 fps content wastes refreshes; 40 fps needs 120 Hz | low | n/a |
| 10 | **Texture streaming spikes** (for Mali also BC3 -> ASTC transcode at install, 3.5): staging budget (`NX_STAGING_BUDGET_MB` in the lost runtime), upload of big textures spread over frames, BC decode off the replay thread (Mali) | future | loading-window hitches (desktop: 112.9 MB of staging in 60 frames at an area load) | medium | `staging:` and `created over` lines; `NX_FORCE_BC_DECODE=1` run on the iGPU |
| 11 | **Unity side**: `Application.targetFrameRate`/`QualitySettings` from the game's Settings (the game has a quality menu: low/medium/high render scales per the lost log line), particle counts | study | unknown | needs the IL2CPP metadata | - |
| 12 | **GPU turbo** (`NX_GPU_TURBO=1`) | exists (opt-in) | Wonder: holds 60 in the heavy section, +10 C | high thermal cost: opt-in only | n/a |
| 13 | ADPF (`perf_hint.cpp`) | exists, on | Wonder: clocks follow late frames | none | n/a |

Not worth it on phones: `NX_RING_DEVICE` (unified memory), `NX_HOST_ARCH` (arm64 already native), ASTC transcoding
(Adreno is native), GPU-tier `render_scale` of `platform_android.cpp` for this game (ignored, 3.3).

## 5. Changes made today (working tree, not committed; `clang++ -fsyntax-only` with the build's flags; the Android
branches checked with `-D__ANDROID__` on the host headers: no NDK on this machine)

| Change | File | Gate | Why |
|---|---|---|---|
| `NX_FPS_CAP=<fps>` / `NX_PACE_MS=<ms>`: `pace_present` uses max(the game's interval x 16.7 ms, the fixed period); logs `nvn: frame pacing at a fixed %.2f ms (NX_PACE_MS / NX_FPS_CAP)` once (the lost runtime's line) | `runtime/src/nvn/nvn_queue.cpp` | opt-in env, any game, every platform (Android: an `NX_FPS_CAP=40` line in `config.txt`) | a steady 30/40 on a hot phone or a weak GPU; lets the iGPU test a stable 30 |
| ADPF target = the capped period when `NX_FPS_CAP`/`NX_PACE_MS` is set (was always 16.7 ms) | `runtime/src/perf_hint.cpp` | Android only; unchanged without the switches | a capped frame is not reported late, clocks are not raised for nothing |
| `NX_AFFINITY=3`: the game's main thread (role 1, ticked by Castlevania's `QueuePresentTexture`) on the fastest cluster, the replay thread (role 0) on the middle ones; **Castlevania's default on Android** (other games: unset = 0, unchanged) | `runtime/src/frame_stats.cpp` (+ `#include <nx/game.h>`) | `game::is_castlevania()`, Android only (`place()` is Android code); `NX_AFFINITY=0` restores the scheduler | the lost port's measured default ("game on the big core, replay on the middle ones"); hot phone: falls back to all big cores |

Rebuild: runtime only (`ninja -C private/castlevania/build castlevania`), no regeneration. The Android build also
needs the NDK and the lost Android pieces (AndroidManifest for `games/castlevania`, packaging), not on this machine.

## 6. The integrated-GPU test protocol (every perf change)

Setup, the same for every run:

- No build running (`pgrep -f "ninja -C"` empty), laptop on AC, the same save, the same spot: (S1) the title for 60 s,
  (S2) the opening cutscene / boat scene (water, dialogue), (S3) the first gameplay area with bats and enemies (the
  heaviest: 700 draws), (S4) an area load (loading window).
- Environment: `NX_GPU=integrated NX_HANDHELD=1` (the phone's 1280x720 frame) and the phone switches under test.
  Optional to imitate a Mali phone: `NX_FORCE_BC_DECODE=1`. Pin the game to P-cores to remove noise: `taskset -c 0-7`.
- First run of a build on the iGPU compiles every pipeline (`pipelines_8086_468b.bin` does not exist yet): always
  discard the first run, measure the second (run C measures the first on purpose).
- Two runs per configuration, alternated (A B A B), each 3 minutes; the log is `NX_LOG=private/castlevania/igpu_<run>.log`.

Runs:

| Run | Switches | Question |
|---|---|---|
| A | (defaults: replay thread on, synchronous) | baseline |
| B | `NX_PIPELINED=2` | does the GPU overlap pay on the weak GPU (expected: yes, the GPU is the long side on the iGPU) |
| C | first run after deleting `pipelines_8086_*.bin` | worst case stutter of a fresh install |
| D | `NX_SCENE_SCALE=0.5` (once rebuilt) / docked vs handheld | fill-rate sensitivity: how much of the frame is pixels |
| E | `NX_FPS_CAP=30` | pacing: present intervals in 31-36 ms |
| F | `NX_GPU_PROFILE=1` (one short run) | GPU time per pass: which passes dominate (post-process, UI, present) |

What to read from the log (lines already printed every 60 or 600 frames):

- `nvn/vk: using GPU 0, Intel(R) UHD Graphics (ADL-S GT0.5)`, `nvn/vk: ASTC native`, `pipeline cache ... (N bytes loaded)`.
- `nvn/vk: per frame over 60: fps, replay, fence wait, present, upload`: the replay thread's sum (replay + fence
  wait + present) is its frame time.
- `nvn: present queue full (game main waited for the replay thread) in N of 600 presents`: N high = the replay
  thread (GPU) is the bottleneck; N low = Unity's main thread.
- `threads: game main ... on a CPU X%` and `threads: replay+present ... X%`.
- `present intervals over 600: <14 ms, 14-19, 19-25, 25-31, 31-36, 36-50, more`.
- `created over 60 frames: N pipelines (ms), N ASTC textures decoded (ms)`; `staging:`; `hitch:` lines.
- `nvn: descriptor sets: ... made`, `nvn passes ended: ...` (divide by frames: the Adreno CPU cost proxy).
- `memory:` (process GB).

Pass / fail (gameplay S3, second run, medians of the 60-frame windows):

| Metric | Pass | Fail |
|---|---|---|
| fps (S1 title) | >= 58 | < 55 |
| fps (S3 gameplay), uncapped | >= 45 (=> S23 >= 60 expected on the GPU side) | < 30 |
| present intervals in 14-19 ms (uncapped) or in the cap's bin (capped) | >= 85% of 600 | < 70% |
| intervals over 50 ms (S3) | <= 3 per 600 | > 10 |
| fence wait (synchronous) / present queue full (pipelined) | <= 10 ms / <= 150 of 600 | > 14 ms / > 400 |
| pipelines created in an area already visited | 0-2 per 60 frames | > 10 |
| render passes per frame / descriptor sets made per frame | <= 30 / <= 400 (no regression) | +20% against the previous build |
| memory (process) after 10 minutes | <= 3.0 GB | > 3.5 GB (the phone's limit) |
| visual | title, Settings text, loading screen, water, bats, dialogue boxes identical to the RTX run | any difference |

A change ships to the phone only when it passes on the iGPU and does not regress the counters that the iGPU cannot
time (passes, descriptor sets, uploads per frame).

## 7. Next steps, file by file

| Step | Files | Rebuild / regeneration |
|---|---|---|
| 1. Run the protocol (A, B, C, E) once builds are idle | - | runtime rebuild for today's changes only |
| 2. New phone `config.txt`: drop `NX_PIPELINED=0` (or `=2` after run B), keep `NX_HANDHELD=1`, `NX_MEM_LIMIT_GB=3.5`, the two Castlevania fixes | data pack | none |
| 3. If run B is clean: `pipelined()` default 2 for `game::is_castlevania()` (as the replay thread) | `runtime/src/nvn/nvn_frames.cpp` | runtime |
| 4. Scene scale: find `RenderScaleManager.Init` and its static fields from `script.json`/`global-metadata.dat`, wrap it like the lost `display_size.cpp` (`--hook-wrap` or function-table patch), `NX_SCENE_SCALE` + `scene_scale` config key; tier default from the device name (reuse `default_render_scale()`'s tiers, mapped to scene scale) | `games/castlevania/display_size.cpp` (new), `games/castlevania/game.cpp` | **main regeneration** if a `--hook-wrap` address is added (only `code_*.cpp` of that function and `table.cpp` change); none if the function table entry is patched at run time |
| 5. FSR 1 + FXAA for small scenes: port Wonder's present-pass EASU/RCAS (`nvn_fsr_spirv.inc`), then the scene stage of fsr-aa-0610.md; FP16 (`shaderFloat16` exists on Adreno 740 and Intel) | `runtime/src/nvn/nvn_present.cpp`, new `.inl`s | runtime |
| 6. `ANativeWindow_setFrameRate` from Hades' `apply_frame_rate` (60, or 120 when `NX_FPS_CAP=40`) | `runtime/src/platform_android.cpp` | runtime (Android) |
| 7. Pipeline pre-warm at the loading screen from a key list saved next to the cache | `runtime/src/nvn/nvn_pipeline_cache.cpp` | runtime |
| 8. Replay CPU: push descriptors for the common set layouts; `NX_RENDER_PASS_OBJECTS=1` measured on the phone | `nvn_sets.cpp`, `nvn_renderpass.cpp` | runtime |
| 9. Load/store ops for tilers (DONT_CARE where the game clears or never reads back) | `nvn_renderpass.cpp`, `nvn_clears.cpp` | runtime |
| 10. Mali: BC decode on a worker thread (or ASTC transcode at install) and a staging budget per frame | `nvn_bc.cpp`, `nvn_upload.cpp` | runtime |
| 11. Android build environment on this machine: NDK 28.2, `games/castlevania/AndroidManifest.xml`, `android/build_apk.sh --game castlevania` | android/, games/castlevania | full Android build of the generated code (1,840 files) |
