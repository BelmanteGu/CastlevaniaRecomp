# Castlevania: memory growth in the opening cutscene (2026-10-06)

Goal of the user: at most 4 GB (the PC has 16 GB). Before: private bytes 2.4 GB at the title, 8-9.7 GB after 150 s of the cutscene
(the guard `NX_MEM_LIMIT_GB`, default 8, killed the run with exit 3). After: flat 3.0-3.3 GB for 5 minutes.

## Method

1. External sampler `tools/memrun.ps1` (working set, private bytes every N s, runs the exe headless with the input script) and a
   `VirtualQueryEx` walk of the process (committed bytes by guest range / host private / image / mapped).
2. In-process counters (all off or cheap, in the runtime):
   * `memory: ... commit: heap/alias/stack/kernel/modules` (memory.cpp: net bytes asked from `commit()` by guest region, 30 s line).
   * `heaps N total X MB` (memguard_win.cpp: `HeapSummary` of the Win32 heaps; says which heap holds the host memory).
   * `NX_VK_MEMTRACE=1` (nvn_vk.cpp): live `vkAllocateMemory` bytes by memory type and live counts of the Vulkan objects.
   * `NX_HEAP_TRACE=1` (memguard_win.cpp): global `operator new/delete` record the call stack of every live block >= 256 B; the 30 s
     line is followed by the default heap walked by size class and the top call sites by live bytes. Frames are `module+RVA`; resolve
     them with a linker map (`link ... /MAP:x.map` into a scratch exe name, same layout; lld's map lists `?name  <VA>`; bisect on RVA).
     No PDB is produced by the build, the map is the cheapest symbolizer.

## Table: category -> MB (headless, `NX_MEM_LIMIT_GB=12`, input script A at 15/30/40/50/60 s)

| Category | ~30 s (title/loading) | 60 s (cutscene) | ~150 s | Grows? |
|---|---|---|---|---|
| Process private bytes (what the guard counts) | 2,400 | 3,800 | 8,500-9,700 | yes, ~40 MB/s from 40 s |
| Guest memory (modules 133 + stack 30 + kernel 16 + alias/Unity heap) | 1,200-1,300 | 1,570 | 1,570 | no (the Unity heap is flat: 1,015 -> 1,408 -> 1,410) |
| Vulkan device memory (live `vkAllocateMemory`) | ~420 | ~420 | ~420 | no (images 149-204 MB, staging peak 97 MB, ring 256 MB reserved) |
| Vulkan objects (image views, samplers, pipelines, shaders) | tiny (47 pipelines, 48 shader modules at 50 s, 118 at 100 s) | | | no |
| Image of the exe + libs | 670 | 670 | 670 | no |
| Host default heap (`operator new`) | 450-560 | 930-980 | 2,300 at 90 s, ~5,000+ at 150 s | YES: this is the whole growth |

The 1,000 MB of 'driver' guesses (Vulkan, upload copies 2.8 GB 'copied' in 150 s, ASTC/BC decode) are not it: the upload ring and the
decoded textures are accounted for and flat. `uploads copied` is traffic, not retention.

## Cause

`NX_HEAP_TRACE`: all the large sites (~1.9 GB of 2.3 GB walked at 90 s) were blocks of `nx::nvn::record(...)` (`cb->recording->cmds.push_back` and `blobs.emplace_back`),
called from `BindUniformBuffer`, `BindVertexBuffers`, `DrawElementsBaseVertex`, `BindVertexAttribState`, `BindVertexStreamState`.
That is the NVN command-list recorder: every `EndRecording` makes a `CmdList` (~130 commands, ~25 KB with the blobs) and keeps it in
`g_handles` until (a) a newer list is recorded over the same command-memory bytes (overlap rule), or (b) the safety net (`kKeepHandles`
= 262,144 live lists) drops the oldest used ones. `nvn: handles: N live ... 0 dropped by overlap ... 0 by the safety net` showed it:
86,000 live after 100 s, never one dropped.

Why (a) never fires for Unity: since `d075c3b`/black-render-0610 the Castlevania path uses the virtual usage estimate
(`virtual_estimate()`), under which a list past the memory really added has no region (so it cannot erase live ones; it was needed
because Unity registers `SetMemoryCallback`, which we never call, and every list got the same region). Result: Unity re-records ~100-300
lists per frame, submits each ONCE (0 `CallCommands`, all dropped lists had been `called before`), and nothing ever drops them:
290,000 lists in 130 s = 7 GB. (b) would have dropped them at 262k lists, i.e. after the 8 GB limit.

The Boehm GC (off by default, see below) was NOT the cause: the guest heap is flat.

## Fix

`nvn_cmd.cpp keep_handles()`: for the `castlevania` game id the safety net limit is 8,192 live lists (a frame has ~100-300; the
oldest already-submitted ones go). Override with `NX_KEEP_HANDLES=<n>`. Other games: unchanged (262,144).

Validation (limit `NX_MEM_LIMIT_GB=5`; `tools/nvn_health.py`):

| Run | Time | Peak private | fps (last / min / max) | Result |
|---|---|---|---|---|
| headless | 300 s | 3.14 GB (flat 3.04 from 60 s) | 45.7 / 19.8 / 59.2 | 0 of 738,304 submitted handles unknown, no crash, no hang |
| window + screenshots | 200 s | 3.30 GB | n/a | cutscene dialogue renders (`Rose...`/Trevor), same as before |
| headless (a second game instance ran in parallel for part of it) | 300 s | 3.13 GB | 29.1 / 13.5 / 58.9 | 0 of 487,424 submitted handles unknown, no crash |

The fps is the cutscene's cost (it was the same, 40-59, before the fix). Dropping a list that the game would call again prints
`handle ... is unknown` (explain_handle); none appeared. If a later scene submits an old list, raise the limit.

## The Boehm GC (M2): what is known

* `GC_DONT_GC=1` is set by `game::after_init` (switch `NX_GC=1` leaves the collector on). The libgc strings in main (`GC_DONT_GC`,
  `GC_MAXIMUM_HEAP_SIZE`, `GC_FREE_SPACE_DIVISOR`, `GC_FULL_FREQUENCY`, `GC_INITIAL_HEAP_SIZE`, `GC_PRINT_STATS`, `GC_ENABLE_INCREMENTAL`,
  `GC_ALL_INTERIOR_POINTERS` at main+0x5152ad6..0x5298e3d) show it is a stock Boehm: those environment variables are honoured through
  `set_guest_env`, so a cap or a more frequent full collection can be set without touching code.
* With the GC off the guest commit grows ~1.0 -> 1.4 GB in the first minute of the cutscene and stays there (alias 1,410 MB at 150 s).
  `NX_GC=1` (120 s, headless, no crash, health OK): the alias commit sits at 1,088 MB instead of 1,374 MB (the collector frees ~290 MB)
  and the process peak 2.82 GB instead of 3.1 GB. Whether live objects are freed (the old observation: `String.Empty`) was NOT re-verified
  and the roots hypotheses (static data segments, thread stacks, `GC_add_roots`) were not worked on: it is no longer needed for the
  4 GB target, so the GC stays off. Open for longer play (menus, levels): watch `alias ... MB` in the `memory:` line; if it climbs,
  try `GC_MAXIMUM_HEAP_SIZE` first, then NX_GC=1 with a screenshot comparison.

## Other memory levers (M3), not needed now

* ASTC is decoded to RGBA8 on the CPU (NVIDIA has no ASTC): 4-8x the size in GPU images and staging; ASTC -> BC7 at upload would
  cut it ~4x. Today the images are 150-200 MB, so there is no need.
* The upload ring is 256 MB, staging peak 97 MB, the 733 MB Prologue bundle does not show up as resident memory (no 733 MB block in the heap walk or the VirtualQuery walk).
* The 8 GB default guard stays; for the 4 GB goal run with `NX_MEM_LIMIT_GB=4.5` (the guest + driver baseline is ~3 GB).


