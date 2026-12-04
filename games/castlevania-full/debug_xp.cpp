// NX_DEBUG_XP=1: experience on demand, for reproducing the level-up the same way in every test (the black screen at
// a level-up, 2026-12-03). <data root>/debug_xp holds "<id> <amount>"; a new id gives the player that much experience
// through the game's own ExperienceComponent.IncrementCurrentExperience(Entity, int), called from inside one of the
// component's own methods (the game thread, the component in a known state). v131072 only (dump.cs RVAs).
//
// ExperienceComponent (v131072): +0x38 linkedEntity; GetLevel main+0x1E05460, GetExperienceCurrent +0x1E054C0,
// GetExperienceMax +0x1E05520, IncrementCurrentExperience(Entity e, int amount) +0x1E04AA0.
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
constexpr uint64_t kGetLevel = 0x1E05460, kGetXpCurrent = 0x1E054C0, kGetXpMax = 0x1E05520, kIncrementXp = 0x1E04AA0;
Fn g_orig[3] = {};
uint64_t g_main = 0;

uint64_t g_component = 0;  // the player's ExperienceComponent, from its getters

void maybe_give(CPU& c, const char* via) {
    static uint64_t next_ns = 0;
    static std::string last_id;
    uint64_t now = plat::monotonic_ns();
    if (now < next_ns) return;
    next_ns = now + 200'000'000;
    static const std::string path = plat::data_root() + "/debug_xp";
    FILE* f = plat::fopen_utf8(path, "rb");
    if (!f) return;
    char id[64] = {};
    int amount = 0;
    int got = std::fscanf(f, "%63s %d", id, &amount);
    std::fclose(f);
    if (got != 2 || last_id == id || amount <= 0) return;
    last_id = id;
    uint64_t self = g_component;
    uint64_t entity = self ? ld<uint64_t>(self + 0x38) : 0;
    if (!entity) {
        log("debug xp: no linked entity on %llx", (unsigned long long)self);
        return;
    }
    uint64_t saved[31];
    std::memcpy(saved, c.x, sizeof saved);
    c.x[0] = self, c.x[1] = entity, c.x[2] = uint64_t(uint32_t(amount)), c.x[3] = 0;
    call(c, g_main + kIncrementXp);
    std::memcpy(c.x, saved, sizeof saved);
    log("debug xp: +%d experience to entity %llx (component %llx, from %s)", amount, (unsigned long long)entity,
        (unsigned long long)self, via);
}

template <int K>
void wrap(CPU& c) {
    static const char* names[] = {"GetLevel", "GetExperienceCurrent", "GetExperienceMax"};
    if (c.x[0] && !g_component) {
        g_component = c.x[0];
        log("debug xp: ExperienceComponent %llx (seen in %s)", (unsigned long long)g_component, names[K]);
    }
    g_orig[K](c);
}
// Every pad read (the game's thread, inside its input HLE): the file is looked at, the experience given there.
void tick() {
    if (!g_component || !self_thread()) return;
    maybe_give(current_cpu(), "the pad read");
}
}  // namespace

void castlevania_debug_xp_install() {
    if (!std::getenv("NX_DEBUG_XP") || !cv_build().known || cv_build().runtime_invoke != 0x54e570) return;  // v131072
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) return;
    g_main = m->base;
    const uint64_t offs[3] = {kGetLevel, kGetXpCurrent, kGetXpMax};
    const Fn fns[3] = {wrap<0>, wrap<1>, wrap<2>};
    int n = 0;
    for (int k = 0; k < 3; k++)
        if (m->table[offs[k] / 4]) g_orig[k] = hook_original(m, offs[k], true), m->table[offs[k] / 4] = fns[k], n++;
    plat::set_input_tick(tick);
    log("debug xp: %d ExperienceComponent getters wrapped (file %s/debug_xp: \"<id> <amount>\")", n, plat::data_root().c_str());
}

}  // namespace nx
