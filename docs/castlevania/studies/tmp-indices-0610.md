# Castlevania TMP index investigation - 2026-10-06

Status: root cause not yet proven. Diagnostic tooling only; no visual fix claimed.
Branch: codex/tmp-indices. Game runs completed: seven (including the manual capture session).

## Proven observations

- Original snapshot decoder scans all 48 indices, not just the 12 printed values:
  runtime/src/nvn/nvn_snapshot.inl:265-270 before this branch's instrumentation.
- Independent struct.unpack("<48H", raw) on tmp_indices_manual/snap_03/draw_0006_index_guest.bin:
  exactly 96 bytes; all eight groups equal (0,1,2,2,3,0).
  The index_upload.bin file is byte-identical. The diagnostic excludes GPU-written ranges.
- The same result exists in automated tmp_indices_baseline/snap_06 through snap_09,
  and manual tmp_indices_manual/snap_03 and snap_04. Loading uses one instance, divisor zero.
- Loading binds a 12160-byte vertex stream at stride 76: capacity 160 vertices.
  The eight consecutive quads in baseline snap_06, base vertex 20, have distinct dimensions.
  Thus a single instanced quad or a four-vertex bound buffer cannot explain the draw.
- tmp_indices_record.log records repeated-origin 8/8 before the NVN command is recorded:
  serial 1030, GPU 0x10249403c, base vertex 20, FNV1a64 98c607bdfd100865.
  Its captured replay compares equal with the latest address/base observation (serial 1150).
  This key is not command-list identity; earlier engine-side overwrites remain untested.
- python tools/tmp_indices_microtest.py: the existing generated constructor triangle writer
  main+0x04d51a48..0x04d51aec (exclusive), 41 instructions, eight synthetic quad entry states,
  zero memory mismatches against Unicorn, expected maximum index 31.
  This tests the writer only, not the full constructor, caller state or native mesh upload.
- New Eden reference: f2944/dump.json eid 129 has incremental indices and in_attr3.w = 0.75.
  Manual snap_03 draw 6 has in_attr3.w = 0.0 in the complete vertex buffer.
- Settings color false alarm: manual snap_01/snap.txt:5344 binds attrib[2] as format 0x25,
  offset 40. nvn_format.cpp:37 maps 0x25 to R8G8B8A8_UNORM. Raw bytes 4d3e13ff decode to
  (77,62,19,255)/255, matching Eden f2516 eid 1060 in_attr2. Interpreting those bits as a
  float yields -1.9572e38, but the vertex attribute is a color, not PackUV.

## Hypothesis decisions

- H0 (snapshot-only artifact): killed as the sole explanation; guest and actual CPU upload agree.
- H4 (one instanced quad / only four vertices bound): killed by instance/divisor and bound capacity.
- H3 (overwrite introduced between NVN recording and replay): repeated indices already exist at
  the NVN API boundary. Engine-side reuse before that point is still open.
- H1 (isolated constructor triangle writer miscompiled): killed for the tested block and states;
  other constructors, resize paths and real entry state are still open.
- Settings PackUV corruption inferred from 0xff133e4d: killed by the declared attribute format.
- R8 alpha swizzle cannot cause CPU index, position or UV corruption. A separate alpha defect
  has not been isolated; it must not be ranked as the cause of these geometry differences.

## Tooling and validation

NX_SNAPSHOT_BUFFERS=1 is Castlevania-only and off by default. It writes complete bounded CPU
vertex/index buffers, compares index uploads and counts repeated/incremental quads.
The NVN API-time observation retains at most 1024 address/base keys and labels its identity limit.
Baseline, record and managed-probe runs: no crash/hang, but texture/speed warnings remain.
Manual session: health reports five hangs and 261 draws without vertex shader; not a clean run.
No fix has been claimed. Private captures and generated code must never be staged.

## Managed probe coverage limit

- tmp_indices_managed.log: eight table hooks installed, zero intercepted mesh/array calls.
  This is not evidence that the managed arrays are correct or wrong. Generated direct calls
  bypass the mutable dispatch table. The table-only probe was removed without changing game values.
- The next probe observes dynamic native icalls in loader.cpp, selected by verified Mesh wrapper
  caller ranges. It is Castlevania-only and gated by NX_TMP_INDEX_PROBE.

## Final native evidence and stop condition

- tmp_indices_native.log observes main+0x12bd7e0 from Mesh.set_triangles, caller main+0x4e0c53c.
  Its 256-entry budget ends before active Loading. Filtering small meshes still exhausts it
  during startup. Neither console run establishes the defective Loading mesh input.
- Private tmp_mesh_probe_07/evidence.tsv recorded 16384 bounded samples before its explicit limit.
  At frame 812, mesh 0x58f71be5c0 has 48 source indices, eight incremental quads, maximum 31
  (01140_indices.bin), first glyph 27.21797 x 28.27734 (01145_channel.bin), UV1 scale 0.75
  (01147_channel.bin), and a CanvasRenderer.SetMesh observation with the same mesh identity.
- At frame 1494, mesh 0x58f1601e00 has the same dimensions, scale and index pattern
  (11084_indices.bin, 11089_channel.bin, 11091_channel.bin). These match Eden's glyph size.
  They are candidate Loading meshes, not an established identity match to the defective draw.
- tmp_indices_mesh_inputs/snap_00, present 862, has 137 draws. Draw 113 has 48 incremental
  indices, maximum 31, first glyph 27.2180 x 28.2773, scale 0.75; guest/upload/latest record agree.
  Draw 112 is degenerate. This differs from the active defective Loading capture.
  Do not describe it as a visual fix or proof that every native mesh copy is correct.
- Source meshes can be correct, and at least one corresponding-sized GPU-bound mesh is correct.
  The transition to the defective active draw, object identity, native batching and engine-side
  reuse remain open. No specific faulty instruction or routine has been proven.
- Run seven: tmp_indices_mesh_inputs.log:1160 and :2617 report no frame for five seconds after
  frames 861 and 1993. Health: two hangs, no crash, zero missing shaders or unknown handles.
  Earlier native console runs had no hangs. Attribution to file I/O is unproven; conservatively
  treat this as the user's regression stop condition and perform no further game executions.
- Reverted collector commits 02ee3e7, b9813f8, a154236 and 2808825 with git revert
  (ac979a4, d066f3e, 4e60845, 7142447). Private evidence retained. Snapshot buffers,
  isolated Unicorn test and build guards remain, disabled by default where relevant.
- Restored executable using run_castlevania.ps1 -BuildOnly: three incremental build steps,
  Visual Studio Ninja, no game launch or main module regeneration.
- No visual fix or complete acceptance run. Peak memory below 4 GB was not established.
  Stopped at seven game runs because of the health limit.
