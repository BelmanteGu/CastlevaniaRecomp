// See build.h.
#include "build.h"

#include <cstring>

#include <nx/runtime.h>

namespace nx {

namespace {

constexpr CvBuild kV110 = {
    "1.1.0 (v65536)", true,
    0x55b7d0, 0x689f9f8,
    0x1F69250, 0x1F69720, 0x5130060,
    0x4dec200, 0x1f60790,
    0x4dec160,
    0x1F31670, 0x1F31B30, 0x6BEFC90,
    0x4E064B0, 0x4E06320, 0x4E7A8C0, 0x4E7AA40,
    0x6BE15D0, 0x4CA9EC0, {0x4CA8E40, 0x4CA8EE0}, 0x4caf250,
    0x4DF0890, 0x4DF08E0, 0x4DF09D0,
    0xD3A574, 0xBC6B3C, 0xD3A700, 0xCA9F3C, 0xCA9F44, 0x7280B40,
    {0xD4FAA8, 0xD4FB40, 0xD4FD0C},
};

constexpr CvBuild kV131072 = {
    "v131072", true,
    0x54e570, 0x68009f8,
    0x1F46830, 0x1F46D00, 0x50B87E0,
    0x4D74FA0, 0x1F3DD90,
    0x4D74F00,
    0x1F0E770, 0x1F0EA70, 0x6B4A4C0,
    0x4D8F220, 0x4D8F090, 0x4E03500, 0x4E03680,
    0x6B453E0, 0x4C32C60, {0x4C31BE0, 0x4C31C80}, 0x4C37FF0,
    0x4D79630, 0x4D79680, 0x4D79770,
    0xD2D314, 0xBB98DC, 0xD2D4A0, 0xC9CCDC, 0xC9CCE4, 0x71D5700,
    {0xD42848, 0xD428E0, 0xD42AAC},
};

constexpr CvBuild kUnknown = {"unknown", false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, {0, 0}, 0, 0, 0, 0, 0, 0, 0, 0,
                              0, 0, {0, 0, 0}};

// typeinfo { vtable, const char* name }: the name pointer must point into main at "22Il2CppExceptionWrapper".
bool matches(const LoadedModule& m, const CvBuild& b) {
    if (b.wrapper_typeinfo + 16 > m.size) return false;
    const uint64_t name = ld<uint64_t>(m.base + b.wrapper_typeinfo + 8);
    static const char kName[] = "22Il2CppExceptionWrapper";
    if (name < m.base || name + sizeof kName > m.base + m.size) return false;
    return std::memcmp(reinterpret_cast<const void*>(name), kName, sizeof kName) == 0;
}

}  // namespace

const CvBuild& cv_build() {
    static const CvBuild* b = [] {
        const LoadedModule* m = module_at(find_symbol("nnMain"));
        if (!m) return &kUnknown;
        for (const CvBuild* c : {&kV110, &kV131072})
            if (matches(*m, *c)) {
                log("castlevania: main is update %s", c->name);
                return c;
            }
        log("[RED] castlevania: main is an update this port does not know: no game patches (only 1.1.0 and v131072)");
        return &kUnknown;
    }();
    return *b;
}

}  // namespace nx
