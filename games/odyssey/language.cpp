// The console's language for Odyssey: English (US). The game ships no Portuguese (LocalizedData has JPja, USen, EUen,
// USes, EUes, USfr, EUfr, EUde, EUit, EUnl, EUru, CNzh, TWzh), so English is the closest. Without an answer the
// game falls back to Japanese (JPja). nn::oe::GetDesiredLanguage returns a LanguageCode (8 ASCII bytes) in x0.
#include <cstdint>
#include <cstring>

#include <nx/runtime.h>

namespace nx {

namespace {

void desired_language(CPU& c) {
    uint64_t code = 0;
    std::memcpy(&code, "en-US", 5);
    c.x[0] = code;
}

}  // namespace

NX_HLE("_ZN2nn2oe18GetDesiredLanguageEv", desired_language);

}  // namespace nx
