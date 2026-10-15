package io.github.belmantegu.castlevaniarecomp;

/* loaded from: classes.dex */
final class ReportText {
    static final int EXIT_INFO = 2048;
    static final int LOG_HEAD = 6144;
    static final int LOG_TAIL = 49152;
    static final int PREV_TAIL = 16384;

    private ReportText() {
    }

    static String section(String str, String str2) {
        if (str2 == null || str2.trim().isEmpty()) {
            return "";
        }
        return "== " + str + " ==\n" + str2.trim() + "\n\n";
    }

    static String header(String str, String str2, String str3, String str4, String str5, String str6, String str7) {
        StringBuilder sb = new StringBuilder("app=");
        sb.append(str);
        sb.append("\nmodel=");
        sb.append(str2);
        sb.append("\nandroid=");
        sb.append(str3);
        sb.append("\ngpu=");
        sb.append(str4);
        sb.append("\ndriver=");
        sb.append(str5);
        sb.append(" (");
        sb.append(str6);
        sb.append(")\n");
        if (str7 != null && !str7.isEmpty()) {
            sb.append("settings=");
            sb.append(str7);
            sb.append('\n');
        }
        return sb.toString();
    }

    static String tail(String str, int i) {
        if (str == null) {
            return "";
        }
        if (str.length() <= i) {
            return str;
        }
        String substring = str.substring(str.length() - i);
        int indexOf = substring.indexOf(10);
        return (indexOf < 0 || indexOf >= substring.length() + (-1)) ? substring : substring.substring(indexOf + 1);
    }

    static String head(String str, int i) {
        if (str == null) {
            return "";
        }
        if (str.length() <= i) {
            return str;
        }
        String substring = str.substring(0, i);
        int lastIndexOf = substring.lastIndexOf(10);
        return lastIndexOf > 0 ? substring.substring(0, lastIndexOf) : substring;
    }

    static String assemble(String str, String str2, String str3, String str4, String str5) {
        return section("header", str) + section("exit reasons", tail(str2, EXIT_INFO)) + section("nx.log (start)", head(str3, LOG_HEAD)) + section("nx.log.prev (last lines)", tail(str4, 16384)) + section("nx.log (last lines)", tail(str5, LOG_TAIL));
    }
}
