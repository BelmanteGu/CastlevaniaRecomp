# Ultrawide camera: the framing at 16:9, the picture wide (2026-12-04)

Full game (`games/castlevania-full`, update v131072). Fix: [`camera_aspect.cpp`](../../../games/castlevania-full/camera_aspect.cpp),
commit `3d8dc0c`. On by default whenever the game is told a screen wider than 16:9 (`NX_DISPLAY_RES` / `display_res`,
the Android default `auto`); `NX_CAMERA_169=0` turns it off.

## The bug

Reported on the Galaxy S23 (2340x1080, 19.5:9) and reproduced on the PC at 21:9 (`NX_DISPLAY_RES=2560x1080`), never
at 16:9. In the prison tower (Paris Streets, the climb to Jeanne d'Arc) the camera "rose and did not come back down":

- going up the tower, the camera stayed on the staircase room below while the player stood at the window above, then
  lost the player (off the screen);
- the same save, the same spot, at 16:9: the camera followed.

Same save, headless, walking the same steps (16:9 top, 21:9 bottom, starting at x -348.79, y 246.01):

| | 16:9 | 21:9 before | 21:9 with the fix |
|---|---|---|---|
| camera | centred on the player at the window, upper room visible | stuck one chunk lower (staircase), player at the top edge | as 16:9 |

No scripted sequence or timeline ran during it (`probe_seq.cpp` logged nothing): the camera was not waiting for a
cutscene, the framing logic itself picked the wrong place.

## Cause

The rooms are built from 16:9 chunks (`RoomData` chunks, `WorldInstance.FindRoomInstanceWithActiveChunkAtCoord`). The
camera is kept inside the room's active chunks by:

- `CameraManagerSystem.ClampToBounds(position, zoom, target)` (`main+0x1E4A330`), which reads the main camera's
  `Camera.get_aspect` (`main+0x4D774B0`);
- the Cinemachine confiner extensions (`RedWineCameraConfiner` `main+0x1BC6890`, `CameraChunkConfiner`), run by
  `CinemachineBrain`, which works from the lens the brain snapshots from the camera
  (`LensSettings.SnapshotCameraReadOnlyProperties` also calls `get_aspect`).

Wider than 16:9, the half-width they clamp with is larger than a one-chunk-wide room (the tower), and the clamp settles
on the wrong chunk. Only the bracket around `CameraManagerSystem` alone did not change anything; with
`CinemachineBrain` bracketed too, the camera behaved as at 16:9.

## The fix

Around three updates, the main camera's aspect is set to 16:9 and reset afterwards:

| Wrapped (function table) | RVA |
|---|---|
| `CameraManagerSystem.UpdateEntities(EntityContext)` | `0x1E47370` |
| `CinemachineBrain.LateUpdate()` | `0x216AF20` |
| `CinemachineBrain.ManualUpdate()` | `0x2169FC0` |

Inside: `Camera.get_main` (`0x4D7B790`), `get_aspect` (`0x4D774B0`); when wider than 16:9 + 0.01, `set_aspect(16/9)`
(`0x4D77500`), the original runs, then `ResetAspect()` (`0x4D77570`). The render reads the camera after these updates,
so the picture keeps the screen's own aspect (no stretch: checked on the frames).

These three are reached through the function table, so the bracket works in the recompiled build (PC) as well as in
native mode (Android). `ClampToBounds` and `get_aspect` themselves are called directly by the recompiled code and could
not be hooked on the PC.

Scope: every room and every camera driven by `CinemachineBrain` (gameplay, boss intros, the tower vista). The user
checked it to the second boss (2026-12-04).

### Limits

- Near the side edge of a narrow room the wider picture still shows what lies beyond the room (black, or the
  neighbouring room): the framing thinks 16:9, the screen shows more. As before the fix; it does not affect play.
- The menus are a separate issue: their layout is made for 16:9 and pieces overlap at 21:9 (the Equipment tab: the
  arcana card over the "Arcanas" header). Planned: menus at 16:9 centred with side bars, gameplay and HUD wide.

## How it was found (tools kept in the tree)

| Tool | Switch | What it gives |
|---|---|---|
| [`debug_teleport.cpp`](../../../games/castlevania-full/debug_teleport.cpp) | `NX_DEBUG_TP=1` | `player_pos` (the player's world position, every second) in the data folder; `debug_tp` (`<id> <x> <y>`) moves the player (Transform + `InterpolatedTransform`, the room must be loaded); **Y on the in-game map writes the cursor's position as the save's spawn point** (`playerSave.position`): reload the save (restart the game) and the room is loaded with the player there |
| [`probe_seq.cpp`](../../../games/castlevania-full/probe_seq.cpp) | on (`NX_PROBE_SEQ=0` off) | every `SequenceStep` run / end and the `TimelineEvents` a director step waits for |
| [`probe_camera.cpp`](../../../games/castlevania-full/probe_camera.cpp) | `NX_PROBE_CAMERA=1` | `RedWineCameraConfiner`'s callback (it never fired through the table: the confiner is reached directly) |
| [`probe_trace.cpp`](../../../games/castlevania-full/probe_trace.cpp) | `NX_TRACE_FILE=<file>` | logs the first calls of up to 256 listed methods (`<hex offset> <name>` lines): which of a class's methods are reachable through the table |
| [`probe_debugtools.cpp`](../../../games/castlevania-full/probe_debugtools.cpp) | `NX_PROBE_DEBUG=1` | the developers' tools (`FreeCameraDebug` flying mode, `GameplayDebug`, `TeleportationDebug`) are compiled in but not placed in the release scenes; only `PlayerDebugState` is on the player |
| `dump_frames` file in the data folder | runtime | `<count> <every>`: dumps the next presented frames while playing (the Wayland window cannot be screen-recorded) |

Map teleport, from the map: `LevelMapController.OnMarkerSelectionOpened` (`0x1DB9010`, through the table) and
`LevelMapMarkersController._currentPlaceMarkerPosition` (controller `+0x30`, then `+0x48`); the marker's position is in
world coordinates. `MapMarkersComponent.AddMarker` and `OpenPlaceMarkersSelection` are called directly (not hookable on
the PC).

### The save, for reproducing a spot

`user/save/BuildSave_0` is JSON (`version` 1.1.3). Progression flags are asset GUIDs; the names come from the game's
bundles (UnityPy, `MonoBehaviour` raw data containing the GUID string):

| GUID | Name |
|---|---|
| `20c378a72ad9c664686476a360b99777` | `Leon_Defeated_ID` |
| `641325fec3360bb459c879275fdee639` | `Jeanne_Defeated_ID` |
| `def1c59fc40593e4fac379cef9eb3d03` | `MC_CharacterDataModificator_Joan` |
| `93c0209ce63d94a4db64fdd72ce6f5e2` / `c8e42e027e7dbd346aa2780e1e0ccfb6` | `MC_Progression_HasSeenPrisonTowerVistaRight` / `Left` |
| `a71d04ec08ebd9d4ca8de5cfe1a110d7` | `MainObjective_DeckAcquisition_CatacombsGateLocked` |
| `c780f2bb5d95b6d4e88196839e50ecb9` | `CharacterID_Joan` (in `characterProgressionSteps`) |

A boss and its intro come back by removing its `*_Defeated_ID` from `progressionPersistentSave` and the cutscenes
watched since from `watchedCutscenes`; `playerSave.position` is where the save loads (normally the last save room).
Saves used here: `private/a32/save_pre_jeanne`, `save_tp_m326_236_1204_2243` (the tower), `save_tp_tower_m348_246`
(the spot of the bug).
