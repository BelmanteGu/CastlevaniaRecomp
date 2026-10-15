// Managed (IL2CPP) exceptions without a C++ unwinder (castlevania-recomp-log abort-0610.md, option "D+").
//
// The game throws legitimate managed exceptions (the first: NullReferenceException in HUDSetImagesParameters.Start, a
// null in the shipped data) and Unity catches them in il2cpp_runtime_invoke, a C++ catch at main+0x5584f4. The SDK's
// libunwind cannot unwind the lifted code, so every such throw was fatal.
//
// main+0x558490 is Runtime::Invoke(method, obj, params, Il2CppException** exc), wrapped (--hook-wrap 0x558490): when
// exc != 0 it saves x19-x30, sp and v8-v15 and runs the real body inside a host try. __cxa_throw is an HLE: with such a
// frame active on the thread and an Il2CppExceptionWrapper thrown, it throws a host GuestThrow (the host stack mirrors
// the guest call chain, as for setjmp/longjmp); the wrapper restores the registers, stores the exception in *exc and
// returns null, which is what the real catch does. Otherwise the SDK's own __cxa_throw runs, as before.
//
// Limits: finally blocks and destructors of the skipped frames do not run (a C# lock taken in them stays held); a
// managed try/catch between the throw and the invoke is skipped; throws on threads with no invoke frame still end in
// the SDK's unwinder. NX_NO_EXC_CAPTURE=1: off.
#include <algorithm>
#include <atomic>
#include <cstdlib>
#include <cstring>
#include <string>

#include <nx/runtime.h>

#include "kernel.h"

void main_00558490_orig(nx::CPU& c);

namespace nx {

namespace {

struct GuestThrow {
    uint64_t exception;  // Il2CppException*
};

thread_local int t_frames = 0;
std::atomic<uint64_t> g_caught{0};
constexpr uint64_t kWrapperTypeinfo = 0x686c9f8;  // typeinfo of Il2CppExceptionWrapper, in main

bool capture_on() {
    static const bool on = std::getenv("NX_NO_EXC_CAPTURE") == nullptr;
    return on;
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

}  // namespace

NX_HLE("__cxa_throw", cxa_throw);

}  // namespace nx

void nx_hook_main_00558490(nx::CPU& c) {
    using namespace nx;
    const uint64_t exc = c.x[3];
    if (!exc || !capture_on()) {
        main_00558490_orig(c);
        return;
    }
    uint64_t saved_x[13];
    V128 saved_v[8];
    std::memcpy(saved_x, &c.x[19], sizeof saved_x);  // x19-x30 and sp (x31)
    std::memcpy(saved_v, &c.v[8], sizeof saved_v);
    t_frames++;
    try {
        main_00558490_orig(c);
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
