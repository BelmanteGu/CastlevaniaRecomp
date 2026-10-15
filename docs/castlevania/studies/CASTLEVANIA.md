# Castlevania: Belmont's Curse Demo (Unity 2022.3 IL2CPP, NVN 19.3.16): what it is made of and how it boots here

Title ID 0100D1D027E96000. Everything derived from the game stays in `private/castlevania/` (never committed). Branch
`feat/castlevania`, worked in the git worktree `SwitchGamesRecomp-castlevania` (the main tree of `feat/odyssey` was dirty with
another session's work).

## Modules

| Module | Base | Functions | Instructions | Notes |
|---|---|---|---|---|
| `main` | 0x40_0000_0000 | 401,009 | 20.7 M | Unity player + IL2CPP game code + Burst + FMOD; 116 MB image |
| `sdk` | 0x40_1000_0000 | 40,111 | 1.65 M | nnSdk 19.3 and the NVN 19.3.16 driver |
| `subsdk0` | 0x40_2000_0000 | 14,172 | 0.90 M | `nvnBootstrapLoader`, `nvnDeviceGetProcAddress` only (not a driver) |

`main.npdm`: system resource size 16 MiB (VAMM enabled), main thread stack 1 MiB.
Recompile (private venv, one module at a time; `main` takes ~9 min and ~5 GB):

```powershell
private\venv\Scripts\python.exe -m recomp private\castlevania\exefs\sdk     private\castlevania\gen\sdk     --name sdk     --base 0x4010000000
private\venv\Scripts\python.exe -m recomp private\castlevania\exefs\subsdk0 private\castlevania\gen\subsdk0 --name subsdk0 --base 0x4020000000
private\venv\Scripts\python.exe -m recomp private\castlevania\exefs\main    private\castlevania\gen\main    --name main    --base 0x4000000000
```

## Build and run

```powershell
. .\dev.ps1
cmake -S . -B private\castlevania\build -G Ninja -DNX_GAME=castlevania -DCMAKE_BUILD_TYPE=Release -DCMAKE_C_COMPILER=clang-cl -DCMAKE_CXX_COMPILER=clang-cl
ninja -C private\castlevania\build -j6 castlevania      # ~35 min cold (1,792 translation units), minutes incremental
.\tools\run_castlevania.ps1 -Seconds 60 -Window           # log in private\castlevania\nx.log
.\tools\shot_castlevania.ps1 -At 50 -Out private\castlevania\shot
```

`private/castlevania/{exefs,romfs,analysis}` are junctions to `CastlevaniaAndroid\private\switch\`, and
`extract\romfs` points at the romfs (the runtime reads `<root>\extract\romfs`). `private\{tools,keys,venv,third_party}`
are junctions to the main checkout's. Extra Python packages for the tests (unicorn) and for reading Unity bundles (UnityPy)
live in `private/castlevania/pylib` (`PYTHONPATH`), never in the shared venv.

## What differs from Wonder / Odyssey (and where it is handled)

| Difference | Fix |
|---|---|
| Instructions the earlier games never used: `sqshl`, `sqrshl`, `sqabs`, `saddlv`, `bfc`, `umnegl`, `csdb`, `stg`, `sli`, `sri`, `addhn(2)`, `raddhn(2)`, vector `rbit` | `recomp/emit_sat.py`, `emit_int.py` (+ `nx::sqshl`, `nx::sqabs` in cpu.h); difftest clean |
| A jump table whose target lies in another function (IL2CPP) emitted `goto` to an undeclared label | `recomp/emit.py`: such targets fall to the default (indirect call) |
| Relocations are packed with `DT_RELR` (tag 36): the NSO has 625k RELATIVE relocations that the loader never saw (pointers in the data segment stayed module-relative, e.g. `lm`'s port name) | `recomp/nso.py` |
| `svcGetInfo` types 24 (free thread count) and 28 (alias region extra size, firmware 18+) | `svc_process.cpp` |
| NVN format table at sdk+0xb8b7d0, 0x30 bytes per entry (found by scanning for the R8 entry) | `games/castlevania/game.cpp` |

## Inherited bug in the base commit

`c0c80e4` (HEAD of `feat/odyssey` when the worktree was cut) contained half-applied edits of `nvn_state.cpp`, `nvn_draw.cpp`
and an include of a missing `nvn_fsr.h` in `nvn_vk.cpp` (misplaced `BindVertexAttribState`, `thread_local` after the loop,
the draw-profile block inside `draw`). They do not compile; fixed here in separate commits (the other session's tree has them
fixed). The same fix is needed on `feat/odyssey`.

## Progress log

### Session 1 (2026-10-05)

Recompiled all three modules, built, first boot reached `nn::init::Start`; see PROGRESS.md for the running list.

### Session 2 rendering (2026-10-06)

Gamma fixed (sRGB swapchain, see DEBUG-2 'dark image'). Loading/Settings UI garbled: open, the exact next tests are at the end of that DEBUG-2 entry.

## Exceptions (2026-10-06)

The game throws managed (IL2CPP) exceptions that the engine catches in `il2cpp_runtime_invoke`; the sdk's libunwind cannot unwind the
lifted code, so the first one (`NullReferenceException` in `HUDSetImagesParameters.Start`, a null in the shipped data) was FATAL
(`castlevania-studies/abort-0610.md`). Option "D+" covers the common case without a C++ unwinder:

* `games/castlevania/managed_exceptions.cpp`: `main+0x558490` (`Runtime::Invoke(method, obj, params, Il2CppException** exc)`) is wrapped;
  when `exc != 0` it saves x19-x30, sp and v8-v15 and runs the real body (`main_00558490_orig`) inside a host `try`. `__cxa_throw` is an
  HLE: with such a frame active on the thread it throws a host `GuestThrow` (the host stack mirrors the guest call chain, as for
  setjmp/longjmp), the wrapper restores the registers, stores the Il2CppException in `*exc`, returns null and logs
  `managed exception #N caught in il2cpp_runtime_invoke: <class>: <message>`.
* Without a frame (exc == 0 on every enclosing invoke, other threads, throws that are not an Il2CppExceptionWrapper) the real
  `__cxa_throw` runs as before (FATAL at the libunwind gap) and `exception #N thrown with no il2cpp_runtime_invoke catch frame` is logged.
* Recompiler: `--hook-wrap 0x558490` (new; like `--hook`, but the body is kept as `<fn>_orig` and the hook decides). Regenerate main
  with `... --name main --base 0x4000000000 --hook-wrap 0x558490` (9.5 min, 5 GB; only `code_106.cpp` and `table.cpp` changed, rebuild
  = 6 targets). A pre-wrap `gen/main` still builds: `nx_hook_main_00558490` would be undefined, so regenerate before building.
* `NX_NO_EXC_CAPTURE=1` disables it; `NX_WRAP_FRAMES=1` (with `NX_WRAP=<symbol>`) logs the guest frame chain of each wrapped call.

Limits: the `finally`/destructors of the skipped frames do not run (a C# `lock` inside them stays held; none observed yet, not counted);
a managed `try/catch` between the throw and the invoke is skipped instead of catching; throws on threads with no invoke frame still
abort. Wonder/Odyssey/Hades: unaffected (the file is in `games/castlevania`; the generic code changed only by the new `--hook-wrap`
option and a debug env var).

## Video (2026-10-06)

The opening cutscene is the Prologue clip `RW_CT01_Prologue_1920_1080.m4v` (185 s, 30 fps), inside the Addressables bundle
`20aa075f...` (733 MB). Caller: `VideoController.PlayVideo` registers `prepareCompleted` and `loopPointReached` (no `errorReceived`).
Unity's native player uses the SDK `libmovie`: the `Extractor` parses the container in software (3 tracks, works), then
`nn::movie::Decoder` starts ACodec/OMX threads that call `NvRmChannelOpen -> NvOsDrvOpen -> nv::IsCapableNoVsyncForDebug`, which
aborts because nvdrv is not emulated. A real decoder would need an nvdec/NvMM emulation; not attempted.

Stub (`games/castlevania/video_stub.cpp`; the clip is NOT decoded, no picture, no sound):

* `movie::Extractor::GetTrackCount` / `GetTrackConfiguration` are HLE'd to fail, so no Decoder is ever created.
* `VideoController.Update` (`main+0x1F66470`, called through the function table, hooked in `table[]`): in state 1 (Preparing) it calls the
  controller's `OnPrepareCompleted` closure (`main+0x1F66940`) itself (the `FmodVideoPlayerSound.Prepared` handler of the real
  `prepareCompleted` event is not called: it threw `InvalidOperationException`); after `NX_VIDEO_STUB_MS` (default 1500) in state 2
  (Playing) it calls `VideoPlayer.InvokeLoopPointReachedCallback_Internal` (`main+0x510BEC0`), which runs the game's own `CloseVideo`.
* Switches: `NX_NO_VIDEO_STUB=1` (off, aborts at the first clip), `NX_VIDEO_STUB_MS=<ms>`.
* Limits: `SequenceStepVideo` calls `Play` directly without the controller, so other clips may not be covered; no video audio.
* Result: 5 runs reach the engine cutscene (Paris on fire, Rose and Trevor, dialogue): `docs/media/castlevania/after-video-stub.png`.
* Wonder/Odyssey/Hades: untouched (file only linked into the castlevania target).

## Memory (2026-10-06)

See `castlevania-studies/memory-0610.md`. Summary: the cutscene leaked host heap through retained NVN command lists (Unity submits each
list once; the overlap rule cannot drop them), fixed by a 8,192-list safety-net limit for this game (`NX_KEEP_HANDLES`). Peak private
bytes 3.1-3.3 GB over 5 minutes (was 9+ GB at 150 s). The Boehm GC stays off (`GC_DONT_GC`; `NX_GC=1` works for 2 minutes but was not
validated for object lifetime). Diagnostics: the `memory:` line (30 s) shows commit per guest region and the Win32 heaps;
`NX_HEAP_TRACE=1` prints the top allocation sites; `NX_VK_MEMTRACE=1` the live Vulkan memory/objects; `tools/memrun.ps1 -Seconds N`
samples working set and private bytes.

## Sound (2026-10-06)

The user hears the game's audio: FMOD (inside `main`) mixes s16 stereo 48 kHz into `nn::audio` AudioOut buffers (SDK 19, not the
in-process AudioRenderer Wonder uses); `runtime/src/hle_audio.cpp` hands them to the platform device (XAudio2 on Windows) and paces
FMOD's mixer by the device clock (`NX_MUTE=1` uses timer pacing instead). The Prologue video has no sound because it is not decoded.

* Regeneration now also needs `--hook-wrap 0xd37234` (NX_DISPLAY_RES, see castlevania-studies/widescreen-0610.md): `... --hook-wrap 0x558490 0xd37234`.
