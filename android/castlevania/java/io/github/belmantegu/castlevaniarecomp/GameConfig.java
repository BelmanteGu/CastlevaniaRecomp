package io.github.belmantegu.castlevaniarecomp;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
final class GameConfig {
    private final List<String> lines = new ArrayList();

    GameConfig() {
    }

    static GameConfig parse(String str) {
        GameConfig gameConfig = new GameConfig();
        if (str != null && !str.isEmpty()) {
            String[] split = str.split("\n", -1);
            int length = split.length;
            if (length > 0 && split[length - 1].isEmpty()) {
                length--;
            }
            for (int i = 0; i < length; i++) {
                gameConfig.lines.add(strip(split[i]));
            }
        }
        return gameConfig;
    }

    private static String strip(String str) {
        int length = str.length();
        while (length > 0) {
            int i = length - 1;
            if (str.charAt(i) != '\r' && str.charAt(i) != ' ') {
                break;
            }
            length--;
        }
        return str.substring(0, length);
    }

    private static boolean isKey(String str, String str2) {
        int indexOf = str.indexOf(61);
        return indexOf > 0 && str.substring(0, indexOf).equals(str2);
    }

    private int find(String str) {
        for (int i = 0; i < this.lines.size(); i++) {
            if (isKey(this.lines.get(i), str)) {
                return i;
            }
        }
        return -1;
    }

    String get(String str) {
        int find = find(str);
        if (find < 0) {
            return null;
        }
        return this.lines.get(find).substring(this.lines.get(find).indexOf(61) + 1);
    }

    void set(String str, String str2) {
        if (str2 == null) {
            for (int size = this.lines.size() - 1; size >= 0; size--) {
                if (isKey(this.lines.get(size), str)) {
                    this.lines.remove(size);
                }
            }
            return;
        }
        int find = find(str);
        if (find < 0) {
            this.lines.add(str + "=" + str2);
            return;
        }
        this.lines.set(find, str + "=" + str2);
        for (int size2 = this.lines.size() + (-1); size2 > find; size2--) {
            if (isKey(this.lines.get(size2), str)) {
                this.lines.remove(size2);
            }
        }
    }

    String toText() {
        StringBuilder sb = new StringBuilder();
        Iterator<String> it = this.lines.iterator();
        while (it.hasNext()) {
            sb.append(it.next());
            sb.append('\n');
        }
        return sb.toString();
    }

    static GameConfig load(File file) {
        if (file == null || !file.isFile()) {
            return new GameConfig();
        }
        try {
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
            try {
                StringBuilder sb = new StringBuilder();
                char[] cArr = new char[4096];
                while (true) {
                    int read = bufferedReader.read(cArr);
                    if (read <= 0) {
                        GameConfig parse = parse(sb.toString());
                        bufferedReader.close();
                        return parse;
                    }
                    sb.append(cArr, 0, read);
                }
            } finally {
            }
        } catch (IOException unused) {
            return new GameConfig();
        }
    }

    void save(File file) throws IOException {
        File file2 = new File(file.getPath() + ".tmp");
        OutputStreamWriter outputStreamWriter = new OutputStreamWriter(new FileOutputStream(file2), StandardCharsets.UTF_8);
        try {
            outputStreamWriter.write(toText());
            outputStreamWriter.close();
            if (file2.renameTo(file)) {
                return;
            }
            file.delete();
            if (file2.renameTo(file)) {
                return;
            }
            throw new IOException("rename failed: " + String.valueOf(file));
        } catch (Throwable th) {
            try {
                outputStreamWriter.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }
}
