// Castlevania: Belmont's Curse, the full game (0100BA4026E94000, update v1.1.0 / v65536; Unity IL2CPP, SDK 21.4.4):
// what the shared runtime needs to know about the game. A copy of games/castlevania (the demo, 0100D1D027E96000) with
// the demo's main addresses moved to this build's: the code is the same Unity player and the same game code, so each
// hooked function was found by its instruction words with the position-dependent fields masked
// (private/castlevania-full/find_equiv.py: one hit each, then compared instruction by instruction):
//
//   demo main      full main     what
//   0x558490       0x55b7d0      Runtime::Invoke (il2cpp_runtime_invoke), managed_exceptions.cpp
//   0x686c9f8      0x689f9f8     typeinfo of Il2CppExceptionWrapper (found by its name string)
//   0x1F66470      0x1F69250     VideoController.Update, video_stub.cpp (field offsets 0x38 / 0x8c unchanged)
//   0x1F66940      0x1F69720     VideoController.OnPrepareCompleted
//   0x510BEC0      0x5130060     VideoPlayer.InvokeLoopPointReachedCallback_Internal
//   0xd37234       0xd3a574      display size table, display_size.cpp (hooked once main is regenerated with
//                                --hook-wrap 0xd3a574; a weak reference links without it)
//   0xBC37FC       0xBC6B3C      CreateRenderSurface (device vtable +0x408), display_size.cpp; caller lr 0xD373C0 -> 0xD3A700
//   0xCA6BFC/C04   0xCA9F3C/F44  screen object size getters (vtable +0xb0 / +0xb8), display_size.cpp
//   0xD4C768/800/  0xD4FAA8/B40/  window texture nvnTextureBuilderSetSize2D return addresses, display_size.cpp
//   9CC            D0C
//
// The decompressed sdk is byte-identical to the demo's (same md5), so the sdk addresses of managed_exceptions.cpp
// (UnwindCursor::jumpto) and guest_stdout.cpp apply as they are.
//
// main.npdm: system resource size 16 MiB, main thread stack 1 MiB. Modules: main, sdk; subsdk0 is not loaded.
// Data (never in the repository): private/castlevania-full/{analysis,extract/romfs,spirv,user}.
//
// Regenerate main with the hooks of its update (build.h has both builds' addresses; the hooks link either way, weak):
//   1.1.0:   python -m recomp <exefs>/main <gen>/main --name main --base 0x4000000000 --hook-wrap 0x55b7d0 0xd3a574 0x4caf250 --landing-pads
//   v131072: python -m recomp <exefs>/main <gen>/main --name main --base 0x4000000000 --hook-wrap 0x54e570 0xd2d314 0x4c37ff0 --landing-pads
// (Runtime::Invoke, the widescreen size table of display_size.cpp, URP's camera data of scene_scale.cpp)
#include <cstdlib>
#include <cstring>

#include <nx/game.h>
#include <nx/runtime.h>

namespace nx {

const game::Info game::kInfo = {"castlevania-full", "Castlevania Belmonts Curse", 0x0100BA4026E94000ull,
                                "io.github.belmantegu.castlevaniarecomp.full", "private/castlevania-full",
                                16ull << 20};

namespace {

// setenv(name, value, 1) in the game's own C library (sdk), for the stock Boehm GC inside main, which reads its
// GC_* variables with getenv when IL2CPP starts it (in nnMain, after this).
void set_guest_env(const char* name, const char* value) {
    uint64_t fn = find_symbol("setenv");
    if (!fn) {
        log("castlevania: setenv not found, %s not set", name);
        return;
    }
    size_t n = std::strlen(name) + 1, v = std::strlen(value) + 1;
    uint64_t mem = kernel_alloc(0x1000);
    std::memcpy(reinterpret_cast<void*>(mem), name, n);
    std::memcpy(reinterpret_cast<void*>(mem + 0x800), value, v);
    CPU& c = current_cpu();
    uint64_t saved[32];
    std::memcpy(saved, c.x, sizeof saved);
    c.x[0] = mem, c.x[1] = mem + 0x800, c.x[2] = 1;
    call(c, fn);
    uint64_t r = c.x[0];
    std::memcpy(c.x, saved, sizeof saved);
    log("castlevania: guest env %s=%s (setenv -> %lld)", name, value, (long long)int32_t(r));
}

}  // namespace

// The GC stays off (GC_DONT_GC): the guest heap is flat with it off, and a collection needs stop-the-world thread
// suspension (svc 0x32/0x33) and register roots from setjmp that the runtime does not give it (crash at the first
// present, castlevania-recomp-log crash-0510.md). NX_GC=1 lets it run.
void castlevania_video_stub_install();  // video_stub.cpp
void castlevania_debug_xp_install();    // debug_xp.cpp (NX_DEBUG_XP: experience on demand, level-up tests)
void castlevania_probe_achievements_install();  // probe_achievements.cpp (NX_PROBE_ACH: the achievement system)
void castlevania_achievements_install();  // achievements.cpp (Station-Z: conquistas.json on every unlock)
void castlevania_probe_debugtools_install();  // probe_debugtools.cpp (NX_PROBE_DEBUG)
void castlevania_debug_teleport_install();  // debug_teleport.cpp (NX_DEBUG_TP: player position and teleport)
void castlevania_probe_trace_install();  // probe_trace.cpp (NX_TRACE_FILE)
void castlevania_probe_camera_install();  // probe_camera.cpp (NX_PROBE_CAMERA)
void castlevania_camera_aspect_install();  // camera_aspect.cpp (the camera framed at 16:9 on wider screens)
void castlevania_probe_seq_install();   // probe_seq.cpp (scripted sequences and timelines in the log)
void castlevania_probe_hud_install();   // probe_hud.cpp (NX_PROBE_HUD: the white tarot card study)
void castlevania_eh_install();          // managed_exceptions.cpp
void castlevania_guest_stdout_install(); // guest_stdout.cpp
void castlevania_display_size_install(); // display_size.cpp (NX_DISPLAY_RES: widescreen)
void castlevania_frame_rate_install();   // frame_rate.cpp (NX_TARGET_FPS: above 60 / 30)
void castlevania_font_install();         // font.cpp (the PC text font; NX_SWITCH_FONT=1: the Switch's)
void castlevania_quality_install();      // quality.cpp (NX_QUALITY: render height + scene scale presets)
void castlevania_scene_scale_install();  // scene_scale.cpp (NX_SCENE_SCALE: URP render scale of the 3D scene)

void game::after_init() {
    if (!std::getenv("NX_GC")) set_guest_env("GC_DONT_GC", "1");
    castlevania_video_stub_install();
    castlevania_probe_hud_install();
    castlevania_debug_xp_install();
    castlevania_probe_seq_install();
    castlevania_camera_aspect_install();
    castlevania_probe_camera_install();
    castlevania_probe_trace_install();
    castlevania_debug_teleport_install();
    castlevania_probe_debugtools_install();
    castlevania_probe_achievements_install();
    castlevania_achievements_install();
    castlevania_eh_install();
    castlevania_guest_stdout_install();
    castlevania_quality_install();  // before the two that read its options
    castlevania_display_size_install();
    castlevania_frame_rate_install();
    castlevania_scene_scale_install();
    castlevania_font_install();
}
void game::renderer_start() {}
void game::first_frame() {}

}  // namespace nx
