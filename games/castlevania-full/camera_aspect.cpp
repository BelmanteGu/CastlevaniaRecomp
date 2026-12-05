// The gameplay camera framed as at 16:9 on a wider screen (on by default when the game is told a wider screen;
// NX_CAMERA_169=0 off). 2026-12-04, the prison tower in ultrawide: the camera stayed on the staircase below while the
// player stood at the window above, then lost the player.
//
// CameraManagerSystem.ClampToBounds (main+0x1E4A330) keeps the camera inside the room's chunks using the main camera's
// aspect (Camera.get_aspect). The rooms are drawn in 16:9 chunks; wider than that, the half-width it clamps with no
// longer fits a one-chunk-wide room and it picks the wrong chunk. Around CameraManagerSystem.UpdateEntities (reached
// through the function table, unlike ClampToBounds itself) and CinemachineBrain's update (its confiner extensions read
// the lens the brain snapshots from the camera) the main camera's aspect is set to 16:9 and reset after, so
// the framing logic sees the Switch's shape while the picture is still drawn at the screen's own aspect (the render
// reads the camera after the systems' update). v131072 only (dump.cs RVAs).
#include <cstdlib>
#include <cstring>

#include <nx/runtime.h>

#include "build.h"

namespace nx {

namespace {
constexpr uint64_t kUpdateEntities = 0x1E47370;  // CameraManagerSystem.UpdateEntities(EntityContext)
constexpr uint64_t kBrainLateUpdate = 0x216AF20, kBrainManualUpdate = 0x2169FC0;  // CinemachineBrain (the confiners)
constexpr uint64_t kGetMain = 0x4D7B790, kGetAspect = 0x4D774B0, kSetAspect = 0x4D77500, kResetAspect = 0x4D77570;
constexpr float k169 = 16.0f / 9.0f;
Fn g_orig[3] = {};
uint64_t g_main = 0;

template <int K>
void bracket(CPU& c) {
    uint64_t saved[31];
    uint8_t saved_v[sizeof c.v];
    std::memcpy(saved, c.x, sizeof saved);
    std::memcpy(saved_v, c.v, sizeof saved_v);
    c.x[0] = 0;
    call(c, g_main + kGetMain);
    const uint64_t cam = c.x[0];
    float aspect = 0;
    if (cam) {
        c.x[0] = cam;
        call(c, g_main + kGetAspect);
        aspect = c.v[0].f32[0];
    }
    const bool wide = cam && aspect > k169 + 0.01f;
    if (wide) {
        c.x[0] = cam, c.v[0].f32[0] = k169;
        call(c, g_main + kSetAspect);
        static bool logged = false;
        if (!logged) logged = true, log("camera 16:9: the framing runs at 16:9 on a %.3f screen", aspect);
    }
    std::memcpy(c.x, saved, sizeof saved);
    std::memcpy(c.v, saved_v, sizeof saved_v);
    g_orig[K](c);
    if (wide) {
        std::memcpy(saved, c.x, sizeof saved);
        std::memcpy(saved_v, c.v, sizeof saved_v);
        c.x[0] = cam;
        call(c, g_main + kResetAspect);
        std::memcpy(c.x, saved, sizeof saved);
        std::memcpy(c.v, saved_v, sizeof saved_v);
    }
}
}  // namespace

void castlevania_camera_aspect_install() {
    if (const char* e = std::getenv("NX_CAMERA_169"); e && e[0] == '0') return;
    if (!cv_build().known || cv_build().runtime_invoke != 0x54e570) return;  // v131072
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) return;
    g_main = m->base;
    const uint64_t offs[3] = {kUpdateEntities, kBrainLateUpdate, kBrainManualUpdate};
    const Fn fns[3] = {bracket<0>, bracket<1>, bracket<2>};
    int n = 0;
    for (int k = 0; k < 3; k++)
        if (m->table[offs[k] / 4]) g_orig[k] = hook_original(m, offs[k], false), m->table[offs[k] / 4] = fns[k], n++;
    log("camera 16:9: %d camera updates wrapped (CameraManagerSystem, CinemachineBrain; NX_CAMERA_169=0: off)", n);
}

}  // namespace nx
