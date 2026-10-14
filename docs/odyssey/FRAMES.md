# Odyssey: every picture change of the first two minutes (2026-10-14)

Headless run (`NX_HEADLESS=1`), the pad scripted with `NX_INPUT_SCRIPT` (A every ~12 s), one presented frame a second
(`NX_DUMP_FRAMES=60`), then only the frames that differ from the one before. Frame files: [frames/](frames/), the
sheet: [contact_sheet.png](contact_sheet.png). Language: English (US), the game has no Portuguese.

![sheet](contact_sheet.png)

| # | Frame | What it is | Problems seen |
|---|---|---|---|
| 1-3 | black | the first presented frames | none known: the game fades in from black |
| 120-300 | Joy-Con screen | "Try playing with detached Joy-Con controllers." (+ the three control styles, the strap guide in the olive panel) | **magenta square** next to the logo |
| 720 | world map, red | the title background | magenta square |
| 840-960 | main menu | Resume / Resume 2P / New Game / Action Guide / Options, Mario and Cappy | magenta square |
| 1080, 1140 | map, then the yellow card | "Next Objective: Cappy of the Cap Kingdom" | magenta square |
| 1320 | black | the scene loads | none |
| 1380-1800 | **the 3D scene** | the Cap Kingdom's tower seen from above, Mario and Cappy: models, textures, depth, particles, shadows | dark and flat (no sky colour, ambient looks low) |
| 1860-3360 | same scene | | **blown-out white blocks** spreading from the top: a bloom / exposure / tone-map pass out of range, stepped like a block-compressed or mip chain error |

## Problems to fix, in order

1. **Blown-out white blocks from frame 1860 on** (the 3D scene). Candidates: the bloom/blur chain, auto exposure or
   luminance reduction (compute), a depth-of-field pass, or ASTC/BCn blocks of a streamed texture.
2. **Magenta square, top left, from the Joy-Con screen on.** It is inside the 1600x900 scene texture the UI draws
   first. [magenta_ui_draws.png](magenta_ui_draws.png): the first draws of each UI pass (top-left corner of the
   target); the square is there from the very first. Probably a layout pane whose texture is the movie / video one
   (the movie player is hooked to do nothing).
3. **The scene is dark and flat** at 1380-1800: lights, sky and fog still to check.

## Fixed while getting here

- Language: the SDK caches `GetAvailableLanguageCodes` and `LanguageCode::Make(i)` indexes it; the list had one entry,
  so index 0 (Japanese) answered "en-US" and the game fell back to JPja. The `set` service now returns the console's
  15 codes in order.
- Save thread abort after the title: `nn::fs::CreateFile` of SDK 3 has an option word (and `CommitSaveData`, rename,
  delete directory, free space exist only there).
- **Render targets that were copies of a texture struct** (the biggest one): the game makes the target on its stack
  and copies the struct; by replay time the stack is reused. A texture now carries a tag written into the guest struct
  at `TextureInitialize`; a copy resolves by the tag, to the live texture or to a stash that keeps retired tagged
  textures (host key `0xC...|id`, 8192 at most, the recently used ones kept). Before: 3.4 million draws landed nowhere
  and every 3D frame was black.
- Depth image named as a colour target (Metal aborted): it is used as depth.
- Movie player (subsdk0 not loaded): its two worker threads return at once (`NX_HOOKS` in the generator,
  `nx_game_hook` in `games/odyssey/game.cpp`).
