# Castlevania above 60 fps: the pacing chain and the unlock, 2026-10-15

Goal: once the game is fast enough, run Castlevania: Belmont's Curse at 90/120/144 fps on PC and on 120 Hz phones
(Galaxy S23) without breaking game speed, physics, animation, input or audio. Demo (`games/castlevania`) and full game
(`games/castlevania-full`).

Static study: no game was run (a full-game build and other agents were using the machine). Evidence: the
disassembly of both `main` images (capstone), the IL2CPP method map (global-metadata.dat v31 + CodeGenModule
pointers: 105,770 methods in the demo, 106,110 in the full game), the generated C++ (`private/castlevania/gen`), the
Unity assets (UnityPy: `globalgamemanagers`, `globalgamemanagers.assets`) and the logs of earlier runs. Work files in
`private/agent-fps/` and the session scratchpad, never in the repository.

## 1. Summary

* **The Switch game runs gameplay at a 30 fps target.** Every room load calls `QualitySettings.vSyncCount = 0` and
  `Application.targetFrameRate = 30` (demo and full game, same code). The title and menus run at the quality level's
  vsync (interval 1 in our logs: 60).
* **Game speed does not depend on the frame rate.** Unity takes `Time.deltaTime` from vsync *timestamps in seconds*
  (no quantization to 1/60), the game's action framework (characters, enemies, attacks, cooldowns, hit-stop, all the
  "frame" numbers in its data) steps at a fixed 1/30 s and the render interpolates between steps. The game also has
  a PC "max FPS" option with an unlimited setting. The Switch frame rate is a performance choice, not a timing basis.
* **What limits us to 60 today:** our vsync event (hle_vi.cpp) ticks at 60 Hz and the Unity player waits for a new
  vsync stamp every frame; our present pacing (nvn_queue.cpp) spaces presents by 1/60 s per interval; the game's own
  `targetFrameRate = 30` in gameplay.
* **Implemented (off by default):** `NX_TARGET_FPS=<hz>` moves all three: the vsync event and the present unit go to
  1/`<hz>`, the game's interval 2 becomes 1, the game's `targetFrameRate` requests are answered -1 through its own
  icall (no regeneration), the ADPF target follows, and on Android the window asks the panel for `<hz>`.
  Castlevania only. Compile-checked; **needs a run** (section 7).

## 2. The pacing chain (demo addresses; full game in section 8)

```
nn::vi::GetDisplayVsyncEvent  -> our kernel event, signaled by hle_vi.cpp's "vsync" thread every 1/60 s
   |
Unity vsync thread (main+0xd35040): loop { WaitSystemEvent(vsync); stamp = now (main+0xae4cb0, seconds);
                                           store at main+0x727d080; SignalEvent(main+0x727d058) }
   |
Player loop, time step (main+0xad146c): t = GfxDeviceNVN::WaitForLastPresentationAndGetTimestamp()
   (vtable +0x6a8 = main+0xd4d890: waits on main+0x727d058 until the stamp is newer than the last frame's,
   main+0x727e248) -> TimeManager::Update(t) (vtable +0xc0 = main+0x86217c)
   |
TimeManager: dt = t - last; clamped to [1e-5, maximumDeltaTime 0.333] * timeScale; captureDeltaTime if set.
   No rounding to the display period. FixedUpdate steps of fixedDeltaTime from the same clock (main+0x862388).
   |
Game logic, render recording ... nvnQueuePresentTexture (our HLE) -> pace_present(window interval)
   |
SetVSyncInterval (GfxDevice vtable, main+0xd3d7e8): interval = max(vSyncCount, 1) -> stored at main+0x6f2a8c4,
   nvnWindowSetPresentInterval (our HLE: Window::interval, used by pace_present)
```

* `vSyncCount` only becomes the NVN present interval (0 -> 1, 2 -> 2). Unity's vsync thread waits for each vsync
  regardless of the interval; the frame loop waits for at most one new stamp, so a frame longer than a vsync is not
  snapped to two.
* `targetFrameRate` is Unity's own limiter (the native setter is reached through IL2CPP's icall resolver; its
  internals were not traced, it is not needed: the override below hands it -1).
* Present mode on PC: MAILBOX, else IMMEDIATE (`NX_FIFO=1`: FIFO), nvn_vk.cpp. Presents are paced on the CPU by
  `pace_present`, not by the display. On Android the S23 driver offers MAILBOX.

### Who sets the frame rate (method map + BL/B scan of all of main)

| Call site | What | Value |
|---|---|---|
| `RoomManager.RoomManagerSystem::OnFirstRoomLoaded` main+0x1f7b6c4 / 0x1f7b6e0 | vSyncCount, targetFrameRate (+ `SetCpuBoostMode(0)`) | 0, **30** |
| `<>c::<RoomChangeTask>b__38_18` main+0x1f8104c / 0x1f8106c, 0x1f81084 | after a room change (GC.Collect, boost off) | 0, **30** |
| `PerformanceScript::ApplySettings`, `ForceFramerate::Update` | debug/perf scripts | 0, 30 |
| `VideoSettings::OnFPSChanged` main+0x1d33ed0 | PC menu "max FPS" (`_maxFPS`; `+inf` -> int.MinValue = unlimited) | option |
| `VSyncStateCommand`, `RuntimeProfilerWindow`, `GameCommandMenu...VSyncStateCommand` | debug menus | - |
| `ActionSettings::SetUnityFixedFrameRate` main+0x40a8560, `ActorPreSimulationSystem::OnSystemEnabled` main+0x40acfa0 | `Time.fixedDeltaTime = 1 / ActionSettings._referenceFrameRate` | 1/30 |

Assets: `QualitySettings` Low/Medium vSync 2, High vSync 1 (`m_CurrentQuality` 0); `TimeManager` fixed timestep 0.02
(overridden to 1/30 by the game), maximum allowed timestep 0.333, maximum particle timestep 0.03;
`Common_ActionSettings._referenceFrameRate` = **30**; `InputSystem.inputsettings` update mode 1 (process events in
the dynamic update). Same values in the full game. `PlayerSettings.enableFrameTimingStats` true.

Earlier logs agree: `present interval 2 -> 1 (frame 0)` and then `0 of the last 600 presents at interval >= 2` in
every run; title/menus at 59-60 fps; gameplay windows in the 14-41 range, all GPU/CPU bound (the 28-31 stretches of
`private/agent-home/nx.log` carry 17 ms of fence wait a frame on the Intel GPU), so no log shows the 30 cap itself.

## 3. What depends on the frame rate, system by system

| System | Timing basis (evidence) | At 120 fps |
|---|---|---|
| Unity time | vsync stamps in seconds (main+0xd4d890 -> main+0x86217c), no quantization | correct; dt quantized to the 1/`<hz>` grid |
| Character/enemy actions, attacks, cooldowns, hit-stop, combo buffers, i-frames (all the `*Frame*` fields: `ActionFeatureAtFrameParameters.frame`, `CooldownInstance.remainingFrames`, `DamageData.hitStopDurationFrame`, `WeaponComboComponent.defaultWeaponComboBufferFrames`, ...) | "actor frames": `FrameInfo::Step` from `Actor::UpdateState`, called by `ActorPreSimulationSystem::UpdateEntities`, the system that sets fixedDeltaTime = 1/30 on enable; `SystemManager::FixedUpdate` runs its own system list | unchanged (30 steps/s) |
| Rendered motion of actors | `InterpolatedTransformPresentationSystem` (main+0x40ae2d0): `(Time.time - stepTime) / Time.fixedDeltaTime` -> `Vector3/Quaternion.Lerp` -> `SetPositionAndRotation`; same for `InterpolatedAnimatedActor` (`PlayableGraphState::Interpolate`) | smooth at any rate (KCC-style pre/post simulation + presentation) |
| Physics (PhysX, Box2D) | FixedUpdate, 1/30 | unchanged |
| Scaled time helpers | `TimeHelper::GetScaledDeltaTime` = deltaTime / global time scale | correct |
| Slow motion | `Time.timeScale` (SlowMoBehaviour, SlowMoFeedbackSystem, Doozy TimeScaleNode) | correct |
| Loading-screen bats | `LoadingScreenAnimationPlayer::UpdateAnimation(dt)` main+0x1dc91c0: elapsed += dt * speed; frame = elapsed * `animationFrameRate`, ends at `animationFrameDuration` (48) | correct ("frames" are animation frames, not render frames; bats-1510.md's note is about those) |
| Cinemachine, DOTween, Doozy UI, Timeline, Animator, particles, VFX | deltaTime / unscaledDeltaTime (234 + 102 call sites); `frameCount` only as once-per-frame guards | correct |
| URP TAA, film grain, dithering | `frameCount` for jitter/noise sequences | fine (faster noise cycle) |
| Movie clips | pts in microseconds (video_libmovie.cpp), Unity VideoPlayer by time | correct |
| FMOD | its own mixer thread on nn::audio; `RuntimeManager.Update` per frame only submits | correct (more calls per second) |
| **Frame-counted, cosmetic** | `FollowMCBehaviour/FollowTargetBehaviour/LedgeSafeDistanceMovementBehaviour::DoMovement`: `frameCount % randomDoneEveryXFrames == 0` re-rolls a flying enemy's random hover offset; `PlayPointObtainedAnimation` `characterPerFrame` (text reveal); `WaitForFrames` (3 users: load-state routine, `WaitAndTriggerAction`, a list cleanup); `screenSettingsChangeFramesDelay`, `framesToWait` after resolution changes; `ArcanaAcquisitionController.frameDelayBeforeReveal`, `ArcanaTalentUIController.frameDelayBeforeInit`; `AnimationFrustrumCullingSystem` staggering | shorter in wall time (2x the Switch's 30 at 60, 4x at 120): text reveals and delays run faster, hover offsets re-roll more often. If a modulo test runs inside the fixed step it can alias with the frame count (e.g. never true when frames-per-step and the period share a factor): watch flying enemies' hover at 120 |
| Input | Input System events processed in the dynamic update (settings update mode 1), `PlayerInputSystem` -> `Actor::ProcessPlayerInput` / signals; edge queries (`WasPressedThisFrame`) only in menus and the debug/Konami code | to verify: a press must not be lost on frames without a fixed step (already the case at 60 today; the PC build runs this code at any rate) |
| Our runtime | `input_script.cpp` holds a scripted button for 8 *presented* frames (67 ms at 120); `frame_stats` interval histogram has 60 Hz buckets (everything lands in `<14 ms`) | test tooling only |

The only engine settings that would need care do not move: fixed step 1/30 (the game sets it), maximum allowed
timestep 0.333, particle timestep 0.03.

## 4. Design

Where to unlock, and why there:

| Layer | Option | Choice |
|---|---|---|
| (a) The game's own setters | answer `Application.targetFrameRate` requests with -1 | **yes**: the 30 in every room is the Switch's choice; the PC build's "unlimited" option passes the same value. Done through the icall cache slot of the managed wrapper (below): every caller, no regeneration, both builds |
| | `QualitySettings.vSyncCount` | not touched: on this player it only becomes the NVN present interval, handled in (c) |
| | `Time.fixedDeltaTime` | **must not change** (1/30: all the game's frame data is in 30 Hz actor frames) |
| (b) The vsync event | hle_vi.cpp ticks at `<hz>` | **yes**: Unity waits for a new stamp every frame, so the stamp rate is the frame-rate ceiling; the stamps are seconds, so dt stays right |
| (c) Host pacing | `pace_present`: one interval = 1/`<hz>`, interval 2 clamped to 1; `NX_FPS_CAP` still caps below | **yes** |
| | present mode | unchanged: MAILBOX/IMMEDIATE, CPU-paced. `NX_FIFO=1` with `NX_TARGET_FPS` equal to the monitor's refresh locks to the display (FIFO also blocks the replay thread at the display rate, so never set a target above the refresh with FIFO) |
| | Android panel | `ANativeWindow_setFrameRateWithChangeStrategy(w, <hz>, DEFAULT, ALWAYS)` (Android 12+) or `ANativeWindow_setFrameRate` (11+), by dlsym (the build targets API 29); HadesAndroid does the same (`display: asked for 120 Hz -> 0`) |

Why Castlevania only: Wonder's sead framework counts vsyncs for its timing (DEBUG.md #43, the governor), so a faster
vsync event would speed it up. `target_fps()` returns 0 for any other game and logs that it ignored the switch.

### The targetFrameRate override (games/castlevania*/frame_rate.cpp)

`UnityEngine.Application::set_targetFrameRate` (demo main+0x4dd02a0, full main+0x4dec160) is:

```
adrp x20, slot_page ; ldr x1, [x20, #off] ; cbz x1, resolve ; ... ; br x1
resolve: adrp x0 / add x0 -> "UnityEngine.Application::set_targetFrameRate(System.Int32)" ; bl il2cpp_codegen_resolve_icall
         str x0, [x20, #off] ; br x1
```

The generated C++ turns `br x1` into `nx::call(c, x1)`. Before nnMain, `castlevania_frame_rate_install` decodes the
wrapper (slot, name, resolver), checks the name string and that the slot is still 0, and stores an HLE thunk in the
slot. On the first call the HLE resolves the real native setter with the game's resolver and from then on calls it
with -1 (the game's value is logged, 20 lines). A build whose wrapper does not match is refused with a log line.

## 5. Switches

| Switch | Effect |
|---|---|
| `NX_TARGET_FPS=<hz>` | 30..360 (clamped). Castlevania only. Unset or 0: Switch pacing, nothing installed. `60`: 60 also in gameplay (the Switch game: 30) |
| `NX_FPS_CAP=<fps>` / `NX_PACE_MS` | unchanged; a cap below the target (`NX_TARGET_FPS=144 NX_FPS_CAP=120`) |
| `NX_FIFO=1` | display-locked presents; use with `NX_TARGET_FPS` = the monitor's refresh |
| `NX_NO_FRAME_LIMIT=1` | unchanged: no present pacing (the vsync event still limits Unity's loop) |

Recommended: PC 144 Hz monitor `NX_TARGET_FPS=144` (or `120` with `NX_FIFO=1` on a 120 Hz one); S23
`NX_TARGET_FPS=120` in `config.txt` only once the game holds well above 60 there (mobile-performance-1510.md: it does
not yet), otherwise `NX_TARGET_FPS=60` for 60 in gameplay or the default.

## 6. Implemented (working tree, not committed; `clang++ -std=c++20 -fsyntax-only`)

| File | Change |
|---|---|
| `runtime/src/hle_vi.cpp` | `nx::target_fps()` (NX_TARGET_FPS, Castlevania only, 30..360, logs `vi: display at N Hz`), `nx::display_period_ns()`; the vsync thread ticks at that period |
| `runtime/src/nvn/nvn_queue.cpp` | `pace_present`: interval unit `display_period_ns()`, interval > 1 clamped to 1 while the target is on (the `interval >= 2` count still reports the game's requests) |
| `runtime/src/perf_hint.cpp` | ADPF target = the display period (or the cap when longer) |
| `runtime/src/platform_android.cpp` | `request_frame_rate` on `APP_CMD_INIT_WINDOW` (log `display: frame rate N Hz requested ... -> r`, 0 = accepted). Not compiled here (no NDK on this machine): the function was checked alone against stub declarations |
| `games/castlevania/frame_rate.cpp`, `games/castlevania-full/frame_rate.cpp` | the targetFrameRate override (section 4); `game.cpp` of both call `castlevania_frame_rate_install()` from `after_init` |
| `docs/castlevania/studies/SWITCHES.md` | `NX_TARGET_FPS` row |

Shared code touched: `hle_vi.cpp`, `nvn_queue.cpp`, `perf_hint.cpp`, `platform_android.cpp` (all behind
`target_fps() > 0`, which is 0 unless the variable is set and the game is Castlevania). No shared header changed:
`target_fps` / `display_period_ns` are declared where used. No regeneration: runtime + game folder rebuild
(`ninja -C private/castlevania/build castlevania`; the new `frame_rate.cpp` comes in through the CONFIGURE_DEPENDS glob).

## 7. To verify in a run

1. `NX_TARGET_FPS=120` on the title: `vi: display at 120 Hz`, `frame rate: Application.targetFrameRate requests
   answered -1 (... icall slot main+6f49ef0)` (full: `main+6f7f0d0`); per-frame lines above 60 fps where the GPU
   allows (the RTX 3050 menus are at 3 ms fence wait).
2. Enter a room: `frame rate: the game asks Application.targetFrameRate = 30 -> -1 (lr main+1f7b6e4)` and the native
   line; gameplay above 30. Without the switch the same room should show the Switch's 30 cap if the GPU is fast
   enough (that also answers whether Unity's limiter is effective in our runtime).
3. Speed: a 10 s stopwatch walk, a jump arc, an attack combo and an enemy's attack timing compared with
   `NX_TARGET_FPS` off and with `NX_FPS_CAP=30`; the prologue cutscene and the music stay in sync; the loading bats
   take the same time.
4. Input: rapid taps (attack, jump, dodge) at 120 must all register; menus scroll at the same speed.
5. Cosmetic: flying enemies' hover jitter, the point-obtained text reveal, Arcana reveal delays.
6. Android S23: `display: frame rate 120 Hz requested (setFrameRateWithChangeStrategy) -> 0`, then the panel's rate
   (developer options "show refresh rate"); check MAILBOX judder against `NX_FIFO=1`.
7. Other games with `NX_TARGET_FPS` set: `vi: NX_TARGET_FPS=... ignored` and no change.

## 8. Full game addresses

| What | Demo main | Full main |
|---|---|---|
| set_targetFrameRate wrapper / icall slot / resolver | 0x4dd02a0 / 0x6f49ef0 / 0x5bb070 | 0x4dec160 / 0x6f7f0d0 / 0x5be3b0 |
| icall name string | 0x51798cb | 0x519e084 |
| OnFirstRoomLoaded vSyncCount / targetFrameRate calls | 0x1f7b6c4 / 0x1f7b6e0 | 0x1f7e524 / 0x1f7e540 |
| `<RoomChangeTask>b__38_18` | 0x1f80fd0 | 0x1f83e30 |
| set_fixedDeltaTime callers | 0x40a8588, 0x40acfd0 | 0x40c3628, 0x40c8070 |

(Full-game method map built the same way as the demo's: `CVROOT=private/castlevania-full/ OUT=amap_full.pkl python3
addrmap.py`.) The native Unity addresses of section 2 are the demo's; the full game's Unity player is the same code
at other addresses (find_equiv.py), not needed by the implementation.

## 9. Open

- Unity's `targetFrameRate` limiter itself was not located (the icall table is not a pointer table, and the native
  setter is reached by name at run time). Irrelevant with the override (-1); run step 2 shows its effect without it.
- Whether `PlayerInputSystem` latches presses until a fixed step consumes them (run step 4).
- Judder on fixed-refresh displays when the target is not a divisor of the refresh (MAILBOX + CPU pacing are not
  phase-locked; mobile PLAN.md P2). A display-locked mode (FIFO + vsync event from the present / AChoreographer) is
  the next step if needed.
- `frame_stats` present-interval buckets are 60 Hz oriented; add a <8.3 ms bucket if 120 runs become common.
