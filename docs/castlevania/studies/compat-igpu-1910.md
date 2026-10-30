# Compatibility and the integrated GPU (2026-10-19)

Two goals: (1) 120 fps on the PC's integrated GPU (Intel UHD ADL-S GT0.5, 16 EUs), (2) a game that does not depend on an
Adreno driver forgiving invalid Vulkan (Samsung Xclipse 540 on the Galaxy A56 shows a green scene). Everything here was
measured with `tools/auto_bench.py` (the automatic route: D held, Space 5 times a second) on `NX_GPU=integrated`, frame
1920x1080 window, `NX_TARGET_FPS=120`. "Late gameplay" = the part of the route after 105 s of game time; fps is the median
of the 60-frame blocks, replay = CPU of the replay thread, fence = the replay thread's wait for the GPU (with two submits in
flight the frame period is the GPU time).

## 1. Result: 120 fps on the integrated GPU

Presets (`NX_QUALITY`, `games/castlevania-full/quality.cpp`; an explicit `NX_RENDER_HEIGHT` / `NX_SCENE_SCALE` wins):

| Preset | frame height | scene scale | scene pixels | late gameplay fps (p10) | replay | fence |
|---|---|---|---|---|---|---|
| (the game's own, today's default) | 1080 | 0.7 | 1344x756 | 37.4 | 6.6 ms | 18.8 ms |
| `balanced` | 720 | 0.7 | 896x504 | 69.2 (68.6) | 4.3 ms | 9.5 ms |
| `performance` | 720 | 0.5 | 640x360 | 103.0 (102.0) | 4.7 ms | 4.3 ms |
| `turbo` | 720 | 0.4 | 512x288 | **120.0 (119.8)** | 4.9 ms | 0.01 ms |

`turbo` leaves the GPU idle (fence 0.01 ms): the 120 Hz limit is what holds it. The interface is drawn at the frame size and
scaled to the window; the 3D scene is drawn at scale x frame and scaled up into it, so the scene looks like low-resolution pixel
art (frame checked by eye: no artefacts). Android: `quality=turbo` in config.txt, or the existing `render_height=` /
`scene_scale=` keys.

## 2. Where the integrated GPU's time goes

Default settings, `NX_GPU_PROFILE=4`, GPU 26.3 ms per frame: three fragment shaders are 66% (17.3 ms): `d77107f0` 7.4 ms
(12 passes a frame), `d92f0b49` 5.6 ms, `d92cef06` 4.3 ms; each is a URP material shader (2,000-7,000 SPIR-V lines, 6-11 samples,
one loop). Their cost scales with the scene's pixels (0.7 -> 0.33 scale: 17.3 -> 4.9 ms). What does not scale is ~1.7 ms of
1080p interface and blit passes (`cc04943a` 0.9 ms, `669d4e35` 0.46, `2d48ea2a` 0.24), which the 720p frame removes.

Refuted on the way (all measured):

| Idea | Result |
|---|---|
| FSR 1 (`NX_FSR=1`) to hide the low scale | **Costs ~8 ms of GPU on this iGPU** (EASU + RCAS at 1080p, run between passes): it made every low-scale run look GPU-bound at ~40-58 fps. Without FSR the same scales give 60-94 fps |
| Additional lights (`NX_URP_LIGHTS=0/1/2`; the shaders have a loop) | No effect: 37.4 / 38.5 / 38.1 / 38.2 fps. The asset has additional lights per-pixel, limit 8, but the scene uses few |
| HDR / shadows / LUT presets | The asset in use already has HDR off, main shadow map 256, 2 cascades, soft shadows off, LDR grading, LUT 32 (`NX_URP_PROBE=1`): nothing to gain |
| `NX_UBWC_FLAGS=1` (compressed render targets) | 39.7 fps vs 40.9: none |
| `NX_NO_PASS_BARRIER=1`, `NX_CLEARS_TRANSFER=1` | no change in GPU time |
| Barrier count | the old "outside passes" bucket (7.9 ms) was the FSR stage plus the next pass's setup, not clears or barriers: with finer marks the barrier and the pending clears are each below 0.2 ms |
| Frame-to-frame comparison by fps of one window | unreliable: the same configuration gave 37.9 to 46.1 fps between runs. Compare the late-gameplay median over 15+ blocks |

## 3. Vulkan conformance (the compatibility work)

An Adreno forgives invalid usage; other drivers may not. Three checks:

* **SPIR-V**: `spirv-val --target-env vulkan1.1` over all 5,402 translated shaders: **1 invalid** (`8aa7c2a144799b6f`, a compute that
  extracts component 2 of a `vec2` size query: the translator typed a 3D texture as 2D). It is never dispatched (0 dispatches in
  every run), so it is not the cause of anything seen; left as is.
* **Interlock**: all 2,909 shaders that declare `FragmentShaderPixelInterlockEXT` + `SPV_EXT_fragment_shader_interlock` use neither
  `OpBegin/EndInvocationInterlockEXT` nor an interlock execution mode. A capability without its extension and feature enabled makes
  the module invalid. Fixes: (a) `nvn_vk.cpp` enables the extension and `fragmentShaderPixelInterlock` when the device has them
  (log `nvn/vk: fragment shader interlock: extension 1, pixel 1, sample 1`); (b) `nvn_spirv_interlock.cpp` removes the declaration
  from every module that does not really use interlock (and, on a device without the feature, from any module), validated with
  `spirv-val` on a sample after the rewrite (`NX_STRIP_INTERLOCK=0` turns it off). Log: `unused fragment shader interlock
  declaration removed`.
* **Validation layer** (Khronos 1.4.341, from the Ubuntu package, kept in `private/third_party/vvl`; run with
  `VK_LAYER_PATH=<dir> LD_LIBRARY_PATH=<dir> VK_INSTANCE_LAYERS=VK_LAYER_KHRONOS_validation`; the layer writes to **stdout**):
  default pipelined mode, 113 blocks (6,780 frames) from the intro to gameplay: **0 errors**; Vulkan 1.1 render pass path
  (`NX_VULKAN_API=1.1`), 107 blocks: **0 errors**. The synchronous path (no `NX_PIPELINED`) had one:
  `VUID-vkQueueSubmit-pSignalSemaphores-00067` (one render-finished semaphore reused across swapchain images); fixed, the semaphore
  is per swapchain image in both modes (`frame_rendered_semaphore`).

## 4. Vulkan 1.1 as the floor

See `render-thread-1910.md` section 9: `apiVersion` = the loader's up to 1.3, dynamic rendering only when present, render pass
objects otherwise, `shaderDrawParameters` enabled, `NX_VULKAN_API` to cap the version.

## 5. Per-GPU URP tiers (`urp_tier.cpp`)

`NX_URP_TIER` / `urp_tier` = `game | auto | medium | low` (default `auto`), applied to the URP asset in use before each frame's
cameras (the `UniversalRenderPipeline.Render` wrap of `scene_scale.cpp`; field offsets from the Il2CppDumper dump: HDR +0x55, MSAA
+0x5c, main shadows +0x80, shadow map +0x84, distance +0xa8, cascades +0xac, soft +0xd4, grading +0xfc, LUT +0x100, light modes
+0x7c/+0x88, per-object limit +0x8c). `auto` picks `medium` (soft shadows off, one cascade, shadow map <= 1024, distance <= 40) for
Intel, Samsung Xclipse, ARM Mali and Adreno 6xx (the runtime exports `NX_GPU_VENDOR` / `NX_GPU_NAME` when the Vulkan device is
chosen), `low` for PowerVR, nothing for NVIDIA, AMD, Adreno 7xx and Apple. Measured effect on the integrated GPU: none on fps (the
asset's shadows are tiny), which is why it is a compatibility tier and not a speed one. `NX_URP_PROBE=1` logs the asset's fields.

## 6. Stalls on the phone: they are not shaders (S23, 19/10)

The S23 log of a 134 s route (v6, frame-rate cap taken out) has 27 stalls of 100 ms or more, 15.3 s in all: 21 of them (11.7 s)
before gameplay (intro, menus, cinematic) and 6 (3.6 s) one level-load event (frames 4322-4326); in the ~5,000 frames of gameplay
after it, one stall of 116 ms and 70.7 fps on average (median 68.5, p10 66.0, minimum 55.2 over the late blocks).

What was in the stalls (the stall report now says it: `nvn/vk` host phases, `runtime/src/phase.h`, `kernel_watch.cpp`):
* the replay thread was **idle** for 12.6 s of the 14.7 s sampled; shader loading by the game (`shader_for`) was 215 ms, shader modules
  10 ms, pipeline creation 15 ms. Precompiling every shader would not touch these stalls.
* in each stall of 1.2-1.9 s the one guest thread with activity spread over many code places (its most frequent place is 2% of the
  samples) is thread 50, the Unity main thread; the others are parked on condition variables or in sleep stubs
  (`main_00D2C550` -> ... -> `main_01B46730`, a nanosecond-timeout sleep). It is the game's own CPU work in a scene load.
* the PC has the same stalls at the same moments, shorter (up to 0.94 s). A profile of its main thread over 100 s is flat: 66% unnamed
  engine code, 19% C#, no function above 2.3%. No single hot spot to fix.

What does cost time in a frame is a pipeline the game needs and nobody built: 30-60 ms each (23 in one window: 385 ms). Two changes:
* **Async pipelines** (`nvn_pipeline_graphics.cpp`, `NX_ASYNC_PIPELINES=0` off): the driver compile runs on 1-2 background threads;
  until it is done `graphics_pipeline` returns null and that draw is skipped and asked again. S23: pipeline time inside frames 1,011 ms
  -> 143 ms; 313 of 1,475,468 draws skipped. (A second S23 run could not be used: the phone was in someone's hands, the game in the
  background.)
* **Pipelines known from earlier plays**: `pipelines.manifest` (see `nvn_pipeline_warm.cpp`) is bundled in the APK
  (`assets/pipelines.manifest`, copied by `platform_android_assets.cpp` on a first run). `tools/merge_manifests.py` merges the manifests
  of the PC and of every phone without duplicates: 257 (PC) + 73 new (S23) = 330 pipelines. "All shaders precompiled" cannot be
  literal: a pipeline is a shader pair plus a state (formats, blend, depth) that only play reveals. The manifest grows with every
  run and every device; what it holds is built ahead, the rest is built in the background.

## 7. The Redmi (Snapdragon 680, Adreno 610): SIGILL at start (19/10)

`nx.log` of the Xiaomi 220333QL: `CRASH: signal 4` right after start. The CPU is ARMv8.0 (Cortex-A73 / A53: features `fp asimd aes pmull
sha1 sha2 crc32`, no atomics). `CMakeLists.txt` built Android with `-march=armv8.2-a+crypto`, which lets the compiler emit LSE atomics;
the library had 4,466 `cas`, 669 `ldadd`-class and 23 `swp` (counted over the code section; the first near the start of `.text`). Now
`-march=armv8-a+crypto` (no explicit ARMv8.1+ intrinsic in the sources): every generated module (1,947 units, ~1.5 h) is rebuilt.
Not yet checked on the phone when this was written. The same phone has a Vulkan 1.1.128 device driver: the first real test of the
Vulkan 1.1 floor (section 4).

## 8. The POCO F6 (Adreno 735): the driver's shader compiler crashes (19/10)

A diagnostics zip from a Xiaomi 24069PC21G (Snapdragon 8s Gen 3, Android 15, driver 802fa01e) of the v8 APK: 7 crashes in 7 runs, always
`SIGSEGV` (null dereference, fault address 0x48) in `/vendor/lib64/libllvm-qgl.so` (`CreateQGLCShader`) under `vkCreateGraphicsPipelines`,
from the thread that `nvn_pipeline_graphics.cpp:worker()` runs on (it shows as "nvn replay": a thread inherits its creator's name). The
backtrace is identical in all seven (deterministic: one shader pair crashes that compiler). The build is identified by the BuildId in the
backtrace (`b151d318...` = the v8 library); the frames in our code symbolize against `private/castlevania-full/build-android/libcastlevania-full.so`
with `llvm-symbolizer`. Its config also names a custom Turnip driver (`NX_VK_DRIVER=...`) but the log shows the stock driver in use.

**Crash quarantine** (`nvn_pipeline_graphics.cpp`, `NX_PIPELINE_QUARANTINE=0` off): before each compile a slot of `pipelines.crash` in the data
folder names the pipeline (one `pwrite`, which survives the process dying). If the next start finds a slot set, that pipeline goes into
`pipelines.bad` and is never compiled again: its draws are skipped (one object missing instead of a game that cannot start) and the shader pair
is logged (`the last run died compiling the pipeline vs ... + fs ...`), which is what is needed to fix the translation. Tested on the PC with
`NX_TEST_CRASH_PIPELINE=<n>` (dies inside the n-th compile): run 1 exits 139, run 2 starts, logs the quarantine and plays (90 blocks). The first
test quarantined an innocent pipeline too (two workers in flight when one died), so there is **one compile worker** now.

## 9. Still open

* **Green scene on the Galaxy A56 (Xclipse 540)**: fixed, see section 10. Left open there: a band of noisy pixels at the top
  left of the title background (above the cathedral), seen before the fix too; not looked at yet.
* HUD portrait (top left) was a plain white rectangle on the PC too: section 13 explains the noise on phones; the HUD and the bats are unverified after it, see the HUD notes in
  `PROGRESS.md`.

## 10. Green scene on the Galaxy A56: a missing write-after-write barrier (20/10)

**Symptom**: on the A56 (Exynos 1580, Xclipse 540) everything drawn into the scene (backgrounds, 3D) came out green and
different on every run; the UI, drawn after the post chain, was right. Same build on the PC (NVIDIA): correct.

**How it was found** (RenderDoc reboots this phone at Launch, the Vulkan validation layer only reported a
`maxCombinedClipAndCullDistances` 9 > 8, so neither helped):
* `NX_TRACE_DRAWS` (it logs to logcat, not to `nx.log`) showed the scene post pass (fs `16d6870a`) sampling a 1024x32 colour
  grading LUT (texture `1ac`), built by fs `5305ce7c` from eight 128x1 R16F curve textures (`1af..1bd`).
* `NX_DUMP_FRAMES` + `NX_DUMP_ON_TARGET` + `NX_DUMP_TEXTURES` + `NX_DUMP_RAW=1` on the phone and on the PC: the LUT had R = 0
  and B = 0 everywhere on the phone (G ramps 0..253), all three channels on the PC. Four of the eight curve textures (`1b1`,
  `1b5`, `1bb`, `1bd`: every second one in bind order) were all zero on the phone and filled on the PC.
* A temporary log in `apply_texel_writes` showed all eight receiving the right 256 bytes, so the data was written and then lost.
* Not the cause (tried on the phone): R11G11B10 emulation, URP tier, `NX_PIPELINED=0`, `NX_ASYNC_PIPELINES=0`, `NX_HASH_SMALL`,
  `NX_COPY_DEFERRED_MIN=1`, `NX_NO_IMAGE_SHARE`, `NX_SUBMIT_CHUNK_DRAWS`, `NX_UBWC_FLAGS`, ending the pass before a late transfer.
  Screenshots alone misled: the picture changed with timing, the LUT dump did not lie.

**Cause**: `ensure_contents` fills a texture from guest memory (`upload_texture`, zeros for these) and then `apply_texel_writes`
copies the real data (`nvnTextureWriteTexels` / `CopyBufferToTexture`) into the same texels. Two transfer writes to one region
with no barrier between them (`transition` is a no-op when the image is already TRANSFER_DST). NVIDIA runs them in order;
Xclipse sometimes finished the zero upload last. `NX_PIPELINED=0` changed which textures lost.

**Fix** (`nvn_pipeline.cpp`): a TRANSFER -> TRANSFER memory barrier (TRANSFER_WRITE -> TRANSFER_WRITE) before the texel writes and
after each one. After it the LUT has all three channels and the title is in colour. `NX_COPY_WAW_BARRIER=0`: as before.

**Lesson**: after a transfer to an image, any later transfer to the same region needs its own barrier even when the layout stays
the same. Other code that copies twice over one image (look for `transition` used as the only ordering) may have the same flaw.

## 11. Mali and Vulkan 1.1 readiness: device limits and unused subgroup capabilities (29/10)

Looked at the Shinobi and Wonder repositories and at the LASRecomp-Android-Plus releases (notes only, no source) for Mali, shader
precompilation and Vulkan 1.1. Nothing there is Mali-specific beyond a render-scale tier; LASRecomp's 1.1.1 says a Mali-G57 with Vulkan
1.1 "can't run the game" and offers a custom driver (PanVK) instead of a fix. What the runtime lacked, found by reading it:
* it never read `maxUniformBufferRange` (the spec floor is 16 KB; the banks are bound up to 64 KB), per-stage descriptor limits,
  `maxComputeSharedMemorySize` (compute is patched to 32 KB; floor 16 KB) or the subgroup properties;
* every one of the 5,402 translated shaders declares GroupNonUniform Vote/Ballot/Shuffle, but only 253 fragment shaders execute a subgroup
  instruction (251 only `OpGroupNonUniformShuffle`, 2 also Ballot and Vote). The same pattern as the interlock declaration: a device
  that does not back the capability in the fragment stage (a Mali) can refuse 5,149 modules that never needed it.

Done:
* `read_device_limits` (`nvn_caps.cpp`) logs the limits and the subgroup stages and operations at start, with a `WARNING` line for each
  value below what the code assumes (uniform range < 64 KB, shared memory < 32 KB, fewer than 4 sets, 16 vertex bindings or 8 colour
  targets, no fragment-stage shuffle). `note_stage_descriptors` warns once per kind when a stage has more descriptors than the device allows.
* Uniform and storage buffer ranges are clamped to the device's range (`nvn_sets.cpp`) instead of an invalid descriptor.
* `strip_subgroup` (`nvn_spirv_subgroup.cpp`, `NX_STRIP_SUBGROUP=0` off) drops each GroupNonUniform capability no instruction or
  built-in of the module needs. Over the 5,402 shaders: 5,149 end with none, 251 with Shuffle only, 2 unchanged; no instruction
  changed; `spirv-val --target-env vulkan1.1` over the 5,400 changed modules: the only invalid one is `8aa7c2a144799b6f`, which
  already was (section 2).
* PC, integrated Intel (limits: uniform range 1 GB, subgroup 32 with all operations): modules accepted, scene correct, 60 fps.

Not verified: any Mali, any real Vulkan 1.1 driver (the Redmi's 1.1.128 is the candidate), and the phones with this build.
Next: the pipeline warm-up (section 12), then a BC to ASTC transcode at import for GPUs without BC.

## 12. Pipelines built while the game boots (29/10)

Before: the warm-up (`nvn_pipeline_warm.cpp`) built a manifest entry only once the game had loaded both of its shaders, 3 ms per
present. Of the 330 pipelines in the bundled manifest the A56 log showed 153 built ahead and 177 "waiting for their shaders": the ones
of scenes not reached yet, so the first time a scene came in its objects were skipped until the driver finished them.

Now:
* `shader_prebuild(hash)` (`nvn_shaders.cpp`) makes the `ShaderInfo` from `spirv/<hash>.spv` and results.tsv alone, file and reflection
  outside the cache lock, flagged `prebuilt` (no `control`, no `constants`: a pipeline needs neither; only compute reads `control` and
  the manifest holds graphics pipelines). When the game later sets that program, `shader_for` fills `control` and `constants` into the
  same object, so the pipeline built early is the one its draws find (same pointers in the pipeline key).
* The warm-up uses it for every shader not yet loaded, so the whole manifest is started from the first frames, while Unity boots and the
  GPU is idle. An entry whose .spv is missing is dropped for the run (the game reports the shader when it uses it).
* The async compile worker has two queues: pipelines a draw asks for first, the warm-up's behind them (`pipeline_submit_low_priority`),
  and the warm-up keeps at most `NX_PIPELINE_WARM_QUEUE` (8) jobs queued (`pipeline_queue_depth`), so a draw's pipeline never waits
  behind a backlog of 300.
* Log: `nvn/warm: N of M started ahead (x ms on the replay thread), k still to start, d dropped (no usable .spv)`.

Measured on the PC, integrated Intel, driver pipeline cache off (cold start), same 80 s of the intro:
| | no warm-up (`NX_PIPELINE_WARM_MS=0`) | warm-up |
|---|---|---|
| pipelines compiled inside the frames | 148 (92 in one 60-frame window) | 330 started in the first 3 windows, 123 ms on the replay thread |
| draws skipped for lack of a pipeline | 132 | 2 |
Scene identical (same frame dumped), no pipeline rejected or failed. Not measured on a phone: how long the 330 take on a Mali or an
Adreno 6xx, and what they cost the game's boot there (the worker runs at nice 5 and is one thread).
A progress screen was left out: the warm-up runs during the boot, which already takes ~25 s, so there is nothing to wait for; a
progress counter in the launcher would need the native side to report it.

## 13. Noise and missing layers on GPUs without BC: texel writes of compressed blocks (30/10)

**Symptom** (Xclipse 920 on the S23 FE, also the A56): the title's trellis behind the moon is a band of coloured noise with vertical
stripes, the orange cloud layer is missing, the gameplay HUD (portrait card, bars, numbers) is white or noise, the transition bats
are broken. Everything 2D that streams in; the PC is right.

**How it was found** (the phone only; RenderDoc reboots the A56, and the S23 FE is not ours to risk):
* Per-draw snapshots (`NX_SNAP_FOLLOW`) put the first noise at the draws that sample two BC3 sRGB 1024x256 textures.
* `NX_DUMP_TEXTURES` of those images: half right (smooth clouds), half noise, and RGBA8 sRGB: they are BC3 decoded on the CPU,
  because the Xclipse 920 reports no `textureCompressionBC`. The PC samples BC natively and never takes that path.
* A temporary dump of the blocks the decoder read and the texels it wrote, decoded again with Pillow: **0% difference over 19
  textures**: the decoder is exact. A trace of the decoded uploads: 14 in 70 s, all at one frame, the BC3 ones read **empty** and
  never uploaded again.
* So the content did not come from guest memory. `write_texels` / `CopyBufferToTexture` keep compressed regions as rows of blocks
  and `apply_texel_writes` copied them into the image as texels. Native BC takes blocks; this image is RGBA8.

**Not the cause** (each tried on the phone, the picture unchanged): alpha to coverage off, `NX_HLE_LIBC=0`, CPU decode of ASTC and
BC, `NX_HASH_SMALL` up to 4 MB, and the upload ring (below). The first four are in `NX_*` switches that still exist.

**Fix** (`nvn_pipeline.cpp`, `apply_texel_writes`): when the texture's format is decoded on the host (`bc_host_decode`, or
`astc_decoded`), the blocks of each write are decoded (`bc_decode`, `astc_decode_image`) into a staging copy and that is copied.
`NX_NO_TEXEL_DECODE=1`: as before. After it the title is in full on the S23 FE: trellis, clouds, bats. Also a guard when a write
is shorter than its blocks need (logged, skipped).

Also in this commit, not the cause but a real hazard: the CPU-built uploads (BC decoded, the R8 glyph atlas widened, R11G11B10F
widened) went into the upload ring whatever their size, where the plain copies of 1 MB or more use a staging buffer so a scene load
cannot wrap the ring over itself (DEBUG-2 #72). They now follow the same rule (`cpu_built_upload`, `NX_STAGING_RING=1` as before).

**Not verified:** the gameplay HUD and the transition bats after this (the HUD was white on the PC too, so it may have another
cause); Mali; the A56.

