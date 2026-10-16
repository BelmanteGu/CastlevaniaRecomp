package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import io.github.belmantegu.castlevaniarecomp.OptionsModel;
import io.github.belmantegu.castlevaniarecomp.Props;
import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

/* loaded from: classes.dex */
final class AppFiles {
    private AppFiles() {
    }

    static File dataDir(Context context) {
        File externalFilesDir = context.getExternalFilesDir(null);
        return externalFilesDir != null ? externalFilesDir : context.getFilesDir();
    }

    static File configFile(Context context) {
        return new File(dataDir(context), "config.txt");
    }

    static File appFile(Context context) {
        return new File(context.getFilesDir(), "app.txt");
    }

    static boolean hasAnalysis(Context context) {
        return new File(dataDir(context), "analysis/main.bin").isFile();
    }

    static boolean hasRomfs(Context context) {
        return new File(dataDir(context), "extract/romfs/Data").isDirectory();
    }

    static boolean hasShaders(Context context) {
        return new File(dataDir(context), "spirv/results.tsv").isFile();
    }

    static boolean ready(Context context) {
        return hasAnalysis(context) && hasRomfs(context) && hasShaders(context);
    }

    static void tally(File file, long[] jArr) {
        String[] strArr = {"analysis", "extract", "spirv"};
        for (int i = 0; i < 3; i++) {
            count(new File(file, strArr[i]), jArr);
        }
    }

    private static void count(File file, long[] jArr) {
        File[] listFiles = file.listFiles();
        if (listFiles == null) {
            return;
        }
        for (File file2 : listFiles) {
            if (file2.isDirectory()) {
                count(file2, jArr);
            } else {
                jArr[0] = jArr[0] + 1;
                jArr[1] = jArr[1] + file2.length();
            }
        }
    }

    static String getApp(Context context, String str) {
        return GameConfig.load(appFile(context)).get(str);
    }

    static synchronized void setApp(Context context, String str, String str2) {
        synchronized (AppFiles.class) {
            GameConfig load = GameConfig.load(appFile(context));
            load.set(str, str2);
            try {
                load.save(appFile(context));
            } catch (IOException e) {
                Log.w("castlevania", "app.txt: " + String.valueOf(e));
            }
        }
    }

    static ControlLayout loadLayout(Context context) {
        return ControlLayout.parse(getApp(context, "layout"));
    }

    static void saveLayout(Context context, ControlLayout controlLayout) {
        String serialize = controlLayout.serialize();
        if (serialize.equals(ControlLayout.defaultLayout().serialize())) {
            serialize = null;
        }
        setApp(context, "layout", serialize);
    }

    static void migrateLegacy(Context context) {
        int i;
        if (getApp(context, "migrated") != null) {
            return;
        }
        try {
            SharedPreferences sharedPreferences = context.getSharedPreferences("castlevania", 0);
            String string = sharedPreferences.getString("layout", null);
            if (string != null && getApp(context, "layout") == null) {
                setApp(context, "layout", string);
            }
            if (sharedPreferences.contains("fps_mode") && getApp(context, "fps_mode") == null && (i = sharedPreferences.getInt("fps_mode", 0)) > 0) {
                setApp(context, "fps_mode", String.valueOf(Math.min(2, i)));
            }
            if (sharedPreferences.contains("fps_pos") && getApp(context, "fps_pos") == null && sharedPreferences.getInt("fps_pos", 0) == 1) {
                setApp(context, "fps_pos", "1");
            }
        } catch (RuntimeException unused) {
        }
        setApp(context, "migrated", "1");
    }

    static String settingsSummary(Context context) {
        GameConfig load = GameConfig.load(configFile(context));
        GameConfig load2 = GameConfig.load(appFile(context));
        StringBuilder sb = new StringBuilder();
        for (Props.Prop prop : Props.all()) {
            if (prop.store != Props.Store.NONE && prop.key != null) {
                String str = prop.store == Props.Store.CONFIG ? load.get(prop.key) : prop.store == Props.Store.APP ? load2.get(prop.key) : null;
                if (str != null) {
                    if (sb.length() > 0) {
                        sb.append(' ');
                    }
                    sb.append(prop.key);
                    sb.append('=');
                    sb.append(str);
                }
            }
        }
        return sb.length() == 0 ? "defaults" : sb.toString();
    }

    static String legacyPrefs(Context context, String str) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ?> entry : new TreeMap<String, Object>(context.getSharedPreferences(str, 0).getAll()).entrySet()) {
            if (!"consent".equals(entry.getKey())) {
                sb.append((String) entry.getKey());
                sb.append('=');
                sb.append(entry.getValue());
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    static final class FileBackend implements OptionsModel.Backend {
        private GameConfig app;
        private final Context c;
        private GameConfig config;
        private ControlLayout layout;

        FileBackend(Context context) {
            this.c = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            reload();
        }

        void reload() {
            this.config = GameConfig.load(AppFiles.configFile(this.c));
            GameConfig load = GameConfig.load(AppFiles.appFile(this.c));
            this.app = load;
            this.layout = ControlLayout.parse(load.get("layout"));
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Backend
        public String cfg(String str) {
            return this.config.get(str);
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Backend
        public void setCfg(String str, String str2) {
            File file = AppFiles.configFile(this.c);
            if (!file.isFile()) {
                // No config.txt yet (options changed before the import): start from the APK's default one, which the
                // import would otherwise skip because a file exists (losing NX_AFFINITY, NX_CASTLEVANIA_* ...).
                try {
                    File dir = file.getParentFile();
                    if (dir != null) {
                        dir.mkdirs();
                    }
                    ImportJob.installConfig(this.c.getAssets(), dir);
                } catch (IOException e) {
                    Log.w("castlevania", "config.txt: " + String.valueOf(e));
                }
            }
            GameConfig load = GameConfig.load(file);
            this.config = load;
            load.set(str, str2);
            try {
                this.config.save(AppFiles.configFile(this.c));
            } catch (IOException e) {
                Log.w("castlevania", "config.txt: " + String.valueOf(e));
            }
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Backend
        public String app(String str) {
            return this.app.get(str);
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Backend
        public void setApp(String str, String str2) {
            GameConfig load = GameConfig.load(AppFiles.appFile(this.c));
            this.app = load;
            load.set(str, str2);
            try {
                this.app.save(AppFiles.appFile(this.c));
            } catch (IOException e) {
                Log.w("castlevania", "app.txt: " + String.valueOf(e));
            }
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Backend
        public ControlLayout layout() {
            return this.layout;
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Backend
        public void layoutChanged() {
            AppFiles.saveLayout(this.c, this.layout);
            this.app = GameConfig.load(AppFiles.appFile(this.c));
        }
    }
}
