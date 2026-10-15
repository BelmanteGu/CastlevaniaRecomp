# Castlevania: Belmont's Curse Demo freezes after the title: decision document (2026-10-06)

Scope: study only. No runtime, recomp or game code changed; the only file added is this one. Build used:
`private/castlevania/build/castlevania.exe` (2026-10-06 00:15, tree of `987e365`). Own runs: 5 of 5 allowed
(`private/castlevania/studies/f1..f5_*.log`, all `NX_GPU=NVIDIA NX_MUTE=1`). Older evidence: the seven `hang:` reports in
`nx1, nx3, nx_B, nx_r, nx_s, nx_t1, nx_T3.log`. Disassembly was done on `private/castlevania/analysis/{main,sdk}.bin` with
capstone (RVA = file offset); function names below are mine unless they come from the SDK symbols or the IL2CPP script.json.

## 1. Executive summary

**Most likely cause (confidence about 70%): a lost wake-up in our `WaitProcessWideKeyAtomic`.** The kernel releases the
guest mutex word (`unlock_mutex`, `runtime/src/kernel.cpp:206`) *before* it sets the condition variable's "has waiters"
word (`store32(key, 1)`, `kernel.cpp:213`). The SDK's `nn::os::detail::InternalConditionVariable::Signal/Broadcast` test
that word in guest code and skip the `SignalProcessWideKey` svc when it is 0 (`sdk+1458c0`, `sdk+1458d4`, disassembly in
section 4.2). In the window between the two stores another thread can take the freed mutex with a plain compare-and-swap,
post the semaphore (count 0 -> 1), see `*cv == 0`, not call the kernel, and the waiter then registers and sleeps forever with
`count == 1`. Horizon's kernel writes the cv word first (Atmosphere `KConditionVariable::Wait`: write `1` to the key, then the
next-owner value to the mutex address). Our order is the reverse.

* **Why it matches the freeze.** Everything the game does is built from nn::os semaphores (Unity's ObjectLock, the
  PersistentManager mutex, the job queue). One lost post leaves the main thread waiting on a semaphore nobody will post, all
  other threads idle: exactly the dump (main in `AcquireSemaphore`, 18 job workers idle, no thread holding the lock).
  It is intermittent (7 hangs in the 14 earlier logs that have a press, some of them from older builds; 0 in my 4 idle-machine
  press runs), strikes at a random time (frame
  750-3078) and under load (scene load), which are the signs of a race.
* **The test that proves the mechanism** (done, section 4.4): a stand-alone model of `kernel.cpp` plus the SDK's mutex,
  condvar and semaphore (source in the appendix). Current order: 7 hangs in 63 ping-pong runs. Horizon order: 0 in 63.
  Fisher exact p = 0.006.
* **What is not proven:** that this is the race the game hit. I could not reproduce the game hang in 5 runs (idle machine).
  The remaining 30% is a Unity-internal lock-order inversion (ObjectLock vs PersistentManager mutex, section 2, H7) or another
  semantic gap; the validation in step 4 separates them.

**Fix (<= 5 steps, about 3 h including validation, risk very low):**

1. `runtime/src/kernel.cpp`, `svc_wait_process_wide_key` (lines 203-223): move `unlock_mutex(mutex);` (line 206) to after
   `store32(key, 1);` (line 213). Everything stays under `g_k`, so a signaler entering the kernel waits for the lock and finds
   the waiter already queued. Nothing else in the function changes (the timeout path already does the cleanup).
2. Diagnostics worth keeping (env-gated): make the hang report (`kernel_watch.cpp`) dump the 0x100 bytes of the Unity
   ObjectLock at `main+0x724a848` and the two semaphores it points to; extend `NX_TRACE_ADDR` (`kernel.cpp:254`) to log
   `WaitProcessWideKey/SignalProcessWideKey/ArbitrateLock` on that address (today it only sees `WaitForAddress`, which
   this SDK never uses for semaphores, so the switch printed nothing).
3. Rebuild only the Castlevania exe; run the model (`old.exe`/`new.exe`, appendix) as a regression test.
4. Validate: 10 windowed runs of 120 s with a Start press at 15 s, with 6 busy-loop processes in the background (the load
   that made the earlier runs hang), expect 0 hangs; then Wonder, Odyssey (Cap Kingdom) and Hades 60 s smoke runs
   (`tools/regress.ps1`), expect no change in fps or behaviour.
5. If a hang still happens with the fix: the diagnostics of step 2 give the lock state and the last svc on the cv; go to H7.

Risk for Wonder/Odyssey/Hades: the new order is Horizon's own, it only removes a window; it adds no wait and no lock.

What depends on the user: nothing is needed to apply the fix. For the validation runs a free machine (no builds in
parallel) makes the old bug rarer, so the 6-process load is part of the test.

## 2. Hypotheses, ranked

| # | Hypothesis | Verdict | Evidence for | Evidence against | Cost to verify / fix |
|---|---|---|---|---|---|
| H1 | Lost wake-up, kernel primitive | **most likely, ~70%** | SDK skips the svc when `*cv == 0` (4.2); kernel sets the word after releasing the mutex (4.1); model hangs 7/63 vs 0/63 (4.4); dump has no thread holding the lock in 5 of 7 hangs; random frame of the hang; main waits on a semaphore | not reproduced in the game (0 hangs in 4 press runs on an idle machine) | verified; fix 1 line moved, 3 h with validation |
| H7 | Unity lock-order inversion (ObjectLock write held by the loader thread 6e, PersistentManager mutex held by main) exposed by our timing | ~20% | in `nx_s`/`nx_t1` thread 6e waits on the PersistentManager mutex (`main+c812d4`) while main sits in a PersistentManager function (`c82ef0`) asking for the ObjectLock read lock | needs the loader thread to hold the write lock while waiting on a lock main holds; 5 of 7 dumps show 6e waiting on the *write* lock with nobody holding it | one hang with the step 2 dump: reads the lock word and the PM owner (`+0x1b0`) |
| H2 | Missing HLE service (IPC, sockets, audio, movie, async IO) | no, ~3% | none | no thread is inside `SendSyncRequest`/IPC at the hang; `bsd:s`/`ssl:s`/`acc:u0`/`aoc:u` are only called during start-up (log lines 1-200) and the title runs 30+ s after; audio threads wait normally on their events (6c, 70, 71-74); the main thread's wait is a guest semaphore | read the dumps |
| H3 | Worker died / parked, post never sent | no, ~3% | none | no `parked`, `exited`, `CRASH`, `unhandled svc`, `fault` in any of the 7 hang logs; threads 6f/75 are sleepers (`main+6f50c4` = after `nn::os::SleepThread`), not exited | grep |
| H4 | Applet focus / pause | no, ~1% | thread 6b polls `nn::oe::TryPopNotificationMessage` | it polls and keeps running; the player ran 30-60 s before the freeze; a paused player does not enter a lock | read |
| H5 | Only the presenter stalled | no, ~1% | `hang: no frame` counts presents | the game's own main thread is blocked in guest code (`AcquireSemaphore`), not in `nvnQueuePresent` or a fence | read |
| H6 | Garbled glyphs and white box are a separate defect | likely a symptom of the freeze, see section 7 | | | |

The earlier premise "the title loads the next scene on its own" is **false**: the ~1,800 `fs: OpenFile(...bundle)` and the
Master.bank/Dialog banks are Addressables probing every bundle at *start-up* (first window of the log, `slow read ...
64 bytes at 0`), see 4.3. And a freeze was only seen after a button reached the game (4.3).

## 3. Thread census at the hang (`nx_B.log`, frame 1910; the other six hang logs have the same set)

Handles are `0x10000 + n` in the log; "id" is the hex thread id of the log. Roles marked (?) are inferred from code and
the creation order, not from names.

| id(s) | Where it waits | Role |
|---|---|---|
| 50 | `AcquireSemaphore` <- `main+84e100` <- `84f0f0` <- `c82ed8` <- `c82f04` <- `adb08c` .. `ca6258 (nnMain)` | game main thread: after destroying an object in the PersistentManager it re-takes the Unity ObjectLock **read** lock (`84df90`), slow path, semaphore at lock+0x70 |
| 51 | `MultiWait::WaitAny` in `RegisterSystemWorkerHandler` | nn::os system worker (normal) |
| 52, 53 | semaphore `main+abfd90` <- `ac3d50` | Unity worker threads (?) |
| 54 | `WaitEvent` `main+cae094 (nnMain+87a4)` | Unity helper thread (?) |
| 55 | `TimedAcquireSemaphore` `main+5bc3bc` | timed worker (?) |
| 56-67 (18) | semaphore `main+8b3468` <- `8b4358` | job-system workers, idle (they spin in `bl d29210` for a while first; 56 is caught in that spin in `nx_t1`) |
| 68 | semaphore `main+d2a158` <- `abf29c` | worker (?) |
| 69 | semaphore `main+8c14b8` | file read thread (the function prints "Could not open file %s for read") |
| 6a | `WaitEvent` `main+1b3ead0` | event waiter (?) |
| 6b | `nn::oe::TryPopNotificationMessage` loop (`cb7040`) | applet message poll, runs |
| 6c | `WaitSystemEvent` loop (`d35040`: SignalEvent, WaitSystemEvent, read time) | FMOD/audio feeder (?), created after `audio: no audio device, timer pacing` |
| 70 | `nn::audio::GetReleasedAudioOutBuffer` + `InterProcessEvent::TimedWait` (`6f9070`) | audio-out thread (FMOD output) |
| 71-74 | semaphore `main+6f5488` | FMOD mixer/stream workers (?) |
| 6f, 75 | `SleepThread` loop (`main+6f50c4`) | FMOD timers/async (?) |
| 6d | semaphore `main+d4cddc` | worker (?) |
| **6e** | `AcquireSemaphore` <- `main+84e1f0` (WriteLock slow path, semaphore at lock+0x08) <- `c35ec8` <- `c44a90` .. `add960` | **loader/preload thread** (?): wants the ObjectLock **write** lock inside `c35e50` (instance-id to object lookup) |
| 76, 77 (`nx_t1` only) | `55a930` semaphore; `Thread.Sleep(10)` loop in `Pathfinding.GraphUpdateProcessor.ProcessGraphUpdatesAsync` | A* package threads, harmless |

The IO thread is 69, the FMOD set is 6c-75 (created right after the audio message). There is no thread that holds the lock:
none of the other threads has a frame in a function that calls the ObjectLock acquire (15 read, 38 write call sites).
In `nx_s`/`nx_t1` thread 6e is not in the write-lock slow path but at `c812d4` (PersistentManager mutex, a recursive mutex over
a lightweight semaphore: owner `+0x1b0`, depth `+0x1b8`, semaphore `+0x148`, counter `+0x150`) with the lock *released* by
the `84e200` calls at `c3600c`: main still waits for a post that was never delivered (H1) or a cycle (H7).

## 4. Findings and tests

### 4.1 Kernel code (what we do)

`runtime/src/kernel.cpp`, current:

```
203  static uint32_t svc_wait_process_wide_key(uint64_t mutex, uint64_t key, uint32_t tag, int64_t timeout) {
204      std::unique_lock lk(g_k);
205      KThread* self = t_self;
206      unlock_mutex(mutex);              // <-- the guest mutex word is released here (stored 0 when nobody waits)
207      self->wake = false; self->wait_mutex = mutex; self->wait_key = key; self->wait_tag = tag; ...
212      g_cv_waiters.push_back(self);
213      store32(key, 1);                   // <-- only now the "has waiters" word is set
214      if (block(lk, self, timeout, "WaitProcessWideKeyAtomic")) return self->wait_result;
```

Between 206 and 213 another host thread (guest threads run in parallel, the guest mutex fast path is a plain CAS that never
enters the kernel) can lock the mutex, increment the count and call `Signal`. `svc_signal_process_wide_key` would still be
correct (it runs under `g_k` and would find the waiter), but the SDK never gets there (4.2).

The rest of the primitives were reviewed against Horizon and are right: `svc_arbitrate_lock/unlock`, `unlock_mutex` hand-over
with the wait bit, `SignalProcessWideKey` (`count <= 0` = all, mutex hand-over, clearing the word when no waiter is left),
timed wait (returns without the mutex, SDK re-locks), `WaitForAddress/SignalToAddress` (types 0-2 match; the SDK 19 build
of this game does not use them for semaphores: threads wait in `InternalConditionVariableImplByHorizon::Wait`, `svc 0x1c`).
The ldxr/stxr emulation (`cpu.h:139`, CAS on the remembered value) can only give a false success on ABA, which is harmless for
the read-modify-write loops used here. No `unhandled svc` in any of the 7 logs.

### 4.2 SDK code (what the game does), from `sdk.bin`

```
nn::os::AcquireSemaphore     sdk+13c800: lock cs (+0x1c); while (count(+0x14) == 0) cond_wait(cv(+0x20), cs); count--; unlock
InternalConditionVariable::Wait
                              sdk+145900: tag = ThreadType+0x1b0; svc 0x1c (sdk+170124) with timeout -1 / the given one
InternalConditionVariable::Signal     sdk+1458c0:  ldr w8,[x0] ; cbz w8, ret ; mov w1,#1  ; b svc 0x1d (sdk+17012c)
InternalConditionVariable::Broadcast  sdk+1458d4:  ldr w8,[x0] ; cbz w8, ret ; mov w1,#-1 ; b svc 0x1d
```

So in this SDK `Signal` is a no-op while the kernel-maintained word is 0. Horizon (Atmosphere
`KConditionVariable::Wait`) writes `1` to that word first and the mutex's next-owner value second, inside the scheduler lock.

### 4.3 What the logs say about "why it leaves the title"

* Bundle opens: `private/castlevania/studies/f3_press_a.log` has 1,738 bundle/bank `OpenFile` lines, all in the first
  ~2,300 of 13,314 lines (start-up, 64-byte header reads); 0 after the press. `f1`: 1,825 total, 5 after the press. They are
  Addressables probing, not a scene load.
* `hid: first buttons` (1 = A, 0x400 = Plus) appears in **all** seven hang logs and the hang comes 350-2,900 frames
  after it (press / hang frame: nx_B ~1560/1910, nx1 ~540/1332, nx3 ~120/750, nx_r ~1080/1764, nx_s ~1140/1753,
  nx_t1 ~180/3078, nx_T3 ~180/767). Pre-fix runs without a press (`nx_k`: 179 windows = 10,740 frames) never hung.
  `GetNpadState` returns buttons only for player 1 and only from XInput pad 0, the keyboard (only when our window is the
  foreground window) and `NX_INPUT`/`NX_INPUT_SCRIPT` (`platform_win.cpp:306-364`, `input_script.cpp`); nothing else invents a
  press. So "nothing was pressed" does not hold for the hang runs; the press starts the transition (textures 424x424,
  224x476, 512x288 BC1 created right after, `nx_B.log` after line 3181, images 79 -> 171 MB).
* Applet/hid state is fine: `ICommonStateGetter cmd 66/900`, `ISelfController cmd 1/2` are stubs that answered, hid reports a
  connected full-key pad 0 (`IsConnected = 1`), the `nn::oe` poll thread runs.

### 4.4 Decisive tests

| Test | Command / setup | Result |
|---|---|---|
| T1 headless, `NX_TRACE_FS=1`, press A at 20 s (0.3 s) | `f1_press_a.log` | 150 s, no hang, 34 fps |
| T2 probe, press A at 10 s (2 s hold) | `f2_probe.log` | `first buttons 1` seen: a 0.3 s hold can be missed during a load hitch, use >= 1.5 s |
| T3 headless, `NX_TRACE_FS=1`, press at 15 s (1.5 s) | `f3_press_a.log` | 150 s, no hang, 55 fps, 0 opens after the press |
| T4 windowed, `NX_TRACE_FS=1`, press at 15 s | `f4_win_press.log` | 140 s, no hang, 51 fps; gpu images 79 -> 147 -> 171 MB, the **same state** as `nx_B` at its hang (171 MB, 52/12 targets) and it survived |
| T5 windowed, 6 busy-loop processes, presses at 15/45/70 s | `f5_stress.log` | 140 s, no hang; fps fell to 9.5 under the load, so the run was far slower than the earlier ones |
| T6 model of the kernel + SDK semaphores (appendix), 6-8 thread pairs, 5-25 s each, g++ -O2 | `old.exe` (current order) vs `new.exe` (Horizon order) | **old: 7 hangs / 63 runs; new: 0 / 63** (3/18, 2/30, 2/15 vs 0/18, 0/30, 0/15) |
| T7 live memory read of a hung process | `ReadProcessMemory` script (lock at `main+0x724a848`, pointer slot `main+0x6c205d0`) ready, but T1-T5 never hung | not obtained |

T1-T5 reproduce the state of every hang log except the hang itself, so the hang is a race (timing), which T6 explains.
The earlier hang runs were made while the main session built and ran other things (more preemption inside the 100 ns window).
`NX_TRACE_ADDR` could not be used on the semaphore: `trace_addr()` is only checked in `svc_wait_for_address/signal_to_address`
(`kernel.cpp:264,312`), and the SDK's semaphores use `svc 0x1c/0x1d`.

### 4.5 Unity lock decode (for H7 and for the step 2 dump)

* `main+84df90` ReadLock, `84e110` WriteLock, `84e200` unlock: one global lock at `main+0x724a848` (the GOT slot
  `0x6c205d0` holds its address). The state is one 64-bit word with three signed fields (bits 0-20, 21-41, 42-63), updated by
  CAS; blocked threads wait on two `nn::os::Semaphore`s reached through lock+0x70 (readers, counter +0x78) and lock+0x08
  (writers, counter +0x10). The string at `0x51bd099` ("object lock does not support promotion from readlock to
  writelock") is referenced from the read path: it is Unity's ObjectLock. A per-thread depth in a pthread TLS slot
  (`[0x724a920]`) makes it recursive; `main+0xd291e0` is `IsMainThread()`; the byte at `main+0x724a960` is "main holds the read lock".
* `main+c35e50`: instance id -> object lookup (hash, write lock, falls to `c80fc0` when the object is not there).
  `c80fc0`: PersistentManager lock (owner `+0x1b0`, depth `+0x1b8`, semaphore `+0x148`).
  `c82d30`/`c82ef0`: PersistentManager removes an object from its map under that mutex, then calls `84f0d8` (add to the
  destroyed-set under the ObjectLock read lock).

## 5. What it is NOT

* Not command lists, handles, shaders, texture handles of the menu (fixed in `987e365`).
* Not `_ZTH15gDeferredAction`, `nnProfilerRecordHeartbeat` (log noise, return 0).
* Not FMOD/audio (no thread blocked on an audio event that the HLE should deliver; the audio threads wait normally).
* Not the title loading a scene by itself, not a spurious hid press (see 4.3), not a controller disconnect (IsConnected=1).
* Not applet focus (thread 6b keeps polling; the game rendered for 30-60 s).
* Not the replay/present thread (the game's main thread is blocked in guest code).
* Not a crash or a dead worker (no `parked`/`exited`/fault lines).
* Not `WaitForAddress` / `SignalToAddress` / `ArbitrateLock` semantics (reviewed, 4.1).

## 6. Open questions

1. Is the race the game's? Needs one hang with the dump of step 2 (lock word, semaphore counts), or 10 clean runs with the fix
   under load (step 4).
2. The exact window in the game: which semaphore lost the post? The state (count 1 with the waiter asleep) would show it.
3. Which Unity thread is 6e (`add960`-chain)? Only needed for H7.
4. Do Wonder/Odyssey/Hades SDKs also test `*cv` before the svc? If yes, the same race was latent there (a rare unexplained
   hang in an old run would be a candidate).
5. How many `.spv` contain BRX/else-if chains for Castlevania (section 7)?

## 7. The garbled frame (H6), separate plan (not implemented)

What the frozen frame shows (`03-frozen-frame-after-hang.png`): black background, two fans of gold cards in perspective,
a blurred white rectangle (lower left) and white malformed glyphs (upper right).

* **Most of it is probably a symptom of the freeze, not a second defect.** The game stopped in the middle of the transition
  load: the pre-hang statistics of `nx_B` say `textures not ready: 70 no image, 6 not uploaded`, and a sampled texture with
  no image/upload is read as white. BC1 (`0x42/0x46`, `nvn_bc.cpp:181`) card art and the blur render target would give
  exactly a white box. Fix the freeze first and look at the *normal* transition frame (press, then screenshot at +6 s).
* If glyphs are still wrong in a transition that completes: (1) the text shader is Unity TMP SDF with a R8 atlas: DEBUG.md #5
  (swizzle: alpha = R must be in the `VkImageView`) is already implemented; check that atlas textures created in the
  transition (dynamic font asset) go through `nvnTexturePoolRegisterTexture` with their swizzle, with `NX_TRACE_DRAWS` on the
  TMP fragment hash. (2) Translator: `private/castlevania/spirv` (5,385 `.spv`) was generated by the shared Ryujinx harness
  `tools/maxwell/spirv_harness` whose csproj applies the `SpirvGenerator.Generate` patch with `tools/maxwell/apply_patch.py`
  at build time (patch committed 2026-09-29 in `1fd3c9f`, before the Castlevania batch of 2026-10-05), so the `else if`
  chains (DEBUG.md #18, TRANSLATOR.md "Silent miscompile") are handled for any build of the harness from this tree. Not
  verified: how many of the 5,385 contain BRX; do it by decoding the Maxwell code (`code_*.bin` in `shader_misses`/`shaders_extracted`)
  for opcode BRX with the harness decoder (a `--stats` pass), then compare the `.spv` of a TMP shader against the GLSL
  with `spirv-cross`.
* Cost: 1-2 h after the freeze is fixed, only if the symptom survives.

## Appendix A. The model (`cvrace.cpp`)

Build: `g++ -O2 -std=c++20 -DORDER_OLD=1 cvrace.cpp -o old.exe` and `-DORDER_OLD=0` for new. Run:
`old.exe <pairs> <iterations> <seconds>`; exit code 1 = hang (no progress for 2 s). It copies the logic of
`svc_arbitrate_lock/unlock`, `svc_wait_process_wide_key`, `svc_signal_process_wide_key`, `unlock_mutex`, `block`, `wake` from
`kernel.cpp`, and models the SDK side (libnx-style mutex, `AcquireSemaphore`, `ReleaseSemaphore` with the `*cv != 0` test).

```cpp
// Stand-alone model of runtime/src/kernel.cpp (WaitProcessWideKeyAtomic / SignalProcessWideKey / ArbitrateLock /
// ArbitrateUnlock, copied logic) plus the SDK's nn::os mutex / condvar / semaphore as recompiled in sdk.bin
// (Signal/Broadcast return without a svc when *cv == 0: sdk+1458c0 / sdk+1458d4).
// Build: g++ -O2 -std=c++20 -DORDER_OLD=1 cvrace.cpp -o old.exe ; -DORDER_OLD=0 for the Horizon order (key=1 before the unlock).
#include <algorithm>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cstdint>
#include <cstdio>
#include <mutex>
#include <thread>
#include <vector>
using namespace std;
constexpr uint32_t kWait = 0x40000000;
struct KT { condition_variable_any cv; bool wake = false; uint32_t* wait_mutex = nullptr; uint32_t wait_tag = 0; uint32_t* wait_key = nullptr; };
static recursive_mutex g_k;
static vector<KT*> g_mutex_waiters, g_cv_waiters;
static thread_local KT* t_self;
static uint32_t ld(uint32_t* a) { return __atomic_load_n(a, __ATOMIC_SEQ_CST); }
static void stw(uint32_t* a, uint32_t v) { __atomic_store_n(a, v, __ATOMIC_SEQ_CST); }
static bool cas(uint32_t* a, uint32_t e, uint32_t v) { return __atomic_compare_exchange_n(a, &e, v, false, __ATOMIC_SEQ_CST, __ATOMIC_SEQ_CST); }
static void wake(KT* t) { t->wake = true; t->cv.notify_one(); }
static void rm(vector<KT*>& v, KT* t) { v.erase(remove(v.begin(), v.end(), t), v.end()); }
static void block(unique_lock<recursive_mutex>& lk, KT* s) { s->cv.wait(lk, [&] { return s->wake; }); }
static void unlock_mutex(uint32_t* addr) {
    KT* next = nullptr; int more = 0;
    for (KT* t : g_mutex_waiters) if (t->wait_mutex == addr) { if (!next) next = t; else more++; }
    if (!next) { stw(addr, 0); return; }
    rm(g_mutex_waiters, next);
    stw(addr, next->wait_tag | (more ? kWait : 0));
    wake(next);
}
static void svc_arbitrate_lock(uint32_t owner, uint32_t* addr, uint32_t tag) {
    unique_lock lk(g_k); KT* s = t_self;
    if (ld(addr) != (owner | kWait)) return;
    s->wake = false; s->wait_mutex = addr; s->wait_tag = tag; g_mutex_waiters.push_back(s); block(lk, s);
}
static void svc_arbitrate_unlock(uint32_t* addr) { unique_lock lk(g_k); unlock_mutex(addr); }
static void svc_wait_pwk(uint32_t* mutex, uint32_t* key, uint32_t tag) {
    unique_lock lk(g_k); KT* s = t_self;
#if ORDER_OLD
    unlock_mutex(mutex);                                  // kernel.cpp:206 (current order)
    s->wake = false; s->wait_mutex = mutex; s->wait_key = key; s->wait_tag = tag;
    g_cv_waiters.push_back(s); stw(key, 1);               // kernel.cpp:212-213
#else
    s->wake = false; s->wait_mutex = mutex; s->wait_key = key; s->wait_tag = tag;
    g_cv_waiters.push_back(s); stw(key, 1);               // Horizon: key = 1 first ...
    unlock_mutex(mutex);                                  // ... then the mutex goes to the next owner
#endif
    block(lk, s);
}
static void svc_signal_pwk(uint32_t* key, int count) {
    unique_lock lk(g_k); int n = 0;
    for (size_t i = 0; i < g_cv_waiters.size() && (count <= 0 || n < count);) {
        KT* t = g_cv_waiters[i];
        if (t->wait_key != key) { i++; continue; }
        g_cv_waiters.erase(g_cv_waiters.begin() + i); n++;
        for (;;) {
            uint32_t v = ld(t->wait_mutex);
            if (v == 0) { if (!cas(t->wait_mutex, 0, t->wait_tag)) continue; wake(t); break; }
            if (!(v & kWait) && !cas(t->wait_mutex, v, v | kWait)) continue;
            g_mutex_waiters.push_back(t); break;
        }
    }
    bool others = any_of(g_cv_waiters.begin(), g_cv_waiters.end(), [&](KT* t) { return t->wait_key == key; });
    if (!others) stw(key, 0);
}
// ---- SDK side (libnx-style mutex, nn::os condvar and semaphore) ----
static void mutex_lock(uint32_t* m, uint32_t tag) {
    for (;;) {
        uint32_t v = ld(m);
        if (v == 0) { if (cas(m, 0, tag)) return; continue; }
        if (!(v & kWait) && !cas(m, v, v | kWait)) continue;
        svc_arbitrate_lock(v & ~kWait, m, tag);
        if ((ld(m) & ~kWait) == tag) return;
    }
}
static void mutex_unlock(uint32_t* m, uint32_t tag) { if (cas(m, tag, 0)) return; svc_arbitrate_unlock(m); }
struct Sem { uint32_t cs = 0, cv = 0; int count = 0; };
static void sem_acquire(Sem* s, uint32_t tag) {
    mutex_lock(&s->cs, tag);
    while (s->count == 0) svc_wait_pwk(&s->cs, &s->cv, tag);   // returns with the mutex handed over
    s->count--; mutex_unlock(&s->cs, tag);
}
static void sem_release(Sem* s, uint32_t tag) {
    mutex_lock(&s->cs, tag);
    s->count++;
    if (ld(&s->cv) != 0) svc_signal_pwk(&s->cv, 1);              // sdk+1458c0: skipped when *cv == 0
    mutex_unlock(&s->cs, tag);
}
int main(int argc, char** argv) {
    int pairs = argc > 1 ? atoi(argv[1]) : 3; long iters = argc > 2 ? atol(argv[2]) : 2000000; int secs = argc > 3 ? atoi(argv[3]) : 20;
    static atomic<long> done{0};
    vector<Sem*> a, b; vector<thread> th;
    for (int p = 0; p < pairs; p++) {
        Sem* s1 = new Sem; Sem* s2 = new Sem; a.push_back(s1); b.push_back(s2);
        th.emplace_back([=] { KT k; t_self = &k; uint32_t tag = 0x100 + 2 * p;
            for (long i = 0; i < iters; i++) { sem_release(s1, tag); sem_acquire(s2, tag); done++; } });
        th.emplace_back([=] { KT k; t_self = &k; uint32_t tag = 0x101 + 2 * p;
            for (long i = 0; i < iters; i++) { sem_acquire(s1, tag); sem_release(s2, tag); } });
    }
    long last = -1; int stuck = 0;
    for (int t = 0; t < secs * 10; t++) {
        this_thread::sleep_for(chrono::milliseconds(100));
        long d = done.load();
        if (d >= iters * pairs) { printf("%s: finished %ld round trips, no lost wakeup\n", ORDER_OLD ? "OLD order" : "NEW order", d); _Exit(0); }
        if (d == last) { if (++stuck >= 20) { printf("%s: HANG after %ld round trips (no progress for 2 s)\n", ORDER_OLD ? "OLD order" : "NEW order", d); _Exit(1); } } else stuck = 0;
        last = d;
    }
    printf("%s: timeout at %ld round trips\n", ORDER_OLD ? "OLD order" : "NEW order", done.load()); _Exit(2);
}
```
