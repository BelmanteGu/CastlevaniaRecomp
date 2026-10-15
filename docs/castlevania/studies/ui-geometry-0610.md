# Why the UI geometry the game builds on the CPU is wrong (2026-10-06, partial)

Question: the renderer draws correctly what it is given (Motion Twin logo, title, TMP list menu), but the Evil Empire
logo, the loading screen text, the settings screen and the bats are wrong, and the wrong numbers are already in the
vertex buffer the game fills. Status: **cause not proven**; a lot is excluded and the search is narrowed to one function
family. Nothing below was changed in the recompiler.

## 1. Executive summary

- The instruction recompiler is **not** the suspect any more: the full difftest of the Castlevania `main` is clean.
- The **data are not corrupted**: the logo's Sprite record (rect, textureRect, uvTransform, 148 vertices) is byte-identical
  in guest memory and in the bundle. The bundle read/decompression path is fine for it.
- The vertex buffer is a faithful copy (guest function `main+0x116a580`, a UIVertex batcher that scales the colour alpha)
  of a CanvasRenderer vertex array that is **already wrong**. The wrong numbers are made upstream, in the managed
  `Image` mesh generation (`GenerateSimpleSprite` with `preserveAspect`) or in the engine icalls it uses
  (`DataUtility.GetOuterUV`, `GetPadding`, sprite size).
- Most likely cause (confidence about 35 percent, no decisive test yet): the code that turns the (correct) sprite data
  into the outer UV and padding returns values that do not come from this sprite. See section 4.

## 2. Hypotheses

| H | Evidence for | Evidence against | Result |
|---|---|---|---|
| H1 recompiler / FP semantics | exact factors 4 and 4/3 look like lane or shift errors | difftest: 1513 shapes, 2864 tests, 34368 runs, 0 failures | not an instruction form; open only for data-dependent FP (rounding mode, estimates) |
| H2 wrong HLE input (screen, dpi) | canvas 3840x2160 vs screen 1920x1080 | the fade overlay (same canvas) and the whole title come out exact | no evidence |
| H3 animation frozen on frame 0 | quad identical at #300 and #320 | vertex alpha differs between ring slots of the same VB (00, 05, 13, 28, 42, ff seen), so the fade does run | not frozen, but its sizes may still be wrong |
| H4 GPU readback | none | none | dropped |
| H5 bundle data corrupted (coordinator) | would explain "right in some places" | Sprite RD and vertices equal in memory and bundle | **refuted** for the logo sprite |

## 3. Difftest of the Castlevania main

`python -m tests.difftest private/castlevania/exefs/main <dir>` (VS dev shell, clang-cl, defaults: 2 per shape, 12 random
states): **1513 shapes, 2864 tests, 34368 runs, 0 failing shapes**; skipped: 2 `unhandled mov`. Limits: `frecpe` and
`frsqrte` may be more precise than the hardware estimate (allowed by the test), random states rarely hit rounding
edge cases, FPCR modes (FZ, DN, AH) are not varied.

## 4. The Evil Empire logo, in numbers

Draw (snap_34): quad x -745.635..732.158, y -125.713..126.611, UV u 0.09476..0.89791, v 0.22671..0.77524, vertex colour
alpha 0x42, 1024x1024 ASTC 6x6 texture.

- Asset (bundle `5765c6d2...` prefabs, `11da0b61...` textures, read with UnityPy): sprite `T_UI_StartMenu_Logo_EvilEmpire`,
  rect 1024x1024, PPU 25, **tight mesh** of 148 vertices, textureRect (199.08, 75.04, 616.85 x 866.93) = a **portrait**
  box; its outer UV should be u 0.194..0.797, v 0.073..0.920. The Image components of all logos are `Simple`,
  `preserveAspect = 1`, `useSpriteMesh = 0`.
- Memory (frozen at present #256 with the new `NX_FIND`): the native Sprite holds textureRect (199.08, 75.04, 616.85,
  866.93), textureRectOffset, atlasRectOffset (-1,-1), uvTransform (25, 512, 25, 512) and the texture size 1024x1024:
  all equal to the bundle. The vertex stream (-5.16,-4.2,0; -4.92,-5.8,0; ...) is also equal. So the inputs are right.
- The UV box the draw actually uses (822x562 texels) is **not** the sprite's box: against it, u is x1.3333 (4/3) wide and v
  x0.648; the centres agree to 0.5 percent (0.4963/0.5010 against 0.4956/0.4966). The quad aspect (5.857) is 4.00x the
  UV box aspect (1.464): the 4.0 the coordinator noted is a property of these two outputs, not of one input.
- No RectTransform with size (1840, 460) exists in memory (searched), so the "1840x460 rect" reading of the numbers
  is a coincidence of the algebra, not a found value.
- The per-vertex ring of the dynamic VB (4 slots, 0x400 apart) contains the same geometry with different alpha, and a
  per-renderer structure holds the four corners (-745.6,-125.7), (-732.2,-126.6), (732.2,126.6), (745.6,125.7), i.e.
  min, -max, max, -min: a symmetric bounds record, not a rectangle.

### Vertex buffer writer

Stores into the VB ring (`5916c01260/1660/1c60/2260`, one per frame, offsets +0x20/+0x24/+0x28/+0x2c of each vertex)
come from host `castlevania.exe+14453e63b / 14453e646 / 14453f95e / 14453f9c6`, all in the guest function
**`main+0x116a580`** (engine code, below `0x510f180`, so no C# name from `tools/il2cpp_addr.py`). It copies 76-byte
UIVertex records from a source array (e.g. `590d8c5e00`; x8/x19 point into it) and multiplies the colour alpha by a
float (0.98 in the sample). Source and destination positions are equal: the geometry is wrong before this function.
The writer of that source array (the CanvasRenderer vertex list filled by managed `Image.OnPopulateMesh`) was not
captured: the heap addresses move between runs and a watch armed on one run rarely sees the next rebuild.

## 5. Right versus wrong (what is known)

| Case | System | Asset | Sprite | Verdict |
|---|---|---|---|---|
| Motion Twin logo | uGUI Image, Simple, preserveAspect | same bundle as Evil Empire | tight mesh, PPU 50, 137 vertices, textureRect 715x1024 (full height), ASTC 8x8 | right |
| Evil Empire logo | uGUI Image, Simple, preserveAspect | same bundle | tight mesh, PPU 25, 148 vertices, textureRect 617x867, ASTC 6x6 | wrong |
| Title, list menu text | uGUI + TMP | resident / bundle | no tight meshes (panel, glyph quads) | right |
| Loading text/icon | TMP SDF (FS 3ace82...) | bundle | glyph quads 4x the texel region, one R8 32x32 icon with a 1202x617 quad | wrong |
| Settings, bats | uGUI, particles | bundle | not examined | wrong |

What the wrong cases share that the right ones do not is **not** established. Candidates still open: the logo is the
only tight-mesh sprite among the verified cases that has PPU 25 and a portrait textureRect inside a square rect; the
loading and settings screens are scene content drawn in the first frames after a scene load. Note that Motion Twin and
Evil Empire use the same prefab type and the same shader, so shader, bundle origin and canvas are not the separator;
the sprite (tight mesh, PPU, aspect) is the only asset-side difference seen.

## 6. Plan (first decisive tests)

1. Find the managed writer of the source array: run with `NX_FIND_FILE` + `NX_FIND_WATCH` on the **position** pair of
   vertex 8 *and* a watch armed one frame earlier (trigger at present #250, resume, re-find). Better: record, at the
   trigger, the guest `x0` of the `Image.GenerateSimpleSprite` frame by watching the 16 bytes of the `Vector4 v`.
   Then symbolize with `tools/il2cpp_addr.py`; 2-3 h.
2. If the writer is IL2CPP code, microtest its float sequence in Unicorn with the dumped inputs (padding, sprite size,
   rect): if equal to the hardware result it is an input from an icall (`GetOuterUV` / `GetPadding`), which is engine
   code; then trace those two native functions the same way (each returns a Vector4 that can be read from `x8`).
3. Check `Rect.size`/`sizeDelta` of the Image's RectTransform and the sprite pointer it holds: if it holds another
   sprite (a different asset with a landscape box), the wrong thing is the asset reference, not arithmetic.

## 7. What is not the cause

Shader (the same FS draws the correct title panel), the replay/vertex fetch (the VB equals the CPU array), instruction
forms (difftest), bundle decompression of the sprite data, the dynamic resolution, the docked/display settings.

## 8. Instrumentation (commit separate; `runtime/src/platform_win.cpp`)

`NX_PWATCH=<begin>-<end>` (+`NX_PWATCH_AFTER=ms`): page-protection write watch, every thread, logs host PC (use
`tools/symbolize.py`) and guest registers. `NX_FIND=<hex>[,<hex>]` with `NX_FIND_AFTER=ms`, `NX_FIND_FILE=<path>`
(freeze all threads when the file appears, scan, resume), `NX_FIND_BEFORE/NX_FIND_AFTERB` (context bytes),
`NX_FIND_WATCH=1` (then watch every hit). The file is now over 700 lines and should be split when this tooling is kept.
