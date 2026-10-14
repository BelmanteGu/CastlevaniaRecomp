// Odyssey's audio device answers (docs/nvn/ODYSSEY.md). The AudioRenderer itself is the runtime's (hle_audio.cpp),
// with this SDK's addresses; what is left here are the device functions Wonder's SDK names differently.
#include <cstring>
#include <memory>

#include <nx/runtime.h>

#include "kernel.h"

namespace nx {

namespace {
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

NX_HLE("_ZN2nn5audio36AcquireAudioDeviceSwitchNotificationEPNS_2os11SystemEventE", acquire_notification);
NX_HLE("_ZN2nn5audio19ListAudioDeviceNameEPNS0_15AudioDeviceNameEi", list_device_names);
NX_HLE("_ZN2nn5audio24GetActiveAudioDeviceNameEPNS0_15AudioDeviceNameE", active_device_name);

}  // namespace nx
