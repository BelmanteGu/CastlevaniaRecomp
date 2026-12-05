// NX_PROBE_ACH=1: the game's achievement system in the log (studying it for Station-Z's achievements, 2026-12-04):
// which IAchievementService the Switch build uses (Dummy / Local / Platform), each Achievement's name and ID as it is
// initialised, and every unlock and increment. v131072 only (dump.cs RVAs).
//
// Achievement (ScriptableObject): ID +0x18, IsUnlocked +0x3D, IsPlatinumAchievement +0x3E, isIncrementing +0x28.
#include <array>
#include <cstdlib>
#include <cstring>
#include <string>
#include <utility>

#include <nx/runtime.h>

#include "build.h"
#include "platform.h"

namespace nx {

namespace {
constexpr uint64_t kObjectGetName = 0x4DE3010;  // UnityEngine.Object.get_name
struct Hook {
    uint64_t off;
    const char* name;
    int kind;  // 0 achievement (this), 1 service with an int index in x1, 2 service Init, 3 Increment (x1 = struct ptr?), 4 plain
};
constexpr Hook kHooks[] = {
    {0x1B4D890, "Achievement.Init", 0},
    {0x1B4EAA0, "Achievement.Unlock", 0},
    {0x1B4D900, "Achievement.Reset", 0},
    {0x1DF79F0, "DummyAchievementService.Init", 2},
    {0x1DF7A20, "DummyAchievementService.Unlock", 1},
    {0x1DF7A30, "DummyAchievementService.Increment", 3},
    {0x1DF7A50, "LocalAchievementService.Init", 2},
    {0x1DF7B30, "LocalAchievementService.Unlock", 1},
    {0x1DF7BF0, "LocalAchievementService.Increment", 3},
    {0x1DF7B20, "LocalAchievementService.IsUnlocked", 1},
    {0x1DF8070, "PlatformAchievementService.Init", 2},
    {0x1DF8600, "PlatformAchievementService.Unlock", 1},
    {0x1DF7EC0, "PlatformAchievementService.Increment", 3},
    {0x1DF82A0, "PlatformAchievementService.IsUnlocked", 1},
    {0x1B4F5E0, "AchievementTracker.InitAchievements", 4},
    {0x1B4F840, "AchievementTracker.OnAchievementUnlocked", 4},
    };
constexpr int kCount = int(sizeof kHooks / sizeof kHooks[0]);
Fn g_orig[kCount] = {};
uint64_t g_main = 0;

std::string managed_string(uint64_t s) {  // Il2CppString: length +0x10, UTF-16 from +0x14
    if (!s) return "(null)";
    int32_t n = ld<int32_t>(s + 0x10);
    std::string r;
    for (int32_t k = 0; k < n && k < 120; k++) {
        uint16_t ch = ld<uint16_t>(s + 0x14 + 2 * uint64_t(k));
        r += ch < 0x80 ? char(ch) : '?';
    }
    return r;
}
std::string object_name(CPU& c, uint64_t obj) {
    if (!obj) return "(null)";
    uint64_t saved[31];
    std::memcpy(saved, c.x, sizeof saved);
    c.x[0] = obj, c.x[1] = 0;
    call(c, g_main + kObjectGetName);
    uint64_t s = c.x[0];
    std::memcpy(c.x, saved, sizeof saved);
    return managed_string(s);
}
std::string class_of(uint64_t obj) {
    uint64_t klass = obj ? ld<uint64_t>(obj) : 0;
    uint64_t name = klass ? ld<uint64_t>(klass + 0x10) : 0;
    std::string r;
    for (int k = 0; name && k < 64; k++) {
        char ch = char(ld<uint8_t>(name + k));
        if (!ch) break;
        r += ch;
    }
    return r;
}
// AchievementsData: AchievementsIds +0x18 (AchievementID[]: type +0, stringId +8, intId +0x10; 0x18 each), MaxValues +0x20.
void log_data(uint64_t data) {
    if (!data) return log("ach:   data (null)");
    uint64_t ids = ld<uint64_t>(data + 0x18), maxes = ld<uint64_t>(data + 0x20);
    uint64_t n = ids ? ld<uint64_t>(ids + 0x18) : 0;
    log("ach:   data %llx: %llu ids", (unsigned long long)data, (unsigned long long)n);
    for (uint64_t k = 0; k < n && k < 200; k++) {
        uint64_t e = ids + 0x20 + k * 0x18;
        int32_t mx = maxes && k < ld<uint64_t>(maxes + 0x18) ? ld<int32_t>(maxes + 0x20 + 4 * k) : -1;
        log("ach:   id[%llu] type %d string '%s' int %d max %d", (unsigned long long)k, ld<int32_t>(e),
            managed_string(ld<uint64_t>(e + 8)).c_str(), ld<int32_t>(e + 0x10), mx);
    }
}

uint64_t g_data = 0;  // the AchievementsData the service was given
void dump_tracker(CPU& c, uint64_t tr) {
    uint64_t list = ld<uint64_t>(tr + 0x20);  // List<Achievement>: _items +0x10, _size +0x18
    uint64_t items = list ? ld<uint64_t>(list + 0x10) : 0;
    int32_t n = list ? ld<int32_t>(list + 0x18) : 0;
    log("ach: tracker %llx: %d achievements; data %llx, Steam data %llx", (unsigned long long)tr, n,
        (unsigned long long)ld<uint64_t>(tr + 0x30), (unsigned long long)ld<uint64_t>(tr + 0x38));
    for (int32_t k = 0; k < n && k < 200; k++) {
        uint64_t a = ld<uint64_t>(items + 0x20 + 8 * uint64_t(k));
        if (!a) continue;
        log("ach:   [%d] '%s' id %d unlocked %d platinum %d incrementing %d progress %.3f", k, object_name(c, a).c_str(),
            ld<int32_t>(a + 0x18), ld<uint8_t>(a + 0x3D), ld<uint8_t>(a + 0x3E), ld<uint8_t>(a + 0x28), ld<float>(a + 0x38));
    }
    log("ach: Steam data:");
    log_data(ld<uint64_t>(tr + 0x38));
}
// The AchievementTracker is the object whose +0x30 holds the data the service got: looked for in the heap regions.
void find_tracker(CPU& c) {
    static bool done = false;
    if (done || !g_data) return;
    done = true;
    int seen = 0;
    for (uint64_t a = 0x4000000000ull; a < 0x8000000000ull;) {
        VmInfo v = vm_query(a);
        uint64_t end = v.addr + v.size;
        if (end <= a) break;
        if (v.state != kMemFree && (v.perm & 1) && v.size < (8ull << 30))
            for (uint64_t p = v.addr; p + 8 <= end; p += 8)
                if (ld<uint64_t>(p) == g_data && p >= v.addr + 0x30 && class_of(p - 0x30) == "AchievementTracker") {
                    dump_tracker(c, p - 0x30);
                    seen++;
                }
        a = end;
    }
    log("ach: %d tracker(s) found", seen);
}

template <int K>
void wrap(CPU& c) {
    const Hook& h = kHooks[K];
    const uint64_t self = c.x[0];
    switch (h.kind) {
    case 0:
        log("ach: %s '%s' id %d unlocked %d platinum %d incrementing %d", h.name, object_name(c, self).c_str(),
            ld<int32_t>(self + 0x18), ld<uint8_t>(self + 0x3D), ld<uint8_t>(self + 0x3E), ld<uint8_t>(self + 0x28));
        break;
    case 1:
        log("ach: %s (%s) index %d", h.name, class_of(self).c_str(), int32_t(c.x[1]));
        if (std::strstr(h.name, "Unlock") && !std::strstr(h.name, "IsUnlocked")) find_tracker(c);
        break;
    case 2:
        log("ach: %s (%s)", h.name, class_of(self).c_str());
        log_data(c.x[1]);
        g_data = c.x[1];
        break;
    case 3: log("ach: %s (%s) x1 %llx x2 %llx", h.name, class_of(self).c_str(), (unsigned long long)c.x[1], (unsigned long long)c.x[2]); break;
    default: log("ach: %s %llx (lr %s)", h.name, (unsigned long long)self, describe(c.x[30]).c_str()); break;
    }
    g_orig[K](c);
}
template <int... K>
constexpr auto make_fns(std::integer_sequence<int, K...>) {
    return std::array<Fn, sizeof...(K)>{wrap<K>...};
}
}  // namespace

void castlevania_probe_achievements_install() {
    if (!std::getenv("NX_PROBE_ACH") || !cv_build().known || cv_build().runtime_invoke != 0x54e570) return;  // v131072
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) return;
    g_main = m->base;
    static const auto fns = make_fns(std::make_integer_sequence<int, kCount>{});
    int n = 0;
    for (int k = 0; k < kCount; k++)
        if (m->table[kHooks[k].off / 4]) g_orig[k] = hook_original(m, kHooks[k].off, true), m->table[kHooks[k].off / 4] = fns[k], n++;
    log("ach: %d of %d achievement methods logged", n, kCount);
}

}  // namespace nx
