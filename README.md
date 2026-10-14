# Super Mario Odyssey Recomp

Static recompilation of **Super Mario Odyssey** (Nintendo Switch, 1.0.0, title ID `0100000000010000`) to native code.
No emulator runs: the game's AArch64 machine code becomes C++ compiled for the host, and its system and graphics calls
(NVN, Nintendo's own API) are implemented natively on **Vulkan** (MoltenVK on the Mac).

Part of the [SwitchGamesRecomp](https://github.com/BelmanteGu/SwitchGamesRecomp) work (same runtime, see
[docs/FRAMEWORK.md](docs/FRAMEWORK.md)); this repo follows Odyssey alone.

**State (2026-10-14):** boots to the main loop on macOS (Apple Silicon) at 60 fps, mounts the RomFS, builds its layouts
and draws the title menu. Headless runs only so far. No sound, no 3D scene yet.

No game data here. Everything derived from the game, keys or firmware stays in `private/` (gitignored). Bring your
own legally dumped copy, keys and firmware.

## Evolution

| Stage | What it shows |
|---|---|
| 1. Boot | The generated code runs its frame loop with no crash after 12 fixes ([log](docs/nvn/ODYSSEY.md)). Frames are still black. |
| 2. Mid-frame | A snapshot of the UI render target: the title menu is already drawn there. |
| 3. Presented frame | The final composite reaches the window texture. |

| 2. UI target (1280x720) | 3. Presented frame (1600x900) |
|---|---|
| ![ui target](docs/odyssey/title_menu_midframe.png) | ![frame](docs/odyssey/title_menu_1600x900.png) |

The last black-frame bug: the runtime kept a copy of a pool texture made for another game, and the final draw sampled
that stale copy instead of the UI target. The story is in section 13 of [docs/nvn/ODYSSEY.md](docs/nvn/ODYSSEY.md).

## Goals

- [x] Rebuild the work from the data pack (NSOs, recompiled `main` and `sdk`)
- [x] Boot to the main loop, 60 fps
- [x] Audio renderer running (silent output)
- [x] First rendered frame (title menu)
- [ ] Fix the intermittent crash in the loading thread (a race, as Wonder had)
- [ ] Reach the 3D scene (first kingdom): shaders, depth, skinned models
- [ ] Sound out (Odyssey's own audren layout)
- [ ] Controls and a window mode
- [ ] Android build (Galaxy S23, Adreno 740)
- [ ] Movie player (`subsdk0`)

## Build and run

```
tools/odyssey_setup.sh                   # extract the data pack, rebuild the NSOs, recompile, build (HEAVY: ~6 GB, minutes)
NX_HEADLESS=1 NX_MUTE=1 NX_MEM_LIMIT_GB=6 private/odyssey/build/odyssey
NX_DUMP_FRAMES=600 ...                   # also writes every 600th presented frame to private/odyssey/frames/
```

Steps can be run alone: `extract nso gen build`. Requirements: Xcode command line tools, CMake, Ninja, Homebrew
`sdl3`, `vulkan-headers`, `vulkan-loader`, `molten-vk`, and a Python 3 venv in `private/venv`.

## Layout

| Path | What |
|---|---|
| `games/odyssey/` | what the shared runtime needs to know about the game (info, audio answers) |
| `runtime/` | the shared runtime: CPU, services, NVN over Vulkan |
| `recomp/` | the recompiler (Python): AArch64 to C++ |
| `tools/flat_to_nso.py`, `tools/odyssey_setup.sh` | rebuild NSOs from the flat images and run the whole pipeline |
| `docs/nvn/ODYSSEY.md` | method, bring-up log, open problems |

## Credits and tools

- **[Ryujinx](https://github.com/Ryujinx/Ryujinx)** (MIT): reference for Switch behaviour and its shader translator, used offline to turn Maxwell shaders into SPIR-V.
- **[LASRecomp](https://github.com/peiikai/LASRecomp)** (MIT): reference for a Switch recomp; its NVN device-info table was the base of ours. Only its MIT code was used.
- **[MoltenVK](https://github.com/KhronosGroup/MoltenVK)**, **Vulkan** (Khronos): Vulkan on Metal.
- **[SDL3](https://libsdl.org)**: window and input.
- **CMake**, **Ninja**, **Python** (the recompiler and the tools), **lz4**: build and tooling.
- macOS `sample` (where each thread waits), `adb` for the phone, the game's own Android build (`libodyssey.so`) for names and game info.
- **Nintendo**: Super Mario Odyssey is theirs. This project contains none of its code or assets.

Rules kept: only your own dumps, keys and firmware; no leaked NVN headers; no GPL code.
