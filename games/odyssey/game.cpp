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
