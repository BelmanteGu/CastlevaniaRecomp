package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The debug APK (VARIANT=debug, assets/variant.txt has NX_DEBUG=1): after a session that ended badly, or after the
 * system killed or crashed the game, the launcher writes the whole diagnostic zip to Download/CastlevaniaDebug by itself,
 * so the person testing only has to open the game again and send the newest file. Nothing happens in the normal APKs.
 */
final class DebugReports {
    private static final String PREFS = "debug_reports";
    private static final String KEY_LAST_EXIT = "last_exit_saved";
    private static final String KEY_LAST_MARKER = "last_marker_saved";
    private static final String FOLDER = "CastlevaniaDebug";
    private static final int KEEP = 6;
    private static int debug = -1;
    private static boolean busy;

    private DebugReports() {
    }

    /** Whether this APK was built as the debug variant. */
    static synchronized boolean isDebugBuild(Context context) {
        if (debug < 0) {
            debug = 0;
            try (InputStream in = context.getAssets().open("variant.txt")) {
                byte[] bytes = new byte[4096];
                int n = in.read(bytes);
                String text = n > 0 ? new String(bytes, 0, n) : "";
                if (text.contains("NX_DEBUG=1")) {
                    debug = 1;
                }
            } catch (Exception ignored) {
            }
        }
        return debug == 1;
    }

    /** Whether Android recorded a death of ours that is not a normal exit. */
    static boolean badExit(ApplicationExitInfo info) {
        switch (info.getReason()) {
            case ApplicationExitInfo.REASON_SIGNALED:
            case ApplicationExitInfo.REASON_LOW_MEMORY:
            case ApplicationExitInfo.REASON_CRASH:
            case ApplicationExitInfo.REASON_CRASH_NATIVE:
            case ApplicationExitInfo.REASON_ANR:
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED:
            case ApplicationExitInfo.REASON_OTHER:
                return true;
            default:
                return false;
        }
    }

    /** The time of the newest bad exit recorded, 0 if none. */
    static long newestBadExit(Context context) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        long newest = 0;
        if (am != null) {
            try {
                for (ApplicationExitInfo info : am.getHistoricalProcessExitReasons(context.getPackageName(), 0, 12)) {
                    if (badExit(info) && info.getTimestamp() > newest) {
                        newest = info.getTimestamp();
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }
        return newest;
    }

    /**
     * Called when the launcher comes up: saves a report if the last session ended abnormally or Android recorded a bad exit
     * since the last report. At most once per event.
     */
    static void maybeAutoSave(final Activity activity) {
        if (!isDebugBuild(activity)) {
            return;
        }
        final SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final long bad = newestBadExit(activity);
        // Two ways a session can end badly: Android recorded a crash / kill / ANR newer than the last report, or the session
        // marker is still there with its process gone (a hang that was closed by hand, a swipe from the recents, a phone that
        // switched the game off): the marker is "pid;start", saved once per session.
        final String marker = Diagnostics.lastEndedAbnormally(activity) ? Diagnostics.markerText(activity) : "";
        final boolean freshExit = bad > prefs.getLong(KEY_LAST_EXIT, 0);
        final boolean freshMarker = !marker.isEmpty() && !marker.equals(prefs.getString(KEY_LAST_MARKER, ""));
        if (!freshExit && !freshMarker) {
            return;
        }
        final boolean abnormal = freshMarker;
        synchronized (DebugReports.class) {
            if (busy) {
                return;
            }
            busy = true;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String saved = null;
                try {
                    saved = save(activity, abnormal ? "session-did-not-end" : "bad-exit");
                    prefs.edit().putLong(KEY_LAST_EXIT, Math.max(bad, System.currentTimeMillis())).putString(KEY_LAST_MARKER, marker).apply();
                } catch (Throwable t) {
                    saved = null;
                } finally {
                    synchronized (DebugReports.class) {
                        busy = false;
                    }
                }
                final String shown = saved;
                if (shown != null) {
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(activity, Lang.s("Debug report saved: Download/" + FOLDER + "/" + shown,
                                    "Relatório de debug salvo: Download/" + FOLDER + "/" + shown), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }, "debug-report").start();
    }

    /** Writes the diagnostic zip to Download/CastlevaniaDebug and returns its file name. */
    static String save(Context context, String why) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        String name = "castlevania-debug-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + "-" + why + ".zip";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IllegalStateException("MediaStore refused the file");
        }
        try (OutputStream out = resolver.openOutputStream(uri)) {
            Diagnostics.write(context, out);
        }
        prune(resolver);
        return name;
    }

    /** Keeps the newest KEEP reports this app wrote. */
    private static void prune(ContentResolver resolver) {
        List<Uri> mine = new ArrayList<>();
        String[] columns = {MediaStore.MediaColumns._ID};
        String where = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
        String[] args = {Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + "%", "castlevania-debug-%"};
        try (Cursor c = resolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, columns, where, args,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext()) {
                mine.add(Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, String.valueOf(c.getLong(0))));
            }
        } catch (RuntimeException ignored) {
            return;
        }
        for (int i = KEEP; i < mine.size(); i++) {
            try {
                resolver.delete(mine.get(i), null, null);
            } catch (RuntimeException ignored) {
            }
        }
    }
}
