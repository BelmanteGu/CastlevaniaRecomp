# Castlevania: Belmont's Curse on Android (full game, arm64)

The APK is the recompiled game plus the launcher of the original port (recovered from its own APK: options, touch
layout editor, driver installer, diagnostics) and an **on-device importer**: you put your own keys and your own NSPs
on the phone, the app extracts what the game needs on the phone itself. Nothing from the game is in the APK except the
translated shaders, so the APK is for your private use: do not share it.

| | |
|---|---|
| APK | two variants (built by `VARIANT=... tools/build_castlevania_apk.sh apk`), install ONE: `private/apk/castlevania-full-otimizado.apk` (the S23-measured settings: pipelined 2, game on the prime core; the game's own 30/60) or `private/apk/castlevania-full-desbloqueado.apk` (the same + frame rate unlocked up to 120 Hz, game speed kept). Same package: installing one over the other with `adb install -r` keeps the imported data and saves |
| Package | `io.github.belmantegu.castlevaniarecomp.full` (installs next to the demo build, which is `io.github.belmantegu.castlevaniarecomp`) |
| Phone | arm64, Android 11+ (API 30), Vulkan 1.3; tested target: Galaxy S23 (SM-S911B) |
| Data folder | `Android/data/io.github.belmantegu.castlevaniarecomp.full/files/` (the app's own folder: no permission needed; removed on uninstall, kept on `adb install -r`) |

## 1. Install the APK

Either:

- USB debugging on, the phone on the PC's USB, then
  `../Diablo3/tools/android-sdk/sdk/platform-tools/adb install -r private/apk/castlevania-full-otimizado.apk`
  (`-r` keeps the imported data and saves when updating), or
- copy `castlevania-full.apk` to the phone (Downloads), open it with the Files app and allow "install unknown apps"
  for the Files app when Android asks.

## 2. Put your files on the phone

Make one folder anywhere in the phone's storage, for example `Download/Castlevania/`, and copy into it (sub-folders
are fine, the import searches three levels down):

| File | What it is |
|---|---|
| `prod.keys` | your console's keys (dumped with Lockpick_RCM). It must be from **firmware 21 or newer**: the game's NCAs use key generation 0x16 (`titlekek_15` / `master_key_15`). A file with only `master_key_xx` and the public `*_source` keys also works (the importer derives the rest) |
| `title.keys` | optional: only needed when an NSP has no ticket (the importer prefers the NSP's own common ticket) |
| `Castlevania Belmonts Curse [0100BA4026E94000][v0].nsp` | the base game (560 MB). On its own it holds only part of the RomFS: the update carries the rest |
| `Castlevania Belmonts Curse [0100BA4026E94800][v65536].nsp` | update 1.1.0 (3.2 GB): the program and the patched RomFS |

The DLC NSP (`0100BA4026E95001`, Bonus Contents Pack) may be in the folder too; it is ignored. Keep only **one**
update NSP in the folder. Compressed `.nsz` files are not supported (decompress them on the PC first).

## 3. First run: the import

1. Open the app. The home screen says "Game data not found".
2. **Game files** (or the X button) -> **Choose the folder** -> Android's folder chooser: open the folder from step 2
   and tap "Use this folder" / "Allow".
3. The import runs in the app (the progress bar shows the phase, GB written and the file):
   - reads the NSPs where they are (no copy), decrypts the NCA headers with `header_key`, the title keys from the
     NSPs' tickets with `titlekek_xx`;
   - writes the program: `analysis/main.bin`, `sdk.bin`, `subsdk0.bin` (decompressed NSOs, each segment checked
     against its SHA-256) and `main.npdm`;
   - rebuilds the RomFS: the base NCA's sparse section, under the update's BKTR patch (indirect + AES-CTR-Ex), every
     block checked against the update's IVFC SHA-256 tree, and writes `extract/romfs/` (3,101 files, 3.6 GB);
   - unpacks the translated shaders bundled in the APK into `spirv/` (5,398 files) and writes `config.txt` (phone
     defaults: pipelined submits 2, game on the prime core, handheld 720p; widescreen auto is the Android default).
4. When it says "Import done", **Play**.

Time: on the PC the same code takes about 2 minutes for the 3.6 GB (single thread, software AES/SHA-256); expect
about 3-6 minutes on the S23. Leave the app in front: the import runs in the launcher's process.
If it is interrupted (app closed, phone off, cancel), run **Game files** again with the same folder: files already
written and recorded are kept and it continues from there.

Storage: **3.8 GB free** for the import (3.6 GB RomFS + 135 MB program + 97 MB shaders), on top of the NSPs (3.7 GB),
so about 7.5 GB while both exist. After the import the NSPs and keys are no longer needed by the app: you may delete
them (keep a copy on the PC).

Keys: the importer never writes, logs or shows key values (only key *names*, such as "prod.keys has no
titlekek_15"). The keys stay where you put them; the app does not copy them.

## 4. Updating the APK

`adb install -r` (or installing the new APK over the old one) keeps the data folder. If the new APK carries a newer
shader set, the first **Play** installs it (a few seconds) and asks to press Play again. A new game update (another
NSP) needs a new import: put the new update NSP in the folder instead of the old one and run **Game files** again
(the importer sees the different source and rewrites everything).

## 5. Troubleshooting

| Message | Cause and fix |
|---|---|
| "prod.keys was not found in the chosen folder" | the file must be named exactly `prod.keys` (or `keys.txt`); some phones add `.txt`: rename it |
| "the NCA header does not decrypt (header_key ...)" | wrong or truncated `prod.keys` |
| "prod.keys has no titlekek_15 (newer keys needed)" | keys from older firmware: dump them again from firmware 21+ |
| "no ticket in the NSP and no line for rights id ... in title.keys" | the NSP was built without its ticket: add `title.keys` with that rights id |
| "the base game NSP holds only part of the game ...: add the update NSP" | the update NSP (v65536) is missing from the folder |
| "the base game NSP of 0100BA4026E94000 is missing" | the base NSP (v0) is missing; the update alone has only the changes |
| "two updates for the same game in the folder" | keep one update NSP |
| "RomFS block N fails its SHA-256 check" | the NSP is damaged (copy it again), or base and update do not belong together |
| "not enough free space: X GB needed" | free space on the phone and run it again (it continues) |
| "compressed NCZ content is not supported" | decompress the `.nsz` to `.nsp` on the PC |
| the game starts and closes at once | open the launcher's **Details**: it lists what is missing (`analysis/main.bin`, `extract/romfs/Data`, `spirv/results.tsv`); `nx.log` in the data folder has the runtime's log |

To check the imported files later without re-importing, the PC harness has `--verify` (re-reads everything against
the CRC index the import writes in `.import/index.tsv`); on the phone, running **Game files** again does the same
check by size and only rewrites what is missing.

## 6. For the developer: building and testing

```
tools/build_castlevania_apk.sh lib        # NDK build of the game (~1,900 units, about 1.5 h at -j10), under flock
tools/build_castlevania_apk.sh importer   # libnximport.so (seconds)
tools/build_castlevania_apk.sh apk        # launcher + libs + spirv.zip + config -> private/apk/castlevania-full-otimizado.apk
LAUNCHER_ONLY=1 tools/build_castlevania_apk.sh importer apk   # without the game library (launcher/import test)
```

The build dir is `private/castlevania-full/build-android` (NDK 28.2, arm64-v8a, android-30, c++_static), same
generated code as the PC build (`private/castlevania-full/gen`). The APK takes the shaders from
`private/castlevania-full/spirv` (zipped into `assets/spirv.zip`, id in `assets/spirv.id`).

Importer test on the PC (the same C++ as the APK):

```
g++ -std=c++17 -O2 -o private/importer-test/nximport android/castlevania/importer/{nximport_cli,nximport,nxcrypto}.cpp
private/importer-test/nximport --out private/importer-test/out ~/Downloads/ProdKeys/prod.keys \
    ~/Downloads/ProdKeys/title.keys ~/Downloads/CastlevniaJogoCompleto/*/*.nsp
tools/compare_import.sh private/importer-test/out     # against the hactool + sparse_section.py extraction
```

Result on 2026-10-15: `analysis/{main,sdk,subsdk0}.bin` and `main.npdm` identical (md5 7e60b25f..., cfe284c3...,
a0dc195c...), RomFS 3,101 files / 3,599,717,863 bytes, every file byte-identical to `private/castlevania-full/extract/romfs`;
also after an interrupted run resumed (journal), and with a keys file reduced to master keys + sources (derivation).

Sources: `android/castlevania/importer/` (nximport.cpp: NSP/PFS0, NCA3 header XTS, key area / tickets, sparse
layer, BKTR indirect + AES-CTR-Ex, IVFC verification, RomFS walk, NSO -> flat image; nxcrypto.cpp: self-contained
AES-128/SHA-256/CRC-32; nximport_jni.cpp; nximport_cli.cpp), `android/castlevania/java/` (the launcher; the
classes jadx could not decompile were rewritten from the bytecode: ImportJob, ZipImporter.run, DriverInstaller.install,
DriverCatalog.download, LinkPolicy.check, MiniJson.number, ErrorModel.fallback, EditorSheet.place,
OptionsScreen.onKey, DsLayout item drawing, LayoutEditorActivity surface drawing), `android/castlevania/jni/`
(GameActivity's native methods: the Java overlay's touch layout, pressed state and FPS).
