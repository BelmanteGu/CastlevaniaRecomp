package io.github.belmantegu.logrelay;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class Redactor {
    static final int MAX_LINE = 2000;
    private static final Pattern CONTROL = Pattern.compile("\u001b\\[[0-9;?]*[ -/]*[@-~]|\u001b\\][^\u0007\u001b]*(?:\u0007|\u001b\\\\)|[\\x00-\\x08\\x0b\\x0c\\x0e-\\x1f\\x7f]|\\r(?!\\n)");
    private static final Pattern URL = Pattern.compile("\\b[a-zA-Z][a-zA-Z0-9+.-]{1,10}://[^\\s\"'<>]+");
    private static final Pattern HOME_POSIX = Pattern.compile("(?i)(/(?:home|Users|storage/emulated|data/user(?:_de)?|sdcard/Android/data)/)[^/\\s\"']+");
    private static final Pattern HOME_WIN = Pattern.compile("(?i)([A-Za-z]:[\\\\/]Users[\\\\/])[^\\\\/\\s\"']+");
    private static final Pattern APP_UID = Pattern.compile("\\bu\\d+_[ai]\\d+\\b");
    private static final Pattern SECRET = Pattern.compile("(?i)\\b(pass(?:word|wd)?|pwd|secret|token|api[_-]?key|apikey|auth(?:orization)?|cookie|session(?:[_-]?id)?|access[_-]?token|refresh[_-]?token|private[_-]?key|client[_-]?secret|signature)\\b(\\s*[:=]\\s*+)(?!<\\w+>)(\"[^\"]*\"|'[^']*'|\\S+)");
    private static final Pattern BEARER = Pattern.compile("(?i)\\b(bearer|basic)\\s+[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern JWT = Pattern.compile("\\beyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*");
    private static final Pattern NAME_KEY = Pattern.compile("(?i)\\b(b?ssid|ap[_ ]?name|network[_ ]?name|host[_ ]?name|device[_ ]?name|bluetooth[_ ]?name|user[_ ]?name|account(?:[_ ]?name)?|owner(?:[_ ]?name)?|display[_ ]?name|nick(?:name)?)\\b(\\s*[:=]\\s*+)(?!<\\w+>)(\"[^\"\\r\\n]*\"|'[^'\\r\\n]*'|[^\\r\\n,;]+)");
    private static final Pattern SSID_QUOTED = Pattern.compile("(?i)\\bssid\\s+\"[^\"\\r\\n]*\"");
    private static final Pattern ID_KEY = Pattern.compile("(?i)\\b(user|login|serial(?:[_ ]?(?:no|number))?|ro\\.serialno|android[_ ]?id|ssaid|imei|imsi|iccid|meid|phone(?:[_ ]?number)?|msisdn|e-?mail|advertising[_ ]?id|gaid|device[_ ]?id|install(?:ation)?[_ ]?id)\\b(\\s*[:=]\\s*+)(?!<\\w+>)(\"[^\"]*\"|'[^']*'|[^\\s,;]+)");
    private static final Pattern EMAIL = Pattern.compile("(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]{1,64}+@[A-Za-z0-9-]{1,63}+(?:\\.[A-Za-z0-9-]{1,63}+){1,8}+");
    private static final Pattern WIN_PATH = Pattern.compile("[A-Za-z]:\\\\[^/:*?\"<>|\\r\\n]++");
    private static final Pattern POSIX_PATH = Pattern.compile("(?<![\\w.:/<>])/[\\w.@+~=,/-]++");
    private static final Pattern MAC = Pattern.compile("(?i)(?<![\\w:-])[0-9a-f]{2}([:-])(?:[0-9a-f]{2}\\1){4}[0-9a-f]{2}(?![\\w:-])");
    private static final Pattern UUID = Pattern.compile("(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b");
    private static final Pattern V6 = Pattern.compile("(?i)(?<![\\w:.])(?:[0-9a-f]{0,4}:){2,7}(?:[0-9a-f]{1,4}|(?:\\d{1,3}\\.){3}\\d{1,3})?(?:%[\\w.-]+)?(?![\\w:])");
    private static final Pattern V4 = Pattern.compile("(?<![\\w.])(?:(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(?::\\d{1,5})?(?![\\w]|\\.\\d)");
    private static final Pattern HEXID = Pattern.compile("(?<![\\w])[0-9a-fA-F]{16,}(?![\\w])");
    private static final Pattern TOKEN = Pattern.compile("(?<![\\w])[A-Za-z0-9+/_-]{32,}={0,2}(?![\\w])");
    private static final Pattern PHONE = Pattern.compile("(?<![\\w])\\+\\d{1,3}[ .-]?\\(?\\d{2,3}\\)?[ .-]?\\d{4,5}[ .-]?\\d{4}(?![\\w])");

    /* JADX INFO: Access modifiers changed from: private */
    interface Check {
        boolean ok(String str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    interface Mapper {
        String map(String str);
    }

    private Redactor() {
    }

    public static final class Result {
        public final Map<String, Integer> counts;
        public final String text;

        Result(String str, Map<String, Integer> map) {
            this.text = str;
            this.counts = map;
        }

        public int total() {
            Iterator<Integer> it = this.counts.values().iterator();
            int i = 0;
            while (it.hasNext()) {
                i += it.next().intValue();
            }
            return i;
        }
    }

    public static String redact(String str) {
        return run(str).text;
    }

    public static Result run(String str) {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        if (str == null) {
            return new Result("", linkedHashMap);
        }
        return new Result(sub(subIf(subIf(sub(subIpv6(sub(sub(sub(sub(sub(subFn(subFn(sub(sub(sub(sub(sub(sub(sub(sub(sub(cutLines(str.replace("\r\n", "\n"), linkedHashMap), CONTROL, "", "control", linkedHashMap), URL, "<url>", "url", linkedHashMap), JWT, "<jwt>", "secret", linkedHashMap), BEARER, "$1 <secret>", "secret", linkedHashMap), SECRET, "$1$2<secret>", "secret", linkedHashMap), SSID_QUOTED, "ssid <name>", "name", linkedHashMap), NAME_KEY, "$1$2<name>", "name", linkedHashMap), ID_KEY, "$1$2<id>", "id", linkedHashMap), EMAIL, "<email>", "email", linkedHashMap), WIN_PATH, "path", linkedHashMap, new Mapper() { // from class: io.github.belmantegu.logrelay.Redactor$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.logrelay.Redactor.Mapper
            public final String map(String str2) {
                String shorten;
                shorten = Redactor.shorten(str2, '\\');
                return shorten;
            }
        }), POSIX_PATH, "path", linkedHashMap, new Mapper() { // from class: io.github.belmantegu.logrelay.Redactor$$ExternalSyntheticLambda1
            @Override // io.github.belmantegu.logrelay.Redactor.Mapper
            public final String map(String str2) {
                String shorten;
                shorten = Redactor.shorten(str2, '/');
                return shorten;
            }
        }), HOME_WIN, "$1<user>", "user", linkedHashMap), HOME_POSIX, "$1<user>", "user", linkedHashMap), APP_UID, "<uid>", "user", linkedHashMap), MAC, "<mac>", "mac", linkedHashMap), UUID, "<uuid>", "id", linkedHashMap), linkedHashMap), V4, "<ip>", "ip", linkedHashMap), HEXID, "<id>", "id", linkedHashMap, new Check() { // from class: io.github.belmantegu.logrelay.Redactor$$ExternalSyntheticLambda2
            @Override // io.github.belmantegu.logrelay.Redactor.Check
            public final boolean ok(String str2) {
                return Redactor.hexLooksLikeId(str2);
            }
        }), TOKEN, "<token>", "secret", linkedHashMap, new Check() { // from class: io.github.belmantegu.logrelay.Redactor$$ExternalSyntheticLambda3
            @Override // io.github.belmantegu.logrelay.Redactor.Check
            public final boolean ok(String str2) {
                return Redactor.looksLikeToken(str2);
            }
        }), PHONE, "<phone>", "phone", linkedHashMap), linkedHashMap);
    }

    private static String sub(String str, Pattern pattern, String str2, String str3, Map<String, Integer> map) {
        Matcher matcher = pattern.matcher(str);
        StringBuffer stringBuffer = new StringBuffer();
        int i = 0;
        while (matcher.find()) {
            matcher.appendReplacement(stringBuffer, str2);
            i++;
        }
        if (i == 0) {
            return str;
        }
        matcher.appendTail(stringBuffer);
        map.merge(str3, Integer.valueOf(i), new Redactor$$ExternalSyntheticLambda4());
        return stringBuffer.toString();
    }

    private static String subIf(String str, Pattern pattern, String str2, String str3, Map<String, Integer> map, Check check) {
        Matcher matcher = pattern.matcher(str);
        StringBuffer stringBuffer = new StringBuffer();
        int i = 0;
        while (matcher.find()) {
            if (check.ok(matcher.group())) {
                matcher.appendReplacement(stringBuffer, str2);
                i++;
            } else {
                matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(matcher.group()));
            }
        }
        if (i == 0) {
            return str;
        }
        matcher.appendTail(stringBuffer);
        map.merge(str3, Integer.valueOf(i), new Redactor$$ExternalSyntheticLambda4());
        return stringBuffer.toString();
    }

    private static String subFn(String str, Pattern pattern, String str2, Map<String, Integer> map, Mapper mapper) {
        Matcher matcher = pattern.matcher(str);
        StringBuilder sb = new StringBuilder();
        int i = 0;
        int i2 = 0;
        while (matcher.find()) {
            String map2 = mapper.map(matcher.group());
            if (map2 != null) {
                sb.append((CharSequence) str, i2, matcher.start());
                sb.append(map2);
                i2 = matcher.end();
                i++;
            }
        }
        if (i == 0) {
            return str;
        }
        sb.append((CharSequence) str, i2, str.length());
        map.merge(str2, Integer.valueOf(i), new Redactor$$ExternalSyntheticLambda4());
        return sb.toString();
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static String shorten(String str, char c) {
        int length = str.length();
        while (length > 1 && str.charAt(length - 1) == c) {
            length--;
        }
        int lastIndexOf = str.lastIndexOf(c, length - 1);
        if (lastIndexOf < (c == '/' ? 1 : 3)) {
            return null;
        }
        return "<path>" + c + str.substring(lastIndexOf + 1, length) + str.substring(length);
    }

    static String cutLines(String str, Map<String, Integer> map) {
        if (str.length() <= MAX_LINE && str.indexOf(10) < 0) {
            return str;
        }
        StringBuilder sb = new StringBuilder(str.length());
        int i = 0;
        int i2 = 0;
        while (i <= str.length()) {
            int indexOf = str.indexOf(10, i);
            int length = indexOf < 0 ? str.length() : indexOf;
            if (length - i > MAX_LINE) {
                sb.append((CharSequence) str, i, i + MAX_LINE);
                sb.append(" <line cut>");
                i2++;
            } else {
                sb.append((CharSequence) str, i, length);
            }
            if (indexOf < 0) {
                break;
            }
            sb.append('\n');
            i = indexOf + 1;
        }
        if (i2 > 0) {
            map.merge("longline", Integer.valueOf(i2), new Redactor$$ExternalSyntheticLambda4());
        }
        return sb.toString();
    }

    private static String subIpv6(String str, Map<String, Integer> map) {
        return subIf(str, V6, "<ip>", "ip", map, new Check() { // from class: io.github.belmantegu.logrelay.Redactor$$ExternalSyntheticLambda5
            @Override // io.github.belmantegu.logrelay.Redactor.Check
            public final boolean ok(String str2) {
                return Redactor.validIpv6(str2);
            }
        });
    }

    static boolean validIpv6(String str) {
        int indexOf = str.indexOf(37);
        if (indexOf >= 0) {
            str = str.substring(0, indexOf);
        }
        int indexOf2 = str.indexOf("::");
        if ((indexOf2 >= 0 && str.indexOf("::", indexOf2 + 1) >= 0) || str.length() < 2) {
            return false;
        }
        String[] split = str.split(":", -1);
        int length = split.length;
        int i = 0;
        int i2 = 0;
        while (true) {
            if (i >= length) {
                break;
            }
            String str2 = split[i];
            if (!str2.isEmpty()) {
                i2 += str2.indexOf(46) >= 0 ? 2 : 1;
            }
            i++;
        }
        if (indexOf2 >= 0) {
            if (i2 > 7) {
                return false;
            }
        } else if (i2 != 8) {
            return false;
        }
        return true;
    }

    static boolean hexLooksLikeId(String str) {
        boolean z = false;
        boolean z2 = false;
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt < '0' || charAt > '9') {
                z = true;
            } else {
                z2 = true;
            }
        }
        return z && z2;
    }

    static boolean looksLikeToken(String str) {
        boolean z = false;
        boolean z2 = false;
        boolean z3 = false;
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt >= 'a' && charAt <= 'z') {
                z2 = true;
            } else if (charAt >= 'A' && charAt <= 'Z') {
                z3 = true;
            } else if (charAt >= '0' && charAt <= '9') {
                z = true;
            }
        }
        if (z) {
            return z2 || z3;
        }
        return false;
    }
}
