# The Unity render thread is the long pole on the phone - 2026-10-19

Branch `il2cpp-names-optimization`. Goal: a steady 60+ fps on the S23 (then 120). Method: find where the phone really loses
time, fix what the data points to, prove it does not change behavior.

## 1. What the phone says (private/phone, S23, Adreno 740)
- `nx-1815.log` (219 blocks of 60 frames): **median 62.0 fps**, the heavier half **51.6 fps**. GPU wait **0.05 ms**: the GPU is
  idle. Game main thread (the one that presents; Unity's render thread) **CPU 84%, 91% in the heavy half**; replay thread
  41-57%, replay 7.2-9.2 ms. So on the phone the limit is that thread, not the GPU (the integrated-GPU PC is the opposite,
  see 4).
- `cg_g56.txt` (simpleperf call graph of that thread, 4.19 s, 15/10): inclusive `nx::call` 36%, **`nx::nvn::real_proc` 20.8%**
  (under `BindVertexAttribState` 12.6%, `BindVertexStreamState` 4.4%, `BindBlendState` 3.5%, `BindDepthStencilState` 2%...),
  **`syscall` 12.4% self** (97% of the unlocks that end in a futex wake come from `real_proc`), `je_free`/`je_malloc`/`operator
  new` ~4%, `std::map` iterator 1.4%, `memcmp` 1.3%. Other: `nanosleep` 7% (pacing), `main_016B62E8` 6.7% self (a NEON skinning
  kernel: `fmla`/`fmul` over 4x4 bone matrices).

## 2. Cause
Each `Bind*State` decodes the game's state object through the driver's getters: a guest call plus `driver(c, "name", ...)` per
field (2 per vertex attribute, 8 for the channel mask, 10 for the color state...). `real_proc` caches the lookup per thread, but in
64 slots indexed by `ptr >> 3`: literals a few dozen bytes apart evicted each other on every attribute, so the slow path ran
on most calls: a global mutex (whose unlock became a futex wake on bionic), a `std::string` copy and `std::map` walk. About 2,000
state binds a frame on the PC (3 per draw).

## 3. Fix (nvn_state.cpp, nvn_trace.cpp)
- **Content memo**: a decoded state depends only on the object's bytes (the getters are pure reads), so it is memoized per thread
  (128 direct-mapped slots, FNV hash, no lock, no heap). The blob size is **calibrated at run time** from the driver's own
  `nvn*StateSetDefaults` on a canary-filled buffer (two canaries): vertex attrib 4, stream 8, blend 8, color 4, channel mask 4,
  depth/stencil 8, polygon 4, multisample 24 bytes (color, channel mask and polygon are 4, not 8: a guessed size would have been
  wrong). If a size cannot be learned, or attrib/stream are not 4/8, that type is not memoized.
- **`real_proc`**: 512 slots, multiplicative hash, a fixed `char[64]` instead of `std::string` (no heap traffic on a miss).
- Switches: `NX_STATE_MEMO=0` off; `NX_STATE_MEMO_CHECK=1` decodes again on every hit and logs `STATE MEMO MISMATCH`;
  `NX_STATE_TIME=1` logs the time in the state binds per 60 presents. `NX_GPU_PROFILE=4`: GPU time per fragment shader inside a pass.

## 4. Evidence
- **Behavior**: `NX_STATE_MEMO_CHECK=1` over a 120 s scripted run: **0 mismatches**.
- **Cost, PC (x86, glibc, same build, same route)**: state binds 0.9 ms/frame (450 ns/call) with the memo off, **0.6 ms/frame** (300 ns)
  on. ~2,000 calls a frame. What is left is `record()` (mutex, one heap blob, a 128-byte command copy).
- **fps, PC integrated GPU**: no change (before 40.2 / 39.1 fps, after 38.9 / 39.0; render thread CPU 40-41% both). Expected: that
  GPU limits the PC, and glibc's mutex rarely contends, so the PC cannot show the phone's gain.
- **Phone effect: not measured.** The profile above bounds it: `real_proc` + its mutex/alloc/map overhead is ~21-23% of the thread.
  Verify with the next profile (section 6).

## 5. The integrated GPU (a different bottleneck, for context)
Automatic route (`tools/auto_bench.py`: holds D = RIGHT and taps Space = A 5 times a second; reaches real gameplay at ~100 s):
fps falls from 120 (menus) to **37-38** in the sewer scene, GPU busy 24.6-25.5 ms. `NX_GPU_PROFILE=4`: three fragment shaders are 66%:
`d77107f0...` 7.3 ms (12 runs a frame), `d92f0b49...` 5.7 ms, `d92cef06...` 4.4 ms. The translated SPIR-V (Ryujinx's translator) is naive:
`spirv-opt -O` cuts `d77107f0` from 7,157 to 2,020 instructions and removes 1,269 function variables, but the GPU gain was **only ~2%**
(25.5 -> 24.9 ms; `tools/spirv_variant.py`). None of the 5,402 shaders keeps `RelaxedPrecision` or `Float16`. The phone's GPU is not the limit.

## 6. Verify on the phone
Install `Castlevania-v2-desbloqueado.apk`, play the heavy scene, then `touch <data root>/profile` (30 s), `adb pull profile.txt` and
`python tools/android_profile_report.py profile.txt --lib <unstripped libcastlevania-full.so> --names private/castlevania-full/il2cpp-names/names.tsv`.
Compare `real_proc`, `syscall`, `malloc` against section 1 and the fps/thread lines of `nx.log` against `nx-1815.log`.

## 7. What is left (not done)
- `record()`: one heap blob per bind (`blobs` is a vector of vectors) and a mutex per call.
- `main_016B62E8`: a skinning kernel, 6.7% of the phone's render thread.
- 120 fps is not reachable by this alone: the heavy scene needs ~17.8 ms of that thread at 51 fps.
