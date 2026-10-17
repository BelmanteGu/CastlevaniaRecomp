# Crash on the S23 "after a certain stage" (2026-10-16)

**Symptom.** After about three minutes of play on the S23 the game closed by itself, at a stage change. nx.log ends in
normal frame statistics (30 fps, 1.46 GB resident of the 3.0 GB guard): the runtime saw nothing, so the process died
from a signal.

**Tombstone** (logcat crash buffer, `private/phone/crash1/logcat-crash.txt`):

```
Fatal signal 11 (SIGSEGV), code 2 (SEGV_ACCERR), fault addr 0x21bda64000 in tid (nvn replay)
#00 libc.so  __memcpy_aarch64_simd     x2 (size) = 0xfe400
#01 apply_texel_writes                 runtime/src/nvn/nvn_pipeline.cpp:502   upload(w.source, w.size)
#02 ensure_contents  #03 sampled_view  #04 replay::build_sets  #05 draw  #06 replay_list  #07 gpu_submit
```

(symbolized with the NDK's llvm-addr2line on `private/castlevania-full/build-android/libcastlevania-full.so`).

**Cause.** A `CopyBufferToTexture` of 1 MB or more (here 0xfe400 = 1,041,408 bytes, one stage texture) does not copy
its source when it is recorded. Since the video work (`video-playback-1610.md`) it keeps a pointer into the game's
memory pool and reads it the next time the texture is drawn. That is fine for the video planes, drawn the very next
frame. A texture uploaded while the next stage loads may not be drawn for a long time, and in that window the game
freed the staging pool (`nvnMemoryPoolFinalize`). `MemoryPoolFinalize` waits for the submits so far, but the pending
write was not part of any of them. Drawn later, the copy read unmapped memory and crashed the replay thread.

**Fix** (`resolve_deferred_copies`, `runtime/src/nvn/nvn_copy.cpp`). Textures holding a deferred copy are listed. On
every `nvnQueueSubmitCommands` (game thread, before the replay is queued), and at the start of `nvnMemoryPoolFinalize`,
each pending source is read into the write's own bytes. The replay thread then never reads guest memory that the game
may free. The video keeps working: Unity fills the staging ring between recording the copy and submitting it, and the
read now happens at the submit. The cost is the same memcpy the copy already paid, moved from the replay thread to the
game thread, and only for copies of 1 MB or more.

**Not the cause.** The `unhandled svc 0x32` lines (78 in the session) are repeated warnings logged long before the end,
and the memory guard was far from its limit.
