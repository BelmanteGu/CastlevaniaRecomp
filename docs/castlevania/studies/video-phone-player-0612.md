# Cutscenes on Android: the phone's own player (2026-12-06)

Full game (`games/castlevania-full`, update v131072), native ARM64 mode on Android. Files:
[`video_stub.cpp`](../../../games/castlevania-full/video_stub.cpp),
[`GameActivity.java`](../../../android/castlevania/java/io/github/belmantegu/castlevaniarecomp/GameActivity.java),
[`game_activity_jni.cpp`](../../../android/castlevania/jni/game_activity_jni.cpp). Checked on the Galaxy A32: the
Prologue plays smoothly with sound, the game goes on at its end, B skips it.

## What was wrong

Three problems, one per way of playing the clips:

| Mode | What happened on the A32 |
|---|---|
| stub (the default): no decoder, the game is told the clip played after 1.5 s | black screen with "Skip (B)", then the game **closed** at the clip's end (New Game, the Prologue) |
| `NX_VIDEO=1`: libmovie answered on the host, AMediaCodec decoding into Unity | picture, but stuttering (Unity seeked ahead every second: the synchronous decode on the guest thread could not keep up), and the process reached ~3.1 GB (1.75 GB RSS + 1.4 GB swap) and was killed by lmkd |

### The crash at the clip's end

`FmodVideoPlayerSound.VideoEnded` (`main+0x1D082A0`), a `loopPointReached` listener, reads `mProvider` (`+0x28`, the
clip's `AudioSampleProvider`). It is set by `Prepared`, which runs only when Unity really prepares the clip; with the
stub it is null and `VideoEnded` throws a `NullReferenceException`. Unity catches such exceptions in
`Runtime::Invoke`, but in native mode a host frame sat between the throw and that catch (the backtrace had a host
return address between `Runtime::Invoke` and the invoker): the SDK's unwinder cannot walk host frames, so the throw
ended in `std::terminate` (`svcBreak(80000007)` from `__cxa_throw`).

How it was found: the backtrace's guest frames resolved against `dump.cs` (`main+0x1d08378` is inside
`FmodVideoPlayerSound.VideoEnded`).

Fix: `VideoEnded` is hooked and skipped when `mProvider` is null (nothing was prepared, nothing to end).

## The fix: the clip is shown by the phone

The game's clips are plain MP4 files (H.264 + AAC) inside an Addressables bundle. The runtime copies the clip out
once; Android's `MediaPlayer` plays it over the game; the game is told when it ended.

1. **Copy the clip.** The stub's stand-in `movie::Extractor` vtable has every entry failing; slot `+0x78`
   (`SetDataSource(ClientStreamReader* reader, const char* path)`) now first copies the clip through Unity's reader
   (reader vtable: `+0x10` `Open(path, void** handle)`, `+0x18` `ReadAt(handle, offset, buffer, size)`, `+0x20`
   `Close(handle)`, `+0x28` `GetSize(handle, int64*)`) to `<data>/video/clip_<size>.mp4`, then fails as before (Unity
   makes no decoder, nothing is decoded in the game). The path is the same for every clip (`archive:/CAB-.../...resource`);
   the reader opens one clip of it, so the size names the file. 72 MB in ~1 s on the A32, done once per clip.
2. **Ask the phone.** `VideoController.Update` (`main+0x1F46830`, already hooked by the stub) sees the controller
   reach Playing (`+0x8c` = 2). Instead of the 1.5 s timer it posts a request (`id`, file).
   `GameActivity` polls `nativeVideoPoll()` every 150 ms; `"play <id> <file>"` makes it put a black `FrameLayout` with
   a `TextureView` at the bottom of its overlay window (under the touch controls) and play the file with
   `MediaPlayer` (aspect kept, letterboxed). A `SurfaceView` / `VideoView` would not show in that translucent overlay
   window: `TextureView` draws inside it.
3. **Tell the game.** On completion (or a `MediaPlayer` error) Java calls `nativeVideoDone(id)`; the next `Update`
   calls `VideoPlayer.InvokeLoopPointReachedCallback_Internal(player)` (`main+0x5130060`), the game's own end-of-clip
   path (`OnVideoFinished` -> `CloseVideo`).
4. **Skip.** The game's Skip prompt is under the phone's picture and never reacted (its UI calls `TrySkipVideo`).
   While the phone plays, the hook reads the pad (`plat::read_pad`): B, pressed after being released, calls
   `VideoController.ForceSkipVideo` (`main+0x1F46B60` -> `CloseVideo`). When the state leaves Playing (Skip, or the
   game closing the clip itself), the request is dropped and the next poll returns nothing: Java stops and removes
   the player.

Details that mattered:

- **The copy runs on Unity's own thread and takes ~1 s**, while the controller already reaches Playing: the first
  version fell back to the timer and the clip was skipped. The hook now waits while a copy is in progress (up to 5 s)
  before deciding.
- **The Java side may be absent** (the PC build, an old library): the request is made only when `nativeVideoPoll` was
  called in the last 2 s, and a request nobody picks up within 3 s falls back to the timer. The JNI entry points are
  weak in `game_activity_jni.cpp` (the demo's build has no player).
- `onPause` / `onResume` pause and resume the `MediaPlayer`.

Not used: `NX_VIDEO=1` (stays available, off by default). The game's own audio during the clip is the phone's: the
first audio track of the MP4 (English); the Japanese track is not selected.

## The game's clips

7 cutscenes, each at 1920x1080 and 1280x720 (`aa/Switch/a14d4be7...bundle` and `aa/Switch/b07c0934...bundle`). The
phone (handheld mode) plays the 720p ones:

| Clip | Length | 720p size |
|---|---|---|
| `RW_CT01_Prologue` (New Game) | 3:05 | 71.9 MB |
| `RW_CT02_DraculaCastle` | 1:38 | 41.4 MB |
| `RW_CT03_DraculaRessurection` | 1:40 | 45.9 MB |
| `RW_CT04_SelfArcanum` | 1:31 | 41.4 MB |
| `RW_CT05_BadEnding` | 1:23 | 38.2 MB |
| `RW_CT06_NormalEnding` | 2:26 | 65.2 MB |
| `RW_CT07_TrueEnding` | 2:41 | 77.1 MB |

Listed with UnityPy (`VideoClip` objects, `m_ExternalResources`). Only the Prologue was checked on a device; the
others go through the same `VideoController`.

## Porting it to another Unity game (Shinobi)

ShinobiRecomp's `games/shinobi/video_stub.cpp` is the earlier form of this stub: every Extractor virtual fails, the
clip is reported unplayable and the game goes on without it. What carries over as is:

- the Extractor vtable slot `+0x78` copying the clip (`export_clip` in `video_stub.cpp`): it only uses Unity's
  `ClientStreamReader`, the same in every Unity 2022 Switch build with libmovie;
- the Java player (`pollVideo` / `startVideo` / `fitVideo` / `videoEnded` / `removeVideo` in `GameActivity`) and the two
  JNI calls.

What is game-specific and has to be found in that game's `dump.cs`:

- **who waits for the clip and how it learns the end.** Castlevania's `VideoController` keeps a state at `+0x8c`
  and ends on `loopPointReached`; another game may poll `VideoPlayer.isPlaying`, wait on `prepareCompleted`, or give
  up when the clip fails to prepare (Shinobi today: the failure itself lets the game go on). The hook must hold the
  game in "playing" while the phone plays, then raise the event that game waits for;
- **the skip path** (Castlevania: `ForceSkipVideo`);
- **listeners that assume a prepared clip** (Castlevania: `FmodVideoPlayerSound.VideoEnded`). In native mode any
  managed exception thrown under a hooked function's host frame is fatal: hook these and skip them when the clip was
  never prepared.
