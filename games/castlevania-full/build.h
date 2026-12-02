// The full game's builds: every main address the game files use, per update (offsets from main's base). The update in
// the data folder is told at run time (cv_build(): the typeinfo of Il2CppExceptionWrapper must name that class in the
// loaded main), so one binary serves both and a build it does not know gets no address at all: every install checks
// cv_build().known and leaves its patch out, rather than writing into the wrong code.
//
//   1.1.0 (v65536): the addresses found against the demo (game.cpp has how).
//   v131072 (2026-12-01, the user's dump): the managed methods and class slots by name from Il2CppDumper's script.json
//     (global-metadata.dat v31 + the code registration), cross-checked by the distances between neighbours, which match
//     1.1.0's (Render overloads 0xa0 apart, get_asset 0x1080 after; Update / OnPrepareCompleted 0x4d0); Runtime::Invoke
//     by its catch of Il2CppExceptionWrapper with the landing pad at +0x64, as in 1.1.0; the native Unity code (display
//     size) is 1.1.0's moved by -0xd260, checked on each one (the width / height getters, the return addresses after
//     their blr, the size table's 0x500); the sdk is byte-identical (md5 cfe284c3). The two class slots (RenderScaleManager,
//     UniversalRenderPipelineAsset) are what the game's own code loads (adrp + ldr in RenderScaleManager.Init /
//     SetRenderScale): a pointer to the metadata cell that holds the class; script.json gives the cell itself, one level
//     less, which read another class (-nan statics, a crash with NX_SCENE_SCALE; 2026-12-02).
#pragma once
#include <cstdint>

namespace nx {

struct CvBuild {
    const char* name;
    bool known;
    uint64_t runtime_invoke, wrapper_typeinfo;                         // managed_exceptions.cpp
    uint64_t video_update, video_on_prepare, video_loop_point;         // video_stub.cpp
    uint64_t get_platform, is_platform_switch;                         // font.cpp
    uint64_t set_target_frame_rate;                                    // frame_rate.cpp
    uint64_t rsm_init, rsm_set_render_scale, rsm_class_slot;           // scene_scale.cpp: RenderScaleManager
    uint64_t qs_get_names, qs_asset_at, gs_current_rp, gs_default_rp;  // QualitySettings / GraphicsSettings
    uint64_t urp_asset_class_slot, urp_get_asset, urp_render[2], urp_init_stacked;
    uint64_t cam_pixel_width, cam_pixel_height, cam_target_texture;
    uint64_t size_table, surface_create, surface_lr, get_width, get_height, screen_object;  // display_size.cpp
    uint64_t window_texture_lr[3];
};

// The build of the loaded main (the first call needs main loaded); a table of zeros with known = false otherwise.
const CvBuild& cv_build();

}  // namespace nx
