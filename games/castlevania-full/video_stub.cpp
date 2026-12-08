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
// The picture on Android (2026-12-06; NX_VIDEO=1's decoding into Unity stuttered and ran the A32 out of memory): the
// clip is shown by the phone itself, over the game. The stand-in Extractor's SetDataSource (vtable +0x78) copies the
// clip through Unity's reader to <data>/video/clip_<size>.mp4 (once: the 7 cutscenes are plain H.264/AAC MP4s inside
// the Addressables bundle), then fails as before. When the controller reaches Playing, GameActivity (polling
// castlevania_video_poll) plays that file with MediaPlayer on a TextureView under the touch controls; the stub raises
// loopPointReached when the phone says the clip ended (castlevania_video_done). B (the game's own Skip) leaves Playing
// and the phone stops. Without the Java side (the PC) or without a file: the timer above, as before.
//
// FmodVideoPlayerSound.VideoEnded (main+0x1D082A0, the clip's FMOD sound, v131072) is skipped when the sound was never
// prepared (mProvider +0x28 null: Unity never decoded the clip, so prepareCompleted never reached it): it threw a
// NullReferenceException out of the loopPointReached callback, fatal in native mode (2026-12-06, the A32, New Game).
//
// NX_NO_VIDEO_STUB=1: off (aborts at the first clip). Limit: SequenceStepVideo calls Play without the controller, so
// clips played that way are not covered.
#include <algorithm>
#include <atomic>
#include <cstdio>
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

// The phone's player (see the top). Under g_lock.
std::string g_clip_file;          // the last clip copied by SetDataSource, waiting for its controller's Playing
int g_req_id = 0;                 // the current request: play g_req_file for controller g_req_ctrl
std::string g_req_file;
uint64_t g_req_ctrl = 0, g_req_since = 0;
bool g_req_active = false, g_req_ended = false, g_req_seen = false;
std::atomic<uint64_t> g_java_poll_ns{0};  // the last castlevania_video_poll: the Java side is there
bool g_exporting = false;                 // SetDataSource is copying a clip (on Unity's own thread, ~1 s)
std::map<uint64_t, uint64_t> g_wait_since;  // controller -> when it reached Playing with its clip not copied yet

bool java_present() {
    const uint64_t t = g_java_poll_ns.load();
    return t && plat::monotonic_ns() - t < 2'000'000'000ull;
}

// The clip through Unity's ClientStreamReader (vtable +0x10 Open(path, void** handle), +0x18 ReadAt(handle, offset,
// buffer, size), +0x20 Close(handle), +0x28 GetSize(handle, int64*)) into <data>/video/clip_<size>.mp4.
std::string export_clip(CPU& c, uint64_t reader, uint64_t path) {
    if (!reader) return {};
    constexpr uint64_t kChunk = 1 << 20;
    static const uint64_t slot = kernel_alloc(0x1000), scratch = kernel_alloc(kChunk);
    auto fn = [&](int off) { return ld<uint64_t>(ld<uint64_t>(reader) + off); };
    auto gc = [&](uint64_t f, uint64_t a0, uint64_t a1, uint64_t a2, uint64_t a3 = 0, uint64_t a4 = 0) {
        c.x[0] = a0, c.x[1] = a1, c.x[2] = a2, c.x[3] = a3, c.x[4] = a4;
        call(c, f);
        return c.x[0];
    };
    st<uint64_t>(slot, 0);
    if (!(gc(fn(0x10), reader, path, slot) & 1) || !ld<uint64_t>(slot)) {
        log("video stub: the clip's reader did not open");
        return {};
    }
    const uint64_t handle = ld<uint64_t>(slot);
    st<int64_t>(slot + 8, -1);
    gc(fn(0x28), reader, handle, slot + 8);
    const int64_t size = ld<int64_t>(slot + 8);
    std::string out;
    if (size > 0) {
        const std::string dir = plat::data_root() + "/video";
        plat::make_dirs(dir);
        const std::string file = dir + "/clip_" + std::to_string(size) + ".mp4";
        if (FILE* f = plat::fopen_utf8(file, "rb")) {
            std::fseek(f, 0, SEEK_END);
            const bool whole = std::ftell(f) == size;
            std::fclose(f);
            if (whole) out = file;
        }
        if (out.empty()) {
            const uint64_t t0 = plat::monotonic_ns();
            const std::string part = file + ".part";
            if (FILE* f = plat::fopen_utf8(part, "wb")) {
                int64_t off = 0;
                while (off < size) {
                    const uint64_t want = std::min<uint64_t>(kChunk, uint64_t(size - off));
                    const int64_t got = int64_t(gc(fn(0x18), reader, handle, uint64_t(off), scratch, want));
                    if (got <= 0) break;
                    std::fwrite(reinterpret_cast<const void*>(scratch), 1, size_t(std::min<int64_t>(got, int64_t(want))), f);
                    off += std::min<int64_t>(got, int64_t(want));
                }
                std::fclose(f);
                if (off == size && std::rename(part.c_str(), file.c_str()) == 0) {
                    out = file;
                    log("video stub: clip saved as %s (%lld bytes, %.0f ms)", file.c_str(), (long long)size,
                        (plat::monotonic_ns() - t0) / 1e6);
                } else {
                    std::remove(part.c_str());
                    log("video stub: the clip could not be copied (%lld of %lld bytes)", (long long)off, (long long)size);
                }
            }
        }
    }
    gc(fn(0x20), reader, handle, 0);
    return out;
}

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
            bool raise = false, phone = false;
            {
                std::lock_guard lk(g_lock);
                if (g_req_active && g_req_ctrl == ctrl) {  // the phone plays it
                    phone = true;
                    if (g_req_ended || (!g_req_seen && now - g_req_since > 3'000'000'000ull)) {
                        log("video stub: request %d %s", g_req_id, g_req_ended ? "ended on the phone" : "never picked up");
                        g_req_active = false;
                        raise = true;
                        g_playing_since[ctrl] = 0;
                    }
                } else if (g_clip_file.empty() && java_present() && g_playing_since.find(ctrl) == g_playing_since.end() &&
                           (g_exporting || now - g_wait_since.try_emplace(ctrl, now).first->second < 5'000'000'000ull)) {
                    phone = true;  // Playing before the copy is done: wait for it (up to 5 s), the timer stays off
                } else if (!g_clip_file.empty() && java_present() && g_playing_since.find(ctrl) == g_playing_since.end()) {
                    g_wait_since.erase(ctrl);
                    g_req_id++, g_req_file = g_clip_file, g_req_ctrl = ctrl, g_req_since = now;
                    g_req_active = true, g_req_ended = false, g_req_seen = false;
                    g_clip_file.clear();
                    g_playing_since[ctrl] = 0;  // the timer stays out of it
                    phone = true;
                    log("video stub: request %d: the phone plays %s", g_req_id, g_req_file.c_str());
                }
            }
            if (phone) {
                // Skip: the game's own Skip prompt (its UI calls TrySkipVideo) sits under the phone's picture and never
                // reacted; B pressed during the clip calls VideoController.ForceSkipVideo (main+0x1F46B60, v131072:
                // CloseVideo, as at the clip's end), and the phone stops when the state leaves Playing.
                constexpr uint64_t kForceSkip = 0x1F46B60;
                static bool b_released = false;
                plat::PadState pad;
                plat::read_pad(pad);
                const bool b = pad.buttons & plat::kB;
                bool skip = false;
                {
                    std::lock_guard lk(g_lock);
                    if (!(g_req_active && g_req_ctrl == ctrl && g_req_seen)) b_released = false;
                    else if (!b) b_released = true;
                    else if (b_released && !raise && cv_build().runtime_invoke == 0x54e570) skip = true, b_released = false;
                }
                if (skip) {
                    log("video stub: B during the clip -> VideoController.ForceSkipVideo");
                    guest_call(c, g_main + kForceSkip, ctrl, 0, 0);
                    return g_update_orig(c);
                }
                if (raise) {
                    log("video stub: VideoController %llx Playing -> raising loopPointReached", (unsigned long long)ctrl);
                    guest_call(c, g_main + kInvokeLoopPoint, player, 0, 0);
                }
                return g_update_orig(c);
            }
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
            g_wait_since.erase(ctrl);
            if (g_req_active && g_req_ctrl == ctrl) {  // the game closed it (Skip): the phone stops
                g_req_active = false;
                log("video stub: request %d stopped by the game (state %u)", g_req_id, state);
            }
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

// SetDataSource(ClientStreamReader*, const char* path) (vtable +0x78): the clip is copied for the phone's player, then
// the call fails as the others (Unity makes no Decoder).
void extractor_set_source(CPU& c) {
    {
        std::lock_guard lk(g_lock);
        g_exporting = true;
    }
    uint64_t saved[32];
    std::memcpy(saved, c.x, sizeof saved);
    std::string file = export_clip(c, c.x[1], c.x[2]);
    std::memcpy(c.x, saved, sizeof saved);
    {
        std::lock_guard lk(g_lock);
        g_clip_file = file;
        g_exporting = false;
    }
    c.x[0] = 1;
}

// FmodVideoPlayerSound.VideoEnded(VideoPlayer): nothing to end when the sound was never prepared (see the top).
Fn g_video_ended_orig = nullptr;
void video_ended(CPU& c) {
    if (c.x[0] && !ld<uint64_t>(c.x[0] + 0x28)) {
        static std::atomic<int> n{0};
        if (n++ < 4) log("video stub: FmodVideoPlayerSound.VideoEnded skipped (no sound was prepared)");
        return;
    }
    g_video_ended_orig(c);
}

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
        st<uint64_t>(t + 0x78, hle_address_or("castlevania_movie_extractor_set_source", extractor_set_source));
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
    constexpr uint64_t kVideoEnded = 0x1D082A0;  // FmodVideoPlayerSound.VideoEnded, v131072
    if (cv_build().runtime_invoke == 0x54e570 && m->table[kVideoEnded / 4]) {
        g_video_ended_orig = hook_original(m, kVideoEnded, true);
        m->table[kVideoEnded / 4] = video_ended;
    }
    log("video stub: installed (Extractor HLE + VideoController.Update at main+%llx)", (unsigned long long)kUpdate);
}

// GameActivity (game_activity_jni.cpp): "play <id> <file>" while a clip is wanted on the phone, "" otherwise.
std::string castlevania_video_poll() {
    g_java_poll_ns = plat::monotonic_ns();
    std::lock_guard lk(g_lock);
    if (!g_req_active || g_req_ended) return {};
    g_req_seen = true;
    return "play " + std::to_string(g_req_id) + " " + g_req_file;
}
void castlevania_video_done(int id) {
    std::lock_guard lk(g_lock);
    if (g_req_active && id == g_req_id) g_req_ended = true;
}

}  // namespace nx
