# Widescreen, rebuilt (2026-10-15)

Goal: the game at any aspect wider than 16:9 (Galaxy S23 2340x1080 = 19.5:9, 21:9 and 32:9 PC monitors), demo
(`games/castlevania`, 0100D1D027E96000) and full game (`games/castlevania-full`, 0100BA4026E94000). The original port's
design is `widescreen-0610.md` (proven on PC: crop 2340x1080, scene RT 1638x756, Hor+, 57.6 fps); its code was lost.
This is a static rebuild: every address below was read off the binaries with capstone, nothing was run yet.

Switch: `NX_DISPLAY_RES=<w>x<h> | auto | off` (Android: `display_res=` in `config.txt`; the variable wins).
Default: `auto` on Android (like the original APK), `off` on PC until a PC run confirms it.

## Why four pieces (the Unity-Switch player never asks the system)

| # | What | Demo main | Full main | How it is answered |
|---|---|---|---|---|
| 1 | size table `void (int* w, int* h)`: 1280x720 / 1920x1080 from immediates, picked by the operation/performance mode (`main+0x1B446E0` / `+0x1B446F0`) | `0xD37234` | `0xD3A574` | `--hook-wrap`: the original runs, the ints are mapped |
| 2 | window textures: `nvnTextureBuilderSetFlags(9)` + `SetSize2D(0x780, 0x438)` (colour), `SetFlags(8)` + the same size (depth), and the colour of the rebuild path | return addresses `0xD4C768`, `0xD4C800`, `0xD4C9CC` | `0xD4FAA8`, `0xD4FB40`, `0xD4FD0C` | `NX_HLE("nvnTextureBuilderSetSize2D")` that rewrites only calls from those return addresses, then runs the SDK driver's own proc |
| 3 | backbuffer RenderSurface: device vtable `+0x408` called by `main+0xD37340` with `w2 = 0x780, w3 = 0x438` immediates, result stored at `device+0x1E70` | `0xBC37FC` (in 3 device vtables: `0x6B57B40`, `0x6B5B530`, `0x6B5CC70`), lr `0xD373C0` | `0xBC6B3C`, lr `0xD3A700` | function-table entry wrapped; only the call with that lr and that size is changed |
| 4 | screen object size getters: vtable `+0xB0` / `+0xB8` = `ldr w0, [x0, #0xC0]` / `#0xC4` (one vtable each: entries at `0x6B58F50` / `0x6B58F58`) | `0xCA6BFC` / `0xCA6C04`; object = global `0x724B3C0` (`main+0x86B120`) | `0xCA9F3C` / `0xCA9F44`; global `0x7280B40` (`main+0x86E460`) | function-table entries wrapped; the answer is mapped when the pair (`+0xC0`, `+0xC4`) is 16:9 |

What each piece feeds (from the disassembly):

* The size table has four callers: device creation `0xD35D48` (its result goes to `0xD37340(device, w, h)`, which
  writes the second surface `device+0x1E60` w/h at `+0x24..+0x2A`), the startup resolution list `0xD363AC` (its result
  becomes the only entry of `0xCA6820`'s list, `0xCA6A44(obj, 0)` copies it to `obj+0xC0/+0xC4`), and the two
  operation-mode handlers `0xCA6544` / `0xCA660C` (call `obj->vtable[+0x30]` = SetResolution with it).
* `Screen.SetResolution` (`main+0xCA6A74`) **clamps** the size it stores to 1920x1080 (`cmp w21, #0x780; csel`), logs
  when the request is not 16:9 (`|h/w - 0.5625| > 1e-6`), and sets `obj+0xC9` when the request is neither 1280x720
  nor 1920x1080 (then the mode handlers only log). The managed side calls `SetResolution(1920, 1080, true)` or
  `(1280, 720)` (`main+0x1F59E40`, docked or not). So `obj+0xC0` reads 1920 again after any SetResolution, which is
  why piece 4 is needed (the original port's "second window crop 1920x1080, lr `0xD4C468`").
* The resize check `main+0xD4C344` (when `obj+0xC8` is set): calls the two getters, writes them to `device+0x1E60`
  (`+0x24..+0x2A`) and calls the window crop through the pointer at GOT `0x6C299E0` with `(0, 0, w, h)`.
* The window textures do not depend on the size table at all: they are built from immediates (piece 2). The crop
  must fit the texture (`nvn_present.cpp` ignores a crop larger than the texture), so piece 2 always goes with 4.

The game itself is built for many aspects: the managed code has a PC resolution list with 1280x1024, 1650x1050,
1920x1080, **2560x1080, 3440x1440, 5120x1440**, 1920x1200, 2560x1440, 3840x2160 (`main+0x1D34000`), so the layout
and cameras were made for 21:9 and 32:9 on PC; only the Switch player's plumbing pins 16:9.

## Mapping

One rule everywhere: a 16:9 size `(w, h)` the game names becomes `(w * W / 1920, h * H / 1080)` (even, rounded),
so 1920x1080 -> exactly `W x H` and 1280x720 (handheld) -> two thirds of it; any other shape is left alone (the
size table already answered `W x H`, a getter then answers the field as it is).

`auto`: `H = 1080`, `W = even(1080 * aspect)`, aspect clamped to 16:9..32:9; at 16:9 or narrower nothing changes.
Aspect source: Android `plat::screen_size` (the activity window, which draws under the cutout: `shortEdges` in
`android/res/values/styles.xml`, so 2340x1080 on the S23); PC `plat::window_size`, or `NX_RESOLUTION` when the
window does not exist yet (the window opens at 1280x720 without it, so PC `auto` needs `NX_RESOLUTION=2560x1080` or
similar). Resolved once, at the first hook call. Examples: S23 -> 2340x1080; 3440x1440 -> 2520x1080;
5120x1440 -> 3840x1080; 2400x1080 phones -> 2400x1080.

## Differences from the original port

* **SetSize2D is rewritten by return address, not by size.** The original rewrote every builder that asked for
  exactly 1920x1080. The three window-texture calls are now known (`0xD4C764/0xD4C7FC/0xD4C9C8` blr, flags 9/8/9 set
  just before), so a 1920x1080 asset texture or render target can never be resized (its uploads would no longer
  match). Other 1920x1080 builders are logged (`left alone (lr ..., not a window texture)`, first 4) so a run shows
  whether anything else asked for that size. The other SetSize2D users in main (`0xD3E4EC`, `0xD433EC`,
  `0xD44F50`, `0xD46624`; the proc pointer is the global behind GOT `0x6C29838`) take sizes from their callers.
* **Getters map only 16:9 answers** (the original replaced them unconditionally).
* **RenderSurface: by lr** (`0xD373C0`) **and size**, so the other callers of the shared `+0x408` implementation are
  untouched.
* The full game's size table (piece 1) is **not wrapped in the current `gen/main`** (generated with
  `--hook-wrap 0x55b7d0` only). `games/castlevania-full/display_size.cpp` defines `nx_hook_main_00D3A574` with a weak
  reference to `main_00D3A574_orig`, so it links with or without the wrap; the install log says `size table ... NOT
  hooked` until main is regenerated with `--hook-wrap 0x55b7d0 0xd3a574` (only the `code_*.cpp` holding the function
  and `table.cpp` change). Without it, pieces 2-4 still apply: the getters map the 1920x1080 the startup list stored,
  and the resize check (run after the managed `SetResolution(1920, 1080)`, because the getter now answers W != 1920
  and SetResolution sees a change) rewrites `device+0x1E60` and the crop. What stays 16:9 then: the `+0x1E60` size
  until that first resize, and the resolution list entry (`Screen.resolutions`/`currentResolution`) the managed code
  could read. Expected to be enough; a run decides.

## Full game addresses (verified by shape)

`private/castlevania-full/find_equiv.py` (masked instruction words, 24 words) gives one hit each: `0xD37234 ->
0xD3A574`, `0xD37340 -> 0xD3A680`, `0xBC37FC -> 0xBC6B3C`, `0xD4C344 -> 0xD4F684`, `0xCA6A44 -> 0xCA9D84`,
`0xCA6820 -> 0xCA9B60`, `0xCA6544 -> 0xCA9884`, `0xCA660C -> 0xCA994C`, `0xD35D48 -> 0xD39088`,
`0xD363A4 -> 0xD396E4`: the whole region moved by `+0x3340`. Checked by hand: `0xCA9F3C/0xCA9F44` are the two
`ldr w0, [x0, #0xC0/#0xC4]; ret` and sit in one vtable (`0x6B8D418/0x6B8D420`); `0xBC6B3C` is in three device
vtables; `0xD3A6FC` is the `blr` of the RenderSurface call (immediates at `0xD3A6D8/0xD3A6E0`), lr `0xD3A700`;
`0xD4FAA4/0xD4FB3C/0xD4FD08` are the three window-texture `blr`s with `mov w1, #0x780` / `w2 = 0x438`; the
resize check calls `0x86E460` (`adrp 0x7280000; ldr x0, [x8, #0xB40]`). A scan for `mov #0x780` next to
`mov #0x438` lists 17 sites in each build, in the same order (the Unity-player ones all at +0x3340).

## Files

* `games/castlevania/display_size.cpp` (new): the four pieces, `NX_DISPLAY_RES`, `auto`; owns
  `nx_hook_main_00D37234` (the pass-through left `game.cpp`).
* `games/castlevania-full/display_size.cpp` (new): the same with the full game's addresses; weak size-table hook.
* `games/castlevania/game.cpp`, `games/castlevania-full/game.cpp`: `castlevania_display_size_install()` from
  `after_init` (the function table exists then); full game's address table in its header comment.
* `docs/castlevania/studies/SWITCHES.md`: the switch.
* Nothing in `runtime/` or `recomp/`: the SetSize2D HLE is an `NX_HLE` in the game directory (only that game's
  build has it), it calls the SDK driver's proc through `nvn::real_proc`. Compile-checked with `clang++ -fsyntax-only`.

## Log lines to look for (spec from the APK strings)

```
display size: NX_DISPLAY_RES 2340x1080 / auto, screen aspect 2.1667 -> 2340x1080
display size: NX_DISPLAY_RES auto: size table (main+0xD37234) hooked, window texture size hooked; RenderSurface ... wrapped; ... size getters ... wrapped
display size: size table 1920x1080 -> 2340x1080
display size: texture builder <b> 1920x1080 -> 2340x1080          (x2 at start, colour + depth)
display size: backbuffer RenderSurface 1920x1080 -> 2340x1080
display size: object+0xb0 (width) answered 1920, replaced by 2340
nvn: window crop 0,0 2340x1080
```

## To verify with a run

1. PC demo, `NX_DISPLAY_RES=2340x1080`: the lines above; title and the opening cutscene as in `widescreen-0610.md`;
   no `left alone` line (else an unknown 1920x1080 builder exists: look at its lr).
2. PC full game, without regenerating: `size table ... NOT hooked`; does the crop still reach 2340x1080 and the scene
   RT 1638x756? Then regenerate with `0xd3a574` and compare.
3. Android S23 (default `auto`): 2340x1080 frame, no bars; cost of the 22% wider backbuffer and scene RT.
4. Handheld/docked switch (if the runtime ever reports handheld): 1280x720 -> 1560x720 crop inside the 2340x1080
   texture.
5. PC `NX_DISPLAY_RES=auto NX_RESOLUTION=2560x1080` -> 2520x1080.

## Open items (static study)

**Title art, dark strip at the right edge.** The title scene (`afm_scenes_scenes_mainmenu` bundle) is world-space
art seen by a perspective camera (FOV 40 vertical, unrotated, at x 878.6, z -61.5). Its 74 sprite layers
(houses, bridge, arch, fences, z -32..49) reach far to the LEFT of the view (x 650-720 against a 16:9 view edge of
805-860) but stop near the RIGHT edge of the 16:9 view (rough numbers without parent rotations: bridge layer right
edge 915.3 against 907.7 at 16:9 and 914.1 at 19.5:9; arch layer 918.8 against 911.0 / 918.1; the house rows end at
875-921 against 925-950, so something else (one of the 25 mesh renderers, particles) fills them at 16:9). At 19.5:9
Hor+ adds about 6-15 world units at the right at those depths, beyond the authored art: the strip is the edge of the
set, not a rendering fault (the old note "art narrower than 19.5:9" stands, and it explains why only the right side
shows it). No texture in the title bundles is 1920x1080 (the atlas pieces are at most 1024 wide), so the old size-only
SetSize2D rewrite is an unlikely cause. Fixes, cheapest first: (a) accept; (b) on the title only,
shift the camera left by `d * tan(20 deg) * (A - 16/9)` at the art's nearest layer (a hook on the title camera's
transform, managed code: needs the method address from `global-metadata.dat`); (c) pillarbox the title only: answer
16:9 while the main menu scene is loaded (the getters can switch at run time; the resize check follows the dirty
flag `obj+0xC8`, which would have to be set). (c) needs no game knowledge beyond a "menu is up" signal.

**Gameplay camera.** The gameplay virtual camera (`afm_scenes_scenes_playercamera`, `GlobalGameplayVirtualCamera`)
has a `CameraScreenSize` component: `screenSizeType = 1` (enum `ScreenSizeType { Width, Height }` in the metadata
order, so Height), `horizontalScreenUnits 20.0889`, `verticalScreenUnits 11.3` (16:9; the prefab has 19.0222 x 10.7).
Height-fit means the camera keeps 11.3 units of height and shows more width: Hor+ in gameplay too. The confiner is
the game's own `CinemachineConfiner2DSimplified` with a `MinkowkskiShrinker2D` and a baked skeleton
(`BakeConfiner`, `ComputeSkeleton`), per room (`RoomCameraConfiner`, `CameraChunkConfiner`); its field names include
`cameraAspectRatio`, `m_AspectRatio` / `m_PrevAspectRatio` (rebake when the aspect changes), as in Cinemachine's
Confiner2D. If it uses the camera's real aspect, rooms narrower than the wider view centre the camera and show what
lies beyond the room's side walls; if it uses `CameraScreenSize.screenRatio` (horizontal / vertical units = 16/9,
fixed), the camera can reach the room edges as if the view were 16:9 and the extra width shows past the walls. A run
in a narrow vertical shaft tells which. Fix for the second case: make `get_screenRatio` answer `W/H` (or write
`horizontalScreenUnits = verticalScreenUnits * W/H` into the components when they load); the address comes from
`global-metadata.dat` (method `CameraScreenSize.get_screenRatio`), not from code shape (a two-load `fdiv` getter is
everywhere). The PC version ships 21:9/32:9 in its resolution list, so the first case (aspect-aware confiner) is the
likely one.

**HUD anchors.** Every canvas read (`HUD_Canvas`, main menu, game menu) is a `CanvasScaler` in Scale With Screen
Size, reference 3840x2160, `matchWidthOrHeight 0.5`. At 2340x1080 the scale is `sqrt(2340/3840 * 1080/2160) =
0.552` (0.5 at 16:9): the UI is about 10% larger and the canvas is 4239 x 1957 reference units instead of
3840 x 2160, so elements anchored to the corners stay in the corners (Hor+ for the HUD) and full-height layouts lose
about 9% of their height. At 32:9 (3840x1080): 0.707, canvas 5431 x 1527 (-29% height): menus may overlap there.
Fix if needed: `matchWidthOrHeight = 1` (match height) when wider than 16:9, which keeps the UI at its 16:9 size
(canvas 4680 x 2160 at 2340x1080). Done in managed code (`CanvasScaler.HandleScaleWithScreenSize`, UnityEngine.UI)
or by writing the field into each CanvasScaler at `OnEnable`; addresses from the metadata.

**Safe area / notch.** Android draws under the camera hole (`shortEdges`), so with `auto` the S23's hole sits on the
picture at the left or right edge, where the HUD's corner elements are. Unity on Switch reports `Screen.safeArea` =
the whole screen, so the game will not avoid it. Proposal (runtime, shared code, not done here): `display_safe=1`
reads the window's `DisplayCutout` safe insets (JNI `getRootWindowInsets().getDisplayCutout()`), `auto` takes the
aspect of the safe rectangle (S23: ~2250x1080 instead of 2340x1080), and the present pass centres the frame (it
already fits with bars), giving a black band under the hole on both sides.

**Videos.** The clips are 16:9; Unity's `VideoPlayer` aspect mode (`VideoAspectRatio`) decides between pillarbox and
stretch at a wider target. With `NX_VIDEO=1` (FFmpeg) check one clip at 2340x1080; with the stub nothing shows.

**Live resize on PC** (not done): textures sized for the widest allowed aspect, the getters answering the window's
current aspect, and `obj+0xC8` set when the window aspect changes, would let the resize check (`0xD4C344`) follow a
resizable window. Needs the run of item 1 first.
