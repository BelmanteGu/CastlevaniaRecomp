package io.github.belmantegu.castlevaniarecomp;

import android.content.ContentResolver;
import android.net.Uri;
import io.github.belmantegu.castlevaniarecomp.ZipImporter;
import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/* loaded from: classes.dex */
final class ImportJob {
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
    final AtomicBoolean cancel = new AtomicBoolean();
    volatile String currentName = "";
    private final long startedAt = System.nanoTime();

    ImportJob() {
    }

    static ImportJob current() {
        return current;
    }

    static synchronized ImportJob start(final ContentResolver contentResolver, final Uri uri, final File file) {
        synchronized (ImportJob.class) {
            if (current != null && !current.finished) {
                return current;
            }
            final ImportJob importJob = new ImportJob();
            current = importJob;
            new Thread("castlevania-import") { // from class: io.github.belmantegu.castlevaniarecomp.ImportJob.1
                @Override // java.lang.Thread, java.lang.Runnable
                public void run() {
                    importJob.work(contentResolver, uri, file);
                }
            }.start();
            return importJob;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Code restructure failed: missing block: B:11:0x0039, code lost:
    
        if (r5 != null) goto L49;
     */
    /* JADX WARN: Code restructure failed: missing block: B:16:0x00a3, code lost:
    
        r5.close();
     */
    /* JADX WARN: Code restructure failed: missing block: B:30:0x0095, code lost:
    
        if (0 == 0) goto L40;
     */
    /* JADX WARN: Code restructure failed: missing block: B:34:0x00a1, code lost:
    
        if (0 == 0) goto L40;
     */
    /* JADX WARN: Code restructure failed: missing block: B:38:0x007d, code lost:
    
        if (0 == 0) goto L40;
     */
    /* JADX WARN: Code restructure failed: missing block: B:42:0x0064, code lost:
    
        if (0 == 0) goto L40;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public void work(android.content.ContentResolver r8, android.net.Uri r9, java.io.File r10) {
        /*
            r7 = this;
            java.lang.String r0 = "Erro inesperado: "
            java.lang.String r1 = "Sem permissao para ler o arquivo: "
            r2 = 4741671816366391296(0x41cdcd6500000000, double:1.0E9)
            r4 = 1
            r5 = 0
            io.github.belmantegu.castlevaniarecomp.ZipImporter.cleanParts(r10)     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            java.lang.String r6 = "r"
            android.os.ParcelFileDescriptor r5 = r8.openFileDescriptor(r9, r6)     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            if (r5 == 0) goto L44
            java.io.FileInputStream r8 = new java.io.FileInputStream     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            java.io.FileDescriptor r9 = r5.getFileDescriptor()     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            r8.<init>(r9)     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            java.nio.channels.FileChannel r8 = r8.getChannel()     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            r8.size()     // Catch: java.io.IOException -> L3c java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            r8.position()     // Catch: java.io.IOException -> L3c java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            io.github.belmantegu.castlevaniarecomp.ImportJob$2 r9 = new io.github.belmantegu.castlevaniarecomp.ImportJob$2     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            r9.<init>()     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            java.util.concurrent.atomic.AtomicBoolean r6 = r7.cancel     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            io.github.belmantegu.castlevaniarecomp.ZipImporter$Result r8 = io.github.belmantegu.castlevaniarecomp.ZipImporter.run(r8, r10, r9, r6)     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            r7.result = r8     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            io.github.belmantegu.castlevaniarecomp.ZipImporter.cleanParts(r10)
            if (r5 == 0) goto La6
            goto La3
        L3c:
            java.io.IOException r8 = new java.io.IOException     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            java.lang.String r9 = "Este arquivo nao permite leitura direta; copie o ZIP para o armazenamento do aparelho (Downloads) e escolha-o la"
            r8.<init>(r9)     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            throw r8     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
        L44:
            java.io.IOException r8 = new java.io.IOException     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            java.lang.String r9 = "Nao foi possivel abrir o arquivo escolhido"
            r8.<init>(r9)     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
            throw r8     // Catch: java.lang.Throwable -> L4c java.lang.RuntimeException -> L4e java.lang.SecurityException -> L67 java.io.IOException -> L80 io.github.belmantegu.castlevaniarecomp.ZipImporter.CancelledException -> L98
        L4c:
            r8 = move-exception
            goto Lb4
        L4e:
            r8 = move-exception
            java.lang.String r8 = java.lang.String.valueOf(r8)     // Catch: java.lang.Throwable -> L4c
            java.lang.StringBuilder r9 = new java.lang.StringBuilder     // Catch: java.lang.Throwable -> L4c
            r9.<init>(r0)     // Catch: java.lang.Throwable -> L4c
            r9.append(r8)     // Catch: java.lang.Throwable -> L4c
            java.lang.String r8 = r9.toString()     // Catch: java.lang.Throwable -> L4c
            r7.error = r8     // Catch: java.lang.Throwable -> L4c
            io.github.belmantegu.castlevaniarecomp.ZipImporter.cleanParts(r10)
            if (r5 == 0) goto La6
            goto La3
        L67:
            r8 = move-exception
            java.lang.String r8 = r8.getMessage()     // Catch: java.lang.Throwable -> L4c
            java.lang.StringBuilder r9 = new java.lang.StringBuilder     // Catch: java.lang.Throwable -> L4c
            r9.<init>(r1)     // Catch: java.lang.Throwable -> L4c
            r9.append(r8)     // Catch: java.lang.Throwable -> L4c
            java.lang.String r8 = r9.toString()     // Catch: java.lang.Throwable -> L4c
            r7.error = r8     // Catch: java.lang.Throwable -> L4c
            io.github.belmantegu.castlevaniarecomp.ZipImporter.cleanParts(r10)
            if (r5 == 0) goto La6
            goto La3
        L80:
            r8 = move-exception
            java.lang.String r9 = r8.getMessage()     // Catch: java.lang.Throwable -> L4c
            if (r9 == 0) goto L8c
            java.lang.String r8 = r8.getMessage()     // Catch: java.lang.Throwable -> L4c
            goto L90
        L8c:
            java.lang.String r8 = r8.toString()     // Catch: java.lang.Throwable -> L4c
        L90:
            r7.error = r8     // Catch: java.lang.Throwable -> L4c
            io.github.belmantegu.castlevaniarecomp.ZipImporter.cleanParts(r10)
            if (r5 == 0) goto La6
            goto La3
        L98:
            r7.cancelled = r4     // Catch: java.lang.Throwable -> L4c
            java.lang.String r8 = "Importacao cancelada"
            r7.error = r8     // Catch: java.lang.Throwable -> L4c
            io.github.belmantegu.castlevaniarecomp.ZipImporter.cleanParts(r10)
            if (r5 == 0) goto La6
        La3:
            r5.close()     // Catch: java.io.IOException -> La6
        La6:
            long r8 = java.lang.System.nanoTime()
            long r0 = r7.startedAt
            long r8 = r8 - r0
            double r8 = (double) r8
            double r8 = r8 / r2
            r7.seconds = r8
            r7.finished = r4
            return
        Lb4:
            io.github.belmantegu.castlevaniarecomp.ZipImporter.cleanParts(r10)
            if (r5 == 0) goto Lbc
            r5.close()     // Catch: java.io.IOException -> Lbc
        Lbc:
            long r9 = java.lang.System.nanoTime()
            long r0 = r7.startedAt
            long r9 = r9 - r0
            double r9 = (double) r9
            double r9 = r9 / r2
            r7.seconds = r9
            r7.finished = r4
            throw r8
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.castlevaniarecomp.ImportJob.work(android.content.ContentResolver, android.net.Uri, java.io.File):void");
    }
}
