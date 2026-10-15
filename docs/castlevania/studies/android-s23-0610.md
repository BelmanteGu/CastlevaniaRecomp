# Castlevania Android/S23 preparation - 2026-10-06

Status: APK built/installed; Android grey-screen stall unresolved. See the 2026-10-07 entry below.

- games/castlevania/AndroidManifest.xml defines io.github.belmantegu.castlevaniarecomp,
  NativeActivity/libcastlevania, ARM64 deployment, Android 11 minimum and Vulkan 1.3.
  aapt2 resource compilation/link/badging succeeded in android_manifest_check under private/.
- NDK 28.2.13676358, API 30, c++_static, existing generated modules and unchanged CMakeLists.
  private/castlevania/ba contains 88 successfully compiled runtime objects, including staged
  texture copies, depth-mode selection, managed exceptions, video stub and Android platform.
  Remaining: 1916 module objects plus four library links. No game module was regenerated.
- The owner explicitly authorized the complete Android build after connecting the S23.
  VS Ninja is compiling the existing generated modules; no main regeneration is involved.
- tools/pack_castlevania_apk.ps1 checks ELF64/AArch64, strips the native library, packages
  assets/manifest, signs with the local Android debug key and verifies signature/alignment.
  It requires a new output directory and never replaces existing artifacts. Syntax checked;
  final packaging cannot run until libcastlevania.so is linked.
- After build approval, use VS Ninja directly for the Android target (not the Windows runner):

    & "C:/Program Files (x86)/Microsoft Visual Studio/2022/BuildTools/Common7/IDE/CommonExtensions/Microsoft/CMake/Ninja/ninja.exe" -C private/castlevania/ba -j2 castlevania
    powershell -NoProfile -ExecutionPolicy Bypass -File tools/pack_castlevania_apk.ps1 -Output private/castlevania/apk-s23-0610

- S23 connected later: SM-S911B, arm64-v8a, Android API 36, primary user 0, 45 GB free.
  Installation, boot, FPS, memory, touch controls and Adreno rendering remain UNKNOWN.
  Windows performance is not an Android performance claim.
- The Android runtime defaults to handheld mode and reads NX_* settings from config.txt.
  Castlevania's dedicated replay default and both water fixes are in this Android source build.
  Initial device config: NX_HANDHELD=1, NX_MEM_LIMIT_GB=5, NX_PIPELINED=0.
- Game data is separate from the APK: analysis/{main,sdk,subsdk0}.bin, extract/romfs and
  spirv belong under /storage/emulated/0/Castlevania Belmont's Curse Demo (or the package's
  external files folder). Preserve user/save and existing config when deploying an update.
- Data deployment completed: three module images, 1936 RomFS files and 5392 shader/metadata
  files; counts verified on the phone. A new handheld/synchronous-GPU/5-GiB configuration
  was created; no earlier data directory, saves or config existed or were replaced.
- tools/install_castlevania_s23.ps1 installs the APK on an explicitly selected S23-family
  ARM64 device and grants the app its required data-folder access; -Start opens the app.
  It targets Android user 0 to avoid Samsung secondary-profile enumeration errors.


## 2026-10-07: stall investigation and diagnostic APK

- Owner-provided baseline: S23 renders grey at 60 FPS; uploads stop at 119.8 MB
  (239.1 MB reused). Matching data/MD5 checks, handheld mode and ASTC decode were
  already tested. Evidence: android_run4_dump.txt, android_run6_trace.txt and
  nx_pc_trace.log under private/castlevania. Those experiments were not repeated.
- PROVEN source gap: Android audio_open ignored NX_MUTE; Windows/macOS honor it.
  e0b9559 adds the same opt-in timer fallback on Android. Normal AAudio behavior is
  unchanged without the switch. This is a diagnostic correction, NOT a stall fix.
- HYPOTHESIS: AAudio completion/pacing prevents FMOD stream startup. Decisive test:
  NX_MUTE=1 must log "audio: no audio device, timer pacing"; success requires uploads
  beyond 119.8 MB and visible Evil Empire logo/title. An identical grey stall with
  confirmed timer pacing kills this hypothesis. No result is claimed.
- VS Ninja -j2 finished linking the existing Android objects; no module regeneration,
  shared-header or CMake edit. Use -j2 after the reported notebook restart at -j6.
- APK: private/castlevania/apk-s23-0710/castlevania.apk, 98,800,039 bytes.
  APK signature v3 and zip alignment verified; SHA256 stored in sha256.json there.
  Installed successfully on SM-S911B/user 0, preserving data/saves and permissions.
- The phone disconnected before the test launch. All subsequent config push/copy
  and launch attempts returned device-not-found; no successful phone run this session.
  The owner then requested continuing without the device and delivering the APK.
  Last connected read showed config.txt and config.txt.bak both had the original
  five settings, without NX_MUTE or NX_TRACE. No temporary config was installed.
- To test: install the APK as an update; append NX_MUTE=1 to the existing game config,
  launch for 60 seconds, then retain nx.log and a screenshot. Restore the original
  config afterwards. Merely installing this APK does not turn off AAudio.
- Source comparison: hle_vi.cpp uses the same timed vsync thread on both platforms,
  not AChoreographer. Android crash() also implements opt-in helper-thread parking.
  Thus the suggested absence of those implementations is disproven by source;
  runtime event correctness and auxiliary faults remain untested on this APK.
- PC control command: NX_TRACE_FS=1 NX_THREAD_DUMP_AT=45 NX_THREAD_SAMPLE=1
  NX_MEM_LIMIT_GB=5 NX_INPUT_SCRIPT="15:A:1;30:A:1;40:A:1;50:A:1;60:A:1"
  powershell -NoProfile -ExecutionPolicy Bypass -File tools/run_castlevania.ps1
  -Seconds 200 -NoBuild -Log private/castlevania/stall-0710-pc-fs.log.
  NX_GPU=NVIDIA/NX_MUTE=1/headless are set by the runner; NX_TRACE was not enabled.
- PROVEN PC progression: timer pacing at line 1976, Master.bank opens at 1977/2535/
  2536, next bundle after the latter at 2709 (8a7e0a6d57f1a7c85686705fedbcb1ba).
  Uploads 469.8 MB at 2840; first caught managed exception at 3567, after this
  filesystem divergence. Video prepare/end events at 4394/4552. Neither exceptions
  nor video have yet been proven responsible for the earlier Android stall.
- PC 45-second FMOD stacks at 2933/2934 match the supplied Android blocked sites:
  thread 6b main+fd8b24 and 6c InterProcessEvent Wait. These stack locations alone
  do not distinguish working PC from stalled Android or identify a lost wakeup.
- Final PC health (200 seconds): 6,161,132 draws replayed, no crash/hang/missing
  SPIR-V/unknown handles; last 57.1 FPS. Existing warnings remain: no-image 168,
  not-uploaded 6; one boot event wait. No game, RenderDoc or compiler left running.
  Budget used: one PC run, zero successful phone runs; mobile cause still UNKNOWN.


## 2026-10-07: connected-phone controls

- Reconnected SM-S911B. The owner-installed APK still used AAudio; original config
  had no NX_MUTE. Captured baseline: stall-0710-user-grey.log (audio line 227).
- KILLED AAudio-as-the-stall-cause: NX_MUTE=1 now logs timer pacing (mute log line
  212), but the foreground app remains grey (stall-0710-mute.png). At 63 seconds
  it still has no managed exception/video completion; repeated upload windows are
  93.9 MB/153.7 MB reused, 60.1 FPS. This fallback does not fix the stall.
- Counter correction: nvn_dedup.cpp::dedup_log resets g_copied/g_saved after each
  report. "uploads copied" is a reporting-window total, not cumulative progress;
  a stationary number means the same traffic repeats. Use filesystem milestones
  and visible frames to establish progression, not a cumulative-byte interpretation.
- Source fact: NX_HANDHELD=0 still selects handheld (presence tests in svc_am.cpp
  and svc_misc.cpp). Android also sets a default NX_HANDHELD. The earlier phone
  docked attempt was not a valid docked control, but a new PC handheld control
  reaches 478.8 MB/window and subsequent bundles (pc-handheld.log:2954).
  This kills handheld mode alone as the stall explanation. PC health: 1,155,611
  draws, no crash/hang/missing SPIR-V/unknown handle, last 53.8 FPS, warnings 167/6.
- Android FS/thread control: stall-0710-diag.log, 808 unique opened paths; last
  startup bank is Master.bank (2305), no Dialog_en_GB.bank. PC opens Dialog before
  its first scripted button. The current 6b site main+fd8b24 has not been assigned
  a proven role; sharing that site with the working PC does not prove FMOD blockage.
- KILLED missing-input explanation: same 15/30/40/50/60-second A-button script,
  confirmed "hid: first buttons 1" at input log:2283, still grey after 92 seconds
  and no Dialog bank. Health has no crash/hang/shader/handle error; 60.1 FPS.
- Crash-buffer query returned no records. This does not prove historical tombstones
  are absent. Main/helper stacks are momentary snapshots of normal frame waits;
  a waiting stack alone does not identify the first unsignaled boot dependency.
- Phone was force-stopped and config.txt restored from config.txt.bak after each
  completed group of tests. NX_TRACE=1 was never enabled in these runs.

- Added opt-in NX_CASTLEVANIA_INVOKE_TRACE in managed_exceptions.cpp: first entry
  and exit per methodPointer, guest target/object/result and host-unwind flag.
  It uses the existing invoke hook, not generated code or module regeneration.
  MethodInfo::methodPointer was validated against script.json method addresses.
- Android build: four steps with VS Ninja -j2; Windows: three steps. Generated
  Android code_000.cpp.o has .eh_frame (llvm-readelf section inspection), so the
  suggested complete absence of unwind tables is disproven for that object.
  Complete unwind coverage and throwing/catching on phone remain unproven.
- PC invoke control: 90 seconds, handheld plus identical input script; 3,690 unique
  first targets. StudioBankLoader.Start (224cbd0) enters/leaves at 3662/3665;
  Master.bank at 4421, Dialog_en_GB.bank at 4542. Health: no crash/hang/missing
  shader, 858,497 replayed draws, last 56.0 FPS; texture warnings 160/7 remain.
- Android intermediate collection at 42 seconds contained 1,554 unique first
  targets, including BootLoader.Start (40b06e0), ActivityBoot.Awake (1e19270),
  StudioBankLoader.Start and RuntimeManager constructors/static initialization.
  Device disconnected at the final collection. That failed collection overwrote
  the intermediate local invoke log with zero bytes; original nx.log remains on
  the phone. Do not treat the missing local log as evidence of no invocations.
  Final comparison and config restoration require recovering the connection.
- Current budget: four phone runs and three PC runs (200/90/90 seconds), roughly
  35 minutes elapsed. Host game/compiler/RenderDoc processes are stopped. The
  last phone run cannot yet be stopped/restored remotely because ADB is disconnected;
  current config has invoke/FS diagnostics plus scripted input, never NX_TRACE=1.
  Reconnect, recover nx.log before launching, then restore config.txt.bak and stop.
