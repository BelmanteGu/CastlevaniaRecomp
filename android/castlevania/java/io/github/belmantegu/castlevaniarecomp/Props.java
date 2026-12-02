package io.github.belmantegu.castlevaniarecomp;

import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
final class Props {
    static final String T_IMAGE = "image";
    static final String T_PERF = "perf";
    static final String T_CONTROLS = "controls";
    static final String T_DRIVER = "driver";
    static final String T_AUDIO = "audio";
    static final String T_DATA = "data";
    static final String T_DIAG = "diag";
    static final String T_ABOUT = "about";
    static final String[] TABS = {T_IMAGE, T_PERF, T_CONTROLS, T_DRIVER, T_AUDIO, T_DATA, T_DIAG, T_ABOUT};
    private static final String[] OFF_ON = {"0", "1"};
    private static final String[] OFF_ON_EN = {"Off", "On"};
    private static final String[] OFF_ON_PT = {"Desligado", "Ligado"};

    enum Kind {
        CHOICE,
        TOGGLE,
        SLIDER,
        ACTION,
        INFO
    }

    enum Store {
        CONFIG,
        APP,
        LAYOUT,
        NONE
    }

    private static String[] a(String... strArr) {
        return strArr;
    }

    private Props() {
    }

    static final class Prop {
        final boolean advanced;
        final String consumer;
        final String dflt;
        final String[] en;
        final boolean experimental;
        final String id;
        final String key;
        final Kind kind;
        /** Always written as an explicit line (never removed for "default"): the runtime's own default differs, or a
         *  variant.txt could set the key; config.txt is then the single source of truth (OptionsModel.write). */
        boolean explicit;
        int max;
        int min;
        final String[] pt;
        final String requires;
        final boolean restart;
        int step;
        final Store store;
        final String tab;
        final String[] values;

        Prop(String str, String str2, Kind kind, Store store, String str3, String str4, String[] strArr, String[] strArr2, String[] strArr3, boolean z, boolean z2, boolean z3, String str5, String str6) {
            this.id = str;
            this.tab = str2;
            this.kind = kind;
            this.store = store;
            this.key = str3;
            this.dflt = str4;
            this.values = strArr;
            this.en = strArr2;
            this.pt = strArr3;
            this.restart = z;
            this.experimental = z2;
            this.advanced = z3;
            this.requires = str5;
            this.consumer = str6;
        }

        int indexOf(String str) {
            int i = 0;
            while (true) {
                String[] strArr = this.values;
                if (i >= strArr.length) {
                    return -1;
                }
                String str2 = strArr[i];
                if (str2 == null) {
                    if (str == null) {
                        break;
                    }
                    i++;
                } else {
                    if (str2.equals(str)) {
                        break;
                    }
                    i++;
                }
            }
            return i;
        }
    }

    private static Prop cfg(String str, String str2, String str3, String str4, String[] strArr, String[] strArr2, String[] strArr3, boolean z, boolean z2, boolean z3, String str5, String str6) {
        return new Prop(str, str2, Kind.CHOICE, Store.CONFIG, str3, str4, strArr, strArr2, strArr3, z, z2, z3, str5, str6);
    }

    private static Prop cfgOnOff(String str, String str2, String str3, String str4, boolean z, String str5) {
        return new Prop(str, str2, Kind.TOGGLE, Store.CONFIG, str3, str4, OFF_ON, OFF_ON_EN, OFF_ON_PT, true, false, z, null, str5);
    }

    private static Prop app(String str, String str2, Kind kind, String str3, String str4, String[] strArr, String[] strArr2, String[] strArr3, String str5) {
        return new Prop(str, str2, kind, Store.APP, str3, str4, strArr, strArr2, strArr3, false, false, false, null, str5);
    }

    private static Prop action(String str, String str2, boolean z) {
        return new Prop(str, str2, Kind.ACTION, Store.NONE, null, null, new String[0], null, null, false, false, z, null, null);
    }

    private static Prop info(String str, String str2) {
        return new Prop(str, str2, Kind.INFO, Store.NONE, null, null, new String[0], null, null, false, false, false, null, null);
    }

    private static Prop slider(String str, String str2, int i, int i2, int i3) {
        Prop prop = new Prop(str, str2, Kind.SLIDER, Store.LAYOUT, str, null, new String[0], null, null, false, false, false, null, "java:ControlsView");
        prop.min = i;
        prop.max = i2;
        prop.step = i3;
        return prop;
    }

    static List<Prop> all() {
        ArrayList arrayList = new ArrayList();
        // Console mode: NX_HANDHELD=1 handheld (the game renders for 1280x720), 0 docked (1920x1080); svc_am.cpp
        // GetOperationMode / GetPerformanceMode / GetDefaultDisplayResolution, svc_misc.cpp apm. platform_android.cpp sets
        // 1 only when config.txt (read first) and variant.txt have no line, so the explicit line written here decides.
        Prop handheld = cfg("handheld", T_IMAGE, "NX_HANDHELD", "1", a("1", "0"), a("Handheld (720p)", "Docked (1080p)"), a("Portátil (720p)", "TV (1080p)"), true, false, false, null, "runtime/src/svc_am.cpp:getenv(\"NX_HANDHELD\")");
        handheld.explicit = true;
        arrayList.add(handheld);
        // Unset: the console mode's own size (720 handheld, 1080 docked, as wide as the phone's aspect).
        arrayList.add(cfg("render_height", T_IMAGE, "render_height", null, a("360", null, "144", "240", "540", "720", "900", "1080"), a("360p (default: 30 fps on a Galaxy A32)", "Console mode's own", "144p (test)", "240p (test)", "540p (light)", "720p", "900p", "1080p (sharp)"), a("360p (padrão: 30 fps no Galaxy A32)", "O do modo do console", "144p (teste)", "240p (teste)", "540p (leve)", "720p", "900p", "1080p (nítido)"), true, false, false, null, "games/castlevania-full/display_size.cpp:plat::setting(\"render_height\")"));
        arrayList.add(cfg("scene_scale", T_IMAGE, "scene_scale", null, a(null, "0.5", "0.6", "0.7", "0.8", "0.9", "1.0"), a("Game default", "0.5", "0.6", "0.7", "0.8", "0.9", "1.0"), a("Padrão do jogo", "0.5", "0.6", "0.7", "0.8", "0.9", "1.0"), true, false, false, null, "games/castlevania/display_size.cpp:plat::setting(\"scene_scale\")"));
        Kind kind = Kind.TOGGLE;
        Store store = Store.CONFIG;
        String[] strArr = OFF_ON;
        String[] strArr2 = OFF_ON_EN;
        String[] strArr3 = OFF_ON_PT;
        arrayList.add(new Prop("fsr", T_IMAGE, kind, store, "fsr", "0", strArr, strArr2, strArr3, true, false, false, null, "runtime/src/nvn/nvn_fsr.inl:setting_on(\"fsr\")"));
        arrayList.add(cfg("fsr_sharpness", T_IMAGE, "fsr_sharpness", null, a(null, "0", "0.5", "1", "2", "off"), a("Default (0.25)", "Maximum (0)", "High (0.5)", "Medium (1)", "Soft (2)", "No sharpening"), a("Padrão (0,25)", "Máxima (0)", "Alta (0,5)", "Média (1)", "Suave (2)", "Sem nitidez"), true, false, false, "fsr", "runtime/src/nvn/nvn_fsr.inl:plat::setting(\"fsr_sharpness\")"));
        arrayList.add(new Prop("fxaa", T_IMAGE, Kind.TOGGLE, Store.CONFIG, "fxaa", "1", strArr, strArr2, strArr3, true, false, false, null, "runtime/src/nvn/nvn_fxaa.inl:setting_on(\"fxaa\")"));
        arrayList.add(cfg("display_res", T_IMAGE, "NX_DISPLAY_RES", null, a(null, "0", "1920x1080", "2560x1080"), a("Phone's aspect", "Original 16:9", "1920x1080", "2560x1080 (21:9)"), a("Proporção do aparelho", "16:9 original", "1920x1080", "2560x1080 (21:9)"), true, true, true, null, "games/castlevania/display_size.cpp:getenv(\"NX_DISPLAY_RES\")"));
        arrayList.add(cfg("render_scale", T_IMAGE, "render_scale", null, a(null, "0.5", "0.67", "0.75", "1"), a("GPU default", "0.5x", "0.67x", "0.75x", "1x"), a("Padrão da GPU", "0,5x", "0,67x", "0,75x", "1x"), true, true, true, null, "runtime/src/platform_android.cpp:setting(\"render_scale\")"));
        arrayList.add(cfg("fps_cap", T_PERF, "NX_FPS_CAP", null, a(null, "30", "40", "45", "60"), a("No limit", "30", "40", "45", "60"), a("Sem limite", "30", "40", "45", "60"), true, false, false, null, "runtime/src/nvn/nvn_queue.cpp:getenv(\"NX_FPS_CAP\")"));
        arrayList.add(cfg("native", T_PERF, "NX_NATIVE", "1", a("1", "0"), a("Native ARM64 (fast, default)", "Recompiled (fallback)"), a("ARM64 nativo (rápido, padrão)", "Recompilado (alternativa)"), true, false, false, null, "runtime/src/native_arm64.cpp:getenv(\"NX_NATIVE\")"));
        arrayList.add(cfg("frameskip", T_PERF, "NX_FRAMESKIP", "0", a("0", "1", "2"), a("Off", "1 (draw every 2nd frame)", "2 (every 3rd)"), a("Desligado", "1 (desenha 1 de cada 2)", "2 (1 de cada 3)"), true, false, false, null, "runtime/src/nvn/nvn_vk.cpp:frameskip()"));
        Prop pipelined = cfg("pipelined", T_PERF, "NX_PIPELINED", "2", a("0", "2", "3", "4"), a("0 (synchronous)", "2 (default)", "3", "4"), a("0 (síncrono)", "2 (padrão)", "3", "4"), true, false, false, null, "runtime/src/nvn/nvn_frames.cpp:getenv(\"NX_PIPELINED\")");
        pipelined.explicit = true;  // unset is synchronous on Android (nvn_frames.cpp pipelined()), not 2
        arrayList.add(pipelined);
        arrayList.add(new Prop("gpu_turbo", T_PERF, Kind.TOGGLE, Store.CONFIG, "NX_GPU_TURBO", "0", strArr, strArr2, strArr3, true, false, false, null, "runtime/src/perf_hint.cpp:getenv(\"NX_GPU_TURBO\")"));
        arrayList.add(cfg("mem_limit", T_PERF, "NX_MEM_LIMIT_GB", null, a(null, "3", "3.5", "4", "5", "6"), a("Automatic (60% of RAM)", "3 GB", "3.5 GB", "4 GB", "5 GB", "6 GB"), a("Automático (60% da RAM)", "3 GB", "3,5 GB", "4 GB", "5 GB", "6 GB"), true, false, false, null, "runtime/src/memguard_android.cpp:getenv(\"NX_MEM_LIMIT_GB\")"));
        arrayList.add(cfg("affinity", T_PERF, "NX_AFFINITY", "3", a("0", "1", "2", "3"), a("0 (system decides)", "1", "2 (not the small cores)", "3 (default)"), a("0 (o sistema decide)", "1", "2 (sem os núcleos pequenos)", "3 (padrão)"), true, false, true, null, "runtime/src/frame_stats.cpp:getenv(\"NX_AFFINITY\")"));
        arrayList.add(cfg("chunk_draws", T_PERF, "NX_SUBMIT_CHUNK_DRAWS", "150", a("0", "150", "400"), a("0 (one part)", "150 (default)", "400"), a("0 (uma parte)", "150 (padrão)", "400"), true, false, true, null, "runtime/src/nvn/nvn_frames.cpp:getenv(\"NX_SUBMIT_CHUNK_DRAWS\")"));
        // Not offered (no reader in the runtime, they were dead switches): swapchain_images (nvn_vk.cpp asks for 3),
        // chunk_barriers, present_breakdown, frame_pctl, replay_stages, acquire_log. docs/castlevania/ANDROID-OPTIONS.md.
        arrayList.add(new Prop("pipeline_cache", T_PERF, Kind.TOGGLE, Store.CONFIG, "NX_PIPELINE_CACHE", null, a("0", null), strArr2, strArr3, true, false, true, null, "runtime/src/nvn/nvn_pipeline_cache.cpp:getenv(\"NX_PIPELINE_CACHE\")"));
        arrayList.add(new Prop("touch_show", T_CONTROLS, Kind.TOGGLE, Store.LAYOUT, "visible", "1", strArr, strArr2, strArr3, false, false, false, null, "java:GameActivity.sendLayout"));
        arrayList.add(slider("opacity", T_CONTROLS, 10, 100, 5));
        arrayList.add(slider("size", T_CONTROLS, 50, 160, 5));
        arrayList.add(action("layout", T_CONTROLS, false));
        arrayList.add(action("mirror", T_CONTROLS, false));
        arrayList.add(action("resetlayout", T_CONTROLS, false));
        arrayList.add(cfg("controls_mode", T_CONTROLS, T_CONTROLS, "java", a("java", "native"), a("App art (default)", "Plain circles"), a("Arte do app (padrão)", "Círculos simples"), true, false, true, null, "java:GameActivity.nativeControls"));
        arrayList.add(action(T_DRIVER, T_DRIVER, false));
        arrayList.add(action("driver_download", T_DRIVER, false));
        arrayList.add(action("driver_import", T_DRIVER, false));
        arrayList.add(action("driver_test", T_DRIVER, false));
        arrayList.add(action("gpu_info", T_DRIVER, false));
        arrayList.add(new Prop("mute", T_AUDIO, Kind.TOGGLE, Store.CONFIG, "NX_MUTE", null, a(null, "1"), strArr2, strArr3, true, false, false, null, "runtime/src/platform_android_audio.cpp:audio_open getenv(\"NX_MUTE\")"));
        arrayList.add(info("state", T_DATA));
        arrayList.add(info("space", T_DATA));
        arrayList.add(action("import", T_DATA, false));
        arrayList.add(action("wipe", T_DATA, false));
        arrayList.add(action("clearcache", T_DATA, false));
        arrayList.add(app("fps_mode", T_DIAG, Kind.CHOICE, "fps_mode", "0", a("0", "1", "2"), a("Off", "Simple", "Full"), a("Desligado", "Simples", "Completo"), "java:FpsOverlay"));
        arrayList.add(app("fps_pos", T_DIAG, Kind.CHOICE, "fps_pos", "0", a("0", "1"), a("Top left", "Top right"), a("Canto superior esquerdo", "Canto superior direito"), "java:GameActivity.attachOverlay"));
        arrayList.add(action("reportview", T_DIAG, false));
        arrayList.add(action(T_DIAG, T_DIAG, false));
        arrayList.add(action("logpath", T_DIAG, false));
        arrayList.add(action("report", T_DIAG, false));
        arrayList.add(action("reportdel", T_DIAG, false));
        arrayList.add(action("consent", T_DIAG, false));
        arrayList.add(app("lang", T_ABOUT, Kind.CHOICE, "lang", "auto", a("auto", "en", "pt"), a("Automatic", "English", "Portuguese"), a("Automático", "English", "Português"), "java:Lang"));
        arrayList.add(app("advanced", T_ABOUT, Kind.TOGGLE, "ui_advanced", "0", strArr, strArr2, strArr3, "java:OptionsModel"));
        arrayList.add(info("version", T_ABOUT));
        arrayList.add(info("build", T_ABOUT));
        arrayList.add(action("credits", T_ABOUT, false));
        arrayList.add(action("yt_belmante", T_ABOUT, false));
        arrayList.add(action("yt_bruno", T_ABOUT, false));
        arrayList.add(app("channels", T_ABOUT, Kind.TOGGLE, "online_channels", "1", strArr, strArr2, strArr3, "java:HomeChannels"));
        arrayList.add(app("linkconfirm", T_ABOUT, Kind.TOGGLE, "confirm_links", "0", strArr, strArr2, strArr3, "java:HomeChannels"));
        arrayList.add(action("licenses", T_ABOUT, false));
        return arrayList;
    }

    static Prop find(List<Prop> list, String str) {
        for (Prop prop : list) {
            if (prop.id.equals(str)) {
                return prop;
            }
        }
        return null;
    }
}
