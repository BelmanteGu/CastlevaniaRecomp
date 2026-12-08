<div align="center">

<img src="android/castlevania/res/mipmap-xxxhdpi/ic_launcher.png" width="128" alt="Castlevania Recomp icon">

# Castlevania: Belmont's Curse — Android Recomp

**The Nintendo Switch version of Castlevania: Belmont's Curse, statically recompiled to run natively on Android.**

The game's AArch64 code runs on the phone's own CPU, and Nintendo's graphics API (NVN) is implemented on Vulkan.<br>
Import your own NSPs once and play: touch controls, controllers, ultrawide, cutscenes, Station-Z achievements and cloud
saves. No emulator.

<a href="../../releases/latest"><img src="https://img.shields.io/badge/android-11%2B%20%7C%20ARM64-C81E12?style=for-the-badge&logo=android&logoColor=white&labelColor=3a3540" alt="Android 11+ ARM64"></a>
<img src="https://img.shields.io/badge/graphics-vulkan-C81E12?style=for-the-badge&logo=vulkan&logoColor=white&labelColor=3a3540" alt="Vulkan">
<img src="https://img.shields.io/badge/code-native%20ARM64-9A9CA2?style=for-the-badge&labelColor=3a3540" alt="Native ARM64">
<img src="https://img.shields.io/badge/engine-Unity%202022.3%20IL2CPP-8A79C5?style=for-the-badge&logo=unity&logoColor=white&labelColor=3a3540" alt="Unity 2022.3 IL2CPP">
<img src="https://img.shields.io/badge/Station--Z-achievements%20%2B%20cloud-C000C0?style=for-the-badge&labelColor=3a3540" alt="Station-Z">

<a href="../../releases/latest"><img src="https://img.shields.io/badge/download-.APK-C81E12?style=for-the-badge&labelColor=1e1a26" alt="Download the APK"></a>
<a href="#%EF%B8%8F-how-it-works"><img src="https://img.shields.io/badge/how%20it-works-1e1a26?style=for-the-badge&labelColor=3a3540" alt="How it works"></a>
<a href="docs/castlevania/ANDROID.md"><img src="https://img.shields.io/badge/build-from%20source-1e1a26?style=for-the-badge&labelColor=3a3540" alt="Build from source"></a>
<a href="docs/castlevania/PROGRESS.md"><img src="https://img.shields.io/badge/progress-log-1e1a26?style=for-the-badge&labelColor=3a3540" alt="Progress"></a>
<a href="https://www.youtube.com/@belmante"><img src="https://img.shields.io/badge/youtube-Projeto%20Belmante-FF8A1F?style=for-the-badge&logo=youtube&logoColor=white&labelColor=3a3540" alt="Projeto Belmante on YouTube"></a>

</div>

---

> [!IMPORTANT]
> **No game files are included.** This repository holds no game code, assets, keys or firmware, and no recompiled
> output. Everything derived from the game is made on your machine or your phone into `private/` or the app's own
> folder. You need **your own legally dumped copy** of the game (base + update) and your own keys.

## ✨ Features

| | |
|---|---|
| 🚀 **Native** | The game's ARM64 code (Unity player, IL2CPP game code, Burst, FMOD) runs directly on the phone's CPU; its system calls are answered by a small Horizon runtime. On the PC the same code runs recompiled to C++. |
| 🎨 **Vulkan** | NVN, the Switch's graphics API, implemented on Vulkan; the game's Maxwell shaders translated to SPIR-V. Adreno, Mali and Xclipse GPUs; custom Turnip drivers on Adreno. |
| 🖥️ **Ultrawide** | The game takes your phone's shape (19.5:9, 20:9, 21:9): more of each room on the sides, and the camera still frames rooms as on the Switch. |
| 🎬 **Cutscenes** | The 7 animated cutscenes are copied out of the game once and played by the phone's own video decoder, with sound; **B** skips them. |
| 🏆 **Station-Z** | The 30 achievements are written for the [Station-Z](https://github.com/BelmanteGu/stationz-app) app with their icons, an unlock notice shows over the game, and saves sync to the Station-Z cloud. |
| 🎮 **Input** | On-screen touch controls with a layout editor, Bluetooth/USB controllers and keyboards. |
| 📦 **Launcher** | Imports the game on the phone from your NSPs and keys, render resolution and performance options, save export / import, an in-game menu. |
| 🔒 **Your files stay yours** | The NSPs are read where they are and never sent anywhere; the game is extracted into the app's own folder. |

## 📋 Requirements

| | |
|---|---|
| **Device** | Android 11+, **ARM64**, a Vulkan GPU. Tested on Galaxy A32 (Mali-G52), Galaxy S23 (Adreno 740) and Galaxy S23 FE (Xclipse 920) |
| **Storage** | ~4 GB free (the extracted game is ~3.6 GB, the app 131 MB); the NSPs can be deleted after the import |
| **Game** | The base game and **update v131072** of Castlevania: Belmont's Curse for Nintendo Switch, as NSPs |
| **Keys** | `prod.keys` and `title.keys` from **your own** console |
| **Input** | Touch, a controller or a keyboard |

### Which files?

All four in one folder on the phone (sub-folders are searched too):

| File | Title ID | Version |
|---|---|---|
| Base game NSP | `0100BA4026E94000` | `v0` (~560 MB) |
| Update NSP | `0100BA4026E94800` | **`v131072`** (~3.19 GB) |
| `prod.keys`, `title.keys` | | from the same console |

> [!WARNING]
> **The update must be v131072.** The older update (v65536, 1.1.0) still opens, but without this port's fixes: the
> ultrawide camera, the cutscenes, the achievements and the shaders shipped in the APK are all made for v131072.

## 📲 Installing

1. Download the APK from [**Releases**](../../releases/latest) and install it.
2. Copy the two NSPs and your keys to a folder on the phone, for example `Download/Castlevania/`.
3. Open the app, tap **Importar o jogo → Escolher a pasta**, pick that folder and allow access.
4. Wait for the import (a few minutes; an interrupted one continues where it stopped) until **Jogo pronto**.
5. Tap **Jogar**.

Updating the app: install the new APK **over** the old one. Uninstalling deletes the extracted game and the saves
(export them first in **Opções → Dados**, or keep them in the Station-Z cloud).

## ⚙️ How it works

```
Switch NSPs (base + update) + keys ──► importer on the phone ──► main / sdk modules, RomFS
                                                                  (the app's own folder)

Game process
 ├─ native ARM64 mode: the game's own AArch64 code runs on the CPU
 │    (svc / TLS / timer sites rewritten; hooks branch into the runtime)
 ├─ Horizon runtime (C++): kernel, services, file system, HID, audio
 ├─ NVN ──► Vulkan   (Maxwell shaders ──► SPIR-V, translated ahead of time and shipped in the APK)
 └─ game patches: ultrawide size + 16:9 camera framing, cutscenes through MediaPlayer,
                  achievements ──► conquistas.json for Station-Z

PC (development): the same modules recompiled AArch64 ──► C++ (recomp/) and run on Linux
```

The method, one question at a time, is in [docs/castlevania/studies/](docs/castlevania/studies/); the porting recipe
for any Unity IL2CPP Switch game is the
[Unity Switch playbook](docs/castlevania/studies/UNITY-SWITCH-PLAYBOOK.md).

## 🛠️ Building from source

See [docs/castlevania/ANDROID.md](docs/castlevania/ANDROID.md). Short version (Linux, your own data in `private/`):

```sh
tools/castlevania_setup.sh                # NSO images, recompiled C++, the PC build
ANDROID_SDK=<sdk> tools/build_castlevania_apk.sh   # lib, importer, apk -> private/apk/
python3 tools/castlevania_achievements.py <Steam achievements page> --icons   # Station-Z list and icons
```

APKs built this way carry shaders translated from **your** copy of the game: keep them for yourself.

## 📊 Status

| | |
|:---:|---|
| ✅ | Plays from New Game to the bosses on Android (native ARM64): Galaxy A32, S23, S23 FE |
| ✅ | Import on the phone from NSPs + keys; missing shaders reinstalled by themselves |
| ✅ | Ultrawide, with the camera framing fixed ([ultrawide-camera-0412](docs/castlevania/studies/ultrawide-camera-0412.md)) |
| ✅ | Cutscenes with picture and sound, skippable ([video-phone-player-0612](docs/castlevania/studies/video-phone-player-0612.md)) |
| ✅ | Station-Z achievements, unlock notice and cloud saves ([STATIONZ.md](docs/castlevania/STATIONZ.md)) |
| 🚧 | A steady 30 fps on the Galaxy A32 |
| 🚧 | Menus at 21:9 (some pieces overlap; the game itself is fine) |

## 📚 Documentation

| Page | What it has |
|---|---|
| [docs/releases/v1.5.md](docs/releases/v1.5.md) | The 1.5 release: what to bring, installing, changes |
| [docs/castlevania/ANDROID.md](docs/castlevania/ANDROID.md) | The Android build, the launcher, the data folder |
| [docs/castlevania/STATIONZ.md](docs/castlevania/STATIONZ.md) | Achievements, icons, the unlock notice, cloud saves (and how to do it in another port) |
| [docs/castlevania/PROGRESS.md](docs/castlevania/PROGRESS.md) | What was done and checked, by date |
| [docs/castlevania/BUGS.md](docs/castlevania/BUGS.md) | Symptom, cause, fix, how it was found |
| [docs/castlevania/studies/SWITCHES.md](docs/castlevania/studies/SWITCHES.md) | The runtime's `NX_*` switches (`config.txt` on Android) |
| [docs/castlevania/REBUILD.md](docs/castlevania/REBUILD.md) | How the project was rebuilt after its first code was lost |
| [docs/FRAMEWORK.md](docs/FRAMEWORK.md), [docs/RECOMP.md](docs/RECOMP.md), [docs/RUNTIME.md](docs/RUNTIME.md), [docs/NVN.md](docs/NVN.md) | The shared recompiler and runtime |

## ⚖️ Legal

- Castlevania © Konami Digital Entertainment. This project is **not affiliated with or endorsed by** Konami or the
  game's developers.
- This repository contains **no** game code or assets. The game is read from the user's own NSPs and keys.
- The launcher's art and the achievement texts and icons (taken from Steam's public achievement page) belong to their
  owners. Builds contain shaders translated from your copy of the game: they are for your own use.

## 💜 Credits

- [Ryujinx](https://github.com/Ryujinx/Ryujinx) (MIT): reference for Switch behaviour, and its shader translator, used
  offline to turn Maxwell shaders into SPIR-V
- [LASRecomp](https://github.com/peiikai/LASRecomp) (MIT): the base of the runtime's NVN device table
- [libadrenotools](https://github.com/bylaws/libadrenotools) (BSD-2): custom Vulkan drivers on Adreno
- [SDL3](https://libsdl.org), Vulkan and Vulkan-Headers, [Capstone](https://www.capstone-engine.org),
  [Unicorn](https://www.unicorn-engine.org), lz4, CMake, Ninja, clang
- Sister projects: [SuperMarioWonderRecomp](https://github.com/BelmanteGu/SuperMarioWonderRecomp),
  [SuperMarioOdysseyRecomp](https://github.com/BelmanteGu/SuperMarioOdysseyRecomp),
  [SwitchGamesRecomp](https://github.com/BelmanteGu/SwitchGamesRecomp)
- And Castlevania by Konami. Go buy it if you haven't.

<div align="center">

A <b>Projeto Belmante</b> project · <a href="https://www.youtube.com/@belmante">youtube.com/@belmante</a>

</div>
