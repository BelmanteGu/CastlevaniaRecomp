// Odyssey's sound is not brought up yet (docs/nvn/ODYSSEY.md): the runtime's in-process AudioRenderer is tied to the
// SDK 16 addresses of Wonder, and Odyssey's older SDK has them elsewhere (ExecuteAudioRendererRendering at sdk+188a00,
// the renderer's vtable at sdk+8e3238, other offsets inside). Meanwhile its audio library's start-up loops until
// nn::audio::GetMemoryPoolState says the pool is attached, which only a running renderer does, and that held the game's
// main thread there. The answer is "attached" (1 in this SDK: HardwareManager::AttachMemoryPool leaves its loop on
// `cmp w0, #1`), so the game goes on, silent.
#include <cstring>
#include <memory>

#include <nx/runtime.h>

#include "kernel.h"

namespace nx {

namespace {
void get_memory_pool_state(CPU& c) { c.x[0] = 1; }
}  // namespace

// The audio device notifications of this SDK (Wonder's names are AcquireAudioDeviceNotificationForOutput): an event
// that is never signaled, the one output device, and its name.
constexpr const char* kDevice = "AudioStereoJackOutput";

void acquire_notification(CPU& c) {  // (os::SystemEvent*)
    auto w = std::make_shared<KEvent>(), r = std::make_shared<KEvent>();
    r->state = w->state = std::make_shared<EventState>();
    uint32_t hr = handle_add(r), hw = handle_add(w);
    uint64_t attach = find_symbol("_ZN2nn2os17AttachSystemEventEPNS0_15SystemEventTypeEjbjbNS0_14EventClearModeE");
    uint64_t saved[8];
    for (int k = 0; k < 8; k++) saved[k] = c.x[k];
    c.x[1] = hr, c.x[2] = 1, c.x[3] = hw, c.x[4] = 1, c.x[5] = 1;
    call(c, attach);
    for (int k = 0; k < 8; k++) c.x[k] = saved[k];
    c.x[0] = 0;
}

void list_device_names(CPU& c) {  // int (AudioDeviceName*, int count): 256 chars each
    if (int(c.x[1]) < 1) {
        c.x[0] = 0;
        return;
    }
    std::memset(reinterpret_cast<void*>(c.x[0]), 0, 256);
    std::strcpy(reinterpret_cast<char*>(c.x[0]), kDevice);
    c.x[0] = 1;
}

void active_device_name(CPU& c) {  // (AudioDeviceName*)
    std::memset(reinterpret_cast<void*>(c.x[0]), 0, 256);
    std::strcpy(reinterpret_cast<char*>(c.x[0]), kDevice);
    c.x[0] = 0;
}

NX_HLE("_ZN2nn5audio18GetMemoryPoolStateEPKNS0_14MemoryPoolTypeE", get_memory_pool_state);
NX_HLE("_ZN2nn5audio36AcquireAudioDeviceSwitchNotificationEPNS_2os11SystemEventE", acquire_notification);
NX_HLE("_ZN2nn5audio19ListAudioDeviceNameEPNS0_15AudioDeviceNameEi", list_device_names);
NX_HLE("_ZN2nn5audio24GetActiveAudioDeviceNameEPNS0_15AudioDeviceNameE", active_device_name);

}  // namespace nx
