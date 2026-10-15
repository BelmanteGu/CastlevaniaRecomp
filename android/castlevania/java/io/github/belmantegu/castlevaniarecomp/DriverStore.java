package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import io.github.belmantegu.castlevaniarecomp.DriverStore;
import java.io.File;
import java.io.FileFilter;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class DriverStore {
    static final String CONFIG_KEY = "NX_VK_DRIVER";
    static final String PREFS = "driver_ratings";
    static final long STABLE_MS = 30000;
    private static final String TAG = "castlevania";

    private DriverStore() {
    }

    static final class Info {
        String id;
        String library;
        String name;
        long size;
        String version = "";
        String source = "";
        String url = "";
        String sha256 = "";

        Info() {
        }
    }

    static File root(Context context) {
        File file = new File(context.getFilesDir(), "gpu_drivers");
        file.mkdirs();
        return file;
    }

    static boolean nativeReady(Context context) {
        File file = new File(context.getApplicationInfo().nativeLibraryDir);
        return new File(file, "libmain_hook.so").isFile() && new File(file, "libcastleprobe.so").isFile();
    }

    static List<Info> list(Context context) {
        ArrayList arrayList = new ArrayList();
        File[] listFiles = root(context).listFiles(new FileFilter() { // from class: io.github.belmantegu.castlevaniarecomp.DriverStore$$ExternalSyntheticLambda0
            @Override // java.io.FileFilter
            public final boolean accept(File file) {
                return file.isDirectory();
            }
        });
        if (listFiles == null) {
            return arrayList;
        }
        for (File file : listFiles) {
            Info read = read(file);
            if (read != null) {
                arrayList.add(read);
            }
        }
        Collections.sort(arrayList, new Comparator() { // from class: io.github.belmantegu.castlevaniarecomp.DriverStore$$ExternalSyntheticLambda1
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                int compareToIgnoreCase;
                compareToIgnoreCase = ((DriverStore.Info) obj).name.compareToIgnoreCase(((DriverStore.Info) obj2).name);
                return compareToIgnoreCase;
            }
        });
        return arrayList;
    }

    static Info get(Context context, String str) {
        if (str == null || str.isEmpty() || str.contains("/") || str.contains("..")) {
            return null;
        }
        return read(new File(root(context), str));
    }

    private static Info read(File file) {
        File file2 = new File(file, "installed.json");
        if (!file2.isFile()) {
            return null;
        }
        try {
            JSONObject jSONObject = new JSONObject(readText(file2, 65536));
            String string = jSONObject.getString("library");
            if (!DriverChecks.safeLibraryName(string)) {
                return null;
            }
            Info info = new Info();
            info.id = file.getName();
            info.name = jSONObject.optString("name", info.id);
            info.library = string;
            info.version = jSONObject.optString("version");
            info.source = jSONObject.optString("source");
            info.url = jSONObject.optString("url");
            info.sha256 = jSONObject.optString("sha256");
            info.size = jSONObject.optLong("size");
            return info;
        } catch (IOException | JSONException unused) {
            return null;
        }
    }

    static void write(File file, Info info) throws IOException {
        try {
            writeText(new File(file, "installed.json"), new JSONObject().put("name", info.name).put("library", info.library).put("version", info.version).put("source", info.source).put("url", info.url).put("sha256", info.sha256).put("size", info.size).toString());
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    static String activeId(Context context) {
        File file = new File(root(context), "active.txt");
        if (!file.isFile()) {
            return "";
        }
        try {
            String trim = readText(file, 256).split("\n")[0].trim();
            return get(context, trim) == null ? "" : trim;
        } catch (IOException unused) {
            return "";
        }
    }

    static String activeName(Context context) {
        Info info = get(context, activeId(context));
        return info == null ? Lang.s("System driver", "Driver do sistema") : info.name;
    }

    static void setActive(Context context, String str) {
        File file = new File(root(context), "active.txt");
        Info info = get(context, str);
        try {
            if (info == null) {
                file.delete();
            } else {
                writeText(file, info.id + "\n" + info.library + "\n");
            }
            File configFile = AppFiles.configFile(context);
            GameConfig load = GameConfig.load(configFile);
            load.set(CONFIG_KEY, info == null ? null : new File(new File(root(context), info.id), info.library).getAbsolutePath());
            load.save(configFile);
        } catch (IOException e) {
            Log.w(TAG, "driver choice: " + String.valueOf(e));
        }
        clearPending(context);
    }

    static void delete(Context context, String str) {
        if (str.equals(activeId(context))) {
            setActive(context, "");
        }
        deleteTree(new File(root(context), str));
    }

    static void deleteTree(File file) {
        File[] listFiles = file.listFiles();
        if (listFiles != null) {
            for (File file2 : listFiles) {
                deleteTree(file2);
            }
        }
        file.delete();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, 0);
    }

    static String rating(Context context, String str) {
        return prefs(context).getString(str, "nt");
    }

    static void setRating(Context context, String str, String str2) {
        prefs(context).edit().putString(str, str2).apply();
    }

    static String ratingKey(Info info) {
        if (!info.url.isEmpty()) {
            return info.url;
        }
        return "id:" + info.id;
    }

    private static File pending(Context context) {
        return new File(root(context), "pending");
    }

    private static File fails(Context context) {
        return new File(root(context), "fails");
    }

    private static void clearPending(Context context) {
        pending(context).delete();
        fails(context).delete();
    }

    static String takeNotice(Context context) {
        String string = prefs(context).getString("notice", null);
        if (string != null) {
            prefs(context).edit().remove("notice").apply();
        }
        return string;
    }

    static String prepareLaunch(Context context) {
        if (activeId(context).isEmpty()) {
            clearPending(context);
            return null;
        }
        try {
            if (pending(context).exists()) {
                int parseInt = fails(context).exists() ? 1 + Integer.parseInt(readText(fails(context), 64).trim()) : 1;
                if (parseInt >= 2) {
                    String activeName = activeName(context);
                    Info info = get(context, activeId(context));
                    if (info != null) {
                        setRating(context, ratingKey(info), "crash");
                    }
                    setActive(context, "");
                    String s = Lang.s("The game failed twice with " + activeName + ": back to the system driver", "O jogo falhou duas vezes com " + activeName + ": voltei ao driver do sistema");
                    prefs(context).edit().putString("notice", s).apply();
                    return s;
                }
                writeText(fails(context), String.valueOf(parseInt));
            }
            writeText(pending(context), String.valueOf(System.currentTimeMillis()));
        } catch (IOException | NumberFormatException e) {
            Log.w(TAG, "driver pending: " + String.valueOf(e));
        }
        return null;
    }

    static void markStable(Context context) {
        clearPending(context);
    }

    static String describe(Context context) {
        StringBuilder sb = new StringBuilder("native_support=");
        sb.append(nativeReady(context));
        sb.append("\nactive=");
        sb.append(activeId(context).isEmpty() ? "system" : activeId(context));
        sb.append("\npending=");
        sb.append(pending(context).exists());
        sb.append(" fails=");
        sb.append(fails(context).exists());
        sb.append('\n');
        for (Info info : list(context)) {
            sb.append("installed=");
            sb.append(info.id);
            sb.append(" lib=");
            sb.append(info.library);
            sb.append(" version=");
            sb.append(info.version);
            sb.append(" rating=");
            sb.append(rating(context, ratingKey(info)));
            sb.append('\n');
        }
        return sb.toString();
    }

    private static String readText(File file, int i) throws IOException {
        byte[] bArr = new byte[(int) Math.min(file.length(), i)];
        FileInputStream fileInputStream = new FileInputStream(file);
        try {
            String str = new String(bArr, 0, Math.max(0, fileInputStream.read(bArr)), StandardCharsets.UTF_8);
            fileInputStream.close();
            return str;
        } catch (Throwable th) {
            try {
                fileInputStream.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    private static void writeText(File file, String str) throws IOException {
        file.getParentFile().mkdirs();
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        try {
            fileOutputStream.write(str.getBytes(StandardCharsets.UTF_8));
            fileOutputStream.close();
        } catch (Throwable th) {
            try {
                fileOutputStream.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }
}
