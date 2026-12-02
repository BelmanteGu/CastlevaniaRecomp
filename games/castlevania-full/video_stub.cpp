// The cutscene videos without a decoder (castlevania-recomp-log CASTLEVANIA.md "Video", DEBUG-castlevania-sections.md).
// The full game's copy of games/castlevania/video_stub.cpp: main addresses moved (games/castlevania-full/game.cpp).
// NX_VIDEO=1: the clips are decoded by video_libmovie.cpp (the demo's file, included), this stub steps aside.
//
// Unity's VideoPlayer plays the clips (the Prologue .m4v: 185 s, 30 fps) through the SDK's libmovie: the Extractor parses
// the container in software, then nn::movie::Decoder opens nvdrv (NvRmChannelOpen -> nv::IsCapableNoVsyncForDebug),
// which is not emulated, and aborts. So the clip is not decoded (no picture, no sound) and the game is told it played:
//
//   * movie::Extractor::GetTrackCount / GetTrackConfiguration fail (main imports them from libmovie, not loaded), so no
//     Decoder is ever made.
//   * VideoController.Update (main+0x1F69250, called through the function table, which is patched here): in state 1
//     (Preparing, controller+0x8c) it calls the controller's own prepareCompleted handler OnPrepareCompleted
//     (main+0x1F69720; this, VideoPlayer at controller+0x38), which moves it to state 2 (Playing); NX_VIDEO_STUB_MS later
//     (default 1500) it calls VideoPlayer.InvokeLoopPointReachedCallback_Internal (main+0x5130060), which runs the
//     game's CloseVideo.
//
// NX_NO_VIDEO_STUB=1: off (aborts at the first clip). Limit: SequenceStepVideo calls Play without the controller, so
// clips played that way are not covered.
#include <atomic>
#include <cstdlib>
#include <cstring>
#include <map>
#include <mutex>
#include <string>

#include <nx/runtime.h>

#include "platform.h"

#include "build.h"

namespace nx {

bool castlevania_video_enabled();                 // video_libmovie.cpp (the demo's, included)
void castlevania_video_extractor_ctor(CPU& c);    //
void castlevania_video_track_count(CPU& c);       //
void castlevania_video_track_config(CPU& c);      //

namespace {

// The full game's main (the demo's: 0x1F66470, 0x1F66940, 0x510BEC0; game.cpp has the table).
#define kUpdate (cv_build().video_update)  // build.h: per update
#define kOnPrepareCompleted (cv_build().video_on_prepare)
#define kInvokeLoopPoint (cv_build().video_loop_point)
constexpr uint64_t kState = 0x8c, kPlayer = 0x38;

Fn g_update_orig = nullptr;
uint64_t g_main = 0;
std::mutex g_lock;
std::map<uint64_t, uint64_t> g_playing_since;  // controller -> monotonic ns when first seen Playing (0: raised)

uint64_t stub_ms() {
    static const uint64_t ms = [] {
        const char* e = std::getenv("NX_VIDEO_STUB_MS");
        return e ? std::strtoull(e, nullptr, 10) : 1500ull;
    }();
    return ms;
}

// Runs guest `fn` with x0..x2 and gives the caller's registers back.
void guest_call(CPU& c, uint64_t fn, uint64_t a0, uint64_t a1, uint64_t a2) {
    uint64_t saved[32];
    std::memcpy(saved, c.x, sizeof saved);
    c.x[0] = a0, c.x[1] = a1, c.x[2] = a2;
    call(c, fn);
    std::memcpy(c.x, saved, sizeof saved);
}

void update(CPU& c) {
    const uint64_t ctrl = c.x[0];
    if (ctrl) {
        uint32_t state = ld<uint32_t>(ctrl + kState);
        uint64_t player = ld<uint64_t>(ctrl + kPlayer);
        if (state == 1 && player) {
            log("video stub: VideoController %llx Preparing -> raising prepareCompleted", (unsigned long long)ctrl);
            guest_call(c, g_main + kOnPrepareCompleted, ctrl, player, 0);
        } else if (state == 2 && player) {
            uint64_t now = plat::monotonic_ns();
            bool raise = false;
            {
                std::lock_guard lk(g_lock);
                auto [it, fresh] = g_playing_since.try_emplace(ctrl, now);
                if (!fresh && it->second && now - it->second >= stub_ms() * 1000000ull) {
                    it->second = 0;
                    raise = true;
                }
            }
            if (raise) {
                log("video stub: VideoController %llx Playing -> raising loopPointReached (the clip is not decoded)",
                    (unsigned long long)ctrl);
                guest_call(c, g_main + kInvokeLoopPoint, player, 0, 0);
            }
        } else if (state != 2) {
            std::lock_guard lk(g_lock);
            g_playing_since.erase(ctrl);  // the next clip on this controller starts over
        }
    }
    g_update_orig(c);
}

std::atomic<int> g_track_calls{0};

// Status GetTrackCount(int* count) / GetTrackConfiguration(int index, MediaData*): this = x0.
void extractor_fail(CPU& c) {
    if (castlevania_video_enabled()) {
        if (std::strstr(hle_current_name(), "GetTrackCount")) return castlevania_video_track_count(c);
        return castlevania_video_track_config(c);
    }
    int n = ++g_track_calls;
    if (n <= 10)
        log("video stub: movie::Extractor::GetTrackCount failed on purpose (#%d): the clip is not decoded, the managed "
            "side is told it played", n);
    if (c.x[1] >= 0x100000000ull && std::strstr(hle_current_name(), "GetTrackCount")) st<int32_t>(c.x[1], 0);
    c.x[0] = 1;  // not movie::Status_Success
}

// Every virtual of the stand-in Extractor: fails (x0 = 1, not movie::Status_Success).
void extractor_virtual_fail(CPU& c) { c.x[0] = 1; }

// movie::Extractor::Extractor(ContainerType): libmovie lives in subsdk0, which this build does not load, so the
// constructor was a missing import that left the 16-byte object (Unity's allocation, main+0x126e4d0) without a
// vtable; Unity then calls its SetDataSource (vtable+0x78, main+0x126e53c) and jumped to garbage ("FATAL: call to
// 317373, lr main+126e540" right after New Game, when the Prologue clip opens). The object gets a vtable whose every
// entry fails: Unity sees the data source fail, never asks for tracks and makes no Decoder; the managed side is
// told the clip played by the VideoController.Update hook above.
void extractor_ctor(CPU& c) {
    if (castlevania_video_enabled()) return castlevania_video_extractor_ctor(c);
    static const uint64_t vtable = [] {
        constexpr int kSlots = 64;
        uint64_t fail = hle_address_or("castlevania_movie_extractor_virtual", extractor_virtual_fail);
        uint64_t t = kernel_alloc(kSlots * 8);
        for (int k = 0; k < kSlots; k++) st<uint64_t>(t + k * 8, fail);
        return t;
    }();
    log("video stub: movie::Extractor %llx constructed with failing virtuals (libmovie not loaded)",
        (unsigned long long)c.x[0]);
    if (c.x[0]) {
        st<uint64_t>(c.x[0], vtable);
        st<uint64_t>(c.x[0] + 8, 0);
    }
}

}  // namespace

NX_HLE("_ZN5movie9ExtractorC1ENS_13ContainerTypeE", extractor_ctor);
NX_HLE("_ZN5movie9Extractor13GetTrackCountEPi", extractor_fail);
NX_HLE("_ZN5movie9Extractor21GetTrackConfigurationEiPNS_9MediaDataE", extractor_fail);

// From game::after_init: the function table exists by then.
void castlevania_video_stub_install() {
    if (!cv_build().known) {
        log("video stub: unknown update of the game, NOT installed");
        return;
    }
    if (std::getenv("NX_NO_VIDEO_STUB")) return;
    if (castlevania_video_enabled()) {
        log("video stub: not installed (NX_VIDEO=1: the clips are decoded, Unity raises its own events)");
        return;
    }
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) {
        log("video stub: main table not found, NOT installed");
        return;
    }
    g_main = m->base;
    Fn& slot = m->table[kUpdate / 4];
    if (!slot) {
        log("video stub: VideoController.Update not in the table, NOT installed");
        return;
    }
    g_update_orig = hook_original(m, kUpdate, true);
    slot = update;
    log("video stub: installed (Extractor HLE + VideoController.Update at main+%llx)", (unsigned long long)kUpdate);
}

}  // namespace nx
