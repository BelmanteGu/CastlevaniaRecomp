// The full game's copy of games/castlevania/silent_imports.cpp (same Unity player, same imports; the lr below is
// the demo's).
// Imports the game calls that nothing provides, answered as silent no-ops (UNITY-SWITCH-PLAYBOOK.md #15; REBUILD.md
// checklist item 3). Unresolved, each call went to the loader's missing-import stub, which logs a line (and flushes the
// log file) per call: nnProfilerRecordHeartbeat once per frame from nnMain (lr main+ca6288), the thread-local wrapper
// of gDeferredAction a few hundred times per session (play.log of 15/10: 2131 + 380 lines). The stub's answer, 0 in
// x0, is kept: the profiler is a development tool whose calls return nothing the game uses, and a missing _ZTH (the
// TLS init function of a thread_local with no dynamic initializer) is a no-op by definition. Only the log line goes.
// NX_LOG_MISSING_PROFILER=1: back to the logging stub's behaviour (names still listed in the log).
#include <cstdlib>

#include <nx/runtime.h>

namespace nx {
namespace {

void silent_zero(CPU& c) {
    static const bool loud = std::getenv("NX_LOG_MISSING_PROFILER") != nullptr;
    if (loud)
        log("missing import called: %s (lr %llx) -> 0 (silent stub)", hle_current_name(), (unsigned long long)c.x[30]);
    c.x[0] = 0;
}

}  // namespace
}  // namespace nx

NX_HLE("nnProfilerRecordHeartbeat", nx::silent_zero);
NX_HLE("_ZTH15gDeferredAction", nx::silent_zero);
