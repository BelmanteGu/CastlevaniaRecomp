# Castlevania resolution, antialiasing and FPS - 2026-10-06

Scope: baseline measurement and controlled Castlevania replay optimization.

## Proven baseline

- water_depth_fixed/snap_01: 587 color-target mentions at 1344x756, two at 1920x1080,
  one 1024x32 LUT. The final captured image is 1920x1080. These are mentions, not unique images.
  Eden-frame4457 has the same scene/output dimensions. Internal scene rendering is 70% of
  output width/height (49% of its pixel count), followed by output composition/upscaling.
- platform_win.cpp uses NX_RESOLUTION only for window aspect. nvn_shaders.cpp uses render
  scale 1.0. Setting NX_RESOLUTION=1920x1080 does not force a native 1080p scene.
- nvn_pipeline.cpp, nvn_image.cpp and nvn_renderpass.cpp use VK_SAMPLE_COUNT_1_BIT:
  the current Vulkan path has no MSAA. Active shaders include URP UberPost and CoreBlit;
  these names alone do not prove FXAA/SMAA/TAA. Post-process AA remains UNKNOWN.
- manual_water_fixed.log changes present interval 2 -> 1 at frame zero and later reports
  zero interval-2 requests per 600 presents. pace_present uses 60 Hz units: requested cap
  is 60 FPS, not 30. NX_NO_FRAME_LIMIT bypasses pacing whenever the variable is present,
  including a value of 0; removing it restores pacing. This does not remove execution costs.
- Saved performance_baseline_0610.json: 473 metric blocks; last 30 positive 60-frame blocks
  span 29.8..41.1 FPS, median 34.0. Median replay 5.785 ms, fence wait 6.22 ms, present
  0.68 ms and uploads 8.90 MB/frame; render-thread CPU median 20.8 ms/frame.
  This exceeds the 16.67 ms budget for 60 FPS. A CPU cost is established, but its expensive
  functions and the GPU's execution time are not established by these aggregate counters.
- Interactive health has no crash/hang or missing shaders; speed and texture-readiness
  warnings remain. Live logs change as the owner continues playing; FPS is scene dependent.

## Reproduce without another game run

    python tools/castlevania_perf_report.py private/castlevania/manual_water_fixed.log --snapshot private/castlevania/captures/water_depth_fixed/snap_01
    python tools/nvn_health.py private/castlevania/manual_water_fixed.log

The first tool reports medians of logged 60-frame blocks, not instantaneous FPS or GPU
timestamps. --last selects the number of blocks. Saved evidence is local under private/.
No runtime AA override or internal-resolution control was added without validating the
game's render-target, viewport and post-process dependencies. F11/Alt+Enter changes fullscreen.

## Wonder and Odyssey as references

| Windows default | Wonder | Odyssey | Castlevania |
|---|---|---|---|
| Pipelined GPU submits | off | on, two in flight | off |
| Dedicated replay thread | off | on | on after the optimization below |

- Verified against games/<game>/game.cpp, runtime/include/nx/game.h, nvn_frames.cpp and
  nvn_worker.cpp. Odyssey enables both; Castlevania initially inherited false for both.
- Odyssey PERF-2.md, implementation results: after HLE/image-lifetime fixes and both
  options, a 640-second route had median 58.7 FPS; main CPU 9.6..12.5 ms/frame.
  This is route-specific evidence, not a prediction of Castlevania's result.
- Wonder DEBUG-2 #76: pipelining produced exploded meshes on Windows. Synchronous mode
  had median 58 versus 40 FPS and no such artifacts in the owner's comparison.
  S5-fps-cpu-ram.md also records background-load noise and interval-2 fallback.
- The shared runtime already contains Odyssey's NX_ENV call-site cache, RawCache state
  decoding and pools_of_texture reverse index. Castlevania already uses that code.
- S4-resolution-fsr-smaa-framegen.md describes a proposed presenter AA/upscale chain and
  internal scaling; its NX_AA/NX_UPSCALE/NX_RES_SCALE switches have no implementation in
  this worktree. Treat them as planned controls, not available Wonder/Odyssey features.
- The Odyssey replay/pipelining combination is a testable Castlevania hypothesis, not
  a proven fix. A controlled same-scene comparison must measure FPS/CPU and verify water,
  UI, geometry and memory. Replay alone and pipelining alone isolate any gain/regression.
  No additional game was launched and no defaults were changed for this comparison.

## Optimization experiment prepared

- Hypothesis: moving replay off Unity's render thread reduces serialized CPU/GPU work.
  Confirm with a repeated same-scene FPS/CPU improvement and unchanged water/UI/geometry;
  reject on absent gain or a new visual/health defect. NX_REPLAY_THREAD isolates this step.
- Secondary hypothesis: two in-flight submits hide the remaining fence wait. Compare
  NX_PIPELINED=2 with replay disabled/enabled; the Wonder regression makes image checks mandatory.
- tools/castlevania_perf_run.ps1 -Mode sync|replay|pipe|both -Output <new directory> runs
  the existing binary windowed for 120 seconds with NVIDIA, a 5 GiB guard and identical inputs.
  Each run records configuration/binary hash, a late snapshot, health and timing metrics.
  It refuses an existing game instance or output directory. PowerShell syntax was verified.
- The owner explicitly authorized four additional 120-second executions after the earlier limit.

## Measured optimization and verification

| Mode | Median FPS | Render-role CPU ms/frame | Peak process commit GiB |
|---|---:|---:|---:|
| Inline replay, synchronous GPU | 29.25 | 24.85 | 3.259 |
| Dedicated replay, synchronous GPU | 54.85 | 15.65 | 3.277 |
| Dedicated replay, two GPU submits in flight | 55.70 | 15.25 | 3.328 |
| New game default, neither env override present | 55.90 | 13.05 | 3.279 |

- Evidence: private/castlevania/perf_0610_{sync,replay,both,default}/run.log,
  configuration.json, memory.json, pre_capture_metrics.json and captures/snap_00.
  perf_0610_comparison.json aggregates them. Four runs, same inputs, NVIDIA, muted audio.
- Command: python tools/castlevania_perf_report.py <run.log> --last 10 --before-capture.
  Ten completed 60-frame blocks before capture; animated boat dialogue, same camera/targets,
  ten water draws each, 769..773 total draws. Not identical animation instants or GPU timings.
- PROVEN on this route: dedicated replay removes the inline execution bottleneck; the
  default validation improved median FPS 91.1%. The render-role CPU counter now measures
  the worker doing replay/present, not the previous guest thread; it is not total CPU use.
- 0744780 sets only Castlevania's replay_thread_default=true. NX_REPLAY_THREAD=0 restores
  inline replay; pipelined_default remains false. Two in-flight submits added only 0.85 FPS
  in the single comparison, insufficient to justify enabling that extra overlap by default.
- Build: three incremental steps through the VS Ninja guard; no main regeneration/header edit.
  Final default run has no crash/hang, missing shaders, unknown handles or skipped snapshot draws.
  Texture-readiness warnings remain. Boat/water/dialogue snapshots were inspected in all modes.
- The baseline full snapshot caused a five-second watchdog report: its texture readback took
  6.5 seconds and subsequent frames resumed. Later light snapshots took 0.4..0.6 seconds,
  with zero watchdog reports. Timing comparison explicitly excludes capture-affected blocks.
  Six baseline water/color textures still match Eden exactly in RGB.
- Stopped after the four authorized runs; no game remains running. Stable 60 FPS, long-session
  race/memory validation and a separate full title/menu/Loading/Settings acceptance suite remain open.
