package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * The achievement icons on the phone: <data>/conquistas/icons/<id>.jpg for every entry of the APK's
 * assets/stationz/achievements.tsv. Each missing one is downloaded from its https link (Steam's icon) and, without a
 * network, copied from the APK's assets/stationz/icons. conquistas.json names these files (imagem_local,
 * games/castlevania-full/achievements.cpp): the Station-Z library hands them to the Station-Z app and the in-game
 * notice (AchievementToast) draws them, neither needing the network. Run by the launcher when it opens, off the UI thread.
 */
final class AchievementIconFiles {
    private static final String TAG = "castlevania";

    private AchievementIconFiles() {
    }

    static File dir(Context context) {
        return new File(AppFiles.dataDir(context), "conquistas/icons");
    }

    static void ensureAsync(Context context) {
        final Context app = context.getApplicationContext();
        new Thread(() -> ensure(app), "achievement-icons").start();
    }

    static void ensure(Context context) {
        File dir = dir(context);
        int have = 0, downloaded = 0, copied = 0, missing = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                context.getAssets().open("stationz/achievements.tsv"), "UTF-8"))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] f = line.split("\t", -1);  // index, id, language, title, text, image
                if (f.length < 6 || !"en".equals(f[2])) continue;
                String id = f[1];
                if (!id.matches("[A-Za-z0-9_.:-]{1,64}")) continue;
                File out = new File(dir, id + ".jpg");
                if (out.isFile() && out.length() > 0) {
                    have++;
                    continue;
                }
                if (!dir.isDirectory() && !dir.mkdirs()) return;
                if (download(f[5], out)) downloaded++;
                else if (copyAsset(context, "stationz/icons/" + id + ".jpg", out)) copied++;
                else missing++;
            }
        } catch (Exception e) {
            Log.w(TAG, "achievement icons: " + e);
            return;
        }
        Log.i(TAG, "achievement icons: " + have + " already there, " + downloaded + " downloaded, " + copied
                + " from the APK, " + missing + " missing (" + dir + ")");
    }

    private static boolean download(String url, File out) {
        if (url == null || !url.startsWith("https://")) return false;
        File tmp = new File(out.getPath() + ".part");
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(5000);
            try (InputStream in = c.getInputStream()) {
                if (c.getResponseCode() != 200) return false;
                copy(in, tmp);
            } finally {
                c.disconnect();
            }
            return tmp.length() > 0 && tmp.renameTo(out);
        } catch (Exception e) {
            tmp.delete();
            return false;
        }
    }

    private static boolean copyAsset(Context context, String name, File out) {
        File tmp = new File(out.getPath() + ".part");
        try (InputStream in = context.getAssets().open(name)) {
            copy(in, tmp);
            return tmp.renameTo(out);
        } catch (Exception e) {
            tmp.delete();
            return false;
        }
    }

    private static void copy(InputStream in, File to) throws java.io.IOException {
        try (OutputStream o = new FileOutputStream(to)) {
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        }
    }
}
