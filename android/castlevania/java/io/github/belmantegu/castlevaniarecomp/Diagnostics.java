package io.github.belmantegu.castlevaniarecomp;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;
import android.os.Process;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;
import io.github.belmantegu.ds.core.ImageVerifier;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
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

    /** The marker of the session that is (or was) running: "pid;start time", or "" if the last one ended cleanly. */
    static String markerText(Context context) {
        File file = marker(context);
        if (!file.isFile()) {
            return "";
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            return line == null ? "" : line;
        } catch (IOException e) {
            return "";
        }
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
            put(zipOutputStream, "README.txt", readme(context));
            put(zipOutputStream, "device.txt", device(context));
            put(zipOutputStream, "settings.txt", settings(context, dataDir));
            put(zipOutputStream, "files.txt", files(context, dataDir));
            if (dataDir != null) {
                tail(zipOutputStream, new File(dataDir, "nx.log"), "nx.log", j);
                tail(zipOutputStream, new File(dataDir, "nx.log.prev"), "nx.log.prev", j);
                whole(zipOutputStream, new File(dataDir, "config.txt"), "config.txt");
                whole(zipOutputStream, new File(dataDir, "pipelines.bad"), "pipelines.bad");
                // Every session the debug build kept (docs/castlevania/studies/debug-apk-3110.md): the newest eight.
                File[] sessions = new File(dataDir, "logs").listFiles();
                if (sessions != null) {
                    List<File> list = new ArrayList<>(Arrays.asList(sessions));
                    Collections.sort(list, new java.util.Comparator<File>() {
                        @Override
                        public int compare(File a, File b) {
                            return b.getName().compareTo(a.getName());
                        }
                    });
                    for (int k = 0; k < list.size() && k < 8; k++) {
                        tail(zipOutputStream, list.get(k), "logs/" + list.get(k).getName(), 1048576L);
                    }
                }
            }
            File javaCrash = new File(dataDir != null ? dataDir : context.getFilesDir(), "java_crash.txt");
            whole(zipOutputStream, javaCrash, "java_crash.txt");
            put(zipOutputStream, "logcat_game.txt", logcat(i, true));
            put(zipOutputStream, "logcat_all.txt", logcat(i, false));
            put(zipOutputStream, "exit_info.txt", exits(context, 20));
            exitTraces(context, zipOutputStream);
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
        sb.append("(the Vulkan device name and every limit, feature and format are in nx.log: \"vkreport:\")\n");
        sb.append(extra(context));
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

    private static String logcat(int i, boolean gameOnly) {
        try {
            List<String> args = new ArrayList<>(Arrays.asList("logcat", "-d", "-v", "threadtime"));
            if (gameOnly) {
                // The native log tag is the library's name (castlevania-full), not "castlevania": the old filter lost the game's lines.
                args.addAll(Arrays.asList("-b", "main,system,crash", "-s", "castlevania-full:V", "castlevania:V", "AndroidRuntime:V",
                        "DEBUG:V", "libc:V", "tombstoned:V", "vulkan:V", "GraphicsEnvironment:V", "ActivityManager:V", "lmkd:V",
                        "lowmemorykiller:V", "art:W", "Adreno:V", "Mali:V", "libEGL:V", "VK_ANDROID:V"));
            } else {
                args.addAll(Arrays.asList("-b", "main,system,crash,events"));
            }
            java.lang.Process start = new ProcessBuilder(args).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            InputStream inputStream = start.getInputStream();
            try {
                byte[] bArr = new byte[65536];
                while (true) {
                    int read = inputStream.read(bArr);
                    if (read <= 0) {
                        break;
                    }
                    sb.append(new String(bArr, 0, read, StandardCharsets.UTF_8));
                    if (sb.length() > 2 * i) {
                        sb.delete(0, sb.length() - i);  // keep reading to the end: the tail is what counts
                    }
                }
                inputStream.close();
                start.waitFor(3L, TimeUnit.SECONDS);
                return sb.length() > i ? sb.substring(sb.length() - i) : sb.toString();
            } catch (Throwable th) {
                try {
                    inputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (IOException | InterruptedException e) {
            return "logcat unavailable: " + String.valueOf(e) + "\n";
        }
    }

    static String exits(Context context) {
        return exits(context, 10);
    }

    static String reasonName(int reason) {
        switch (reason) {
            case 1: return "EXIT_SELF";
            case 2: return "SIGNALED";
            case 3: return "LOW_MEMORY";
            case 4: return "CRASH";
            case 5: return "CRASH_NATIVE";
            case 6: return "ANR";
            case 7: return "INITIALIZATION_FAILURE";
            case 8: return "PERMISSION_CHANGE";
            case 9: return "EXCESSIVE_RESOURCE_USAGE";
            case 10: return "USER_REQUESTED";
            case 11: return "USER_STOPPED";
            case 12: return "DEPENDENCY_DIED";
            case 13: return "OTHER";
            case 14: return "FREEZER";
            case 15: return "PACKAGE_STATE_CHANGE";
            case 16: return "PACKAGE_UPDATED";
            default: return "UNKNOWN";
        }
    }

    private static String importanceName(int importance) {
        if (importance <= 100) return "foreground";
        if (importance <= 125) return "foreground_service";
        if (importance <= 200) return "visible";
        if (importance <= 300) return "service";
        if (importance <= 400) return "cached";
        return "gone(" + importance + ")";
    }

    /** What Android recorded of each death of this app: the reason by name, the process, the memory it held, the text. */
    static String exits(Context context, int max) {
        ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
        StringBuilder sb = new StringBuilder();
        if (activityManager == null) {
            return sb.toString();
        }
        for (ApplicationExitInfo info : activityManager.getHistoricalProcessExitReasons(context.getPackageName(), 0, max)) {
            sb.append(new Date(info.getTimestamp()));
            sb.append(" process=").append(info.getProcessName());
            sb.append(" pid=").append(info.getPid());
            sb.append(" reason=").append(reasonName(info.getReason())).append('(').append(info.getReason()).append(')');
            sb.append(" status=").append(info.getStatus());
            sb.append(" importance=").append(importanceName(info.getImportance()));
            sb.append(" pss=").append(info.getPss() >> 10).append("MB rss=").append(info.getRss() >> 10).append("MB ");
            sb.append(info.getDescription()).append('\n');
        }
        return sb.toString();
    }

    /** The traces Android keeps for the deaths that have one: the tombstone of a native crash, the stacks of an ANR. */
    static void exitTraces(Context context, ZipOutputStream zip) {
        ActivityManager am = (ActivityManager) context.getSystemService("activity");
        if (am == null) {
            return;
        }
        int written = 0;
        try {
            for (ApplicationExitInfo info : am.getHistoricalProcessExitReasons(context.getPackageName(), 0, 12)) {
                if (written >= 5 || (info.getReason() != ApplicationExitInfo.REASON_CRASH_NATIVE
                        && info.getReason() != ApplicationExitInfo.REASON_ANR && info.getReason() != ApplicationExitInfo.REASON_CRASH)) {
                    continue;
                }
                try (InputStream in = info.getTraceInputStream()) {
                    if (in == null) {
                        continue;
                    }
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = in.read(buffer)) > 0 && bytes.size() < 614400) {
                        bytes.write(buffer, 0, n);
                    }
                    // A native crash's trace is a protobuf tombstone (decode: tools/decode_tombstone.py); an ANR's is text.
                    String ext = info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE ? ".pb" : ".txt";
                    zip.putNextEntry(new ZipEntry("exit_trace_" + reasonName(info.getReason()) + "_" + info.getTimestamp() + ext));
                    zip.write(bytes.toByteArray());
                    zip.closeEntry();
                    written++;
                } catch (Exception ignored) {
                }
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static String readSmall(String path, int max) {
        try (FileInputStream in = new FileInputStream(path)) {
            byte[] buffer = new byte[max];
            int total = 0;
            int n;
            while (total < max && (n = in.read(buffer, total, max - total)) > 0) {
                total += n;
            }
            return new String(buffer, 0, total, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return "(unreadable: " + e.getClass().getSimpleName() + ")";
        }
    }

    private static String thermalName(int status) {
        String[] names = {"none", "light", "moderate", "severe", "critical", "emergency", "shutdown"};
        return status >= 0 && status < names.length ? names[status] : String.valueOf(status);
    }

    /** Power, heat, memory, storage, kernel and the properties that matter: the rest of the phone's story. */
    private static String extra(Context context) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n[power and thermal]\n");
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            try {
                sb.append("thermal_status=").append(thermalName(pm.getCurrentThermalStatus()));
                sb.append(" headroom_10s=").append(pm.getThermalHeadroom(10)).append('\n');
            } catch (RuntimeException e) {
                sb.append("thermal=unavailable\n");
            }
            sb.append("power_save=").append(pm.isPowerSaveMode());
            sb.append(" sustained_performance_supported=").append(pm.isSustainedPerformanceModeSupported()).append('\n');
        }
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery != null) {
            sb.append("battery level=").append(battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)).append('/')
                    .append(battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
            sb.append(" temp_c=").append(battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0);
            sb.append(" voltage_mv=").append(battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0));
            sb.append(" status=").append(battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1));
            sb.append(" plugged=").append(battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1));
            sb.append(" health=").append(battery.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)).append('\n');
        }
        sb.append("\n[memory]\n");
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            sb.append("total_mb=").append(mi.totalMem >> 20).append(" avail_mb=").append(mi.availMem >> 20);
            sb.append(" low_memory_threshold_mb=").append(mi.threshold >> 20).append(" low_memory=").append(mi.lowMemory).append('\n');
            sb.append("memory_class=").append(am.getMemoryClass()).append(" large_memory_class=").append(am.getLargeMemoryClass());
            sb.append(" low_ram_device=").append(am.isLowRamDevice()).append('\n');
        }
        Runtime rt = Runtime.getRuntime();
        sb.append("java_heap max_mb=").append(rt.maxMemory() >> 20).append(" total_mb=").append(rt.totalMemory() >> 20)
                .append(" free_mb=").append(rt.freeMemory() >> 20).append('\n');
        sb.append("\n[storage]\n");
        File dataDir = AppFiles.dataDir(context);
        File[] roots = {dataDir, context.getFilesDir(), Environment.getExternalStorageDirectory()};
        for (File root : roots) {
            if (root == null || !root.exists()) {
                continue;
            }
            try {
                StatFs fs = new StatFs(root.getPath());
                sb.append(root).append(" free_mb=").append(fs.getAvailableBytes() >> 20).append(" total_mb=").append(fs.getTotalBytes() >> 20).append('\n');
            } catch (RuntimeException ignored) {
            }
        }
        sb.append("\n[uptime]\nelapsed_realtime_s=").append(SystemClock.elapsedRealtime() / 1000).append(" report_time=").append(new Date()).append('\n');
        sb.append("\n[kernel]\n").append(readSmall("/proc/version", 1024)).append("os.version=").append(System.getProperty("os.version")).append('\n');
        sb.append("\n[/proc/meminfo]\n").append(readSmall("/proc/meminfo", 3000));
        sb.append("\n[/proc/pressure]\n");
        for (String name : new String[]{"memory", "cpu", "io"}) {
            sb.append(name).append(": ").append(readSmall("/proc/pressure/" + name, 400)).append('\n');
        }
        sb.append("\n[/proc/cpuinfo]\n").append(readSmall("/proc/cpuinfo", 5000));
        sb.append("\n[system properties]\n").append(properties());
        return sb.toString();
    }

    /** The properties that describe the device, GPU stack and memory policy; nothing that identifies the owner. */
    private static String properties() {
        String[] keep = {"ro.build.", "ro.product.", "ro.hardware", "ro.board.", "ro.soc.", "ro.vendor.build.", "ro.boot.hardware",
                "ro.opengles", "ro.hwui.", "ro.config.low_ram", "ro.lmk.", "dalvik.vm.heap", "ro.sf.", "ro.surface_flinger.",
                "ro.bionic.", "ro.treble", "ro.vndk", "ro.arch", "ro.vendor.gpu", "ro.gfx", "debug.hwui", "debug.sf", "persist.sys.dalvik",
                "ro.kernel."};
        String[] drop = {"serial", "imei", "mac", "android_id", "fingerprint.hash", "ro.boot.serialno", "wifi", "bluetooth", "ro.build.display.id"};
        StringBuilder sb = new StringBuilder();
        try {
            java.lang.Process start = new ProcessBuilder("getprop").redirectErrorStream(true).start();
            BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(start.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null && sb.length() < 24000) {
                // [key]: [value]
                int a = line.indexOf("]: [");
                if (!line.startsWith("[") || a < 0) {
                    continue;
                }
                String key = line.substring(1, a);
                boolean wanted = false;
                for (String k : keep) {
                    wanted |= key.startsWith(k);
                }
                for (String d : drop) {
                    wanted &= !key.contains(d);
                }
                if (wanted) {
                    sb.append(line).append('\n');
                }
            }
            reader.close();
            start.waitFor(2L, TimeUnit.SECONDS);
        } catch (IOException | InterruptedException e) {
            sb.append("getprop unavailable: ").append(e).append('\n');
        }
        return sb.toString();
    }

    /** The data folder as the game sees it: what is there, how big, how much room is left, the quarantine, the import index. */
    static String files(Context context, File dataDir) {
        StringBuilder sb = new StringBuilder();
        sb.append("data=").append(dataDir).append('\n');
        if (dataDir == null || !dataDir.isDirectory()) {
            return sb.append("(not available)\n").toString();
        }
        File[] entries = dataDir.listFiles();
        if (entries != null) {
            Arrays.sort(entries);
            for (File f : entries) {
                if (f.isDirectory()) {
                    long[] count = {0, 0};
                    walk(f, count, 0);
                    sb.append("[dir] ").append(f.getName()).append(" files=").append(count[0]).append(" size_mb=").append(count[1] >> 20).append('\n');
                } else {
                    sb.append("[file] ").append(f.getName()).append(" size=").append(f.length()).append(" modified=").append(new Date(f.lastModified())).append('\n');
                }
            }
        }
        sb.append("\n[session.marker]\n").append(readSmall(new File(context.getFilesDir(), "session.marker").getPath(), 256)).append('\n');
        sb.append("\n[pipelines.bad]\n").append(LogFiles.tailText(new File(dataDir, "pipelines.bad"), 4096L)).append('\n');
        // The compile journal: one 128-byte slot per compile worker, "B <stable id> <vertex shader> <fragment shader>" while the
        // driver compiles. A slot still set means the process died inside the driver's compiler on that pipeline.
        File crash = new File(dataDir, "pipelines.crash");
        sb.append("\n[pipelines.crash]\n").append(crash.isFile() ? "present (" + crash.length() + " bytes)" : "absent").append('\n');
        if (crash.isFile()) {
            try (FileInputStream in = new FileInputStream(crash)) {
                byte[] bytes = new byte[512];
                int n = in.read(bytes);
                for (int slot = 0; slot * 128 < n; slot++) {
                    int end = slot * 128;
                    while (end < n && end < (slot + 1) * 128 && bytes[end] != 0) {
                        end++;
                    }
                    String text = new String(bytes, slot * 128, end - slot * 128, StandardCharsets.UTF_8).trim();
                    sb.append("slot ").append(slot).append(": ").append(text.isEmpty() ? "(empty: no compile was running)" : "COMPILING WHEN IT DIED -> " + text).append('\n');
                }
            } catch (IOException ignored) {
            }
        }
        sb.append("\n[.import head]\n");
        File index = new File(dataDir, ".import/index.tsv");
        sb.append(index.isFile() ? readSmall(index.getPath(), 1500) : "(no index.tsv)").append('\n');
        return sb.toString();
    }

    private static void walk(File dir, long[] count, int depth) {
        File[] list = dir.listFiles();
        if (list == null || count[0] > 50000 || depth > 6) {
            return;
        }
        for (File f : list) {
            if (f.isDirectory()) {
                walk(f, count, depth + 1);
            } else {
                count[0]++;
                count[1] += f.length();
            }
        }
    }

    private static String readme(Context context) {
        return "Castlevania recomp debug report\n"
                + "================================\n"
                + "Send this zip as it is. What is inside, in the order to read it:\n\n"
                + "device.txt      the phone: model, SoC, Android, RAM, battery, heat, storage, kernel, properties\n"
                + "exit_info.txt   what Android recorded of each death of the app: reason (LOW_MEMORY = killed for memory,\n"
                + "                CRASH_NATIVE = a crash in the game, ANR, SIGNALED...), the process, memory held at death\n"
                + "exit_trace_*    the tombstone (.pb) or ANR stacks Android kept for those deaths\n"
                + "nx.log          the game's own log of the last session. With the debug build every line has\n"
                + "                [seconds since start, thread]; 'BOOT:' lines are the steps reached; 'sys:' lines are memory,\n"
                + "                swap, pressure, threads, temperatures every 5 s; 'vkreport:' is the whole Vulkan device;\n"
                + "                'crash context' / 'hang:' are what the game wrote when it crashed or stopped\n"
                + "nx.log.prev     the session before it\n"
                + "logs/           up to eight earlier sessions, newest first by name (session-YYYYMMDD-HHMMSS.log)\n"
                + "logcat_game.txt the system log of the game's process (and the crash tombstone text, tag DEBUG)\n"
                + "logcat_all.txt  the same without the tag filter (own app only unless READ_LOGS was granted)\n"
                + "java_crash.txt  a crash of the launcher side, if any\n"
                + "files.txt       the data folder: files, sizes, free space, the pipeline quarantine, the import index\n"
                + "settings.txt / config.txt   the options in effect\n";
    }

    /** A crash of the Java side (launcher or the game activity): its stack, into java_crash.txt, before the app dies. */
    static void recordJavaCrash(Context context, Thread thread, Throwable error) {
        try {
            File dir = AppFiles.dataDir(context);
            File file = new File(dir != null ? dir : context.getFilesDir(), "java_crash.txt");
            if (file.length() > 65536) {
                file.delete();
            }
            try (FileWriter writer = new FileWriter(file, true)) {
                writer.write("== " + new Date() + " process=" + android.app.Application.getProcessName() + " thread=" + thread.getName() + "\n");
                writer.write(Log.getStackTraceString(error));
                writer.write("\n");
            }
        } catch (Throwable ignored) {
        }
    }
}
