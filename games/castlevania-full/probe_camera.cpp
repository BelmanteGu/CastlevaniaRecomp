// NX_PROBE_CAMERA=1: the gameplay camera's confiner each few frames (RedWineCameraConfiner.PostPipelineStageCallback,
// main+0x1BC6890): stage, the camera's raw position, the correction it applied, the field of view; for comparing the
// same scene at 16:9 and at 21:9 (2026-12-04: in the prison tower the camera loses the player in ultrawide).
// CameraState (by reference in x3): Lens.FieldOfView +0, RawPosition +0x4C, PositionCorrection +0x78.
#include <cstdlib>

#include <nx/runtime.h>

#include "build.h"

namespace nx {
namespace {
constexpr uint64_t kCallback = 0x1BC6890;
Fn g_orig = nullptr;
void wrap(CPU& c) {
    const uint64_t state = c.x[3];
    const int stage = int(c.x[2]);
    g_orig(c);
    static uint64_t n = 0;
    if (!state || n++ % 20) return;
    log("camera: stage %d raw %.2f %.2f %.2f correction %.2f %.2f %.2f fov %.2f (vcam %llx)", stage, ld<float>(state + 0x4C),
        ld<float>(state + 0x50), ld<float>(state + 0x54), ld<float>(state + 0x78), ld<float>(state + 0x7C),
        ld<float>(state + 0x80), ld<float>(state), (unsigned long long)c.x[1]);
}
}  // namespace

void castlevania_probe_camera_install() {
    if (!std::getenv("NX_PROBE_CAMERA") || !cv_build().known || cv_build().runtime_invoke != 0x54e570) return;
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table || !m->table[kCallback / 4]) return;
    g_orig = hook_original(m, kCallback, false), m->table[kCallback / 4] = wrap;
    log("camera: confiner callback logged (NX_PROBE_CAMERA)");
}
}  // namespace nx
