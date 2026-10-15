package io.github.belmantegu.castlevaniarecomp;

import java.util.Locale;

/* loaded from: classes.dex */
final class DriverChecks {
    static final int EM_AARCH64 = 183;
    static final int MAX_ENTRIES = 64;
    static final long MAX_LIBRARY_BYTES = 157286400;
    static final int MAX_META_BYTES = 65536;

    static final class Meta {
        int minApi;
        int schemaVersion;
        String name = "";
        String libraryName = "";
        String packageVersion = "";
        String driverVersion = "";
        String description = "";

        Meta() {
        }

        String version() {
            return !this.driverVersion.isEmpty() ? this.driverVersion : this.packageVersion;
        }
    }

    private DriverChecks() {
    }

    static Meta parseMeta(String str) {
        Meta meta = new Meta();
        if (str == null) {
            return meta;
        }
        meta.name = stringField(str, "name");
        meta.libraryName = stringField(str, "libraryName");
        meta.packageVersion = stringField(str, "packageVersion");
        meta.driverVersion = stringField(str, "driverVersion");
        meta.description = stringField(str, "description");
        meta.schemaVersion = intField(str, "schemaVersion");
        meta.minApi = intField(str, "minApi");
        return meta;
    }

    private static String valueStart(String str, String str2) {
        String str3 = "\"" + str2 + "\"";
        int indexOf = str.indexOf(str3);
        while (indexOf >= 0) {
            int length = str3.length() + indexOf;
            while (length < str.length() && Character.isWhitespace(str.charAt(length))) {
                length++;
            }
            if (length < str.length() && str.charAt(length) == ':') {
                do {
                    length++;
                    if (length >= str.length()) {
                        break;
                    }
                } while (Character.isWhitespace(str.charAt(length)));
                return str.substring(length);
            }
            indexOf = str.indexOf(str3, indexOf + 1);
        }
        return null;
    }

    static String stringField(String str, String str2) {
        int i;
        String valueStart = valueStart(str, str2);
        if (valueStart != null && !valueStart.isEmpty() && valueStart.charAt(0) == '\"') {
            StringBuilder sb = new StringBuilder();
            int i2 = 1;
            while (i2 < valueStart.length()) {
                char charAt = valueStart.charAt(i2);
                if (charAt == '\"') {
                    return sb.toString();
                }
                if (charAt == '\\' && (i = i2 + 1) < valueStart.length()) {
                    char charAt2 = valueStart.charAt(i);
                    if (charAt2 == 'n') {
                        charAt2 = '\n';
                    } else if (charAt2 == 't') {
                        charAt2 = '\t';
                    }
                    sb.append(charAt2);
                    i2 = i;
                } else {
                    sb.append(charAt);
                }
                i2++;
            }
        }
        return "";
    }

    static int intField(String str, String str2) {
        String valueStart = valueStart(str, str2);
        if (valueStart == null) {
            return 0;
        }
        int i = 0;
        while (i < valueStart.length() && Character.isDigit(valueStart.charAt(i))) {
            i++;
        }
        if (i == 0 || i > 9) {
            return 0;
        }
        return Integer.parseInt(valueStart.substring(0, i));
    }

    static String validate(Meta meta, int i) {
        if (meta.schemaVersion != 0 && meta.schemaVersion != 1) {
            return Lang.s("unsupported meta.json schemaVersion ", "schemaVersion do meta.json não suportado: ") + meta.schemaVersion;
        }
        if (meta.name.isEmpty()) {
            return Lang.s("meta.json has no name", "o meta.json não tem name");
        }
        if (meta.libraryName.isEmpty()) {
            return Lang.s("meta.json has no libraryName", "o meta.json não tem libraryName");
        }
        if (!safeLibraryName(meta.libraryName)) {
            return Lang.s("meta.json libraryName is not a plain file name", "o libraryName do meta.json não é um nome de arquivo simples");
        }
        if (meta.minApi > i) {
            return Lang.s("the driver needs Android API ", "o driver precisa do Android API ") + meta.minApi + Lang.s(" (this phone: ", " (este aparelho: ") + i + ")";
        }
        if (isLinuxBuild(meta)) {
            return Lang.s("this is a Linux (glibc) driver build, not for Android; use a Turnip built for Android", "este é um driver de Linux (glibc), não de Android; use um Turnip feito para Android");
        }
        return null;
    }

    static boolean isLinuxBuild(Meta meta) {
        return meta.name.contains("EMULATOR") || meta.libraryName.contains("EMULATOR") || meta.name.toLowerCase(Locale.ROOT).contains("glibc") || meta.description.toLowerCase(Locale.ROOT).contains("glibc");
    }

    static boolean safeLibraryName(String str) {
        return safeEntryName(str) && str.indexOf(47) < 0 && str.endsWith(".so");
    }

    static boolean safeEntryName(String str) {
        if (str == null || str.isEmpty() || str.length() > 255 || str.startsWith("/") || str.indexOf(92) >= 0 || str.indexOf(0) >= 0 || str.indexOf(58) >= 0) {
            return false;
        }
        String[] split = str.split("/", -1);
        for (int i = 0; i < split.length; i++) {
            if (split[i].equals("..") || split[i].equals(".") || (split[i].isEmpty() && i != split.length - 1)) {
                return false;
            }
        }
        return true;
    }

    static boolean isAarch64Elf(byte[] bArr, int i) {
        if (bArr == null || i < 20 || bArr.length < 20) {
            return false;
        }
        return (bArr[0] == Byte.MAX_VALUE && bArr[1] == 69 && bArr[2] == 76 && bArr[3] == 70) && (bArr[4] == 2) && (bArr[5] == 1) && (((bArr[19] & 255) << 8) | (bArr[18] & 255)) == EM_AARCH64;
    }

    static String checkLibrarySize(long j) {
        if (j <= 0) {
            return Lang.s("the driver library is empty", "a biblioteca do driver está vazia");
        }
        if (j > MAX_LIBRARY_BYTES) {
            return Lang.s("the driver library is too big (over 150 MB)", "a biblioteca do driver é grande demais (mais de 150 MB)");
        }
        return null;
    }

    static String sanitizeId(String str) {
        StringBuilder sb = new StringBuilder();
        for (char c : str.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((c < 'a' || c > 'z') && ((c < '0' || c > '9') && c != '_' && c != '-' && c != '.')) {
                c = '-';
            }
            sb.append(c);
            if (sb.length() >= 48) {
                break;
            }
        }
        String replaceAll = sb.toString().replaceAll("^[.-]+", "");
        return replaceAll.isEmpty() ? "driver" : replaceAll;
    }

    static boolean isQualcomm(String str, String str2) {
        String str3 = "";
        String lowerCase = str == null ? "" : str.toLowerCase(Locale.ROOT);
        if (str2 != null) {
            str3 = str2.toLowerCase(Locale.ROOT);
        }
        return lowerCase.contains("qualcomm") || lowerCase.equals("qti") || str3.contains("qcom");
    }
}
