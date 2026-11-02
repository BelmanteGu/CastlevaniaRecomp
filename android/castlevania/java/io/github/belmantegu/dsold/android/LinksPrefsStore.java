package io.github.belmantegu.dsold.android;

import android.content.Context;
import android.content.SharedPreferences;
import io.github.belmantegu.dsold.core.LinksClient;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Set;

/* loaded from: classes.dex */
public final class LinksPrefsStore implements LinksClient.Store {
    private final File dir;
    private final SharedPreferences prefs;

    public LinksPrefsStore(Context context) {
        this.prefs = context.getSharedPreferences("ds_links", 0);
        this.dir = new File(context.getFilesDir(), "ds_links");
    }

    @Override // io.github.belmantegu.dsold.core.LinksClient.Store
    public String get(String str) {
        return this.prefs.getString(str, null);
    }

    @Override // io.github.belmantegu.dsold.core.LinksClient.Store
    public void put(String str, String str2) {
        this.prefs.edit().putString(str, str2).apply();
    }

    private static boolean name(String str) {
        return str != null && str.matches("[0-9a-f]{64}");
    }

    @Override // io.github.belmantegu.dsold.core.LinksClient.Store
    public byte[] getBlob(String str) {
        if (!name(str)) {
            return null;
        }
        File file = new File(this.dir, str);
        try {
            if (!file.isFile() || file.length() > 262144) {
                return null;
            }
            return Files.readAllBytes(file.toPath());
        } catch (IOException unused) {
            return null;
        }
    }

    @Override // io.github.belmantegu.dsold.core.LinksClient.Store
    public void putBlob(String str, byte[] bArr) {
        if (name(str)) {
            if (this.dir.isDirectory() || this.dir.mkdirs()) {
                File file = new File(this.dir, str + ".tmp");
                try {
                    FileOutputStream fileOutputStream = new FileOutputStream(file);
                    try {
                        fileOutputStream.write(bArr);
                        fileOutputStream.close();
                        if (file.renameTo(new File(this.dir, str))) {
                            return;
                        }
                        file.delete();
                    } finally {
                    }
                } catch (IOException unused) {
                    file.delete();
                }
            }
        }
    }

    @Override // io.github.belmantegu.dsold.core.LinksClient.Store
    public void pruneBlobs(Set<String> set) {
        File[] listFiles = this.dir.listFiles();
        if (listFiles == null) {
            return;
        }
        for (File file : listFiles) {
            if (!set.contains(file.getName())) {
                file.delete();
            }
        }
    }
}
