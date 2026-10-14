// Odyssey's sound is not brought up yet (docs/nvn/ODYSSEY.md): the runtime's in-process AudioRenderer is tied to the
// SDK 16 addresses of Wonder, and Odyssey's older SDK has them elsewhere (ExecuteAudioRendererRendering at sdk+188a00,
// the renderer's vtable at sdk+8e3238, other offsets inside). Meanwhile its audio library's start-up loops until
// nn::audio::GetMemoryPoolState says the pool is attached, which only a running renderer does, and that held the game's
// main thread there. The answer is "attached" (1 in this SDK: HardwareManager::AttachMemoryPool leaves its loop on
// `cmp w0, #1`), so the game goes on, silent.
#include <nx/runtime.h>

namespace nx {

namespace {
void get_memory_pool_state(CPU& c) { c.x[0] = 1; }
}  // namespace

NX_HLE("_ZN2nn5audio18GetMemoryPoolStateEPKNS0_14MemoryPoolTypeE", get_memory_pool_state);

}  // namespace nx
