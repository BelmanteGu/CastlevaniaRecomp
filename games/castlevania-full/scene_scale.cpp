// Scene scale for the full game (docs/castlevania/studies/resolution-aa-1610.md): the fraction of the window the 3D
// scene is rendered at before it is scaled up into the window texture (the interface is not scaled). The lost original
// port wrapped the same method (fsr-aa-0610.md, the log lines in the old APK).
//
// The game's RenderScaleManager (Assembly-CSharp, IL2CPP; addresses from global-metadata.dat v31 + the CodeGenModule
// method pointers):
//   main+0x1F31670  RenderScaleManager.Init()  reads the URP asset of each quality level (QualitySettings
//                   .GetRenderPipelineAssetAt, field +0x60 = UniversalRenderPipelineAsset.m_RenderScale, 0.7 in this
//                   game) into its static fields +0x4 (current quality), +0x8 / +0xc / +0x10 (low / medium / high);
//                   no direct caller (invoked through its method pointer, so the function-table entry is wrapped)
//   main+0x1F31B30  RenderScaleManager.SetRenderScale(float)  logs, then GraphicsSettings.currentRenderPipeline
//                   .renderScale = v (set_renderScale clamps to 0.1..2) and static +0x0 (CurrentRenderScale) = v
//   ResetRenderScale / SetLow / SetMedium / SetHighRenderScale and the overlay coroutines call SetRenderScale with
//   statics +0x4 / +0x8 / +0xc / +0x10: after Init those are overwritten, so every later call keeps the chosen scale.
//   main+0x6BEFC90  the metadata slot holding the class (Il2CppClass*: +0xb8 static fields, +0xe0 cctor finished).
// URP reads the asset's renderScale every frame (UniversalRenderPipeline.InitializeStackedCameraData main+0x4CAF684:
// ldr s0, [asset, #0x60] of GraphicsSettings.currentRenderPipeline; |1 - s| < 0.05 counts as 1).
//
// Which asset is in use (docs/castlevania/studies/resolution-aa-1610.md, section 1): not the QualitySettings ones Init
// reads. The boot scene's AddressableProjectSettings (Start main+0x1B91480) loads its _switchRenderPipelineReference
// (Addressables GUID c951b952..., RedWine_URP_Settings_Low.asset: m_RenderScale 0.7, m_MSAA 1, m_UpscalingFilter 0)
// and its completion lambda <>c.<Start>b__2_0 (main+0x1B916E0) assigns that new object to
// GraphicsSettings.defaultRenderPipeline and QualitySettings.renderPipeline. Writing the QualitySettings assets left
// the scene at 1344x756 (PC runs b1-b7); the asset in use was a different object at 0.7 (probe in run b7), and
// writing it each frame through the Render wrap below gave a 1920x1080 scene (run b8).
//   main+0x4CA9EC0  UniversalRenderPipeline.get_asset (currentRenderPipeline as UniversalRenderPipelineAsset)
//   main+0x4CA8E40 / +0x4CA8EE0  UniversalRenderPipeline.Render (both overloads; virtual, so the table entry is used)
//   asset +0x60 m_RenderScale (float), +0x64 m_UpscalingFilter (int: 0 auto, 1 linear, 2 point, 3 FSR 1),
//   +0x68 m_FsrOverrideSharpness (bool), +0x6c m_FsrSharpness (float 0..1): main+0x4CAF6C8..0x4CAF734.
// The game's own FSR 1 (URP's EASU pass + FinalPost _RCAS) is compiled into this build (Hidden/Universal Render
// Pipeline/Edge Adaptive Spatial Upsampling, FinalPost variants with _RCAS / _FXAA, globalgamemanagers.assets).
//
// Switches (all opt-in until tested; PC: the variable; Android: the key without NX_ in config.txt, or the NX_ line):
//   NX_SCENE_SCALE=<0.25..2.0> | game   scene_scale    URP render scale (1.0: the scene at the window's size)
//   NX_URP_UPSCALE=auto|linear|point|fsr                how URP scales a scene below 1 to the window (fsr: FSR 1)
//   NX_URP_FSR_SHARPNESS=<0..1>                         URP's RCAS sharpness (its default 0.92)
//   NX_URP_AA=fxaa|smaa[:low|medium|high]|off            the game camera's own URP anti-aliasing (needs main
//                                                        regenerated with --hook-wrap 0x4caf250, see the end)
#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdlib>
#include <cstdio>
#include <cstring>
#include <initializer_list>
#include <string>

#include <nx/runtime.h>

#include "platform.h"

#include "build.h"

namespace nx {
bool castlevania_urp_tier_wanted();               // urp_tier.cpp
void castlevania_urp_tier_apply(uint64_t asset);  // urp_tier.cpp
namespace {

#define kInit (cv_build().rsm_init)  // build.h: per update
#define kSetRenderScale (cv_build().rsm_set_render_scale)
#define kClassSlot (cv_build().rsm_class_slot)
constexpr uint64_t kStatics = 0xb8, kCctorDone = 0xe0;
#define kGetNames (cv_build().qs_get_names)
#define kAssetAt (cv_build().qs_asset_at)
#define kCurrentRp (cv_build().gs_current_rp)
#define kDefaultRp (cv_build().gs_default_rp)
#define kUrpClassSlot (cv_build().urp_asset_class_slot)
constexpr uint64_t kRenderScaleField = 0x60, kFilterField = 0x64;
constexpr uint64_t kFsrOverrideField = 0x68, kFsrSharpField = 0x6c;
#define kGetAsset (cv_build().urp_get_asset)                  // UniversalRenderPipeline.get_asset (static)
#define kRender (cv_build().urp_render)    // UniversalRenderPipeline.Render (Camera[] / List<Camera>)
#define kPixelWidth (cv_build().cam_pixel_width)
#define kPixelHeight (cv_build().cam_pixel_height)
#define kTargetTexture (cv_build().cam_target_texture)  // Camera

uint64_t g_main = 0;
Fn g_init_orig = nullptr;
float g_scale = 0;  // 0: the game's own

// The requested scale (0: the game's own).
float requested_scale() {
    std::string v;
    if (const char* e = std::getenv("NX_SCENE_SCALE")) v = e;
    else v = plat::setting("scene_scale");
    if (v.empty()) return 0;  // the game's own until tested (resolution-aa-1610.md)
    if (v == "game" || v == "default" || v == "0" || v == "off") return 0;
    char* end = nullptr;
    float f = std::strtof(v.c_str(), &end);
    if (end == v.c_str() || !std::isfinite(f) || f < 0.25f || f > 2.0f) {
        log("scene scale: '%s' is not in 0.25..2.0, the game's own is kept", v.c_str());
        return 0;
    }
    return f;
}

// NX_URP_UPSCALE (-1: the asset's own) and NX_URP_FSR_SHARPNESS (<0: the asset's own).
int g_filter = -1;
float g_fsr_sharp = -1;

std::string opt(const char* env, const char* key) {
    if (const char* e = std::getenv(env)) return e;
    return plat::setting(key);
}

void read_urp_options() {
    std::string f = opt("NX_URP_UPSCALE", "urp_upscale");
    if (f == "auto") g_filter = 0;
    else if (f == "linear") g_filter = 1;
    else if (f == "point") g_filter = 2;
    else if (f == "fsr") g_filter = 3;
    else if (!f.empty()) log("scene scale: NX_URP_UPSCALE=%s not understood (auto, linear, point, fsr)", f.c_str());
    std::string sh = opt("NX_URP_FSR_SHARPNESS", "urp_fsr_sharpness");
    if (!sh.empty()) g_fsr_sharp = std::clamp(std::strtof(sh.c_str(), nullptr), 0.0f, 1.0f);
}

// A static managed call with integer arguments (registers restored after); returns x0.
uint64_t managed_call(CPU& c, uint64_t fn, std::initializer_list<uint64_t> args) {
    uint64_t saved[31];
    std::memcpy(saved, c.x, sizeof saved);
    size_t k = 0;
    for (uint64_t a : args) c.x[k++] = a;
    call(c, fn);
    uint64_t r = c.x[0];
    std::memcpy(c.x, saved, sizeof saved);
    return r;
}

// m_RenderScale of every URP asset the game can switch to (the quality levels', the default, the current).
void set_assets(CPU& c) {
    uint64_t slot = ld<uint64_t>(g_main + kUrpClassSlot);
    uint64_t urp = slot ? ld<uint64_t>(slot) : 0;
    if (!urp) {
        log("scene scale: UniversalRenderPipelineAsset class not resolved yet, assets not changed");
        return;
    }
    uint64_t done[24] = {};
    int count = 0;
    std::string seen;
    auto set = [&](uint64_t asset, const char* what, int index) {
        if (asset < 0x1000 || ld<uint64_t>(asset) != urp) return;
        for (int k = 0; k < count; k++)
            if (done[k] == asset) return;
        if (count < 24) done[count++] = asset;
        float old = ld<float>(asset + kRenderScaleField);
        st<float>(asset + kRenderScaleField, g_scale);
        char b[64];
        std::snprintf(b, sizeof b, " %s%d %.2f", what, index, old);
        seen += b;
    };
    uint64_t names = managed_call(c, g_main + kGetNames, {0});
    uint64_t levels = names ? std::min<uint64_t>(ld<uint64_t>(names + 0x18), 16) : 0;
    for (uint64_t i = 0; i < levels; i++) set(managed_call(c, g_main + kAssetAt, {i, 0}), "quality", int(i));
    uint64_t def = managed_call(c, g_main + kDefaultRp, {0}), cur = managed_call(c, g_main + kCurrentRp, {0});
    set(def, "default", 0);
    set(cur, "current", 0);
    log("scene scale: default asset %llx (class %llx), current %llx (class %llx), URP class %llx",
        (unsigned long long)def, (unsigned long long)(def > 0x1000 ? ld<uint64_t>(def) : 0), (unsigned long long)cur,
        (unsigned long long)(cur > 0x1000 ? ld<uint64_t>(cur) : 0), (unsigned long long)urp);
    log("scene scale: %d URP assets set to %.2f (%llu quality levels; was:%s)", count, g_scale,
        (unsigned long long)levels, seen.c_str());
}

// RenderScaleManager.Init(): the original fills the statics from the quality assets, then the chosen scale replaces
// them and SetRenderScale applies it to the current asset.
void init_wrap(CPU& c) {
    g_init_orig(c);
    uint64_t slot = ld<uint64_t>(g_main + kClassSlot);
    uint64_t klass = slot ? ld<uint64_t>(slot) : 0;
    uint64_t statics = klass ? ld<uint64_t>(klass + kStatics) : 0;
    if (!statics || !ld<uint32_t>(klass + kCctorDone)) {
        log("scene scale: RenderScaleManager static fields not found (class %llx), not applied", (unsigned long long)klass);
        return;
    }
    float cur = ld<float>(statics + 4), lo = ld<float>(statics + 8), med = ld<float>(statics + 0xc),
          hi = ld<float>(statics + 0x10);
    for (uint64_t off : {4, 8, 0xc, 0x10}) st<float>(statics + off, g_scale);
    // SetRenderScale(float v, MethodInfo* = null): v in s0.
    uint64_t saved[31];
    std::memcpy(saved, c.x, sizeof saved);
    V128 v0 = c.v[0];
    std::memset(&c.v[0], 0, sizeof c.v[0]);
    c.v[0].f32[0] = g_scale;
    c.x[0] = 0, c.x[1] = 0;
    call(c, g_main + kSetRenderScale);
    std::memcpy(c.x, saved, sizeof saved);
    c.v[0] = v0;
    set_assets(c);
    log("scene scale %.2f -> %.2f (RenderScaleManager.Init ran: quality scales current/low/medium/high %.2f/%.2f/%.2f/%.2f "
        "set, SetRenderScale called; current %.2f)",
        cur, g_scale, cur, lo, med, hi, ld<float>(statics));
}

// UniversalRenderPipeline.Render(context, cameras), both overloads (virtual: called through the function table): the
// asset in use gets the scale before each frame's cameras. The game switches to another URP asset after Init (a later
// scene load: a new object at 0.7, seen with NX_SCENE_SCALE_PROBE=1), which only this catches. One icall and a load
// per frame. NX_SCENE_SCALE_PROBE=1 also logs the cameras every 300 frames.
Fn g_render_orig[2] = {};
template <int K>
void render_wrap(CPU& c) {
    static uint64_t last = 0;
    static int n = 0;
    uint64_t asset = managed_call(c, g_main + kGetAsset, {0});
    uint64_t slot = asset > 0x1000 ? ld<uint64_t>(g_main + kUrpClassSlot) : 0;
    if (slot && ld<uint64_t>(asset) == ld<uint64_t>(slot)) {
        float old = ld<float>(asset + kRenderScaleField);
        int old_filter = ld<int32_t>(asset + kFilterField);
        if (g_scale > 0 && old != g_scale) st<float>(asset + kRenderScaleField, g_scale);
        if (g_filter >= 0 && old_filter != g_filter) st<int32_t>(asset + kFilterField, g_filter);
        if (g_fsr_sharp >= 0) st<uint8_t>(asset + kFsrOverrideField, 1), st<float>(asset + kFsrSharpField, g_fsr_sharp);
        castlevania_urp_tier_apply(asset);  // the quality tier (urp_tier.cpp)
        if (asset != last)
            log("scene scale: URP asset %llx in use: renderScale %.2f -> %.2f, upscaling filter %d -> %d",
                (unsigned long long)asset, old, ld<float>(asset + kRenderScaleField), old_filter,
                ld<int32_t>(asset + kFilterField));
        last = asset;
    }
    static const bool probe = std::getenv("NX_SCENE_SCALE_PROBE") != nullptr;
    uint64_t list = c.x[2];
    if (probe && K == 1 && n++ % 300 == 5 && list > 0x1000) {
        uint64_t items = ld<uint64_t>(list + 0x10);
        int size = ld<int32_t>(list + 0x18);
        std::string line;
        for (int k = 0; k < size && k < 6 && items; k++) {
            uint64_t cam = ld<uint64_t>(items + 0x20 + 8 * k);
            if (!cam) continue;
            int w = int(managed_call(c, g_main + kPixelWidth, {cam, 0}));
            int h = int(managed_call(c, g_main + kPixelHeight, {cam, 0}));
            uint64_t tt = managed_call(c, g_main + kTargetTexture, {cam, 0});
            char b[96];
            std::snprintf(b, sizeof b, " [camera %d: %dx%d, target texture %llx]", k, w, h, (unsigned long long)tt);
            line += b;
        }
        log("scene scale probe: %d cameras, asset %llx scale %.2f%s", size, (unsigned long long)asset,
            asset ? ld<float>(asset + kRenderScaleField) : 0.0f, line.c_str());
    }
    g_render_orig[K](c);
}

}  // namespace

// From game::after_init (the function table exists by then).
void castlevania_scene_scale_install() {
    if (!cv_build().known) {
        log("scene scale: unknown update of the game, NOT installed");
        return;
    }
    g_scale = requested_scale();
    read_urp_options();
    if (g_scale <= 0 && g_filter < 0 && g_fsr_sharp < 0 && !castlevania_urp_tier_wanted()) {
        log("scene scale: the game's own (0.7; NX_SCENE_SCALE / scene_scale=<0.25..2.0> to change it)");
        return;
    }
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) {
        log("scene scale: main table not found, not installed");
        return;
    }
    g_main = m->base;
    Fn& slot = m->table[kInit / 4];
    if (!slot) {
        log("scene scale: RenderScaleManager.Init (main+0x%llx) not in the main table, not installed",
            (unsigned long long)kInit);
        return;
    }
    if (g_scale > 0) g_init_orig = hook_original(m, kInit), slot = init_wrap;
    int rendered = 0;
    for (int k = 0; k < 2; k++) {
        Fn& r = m->table[kRender[k] / 4];
        if (!r) continue;
        g_render_orig[k] = hook_original(m, kRender[k], true), r = k ? render_wrap<1> : render_wrap<0>, rendered++;
    }
    if (rendered < 2) log("scene scale: only %d of 2 UniversalRenderPipeline.Render entries wrapped", rendered);
    log("scene scale: %.2f requested (0: the game's), URP upscaling filter %d, FSR sharpness %.2f (-1: the asset's); "
        "RenderScaleManager.Init (main+0x%llx) %s, %d URP Render entries wrapped",
        g_scale, g_filter, g_fsr_sharp, (unsigned long long)kInit, g_scale > 0 ? "wrapped" : "untouched", rendered);
}

}  // namespace nx

// NX_URP_AA: the game camera's own URP anti-aliasing. UniversalRenderPipeline.InitializeStackedCameraData(Camera,
// UniversalAdditionalCameraData baseAdditionalCameraData = x1, ref CameraData) copies the pair
// UniversalAdditionalCameraData +0x50 m_Antialiasing / +0x54 m_AntialiasingQuality into CameraData +0x1ac
// (main+0x4CAF4FC: ldr d0, [x21, #0x50]); every camera of the game ships with 0 (none; the scene bundles'
// UniversalAdditionalCameraData). It is called with a direct bl from InitializeCameraData only, so the hook needs main
// regenerated with --hook-wrap 0x4caf250; until then main_04CAF250_orig does not exist and this is never called (weak
// reference, as display_size.cpp's size table). Modes (URP 14 AntialiasingMode): 1 FXAA (FinalPost _FXAA), 2 SMAA
// (SubpixelMorphologicalAntialiasing, presets low/medium/high); both are compiled into this build.
#if defined(__ELF__)
void main_04CAF250_orig(nx::CPU& c) __attribute__((weak));  // 1.1.0
void main_04C37FF0_orig(nx::CPU& c) __attribute__((weak));  // v131072 (build.h)

namespace nx {
bool castlevania_urp_aa_hooked() { return &main_04CAF250_orig != nullptr || &main_04C37FF0_orig != nullptr; }
namespace {
// -1: untouched; else mode | quality << 8.
int urp_aa() {
    static const int v = [] {
        std::string s = opt("NX_URP_AA", "urp_aa");
        if (s.empty() || s == "off" || s == "game") return -1;
        int mode = s.rfind("fxaa", 0) == 0 ? 1 : s.rfind("smaa", 0) == 0 ? 2 : s == "none" ? 0 : -1;
        int q = s.find(":low") != std::string::npos ? 0 : s.find(":medium") != std::string::npos ? 1 : 2;
        if (mode < 0) log("scene scale: NX_URP_AA=%s not understood (fxaa, smaa[:low|medium|high], none, off)", s.c_str());
        else log("scene scale: URP camera anti-aliasing %s (quality %d) %s", mode == 1 ? "FXAA" : mode == 2 ? "SMAA" : "none",
                 q, castlevania_urp_aa_hooked() ? "" : "NOT applied: main lacks --hook-wrap 0x4caf250");
        return mode < 0 ? -1 : mode | q << 8;
    }();
    return v;
}
}  // namespace
}  // namespace nx

static void urp_aa_hook(nx::CPU& c, void (*orig)(nx::CPU&)) {
    const int aa = nx::urp_aa();
    const uint64_t data = c.x[1];
    if (aa >= 0 && data > 0x100000000ull) {
        nx::st<int32_t>(data + 0x50, aa & 0xff);
        nx::st<int32_t>(data + 0x54, aa >> 8);
    }
    orig(c);
}
void nx_hook_main_04CAF250(nx::CPU& c) { urp_aa_hook(c, main_04CAF250_orig); }  // 1.1.0
void nx_hook_main_04C37FF0(nx::CPU& c) { urp_aa_hook(c, main_04C37FF0_orig); }  // v131072
#else
namespace nx {
bool castlevania_urp_aa_hooked() { return false; }
}
#endif
