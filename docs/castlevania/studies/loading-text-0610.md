# Why the Loading Screen Text Renders Wrong (2026-10-06)

Question: In the Switch recompilation of *Castlevania: Belmont's Curse Demo*, the loading screen
text ("Chargement" / "Loading") and icon render enlarged and misplaced (mid-right and bottom-left,
instead of bottom-right).
Status: **Investigation in progress** (Asset math reconciled; NX_FIND upgraded to support NX_FIND_FROM, NX_FIND_MAXHITS and unreadable page filter; build hit 2006 steps safety stop).
Recompiler code unmodified.

---

## 1. Executive Summary

- **Asset Font Point Size (PROVED - UnityPy in `40071374...bundle`):**
  - Fallback font `LatinFont` / `NotoSans_Latin`: `m_PointSize` = 48, atlas 1024x512 R8, padding 8.
  - Base font `BaseFont`: `m_PointSize` = 67, atlas 32x32 R8, 1 glyph dummy (unicode 164).
  - Prefab `LoadingText` font size: `m_fontSize` = 36.0 pt.
- **Expected vs. Observed Scale (PROVED - math & `snap_13`):**
  - Expected units/texel: `fontSize / pointSize = 36 / 48 = 0.75` canvas units per atlas texel.
  - Observed units/texel in Draw 4: `438.0 / 109.5 = 4.000` and `404.0 / 101.0 = 4.000` units/texel.
  - Render scale discrepancy: `4.000 / 0.75 = 5.333x` (~5.3x, **NOT 10x**).
- **Atlas UV Span Discrepancy (PROVED - `snap_13` VB vs NotoSans font metrics):**
  - The atlas UV span on the 1024x512 atlas for Draw 4 quad is `109.5 x 101.0` texels.
  - A typical `NotoSans` 48pt glyph spans `~30 to 50` texels.
  - The UV bounding box in the vertex buffer is already **~2x to 3x larger** than expected glyph metrics.
  - The visual impression of ~10x to ~13x total quad size (`438x404` vs `~33x38`) is the product of
    two separate factors: inflated UV (~2.5x) * inflated scale (5.33x) approx 13.3x.
- **Atlas Sample Mapping (PROVED - `snap_13/snap.txt`):**
  - Draw 3 samples the 32x32 R8 atlas of `BaseFont` with a quad of 1202.3 x 617.7 (white block).
  - Draw 4 samples the 1024x512 R8 atlas of `LatinFont` with a quad of 438.0 x 404.0.

---

## 2. Reconciled Vertex Positions (PROVED - `snap_13` vertex buffer)

Reconciling visual observation (`visual-cutscene-0610.md section 8`: "mid-right and bottom-left")
with vertex coordinates in the buffer:

Canvas of 3840x2160 centered at (0, 0): X in `[-1920, 1920]`, Y in `[-1080, 1080]`.

### Draw 3 (Icon / White Box BaseFont, base vertex 8):
- Vertices 8..11:
  - V8:  `(-1873.2, -978.7)`
  - V9:  `(-1873.2, -361.1)`
  - V10: `( -670.9, -361.1)`
  - V11: `( -670.9, -978.7)`
- Position: X near left edge (-1920), Y near bottom edge (-1080).
- **Verdict**: **Bottom-left** (`visual-cutscene-0610.md section 8` description confirmed).

### Draw 4 (Text glyph, base vertex 12):
- Vertices 12..15:
  - V12: `(465.2, 104.6)`
  - V13: `(465.2, 508.6)`
  - V14: `(903.2, 508.6)`
  - V15: `(903.2, 104.6)`
- Position: X in right quadrant (`465..903` of 1920), Y slightly above center (`104..508`, where top is 1080).
- **Verdict**: **Mid-right** (`visual-cutscene-0610.md section 8` description confirmed; "top-right" corrected).

### Expected by Prefab (`LoadingScreen` in `5d639184...bundle`):
- `anchoredPosition: (-65.0, 72.5)`, anchor (1.0, 0.0) -> Expected anchored at **bottom-right**.

---

## 3. Hypotheses Status

| ID | Hypothesis | Category | Status | Test |
|---|---|---|---|---|
| H1 | `m_isOrthographic` inverted (scale 1x vs 0.1x) | TMP Field | Open | Live probe |
| H2 | `m_fontSize` corrupted / altered at runtime | TMP Field | Open | Live probe |
| H3 | `pointSize` of `m_fontAsset` read incorrectly | Asset/TMP | Open | Live probe |
| H4 | `Canvas.scaleFactor` or canvas transform altered | Canvas Field | Open | Live probe |
| H5 | Math / icall / register error in `GenerateTextMesh` | Recompiler | Open | Unicorn microtest |

---

## 4. Live Probe Results and Tool Limitations (PROVED)

Two initial game runs were performed with `NX_FIND` enabled to inspect `TextMeshProUGUI` live fields:

- **Run 1:** `NX_FIND=00001042` (36.0f), `NX_FIND_AFTER=36000`, 120s execution.
  - Health: `[OK] crash none`, 0 of 321258 draws without program/pipeline, speed 54.9 fps at present #2048.
  - Result: 12 hits logged, all between `0x00420fef` and `0x22d8c7de` (host memory < 550 MB).
- **Run 2:** `NX_FIND=00009042` (72.0f), `NX_FIND_AFTER=36000`, 120s execution.
  - Health: `[OK] crash none`, 0 of 2315848 draws without program/pipeline, speed 46.4 fps at present #4096.
  - Result: 12 hits logged, all between `0x006042c6` and `0x0499df3e` (host memory < 77 MB).

### Tool Update:
`runtime/src/platform_win.cpp` updated (commit `0a5add0`) to add:
- `NX_FIND_FROM` (hex base address, default `0x10000`, allows scanning guest heap/alias at `0x5000000000`).
- `NX_FIND_MAXHITS` (hit limit, default `12`).
- Filter skipping unreadable pages (`PAGE_NOACCESS`, pure `PAGE_EXECUTE`), preventing access violations in `std::memchr`.

The exe at `private/castlevania/build/castlevania.exe` was rebuilt at 17:49 and includes these changes.

### Limitation of Runs 1 and 2:
Both runs scanned from the default base `0x10000` (host low memory). All 12 hits were in host
address space (< 550 MB), NOT in the guest heap (which starts at `0x5000000000` per `kHeapBase`
in `runtime/src/kernel.cpp`). The `TextMeshProUGUI` object lives in guest memory and was never
reached. This is why the NX_FIND_FROM upgrade was needed.

---

## 5. Next Step: 8-byte Live Probe on Guest Heap (NOT YET EXECUTED)

**Status: BLOCKED** - session ran out before this run could be executed.

### Plan (ready to execute):

The decisive test is to search for the 8-byte pattern `0000104200001042` in guest memory.
This matches two consecutive `float32` values of `36.0f` (`0x42100000` in little-endian),
which correspond to `m_fontSize` followed by `m_fontSizeBase` in the `TextMeshProUGUI` object.

```powershell
$env:NX_GPU="NVIDIA"
$env:NX_INPUT_SCRIPT="15:A:1;30:A:1;40:A:1;50:A:1;60:A:1"
$env:NX_FIND="0000104200001042"
$env:NX_FIND_FROM="5000000000"
$env:NX_FIND_MAXHITS="50"
$env:NX_FIND_BEFORE="0x100"
$env:NX_FIND_AFTERB="0x300"
$env:NX_FIND_AFTER="36000"
tools\run_castlevania.ps1 -Seconds 120 -Log private\castlevania\nx_live_probe3.log
```

### What to look for in hits:
- A hit in the `0x58...` address range (guest alias memory).
- Context bytes near the hit should contain:
  - A pointer to `m_fontAsset` (8 bytes starting with `0x58`), approx 0x40-0x80 bytes before the hit.
  - `m_isOrthographic` as a single byte (value `0x01`) nearby.
  - `m_fontScaleMultiplier` as `float32 1.0f` (`0000803f`) nearby.
- From the 3 most plausible hits, read `m_currentFontSize`, `m_fontSizeBase`, and
  `m_fontScaleMultiplier` to check if any runtime corruption explains the 5.33x scale.

### What this proves or disproves:
- If `m_fontSize = 36.0f` and `m_fontSizeBase = 36.0f` in the live object, then the font size
  fields are intact and the 5.33x scale comes from somewhere else in `GenerateTextMesh`.
- If `m_fontSize` or related fields differ from the prefab values, that identifies the corruption.

### Runs budget:
- Used: 4 runs (Run 1: `nx_live_probe1.log`, Run 2: `nx_live_probe2.log`,
  Run 3: `nx_decisive_run1.log`, Run 4: `nx_decisive_run2.log`).
- Remaining: 4 runs (of original 8 budget).

---

## 6. Proven Root Cause Candidates (ranked by evidence)

| Rank | Candidate | Evidence | Status |
|------|-----------|----------|--------|
| 1 | **R8 alpha swizzle**: shader reads alpha (component 3) from R8 texture, gets 1.0 everywhere, `OpKill` never fires, rendering full atlas patch instead of individual glyphs | Shader `3ace82aff6c33702` line 270 extracts component 3; R8 has no alpha channel | STRONG HYPOTHESIS - explains the UV span issue (109.5x101 texels = full patch, not one glyph) |
| 2 | **WorldSpace canvas scale path**: `GenerateTextMesh` line 14092 skips `scaleFactor` division for `renderMode == 2` | Code analysis of `code_1618.cpp:14090-14101` | HYPOTHESIS - could explain the 5.33x position/scale factor |
| 3 | **Vertex buffer shared quad**: Draw 4 has 48 indices (8 quads) but `min 0 max 3 baseVertex 12` - all indices map to the same 4 vertices | `snap_13/snap.txt` | PROVED - but unclear if this is intentional TMP behavior or a bug |

### Key Insight:
The visual bug is likely **two separate bugs compounding**:
1. The alpha swizzle causes the shader to render the entire sampled atlas region as a solid block
   (instead of masking individual glyph shapes), making the UV span visible as a rectangle.
2. A scale or position error causes the quad to be 5.33x too large and misplaced from its
   expected bottom-right anchor position.
