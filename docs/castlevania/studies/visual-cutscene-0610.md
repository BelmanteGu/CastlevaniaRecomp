# Castlevania: visual defects in the opening cutscene (2026-10-06)

Water conclusions below are superseded by water-0610.md: Eden uses the same Switch build and
also lacks the PC reflection pass. Dropped staging uploads and the wrong depth mode were fixed.
The earlier all-zero-dummy verdict is false for the affected color LUTs and gradient atlas.

Inputs: the user's snapshots `private/castlevania/captures/snap_50..56` (title, then the engine cutscene), the PC game captured with
RenderDoc (`<HOME>\Downloads\Game\Castlevania-frameNNNN.rdc`, dumped with `tools/rdc_dump.py`; the water frames are 2762, 2834,
2979, 3133), and own captures at present #5500 (a static dialogue frame, 770 draws). Screens: `docs/media/castlevania/after-video-stub.png`.

## 1. What is visibly wrong (snap_56, present #3472, vs the PC)

* Water to the left of and below the pier: a flat dark purple surface with black wave-shaped bands. The PC water is lit by the burning city.
* The Trevor/Rose figures and the pier are fine; sky, fire, Notre-Dame and the dialogue box (`Rose...`, name `TREVOR`, portrait) render.
* Nothing else obviously missing in this scene. (Loading screen and Settings: a separate defect, the uGUI quad size, see section 5.)

## 2. SUSPECTS by type (the snapshot's summary.txt), real or false positive

| Type | snap_50 (title, 106 draws) | 52 (324) | 53 (557) | 54 (641) | 55 (854) | 56 (848) | Verdict |
|---|---|---|---|---|---|---|---|
| R8 texture sampled with no swizzle (`76968` 128x128, the title's glyph atlas) | 2 | 140 | 373 | 405 | 510 | 506 | FALSE POSITIVE: the title's atlas gets the same flag and renders right; Unity shaders read `.r` |
| render target sampled that no earlier draw of the frame wrote | 1 | 128 | 179 | 212 | 292 | 290 | BY DESIGN: it is the R32F depth copy (`dd6e62e0`, pass 3) that URP makes after the opaque pass; the opaque shaders declare the sampler and read last frame's value |
| uniform block all zero in its first 16 bytes (S1) | 3 | 1 | 1 | 2 | 6 | 9 | benign (support buffer of a stage that does not use it) |
| sampled texture all zero: 512x1 / 512x256 / 64x64 RGBA16F (`92428`, `a96a8`, `80048`, `711a8`, `fd4b8`, `7ba28`) and 16x16 `a0418` | - | 7 | 7 | 7 | 7 | 8 | FALSE POSITIVE: dummies bound to the slots a shader declares but a pass does not use (same handles in every draw) |
| constant white 4x4 `98918` | - | 5 | 5 | 5 | 5 | 5 | Unity's default white texture |
| format 77 not converted (`cde18` 128x32) | - | 1 | 1 | 1 | 1 | 1 | tool limit (readback only) |
| draw SKIPPED: no vertex shader | 0 | 0 | 0 | 1 | 1 | 1 | REAL: 7 shaders without SPIR-V (section 3) |
| colour write mask 0 | 0 | 0 | 0 | 0 | 0 | 2 | benign (depth-only draws) |

No suspect type points at the water.

## 3. Real defect found: 7 shaders without SPIR-V (fixed in private data)

`nvn: shader <hash>: no .../spirv/<hash>.spv` for 0ded0f4e, 9a9d8804, 2d48ea2a, 94102ea0, a8fffeec, cf3a6e70, 330835eb (6 vertex and 1
fragment shader, 0x300..0xe00 bytes): the Unity blob's variants of the same 0x100-byte-prefix kind as in black-render-0610 (an alias of an
extracted shader). `nvn_health.py` does not count them (its check names another message). Effect: one draw per frame was skipped (draw 164 of
snap_56: FS `145c8f9e`, 437 KB vertex buffer, a mesh in the opaque pass) and 3,749 of 3.2 M draws in a 5-minute run. Fix: run once with
`NX_DUMP_SHADER_MISSES=1` (writes `shader_misses/code_<hash>.bin`, `ctrl_<hash>.bin`), translate with the offline harness
(`dotnet build tools/maxwell/spirv_harness/SpirvHarness.csproj -c Release -o <dir>`, 2.7 min; then
`<dir>\spirv_harness.exe code_X.bin ctrl_X.bin -o spirv\X.spv`) and copy the `.spv` into `private/castlevania/spirv` (data, not committed).
Result: 0 skipped draws at present #5500; the water did not change, so it is not this.

## 4. The water (PC oracle)

`tools/rdc_dump.py` on frame 2979 (PC, D3D11): the water is `Shader Graphs/VFX_RW_Water`, 7 draws in the transparent pass, which sample
`_REFTEXP` (R16G16B16A16, 1920x1080, a planar reflection render target), `_REFDEPTHP` (depth of the reflection pass), `T_Water_Noise00`
(RGBA8 128x128), the camera depth and two 512x1 LUTs. `_REFTEXP` is produced by a full reflection-camera pass: eid 7570..15097, ~1,500 draws
of the whole scene (RW_Lit, RW_Unlit, props, VFX, `Shader Graphs/Skybox`), RGBA16F at 1920x1080.

Switch side: no such pass. The frames have 10 render passes, and the only RGBA16F target is a 1024x32 LUT; the gpu-memory line shows 9 render
targets for 45 MB (all RGBA8 1344x756 class), so the reflection target is never created. The water draws sample no render target except the
R32F depth. So the water on the recompiled Switch build is drawn WITHOUT the planar reflection: the black bands are the reflection term
reading nothing (or the shader's non-reflective fallback).

Two explanations, to be separated by one test each:
1. By design on the console: the Switch quality level turns the reflection camera off (a `QualitySettings`/tier or platform keyword).
   Test: read the Switch bundle's water shader/material (UnityPy, Shader Graphs/VFX_RW_Water keywords, `_REFTEXP` property) and the
   quality level the game selects; if the Switch material has no reflection keyword the black bands are what the console shows too.
2. Our runtime makes the game skip it (a capability query answered 'no'): e.g. `SystemInfo.SupportsRenderTextureFormat(ARGBHalf)`,
   `supportsComputeShaders`, graphics tier from `nvnDeviceGetInteger` (texture/format caps). Test: `NX_TRACE` the NVN device queries and
   compare with the real console's values (RGBA16F render target support must be true on a Tegra X1), and search the log for the
   reflection camera's `SetRenderTargets` with a 1920x1080 (or half) RGBA16F target.

## 5. UI quad size (loading screen, Settings)

From the PC frame 5843: the loading icon is a 35x54 quad (UV 45x69 texels of a 1024x1024 BC3 atlas) and the background a full-canvas quad
(BC1 1024x576, UV 0..1). In our snap_13/14 draw 2 is a full-canvas quad (3840x2160) with UV 0..0.5 x 0.4666..0.7478 of a 512x512 ASTC atlas
= 256x144 texels = the 16:9 background (the Switch atlas variant holds it at 1/4 scale), so that quad may be right; the icon quad is the
one to compare (size 35x54 expected). Test that decides: find the icon's draw in our snapshot (the draw whose UV span is ~45x69 texels of
the 512 atlas, i.e. u ~0.088 wide) and read its quad; if it is canvas-sized, `Image.GetDrawingDimensions`/`SetNativeSize` got a zero or wrong
`Sprite.rect` (SpriteAtlas variant scale, `SpriteRenderData.downscaleMultiplier`). Not done here.

## 6. Ranked next steps

| # | Item | Test that decides | Cost |
|---|---|---|---|
| 1 | Planar reflection absent (water) | Switch material keywords and quality level in the bundle (UnityPy); device capability answers | 1-2 h |
| 2 | Loading/Settings quad size | Compare the icon quad and the Sprite data (rect, ppu, atlas variant) in the Switch vs PC bundles | 2-3 h |
| 3 | Make `nvn_health.py` count `no .spv` lines | grep of the message | 10 min |
| 4 | Stale-by-design depth copy | none needed (it matches URP) | - |

## 7. Method note

The PC game + RenderDoc is an oracle: per draw shader NAMES, texture NAMES (`_REFTEXP`, `T_Water_Noise00`) and render-target names, which
the Switch side lacks (hashes only). Grouping the PC draws by shader and render target (`rd1.py`/`rd2.py`-style scripts over `dump.json`)
answers "which pass produces this effect" in minutes; then check whether the same pass exists on our side (render-target classes in the
gpu-memory line, pass list in `snap.txt`).

## 8. UI quad size: findings of the 2026-10-06 session (cause NOT proven, parked)

Evidence gathered (no code changed):

* The loading screen is the `LoadingScreen` prefab (Switch bundle `5d639184...`, PC `568a0885...`). A dump of every RectTransform, Canvas and
  CanvasScaler of the two bundles (UnityPy, 171 objects) is **identical**: same anchors, sizes, pivots, `CanvasScaler` = ScaleWithScreenSize,
  reference 3840x2160, match 0 (width). `LoadingText` is TMP, 36 pt, no auto-size, `isOrthographic=1`, anchored top-left; the "Loading" text
  under `FullBlackScreen` is 72 pt in a 960x120 rect anchored bottom-right with pos (-64, 64). So the asset data cannot explain the defect.
* The PC frame 5843 icon (eid 37086) is `HUD/HUDStandard` with `T_UI_StartMenu_SavingCompleteAnim_Spritesheet`, not a TMP draw. Our snap_13
  has no such draw (7 draws). What we draw instead at that moment are two TMP SDF draws (VS a9a698b0 / FS 3ace82af): draw 3 = R8 32x32
  atlas, UV span 7.7x4 texels, quad 1202x617 at the bottom-left (the white block); draw 4 = R8 1024x512 atlas, 8 glyph quads, first quad
  438x404 for a UV box of 109.8x100.9 texels, i.e. a scale of 3.99/4.00 texel->canvas unit. A 36-72 pt glyph should be ~0.4-0.8 per texel
  of an ~90 pt SDF atlas. Position is wrong too (PC: bottom-right margin 64; ours mid-right/bottom-left), so the layout (rect) and the glyph
  scale are both off, not only one.
* Observation to test next: 3.99 is about 10 x 0.4 (36 pt / ~90 pt sampling size): the TMP `fontScale` factor `(isOrthographic ? 1 : 0.1)`
  or `FaceInfo.pointSize`/`scale` of the font asset may be read wrongly. Not verified: the font asset (`m_fontAsset` file 8, path
  443565887117910916, lives in another bundle) was not dumped yet.
* The full-canvas quad of draw 2 (3840x2160, UV 0..0.5 x 0.4666..0.7478 of 512x512) stays plausible as the 16:9 background.

Decisive test for the next session (2-3 h): dump the font asset (`FaceInfo.m_PointSize`, `m_Scale`, `m_AtlasPadding`) and compute the
expected first-glyph quad of `LoadingText`; if it is ~0.4x the quad in snap_13 the error is in the runtime TMP/uGUI float path
(then microtest `TMP_Text.GenerateTextMesh` pieces or the icalls `Font`/`Sprite` it calls); if it equals ours, the defect is the
text/state fed in (font size or rect read as a different value) and the next probe is the managed fields of the live `TextMeshProUGUI`
(`NX_FIND` on `m_fontSize` 36.0f).

## 9. Water: not started

No new test run. Ranked tests remain as in section 4 (UnityPy of `VFX_RW_Water` keywords and the quality level in the Switch bundle versus PC;
device capability answers). Cheap first step when resuming: check whether the Switch bundles contain the reflection camera / `_REFTEXP`
render feature at all (grep names in the renderer data), which separates "by design on the console" from "capability answer" in minutes.
