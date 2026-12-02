# What to bring from BOTWRecompAndroid (2026-12-01)

[BOTWRecompAndroid](https://github.com/mamcjr/BOTWRecompAndroid) (mamcjr) is a Switch static recompilation with its own
NVN -> Vulkan backend in C. It is MIT, except `runtime/nvn/vulkan/lsfg` (GPL-3.0, left out); code taken from it is
credited in the file and in the README. This study compared it with our runtime, read-only, for the Galaxy A32
(Mali-G52 MC2, 3.7 GB, Android 13, ARMv8.2).

Not verified by running anything: every line below comes from reading both trees. Paths in "theirs" are relative to
their repository; "ours" to this one.

## Already equivalent or not applicable

| Item | Theirs | Ours |
|---|---|---|
| AFBC kept with a format list instead of MUTABLE_FORMAT | `textures.c:628-641` | `nvn_image.cpp:163-184`, `nvn_caps.cpp:170` |
| Mali timeline stall: fence waiter | `exec.c:160-224` | `nvn_frames.cpp:142` |
| Vulkan 1.1 fallbacks (sync1, no extended dynamic state, render pass objects) | `device.c:105-200`, `rpcompat.c` | `nvn_vk.cpp:246`, `nvn_renderpass.cpp` |
| No clock read per draw | OTIMIZACOES-ADRENO750 section 1 | only per command list (`nvn_cmd.cpp:307`) |
| ADPF | `platform/android.c:918-1070` | `perf_hint.cpp` |

Mali r49+ classic render passes, dynamic vertex input, pipeline cache control and BOTW's guest-heap arena do not apply
to the A32 or to this game.

## To port, in order

| # | What | Theirs | Ours today | A32 impact | Effort |
|---|---|---|---|---|---|
| 1 | `driver_is_mali()`: vendor 0x13B5 + driverID ARM_PROPRIETARY (not Huawei Maleoon), r-version | `device.c:2430-2447`, `device_compat.h:66` | name sscanf, `platform_android.cpp:350` | (enables 2-5) | S |
| 2 | Low-RAM profile `NX_LOW_RAM=auto\|1\|0` (auto: MemTotal < 4 GiB): smaller upload ring (16 MB chunks, 2 kept), idle chunks freed after 10 s, block-compressed textures >= 128 px from mip 1, guest texture bytes paged out after upload (MADV_PAGEOUT, not DONTNEED), device buffer cache <= RAM/12, 720p output, pipeline cap | `exec.c:1233-1312`, `device.c:977`, `textures.c:659-677`, `textures.c:961-980`, `exec.c:7053-7070`, `output_scale.c:115` | fixed 128 MB upload buffer (`nvn_vk.cpp:292`); memory guard at 60% of RAM (`memguard_android.cpp:75-78`); render scale 2/3 on Mali-G52 | high | M |
| 3 | Live pipeline / program cap with LRU (1500 on non-Adreno or low RAM, idle 30 s -> destroyed): Mali closed after ~30 min at the mapping limit | `exec.c:4014-4030`, `exec.c:4123` | pipelines kept for the whole process (`nvn_pipeline.cpp`) | med-high | M |
| 4 | BC1 -> ASTC 4x4 instead of RGBA8 (8x smaller); write a BC3 -> ASTC encoder ourselves (the game's art is mostly BC3) | `bc1_astc.h/.c`, `textures.c:229-240` | BC decoded to RGBA8 (`nvn_bc.cpp`) | high | M |
| 5 | Present paced on `VK_GOOGLE_display_timing` (frames queued half a vsync before latch: 30 fps on 60 Hz without 50/16.7 ms judder) | `device.c:470-478`, `device.c:1485-1590` | nanosleep pacing (`nvn_queue.cpp:400-411`) | high | M |
| 6 | Thermal cap 60/45 -> 30 fps while hot (SEVERE or headroom >= 1.0; back after 30 calm readings) | `hle/framepace.c:103-155` | headroom logged only (`frame_stats.cpp:124`) | med | S |
| 7 | 40/45 fps from the panel's highest refresh rate; present mode per GPU (auto / FIFO / MAILBOX) | `device.c:1241-1269`, `device.c:1066-1092` | `NX_FPS_CAP`, `NX_FIFO` | med | S |
| 8 | Nearest filtering for formats the device cannot filter linearly | `textures.c:2127-2135` + exec.c sampler swap | missing (`nvn_sampler.cpp:45`) | med | S |
| 9 | 16/8-bit integer targets written as the low bits (Mali saturates) | `exec.c:3938-3960`, `translate.c:3122` | missing; check with a trace whether Unity uses UINT/SINT targets | low | S-M |
| 10 | Constant-buffer window copied once per submit, patched rows only (13x fewer bytes) | `exec.c:5675-5686`, `cbwin_snap.h` | `NX_DYNAMIC_UBO` / `NX_SET_CACHE`: measure first | med | M |

## Settings in their style

Their menu (`settings.c:40-95`, `ui/menu.mm:560-848`, prelaunch `launcher.mm:1790-1960`): aspect, frame rate (auto / 20 /
30 / 40-45 / 60), 30 fps when hot, FPS overlay (compact / detailed, size, opacity, items: fps, thermal, GPU time, CPU,
battery, memory), internal resolution (25-75%, match, dynamic, 1-4x), upscaler (bilinear / FSR1 / SGSR1), output
resolution (auto / screen / 1080 / 900 / 720), anti-aliasing (off / SMAA / FXAA), RAM saving (automatic / on / off,
with a restart button), present mode, 16-bit depth, driver variables, save a log file; each automatic setting shows what
"automatic" chose on this GPU.

Ours (`android/castlevania/java/.../Props.java:130-200`): handheld, render_height, scene_scale, fsr (+ sharpness),
fxaa, display_res, render_scale, fps_cap, pipelined, gpu_turbo, mem_limit, affinity, chunk_draws, pipeline_cache, mute,
fps_mode / fps_pos. To add: RAM saving, thermal cap, present mode, output resolution cap, overlay items / size / opacity,
driver variables, restart-to-apply, the "automatic chose X here" line.

## Their on-device Maxwell translator

`maxwell/translate.c` writes GLSL compiled on the phone with shaderc, one variant per pipeline state, with its own binding
scheme (cbuf k at binding k, global memory at 17 or a range table at 20/21, textures at 32+i), not Ryujinx's that our
`nvn_shaders.cpp` reads. Adopting it means a second binding path, shaderc in the APK (several MB) and compile time on the
A32's cores; shaders with global memory need their heap machinery. Kept last: the offline pack plus
`NX_DUMP_SHADER_MISSES` and `tools/maxwell/misses_manifest.py` cover the misses.
