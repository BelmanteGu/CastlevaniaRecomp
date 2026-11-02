package io.github.belmantegu.castlevaniarecomp;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import io.github.belmantegu.dsold.core.ImageVerifier;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/* loaded from: classes.dex */
final class Diagnostics {
    static final int LOGCAT_SAVE = 4194304;
    static final long TAIL_SAVE = 2097152;

    private Diagnostics() {
    }

    private static File marker(Context context) {
        return new File(context.getFilesDir(), "session.marker");
    }

    static void sessionBegin(Context context) {
        try {
            FileWriter fileWriter = new FileWriter(marker(context));
            try {
                fileWriter.write(Process.myPid() + ";" + System.currentTimeMillis());
                fileWriter.close();
            } finally {
            }
        } catch (IOException unused) {
        }
    }

    static void sessionEnd(Context context) {
        marker(context).delete();
    }

    static boolean lastEndedAbnormally(Context context) {
        File marker = marker(context);
        if (!marker.isFile()) {
            return false;
        }
        try {
            BufferedReader bufferedReader = new BufferedReader(new FileReader(marker));
            try {
                String readLine = bufferedReader.readLine();
                boolean z = !new File("/proc/" + Integer.parseInt(readLine.substring(0, readLine.indexOf(59)))).exists();
                bufferedReader.close();
                return z;
            } catch (Throwable th) {
                try {
                    bufferedReader.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (IOException | RuntimeException unused) {
            return true;
        }
    }

    static void write(Context context, OutputStream outputStream) throws IOException {
        write(context, outputStream, TAIL_SAVE, LOGCAT_SAVE);
    }

    static void write(Context context, OutputStream outputStream, long j, int i) throws IOException {
        File dataDir = AppFiles.dataDir(context);
        ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream);
        try {
            put(zipOutputStream, "device.txt", device(context));
            put(zipOutputStream, "settings.txt", settings(context, dataDir));
            if (dataDir != null) {
                tail(zipOutputStream, new File(dataDir, "nx.log"), "nx.log", j);
                tail(zipOutputStream, new File(dataDir, "nx.log.prev"), "nx.log.prev", j);
                whole(zipOutputStream, new File(dataDir, "config.txt"), "config.txt");
            }
            put(zipOutputStream, "logcat.txt", logcat(i));
            put(zipOutputStream, "exit_info.txt", exits(context));
            zipOutputStream.close();
        } catch (Throwable th) {
            try {
                zipOutputStream.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    private static void put(ZipOutputStream zipOutputStream, String str, String str2) throws IOException {
        zipOutputStream.putNextEntry(new ZipEntry(str));
        zipOutputStream.write(str2.getBytes(StandardCharsets.UTF_8));
        zipOutputStream.closeEntry();
    }

    private static void whole(ZipOutputStream zipOutputStream, File file, String str) throws IOException {
        if (!file.isFile() || file.length() >= 1048576) {
            return;
        }
        tail(zipOutputStream, file, str, 1048576L);
    }

    private static void tail(ZipOutputStream zipOutputStream, File file, String str, long j) throws IOException {
        if (!file.isFile()) {
            return;
        }
        RandomAccessFile randomAccessFile = new RandomAccessFile(file, "r");
        try {
            randomAccessFile.seek(Math.max(0L, randomAccessFile.length() - j));
            zipOutputStream.putNextEntry(new ZipEntry(str));
            byte[] bArr = new byte[65536];
            while (true) {
                int read = randomAccessFile.read(bArr);
                if (read <= 0) {
                    zipOutputStream.closeEntry();
                    randomAccessFile.close();
                    return;
                }
                zipOutputStream.write(bArr, 0, read);
            }
        } catch (Throwable th) {
            try {
                randomAccessFile.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    static String device(Context context) {
        StringBuilder sb = new StringBuilder();
        try {
            PackageInfo packageInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            sb.append("app=");
            sb.append(context.getPackageName());
            sb.append(' ');
            sb.append(packageInfo.versionName);
            sb.append(" (");
            sb.append(packageInfo.versionCode);
            sb.append(")\n");
        } catch (PackageManager.NameNotFoundException unused) {
            sb.append("app=?\n");
        }
        sb.append("manufacturer=");
        sb.append(Build.MANUFACTURER);
        sb.append("\nmodel=");
        sb.append(Build.MODEL);
        sb.append("\ndevice=");
        sb.append(Build.DEVICE);
        sb.append("\nhardware=");
        sb.append(Build.HARDWARE);
        sb.append("\nboard=");
        sb.append(Build.BOARD);
        sb.append("\nandroid=");
        sb.append(Build.VERSION.RELEASE);
        sb.append(" (sdk ");
        sb.append(Build.VERSION.SDK_INT);
        sb.append(")\nfingerprint=");
        sb.append(Build.FINGERPRINT);
        sb.append('\n');
        if (Build.VERSION.SDK_INT >= 31) {
            sb.append("soc=");
            sb.append(Build.SOC_MANUFACTURER);
            sb.append(' ');
            sb.append(Build.SOC_MODEL);
            sb.append('\n');
        }
        sb.append("abis=");
        sb.append(Arrays.toString(Build.SUPPORTED_ABIS));
        sb.append('\n');
        ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
        if (activityManager != null) {
            ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
            activityManager.getMemoryInfo(memoryInfo);
            sb.append("ram_mb=");
            sb.append(memoryInfo.totalMem >> 20);
            sb.append(" avail_mb=");
            sb.append(memoryInfo.availMem >> 20);
            sb.append('\n');
        }
        sb.append("cpus=");
        sb.append(Runtime.getRuntime().availableProcessors());
        sb.append("\nscreen=");
        Display defaultDisplay = ((WindowManager) context.getSystemService("window")).getDefaultDisplay();
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        sb.append(displayMetrics.widthPixels);
        sb.append('x');
        sb.append(displayMetrics.heightPixels);
        sb.append(" density=");
        sb.append(displayMetrics.densityDpi);
        sb.append('\n');
        for (Display.Mode mode : defaultDisplay.getSupportedModes()) {
            sb.append("display_mode=");
            sb.append(mode.getModeId());
            sb.append(' ');
            sb.append(mode.getPhysicalWidth());
            sb.append('x');
            sb.append(mode.getPhysicalHeight());
            sb.append('@');
            sb.append(mode.getRefreshRate());
            sb.append('\n');
        }
        sb.append("\n[gpu driver]\n");
        for (FeatureInfo featureInfo : context.getPackageManager().getSystemAvailableFeatures()) {
            if (featureInfo.name != null && featureInfo.name.startsWith("android.hardware.vulkan")) {
                sb.append(featureInfo.name);
                sb.append('=');
                sb.append(featureInfo.version);
                sb.append('\n');
            }
        }
        String[] strArr = {"ro.hardware.vulkan", "ro.hardware.egl", "ro.board.platform", "ro.product.board", "ro.soc.model", "ro.vendor.build.fingerprint"};
        for (int i = 0; i < 6; i++) {
            String str = strArr[i];
            sb.append(str);
            sb.append('=');
            sb.append(getprop(str));
            sb.append('\n');
        }
        sb.append("(the Vulkan device name is in nx.log: \"vk: using\")\n");
        return sb.toString();
    }

    private static String getprop(String str) {
        try {
            java.lang.Process start = new ProcessBuilder("getprop", str).redirectErrorStream(true).start();
            InputStream inputStream = start.getInputStream();
            try {
                byte[] bArr = new byte[ImageVerifier.MAX_DIMENSION];
                int read = inputStream.read(bArr);
                start.waitFor(1L, TimeUnit.SECONDS);
                String trim = read > 0 ? new String(bArr, 0, read, StandardCharsets.UTF_8).trim() : "";
                if (inputStream != null) {
                    inputStream.close();
                }
                return trim;
            } catch (Throwable th) {
                if (inputStream != null) {
                    try {
                        inputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        } catch (IOException | InterruptedException unused) {
            return "?";
        }
    }

    static String settings(Context context, File file) {
        StringBuilder sb = new StringBuilder("data=");
        sb.append(file);
        sb.append(AppFiles.ready(context) ? "" : " (not ready)");
        sb.append("\n[config.txt]\n");
        sb.append(LogFiles.tailText(new File(file, "config.txt"), 16384L));
        sb.append("\n[app.txt]\n");
        sb.append(LogFiles.tailText(AppFiles.appFile(context), 16384L));
        String[] strArr = {"feedback", "castlevania"};
        for (int i = 0; i < 2; i++) {
            String str = strArr[i];
            sb.append("\n[");
            sb.append(str);
            sb.append("]\n");
            sb.append(AppFiles.legacyPrefs(context, str));
        }
        return sb.toString();
    }

    private static String logcat(int i) {
        try {
            java.lang.Process start = new ProcessBuilder("logcat", "-d", "-v", "time", "-s", "castlevania:*", "AndroidRuntime:*", "DEBUG:*", "libc:*").redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            InputStream inputStream = start.getInputStream();
            try {
                byte[] bArr = new byte[65536];
                while (true) {
                    int read = inputStream.read(bArr);
                    if (read <= 0 || sb.length() >= i) {
                        break;
                    }
                    sb.append(new String(bArr, 0, read, StandardCharsets.UTF_8));
                }
                if (inputStream != null) {
                    inputStream.close();
                }
                start.waitFor(3L, TimeUnit.SECONDS);
                return sb.length() > i ? sb.substring(sb.length() - i) : sb.toString();
            } catch (Throwable th) {
                if (inputStream != null) {
                    try {
                        inputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        } catch (IOException | InterruptedException e) {
            return "logcat unavailable: " + String.valueOf(e) + "\n";
        }
    }

    static String exits(Context context) {
        ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
        StringBuilder sb = new StringBuilder();
        if (activityManager == null) {
            return sb.toString();
        }
        for (ApplicationExitInfo applicationExitInfo : activityManager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 6)) {
            sb.append(new Date(applicationExitInfo.getTimestamp()));
            sb.append(" reason=");
            sb.append(applicationExitInfo.getReason());
            sb.append(" status=");
            sb.append(applicationExitInfo.getStatus());
            sb.append(" importance=");
            sb.append(applicationExitInfo.getImportance());
            sb.append(' ');
            sb.append(applicationExitInfo.getDescription());
            sb.append('\n');
        }
        return sb.toString();
    }
}
