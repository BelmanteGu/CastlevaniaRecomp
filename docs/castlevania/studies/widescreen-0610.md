# Widescreen (non 16:9) display size, 2026-10-08

Goal: run the Switch Unity build at another aspect (target: Galaxy S23 2340x1080, 19.5:9). Switch: `NX_DISPLAY_RES=<w>x<h>`,
off by default (without it nothing changes: window crop 1280x720 then 1920x1080, scene RT 1344x756, frame 1920x1080).

## Findings (PROVEN by logs of the PC build)
* Unity-Switch ignores the system size. `main+0xD37234(int* w, int* h)` writes 1280x720 (normal) or 1920x1080 from a fixed table and
  is called with direct `bl` (window creation, device creation, mode-change handlers main+0xCA6544 / 0xCA660C). The existing
  `NX_DISPLAY_RES` in `runtime/src/svc_am.cpp` (AM cmd 60) is never asked by the game.
* Four fixed/derived sizes had to change, none alone was enough:
  1. the size table (hooked with `--hook-wrap 0xd37234`: the original runs, then the ints are overwritten);
  2. the window textures and depth: `nvnTextureBuilderSetSize2D` with a fixed 1920x1080 (any builder with exactly that size is
     rewritten, so the crop never exceeds the texture, `nvn_vk.cpp:812`);
  3. the backbuffer RenderSurface: the device's vtable slot +0x408 (main+0xBC37FC) is called by `main+0xD37340` with fixed
     0x780 x 0x438 (w in x2, h in x3); its function-table entry is wrapped;
  4. the size getters (vtable +0xb0 / +0xb8 of the object `main+0x86B120` returns, main+0xCA6BFC / main+0xCA6C04): the resize check
     `main+0xD4C344` writes their answers as the logical size and as the window crop. Before wrapping, a second `window crop 1920x1080`
     (lr main+0xD4C468) undid the first one and the scene RT stayed 1344x756 (0.7 x 1920x1080).
* With 1-4: crop 2340x1080, scene RT 1638x756 (0.7 x 2340 x 1080), final frame 2340x1080, health clean, 57.6 fps.

## Code
* `games/castlevania/display_size.cpp` (new, globbed by CMake): the hooks above; `game.cpp` calls `install_display_size()`.
* Regeneration of main now needs both wraps (only `code_275.cpp` and `table.cpp` change; build = 6 steps):
  `private\venv\Scripts\python.exe -m recomp private\castlevania\exefs\main private\castlevania\gen\main --name main --base 0x4000000000 --hook-wrap 0x558490 0xd37234`
  A gen/main without `0xd37234` does not link (`nx_hook_main_00D37234` undefined).
* The `SetSize2D` HLE is registered for the castlevania build only; without the variable it passes the call to the SDK driver unchanged.

## Observed (PC, 2340x1080, snapshots at present #1200 and #3000)
* Title: the art fills the whole width (more scenery to the sides; Hor+), the card and "Iniciar" are centred; the far right edge
  shows cut/garbled strips of the background art (art is narrower than 19.5:9), the UI is not stretched.
* Opening cutscene: the picture fills 2340 wide, with black bars above and below (cinematic bars), more scenery at the left and right
  than in 16:9; no stretching. Not checked: in-game HUD, Cinemachine confiner, safe area/notch, video cutscenes (video stub).

## Open
* In-game (stage) camera, HUD anchoring, 2340 wide backbuffer cost on the phone, whether getter wrapping (4) is needed once 1-3 are
  in (not tested separately), the 8-run limit was not reached. Android: the same env var would be set in `platform_android.cpp`.
