# Castlevania: the SDK abort after the title (study, 2026-10-06)

Scope: study. Code changed only in three small .cpp commits (see section 8). Own runs of the exe: 9 (6 planned + 3 asked
by the main session), logs in `private/castlevania/studies/x1..x6, y1..y3, z1, z2`.

## 1. Executive summary

* The abort is the first symptom of **missing C++ exception unwinding**, not of a graphics/HLE bug. The guest throws a
  perfectly **legitimate, deterministic** managed exception: `System.NullReferenceException` raised by
  `HUDSetImagesParameters.Start()` -> `SetImagesParameters(1, ...)` (RVA 0x1F70C50, throw site `+0x408`) because
  `_images[1]` is null. On a real Switch Unity catches it in `il2cpp_runtime_invoke` (a C++ `catch` at
  `main+0x5584f4`), logs it and goes on. We die because the SDK's libunwind cannot finish the search/unwind.
* The null is **in the shipped data**: scanning all 1886 Addressables bundles with UnityPy, 13 `HUDSetImagesParameters`
  objects exist, 5 of the 7-image ones have `m_PathID == 0` at index 1 (and one 76-image object at 18 and 25). Same
  `_images` array in memory at the throw: `len 7, e0 != 0, e1 == 0`. So it is not a missing resource or a wrong HLE
  return; the console would raise it too. Confidence: high (95%).
* 3 of 3 headless runs with a press script that really starts the game (`15:A:1;30:A:1;40:A:1;50:A:1;60:A:1`) end in
  this same throw (identical stack, identical object). With only `15:A:1` the game stays on the title menu (see the
  screenshot of x5: New Game still highlighted), which explains "3 of 4": it depends on A landing when the menu is live.
* The `ITimeZoneService cmd 202` burst (68 calls) is a real HLE gap (the stub returned no output) and is fixed
  (`cc97d9a`), but it is **not** the cause: after the fix the burst is gone (0 calls) and the abort is unchanged.
* Verdict: **"pode ir para o abort" = no, the abort cannot be bypassed by an HLE fix; the runtime needs C++ exception
  support** (option B below). Two blockers were already peeled off by this study (GetExceptionInfo, section 5).

## 2. What throws, and who

Captured with `NX_WRAP=__cxa_throw NX_THROW_DUMP=main+1f71058` (instrumentation, commit `da63f71`; the existing wrap
logged only after the call, which never returns for a throw):

```
throw: wrapper 584156dd30 exception 58f154ad20 class System.NullReferenceException message "" typeinfo 400686c9f8
throw: frame 3 lr main+1f71058   (SetImagesParameters, x19 = this 58f10d4140, x20 = index 1)
throw: frame 4 lr main+1f709e8   (HUDSetImagesParameters.Start +0x48)
throw: frame 5/6 lr main+558594/5584e4   (il2cpp invoke)    frame 7.. main+c1a674 ... ac3448 ... nnMain
throw:   array obj+30 len 7 e0 58f13df360 e1 0 e2 58f13cfa20          <- _images, element 1 is null
throw:   array obj+78 len 7 e0 428c000043fa0000 e1 0 e2 0              <- _imagesSize
throw:   array obj+80/88 len 7 ...                                     <- _imagesScale / _imagesPosition
```

Stack decoding (generated code `private/castlevania/gen/main`):

| frame | function | what it is |
|---|---|---|
| `__cxa_throw` caller `main+5867e8` | `main_005867B8` (code_110.cpp:6639) | `il2cpp_codegen_raise_exception`: `__cxa_allocate_exception(8)`, stores the Il2CppException*, `__cxa_throw(wrapper, typeinfo 0x686c9f8, 0)` |
| `main+5868d8`/`5868c4` | `main_005868C4`/`5868D8` | `raise_null_reference_exception` (builds the NRE, calls the raiser) |
| `main+5bb47c` | thunk `main_005BB470` | the `bl` every IL2CPP null check jumps to |
| `main+1f71058` | `HUDSetImagesParameters$$SetImagesParameters` (code_660.cpp:11199, label `L_1F71054`) | `ldr x0,[arr+0x20+idx*8]; cbz x0, L_1F71054` -> `_images[index]` is null |
| `main+1f709e8` | `HUDSetImagesParameters$$Start` +0x48 | Unity message |
| `main+558594`, `5584e4` | function at `0x558490` | engine invoke wrapper; has a landing pad |

`tools/il2cpp_addr.py` only maps addresses at or above the first IL2CPP method (0x1F70xxx here, so it works for these
frames; the "0x510f180" threshold in the brief is the end of the text segment, not the first method).

Is it caught above? Yes. The LSDA of the function at `main+0x558490` (len 0xB4) has a call site `0x5584D0 +0x14` with
landing pad `0x5584F4` and a non-zero action (a `catch`), covering the return address `0x5584E4` of frame 6. This is the
managed-exception trap of `il2cpp_runtime_invoke`.

## 3. Bug of ours or legitimate? (question 2)

Legitimate; evidence in order of weight:

1. Serialized data: bundles `0bcfbcdde4b52803fe471104ebc559f5` and `633439a9538b898ed2c41c7dcb4191b2` contain
   `HUDSetImagesParameters` with `_images[1].m_PathID == 0` (script `private/.../scratchpad/scanhud.py`, summary in 13
   hits: 7-image objects with null idx [1] x6, 76-image objects with null idx [18, 25] x2, others without nulls).
   A null PPtr in the file cannot come from our file or graphics HLE.
2. The object in memory matches the file (7 elements, element 1 null, the other arrays have 7 entries).
3. The same stack, same object and same index in 6 of 6 runs that reach the title -> New Game (x2, x6, y1..y3, z1/z2).
4. The timeline right before the throw has no failing call: no nvn* error, only `WriteTexels` and a stall dump;
   `fs:` misses are the usual probing (`.resG/.res/.resS` GetEntryType, `save:/BuildSave_0..3` not found, `il2cpp.usym`).
   No ipc stub differs between the aborting and the non-aborting logs except the `cmd 202` burst:

| ipc stub | g1 | g2 | g3 | f5 | g4 (no abort) |
|---|---|---|---|---|---|
| ITimeZoneService 202 | 68 | 68 | 68 | 68 | 0 |
| IApplicationFunctions 22 (SetTerminateResult) | 1 | 1 | 1 | 1 | 0 (consequence of the abort) |
| ISelfController 1, 2 (LockExit/UnlockExit) | 1 | 1 | 1 | 1 | 0 (g4 never exits) |
| all other stubs (ICommonStateGetter 66/900, IParentalControlService 1, ISelfController 11-16/91, IWindowController 10) | same | same | same | same | same |

g4 only differs because it never got to the load after New Game (it ran to a different point of the same session).
So no stub is a candidate other than 202, and 202 was removed with no effect.

Residual doubt: a null that exists in the data but that the real console would not hit, e.g. a different Awake/Start
order. The HUD `Start` is what Unity runs on activation, and the call arguments (`index 1`) come from the component's own
code, so I consider it deterministic game behavior: the original build logs this NRE once per instance.

## 4. Timeline of the last seconds (x2/x6/g1)

| step | what the log shows |
|---|---|
| A at the title, fps dip 58 -> ~20 for 2 windows | scene load; `Master.bank`, `Dialog_*.bank`, `resources.assets`, `sharedassets0.assets` reads; ~1900 `fs:` lines, mostly `aa/Switch/*.bundle` OpenFile |
| `ITimeZoneService cmd 202` x68 (old build) | managed `TimeZoneInfo/DateTime` building its tables; benign now |
| `WriteTexels` of 1024x2048, 128x128 x3, 512x256, 27x32, 32x4 | HUD atlases uploaded |
| `throw: NullReferenceException` | HUD `Start` on the main thread (frame chain ends in `nnMain`) |
| `QueryMemory` x ~30 | libunwind phase 1 asking GetExceptionInfo for each frame (new build) |
| `abort Result 0` (old) / `FATAL: call into the middle of a function sdk+62a894` (new) | unwinder cannot continue |

## 5. State of C++ exception support today (question 3)

* `grep` in recomp/ and runtime/: nothing implements unwinding. `recomp/ehframe.py` parses `.eh_frame_hdr/.eh_frame` only
  for function bounds (it already reads LSDA pointers and personality, `ehframe.py:15,16,132-140`, but nothing uses them).
  `runtime/src/main.cpp:48` documents that `__nnmusl_init_dso` registers TLS and unwind info per module.
* There is already a **precedent for resuming in the middle of a recompiled function**: setjmp/longjmp.
  `recomp/emit.py:264-290` wraps functions that call `setjmp` in `for(;;){ try { switch(jr_){case k: goto L_...} body } catch (LongJmp&) {...restore regs; continue} }`
  and `runtime/src/main.cpp:138` implements `longjmp` as a host `throw nx::LongJmp`. That is exactly the mechanism needed
  for landing pads.
* Why it aborted: `nn::ro::detail::GetExceptionInfo(info, pc)` (sdk `0x14c2c0`, code_027.cpp:9816) finds the module of `pc`
  by walking `svcQueryMemory` regions: it needs type 3/8 perm R/X for the segment, contiguous following regions (type 3,
  then 4 for data) and aborts at a hole. Our loader mapped `.text` with its **unaligned** size (`sdk text size 0x64e6c0`),
  leaving a 0x940-byte free hole before `.rodata` -> abort. Fixed by page-aligning the two `vm_set` (commit `86c6a6c`).
  After that the QueryMemory traces show sdk and main walking cleanly (`401064f000 type 3 perm 1`, `4010b3b000 type 4`).
* Next blocker (new fatal): `FATAL: call into the middle of a function: sdk+62a894 (lr sdk+62a970)` inside libunwind's
  register-restore loop (`DwarfInstructions::stepWithDwarf`, function around `sdk_0062A870`, code_132.cpp:7127).
  The code is `adr x9,#0x62a8e8; ldrsw x10,[x11,x8,lsl #2]; add x9,x9,x10; br x9` (code_132.cpp lines near 7160): a
  jump table with 32-bit relative entries in rodata (`0xA1C4A4`) whose target `0x62a894` (the `ldr x8,[x25,#8]; ldr d0,[x8,x22]`
  block after a `ret`) is not a label/entry: the recompiler did not resolve this `ldrsw`-relative table (it resolved the
  `ldrb` ones). So the SDK's own unwinder is mis-lifted for float registers.
* Sizes (python `scratchpad/eh.py`, reproduces with `python eh.py main.bin 59f5414`):

| module | eh_frame | hdr table | FDEs | functions with LSDA | call sites | distinct landing pads | call sites with catch/filter / cleanup only | LSDA call-site bytes |
|---|---|---|---|---|---|---|---|---|
| main | 0xB6A2B0 (11.9 MB) | 3.2 MB | 399,423 | **10,967** | 162,588 | **95,624** | 91,581 / 19,869 | 0.92 MB |
| sdk | 0xDA400 (0.9 MB) | 0.26 MB | 32,103 | 575 | 2,868 | 1,523 | 689 / 1,050 | 15 KB |
| subsdk0 | 0x4A05C | 0.08 MB | 10,106 | 0 | 0 | 0 | - | - |

So 2.7% of main's functions (and 0.4% of the call sites of the whole code) need an entry dispatcher; 1.8% of sdk.

## 6. Options (question 4)

**A. HLE/capability fix.** Not applicable: the exception is legitimate. The only HLE bug found (cmd 202) is fixed and
independent. Cost done: 1 h.

**B. Make the real libunwind work and add landing-pad re-entry (recommended).** Parts:
1. GetExceptionInfo: done (`86c6a6c`), the SDK code then reads MOD0 and the module's `.eh_frame_hdr` itself.
2. Fix the recompiler's jump-table recognition for the `adr + ldrsw [tbl, idx, lsl #2] + add + br` pattern (and check
   `sdk` for other unresolved `br` sites; the emitter reports "call into the middle" only at run time). Regenerate **sdk
   only** (40k functions, much smaller than main). 0.5-1 day, risk low: only affects functions with such a `br`.
3. Hook the unwinder's final jump (`__unw_resume`/`Registers_arm64::jumpto`, found by symbol; libunwind's `unw_resume`)
   with an HLE that copies the context registers (x0-x30, sp, d8-d15, pc = landing pad) into the CPU and
   `throw nx::GuestResume{pc, sp}`. 0.5 day. The host stack mirrors the guest call chain, so host unwinding reaches the
   right recompiled function exactly like longjmp.
4. Recompiler: for every FDE with an LSDA, collect call-site landing pads (code already in `eh.py` here; `ehframe.py`
   has the LSDA pointer) and emit them as labels + a `GuestResume` catch that matches `pc` in the function's pad set and
   `r.sp <= sp_entry` (a recursive inner frame has a lower entry sp), then restores nothing (all regs come from the
   context) and `goto`s the label via a `switch`. Same shape as `emit.py:264-290`. Landing pads that are not already
   labels become labels; 95,624 pads in main, 1.5k in sdk. 1-1.5 days.
5. Regenerate main (30-60 min) and sdk, rebuild (compile time grows slightly: 11k functions get try/catch; MSVC/clang-cl
   try blocks cost no instructions on the non-throwing path but make the stack frames bigger and inhibit some inlining; the
   functions are cold exception code except the Invoke/IL2CPP try blocks). Overall cost 3-4 days of work, risk medium.
   Wonder/Odyssey/Hades: all additive (new labels only for FDEs with LSDA; if a game has none nothing changes), but
   each regeneration of Wonder/Odyssey is optional until they need it; the loader alignment change applies to all and
   must be run once on Wonder (cheap smoke test).

**C. Reimplement unwinding in the runtime (HLE of `_Unwind_RaiseException`).** The host would parse `.eh_frame` itself (CFI
interpreter + LSDA + personality semantics: catch type matching with the C++ ABI, filters, `__cxa_*` state) and still needs
the recompiler change for re-entry (D flat functions cannot be resumed). It duplicates what the SDK's libunwind already
does correctly once lifted. Viability: possible but strictly more work than B (a second unwinder to debug).

**D. Special-case this one throw.** A hook cannot "return what the catch returns" because the catch is the landing pad
inside `0x558490`; without the landing-pad re-entry from B the only options are to stub `HUDSetImagesParameters.Start`
(the call from `il2cpp_runtime_invoke` is indirect, so `lm.table[0x1F709A0/4]` can be patched at run time without
regenerating): it avoids this abort but also skips every HUD scale/size setup (all 13 instances), probably worsening the UI
geometry defects, and any other legitimate managed exception (Addressables, `DateTime.Parse`, file probes) will abort
the same way. Useful only as a 1-hour stopgap to reach the 3D, not as a fix.

**E. Pre-load fix of the data.** Not possible: the null is in the asset, and Unity reads it from the bundles.

## 7. Recommendation and first decisive tests

Order (all on the `feat/castlevania` worktree):
1. (<= 1 h, no run) in `recomp/`: grep the emitted sdk for `br` sites whose table is not resolved; teach the jump-table
   analysis the `ldrsw` relative form (the `adr`+`ldrsw`+`add`+`br` pattern, entries are `int32` offsets from the `adr` base,
   count bounded by the preceding `cmp w8,#5; b.hi`). Regenerate sdk, rebuild.
2. (1 run, 90 s, `NX_INPUT_SCRIPT="15:A:1;30:A:1;40:A:1;50:A:1;60:A:1" NX_WRAP=__cxa_throw`) **decisive test**: the log must
   go past phase 1 and fail (or not) at the personality call / `unw_resume` jump to `0x5584F4`. The expected failure is
   "call into the middle of a function main+5584f4", which proves the plan and says what remains: step 3 + 4.
3. Implement the `jumpto` HLE + `GuestResume` and the emit change (day 2-3), regenerate main once (30-60 min), run.
4. If the 3D never appears, the next blocker is the next legitimate exception, which the generic mechanism now handles.

Stopgap if the user wants to see the 3D before B is done: patch the table entry of `HUDSetImagesParameters.Start` (D).

## 8. What changed (all debug/HLE .cpp, no main rebuild)

* `cc97d9a` time: ToPosixTimeWithMyRule (cmd 202) shares the 201 handler (`runtime/src/svc_time.cpp`). Result: 0 calls of
  cmd 202 (68 before), abort unchanged.
* `86c6a6c` loader: `.text`/`.rodata` mapped page-aligned (`runtime/src/loader.cpp:302-304`). Result: GetExceptionInfo
  no longer aborts; the abort moves to the recompiler gap above.
* `da63f71` `NX_WRAP=__cxa_throw` logs the exception class/message and frame chain; `NX_THROW_DUMP=<module+off>` dumps the
  `this` of the frame with that return address (valid for the `SetImagesParameters` layout); `NX_TRACE_QM=1` logs
  every svcQueryMemory.
* nvn_health on y1: no NVN failure (draws 152295 recorded / 166053 replayed, 0 without pipeline, 57.2 fps, crash none).
* Incident: running the Windows-store ninja (1.13) in the build directory deleted `private/castlevania/build/.ninja_log`
  (log version mismatch with the VS ninja 1.12 the project uses). To avoid a 30-60 min rebuild the log was rebuilt:
  1,999 compile-edge entries with the same murmur command hash (verified against a real entry), then ninja relinked the
  libs only. **Build with the VS ninja** (`CMAKE_MAKE_PROGRAM` in CMakeCache) or `tools\run_castlevania.ps1`, not the
  WinGet ninja first on PATH.

## 9. Open questions

* Which Unity object owns the 5 HUD instances with the null (not needed for the fix, useful to confirm in a console
  capture that the NRE is logged there too).
* `personality` call and `_Unwind_Resume` paths are not yet exercised by the lifted code: other unresolved `br` sites in sdk
  may appear after step 1.
* The 76-image HUD objects (nulls at 18 and 25) will throw too when they are instantiated (later scenes).
* Time to first 3D after B depends on the next exceptions; they should all go through the same landing pad mechanism.

## Addendum: result of option D+ (2026-10-06)

The wrapped `il2cpp_runtime_invoke` + HLE `__cxa_throw` (CASTLEVANIA.md "Exceptions") removes this abort: 4 of 4 runs log
`managed exception #1/#2 ... System.NullReferenceException` (the HUD `Start` of two instances) and continue. The next stop, about 1 s
later in every run, is not an exception: `nn::movie::Decoder` (Unity VideoPlayer, ACodec/OMX threads in subsdk0) calls `NvRmChannelOpen`
and `nv::IsCapableNoVsyncForDebug` aborts (nvdrv is not emulated). Option B (landing-pad re-entry) is not needed for this path.
