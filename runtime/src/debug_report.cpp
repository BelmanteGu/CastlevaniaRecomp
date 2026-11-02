// See debug_report.h.
#include "debug_report.h"

#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <thread>

#include <nx/runtime.h>

#include "platform.h"

#if defined(__linux__)
#include <dirent.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <unwind.h>
#endif

namespace nx {

namespace {

const uint64_t g_t0 = plat::monotonic_ns();  // taken when the library is loaded

#if defined(__linux__)

// A small /proc or /sys file into buf, NUL terminated; 0 if it cannot be read (SELinux hides some from apps).
size_t slurp(const char* path, char* buf, size_t cap) {
    int fd = ::open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return 0;
    ssize_t n = ::read(fd, buf, cap - 1);
    ::close(fd);
    if (n < 0) n = 0;
    buf[n] = 0;
    return size_t(n);
}

// "Key:   1234 kB" -> 1234
bool field(const char* text, const char* key, uint64_t& out) {
    const char* p = std::strstr(text, key);
    if (!p) return false;
    p += std::strlen(key);
    while (*p == ' ' || *p == '\t' || *p == ':') p++;
    out = std::strtoull(p, nullptr, 10);
    return true;
}

uint32_t count_dir(const char* path) {
    DIR* d = ::opendir(path);
    if (!d) return 0;
    uint32_t n = 0;
    while (dirent* e = ::readdir(d))
        if (e->d_name[0] != '.') n++;
    ::closedir(d);
    return n;
}

// Lines in /proc/self/maps and the bytes of the anonymous ones: the kernel allows about 65,530 mappings per process, and
// a game that maps a lot of small regions can reach it.
void maps_summary(uint32_t& lines, uint64_t& anon_mb) {
    lines = 0;
    anon_mb = 0;
    FILE* f = std::fopen("/proc/self/maps", "r");
    if (!f) return;
    char line[512];
    uint64_t anon = 0;
    while (std::fgets(line, sizeof line, f)) {
        lines++;
        unsigned long long a = 0, b = 0;
        if (std::sscanf(line, "%llx-%llx", &a, &b) == 2) {
            // No path after the permissions and the offset/device/inode fields: an anonymous mapping.
            const char* p = std::strchr(line, ' ');
            int spaces = 0;
            while (p && spaces < 4) {
                while (*p == ' ') p++;
                while (*p && *p != ' ' && *p != '\n') p++;
                spaces++;
            }
            while (p && *p == ' ') p++;
            if (!p || *p == '\n' || *p == 0 || *p == '[') anon += b - a;
        }
    }
    std::fclose(f);
    anon_mb = anon >> 20;
}

std::string thermal_text() {
    std::string out;
    int shown = 0;
    for (int z = 0; z < 48 && shown < 14; z++) {
        char path[96], type[64] = {}, temp[32] = {};
        std::snprintf(path, sizeof path, "/sys/class/thermal/thermal_zone%d/temp", z);
        if (!slurp(path, temp, sizeof temp)) continue;
        std::snprintf(path, sizeof path, "/sys/class/thermal/thermal_zone%d/type", z);
        slurp(path, type, sizeof type);
        for (char* c = type; *c; c++)
            if (*c == '\n') *c = 0;
        double t = std::atof(temp);
        if (t > 1000) t /= 1000.0;  // millidegrees
        char one[96];
        std::snprintf(one, sizeof one, "%s%s=%.0fC", out.empty() ? "" : " ", type[0] ? type : "zone", t);
        out += one;
        shown++;
    }
    return out.empty() ? "n/a" : out;
}

std::string cpu_text() {
    std::string out;
    for (int c = 0; c < 16; c++) {
        char path[96], v[32] = {};
        std::snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpufreq/scaling_cur_freq", c);
        if (!slurp(path, v, sizeof v)) continue;
        // One per cluster is enough: print cpu0 and the cpus whose frequency differs in kind (the first of 4-7, 7).
        if (c != 0 && c != 4 && c != 7) continue;
        char one[48];
        std::snprintf(one, sizeof one, "%scpu%d=%lluMHz", out.empty() ? "" : " ", c,
                      (unsigned long long)(std::strtoull(v, nullptr, 10) / 1000));
        out += one;
    }
    return out.empty() ? "n/a" : out;
}

#endif  // __linux__

std::atomic<bool> g_started{false};
std::atomic<void (*)()> g_crash_hook{nullptr};
std::atomic<bool (*)(int, void*)> g_recovery{nullptr};

}  // namespace

bool debug_on() {  // read each time: the variable may be set after the first call (config.txt, then variant.txt)
    const char* e = std::getenv("NX_DEBUG");
    return e && e[0] && e[0] != '0';
}

double uptime_s() { return double(plat::monotonic_ns() - g_t0) / 1e9; }

void debug_boot(const char* stage) {
    log("BOOT: %s t=%.2fs frames=%llu", stage, uptime_s(), (unsigned long long)g_frame.load());
    if (debug_on()) debug_snapshot(stage);
}

void debug_snapshot(const char* why) {
#if defined(__linux__)
    char status[4096], meminfo[2048], psi[256];
    uint64_t rss = 0, peak = 0, swap = 0, threads = 0, total = 0, avail = 0, swap_total = 0, swap_free = 0;
    if (slurp("/proc/self/status", status, sizeof status)) {
        field(status, "VmRSS", rss), field(status, "VmHWM", peak), field(status, "VmSwap", swap), field(status, "Threads", threads);
    }
    if (slurp("/proc/meminfo", meminfo, sizeof meminfo)) {
        field(meminfo, "MemTotal", total), field(meminfo, "MemAvailable", avail), field(meminfo, "SwapTotal", swap_total),
            field(meminfo, "SwapFree", swap_free);
    }
    char pressure[96] = "n/a";
    if (slurp("/proc/pressure/memory", psi, sizeof psi)) {
        // some avg10=0.00 avg60=0.00 avg300=0.00 total=0 / full avg10=...
        double some = -1, full = -1;
        if (const char* s = std::strstr(psi, "some")) std::sscanf(s, "some avg10=%lf", &some);
        if (const char* f = std::strstr(psi, "full")) std::sscanf(f, "full avg10=%lf", &full);
        std::snprintf(pressure, sizeof pressure, "some10=%.2f full10=%.2f", some, full);
    }
    uint32_t maps = 0;
    uint64_t anon = 0;
    maps_summary(maps, anon);
    log("sys: %s t=%.1fs frames=%llu rss=%lluMB peak=%lluMB swap=%lluMB avail=%lluMB/%lluMB swapfree=%lluMB psi[%s] "
        "threads=%llu fds=%u maps=%u anon=%lluMB %s",
        why ? why : "", uptime_s(), (unsigned long long)g_frame.load(), (unsigned long long)(rss >> 10),
        (unsigned long long)(peak >> 10), (unsigned long long)(swap >> 10), (unsigned long long)(avail >> 10),
        (unsigned long long)(total >> 10), (unsigned long long)(swap_free >> 10), pressure, (unsigned long long)threads,
        count_dir("/proc/self/fd"), maps, (unsigned long long)anon, cpu_text().c_str());
    log("sys:   temperatures %s", thermal_text().c_str());
#else
    log("sys: %s t=%.1fs frames=%llu", why ? why : "", uptime_s(), (unsigned long long)g_frame.load());
#endif
}

void debug_dump_threads(const char* why) {
#if defined(__linux__)
    log("threads (host): %s, %u in all", why ? why : "", count_dir("/proc/self/task"));
    DIR* d = ::opendir("/proc/self/task");
    if (!d) return;
    int shown = 0;
    while (dirent* e = ::readdir(d)) {
        if (e->d_name[0] == '.') continue;
        char path[96], stat[1024], wchan[96] = {};
        std::snprintf(path, sizeof path, "/proc/self/task/%s/stat", e->d_name);
        if (!slurp(path, stat, sizeof stat)) continue;
        // pid (comm) state ... utime(14) stime(15)
        const char* open = std::strchr(stat, '(');
        const char* close = std::strrchr(stat, ')');
        if (!open || !close) continue;
        std::string comm(open + 1, close);
        char state = 0;
        unsigned long long utime = 0, stime = 0;
        std::sscanf(close + 2, "%c %*d %*d %*d %*d %*d %*u %*u %*u %*u %*u %llu %llu", &state, &utime, &stime);
        std::snprintf(path, sizeof path, "/proc/self/task/%s/wchan", e->d_name);
        slurp(path, wchan, sizeof wchan);
        log("  tid %-6s %-15s %c  cpu %llu+%llu ticks  %s", e->d_name, comm.c_str(), state ? state : '?', utime, stime,
            wchan[0] && std::strcmp(wchan, "0") ? wchan : "");
        if (++shown >= 96) break;
    }
    ::closedir(d);
#else
    log("threads (host): %s (not available here)", why ? why : "");
#endif
}

#if defined(__linux__)
namespace {

struct Frames {
    void* pc[64];
    int n = 0;
};

_Unwind_Reason_Code unwind_step(struct _Unwind_Context* ctx, void* arg) {
    Frames* f = static_cast<Frames*>(arg);
    uintptr_t pc = _Unwind_GetIP(ctx);
    if (!pc) return _URC_NO_REASON;
    if (f->n >= 64) return _URC_END_OF_STACK;
    f->pc[f->n++] = reinterpret_cast<void*>(pc);
    return _URC_NO_REASON;
}

void host_backtrace() {
    Frames f;
    _Unwind_Backtrace(unwind_step, &f);
    log("host backtrace (%d frames; offset = pc - module base, resolve with the unstripped library of this build):", f.n);
    for (int k = 0; k < f.n; k++) {
        Dl_info info{};
        if (::dladdr(f.pc[k], &info) && info.dli_fname) {
            const char* base = std::strrchr(info.dli_fname, '/');
            base = base ? base + 1 : info.dli_fname;
            uint64_t off = uint64_t(reinterpret_cast<uintptr_t>(f.pc[k])) - uint64_t(reinterpret_cast<uintptr_t>(info.dli_fbase));
            if (info.dli_sname)
                log("  #%02d pc %016llx  %s+0x%llx (%s+%llu)", k, (unsigned long long)reinterpret_cast<uintptr_t>(f.pc[k]), base,
                    (unsigned long long)off, info.dli_sname,
                    (unsigned long long)(reinterpret_cast<uintptr_t>(f.pc[k]) - reinterpret_cast<uintptr_t>(info.dli_saddr)));
            else
                log("  #%02d pc %016llx  %s+0x%llx", k, (unsigned long long)reinterpret_cast<uintptr_t>(f.pc[k]), base,
                    (unsigned long long)off);
        } else {
            log("  #%02d pc %016llx", k, (unsigned long long)reinterpret_cast<uintptr_t>(f.pc[k]));
        }
    }
}

}  // namespace
#endif

void debug_set_crash_hook(void (*hook)()) { g_crash_hook.store(hook); }

void set_crash_recovery(bool (*fn)(int, void*)) { g_recovery.store(fn); }

bool try_crash_recovery(int sig, void* fault_address) {
    bool (*fn)(int, void*) = g_recovery.load();
    return fn && fn(sig, fault_address);
}

void debug_crash_context(int sig) {
    log("crash context (signal %d, t=%.2fs, frame %llu):", sig, uptime_s(), (unsigned long long)g_frame.load());
    if (void (*hook)() = g_crash_hook.load()) hook();
#if defined(__linux__)
    debug_snapshot("crash");
    char status[4096];
    if (slurp("/proc/self/status", status, sizeof status)) {
        // Name, State, VmPeak, VmSize, VmRSS, VmSwap, Threads, voluntary/nonvoluntary switches: a few lines.
        const char* keys[] = {"Name:", "State:", "VmPeak:", "VmSize:", "VmRSS:", "VmHWM:", "VmSwap:", "Threads:"};
        for (const char* k : keys)
            if (const char* p = std::strstr(status, k)) {
                const char* e = std::strchr(p, '\n');
                log("  %.*s", int(e ? e - p : 80), p);
            }
    }
    debug_dump_threads("crash");
    host_backtrace();
#endif
}

void debug_start() {
    if (g_started.exchange(true)) return;
    // NX_TEST_CRASH_AT=<seconds>: a null write at that time since the start (tests this very dump, the tombstone and what
    // the launcher reads back from Android).
    if (const char* e = std::getenv("NX_TEST_CRASH_AT")) {
        const double at = std::atof(e);
        if (at > 0)
            std::thread([at] {
                while (uptime_s() < at) plat::sleep_ns(100'000'000);
                log("TEST: crashing now (NX_TEST_CRASH_AT)");
                *static_cast<volatile int*>(nullptr) = 1;
            }).detach();
    }
    if (!debug_on()) return;
    // The sampler: the trail of a kill by the system leaves no handler to run, but the lines before it are in the file.
    const char* s = std::getenv("NX_DEBUG_SAMPLE_S");
    const double every = s && std::atof(s) > 0.5 ? std::atof(s) : 5.0;
    std::thread([every] {
        plat::set_thread_name("nx debug");
        uint64_t last_frame = ~0ull;
        double since = uptime_s(), next = 0;
        bool dumped_boot = false, dumped_stall = false;
        for (;;) {
            plat::sleep_ns(250'000'000);
            const double t = uptime_s();
            const uint64_t f = g_frame.load();
            if (f != last_frame) {
                last_frame = f;
                since = t;
                dumped_stall = false;
            }
            // A boot that never shows a frame, or a stall of 10 s: where every host thread is, once per event.
            if (!f && t > 20 && !dumped_boot) {
                dumped_boot = true;
                debug_dump_threads("no first frame after 20 s");
            }
            if (f && t - since > 10 && !dumped_stall) {
                dumped_stall = true;
                debug_dump_threads("no frame for 10 s");
            }
            if (t >= next) {
                debug_snapshot("sample");
                next = t + every;
            }
        }
    }).detach();
}

}  // namespace nx
