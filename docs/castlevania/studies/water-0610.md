# Castlevania water and dark boat - 2026-10-06

Result: black water bands fixed in the captured opening scene; missing staging uploads restored.
Oracle: Eden-frame4457.rdc, same Switch build; local dump private/castlevania/eden_f4457.
No shader replacement, viewport flip, sRGB change, shared header edit or main regeneration.

## Proven causes

1. nvnCommandBufferCopyBufferToTexture fell through to trace_stub and discarded every copy.
   water_upload_baseline.log records nonzero staging data for 512x1 and 512x256 RGBA8 textures.
   Old manual snap_05 has zero-valued LUTs and atlas; Eden has populated textures.
   Four 512x1 LUTs, a 512x256 atlas and the 64x64 water texture now match Eden exactly in RGB.
2. water_upload_baseline.log:62 selects depth mode 1, clip z from zero to one. The old pipeline
   unconditionally enabled negativeOneToOne whenever VK_EXT_depth_clip_control was available.
   The depth texture therefore differed, and the water shader received the wrong depth values.
   Upload restoration alone leaves the black bands; respecting the device mode removes them.

## Correct draw identity

- FS caf924601139abe8 / VS ac3d9278bc248bfc is Shader Graphs/VFX_RW_Water (extracted manifest).
  Manual snap_05 draws 543..550: eight tiles, 24576 indices each. Eden has the same eight tiles.
  First index samples match; first sampled positions differ by at most 0.000025 (JSON rounding).
  Their sampled half4 attributes match exactly. This is not evidence for every vertex in the mesh.
- FS 20c3823d68491010 is Skybox, not water. The first exploratory uniform capture targeted
  Skybox; the later water_uniforms_verified capture includes the verified water shader.
  Those frame-dependent uniforms do not establish an arithmetic/recompiler defect.
- Eden also lacks the PC's RGBA16F planar-reflection pass. Its water renders correctly anyway.
  Missing PC reflections cannot explain the black bands in this Switch build.
- No missing SPIR-V in these five runs. Previously dismissed all-zero LUTs were real missing data.

## Implementation and reproduce

- nvn_buffer_texture.inl records bounded CPU-filled, tightly packed RGBA8 2D data in a command
  blob and uploads it during replay. This preserves source data when staging memory is reused.
  Unsupported formats, arrays, 3D, strided sources and GPU-written sources are not implemented.
- nvn_trace.cpp enables this for Castlevania by default; NX_CASTLEVANIA_BUFFER_TEXTURE=0 disables.
- nvn_pipeline.cpp respects the device depth mode for Castlevania; NX_CASTLEVANIA_DEPTH_MODE=0
  restores old behavior for comparison. Other games keep their existing pipeline selection.
- tools/rdc_textures.py and rdc_draw_details.py export oracle evidence locally through RenderDoc.
  python tools/water_oracle_compare.py <snapshot> private/castlevania/eden_f4457 compares RGB.

## Validation and limits

- Runs 8..12: baseline, uploads, restricted uploads/UI, water uniforms, depth correction.
  Each ran 120 seconds, NVIDIA, NX_MEM_LIMIT_GB=5; each health report has no crash or hang.
- Final water_depth_fixed/snap_01, present 3415: 590 draws, zero skipped, visibly no black bands.
  Six texture comparisons have zero differing RGB components. Before/after/Eden contact sheet:
  private/castlevania/water_before_after_eden.jpg (camera moments differ; not pixel-perfect frames).
- Final health: zero missing shaders/unknown handles; remaining texture-readiness and speed warnings.
  Near-end Windows peak process commit: 3387121664 bytes (3.154 GiB), working-set peak 2.571 GiB;
  private/castlevania/water_depth_memory.json. No complete separate 120-second UI acceptance suite.
- Stopped at the cumulative twelve-game-run limit. No game/RenderDoc process left running.
  Loading/TMP geometry remains a separate known defect. Full boat shading and gameplay not certified.

## Owner confirmation

- 2026-10-06: the owner requested an interactive launch after the automated run limit and
  confirmed that the corrected result worked visually. Both Castlevania fixes were enabled.
- Interactive evidence: private/castlevania/manual_water_fixed.log, NVIDIA, 5 GiB memory guard.
  This session was left open at the owner's request; the twelve-run stop above describes
  the earlier automated checkpoint. This confirmation does not certify every gameplay scene.
