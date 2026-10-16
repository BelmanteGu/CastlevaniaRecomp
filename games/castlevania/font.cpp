// The game's own text font (the PC one) instead of the Switch build's Noto Sans. NX_SWITCH_FONT=1 keeps the Switch's.
// Demo copy of games/castlevania-full/font.cpp (same code; the coroutine is <OnSelectedLocaleChanged>d__2::MoveNext,
// main+0x1d303a8 / 0x1d30578, 2 call sites). The full game's addresses are quoted below.
//
// Every TextMeshPro text in the game uses TMP_Settings' default font, BaseFont (an empty placeholder), and the glyphs
// come from the one fallback the game puts there when the text language is chosen:
// <OnSelectedLocaleChanged>d__3::MoveNext (TextLocaleEnumSetting, main+0x1d334b0) loads the locale's font by its
// Addressables reference, LocaleEnumSettingOption.fontRef (+0x20) or, when PlatformPolicy.IsRuntimePlatformSwitch()
// (main+0x1f60790: Application.platform == Switch, 32), switchFontRef (+0x28), and makes it
// TMP_Settings.fallbackFontAssets[0]. The data (afm_scenes_scenes_settings bundle, LanguageSettings._language):
//
//   locale (text)                  fontRef (PC, consoles)          switchFontRef (Switch)
//   en, fr, de, it, es, pt-BR      LatinFont (IM FELL Great Primer) NotoSans_Latin
//   ru                             CyrillicFont (Bona Nova SC)     NotoSans_Cyrillic
//   ja                             JapaneseFont (DFG GabiMincho W7) NotoSans_Japanese
//   ko                             KoreanFont (WKT Myongjo)        NotoSans_Korean
//   zh-CN / zh-TW                  ZCOOL XiaoWei / LXGW WenKai TC  NotoSans_ChineseSimplified / _ChineseTrad
//
// So the Switch game itself draws its text in Noto Sans (we were faithful); the PC game (and the look the user
// knows) is the serif. Both fonts are full SDF atlases in the game's own bundles (fonts-*), so nothing else changes.
//
// How: IsRuntimePlatformSwitch is only called from that coroutine (3 call sites, all in MoveNext), and it asks
// UnityEngine.Application::get_platform (main+0x4dec200), IL2CPP's icall wrapper: it loads the native from a cache
// slot (adrp x19 / ldr x0, [x19, #off]), resolves it by name (adrp x0 / add x0, #off; bl il2cpp_codegen_resolve_icall)
// when the slot is 0, and tail-calls "br x0", which reaches nx::call. Before nnMain the slot gets our thunk: it calls
// the real native (resolved on the first call) and, only when the return address is the one inside
// IsRuntimePlatformSwitch, answers WindowsPlayer instead of Switch. Every other platform query (input, saves, the
// game's other PlatformPolicy checks) keeps the Switch. Everything is decoded and checked first (the name string, the
// bl to the wrapper and the "cmp w0, #0x20" after it), so a different build refuses instead of patching the wrong
// thing. docs/castlevania/studies/font-1510.md.
#include <cstdint>
#include <cstdlib>
#include <cstring>

#include <nx/runtime.h>

namespace nx {
namespace {

// The full game (games/castlevania-full/font.cpp: 0x4dec200, 0x1f60790) differs only here.
constexpr uint64_t kGetPlatform = 0x4dd0340;              // UnityEngine.Application::get_platform (icall wrapper)
constexpr uint64_t kIsRuntimePlatformSwitch = 0x1f5da70;  // PlatformPolicy::IsRuntimePlatformSwitch
constexpr const char kIcallName[] = "UnityEngine.Application::get_platform()";
constexpr uint64_t kSwitch = 32, kWindowsPlayer = 2;  // UnityEngine.RuntimePlatform

uint64_t g_slot = 0, g_name = 0, g_resolve = 0, g_native = 0, g_switch_ret = 0;

uint64_t adrp_page(uint64_t pc, uint32_t w) {
    int64_t imm = int64_t(((w >> 5) & 0x7ffff) << 2 | ((w >> 29) & 3));
    if (imm & (1 << 20)) imm -= 1 << 21;
    return (pc & ~0xfffull) + uint64_t(imm << 12);
}

uint64_t bl_target(uint64_t pc, uint32_t w) {
    int64_t imm = int64_t(w & 0x3ffffff);
    if (imm & (1 << 25)) imm -= 1 << 26;
    return pc + uint64_t(imm * 4);
}

// adrp xA / ldr x0, [xA, #imm] (the cache slot); adrp x0 / add x0, x0, #imm (the name); bl (the resolver).
bool decode_wrapper(uint64_t fn) {
    uint64_t page[32] = {};
    for (int k = 0; k < 16; k++) {
        uint64_t pc = fn + uint64_t(k) * 4;
        uint32_t w = ld<uint32_t>(pc);
        if ((w & 0x9f000000u) == 0x90000000u) {  // adrp
            page[w & 31] = adrp_page(pc, w);
        } else if ((w & 0xffc00000u) == 0xf9400000u && (w & 31) == 0 && page[(w >> 5) & 31] && !g_slot) {
            g_slot = page[(w >> 5) & 31] + uint64_t((w >> 10) & 0xfff) * 8;  // ldr x0, [xA, #imm]
        } else if ((w & 0xffc00000u) == 0x91000000u && (w & 31) == 0 && ((w >> 5) & 31) == 0 && page[0]) {
            g_name = page[0] + uint64_t((w >> 10) & 0xfff);  // add x0, x0, #imm
        } else if ((w & 0xfc000000u) == 0x94000000u && !g_resolve) {  // bl
            g_resolve = bl_target(pc, w);
        }
    }
    return g_slot && g_name && g_resolve &&
           std::memcmp(reinterpret_cast<const void*>(g_name), kIcallName, sizeof kIcallName) == 0;
}

// IsRuntimePlatformSwitch: "bl get_platform" then "cmp w0, #0x20" within its first 32 instructions.
uint64_t find_switch_return(uint64_t fn, uint64_t wrapper) {
    for (int k = 0; k < 32; k++) {
        uint64_t pc = fn + uint64_t(k) * 4;
        uint32_t w = ld<uint32_t>(pc);
        if ((w & 0xfc000000u) == 0x94000000u && bl_target(pc, w) == wrapper) {
            for (int j = 1; j < 4; j++)
                if (ld<uint32_t>(pc + uint64_t(j) * 4) == 0x7100801fu) return pc + 4;  // cmp w0, #0x20
            return 0;
        }
    }
    return 0;
}

// The wrapper's "br x0": no arguments, the RuntimePlatform in w0.
void get_platform(CPU& c) {
    const uint64_t lr = c.x[30];
    if (!g_native) {
        c.x[0] = g_name;
        call(c, g_resolve);  // il2cpp_codegen_resolve_icall: the native getter
        g_native = c.x[0];
        log("font: get_platform native at %s", describe(g_native).c_str());
        if (!g_native) return;
    }
    call(c, g_native);
    if (lr == g_switch_ret && c.x[0] == kSwitch) {
        static int logged = 0;
        if (logged++ < 4) log("font: locale font asked; IsRuntimePlatformSwitch answered false (fontRef, the PC font)");
        c.x[0] = kWindowsPlayer;
    }
}

}  // namespace

// From game::after_init: main is loaded, IL2CPP not started (the slot is still 0).
void castlevania_font_install() {
    if (const char* e = std::getenv("NX_SWITCH_FONT"); e && e[0] && e[0] != '0') {
        log("font: NX_SWITCH_FONT set, the Switch's Noto Sans stays");
        return;
    }
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m) {
        log("font: main not found, the Switch font stays");
        return;
    }
    if (!decode_wrapper(m->base + kGetPlatform) || ld<uint64_t>(g_slot) != 0) {
        log("font: main+%llx is not the get_platform wrapper this build expects, NOT installed",
            (unsigned long long)kGetPlatform);
        return;
    }
    g_switch_ret = find_switch_return(m->base + kIsRuntimePlatformSwitch, m->base + kGetPlatform);
    if (!g_switch_ret) {
        log("font: main+%llx is not IsRuntimePlatformSwitch, NOT installed", (unsigned long long)kIsRuntimePlatformSwitch);
        return;
    }
    st<uint64_t>(g_slot, hle_address_or("castlevania_get_platform", get_platform));
    log("font: the locale font is the PC one (fontRef), not the Switch's Noto Sans (icall slot main+%llx, return %s)",
        (unsigned long long)(g_slot - m->base), describe(g_switch_ret).c_str());
}

}  // namespace nx
