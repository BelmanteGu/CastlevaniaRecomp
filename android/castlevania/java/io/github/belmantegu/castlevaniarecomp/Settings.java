package io.github.belmantegu.castlevaniarecomp;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/* loaded from: classes.dex */
final class Settings {
    static final String FEEDBACK_PREFS = "feedback";
    private static final String KEY_CONSENT = "consent";
    private final Context context;

    Settings(Context context) {
        this.context = context;
    }

    String language() {
        String app = AppFiles.getApp(this.context, "lang");
        return app == null ? "auto" : app;
    }

    boolean onlineChannels() {
        return !"0".equals(AppFiles.getApp(this.context, "online_channels"));
    }

    boolean confirmLinks() {
        return "1".equals(AppFiles.getApp(this.context, "confirm_links"));
    }

    private SharedPreferences feedbackPrefs() {
        return this.context.getSharedPreferences(FEEDBACK_PREFS, 0);
    }

    boolean reportConsent() {
        return feedbackPrefs().getBoolean(KEY_CONSENT, false);
    }

    void setReportConsent(boolean z) {
        feedbackPrefs().edit().putBoolean(KEY_CONSENT, z).apply();
    }

    long totalRamMb() {
        ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
        ActivityManager activityManager = (ActivityManager) this.context.getSystemService("activity");
        if (activityManager == null) {
            return 0L;
        }
        activityManager.getMemoryInfo(memoryInfo);
        return memoryInfo.totalMem >> 20;
    }

    static boolean qualcomm() {
        return DriverChecks.isQualcomm(Build.VERSION.SDK_INT >= 31 ? Build.SOC_MANUFACTURER : "", Build.HARDWARE);
    }

    static void applyLanguage(Context context) {
        Feedback.configure(BuildConfig.FEEDBACK_URL, BuildConfig.LOGRELAY_PUBLIC_KEY);
        String app = AppFiles.getApp(context, "lang");
        if (app == null) {
            app = "auto";
        }
        Lang.set(app);
    }
}
