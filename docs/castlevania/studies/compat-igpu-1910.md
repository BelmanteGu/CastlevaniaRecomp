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

## 6. Still open

* **Green scene on the Galaxy A56 (Xclipse 540)**: not found. Refuted there: FXAA (`fxaa=0`), native ASTC (`NX_ASTC_DECODE=1`). The
  interlock declaration (3) and the semaphore reuse (3) are the suspects fixed on the PC side; they need the phone to confirm. The
  APK ladder (`castlevania-full-desbloqueado.apk` of 16/10, v2, v3, v4) tells whether it is the driver or a regression of the
  last days; the phone was not on `adb` when this was written.
* HUD portrait (top left) is a plain white rectangle on the PC too, and the bats are unverified: see the HUD notes in
  `PROGRESS.md`.
