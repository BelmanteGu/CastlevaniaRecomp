// Castlevania: Belmont's Curse Demo (0100D1D027E96000; Unity 2022.3.62f2 IL2CPP, NVN 19.3.16, SDK 19): what the shared
// runtime needs to know about the game. Rebuilt 2026-10-14 after the feat/castlevania branch was lost: the notes are in
// the castlevania-recomp-log repository (docs/BUGS.md, docs/studies/), the newest Android build
// (Castlevania-options-arm64.apk) is the reference for names and log lines.
//
// main.npdm: system resource size 16 MiB (VAMM on), main thread stack 1 MiB. Modules: main (Unity player + IL2CPP
// game + Burst + FMOD), sdk (nnSdk 19.3 + the NVN driver); subsdk0 (nvnBootstrapLoader shim) is not loaded.
//
// Regenerate main with every hook (tools/castlevania_setup.sh gen), or nx_hook_main_* are undefined at link time:
//   python -m recomp <nso>/main <gen>/main --name main --base 0x4000000000 --hook-wrap 0x558490 0xd37234
#include <nx/game.h>
#include <nx/runtime.h>

namespace nx {

const game::Info game::kInfo = {"castlevania", "Castlevania Belmont's Curse Demo", 0x0100D1D027E96000ull,
                                "io.github.belmantegu.castlevaniarecomp", "private/castlevania", 16ull << 20};

void game::after_init() {}
void game::renderer_start() {}
void game::first_frame() {}

}  // namespace nx

void main_00558490_orig(nx::CPU& c);
void main_00D37234_orig(nx::CPU& c);

// Runtime::Invoke(method, obj, params, Il2CppException** exc) (il2cpp_runtime_invoke): managed exceptions
// (managed_exceptions.cpp, still to rebuild) are caught around it.
void nx_hook_main_00558490(nx::CPU& c) { main_00558490_orig(c); }

// The Unity-Switch player's display size table (1280x720 / 1920x1080): NX_DISPLAY_RES (display_size.cpp, still to
// rebuild) answers another size here.
void nx_hook_main_00D37234(nx::CPU& c) { main_00D37234_orig(c); }
