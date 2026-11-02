// Debug build support (docs/castlevania/studies/debug-apk-3110.md). NX_DEBUG=1 (set by the debug APK's variant.txt, or a
// line in config.txt) turns on: a timestamp and thread id on every nx.log line, every session's log kept in <data>/logs,
// a sampler that logs memory, thermal and thread counts every few seconds (the trail of a kill by the system), the full
// Vulkan report of the device, and a context dump (threads, memory, host backtrace) when the game crashes or hangs.
// Everything here only reads /proc and /sys; the game's own behaviour is untouched.
#pragma once

#include <cstdint>

namespace nx {

bool debug_on();         // NX_DEBUG=1, decided once
double uptime_s();       // seconds since the library was loaded (the process's boot, to a few ms)
void debug_boot(const char* stage);  // "BOOT: <stage> t=..s": the step the process had reached, with a system line in debug
void debug_start();      // the sampler and the test hooks; once, after the data folder is known
// One "sys:" line: memory, swap, pressure, threads, descriptors, mappings, clocks, temperatures.
void debug_snapshot(const char* why);
// The state of every host thread (name, state, CPU time), for a hang or a crash.
void debug_dump_threads(const char* why);
// What a crash needs to be understood: the snapshot, the process status, the threads, the host backtrace with each
// frame's module and offset (resolve them against the unstripped library of the same build). sig 0: a fatal error.
void debug_crash_context(int sig);
// A function the crash context calls before anything else (async-signal-safe: reads and logs only). The pipeline compiler
// registers one that names the pipelines being compiled in the worker when the process died.
void debug_set_crash_hook(void (*hook)());
// A crash the process can survive (a fault inside the driver's pipeline compiler, see nvn_pipeline_graphics.cpp): the
// crash handler asks first. The registered function returns false if the fault is not one it can absorb; if it is, it does
// not return, it jumps out of the faulting call (siglongjmp), and the signal mask is restored by the jump.
void set_crash_recovery(bool (*fn)(int sig, void* fault_address));
bool try_crash_recovery(int sig, void* fault_address);

}  // namespace nx
