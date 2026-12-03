// NX_PROBE_HUD=1: logs the HUD components that feed the tarot card's shader (studying the white card, 2026-12-02).
// v131072 only (Il2CppDumper's dump.cs of the user's update): HUDGlobalNoise.Start / SetGobalNoise.
#include <cstdlib>
#include <mutex>
#include <set>
#include <string>
#include <tuple>

#include <nx/runtime.h>

#include "build.h"

namespace nx {

namespace {
constexpr uint64_t kNoiseStart = 0x1F50280, kSetGlobalNoise = 0x1F50290;
constexpr uint64_t kWeaponCardSet = 0x1EA6E50;  // InventoryItemDisplayWeaponCard.SetItemToDisplay(ItemData)
constexpr uint64_t kSlotSprites = 0x1EC1FC0;  // BaseArcanaSlotUIDisplay.UpdateArcanaIconAndFillSprite(Sprite, Sprite)
constexpr uint64_t kSlotFill = 0x1EC1E40;     // BaseArcanaSlotUIDisplay.UpdateFillAmount(float)
Fn g_start_orig = nullptr, g_set_orig = nullptr, g_card_orig = nullptr, g_sprites_orig = nullptr, g_fill_orig = nullptr;
void sprites_wrap(CPU& c) {
    uint64_t self = c.x[0], icon = c.x[1], fill = c.x[2];
    log("probe hud: ArcanaSlot.UpdateArcanaIconAndFillSprite this %llx icon %llx (native %llx) fill %llx (native %llx) "
        "materialBase %llx _fillMaterial %llx iconImage %llx fillImage %llx (lr %s)", (unsigned long long)self,
        (unsigned long long)icon, (unsigned long long)(icon ? ld<uint64_t>(icon + 0x10) : 0), (unsigned long long)fill,
        (unsigned long long)(fill ? ld<uint64_t>(fill + 0x10) : 0), (unsigned long long)ld<uint64_t>(self + 0x20),
        (unsigned long long)ld<uint64_t>(self + 0x40), (unsigned long long)ld<uint64_t>(self + 0x30),
        (unsigned long long)ld<uint64_t>(self + 0x38), describe(c.x[30]).c_str());
    g_sprites_orig(c);
}
constexpr uint64_t kReaderEnable = 0x1EC1810, kReaderTarget = 0x1EC18F0, kReaderUpdate = 0x1EC1C30;
Fn g_ren_orig = nullptr, g_rtg_orig = nullptr, g_rup_orig = nullptr;
void reader_log(const char* what, CPU& c) {
    uint64_t self = c.x[0];
    log("probe hud: ArcanaUIDataReader.%s this %llx variable %llx display %llx entity %llx inventory %llx item %llx "
        "(x1 %llx x2 %llx, lr %s)", what, (unsigned long long)self, (unsigned long long)ld<uint64_t>(self + 0x20),
        (unsigned long long)ld<uint64_t>(self + 0x28), (unsigned long long)ld<uint64_t>(self + 0x30),
        (unsigned long long)ld<uint64_t>(self + 0x38), (unsigned long long)ld<uint64_t>(self + 0x40),
        (unsigned long long)c.x[1], (unsigned long long)c.x[2], describe(c.x[30]).c_str());
}
void ren_wrap(CPU& c) { reader_log("OnEnable", c); g_ren_orig(c); }
void rtg_wrap(CPU& c) { reader_log("UpdateDataTarget", c); g_rtg_orig(c); }
void rup_wrap(CPU& c) {
    static int n = 0;
    if (n++ % 600 == 0) reader_log("Update", c);
    g_rup_orig(c);
}
// il2cpp_runtime_invoke(MethodInfo*, obj, params, exc): every distinct class::method once (MethodInfo: name +0x10,
// klass +0x18; Il2CppClass: name +0x10, namespace +0x18)
Fn g_inv_orig = nullptr;
std::string cstr_at(uint64_t p) {
    std::string r;
    for (int k = 0; p && k < 80; k++) {
        char ch = char(ld<uint8_t>(p + k));
        if (!ch) break;
        r += ch;
    }
    return r;
}
void inv_wrap(CPU& c) {
    static std::mutex m;
    static std::set<uint64_t> seen;
    uint64_t mi = c.x[0];
    bool fresh;
    {
        std::lock_guard lk(m);
        fresh = mi && seen.insert(mi).second;
    }
    if (fresh) {
        uint64_t klass = ld<uint64_t>(mi + 0x18);
        log("probe invoke: %s::%s", klass ? cstr_at(ld<uint64_t>(klass + 0x10)).c_str() : "?", cstr_at(ld<uint64_t>(mi + 0x10)).c_str());
    }
    g_inv_orig(c);
}
void fill_wrap(CPU& c) {
    static int n = 0;
    if (n++ % 300 == 0)
        log("probe hud: ArcanaSlot.UpdateFillAmount this %llx %.3f _fillMaterial %llx (#%d)", (unsigned long long)c.x[0],
            c.v[0].f32[0], (unsigned long long)ld<uint64_t>(c.x[0] + 0x40), n);
    g_fill_orig(c);
}
uint64_t g_main = 0;

void describe_noise(const char* what, CPU& c) {
    uint64_t self = c.x[0];
    uint64_t tex = self ? ld<uint64_t>(self + 0x20) : 0;
    uint64_t native = tex ? ld<uint64_t>(tex + 0x10) : 0;  // UnityEngine.Object.m_CachedPtr
    log("probe hud: HUDGlobalNoise.%s this %llx _noiseTex %llx (native %llx) strengthR %.3f strengthG %.3f (lr %s)", what,
        (unsigned long long)self, (unsigned long long)tex, (unsigned long long)native,
        self ? ld<float>(self + 0x38) : 0.0f, self ? ld<float>(self + 0x4c) : 0.0f, describe(c.x[30]).c_str());
}
void start_wrap(CPU& c) {
    describe_noise("Start", c);
    g_start_orig(c);
}
void card_wrap(CPU& c) {
    uint64_t self = c.x[0], item = c.x[1];
    uint64_t klass = item ? ld<uint64_t>(item) : 0;
    uint64_t name = klass ? ld<uint64_t>(klass + 0x10) : 0;  // Il2CppClass::name
    char cls[64] = "?";
    if (name)
        for (int k = 0; k < 63; k++)
            if (!(cls[k] = char(ld<uint8_t>(name + k)))) break;
    cls[63] = 0;
    uint64_t illus = item ? ld<uint64_t>(item + 0xC0) : 0;
    log("probe hud: WeaponCard.SetItemToDisplay this %llx item %llx (%s) weaponIllustration %llx (native %llx) defaultSprite %llx "
        "image %llx (lr %s)", (unsigned long long)self, (unsigned long long)item, cls, (unsigned long long)illus,
        (unsigned long long)(illus ? ld<uint64_t>(illus + 0x10) : 0), (unsigned long long)ld<uint64_t>(self + 0x58),
        (unsigned long long)ld<uint64_t>(self + 0x20), describe(c.x[30]).c_str());
    g_card_orig(c);
}
void set_wrap(CPU& c) {
    describe_noise("SetGobalNoise", c);
    g_set_orig(c);
}
}  // namespace

void castlevania_probe_hud_install() {
    if (!std::getenv("NX_PROBE_HUD") || !cv_build().known || cv_build().runtime_invoke != 0x54e570) return;  // v131072
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table || !m->table[kNoiseStart / 4] || !m->table[kSetGlobalNoise / 4] || !m->table[kWeaponCardSet / 4]) {
        log("probe hud: entries not in the table");
        return;
    }
    g_main = m->base;
    g_start_orig = hook_original(m, kNoiseStart, true), m->table[kNoiseStart / 4] = start_wrap;
    g_set_orig = hook_original(m, kSetGlobalNoise, true), m->table[kSetGlobalNoise / 4] = set_wrap;
    g_card_orig = hook_original(m, kWeaponCardSet, true), m->table[kWeaponCardSet / 4] = card_wrap;
    if (m->table[kSlotSprites / 4]) g_sprites_orig = hook_original(m, kSlotSprites, true), m->table[kSlotSprites / 4] = sprites_wrap;
    for (auto [off, orig, fn] : {std::tuple{kReaderEnable, &g_ren_orig, ren_wrap}, std::tuple{kReaderTarget, &g_rtg_orig, rtg_wrap},
                                 std::tuple{kReaderUpdate, &g_rup_orig, rup_wrap}})
        if (m->table[off / 4]) *orig = hook_original(m, off, true), m->table[off / 4] = fn;
    if (std::getenv("NX_PROBE_INVOKE")) {
        uint64_t w = find_symbol("il2cpp_runtime_invoke");
        uint64_t off = w ? w - m->base : 0x54e570;
        log("probe invoke: il2cpp_runtime_invoke at %s", w ? describe(w).c_str() : "(no symbol: Runtime::Invoke)");
        if (m->table[off / 4]) g_inv_orig = hook_original(m, off, true), m->table[off / 4] = inv_wrap;
    }
    if (m->table[kSlotFill / 4]) g_fill_orig = hook_original(m, kSlotFill, true), m->table[kSlotFill / 4] = fill_wrap;
    log("probe hud: HUDGlobalNoise.Start / SetGobalNoise, WeaponCard.SetItemToDisplay wrapped");
}

}  // namespace nx
