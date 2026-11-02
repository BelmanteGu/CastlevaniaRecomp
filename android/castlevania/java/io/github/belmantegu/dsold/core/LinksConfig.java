package io.github.belmantegu.dsold.core;

import io.github.belmantegu.dsold.core.LinkSpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class LinksConfig {
    public static final long CLOCK_SKEW_S = 86400;
    public static final int MAX_ENVELOPE = 16384;
    public static final int MAX_IMAGE_BYTES = 262144;
    public static final int MAX_LINKS = 4;
    public static final int MAX_NAME = 40;
    public static final int MAX_PAYLOAD = 8192;
    public static final long MAX_VALIDITY_S = 8640000;
    public static final String SIGN_PREFIX = "USFLINKS1\n";
    public final String app;
    public final List<DriverApproval> drivers;
    public final long expiresAt;
    public final long issuedAt;
    public final List<LinkSpec> links;
    public final long version;
    public static final String[] IMAGE_TYPES = {"image/png", "image/webp", "image/jpeg"};
    private static final Pattern KID = Pattern.compile("[0-9a-f]{16}");
    private static final Pattern APP = Pattern.compile("[a-z0-9]{2,16}");
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,24}");
    private static final Pattern PATH = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,40}(/[a-z0-9][a-z0-9_.-]{0,60}){0,2}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern REPO = Pattern.compile("[A-Za-z0-9._-]{1,40}/[A-Za-z0-9._-]{1,80}");

    private LinksConfig(String str, long j, long j2, long j3, List<LinkSpec> list, List<DriverApproval> list2) {
        this.app = str;
        this.version = j;
        this.issuedAt = j2;
        this.expiresAt = j3;
        this.links = Collections.unmodifiableList(list);
        this.drivers = Collections.unmodifiableList(list2);
    }

    public static String keyId(byte[] bArr) {
        try {
            return hex(Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(bArr), 8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static LinksConfig parse(String str, List<String> list, String str2, long j, long j2) throws LinksException {
        if (str == null || str.length() > 16384) {
            throw err(LinksException.TOO_LARGE, "envelope");
        }
        Map<String, Object> object = object(MiniJson.parse(str, 12000));
        expectKeys(object, set("fmt", "kid", "payload", "sig"), set("fmt", "kid", "payload", "sig"));
        Long l = 1L;
        if (!l.equals(object.get("fmt"))) {
            throw err(LinksException.BAD_FORMAT, "fmt");
        }
        String str3 = str(object.get("kid"));
        if (!KID.matcher(str3).matches()) {
            throw err(LinksException.BAD_FORMAT, "kid");
        }
        byte[] base64 = base64(str(object.get("payload")), MAX_PAYLOAD);
        byte[] base642 = base64(str(object.get("sig")), 64);
        if (base642.length != 64) {
            throw err(LinksException.BAD_SIGNATURE, "signature length");
        }
        Iterator<String> it = list.iterator();
        byte[] bArr = null;
        while (it.hasNext()) {
            try {
                byte[] decode = Base64.getDecoder().decode(it.next().trim());
                if (keyId(decode).equals(str3)) {
                    bArr = decode;
                }
            } catch (IllegalArgumentException unused) {
            }
        }
        if (bArr == null) {
            throw err(LinksException.UNKNOWN_KEY_ID, "kid not in the app");
        }
        if (!verify(bArr, base64, base642)) {
            throw err(LinksException.BAD_SIGNATURE, "does not verify");
        }
        Map<String, Object> object2 = object(MiniJson.parse(new String(base64, StandardCharsets.UTF_8)));
        expectKeys(object2, set("app", "exp", "iat", "links", "ver"), set("app", "drivers", "exp", "iat", "links", "ver"));
        String str4 = str(object2.get("app"));
        if (!APP.matcher(str4).matches() || !str4.equals(str2)) {
            throw err(LinksException.WRONG_APP, "app");
        }
        long num = num(object2.get("ver"));
        long num2 = num(object2.get("iat"));
        long num3 = num(object2.get("exp"));
        if (num < 1) {
            throw err(LinksException.BAD_FORMAT, "ver");
        }
        if (num3 <= num2 || num3 - num2 > MAX_VALIDITY_S) {
            throw err(LinksException.BAD_FORMAT, "validity window");
        }
        if (j >= num3) {
            throw err(LinksException.EXPIRED, "exp");
        }
        if (num2 > j + 86400) {
            throw err(LinksException.NOT_YET_VALID, "iat");
        }
        if (num < j2) {
            throw err(LinksException.ROLLBACK, "ver " + num + " < " + j2);
        }
        Object obj = object2.get("links");
        if (!(obj instanceof List)) {
            throw err(LinksException.BAD_FORMAT, "links");
        }
        List list2 = (List) obj;
        if (list2.isEmpty() || list2.size() > 4) {
            throw err(LinksException.TOO_MANY, "links");
        }
        ArrayList arrayList = new ArrayList();
        HashSet hashSet = new HashSet();
        Iterator it2 = list2.iterator();
        while (it2.hasNext()) {
            LinkSpec link = link(object(it2.next()));
            if (!hashSet.add(link.id)) {
                throw err(LinksException.BAD_FORMAT, "duplicate id");
            }
            arrayList.add(link);
        }
        return new LinksConfig(str4, num, num2, num3, arrayList, object2.containsKey("drivers") ? drivers(object2.get("drivers")) : new ArrayList());
    }

    private static List<DriverApproval> drivers(Object obj) throws LinksException {
        if (!(obj instanceof List)) {
            throw err(LinksException.BAD_FORMAT, "drivers");
        }
        List list = (List) obj;
        if (list.size() > 64) {
            throw err(LinksException.TOO_MANY, "drivers");
        }
        ArrayList arrayList = new ArrayList();
        HashSet hashSet = new HashSet();
        Iterator it = list.iterator();
        while (it.hasNext()) {
            Map<String, Object> object = object(it.next());
            expectKeys(object, set("name", "repo", "sha256"), set("name", "repo", "sha256"));
            String str = str(object.get("sha256"));
            String str2 = str(object.get("name"));
            String str3 = str(object.get("repo"));
            if (!SHA.matcher(str).matches()) {
                throw err(LinksException.BAD_FORMAT, "driver sha256");
            }
            if (str2.isEmpty() || str2.length() > 48) {
                throw err(LinksException.BAD_FORMAT, "driver name length");
            }
            for (int i = 0; i < str2.length(); i++) {
                char charAt = str2.charAt(i);
                if (charAt < ' ' || charAt == 127 || ((charAt >= 8203 && charAt <= 8207) || ((charAt >= 8234 && charAt <= 8238) || (charAt >= 8294 && charAt <= 8297)))) {
                    throw err(LinksException.BAD_FORMAT, "driver name character");
                }
            }
            if (!REPO.matcher(str3).matches()) {
                throw err(LinksException.BAD_FORMAT, "driver repo");
            }
            if (!hashSet.add(str)) {
                throw err(LinksException.BAD_FORMAT, "duplicate driver");
            }
            arrayList.add(new DriverApproval(str, str2, str3));
        }
        return arrayList;
    }

    private static LinkSpec link(Map<String, Object> map) throws LinksException {
        LinkSpec.ImageRef imageRef;
        expectKeys(map, set("id", "name", "url"), set("id", "image", "name", "url"));
        String str = str(map.get("id"));
        String str2 = str(map.get("name"));
        if (!ID.matcher(str).matches()) {
            throw err(LinksException.BAD_FORMAT, "id");
        }
        if (str2.isEmpty() || str2.length() > 40) {
            throw err(LinksException.BAD_FORMAT, "name length");
        }
        for (int i = 0; i < str2.length(); i++) {
            char charAt = str2.charAt(i);
            if (charAt < ' ' || charAt == 127 || ((charAt >= 8203 && charAt <= 8207) || ((charAt >= 8234 && charAt <= 8238) || (charAt >= 8294 && charAt <= 8297)))) {
                throw err(LinksException.BAD_FORMAT, "name character");
            }
        }
        String check = LinkPolicy.check(str(map.get("url")));
        if (map.containsKey("image")) {
            Map<String, Object> object = object(map.get("image"));
            expectKeys(object, set("path", "sha256", "size", "type"), set("path", "sha256", "size", "type"));
            String str3 = str(object.get("path"));
            String str4 = str(object.get("sha256"));
            String str5 = str(object.get("type"));
            long num = num(object.get("size"));
            if (!PATH.matcher(str3).matches() || str3.contains("..") || str3.contains("//")) {
                throw err(LinksException.BAD_IMAGE_REF, "path");
            }
            if (!SHA.matcher(str4).matches()) {
                throw err(LinksException.BAD_IMAGE_REF, "sha256");
            }
            if (num < 1 || num > 262144) {
                throw err(LinksException.IMAGE_SIZE, "size");
            }
            if (!Arrays.asList(IMAGE_TYPES).contains(str5)) {
                throw err(LinksException.IMAGE_TYPE, "type");
            }
            imageRef = new LinkSpec.ImageRef(str3, str4, (int) num, str5);
        } else {
            imageRef = null;
        }
        return new LinkSpec(str, str2, check, imageRef);
    }

    private static boolean verify(byte[] bArr, byte[] bArr2, byte[] bArr3) throws LinksException {
        try {
            PublicKey generatePublic = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(bArr));
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initVerify(generatePublic);
            signature.update(SIGN_PREFIX.getBytes(StandardCharsets.US_ASCII));
            signature.update(bArr2);
            return signature.verify(toDer(bArr3));
        } catch (RuntimeException | GeneralSecurityException unused) {
            throw err(LinksException.BAD_SIGNATURE, "verify failed");
        }
    }

    static byte[] toDer(byte[] bArr) {
        byte[] integer = integer(Arrays.copyOfRange(bArr, 0, 32));
        byte[] integer2 = integer(Arrays.copyOfRange(bArr, 32, 64));
        byte[] bArr2 = new byte[integer.length + 2 + integer2.length];
        bArr2[0] = 48;
        bArr2[1] = (byte) (integer.length + integer2.length);
        System.arraycopy(integer, 0, bArr2, 2, integer.length);
        System.arraycopy(integer2, 0, bArr2, integer.length + 2, integer2.length);
        return bArr2;
    }

    private static byte[] integer(byte[] bArr) {
        int i = 0;
        while (i < bArr.length - 1 && bArr[i] == 0) {
            i++;
        }
        int i2 = (bArr[i] & 128) != 0 ? 1 : 0;
        int i3 = i2 + 2;
        byte[] bArr2 = new byte[(bArr.length + i3) - i];
        bArr2[0] = 2;
        bArr2[1] = (byte) ((i2 + bArr.length) - i);
        System.arraycopy(bArr, i, bArr2, i3, bArr.length - i);
        return bArr2;
    }

    private static byte[] base64(String str, int i) throws LinksException {
        if (str.length() > ((i + 2) / 3) * 4) {
            throw err(LinksException.TOO_LARGE, "base64");
        }
        try {
            return Base64.getDecoder().decode(str);
        } catch (IllegalArgumentException unused) {
            throw err(LinksException.BAD_FORMAT, "base64");
        }
    }

    private static Map<String, Object> object(Object obj) throws LinksException {
        if (!(obj instanceof Map)) {
            throw err(LinksException.BAD_FORMAT, "object expected");
        }
        return (Map) obj;
    }

    private static String str(Object obj) throws LinksException {
        if (!(obj instanceof String)) {
            throw err(LinksException.BAD_FORMAT, "string expected");
        }
        return (String) obj;
    }

    private static long num(Object obj) throws LinksException {
        if (!(obj instanceof Long)) {
            throw err(LinksException.BAD_FORMAT, "integer expected");
        }
        return ((Long) obj).longValue();
    }

    private static void expectKeys(Map<String, Object> map, Set<String> set, Set<String> set2) throws LinksException {
        Iterator<String> it = map.keySet().iterator();
        while (it.hasNext()) {
            if (!set2.contains(it.next())) {
                throw err(LinksException.UNKNOWN_KEY, "unexpected key");
            }
        }
        for (String str : set) {
            if (!map.containsKey(str)) {
                throw err(LinksException.BAD_FORMAT, "missing key " + str);
            }
        }
    }

    private static Set<String> set(String... strArr) {
        return new HashSet(Arrays.asList(strArr));
    }

    private static LinksException err(String str, String str2) {
        return new LinksException(str, str2);
    }

    static String hex(byte[] bArr) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bArr) {
            sb.append(Character.forDigit((b >> 4) & 15, 16));
            sb.append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }

    public String toString() {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        for (LinkSpec linkSpec : this.links) {
            linkedHashMap.put(linkSpec.id, linkSpec.url);
        }
        return "LinksConfig{app=" + this.app + ", ver=" + this.version + ", links=" + String.valueOf(linkedHashMap) + "}";
    }
}
