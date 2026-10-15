# DEBUG-2 sections about Castlevania (excerpt)

## Android bring-up (2026-09-30, evening; branch `feat/android-wonder`)

78. **First run on a phone: the alias region collided with Android's zygote.**
    - Device: Galaxy S23 (SM-S911B, Snapdragon 8 Gen 2, Adreno 740, 8 GB, Android 16).
    - The app died at start with `FATAL: cannot reserve alias at 5800000000 (+1000000000): the range is in use`.
    - `/proc/<pid>/maps` showed `app_process64` (the zygote's executable, position independent) at
      0x5f_0972_b000. Android places it at random, from about 0x55_5555_0000 to 0x65_5555_0000, at every boot. So
      the old layout worked for Hades only by luck of the boot.
    - Fix: on Android the alias region (64 GiB) sits at 0x20_0000_0000, below the modules. Android keeps to the low
      4 GiB there (ART heap). The guest learns the region from svcGetInfo; `memory.cpp` marks the gap between the
      alias and the stack region inaccessible.
    - The second failure was the data folder. Files pushed by `adb` into `Android/data/<pkg>` belong to the shell
      user, and the app cannot read them. The data now goes to `Internal storage/Super Mario Bros. Wonder`, with
      all-files access granted by `appops set --uid <pkg> MANAGE_EXTERNAL_STORAGE allow`
      (`tools/wonder_push_android.sh`).
    - Result: the game runs on the S23. Adreno 740, Vulkan 1.3, MAILBOX, 2340x1080 swapchain, 40-60 fps at the
      title, tens of thousands of draws with none failed, and still running after a minute. The screen stays black
      (#79).

79. **Black screen on the phone: the NVN present path was Mac-only.** The picture renders (no failed draw), and
    `gpu_present` blitted it to the swapchain. Three things are wrong there on Android:
    - The swapchain format was hard-coded to `B8G8R8A8_UNORM`. Android surfaces offer RGBA, not BGRA; the format
      now comes from `vkGetPhysicalDeviceSurfaceFormatsKHR`.
    - `compositeAlpha` was hard-coded to OPAQUE, which an Android surface may not offer (INHERIT then takes the
      image's alpha as transparency). It is now chosen from the capabilities, and the picture's alpha is forced to 1.
    - The blit does not rotate. With the surface's `currentTransform` at 90° the compositor has to turn the image.
    - Fix: `nvn_present.cpp`, a render pass that samples the window texture. It rotates by `preTransform` (the
      swapchain made in the panel's own orientation), fits the picture with bars (16:9 on 19.5:9) and writes alpha
      1. It is on by default on Android; `NX_PRESENT_PASS=1` enables it elsewhere, `=0` restores the blit.
    - A new Android window (home, lock screen) now re-makes the surface and the swapchain (`window_generation`).
    - Check without a phone: `NX_PRESENT_TEST=1080x2340:90` renders the pass into an offscreen "display" in headless
      runs and dumps it. The title comes out turned 90° with bars, the same mapping as the Hades pass that is proven
      on the S23.
    - The on-device check is pending (the phone was disconnected).

80. **Adreno reads BC natively.** On the S23 no texture image failed to be made, and the game uploads BC1/BC4/BC5/
    BC7 from its first frames. Decision D1 (BC → ASTC on the Mac, ANDROID-PORT.md) is therefore for Mali phones
    only, not a blocker for Adreno.

81. **Touch controls for Wonder, drawn (A4).**
    - `touch_layout.cpp` holds a fixed layout: round buttons with A big at the bottom right, B, Y, X around it, and
      ZR, R, L, +, - along the top. It is hit-tested by `platform_android_input.cpp`.
    - The left half is a stick that appears where the thumb lands. Pushed past 85% it also holds Y (dash), so
      running and jumping need one thumb each.
    - The present pass draws the circles over the picture: translucent, brighter while held, with the stick under
      the thumb. They hide while a controller is in use.
    - Hades keeps its own zones.
    - `NX_OVERLAY_DEMO=1` draws the layout on the Mac for the self-test
      (`docs/media/wonder/41-android-touch-overlay-selftest.png`).
    - Also checked on the Mac: menus take short taps. Seven 0.15 s A presses go from the title to course 1-1. The
      "A held ~1 s" of 2026-09-29 is gone.

82. **The Android emulator is no use for rendering on the M1.** The emulator 34.2.16 selects SwiftShader (a CPU
    Vulkan) whatever the settings: `-no-window` forces it, and with a window, `ANDROID_EMU_VK_ICD` and the bundled
    MoltenVK ICD were ignored. Wonder boots on it, but no frame came in 11 minutes: every pipeline compiles on the
    CPU. It is kept for install and boot checks only (AVD `WonderTest`: 5 GB RAM, 16 GB disk). Rendering checks use
    `NX_PRESENT_TEST` on the Mac and the phone.

83. **Pipeline cache on disk (A3, also for the Mac).** (Superseded at the merge by the PC's cache, #73: see #89.)
    - Every session compiled every pipeline again: 672 over the scripted course on the Mac. That is a hitch at each
      new scene, and slower on Adreno.
    - `nvn_pipeline_cache.cpp` keeps a `VkPipelineCache` in `<data root>/cache/pipelines_<vendor>_<device>.bin`
      (10.5 MB on the M1). The header must match the device, or the cache starts over.
    - It is saved on a thread of its own every 32 new pipelines, and retried when the driver answers INCOMPLETE
      (MoltenVK did, twice, as the cache grew between the two calls).
    - Course 1-1 headless, two identical runs: 11 intervals under 55 fps without the cache, 5 with it.
    - `NX_PIPELINE_CACHE=0`: no cache.

84. **Android performance hints (ADPF, A5).**
    - `perf_hint.cpp`: the thread that replays NVN (`QueueSubmitCommands`) and the presenting one join an
      `APerformanceHint` session with a 16.7 ms target.
    - Each frame's work, from the end of the last present's pacing to the next present, is reported. The phone then
      raises clocks when a frame runs late instead of guessing from load.
    - Loaded with `dlsym` (Android 13+; older versions go without). `NX_ADPF=0`: off. It does nothing on the Mac and
      Windows.
    - The Mac regression is unchanged (course 1-1 at 60 fps). The effect on the S23 waits for the phone.

85. **BC decoded on the CPU for GPUs without BC (Mali; D1's fallback).**
    - `nvn_bc.cpp` decodes BC1-BC5 and BC7 at upload, after untiling. The image is created as RGBA8, R8 (BC4) or RG8
      (BC5), in UNORM, SNORM or sRGB as the BC format was. Views follow (`bc_view_format`). BC6H is not decoded.
    - It is on when the device has no `textureCompressionBC`. `NX_FORCE_BC_DECODE=1` forces it, to check it on the
      Mac.
    - The BC7 partition and anchor tables (2 and 3 subsets, 64 shapes each) were derived from Pillow's decoder,
      with blocks whose subsets decode to distinct colours (`tools/bc/derive.py`).
    - Against Pillow (`tools/bc/compare.py`), on 5,120 random blocks per format with all BC7 modes: a maximum
      difference of 0 on every format.
    - Course 1-1 with `NX_FORCE_BC_DECODE=1`: the same screens as native BC, 60 fps, a 3.95 GB peak.
    - The same comparison caught the exploded-mesh glitch (issue #43) in the *native* reference run. Huge brown
      triangles appeared near the pipe near the end of the course, so #43 is still open (DEBUG-2 #86).

86. **Exploded meshes after loading a pipeline cache (#83's first version).**
    - Of about twenty course runs today, one (w9r) drew the tree trunk as huge brown triangles. It stayed that way
      from frame 13200 to the end: a lasting state, not a one-frame race.
    - That run was the first to load a cache that had been saved while pipelines were being made: the first version
      read the cache on a thread of its own. MoltenVK could then serialise a half-updated cache, and a vertex shader
      loaded from it came out wrong.
    - Fix: the cache's contents are read on the replaying thread, under the GPU lock, where no pipeline is being made.
      Only the file is written on another thread. The file name changed (`pipelines2_*`), so a cache saved the old
      way is never loaded.
    - Check: three course runs in a row (a new cache, then loaded twice) are clean, 60 fps.
    - `tools/detect_explode.py` flags frames with large brown areas in the sky. It has known false positives (title,
      character select, the tree), so look at what it flags.
    - The exploded meshes of the user's recording (#43) predate the cache, and that issue stays open.

87. **Windowed 35-40 fps stretches (#51) no longer reproduce.**
    - Windowed course 1-1 runs on the scripted input, current build:
      - muted: 283 intervals, 2 under 50 fps;
      - with sound: 285 intervals, a 59.4 fps mean, 3 under 50 (scene changes).
    - The user's second play session (play5) was also at 60 nearly throughout.
    - The first session's stretches had a 13-15 ms fence wait, the GPU past its frame. Likely causes, not isolated:
      other load on the Mac then, and the pipelines compiled on the fly (the cache, #83, came later).
    - Closed; reopen with a log if it shows again.

88. **Independent review of the Android present path, and its fixes (before the phone test).** The review hunted for
    what MoltenVK tolerates and Adreno or Mali would not. Fixed:
    - **Descriptor set and overlay data per swapchain image.** They were written after acquire, but with MAILBOX an
      image can come back while the frame that last drew into it is still in flight (more so with 3+ submits in
      flight). They now come from the submit's slot (the descriptor pool and the upload ring, reset when the slot
      retires).
    - **SUBOPTIMAL compared the turned swapchain extent with the unturned currentExtent.** On a phone held sideways
      it re-made the swapchain at every present. It now compares with the currentExtent and transform the swapchain
      was made from.
    - **A failed present pass fell back to the blit on a pre-rotated, portrait swapchain:** a sideways picture. The
      swapchain is now made again upright for the blit.
    - **Swapchain destroyed while the pass's views and framebuffers still referenced its images.** They are released
      first.
    - Smaller fixes:
      - the swapchain extent is bounded by the surface's maximum (either orientation);
      - more than 8 swapchain images is logged (the present semaphores are 8);
      - the presenting thread joins the ADPF session.
    - Checked again on the Mac: the portrait self-test (`NX_PRESENT_TEST=1080x2340:90` with the touch layout) and a
      windowed run through the pass.
    - Left as is: a failed `begin()` right after acquire leaves the image unpresented (rare), and after
      `APP_CMD_TERM_WINDOW` the surface lives until the next window (the window is kept acquired).

89. **The Windows branch merged into the Android one (2026-10-01).** The two had been worked in parallel, the PC on
    Windows and the Mac on Android. Decisions:
    - **Entry numbers:** the PC's #68-#77 kept theirs, and Android's became #78-#88. References in code and docs
      were renumbered.
    - **Pipeline cache:** the PC's (#73) is kept, the Android one (#83) dropped. It lives in
      `<data root>/pipelines_<vendor>_<device>.bin` and is saved every 600 presents from `gpu_present`, under the
      GPU lock: the same safety #86 asked for. It also logs pipeline creation times.
    - **Texture decoders:** both are kept. The BC decoder (#85, for GPUs without BC: Mali) and the ASTC decoder (PC,
      for GPUs without ASTC: NVIDIA and Intel desktops) are complementary in `nvn_upload.cpp`.
    - **Present and frame dumps:** the PC's on-demand dump trigger is kept, plus the layout transition the present
      pass needs.
    - **Pipelined fences:** the PC's #76 makes submits synchronous by default off macOS, after exploded meshes in
      course 1-1 on Windows. **That includes Android.** The S23 test of 2026-09-30 ran pipelined, and the user saw
      graphics bugs and a low frame rate. `NX_PIPELINED=1` in `config.txt` turns pipelined fences back on, to compare.
    - Also from the PC, now on Android:
      - a barrier after every render pass (#71);
      - staging buffers of their own for big uploads (#72);
      - the integrated-GPU choice fix (#70);
      - the audio limiter pacing (#74);
      - on-demand frame dumps (#77);
      - the recompiler split into files under the line cap, same output.


## Castlevania: black menu, command lists erased by the usage clamp (2026-10-06; docs/nvn/castlevania-studies/black-render-0610.md)

* **Symptom.** Only the logo and dark buttons on black; 62-77% of submitted handles unknown, `43,977 dropped by overlap`,
  `192,766 draws recorded, 87,884 replayed`.
* **Cause.** Unity registers `nvnCommandBufferSetMemoryCallback` (never called by us) and records ~512 KB command memory
  per buffer. Our usage estimate is clamped at size-64, so after saturation every list of a buffer had the same region
  and erased the previous list (T3: `base 524224 == size-64`).
* **Fix.** `command_virt`, usage without clamp, used only for the region key; no region past the memory added; `memory_query`
  unchanged. Switches: `NX_CMD_ESTIMATE_OLD=1` (old rule), `NX_CMD_ESTIMATE_NEW=1` (new rule for any game), `NX_CMD_T3=1` (log
  the first 30 overlap drops). Default new only for `game::kInfo.id == "castlevania"`.
* **Result.** 0 unknown handles, 0 overlap drops, background + card panel + Start button render. Wonder/Odyssey/Hades: the old
  branch, not run again (pending). Open: the main thread hangs ~45 s in (`AcquireSemaphore`, `main+84e100`), same as before.



## Castlevania: dark image, sRGB window textures presented through a UNORM swapchain (2026-10-06)

* **Symptom.** Title far too dark: median luma 0.013 vs 0.127 on the PC reference (`private/castlevania/ref/pc-main-menu.png`),
  i.e. ours = ref^2.2 (the moon alone matched after the fix: 0.444 vs 0.448 mean luma).
* **Cause.** Unity (linear colour space) declares its three window textures `RGBA8_SRGB` (NVN 0x38 -> `VK_FORMAT_R8G8B8A8_SRGB`);
  the GPU encodes on write, so the stored bytes are right (the `NX_DUMP_FRAMES` dumps, raw bytes, have the PC's brightness: mean
  luma 0.19 vs 0.195). `gpu_present` blits that image into a `B8G8R8A8_UNORM` swapchain: `vkCmdBlitImage` decodes the sRGB source to
  linear and the UNORM destination stores it as is. Wonder's windows are UNORM images (sRGB comes from views, #29), so it never saw this.
* **Fix.** `nvn_vk.cpp make_surface`: swapchain `B8G8R8A8_SRGB` (or RGBA8) when the game is `castlevania`; `NX_SC_SRGB=1|0` forces it
  on/off for any game. The present pass (`present_pass_targets`) takes `g_sc_format`, so it follows.
* **Result.** Title median luma 0.013 -> 0.108 (ref 0.127), 90th percentile 0.30 -> 0.60 (ref 0.42; frame crops differ).
  `docs/media/castlevania/04-title-gamma-fixed.png`. Wonder/Odyssey/Hades: unchanged path (not run).
* **Open: loading screen / Settings UI (the 'exploded' frame, `03-...png`).** Not vertices: white blobs of broken SDF glyphs, a blurred
  white rectangle and two card fans. Eliminated: the `else if`/BRX translator bug (#18): none of the 5,385 + spirv_miss `.spv` has an
  unreachable block. Still open, in order: (1) `NX_TRACE_DRAWS` of the loading frame (its frames are 7 draws, `NX_FRAME_SIG=1`
  shows it; the draw number moves between runs, so trace from ~90% of a previous run's last `nvn draws: N total` with a large
  `NX_TRACE_COUNT` and read the LAST 7 `draw` lines; the traces so far, runs of 80k-140k draws, ended before it) and check the glyph FS
  texture format/swizzle (R8 atlas, #5) and `NX_TRACE_GLYPHS`; (2) the white rectangle is probably a sampled render target (`rt`,
  1344x756 intermediates exist): check its layout/clear; (3) compare with the Settings screen (same uGUI/TMP pipeline).
  Bats too fast and the user-crop (bridge/character) comparison: not measured (check ticks per present, dispatches per frame).


## Castlevania: FATAL after Loading, managed exception not caught (2026-10-06)

* **Symptom.** After New Game the process aborted (`FATAL: call into the middle of a function sdk+62a894`) at the first managed exception.
* **Cause.** `HUDSetImagesParameters.Start` raises a legitimate `NullReferenceException` (null in the data); the real console catches
  it in `il2cpp_runtime_invoke` (C++ catch); here the sdk libunwind cannot unwind lifted code (`abort-0610.md`).
* **Fix.** Wrapped invoke + HLE `__cxa_throw` throwing a host exception (`games/castlevania/managed_exceptions.cpp`, recompiler
  `--hook-wrap`); see CASTLEVANIA.md "Exceptions". Switches: `NX_NO_EXC_CAPTURE=1`, `NX_WRAP_FRAMES=1`.
* **Result (4 runs, 90-120 s, `NX_INPUT_SCRIPT=15:A:1;30:A:1;40:A:1;50:A:1;60:A:1`).** 2 captures per run (both NullReferenceException),
  no libunwind abort. The game goes on ~1 s and then aborts in a new place: `nn::movie::Decoder` (the Unity video player) creates ACodec
  threads and `NvRmChannelOpen -> NvOsDrvOpen -> nv::IsCapableNoVsyncForDebug` aborts (no nvdrv). Next blocker: the video (cf. the Odyssey
  movie stub), main frames `126da78 126c22c 1269774 1265b34 8b2e5c 8b3100 8b4358 d28760`.



## Castlevania: Unity VideoPlayer aborts in nn::movie (no nvdrv) (2026-10-06)

* **Symptom.** ~1 s after the managed-exception fix the process aborts: `nn::movie::Decoder` ACodec threads -> `NvRmChannelOpen ->
  NvOsDrvOpen -> nv::IsCapableNoVsyncForDebug`.
* **Cause.** The Prologue `.m4v` (185 s, bundle 733 MB) is played by `VideoController.PlayVideo` through libmovie; the decoder needs the
  hardware (nvdrv/NvMM), not emulated.
* **Fix.** `games/castlevania/video_stub.cpp` (Extractor HLE fails the track query; `VideoController.Update` hook raises
  prepareCompleted, then loopPointReached after 1.5 s). Details in CASTLEVANIA.md "Video". Switches `NX_NO_VIDEO_STUB=1`, `NX_VIDEO_STUB_MS`.
* **Result.** 5/5 runs reach the engine cutscene. Not decoded (no picture/sound); `SequenceStepVideo` path not covered.



## Castlevania: memory 2.4 -> 9 GB in the cutscene, command lists never dropped (2026-10-06)

* **Symptom.** Private bytes grew ~40 MB/s from the cutscene on (8-9.7 GB at 150 s; the 8 GB guard killed the run). The Boehm GC being
  off was the suspect.
* **Cause.** Not the guest (Unity heap flat at ~1.4 GB) nor the GPU (Vulkan device memory ~420 MB flat): the host default heap.
  `NX_HEAP_TRACE=1` pinned it on `nvn::record` (the command-list recorder): `nvn: handles: N live ... 0 dropped by overlap ... 0 by the
  safety net`. Unity re-records ~100-300 lists a frame and submits each once; with the virtual usage estimate (Castlevania's black-render
  fix) a list past the added memory has no region, so the overlap rule never drops anything, and the safety net (262,144 lists) only
  runs after 8 GB. ~25 KB per list.
* **Fix.** `nvn_cmd.cpp keep_handles()`: 8,192 live lists for `castlevania` (`NX_KEEP_HANDLES=<n>` overrides; other games unchanged).
* **Result.** Flat 3.0-3.3 GB for 300 s (headless and windowed), 0 unknown handles, cutscene renders. Details, the category table and
  the diagnostics (`NX_HEAP_TRACE`, `NX_VK_MEMTRACE`, `memory:` commit/heap lines, `tools/memrun.ps1`):
  `castlevania-studies/memory-0610.md`. GC: `NX_GC=1` ran 120 s without a crash and freed ~290 MB of guest heap, not needed for 4 GB.



## Castlevania: cutscene water without reflection, 7 shaders without SPIR-V (2026-10-06)

* **Symptom.** Water left of the pier is flat dark purple with black wave bands (the PC water reflects the burning city).
* **Findings.** `castlevania-studies/visual-cutscene-0610.md`: (1) 7 shaders had no `.spv` (prefix aliases, one skipped draw per frame): translated
  offline from `NX_DUMP_SHADER_MISSES` dumps, fixed in private data; (2) PC oracle (RenderDoc, `tools/rdc_dump.py`): the water is
  `VFX_RW_Water` sampling `_REFTEXP`, a RGBA16F 1920x1080 planar-reflection pass of ~1,500 draws that never exists on our side (no RGBA16F
  target; 9 render targets, 45 MB): the water is drawn without the reflection. Decisive tests listed there (Switch material keywords; device
  capability answers); (3) the snapshot's SUSPECTS classified: R8 no-swizzle, sampled-before-written R32F depth, all-zero dummy LUTs are false
  positives or by design.
* **Switch.** `NX_SNAPSHOT_STEP_FROM=<draw>` (first draw that gets a `step_NNN.png`; with `NX_SNAPSHOT_STEPS=<n>`; ~4-8 MB of memory per step, raise
  `NX_MEM_LIMIT_GB`).


## 2026-10-06 (water and dark boat): staging copies and device depth mode

* **Symptom.** Black wave bands, dark boat, zero-valued color/gradient textures versus Eden.
* **Causes.** CopyBufferToTexture was a tracing stub. Nonzero CPU staging data never reached
  RGBA8 textures. Separately, Castlevania selects depth mode 1 (zero to one), while our pipeline
  forced negativeOneToOne. Upload restoration alone retains black waves; correct depth removes them.
* **Fix.** nvn_buffer_texture.inl records bounded RGBA8 2D uploads for replay; nvn_trace.cpp enables
  them for Castlevania. nvn_pipeline.cpp uses the selected depth mode. Commits ffe1276, 899c06c,
  6dafbd9, 780fb2d, 4e38bda. No shaders regenerated or shared headers changed.
* **Switches.** NX_CASTLEVANIA_BUFFER_TEXTURE=0 and NX_CASTLEVANIA_DEPTH_MODE=0 disable each fix.
  Both default on only for Castlevania. NX_TRACE_BUFFER_TEXTURE and NX_SNAPSHOT_WATER_UNIFORMS
  are optional evidence collectors. Preserve other games' behavior.
* **Verification.** Five 120-second runs (8..12 cumulatively), no crash/hang or missing shaders.
  Final water_depth_fixed/snap_01 visibly lacks black bands. Four LUTs, one gradient atlas and
  water noise RGB exactly match Eden: python tools/water_oracle_compare.py <snapshot> <oracle>.
  Windows recorded peak commit 3.154 GiB. Texture-readiness/speed warnings remain; complete UI
  acceptance and all boat/gameplay shading are not certified. No further run beyond the limit.
* **Disproved prior explanation.** Eden has no PC-style RGBA16F reflection pass either, yet its
  water works. The former all-zero-dummy classification was wrong for these LUTs. Water is FS
  caf924601139abe8 (eight tiles); FS 20c3823d68491010 is Skybox. See water-0610.md for artifacts.


## 2026-10-06: dedicated replay doubles boat-dialogue performance

* PROVEN route comparison: inline replay median 29.25 FPS; separate replay 54.85;
  new default without overrides 55.90 (+91.1%). Four authorized 120-second NVIDIA runs.
* Fix 0744780: Castlevania replay_thread_default=true; NX_REPLAY_THREAD=0 restores inline.
  GPU submits remain synchronous: adding two in-flight submits gave only +0.85 FPS in one test.
* Final health: no crash/hang, missing shaders or unknown handles; peak commit 3.279 GiB.
  Snapshot: 773 draws, zero skipped, corrected water/dialogue retained. Texture warnings remain.
* Baseline full capture triggered the watchdog during 6.5-second readback, then recovered.
  Light captures avoid it; --before-capture excludes diagnostic pauses from performance metrics.
* Reproduce and limits: performance-0610.md. No stable-60/full-game or long-session race claim.


## 2026-10-06: Android/S23 package preparation

* Added the Castlevania NativeActivity manifest (2becc5a) and a non-overwriting APK packer
  (8d7be31). aapt2 validated the manifest/resources; all 88 Android runtime objects compiled.
* The complete first Android build still needs 1916 module objects and four links, exceeding
  the prior 150-step cap. Requested an explicit extension; no full build or usable APK yet.
* ADB reports no connected phone. Android rendering/FPS/memory and installation remain
  untested. Commands, data layout and evidence: castlevania-studies/android-s23-0610.md.



## 2026-10-07: S23 grey-screen stall, diagnostic APK

* Symptom (owner baseline): 60 FPS grey frame, uploads stop at 119.8 MB; cause UNKNOWN.
* PROVEN diagnostic gap: Android ignored NX_MUTE. e0b9559 adds opt-in timer pacing;
  without the switch the AAudio path is unchanged. This is not a proven stall fix.
* Built with VS Ninja -j2, packaged/signed/aligned and installed on SM-S911B/user 0.
  Device disconnected before test; owner requested APK delivery without the phone.
* Verify on phone: append NX_MUTE=1 to original config, check timer pacing in nx.log,
  uploads beyond 119.8 MB and visible logo/title; then restore original config.
* PC control reaches 469.8 MB uploads, opens subsequent bundles, captures managed
  exceptions and completes video events. Matching FMOD blocked stacks alone do not
  prove an audio stall. Evidence/commands: castlevania-studies/android-s23-0610.md.
* PC health after 200 seconds: 6,161,132 replayed draws, 57.1 FPS last; no crash,
  hang, missing shader or unknown handle. Existing texture warnings 168/6 remain.



## 2026-10-07: connected S23 stall controls

* Cause remains UNKNOWN. Muted timer pacing is confirmed but the foreground game
  remains grey at 60.1 FPS; AAudio fallback does not fix the stall. Original config
  restored after this test. The upload counter resets per report, not cumulative.
* NX_HANDHELD=0 is still handheld (presence check); the PC nevertheless progresses
  with NX_HANDHELD=1. Same scripted A-buttons reach Android but do not advance boot.
* Added Castlevania-only NX_CASTLEVANIA_INVOKE_TRACE (f2f315e), off by default,
  logging first methodPointer entry/completion. No generated code/header/CMake edit.
* PC 90-second diagnostic health: no crash/hang/missing shader, 858,497 replayed
  draws, last 56.0 FPS. Existing texture warnings remain (160/7).
* Phone disconnected before final invoke-log collection/config restoration; original
  nx.log is still on the phone. Reconnect to retrieve it, restore config.txt.bak,
  and force-stop the app. Four phone/three PC runs used. See android-s23-0610.md.


## 2026-10-08: 2D/UI geometry fixed (nvnCommandBufferCopyBufferToBuffer)

* Symptom: every 2D defect (loading screen text/icon, Settings lists, sprites) while 3D was right; TMP draw with repeated
  indices; the dynamic vertex buffer had the same md5 across runs.
* Cause: 
vnCommandBufferCopyBufferToBuffer fell into 	race_stub (log only). Unity writes dynamic UI/TMP/sprite
  geometry to a CPU staging ring and copies it into the real vertex/index buffer, so the buffer kept its first contents.
* Fix (92c2143, 
vn_trace.cpp, Castlevania only): read the source when recorded, replay as an ordered
  UpdateUniformBuffer write. Switch: NX_CASTLEVANIA_BUFFER_COPY=0 turns it off.
* Verify: loading screen shows the ornate artwork with LOADING and the icon at the bottom right; cutscene dialogue right;
  
vn_health.py clean (0 draws without program, 55 fps). The 'long wait' of thread 51 existed before.
* Open: Settings/Equipment/System rechecks, Evil Empire logo, Android build, GPU-written sources (VFX compute).
  See castlevania-studies/copybuffer-0610.md and playbook row 23.


## Castlevania widescreen (NX_DISPLAY_RES), 2026-10-08
Unity-Switch reads its size from the table main+0xD37234 plus three more places (window textures, backbuffer RenderSurface, size getters); all four are overridden by games/castlevania/display_size.cpp only with NX_DISPLAY_RES. 2340x1080 gives scene RT 1638x756 and a 2340x1080 frame. Details: docs/nvn/castlevania-studies/widescreen-0610.md.


## Castlevania FSR 1 and FXAA 3.11 (NX_FSR, NX_FXAA), 2026-10-08
* Symptom: the scene (1344x756) is stretched bilinearly to the 1920x1080 window texture and has no AA (MSAA 1x): blocky stair-steps.
* Cause (PROVEN, snap_01/snap_43): one CoreBlit draw (fs cc04943a2f30a966, with depth attached) does that copy and starts the UI pass.
* Fix: opt-in scene stage replacing that draw (FXAA 3.11 on the scene, EASU in place of the bilinear copy) and an RCAS stage in the present pass; code in nvn_fsr.inl / nvn_fxaa.inl, hooks nvn_draw.cpp. UI untouched.
* Switches: NX_FSR, NX_FXAA, NX_FSR_SCENE, NX_FSR_SHARPNESS, NX_FXAA_SUBPIX, NX_FSR_TIME (docs/nvn/SWITCHES.md). Study: castlevania-studies/fsr-aa-0610.md.
* Verify: `NX_FSR=1 NX_FXAA=1 NX_SNAPSHOT_AT=1200` and compare snap.png to a run without; health clean.
* Gotcha: the scene target is upside down against the window texture (flip in EASU constants). The CMake source list is explicit: new code goes in .inl files.
* Open: RCAS not measured or visible on the PC window (needs the present pass: Android or NX_PRESENT_TEST); FP16 not enabled.
