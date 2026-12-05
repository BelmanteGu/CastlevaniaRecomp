// NX_TRACE_FILE=<file>: logs the first calls of each listed method that goes through the function table (up to 256
// lines of "<main offset hex> <name>"; '#' comments). For finding which of a class's methods can be hooked here: the
// recompiled code calls many of them directly, out of the table's reach (2026-12-04, the map marker teleport).
#include <array>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <utility>

#include <nx/runtime.h>

#include "platform.h"

namespace nx {
namespace {
constexpr int kMax = 256;
Fn g_orig[kMax] = {};
std::string g_name[kMax];
int g_calls[kMax] = {};
template <int K>
void wrap(CPU& c) {
    if (g_calls[K]++ < 4)
        log("trace: %s (x0 %llx x1 %llx s0 %.3f s1 %.3f, lr %s)", g_name[K].c_str(), (unsigned long long)c.x[0],
            (unsigned long long)c.x[1], c.v[0].f32[0], c.v[1].f32[0], describe(c.x[30]).c_str());
    g_orig[K](c);
}
template <int... K>
constexpr auto make_fns(std::integer_sequence<int, K...>) { return std::array<Fn, sizeof...(K)>{wrap<K>...}; }
}  // namespace

void castlevania_probe_trace_install() {
    const char* path = std::getenv("NX_TRACE_FILE");
    if (!path) return;
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    FILE* f = plat::fopen_utf8(path, "rb");
    if (!m || !m->table || !f) return;
    static const auto fns = make_fns(std::make_integer_sequence<int, kMax>{});
    char line[512];
    int n = 0, hooked = 0;
    while (n < kMax && std::fgets(line, sizeof line, f)) {
        unsigned long long off = 0;
        char name[400] = {};
        if (line[0] == '#' || std::sscanf(line, "%llx %399[^\n]", &off, name) < 1) continue;
        if (!off || off % 4 || !m->table[off / 4]) continue;
        g_name[n] = name;
        g_orig[n] = hook_original(m, off, true), m->table[off / 4] = fns[n];
        n++, hooked++;
    }
    std::fclose(f);
    log("trace: %d methods traced (%s)", hooked, path);
}
}  // namespace nx
