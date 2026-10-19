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

## First real profile (PC, full game, 3D boat scene, integrated GPU, 30 s, 35,918 samples, 45 guest threads)
`tools/android_profile_report.py` ported to Linux: `runtime/src/platform_linux.cpp` `plat::profile` (per-thread CPU-time timers +
SIGPROF, same `profile.txt` as Android; `perf` is blocked here by `perf_event_paranoid=4`). Trigger: `echo 30 > private/castlevania-full/profile`.

| Where the samples are | % |
|---|---:|
| Native code of the `main` module (Unity engine, libil2cpp, other native libs) | 70.3 |
| External libraries (libc, libm, ...) | 13.3 |
| Recompiler runtime (`nx::`) | 7.0 |
| **C# compiled by IL2CPP (managed methods, self time)** | **5.2** |
| `sdk` module | 4.2 |

- Flat profile: the hottest single function is 4.4% of the main thread's samples. The main thread is on a CPU ~50% of the
  time (60 Hz pacing); two job workers ~25% each. The game's own code (`Assembly-CSharp`) is 0.7% of all samples.
- The generated code is compiled at `-O2`, baseline x86-64, no `-ffunction-sections`, no LTO, default linker.
- **The one external hotspot is libm's `fmaf`** (6.7% of all samples sit in a single `vfmadd213ss; ret` stub, offset `0x8dbe9`):
  AArch64 `fmadd/fmla/fmsub` become `std::fma`, a PLT call per instruction at baseline x86-64. This is exactly what the
  `NX_HOST_ARCH=x86-64-v3` note in `CMakeLists.txt` describes. The fix is a rebuild of the generated modules with
  `-march=x86-64-v3` (1,706 files, hours); it does not apply to Android (arm64 has fmadd natively). Not done yet.

## A wrong turn, kept here on purpose
1. I first read that libm hotspot as `floorf` (nearest *exported* symbol of the stripped libm to the sampled offset) and
   wrote a `floorf/ceilf/truncf` override with `roundss` (36 M bit-exact comparisons, 0 failures).
2. A/B (`tools/cpu_ab.py`, base binary vs override, interleaved x2, same scene, 70-110 s window): base 1.668 / 1.673 cores,
   override 1.724 / 1.764 (+4.4%), same fps (~39). No gain.
3. Disassembling libm at the sampled offset showed `vfmadd213ss %xmm2,%xmm1,%xmm0; ret`: it was `fmaf`, not floor. The override
   was removed (never merged); the binary was rebuilt without it.
Lessons: (a) for a stripped library, "nearest exported symbol" is a guess (local ifunc variants sit between exported
symbols): confirm with `objdump -d` before acting; (b) when the scene is GPU-bound (~39 fps on the integrated GPU) and the
worker threads spin, process CPU time is not a clean measure of work: `tools/cpu_ab.py` needs a CPU-bound scene (unlocked
fps, `NX_TARGET_FPS=120`) or a work counter to judge an optimization; (c) relinking a 437 MB executable shifts code layout and can
move the result a few percent by itself.

## The `x86-64-v3` rebuild (Linux PC): worth it on the PC, not for the APK
`cmake -S . -B private/castlevania-full/build-v3 -G Ninja -DCMAKE_BUILD_TYPE=Release -DNX_GAME=castlevania-full
-DNX_GEN_DIR=private/castlevania-full/gen -DNX_HOST_ARCH=x86-64-v3 ...` (same cache values as `build/`), then
`ninja -C build-v3 castlevania-full`: 1,935 steps, ~1 h 47 min of CPU, ~35 min wall with `-j6`. Run it as a user service
(`systemd-run --user ...`): a plain background job died with the session at step 907 and ninja resumed from there.
- Effect: the executable no longer imports `fma, fmaf, floorf, ceilf, truncf, roundf, nearbyintf` from libm (the baseline imported
  all seven); the calls are inline `vfmadd`/`roundss`.
- A/B (`tools/cpu_ab.py`, interleaved, same scene, 70-110 s window), CPU-bound regime = NVIDIA, `NX_TARGET_FPS=120`, `NX_PIPELINED=2`:
  baseline **95.2 and 105.3 fps**, x86-64-v3 **119.7 and 119.7 fps** (both at the 120 cap, so the gain is **at least +19%**).
  Integrated GPU (GPU-bound): fps unchanged (47.5 vs 46.3), CPU 1.52 -> 1.39 cores (-8.5%, one run each).
- Health (no crash, abort, hang, watchdog, missing `.spv` in either run).
- `NX_TARGET_FPS=300` makes the game sit idle at the first screen (the scripted input is counted in frames and fires before
  the UI is ready): do not use it for A/B; 120 works.
- **Not for the APK**: the effect is replacing libm calls by x86 FMA/rounding instructions; arm64 already has them natively
  (the Android build uses `-march=armv8.2-a+crypto`). The phone needs its own profile.

## The bottleneck (integrated GPU, the weak-GPU proxy for phones; scene = boat + dialogue)
Per frame (median of the last 40 blocks of 60 frames, `nx-ab` logs): 19.3 ms (51.7 fps) = replay 5.0 ms + **wait for the GPU
12.1 ms (63%)** + 0.7 ms other; main thread on a CPU 52%, replay+present 32%, upload 10 MB/frame. With the v3 build: 14.1 ms of
GPU wait (69%). The CPU is not the limit here: the GPU is.
- `NX_GPU_PROFILE=3` (real load, no extra waits): **GPU busy 19.5-19.8 ms/frame, span = busy**: the GPU is 100% busy.
- `NX_GPU_PROFILE=1` (per pass; it waits each submit, so the absolute numbers are a bit off, the proportions are what counts):
  total 19.6-21.0 ms/frame, of which **one pass takes 14.2-15.9 ms (73-76%)**: `1344x756 L0 fs d92f0b4907b663ba`, one pass per
  frame (the scene target, 70% of the 1920x1080 output). The final 1920x1080 composition is 1.7 ms; every other pass is under 1 ms.
- The fragment shader hash has no matching `.spv` under `private/castlevania-full/spirv`, so the shader is not identified yet.
- **None of the 5,402 translated shaders carries `RelaxedPrecision` or the `Float16` capability**: whatever the original
  Switch shaders did in `half` was widened to 32 bit. On GPUs with fast FP16 (Adreno) that may be lost performance. Hypothesis to
  measure, not a result (OPEN item 6 already notes `shaderFloat16` is not enabled).
- Candidate levers, in order of how directly the data points to them: (1) that single scene pass: identify its heavy draws
  (take a frame snapshot of the same scene and rank draws by fragment shader and covered pixels); (2) the internal scene scale
  (cost of a fragment-bound pass scales with pixels: 0.7 of the output today); (3) FP16 in the translated shaders;
  (4) on the phone, repeat both `NX_GPU_PROFILE` runs on the S23 first: the Adreno 740 may not be GPU-bound on this scene.

## Tooling
- `tools/il2cpp_names.py`: `build`, `lifted` (code per assembly/class, biggest functions), `lookup <main_xxxxxxxx>`.
- `tools/android_profile_report.py --names names.tsv --lib <unstripped .so>`: each hot function gets its C# name and the
  report aggregates samples by assembly and class. Tested end to end with a synthetic profile (PC -> `main_xxxxxxxx` ->
  `file:line` in `gen/` -> managed method).
- Fixes found while testing: the NDK r19 `llvm-symbolizer` has no `--no-inlines` (now falls back to `-inlining=false`);
  an empty symbol crashed the report; size counting stopped at the next `void main_` and counted trailing non-function
  lines (now stops at the closing `}`: 8.3 M lines became the real 2.1 M).

## Next
0. Done on the PC (above). 1. On the S23: `touch <data root>/profile` during gameplay (and a stage change), `adb pull profile.txt`; the arm64 mix will differ (no libm hotspot expected).
2. `python tools/android_profile_report.py profile.txt --lib private/castlevania-full/build-android/libcastlevania-full.so --names private/castlevania-full/il2cpp-names/names.tsv`.
3. Choose from the data: hot managed methods (skip/shortcut by name), allocation sources (garbage collector, OPEN 9),
   libil2cpp helpers worth a native version, first-call method initialization during loading.
Honest limits: 38.2% of lifted functions are unnamed (native); the sampler gives the first frame in our code only;
the only speed experiment so far (floorf override) showed no gain and was removed.
