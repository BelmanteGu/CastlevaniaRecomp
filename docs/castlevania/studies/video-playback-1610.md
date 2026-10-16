# Castlevania: smooth story videos with continuous sound (study, 2026-10-16)

Scope: a study. **No game run was made for it.** The evidence is:

* the clips themselves, extracted with UnityPy into `private/agent-video/out/clips/` (outside the repo) and read with
  ffprobe;
* the VideoPlayer components stored in the asset bundles;
* Unity's media code in `main`, disassembled with capstone;
* the traces of earlier runs (all full game, iGPU, `NX_VIDEO=1`): the lead's `private/castlevania-full-fresh/nx.log`
  and mine, `private/agent-video/run2.log` (`NX_VIDEO_TRACE=1`, clip from ~1 s to ~30 s), `run3.log`
  (`NX_TRACE_TEXTURES`, `NX_TRACE_UPLOADS`) and `run4.log` (`NX_DUMP_SHADER_MISSES`);
* offline measurements with the host harness (`private/agent-video/harness/bench.cpp`), which drives
  `games/castlevania/video_libmovie.cpp` in Unity's call order without the game.

Addresses are given for the demo's `main`. The full game's are the same code **+0x3340** (checked instruction by
instruction for every address in sections 3 and 4).

## 1. Summary

| Symptom | Cause | Proof |
|---|---|---|
| **Black picture** (subtitles over black) | The YCbCr→RGB blit that Unity draws into the VideoPlayer's RenderTexture uses two shaders that have **no SPIR-V**: `3276ddaa4525c66e` and `8f8cb0951070060d`, 0x300 bytes each. The draw is skipped, so the RenderTexture stays black. Unity's NV12 planes do arrive (R8 1920x1080, RG8 960x540) | `run3.log` 2751-2752 and `run4.log` 1519-1520: `no .../spirv/3276ddaa….spv` right after the Y/UV textures are created. `nvn draws: … 265 no program` grows only during the clip (91 before it). The 5,398 `.spv` files of the data pack do not contain them |
| **Forward SeekTo every ~1.1-2.6 s, 3 flushes each** | **skipOnDrop**. The VideoPlayer in the assets has `m_SkipOnDrop: 1`, `m_TimeUpdateMode: 2` (unscaled game time) and `m_TimeReference: 0` (free-running clock). Unity presents only ~8-20 frames/s, falls behind its clock, and seeks to the clock | Each of the 20 SeekTo targets in `run2.log` equals **wall clock − 0.47 s ± 0.03** (the clock started 0.47 s after the trace's t0). So the seeks are a catch-up to the clock, not a script or a timestamp error |
| **Stutter** | Video is presented at 8-20 frames/s (not 30), plus a jump at every skip | `run2.log` flush summaries: per interval, Unity *got* 6.6-20 frames/s; up to 26 frames/s were acquired and thrown away as late |
| **Audio cuts in and out** | (a) Every skip flushes the audio decoder too, and Unity drops everything before the target, so the FMOD ring is emptied each ~1.3 s. (b) Between skips the audio decoder gets **fewer than the 46.9 AAC frames/s that real time needs**: 15.7-85.9/s per interval, below that in 9 of 18 intervals | Flush summaries: audio "frames decoded" deltas. The harness model (§4.3) shows the same starvation from the clip's interleave and our small video buffers |
| **fps 21-28 during the clip** (vs ~50-60 just before on the iGPU) | Each frame of the clip costs **~13 MB of upload, 16 ms of replay and 20 ms of fence wait**. Not decoding: our decode costs 3.8 ms per 1080p frame on another thread | `run2.log` `nvn/vk: per frame` lines (12.95-13.12 MB per frame, constant). Harness throughput (§4.1). Where the 13 MB come from is **not yet attributed** (§2.4) |

Measured facts that rule things out:

* **Decode speed is not the problem on the PC.** Our whole path (demux, h264, NV12, copies) does 264 fps at 1080p,
  single thread, over the whole Prologue (3.79 ms per frame), and 640 fps at 720p. Recovering from a logged seek takes
  13-129 ms.
* **Timestamps are right.** They are microseconds on both sides: Unity's seek target is seconds × 1000 × 1000
  (main+0x126a184..0x126a19c), and the acquired pts go up 0.033 s per frame.
* **The A presses are not the cause.** The seeks continue at 1.1-2.6 s intervals after the last press (45 s).

## 2. The clips and the player settings

### 2.1 Every clip (full game; the demo has the same 1080p set)

The full game ships **two Addressables bundles**:

* `narration-videos-1080p_assets_all_14c13c37….bundle` (768.7 MB);
* `narration-videos-720p_assets_all_3fee8ca7….bundle` (374.8 MB).

Each holds 7 clips stored back to back in one `.resource`. All 14 share these properties:

* MP4: `ftyp uuid mdat moov`, so the **moov is at the end**.
* H.264 **Constrained Baseline**, level 4.0 at 1080p and 3.1 at 720p.
* yuv420p, **30/1 fps**, **no B-frames** (`has_b_frames 0`), 1 reference frame.
* **IDR every 1.00 s, exactly** (186 keyframes in the Prologue).
* AAC-LC 48 kHz stereo at 192 kb/s.

| Clip | Frames / s | 1080p avg / 1-s peak / max sample | 720p avg / peak / max sample | Audio tracks |
|---|---|---|---|---|
| CT01 Prologue | 5551 / 185.03 | 5.85 / 17.5 Mb/s / 300 KB | 2.78 / 9.7 / 154 KB | eng, jpn |
| CT02 DraculaCastle | 2923 / 97.43 | 6.90 / 24.5 / 239 KB | 3.21 / 13.2 / 121 KB | und (1 track) |
| CT03 DraculaRessurection | 3006 (720p: 3008) / 100.2 | 7.35 / 19.9 / 162 KB | 3.27 / 9.8 / 79 KB | eng, jpn |
| CT04 SelfArcanum | 2730 / 91.0 | 7.19 / 18.8 / 209 KB | 3.25 / 9.9 / 124 KB | eng, jpn |
| CT05 BadEnding | 2481 (720p: 2483) / 82.7 | 7.27 / 16.2 / 218 KB | 3.31 / 8.4 / 114 KB | eng, jpn |
| CT06 NormalEnding | 4365 / 145.5 | 7.00 / 21.1 / 195 KB | 3.20 / 11.3 / 118 KB | eng, jpn |
| CT07 TrueEnding | 4833 / 161.1 | 7.49 / 21.5 / 288 KB | 3.44 / 11.0 / 175 KB | eng, jpn |

**Interleave (Prologue, from the first 400 samples):** 9-11 video samples, then 15-16 `eng` AAC frames, then 15 `jpn`
AAC frames, repeating every ~1/3 s. In one chunk the audio comes after its own video, so feeding audio means passing
~10 video samples first.

Correction to `video-1510.md`: "23 key frames" was counted on a 4 MB fragment. The real GOP is 1 s.

### 2.2 VideoClipData chooses the resolution

`VideoClipData` (from global-metadata) has the fields `clip720p`, `clip1080p`, `clip2k`, `clip4k`, `subtitleAssetReference`,
`BusPath`, `hasLocalizedAudio`, and the methods `TryLoadVideoByResInfo` / `LoadVideoClip` with the enum `RES_720p` /
`RES_1080p`. The game loads the clip that matches its resolution info. On the PC (docked, 1080p) that is the 1080p
clip, as the log shows (`opened … 144082133 bytes`).

### 2.3 The VideoPlayer component

UnityPy, `ui-dialogues_assets_all` (VideoView prefab) and `afm_scenes_scenes_narration`, identical in both:

```
m_RenderMode 2 (RenderTexture)       m_TargetTexture -> "Video Render Texture"     m_AspectRatio 3
m_TimeUpdateMode 2 (UnscaledGameTime) m_TimeReference 0 (Freerun)                    m_PlaybackSpeed 1.0
m_SkipOnDrop 1                        m_WaitForFirstFrame 1                            m_Looping 0
m_AudioOutputMode 3 (APIOnly)         m_ControlledAudioTrackCount 1, m_EnabledAudioTracks [1]
m_PlayOnAwake 0                       m_DataSource 0 (VideoClip)                       m_FrameReadyEventEnabled 0
```

What this means:

* **APIOnly**: the sound goes only through `AudioSampleProvider` → `FmodVideoPlayerSound` → FMOD.
* **skipOnDrop + a free-running unscaled clock**: when presentation falls behind, Unity drops frames and seeks to the
  clock.

### 2.4 Where the time goes in a frame of the clip

From `run2.log`, the `nvn/vk: per frame over 60` lines:

| Phase | fps | replay | fence wait | upload per frame |
|---|---|---|---|---|
| Just before the clip | 50-60 | 0.3 ms | 8 ms | 0.03-0.15 MB |
| Clip | 20-28 | 13-20 ms | 19-23 ms | **12.95-13.12 MB** |

The 13 MB is the upload ring per frame, which counts buffer copies (`dedup_upload`) and texel writes. With
`NX_TRACE_UPLOADS=1` (`run3.log`) there is **no** texture upload of 1 MB or more during the clip, so the 13 MB are buffer
copies of draws and/or texel writes.

The planes are about 3.1 MB per presented frame (Y 2.07 MB + UV 1.04 MB) × 8-20 frames/s. That is 1-2.5 MB per game
frame, so ~10 MB per frame are something else.

**Hypothesis** (to verify, §5): the skipped blit leaves the RenderTexture "never rendered". Draws that sample it, or a
large staging buffer Unity binds every frame, are then copied from guest memory each frame. A missing shader can
change both picture and cost, so fixing the shaders comes before any pacing work.

## 3. How a skip happens in Unity (code path)

| Step | Address (demo; full +0x3340) | What |
|---|---|---|
| Generic `VideoPlayback::SeekToTime(t)` | vtable 0x6b6f430 → **0x1266960** | Clamps t to the duration and stores it as the pending seek, `+0x80` (0x1266b64) |
| Update | **0x1264ba0** | If playing (`+0x7c`) and pending ≥ 0, queues a seek job (`0x1267e00` via 0x6c2df20) |
| Seek job | **0x12674a8** | Calls the Switch media's `SetTime` (vtable +0x38) and times it |
| `SwitchMedia::SetTime(seconds)` | vtable 0x6b6f4e0 → **0x126a120** | frame = t × fps → µs (`×1000×1000`) → 0x126ee90 |
| `SwitchMedia::Seek(us)` | **0x126ee90** | **`Extractor::SeekTo` (vt+0x40, 0x126eed0)**, `GetSampleTime` loop, then for each stream **0x126c2f0** → **`Decoder::Flush` (vt+0x40, 0x126c378)** + ClearEvent input/output, and the stream's seek target `+0x230` (frames below it are released unseen: 0x126c660) |
| After | 0x126deb0 | Links the holders again, `Decoder::Start` (0x126df38) |

The other direct caller of 0x126ee90 is 0x1269bb4, a seek to 0 (Stop/Rewind).

Not found statically: the exact line in the generic VideoPlayback that decides "late by more than X → SeekToTime(clock)".
It is reached through a vtable. The traces stand in for it: the seek target is the clock (−0.47 s ± 0.03, 20/20 seeks),
and the asset has `m_SkipOnDrop = 1`. A game script that seeks was not ruled out statically, but a script would not
track the clock to ±30 ms at irregular 1.1-2.6 s intervals.

Where our decoder runs: the lead's stall sample `thread 57: main+1272678` is full-game 0x1272678 = demo **0x126f338**,
the instruction after `SendInputBufferForDecode` in Unity's demux step (0x126f1a0). So the decode runs on Unity's
media worker thread, not on the game's main thread.

Unity's demux step reads **one sample per call**. `0x126a3ec` handles the decoder events (TryWaitAny loop, 0x126e000)
and then does one step (0x126f1a0). `0x126a310` answers "is there work". How often the worker calls them was not found
statically. The new rate counter (§6) measures it.

## 4. Offline measurements (no game run)

### 4.1 Decode throughput (our whole path, Unity's call order)

`bench <clip> throughput <s>` decodes as fast as possible and counts what passes through Send (FFmpeg 8.0.1, this PC):

| Clip | Threads | ms per frame | fps |
|---|---|---|---|
| Prologue 1080p, whole clip | 1 | 3.79 | 264 |
| DraculaCastle 1080p (highest bitrate), whole clip | 1 | 3.87 | 258 |
| Prologue 1080p, first 30 s | 1 / 2 / 4 | 3.27 / 2.92 / 2.16 | 306 / 342 / 464 |
| Prologue 720p, whole clip | 1 | 1.56 | 640 |

The earlier "7.6 ms per frame" came from the `ffmpeg` CLI on a 4 MB fragment.

### 4.2 Cost of a skip

`bench … seek <the 20 targets of run2.log>` runs Unity's sequence for each target: flush the decoders, `SeekTo`,
`Start`, demux until the first frame at or after the target.

* Recovery takes **12.7-128.7 ms**, with 1-30 frames decoded and thrown away (1-s GOP).
* A skip is therefore cheap for our decoder. The ~1.3 s period comes from presentation falling behind again, not from
  slow seeks.

### 4.3 Model of Unity's pacing, on the real clip

`bench … sim <game fps> <demux steps per game frame> <s>` models one game frame at a time. Unity runs K demux steps,
acquires everything ready, shows the newest frame that is due (older due frames count as late), and the audio provider
takes 1/F s of PCM. Over 40 s of the Prologue:

| Game fps | Steps per frame | Video out / ahead | Video shown per s | Audio underruns |
|---|---|---|---|---|
| 25 | 1 | 6 / 2 | 9.8 | 999 / 1000 |
| 25 | 2 | 6 / 2 | 10.9 | 432 / 1000 |
| 25 | 3 | 6 / 2 | 13.4 | 148 / 1000 |
| 25 | 4 | 6 / 2 | 25.0 | **27** / 1000 |
| 25 | 4 | **12 / 8** | 25.0 | **2** / 1000 |
| 25 | 4 | 24 / 16 | 25.0 | 2 / 1000 |
| 60 | 2 | 6 / 2 | 30.0 | 5 / 2400 |

What the model shows (a model, not the game):

1. A fixed number of demux steps per game frame below ~3 starves both streams. The clip needs ~77 samples/s (30 video
   plus 46.9 AAC).
2. Even with enough steps, **our buffers (6 video outputs, 2 decoded frames ahead) starve the audio**: 27 underruns per
   1000 frames. That is the interleave head-of-line effect: an audio sample waits behind video samples that cannot go
   in. 12 outputs and 8 ahead cut it to 2. Going to 24 / 16 adds nothing.

The in-game trace agrees: audio decoding below real time in half of the intervals, and video decoding at 16-38/s.

## 5. Options

| # | Option | What it fixes | Proof | Cost | Risk |
|---|---|---|---|---|---|
| **A** | **Translate the 2 VideoDecode shaders** (and the 3 other misses: `15466624e4f95c9e`, `6bc74f2062e5c116`, `c570e9b6c232df55`) with the documented offline harness (`docs/nvn/TRANSLATOR.md`). The miss dumps are in `private/castlevania-full-fresh/shader_misses/`. Copy the `.spv` into every data pack's `spirv/` | Black picture. Probably part of the fps loss (§2.4) | §1 row 1 | User-local .NET 10 SDK + Ryubing archive in `private/third_party` (~10 min the first time); minutes per shader. No game run | Low (same route as the 5,398 existing shaders) |
| **B** | **Bigger video buffers**: 12 output slots, 8 frames ahead (`NX_VIDEO_OUT_SLOTS` / `NX_VIDEO_AHEAD`, added now, defaults unchanged) | Head-of-line audio starvation | §4.3: 27 → 2 underruns per 1000 frames | Change two defaults. +19 MB guest memory at 1080p (+8 MB at 720p) | Low |
| **C** | **Decode ahead independently of Unity's demux**: the decoders read their own copy of the clip (the memfd copy Android already makes), a host thread fills a queue ahead of time, and Unity's Send calls become bookkeeping. Ready outputs are signalled at Unity's next HLE call (it calls GetTrackIndexForAvailableData every step) | Throughput no longer depends on how often Unity's worker runs | Needed only if the counter shows < ~80 demux steps/s in game (§4.3 row 1-3) | ~1 day. Seek: the extractor's SeekTo restarts the readers | Medium (two demuxers in step, event timing) |
| **D** | **skipOnDrop off**: force `VideoPlayer.skipOnDrop = false` before Play, either through the native setter (**0x12547d8**: stores `+0x110`, forwards to the playback's vt+0x38) or the managed property in the VideoController hook | No seeks, so no flushes and no audio gaps from seeking | §3 | Small hook, behind a switch | When the game is below 30 fps the video runs slower than the free-running audio, and FMOD's drift correction (`DRIFT_MS`, `DRIFT_CORRECTION_PERCENTAGE`) has to absorb it. Not what the console does. A diagnostic or fallback, not a fix |
| **E** | **Use the 720p clips**: they are in the game. Make `TryLoadVideoByResInfo` pick `RES_720p` (find where the resolution info comes from; with `NX_HANDHELD=1` the game is in handheld mode, which is 720p on a Switch) | Halves decode (1.56 ms) and plane uploads (1.4 MB per frame) | §2.1, §2.2, §4.1 | Small once the selector is found (not found yet) | Lower picture quality on a 1080p screen |
| **F** | Transcode at import (smaller GOP or resolution) | Nothing the 720p clips do not already do | None | Large (rewrite bundles) | High. **Not recommended** |
| **G** | FFmpeg frame threads (`NX_VIDEO_THREADS=2-4`) | Decode is already 8× faster than real time on the PC | §4.1 | 0 | They add frame delay. **Not needed** |
| **H** | "pts fix" | Nothing: the units are right | §1 | n/a | n/a |
| **I** | "Never flush the audio" | Not possible while Unity seeks: the extractor jumps, and Unity drops samples before the target | §3 | n/a | Remove the seeks instead (A+B, or D) |
| **J** | Android: AMediaCodec path (already in `video_libmovie.cpp`) | Hardware decode on the S23. The same presentation and skip logic applies, so A and B are needed there too. With `NX_HANDHELD=1` the 720p clip is likely chosen (E) | `video-1510.md` §9 | Test only | Colour format and latency (`video-1510.md` §9.3) |

## 6. Recommendation and test plan (after approval)

**Recommended: A + B first, then decide C from one counter. D stays a switch for diagnosis. E is optional on the PC
and probably automatic on Android.**

Changes already made (compile-checked for desktop with and without FFmpeg and for NDK android29; defaults unchanged):

* `video_libmovie.cpp`, with `NX_VIDEO_TRACE=1`:
  * once a second: Unity's demux steps per second, samples read per track, and per decoder: decoded, pending, ready,
    held by Unity, free output slots, presented, and input refusals (pending full vs no input buffer);
  * at every flush: totals of decoded, acquired, got, released and formats (already in run2).
* Switches `NX_VIDEO_OUT_SLOTS` (default 6) and `NX_VIDEO_AHEAD` (default 2), for option B and the model.

Test plan (iGPU: `NX_GPU=integrated`, full game, data root `private/castlevania-full-fresh`; reach New Game, then no
presses during the clip):

1. **A only** (new `.spv` in `spirv/`), `NX_VIDEO=1 NX_VIDEO_TRACE=1 NX_DUMP_FRAMES=60`, 90 s:
   * picture on screen;
   * `no .spv` lines: 0;
   * `nvn draws … no program` does not grow during the clip;
   * `nvn/vk per frame`: fps, replay, fence, **upload MB** (expect far below 13 MB);
   * `video: rates`: demux steps/s, audio decoded vs 46.9/s;
   * SeekTo count per minute.
2. **A + B**, with `NX_VIDEO_OUT_SLOTS=12 NX_VIDEO_AHEAD=8`: the same counters. Expect fewer "input refused (pending
   full)" and audio decoded ≥ 46.9/s per interval.
3. If SeekTo still happens: the `rates` lines say why.
   * Demux steps/s below ~80 → option C.
   * Presented frames/s ≈ game fps < 30 → the game is the limit (look at §2.4 again).
   * As a diagnostic, rerun with D (skipOnDrop off) to hear whether the sound becomes continuous.
4. Pass: SeekTo ≤ 1 per clip (none in steady state), audio decoded ≥ 47/s in every interval, presented ≈ 30/s when the
   game is at ≥ 30 fps, and no audio dropouts reported by the user. Screenshot to `docs/media/rebuild/video-*.jpg`.
5. Android (S23) after the PC passes: the same counters plus `video-1510.md` §9.4.

## 7. Reproduce the offline numbers

```sh
private/venv/bin/python -I private/agent-video/scripts/allclips.py private/agent-video/out/clips \
    <romfs>/Data/StreamingAssets/aa/Switch/narration-videos-{1080p,720p}_assets_all_*.bundle   # extract the 14 clips
(cd private/agent-video/out/clips && python3 -I ../../scripts/probe.py)                        # section 2.1
private/venv/bin/python -I private/agent-video/scripts/vp.py <bundles with VideoPlayer>         # section 2.3
cd private/agent-video/harness && clang++ -O2 -std=gnu++20 -I../../../runtime/include \
    -I../../third_party/ffmpeg-8.0.1-headers bench.cpp ../../../games/castlevania/video_libmovie.cpp -ldl -lpthread -o bench
./bench ../out/clips/RW_CT01_Prologue_1920_1080.m4v throughput 999                              # 4.1
./bench ../out/clips/RW_CT01_Prologue_1920_1080.m4v seek 1.033 2.167 …                          # 4.2
NX_VIDEO_OUT_SLOTS=12 NX_VIDEO_AHEAD=8 ./bench ../out/clips/RW_CT01_Prologue_1920_1080.m4v sim 25 4 40   # 4.3
```

## 8. Results of A + B (2026-10-16, PC, iGPU, full game, `NX_VIDEO=1`)

**The picture is on screen.** `docs/media/rebuild/video-prologue-02280.jpg` ("1499"), `-02580` ("Paris"), `-03060` (the
rose window), `-03660` (Paris burning). It took three fixes beyond the shaders:

1. **The shaders (A).** Translated with the documented harness (.NET 10.0.401 and Ryubing a82350bb77, user-local
   under `private/third_party`) and checked with `spirv-val`. The five `.spv` and their `results.tsv` rows went into the
   data pack's `spirv/` (`private/castlevania/spirv`, the folder the APK packs). The fragment shader is Unity's
   YCbCr→RGB: Y from `.w` of the R8 texture (swizzle 0002), CbCr from `.xy` of the RG8 one, the BT.709 matrix in c3,
   then an sRGB curve. `15466624e4f95c9e` needed the harness's retry (`ok-retry`).
2. **NVN QUADS.** The blit is `mode 7 arrays count 4` (QUADS). The pipeline maps 7 to a triangle list, and
   `nvn_enums.cpp`'s comment "quads are split by the caller" was not true: only one triangle was drawn, half the
   screen. `runtime/src/nvn/nvn_draw.cpp` now draws non-indexed quads through generated indices (0,1,2, 0,2,3 per
   quad). Indexed quads are still not split.
3. **Where Unity wants the frame.** Unity memaligns w×h×3/2 bytes of its own, hands them to `GetOutputBuffer` with
   `SetDataAndCapacity` (main+0x126d6e8), and uploads the planes from that memory. Our decoder pointed the Buffer at its
   own slot instead, so Unity uploaded zeros. `GetOutputBuffer` now copies into the caller's memory when the Buffer
   brings its own (`video_libmovie.cpp`).
4. **The upload copies.** Unity records `CopyBufferToTexture` from its staging ring before it fills it.
   `nvn_copy.cpp` read the source at record time. Copies of 1 MB or more are now read when replayed (`TexelWrite.source`,
   `nvn.h`; `NX_COPY_DEFERRED_MIN`). Smaller ones (the water LUTs this path was written for) are unchanged. In the end
   fix 3 was the cause of the zeros, but the replay-time read is also what NVN's semantics call for.

**Pacing is still not right.**

* The clip skips: 64 SeekTo calls, one every ~1.7 s, against one every ~1.3 s before.
* Unity presents 9-23 video frames/s while the game runs at **24.4-26.7 fps** (fence wait ~20 ms, upload ~15 MB per
  frame).
* Unity's demux runs 225-960 steps/s, the decoders never wait for input (refusals are a handful), and with B there are
  always 12 frames ready. So **option C is not needed**: the decoder is ahead, and the limit is the game's frame rate,
  which stays below the clip's 30 fps.
* The ~15 MB per frame are buffer copies of the game's own draws (~1,000 replayed draws per frame during the clip; the
  copies of 60 KB or more add up to ~1.6 MB, so the rest is many small ones). The game renders a scene behind the
  video. That is the iGPU's cost of the game, not of the video.

**Not done:** NX_VIDEO stays off by default (`kVideoDefaultOn = false`). The picture works, but the playback is not
smooth on the iGPU and the sound is cut at every skip. Next steps:

1. A test with skipOnDrop off (option D: no seeks, so continuous sound and every frame shown; the video runs ~17 %
   slow when the game is at 25 fps).
2. Or make the game reach 30 fps during clips (render cost of the scene behind the video).

The Android path (AMediaCodec) uses the same Unity blit, so it needs the same shaders (they come with the APK's
`spirv/`), the same QUADS and copy fixes (shared runtime), and the same `GetOutputBuffer` copy (shared file).

New debug switches: `NX_TRACE_TEXEL_WRITES=<w>x<h>` (`nvn_objects.cpp`, `nvn_copy.cpp`, `nvn_pipeline.cpp`),
`NX_TRACE_VS_ROWS=1` (`nvn_draw_trace.cpp`), `NX_TRACE_BIG_COPIES=<bytes>` (`nvn_dedup.cpp`).
