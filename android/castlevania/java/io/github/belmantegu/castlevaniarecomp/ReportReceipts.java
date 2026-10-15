package io.github.belmantegu.castlevaniarecomp;

import io.github.belmantegu.castlevaniarecomp.ReportReceipts;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

/* loaded from: classes.dex */
final class ReportReceipts {
    static final int MAX = 50;
    private final List<Entry> entries = new ArrayList();
    private final File file;

    static final class Entry {
        final long expiresAtS;
        final String receipt;
        final long sentAtS;
        final String token;

        Entry(String str, String str2, long j, long j2) {
            this.receipt = str;
            this.token = str2;
            this.sentAtS = j;
            this.expiresAtS = j2;
        }
    }

    ReportReceipts(File file) {
        this.file = file;
        load();
    }

    static boolean validReceipt(String str) {
        return str != null && str.matches("\\d{8}-[a-z0-9]{2,16}-[0-9a-f]{32}");
    }

    static boolean validToken(String str) {
        return str != null && str.matches("[0-9a-f]{64}");
    }

    private void load() {
        this.entries.clear();
        if (this.file.isFile()) {
            try {
                Iterator<String> it = Files.readAllLines(this.file.toPath(), StandardCharsets.UTF_8).iterator();
                while (it.hasNext()) {
                    String[] split = it.next().split(";");
                    if (split.length == 4 && validReceipt(split[0]) && validToken(split[1])) {
                        try {
                            this.entries.add(new Entry(split[0], split[1], Long.parseLong(split[2]), Long.parseLong(split[3])));
                        } catch (NumberFormatException unused) {
                        }
                    }
                }
            } catch (IOException unused2) {
            }
        }
    }

    synchronized List<Entry> all() {
        return new ArrayList(this.entries);
    }

    synchronized int count() {
        return this.entries.size();
    }

    synchronized void add(final String str, String str2, long j, long j2) throws IOException {
        if (!validReceipt(str) || !validToken(str2)) {
            throw new IOException("invalid receipt from the server");
        }
        this.entries.removeIf(new Predicate() { // from class: io.github.belmantegu.castlevaniarecomp.ReportReceipts$$ExternalSyntheticLambda2
            @Override // java.util.function.Predicate
            public final boolean test(Object obj) {
                boolean equals;
                equals = ((ReportReceipts.Entry) obj).receipt.equals(str);
                return equals;
            }
        });
        this.entries.add(new Entry(str, str2, j, j2));
        while (this.entries.size() > MAX) {
            this.entries.remove(0);
        }
        save();
    }

    synchronized void remove(final String str) throws IOException {
        if (this.entries.removeIf(new Predicate() { // from class: io.github.belmantegu.castlevaniarecomp.ReportReceipts$$ExternalSyntheticLambda0
            @Override // java.util.function.Predicate
            public final boolean test(Object obj) {
                boolean equals;
                equals = ((ReportReceipts.Entry) obj).receipt.equals(str);
                return equals;
            }
        })) {
            save();
        }
    }

    synchronized int dropExpired(final long j) throws IOException {
        int size;
        size = this.entries.size();
        this.entries.removeIf(new Predicate() { // from class: io.github.belmantegu.castlevaniarecomp.ReportReceipts$$ExternalSyntheticLambda1
            @Override // java.util.function.Predicate
            public final boolean test(Object obj) {
                return ReportReceipts.lambda$dropExpired$2(j, (ReportReceipts.Entry) obj);
            }
        });
        if (this.entries.size() != size) {
            save();
        }
        return size - this.entries.size();
    }

    static /* synthetic */ boolean lambda$dropExpired$2(long j, Entry entry) {
        return entry.expiresAtS > 0 && entry.expiresAtS < j - 86400;
    }

    private void save() throws IOException {
        StringBuilder sb = new StringBuilder();
        for (Entry entry : this.entries) {
            sb.append(entry.receipt);
            sb.append(';');
            sb.append(entry.token);
            sb.append(';');
            sb.append(entry.sentAtS);
            sb.append(';');
            sb.append(entry.expiresAtS);
            sb.append('\n');
        }
        File file = new File(this.file.getPath() + ".tmp");
        Files.write(file.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8), new OpenOption[0]);
        Files.move(file.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
}
