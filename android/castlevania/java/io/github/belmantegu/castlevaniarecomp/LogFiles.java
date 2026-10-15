package io.github.belmantegu.castlevaniarecomp;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
final class LogFiles {
    private LogFiles() {
    }

    static byte[] tailBytes(File file, long j) throws IOException {
        if (!file.isFile()) {
            return new byte[0];
        }
        RandomAccessFile randomAccessFile = new RandomAccessFile(file, "r");
        try {
            long length = randomAccessFile.length();
            long max = Math.max(0L, length - j);
            randomAccessFile.seek(max);
            byte[] bArr = new byte[(int) (length - max)];
            randomAccessFile.readFully(bArr);
            randomAccessFile.close();
            return bArr;
        } catch (Throwable th) {
            try {
                randomAccessFile.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    static String tailText(File file, long j) {
        int indexOf;
        try {
            String str = new String(tailBytes(file, j), StandardCharsets.UTF_8);
            return (file.length() <= j || (indexOf = str.indexOf(10)) < 0 || indexOf >= str.length() + (-1)) ? str : str.substring(indexOf + 1);
        } catch (IOException unused) {
            return "";
        }
    }

    static String valueOf(String str, String str2) {
        if (str == null) {
            return "";
        }
        String[] strArr = {"=", ": "};
        for (int i = 0; i < 2; i++) {
            String str3 = strArr[i];
            int indexOf = str.indexOf(str2 + str3);
            if (indexOf >= 0) {
                if (indexOf > 0) {
                    int i2 = indexOf - 1;
                    if (str.charAt(i2) != '\n' && str.charAt(i2) != ' ') {
                    }
                }
                int length = indexOf + str2.length() + str3.length();
                int i3 = length;
                while (i3 < str.length() && str.charAt(i3) != ',' && str.charAt(i3) != '\n') {
                    i3++;
                }
                return str.substring(length, i3).trim();
            }
        }
        return "";
    }

    static boolean rotate(File file) {
        if (!file.isFile()) {
            return false;
        }
        File file2 = new File(file.getPath() + ".1");
        file2.delete();
        return file.renameTo(file2);
    }

    static String deviceName(String str) {
        if (str != null) {
            Matcher matcher = Pattern.compile("vk: using (.+?) \\(api ").matcher(str);
            if (matcher.find()) {
                return matcher.group(1).trim();
            }
            Matcher matcher2 = Pattern.compile("device: ([^,\n]+), api ").matcher(str);
            String str2 = "";
            while (matcher2.find()) {
                str2 = matcher2.group(1).trim();
            }
            if (!str2.isEmpty()) {
                return str2;
            }
        }
        return valueOf(str, "device");
    }

    static String headText(File file, int i) {
        if (!file.isFile()) {
            return "";
        }
        try {
            FileInputStream fileInputStream = new FileInputStream(file);
            try {
                int min = (int) Math.min(file.length(), i);
                byte[] bArr = new byte[min];
                int i2 = 0;
                while (i2 < min) {
                    int read = fileInputStream.read(bArr, i2, min - i2);
                    if (read < 0) {
                        break;
                    }
                    i2 += read;
                }
                String str = new String(bArr, 0, i2, StandardCharsets.UTF_8);
                fileInputStream.close();
                return str;
            } finally {
            }
        } catch (IOException unused) {
            return "";
        }
    }
}
