package io.github.belmantegu.dsold.core;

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
    private Long number() throws LinksException {
        int start = this.i;
        if (this.s.charAt(start) == '-') {
            this.i++;
        }
        int digits = 0;
        while (this.i < this.s.length() && this.s.charAt(this.i) >= '0' && this.s.charAt(this.i) <= '9') {
            this.i++;
            digits++;
        }
        if (digits == 0 || digits > 15) {
            throw bad("bad number");
        }
        if (digits > 1 && this.s.charAt(this.s.charAt(start) == '-' ? start + 1 : start) == '0') {
            throw bad("leading zero");
        }
        if (this.i < this.s.length()) {
            char c = this.s.charAt(this.i);
            if (c == '.' || c == 'e' || c == 'E') {
                throw bad("only integers");
            }
        }
        return Long.valueOf(Long.parseLong(this.s.substring(start, this.i)));
    }
}
