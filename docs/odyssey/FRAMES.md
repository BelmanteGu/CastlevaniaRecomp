# Odyssey: every picture change of the first two minutes (2026-10-14)

Headless run (`NX_HEADLESS=1`), the pad scripted with `NX_INPUT_SCRIPT` (A every ~12 s), one presented frame a second
(`NX_DUMP_FRAMES=60`), then only the frames that differ from the one before. Frame files: [frames/](frames/), the
sheet: [contact_sheet.png](contact_sheet.png). Language: English (US), the game has no Portuguese.

![sheet](contact_sheet.png)

| # | Frame | What it is | Problems seen |
|---|---|---|---|
| 1-3 | black | the first presented frames | none known: the game fades in from black |
| 120 | Joy-Con screen fading in | "Try playing with detached Joy-Con controllers" | **magenta square** next to the logo; the text is cut at the right edge ("controlle") |
| 180, 300 | same, full | | magenta square; at 300 an **olive strip** on the right edge (the panel on the right is half in) |
| 660 | world map, red | the title background | magenta square |
| 900 | main menu | Resume / Resume 2P / New Game / Action Guide / Options | magenta square; the menu list runs off the bottom edge (Options is cut) |
| 1140, 1200 | "Next Objective: Cappy of the Cap Kingdom" | the pre-game card, yellow | magenta square |
| 1380 on | black | after the card the picture stays black to the end of the run | **the scene never shows**: the 3D passes run (G-buffer, depth, ~10k-index models) but nothing reaches the screen |

## Problems to fix, in order

1. **Magenta square, top left, from the Joy-Con screen on.** It is inside the 1600x900 scene texture the UI draws
   first (draw 10074 of a frame, `vs b157817611dd7497 fs 206cabb71894e754` samples `1600x900 f38`), not in the final
   blit. [magenta_ui_draws.png](magenta_ui_draws.png): the first draws of each UI pass (top-left corner of the
   target); the square is there from the very first. Next: find the draw of the scene pass that writes it.
2. **Black after the objective card.** The game moves into its gameplay scene (movie hooks idle, no crash), the
   passes run, the picture stays black.
3. **Text cut at the right edge** on the Joy-Con screen (the string is wider than its pane, as if the font's
   advances were short): compare with the layout's own width.
4. **Menu clipped at the bottom** and the **olive strip** at the right edge of frame 300: probably the same layout
   cropping (the viewport/scissor of that pane).

## Fixed while getting here

- Language: the SDK caches `GetAvailableLanguageCodes` and `LanguageCode::Make(i)` indexes it; the list had one entry,
  so index 0 (Japanese) answered "en-US" and the game fell back to JPja. The `set` service now returns the console's
  15 codes in order.
- Save thread abort after the title: `nn::fs::CreateFile` of SDK 3 has an option word (and `CommitSaveData`, rename,
  delete directory, free space exist only there).
- Depth image named as a colour target (Metal aborted): it is used as depth.
- Movie player (subsdk0 not loaded): its two worker threads return at once (`NX_HOOKS` in the generator,
  `nx_game_hook` in `games/odyssey/game.cpp`).
