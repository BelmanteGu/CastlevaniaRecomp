# What is left, in order

1. **Install and look at the newest APK on the S23** (widescreen + FSR + FXAA on by default). Send the new `.spv`
   files to the phone's `spirv/` folder; without them Settings has no text.
2. **Translate the 9 remaining shaders** of the pause menu (Equipment, System, Map): run with
   `NX_DUMP_SHADER_MISSES=1` through every tab, then the harness.
3. **System tab rectangles**: probably VFX Graph particles whose source buffers are written by the GPU (compute); the
   `CopyBufferToBuffer` fix reads the source at record time, so a GPU-written source would be stale.
4. **Widescreen in gameplay**: camera (Cinemachine confiner), HUD anchors, the phone's notch, videos, the dark strip at
   the right edge of the title.
5. **Save of a first run** done properly: implement `fsp-srv` 51/53 (CreateSaveData) and make `MountSaveData` return
   "not found" first, so the app does not need a copied save.
6. **Android**: FP16 for EASU on the Adreno 740 (`shaderFloat16` is not enabled), measure the cost, thermals, touch
   controls, RAM (about 0.9 GB free on the phone).
7. **Regression**: Wonder, Odyssey and Hades on the shared runtime (the changes are gated by game id or additive, but
   not run).
8. **Health report**: count the `no .spv` lines.
9. **Garbage collector**: keep Boehm off, or find its static roots (a long session may grow the guest heap).
10. **Performance** (phase 4): measure first; the PC is at the 60 Hz ceiling with the GPU at 4.4 of 16.7 ms.
