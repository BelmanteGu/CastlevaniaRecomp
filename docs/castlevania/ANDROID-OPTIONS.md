# Android launcher: the Options screen, option by option

The launcher (android/castlevania/java, recovered from the original APK) shows its options from
`Props.all()` (what each option is: key, values, default, where it is stored), `OptionsText` (the EN/PT titles and help)
and `OptionsModel` (tabs, rows, reading and writing). Three stores:

- **config.txt** (`<external files>/config.txt`, `AppFiles.configFile`): what the game reads. `platform_android.cpp`
  turns every `NX_*` line into an environment variable (`setenv(..., 0)`, line 646: the **first** line of a key wins),
  then the APK's `assets/variant.txt` (same rule: only keys config.txt did not set), then `NX_HANDHELD=1` if still unset
  (line 668). Keys without `NX_` are read with `plat::setting(key)` (line 268, also first match).
  `GameConfig.set` replaces the first line of a key and removes any later duplicate, so the launcher and the runtime
  agree on which line counts.
- **app.txt** (`<files>/app.txt`): launcher-only settings (language, FPS counter, links, the touch layout).
- **layout**: the touch layout, serialized into app.txt (`layout=`) and sent to the runtime by
  `GameActivity.sendLayout` (`nativeSetLayout`).

Writing a value equal to the option's default removes the line (the runtime's own default applies), except for
options marked *explicit* (`Prop.explicit`): their line is always written, and seeded when the Options screen opens and
config.txt lacks it, because the runtime's unset default differs from what the launcher shows. Changing an option
before the game data is imported now starts config.txt from the APK's default one (before, the import then skipped
its config.txt because a file already existed, losing `NX_AFFINITY=3` and the `NX_CASTLEVANIA_*` lines).

## The table

Status: **works** (end to end), **wired now** (was a dead switch, fixed in this change), **hidden** (no reader in the
runtime: removed from the screen, no dead switch). The runtime build with the `NX_MUTE` change needs the lib step
(`tools/build_castlevania_apk.sh lib apk`); everything else is launcher-side or already in the current lib.

### Image

| Option | Key (store) | Values (default **bold**) | Read by | Effect | Status |
|---|---|---|---|---|---|
| Console mode / Modo do console (new, restarts) | `NX_HANDHELD` (config, explicit) | **1 handheld (720p)**, 0 docked/TV (1080p) | runtime/src/svc_am.cpp:59, svc_misc.cpp:73 (default set at platform_android.cpp:668 only when no line) | GetOperationMode / GetPerformanceMode / GetDefaultDisplayResolution: the game renders for 1280x720 or 1920x1080 | **new, works** |
| Internal resolution | `render_height` (config) | **unset: the console mode's own**, 540, 720, 900, 1080 | games/castlevania-full/display_size.cpp:97 | every 16:9 size the game names becomes one target of that height (width from the phone's aspect) | works (default was "720 (default)", true only in handheld: now "console mode's own") |
| Scene scale | `scene_scale` (config) | **game's own (0.7)**, 0.5..1.0 | games/castlevania-full/scene_scale.cpp:72 | URP render scale of the 3D scene | works |
| FSR 1 | `fsr` (config) | **0**, 1 | runtime/src/nvn/nvn_aa.cpp:80 (`opt`: NX_FSR or the key) | EASU + RCAS on the scene before the UI | works |
| FSR sharpness (shown when FSR is on) | `fsr_sharpness` (config) | **0.25**, 0, 0.5, 1, 2, off | nvn_aa.cpp:84-86 | RCAS stops (off: no RCAS) | works |
| FXAA | `fxaa` (config) | **0** (was shown as On: the runtime default is off), 1 | nvn_aa.cpp:79 | FXAA 3.11 on the scene | **fixed**: default and help ("Off by default") now match the runtime |
| Screen size told to the game (advanced) | `NX_DISPLAY_RES` (config) | **auto (phone's aspect)**, 0 (16:9), 1920x1080, 2560x1080 | display_size.cpp:83 (env), :84 | the size table the game sees (widescreen) | works |
| Window scale (advanced) | `render_scale` (config) | **GPU default**, 0.5, 0.67, 0.75, 1 | runtime/src/platform_android.cpp:318 | the swapchain/window size against the screen | works |

### Performance

| Option | Key | Values | Read by | Effect | Status |
|---|---|---|---|---|---|
| Frame rate limit | `NX_FPS_CAP` (was `fps_cap`, read by nobody) | **no limit**, 30, 40, 45, 60 | runtime/src/nvn/nvn_queue.cpp:391, perf_hint.cpp:124 | fixed present period; ADPF target | **wired now** (key renamed) |
| GPU submits in flight | `NX_PIPELINED` (explicit) | 0, **2**, 3, 4 | runtime/src/nvn/nvn_frames.cpp:306 | pipelined fences, that many submits in flight | **fixed**: choosing 2 removed the line and unset is *synchronous* on Android; now always written (and the reset writes 2) |
| GPU turbo | `NX_GPU_TURBO` | **0** (was shown as On: the runtime default is off), 1 | runtime/src/perf_hint.cpp:79 | KGSL power control off (Adreno at top clock) | **fixed** default |
| Memory limit | `NX_MEM_LIMIT_GB` | **60% of RAM**, 3, 3.5, 4, 5, 6 | runtime/src/memguard_android.cpp:75 | the guard ends the game past it | works |
| CPU cores (advanced) | `NX_AFFINITY` | 0, 1, 2, **3** | runtime/src/frame_stats.cpp:90 (unset = 3 for Castlevania) | thread placement on the clusters | works |
| Draws per submitted part (advanced) | `NX_SUBMIT_CHUNK_DRAWS` | 0, **150**, 400 | nvn_frames.cpp:350 (unset = 150 on Android) | early partial submits | works |
| Pipeline cache (advanced) | `NX_PIPELINE_CACHE` | **on (no line)**, 0 | runtime/src/nvn/nvn_pipeline_cache.cpp:30 | VkPipelineCache on disk | works |
| Swapchain images | `swapchain_images` | 2-5 | nobody (nvn_vk.cpp:314 asks for 3, fixed) | - | **hidden** |
| Barriers between parts | `chunk_barriers` | full/light/none | nobody | - | **hidden** |

### Controls

| Option | Store | Read by | Effect | Status |
|---|---|---|---|---|
| On-screen buttons | layout `visible` | ControlLayout.java (serialize `g=`), GameActivity.sendLayout -> nativeSetLayout; ControlsView.java:240 | hides the buttons (menu button stays) | works |
| Buttons opacity / size (sliders) | layout `globalOpacity` / `globalSize` | ControlLayout.java:84-88 | every button | works |
| Edit the buttons / Left-handed / Restore layout | actions | LayoutEditorActivity, ControlLayout.mirror / resetAll | - | works |
| Button drawing (advanced) | `controls` (config) | GameActivity.java:68 | Java art or the runtime's circles | works |

### GPU driver (Qualcomm only)

Driver in use / Download / Import (.zip) / Test / This phone: actions (DriverUi, DriverDownloadUi, DriverStore,
DriverProbe). Launcher-side, not changed here: works (disabled with a reason when DriverUi.unavailable says so).

### Sound

| Option | Key | Read by | Effect | Status |
|---|---|---|---|---|
| Mute | `NX_MUTE` (config) | runtime/src/platform_android_audio.cpp:92 (`audio_open`) | no AAudio stream; hle_audio.cpp paces with a timer (as on PC) | **wired now** in the runtime (Android only read it on PC builds before); in effect from the next lib build |

### Data & files

Game data / Free space (info), Import, Delete the imported data, Clear the pipeline cache: actions in
OptionsActivity (import returns to the launcher, wipe deletes analysis/extract/spirv/index, clear deletes
`pipelines_*.bin`). Works.

### Diagnostics

| Option | Key | Read by | Effect | Status |
|---|---|---|---|---|
| FPS counter | `fps_mode` (app) | GameActivity.java:141 -> FpsOverlay | off / simple / full overlay | works (its size line now shows 1080 when docked and no render_height) |
| Counter position | `fps_pos` (app) | GameActivity.java:153 | top left / right | works |
| Present timings, Frame percentiles, Replay stages, Acquire log | `present_breakdown`, `frame_pctl`, `replay_stages`, `acquire_log` | nobody (no such reader in runtime/ or games/) | - | **hidden** |
| Report, Save diagnostics, Logs, Share/Delete a report, Reports permission | actions | Diagnostics, FeedbackFlow | - | works (feedback rows only when FeedbackFlow.available()) |

### About

| Option | Key | Read by | Status |
|---|---|---|---|
| App language | `lang` (app) | Settings.applyLanguage (Settings.java:59), applied at once | works |
| Advanced options | `ui_advanced` (app) | OptionsModel (rows marked advanced) | works |
| Update channels online | `online_channels` (app) | Settings.java:24 -> HomeChannels.java:83 | works |
| Confirm before opening links | `confirm_links` (app) | Settings.java:28 -> HomeChannels.java:78 | works |
| Version, Build, Credits, channels, Licenses | info / actions | OptionsActivity | works |

Summary: every row of every tab checked; 1 new (console mode); wired now: frame rate limit (key), mute (runtime); fixed defaults that
lied: FXAA, GPU turbo, GPU submits (pipelined), internal resolution; hidden: swapchain images, chunk barriers, present
timings, frame percentiles, replay stages, acquire log.

## Console mode and the precedence rule

`NX_HANDHELD` is decided by config.txt alone: the option writes `NX_HANDHELD=1` or `=0` explicitly (the import's
default config.txt already has `NX_HANDHELD=1`; a config without the line gets it when Options opens). config.txt is
read before variant.txt and `setenv(..., 0)` never overwrites, so neither variant.txt nor the runtime's fallback
(`setenv("NX_HANDHELD", "1", 0)`) can override the menu. Do not add a second `NX_HANDHELD` line by hand: the first one
wins in both the runtime and the launcher (which removes later duplicates when it writes).

## The other fixes in this change

- **Icons and fonts missing**: the build renames the application id (`--rename-manifest-package`
  io.github.belmantegu.castlevaniarecomp.full) but the resource table keeps the manifest's package
  (io.github.belmantegu.castlevaniarecomp). `getIdentifier(name, type, getPackageName())` matches on the table's
  package name, so every lookup returned 0: no Lucide icon (`ds_ic_*` drawables: the empty squares) and no Anton/Barlow
  fonts (the system fallback is much wider, which is most of why the tab texts were cut). `DsKit.resId` takes the
  table's name from the launcher icon's resource (`getResourcePackageName(applicationInfo.icon)`), with getPackageName
  as the fallback; DsKit.icon, DsKit.font and HomeChannels use it. There are no inlined `0x7f...` resource ids in the
  sources (checked: none).
- **Tab column cut / "Som" bigger**: the column was a fixed 19 cq and each label was shrunk on its own (up to 6 x 8%)
  and then clipped, so short labels kept the full size. `DsLayout.SideNav` now sizes itself to the longest label
  (19..26 cq, plus the display cutout, which used to eat into the fixed width), draws every label at one common size,
  wraps a label in two lines at a space when needed, and shrinks the brand to fit. With the fonts loaded, on 2340x1080
  and 2712x1220 the column is about 22 cq and every EN/PT label fits in one line at full size.
- **Controller navigation**: the decompiled `OptionsModel.nav` returned MOVED for every key (A did nothing on a row,
  B never closed). Now: A on a row toggles, steps or opens it; Left/Right step a choice or slider (Left on any other
  row goes back to the tabs); B leaves the rows, then closes the screen.
