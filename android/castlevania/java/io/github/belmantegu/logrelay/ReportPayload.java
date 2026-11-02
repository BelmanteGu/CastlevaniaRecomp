package io.github.belmantegu.logrelay;

import io.github.belmantegu.dsold.core.ImageVerifier;
import java.util.Map;

/* loaded from: classes.dex */
public final class ReportPayload {
    public static final int MAX_LOG_CHARS = 262144;

    private ReportPayload() {
    }

    public static String toJson(String str, String str2, long j, String str3, Map<String, String> map, String str4) {
        StringBuilder sb = new StringBuilder(str4.length() + ImageVerifier.MAX_DIMENSION);
        sb.append("{\"v\":1,\"game\":");
        str(sb, str);
        sb.append(",\"app\":");
        str(sb, str2);
        sb.append(",\"created\":");
        sb.append(j);
        sb.append(",\"rating\":");
        str(sb, str3);
        sb.append(",\"meta\":{");
        boolean z = true;
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (!z) {
                sb.append(',');
            }
            str(sb, Redactor.redact(entry.getKey()));
            sb.append(':');
            str(sb, redactValue(entry.getKey(), entry.getValue()));
            z = false;
        }
        sb.append("},\"log\":");
        if (str4.length() > 262144) {
            str4 = str4.substring(str4.length() - 262144);
        }
        str(sb, str4);
        sb.append('}');
        return sb.toString();
    }

    static String redactValue(String str, String str2) {
        String str3 = Redactor.redact(str) + ": ";
        String redact = Redactor.redact(str + ": " + str2);
        return redact.startsWith(str3) ? redact.substring(str3.length()) : redact;
    }

    static void str(StringBuilder sb, String str) {
        sb.append('\"');
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt == '\t') {
                sb.append("\\t");
            } else if (charAt == '\n') {
                sb.append("\\n");
            } else if (charAt == '\r') {
                sb.append("\\r");
            } else if (charAt == '\"') {
                sb.append("\\\"");
            } else if (charAt == '\\') {
                sb.append("\\\\");
            } else if (charAt < ' ' || charAt == 127 || charAt == 8232 || charAt == 8233) {
                sb.append(String.format("\\u%04x", Integer.valueOf(charAt)));
            } else {
                sb.append(charAt);
            }
        }
        sb.append('\"');
    }
}
