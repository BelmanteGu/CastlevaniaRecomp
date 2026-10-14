# Super Mario Odyssey: bringing it up again on the Mac

2026-10-14. The Odyssey work done on the Windows PC (source, generated code, runtime fixes) did not survive on this Mac
and was never pushed. What is left, and what this page rebuilds from it:

| Found | Where | Use |
|---|---|---|
| Data pack of the Android build | `~/Downloads/Mario/Super Mario Odyssey.zip` (6.2 GB) | `analysis/{main,sdk,subsdk0}.bin` (the modules' memory images), `extract/romfs`, 31,855 translated shaders in `spirv/`, `config.txt` |
| `spirv.zip` | `~/Downloads/Mario/` | the shaders alone |
| `odyssey.apk` (two builds, 05/10 and 14/10) | `~/Downloads`, `~/Downloads/Mario` | `libodyssey.so`: the recompiled game and runtime as they were, aarch64 Android. It cannot run on a Mac (Mach-O only), but it records the game info and the names of the runtime switches of the lost code |

**Not recovered:** the generated code and the runtime changes made for Odyssey. The 14/10 `libodyssey.so` has about 46
`NX_*` switches the current runtime lacks (`NX_FSR_*`, `NX_RACE_CHECK`, `NX_ADOPT_REAP`, `NX_NO_STABLE_POOL`,
`NX_NO_STALE_TOKEN`, `NX_ROBUST_UBO`, `NX_POKE_*`, `NX_SNAP_3D*`, ...): work from after the merge #59 of 2026-10-02.
If the Windows checkout still has it, push it; this page restores what the data allows.

## Method

1. **The NSO headers are gone, the images are not.** `analysis/<module>.bin` is the module's flat image (text | ro |
   data). `tools/flat_to_nso.py` rebuilds an uncompressed NSO from it: ro starts at the page of the lowest dynamic
   table, data at the first page holding a relocated pointer, bss from MOD0. On Wonder, whose real NSO is at hand, ro
   and data come out exactly and the code ends at the page boundary (the real text ends 0x780 earlier, padding).
2. **Game info** (from `libodyssey.so`): program id `0100000000010000`, no system resource (`main.npdm` +0x14 = 0),
   package `io.github.belmantegu.odysseyrecomp`, data in `private/odyssey`. `games/odyssey/game.cpp`.
3. **Modules:** `main` and `sdk` are recompiled (`--base 0x4000000000` and `0x4010000000`, as Wonder). `subsdk0` is
   Android's media stack (`nn::movie`: MediaCodec, AAC, VP9, 10,776 exports): the cutscene video player. The runtime
   leaves it unloaded (its imports resolve to logging stubs), as it does Wonder's subsdk0/1.

| Module | Image | FDEs | text / ro / data |
|---|---|---|---|
| main | 0x1e61400 | 74,181 | 0..0xbf2000 / ..0x1c4e000 / ..0x1e61400 |
| sdk | 0x9267e8 | 20,937 | 0..0x3df000 / ..0x8cd000 / ..0x9267e8 |
| subsdk0 | 0x598c28 | 9,850 | 0..0x2f5000 / ..0x55e000 / ..0x598c28 (not loaded) |

Recompiling `main` handled 3,130,878 instructions and `sdk` 1,014,303, none unhandled (68 s and 25 s).

## Run it

```sh
tools/odyssey_setup.sh              # extract, nso, gen, build (or one step: tools/odyssey_setup.sh gen)
NX_MEM_LIMIT_GB=6 private/odyssey/build/odyssey              # a window
NX_HEADLESS=1 NX_MUTE=1 NX_MEM_LIMIT_GB=6 NX_DUMP_FRAMES=300 private/odyssey/build/odyssey   # no window, frames in private/odyssey/frames
```

`extract` unzips ~6 GB; `gen` is about 2 minutes; `build` compiles the generated code (a few minutes here). The pack's
`config.txt` is the Android one: copy to `private/odyssey/config.txt` only what a Mac needs. `private/odyssey/fonts/
shared.ttf` is Wonder's system font (the pack has none).

## Bring-up log (2026-10-14, each step is one run and one fix)

Odyssey's SDK is older (NVN 53.13, SDK 3.x) than the one the runtime grew up on (SDK 16.2, NVN 55.15), so most of the
fixes are "this value was Wonder's".

| # | What stopped | Cause | Fix |
|---|---|---|---|
| 1 | call into `sdk+30` | `kDtInit = 0x30` is Wonder's; Odyssey's `DT_INIT` is 0x24 | `ModuleInfo::dt_init`, emitted by the generator (0 = the old 0x30) |
| 2 | crash in `nn::vi::SetLayerScalingMode` | the fake layer pointer is dereferenced | no-op HLE |
| 3 | `sead::Graphics::sInstance` null | the game requires NVN API 53.13 (`cmp w8, #0x35` / `#0xd`), the runtime answered 55.15 | per-game version in `nvnDeviceGetInteger` |
| 4 | access to `sdk+0xd34890` | the NVN format table is at a fixed SDK 16.2 address | `nvn_format_info.inc`: block size and bytes of the 0xd0 NVN formats (API facts), used when the game is not Wonder |
| 5 | call to address 0 | `nvnTextureBuilderGetPackagedTextureLayout` does not exist in NVN 53 | `driver()` returns 0 and logs once when the SDK driver lacks a proc |
| 6 | abort in `nn::settings::GetLanguageCode` | `set` service is a stub | `set`: language code `en-US`, region |
| 7 | crash in `nn::hid::InitializeDebugPad` | debug pad, touch screen, controller colour not covered | API-level answers (`hle_hid.cpp`) |
| 8 | crash in `nn::nfp::Initialize` | amiibo service | `hle_nfp.cpp`: no reader; `prepo` dropped |
| 9 | font engine `LoadFont` error 0x193 | Odyssey never calls `ScalableFontEngineHelper::Decode`: `nn::pl` itself returns the TrueType data | `hle_pl.cpp` returns the raw TTF unless the game is Wonder |
| 10 | main thread waits in `HardwareManager::AttachMemoryPool` | the in-process AudioRenderer is tied to SDK 16 addresses | `games/odyssey/audio.cpp`: pools report attached (1), silent for now |
| 11 | abort in `AcquireAudioDeviceSwitchNotification` | audio device functions | answered in `games/odyssey/audio.cpp` |
| 12 | presents did nothing: `window: 0 textures` | NVN 53 cannot read the window builder's textures back | `nvnWindowBuilderSetTextures` is seen by the runtime and the list kept |

After step 12 the game runs its frame loop at 60 fps with no crash, mounts the RomFS, creates the graphics, loads the
mode-select layouts and sound banks, and presents frames.

## Open

- **First frames are black.** Only a handful of full-screen draws are replayed in the first minutes: the game is still
  loading (see the file trace below). Next: let it run longer, then check what the first real draws sample.
- **Sound.** The in-process AudioRenderer needs Odyssey's own addresses: `ExecuteAudioRendererRendering` at sdk+188a00,
  the renderer's vtable at sdk+8e3238, `AudioRenderSystem::GetExecutionMode` / `GetRenderingDevice` (the render system
  is at `impl + 0x50` here, `+ 0x60` in SDK 16), and the DeviceSink layout. Then `games/odyssey/audio.cpp` goes.
- **Odyssey-specific code of the lost work** (the `NX_*` switches listed above) is unknown until it shows up in a run.
- **Android build** of Odyssey: not started (`games/odyssey/AndroidManifest.xml` and the Java home screen).
- Wonder's own build must be rebuilt and run once after these changes (`ModuleInfo` grew, `nn::pl` and the NVN format
  path are per-game now) before merging.

## Tools used

`tools/flat_to_nso.py` (NSO from a flat image), `tools/odyssey_setup.sh`, `NX_TRACE_FS=1`, `NX_TRACE_DRAWS=0
NX_TRACE_COUNT=n`, `sample <pid>` (where each thread waits), and, temporarily, instrumenting a few generated functions
to print their arguments and result (copy the generated file, rename the function `_impl`, wrap it; restore after).
