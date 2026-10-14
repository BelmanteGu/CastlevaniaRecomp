# Super Mario Odyssey: bringing it up again on the Mac

2026-10-14. The Odyssey work done on the Windows PC (source, generated code, runtime fixes) did not survive on this Mac
and was never pushed. What is left, and what this page rebuilds from it:

| Found | Where | Use |
|---|---|---|
| Data pack of the Android build | `~/Downloads/Mario/Super Mario Odyssey.zip` (6.2 GB) | `analysis/{main,sdk,subsdk0}.bin` (the modules' memory images), `extract/romfs`, 31,855 translated shaders in `spirv/`, `config.txt` |
| `spirv.zip` | `~/Downloads/Mario/` | the shaders alone |
| `odyssey.apk` (two builds, 05/10 and 14/10) | `~/Downloads`, `~/Downloads/Mario` | `libodyssey.so`: the recompiled game and runtime as they were, aarch64 Android. It cannot run on a Mac (Mach-O only), but it records the game info and the names of the runtime switches of the lost code |

**Not recovered:** the generated code and the runtime changes made for Odyssey. The 14/10 `libodyssey.so` has about 46
`NX_*` switches the current runtime lacks (`NX_FSR_*`, `NX_RACE_CHECK`, `NX_ADOPT_REAP`, `NX_NO_STABLE_POOL`,
`NX_NO_STALE_TOKEN`, `NX_ROBUST_UBO`, `NX_POKE_*`, `NX_SNAP_3D*`, ...): work from after the merge #59 of 2026-10-02.
If the Windows checkout still has it, push it; this page only restores what the data allows.

## Method

1. **The NSO headers are gone, the images are not.** `analysis/<module>.bin` is the module's flat image (text | ro |
   data). `tools/flat_to_nso.py` rebuilds an uncompressed NSO from it: ro starts at the page of the lowest dynamic
   table, data at the first page holding a relocated pointer, bss from MOD0. On Wonder, whose real NSO is at hand, ro
   and data come out exactly and the code ends at the page boundary (the real text ends 0x780 earlier, padding).
2. **Game info** (from `libodyssey.so`): program id `0100000000010000`, no system resource (`main.npdm` +0x14 = 0),
   package `io.github.belmantegu.odysseyrecomp`, data in `private/odyssey`. `games/odyssey/game.cpp`.
3. **Modules:** `main` and `sdk` are recompiled (`--base 0x4000000000` and `0x4010000000`, as Wonder). `subsdk0` is
   Android's media stack (`nn::movie`: MediaCodec, AAC, VP9, 10,776 exports): the cutscene video player. The runtime
   leaves it unloaded (its imports resolve to logging stubs), as it does Wonder's subsdk0/1.

| Module | Image | FDEs | text / ro / data |
|---|---|---|---|
| main | 0x1e61400 | 74,181 | 0..0xbf2000 / ..0x1c4e000 / ..0x1e61400 |
| sdk | 0x9267e8 | 20,937 | 0..0x3df000 / ..0x8cd000 / ..0x9267e8 |
| subsdk0 | 0x598c28 | 9,850 | 0..0x2f5000 / ..0x55e000 / ..0x598c28 (not loaded) |

## Run it (heavy: only when you mean to)

```sh
tools/odyssey_setup.sh              # extract, nso, gen, build (or one step: tools/odyssey_setup.sh gen)
NX_MEM_LIMIT_GB=6 private/odyssey/build/odyssey
```

`extract` unzips ~6 GB; `gen` recompiles two modules (Wonder's `main` took ~6 minutes and 2.4 GB; Odyssey's is
smaller); `build` compiles the generated code (the first Wonder build took ~15 minutes). The pack's `config.txt` is
the Android one (`NX_HANDHELD=1`, `NX_UPLOAD_RING_MB=256`, ...): copy to `private/odyssey/config.txt` only what a Mac
needs.

## Expected first problems

- Odyssey-specific HLE, or runtime patches, that were in the lost code: the first run will show which (unresolved
  imports are logged once each).
- The shaders in the pack were translated by the translator of that day; if the first frames are wrong, retranslate
  with `tools/maxwell` (docs/nvn/TRANSLATOR.md) before suspecting the runtime.
