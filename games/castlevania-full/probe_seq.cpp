// The game's scripted sequences in the log (on by default; NX_PROBE_SEQ=0 off): every SequenceStep run and ended, and
// the timeline events a SequenceStepPlayableDirector waits for. Reported 2026-12-04 on the S23: a scene where the camera
// rises to show some creatures never brings it back down. The camera returns when the step's timeline reports its end
// (TimelineEvents.OnStopped -> SequenceStepPlayableDirector.OnTimelineEnd -> SequenceStep.OnEnd); these lines say which
// link is missing. v131072 only (dump.cs RVAs).
#include <array>
#include <cstdlib>
#include <utility>
#include <string>

#include <nx/runtime.h>

#include "build.h"
#include "platform.h"

namespace nx {

namespace {
constexpr uint64_t kStepRun = 0x1DF6230, kStepOnEnd = 0x1DF6050;   // SequenceStep.Run(Action), OnEnd()
constexpr uint64_t kDirectorRun = 0x1DF6FE0, kDirectorEnd = 0x1DF7120;  // SequenceStepPlayableDirector.Run_Internal, OnTimelineEnd
constexpr uint64_t kTlPlayed = 0x1E8D600, kTlPaused = 0x1E8D620, kTlStopped = 0x1E8D640;  // TimelineEvents.On*
constexpr uint64_t kOffs[] = {kStepRun, kStepOnEnd, kDirectorRun, kDirectorEnd, kTlPlayed, kTlPaused, kTlStopped};
constexpr const char* kNames[] = {"SequenceStep.Run", "SequenceStep.OnEnd", "PlayableDirector step: Run_Internal",
                                  "PlayableDirector step: OnTimelineEnd", "TimelineEvents.OnPlayed",
                                  "TimelineEvents.OnPaused", "TimelineEvents.OnStopped"};
constexpr int kCount = int(sizeof kOffs / sizeof kOffs[0]);
Fn g_orig[kCount] = {};

std::string cstr_at(uint64_t p) {
    std::string r;
    for (int k = 0; p && k < 80; k++) {
        char ch = char(ld<uint8_t>(p + k));
        if (!ch) break;
        r += ch;
    }
    return r;
}
// The managed object's class name (Il2CppObject: klass at +0; Il2CppClass: name at +0x10).
std::string class_of(uint64_t obj) {
    uint64_t klass = obj ? ld<uint64_t>(obj) : 0;
    return klass ? cstr_at(ld<uint64_t>(klass + 0x10)) : "?";
}

template <int K>
void wrap(CPU& c) {
    const uint64_t self = c.x[0];
    if (K == 2 || K == 3) {  // the step's director (+0x28) and TimelineEvents (+0x30)
        log("seq: %s %s %llx (director %llx, timeline events %llx)", kNames[K], class_of(self).c_str(),
            (unsigned long long)self, (unsigned long long)ld<uint64_t>(self + 0x28),
            (unsigned long long)ld<uint64_t>(self + 0x30));
    } else if (K >= 4) {  // TimelineEvents: its director at +0x20
        log("seq: %s %llx (director %llx, game object %s)", kNames[K], (unsigned long long)self,
            (unsigned long long)ld<uint64_t>(self + 0x20), describe(c.x[30]).c_str());
    } else {
        log("seq: %s %s %llx", kNames[K], class_of(self).c_str(), (unsigned long long)self);
    }
    g_orig[K](c);
}
template <int... K>
constexpr auto make_fns(std::integer_sequence<int, K...>) {
    return std::array<Fn, sizeof...(K)>{wrap<K>...};
}
}  // namespace

void castlevania_probe_seq_install() {
    if (const char* e = std::getenv("NX_PROBE_SEQ"); e && e[0] == '0') return;
    if (!cv_build().known || cv_build().runtime_invoke != 0x54e570) return;  // v131072
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table) return;
    static const auto fns = make_fns(std::make_integer_sequence<int, kCount>{});
    int n = 0;
    for (int k = 0; k < kCount; k++)
        if (m->table[kOffs[k] / 4]) g_orig[k] = hook_original(m, kOffs[k], true), m->table[kOffs[k] / 4] = fns[k], n++;
    log("seq: %d of %d sequence and timeline methods logged (NX_PROBE_SEQ=0: off)", n, kCount);
}

}  // namespace nx
