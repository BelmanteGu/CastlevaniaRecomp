# Castlevania: the demo's "error, ignore and continue" mechanisms (study, 2026-10-15)

Scope: static analysis (no run after the rule; the evidence from runs is the one run of 05:50 made before it,
`private/agent-game/nx.log`, input script `15:A:1;30:A:1;40:A:1;50:A:1;60:A:1`). Tools: a global-metadata.dat v31 parser
and an Il2CppCodeGenModule reader (method -> address, 105,770 methods mapped), an LSDA reader (recomp/ehframe.py), capstone.

## 1. Summary

* The user's description ("the game calls things that do not exist in the demo, the call errors, and the game itself
  ignores it and goes on") matches **managed exceptions that the game catches**. There are two levels:
  1. `il2cpp_runtime_invoke` (main+0x558490, catch at main+0x5584f4): Unity catches any exception that leaves a
     `Start`/`Update`/coroutine step, logs it and goes on. That is fix #16 of the original port (the "D+" capture,
     rebuilt in `97b9ecd`), which is what made the original port render past the title on Windows. It works in this
     rebuild: the 05:50 run caught both `NullReferenceException`s of `HUDSetImagesParameters.Start` and went on to the
     menu and the loading screen.
  2. **C# try/catch/finally inside the game**: IL2CPP compiles each to a C++ landing pad. **4,070 managed methods**
     have one (out of 10,966 functions with an LSDA in main; 95,623 landing pads). The D+ capture jumps straight to the
     invoke and skips every one of them, together with every `finally` (locks stay held) and the `SetException` of every
     `async` state machine (the awaiting task never completes: a wait forever).
* Measured so far: **no exception of kind 2 has happened yet** up to the Prologue clip. The run logged exactly 2
  managed throws, both NRE in `HUDSetImagesParameters.Start -> SetImagesParameters`, and neither function has a landing
  pad (no managed catch between the throw and the invoke): D+ did exactly what the console does there. What stopped
  that run was the movie Extractor (fixed in `9e1815a`), not an error loop.
* The places where the demo's missing content will throw and be caught are after the title (section 3). For them the
  proper fix is now implemented on the recompiler/runtime side and needs only a regeneration (section 4).
* Missing files: the Addressables catalog references **no missing bundle** (1,886 bundle ids, 1,886 files in
  `aa/Switch`, 0 missing, 0 extra). Missing *keys* are handled by the game's loader without exceptions
  (`RedWine.ResourceManagement.PreloadResult { None, Success, InvalidKey, LoadFailed }`, `ResourceManager.LoadAssetOr`,
  `PreloadAssets._optionalAssetsToLoad`); Addressables reports them through the operation status and its log.
* We could not see any of the game's own error text: **Unity's log never reached our log** (no `lm:` line, no
  `[guest]` line in any run). Unity prints through the SDK C library to stdout/stderr, which ended nowhere.
  `games/castlevania/guest_stdout.cpp` now logs it as `guest:` lines (section 5). This is the first thing to read in the
  next run: InvalidKeyException / "event not found" / LogException lines will name exactly what the demo lacks.

## 2. Evidence

| Item | Value | Where |
|---|---|---|
| metadata | v31, 116,781 methods, 20,097 types, 102 images | `Data/Managed/Metadata/global-metadata.dat` |
| CodeGenModule of Assembly-CSharp | main+0x68cb0c8: 30,599 method pointers at main+0x6c96eb0 | main.bin (pointers are RVAs) |
| D+ log of the run | `managed exception #1/#2 caught in il2cpp_runtime_invoke: System.NullReferenceException`, no other throw | nx.log 3009, 3472 |
| HUD throw path | `SetImagesParameters` main+0x1f70c50, `Start` main+0x1f709a0: no LSDA | ehframe |
| catalog | 30,254 internal ids, 1,886 bundles, all present | `aa/catalog.json` |
| SDK error applet | `nn::err::ShowError(Result)` is imported once (MotherBase `nn.err.Error.Show`); our HLE logs and returns (`hle_net.cpp:22`), it never blocks; no `nn::la`/applet import in main | table.cpp |
| UserReporting | `MotherBase.UserReporting` (bug-report form, `UserReportingMonitor`) exists but is a dev tool; nothing points to it on the boot path | metadata |
| StreamingAssets extras | `Logs/CustomLogs.log` ("[InputRecorder] ... 0 error, 0 exception"), `Tests/*.tscript` (the studio's smoke tests: "Skip initial screen / Press Button Resume / Wait End Of Loading / Close cutscene") | romfs |

## 3. Catch sites on the boot-to-gameplay path (managed methods with a landing pad)

From the method map (`scratchpad/catches.py`; "catch" = an LSDA action, which IL2CPP uses for C# `catch` and
`finally` alike):

| Address | Method | Guards |
|---|---|---|
| main+0x1f18d50 | `TransitionFromStartToMainMenu::Transition` | `BonusContentManager.SetHasPassedIntroGame` (bonus content: DLC, `aoc:u`) |
| main+0x1f0e2a0 | `MainMenu::StartMenuMusic` | `RuntimeManager.GetBus(..).stopAllEvents`, `CreateInstance(..).start`: FMOD throws `BusNotFoundException` / `EventNotFoundException` when a demo bank lacks it |
| main+0x2242c90 | `FMODUnity.RuntimeManager::LoadBanks` | bank files |
| main+0x2247270, 0x2248160 ... | `RuntimeManager::CreateInstance`, `GetEventDescription`, `PlayOneShot*` | events missing from the demo banks |
| main+0x40b08b0 | `MotherBase.ApplicationFlowManager.PreloadAssets::Awake` | boot preload |
| main+0x40bbab0 | `ApplicationStateLogic::Load` | application state (scene) load |
| main+0x1f9a340, 0x1f98040 | `<LoadSceneAsync>d__12`, `RedWine.ResourceManagement.<LoadAsync>d__1` (async MoveNext) | the async builder's catch -> `SetException` |
| main+0x1f82720 | `RoomManager.<LoadRoom>d__9::MoveNext` (54 pads) | room streaming |
| main+0x1c77190 | `CutsceneLauncher::PlayCutscene` | cutscenes (the boat) |
| main+0x40e47f0, 0x1dce480 | `EEPlayerPrefs::LoadFromDisk`, `SaveLogic::LoadState` | save data |

With D+, a throw under any of these unwinds the whole Unity callback instead: e.g. a missing FMOD event in
`StartMenuMusic` would leave the rest of `MainMenu.OnEnable` undone; a throw inside an async load leaves the awaiting
state machine waiting forever (the "loop" the user remembers, if it happens).

## 4. The fix: re-enterable landing pads, the SDK's own unwinder (option B of abort-0610.md)

Implemented, waiting for a regeneration of sdk and main:

1. **Recompiler** (`recomp/ehframe.py` `landing_pads`, `recomp/emit.py`, `recomp/__main__.py --landing-pads`): every
   function whose range holds LSDA landing pads gets them as labels and is wrapped like the setjmp functions:
   `for (;;) { try { switch (jr_) {case k: goto pad_k;} body } catch (const nx::GuestResume& r_) { ... } }`. It takes
   the resume when `r_.pc` is one of its pads and `r_.sp < sp0_` (sp at entry: the resume sp of this frame is below it;
   a recursive inner call of the same function entered with sp equal to it, so it lets the resume pass), loads x0-x29,
   sp, d0-d31 from the context and jumps. Counted: sdk 575 functions / 1,523 pads, main 10,966 / 95,623. Checked: the
   sample functions (main+0x558490 with its hook-wrap, StartMenuMusic, Transition, LoadRoom) and sdk files compile.
   `funcs.h` includes `nx/eh.h` and `table.cpp` registers the module (`nx::EhModule`) only with the flag, so other
   games' generated code does not change.
2. **Recompiler analysis fix** (`recomp/analysis.py` `_looks_like_code_pointer`): the 32-bit jump table form
   `adr xA, T / ldrsw xB, [tbl, idx, lsl #2] / add xA, xA, xB / br xA` had its anchor taken for a function entry. That
   split libunwind's `stepWithDwarf` at sdk+0x62a8e8 and dropped the cases before the anchor (sdk+0x62a894, +0x62a89c:
   "register saved at CFA+N", i.e. every frame that saves d8-d15) -> the "FATAL: call into the middle of a function
   sdk+62a894" of abort-0610.md section 5. Now sdk has 40,079 functions (33 false ones gone, the switch has all 5
   targets); main 401,081 (21 false ones gone, in 4 functions with the same table form: main+0xa274dc, 0xae75d0,
   0xae7850, 0xf435f8, 0x15d7804, which were latent bugs of their own).
3. **Runtime** (`runtime/include/nx/eh.h`, new header; `games/castlevania/managed_exceptions.cpp`): with main
   registered, `castlevania_eh_install` patches the function-table entry of `UnwindCursor::jumpto` (sdk+0x62a4bc,
   checked by its two instructions; reached by `blr` from `unw_resume`) with `eh_jumpto`, which reads the libunwind
   context (x0-x29 at +0, sp +0xf8, pc +0x100, d0-d31 +0x110) and throws `nx::GuestResume`; the `__cxa_throw` HLE then
   always runs the SDK's `__cxa_throw` (libunwind phase 1/2 with the real personality, cleanups and catches). Log lines
   `throw #n: <class> "<message>" from ...` and `unwind #n: resume at main+... sp ...`. `NX_NO_GUEST_UNWIND=1` keeps D+.
   Until main is regenerated the runtime logs `exceptions: invoke capture (main has no landing pads)` and behaves as
   before.

To apply (lead): `tools/castlevania_setup.sh gen build` (the gen step now passes `--landing-pads` to both modules;
sdk ~35 s, main ~10 min and ~5 GB; then the build: every main file changes, ~1.5 h cold).

Risks and what to check in the first run:
* `nn::ro::GetExceptionInfo` must find the modules through `svcQueryMemory` (abort-0610.md section 5; text/rodata are
  page-sized here: sdk text 0x64f000, main 0x5110000). A failure shows as an abort right after a `throw #1` line.
* Throws on threads without a matching catch now end in `std::terminate` (as on the console) instead of being
  swallowed; D+ swallowed them only on threads with an invoke frame.
* Host cost: try blocks in 11.5k functions; zero-cost on the non-throwing path, bigger frames in those functions.

## 5. The game's log (`games/castlevania/guest_stdout.cpp`)

musl's `FILE` keeps its flush function at +0x48 and it is called with `blr`; stdout's is sdk+0x558b20
(`__stdout_write`), stderr's sdk+0x5587d0 (`__stdio_write`, shared with files), read from the FILE objects
(sdk+0xb8f150 fd 1, sdk+0xb8efa0 fd 2) at start. Their function-table entries are wrapped: pending bytes
(`wbase..wpos`) plus the new buffer are logged per line as `guest:` / `guest stderr:` for fd 1 and 2 only, then the
original runs. `NX_GUEST_STDOUT=0` off, `NX_GUEST_STDOUT_LINES` (20000) cap. Not run yet: whether Unity's release
player prints at all is the open question; the install line says which functions were wrapped.

## 6. Open questions

* Which exceptions the demo throws after the Prologue (needs a run with the new log and, after regeneration,
  `throw #n` lines).
* Generic methods (`LoadAssetOr<T>`, `LoadByKey<T>`) are not in the per-image method pointer tables (generic sharing),
  so the map above misses them; their catch sites are covered by the generic mechanism anyway.
* `MainMenu` showed "Continuar" first with the played save (the A at 30 s chose Continue, not New Game).
