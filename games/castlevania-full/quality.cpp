// Quality presets: NX_QUALITY (Android: quality= in config.txt) = quality | balanced | performance | turbo
// fills the options below that the player has not set, before the display size and the scene scale read them
// (castlevania_quality_install runs first in game::after_init). Measured on the integrated Intel UHD (ADL-S GT0.5,
// 16 EUs) at the end of the route, URP asset in use, frame 1920x1080 window (docs/castlevania/studies/compat-igpu-1910.md):
//
//   preset       frame (NX_RENDER_HEIGHT)  scene scale (NX_SCENE_SCALE)   scene pixels   integrated GPU
//   quality      1080 (the game's own)     the game's own (0.7)           1344x756       37 fps
//   balanced     720                       0.7                            896x504        69 fps
//   performance  720                       0.5                            640x360        103 fps
//   turbo        720                       0.4                            512x288        see the study
//
// The interface is rendered at the frame's size and scaled to the window by the present stage; the 3D scene is
// rendered at scale x frame and scaled up into it. Explicit NX_RENDER_HEIGHT / NX_SCENE_SCALE (or render_height= /
// scene_scale= in config.txt) always win.
#include <cstdlib>
#include <cstring>
#include <string>

#include <nx/runtime.h>

#include "platform.h"

namespace nx {
namespace {

void set_default(const char* name, const char* key, const char* value) {
    if (std::getenv(name) || !plat::setting(key).empty()) return;
#if defined(_WIN32)
    _putenv_s(name, value);
#else
    setenv(name, value, 0);
#endif
}

}  // namespace

void castlevania_quality_install() {
    std::string q;
    if (const char* e = std::getenv("NX_QUALITY")) q = e;
    else q = plat::setting("quality");
    if (q.empty() || q == "game" || q == "quality") return;
    const char *height = nullptr, *scale = nullptr;
    if (q == "balanced") height = "720", scale = "0.7";
    else if (q == "performance") height = "720", scale = "0.5";
    else if (q == "turbo") height = "720", scale = "0.4";
    else {
        log("quality: '%s' not understood (quality, balanced, performance, turbo): the game's own", q.c_str());
        return;
    }
    set_default("NX_RENDER_HEIGHT", "render_height", height);
    set_default("NX_SCENE_SCALE", "scene_scale", scale);
    log("quality: %s -> frame height %s, scene scale %s (an explicit NX_RENDER_HEIGHT / NX_SCENE_SCALE wins)", q.c_str(),
        height, scale);
}

}  // namespace nx
