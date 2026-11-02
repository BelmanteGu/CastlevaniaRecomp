// What the device offers that the Android performance plan (docs/nvn/android-perf/PLAN.md, phase 0) decides on:
// descriptor and pipeline extensions (R3, P1), dynamic state, present timing (P2), and the memory types (R5: is there
// a host-cached one for reading compute results back). Logged once, when the device is made.
#include <atomic>
#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

#include "nvn_vk.h"

namespace nx::nvn {

using namespace nx::vk;

namespace {
DeviceLimits g_limits;

std::string subgroup_names(VkSubgroupFeatureFlags f) {
    static const std::pair<VkSubgroupFeatureFlagBits, const char*> names[] = {
        {VK_SUBGROUP_FEATURE_BASIC_BIT, "basic"},     {VK_SUBGROUP_FEATURE_VOTE_BIT, "vote"},
        {VK_SUBGROUP_FEATURE_ARITHMETIC_BIT, "arith"}, {VK_SUBGROUP_FEATURE_BALLOT_BIT, "ballot"},
        {VK_SUBGROUP_FEATURE_SHUFFLE_BIT, "shuffle"}, {VK_SUBGROUP_FEATURE_SHUFFLE_RELATIVE_BIT, "shuffle-rel"},
        {VK_SUBGROUP_FEATURE_CLUSTERED_BIT, "clustered"}, {VK_SUBGROUP_FEATURE_QUAD_BIT, "quad"},
    };
    std::string out;
    for (auto& [bit, name] : names)
        if (f & bit) out += (out.empty() ? "" : " ") + std::string(name);
    return out.empty() ? "none" : out;
}
}  // namespace

const DeviceLimits& device_limits() { return g_limits; }

// The limits the shaders and the descriptor code lean on, and the subgroup support the 253 shaders that shuffle need
// (the 5,149 that only declared the capability are stripped, nvn_spirv_subgroup.cpp). Logged with a warning where the
// device is below what the code assumes: the log of a phone that cannot run the game then says why.
void read_device_limits(VkPhysicalDevice physical) {
    VkPhysicalDeviceSubgroupProperties sg{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SUBGROUP_PROPERTIES};
    VkPhysicalDeviceProperties2 p2{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2};
    p2.pNext = &sg;
    VkPhysicalDeviceProperties props{};
    if (p_vkGetPhysicalDeviceProperties2) {  // 1.1 core; null on a 1.0 instance
        p_vkGetPhysicalDeviceProperties2(physical, &p2);
        props = p2.properties;
        g_limits.subgroup_size = sg.subgroupSize;
        g_limits.subgroup_stages = sg.supportedStages;
        g_limits.subgroup_ops = sg.supportedOperations;
        g_limits.subgroup_known = true;
    } else {
        p_vkGetPhysicalDeviceProperties(physical, &props);
    }
    const VkPhysicalDeviceLimits& l = props.limits;
    g_limits.max_uniform_range = l.maxUniformBufferRange;
    g_limits.max_storage_range = l.maxStorageBufferRange;
    g_limits.per_stage_uniform = l.maxPerStageDescriptorUniformBuffers;
    g_limits.per_stage_storage = l.maxPerStageDescriptorStorageBuffers;
    g_limits.per_stage_sampled = l.maxPerStageDescriptorSampledImages;
    g_limits.per_stage_samplers = l.maxPerStageDescriptorSamplers;
    g_limits.per_stage_storage_images = l.maxPerStageDescriptorStorageImages;
    g_limits.shared_memory = l.maxComputeSharedMemorySize;
    log("nvn/vk: limits: uniform range %u, storage range %u, per stage: %u uniform %u storage %u sampled images %u samplers "
        "%u storage images, compute shared memory %u, bound sets %u, colour attachments %u, vertex bindings %u",
        l.maxUniformBufferRange, l.maxStorageBufferRange, l.maxPerStageDescriptorUniformBuffers,
        l.maxPerStageDescriptorStorageBuffers, l.maxPerStageDescriptorSampledImages, l.maxPerStageDescriptorSamplers,
        l.maxPerStageDescriptorStorageImages, l.maxComputeSharedMemorySize, l.maxBoundDescriptorSets,
        l.maxColorAttachments, l.maxVertexInputBindings);
    if (g_limits.subgroup_known) {
        std::string stages;
        if (sg.supportedStages & VK_SHADER_STAGE_VERTEX_BIT) stages += " vertex";
        if (sg.supportedStages & VK_SHADER_STAGE_FRAGMENT_BIT) stages += " fragment";
        if (sg.supportedStages & VK_SHADER_STAGE_COMPUTE_BIT) stages += " compute";
        log("nvn/vk: subgroup: size %u, stages%s, operations: %s", sg.subgroupSize, stages.empty() ? " none" : stages.c_str(),
            subgroup_names(sg.supportedOperations).c_str());
        if (!(sg.supportedStages & VK_SHADER_STAGE_FRAGMENT_BIT) || !(sg.supportedOperations & VK_SUBGROUP_FEATURE_SHUFFLE_BIT))
            log("nvn/vk: WARNING: the device runs no subgroup shuffle in the fragment stage: the 253 fragment shaders that "
                "shuffle (derivative tricks) may fail to compile; their pipelines are skipped");
    }
    // What the code does: a 64 KB range for the banks a shader indexes (nvn_sets.cpp), 32 KB of shared memory for
    // compute (nvn_spirv_patch.cpp), four descriptor sets, 16 vertex streams and attributes, up to 8 colour targets.
    if (l.maxUniformBufferRange < 0x10000)
        log("nvn/vk: WARNING: uniform range %u is below the 64 KB the indexed banks need: ranges are clamped, reads past "
            "it are out of bounds", l.maxUniformBufferRange);
    if (l.maxComputeSharedMemorySize < 32768)
        log("nvn/vk: WARNING: compute shared memory %u is below the 32 KB the compute shaders declare", l.maxComputeSharedMemorySize);
    if (l.maxBoundDescriptorSets < 4) log("nvn/vk: WARNING: only %u descriptor sets (the layouts use 4)", l.maxBoundDescriptorSets);
    if (l.maxVertexInputBindings < 16 || l.maxVertexInputAttributes < 16)
        log("nvn/vk: WARNING: %u vertex bindings and %u attributes (the pipelines use up to 16 of each)", l.maxVertexInputBindings,
            l.maxVertexInputAttributes);
    if (l.maxColorAttachments < 8) log("nvn/vk: WARNING: %u colour attachments (up to 8 are used)", l.maxColorAttachments);
}

void note_stage_descriptors(const char* shader, uint32_t uniform, uint32_t storage, uint32_t sampled, uint32_t samplers,
                            uint32_t storage_images) {
    static bool warned[5] = {};
    struct Check { const char* what; uint32_t used, limit; };
    const Check checks[5] = {{"uniform buffers", uniform, g_limits.per_stage_uniform},
                             {"storage buffers", storage, g_limits.per_stage_storage},
                             {"sampled images", sampled, g_limits.per_stage_sampled},
                             {"samplers", samplers, g_limits.per_stage_samplers},
                             {"storage images", storage_images, g_limits.per_stage_storage_images}};
    for (int k = 0; k < 5; k++)
        if (checks[k].used > checks[k].limit && !warned[k]) {
            warned[k] = true;
            log("nvn/vk: WARNING: shader %s has %u %s in one stage, the device allows %u: its pipeline cannot be made", shader,
                checks[k].used, checks[k].what, checks[k].limit);
        }
}

// NX_DEBUG: the device, all of it, in nx.log. What a phone that cannot run the game needs to be understood from the file
// alone: which driver (name, version, build ids), which limits and features it has and lacks, which extensions, and which
// formats it can sample, render to and blend. Read-only: queries only.
void log_vulkan_report(VkPhysicalDevice physical, const std::vector<VkExtensionProperties>& extensions) {
    auto has_ext = [&](const char* name) {
        for (const VkExtensionProperties& e : extensions)
            if (std::strcmp(e.extensionName, name) == 0) return true;
        return false;
    };
    VkPhysicalDeviceProperties props{};
    VkPhysicalDeviceDriverProperties drv{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES};
    VkPhysicalDeviceIDProperties ids{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ID_PROPERTIES};
    bool have_drv = false, have_ids = false;
    p_vkGetPhysicalDeviceProperties(physical, &props);
    if (p_vkGetPhysicalDeviceProperties2) {
        VkPhysicalDeviceProperties2 p2{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2};
        have_ids = true;
        p2.pNext = &ids;
        if (props.apiVersion >= VK_API_VERSION_1_2 || has_ext("VK_KHR_driver_properties")) {
            have_drv = true;
            ids.pNext = &drv;
        }
        p_vkGetPhysicalDeviceProperties2(physical, &p2);
    }
    static const char* const types[] = {"other", "integrated GPU", "discrete GPU", "virtual GPU", "CPU"};
    log("vkreport: device \"%s\" (%s), vendor %#x device %#x, API %u.%u.%u, driver version %#x (%u.%u.%u)", props.deviceName,
        props.deviceType < 5 ? types[props.deviceType] : "?", props.vendorID, props.deviceID, VK_API_VERSION_MAJOR(props.apiVersion),
        VK_API_VERSION_MINOR(props.apiVersion), VK_API_VERSION_PATCH(props.apiVersion), props.driverVersion,
        props.driverVersion >> 22, (props.driverVersion >> 12) & 0x3ff, props.driverVersion & 0xfff);
    if (have_drv)
        log("vkreport: driver id %d \"%s\" info \"%s\" conformance %u.%u.%u.%u", int(drv.driverID), drv.driverName, drv.driverInfo,
            drv.conformanceVersion.major, drv.conformanceVersion.minor, drv.conformanceVersion.subminor, drv.conformanceVersion.patch);
    auto hex16 = [](const uint8_t* u) {
        char b[40];
        for (int k = 0; k < 16; k++) std::snprintf(b + 2 * k, 3, "%02x", u[k]);
        return std::string(b);
    };
    log("vkreport: pipeline cache uuid %s%s%s%s%s", hex16(props.pipelineCacheUUID).c_str(), have_ids ? ", device uuid " : "",
        have_ids ? hex16(ids.deviceUUID).c_str() : "", have_ids ? ", driver uuid " : "", have_ids ? hex16(ids.driverUUID).c_str() : "");

    // Every limit the code could be near, six to a line.
    const VkPhysicalDeviceLimits& l = props.limits;
    std::string line;
    int per = 0;
    auto lim = [&](const char* name, uint64_t v) {
        char one[96];
        std::snprintf(one, sizeof one, "%s%s=%llu", line.empty() ? "" : " ", name, (unsigned long long)v);
        line += one;
        if (++per == 5) log("vkreport: limits: %s", line.c_str()), line.clear(), per = 0;
    };
#define LIM(x) lim(#x, l.x)
    LIM(maxImageDimension1D), LIM(maxImageDimension2D), LIM(maxImageDimension3D), LIM(maxImageDimensionCube), LIM(maxImageArrayLayers),
        LIM(maxTexelBufferElements), LIM(maxUniformBufferRange), LIM(maxStorageBufferRange), LIM(maxPushConstantsSize),
        LIM(maxMemoryAllocationCount), LIM(maxSamplerAllocationCount), LIM(bufferImageGranularity), LIM(maxBoundDescriptorSets),
        LIM(maxPerStageDescriptorSamplers), LIM(maxPerStageDescriptorUniformBuffers), LIM(maxPerStageDescriptorStorageBuffers),
        LIM(maxPerStageDescriptorSampledImages), LIM(maxPerStageDescriptorStorageImages), LIM(maxPerStageResources),
        LIM(maxDescriptorSetSamplers), LIM(maxDescriptorSetUniformBuffers), LIM(maxDescriptorSetUniformBuffersDynamic),
        LIM(maxDescriptorSetStorageBuffers), LIM(maxDescriptorSetStorageBuffersDynamic), LIM(maxDescriptorSetSampledImages),
        LIM(maxDescriptorSetStorageImages), LIM(maxVertexInputAttributes), LIM(maxVertexInputBindings),
        LIM(maxVertexInputAttributeOffset), LIM(maxVertexInputBindingStride), LIM(maxVertexOutputComponents),
        LIM(maxFragmentInputComponents), LIM(maxFragmentOutputAttachments), LIM(maxFragmentDualSrcAttachments),
        LIM(maxFragmentCombinedOutputResources), LIM(maxComputeSharedMemorySize), LIM(maxComputeWorkGroupInvocations),
        LIM(maxComputeWorkGroupSize[0]), LIM(maxComputeWorkGroupSize[1]), LIM(maxComputeWorkGroupSize[2]), LIM(maxDrawIndexedIndexValue),
        LIM(maxDrawIndirectCount), LIM(maxViewports), LIM(maxFramebufferWidth), LIM(maxFramebufferHeight), LIM(maxFramebufferLayers),
        LIM(maxColorAttachments), LIM(minMemoryMapAlignment), LIM(minTexelBufferOffsetAlignment), LIM(minUniformBufferOffsetAlignment),
        LIM(minStorageBufferOffsetAlignment), LIM(nonCoherentAtomSize), LIM(optimalBufferCopyOffsetAlignment),
        LIM(optimalBufferCopyRowPitchAlignment), LIM(framebufferColorSampleCounts), LIM(framebufferDepthSampleCounts),
        LIM(sampledImageColorSampleCounts), LIM(timestampComputeAndGraphics);
#undef LIM
    if (!line.empty()) log("vkreport: limits: %s", line.c_str());
    log("vkreport: limits: maxSamplerAnisotropy=%.1f maxSamplerLodBias=%.1f timestampPeriod=%.2f ns pointSizeRange=%.1f..%.1f", l.maxSamplerAnisotropy,
        l.maxSamplerLodBias, l.timestampPeriod, l.pointSizeRange[0], l.pointSizeRange[1]);

    // The core features, as two lists: the missing ones are what to look at.
    static const char* const names[55] = {
        "robustBufferAccess", "fullDrawIndexUint32", "imageCubeArray", "independentBlend", "geometryShader", "tessellationShader",
        "sampleRateShading", "dualSrcBlend", "logicOp", "multiDrawIndirect", "drawIndirectFirstInstance", "depthClamp",
        "depthBiasClamp", "fillModeNonSolid", "depthBounds", "wideLines", "largePoints", "alphaToOne", "multiViewport",
        "samplerAnisotropy", "textureCompressionETC2", "textureCompressionASTC_LDR", "textureCompressionBC", "occlusionQueryPrecise",
        "pipelineStatisticsQuery", "vertexPipelineStoresAndAtomics", "fragmentStoresAndAtomics", "shaderTessellationAndGeometryPointSize",
        "shaderImageGatherExtended", "shaderStorageImageExtendedFormats", "shaderStorageImageMultisample",
        "shaderStorageImageReadWithoutFormat", "shaderStorageImageWriteWithoutFormat", "shaderUniformBufferArrayDynamicIndexing",
        "shaderSampledImageArrayDynamicIndexing", "shaderStorageBufferArrayDynamicIndexing", "shaderStorageImageArrayDynamicIndexing",
        "shaderClipDistance", "shaderCullDistance", "shaderFloat64", "shaderInt64", "shaderInt16", "shaderResourceResidency",
        "shaderResourceMinLod", "sparseBinding", "sparseResidencyBuffer", "sparseResidencyImage2D", "sparseResidencyImage3D",
        "sparseResidency2Samples", "sparseResidency4Samples", "sparseResidency8Samples", "sparseResidency16Samples",
        "sparseResidencyAliased", "variableMultisampleRate", "inheritedQueries"};
    VkPhysicalDeviceFeatures f{};
    p_vkGetPhysicalDeviceFeatures(physical, &f);
    const VkBool32* flags = reinterpret_cast<const VkBool32*>(&f);
    std::string on, off;
    for (int k = 0; k < 55; k++) (flags[k] ? on : off) += std::string(on.empty() && flags[k] ? "" : off.empty() && !flags[k] ? "" : " ") + names[k];
    log("vkreport: features present: %s", on.c_str());
    log("vkreport: features MISSING: %s", off.c_str());

    // All device extensions, sorted, so a missing or extra one is visible.
    std::vector<std::string> ext_names;
    for (const VkExtensionProperties& e : extensions) ext_names.push_back(std::string(e.extensionName) + "." + std::to_string(e.specVersion));
    std::sort(ext_names.begin(), ext_names.end());
    log("vkreport: %zu device extensions", ext_names.size());
    line.clear();
    for (const std::string& n : ext_names) {
        if (line.size() + n.size() > 200) log("vkreport: ext: %s", line.c_str()), line.clear();
        line += (line.empty() ? "" : " ") + n;
    }
    if (!line.empty()) log("vkreport: ext: %s", line.c_str());

    // Queue families and memory heaps.
    uint32_t nq = 0;
    p_vkGetPhysicalDeviceQueueFamilyProperties(physical, &nq, nullptr);
    std::vector<VkQueueFamilyProperties> qf(nq);
    p_vkGetPhysicalDeviceQueueFamilyProperties(physical, &nq, qf.data());
    for (uint32_t k = 0; k < nq; k++)
        log("vkreport: queue family %u: %u queues, %s%s%s%s, timestamp bits %u", k, qf[k].queueCount, qf[k].queueFlags & VK_QUEUE_GRAPHICS_BIT ? "graphics " : "",
            qf[k].queueFlags & VK_QUEUE_COMPUTE_BIT ? "compute " : "", qf[k].queueFlags & VK_QUEUE_TRANSFER_BIT ? "transfer " : "",
            qf[k].queueFlags & VK_QUEUE_SPARSE_BINDING_BIT ? "sparse" : "", qf[k].timestampValidBits);
    VkPhysicalDeviceMemoryProperties mp{};
    p_vkGetPhysicalDeviceMemoryProperties(physical, &mp);
    for (uint32_t k = 0; k < mp.memoryHeapCount; k++)
        log("vkreport: memory heap %u: %llu MB%s", k, (unsigned long long)(mp.memoryHeaps[k].size >> 20),
            mp.memoryHeaps[k].flags & VK_MEMORY_HEAP_DEVICE_LOCAL_BIT ? " device local" : "");

    // What each format can do (optimal tiling): S sampled, L linear filter, C colour target, B blend, X storage, D depth/stencil
    // target, T transfer source and destination. A format missing here is decoded or converted by the runtime.
    struct F { VkFormat format; const char* name; };
    static const F formats[] = {
        {VK_FORMAT_R8_UNORM, "R8"}, {VK_FORMAT_R8G8_UNORM, "R8G8"}, {VK_FORMAT_R8G8B8A8_UNORM, "RGBA8"}, {VK_FORMAT_R8G8B8A8_SRGB, "RGBA8_SRGB"},
        {VK_FORMAT_B8G8R8A8_UNORM, "BGRA8"}, {VK_FORMAT_B8G8R8A8_SRGB, "BGRA8_SRGB"}, {VK_FORMAT_A2B10G10R10_UNORM_PACK32, "A2B10G10R10"},
        {VK_FORMAT_B10G11R11_UFLOAT_PACK32, "R11G11B10F"}, {VK_FORMAT_E5B9G9R9_UFLOAT_PACK32, "RGB9E5"}, {VK_FORMAT_R16_SFLOAT, "R16F"},
        {VK_FORMAT_R16G16_SFLOAT, "RG16F"}, {VK_FORMAT_R16G16B16A16_SFLOAT, "RGBA16F"}, {VK_FORMAT_R32_SFLOAT, "R32F"},
        {VK_FORMAT_R32G32B32A32_SFLOAT, "RGBA32F"}, {VK_FORMAT_R5G6B5_UNORM_PACK16, "R5G6B5"}, {VK_FORMAT_A1R5G5B5_UNORM_PACK16, "A1R5G5B5"},
        {VK_FORMAT_A4B4G4R4_UNORM_PACK16, "A4B4G4R4"}, {VK_FORMAT_D16_UNORM, "D16"}, {VK_FORMAT_D32_SFLOAT, "D32F"},
        {VK_FORMAT_D24_UNORM_S8_UINT, "D24S8"}, {VK_FORMAT_D32_SFLOAT_S8_UINT, "D32FS8"}, {VK_FORMAT_S8_UINT, "S8"},
        {VK_FORMAT_BC1_RGBA_UNORM_BLOCK, "BC1"}, {VK_FORMAT_BC1_RGBA_SRGB_BLOCK, "BC1_SRGB"}, {VK_FORMAT_BC2_UNORM_BLOCK, "BC2"},
        {VK_FORMAT_BC3_UNORM_BLOCK, "BC3"}, {VK_FORMAT_BC3_SRGB_BLOCK, "BC3_SRGB"}, {VK_FORMAT_BC4_UNORM_BLOCK, "BC4"},
        {VK_FORMAT_BC5_UNORM_BLOCK, "BC5"}, {VK_FORMAT_BC6H_UFLOAT_BLOCK, "BC6H"}, {VK_FORMAT_BC7_UNORM_BLOCK, "BC7"},
        {VK_FORMAT_BC7_SRGB_BLOCK, "BC7_SRGB"}, {VK_FORMAT_ASTC_4x4_UNORM_BLOCK, "ASTC4x4"}, {VK_FORMAT_ASTC_4x4_SRGB_BLOCK, "ASTC4x4_SRGB"},
        {VK_FORMAT_ASTC_6x6_UNORM_BLOCK, "ASTC6x6"}, {VK_FORMAT_ASTC_8x8_UNORM_BLOCK, "ASTC8x8"}, {VK_FORMAT_ASTC_8x8_SRGB_BLOCK, "ASTC8x8_SRGB"},
        {VK_FORMAT_ASTC_10x10_UNORM_BLOCK, "ASTC10x10"}, {VK_FORMAT_ASTC_10x10_SRGB_BLOCK, "ASTC10x10_SRGB"},
        {VK_FORMAT_ETC2_R8G8B8A8_UNORM_BLOCK, "ETC2"}};
    line.clear();
    per = 0;
    for (const F& fm : formats) {
        VkFormatProperties fp{};
        p_vkGetPhysicalDeviceFormatProperties(physical, fm.format, &fp);
        const VkFormatFeatureFlags o = fp.optimalTilingFeatures;
        char flagstr[16];
        std::snprintf(flagstr, sizeof flagstr, "%s%s%s%s%s%s%s", o & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT ? "S" : "",
                      o & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT ? "L" : "", o & VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT ? "C" : "",
                      o & VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BLEND_BIT ? "B" : "", o & VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT ? "X" : "",
                      o & VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT ? "D" : "",
                      (o & VK_FORMAT_FEATURE_TRANSFER_SRC_BIT) && (o & VK_FORMAT_FEATURE_TRANSFER_DST_BIT) ? "T" : "");
        char one[64];
        std::snprintf(one, sizeof one, "%s%s=%s", line.empty() ? "" : " ", fm.name, flagstr[0] ? flagstr : "-");
        line += one;
        if (++per == 6) log("vkreport: formats: %s", line.c_str()), line.clear(), per = 0;
    }
    if (!line.empty()) log("vkreport: formats: %s", line.c_str());
}

void log_device_caps(VkPhysicalDevice physical, const std::vector<VkExtensionProperties>& extensions) {
    static const char* const wanted[] = {
        "VK_KHR_push_descriptor",          "VK_EXT_descriptor_buffer",        "VK_KHR_descriptor_update_template",
        "VK_EXT_graphics_pipeline_library", "VK_EXT_robustness2",              "VK_EXT_extended_dynamic_state",
        "VK_EXT_extended_dynamic_state2",  "VK_EXT_extended_dynamic_state3",  "VK_GOOGLE_display_timing",
        "VK_KHR_present_wait",             "VK_KHR_present_id",               "VK_EXT_attachment_feedback_loop_layout",
        "VK_KHR_dynamic_rendering_local_read", "VK_QCOM_render_pass_store_ops", "VK_EXT_load_store_op_none",
    };
    std::string have, missing;
    for (const char* w : wanted) {
        bool found = false;
        for (const VkExtensionProperties& e : extensions) found = found || std::strcmp(e.extensionName, w) == 0;
        std::string& list = found ? have : missing;
        if (!list.empty()) list += " ";
        list += w;
    }
    log("nvn/vk: extensions present: %s", have.c_str());
    log("nvn/vk: extensions missing: %s", missing.c_str());
    VkPhysicalDeviceMemoryProperties mp{};
    p_vkGetPhysicalDeviceMemoryProperties(physical, &mp);
    std::string types;
    for (uint32_t k = 0; k < mp.memoryTypeCount; k++) {
        VkMemoryPropertyFlags f = mp.memoryTypes[k].propertyFlags;
        types += " " + std::to_string(k) + ":";
        if (f & VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT) types += "D";
        if (f & VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT) types += "V";
        if (f & VK_MEMORY_PROPERTY_HOST_COHERENT_BIT) types += "C";
        if (f & VK_MEMORY_PROPERTY_HOST_CACHED_BIT) types += "$";
        if (f & VK_MEMORY_PROPERTY_LAZILY_ALLOCATED_BIT) types += "L";
        types += "/h" + std::to_string(mp.memoryTypes[k].heapIndex);
    }
    log("nvn/vk: memory types (D device-local, V host-visible, C coherent, $ cached, L lazy):%s", types.c_str());
}

// NVN's R11G11B10F (0x3f) as B10G11R11_UFLOAT_PACK32 (docs/nvn/android-perf/PHASE4.md G2): the same bits (R in 0-10,
// G 11-21, B 22-31), half the bytes of the RGBA16F it is stored as elsewhere, for every load, store and sample of the
// HDR chain. Vulkan converts negative results to 0 as Maxwell does; Metal wrote Inf/NaN into it (the green screens of
// nvn_format.cpp), so MoltenVK keeps RGBA16F. Android, when the format can be rendered to, blended, sampled with a
// linear filter and copied; NX_R11G11B10_EMULATE=1: RGBA16F there too.
bool native_r11g11b10() {
    static std::atomic<int> state{-1};
    int s = state.load(std::memory_order_acquire);
    if (s >= 0) return s == 1;
#if defined(__ANDROID__)
    if (!vk_physical()) return false;  // asked before the device exists: not decided yet
    const VkFormatFeatureFlags need = VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BLEND_BIT |
                                      VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT |
                                      VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT |
                                      VK_FORMAT_FEATURE_TRANSFER_SRC_BIT | VK_FORMAT_FEATURE_TRANSFER_DST_BIT;
    VkFormatProperties fp{};
    p_vkGetPhysicalDeviceFormatProperties(vk_physical(), VK_FORMAT_B10G11R11_UFLOAT_PACK32, &fp);
    bool on = (fp.optimalTilingFeatures & need) == need && !std::getenv("NX_R11G11B10_EMULATE");
    log("nvn/vk: R11G11B10F %s (format features %#x)", on ? "native (B10G11R11_UFLOAT)" : "as RGBA16F",
        unsigned(fp.optimalTilingFeatures));
#else
    bool on = false;
#endif
    state.store(on ? 1 : 0, std::memory_order_release);
    return on;
}

// Image flags that keep Adreno's framebuffer compression (PHASE4.md G1a): MUTABLE_FORMAT only with a format list.
// Android by default (NX_UBWC_FLAGS=0: every colour image mutable, as before); elsewhere NX_UBWC_FLAGS=1.
bool ubwc_flags() {
    static const bool on = [] {
        const char* e = std::getenv("NX_UBWC_FLAGS");
#if defined(__ANDROID__)
        return !(e && e[0] == '0');
#else
        return e && e[0] == '1';
#endif
    }();
    return on;
}

// The upload ring takes ~11 MB of CPU writes per course frame (copies and zero padding). Host-visible coherent memory
// is write-combined (uncached) on Adreno; NX_RING_CACHED=1 asks for a host-cached coherent type first, where the GPU
// snoops the CPU's caches (PLAN.md R5).
//
// NX_RING_DEVICE=1 (experiment, off by default; docs/castlevania/studies/performance-1510.md): on a discrete GPU with a
// resizable BAR (a DEVICE_LOCAL + HOST_VISIBLE type in a heap of 1 GiB or more), the ring goes into video memory. The
// default type is system memory: every vertex, index and uniform the GPU reads crosses PCIe on each read (Castlevania
// gameplay binds ~30 MB a frame from the ring on the RTX 3050). CPU writes to it are write-combined (fine for memcpy);
// CPU reads are uncached and slow: compute write-backs (nvn_written.cpp) read the ring, so a game with many
// dispatches should leave this off.
uint32_t upload_memory_type(uint32_t bits) {
    const VkMemoryPropertyFlags plain = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
    if (const char* d = std::getenv("NX_RING_DEVICE"); d && d[0] == '1') {
        VkPhysicalDeviceMemoryProperties mp{};
        p_vkGetPhysicalDeviceMemoryProperties(vk_physical(), &mp);
        const VkMemoryPropertyFlags want = plain | VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT;
        for (uint32_t k = 0; k < mp.memoryTypeCount; k++) {
            const VkMemoryType& t = mp.memoryTypes[k];
            if (bits >> k & 1 && (t.propertyFlags & want) == want && mp.memoryHeaps[t.heapIndex].size >= (1ull << 30)) {
                log("nvn/vk: upload ring in device-local host-visible memory (type %u, heap %u of %llu MB)", k,
                    t.heapIndex, (unsigned long long)(mp.memoryHeaps[t.heapIndex].size >> 20));
                return k;
            }
        }
        log("nvn/vk: NX_RING_DEVICE: no device-local host-visible type in a heap of 1 GiB or more: system memory");
    }
    const char* e = std::getenv("NX_RING_CACHED");
    if (e && e[0] == '1') {
        VkPhysicalDeviceMemoryProperties mp{};
        p_vkGetPhysicalDeviceMemoryProperties(vk_physical(), &mp);
        for (uint32_t k = 0; k < mp.memoryTypeCount; k++)
            if (bits >> k & 1 && (mp.memoryTypes[k].propertyFlags & (plain | VK_MEMORY_PROPERTY_HOST_CACHED_BIT)) ==
                                     (plain | VK_MEMORY_PROPERTY_HOST_CACHED_BIT)) {
                log("nvn/vk: upload ring in host-cached memory (type %u)", k);
                return k;
            }
    }
    return memory_type(bits, plain);
}

}  // namespace nx::nvn
