// Widescreen for the full game (0100BA4026E94000): games/castlevania/display_size.cpp (the demo) with this build's main
// addresses, each found by code shape (private/castlevania-full/find_equiv.py, one hit each, then the call sites
// compared instruction by instruction; docs/castlevania/studies/widescreen-1510.md has the table). The comments name
// the demo's addresses; this build's are in the constants below (demo + 0x3340 for every piece but the global).
//
// Widescreen: the game at another display size than 16:9 (docs/castlevania/studies/widescreen-1510.md, the original
// port's design in widescreen-0610.md). The Unity-Switch player never asks the system for the display size: four fixed
// or derived sizes say 1920x1080 and each one is answered here:
//
//   1. the size table main+0xD37234(int* w, int* h) (1280x720 / 1920x1080 from immediates, called with direct bl from
//      device creation, the startup resolution list and the operation-mode handlers): --hook-wrap, the original runs
//      and the ints it wrote are mapped;
//   2. the window textures and their depth: Unity's window setup builds them with nvnTextureBuilderSetSize2D(b, 0x780,
//      0x438) from immediates (return addresses main+0xD4C768 colour, +0xD4C800 depth, +0xD4C9CC the colour of the
//      rebuild path); only those three calls are rewritten (by return address), so no other 1920x1080 texture or
//      render target is touched;
//   3. the backbuffer RenderSurface: device vtable slot +0x408 (main+0xBC37FC, in three device vtables) called from
//      main+0xD37340 with 0x780 x 0x438 immediates (return address main+0xD373C0); its function-table entry is wrapped
//      and only that call is changed;
//   4. the size getters of the screen object (vtable +0xb0 / +0xb8 = main+0xCA6BFC / +0xCA6C04, each in that one
//      vtable only; they read object+0xc0 / +0xc4): Screen.SetResolution (main+0xCA6A74) clamps the size it stores to
//      1920x1080 and the resize check main+0xD4C344 takes the getters' answers as the backbuffer size and the window
//      crop. Function-table entries wrapped.
//
// Every 16:9 size the game names is mapped: 1920x1080 -> W x H, other 16:9 sizes (1280x720 handheld) scaled by the
// same factors (W/1920, H/1080), or, with NX_RENDER_HEIGHT, all of them to the one target; other shapes are left alone.
//
// NX_DISPLAY_RES (PC: the variable; Android: display_res= in config.txt, the variable wins):
//   <w>x<h>  that size (e.g. 2340x1080 for a Galaxy S23, 2560x1080 for 21:9);
//   auto     1080 high, as wide as the screen's aspect (Android: the display; PC: the window, NX_RESOLUTION) between
//            16:9 and 32:9; a 16:9 or narrower screen keeps 1920x1080;
//   off      nothing changes (16:9, the Switch picture).
// Default: auto on Android (like the original port), off on PC until verified there.
//
// NX_RENDER_HEIGHT (Android: render_height= in config.txt, the launcher's "Internal resolution"): the target's height in
// lines, 360..2160, the width following the aspect above (off: 16:9). With it set, every 16:9 size the game names
// (1920x1080 docked, 1280x720 handheld) becomes that one target, so the frame no longer depends on the operation mode.
// Unset (the default until tested, docs/castlevania/studies/resolution-aa-1610.md): as before, 1920x1080 -> W x H and
// other 16:9 sizes scaled by the same factors (the phone in handheld: 1560x720, scene 1092x504 at the game's 0.7).
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <initializer_list>
#include <string>

#include <nx/runtime.h>

#include "platform.h"

#include "build.h"

namespace nx {
bool castlevania_size_table_wrapped();  // below
namespace nvn {
uint64_t real_proc(CPU& c, const char* name);  // runtime/src/nvn/nvn_trace.cpp
uint64_t guest_call(CPU& c, uint64_t fn, std::initializer_list<uint64_t> args);  // registers restored after
}

namespace {

// The full game's main (demo: 0xD37234, 0xBC37FC / 0xD373C0, 0xCA6BFC / 0xCA6C04, 0x724B3C0, 0xD4C768 / 0xD4C800 /
// 0xD4C9CC).
#define kSizeTable (cv_build().size_table)  // build.h: per update
#define kSurfaceCreate (cv_build().surface_create)
#define kSurfaceLr (cv_build().surface_lr)
#define kGetWidth (cv_build().get_width)
#define kGetHeight (cv_build().get_height)
constexpr uint64_t kFieldW = 0xc0, kFieldH = 0xc4;
#define kScreenObject (cv_build().screen_object)  // the global main+0x86E460 returns (for the log)
#define kWindowTextureLr (cv_build().window_texture_lr)

struct Target {
    bool on = false;
    bool fixed = false;  // NX_RENDER_HEIGHT: every 16:9 size to w x h (else scaled from 1920x1080)
    uint32_t w = 1920, h = 1080;
};

uint64_t g_main = 0;
Fn g_surface_orig = nullptr, g_get_w_orig = nullptr, g_get_h_orig = nullptr;

uint32_t even(double v) { return uint32_t(std::lround(v / 2) * 2); }

// The value from the variable, else the Android config key.
std::string requested() {
    if (const char* e = std::getenv("NX_DISPLAY_RES")) return e;
    std::string s = plat::setting("display_res");
    if (!s.empty()) return s;
#if defined(__ANDROID__)
    return "auto";
#else
    return "off";
#endif
}

// NX_RENDER_HEIGHT / render_height (0: unset or not understood).
uint32_t render_height() {
    std::string v;
    if (const char* e = std::getenv("NX_RENDER_HEIGHT")) v = e;
    else v = plat::setting("render_height");
    if (v.empty()) return 0;
    unsigned h = 0;
    if (std::sscanf(v.c_str(), "%u", &h) != 1 || h < 144 || h > 2160) {
        log("display size: render_height '%s' not in 144..2160, ignored", v.c_str());
        return 0;
    }
    return h & ~1u;
}

// The aspect of what the picture is shown on (0 when unknown).
double screen_aspect() {
    uint32_t w = 0, h = 0;
#if defined(__ANDROID__)
    plat::screen_size(w, h);
#else
    plat::window_size(w, h);  // 0x0 before the window exists
    if (!w || !h) {
        std::string r = plat::setting("resolution");  // the size the window is created at
        unsigned a = 0, b = 0;
        if (!r.empty() && std::sscanf(r.c_str(), "%ux%u", &a, &b) == 2) w = a, h = b;
    }
#endif
    return w && h ? double(w) / double(h) : 0;
}

// Resolved at the first hook call (on Android the window may not exist at after_init).
const Target& target() {
    static const Target t = [] {
        Target r;
        std::string v = requested();
        const uint32_t rh = render_height();
        unsigned w = 0, h = 0;
        double aspect = 16.0 / 9;
        uint32_t height = rh ? rh : 1080;
        bool asked = rh != 0;
        if (v == "auto") {
            double a = screen_aspect();
            if (a > 16.0 / 9 + 0.01) aspect = std::min(a, 32.0 / 9), asked = true;
            log("display size: auto, screen aspect %.4f", a);
        } else if (std::sscanf(v.c_str(), "%ux%u", &w, &h) == 2 && w >= 320 && h >= 240 && w <= 8192 && h <= 4320) {
            aspect = double(w) / h;
            if (!rh) height = h;
            asked = true;
            if (aspect < 16.0 / 9 - 0.01)
                log("display size: %ux%u is narrower than 16:9; the game frames for 16:9 (Hor+ untested below it)", w, h);
        } else if (v != "off" && v != "0" && !v.empty()) {
            log("display size: NX_DISPLAY_RES=%s not understood (<w>x<h>, auto, off): 16:9", v.c_str());
        }
        if (asked) {
            r.on = true, r.fixed = rh != 0, r.h = height & ~1u, r.w = even(height * aspect);
            if (w && h && !rh) r.w = w & ~1u;  // an exact size as given
            if (!r.fixed && r.w == 1920 && r.h == 1080) r.on = false;
        }
        log("display size: target %ux%u (%s, height %s)%s", r.w, r.h, v.c_str(),
            rh ? "render_height" : "default", r.on ? "" : ": off, the game's own sizes");
        return r;
    }();
    return t;
}

// A 16:9 size the game named, mapped to the target; anything else unchanged.
bool map_size(uint32_t& w, uint32_t& h) {
    const Target& t = target();
    if (!t.on || !w || !h || uint64_t(w) * 9 != uint64_t(h) * 16) return false;
    uint32_t nw = t.fixed ? t.w : even(double(w) * t.w / 1920), nh = t.fixed ? t.h : even(double(h) * t.h / 1080);
    if (nw == w && nh == h) return false;
    w = nw, h = nh;
    return true;
}

bool limited_log(std::atomic<int>& n, int max = 8) { return n.fetch_add(1) < max; }

// 3. RenderSurface* CreateRenderSurface(device, x1, w2 = width, w3 = height, ...) (device vtable +0x408).
void surface_create(CPU& c) {
    if (c.x[30] == g_main + kSurfaceLr && uint32_t(c.x[2]) == 0x780 && uint32_t(c.x[3]) == 0x438) {
        uint32_t w = 0x780, h = 0x438;
        if (map_size(w, h)) {
            log("display size: backbuffer RenderSurface 1920x1080 -> %ux%u", w, h);
            c.x[2] = w, c.x[3] = h;
        }
    }
    g_surface_orig(c);
}

// 4. int GetWidth(screen) / int GetHeight(screen): object+0xc0 / +0xc4, mapped as a pair.
void size_getter(CPU& c, Fn orig, bool width) {
    static std::atomic<int> logged{0};
    const uint64_t obj = c.x[0];
    orig(c);
    if (obj < 0x100000000ull) return;
    uint32_t w = ld<uint32_t>(obj + kFieldW), h = ld<uint32_t>(obj + kFieldH);
    uint32_t answered = uint32_t(c.x[0]);
    if (answered != (width ? w : h) || !map_size(w, h)) return;
    uint32_t v = width ? w : h;
    if (limited_log(logged))
        log("display size: object+0x%s (%s) answered %u, replaced by %u", width ? "b0" : "b8", width ? "width" : "height",
            answered, v);
    c.x[0] = v;
}
void get_width(CPU& c) { size_getter(c, g_get_w_orig, true); }
void get_height(CPU& c) { size_getter(c, g_get_h_orig, false); }

// 2. void nvnTextureBuilderSetSize2D(NVNtextureBuilder*, int w, int h): the window textures only.
void texture_builder_set_size_2d(CPU& c) {
    static std::atomic<int> rewritten{0}, others{0};
    static const char* dbg = std::getenv("NX_TRACE_SIZE2D");  // debugging: <w>x<h> logs who asks for that size
    static unsigned dw = 0, dh = 0;
    static std::atomic<int> dn{0};
    if (dbg && !dw) std::sscanf(dbg, "%ux%u", &dw, &dh);
    if (dbg && uint32_t(c.x[1]) == dw && uint32_t(c.x[2]) == dh && dn++ < 12)
        log("display size: texture builder %ux%u from lr %s", dw, dh, describe(c.x[30]).c_str());
    static const uint64_t real = nvn::real_proc(c, "nvnTextureBuilderSetSize2D");
    if (uint32_t(c.x[1]) == 1920 && uint32_t(c.x[2]) == 1080 && target().on) {
        bool window = false;
        for (uint64_t lr : kWindowTextureLr) window |= g_main && c.x[30] == g_main + lr;
        uint32_t w = 1920, h = 1080;
        if (window && map_size(w, h)) {
            if (limited_log(rewritten))
                log("display size: texture builder %llx 1920x1080 -> %ux%u", (unsigned long long)c.x[0], w, h);
            c.x[1] = w, c.x[2] = h;
        } else if (!window && limited_log(others, 4)) {
            log("display size: texture builder %llx 1920x1080 left alone (lr %s, not a window texture)",
                (unsigned long long)c.x[0], describe(c.x[30]).c_str());
        }
    }
    if (!real) fatal("display size: the SDK driver has no nvnTextureBuilderSetSize2D");
    nvn::guest_call(c, real, {c.x[0], c.x[1], c.x[2]});
}

// Wraps main's function-table entry `off` (true when done).
bool wrap(const LoadedModule* m, uint64_t off, Fn with, Fn& orig, const char* what) {
    Fn& slot = m->table[off / 4];
    if (!slot) {
        log("display size: %s main+0x%llx not in the function table; not wrapped", what, (unsigned long long)off);
        return false;
    }
    orig = hook_original(m, off);
    slot = with;
    return true;
}

}  // namespace

NX_HLE("nvnTextureBuilderSetSize2D", texture_builder_set_size_2d);

// From game::after_init: the function table exists by then. The size is resolved at the first hook call.
void castlevania_display_size_install() {
    if (!cv_build().known) {
        log("display size: unknown update of the game, NOT installed");
        return;
    }
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) {
        log("display size: main table not found, nothing hooked");
        return;
    }
    g_main = m->base;
    std::string v = requested();
    if ((v == "off" || v == "0" || v.empty()) && !render_height()) {
        log("display size: off (16:9; NX_DISPLAY_RES=<w>x<h> or auto for another aspect, NX_RENDER_HEIGHT for the height)");
        return;
    }
    bool s = wrap(m, kSurfaceCreate, surface_create, g_surface_orig, "RenderSurface (device vtable +0x408)");
    bool gw = wrap(m, kGetWidth, get_width, g_get_w_orig, "width getter (vtable +0xb0)");
    bool gh = wrap(m, kGetHeight, get_height, g_get_h_orig, "height getter (vtable +0xb8)");
    if (gw != gh) log("display size: only one size getter wrapped: width and height may disagree");
    log("display size: NX_DISPLAY_RES %s: size table (main+0x%llX) %s, window texture size hooked; RenderSurface "
        "main+0x%llx %s; object main+0x%llx size getters main+0x%llx / main+0x%llx %s",
        v.c_str(), (unsigned long long)kSizeTable,
        castlevania_size_table_wrapped() ? "hooked" : "NOT hooked (main not regenerated with --hook-wrap 0xd3a574)",
        (unsigned long long)kSurfaceCreate, s ? "wrapped" : "NOT wrapped",
        (unsigned long long)kScreenObject, (unsigned long long)kGetWidth, (unsigned long long)kGetHeight,
        gw ? "wrapped" : "NOT wrapped");
}

}  // namespace nx

// 1. The size table is called with direct bl only: it needs main regenerated with --hook-wrap 0xd3a574 (next to
// 0x55b7d0). Until then main_00D3A574_orig does not exist and this hook is never called; the weak reference keeps the
// link working either way (ELF; elsewhere the hook is left out). Without it, pieces 2-4 still apply: the getters map
// what the startup resolution list (from the table) stored, and the resize check rewrites the backbuffer size and the
// crop from them.
#if defined(__ELF__)
void main_00D3A574_orig(nx::CPU& c) __attribute__((weak));  // 1.1.0
void main_00D2D314_orig(nx::CPU& c) __attribute__((weak));  // v131072 (build.h)

namespace nx {
bool castlevania_size_table_wrapped() { return &main_00D3A574_orig != nullptr || &main_00D2D314_orig != nullptr; }
}

// void SizeTable(int* w, int* h): the original writes 1280x720 or 1920x1080.
static void size_table_hook(nx::CPU& c, void (*orig)(nx::CPU&)) {
    const uint64_t pw = c.x[0], ph = c.x[1];
    orig(c);
    if (pw < 0x100000000ull || ph < 0x100000000ull || !nx::g_main) return;
    uint32_t w = nx::ld<uint32_t>(pw), h = nx::ld<uint32_t>(ph);
    uint32_t ow = w, oh = h;
    if (!nx::map_size(w, h)) return;
    static std::atomic<int> logged{0};
    if (nx::limited_log(logged)) nx::log("display size: size table %ux%u -> %ux%u", ow, oh, w, h);
    nx::st<uint32_t>(pw, w);
    nx::st<uint32_t>(ph, h);
}
void nx_hook_main_00D3A574(nx::CPU& c) { size_table_hook(c, main_00D3A574_orig); }  // 1.1.0
void nx_hook_main_00D2D314(nx::CPU& c) { size_table_hook(c, main_00D2D314_orig); }  // v131072
#else
namespace nx {
bool castlevania_size_table_wrapped() { return false; }
}
#endif
