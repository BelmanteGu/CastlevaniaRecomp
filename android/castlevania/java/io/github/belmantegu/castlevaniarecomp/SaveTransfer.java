package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Exports and imports the game's saves (Options > Data): the files of <data>/user/save (BuildSave_0, PLAYERPREFS...)
 * as a .zip with a save/ folder. An import keeps a copy of the saves it replaces in <data>/user/save_backups/<time>/
 * (the 5 newest stay) and takes only plain files: no folders, no paths that leave the save folder.
 */
final class SaveTransfer {
    private static final long MAX_FILE = 64L * 1024 * 1024;
    private static final int KEEP_BACKUPS = 5;

    private SaveTransfer() {
    }

    static File saveDir(Context context) {
        return new File(AppFiles.dataDir(context), "user/save");
    }

    static boolean hasSaves(Context context) {
        File[] files = saveDir(context).listFiles(File::isFile);
        return files != null && files.length > 0;
    }

    static String fileName() {
        return "Castlevania-saves-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(new Date()) + ".zip";
    }

    /** Writes the saves as a zip; returns how many files went in. */
    static int export(Context context, OutputStream out) throws IOException {
        File[] files = saveDir(context).listFiles(File::isFile);
        if (files == null || files.length == 0) throw new IOException(Lang.s("There are no saves yet", "Ainda não há saves"));
        int n = 0;
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            byte[] buf = new byte[64 * 1024];
            for (File f : files) {
                zip.putNextEntry(new ZipEntry("save/" + f.getName()));
                try (InputStream in = new FileInputStream(f)) {
                    for (int r; (r = in.read(buf)) > 0; ) zip.write(buf, 0, r);
                }
                zip.closeEntry();
                n++;
            }
        }
        return n;
    }

    /** Replaces the saves with the zip's (after keeping a copy of the current ones); returns how many files came in. */
    static int importZip(Context context, InputStream in) throws IOException {
        // Read everything first: a broken zip leaves the current saves alone.
        List<String> names = new ArrayList<>();
        List<byte[]> datas = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(in)) {
            byte[] buf = new byte[64 * 1024];
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (e.isDirectory()) continue;
                String name = e.getName().replace('\\', '/');
                name = name.substring(name.lastIndexOf('/') + 1);  // save/BuildSave_0 or BuildSave_0
                if (name.isEmpty() || name.startsWith(".") || name.equals("..")) continue;
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                long total = 0;
                for (int r; (r = zip.read(buf)) > 0; ) {
                    total += r;
                    if (total > MAX_FILE) throw new IOException(Lang.s("A file in the zip is too big", "Um arquivo do zip é grande demais"));
                    bytes.write(buf, 0, r);
                }
                names.add(name);
                datas.add(bytes.toByteArray());
            }
        }
        if (!names.contains("BuildSave_0") && !names.contains("PLAYERPREFS"))
            throw new IOException(Lang.s("This zip has no Castlevania saves (BuildSave_0 / PLAYERPREFS)",
                    "Este zip não tem saves do Castlevania (BuildSave_0 / PLAYERPREFS)"));
        File dir = saveDir(context);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot make " + dir);
        backup(context, dir);
        for (int k = 0; k < names.size(); k++) {
            File target = new File(dir, names.get(k));
            File tmp = new File(dir, names.get(k) + ".import");
            try (OutputStream out = new FileOutputStream(tmp)) {
                out.write(datas.get(k));
            }
            if (!tmp.renameTo(target)) {
                tmp.delete();
                throw new IOException("cannot write " + target.getName());
            }
        }
        return names.size();
    }

    private static void backup(Context context, File dir) throws IOException {
        File[] files = dir.listFiles(File::isFile);
        if (files == null || files.length == 0) return;
        File root = new File(AppFiles.dataDir(context), "user/save_backups");
        File to = new File(root, new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()));
        if (!to.mkdirs() && !to.isDirectory()) throw new IOException("cannot make " + to);
        byte[] buf = new byte[64 * 1024];
        for (File f : files) {
            try (InputStream in = new FileInputStream(f); OutputStream out = new FileOutputStream(new File(to, f.getName()))) {
                for (int r; (r = in.read(buf)) > 0; ) out.write(buf, 0, r);
            }
        }
        File[] old = root.listFiles(File::isDirectory);
        if (old != null && old.length > KEEP_BACKUPS) {
            java.util.Arrays.sort(old);
            for (int k = 0; k < old.length - KEEP_BACKUPS; k++) DriverStore.deleteTree(old[k]);
        }
    }
}
