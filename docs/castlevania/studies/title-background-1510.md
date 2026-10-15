# Title background missing on Linux (2026-10-15)

Symptom (`b3df033`, `docs/media/rebuild/r03-linux-title-card.jpg`): the title card and the menu render over black,
while a snapshot of the scene target `c...f1` shows Notre-Dame, the moon and the clouds, with solid red bands at the top.

## Chain of one title frame (`NX_TRACE_DRAWS`, 9e1815a tree)

| Step | Shader (fs) | Target | Textures |
|---|---|---|---|
| scene: sprites, VFX particles | `845cefd7...`, `cfadb08a...`, `b1b2c40d...` ... | `f1` 1344x756 (fmt 0x38), depth `f3` | art, gradient atlas 512x256, masks |
| depth copy | `dd6e62e0...` | `1a8` | `f3` |
| **colour-grading LUT build** | **`5305ce7c48970ee1`** | **`1a9` 1024x32** | **8 curves 128x1** |
| uber post | `16d6870a2bd388b6` | `f2` | `f1`, 16x16 (`c...13`), **LUT `1a9`** |
| blits | `cc04943a2f30a966` | `f9`, `102`, window | `f1`, `f2` |
| UI (not graded) | `e893f50f...`, `3ace82af...` ... | window | atlases |

## Cause

Ryujinx names a separate texture+sampler pair `fp_t_cb196610_<offsets>` with the two c[2] words **in the order the
shader ORs them**. `set_separate_handle` (`runtime/src/nvn/nvn_spirv_reflect.cpp`) accepted only texture-first
(`w0` in 90.., `w1` in 346..). A static scan of `private/castlevania/spirv` (5,397 modules): 11,721 separate pairs,
**506 of them sampler-first, in 293 shaders**. Those bindings fell through to `set_texture_handle` with bank 196610, did
not resolve, and the draw sampled the zero dummy.

Two of the affected shaders explain the picture:

* `5305ce7c48970ee1`, URP's LUT builder: 7 of its 8 curve textures (words 346/90..104) are sampler-first. The master
  and RGB curves read 0, so the 1024x32 LUT maps every colour to black. The uber post applies that LUT to `f1`: the
  whole scene goes black after post, while the UI, drawn after post without grading, survives. This explains why the
  background is in `f1` but not on screen. It is also the "LUT 1024x32 in every blit" seen before `b3df033`.
* `cfadb08a...`, `28fc4ad9...`, `ae66e61e...`, `c20f4f04...` (RedWine VFX gradient-mapping particles): t0 = (346, 92)
  feeds `textureSize(...).y` (the gradient atlas row count, used as a `1/height` divisor), t1 = (346, 90) is the mask.
  With the dummy, they drew the solid red quads.

Ruled out: render-target persistence and clears (`f1` keeps the background until the post), the post shaders' own
bindings (`16d6870a`: 90/346, 92/346, 94/346; `aeb1000d`, `cc04943a`: 90/346, all texture-first and resolved in the
trace), and Ryujinx handle types 2/3 (the scan finds only type 1 in bank 2; with the swap, every pair resolves).
The game's missing-asset skip mechanism is not involved here: the textures exist and are bound; only our reflection of
the binding was wrong. The upside-down `f1` snapshot was not re-checked because runs are now forbidden. URP renders
off-screen targets flipped on Vulkan-style APIs and the final blit corrects it, and the presented frame is upright.

## Fix

`set_separate_handle` swaps the two words when the first is in the sampler range (346..) and the second is not
(committed in `9e1815a`). The OR is commutative, so the word ranges alone tell texture from sampler.

## Evidence (same tree, only the swap toggled)

* `home-before-menu-black.jpg`: swap disabled, frame 1800: the menu over black.
* `home-after-title.jpg`, `home-after-menu.jpg`: swap enabled (frames 855/975 of a 15-frame dump): the title card
  and the menu over Notre-Dame, the moon, the red clouds and the gargoyles, with no red quads. A second run with the
  swap enabled showed the same at frames 1200 and 1800.

## Open

* Not verified in a run: the LUT contents themselves (an `NX_SNAP_DRAWS` of the `5305ce7c` draw would show black
  before and a gradient after).
* 293 shaders were affected, so other scenes (Settings, gameplay VFX, pause menu) should also look different after
  `9e1815a`.
