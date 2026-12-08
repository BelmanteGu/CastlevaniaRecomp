// Achievements for Station-Z (docs/castlevania/STATIONZ.md). Station-Z only reads: the port writes the list it shows,
// conquistas.json (format: sdk/android/README.md of the Station-Z repository), every time an achievement unlocks.
//
// The game tracks its 30 achievements itself (AchievementTracker, the Achievement assets ID_xxx_<name>) and reports
// them to the Switch through PlatformAchievementService (the service the Switch build creates, checked with
// NX_PROBE_ACH on 2026-12-07): Unlock(int index) (main+0x1DF8600) and Increment(AchievementIncrementData) (main+0x1DF7EC0;
// the struct {int AchievementIndex, IncrementValue, CurrentValue} comes in x1 / x2), indices 0..29, the two counting ones
// with their goal in AchievementsData.MaxValues (25 candles: 666, 28 distance: 19860). Both are wrapped here (the
// original still runs): the unlock is recorded with its date in the save folder (user/save/stationz_conquistas.txt,
// so it travels with the save and Station-Z's cloud copy) and conquistas.json is written again.
//
// Each entry also names its icon on the phone (imagem_local: <data>/conquistas/icons/<id>.jpg, which the launcher
// fills when it opens, AchievementIcons.java): the stationz-cloud library hands those files to the Station-Z app, and
// the on-screen notice uses them, so neither needs the network.
// The list (titles, texts, https images: Steam's icons of app 4231820) is assets/stationz/achievements.tsv of the APK
// (tools/castlevania_achievements.py; on the PC, <data>/stationz/achievements.tsv), in the phone's language (pt or en).
// Index 0 ("all achievements", the PS5 platinum) is also unlocked here once the other 29 are.
// Each new unlock is also queued for the on-screen notice (GameActivity polls castlevania_achievement_poll; the card
// follows Station-Z's sdk/GUIA-VISUAL-CONQUISTAS.md): "id \t title \t text \t image \t 1 when it completes 100%".
//
// Test without playing: a file <data>/stationz_test with achievement indices ("1 25") goes through unlock() exactly as
// the game's call does (the date recorded, conquistas.json written, the notice shown) and is deleted. Undo a test
// by removing its lines from user/save/stationz_conquistas.txt (the list is written again at the next start).
// v131072 only (dump.cs RVAs). NX_PROBE_ACH=1 (the study probe hooks the same methods) leaves this out.
#include <sys/stat.h>

#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <ctime>
#include <deque>
#include <fstream>
#include <map>
#include <mutex>
#include <sstream>
#include <string>
#include <vector>

#if defined(__ANDROID__)
#include <sys/system_properties.h>
#endif

#include <nx/runtime.h>

#include "build.h"
#include "platform.h"

namespace nx {
namespace {

constexpr uint64_t kUnlock = 0x1DF8600, kIncrement = 0x1DF7EC0;  // PlatformAchievementService (v131072)
constexpr int kCount = 30;
constexpr const char* kSlug = "castlevania-belmonts-curse";

struct Entry {
    int index = -1;
    std::string id, title, text, image;
};

std::mutex g_lock;
std::vector<Entry> g_list;                   // the phone's language, index order
std::map<std::string, std::string> g_dates;  // id -> ISO 8601 date of the unlock
Fn g_unlock_orig = nullptr, g_increment_orig = nullptr;
std::deque<std::string> g_notices;  // for the on-screen notice (castlevania_achievement_poll)

void notice(const Entry& e, bool complete) {  // under g_lock
    g_notices.push_back(e.id + "\t" + e.title + "\t" + e.text + "\t" + e.image + "\t" + (complete ? "1" : "0"));
    while (g_notices.size() > 32) g_notices.pop_front();
}

std::string language() {
    char v[128] = {};  // PROP_VALUE_MAX is 92
#if defined(__ANDROID__)
    if (__system_property_get("persist.sys.locale", v) <= 0) __system_property_get("ro.product.locale", v);
#endif
    return std::strncmp(v, "pt", 2) ? "en" : "pt";
}

std::string state_path() { return plat::data_root() + "/user/save/stationz_conquistas.txt"; }

std::string now_iso() {
    std::time_t t = std::time(nullptr);
    std::tm g{};
    gmtime_r(&t, &g);
    char b[32];
    std::strftime(b, sizeof b, "%Y-%m-%dT%H:%M:%SZ", &g);
    return b;
}

std::string json_string(const std::string& s) {
    std::string o = "\"";
    for (unsigned char ch : s) {
        if (ch == '"' || ch == '\\') o += '\\', o += char(ch);
        else if (ch < 0x20) {
            char b[8];
            std::snprintf(b, sizeof b, "\\u%04x", ch);
            o += b;
        } else o += char(ch);
    }
    return o + "\"";
}

bool read_table(std::string& text) {
#if defined(__ANDROID__)
    if (plat::read_apk_asset("stationz/achievements.tsv", text)) return true;
#endif
    std::ifstream f(plat::data_root() + "/stationz/achievements.tsv");
    if (!f) return false;
    std::stringstream ss;
    ss << f.rdbuf();
    text = ss.str();
    return true;
}

void load() {
    const std::string lang = language();
    std::string text;
    if (!read_table(text)) log("achievements: no stationz/achievements.tsv (tools/castlevania_achievements.py)");
    std::stringstream lines(text);
    for (std::string line; std::getline(lines, line);) {
        std::vector<std::string> f;
        std::stringstream ss(line);
        for (std::string x; std::getline(ss, x, '\t');) f.push_back(x);
        if (f.size() >= 6 && f[2] == lang) g_list.push_back({std::atoi(f[0].c_str()), f[1], f[3], f[4], f[5]});
    }
    std::ifstream st(state_path());
    for (std::string id, date; st >> id >> date;) g_dates.emplace(id, date);
    log("achievements: %zu in the list (%s), %zu unlocked (%s)", g_list.size(), lang.c_str(), g_dates.size(),
        state_path().c_str());
}

bool write_file(const std::string& path, const std::string& body) {
    const std::string dir = path.substr(0, path.rfind('/'));
    for (size_t k = 1; k < dir.size(); k++)
        if (dir[k] == '/') mkdir(dir.substr(0, k).c_str(), 0775);
    mkdir(dir.c_str(), 0775);
    const std::string tmp = path + ".tmp";
    FILE* f = std::fopen(tmp.c_str(), "wb");
    if (!f) return false;
    bool ok = std::fwrite(body.data(), 1, body.size(), f) == body.size();
    ok = std::fclose(f) == 0 && ok;
    return ok && std::rename(tmp.c_str(), path.c_str()) == 0;
}

// Under g_lock. The state file first (the truth), then the list where the manifest's ACHIEVEMENTS_DIR looks: the
// app's own folder (always writable) and Documents/Stationz (only with all-files access, else it just fails).
void publish() {
    std::string state;
    for (auto& [id, date] : g_dates) state += id + " " + date + "\n";
    write_file(state_path(), state);
    std::string j = "{\n  \"jogo\": \"" + std::string(kSlug) + "\",\n  \"versao\": 1,\n  \"atualizado_em\": \"" + now_iso() +
                    "\",\n  \"conquistas\": [\n";
    for (size_t k = 0; k < g_list.size(); k++) {
        const Entry& e = g_list[k];
        auto d = g_dates.find(e.id);
        j += "    {\"id\": " + json_string(e.id) + ", \"titulo\": " + json_string(e.title) + ", \"texto\": " +
             json_string(e.text) + ", \"imagem\": " + json_string(e.image) + ", \"imagem_local\": " +
             json_string(plat::data_root() + "/conquistas/icons/" + e.id + ".jpg") + ", \"desbloqueada_em\": " +
             (d == g_dates.end() ? std::string("null") : json_string(d->second)) + "}" +
             (k + 1 < g_list.size() ? ",\n" : "\n");
    }
    j += "  ]\n}\n";
    const bool own = write_file(plat::data_root() + "/conquistas/conquistas.json", j);
    write_file(std::string("/storage/emulated/0/Documents/Stationz/") + kSlug + "/conquistas.json", j);
    if (!own) log("achievements: conquistas.json not written in %s/conquistas", plat::data_root().c_str());
}

void unlock(int index, const char* how) {
    std::lock_guard lk(g_lock);
    const Entry* e = nullptr;
    for (const Entry& x : g_list)
        if (x.index == index) e = &x;
    if (!e) return log("achievements: index %d (%s) is not in the list", index, how);
    if (g_dates.count(e->id)) return;
    g_dates[e->id] = now_iso();
    log("achievements: %d %s unlocked (%s)", index, e->id.c_str(), how);
    bool all = true;  // the other 29: the platinum (index 0) too
    const Entry* platinum = nullptr;
    for (const Entry& x : g_list) {
        if (x.index == 0) platinum = &x;
        else all = all && g_dates.count(x.id);
    }
    const bool complete = all && platinum && !g_dates.count(platinum->id);
    if (complete) g_dates[platinum->id] = g_dates[e->id];
    notice(*e, e->index == 0);  // the platinum (the game's own Unlock(0)) gets the 100% card
    if (complete && e->index != 0) notice(*platinum, true);
    publish();
}

// void PlatformAchievementService.Unlock(int achievementIndex)
void service_unlock(CPU& c) {
    const int index = int32_t(c.x[1]);
    if (index >= 0 && index < kCount) unlock(index, "Unlock");
    g_unlock_orig(c);
}

// void PlatformAchievementService.Increment(AchievementIncrementData): x1 = index | increment << 32, x2 = current.
// The goal is the service's AchievementsData (+0x10) MaxValues (+0x20, int[]: length +0x18, items +0x20).
void service_increment(CPU& c) {
    const int index = int32_t(c.x[1]), current = int32_t(c.x[2]);
    const uint64_t data = c.x[0] ? ld<uint64_t>(c.x[0] + 0x10) : 0;
    const uint64_t maxes = data ? ld<uint64_t>(data + 0x20) : 0;
    const int goal = maxes && index >= 0 && uint64_t(index) < ld<uint64_t>(maxes + 0x18)
                         ? ld<int32_t>(maxes + 0x20 + 4 * uint64_t(index))
                         : 0;
    static int logged = 0;
    if (logged < 8) logged++, log("achievements: increment %d: %d of %d", index, current, goal);
    if (index >= 0 && index < kCount && goal > 0 && current >= goal) unlock(index, "Increment");
    g_increment_orig(c);
}

// <data>/stationz_test: indices to unlock as a test (see the top). Checked once a second on the pad-reading thread.
void test_tick() {
    static uint64_t next = 0;
    const uint64_t now = plat::monotonic_ns();
    if (now < next) return;
    next = now + 1'000'000'000ull;
    static const std::string path = plat::data_root() + "/stationz_test";
    std::ifstream f(path);
    if (!f) return;
    std::vector<int> idx;
    for (int k; f >> k;) idx.push_back(k);
    f.close();
    std::remove(path.c_str());
    for (int k : idx)
        if (k >= 0 && k < kCount) unlock(k, "test file");
}

}  // namespace

// GameActivity (game_activity_jni.cpp): the next notice to show, or "".
std::string castlevania_achievement_poll() {
    std::lock_guard lk(g_lock);
    if (g_notices.empty()) return {};
    std::string n = g_notices.front();
    g_notices.pop_front();
    return n;
}

// From game::after_init: the table entries exist by then (native mode turns them into branches at the entries).
void castlevania_achievements_install() {
    if (std::getenv("NX_PROBE_ACH") || !cv_build().known || cv_build().runtime_invoke != 0x54e570) return;  // v131072
    const LoadedModule* m = module_at(find_symbol("nnMain"));
    if (!m || !m->table || !m->table[kUnlock / 4] || !m->table[kIncrement / 4]) {
        log("achievements: PlatformAchievementService not in the table; not recorded");
        return;
    }
    {
        std::lock_guard lk(g_lock);
        load();
        if (!g_list.empty()) publish();  // the whole list, locked ones too, from the first run
    }
    g_unlock_orig = hook_original(m, kUnlock, true), m->table[kUnlock / 4] = service_unlock;
    g_increment_orig = hook_original(m, kIncrement, true), m->table[kIncrement / 4] = service_increment;
    plat::set_input_tick(test_tick);
}

}  // namespace nx
