package io.github.belmantegu.ds.core;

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
    public static java.lang.String check(java.lang.String r4) throws io.github.belmantegu.ds.core.LinksException {
        /*
            if (r4 == 0) goto Lcc
            boolean r0 = r4.isEmpty()
            if (r0 != 0) goto Lcc
            int r0 = r4.length()
            r1 = 200(0xc8, float:2.8E-43)
            if (r0 > r1) goto Lcc
            r0 = 0
        L11:
            int r1 = r4.length()
            if (r0 >= r1) goto L31
            char r1 = r4.charAt(r0)
            r2 = 33
            if (r1 < r2) goto L2a
            r2 = 126(0x7e, float:1.77E-43)
            if (r1 > r2) goto L2a
            r2 = 92
            if (r1 == r2) goto L2a
            int r0 = r0 + 1
            goto L11
        L2a:
            java.lang.String r4 = "character"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        L31:
            java.lang.String r0 = "https://"
            boolean r0 = r4.startsWith(r0)
            if (r0 == 0) goto Lc5
            java.net.URI r0 = new java.net.URI     // Catch: java.net.URISyntaxException -> Lbe
            r0.<init>(r4)     // Catch: java.net.URISyntaxException -> Lbe
            java.lang.String r1 = r0.getHost()
            java.lang.String r2 = "https"
            java.lang.String r3 = r0.getScheme()
            boolean r2 = r2.equals(r3)
            if (r2 == 0) goto Lb7
            if (r1 == 0) goto Lb7
            boolean r2 = hostAllowed(r1)
            if (r2 == 0) goto Lb7
            java.lang.String r2 = r0.getRawUserInfo()
            if (r2 != 0) goto Lb0
            r2 = 64
            int r3 = r4.indexOf(r2)
            if (r3 < 0) goto L6e
            int r2 = r4.indexOf(r2)
            int r3 = authorityEnd(r4)
            if (r2 < r3) goto Lb0
        L6e:
            int r2 = r0.getPort()
            r3 = -1
            if (r2 == r3) goto L85
            int r2 = r0.getPort()
            r3 = 443(0x1bb, float:6.21E-43)
            if (r2 != r3) goto L7e
            goto L85
        L7e:
            java.lang.String r4 = "port"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        L85:
            java.lang.String r0 = r0.getRawAuthority()
            if (r0 == 0) goto La9
            boolean r2 = r0.equals(r1)
            if (r2 != 0) goto La8
            java.lang.StringBuilder r2 = new java.lang.StringBuilder
            r2.<init>()
            r2.append(r1)
            java.lang.String r1 = ":443"
            r2.append(r1)
            java.lang.String r1 = r2.toString()
            boolean r0 = r0.equals(r1)
            if (r0 == 0) goto La9
        La8:
            return r4
        La9:
            java.lang.String r4 = "authority"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        Lb0:
            java.lang.String r4 = "userinfo"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        Lb7:
            java.lang.String r4 = "host"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        Lbe:
            java.lang.String r4 = "syntax"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        Lc5:
            java.lang.String r4 = "scheme"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        Lcc:
            java.lang.String r4 = "length"
            io.github.belmantegu.ds.core.LinksException r4 = bad(r4)
            throw r4
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.ds.core.LinkPolicy.check(java.lang.String):java.lang.String");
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
