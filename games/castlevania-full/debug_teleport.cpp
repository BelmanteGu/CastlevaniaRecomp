// NX_DEBUG_TP=1: the player's position and a teleport, for tests (2026-12-04: going straight to a boss door or the
// prison tower's vista instead of replaying the way there). The game's own tools for this (FreeCameraDebug's flying
// mode, TeleportationDebug) are compiled in but not placed in the release scenes, so this does what
// TeleportationDebug.TeleportCharacter (main+0x1CBD460) does first: the player's Transform.set_position.
//
//   <data root>/player_pos   written every second: "x y z" (the player's world position)
//   <data root>/debug_tp     "<id> <x> <y>": a new id moves the player there (z kept)
//   a marker placed on the in-game map (Y): the player goes to it (MapMarkersComponent.AddMarker)
//
// The player: PlayerDebugState (a MonoBehaviour on the main character, the only debug component left in the release
// build) hands over its `this` in OnEnable; Component.get_transform gives the Transform. v131072 only (dump.cs RVAs).
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>

#include <nx/runtime.h>

#include "build.h"
#include "platform.h"

namespace nx {

struct KThread;
KThread* self_thread();  // kernel.cpp

namespace {
constexpr uint64_t kPlayerDebugOnEnable = 0x1BDC190, kPlayerDebugOnDisable = 0x1BDC2A0;
constexpr uint64_t kAddMarker = 0x1C21E50;  // MapMarkersComponent.AddMarker(LevelID, MapMarkerData): position +0x14
constexpr uint64_t kGetTransform = 0x4DD9880, kGetPosition = 0x4DEDC50, kSetPosition = 0x4DEDD20;
Fn g_on_enable = nullptr, g_on_disable = nullptr, g_add_marker = nullptr;
float g_mark_x = 0, g_mark_y = 0;
bool g_mark_pending = false;
uint64_t g_main = 0, g_player = 0;  // the PlayerDebugState component

std::string class_of(uint64_t obj) {
    uint64_t klass = obj ? ld<uint64_t>(obj) : 0;
    uint64_t name = klass > 0x1000 ? ld<uint64_t>(klass + 0x10) : 0;
    std::string r;
    for (int k = 0; name && k < 64; k++) {
        char ch = char(ld<uint8_t>(name + k));
        if (!ch) break;
        r += ch;
    }
    return r;
}
uint64_t g_motor[8] = {};  // found once, reused while they still hold the player's position
int g_motors = 0;
bool motor_holds(uint64_t o, float x, float y) {
    return ld<float>(o + 0x40) == x && ld<float>(o + 0x44) == y && ld<float>(o + 0x24) == x && ld<float>(o + 0x28) == y;
}
int patch_motor(float ox, float oy, float x, float y, float z) {
    bool ok = g_motors > 0;
    for (int k = 0; k < g_motors; k++) ok = ok && motor_holds(g_motor[k], ox, oy);
    if (!ok) {
        g_motors = 0;
        uint32_t bx, by;
        std::memcpy(&bx, &ox, 4), std::memcpy(&by, &oy, 4);
        for (uint64_t a = 0x4000000000ull; a < 0x8000000000ull;) {
            VmInfo v = vm_query(a);
            uint64_t end = v.addr + v.size;
            if (end <= a) break;
            if (v.state != kMemFree && (v.perm & 3) == 3 && v.size < (8ull << 30))
                for (uint64_t p = v.addr + 0x40; p + 8 <= end && g_motors < 8; p += 4)
                    if (ld<uint32_t>(p) == bx && ld<uint32_t>(p + 4) == by && motor_holds(p - 0x40, ox, oy)) {
                        g_motor[g_motors++] = p - 0x40;
                        log("debug tp: movement record %llx (%s)", (unsigned long long)(p - 0x40), class_of(p - 0x40).c_str());
                    }
            a = end;
        }
    }
    for (int k = 0; k < g_motors; k++) {
        const uint64_t o = g_motor[k];
        st<float>(o + 0x40, x), st<float>(o + 0x44, y), st<float>(o + 0x48, z);
        st<float>(o + 0x24, x), st<float>(o + 0x28, y);
    }
    return g_motors;
}

uint64_t transform_of(CPU& c, uint64_t component) {
    c.x[0] = component, c.x[1] = 0;
    call(c, g_main + kGetTransform);
    return c.x[0];
}

void tick() {
    if (!g_player || !self_thread()) return;
    static uint64_t next_pos = 0, next_cmd = 0;
    static std::string last_id;
    const uint64_t now = plat::monotonic_ns();
    const bool pos_due = now >= next_pos, cmd_due = now >= next_cmd;
    if (!pos_due && !cmd_due) return;
    CPU& c = current_cpu();
    uint64_t saved_x[31];
    uint8_t saved_v[sizeof c.v];
    std::memcpy(saved_x, c.x, sizeof saved_x);
    std::memcpy(saved_v, c.v, sizeof saved_v);
    const uint64_t tr = transform_of(c, g_player);
    if (tr && g_mark_pending) {  // a marker placed on the map: the player goes there
        g_mark_pending = false;
        c.x[0] = tr;
        call(c, g_main + kGetPosition);
        const float ox = c.v[0].f32[0], oy = c.v[1].f32[0], z = c.v[2].f32[0];
        c.x[0] = tr;
        c.v[0].f32[0] = g_mark_x, c.v[1].f32[0] = g_mark_y, c.v[2].f32[0] = z;
        call(c, g_main + kSetPosition);
        const int n = patch_motor(ox, oy, g_mark_x, g_mark_y, z);
        log("debug tp: to the map marker %.2f %.2f (from %.2f %.2f, %d movement record%s)", g_mark_x, g_mark_y, ox, oy, n,
            n == 1 ? "" : "s");
    }
    if (tr && cmd_due) {
        next_cmd = now + 200'000'000;
        static const std::string path = plat::data_root() + "/debug_tp";
        if (FILE* f = plat::fopen_utf8(path, "rb")) {
            char id[64] = {};
            float x = 0, y = 0;
            int got = std::fscanf(f, "%63s %f %f", id, &x, &y);
            std::fclose(f);
            if (got == 3 && last_id != id) {
                last_id = id;
                c.x[0] = tr;
                call(c, g_main + kGetPosition);
                const float z = c.v[2].f32[0];
                const float ox = c.v[0].f32[0], oy = c.v[1].f32[0];
                c.x[0] = tr;
                c.v[0].f32[0] = x, c.v[1].f32[0] = y, c.v[2].f32[0] = z;
                call(c, g_main + kSetPosition);
                // The character's movement component keeps its own copy (TeleportCharacter writes it too: x y z at
                // +0x40, x y at +0x24): found by value, the old position at both places.
                const int n = patch_motor(ox, oy, x, y, z);
                log("debug tp: player moved from %.2f %.2f to %.2f %.2f %.2f (%d movement record%s updated)", ox, oy, x, y,
                    z, n, n == 1 ? "" : "s");
            }
        }
    }
    if (tr && pos_due) {
        next_pos = now + 1'000'000'000;
        c.x[0] = tr;
        call(c, g_main + kGetPosition);
        const float x = c.v[0].f32[0], y = c.v[1].f32[0], z = c.v[2].f32[0];
        static const std::string path = plat::data_root() + "/player_pos";
        if (FILE* f = plat::fopen_utf8(path, "wb")) {
            std::fprintf(f, "%.2f %.2f %.2f\n", x, y, z);
            std::fclose(f);
        }
    }
    std::memcpy(c.x, saved_x, sizeof saved_x);
    std::memcpy(c.v, saved_v, sizeof saved_v);
}

void add_marker(CPU& c) {
    const uint64_t data = c.x[2];
    if (data) {
        g_mark_x = ld<float>(data + 0x14), g_mark_y = ld<float>(data + 0x18);
        g_mark_pending = true;
        log("debug tp: map marker placed at %.2f %.2f", g_mark_x, g_mark_y);
    }
    g_add_marker(c);
}
void on_enable(CPU& c) {
    g_player = c.x[0];
    log("debug tp: player %llx (files player_pos / debug_tp in %s)", (unsigned long long)g_player, plat::data_root().c_str());
    g_on_enable(c);
}
void on_disable(CPU& c) {
    if (c.x[0] == g_player) g_player = 0;
    g_on_disable(c);
}
}  // namespace

void castlevania_debug_teleport_install() {
    if (!std::getenv("NX_DEBUG_TP") || !cv_build().known || cv_build().runtime_invoke != 0x54e570) return;  // v131072
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table || !m->table[kPlayerDebugOnEnable / 4] || !m->table[kPlayerDebugOnDisable / 4]) return;
    g_main = m->base;
    g_on_enable = hook_original(m, kPlayerDebugOnEnable, true), m->table[kPlayerDebugOnEnable / 4] = on_enable;
    g_on_disable = hook_original(m, kPlayerDebugOnDisable, true), m->table[kPlayerDebugOnDisable / 4] = on_disable;
    if (m->table[kAddMarker / 4]) g_add_marker = hook_original(m, kAddMarker, true), m->table[kAddMarker / 4] = add_marker;
    plat::set_input_tick(tick);
    log("debug tp: installed (NX_DEBUG_TP)");
}

}  // namespace nx
