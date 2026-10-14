// Super Mario Odyssey (0100000000010000, 1.0.0): what the shared runtime needs to know about the game.
// Rebuilt from the Android build's own game info (libodyssey.so, 2026-10-14): program id as below, no system resource
// (main.npdm +0x14 is 0), package io.github.belmantegu.odysseyrecomp, data in private/odyssey. The game draws through
// NVN; docs/nvn/ODYSSEY.md has what is known about it and how to bring it up.
#include <nx/game.h>
#include <nx/runtime.h>

namespace nx {

const game::Info game::kInfo = {"odyssey", "Super Mario Odyssey", 0x0100000000010000ull,
                                "io.github.belmantegu.odysseyrecomp", "private/odyssey", 0};

void game::after_init() {}
void game::renderer_start() {}
void game::first_frame() {}

}  // namespace nx

// The movie player lives in subsdk0 (not loaded: docs/nvn/ODYSSEY.md): its decoder calls end in null objects. The
// player's two worker threads return at once (hooks in the generated code: NX_HOOKS=0x4b44cc,0x4b4a68 in
// tools/odyssey_setup.sh), so no movie is decoded and the game goes on.
bool nx_game_hook(unsigned long long addr, nx::CPU& c) {
    switch (addr & 0xFFFFFFFFull) {
        case 0x4b44cc:  // MovieDecoderPlayer::OperateThreadFunction
        case 0x4b4a68:  // MovieDecoderPlayer::InputReadThreadFunction
            c.x[0] = 0;
            return true;
    }
    return false;
}
