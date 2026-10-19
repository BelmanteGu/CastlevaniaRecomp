# Managed (C#) names for the recompiled functions - 2026-10-18

Branch `il2cpp-names-optimization`. Goal: optimize with data. `performance-0610.md` states that the CPU cost is
established but "its expensive functions are not"; the sampler (`kernel_watch.cpp`, `profile`) only names host
functions (`main_XXXXXXXX`). The game is Unity 2022.3 IL2CPP, so every managed method has a name in
`global-metadata.dat` and an address in the NSO: that gives each lifted function its C# name.

## Method (all inputs stay in `private/`, not versioned)
1. Il2CppDumper 6.7.46 (net6, runs on .NET 8) on `private/castlevania-full/exefs/main` (NSO0) +
   `extract/romfs/Data/Managed/Metadata/global-metadata.dat`. Metadata **v31**, not encrypted (header `0xFAB11BAF`).
   Found `CodeRegistration`/`MetadataRegistration` by itself; output in `private/castlevania-full/il2cpp-names/`
   (`dump.cs` 38 MB, `script.json` 108 MB: 248,607 methods with address, 18,822 strings). The demo's metadata is also v31.
2. `tools/il2cpp_names.py build` turns `script.json` + `dump.cs` into `names.tsv` (`address assembly class method`).
3. The lifted functions are named `main_<offset>` with the same offset the dumper reports (checked: getters median 13 C++
   lines; no address has two names).

## What it showed (static, no profile yet)
- **401,965 functions lifted; 248,607 (61.8%) have a managed name, which is every method in `script.json`**: the whole
  managed side is lifted. The other 153 k are native (engine, libil2cpp, SDK) and have no name in the metadata. They hold
  22.8 M C++ lines, 66.7% of them in named functions.
- **mscorlib alone is 29% of the lifted lines** (96,925 functions, 6.6 M lines); `System.Array` is 15,666 functions / ~1 M
  lines (generic instantiations). The game's own `Assembly-CSharp` is 29,111 functions / 1.7 M lines (7.5%).
  Then UIElements (606 k), System.Xml (493 k), System.Core/LINQ (404 k), InputSystem (371 k), CoreModule (362 k),
  System.Data (336 k), URP runtime (223 k), TextMeshPro (139 k).
- Biggest named functions are text/layout code: `TMPro.TextMeshProUGUI.GenerateTextMesh` (8.2 k lines), the same in
  `TextCore.TextGenerator` and `TextMeshPro`, `TMP_Text.ValidateHtmlTag` (6.2 k). Text mesh generation is a classic
  per-frame CPU cost in Unity UI: the first thing to look for in a profile.
- Reading: much of the lifted code is .NET base library, lifted because it is reachable, not because it is hot. It affects
  APK size and build time; it affects speed only if the profile says it is hot. **That needs a profile.**

> Correction: the first version of this study (commit 22a5035) said 39,885 functions / 52.2% / mscorlib 27.6%. Wrong: the
> generated names use UPPERCASE hex (`main_000000A0`) and the regex only matched lowercase, so it saw the 10% of functions
> whose address has no hex letters (biased sample). Fixed in `tools/il2cpp_names.py` and `android_profile_report.py`.
> Lesson: check the total against an independent number (the runtime log says "main ... 401965 functions").

## Tooling
- `tools/il2cpp_names.py`: `build`, `lifted` (code per assembly/class, biggest functions), `lookup <main_xxxxxxxx>`.
- `tools/android_profile_report.py --names names.tsv --lib <unstripped .so>`: each hot function gets its C# name and the
  report aggregates samples by assembly and class. Tested end to end with a synthetic profile (PC -> `main_xxxxxxxx` ->
  `file:line` in `gen/` -> managed method).
- Fixes found while testing: the NDK r19 `llvm-symbolizer` has no `--no-inlines` (now falls back to `-inlining=false`);
  an empty symbol crashed the report; size counting stopped at the next `void main_` and counted trailing non-function
  lines (now stops at the closing `}`: 8.3 M lines became the real 2.1 M).

## Next (needs the phone)
1. On the S23: `touch <data root>/profile` during gameplay (and a stage change), `adb pull profile.txt`.
2. `python tools/android_profile_report.py profile.txt --lib private/castlevania-full/build-android/libcastlevania-full.so --names private/castlevania-full/il2cpp-names/names.tsv`.
3. Choose from the data: hot managed methods (skip/shortcut by name), allocation sources (garbage collector, OPEN 9),
   libil2cpp helpers worth a native version, first-call method initialization during loading.
Honest limits: 38.2% of lifted functions are unnamed (native); the sampler gives the first frame in our code only;
no profile has been captured yet, so no speed claim is made here.
