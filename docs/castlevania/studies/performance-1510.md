# Castlevania on Linux: where the frame goes, 2026-10-15

Scope: the user's session of 15/10 (`private/castlevania/play.log`, NVIDIA RTX 3050 6 GB laptop, i5-12450HX
4P+4E / 12 threads, 14 GB), demo build with the rebuilt runtime. Picture correct, gameplay at 14-23 fps. Static
study: no game run; the evidence is the log, the code and the disassembly. During the whole session a full `main`
regeneration + `ninja -j8` and the full game's recompile were running on the same machine.

## 1. The evidence

Timing windows (`nvn/vk: per frame over 60`; all on the thread that submits, i.e. Unity's main thread, see 2):

| Section | fps | replay | fence wait | present | upload/frame |
|---|---:|---:|---:|---:|---:|
| title, menus (frames 300-1200) | 55-60 | 0.3-0.5 ms | 2.9-3.4 ms | 1.1-1.3 ms | 0.03-0.16 MB |
| loading windows (1560-1750) | 7-12 | 0.5-1.2 ms (98 ms in one) | 3.8-9.8 ms | 1.5-2.6 ms | 0.4-3.6 MB |
| gameplay, last five windows | 14.1-22.9 | 4.5-10.4 ms | 11.2-12.7 ms | 1.6-2.2 ms | 4.4-7.4 MB |

Last window (14.7 fps = 68 ms per frame): replay 10.37 + encode 0.07 + fence wait 12.74 + other 0.31 + present 1.65
= **25.1 ms inside nvnQueueSubmitCommands / nvnQueuePresentTexture**, on the game's main thread. The other ~43 ms are
the game itself (Unity's player loop, IL2CPP scripts, Burst jobs, its NVN recording through our HLE) plus preemption.

Other lines:

- `threads: replay+present` (the thread that replays; here the guest main thread): on a CPU 41% (frames 0-600),
  57% (600-1200), 68% (1200-1800) of the wall clock; **involuntary switches 4,867 / 26,818 / 26,544 per 600 frames**
  (8, 45, 44 per frame); voluntary 4,278 / 7,033 / 21,934. The game main thread was preempted ~45 times a frame
  once the builds were running: that is CPU contention, not something the game does.
- Stall sampler: 26 stalls with thread 50 (Unity's main thread) at `main+d4f204` = 15.1 s in all, the largest
  4.1, 4.2, 2.4 s. `main+d4f200` is `blr x8` through the NVN proc table with x0 = queue, x1 = count, x2 = handles:
  **nvnQueueSubmitCommands**. The stalls are submits replayed inline: pipeline creation (`created over 60 frames:
  84 pipelines (1225.1 ms), 10 ASTC textures decoded (237.6 ms)`; `9 pipelines (301 ms), 3 ASTC (302 ms)`), new
  textures and uploads. The session started with `pipeline cache ... pipelines_10de_25ac.bin (0 bytes loaded)`:
  first run on the NVIDIA device with this build, every pipeline compiled cold. The file is now 3.0 MB.
- `nvn: game waits on the replay`: 1,800 nvnSyncWait per 600 presents (3 a frame), 0 blocked: with inline replay
  nothing is ever pending, the cost was paid inside the submit.
- Draw stats per 300 frames at the end: 211,992 draws replayed (~700 a frame, against ~240 in the previous window),
  153,676 descriptor sets made (~510 a frame), uploads copied 1,575 MB (5.2 MB a frame) and reused 7,279 MB
  (24 MB a frame bound from copies made earlier in the submit). Replay cost ~14 us per draw under contention.
- Render passes are not the problem: 7,478 ended by new targets per 300 frames (~25 a frame), 116 by uploads.
- Pacing: present interval 2 -> 1 at frame 0, `0 of the last 600 presents at interval >= 2`, present mode
  IMMEDIATE (NVIDIA on X11 offers 3 modes), `pace_present` sleeps only when a frame is faster than 16.7 ms.
  Present intervals at 60 fps: 540 of 600 in 14-19 ms. No governor for this game (it is Wonder's).
- Log: 2,131 `missing import called: nnProfilerRecordHeartbeat` (one per frame) and 380 `_ZTH15gDeferredAction`.
  Each line ran `describe(lr)` (a linear scan over every symbol of main), `vsnprintf`, stderr and an `fflush`.
- Memory 1.82 -> 2.72 GB (GC off, `GC_DONT_GC=1`); 92k minor page faults per 600 frames on the main thread (150 a
  frame: well under 1 ms). Not a speed cause.
- Loading: 47 `fs: slow read` lines, 64-byte bundle header reads of 30-38 ms each, 2.1 s in all. Uniform ~33 ms on
  tiny reads, only while the compiles were writing objects: disk contention, to re-check without builds.

## 2. Why: the structural causes

### 2.1 Everything is serial on Unity's main thread (the big one)

`nvn_worker.cpp` `enabled()` is off unless `NX_REPLAY_THREAD=1` (the base, from Odyssey's tree, turned it off for
Wonder, DEBUG.md #40). Castlevania's Unity player submits and presents from its main thread (the stalls show it
inside nvnQueueSubmitCommands), so every frame is: game logic -> record -> **replay -> wait for the GPU -> blit and
present**, one after the other. `nvn_frames.cpp` `pipelined()` is off on Linux too (`NX_PIPELINED` unset), so
`gpu_submit` ends in `end_and_wait`: the 11-13 ms "fence wait" is the GPU's time for the frame, spent with the game
blocked. The original port measured exactly this on Windows: inline 29.25 fps, dedicated replay 54.85-55.90 fps
in the boat scene (performance-0610.md, commit 0744780, lost with the branch; REBUILD.md checklist item 4).

### 2.2 The generated code is compiled for baseline x86-64 on Linux

`CMakeLists.txt`: game_main/game_sdk get `-O2 -fvisibility=hidden` on Linux, no `-march`. The Windows build uses
`/arch:AVX2`, which clang-cl maps to `-target-cpu haswell` (checked: `clang++ --driver-mode=cl /arch:AVX2 -###`).
The recompiler emits `std::fma` for every fmadd/fmsub/fmla/fmls (`recomp/emit_fp.py`, `emit_neon.py`): **28,447 call
sites in main**, plus 6,930 `std::trunc`, 1,217 `std::floor`, 846 `std::ceil`. On baseline x86-64 (no FMA, no
SSE4.1) each is a call through the PLT into libm (checked: `std::fma` compiles to `jmp fmaf@PLT`; the binary imports
`fma`, `fmaf`, `trunc(f)`, `floor(f)`, `ceil(f)`, `nearbyint(f)`, `round(f)`); with x86-64-v3 it is one
`vfmadd213ss` / `roundss`, and the lanes of a vector fmla can be vectorized. Unity's transforms, animation, physics
and Burst jobs are fmla-heavy. So the Linux build runs slower guest code than the Windows build that measured 56 fps.
The runtime itself is `-O3` (Release): fine.

### 2.3 The GPU frame is long for 1280x720 (hypotheses, to measure)

11-13 ms of fence wait for ~700 draws at 1280x720 on an RTX 3050 is a lot. In the synchronous pattern the GPU idles
while the CPU replays and the driver keeps it in a low P-state (idle reading now: P5, 990 of 2100 MHz, PCIe gen 2
x8), and every vertex, index and uniform the GPU reads comes from the upload ring, which `upload_memory_type`
places in the first HOST_VISIBLE|HOST_COHERENT type: type 3, **system memory** (heap 1), read across PCIe. This
device has type 5 = DEVICE_LOCAL|HOST_VISIBLE|HOST_COHERENT in heap 0 (resizable BAR). Not proven which one
dominates; `NX_GPU_PROFILE=1` (per-pass GPU timestamps; the submit is already waited for, so it costs nothing extra
here) and `nvidia-smi` clocks during play will tell.

### 2.4 Hitches: cold pipeline cache and CPU ASTC

The 2-4 s stalls are new pipelines (14.6 ms each when cold) and ASTC textures decoded on the CPU (the RTX has no
ASTC), all inside the replay of a submit. The pipeline cache now exists (3 MB) and the NVIDIA driver keeps its own
disk cache: the second session should show a fraction of it. ASTC decodes stay (24-100 ms per texture).

### 2.5 What is contention, not structure

- Involuntary switches went from 8 to 45 per frame when the builds started; the game main thread is on a CPU only
  57-68% of the time while it has work every frame. With `ninja -j8` + one or two recompiler processes on 12 logical
  CPUs (8 P-core threads 0-7 at 4.4 GHz, 4 E-cores 8-11 at 3.1 GHz), the game's threads share P-cores with clang or
  land on E-cores. Rough share: of the 68 ms, structural ~45 ms (25 ms serial NVN + ~20-25 ms game), the rest
  preemption and slower cores. The title ran at 60 fps with 41% CPU before the builds' heaviest phase.
- The slow 64-byte reads (33 ms each) are the disk, during object-file writes.
- Not contention: the serial replay (2.1), the baseline codegen (2.2), the GPU time (2.3, a GPU wait does not get
  slower because the CPU is busy), the cold pipeline cache (2.4).

## 3. Changes made (working tree, not committed; compile-checked with `clang++ -fsyntax-only`)

| Change | File | Gate | Expected gain |
|---|---|---|---|
| Replay thread on by default for Castlevania (REBUILD.md item 4); logs `nvn: replay thread on (Castlevania default ...)` | `runtime/src/nvn/nvn_worker.cpp` | `game::is_castlevania()` (demo and full); `NX_REPLAY_THREAD=1/0` forces on/off for any game; other games unchanged | the 25 ms of replay + GPU wait + present leave the main thread: last window 68 -> ~43 ms (~23 fps) under the same contention; ~30-40 fps without the builds; the original went 29 -> 56 fps |
| Silent no-ops for `nnProfilerRecordHeartbeat` and `_ZTH15gDeferredAction` (same answer, 0; no log line, no symbol scan, no fflush) (REBUILD.md item 3, playbook #15) | `games/castlevania/silent_imports.cpp`, copy in `games/castlevania-full/` | per game (HLE registered by those games only); `NX_LOG_MISSING_PROFILER=1` logs them again | tens of us a frame; a log that shows problems again |
| Castlevania: `threads: game main` line (CPU %, faults, switches of Unity's main thread, which was never measured: the role-1 tick is Wonder's probe) and `nvn: present queue full (game main waited for the replay thread) in N of 600 presents, X ms per present` | `runtime/src/nvn/nvn_queue.cpp` `QueuePresentTexture` | `game::is_castlevania()` | measurement: tells next time whether the game or the replay thread is the bottleneck |
| `NX_RING_DEVICE=1`: the upload ring in a DEVICE_LOCAL+HOST_VISIBLE type of a heap >= 1 GiB (resizable BAR) | `runtime/src/nvn/nvn_caps.cpp` `upload_memory_type` | opt-in env, any game; off = unchanged | hypothesis 2.3: GPU reads of vertex/uniform data from VRAM instead of PCIe; measure the fence wait |
| A compute-written range: the guest bytes are copied once into `before` and the ring copy is made from it (was: ring from guest, then `before` read back from the ring) | `runtime/src/nvn/nvn_written.cpp` | none (identical bytes) | no uncached ring reads with `NX_RING_DEVICE`; `before` matches the ring even if the game writes the range meanwhile |
| CMake cache variable `NX_HOST_ARCH` (empty default: flags unchanged, no rebuild) -> `-march=<value> -ffp-contract=off` for game_main/game_sdk on Linux/macOS | `CMakeLists.txt` | opt-in at configure time | see 4, item 2 |
| SWITCHES.md rows (`NX_RING_DEVICE`, `NX_LOG_MISSING_PROFILER`, `NX_HOST_ARCH`, `NX_REPLAY_THREAD` default), REBUILD.md items 3 and 4 marked done | docs | - | - |

`nvn_worker.cpp` and `nvn_queue.cpp` use `game::is_castlevania()`, added to `runtime/include/nx/game.h` by the other
agent's uncommitted change: commit them together. The rebuild needs only the runtime and the game folder
(`ninja -C private/castlevania/build castlevania`): no regeneration. The new `.cpp` in the game folders is picked up
by the `CONFIGURE_DEPENDS` glob (CMake re-runs by itself).

Risk of the replay-thread default: the replay now runs up to two presents behind the game, like a GPU. The game's
waits are honoured (nvnSyncWait, nvnQueueFinish, pool invalidate/finalize wait for the replay), Castlevania's
`CopyBufferToBuffer` and `CopyBufferToTexture` read their sources at record time, and `UpdateUniformBuffer` writes
guest memory in command order on the replay thread, as the GPU does. The original port ran this way (boat, water,
UI, dialogue verified, performance-0610.md). Check the UI text, the water and the loading screen in the first run;
`NX_REPLAY_THREAD=0` restores the previous behaviour.

## 4. Prioritized fix list

| # | Fix | Status | Expected gain | Cost / risk |
|---|---|---|---|---|
| 1 | Dedicated replay thread (2.1) | done, runtime rebuild | biggest: -25 ms per heavy frame on the main thread (~1.5-2x fps) | low; `NX_REPLAY_THREAD=0` |
| 2 | Generated code with `-DNX_HOST_ARCH=x86-64-v3` (or `haswell`, what Windows uses) (2.2) | option added, **needs a full rebuild of game_main/game_sdk** (all 1,704 + 134 files, about as long as the build now running; schedule it when nothing else runs) | estimate 5-15% of the game's CPU time (fma/floor/trunc become instructions; BMI2/LZCNT for shifts and clz); parity with the Windows build | the binary then needs Haswell or later (this machine has avx2/fma/bmi2); `-ffp-contract=off` keeps fmul+fadd unfused, `std::fma` stays exactly rounded |
| 3 | Do not compile while playing, or compile out of the game's way: `nice -n 19 ionice -c3 taskset -c 8-11 ninja ...` (E-cores only, lowest priority) | operational | in this session's state probably 1.3-1.6x (45 -> ~8 preemptions a frame, P-cores for the game) | none |
| 4 | Second session with the saved pipeline cache (2.4) | automatic | the 1-4 s stalls at area loads mostly gone (pipelines); ASTC decodes remain | none |
| 5 | Measure the GPU (2.3): `NX_GPU_PROFILE=1` for one short run, `nvidia-smi --query-gpu=pstate,clocks.gr,utilization.gpu --format=csv -l 1` while playing; then `NX_RING_DEVICE=1` against off | to run | if the ring is the cause, several ms of the 12; with the replay thread the GPU time bounds the replay thread (replay + fence + present = 25 ms now: a ~40 fps ceiling) | none (opt-in) |
| 6 | `NX_PIPELINED=2` with the replay thread: GPU of frame N overlaps the replay of N+1 (the replay thread's bound becomes max(replay, GPU) instead of the sum) | to test; not default (Wonder's exploded meshes, DEBUG-2 #76; the original Castlevania gained only 0.85 fps in a light scene) | in heavy gameplay up to the 12 ms of fence wait on the replay thread | medium: verify geometry/UI |
| 7 | Replay cost per draw (~14 us, 700 draws, ~510 descriptor sets made a frame): profile with `perf record -g -t <replay tid>` (needs `sudo sysctl kernel.perf_event_paranoid=1`), then push descriptors (VK_KHR_push_descriptor is present) or a larger per-submit set cache | future | a few ms on the replay thread | medium |
| 8 | ASTC: decode cache on disk or decode on a worker thread when a texture is first created | future | removes 24-100 ms hitches per new ASTC texture | medium |
| 9 | Linux `NX_AFFINITY` (frame_stats.cpp has it for Android only): main and replay threads on the P-cores (0-7) | future, opt-in | helps only under contention, and #3 is simpler | low |

Not causes (checked): `sched_yield` (Castlevania's samples show condition-variable waits, no yield loops; the
yield nap is Hades-only), the memory guard (`/proc/self/statm` every 250 ms, microseconds), the stall sampler (only
active after 60 ms without a frame), the governor (Wonder's), present interval (1 from frame 0), render passes
(~25 a frame), texture re-uploads (`0 dirty`, a handful of WriteTexels), LTO (not needed: `-fvisibility=hidden`
already makes the calls between recompiled functions direct; LTO of 1,700 files would cost far more build time
than it could save).

## 5. What to measure in the next run

1. `nvn: replay thread on (Castlevania default ...)` at start; the `threads: game main` and `threads: replay+present`
   lines now come from two different threads (CPU %, switches).
2. `nvn: present queue full ... in N of 600 presents, X ms per present`: high N means the replay thread (replay +
   GPU + present) is the bottleneck -> items 5 and 6; low N means the game's own CPU -> items 2 and 3.
3. `nvn: game waits on the replay`: now some nvnSyncWait may block (`blocked` > 0); a large blocked time means
   Unity waits for the current frame's GPU work and the overlap is smaller than expected.
4. `per frame over 60` in the same gameplay spot as this session (fps, replay, fence wait, upload) with no builds
   running, then with `NX_RING_DEVICE=1`, then (after the rebuild) with `NX_HOST_ARCH=x86-64-v3`.
5. `pipeline cache ... (N bytes loaded)` > 0 and `created over 60 frames` near zero in areas already visited.
6. Visual checks for the replay thread: title text, loading screen, Settings, water, dialogue boxes, bats.
