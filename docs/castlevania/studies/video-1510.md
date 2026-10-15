# Castlevania: playing the story videos with picture and sound (study, 2026-10-15)

Scope: static study, no game run (the user was playing). Evidence: main/subsdk0 NSOs read with `recomp/nso.py` and
capstone, the Addressables bundle read with UnityPy, the clip's container read with Python and `ffprobe`, and a host
harness that drives the new code with Unity's call sequence. The scripts and the harness are in `private/agent-video/`
(outside the repo). Implementation: `games/castlevania/video_libmovie.cpp`, behind `NX_VIDEO=1`. It has two backends:
FFmpeg on the desktop and the NDK media API on Android (section 9). The full game shares the file (section 10). The stub
(`video_stub.cpp`) is still the default until a run confirms the new path.

## 1. Summary

* **The clip.** The Prologue is `RW_CT01_Prologue_1920_1080.m4v`, one of 7 VideoClips in the Addressables bundle
  `aa/Switch/20aa075fa44b726bbf7b4db792f3c118.bundle` (768 MB, LZ4HC blocks). It is a plain MP4 (moov at the end):
  **H.264 Constrained Baseline 1920x1080 30 fps** (5,551 frames, 185.03 s, no B-frames) plus **two AAC-LC 48 kHz stereo
  tracks** (`eng`, `jpn`).
* **The chain.** Unity's Switch media backend (main+0x1268000..0x1271000) uses libmovie (`nn::movie`, SDK 19.3.16) as a
  demuxer plus decoder, and does everything after decoding itself: it uploads the NV12 planes of each frame to two
  textures and converts them in a shader, and it copies the PCM16 of the audio decoder into the AudioSampleProvider that
  the game's `FmodVideoPlayerSound` feeds to FMOD. libmovie lives in **subsdk0** (5.7 MB, 865 `movie::` exports, the
  Android stagefright code, NvMM decoders). This build does not load subsdk0. In the original port it was loaded, the
  Extractor worked, and the Decoder aborted in `NvRmChannelOpen`.
* **Chosen design: (a), libmovie answered on the host.** main imports only 25 libmovie functions. Extractor and Decoder
  are 16-byte pimpl objects that Unity drives through their vtables. Buffer and MediaData are small data objects. The
  host implements all of them with FFmpeg: the mov demuxer reads through Unity's own `ClientStreamReader`, and the h264
  and aac decoders write frames into guest buffers in the layout Unity reads (NV12, PCM16). Nothing below Unity's media
  layer changes. This needs no subsdk0, no nvdrv/NvMM emulation and no texture work.
* **Implemented** (compiles; tested on the host with the real clip's first 4 MB + moov through a harness that makes
  Unity's calls): frame 90 comes out as NV12 identical to `ffmpeg`'s, audio as PCM16 at the right length, and the end of
  the data delivers end-of-stream outputs. Clean under ASan/UBSan. Not yet run inside the game.

## 2. The asset

| Item | Value |
|---|---|
| Catalog | `m_InternalIds` 29890..29903: `Assets/Narration/Videos/RW_CT0{1..7}_*_{1280_720,1920_1080}.mp4`. Data: `Assets/Data/Narration/VideoClipData/01_Opening.asset` .. `07_TrueEnding.asset`, subtitles `.../VideoSubtitles/*_sub.asset`, render target `Assets/Narration/Prefabs/Sequence/Video Render Texture.asset` |
| Bundle | `20aa075fa44b726bbf7b4db792f3c118.bundle`, UnityFS 2022.3.62f2, flags 0x243 (LZ4HC). Contents: `CAB-314b00479c651e303443a6b1cebd505e` (objects) + `.resource` (785,778,982 bytes, all 7 clips back to back) |
| VideoClip objects | `m_OriginalPath` `Assets/Narration/Videos/RW_CT01_Prologue_1920_1080.m4v`, 1920x1080, 30.0 fps, 5,551 frames, `m_ExternalResources` = `archive:/CAB-314b.../CAB-314b....resource` offset 96,881,274 size 144,082,133; audio 2 tracks 48000 Hz 2 ch, languages `en`, `ja` |
| Other clips (offset, size, frames) | CT03 DraculaRessurection (0, 96.9 MB, 3006), CT02 DraculaCastle (241.0 MB, 86.5 MB, 2923, one audio track, no language), CT06 NormalEnding (134.4 MB, 4365), CT04 SelfArcanum (86.2 MB, 2730), CT05 BadEnding (79.2 MB, 2481), CT07 TrueEnding (158.6 MB, 4833). Only the 1920x1080 variants are in this bundle |
| Container | `ftyp` (24) + `uuid` (40) + `mdat` (143,977,249) + `moov` (104,820) at the end. Interleave: ~10 video samples, then 15 + 15 AAC frames (en, ja), about 1/3 s per chunk. Largest video sample 306,696 B (23 key frames), largest AAC frame 783 B |
| Decoding cost (this PC, FFmpeg 8.0.1) | 1080p, 1 thread: 135 frames in 1.03 s (~7.6 ms per frame, 23 % of one core at 30 fps) |

The bundle is compressed in blocks, so the clip cannot be read from the file at a fixed offset. Unity reads it
through its archive file system, and that is why the Extractor must read through Unity's `ClientStreamReader` (below).
UnityPy was used only to extract the first and last 4 MB into `private/agent-video/out/` for the analysis.

## 3. How Unity drives libmovie (main)

### 3.1 Imports and objects

main imports these libmovie functions, all exported by subsdk0 (`private/agent-video/main_movie_imports.txt`):
`SetAllocator`, `SetCoreMask`, `GetThreadPriority`, `Extractor::Extractor(ContainerType)`, `~Extractor`,
`SetDataSource(const char*)`, `GetTrackCount`, `GetTrackConfiguration`,
`Decoder::Decoder(DecoderType, DecoderOutputFormat, DecoderMode, int)`, `Buffer::{Buffer, ~Buffer, SetRange,
SetDataAndCapacity, Data, Size, Offset}`, `MediaData::{MediaData, ~MediaData, MediaData(const&), operator=, Clear,
FindInt32, FindInt64, FindString, FindRect}`. There is no `MediaData::Set*`: Unity only reads MediaData and passes it on.

Layouts (subsdk0 disassembly):

* `Extractor`: 16 bytes = vtable + impl. vtable (`_ZTVN5movie9ExtractorE`): +0x00/+0x08 dtors, +0x10
  SetDataSource(path), +0x18 SetDataSource(mem, size), +0x20 GetTrackCount, +0x28 GetTrackConfiguration, +0x30
  SelectTrack, +0x38 UnselectTrack, +0x40 SeekTo, +0x48 GetTrackIndexForAvailableData, +0x50 Read(Buffer*), +0x58
  Advance, +0x60 GetSampleTime, +0x68 GetSampleMetaData, +0x70 GetBufferedRange, **+0x78
  SetDataSource(ClientStreamReader*, path)** (the one Unity calls, main+0x126e53c).
* `Decoder`: 16 bytes = vtable + impl. vtable: +0x00/+0x08 dtors, +0x10 Configure(MediaData*), +0x18
  RegisterClientEvents, +0x20 GetOutputFormat, +0x28 Start, +0x30 Stop, +0x38 Reset, +0x40 Flush, +0x48
  AcquireInputBufferIndex(int*, int*), +0x50 GetInputBuffer(int, Buffer*), +0x58 SendInputBufferForDecode(index,
  offset, size, timeUs, flags), +0x60 AcquireOutputBufferIndex(int*, long*, unsigned*, int*), +0x68 GetOutputBuffer(int,
  Buffer*), +0x70 GetOutputBufferSize, +0x78 ReleaseOutputBufferIndex(int), +0x80 GetLastError, +0x88
  GetOutputBuffer(int, Buffer*, MediaData*), +0x90 GetOutputBufferFormat.
* `Buffer`: 0x40 bytes: int offset @0, int size @4, bool owned @0x10, u64 capacity @0x18, data @0x28. `Data()` is
  data + offset.
* `MediaData`: 8 bytes, a pointer to the impl (`MediaData()` allocates 0xa08 bytes and stores the pointer).
* `ClientStreamReader` (Unity's object; calls seen in subsdk0 `android::FileSource`): vtable +0x10 `bool Open(path,
  void** handle)`, +0x18 `size_t ReadAt(handle, offset, buffer, size)`, +0x20 `Close(handle)`, +0x28 `GetSize(handle,
  int64*)`.
* `movie::Status`: 0 success, 0x1000 unknown error, **0x2000 end of stream** (subsdk0
  `NnMediaCommon::AndroidErrorToNnError`: ERROR_END_OF_STREAM -1011 -> 0x2000).

### 3.2 Call sequence (Unity's Switch media backend)

1. **Open** (main+0x126e4d0): `new Extractor(type)` (16 bytes, Unity's allocator) -> vtable+0x78
   `SetDataSource(reader, path)`. Then (main+0x126e570) `GetTrackCount`, and for each track `GetTrackConfiguration(i,
   md)` -> `FindString("mime")`:
   * `video/*`: a video stream. DecoderType from the mime: `video/avc` 1, `video/x-vnd.on2.vp8` 2,
     `video/x-vnd.on2.vp9` 3. The first video track is selected (`SelectTrack`, vtable+0x30).
   * `audio/*`: an audio stream. `audio/mp4a-latm` 4, `audio/vorbis` 5. It also reads `media-language`.
2. **Configure** (main+0x126c1e4): the stream creates its decoder, `new Decoder(type, format, mode 1, GetThreadPriority())`.
   Video uses format **4** (main+0x126ce70) and audio format **1** (main+0x126da74). Then `RegisterClientEvents(stream+0x68)`,
   `Configure(copy of the track MediaData)`, and later `Start` (main+0x126df38). The track keys Unity reads:
   `durationUs` (int64), `bit-rate`, `frame-rate`, `width`, `height`, `channel-count`, `sample-rate`.
3. **DecoderEvents** = four `nn::os::EventType*` (stream+0x88/+0xf0/+0x158/+0x1c0), each with a MultiWaitHolder. The
   handler (main+0x126c764):
   * [0] input buffer available: loop `AcquireInputBufferIndex(&i, &remaining)` while it returns 0, queue i.
   * [1] output buffer available: loop `AcquireOutputBufferIndex(&i, &ptsUs, &flags, &remaining)`. A frame before the
     seek target is released at once; otherwise {pts, i, flags & 4} is queued.
   * [2] format changed: `GetOutputFormat(stream+0x2b0)`.
   * [3] error: `GetLastError`.
4. **Demux loop** (main+0x126f1a0): `GetTrackIndexForAvailableData(&t)` (any status other than 0 or 0x2000 is stored as
   the error), `GetSampleTime(&us)`, the stream of track t pops an input index and calls `GetInputBuffer(i, &buf)`, then
   `Extractor::Read(&buf)` (the extractor writes the sample straight into the decoder's input buffer), then
   `SendInputBufferForDecode(i, offset, size, us, read failed ? 4 : 0)`, then `Advance`. When no input buffer is free,
   the sample stays where it is (head of line, as with the real libmovie).
5. **Video output** (main+0x126cff8 -> main+0x126ca50): `GetOutputBuffer(i, &buf, &md)`, then
   **`ReleaseOutputBufferIndex(i)` right away**, and only after that it reads `width`, `height`, `crop` (optional),
   `nv12-y-stride`, `nv12-y-offset`, `nv12-uv-offset`, `slice-height` from md and uploads: the Y plane as an R8 texture
   w x h (size w*h) and the UV plane as an RG8 texture w/2 x h/2 (size w*h/2), through GfxDevice vtable+0x398 into the
   textures at media+0x2b8 / +0x2c0. The shader conversion into the VideoPlayer's RenderTexture is Unity's.
6. **Audio output** (main+0x126dba0): it fills the provider's request from the current output Buffer (memcpy, PCM16,
   `size * 2` bytes). When that buffer is used up it takes the next one (acquire, get, release, as for video).
   Channel count and rate come from `channel-count` / `sample-rate` (main+0x126da90).

The other cluster that imports libmovie (main+0xca59ec..0xcb4960) is `UnityEngine.Switch.SwitchVideoPlayer` (the old
Switch-only player API, non-virtual `SetDataSource(path)` / `GetTrackCount`). The game does not use it. Its imports
are answered the same way.

### 3.3 Interception levels compared

| Level | What it takes | Verdict |
|---|---|---|
| (a) libmovie API on the host | 25 imports + 2 vtables (16 + 19 entries); FFmpeg demux/decode; output in Unity's layout | **Chosen.** Smallest surface; nothing changes from Unity's media layer down (YUV textures, render texture, audio provider, FMOD) |
| (a') load subsdk0, replace only the Decoder | a 3rd module in the shared boot (`runtime/src/main.cpp` loads only main + sdk), 0.9 M generated lines to build, libmovie's static init and threads; the Decoder is still HLE | More work and more risk for the same result |
| (b) Unity's platform media interface | reverse the C++ classes at main+0x1268000.. (streams, queues, texture handoff) | Larger, undocumented surface |
| (c) host decode straight into the RenderTexture | find the VideoPlayer's target texture in NVN, keep time with Unity, audio separate | The most invasive. Audio would bypass FmodVideoPlayerSound |

## 4. Host decoder

* This PC has FFmpeg **8.0.1** runtime libraries (`libavformat.so.62`, `libavcodec.so.62`, `libavutil.so.60`; Ubuntu
  `8.0.1-3ubuntu2`) but no `-dev` package (no headers, no `.so` links, no sudo). The code loads them with `dlopen` and
  takes types from the release's own headers, which were downloaded to `private/third_party/ffmpeg-8.0.1-headers`
  (ffmpeg.org tarball, headers only, plus a hand-written `libavutil/avconfig.h`). The major versions match, so the
  struct layouts match. CMake adds that include path to `video_libmovie.cpp` only when the folder exists. Without it the
  file builds without the decoder, and `NX_VIDEO=1` logs why and plays the stub.
* No swscale or swresample: yuv420p becomes NV12 by copying Y and interleaving U and V (~1 ms per frame), and fltp
  becomes s16 interleaved by clamping.
* **Android:** `AMediaExtractor` + `AMediaCodec`, implemented (section 9). Shipping FFmpeg in the APK was the
  alternative, but software h264 costs much more on a phone than the S23's hardware decoder.

## 5. Sound

FMOD plays the clip's audio. The game's `FmodVideoPlayerSound` (fields from global-metadata: `mVideoPlayer`,
`mProvider`, `mExinfo`, `mSound`, `mChannel`, `RING_BUFFER`, `LATENCY_MS`, `DRIFT_MS`, `busPath`, `_hasLocalizedAudio`;
methods `Prepared`, `SampleFramesAvailable`, `PrepareSoundThenPlay`) follows FMOD's "video playback" sample. In
`Prepared` it takes `VideoPlayer.GetAudioSampleProvider(track)`. Its `SampleFramesAvailable` copies the provider's
samples into a ring buffer, which a user FMOD sound (`OPENUSER`, stereo 48 kHz) plays on the bus. FMOD drift correction
keeps it in step. So the AAC track reaches FMOD like this: host aac decoder -> PCM16 output buffers -> Unity's
main+0x126dba0 -> AudioSampleProvider -> managed `SampleFramesAvailable` -> FMOD sound -> the mixer that already plays
everything else. Nothing extra is needed on the host. With the stub the clip has no audio track, which is why
`Prepared` threw `InvalidOperationException` (CASTLEVANIA.md "Video"). With real tracks it should not.

## 6. What was implemented

`games/castlevania/video_libmovie.cpp` (new), `games/castlevania/video_stub.cpp` (forwards to it when enabled),
`CMakeLists.txt` (FFmpeg header path for that one file if present; `mediandk` on the Android link line).

The file has three layers. **Common code** holds the HLEs, MediaData, Buffer, the Extractor and Decoder state
machines, slots, events, back-pressure and end of data. A **backend interface** of 15 functions sits under it
(`exb_open/close/track/select/seek/next/copy/drop`, `decb_open/send/eos/drain/flush/close`, `bk_load`). There are
**two backends**: FFmpeg (desktop) and the NDK (Android, `__ANDROID__`). The build picks one.

* **Switches.** `NX_VIDEO=1` on, `NX_VIDEO=0` off. When unset it follows `kVideoDefaultOn`, which is false for now; set
  it to true (on Android first) once a run has played a clip. `NX_VIDEO_TRACE=1` gives a per-buffer log and FFmpeg
  warnings. `NX_VIDEO_THREADS=n` sets the FFmpeg h264 threads (default 1: no frame delay). On Android the `NX_*` lines
  of `config.txt` become environment variables (`platform_android.cpp`).
* **Imports.** All 25 libmovie imports of main have an HLE. Buffer and MediaData are plain data in both modes. The
  Decoder constructor makes a decoder with failing virtuals when the video is off (it is never reached then).
* **Extractor.** `SetDataSource(reader, path)` opens the reader (`Open`, `GetSize`). On the desktop it gives
  `avformat_open_input` an AVIOContext whose reads call the guest `ReadAt` into a 1 MB guest scratch buffer (guest code
  must never write to the host heap: `nx/cpu.h`). Tracks start deselected (`AVDISCARD_ALL`), `SelectTrack` enables them. Sample times are in
  microseconds. At the end of the data it answers `0x2000` and also flushes the decoders fed from it. Unity never sends
  an end-of-stream input itself (its demux loop just returns on 0x2000), so without that flush the last frames would
  stay inside the codec and no output would carry the end flag. `GetTrackConfiguration` fills mime, durationUs,
  bit-rate, width/height/frame-rate or channel-count/sample-rate, media-language (the MP4 tag: `eng`/`jpn`). It also
  sets two private keys (`x-nx-extractor`, `x-nx-track`) that `Decoder::Configure` uses to find the codec parameters.
* **Decoder.** It decodes synchronously in `SendInputBufferForDecode`, on the guest thread that calls it (Unity's demux
  thread). Buffers: 4 inputs (2 MB video, 64 KB audio) and 6 video outputs of w*h*3/2 (16 audio outputs of 64 KB) in
  guest memory, reused through a size pool (`kernel_alloc` never frees). Released output slots go to the back of a
  FIFO, because Unity releases before it reads (3.2 step 5). Back-pressure: input buffers are offered only while fewer
  than 2 (video) or 8 (audio) decoded frames wait for a slot. Events are signalled after the decoder lock is dropped,
  through the guest `nn::os::SignalEvent`. A new format (the first frame, or a size change) is announced alone
  (event [2]). Its frames move to "ready" on the next call (`GetOutputFormat`, the next input or a release). At the end
  of the input, the last output carries flag 4 (an empty buffer when nothing is left).
* **Output layout.** NV12 tight: stride = width, slice-height = height, y-offset 0, uv-offset = w*h (what Unity's
  upload sizes assume). PCM16 interleaved.
* **Stub interplay.** With `NX_VIDEO=1` and FFmpeg present, the stub's Extractor constructor and track queries forward
  to the new code and the `VideoController.Update` hook is not installed: Unity raises `prepareCompleted` and
  `loopPointReached` itself. This also covers `SequenceStepVideo`, which the stub could not.

Host harness (`private/agent-video/harness/harness.cpp`, built against the real file with a fake runtime): it makes
Unity's calls in Unity's order (constructors, events, Configure from a copied MediaData, Start, the demux loop with
GetTrackIndex/GetSampleTime/GetInputBuffer/Read/Send/Advance, acquire -> get with MediaData -> release -> read). On the
first 4 MB + moov: tracks `video/avc 1920x1080 185.03 s`, `audio/mp4a-latm 2 ch 48000 Hz eng`; NV12 frame 90 (pts 2.967 s)
identical to `ffmpeg -ss 3`; 8.64 s of PCM16 for 8.63 s of video. On a 3 s remux: 90 frames and 141 AAC frames, then
end of data, and one end-of-stream output per decoder. ASan/UBSan clean.

## 7. Costs and risks

| Item | Cost / risk |
|---|---|
| CPU | ~8 ms of h264 per frame on Unity's demux thread (single thread), plus ~1 ms for NV12 and the 3 MB copy. If the thread falls behind: `NX_VIDEO_THREADS=2` (frame threading, 1 frame of delay, covered by the end-of-data flush) |
| Memory | ~31 MB of guest kernel memory per clip (4 x 2 MB + 6 x 3.1 MB + audio), reused across clips |
| Unverified semantics (static only) | the reader vtable order; event order [0..3]; formats 4 = NV12 and 1 = PCM16; that a non-zero "no buffer" status is harmless; the `media-language` form (`eng` vs Unity's `en`); how Unity detects the end (output flag 4, or time >= durationUs) |
| Threads | the extractor lock is held while the guest reader runs (Unity's archive code). Lock order is always extractor, then decoder. Guest events are signalled with no host lock held |
| Format announcement | if Unity ignores event [2] (stream not active yet), the next call delivers the frames anyway (no deadlock) |
| Full game | shares the file (section 10). Same static checks; not run |
| Android | section 9: the clip copy at open (~150 MB through the guest reader); the decoder's output colour format and buffer layout; hardware latency |

## 8. Plan, and what to check in the first run

1. Build (the lead's normal build; the include path is picked up from CMake). Run with `NX_VIDEO=1 NX_VIDEO_TRACE=1`,
   New Game.
2. In the log, in this order:
   * `video: FFmpeg loaded`, `video stub: not installed (NX_VIDEO=1 ...)`.
   * `video: Extractor ... (container type N)`, then `video: Extractor::SetDataSource(reader ..., "archive:/...")`,
     `video: opened "..." (144082133 bytes, 3 tracks, 185.03 s)`. The byte count and duration prove the reader vtable.
   * `video: track 0: video/avc 1920x1080 ...`, `track 1/2: audio/mp4a-latm 2 ch 48000 Hz ... language eng/jpn`.
   * `video: Decoder ... (type 1, output format 4, mode 1 ...)` and `(type 4, output format 1 ...)`, then
     `configured: h264 ...` / `configured: aac ...`.
   * `decoder ... in #i ... -> N frames` lines (trace). Output must keep flowing: if frames stop at ~6, Unity is not
     releasing, so check the event order.
   * `guest:` lines from Unity/FMOD about the VideoPlayer (prepare errors, `FmodVideoPlayerSound`).
3. On screen: the Prologue (black-brown with "1499" at 3 s). Wrong colours or a green picture mean the NV12 layout or
   plane order is off. Swap U/V in `to_nv12` or check `nv12-uv-offset`. On the speakers: the narration, in English or
   Japanese depending on the language setting.
4. At the end (185 s; skip with the game's skip button if it has one): `video: extractor end of data`, `decoder video:
   end of input ...`, then the cutscene that follows (as with the stub). If the clip never ends, check how Unity detects
   the end (output flag 4 vs durationUs).
5. Measure: FPS during the clip, CPU of the demux thread, FMOD underruns (`audio stats`).
6. Then set `kVideoDefaultOn = true` (the stub stays the fallback when no backend loads). Update CASTLEVANIA.md
   "Video", DEBUG-castlevania-sections.md, SWITCHES.md (`NX_VIDEO`, `NX_VIDEO_TRACE`, `NX_VIDEO_THREADS`) and the README
   with screenshots of the clip.
7. Android (S23): put `NX_VIDEO=1` and `NX_VIDEO_TRACE=1` in `config.txt`. Check the lines of section 9.4.

## 9. Android backend (NDK media, libmediandk)

### 9.1 Design

Same HLEs, same common logic; only the backend changes (`#if __ANDROID__`). Linked with `mediandk` (CMakeLists.txt,
`ANDROID` branch). Built for `ANDROID_PLATFORM=android-29` (`android/build_apk.sh`). Every NDK call used exists at
API 28 or lower: `AMediaFormat_getRect` and `AMediaCodec_getName` are 28, the rest 21. Format keys are spelled as
strings, because the `AMEDIAFORMAT_KEY_*` variables are newer API levels.

* **Demux.** `AMediaExtractor` cannot read through the guest reader directly. Both custom sources
  (`AMediaDataSource` readAt, and the framework's own cache) may be called on media threads that are not guest
  threads, and a guest call needs the calling thread's guest CPU. So `exb_open` copies the clip through the guest
  reader (1 MB chunks, on Unity's open thread) into a `memfd` (`syscall(__NR_memfd_create)`, because bionic's wrapper is
  API 30) and calls `AMediaExtractor_setDataSourceFd`. Track info comes from `AMediaExtractor_getTrackFormat` (mime,
  durationUs, bitrate, width/height/frame-rate, channel-count/sample-rate, language). `next` reads the current sample
  (`getSampleTrackIndex/Time/Flags`), `copy` is `readSampleData` into the decoder's input buffer, `drop` is `advance`,
  `seek` is `seekTo(PREVIOUS_SYNC)`. AMediaExtractor hands out H.264 in Annex-B with csd-0/csd-1 in the track format, so
  the track format goes straight to the codec.
* **Decode.** `AMediaCodec_createDecoderByType(mime)` and configure with the track format. For video it first asks for
  `color-format` 21 (YUV420SemiPlanar = NV12). A codec that refuses that is configured again without it. Then `start`.
  It runs synchronously in the same places as the FFmpeg path: `send` dequeues a codec input buffer (waiting up to
  ~200 ms and taking outputs meanwhile), copies, queues it with the pts; `eos` queues an empty buffer with
  `BUFFER_FLAG_END_OF_STREAM`.
* **Hardware latency.** Frames come out later than their input. So `drain` runs after every input and also in
  `ReleaseOutputBufferIndex`. It waits 5 ms (twice at most) only when more than 4 video or 8 audio inputs are in flight.
  At the end of the data it waits up to ~2 s for the end-of-stream output. Callbacks (`AMediaCodec_setAsyncNotifyCallback`)
  were not used: they arrive on codec threads, which cannot signal guest events.
* **Video output → NV12.** On `INFO_OUTPUT_FORMAT_CHANGED` it reads `width`, `height`, `stride`, `slice-height`,
  `color-format`, `crop` (a rect) and `pcm-encoding`, and logs the whole format once. Each buffer is copied to tight NV12
  of the crop rectangle (Unity's layout):
  * semi-planar (21 / flexible / vendor formats): Y rows at `(top + r) * stride + left`, UV at `stride * slice-height`.
    For Qualcomm's `0x7FA30C04` (`YUV420PackedSemiPlanar32m`, Venus) it rounds up to 4096.
  * planar (19, 20): U at `stride * slice`, V at `+ stride/2 * slice/2`, both interleaved into UV.
  * A buffer smaller than its layout implies is dropped, with up to 4 log lines naming colour, size, stride and slice.
* **Audio output.** PCM16 as is. With `pcm-encoding` 4 (float) it is clamped to 16 bits. Channel count and rate come
  from the output format.

### 9.2 Checks done (static)

* NDK r28 clang, `--target=aarch64-linux-android29` and `android30`, `-fsyntax-only` with the repo's include paths:
  `video_libmovie.cpp` and `video_stub.cpp` (demo and full) compile. An `-O2 -c` object with `-Wunguarded-availability`
  has no warnings, and every undefined `AMedia*` symbol is in libmediandk.
* The desktop path, after the refactor into backends: harness again, NV12 frame 90 **byte-identical** to
  `ffmpeg -ss 2.95 -f rawvideo -pix_fmt nv12`. End of data, EOS outputs and ASan/UBSan are clean, as before.

### 9.3 Risks (Android)

| Item | Risk |
|---|---|
| Opening a clip | the whole clip goes through Unity's reader before playing: 144 MB for the Prologue (158 MB the largest), LZ4 decompression on Unity's media open thread. Expect ~1-2 s more "Preparing" on the S23 and that much shmem while the clip plays (freed at close). If it is too slow: read lazily (a host cache filled by the guest thread as the demuxer asks, with the extractor told to wait), or a pass-through `AMediaDataSource` once it is shown to be called on the guest thread |
| Colour format | the S23 (Snapdragon 8 Gen 2, Codec2 `c2.qti.avc.decoder`) usually honours 21 in byte-buffer mode, or reports flexible/Venus. If the picture is green or sheared, read the logged format and fix the plane offsets |
| Latency | if frames lag or Unity's queue starves, raise the in-flight limit or the waits in `decb_drain` |
| Two audio tracks | both may be selected; two AAC decoders (cheap; software `c2.android.aac.decoder`) |

### 9.4 What to look for in the first Android run

`video: libmovie answered on the host (Android NDK media)`, then `video: clip copied to a memfd: 144082133 of 144082133
bytes in N ms`, then `video: AMediaCodec decoder c2.qti.avc.decoder for video/avc` (and the aac one), then
`AMediaCodec output format: {...}` and `video: first decoded frame: color 0x.. (...), 1920x1088?, stride .., slice ..,
crop 0,0 1920x1080`. After that, the same items as section 8.

## 10. The full game (games/castlevania-full)

* **Same layer.** The same Unity (2022.3.62f2 string in main), the same libmovie (`NintendoSDK_movie-19_3_16` in its
  subsdk0), and **the same 25 `movie::` imports** (compared against the demo's list).
* **Same code, moved.** Unity's media code is the demo's moved by +0x3340: Extractor constructor at main+0x1271828,
  video Decoder at main+0x12701b0 (format 4, mode 1), audio Decoder at main+0x1270db4 (format 1, mode 1). The
  histogram of vtable-call offsets over the media range is identical to the demo's.
* **What changed in the full game.** `video_libmovie.cpp` only names main addresses in comments, so
  `games/castlevania-full/video_libmovie.cpp` just `#include`s the demo's file: one source, and CMake's FFmpeg include
  path applies to it because it is `${NX_GAME_DIR}/video_libmovie.cpp`. `games/castlevania-full/video_stub.cpp` (its
  own Update / OnPrepareCompleted / InvokeLoopPoint addresses, already adapted) got the same forwarding as the demo's.
  Nothing was left disabled.
* **Not checked.** Whether the full game's clip list or bundles differ, and the menu path to its videos.
