# How to reproduce (needs your own legally dumped game, keys and the SwitchGamesRecomp source)

Paths are relative to the `SwitchGamesRecomp` worktree on branch `android/stall-0710`.

## Run on the PC
```powershell
. .\dev.ps1                                   # Visual Studio ninja, never the WinGet one
ninja -C private\castlevania\build -j2 castlevania
$env:NX_GPU="NVIDIA"; $env:NX_MEM_LIMIT_GB=5
$env:NX_INPUT_SCRIPT="15:A:1;30:A:1;40:A:1;50:A:1;60:A:1"   # starts a new game; "15:A:1" alone stays in the menu
tools\run_castlevania.ps1 -Seconds 100 -NoBuild -Log private\castlevania\nx.log
python tools\nvn_health.py private\castlevania\nx.log
```

## Frame snapshot
numpad `*` in the window, or `NX_SNAPSHOT_AT=<present>[,<present>]`. Output in `private/castlevania/captures/snap_NN/`
(draw list, vertices, uniforms, textures, `snap.png`). `NX_SNAPSHOT_AFTER_INPUT=50,56` with `NX_SNAPSHOT_LIGHT=1` takes
one after a scripted input.

## Switches for this game

| Variable | Effect |
|---|---|
| `NX_DISPLAY_RES=<w>x<h>` | the size the Unity-Switch player uses (off by default; Android: the phone's size, `0` off) |
| `NX_FSR=1`, `NX_FXAA=1` | FSR 1 on the scene (+ RCAS in the present) and FXAA 3.11 (Android: on by default, `fsr=0`/`fxaa=0` off) |
| `NX_FSR_SHARPNESS`, `NX_FSR_SCENE`, `NX_FSR_TIME=1` | RCAS stops, EASU in place of the scene blit, GPU time |
| `NX_CASTLEVANIA_BUFFER_COPY=0` | turn off the `CopyBufferToBuffer` implementation (the 2D breaks again) |
| `NX_DUMP_SHADER_MISSES=1` | write shader blocks without SPIR-V for the harness |
| `NX_NO_VIDEO_STUB=1` | do not stub the cutscene video player |
| `NX_REPLAY_THREAD=0`, `NX_PIPELINED=0` | inline replay (bisecting) |

## Regenerate the `main` module with the hooks (about 10 minutes, 5 GB)
```powershell
private\venv\Scripts\python.exe -m recomp private\castlevania\exefs\main private\castlevania\gen\main --name main --base 0x4000000000 --hook-wrap 0x558490 0xd37234
```
Without the same line the PC build has an undefined `nx_hook_main_00D37234`.

## Android
```powershell
ninja -C private/castlevania/ba -j2 castlevania            # incremental; a full build is ~85 minutes
powershell -File tools\pack_castlevania_apk.ps1 -Output private\castlevania\apk-<name>
powershell -File tools\install_castlevania_s23.ps1 -Apk private\castlevania\apk-<name>\castlevania.apk -Serial <adb serial>
```
Game data (modules, RomFS, `spirv/`) lives in `/storage/emulated/0/Castlevania Belmont's Curse Demo/` next to
`config.txt`. Copy a played profile's `user/save` before the first run.

## Translate shaders that have no SPIR-V
Run once with `NX_DUMP_SHADER_MISSES=1` through every screen, then for each `code_<hash>.bin` / `ctrl_<hash>.bin`:
`dotnet spirv_harness.dll code.bin ctrl.bin -o spirv/<hash>.spv`.
