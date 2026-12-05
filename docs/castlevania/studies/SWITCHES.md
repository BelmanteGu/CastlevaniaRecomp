# Runtime switches (environment variables)

Every switch below works on the normal build, no rebuild needed. Moved here from [DEBUG.md](DEBUG.md) (700-line
rule); the bugs each one helped find are in DEBUG.md and [DEBUG-2.md](DEBUG-2.md). Player-facing ones are also in the
README.

| Variable | What it does | Code |
|---|---|---|
| `NX_LOG=<file>` | runtime log (use `private/wonder/nx.log`) | runtime |
| `NX_DUMP_FRAMES=N` | every Nth presented window texture â†’ `private/wonder/frames/NNNNN.ppm` | nvn_vk.cpp |
| `NX_DUMP_TEXTURES=<hex>,<hex>` | at the same frames, those `NVNtexture*` are read back too â†’ `NNNNN_<texture>.ppm` (blitted to RGBA8) | nvn_debug.cpp |
| `NX_DUMP_RAW=1` | with the above: texels as stored â†’ `.raw` (u32 width, height, VkFormat, then 4-byte texels) | nvn_debug.cpp |
| `NX_DUMP_ON_TARGET=<hex>` | dump `NX_DUMP_TEXTURES` right after the submit that draws into that texture (every `NX_DUMP_FRAMES`-th such draw), before later frames overwrite them | nvn_draw.cpp, nvn_vk.cpp |
| `NX_TRACE_DRAWS=<first>` | logs 80 replayed draws from draw number `<first>`: shaders, targets, textures (handle:texture, size, format, `rt` = GPU-written), fragment `c3` contents, blend/mask/logic op, viewport/scissor/cull, depth | nvn_draw.cpp |
| `NX_TRACE_TARGET=<hex>` | with `NX_TRACE_DRAWS`: only draws into that color target | nvn_draw.cpp |
| `NX_TRACE_TEXTURES=1` | every `nvnTextureInitialize`: target, format, size, levels, flags, storage size, block height, swizzle | nvn_objects.cpp |
| `NX_NVN_LISTS=1` | per ended command list (a window of 200): commands, draws, calls, the caller; per submit (5 frames): handles | nvn_cmd.cpp, nvn_queue.cpp |
| `NX_NVN_STATES=1` | decoded state objects and samplers as they are bound | nvn_state.cpp, nvn_sampler.cpp |
| `NX_DUMP_SHADER_MISSES=1` | writes shader blocks that have no SPIR-V yet (to translate offline) | nvn_shaders.cpp |
| `NX_NVN_REAL=1` | records every proc's real driver address in `nvn_trace.txt` | nvn_trace.cpp |
| `NX_TRACE_SKIN=1` | the first draws of every vertex shader with an integer vertex input (skinned models): input formats and streams, vertex uniform blocks, the first vertices' bone indices and the bone rows of c8 they select | nvn_draw_trace.cpp |
| `NX_TRACE_SKINLISTS=1` | follows command lists that bind skinned programs: recorded (handle, command buffer), called, replayed; dumps the first ones' commands (`P<vs>` binds, `*` skinned, `D` draws, `C<handle>(cmds/draws/programs)` calls, `GONE` for a handle already dropped) | nvn_cmd.cpp |
| `NX_INT_ATTRIBS=0` | turns off the integer vertex input patch (on by default since #26) | nvn_pipeline.cpp |
| `NX_ZERO_DRAWS=1` | every draw inside an occlusion query; every 300 frames lists the `vs fs` shader pairs whose draws never passed a single sample (what the scene draws but we lose) | nvn_debug.cpp |
| `NX_GPU_PROFILE=1` | GPU time per render pass (timestamps at pass starts), top 10 labels every 60 frames: `ms/frame WxH L<level> fs <hash>` | nvn_debug.cpp |
| `NX_SKIP_FS=<hash>,<hash>` | drops draws with those fragment shaders (measure what they cost, or hide a broken one) | nvn_draw.cpp |
| `NX_INPUT_SCRIPT="<s>:<button>:<hold s>;..."` | presses buttons at times after the first pad read (A B X Y L R ZL ZR PLUS MINUS LEFT RIGHT UP DOWN; directions also push the stick) | input_script.cpp |
| `NX_INPUT="<frame>:<button>,..."` | older, per presented frame, 8-frame presses | hle_hid.cpp |
| `NX_TRACE_FS=1` | every file the game opens or looks for; also counts reads of streamed audio (`.bwav`) | hle_fs.cpp |
| `NX_HEADLESS=1` | no visible window, nothing presented; frames still render and dump (unattended runs) | platform_mac.cpp, nvn_vk.cpp |
| `NX_MEM_LIMIT_GB=<n>` | the memory guard ends the process past this footprint (default 8); `memory:` lines every 30 s | memguard_mac.cpp |
| `NX_HEAP_TRACE=1` | Windows: global operator new records call stacks; the 30 s memory line is followed by the default heap by size class and the top sites (resolve `module+RVA` with a linker map) |
| `NX_VK_MEMTRACE=1` | live vkAllocateMemory bytes by memory type and live Vulkan object counts (nvn_vk.cpp) |
| `NX_KEEP_HANDLES=<n>` | live command-list limit of the safety net (default 262144; 8192 for Castlevania) |
| `NX_THREAD_DUMP_AT=<s>` | once, every guest thread's call chain (frame-pointer walk) | kernel.cpp |
| `NX_TRACE_FS_HASH=<hash>` | with `NX_TRACE_DRAWS`: only draws with that fragment shader | nvn_draw.cpp |
| `NX_TRACE_COUNT=<n>` | how many draws `NX_TRACE_DRAWS` logs (default 80) | nvn_draw.cpp |
| `NX_TRACE_GLYPHS=1` | with the draw trace: the first glyph records of text draws, the atlas memory at their UVs, the sampler | nvn_draw.cpp |
| `NX_SWAP_FS=<from>:<to>` | draws with fragment shader `<from>` use `<to>` (already loaded): shows what a draw covers | nvn_draw.cpp |
| `NX_SNAP_DRAWS=<n>,<n>` | mid-frame snapshots: colour target 0 right after those draws â†’ `frames/00000_<draw hex>.ppm` (use `seq -f %.0f`: macOS `seq` prints big numbers in scientific notation) | nvn_debug.cpp |
| `NX_SNAP_FS=<hash>,...[@<draw>]` | snapshots after draws with those fragment shaders (8 at most), from draw `<draw>` on | nvn_draw.cpp |
| `NX_SNAP_FS_BEFORE=<hash>[@<draw>]` | snapshot of colour target 0 *before* such a draw (what a feedback pass like a tonemap reads) | nvn_draw.cpp |
| `NX_TRACE_VS_BLOCKS=1` | with the draw trace: the vertex stage's uniform blocks (camera block rows, c4..c6) | nvn_draw.cpp |
| `NX_TRACE_UPLOADS=1` | uploads of big textures, with how much of their memory is non-zero | nvn_pipeline.cpp |

Always on: every 60 presents `nvn/vk: per frame over 60: submits, replay ms (host), GPU wait ms, present wait ms,
upload MB`.

Clear colors are logged under `NX_TRACE_DRAWS` too (`clear <texture> (WxH) to r g b a`, each pair once).

Reading dumps: `.ppm` opens in Preview. `.raw` of `VK_FORMAT_B10G11R11_UFLOAT_PACK32` (122): bits 0-10 R and 11-21 G
(5-bit exponent, 6-bit mantissa), 22-31 B (5/5); exponent 31 is Inf/NaN. A 20-line numpy script decodes it.

Shaders: `spirv-cross private/wonder/spirv/<hash>.spv --version 450` shows the translated GLSL; the hash is what
`NX_TRACE_DRAWS` prints. `private/wonder/spirv/results.tsv` has each shader's resources.

## Windows (docs/nvn/WINDOWS-PLAN.md)

| Variable | What it does | Code |
|---|---|---|
| `NX_GPU=discrete\|integrated\|<index>\|<name part>` | the Vulkan device to run on; default the first discrete GPU. Every device is logged (`nvn/vk: GPU n: ...`), then the choice | nvn_gpu_pick.cpp |
| `NX_MUTE=1` | no sound device (also implied by `NX_HEADLESS`) | platform_win.cpp, platform_mac.cpp |
| `NX_FULLSCREEN=1` | start fullscreen (F11 / Alt+Enter toggle) | platform_win.cpp |
| `NX_HANDHELD=1` | handheld mode: the game renders for 1280x720 | svc_am.cpp |
| `NX_ASTC_DECODE=1|linear|srgb|<hex>,...` | ASTC decoded on the CPU even where the GPU has it (all, one half, or the listed NVN formats) (compare with the hardware decoder; DEBUG-2 #69) | nvn_vk.cpp, nvn_upload.cpp |
| `NX_NO_PASS_BARRIER=1` | no barrier after render passes, as before DEBUG-2 #71 (bisecting) | nvn_draw.cpp |
| `NX_STAGING_RING=1` | big texture uploads through the upload ring, as before DEBUG-2 #72 (bisecting) | nvn_upload.cpp |
| `NX_PIPELINE_CACHE=0` | no on-disk pipeline cache (DEBUG-2 #73) | nvn_pipeline_cache.cpp |
| `NX_PIPELINED=0..4` | Windows/Android: synchronous by default; 1..4 turns pipelined fences on (macOS default; DEBUG-2 #76) | nvn_frames.cpp |
| `NX_REPLAY_THREAD=0|1` | Dedicated replay: default on for Castlevania (demo and full game), off for the other games of this tree; 0 restores inline replay | nvn_worker.cpp (rebuild: `game::is_castlevania()`, performance-1510.md) |
| `NX_FPS_CAP=<fps>` / `NX_PACE_MS=<ms>` | fixed frame pacing (e.g. 30, 40, 45): presents never closer than that period nor than the game's interval; on Android also the ADPF target. Unset: the game's interval only | nvn_queue.cpp, perf_hint.cpp (mobile-performance-1510.md) |
| `NX_TARGET_FPS=<hz>` | Castlevania (demo and full): run above the Switch's 60/30. The vsync event the Unity player waits on ticks at `<hz>` (30..360), a present interval is 1/`<hz>` and the game's interval 2 becomes 1, the game's `Application.targetFrameRate` requests (30 in every room) are answered -1, the ADPF target follows, and on Android the window asks the panel for `<hz>` (`ANativeWindow_setFrameRate`, Android 11+). `60` = 60 also in gameplay (the Switch game targets 30 there). Unset or 0: off (Switch pacing). Ignored for the other games (they count vsyncs). `NX_FPS_CAP` still caps below it | hle_vi.cpp, nvn_queue.cpp, perf_hint.cpp, platform_android.cpp, games/castlevania*/frame_rate.cpp (fps-unlock-1510.md) |
| `NX_AFFINITY=0..3` | Android: 1 replay thread on the fastest cluster and game main on the middle ones; 2 both off the small cores; 3 game main on the fastest, replay on the middle ones (Castlevania's default); 0 the scheduler (other games' default) | frame_stats.cpp (mobile-performance-1510.md) |
| `NX_RING_DEVICE=1` | experiment: the upload ring (vertex/index/uniform copies) in device-local host-visible memory (resizable BAR, heap >= 1 GiB) instead of system memory; leave off for games with many compute write-backs (performance-1510.md) | nvn_caps.cpp |
| `NX_LOG_MISSING_PROFILER=1` | Castlevania: log the silenced `nnProfilerRecordHeartbeat` / `_ZTH15gDeferredAction` calls again | games/castlevania*/silent_imports.cpp |
| CMake `-DNX_HOST_ARCH=x86-64-v3` | Linux/macOS x86-64: `-march` (+ `-ffp-contract=off`) of the generated code; empty by default (baseline x86-64: every `std::fma`, `floor`, `ceil`, `trunc` is a libm call). Windows already builds with `/arch:AVX2` (= haswell). Rebuilds all generated code (performance-1510.md) | CMakeLists.txt |
| `NX_CMD_REGION_OLD=1` | command memory keyed by the `NVNmemoryPool*` plus offset again, as before DEBUG-2 #90 (lists of one pool dropped by another's: exploded geometry); logs the first 5 such drops | nvn_cmd.cpp |
| `NX_HANDLES_OLD=1` | the command-list safety net counts every list ever recorded again, as before DEBUG-2 #91 (live lists not called for ~2^18 recordings dropped: the world map lavender with black wedges after 3+ minutes in a course) | nvn_cmd.cpp |
| `NX_KEEP_HANDLES=<n>` | the safety net's limit of live command lists (default 262144) | nvn_cmd.cpp |
| `NX_CMD_POOL_DROP=0` | command lists recorded in a memory pool stay when the pool is finalized, as before DEBUG-2 #91 (live lists then grow by thousands per course entry) | nvn_cmd.cpp |
| `NX_SNAPSHOT_MEMORY=0` | a pool slot whose texture struct was re-initialized over other memory (same target and format) samples that new texture again instead of the registered copy, as before DEBUG-2 #92 (course 1-1's background without its haze for single frames) | nvn_sets.cpp |
| `NX_FRAME_SIG=1` or `=<fs prefix>,...[+]` | one `fsig <present>` line per frame: frame time, draws, a hash of their shader order, the per-shader draw count changes, uniform blocks all zero or rewritten before the present; with prefixes, the first draw of those fragment shaders: its textures (image, size, format, last render serial) and fragment blocks; `+` also how each rendered texture's pool slot resolved (DEBUG-2 #92). Slow | nvn_draw_trace.cpp, nvn_sets.cpp |
| `NX_CMD_DROPS=1` | remembers what dropped each command list (the list recorded over it, its pool, the safety net) and tells it on each `called handle ... is unknown` line; `nvn: handles: live, queued, dropped by ...` is logged every 4096 lists either way | nvn_cmd.cpp |
| `NX_CHECK_VERTS=1` | logs draws that fetch vertices or instances past their bound vertex buffer range (vs/fs, indices, bound size; DEBUG-2 #90) | nvn_written.cpp |
| `NX_TIMER=0` | Windows: sleeps with std::this_thread::sleep_for (15.6 ms tick), as before DEBUG-2 #93 | platform_win.cpp |
| `NX_UPLOAD_RING_MB=<n>` | the upload ring's size in MB (default 128; macOS 256) | nvn_vk.cpp |
| `NX_SC_SRGB=1|0` | force the swapchain to the sRGB variant (default on for Castlevania only) or off | nvn_vk.cpp |

## Frame snapshot (nvn_snapshot.inl; docs/nvn/castlevania-studies/snapshot-0610.md)

Off by default (a draw costs one bool test). One capture = one presented frame, in `<NX_CAPTURE_DIR or data root/captures>/snap_NN/`.

| Variable | What it does |
|---|---|
| numpad `*` or F9 | captures the frame after the next present (once per press; the game window must be in front). `NX_SNAPSHOT_HOTKEY=0` turns it off |
| `NX_SNAPSHOT_AT=<n>[,<m>]` | captures the frame after replay present number n (counted from 1 in the replay thread, so it matches the log's `present #N` powers of two) |
| `NX_CASTLEVANIA_BUFFER_COPY=0` | Castlevania only: turns off the `CopyBufferToBuffer` implementation (source read at record time, written in order at replay); with it off the 2D dynamic geometry stays stale (copybuffer-0610.md) | nvn_trace.cpp |
| `NX_SNAPSHOT_AFTER_INPUT=<s>[,<s>]` | captures s seconds after the first button (`hid: first buttons`); times that pass during a capture (it takes seconds) are dropped |
| `NX_CAPTURE_DIR=<dir>` | parent folder of the `snap_NN` folders (default `<data root>/captures`) |
| `NX_SNAPSHOT_STEPS=<n>` | also `step_NNN.png`: the colour target after each draw (n at most, default 64; targets of 640 px or more; ends the render pass after each draw) |
| `NX_NOFLIP_FS=<fs hash prefixes>` | experiment: draws whose fragment shader hash starts with one of these 6-hex prefixes keep Vulkan's own Y mapping instead of NVN's (the negative-height viewport). Castlevania: it turns the menu card and its text upside down, so the default flip is right for them | nvn_draw.cpp |
| `NX_SNAPSHOT_SKIP=<fs hash prefix>[,..]` | leaves out the draws of those fragment shaders in the captured frame (the DMC `skip_NN` idea) |
| `NX_SNAPSHOT_STEP_FROM=<draw>` | with `NX_SNAPSHOT_STEPS`: the first draw that gets a `step_NNN.png` (each step costs several MB of memory: raise `NX_MEM_LIMIT_GB`) |
| `NX_SNAPSHOT_LIGHT=1` | no texture readbacks (frame, `snap.txt` and `summary.txt` only) |

Files: `snap.txt` (every draw, clear and copy in order: programs, targets, state, vertex/index data, textures resolved or EMPTY with the reason, uniform blocks, RESULT), `summary.txt` (counts and SUSPECTS), `snap.png`, `tex/*.png` (each distinct texture, <= 512 px; `_a.png` = alpha), `shaders/*.spv`. `python tools/snap_report.py <dir> [--dis]` makes `index.html`.

## Castlevania picture quality (nvn_fsr.inl, nvn_fxaa.inl; castlevania id only, all off by default)
| Switch | Effect |
|---|---|
| `NX_FSR=1` (config `fsr`) | FSR 1: EASU replaces the bilinear scene blit to the window texture when the window is larger than the scene; RCAS in the present pass (Android, or headless NX_PRESENT_TEST) |
| `NX_FSR_SCENE=0` | with NX_FSR: keep the game's blit, RCAS only |
| `NX_FSR_SHARPNESS=<0..2\|off>` | RCAS stops of reduction, default 0.25 |
| `NX_FXAA=1` (config `fxaa`) | FXAA 3.11 (preset 39) on the scene before the upscale; the UI is not smoothed |
| `NX_FXAA_SUBPIX=<f>` / `NX_FXAA_EDGE` / `NX_FXAA_EDGE_MIN` | FXAA parameters, defaults 0.75 / 0.166 / 0.0833 |
| `NX_FSR_TIME=1` | logs GPU ms of the scene stage (FXAA, EASU) and the present stage every 600 frames |

## Castlevania widescreen (games/castlevania{,-full}/display_size.cpp; studies/widescreen-1510.md)
| Switch | Effect |
|---|---|
| `NX_DISPLAY_RES=<w>x<h>` (config `display_res`) | the game's display size: the 1920x1080 size table, window textures, backbuffer RenderSurface and screen size getters answer `<w>x<h>` (other 16:9 sizes scaled by the same factors). Hor+ |
| `NX_DISPLAY_RES=auto` | 1080 high, as wide as the screen (Android) or the window (PC: `NX_RESOLUTION`), clamped to 16:9..32:9. **Default on Android** |
| `NX_DISPLAY_RES=off` | 16:9 as on the Switch. **Default on PC** (until verified there) |

## NVN state decode memo (nvn_state.cpp; studies/render-thread-1910.md)
| Switch | Effect |
|---|---|
| `NX_STATE_MEMO=0` | decode every state object through the driver's getters, as before (default: memoized by content, sizes calibrated at run time) |
| `NX_STATE_MEMO_CHECK=1` | decode again on every memo hit and log `STATE MEMO MISMATCH` if the results differ (any value, even 0, turns it on) |
| `NX_STATE_TIME=1` | log `nvn state binds: X ms/frame in N calls/frame` every 60 presents |
| `NX_GPU_PROFILE=4` | like `=1` plus a timestamp at every change of fragment shader inside a pass (`draw WxH fs <hash>`): splits the scene pass by shader |
| `NX_HLE_LIBC=0` | run memcpy/memmove/memset/memcmp as recompiled guest code instead of the host HLE (default: host) |
| `NX_PIPELINE_WARM_MS=<ms>` | per-present budget for building pipelines from `pipelines.manifest` ahead of their draws (default 3; 0 = off) |
| `NX_VULKAN_API=1.1\|1.2\|1.3` | cap the Vulkan version asked for (default: the loader's, up to 1.3); below 1.3 the game uses render pass objects instead of dynamic rendering |

## Compatibility and the integrated GPU (studies/compat-igpu-1910.md)
| Switch | Effect |
|---|---|
| `NX_QUALITY=quality\|balanced\|performance\|turbo` (config `quality`) | presets that fill `NX_RENDER_HEIGHT` and `NX_SCENE_SCALE` when unset: balanced 720 / 0.7 (integrated GPU 69 fps), performance 720 / 0.5 (103 fps), turbo 720 / 0.4 (120 fps); `quality` / unset: the game's own |
| `NX_URP_TIER=game\|auto\|medium\|low` (config `urp_tier`) | URP asset settings per GPU class (soft shadows, cascades, shadow map, HDR, LUT); default `auto` (medium on Intel, Xclipse, Mali, Adreno 6xx) |
| `NX_URP_PROBE=1` | log the fields of every URP asset the game uses |
| `NX_URP_LIGHTS=<n>` (config `urp_lights`) | experiment: at most n additional lights per object (0: off); no effect on speed measured |
| `NX_STRIP_INTERLOCK=0\|1` | `0`: keep the interlock capability declaration the shaders carry; `1`: strip it from every module (default: strip it where unused, and everywhere on a device without the feature) |
| `NX_NO_PASS_BARRIER=1`, `NX_PASS_BARRIER_NARROW=1`, `NX_UBWC_FLAGS=1`, `NX_CLEARS_TRANSFER=1` | measured on the integrated GPU: no gain (see the study) |
| `NX_GPU_VENDOR`, `NX_GPU_NAME` | not switches: exported by the runtime when the Vulkan device is chosen (hex vendor id, device name) |
| `VK_INSTANCE_LAYERS=VK_LAYER_KHRONOS_validation` | Vulkan validation layer (with `VK_LAYER_PATH` / `LD_LIBRARY_PATH` to its directory); it writes to stdout |
| `NX_ASYNC_PIPELINES=0` | build graphics pipelines on the replay thread (default: background threads, a draw whose pipeline is not ready is skipped and asked again) |
| `NX_THROW_TRACE=<n>` | log the guest frames (frame pointer chain) of the first n managed exceptions; works with the guest unwinder (the default) |
| `NX_PIPELINE_QUARANTINE=0` | no crash journal / `pipelines.bad`: a pipeline that crashed the driver's compiler is tried again (default: after a crash it is skipped for good; delete `pipelines.bad` in the data folder to retry) |
| `NX_TEST_CRASH_PIPELINE=<n>` | test only: the process dies inside the n-th pipeline compile of the run |

| `NX_CAMERA_169=0` | the camera's framing at the screen's own aspect (default: on a screen wider than 16:9 the framing runs at 16:9, the picture stays wide; `ultrawide-camera-0412.md`) |
| `NX_DEBUG_TP=1` | `player_pos` / `debug_tp` in the data folder, and Y on the in-game map makes the cursor the save's spawn point (`ultrawide-camera-0412.md`) |
| `NX_PROBE_SEQ=0` | no scripted-sequence / timeline lines in the log (default: logged) |
| `NX_PROBE_CAMERA=1`, `NX_PROBE_DEBUG=1`, `NX_PROBE_ACH=1` | log the camera confiner, the developer tools' presence, the achievement system |
| `NX_TRACE_FILE=<file>` | log the first calls of the listed methods (`<hex offset> <name>` per line, up to 256) |
