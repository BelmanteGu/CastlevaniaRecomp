// NX_TARGET_FPS=<hz> (runtime/src/hle_vi.cpp): the game's own frame rate target follows it.
// Full game copy of games/castlevania/frame_rate.cpp; the demo addresses below map to this build as
// OnFirstRoomLoaded 0x1f7e524/540, <RoomChangeTask>b__38_18 0x1f83eac/ecc, set_targetFrameRate wrapper 0x4dec160
// (icall slot main+0x6f7f0d0, resolver main+0x5be3b0): same code, same constants (vSyncCount 0, 30).
//
// On the Switch the game picks its frame rate itself: the title runs at the quality level's vSyncCount, and every room
// load sets QualitySettings.vSyncCount = 0 and Application.targetFrameRate = 30
// (RoomManager.RoomManagerSystem.OnFirstRoomLoaded main+0x1f7b6c4/6e0, the room-change lambda
// <RoomChangeTask>b__38_18 main+0x1f8104c/6c, also PerformanceScript.ApplySettings and ForceFramerate.Update, both
// 30; VideoSettings.OnFPSChanged is the PC menu's "max FPS"). With the display unlocked, a 30 target would hold
// gameplay at 30, so while NX_TARGET_FPS is on every request is answered -1 (unlimited): the runtime's vsync event and
// present pacing (1/<hz>) are the limit, as on PC with the game's "unlimited" option (OnFPSChanged passes int.MinValue
// for +inf, the same thing to Unity).
//
// How: UnityEngine.Application::set_targetFrameRate (main+0x4dd02a0) is IL2CPP's icall wrapper: it loads the native
// function from a cache slot (adrp x20 / ldr x1, [x20, #off]), resolves it by name with il2cpp_codegen_resolve_icall
// (bl main+0x5bb070) when the slot is 0, and tail-calls it with "br x1", which the recompiled code sends through
// nx::call. The slot gets our HLE thunk before nnMain, so every caller (direct bl, tail b, the PC menu) lands here,
// without a regeneration; the real native is resolved on the first call (IL2CPP is up by then) and called with the
// substituted value. Everything is decoded from the wrapper's instructions and the name string is checked, so a
// different build refuses instead of patching the wrong slot. Off (NX_TARGET_FPS unset or 0): nothing is installed.
// docs/castlevania/studies/fps-unlock-1510.md.
#include <cstdint>
#include <cstring>

#include <nx/runtime.h>

#include "build.h"

namespace nx {
int target_fps();  // runtime/src/hle_vi.cpp

namespace {

// The demo (games/castlevania/frame_rate.cpp, wrapper at main+0x4dd02a0) differs only here.
#define kSetTargetFrameRate (cv_build().set_target_frame_rate)  // build.h: per update  // UnityEngine.Application::set_targetFrameRate (wrapper)
constexpr const char kIcallName[] = "UnityEngine.Application::set_targetFrameRate(System.Int32)";

uint64_t g_slot = 0, g_name = 0, g_resolve = 0, g_native = 0;

uint64_t adrp_page(uint64_t pc, uint32_t w) {
    int64_t imm = int64_t(((w >> 5) & 0x7ffff) << 2 | ((w >> 29) & 3));
    if (imm & (1 << 20)) imm -= 1 << 21;
    return (pc & ~0xfffull) + uint64_t(imm << 12);
}

// adrp xA / ... / ldr x1, [xA, #imm] (the cache slot); adrp x0 / add x0, x0, #imm (the name); bl (the resolver).
bool decode(uint64_t fn) {
    uint64_t page[32] = {};
    for (int k = 0; k < 24; k++) {
        uint64_t pc = fn + uint64_t(k) * 4;
        uint32_t w = ld<uint32_t>(pc);
        if ((w & 0x9f000000u) == 0x90000000u) {  // adrp
            page[w & 31] = adrp_page(pc, w);
        } else if ((w & 0xffc00000u) == 0xf9400000u && (w & 31) == 1 && page[(w >> 5) & 31] && !g_slot) {
            g_slot = page[(w >> 5) & 31] + uint64_t((w >> 10) & 0xfff) * 8;  // ldr x1, [xA, #imm]
        } else if ((w & 0xffc00000u) == 0x91000000u && (w & 31) == 0 && ((w >> 5) & 31) == 0 && page[0]) {
            g_name = page[0] + uint64_t((w >> 10) & 0xfff);  // add x0, x0, #imm
        } else if ((w & 0xfc000000u) == 0x94000000u && !g_resolve) {  // bl
            int64_t imm = int64_t(w & 0x3ffffff);
            if (imm & (1 << 25)) imm -= 1 << 26;
            g_resolve = pc + uint64_t(imm * 4);
        }
    }
    return g_slot && g_name && g_resolve &&
           std::memcmp(reinterpret_cast<const void*>(g_name), kIcallName, sizeof kIcallName) == 0;
}

// The wrapper's "br x1": x0 = the value the game asks for.
void set_target_frame_rate(CPU& c) {
    const int32_t asked = int32_t(c.x[0]);
    const int32_t given = target_fps() > 0 ? -1 : asked;
    if (!g_native) {
        uint64_t saved[8];
        std::memcpy(saved, c.x, sizeof saved);
        c.x[0] = g_name;
        call(c, g_resolve);  // il2cpp_codegen_resolve_icall: the native setter
        g_native = c.x[0];
        std::memcpy(c.x, saved, sizeof saved);
        log("frame rate: targetFrameRate native at %s", describe(g_native).c_str());
        if (!g_native) return;
    }
    static int logged = 0;
    if (logged++ < 20)
        log("frame rate: the game asks Application.targetFrameRate = %d -> %d (NX_TARGET_FPS=%d, lr %s)", asked, given,
            target_fps(), describe(c.x[30]).c_str());
    c.x[0] = uint64_t(uint32_t(given));
    c.x[1] = 0;
    call(c, g_native);
}

}  // namespace

// From game::after_init: main is loaded, IL2CPP not started (the slot is still 0).
void castlevania_frame_rate_install() {
    if (!cv_build().known) {
        log("frame rate: unknown update of the game, NOT installed");
        return;
    }
    if (target_fps() <= 0) return;
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m) {
        log("frame rate: main not found, targetFrameRate not overridden");
        return;
    }
    if (!decode(m->base + kSetTargetFrameRate) || ld<uint64_t>(g_slot) != 0) {
        log("frame rate: main+%llx is not the set_targetFrameRate wrapper this build expects, NOT installed",
            (unsigned long long)kSetTargetFrameRate);
        return;
    }
    st<uint64_t>(g_slot, hle_address_or("castlevania_set_target_frame_rate", set_target_frame_rate));
    log("frame rate: Application.targetFrameRate requests answered -1 (NX_TARGET_FPS=%d; icall slot main+%llx)",
        target_fps(), (unsigned long long)(g_slot - m->base));
}

}  // namespace nx
