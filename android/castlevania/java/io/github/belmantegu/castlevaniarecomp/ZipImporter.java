package io.github.belmantegu.castlevaniarecomp;

import io.github.belmantegu.castlevaniarecomp.ZipStore;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;

/* loaded from: classes.dex */
public final class ZipImporter {
    private static final int BLOCK = 4194304;
    public static final String INDEX = "castlevania-data.index.json";
    private static final long MARGIN = 67108864;
    private static final String[] ROOTS = {"analysis", "extract", "spirv", "user"};

    public interface Listener {
        void onProgress(long j, long j2, int i, int i2, String str);
    }

    public static final class Result {
        public long bytes;
        public long bytesCopied;
        public int copied;
        public int files;
        public int skipped;
    }

    public static final class CancelledException extends IOException {
        public CancelledException() {
            super("Importacao cancelada");
        }
    }

    private static final class Item {
        ZipStore.Entry e;
        String rel;

        private Item() {
        }
    }

    private ZipImporter() {
    }

    static String safeRel(String str, String str2) throws IOException {
        String replace = str.replace('\\', '/');
        if (str2.length() > 0) {
            if (!replace.startsWith(str2)) {
                throw new IOException("Entrada fora da pasta do jogo: " + str);
            }
            replace = replace.substring(str2.length());
        }
        if (replace.isEmpty()) {
            return null;
        }
        if (!replace.startsWith("/") && replace.indexOf(58) < 0) {
            if (replace.indexOf(0) < 0) {
                for (String str3 : replace.split("/", -1)) {
                    if (str3.equals("..") || str3.equals(".") || (str3.isEmpty() && !replace.endsWith("/"))) {
                        throw new IOException("Caminho invalido no ZIP: " + str);
                    }
                }
                return replace;
            }
        }
        throw new IOException("Caminho invalido no ZIP: " + str);
    }

    static String commonTop(List<ZipStore.Entry> list) {
        Iterator<ZipStore.Entry> it = list.iterator();
        String str = null;
        while (true) {
            if (!it.hasNext()) {
                if (str == null) {
                    return "";
                }
                String substring = str.substring(0, str.length() - 1);
                for (String str2 : ROOTS) {
                    if (str2.equals(substring)) {
                        return "";
                    }
                }
                return str;
            }
            String replace = it.next().name.replace('\\', '/');
            int indexOf = replace.indexOf(47);
            if (indexOf <= 0) {
                return "";
            }
            String substring2 = replace.substring(0, indexOf + 1);
            if (str == null) {
                str = substring2;
            } else if (!str.equals(substring2)) {
                return "";
            }
        }
    }

    public static Map<String, long[]> parseIndex(byte[] bArr) throws IOException {
        int i;
        int i2;
        int i3;
        HashMap hashMap = new HashMap();
        String str = new String(bArr, StandardCharsets.UTF_8);
        int indexOf = str.indexOf("\"files\"");
        if (indexOf < 0) {
            throw new IOException("Indice invalido (sem \"files\")");
        }
        char c = '{';
        int indexOf2 = str.indexOf(123, indexOf);
        int i4 = 0;
        String str2 = null;
        String str3 = null;
        long j = -1;
        long j2 = -1;
        while (indexOf2 < str.length()) {
            char charAt = str.charAt(indexOf2);
            if (charAt == '\"') {
                StringBuilder sb = new StringBuilder();
                indexOf2++;
                for (char c2 = '\"'; indexOf2 < str.length() && str.charAt(indexOf2) != c2; c2 = '\"') {
                    char charAt2 = str.charAt(indexOf2);
                    if (charAt2 == '\\' && (i2 = indexOf2 + 1) < str.length()) {
                        char charAt3 = str.charAt(i2);
                        if (charAt3 != 'u' || (i3 = indexOf2 + 5) >= str.length()) {
                            if (charAt3 == 'n') {
                                charAt3 = '\n';
                            } else if (charAt3 == 't') {
                                charAt3 = '\t';
                            }
                            sb.append(charAt3);
                            indexOf2 = i2;
                        } else {
                            sb.append((char) Integer.parseInt(str.substring(indexOf2 + 2, indexOf2 + 6), 16));
                            indexOf2 = i3;
                        }
                    } else {
                        sb.append(charAt2);
                    }
                    indexOf2++;
                }
                String sb2 = sb.toString();
                int i5 = indexOf2 + 1;
                while (i5 < str.length() && Character.isWhitespace(str.charAt(i5))) {
                    i5++;
                }
                if (i5 < str.length() && str.charAt(i5) == ':') {
                    if (i4 == 1) {
                        str3 = sb2;
                        j = -1;
                        j2 = -1;
                    }
                    str2 = sb2;
                } else if (i4 == 2 && "crc32".equals(str2)) {
                    j2 = Long.parseLong(sb2, 16);
                }
                c = '{';
            } else if (charAt == c) {
                i4++;
            } else {
                if (charAt == '}') {
                    if (i4 == 2 && str3 != null) {
                        if (j < 0 || j2 < 0) {
                            throw new IOException("Indice invalido na entrada " + str3);
                        }
                        hashMap.put(str3, new long[]{j, j2});
                        str3 = null;
                    }
                    i4--;
                    if (i4 == 0) {
                        break;
                    }
                } else if (i4 == 2 && "size".equals(str2) && charAt >= '0' && charAt <= '9') {
                    int i6 = indexOf2;
                    while (i6 < str.length() && Character.isDigit(str.charAt(i6))) {
                        i6++;
                    }
                    j = Long.parseLong(str.substring(indexOf2, i6));
                    indexOf2 = i6 - 1;
                    i = 1;
                    str2 = null;
                    indexOf2 += i;
                }
                i = 1;
                indexOf2 += i;
            }
            i = 1;
            indexOf2 += i;
        }
        return hashMap;
    }

    private static long crcOfFile(File file, byte[] bArr, AtomicBoolean atomicBoolean) throws IOException {
        CRC32 crc32 = new CRC32();
        FileInputStream fileInputStream = new FileInputStream(file);
        while (true) {
            try {
                int read = fileInputStream.read(bArr);
                if (read > 0) {
                    if (atomicBoolean != null && atomicBoolean.get()) {
                        throw new CancelledException();
                    }
                    crc32.update(bArr, 0, read);
                } else {
                    fileInputStream.close();
                    return crc32.getValue();
                }
            } catch (Throwable th) {
                try {
                    fileInputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:208:0x056c  */
    /* JADX WARN: Removed duplicated region for block: B:86:0x0212  */
    /* JADX WARN: Removed duplicated region for block: B:89:0x0220  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public static io.github.belmantegu.castlevaniarecomp.ZipImporter.Result run(java.nio.channels.FileChannel r35, java.io.File r36, io.github.belmantegu.castlevaniarecomp.ZipImporter.Listener r37, java.util.concurrent.atomic.AtomicBoolean r38) throws java.io.IOException {
        /*
            Method dump skipped, instructions count: 1526
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.castlevaniarecomp.ZipImporter.run(java.nio.channels.FileChannel, java.io.File, io.github.belmantegu.castlevaniarecomp.ZipImporter$Listener, java.util.concurrent.atomic.AtomicBoolean):io.github.belmantegu.castlevaniarecomp.ZipImporter$Result");
    }

    public static int cleanParts(File file) {
        File[] listFiles = file.listFiles();
        if (listFiles == null) {
            return 0;
        }
        int i = 0;
        for (File file2 : listFiles) {
            if (file2.isDirectory()) {
                i += cleanParts(file2);
            } else if (file2.getName().endsWith(".part") && file2.delete()) {
                i++;
            }
        }
        return i;
    }
}
