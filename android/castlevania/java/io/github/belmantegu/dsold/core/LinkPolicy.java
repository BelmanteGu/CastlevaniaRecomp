package io.github.belmantegu.dsold.core;

import java.net.URI;
import java.net.URISyntaxException;

/* loaded from: classes.dex */
public final class LinkPolicy {
    public static final String[] ALLOWED_HOSTS = {"youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be"};
    public static final int MAX_URL_LENGTH = 200;

    private LinkPolicy() {
    }

    public static boolean hostAllowed(String str) {
        if (str == null) {
            return false;
        }
        for (String str2 : ALLOWED_HOSTS) {
            if (str2.equals(str)) {
                return true;
            }
        }
        return false;
    }

    /* JADX WARN: Code restructure failed: missing block: B:51:0x00a6, code lost:
    
        if (r0.equals(r1 + ":443") != false) goto L46;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public static String check(String str) throws LinksException {
        if (str == null || str.isEmpty() || str.length() > 200) {
            throw bad("length");
        }
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt < '!' || charAt > '~' || charAt == '\\') {
                throw bad("character");
            }
        }
        if (!str.startsWith("https://")) {
            throw bad("scheme");
        }
        try {
            URI uri = new URI(str);
            String host = uri.getHost();
            if (!"https".equals(uri.getScheme()) || host == null || !hostAllowed(host)) {
                throw bad("host");
            }
            if (uri.getRawUserInfo() != null || (str.indexOf(64) >= 0 && str.indexOf(64) < authorityEnd(str))) {
                throw bad("userinfo");
            }
            if (uri.getPort() != -1 && uri.getPort() != 443) {
                throw bad("port");
            }
            String rawAuthority = uri.getRawAuthority();
            if (rawAuthority != null && (rawAuthority.equals(host) || rawAuthority.equals(host + ":443"))) {
                return str;
            }
            throw bad("authority");
        } catch (URISyntaxException unused) {
            throw bad("syntax");
        }
    }

    public static String hostOf(String str) {
        try {
            String host = new URI(str).getHost();
            return host == null ? "" : host;
        } catch (URISyntaxException unused) {
            return "";
        }
    }

    private static int authorityEnd(String str) {
        for (int indexOf = str.indexOf("//") + 2; indexOf < str.length(); indexOf++) {
            char charAt = str.charAt(indexOf);
            if (charAt == '/' || charAt == '?' || charAt == '#') {
                return indexOf;
            }
        }
        return str.length();
    }

    private static LinksException bad(String str) {
        return new LinksException(LinksException.BAD_URL, str);
    }
}
