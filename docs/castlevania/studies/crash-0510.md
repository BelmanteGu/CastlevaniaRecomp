# Castlevania: Belmont's Curse, the 0xc0000005 crash at the first present (study, 2026-10-05)

Read-only study on branch `feat/castlevania` (worktree `SwitchGamesRecomp-castlevania`). Nothing in the code was changed.
Experiment logs: `private/castlevania/studies/` (e1_gc_on.log, e2_tracefs.log; a 78 MB trace log was deleted).

## 1. Executive summary

* **The crash is already gone in the current working tree.** `private/castlevania/nx.log` (20:53, exe built 20:48 with the
  previous agent's uncommitted edits) runs 60 s at 53 fps, 3,059 presents, no `CRASH`, no `unhandled svc`. `nx.log.prev` (20:38)
  is the crashing run and came from an exe built *before* `svc_gc.cpp` existed (svc_gc.cpp/kernel.h/platform_win.cpp are
  stamped 20:01; the last build logs before build5 are 19:23). That old run is what the task description describes.
* **Cause (confidence about 80%, medium-high):** Unity's Boehm GC (inside `main`, IL2CPP) ran a collection while the runtime
  did not implement its stop-the-world protocol: `svc 0x32 SetThreadActivity` and `svc 0x33 GetThreadContext3` were
  `unhandled svc` (no-ops), and our `setjmp` did not store callee-saved registers into the guest `jmp_buf`. The collector
  therefore scanned running threads with garbage contexts and without x19..x28, treated live managed objects as free, and
  released their blocks with `svc 0x2d UnmapPhysicalMemory` (the runtime really decommits). The next managed access to such a
  block faults. The faulting page is in the VAMM/alias region (guest 0x5800000000..0x6800000000 on Windows), which is the
  GC heap, at the same page `0x5943eb8xxx` each run because the run is deterministic up to the first GC.
* The three uncommitted pieces that fix it are: `runtime/src/svc_gc.cpp` (+ `kernel.cpp` cases 0x32/0x33, `HostRegion`),
  the `setjmp`/`longjmp` callee-saved store in `cpu.h`, and (belt and braces) `GC_DONT_GC=1` via `game::after_init`.
  `NX_GC=1` (GC enabled, GC_DONT_GC not set) also runs 60 s without a crash with 72 svc 0x32/0x33 collections in a 40 s trace:
  **the GC support works**, the env var is not what fixes it.
* Not reproducible with the current exe, so the old failure itself could not be re-observed; the attribution rests on the
  timeline, the unhandled-svc evidence, and the fact that enabling collections with the new support is stable.
* The next real blocker is no longer a crash: **no SPIR-V for 40 NVN shaders** (every draw is "no program", only clears
  present), see section 7.

## 2. Evidence

| # | Fact | Source |
|---|---|---|
| 1 | Old crash: `c0000005`, data address `5943eb833a` / `5943eb89fa` (varies by a few hundred bytes, same page `0x5943eb8000`). Guest lr `main+42786cc`, fp chain below. | nx.log.prev |
| 2 | `main+42786cc` = `System.IO.Path$$GetTempPath+0x5c`, called from `PathInternal$$GetIsCaseSensitive` (+0x8c), `PathInternal$$.cctor`, `File$$Exists`, `UnityEngine.ResourceManagement...TextDataProvider.InternalOp$$Start` (via `tools/il2cpp_addr.py`). I.e. the Addressables catalog load, plain managed code. | il2cpp_addr.py on the backtrace |
| 3 | The registers hold the UTF-16 string `"CASESENSITIVE..."` (x4/x5 = `0045005300410043 0053004e00450053`); the temp path/test string was a valid managed object a moment before, then its block was unreadable. | register dump in nx.log.prev |
| 4 | `5943eb833a` is a **guest** address (guest == host address here). Windows layout (runtime.h): heap 0x5000000000+6 GiB, **alias/VAMM 0x5800000000..0x6800000000**, stack 0x6800000000, kernel 0x6A00000000. So it is in the alias region that `svc 0x2c MapPhysicalMemory` fills: the Boehm heap. | runtime.h, kernel.cpp cases 0x2c/0x2d |
| 5 | `kernel.cpp` 0x2d decommits (`decommit()` + `vm_set` free): a GC block freed with `UnmapPhysicalMemory` really faults afterwards. | kernel.cpp:697 |
| 6 | 40 s trace with `NX_GC=1`: `svc 0x32` x144, `0x33` x69, `0x2c` x2,440, `0x2d` x41, 0x18 x35k, 0x17 x3.8k, 0x21 x129, 0xb x121k. No `unhandled svc`, no CRASH. | e3 trace (deleted) |
| 7 | The svc call sites `sdk+170204/17020c` are labelled `uniform_int_distribution<mersenne_twister>`: wrong symbol (nearest-preceding fallback). They are the raw `svc 0x32` / `svc 0x33` stubs inside the SDK's own svc wrappers/Boehm port, not random numbers. | trace |
| 8 | Horizon SVC table: 0x32 SetThreadActivity(handle, paused=1/running=0), 0x33 GetThreadContext3(ThreadContext*, handle), 0x17 ResetSignal, 0x18 WaitSynchronization, 0x1a/0x1b ArbitrateLock/Unlock, 0x1c/0x1d WaitProcessWideKeyAtomic/Signal, 0x21 SendSyncRequest, 0x0b SleepThread, 0x2c/0x2d Map/UnmapPhysicalMemory. | public Switchbrew table |
| 9 | Current exe + `GC_DONT_GC=1` (default): 60 s, 3,059 presents at 53 fps, 1.77 GB. With `NX_GC=1`: 60 s, 2,048+ presents, 1.64 GB. Both: no crash. | nx.log, e1_gc_on.log |
| 10 | With either setting the boot proceeds past the old crash point: `stat(rom:/CASESENSITIVETEST...)`, `settings.json`, `catalog.json`, ~1,800 `OpenFile` of `StreamingAssets/aa/Switch/*.bundle`, `resources.assets`, `StreamingAssets/Master.bank` (FMOD). | e2_tracefs.log (`NX_TRACE_FS=1`) |

## 3. Answers to the questions

**Q1 (faulting function, address).** Guest `main+42786cc`, `System.IO.Path.GetTempPath+0x5c` (managed code). The accessed
address 0x5943eb833a is a guest address in the alias/VAMM region (the GC heap), a page that was released (`Unmap
PhysicalMemory`) or never mapped; not null, not host, not in module range. The old `castlevania.exe+14f9...` host offsets cannot
be symbolized: that exe no longer exists (the map is from the 20:48 build). The faulting instruction is the load of a string
that is the temp-path/`CASESENSITIVETEST` managed object.

**Q2 (svc 0x32/0x33).** SetThreadActivity / GetThreadContext3, issued by the Boehm GC in `main`'s IL2CPP libgc (Unity's Switch
port: `GC_suspend_thread`/`GC_push_all_stacks`), through SDK svc stubs (the wrong symbol is a symbolizer artefact). Arguments:
(thread handle, 1 = pause then 0 = resume) and (buffer, handle). The old runtime logged them as unhandled: it returned an
error and left the 0x320-byte context buffer untouched, and the other threads kept running. They are not noise: they are the
cause (see summary). Temporal link: the crash comes at the first collection, right after `present interval 2 -> 1`; every
collection (72 in 40 s with NX_GC=1) now ends cleanly with `svc_gc.cpp`.

**Q3 (`_ZTH15gDeferredAction`).** A weak undefined TLS-init wrapper of a `thread_local` in `main` (`gDeferredAction`, a
per-thread "deferred action" scope guard). Disassembly of `main+154e6a0..154e710`: `adrp/ldr x20,[GOT]; cbz x20, skip; bl
<PLT>` around `mrs x8,tpidr_el0; add x22,x8,#0x18; str x21,[x22] ... str xzr,[x22]`. The compiler guards the wrapper call with a
null test, because the symbol is weak. The access to the variable itself is a direct local-exec `tpidr_el0+0x18`, which our CPU
struct supplies per thread (tpidr 6a01001000 in the dump), so TLS is fine. Our loader fills the unresolved GOT slot with a stub
instead of 0, so the guard passes and the stub (returns 0, logs 178 lines in 60 s) is called: **harmless**, not the cause.
Optional cleanup: leave weak undefined imports as 0 in the loader (or silence the log). Wonder/Odyssey did not have it.

**Q4 (experiments).** See section 5.

**Q5 (boot phase).** The Unity player is well past `il2cpp_init`: global-metadata.dat, RuntimeInitializeOnLoads.json,
ScriptingAssemblies.json, globalgamemanagers(+assets, resources), sharedassets0, level0 (first scene) are opened; the crash
was in the first managed script work of the scene (Addressables `ResourceManager`, loading `catalog.json`). It happened
after NVN device init (3 textures, uploads, window) and before the first `nvnQueueSubmit`, because the first collection fired
in the middle of that managed start-up.

**Q6.** Section 4.

## 4. Fix plan (ordered; most is already in the tree)

| Pri | Hypothesis / action | Where | Status | Validate | Risk |
|---|---|---|---|---|---|
| 1 | Stop-the-world GC support (SetThreadActivity 0x32 / GetThreadContext3 0x33): park threads, report guest registers from `KThread::ctx`, sp lowered by a margin with host-register/host-stack pointers pushed below it | `runtime/src/svc_gc.cpp` (113 lines), `kernel.cpp` cases 0x32/0x33, `kernel.h` (KThread fields, `HostRegion`), `loader.cpp`/`kernel.cpp` (HostRegion in svc/HLE entry), `platform_{win,android,mac}.cpp` (thread_native_self/suspend/resume/host_regs) | Written by the previous agent, **complete enough**: it runs 72 collections without a crash. Do not rewrite, finish and harden (see below). | `NX_GC=1` run 60 s: no CRASH; later a run of several minutes with `NX_MEM_LIMIT_GB` low to see memory stay flat (GC reclaiming) | Additive; the guards are per thread atomics on the svc path (one fetch_add per svc: measure fps on Wonder/Odyssey before merging). Make platform stubs return false on mac/android until implemented. |
| 2 | Callee-saved registers in `setjmp` (Boehm's `GC_with_callee_saves_pushed` uses setjmp to expose x19..x28/d8..d15) | `runtime/include/nx/cpu.h` (the `jb` store, +7 lines) | In tree | same as 1 | `buf > 0x10000` guard; a 168-byte store only into the guest-supplied buffer: safe for other games (musl layout: **check Wonder/Odyssey's jmp_buf size >= 0xa8**, otherwise limit it behind a `game::Info` flag) |
| 3 | Safety net: `GC_DONT_GC=1` unless `NX_GC=1` | `games/castlevania/game.cpp` after_init, `hle_posix.cpp` getenv map | In tree | Remove once a 10+ min run with GC on is clean; until then it is a good default (leaks, 1.77 GB after 60 s, 8 GB guard) | Castlevania only |
| 4 | Unmap vs concurrent access: `UnmapPhysicalMemory` really decommits. If a stray guest access to a freed block still faults after 1-3, change `0x2d` to keep the pages committed (zero them) and only mark them free in the vm map | `kernel.cpp` case 0x2d | Not done | `NX_GC=1` long run | Castlevania/VAMM only (gate by `game::Info::keep_unmapped`) |
| 5 | Weak undefined imports left at 0 (`_ZTH15gDeferredAction`) | `loader.cpp`/import linking (resolve with weak flag) | Not done | the `missing import called: _ZTH...` lines disappear | Low; only silences 178 lines/min, optional |
| 6 | Static roots: previous agent suspected they are not found (String.Empty freed). With NX_GC=1 stable for 72 collections this looks untrue; keep `QueryMemory` honest anyway (main's .data/.bss are reported inside one type-3 perm-5 block of 0x510f1c8 bytes: `QueryMemory 4000000000 -> size 510f1c8 type 3 perm 5`). Make `vm_set` report the data/bss segments as CodeMutable (type 4, RW) | `loader.cpp` module registration | Not done | `NX_TRACE=1` shows data pages as type 4 | Low, but changes what every game sees: put it behind `game::Info` first |

How the GC finds a guest thread's stack with the existing code: `KThread::ctx` (CPU struct) has the guest sp/x registers;
`svc_get_thread_context3` copies them into the Horizon `ThreadContext` (x0..x28, fp, lr, sp, pc=lr, v0..v31, fpcr/fpsr,
tpidr) and, for a thread OS-suspended while in recompiled code (guest values may be in host registers/spills), pushes
pointers found in the host registers and host stack below `sp` (margin 2,048 bytes). That is all the GC needs (sp and the
stack range from `GetInfo`/the TLS pthread bounds). Weak spots to harden: (a) `pc` is lr (fine for Boehm); (b) a thread parked
in `HostRegion` is consistent but its `ctx.x[31]` may lag; (c) no lock-order check if the paused thread holds a runtime
lock (the code retries); (d) `os_suspended` threads that the GC never resumes (exit during GC) are leaked-suspended.

## 5. Experiments (current exe `build/castlevania.exe`, 20:48, NX_GPU=NVIDIA, headless)

| Run | Switches | Result |
|---|---|---|
| E1 | `NX_GC=1` (GC enabled), 60 s | No CRASH, no unhandled svc, 2,048+ presents, 1.64 GB |
| E2 | `NX_TRACE_FS=1`, 40 s | Boot proceeds past the old crash point: settings.json, catalog.json, 1,833 fs lines, ends at `Master.bank` (FMOD) |
| E3 | `NX_TRACE=1 NX_GC=1`, 40 s (log 78 MB, deleted) | svc counts in the table above; svc 0x32 x144, 0x33 x69; no `unhandled svc`; no CRASH |
| ref | default (GC_DONT_GC) = `nx.log` | 3,059 presents at 53 fps, 1.77 GB, no crash |

Switches not needed (mem guard, pipelined) because the crash does not reproduce. The old crash itself could not be
re-run: the pre-20:01 exe is gone.

## 6. Open questions

* Which of (svc_gc) and (setjmp callee-saved) was strictly necessary? Both are in the exe; split-test by temporarily making
  `svc_set_thread_activity` return 0xE401 (needs a rebuild, not allowed in this study).
* Does the Boehm port use `GC_DONT_GC` through `getenv` at all (we assume so: the `getenv(GC_DONT_GC)` HLE is hit; `NX_TRACE` log
  would show `getenv(GC_DONT_GC)` calls). Not verified in this study.
* Long-run stability with GC on (a 60 s run is only 72 collections).

## 7. Next blockers (not investigated in depth)

1. **Shaders (certain):** 40 programs with `no private/castlevania/spirv/<hash>.spv` and no `results.tsv`; stats
   "240 draws recorded, 240 no program". Run with `NX_DUMP_SHADER_MISSES=1` and translate offline with the same pipeline used for
   Wonder/Odyssey (`private/<game>/spirv/*.spv` + `results.tsv`), then check the NVN 19.3.16 shader header (`control` blocks at
   0x4005868xxx..) for the Maxwell program layout.
2. **Audio:** FMOD `Master.bank` is opened but no audio service (`audren:u`/`audout:u`) has been requested yet; expect missing
   IPC services as soon as FMOD initializes (the SDK `nn::audio` path), plus `nn::fs` cmd 51/53 (stubbed) and `acc:u0`.
3. **Threads/time:** the main thread sits in `main+d3cf90` (frame pacing) with ~25 workers parked at `nnMain+5ca8`
   (`nn::os` waits); `stall:` messages of ~110-800 ms and one "long wait over 5 s" on thread 51 (SDK system-worker) are benign so
   far. `fs: slow read` 30-83 ms on Windows is I/O, not logic. Also `nnProfilerRecordHeartbeat` spam in the log (silence it).
4. After the first frame: IL2CPP `Burst` code, input (`hid::GetTouchScreenStates` is a stub returning 0 states) and the savegame
   (`save:/PLAYERPREFS` not found, created on demand).
