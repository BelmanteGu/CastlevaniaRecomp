# Castlevania: Belmont's Curse Demo (Switch recomp): roadmap

Living plan, written 2026-10-06. Goal: the demo playable on PC from the Switch build, then Android. Work order:
stability, then fidelity, then performance. Each phase has an exit criterion; a phase ends when it is met or when its
time box runs out (then the leftovers are listed, not chased).

## Where we are
Boots, title, menu, loading, and the Prologue cutscene run in the engine (docs/media/castlevania/after-video-stub.png), 49-58 fps in a
window. Keyboard input works, sound works (video has none). Not yet: a stable session (memory), gameplay beyond the cutscene,
visual fidelity.

## Phase 1: stability (memory <= 4 GB peak, no crashes over a 10 min session)
- Exit: the scripted run (`NX_INPUT_SCRIPT="15:A:1;30:A:1;40:A:1;50:A:1;60:A:1"`) plus 5 more minutes of the cutscene stays under 4 GB
  (guard at 5 GB never trips), `nvn_health.py` clean, no FATAL.
- Plan: M1 measure where memory grows (guest heap vs runtime vs GPU); M2 make the Boehm GC work (static roots via the module
  list nn::ro; threads' stacks) so the managed heap is collected; M3 only if still over: decoded textures, upload ring.
- Fallback if the GC cannot be made correct in a day: periodic forced collections with a conservative root set, or a higher
  limit (<= 6 GB) as a documented compromise.
- Time box: 1 day.

## Phase 2: visual fidelity (the game looks like the PC reference)
Method (proved on this port): a table "what is right vs wrong" (system that makes the geometry, asset source, moment, static or
animated), the frame snapshot (numpad `*` / `NX_SNAPSHOT_AT`) for the exact draw, then one decisive test per hypothesis. No
blind experiments; every hypothesis names the test that kills it.

| Defect | Evidence so far | Status | Next decisive test |
|---|---|---|---|
| Water black stripes (cutscene) | Eden oracle; dropped staging copies and wrong depth mode | fixed in opening capture, water-0610.md | broader boat/gameplay and UI acceptance remain; twelve-run investigation limit reached |
| Evil Empire logo squashed and dark | quad 1478x252 vs 1010 expected (4.0x), sprite data correct, difftest clean | open, cause unknown (35%) | capture the writer of the source UIVertex array (Image.GenerateSimpleSprite: GetOuterUV/GetPadding); Unicorn microtest of the function |
| Loading screen glyphs/white box | draws 3/4 (TMP SDF), same family as the logo | open | same writer trace; settings screen shares it |
| Settings screen | same defect class | open | after the two above |
| Bats (transition particles) | VFX Graph, fast/odd | open | dispatch count per frame, deltaTime constant |
| ~800 snapshot suspects in cutscene frames | snap_52..56 | triage | group by type, drop false positives against snap_50 (title control) |

- Exit: every row is fixed or explained with a reason and a cost to fix; the cutscene and menu match the PC reference in a
  side-by-side contact sheet; "suspects" reduced to the real ones.
- Rule: if one defect costs more than ~half a day without a proven cause, park it with its evidence and move to the next.
- Time box: 2 days.

## Phase 3: gameplay
- Advance the dialogue (A), reach the first playable level; handle the next blockers in order (exceptions outside
  il2cpp_runtime_invoke -> option B; other videos via SequenceStepVideo; save/load).
- Exit: first level playable for 5 minutes without crash.

## Phase 4: performance (only after phase 2)
- Measure first: frame time by thread, replay cost, pipeline creation hitches, upload volume. Targets: 60 fps in the level at
  1080p docked on the RTX 3050; then Android S23 (needs its own plan: GPU memory, ASTC native, 4 GB RAM budget).

## Cross-cutting
- Documentation per fix: symptom, cause, fix, switch (DEBUG-2.md); the general playbook docs/UNITY-SWITCH-PLAYBOOK.md is updated
  at the end of every phase.
- Regression of Wonder, Odyssey and Hades is still PENDING: every change so far is game-id scoped or additive; run a short smoke
  test of each before merging feat/castlevania.
- Known risks: finally/lock skipped by the exception capture (D+); exceptions caught inside managed code still abort (then B,
  3-4 days); the machine has 16 GB and a tight disk.
- Rule of work: one agent at a time, Sonnet medium, causal studies before fixes, reports kept short.
