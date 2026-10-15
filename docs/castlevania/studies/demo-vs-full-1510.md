# Castlevania: the demo against the full game (study, 2026-10-15)

Question (the user's): does the demo stop rendering 3D because it is a demo, i.e. it asks for assets it does not ship
and errors in a loop? The full game (the user's own dump: base 0100BA4026E94000 v0 + update v1.1.0 / v65536) has
everything, so it answers it two ways: statically (section 2) and by running it (section 4).

## 1. Extraction (private/castlevania-full/, never committed)

| Item | Value |
|---|---|
| Tools | hactool 1.4.0 built from source (`private/third_party/hactool`). The base program NCA is **sparse** (NCA fs header with a BKTR sparse layer, 484 entries: the base NSP holds only the 533 MiB of the 2,855 MiB RomFS that the update does not replace, and no ExeFS at all), which hactool cannot read; `private/castlevania-full/sparse_section.py` rebuilds the base RomFS section from it (Atmosphere's `CreateSparseStorage` layout: bucket table at physical_offset + table offset with the sparse generation in the upper IV, data under its original virtual counter) and hactool takes it with `--baseromfs` for the update's patch RomFS. |
| ExeFS (update) | `main` 55.6 MB LZ4 (text 0x5133368, ro 0x176b000, data 0x6d1a80, bss 0x39b580), `sdk` 6.2 MB, `subsdk0` 3.4 MB, `rtld`, `main.npdm` |
| main.npdm | title 0100BA4026E94000, system resource size 0x1000000 (16 MiB, as the demo), main thread stack 1 MiB, SDK 21.4.4 (NCA) |
| sdk | decompressed, **byte-identical to the demo's** (`analysis/sdk.bin`, same md5): every sdk address of the demo port applies |
| RomFS | 3,101 files, 3.4 GB; 3,051 Addressables bundles (all `UnityFS`, every catalog entry present) |

## 2. Static comparison

| | Demo (0100D1D027E96000) | Full game |
|---|---|---|
| Catalog `m_InternalIds` | 30,254 | 51,835 |
| Bundles referenced / present in `aa/Switch` | 1,886 / 1,886 (0 missing) | 3,051 / 3,051 |
| Bundle bytes | 2.04 GB | 3.14 GB |
| Asset ids (not bundles) | 28,368 | 48,784 |
| Scenes in the catalog | 81 | 481 |
| Files outside `aa/Switch` | 50 | 50 (same names) |

* **The demo's catalog references no missing file.** Every bundle the demo catalog names is in its `aa/Switch`; the full
  game's catalog likewise. The demo is a cut-down build of the same project, not a full catalog with files taken out: it
  lists 27,680 asset ids that the full game also has, 688 of its own (644 under `Assets/Generated/Scenes`, the per-room
  generated data of its own room build, plus the demo-only `Transitions/PreoderNow` scene) and lacks 21,104 (by folder:
  `Art/VFX` 4,970, `_Object/Actors` 4,136, `Art/Prefabs` 3,282, `Art/Models` 2,863, `Generated/Scenes` 2,454,
  `Art/Characters` 1,710, `_Object/MiscActors` 834, ...).
* Scenes: the demo has the whole first biome (`01_Streets_Poor_Level` and all 50 `World_Biome_01_Streets_Poor` rooms of
  the full game, with its save rooms and the Leon and St. Louis boss rooms), every menu, loading screen and map, but
  none of the later biome levels (`02_InnocentsCemetery_Level` ... `11_MasterQuarter_Level`, 400 `Generated/Scenes`
  rooms, gyms) nor `LoadingScreenNoRose` and `Transitions/EndScene`.
* The other 50 files: same names in both. FMOD banks: `Master.strings.bank`, `Dialog_en_GB.bank`,
  `Voicelines_en_GB.bank`, `Music.bank`, `SFX.bank` are byte-identical; `Master.bank` differs by 160 bytes (225.6 MB in
  both). The demo carries the full game's audio. `global-metadata.dat` 15.97 MB vs 16.01 MB, `resources.assets` 16.9
  MB vs 16.5 MB, `catalog.json` 17.5 MB vs 34.3 MB.

Static answer: nothing on disk supports "the demo asks for assets that are not there". What the demo lacks is content
past the first biome, which its own catalog does not reference at all; whatever its code asks the catalog for by a key
that is not there goes through `RedWine.ResourceManagement.PreloadResult.InvalidKey` without an exception
(error-skip-1510.md section 1).
