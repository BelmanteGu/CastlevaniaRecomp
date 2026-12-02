// Managed (IL2CPP) exceptions without a C++ unwinder (castlevania-recomp-log abort-0610.md, option "D+").
// The full game's copy of games/castlevania/managed_exceptions.cpp: main addresses moved (the demo's in parentheses).
//
// The game throws legitimate managed exceptions (the first: NullReferenceException in HUDSetImagesParameters.Start, a
// null in the shipped data) and Unity catches them in il2cpp_runtime_invoke, a C++ catch at main+0x55b834 (0x5584f4).
// The SDK's libunwind cannot unwind the lifted code, so every such throw was fatal.
//
// main+0x55b7d0 (0x558490) is Runtime::Invoke(method, obj, params, Il2CppException** exc), wrapped
// (--hook-wrap 0x55b7d0): when exc != 0 it saves x19-x30, sp and v8-v15 and runs the real body inside a host try.
// __cxa_throw is an HLE: with such a frame active on the thread and an Il2CppExceptionWrapper thrown, it throws a host GuestThrow (the host stack mirrors
// the guest call chain, as for setjmp/longjmp); the wrapper restores the registers, stores the exception in *exc and
// returns null, which is what the real catch does. Otherwise the SDK's own __cxa_throw runs, as before.
//
// Limits: finally blocks and destructors of the skipped frames do not run (a C# lock taken in them stays held); a
// managed try/catch between the throw and the invoke is skipped; throws on threads with no invoke frame still end in
// the SDK's unwinder. NX_NO_EXC_CAPTURE=1: off.
//
// Guest unwinder mode (main generated with --landing-pads, docs/castlevania/studies/error-skip-1510.md): the limits
// above are why the game's own "ignore and continue" never ran: IL2CPP compiles every C# try/catch/finally to a C++
// landing pad, and the capture jumped over all of them to the invoke. With landing pads re-enterable, __cxa_throw
// stays the SDK's: libunwind (sdk) searches the guest frames with the real personality and LSDAs, runs every cleanup
// (finally, destructors) and the first matching catch; where it would load the registers and branch
// (UnwindCursor::jumpto, sdk+0x62a4bc, reached through the cursor's vtable from unw_resume), castlevania_eh_jumpto
// throws nx::GuestResume and the recompiled function that owns the landing pad resumes there (nx/eh.h).
// NX_NO_GUEST_UNWIND=1: the capture above instead.
#include <algorithm>
#include <atomic>
#include <cstdlib>
#include <cstring>
#include <string>

#include <nx/eh.h>
#include <nx/runtime.h>

#include "kernel.h"

#include "build.h"

// Runtime::Invoke of each update (build.h), wrapped with --hook-wrap: only the loaded update's exists (weak).
void main_0055B7D0_orig(nx::CPU& c) __attribute__((weak));  // 1.1.0
void main_0054E570_orig(nx::CPU& c) __attribute__((weak));  // v131072

namespace nx {

namespace {

struct GuestThrow {
    uint64_t exception;  // Il2CppException*
};

thread_local int t_frames = 0;
std::atomic<uint64_t> g_caught{0};
#define kWrapperTypeinfo (cv_build().wrapper_typeinfo)  // build.h: per update  // typeinfo of Il2CppExceptionWrapper, in main (demo: 0x686c9f8)

// main was generated with --landing-pads and the jumpto entry was patched: the SDK's unwinder handles every throw.
bool g_guest_unwind = false;

bool capture_on() {
    static const bool on = std::getenv("NX_NO_EXC_CAPTURE") == nullptr;
    return on && !g_guest_unwind;
}

uint64_t main_base() {
    static const uint64_t base = [] {
        const LoadedModule* m = module_at(find_symbol("nnMain"));
        return m ? m->base : 0;
    }();
    return base;
}

// "System.NullReferenceException": the class of an Il2CppObject (klass at +0, name at klass+0x10, namespace +0x18).
std::string class_name(uint64_t obj) {
    auto readable = [](uint64_t a) { return a >= 0x100000000ull && a < 0x7000000000ull; };
    if (!readable(obj)) return "?";
    uint64_t klass = ld<uint64_t>(obj);
    if (!readable(klass)) return "?";
    uint64_t name = ld<uint64_t>(klass + 0x10), ns = ld<uint64_t>(klass + 0x18);
    std::string out;
    if (readable(ns)) out = std::string(reinterpret_cast<const char*>(ns)) + ".";
    if (readable(name)) out += reinterpret_cast<const char*>(name);
    return out;
}

// Exception._message (an Il2CppString*: length at +0x10, UTF-16 at +0x14), ASCII only.
std::string message(uint64_t exc) {
    auto readable = [](uint64_t a) { return a >= 0x100000000ull && a < 0x7000000000ull; };
    if (!readable(exc)) return "";
    uint64_t str = ld<uint64_t>(exc + 0x18);
    if (!readable(str)) return "";
    int32_t n = std::min(ld<int32_t>(str + 0x10), 200);
    std::string out;
    for (int32_t k = 0; k < n; k++) out += char(ld<uint16_t>(str + 0x14 + 2ull * k) & 0x7F);
    return out;
}

// __cxa_throw(thrown object, typeinfo, destructor)
void cxa_throw(CPU& c) {
    if (g_guest_unwind) {
        static std::atomic<uint64_t> n{0};
        uint64_t k = ++n;
        if (k <= 200 || (k & (k - 1)) == 0) {
            bool managed = c.x[1] == main_base() + kWrapperTypeinfo;
            uint64_t exc = managed ? ld<uint64_t>(c.x[0]) : 0;
            log("throw #%llu: %s \"%s\" from %s (guest unwinder)", (unsigned long long)k,
                managed ? class_name(exc).c_str() : describe(c.x[1]).c_str(), managed ? message(exc).c_str() : "",
                describe(c.x[30]).c_str());
            // NX_THROW_TRACE=<n>: the guest frames (the frame pointer chain: [fp] = caller's fp, [fp + 8] = return address)
            // of the first n throws; map the offsets to managed names with tools/il2cpp_names.py / tools/resolve_main.py.
            static const uint64_t trace_n = [] {
                const char* e = std::getenv("NX_THROW_TRACE");
                return e ? uint64_t(std::atoi(e)) : 0ull;
            }();
            if (k <= trace_n) {
                uint64_t fp = c.x[29];
                for (int i = 0; i < 16 && fp > 0x100000000ull && fp < 0x7000000000ull && !(fp & 7); i++) {
                    log("  frame %d: %s", i, describe(ld<uint64_t>(fp + 8)).c_str());
                    uint64_t next = ld<uint64_t>(fp);
                    if (next <= fp) break;
                    fp = next;
                }
            }
        }
        static const uint64_t real = find_symbol("__cxa_throw");
        call(c, real);
        return;
    }
    if (t_frames > 0 && capture_on() && c.x[1] == main_base() + kWrapperTypeinfo) {
        uint64_t exc = ld<uint64_t>(c.x[0]);  // the wrapper holds the Il2CppException*
        static std::atomic<int> traced{0};
        static const int trace_n = [] {
            const char* e = std::getenv("NX_THROW_TRACE");  // NX_THROW_TRACE=<n>: the guest frames of the first n
            return e ? std::atoi(e) : 0;
        }();
        if (traced++ < trace_n) {
            log("throw: %s \"%s\" from %s", class_name(exc).c_str(), message(exc).c_str(), describe(c.x[30]).c_str());
            backtrace(c);
        }
        throw GuestThrow{exc};
    }
    static std::atomic<int> logged{0};
    if (logged++ < 20)
        log("exception thrown with no il2cpp_runtime_invoke catch frame (typeinfo %s): the SDK unwinder takes it",
            describe(c.x[1]).c_str());
    static const uint64_t real = find_symbol("__cxa_throw");  // the SDK's export (HLE resolution goes first)
    call(c, real);
}

// UnwindCursor<...>::jumpto(this): `add x0, x0, #0x10; b Registers_arm64::jumpto`, which loads x0-x29 from the
// context, x30 and the branch target from pc (+0x100), sp from +0xf8, d0-d31 from +0x110, and returns into the pad.
// Returning from a recompiled function cannot land in the middle of another one, so the context travels up the host
// stack instead and the owner of the pad takes it.
constexpr uint64_t kJumpto = 0x62a4bc;  // sdk

void eh_jumpto(CPU& c) {
    const uint64_t r = c.x[0] + 0x10;
    GuestResume g;
    for (int k = 0; k < 30; k++) g.x[k] = ld<uint64_t>(r + 8ull * k);
    g.sp = ld<uint64_t>(r + 0xf8);
    g.pc = ld<uint64_t>(r + 0x100);
    for (int k = 0; k < 32; k++) g.d[k] = ld<uint64_t>(r + 0x110 + 8ull * k);
    static std::atomic<uint64_t> n{0};
    uint64_t k = ++n;
    if (k <= 200 || (k & (k - 1)) == 0)
        log("unwind #%llu: resume at %s, sp %llx", (unsigned long long)k, describe(g.pc).c_str(),
            (unsigned long long)g.sp);
    throw g;
}

}  // namespace

NX_HLE("__cxa_throw", cxa_throw);

// From game::after_init: the guest unwinder mode when main has re-enterable landing pads.
void castlevania_eh_install() {
    if (native_wanted()) {  // the game's own code throws and unwinds with the SDK's libunwind, as on the Switch
        log("exceptions: native mode, the SDK's own __cxa_throw / unwinder");
        return;
    }
    if (std::getenv("NX_NO_GUEST_UNWIND") || !eh_landing_pads("main")) {
        log("exceptions: invoke capture (main %s landing pads)", eh_landing_pads("main") ? "has" : "has no");
        return;
    }
    const LoadedModule* m = module_at(find_symbol("_Unwind_RaiseException"));
    // add x0, x0, #0x10 / b #-0x2d48 (Registers_arm64::jumpto at +0x62d274): the SDK 19.3 libunwind this table is for.
    if (!m || !m->table || ld<uint32_t>(m->base + kJumpto) != 0x91004000u ||
        ld<uint32_t>(m->base + kJumpto + 4) != (0x14000000u | (((0x62d274 - (kJumpto + 4)) >> 2) & 0x3FFFFFF))) {
        log("exceptions: UnwindCursor::jumpto not found at sdk+%llx: invoke capture", (unsigned long long)kJumpto);
        return;
    }
    m->table[kJumpto / 4] = eh_jumpto;
    g_guest_unwind = true;
    log("exceptions: guest unwinder (main: %zu landing pads, sdk: %zu)", eh_landing_pads("main"),
        eh_landing_pads("sdk"));
}

}  // namespace nx

static void invoke_hook(nx::CPU& c, void (*orig)(nx::CPU&)) {
    using namespace nx;
    const uint64_t exc = c.x[3];
    if (!exc || !capture_on()) {
        orig(c);
        return;
    }
    uint64_t saved_x[13];
    V128 saved_v[8];
    std::memcpy(saved_x, &c.x[19], sizeof saved_x);  // x19-x30 and sp (x31)
    std::memcpy(saved_v, &c.v[8], sizeof saved_v);
    t_frames++;
    try {
        orig(c);
        t_frames--;
    } catch (const GuestThrow& t) {
        t_frames--;
        std::memcpy(&c.x[19], saved_x, sizeof saved_x);
        std::memcpy(&c.v[8], saved_v, sizeof saved_v);
        st<uint64_t>(exc, t.exception);
        c.x[0] = 0;
        uint64_t n = ++g_caught;
        if (n <= 50 || (n & (n - 1)) == 0)
            log("managed exception #%llu caught in il2cpp_runtime_invoke: %s", (unsigned long long)n,
                class_name(t.exception).c_str());
    } catch (...) {
        t_frames--;
        throw;
    }
}

void nx_hook_main_0055B7D0(nx::CPU& c) { invoke_hook(c, main_0055B7D0_orig); }  // 1.1.0
void nx_hook_main_0054E570(nx::CPU& c) { invoke_hook(c, main_0054E570_orig); }  // v131072
