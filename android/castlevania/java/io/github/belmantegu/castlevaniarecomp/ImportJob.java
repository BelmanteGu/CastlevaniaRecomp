package io.github.belmantegu.castlevaniarecomp;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * One import at a time, on its own thread; the launcher polls the fields. Two kinds:
 * <ul>
 * <li>NSP (the full game): a folder the player picked with prod.keys (+ title.keys) and the game's NSPs (base +
 * update, in it or in its sub-folders). The native importer (NativeImporter) writes analysis/ and extract/romfs/;
 * then the translated shaders bundled in the APK (assets/spirv.zip) go to spirv/ and the default config.txt is
 * written when there is none.</li>
 * <li>ZIP: a data pack made earlier (Castlevania-data.zip), copied as it is (ZipImporter).</li>
 * </ul>
 * (Rewritten: the original work() did not decompile.)
 */
final class ImportJob {
    private static final String TAG = "castlevania";
    private static volatile ImportJob current;
    volatile boolean acknowledged;
    volatile boolean cancelled;
    volatile long done;
    volatile String error;
    volatile int files;
    volatile int filesTotal;
    volatile boolean finished;
    volatile ZipImporter.Result result;
    volatile double seconds;
    volatile long total;
    volatile boolean nsp;
    volatile String phase = "";
    final AtomicBoolean cancel = new AtomicBoolean();
    volatile String currentName = "";
    private final long startedAt = System.nanoTime();

    ImportJob() {
    }

    static ImportJob current() {
        return current;
    }

    void requestCancel() {
        cancel.set(true);
        if (nsp && NativeImporter.load()) {
            NativeImporter.cancel();
        }
    }

    static synchronized ImportJob start(final ContentResolver contentResolver, final Uri uri, final File file) {
        if (current != null && !current.finished) {
            return current;
        }
        final ImportJob job = new ImportJob();
        current = job;
        new Thread(new Runnable() {
            @Override
            public void run() {
                job.work(contentResolver, uri, file);
            }
        }, "castlevania-import").start();
        return job;
    }

    static synchronized ImportJob startNsp(final Context context, final Uri tree, final File dir) {
        if (current != null && !current.finished) {
            return current;
        }
        final ImportJob job = new ImportJob();
        job.nsp = true;
        current = job;
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                job.workNsp(app, tree, dir);
            }
        }, "castlevania-import").start();
        return job;
    }

    /** Only the shaders (and config): an APK update that ships a newer shader set over an imported game. */
    static synchronized ImportJob startShaders(final Context context, final File dir) {
        if (current != null && !current.finished) {
            return current;
        }
        final ImportJob job = new ImportJob();
        job.nsp = true;
        job.phase = "shaders";
        current = job;
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    job.installShaders(app.getAssets(), dir);
                    installConfig(app.getAssets(), dir);
                } catch (IOException | RuntimeException e) {
                    job.error = e.getMessage();
                } finally {
                    job.seconds = (System.nanoTime() - job.startedAt) / 1.0E9d;
                    job.finished = true;
                }
            }
        }, "castlevania-shaders").start();
        return job;
    }

    // ---- ZIP data pack ----

    void work(ContentResolver contentResolver, Uri uri, File dir) {
        ParcelFileDescriptor pfd = null;
        try {
            ZipImporter.cleanParts(dir);
            pfd = contentResolver.openFileDescriptor(uri, "r");
            if (pfd == null) {
                throw new IOException(Lang.s("Could not open the chosen file", "Nao foi possivel abrir o arquivo escolhido"));
            }
            java.nio.channels.FileChannel ch = new FileInputStream(pfd.getFileDescriptor()).getChannel();
            try {
                ch.size();
                ch.position();
            } catch (IOException e) {
                throw new IOException(Lang.s("This file cannot be read directly; copy the ZIP to the phone's storage (Downloads) and choose it there",
                        "Este arquivo nao permite leitura direta; copie o ZIP para o armazenamento do aparelho (Downloads) e escolha-o la"));
            }
            this.result = ZipImporter.run(ch, dir, new ZipImporter.Listener() {
                @Override
                public void onProgress(long d, long t, int i, int n, String name) {
                    ImportJob.this.done = d;
                    ImportJob.this.total = t;
                    ImportJob.this.files = i;
                    ImportJob.this.filesTotal = n;
                    ImportJob.this.currentName = name;
                }
            }, this.cancel);
            ZipImporter.cleanParts(dir);
        } catch (ZipImporter.CancelledException e) {
            this.cancelled = true;
            this.error = Lang.s("Import cancelled. The files already copied are kept.", "Importacao cancelada. Os arquivos ja copiados foram mantidos.");
        } catch (SecurityException e) {
            this.error = Lang.s("No permission to read the file: ", "Sem permissao para ler o arquivo: ") + e.getMessage();
        } catch (IOException e) {
            this.error = e.getMessage();
        } catch (RuntimeException e) {
            this.error = Lang.s("Unexpected error: ", "Erro inesperado: ") + e;
        } finally {
            if (pfd != null) {
                try {
                    pfd.close();
                } catch (IOException ignored) {
                }
            }
            this.seconds = (System.nanoTime() - this.startedAt) / 1.0E9d;
            this.finished = true;
        }
    }

    // ---- NSP + keys folder ----

    private static final class Doc {
        String name;
        Uri uri;
    }

    private static void list(ContentResolver cr, Uri tree, String docId, int depth, List<Doc> out) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        String[] cols = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
        try (Cursor c = cr.query(children, cols, null, null, null)) {
            if (c == null) {
                return;
            }
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    if (depth < 3) {
                        list(cr, tree, id, depth + 1, out);
                    }
                    continue;
                }
                String low = name == null ? "" : name.toLowerCase(Locale.ROOT);
                if (low.endsWith(".nsp") || low.equals("prod.keys") || low.equals("title.keys") || low.equals("keys.txt")) {
                    Doc d = new Doc();
                    d.name = name;
                    d.uri = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                    out.add(d);
                }
            }
        }
    }

    void workNsp(Context context, Uri tree, File dir) {
        ContentResolver cr = context.getContentResolver();
        List<ParcelFileDescriptor> open = new ArrayList<>();
        try {
            this.phase = "scan";
            if (!NativeImporter.load()) {
                throw new IOException("libnximport: " + NativeImporter.loadError());
            }
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException(Lang.s("Could not create the folder ", "Nao foi possivel criar a pasta ") + dir);
            }
            List<Doc> docs = new ArrayList<>();
            list(cr, tree, DocumentsContract.getTreeDocumentId(tree), 0, docs);
            boolean keys = false;
            int nsps = 0;
            for (Doc d : docs) {
                String low = d.name.toLowerCase(Locale.ROOT);
                keys |= low.equals("prod.keys") || low.equals("keys.txt");
                nsps += low.endsWith(".nsp") ? 1 : 0;
            }
            if (!keys) {
                throw new IOException(Lang.s("prod.keys was not found in the chosen folder (or its sub-folders).",
                        "O prod.keys nao foi encontrado na pasta escolhida (nem nas subpastas)."));
            }
            if (nsps == 0) {
                throw new IOException(Lang.s("No .nsp file in the chosen folder (or its sub-folders).",
                        "Nenhum arquivo .nsp na pasta escolhida (nem nas subpastas)."));
            }
            String[] names = new String[docs.size()];
            int[] fds = new int[docs.size()];
            for (int i = 0; i < docs.size(); i++) {
                ParcelFileDescriptor pfd = cr.openFileDescriptor(docs.get(i).uri, "r");
                if (pfd == null) {
                    throw new IOException(Lang.s("Could not open ", "Nao foi possivel abrir ") + docs.get(i).name);
                }
                open.add(pfd);
                names[i] = docs.get(i).name;
                fds[i] = pfd.getFd();
            }
            this.filesTotal = 0;
            int rc = NativeImporter.run(dir.getAbsolutePath(), names, fds, NativeImporter.TITLE_ID, false, new NativeImporter.Callback() {
                @Override
                public void progress(String phase, long d, long t, String item) {
                    ImportJob.this.phase = phase;
                    ImportJob.this.done = d;
                    ImportJob.this.total = t;
                    ImportJob.this.currentName = item;
                    if (ImportJob.this.cancel.get()) {
                        NativeImporter.cancel();
                    }
                }

                @Override
                public void log(String line) {
                    Log.i(TAG, "import: " + line);
                }
            });
            if (rc == 4) {
                this.cancelled = true;
                throw new IOException(Lang.s("Import cancelled. What was already written is kept; the next import continues from there.",
                        "Importacao cancelada. O que ja foi gravado fica; a proxima importacao continua dali."));
            }
            if (rc != 0) {
                throw new IOException(NativeImporter.lastError());
            }
            installShaders(context.getAssets(), dir);
            installConfig(context.getAssets(), dir);
            this.phase = "done";
        } catch (IOException e) {
            this.error = e.getMessage();
        } catch (SecurityException e) {
            this.error = Lang.s("No permission to read the folder: ", "Sem permissao para ler a pasta: ") + e.getMessage();
        } catch (RuntimeException e) {
            this.error = Lang.s("Unexpected error: ", "Erro inesperado: ") + e;
        } finally {
            for (ParcelFileDescriptor p : open) {
                try {
                    p.close();
                } catch (IOException ignored) {
                }
            }
            this.seconds = (System.nanoTime() - this.startedAt) / 1.0E9d;
            this.finished = true;
        }
    }

    /** assets/spirv.zip -> dir/spirv/ (the translated shaders), unless this APK's set is already there. */
    void installShaders(AssetManager assets, File dir) throws IOException {
        File spirv = new File(dir, "spirv");
        File stamp = new File(spirv, ".apk-shaders");
        String version = shadersId(assets);
        if (stamp.isFile() && version.equals(read(stamp)) && new File(spirv, "results.tsv").isFile()) {
            return;
        }
        this.phase = "shaders";
        if (!spirv.isDirectory() && !spirv.mkdirs()) {
            throw new IOException("cannot create " + spirv);
        }
        String root = spirv.getCanonicalPath() + File.separator;
        byte[] buf = new byte[1 << 16];
        int n = 0;
        try (ZipInputStream zip = new ZipInputStream(assets.open("spirv.zip"))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (e.isDirectory()) {
                    continue;
                }
                String name = e.getName();
                name = name.substring(name.lastIndexOf('/') + 1);
                File out = new File(spirv, name);
                if (name.isEmpty() || !out.getCanonicalPath().startsWith(root)) {
                    continue;
                }
                this.currentName = name;
                try (OutputStream os = new FileOutputStream(out)) {
                    int r;
                    while ((r = zip.read(buf)) > 0) {
                        os.write(buf, 0, r);
                    }
                }
                n++;
            }
        } catch (java.io.FileNotFoundException e) {
            throw new IOException(Lang.s("This APK has no shaders (assets/spirv.zip): rebuild it with the translated SPIR-V.",
                    "Este APK nao tem os shaders (assets/spirv.zip): gere-o de novo com o SPIR-V traduzido."));
        }
        try (OutputStream os = new FileOutputStream(stamp)) {
            os.write(version.getBytes("UTF-8"));
        }
        Log.i(TAG, "import: " + n + " shader files installed");
    }

    /** The id of the shader set in this APK (assets/spirv.id, written by the build script). */
    static String shadersId(AssetManager assets) {
        try (InputStream in = assets.open("spirv.id")) {
            byte[] b = new byte[128];
            int n = in.read(b);
            return n > 0 ? new String(b, 0, n, "UTF-8").trim() : "unknown";
        } catch (IOException e) {
            return "unknown";
        }
    }

    /** True when this APK's shaders are not (yet) in dir/spirv (or results.tsv went missing since). */
    static boolean shadersMissing(Context context, File dir) {
        File stamp = new File(new File(dir, "spirv"), ".apk-shaders");
        return !stamp.isFile() || !shadersId(context.getAssets()).equals(read(stamp))
                || !new File(new File(dir, "spirv"), "results.tsv").isFile();
    }

    /** assets/config.txt -> dir/config.txt when the player has none yet. */
    static void installConfig(AssetManager assets, File dir) throws IOException {
        File cfg = new File(dir, "config.txt");
        if (cfg.exists()) {
            return;
        }
        try (InputStream in = assets.open("config.txt"); OutputStream os = new FileOutputStream(cfg)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) {
                os.write(buf, 0, r);
            }
        } catch (java.io.FileNotFoundException ignored) {
        }
    }

    private static String read(File f) {
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[256];
            int n = in.read(b);
            return n > 0 ? new String(b, 0, n, "UTF-8").trim() : "";
        } catch (IOException e) {
            return "";
        }
    }
}
