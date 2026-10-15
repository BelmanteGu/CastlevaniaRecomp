package io.github.belmantegu.castlevaniarecomp;

import io.github.belmantegu.logrelay.LogEnvelope;
import io.github.belmantegu.logrelay.Redactor;
import io.github.belmantegu.logrelay.ReportPayload;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/* loaded from: classes.dex */
final class Feedback {
    static final int ATTEMPTS = 4;
    static final long BACKOFF_MS = 2000;
    static final int DEFAULT_MAX_ENVELOPE = 98304;
    static final String GAME = "castlevania";
    static final int MAX_WAIT_S = 30;
    static final int SLACK = 256;
    static final int TIMEOUT_MS = 15000;
    static final String[] RATINGS = {"ok", "black", "crash"};
    private static volatile String url = "";
    private static volatile byte[] publicKey = null;

    private Feedback() {
    }

    static void configure(String str, String str2) {
        String str3 = "";
        String trim = str == null ? "" : str.trim();
        while (trim.endsWith("/")) {
            trim = trim.substring(0, trim.length() - 1);
        }
        if (trim.startsWith("https://") && trim.length() > 12 && trim.indexOf(32) < 0) {
            str3 = trim;
        }
        url = str3;
        publicKey = parseKey(str2);
    }

    static byte[] parseKey(String str) {
        String trim = str == null ? "" : str.trim();
        if (trim.length() == 130 && trim.startsWith("04") && trim.matches("[0-9a-fA-F]+")) {
            return LogEnvelope.unhex(trim.toLowerCase(Locale.ROOT));
        }
        return null;
    }

    static String url() {
        return url;
    }

    static byte[] publicKey() {
        return publicKey;
    }

    static boolean available() {
        return (url.isEmpty() || publicKey == null) ? false : true;
    }

    static String host() {
        try {
            String host = new URI(url).getHost();
            return host == null ? url : host;
        } catch (URISyntaxException unused) {
            return url;
        }
    }

    static String keyId() {
        return publicKey == null ? "" : LogEnvelope.hex(LogEnvelope.keyId(publicKey));
    }

    static boolean validRating(String str) {
        for (String str2 : RATINGS) {
            if (str2.equals(str)) {
                return true;
            }
        }
        return false;
    }

    static final class Prepared {
        final boolean cut;
        final int envelopeBytes;
        final int gzBytes;
        final String json;
        final int jsonBytes;
        final String log;

        Prepared(String str, String str2, int i, boolean z) {
            this.log = str;
            this.json = str2;
            this.jsonBytes = str2.getBytes(StandardCharsets.UTF_8).length;
            this.gzBytes = i;
            this.envelopeBytes = i + 107;
            this.cut = z;
        }
    }

    static String redact(String str) {
        return Redactor.redact(str);
    }

    static Prepared prepare(String str, long j, String str2, Map<String, String> map, String str3, int i) throws IOException {
        String redact = redact(str3);
        boolean z = redact.length() > 262144;
        if (z) {
            redact = redact.substring(redact.length() - 262144);
        }
        int max = Math.max(2048, i) - 256;
        while (true) {
            String json = ReportPayload.toJson(GAME, str, j, str2, map, redact);
            byte[] gzip = LogEnvelope.gzip(json);
            if (gzip.length + 107 <= max) {
                return new Prepared(redact, json, gzip.length, z);
            }
            if (redact.isEmpty()) {
                throw new IOException("report does not fit " + i + " bytes even without a log");
            }
            int max2 = Math.max(1024, redact.length() / 8);
            int indexOf = redact.indexOf(10, Math.min(max2, redact.length() - 1));
            redact = (indexOf < 0 || indexOf >= redact.length() - 1) ? redact.substring(Math.min(max2, redact.length())) : redact.substring(indexOf + 1);
            z = true;
        }
    }

    static long backoffMs(int i) {
        return BACKOFF_MS << Math.max(0, Math.min(i - 1, 4));
    }
}
