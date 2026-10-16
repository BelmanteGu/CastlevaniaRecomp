// Castlevania: Belmont's Curse Demo (0100D1D027E96000; Unity 2022.3.62f2 IL2CPP, NVN 19.3.16, SDK 19): what the shared
// runtime needs to know about the game. Rebuilt 2026-10-14 after the feat/castlevania branch was lost: the notes are in
// the castlevania-recomp-log repository (docs/BUGS.md, docs/studies/), the newest Android build
// (Castlevania-options-arm64.apk) is the reference for names and log lines.
//
// main.npdm: system resource size 16 MiB (VAMM on), main thread stack 1 MiB. Modules: main (Unity player + IL2CPP
// game + Burst + FMOD), sdk (nnSdk 19.3 + the NVN driver); subsdk0 (nvnBootstrapLoader shim) is not loaded.
//
// Regenerate main with every hook (tools/castlevania_setup.sh gen), or nx_hook_main_* are undefined at link time:
//   python -m recomp <nso>/main <gen>/main --name main --base 0x4000000000 --hook-wrap 0x558490 0xd37234 --landing-pads
#include <cstdlib>
#include <cstring>

#include <nx/game.h>
#include <nx/runtime.h>

namespace nx {

const game::Info game::kInfo = {"castlevania", "Castlevania Belmont's Curse Demo", 0x0100D1D027E96000ull,
                                "io.github.belmantegu.castlevaniarecomp", "private/castlevania", 16ull << 20};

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
void castlevania_eh_install();          // managed_exceptions.cpp
void castlevania_guest_stdout_install(); // guest_stdout.cpp
void castlevania_display_size_install(); // display_size.cpp (NX_DISPLAY_RES: widescreen)
void castlevania_frame_rate_install();   // frame_rate.cpp (NX_TARGET_FPS: above 60 / 30)
void castlevania_font_install();         // font.cpp (the PC text font; NX_SWITCH_FONT=1: the Switch's)

void game::after_init() {
    if (!std::getenv("NX_GC")) set_guest_env("GC_DONT_GC", "1");
    castlevania_video_stub_install();
    castlevania_eh_install();
    castlevania_guest_stdout_install();
    castlevania_display_size_install();
    castlevania_frame_rate_install();
    castlevania_font_install();
}
void game::renderer_start() {}
void game::first_frame() {}

}  // namespace nx

// The display size table's hook (nx_hook_main_00D37234, --hook-wrap 0xd37234) lives in display_size.cpp.
