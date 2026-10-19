// Host versions of the guest libc's block operations: memcpy, memmove, memset, memcmp.
//
// The Switch SDK's libc (ARM optimized routines, in the `sdk` module) is recompiled like everything else: its loops of
// ldp/stp/ldr become scalar C++ and every call runs them instruction by instruction. In a 30 s profile of the 3D scene on the PC
// (tools/profile_tree.py, docs/castlevania/studies/render-thread-1910.md) the game's main thread spent 6.3% in four of them
// (__memcpy_aarch64 4.2%, memset 1.1%, memcmp 0.5%, __memmove_device 0.5%), and every caller was the `main` module through
// its imports. The loader binds an import to an HLE function when one is registered for the name (loader.cpp), so
// registering the host's own versions replaces them for every caller. Guest memory is mapped at its own addresses,
// so a guest pointer is a host pointer.
//
// memcpy is answered with memmove: ARM's memcpy copies forward and code that overlaps (undefined, but it happens) keeps
// working; memmove costs the same on the host. memcmp returns the host's sign, not the byte difference (callers test < 0,
// == 0, > 0). Calls made inside the sdk module itself (direct branches, not imports) still run the recompiled code.
// NX_HLE_LIBC=0: off (the recompiled functions answer, as before).
#include <cstdlib>
#include <cstring>

#include <nx/runtime.h>

namespace nx {
namespace {

void hle_copy(CPU& c) {  // memcpy / memmove (x0 = dest stays the return value)
    size_t n = size_t(c.x[2]);
    if (n) std::memmove(reinterpret_cast<void*>(c.x[0]), reinterpret_cast<const void*>(c.x[1]), n);
}

void hle_memset(CPU& c) {  // (x0 dest, w1 value, x2 size)
    size_t n = size_t(c.x[2]);
    if (n) std::memset(reinterpret_cast<void*>(c.x[0]), int(uint8_t(c.x[1])), n);
}

void hle_memcmp(CPU& c) {  // (x0, x1, x2 size) -> int in w0
    size_t n = size_t(c.x[2]);
    int r = n ? std::memcmp(reinterpret_cast<const void*>(c.x[0]), reinterpret_cast<const void*>(c.x[1]), n) : 0;
    c.x[0] = uint64_t(uint32_t(r));
}

const bool g_registered = [] {
    const char* e = std::getenv("NX_HLE_LIBC");
    if (e && e[0] == '0') return false;
    static HleRegistrar a("memcpy", hle_copy), b("memmove", hle_copy), s("memset", hle_memset), m("memcmp", hle_memcmp);
    return true;
}();

}  // namespace
}  // namespace nx
