# Touch stick pushed forward attacks (15/10)

## Symptom

Galaxy S23, full-game APK, on-screen controls (Java overlay, launcher layout): pushing the virtual analog stick
forward (towards where Belmont walks) makes him attack, as if Y were held. Small pushes walk normally.

## Cause

Not a layout or id mismatch: the stick's touch hits no button (the launcher's layout reaches the runtime with the
right bits: X 2, B 1, Y 3, A 0, ZR 9, ZL 8, R 7, L 6, + 10, - 11, menu 24; `ControlLayout.toNative` ->
`game_activity_jni.cpp` `nativeSetLayout` -> `touch_set_layout`), and the stick never sets `kStickLUp`/`kUp` bits.

The cause is a Super Mario Bros. Wonder feature that applied to every drawn layout.
`runtime/src/platform_android_input.cpp` `read_pad` (commit 5372c04, "dash at full tilt"), before this fix:

```cpp
// A drawn layout's stick pushed nearly all the way holds Y too (Wonder: dash), ...
if (drawn && std::abs(dx) > 0.85f) p.buttons |= kY;
```

`drawn` is true for any layout, including the one the Castlevania launcher sends at run time. In Wonder Y is dash;
in Castlevania Y is **attack**. So any horizontal push past 85 % of the stick's travel (12 % of the screen height,
about 130 px on the S23) held attack for as long as the thumb stayed out there: walking "forward" at full speed
attacked. The bug is shared by the demo package ("castlevania"), as soon as a run-time layout is in use.

## Fix

- `runtime/src/touch_layout.{h,cpp}`: `touch_stick_full_tilt()` returns the button the stick holds at full tilt:
  `kY` only for Wonder's fixed layout, `0` when a run-time layout is set (`touch_set_layout`, the Castlevania
  launcher) and for every other game.
- `runtime/src/platform_android_input.cpp` `read_pad`: `p.buttons |= touch_stick_full_tilt();` instead of `kY`.
  Wonder is unchanged; Castlevania's stick is movement only, at any tilt.

## Test (PC, no device)

`tests/touch_layout_test.cpp` (CMake `-DNX_TESTS=ON`, ctest `touch_layout_castlevania-full` and
`touch_layout_wonder`, or the g++ line at the top of the file): full-tilt button per game with and without a
run-time layout; the launcher's default layout hit-tests Y/A/B where drawn; the stick's whole region (centre 0.15,
0.72, travel all round, S23 aspect 2340x1080) hits no button.

## Verify on the phone

1. Rebuild the lib (`tools/build_castlevania_apk.sh lib apk`), install, start a save in a corridor.
2. Hold the stick fully right, then fully left, for a few seconds each: Belmont walks/runs, no attack.
3. Y (right side) still attacks; stick at partial tilt still walks; up/down on the stick do not attack either.
4. Optional, `NX_INPUT_RECORD=1` in config.txt: the recorded pad stream has no bit 3 (Y) while only the stick is held.
