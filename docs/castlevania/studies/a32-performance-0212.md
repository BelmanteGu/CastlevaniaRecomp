# The full game on a Galaxy A32 (2026-12-01/02)

Galaxy A32 (SM-A325M): Helio G80 (6x Cortex-A55 1.8 GHz + 2x Cortex-A75 2.0 GHz, ARMv8.2 + RCpc), Mali-G52 MC2
(Vulkan 1.1), 3.6 GB RAM, Android 13. The user's dump: base + update v131072 (games/castlevania-full/build.h). APK
built by `tools/build_castlevania_apk.sh`, data imported on the phone from the NSPs (about 3 minutes).

Measured with `private/a32/run.sh` (not in the repository: config lines at the top of the phone's config.txt, the game
started from the launcher, A pressed into the boat scene, then the runtime's `per frame over 60` lines and `dumpsys
meminfo`). The first in-game scene (the boat, with dialogue) unless said otherwise. fps vary +-2 between runs.

## Resolution: the phone defaults are the S23's

| config | menu | boat |
|---|---|---|
| defaults (`render_height=1080`, widescreen: 2400x1080) | 17 fps (present 52 ms: GPU) | 8.6 fps (present 87 ms) |
| `render_height=720` (1600x720) | 31 fps | - |
| `render_height=540` + `urp_tier=low` | - | 11-16 fps (present 4-23 ms: the GPU is no longer the limit) |

## Memory: the limit on 3.6 GB

The game's process is about 3.0 GB PSS, 2.2 GB of it in zram swap: the game's main thread takes ~5,000 major page faults
per 600 frames. On the PC at the same scene: guest memory ~1.75 GB (the game's own heap), host malloc ~574 MB.

| config (with render_height=540, urp_tier=low) | fps | PSS | swap | major faults / 600 |
|---|---|---|---|---|
| base | 10-11 | 3.00 GB | 2.28 GB | 5,271 |
| `NX_KEEP_HANDLES=1024` (command lists kept: 8192 by default) | 14-15.6 | 2.79 GB | 1.98 GB | 3,186 |
| 512 / 256 | 11 | 2.75 GB | 2.08 GB | 4-5,000 (worse: lists recorded again) |
| 1024 + `NX_GC=1` (Boehm GC on) | 15 | 2.42 GB | 1.65 GB | 4,385 |
| 1024 + `NX_PREFAULT=0` | 14 | 2.79 GB | 1.94 GB | 2,234 |
| 1024 + `NX_RING_CACHED=1` | 14 | 2.78 GB | 1.95 GB | 3,348 (no gain) |

## Threads

A profile on the phone (`echo 30 > <data>/profile`, read with script.json names): the main thread (43% of the samples)
is flat; two Unity job workers spend 11-19% of their samples in one polling loop (main+0x8a9228, a call to
main+0xd1f2f0 then a job-steal attempt). Of the game's ~94 threads, 28 had last run on the two A75s, which the game's
main thread and the replay thread need: the runtime only placed those two (NX_AFFINITY=3 gave both the same two cores on a
two-cluster phone). Now (frame_stats.cpp): every other guest thread starts on the little cores on a two-cluster phone
(`place_other_thread`, NX_OTHERS_LITTLE), and the two roles get one A75 each.

## Scene scale on v131072

`NX_SCENE_SCALE` crashed on v131072: the class slots came from script.json one indirection short (the metadata cell
instead of the pointer to it that the game's code loads), so RenderScaleManager's statics were read from another class
(-nan) and written there. Fixed in build.cpp (slots 0x6B4A4C0 / 0x6B453E0, from RenderScaleManager.Init and
SetRenderScale's own adrp + ldr). On the PC now: 3 URP assets set, the game's own 0.7 replaced, FSR filter applied.

## Open

- First-launch language screen: Continue never accepted on the phone (a copy of the PC's PLAYERPREFS skips it).
- Shaders not in the pack yet (the PC rounds only reached the boat dialogue): black screen on taking a hit, the tarot
  card of the HUD white, the door transition not white (user, 2026-12-02). Next: NX_DUMP_SHADER_MISSES=1 on the phone.
- Replay ~15-28 ms per frame in the boat scene (the PC: under 1 ms); the studies' list (dedup of uniform blocks,
  smaller padding, persistent vertex cache) in docs/castlevania/studies/botw-port-plan-0112.md and this session's notes.
