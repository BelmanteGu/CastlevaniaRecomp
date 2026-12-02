// The game's stdout/stderr in our log ("guest:" lines).
// The full game's copy of games/castlevania/guest_stdout.cpp, unchanged: the sdk is byte-identical to the demo's.
//
// Unity's player log (Debug.Log/LogWarning/LogError, the "NullReferenceException ..." text il2cpp_runtime_invoke
// logs when it swallows a managed exception, Addressables' "InvalidKeyException" and FMOD's "event not found") is
// printed with the SDK's C library (printf/fwrite to stdout and stderr). nnmusl hands the bytes to its own write
// path, which reaches nothing here: our log had no line of the game's own text at all (no "lm:" line either), so an
// error the game reports and then skips could not be seen.
//
// musl's FILE keeps its flush function as a pointer (FILE+0x48, called with blr: write(FILE*, buf, len)), so the
// function-table entries of stdout's and stderr's flush functions (sdk+0x558b20 __stdout_write, sdk+0x5587d0
// __stdio_write, read from the FILEs at start) are wrapped: the pending bytes (wbase..wpos) and the new ones are
// logged per line, then the original runs. __stdio_write is shared with every FILE; only fd 1 and 2 are logged.
// NX_GUEST_STDOUT=0: off. At most NX_GUEST_STDOUT_LINES (default 20000) lines are logged.
#include <atomic>
#include <cstdlib>
#include <mutex>
#include <string>

#include <nx/runtime.h>

namespace nx {

namespace {

// musl FILE (aarch64): wpos +0x28, wbase +0x38, write +0x48, fd +0x78.
constexpr uint64_t kWpos = 0x28, kWbase = 0x38, kWrite = 0x48, kFd = 0x78;

Fn g_orig_stdout = nullptr, g_orig_stdio = nullptr;
uint64_t g_stdout_write = 0, g_stdio_write = 0;
std::mutex g_lock;
std::string g_line[3];
std::atomic<long> g_lines{0};

long line_limit() {
    static const long n = [] {
        const char* e = std::getenv("NX_GUEST_STDOUT_LINES");
        return e ? std::atol(e) : 20000L;
    }();
    return n;
}

void take(int fd, uint64_t p, uint64_t n) {
    if (!p || n > (64u << 20)) return;
    std::lock_guard lk(g_lock);
    std::string& line = g_line[fd];
    for (uint64_t k = 0; k < n; k++) {
        char ch = char(ld<uint8_t>(p + k));
        if (ch == '\n' || line.size() >= 4000) {
            if (g_lines++ < line_limit()) log("guest%s: %s", fd == 2 ? " stderr" : "", line.c_str());
            line.clear();
            if (ch == '\n') continue;
        }
        if (ch != '\r') line += ch;
    }
}

void wrapped(CPU& c, Fn orig) {
    const uint64_t f = c.x[0];
    if (f) {
        int32_t fd = ld<int32_t>(f + kFd);
        if (fd == 1 || fd == 2) {
            uint64_t wbase = ld<uint64_t>(f + kWbase), wpos = ld<uint64_t>(f + kWpos);
            if (wbase && wpos > wbase) take(fd, wbase, wpos - wbase);
            take(fd, c.x[1], c.x[2]);
        }
    }
    orig(c);
}

void stdout_write(CPU& c) { wrapped(c, g_orig_stdout); }
void stdio_write(CPU& c) { wrapped(c, g_orig_stdio); }

// The flush function of the FILE behind the guest variable `sym` (stdout / stderr), or 0.
uint64_t flush_fn_of(const char* sym, int fd) {
    uint64_t var = find_symbol(sym);
    if (!var) return 0;
    uint64_t file = ld<uint64_t>(var);
    if (!file || ld<int32_t>(file + kFd) != fd) return 0;
    return ld<uint64_t>(file + kWrite);
}

bool patch(uint64_t fn, Fn host, Fn& orig) {
    const LoadedModule* m = module_at(fn);
    if (!m || !m->table) return false;
    Fn& slot = m->table[(fn - m->base) / 4];
    if (!slot) return false;
    orig = hook_original(m, fn - m->base);
    slot = host;
    return true;
}

}  // namespace

// From game::after_init: the C library is initialised (sdk constructors) by then.
void castlevania_guest_stdout_install() {
    const char* e = std::getenv("NX_GUEST_STDOUT");
    if (e && *e == '0') return;
    g_stdout_write = flush_fn_of("stdout", 1);
    g_stdio_write = flush_fn_of("stderr", 2);
    bool a = g_stdout_write && patch(g_stdout_write, stdout_write, g_orig_stdout);
    bool b = g_stdio_write && g_stdio_write != g_stdout_write && patch(g_stdio_write, stdio_write, g_orig_stdio);
    log("guest stdout: %s (stdout %s, stderr %s)", a || b ? "logged" : "NOT logged",
        g_stdout_write ? describe(g_stdout_write).c_str() : "?", g_stdio_write ? describe(g_stdio_write).c_str() : "?");
}

}  // namespace nx
