// Small services that only need to answer "yes, fine": parental controls, add-on content, logging, power.
#include <cstdlib>
#include <cstring>
#include "ipc.h"

namespace nx {

namespace {

std::shared_ptr<Service> make(const char* name, std::function<void(Service&)> setup = {}) {
    auto s = std::make_shared<Service>(name);
    if (setup) setup(*s);
    return s;
}

std::shared_ptr<Service> parental_control() {
    return make("IParentalControlService", [](Service& s) {
        s.cmds[1403] = [](IpcCtx& c) { c.push<uint8_t>(0); return 0u; };  // IsRestrictionEnabled
        s.cmds[1001] = [](IpcCtx&) { return 0u; };                          // CheckFreeCommunicationPermission
    });
}

void pctl(Service& s) {
    s.cmds[0] = [](IpcCtx& c) { c.push_object(parental_control()); return 0u; };  // CreateService
    s.cmds[1] = [](IpcCtx& c) { c.push_object(parental_control()); return 0u; };  // CreateServiceWithoutInitialize
}

ServiceRegistrar r_pctl("pctl", [] { return make("pctl", pctl); });
ServiceRegistrar r_pctl_s("pctl:s", [] { return make("pctl:s", pctl); });
ServiceRegistrar r_pctl_a("pctl:a", [] { return make("pctl:a", pctl); });
ServiceRegistrar r_pctl_r("pctl:r", [] { return make("pctl:r", pctl); });

ServiceRegistrar r_lm("lm", [] {
    return make("lm", [](Service& s) {
        s.cmds[0] = [](IpcCtx& c) { c.push_object(make("ILogger")); return 0u; };  // OpenLogger
    });
});

ServiceRegistrar r_apm("apm", [] {
    return make("apm", [](Service& s) {
        s.cmds[0] = [](IpcCtx& c) { c.push_object(make("ISession")); return 0u; };  // OpenSession
        s.cmds[1] = [](IpcCtx& c) {  // GetPerformanceMode: boost (docked), normal with NX_HANDHELD (svc_am.cpp)
            c.push<uint32_t>(std::getenv("NX_HANDHELD") ? 0 : 1);
            return 0u;
        };
    });
});

ServiceRegistrar r_aoc("aoc:u", [] {
    return make("aoc:u", [](Service& s) {
        s.cmds[2] = [](IpcCtx& c) { c.push<uint32_t>(0); return 0u; };  // CountAddOnContent (old)
        s.cmds[3] = [](IpcCtx& c) { c.push<uint32_t>(0); return 0u; };  // ListAddOnContent (old)
        s.cmds[7] = [](IpcCtx& c) { c.push<uint32_t>(0); return 0u; };
        s.cmds[8] = [](IpcCtx& c) {                                       // GetAddOnContentListChangedEvent
            auto e = std::make_shared<KEvent>();
            e->state = std::make_shared<EventState>();
            c.out_copy.push_back(handle_add(e));
            return 0u;
        };
    });
});

// set: the console's language and region (nn::settings::GetLanguageCode and friends), English (US) / Americas.
// Wonder reads none of it; Odyssey's sead::RegionLanguageMgr aborts without an answer. LanguageCode is 8 ASCII bytes.
ServiceRegistrar r_set("set", [] {
    return make("set", [](Service& s) {
        static const char kEnglish[8] = {'e', 'n', '-', 'U', 'S', 0, 0, 0};
        static const char kLanguages[][8] = {{'j', 'a'}, {'e', 'n', '-', 'U', 'S'}, {'f', 'r'}, {'d', 'e'}, {'i', 't'},
                                             {'e', 's'}, {'z', 'h', '-', 'C', 'N'}, {'k', 'o'}, {'n', 'l'}, {'p', 't'},
                                             {'r', 'u'}, {'z', 'h', '-', 'T', 'W'}, {'e', 'n', '-', 'G', 'B'},
                                             {'f', 'r', '-', 'C', 'A'}, {'e', 's', '-', '4', '1', '9'}};
        static constexpr uint32_t kLanguageCount = sizeof kLanguages / sizeof *kLanguages;
        s.cmds[0] = [](IpcCtx& c) {  // GetLanguageCode
            uint64_t code = 0;
            std::memcpy(&code, kEnglish, 8);
            c.push<uint64_t>(code);
            return 0u;
        };
        s.cmds[1] = [](IpcCtx& c) {  // GetAvailableLanguageCodes: out s32 count, buffer of codes
            // The whole list in nn::settings::Language order: the SDK caches it and LanguageCode::Make(i) indexes it.
            Buffer b = c.out_buf(0);
            uint32_t n = 0;
            for (; n < kLanguageCount && b.addr && b.size >= 8 * (n + 1); n++)
                std::memcpy(reinterpret_cast<void*>(b.addr + 8 * n), kLanguages[n], 8);
            c.push<int32_t>(int32_t(n));
            return 0u;
        };
        s.cmds[3] = [](IpcCtx& c) { c.push<int32_t>(int32_t(kLanguageCount)); return 0u; };  // GetAvailableLanguageCodeCount
        s.cmds[4] = [](IpcCtx& c) { c.push<int32_t>(1); return 0u; };  // GetRegionCode: 1 = Americas (USA)
    });
});

}  // namespace

}  // namespace nx
