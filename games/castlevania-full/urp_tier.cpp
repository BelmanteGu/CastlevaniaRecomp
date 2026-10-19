// URP quality tiers: the settings of the asset in use that cost GPU time or ask the driver for more than a weak or strict
// GPU gives (HDR colour buffers, shadows, the colour-grading LUT). The wrap of UniversalRenderPipeline.Render in
// scene_scale.cpp calls castlevania_urp_tier_apply(asset) before every frame's cameras (idempotent: it writes the same
// values each time), so an asset the game switches to later is covered too.
//
// Field offsets of UniversalRenderPipelineAsset (Il2CppDumper dump.cs of this build):
//   +0x55 m_SupportsHDR (bool)            +0x5c m_MSAA (int 1/2/4/8)         +0x80 m_MainLightShadowsSupported (bool)
//   +0x84 m_MainLightShadowmapResolution  +0xa8 m_ShadowDistance (float)     +0xac m_ShadowCascadeCount (int)
//   +0xd4 m_SoftShadowsSupported (bool)   +0xfc m_ColorGradingMode (0 LDR, 1 HDR)  +0x100 m_ColorGradingLutSize (int)
//
// NX_URP_TIER / key urp_tier = game | auto | medium | low   (default auto)
//   game    nothing changed.
//   medium  soft shadows off, one shadow cascade, main shadow map <= 1024, shadow distance <= 40.
//   low     medium plus HDR colour buffers off (RGBA8 instead of R11G11B10 / RGBA16F), LDR colour grading, LUT 16,
//           main light shadows off.
//   auto    by GPU (NX_GPU_VENDOR / NX_GPU_NAME, set by nvn_vk.cpp): Intel, Samsung Xclipse, ARM Mali and Adreno 6xx get
//           medium; PowerVR gets low; everything else (NVIDIA, AMD, Adreno 7xx, Apple) keeps the game's own.
// NX_URP_LIGHTS=<n> (key urp_lights): at most n additional lights per object (0: additional lights off).
// NX_URP_PROBE=1 logs the asset's fields once per asset, whatever the tier.
#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>

#include <nx/runtime.h>

#include "platform.h"

namespace nx {
namespace {

constexpr uint64_t kMainMode = 0x7c, kAddMode = 0x88, kAddLimit = 0x8c;  // light rendering modes (0 off, 1 vertex, 2 pixel), per-object limit
constexpr uint64_t kHdr = 0x55, kMsaa = 0x5c, kMainShadows = 0x80, kMainShadowRes = 0x84, kShadowDist = 0xa8,
                   kCascades = 0xac, kSoft = 0xd4, kGradeMode = 0xfc, kLutSize = 0x100;

enum Tier { kGame = 0, kMedium = 1, kLow = 2 };

std::string opt(const char* env, const char* key) {
    if (const char* e = std::getenv(env)) return e;
    return plat::setting(key);
}

// auto: the GPU decides (known once the Vulkan device exists, i.e. at the first Render).
Tier auto_tier() {
    const char* v = std::getenv("NX_GPU_VENDOR");
    const char* n = std::getenv("NX_GPU_NAME");
    std::string vendor = v ? v : "", name = n ? n : "";
    if (vendor == "8086" || vendor == "144d" || vendor == "13b5") return kMedium;  // Intel, Samsung Xclipse, ARM Mali
    if (vendor == "1010") return kLow;                                             // PowerVR
    if (vendor == "5143" && name.find("Adreno (TM) 6") != std::string::npos) return kMedium;
    return kGame;
}

int requested() {  // -1 auto, else a Tier
    static const int r = [] {
        std::string s = opt("NX_URP_TIER", "urp_tier");
        if (s.empty() || s == "auto") return -1;
        if (s == "game") return int(kGame);
        if (s == "medium") return int(kMedium);
        if (s == "low") return int(kLow);
        log("urp tier: '%s' not understood (game, auto, medium, low): auto", s.c_str());
        return -1;
    }();
    return r;
}

bool probe() {
    static const bool p = std::getenv("NX_URP_PROBE") != nullptr;
    return p;
}

}  // namespace

// True when the Render wrap is needed for tiers (anything but "game"), or to probe.
bool castlevania_urp_tier_wanted() { return requested() != int(kGame) || probe(); }

void castlevania_urp_tier_apply(uint64_t asset) {
    static uint64_t last = 0;
    const int req = requested();
    const Tier tier = req < 0 ? auto_tier() : Tier(req);
    const bool first = asset != last;
    if (first && probe())
        log("urp probe: asset %llx: HDR %u, MSAA %d, main shadows %u (res %d, distance %.1f, cascades %d, soft %u), "
            "grading mode %d, LUT %d; main light mode %d, additional lights mode %d, per-object limit %d",
            (unsigned long long)asset, ld<uint8_t>(asset + kHdr), ld<int32_t>(asset + kMsaa), ld<uint8_t>(asset + kMainShadows),
            ld<int32_t>(asset + kMainShadowRes), ld<float>(asset + kShadowDist), ld<int32_t>(asset + kCascades),
            ld<uint8_t>(asset + kSoft), ld<int32_t>(asset + kGradeMode), ld<int32_t>(asset + kLutSize), ld<int32_t>(asset + kMainMode),
            ld<int32_t>(asset + kAddMode), ld<int32_t>(asset + kAddLimit));
    if (tier != kGame) {
        st<uint8_t>(asset + kSoft, 0);
        if (ld<int32_t>(asset + kCascades) > 1) st<int32_t>(asset + kCascades, 1);
        if (ld<int32_t>(asset + kMainShadowRes) > 1024) st<int32_t>(asset + kMainShadowRes, 1024);
        if (ld<float>(asset + kShadowDist) > 40.0f) st<float>(asset + kShadowDist, 40.0f);
    }
    // NX_URP_LIGHTS=<n>: additional lights per object limit (experiment: the three heaviest shaders loop over them).
    static const int lights = [] {
        std::string s = opt("NX_URP_LIGHTS", "urp_lights");
        return s.empty() ? -1 : std::atoi(s.c_str());
    }();
    if (lights >= 0) {
        if (lights == 0) st<int32_t>(asset + kAddMode, 0);  // additional lights off
        else if (ld<int32_t>(asset + kAddLimit) > lights) st<int32_t>(asset + kAddLimit, lights);
    }
    if (tier == kLow) {
        st<uint8_t>(asset + kHdr, 0);
        st<int32_t>(asset + kGradeMode, 0);
        st<int32_t>(asset + kLutSize, 16);
        st<uint8_t>(asset + kMainShadows, 0);
    }
    if (first) {
        log("urp tier: %s%s for asset %llx", tier == kGame ? "game's own" : tier == kMedium ? "medium" : "low",
            req < 0 ? " (auto)" : "", (unsigned long long)asset);
        last = asset;
    }
}

}  // namespace nx
