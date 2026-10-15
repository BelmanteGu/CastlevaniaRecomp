package io.github.belmantegu.logrelay;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/* loaded from: classes.dex */
public final class RequestSigner {

    public static final class Signed {
        public String deleteToken;
        public final Map<String, String> headers = new LinkedHashMap();
        public String reportId;
    }

    private RequestSigner() {
    }

    public static KeyPair newInstallKey() throws GeneralSecurityException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("EC");
        keyPairGenerator.initialize(new ECGenParameterSpec("secp256r1"), LogEnvelope.RNG);
        return keyPairGenerator.generateKeyPair();
    }

    public static String canonical(String str, long j, String str2, String str3, String str4) {
        return "LR1\nPOST\n/v1/reports\n" + str + "\n" + j + "\n" + str2 + "\n" + str3 + "\n" + str4;
    }

    public static Signed sign(KeyPair keyPair, String str, long j, byte[] bArr, int i) throws GeneralSecurityException {
        byte[] bArr2 = new byte[16];
        byte[] bArr3 = new byte[32];
        LogEnvelope.RNG.nextBytes(bArr2);
        LogEnvelope.RNG.nextBytes(bArr3);
        return signWith(keyPair, str, j, bArr, i, LogEnvelope.hex(bArr2), bArr3);
    }

    static Signed signWith(KeyPair keyPair, String str, long j, byte[] bArr, int i, String str2, byte[] bArr2) throws GeneralSecurityException {
        String hex = LogEnvelope.hex(LogEnvelope.sha256(bArr2));
        String canonical = canonical(str, j, str2, hex, LogEnvelope.hex(LogEnvelope.sha256(bArr)));
        Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(keyPair.getPrivate());
        signature.update(canonical.getBytes(StandardCharsets.UTF_8));
        byte[] derToRaw = derToRaw(signature.sign());
        long solvePow = solvePow(canonical, i);
        Signed signed = new Signed();
        signed.reportId = str2;
        signed.deleteToken = LogEnvelope.hex(bArr2);
        Base64.Encoder withoutPadding = Base64.getUrlEncoder().withoutPadding();
        signed.headers.put("X-LR-Game", str);
        signed.headers.put("X-LR-Ts", Long.toString(j));
        signed.headers.put("X-LR-Id", str2);
        signed.headers.put("X-LR-Del", hex);
        signed.headers.put("X-LR-Pub", withoutPadding.encodeToString(LogEnvelope.uncompressed((ECPublicKey) keyPair.getPublic())));
        signed.headers.put("X-LR-Sig", withoutPadding.encodeToString(derToRaw));
        signed.headers.put("X-LR-Pow", Long.toString(solvePow));
        return signed;
    }

    public static long solvePow(String str, int i) {
        if (i <= 0) {
            return 0L;
        }
        String hex = LogEnvelope.hex(LogEnvelope.sha256(str.getBytes(StandardCharsets.UTF_8)));
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            for (long j = 0; j < 2147483648L; j++) {
                if (leadingZeroBits(messageDigest.digest((hex + ":" + j).getBytes(StandardCharsets.US_ASCII))) >= i) {
                    return j;
                }
            }
            throw new IllegalStateException("proof of work not found");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static int leadingZeroBits(byte[] bArr) {
        int i = 0;
        for (byte b : bArr) {
            if (b != 0) {
                return i + (Integer.numberOfLeadingZeros(r3 & 255) - 24);
            }
            i += 8;
        }
        return i;
    }

    static byte[] derToRaw(byte[] bArr) throws GeneralSecurityException {
        try {
            byte b = bArr[1];
            int i = (b & 128) != 0 ? (b & Byte.MAX_VALUE) + 2 : 2;
            byte[] bArr2 = new byte[64];
            for (int i2 = 0; i2 < 2; i2++) {
                if (bArr[i] != 2) {
                    throw new GeneralSecurityException("bad DER");
                }
                int i3 = bArr[i + 1] & 255;
                int i4 = i + 2;
                while (i3 > 32 && bArr[i4] == 0) {
                    i4++;
                    i3--;
                }
                if (i3 > 32) {
                    throw new GeneralSecurityException("bad DER");
                }
                System.arraycopy(bArr, i4, bArr2, ((i2 * 32) + 32) - i3, i3);
                i = i4 + i3;
            }
            return bArr2;
        } catch (ArrayIndexOutOfBoundsException unused) {
            throw new GeneralSecurityException("bad DER");
        }
    }
}
