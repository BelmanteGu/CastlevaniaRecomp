# Bugs: symptom, cause, fix, how it was diagnosed

| # | Symptom | Cause | Fix | How to diagnose |
|---|---|---|---|---|
| 1 | Black screen, no textures or shaders | command lists not replayed / programs not bound | cmd-list replay, program binds, shaders (06/10) | `nvn_health.py` draws recorded vs replayed, "no program" count |
| 2 | Freeze after the title | lost wake-up in `svcWaitProcessWideKey` (word order) | store the "has waiters" word before unlocking the mutex | thread dump, the waiting call site |
| 3 | Abort in managed code | legit `NullReferenceException` caught by the console's `il2cpp_runtime_invoke`; SDK libunwind cannot unwind lifted code | HLE `__cxa_throw` + wrapper (`--hook-wrap 0x558490`), page-aligned `.text`/`.rodata` | abort log, `nn::ro::GetExceptionInfo` |
| 4 | Image too dark | sRGB window textures blitted to a UNORM swapchain | sRGB swapchain for this game | luma against the PC reference |
| 5 | Abort in `nn::movie::Decoder` | nvdrv not emulated | video stub (no tracks, raise callbacks) | trace of the `NvRmChannelOpen` chain |
| 6 | Memory 2.4 -> 9 GB | NVN command lists never dropped (host heap) | keep 8192 lists for this game | per-category memory line, `NX_HEAP_TRACE=1` |
| 7 | Black water bands / dark boat | ignored buffer-to-texture uploads; depth mode 0..1 forced to -1..1 | staged RGBA8 copies + device depth mode | same-build Eden oracle, exact RGB of the LUTs |
| 8 | All 2D wrong, 3D right | `CopyBufferToBuffer` was a logging stub | read the source when recorded, replay as an ordered write | list the `nvn: first call of` stubs; hash the vertex buffer across frames |
| 9 | Settings lists empty (icons without text) | 2 fragment shaders with no `.spv`: a stage with no SPIR-V is dropped | translate the dumped blocks with the harness | `NX_DUMP_SHADER_MISSES=1`; snapshot lines `FS: none` |
| 10 | Android: grey, then title missing | empty save (first-run path) and texture structs rejected below the module base | copy a save; `min(kAliasBase, kModuleBase)` as the lower bound | reproduce on the PC with an empty save; snapshot "colour target has no image" |
| 11 | Widescreen ignored | Unity-Switch uses a fixed size table (not the system) | hook the table, resize window/backbuffer textures | trace of which `nn::oe` calls happen; `main+0xD37234` |

## Rules of thumb found on the way

- A proc that is only logged is a silent no-op: check which NVN procs fall into the stub.
- A defect that hits only what changes every frame points at a lost copy or upload, not at shaders or layout.
- The health report must count `no .spv` lines; "0 missing shaders" was misleading twice.
- Plain `ninja` from WinGet deleted `.ninja_log` once; always the Visual Studio one.
- On a new device, first run with the data of a played profile: an empty save takes a different path.
