# Android optimization plan (Switch port)

> Last Updated: 2026-11-03  
> Maintained by: BelmanteGu

Goal: a steady 60 fps on the Galaxy S23 FE (Exynos 2200, Xclipse 920) in the heavy scenes, no hitch over 50 ms after the first run, and
sustained for 10 minutes without throttling. Every step is **measure, change one thing, measure again**: the rule of
[render-thread-1910.md](studies/render-thread-1910.md), which refuted five ideas by measuring (affinity, inlining, a `floorf` override, `spirv-opt`, a
wrong symbol attribution) and kept the ones the profile pointed at.

## What is already known (and what is not)

| Fact | Source | Caveat |
|---|---|---|
| Game code, Unity, IL2CPP, Burst and FMOD run as native arm64 (recompiled from the Switch's AArch64); only the Horizon services and NVN -> Vulkan are ours | README, RUNTIME.md | - |
| S23 (Adreno 740): median 62 fps, heavy half 51.6, GPU idle (0.05 ms wait), presenting thread at 84-91% CPU | render-thread-1910 section 1 | **A different phone from the S23 FE**, and measured before the fixes below |
| In that thread: `real_proc` 20.8%, a futex `syscall` 12.4% (97% of it from `real_proc`), malloc/free ~4%, `nanosleep` 7% (pacing), a NEON skinning kernel 6.7% | simpleperf, 15/10 | Percentages of one thread of one scene |
| Shipped since: state memo (0 mismatches), libc HLE (+2% fps), blob arena, pipelines built ahead (first run 561 pipelines in 1.4 s, worst window 92 ms) | render-thread-1910 sections 3, 7, 8 | **Phone effect of the memo was never measured** |
| The S23 FE's GPU (Xclipse) has no BC texture support; the game's art is BC3, so textures are decoded on the host | compat-igpu-1910 section 13 | Cost of that decode on this phone: not measured |

So the first job is to find out where the S23 FE really stands, not to guess from another phone.

## Phase 0: baseline on the S23 FE (no code change)

- Install the current APK, play the heavy scene (the sewer) for 5 minutes with `NX_FRAME_PCTL` on, then `touch <data root>/profile` for 30 s.
- Collect: `nx.log` (median and heavy-half fps per 60-frame block, p50/p90/p99/max), `profile.txt` through `tools/android_profile_report.py`, the temperature
  at start and at 10 minutes, and the first-run hitch list (worst windows).
- Output: one table in `docs/castlevania/studies/s23fe-baseline-<date>.md`. **Exit:** numbers for fps, p99, thread CPU shares and thermal drift.

## Phase 1: check what is already shipped

Compare the new profile with the 15/10 one: `real_proc`, `syscall` and `malloc` shares of the presenting thread. If the memo worked, `real_proc` falls from
~21% toward ~7% and the futex line almost disappears. If not, find why before building anything new. **Exit:** the three shares, before and after.

## Phase 2: the presenting thread (the long pole)

Ordered by what the data supports. Each item has a switch so it can be turned off and compared.

| # | Change | Why | Expected | Verify |
|---|---|---|---|---|
| 2.1 | Per-thread command recording without the global mutex: what is left in `record()` is a mutex, one heap blob and a 128-byte copy per command | ~2,000 state binds a frame; the mutex wakes through a futex on bionic | takes the remaining futex share off the thread | profile `syscall` self time, fps median |
| 2.2 | Frame pacing from the display (Choreographer / `AChoreographer_postFrameCallback`) instead of `nanosleep` | `nanosleep` is 7% of the thread and a sleep can overshoot a vsync | fewer late frames at a cap of 40/45/60 | p99 and the share of frames above 25 ms |
| 2.3 | Skip redundant Vulkan work: same pipeline bound again, same descriptor set, same dynamic state | the game rebinds state per draw; many are repeats | less CPU per draw | `NX_STATE_TIME`-style counter of skipped calls and the thread's CPU |
| 2.4 | **Merge draws into instanced draws only if the data shows repeats**: count, in a RenderDoc frame of the heavy scene, how many consecutive draws differ only in per-object data | Unity already batches (SRP Batcher, GPU instancing) before the NVN calls, so there may be little left to merge | unknown: decide after the count | the count first, then fps |
| 2.5 | Look at the skinning kernel (6.7%): it is game code in NEON, so only compiler flags and alignment can change | cheap check | small | profile share |

Do not repeat what was refuted: core affinity changes, tiny-function inlining, `spirv-opt` on the shaders (GPU gain ~2%).

## Phase 3: the S23 FE's GPU (Xclipse)

| # | Change | Why | Verify |
|---|---|---|---|
| 3.1 | Transcode BC3/BC4/BC1 textures to ASTC (4x4 first, 6x6 as an option) at load, cached on disk, instead of decoding to RGBA8 | Xclipse has no BC; RGBA8 is 4x the memory and bandwidth of BC3 and ASTC 4x4 keeps the BC3 size | memory peak, load time, GPU time per frame, image diff on a few scenes |
| 3.2 | Half precision in the translated shaders: none of the 5,402 keeps `RelaxedPrecision` or `Float16` | mobile GPUs run fp16 faster; needs a pass that marks safe values | per-shader GPU time (`NX_GPU_PROFILE`), image diff |
| 3.3 | FSR 1 and FXAA: leave off by default on this phone unless the GPU wait shows room (FSR cost ~8 ms on the PC iGPU, "ran slower on the S23 at 720p") | cost, not gain, at 720p | GPU wait with and without |
| 3.4 | Resolution and scene scale presets tied to the measured headroom | the options exist; the defaults were measured on another phone | fps and p99 per preset |

## Phase 4: stutter and first run

- Ship `pipelines.manifest` with the APK data so pipelines are built ahead on the first run (561 pipelines, worst window 92 ms without it).
- Check the pipeline cache and manifest for the Xclipse driver (the cache is per device and driver).
- **Exit:** first-run worst window under 50 ms in the sewer route.

## Phase 5: sustained performance

- 10-minute run at the target fps: record temperature, clocks if readable, and fps over time. If it throttles, lower the cap (40/45) or the scene scale and test the
  ADPF hint in `perf_hint.cpp` (`NX_GPU_TURBO` is off by default and heats the phone).
- **Exit:** fps in the last 2 minutes within 10% of the first 2.

## Success criteria (S23 FE)

| Metric | Target |
|---|---|
| Median fps, heavy scene | 60 |
| p99 frame time | under 25 ms |
| Worst window after the first run | under 50 ms |
| Last 2 minutes of a 10-minute run | within 10% of the first 2 |
| Memory peak | under the guard (60% of RAM) with margin |

## How to work

- One change per commit, each behind a switch, each with before and after numbers in a study file (the repository's rule).
- Check behavior first (`NX_STATE_MEMO_CHECK`-style equality switches, image diffs), then speed.
- The PC cannot rank phone changes (it hits its 60 Hz ceiling with the GPU at 4.4 of 16.7 ms), so every decision comes from the phone's own profile.
