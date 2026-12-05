// NX_PROBE_DEBUG=1: are the game's developer tools (FreeCameraDebug, GameplayDebug, TeleportationDebug,
// PlayerDebugState) present in the release build? Logs each one's Start/OnEnable when Unity calls it (2026-12-04:
// looking for the free camera / flying mode / teleport, to move the player anywhere for tests). v131072 only.
#include <array>
#include <cstdlib>
#include <utility>

#include <nx/runtime.h>

#include "build.h"

namespace nx {
namespace {
struct Hook { uint64_t off; const char* name; };
constexpr Hook kHooks[] = {
    {0x1CB6780, "FreeCameraDebug.Start"},   {0x1CB69B0, "FreeCameraDebug.OnEnable"},
    {0x1CB7690, "FreeCameraDebug.Update"},  {0x1CB7960, "GameplayDebug.Start"},
    {0x1CB8BB0, "GameplayDebug.Update"},    {0x1CBD020, "TeleportationDebug.Start"},
    {0x1BDC190, "PlayerDebugState.OnEnable"},
};
constexpr int kCount = int(sizeof kHooks / sizeof kHooks[0]);
Fn g_orig[kCount] = {};
int g_seen[kCount] = {};
template <int K>
void wrap(CPU& c) {
    if (g_seen[K]++ < 3) log("debugtools: %s this %llx (lr %s)", kHooks[K].name, (unsigned long long)c.x[0], describe(c.x[30]).c_str());
    g_orig[K](c);
}
template <int... K>
constexpr auto make_fns(std::integer_sequence<int, K...>) { return std::array<Fn, sizeof...(K)>{wrap<K>...}; }
}  // namespace

void castlevania_probe_debugtools_install() {
    if (!std::getenv("NX_PROBE_DEBUG") || !cv_build().known || cv_build().runtime_invoke != 0x54e570) return;
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) return;
    static const auto fns = make_fns(std::make_integer_sequence<int, kCount>{});
    int n = 0;
    for (int k = 0; k < kCount; k++)
        if (m->table[kHooks[k].off / 4]) g_orig[k] = hook_original(m, kHooks[k].off, true), m->table[kHooks[k].off / 4] = fns[k], n++;
    log("debugtools: %d of %d developer-tool methods watched", n, kCount);
}
}  // namespace nx
