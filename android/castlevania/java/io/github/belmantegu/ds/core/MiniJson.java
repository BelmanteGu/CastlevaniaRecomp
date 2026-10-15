package io.github.belmantegu.ds.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/* loaded from: classes.dex */
public final class MiniJson {
    public static final int MAX_DEPTH = 6;
    public static final int MAX_STRING = 300;
    private int i;
    private final int maxString;
    private final String s;

    private MiniJson(String str, int i) {
        this.s = str;
        this.maxString = i;
    }

    public static Object parse(String str) throws LinksException {
        return parse(str, MAX_STRING);
    }

    public static Object parse(String str, int i) throws LinksException {
        MiniJson miniJson = new MiniJson(str, i);
        miniJson.ws();
        Object value = miniJson.value(0);
        miniJson.ws();
        if (miniJson.i == str.length()) {
            return value;
        }
        throw bad("trailing text");
    }

    private static LinksException bad(String str) {
        return new LinksException(LinksException.BAD_JSON, str);
    }

    private void ws() {
        while (this.i < this.s.length()) {
            char charAt = this.s.charAt(this.i);
            if (charAt != ' ' && charAt != '\t' && charAt != '\n' && charAt != '\r') {
                return;
            } else {
                this.i++;
            }
        }
    }

    private Object value(int i) throws LinksException {
        if (i > 6) {
            throw bad("too deep");
        }
        if (this.i >= this.s.length()) {
            throw bad("unexpected end");
        }
        char charAt = this.s.charAt(this.i);
        if (charAt == '{') {
            return object(i);
        }
        if (charAt == '[') {
            return array(i);
        }
        if (charAt == '\"') {
            return string();
        }
        if (charAt == '-' || (charAt >= '0' && charAt <= '9')) {
            return number();
        }
        if (this.s.startsWith("true", this.i)) {
            this.i += 4;
            return Boolean.TRUE;
        }
        if (this.s.startsWith("false", this.i)) {
            this.i += 5;
            return Boolean.FALSE;
        }
        if (this.s.startsWith("null", this.i)) {
            this.i += 4;
            return null;
        }
        throw bad("unexpected character");
    }

    private Map<String, Object> object(int i) throws LinksException {
        char charAt;
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        this.i++;
        ws();
        if (this.i < this.s.length() && this.s.charAt(this.i) == '}') {
            this.i++;
            return linkedHashMap;
        }
        do {
            ws();
            if (this.i >= this.s.length() || this.s.charAt(this.i) != '\"') {
                throw bad("key expected");
            }
            String string = string();
            ws();
            if (this.i >= this.s.length() || this.s.charAt(this.i) != ':') {
                throw bad("colon expected");
            }
            this.i++;
            ws();
            if (linkedHashMap.containsKey(string)) {
                throw bad("duplicate key");
            }
            linkedHashMap.put(string, value(i + 1));
            ws();
            if (this.i >= this.s.length()) {
                throw bad("unexpected end");
            }
            String str = this.s;
            int i2 = this.i;
            this.i = i2 + 1;
            charAt = str.charAt(i2);
            if (charAt == '}') {
                return linkedHashMap;
            }
        } while (charAt == ',');
        throw bad("comma expected");
    }

    private List<Object> array(int i) throws LinksException {
        char charAt;
        ArrayList arrayList = new ArrayList();
        this.i++;
        ws();
        if (this.i < this.s.length() && this.s.charAt(this.i) == ']') {
            this.i++;
            return arrayList;
        }
        do {
            ws();
            arrayList.add(value(i + 1));
            if (arrayList.size() > 64) {
                throw bad("array too long");
            }
            ws();
            if (this.i >= this.s.length()) {
                throw bad("unexpected end");
            }
            String str = this.s;
            int i2 = this.i;
            this.i = i2 + 1;
            charAt = str.charAt(i2);
            if (charAt == ']') {
                return arrayList;
            }
        } while (charAt == ',');
        throw bad("comma expected");
    }

    private String string() throws LinksException {
        StringBuilder sb = new StringBuilder();
        this.i++;
        while (this.i < this.s.length()) {
            String str = this.s;
            int i = this.i;
            this.i = i + 1;
            char charAt = str.charAt(i);
            if (charAt == '\"') {
                return sb.toString();
            }
            if (charAt < ' ') {
                throw bad("control character in string");
            }
            if (charAt == '\\') {
                if (this.i >= this.s.length()) {
                    throw bad("unterminated escape");
                }
                String str2 = this.s;
                int i2 = this.i;
                this.i = i2 + 1;
                char charAt2 = str2.charAt(i2);
                if (charAt2 == '\"') {
                    sb.append('\"');
                } else if (charAt2 == '/') {
                    sb.append('/');
                } else if (charAt2 == '\\') {
                    sb.append('\\');
                } else if (charAt2 == 'b') {
                    sb.append('\b');
                } else if (charAt2 == 'f') {
                    sb.append('\f');
                } else if (charAt2 == 'n') {
                    sb.append('\n');
                } else if (charAt2 == 'r') {
                    sb.append('\r');
                } else if (charAt2 == 't') {
                    sb.append('\t');
                } else if (charAt2 == 'u') {
                    if (this.i + 4 > this.s.length()) {
                        throw bad("short unicode escape");
                    }
                    int i3 = 0;
                    for (int i4 = 0; i4 < 4; i4++) {
                        int digit = Character.digit(this.s.charAt(this.i + i4), 16);
                        if (digit < 0) {
                            throw bad("bad unicode escape");
                        }
                        i3 = (i3 * 16) + digit;
                    }
                    this.i += 4;
                    sb.append((char) i3);
                } else {
                    throw bad("bad escape");
                }
            } else {
                sb.append(charAt);
            }
            if (sb.length() > this.maxString) {
                throw bad("string too long");
            }
        }
        throw bad("unterminated string");
    }

    /* JADX WARN: Code restructure failed: missing block: B:15:0x0041, code lost:
    
        if (r1 > 15) goto L39;
     */
    /* JADX WARN: Code restructure failed: missing block: B:16:0x0043, code lost:
    
        if (r1 <= 1) goto L26;
     */
    /* JADX WARN: Code restructure failed: missing block: B:17:0x0045, code lost:
    
        r1 = r7.s;
     */
    /* JADX WARN: Code restructure failed: missing block: B:18:0x004b, code lost:
    
        if (r1.charAt(r0) != '-') goto L20;
     */
    /* JADX WARN: Code restructure failed: missing block: B:19:0x004d, code lost:
    
        r2 = r0 + 1;
     */
    /* JADX WARN: Code restructure failed: missing block: B:21:0x0055, code lost:
    
        if (r1.charAt(r2) == '0') goto L24;
     */
    /* JADX WARN: Code restructure failed: missing block: B:23:0x005e, code lost:
    
        throw bad("leading zero");
     */
    /* JADX WARN: Code restructure failed: missing block: B:25:0x0050, code lost:
    
        r2 = r0;
     */
    /* JADX WARN: Code restructure failed: missing block: B:27:0x0067, code lost:
    
        if (r7.i >= r7.s.length()) goto L37;
     */
    /* JADX WARN: Code restructure failed: missing block: B:29:0x0073, code lost:
    
        if (r7.s.charAt(r7.i) == '.') goto L35;
     */
    /* JADX WARN: Code restructure failed: missing block: B:31:0x007f, code lost:
    
        if (r7.s.charAt(r7.i) == 'e') goto L35;
     */
    /* JADX WARN: Code restructure failed: missing block: B:33:0x008b, code lost:
    
        if (r7.s.charAt(r7.i) == 'E') goto L35;
     */
    /* JADX WARN: Code restructure failed: missing block: B:35:0x0094, code lost:
    
        throw bad("only integers");
     */
    /* JADX WARN: Code restructure failed: missing block: B:37:0x00a5, code lost:
    
        return java.lang.Long.valueOf(java.lang.Long.parseLong(r7.s.substring(r0, r7.i)));
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    private java.lang.Long number() throws io.github.belmantegu.ds.core.LinksException {
        /*
            r7 = this;
            int r0 = r7.i
            java.lang.String r1 = r7.s
            char r1 = r1.charAt(r0)
            r2 = 1
            r3 = 45
            if (r1 != r3) goto L12
            int r1 = r7.i
            int r1 = r1 + r2
            r7.i = r1
        L12:
            r1 = 0
        L13:
            int r4 = r7.i
            java.lang.String r5 = r7.s
            int r5 = r5.length()
            r6 = 48
            if (r4 >= r5) goto L3d
            java.lang.String r4 = r7.s
            int r5 = r7.i
            char r4 = r4.charAt(r5)
            if (r4 < r6) goto L3d
            java.lang.String r4 = r7.s
            int r5 = r7.i
            char r4 = r4.charAt(r5)
            r5 = 57
            if (r4 > r5) goto L3d
            int r4 = r7.i
            int r4 = r4 + r2
            r7.i = r4
            int r1 = r1 + 1
            goto L13
        L3d:
            if (r1 == 0) goto La6
            r4 = 15
            if (r1 > r4) goto La6
            if (r1 <= r2) goto L5f
            java.lang.String r1 = r7.s
            char r2 = r1.charAt(r0)
            if (r2 != r3) goto L50
            int r2 = r0 + 1
            goto L51
        L50:
            r2 = r0
        L51:
            char r1 = r1.charAt(r2)
            if (r1 == r6) goto L58
            goto L5f
        L58:
            java.lang.String r7 = "leading zero"
            io.github.belmantegu.ds.core.LinksException r7 = bad(r7)
            throw r7
        L5f:
            int r1 = r7.i
            java.lang.String r2 = r7.s
            int r2 = r2.length()
            if (r1 >= r2) goto L95
            java.lang.String r1 = r7.s
            int r2 = r7.i
            char r1 = r1.charAt(r2)
            r2 = 46
            if (r1 == r2) goto L8e
            java.lang.String r1 = r7.s
            int r2 = r7.i
            char r1 = r1.charAt(r2)
            r2 = 101(0x65, float:1.42E-43)
            if (r1 == r2) goto L8e
            java.lang.String r1 = r7.s
            int r2 = r7.i
            char r1 = r1.charAt(r2)
            r2 = 69
            if (r1 == r2) goto L8e
            goto L95
        L8e:
            java.lang.String r7 = "only integers"
            io.github.belmantegu.ds.core.LinksException r7 = bad(r7)
            throw r7
        L95:
            java.lang.String r1 = r7.s
            int r7 = r7.i
            java.lang.String r7 = r1.substring(r0, r7)
            long r0 = java.lang.Long.parseLong(r7)
            java.lang.Long r7 = java.lang.Long.valueOf(r0)
            return r7
        La6:
            java.lang.String r7 = "bad number"
            io.github.belmantegu.ds.core.LinksException r7 = bad(r7)
            throw r7
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.ds.core.MiniJson.number():java.lang.Long");
    }
}
