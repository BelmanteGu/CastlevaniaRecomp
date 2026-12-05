// libcastleprobe.so: the launcher's driver test (DriverProbeService.nativeTest, in a process of its own with a 20 s
// watchdog). Opens the chosen Vulkan driver the way the game does (libadrenotools, platform_android.cpp), makes an
// instance and a device, and says what it found. "OK ..." means it works (DriverProbe reads the prefix); "ERRO: ..."
// otherwise. A driver that crashes takes only this process down.
#include <dlfcn.h>
#include <jni.h>

#include <cstdio>
#include <string>

#include <adrenotools/driver.h>
#include <vulkan/vulkan.h>

namespace {
std::string utf(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string r = c ? c : "";
    if (c) env->ReleaseStringUTFChars(s, c);
    return r;
}

std::string test(const std::string& hooks, const std::string& dir, const std::string& file) {
    void* lib = adrenotools_open_libvulkan(RTLD_NOW, ADRENOTOOLS_DRIVER_CUSTOM, nullptr, hooks.c_str(), dir.c_str(),
                                           file.c_str(), nullptr, nullptr);
    if (!lib) {
        const char* e = dlerror();
        return std::string("ERRO: o driver não abriu (") + (e ? e : "?") + ")";
    }
    auto gipa = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(lib, "vkGetInstanceProcAddr"));
    if (!gipa) return "ERRO: o driver não tem vkGetInstanceProcAddr";
    auto create = reinterpret_cast<PFN_vkCreateInstance>(gipa(nullptr, "vkCreateInstance"));
    VkApplicationInfo ai{VK_STRUCTURE_TYPE_APPLICATION_INFO};
    ai.apiVersion = VK_API_VERSION_1_1;
    VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ci.pApplicationInfo = &ai;
    VkInstance inst = VK_NULL_HANDLE;
    VkResult r = create ? create(&ci, nullptr, &inst) : VK_ERROR_INITIALIZATION_FAILED;
    if (r != VK_SUCCESS) return "ERRO: vkCreateInstance falhou (" + std::to_string(int(r)) + ")";
    auto enumerate = reinterpret_cast<PFN_vkEnumeratePhysicalDevices>(gipa(inst, "vkEnumeratePhysicalDevices"));
    auto props = reinterpret_cast<PFN_vkGetPhysicalDeviceProperties>(gipa(inst, "vkGetPhysicalDeviceProperties"));
    auto qprops = reinterpret_cast<PFN_vkGetPhysicalDeviceQueueFamilyProperties>(
        gipa(inst, "vkGetPhysicalDeviceQueueFamilyProperties"));
    auto mkdev = reinterpret_cast<PFN_vkCreateDevice>(gipa(inst, "vkCreateDevice"));
    auto destroy = reinterpret_cast<PFN_vkDestroyInstance>(gipa(inst, "vkDestroyInstance"));
    uint32_t n = 1;
    VkPhysicalDevice pd = VK_NULL_HANDLE;
    std::string out;
    if (!enumerate || enumerate(inst, &n, &pd) < 0 || !n || !pd) {
        out = "ERRO: nenhuma GPU encontrada pelo driver";
    } else {
        VkPhysicalDeviceProperties p{};
        props(pd, &p);
        // A device with one graphics queue: what the game makes first.
        uint32_t qn = 0;
        qprops(pd, &qn, nullptr);
        float prio = 1.0f;
        VkDeviceQueueCreateInfo qi{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
        qi.queueFamilyIndex = 0, qi.queueCount = 1, qi.pQueuePriorities = &prio;
        VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
        di.queueCreateInfoCount = 1, di.pQueueCreateInfos = &qi;
        VkDevice dev = VK_NULL_HANDLE;
        VkResult dr = qn && mkdev ? mkdev(pd, &di, nullptr, &dev) : VK_ERROR_INITIALIZATION_FAILED;
        char b[400];
        if (dr == VK_SUCCESS) {
            auto destroy_dev = reinterpret_cast<PFN_vkDestroyDevice>(gipa(inst, "vkDestroyDevice"));
            if (destroy_dev) destroy_dev(dev, nullptr);
            std::snprintf(b, sizeof b, "OK: %s, Vulkan %u.%u.%u, driver 0x%x", p.deviceName, VK_API_VERSION_MAJOR(p.apiVersion),
                          VK_API_VERSION_MINOR(p.apiVersion), VK_API_VERSION_PATCH(p.apiVersion), p.driverVersion);
        } else {
            std::snprintf(b, sizeof b, "ERRO: %s: vkCreateDevice falhou (%d)", p.deviceName, int(dr));
        }
        out = b;
    }
    if (destroy) destroy(inst, nullptr);
    return out;
}
}  // namespace

extern "C" JNIEXPORT jstring JNICALL Java_io_github_belmantegu_castlevaniarecomp_DriverProbeService_nativeTest(
    JNIEnv* env, jclass, jstring hook_dir, jstring driver_dir, jstring library) {
    std::string hooks = utf(env, hook_dir), dir = utf(env, driver_dir), file = utf(env, library);
    if (!hooks.empty() && hooks.back() != '/') hooks += '/';
    return env->NewStringUTF(test(hooks, dir, file).c_str());
}
