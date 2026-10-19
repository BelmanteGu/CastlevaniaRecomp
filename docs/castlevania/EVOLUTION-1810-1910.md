# Evolution of the optimisation and compatibility work (18-19 Oct 2026)

Branch `il2cpp-names-optimization`. This is the story in order: what was asked, what was tried, what the numbers said, what
was dropped, and what is still open. Each step points at the study that holds the details. Nothing here changes the
rule that the game, its assets, keys and derived data stay out of git (`private/`).

## 0. Where it started

The Castlevania: Belmont's Curse recompilation (Switch NSO -> C++ -> Linux / Android, NVN -> Vulkan) ran, but slowly on weak
GPUs and the Galaxy S23 sat around 62 fps with heavy scenes near 52. The idea of this branch came from a side study on another
project: with the game's IL2CPP metadata (`global-metadata.dat`) and Il2CppDumper, every recompiled function `main_XXXXXXXX`
can be given its C# name. With names, a profile says *which game method* is hot, not just an address.
(That IL2CPP study, done first on Serious Sam Kamikaze Attack, whose Mono build gives the ground truth, lives in that
repository's `docs/IL2CPP.md`.)

## 1. Names for the lifted code (18/10, `il2cpp-names-1810.md`)

* `tools/il2cpp_names.py`: Il2CppDumper's `script.json` + `dump.cs` -> `names.tsv` (address -> `Class.Method [assembly]`).
  Names for 61.8% of the lifted functions; 401,965 functions lifted (an early count of 39,885 was a regex bug: the hex names are
  upper case; fixed and the docs corrected).
* A Linux sampling profiler (`platform_linux.cpp`, per-thread SIGPROF timers) and `tools/profile_tree.py` (profile by function
  and by caller, with managed names). `tools/android_profile_report.py` does the same for the phone's `profile` file.
* First finding and first correction of my own: a `floorf` override built on a wrong symbol attribution (the real hotspot was
  `fmaf` in libm) was removed and the lesson written down.

## 2. Finding the bottleneck (18-19/10, `render-thread-1910.md`, `performance-1510.md`)

* Real S23 numbers: GPU idle (fence 0.05 ms), the Unity main thread at 84-91% of the prime core, the replay thread 41-57%.
  The limit on the phone is CPU in the game and render threads, not the GPU. On the integrated GPU of the PC the limit is the
  GPU; on the NVIDIA GPU it is the main thread: three regimes, which is why every A/B had to say which one it ran in.
* Method that survived the noise (13% between identical runs): pin to the P-cores, interleave A/B, several pairs, and compare
  the late-gameplay median over 15+ blocks, never one window. `tools/auto_bench.py` runs the automatic route (D held, Space five
  times a second) and `tools/cpu_ab.py` the CPU A/B.

## 3. Render-thread work, each step measured

| Step | What | Result | Where |
|---|---|---|---|
| NVN state decode memo | the 8 `nvn*Bind*State` decoders cached by content, struct sizes calibrated at run time from the driver (`nvn<X>StateSetDefaults` with a canary) | 0.9 -> 0.6 ms/frame on the PC, 0 mismatches with `NX_STATE_MEMO_CHECK` | `nvn_state.cpp` |
| `real_proc` | thread-local hash cache for the guest getters | removed a hot spot of the profile | `nvn_trace.cpp` |
| libc HLE | memcpy / memmove / memset / memcmp on the host instead of recompiled guest code | SDK share 7.9% -> 1.6%, about +2% fps (pinned A/B 123.1 -> 125.3) | `games/castlevania-full/libc_hle.cpp` (`NX_HLE_LIBC=0` off) |
| Blob arena + adaptive reserve | `record()` stored one heap vector per bind; now one arena, and each command buffer reserves what its last recording used | main thread 88-93% -> 86.5%, gameplay at the 144 fps cap on the NVIDIA GPU | `nvn.h`, `nvn_cmd.cpp` |
| x86-64-v3 rebuild (PC only) | the generated modules rebuilt with `-march=x86-64-v3` (hardware `fma`/`floor`, which the generic build emulated in libm) | at least +19% on the PC (95.2 and 105.3 -> 119.7 fps, both at the 120 cap); does not apply to the APK (arm64 has fmadd natively) | `il2cpp-names-1810.md` |
| Pipelines built ahead | every pipeline made is written to `pipelines.manifest` (shader hashes + state); each present creates the ones whose shaders are loaded, 3 ms budget | PC: 179 of 203 built ahead; S23 run: 198 ahead in 1.35 s | `nvn_pipeline_warm.cpp` |

Refuted on the way (and written down so they are not tried again): affinity changes, inlining tiny functions, the `floorf`
override, `spirv-opt` on the shaders (about 2% of GPU time).

S23 with the APK of these steps and the frame-rate cap taken out: median 66.2 fps, 62.9 late gameplay, p10 46, minimum 24.9
(the stalls are first uses on the device). 60 fps in the median, but not smooth, and 120 is not reached there.

## 4. Vulkan 1.1 as the floor (19/10, `render-thread-1910.md` section 9)

The NVN layer needed 1.3 only for dynamic rendering, the 1.3 feature chain and the requested `apiVersion`. Now `apiVersion` is the
loader's (up to 1.3), dynamic rendering is used only where it exists, and the render pass path (`NX_RENDER_PASS_OBJECTS`, which
already existed for Adreno) is used otherwise; `shaderDrawParameters` is enabled properly (2,492 shaders declare
`DrawParameters`). `NX_VULKAN_API=1.1` runs any GPU as a 1.1 one. Checked on the integrated GPU with a Vulkan 1.4 driver.

## 5. The Galaxy A56 (Xclipse 540): a green scene (19/10)

The A56 shows the 3D scene in the green channel only (detail intact, red and blue gone); logos and the touch overlay are fine.
Method: toggle one path at a time on the phone and compare the frame the game itself dumps (`NX_DUMP_FRAMES`; `screencap` does
not capture the game's surface).

* Refuted: FXAA (`fxaa=0`), native ASTC (`NX_ASTC_DECODE=1`), the R11G11B10F native format (never decided in the log: the scene
  does not use it).
* Not tested because the phone dropped off `adb`: render pass on the phone, dynamic UBO off, UBWC flags, clears.
* Suspects fixed on the PC side after a conformance sweep (section 6): a capability declared without its extension, and a
  semaphore reused across swapchain images. The APK ladder (16/10 build, v2, v3, v4) is ready to say whether it is the driver
  or a regression; it waits for the phone.
* There is no installable Vulkan driver for the Xclipse (the app's driver installer is Turnip for Adreno only).

## 6. Compatibility: conforming to the Vulkan spec (19/10, `compat-igpu-1910.md`)

An Adreno forgives invalid usage; other drivers may not. Three checks and what they found:

1. `spirv-val --target-env vulkan1.1` on all 5,402 translated shaders: one invalid (a compute never dispatched). Left as is.
2. All 2,909 shaders that declare `FragmentShaderPixelInterlockEXT` use no interlock instruction. The declaration is stripped
   (`nvn_spirv_interlock.cpp`), the extension is enabled where the device has it.
3. The Khronos validation layer over the real game (pipelined and Vulkan 1.1 modes): 0 errors in 6,780 and 107 blocks; the
   synchronous path had one (a render semaphore shared by all swapchain images), now per image.

URP tiers per GPU class (`urp_tier.cpp`) are a compatibility feature, not a speed one: the asset in use has HDR off, a 256 shadow
map and few lights, so there was little to gain, and that was measured before settling on it.

## 7. 120 fps on the integrated GPU (19/10)

The first sweep was wrong in an instructive way: it ran with FSR 1 to hide the low resolution, and FSR costs about 8 ms on that
16-EU GPU, so every low-scale run looked GPU-bound at 40-58 fps. Without FSR the GPU time follows the scene's pixels. The three
heaviest shaders (URP material shaders) are 66% of the 26.3 ms frame. Finer timestamp marks (`nvn_draw.cpp`) showed pass-end
barriers and clears at under 0.2 ms each, and lights, UBWC, barriers and clear mode made no difference.

Presets (`NX_QUALITY`, `quality.cpp`), integrated GPU, late gameplay: default 37 fps; `balanced` (720p frame, scene 0.7) 69;
`performance` (720p, 0.5) 103; **`turbo` (720p, 0.4) 119.9 median, p10 119.1, minimum 114.9**, the GPU idle behind the 120 Hz limit.
The price is image quality: the scene is drawn at 512x288 and scaled up, the interface at 720p.

## 8. Lessons

* Say which regime a measurement is in (iGPU GPU-bound, NVIDIA CPU-bound, phone CPU-bound) and never mix numbers across them.
  The first 120 fps report in this work was on the NVIDIA GPU and had to be corrected; the integrated GPU is the proxy that matters.
* One window of fps is not a result; the same configuration gave 37.9 to 46.1 between runs.
* A tool that changes the thing it measures (FSR for resolution, timestamps for GPU time) has to be checked against the
  plain run before its numbers are believed.
* A hypothesis that sounds right (HDR formats, lights, barriers, UBWC) is cheap to test with a switch and expensive to build;
  most of this work's value was in the refutations written next to the numbers.
* The strict validator and `spirv-val` found real defects in minutes that device runs had not shown in days.

## 9. The phones (19/10)

* **Galaxy S23**: renders correctly (the green scene is the A56's); late gameplay 68.5 fps median with the cap out. Its stalls are scene
  loads on the main thread, not shaders (`compat-igpu-1910.md` section 6); async pipelines took the in-frame compile from 1,011 ms to 143 ms.
* **Redmi (Snapdragon 680)**: would not open; SIGILL from LSE atomics in a build for ARMv8.2; rebuilt for ARMv8.0 (section 7 of the study).
* **Galaxy A56**: still green; off `adb`.

## 10. Open

* The A56's green scene (needs the phone back on `adb`; the ladder script is waiting).
* The HUD's character portrait is a plain white rectangle (reproduced on the PC): a uGUI `Image` with no sprite, tied to the
  `NullReferenceException` of `HUDSetImagesParameters` that the full game still throws; not investigated beyond that.
* The loading-screen bats: the layer fix (`write_texels`, `bats-1510.md`) was never verified at run time.
* Verifying 60+ fps (and `turbo`) on the S23 and the A56; every phone number above is from before the last changes.
* The `nx::call` table-miss cost (about 3.8%), the skinning kernel (6.7% of the phone's render thread), and the replay-thread items
  of `mobile-performance-1510.md` (including `ANativeWindow_setFrameRate` for 120 Hz).

## 11. Where things are

| Topic | File |
|---|---|
| Names, profiling | `il2cpp-names-1810.md`, `tools/il2cpp_names.py`, `tools/profile_tree.py` |
| Render-thread steps and Vulkan 1.1 | `render-thread-1910.md` |
| Compatibility, integrated GPU, presets | `compat-igpu-1910.md` |
| Every switch | `docs/castlevania/studies/SWITCHES.md` |
| Living log | `PROGRESS.md` |
| Bench harness | `tools/auto_bench.py`, `tools/cpu_ab.py` |
