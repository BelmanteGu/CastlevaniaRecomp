package io.github.belmantegu.logrelay;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/* loaded from: classes.dex */
public final class LogEnvelope {
    public static final int HEADER_LEN = 91;
    public static final int TAG_LEN = 16;
    static final byte[] MAGIC = {76, 82, 76, 49};
    static final byte[] INFO = "logrelay-v1".getBytes(StandardCharsets.US_ASCII);
    static final SecureRandom RNG = new SecureRandom();

    private LogEnvelope() {
    }

    public static byte[] keyId(byte[] bArr) {
        return Arrays.copyOf(sha256(bArr), 8);
    }

    public static byte[] gzip(String str) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        GZIPOutputStream gZIPOutputStream = new GZIPOutputStream(byteArrayOutputStream);
        try {
            gZIPOutputStream.write(str.getBytes(StandardCharsets.UTF_8));
            gZIPOutputStream.close();
            return byteArrayOutputStream.toByteArray();
        } catch (Throwable th) {
            try {
                gZIPOutputStream.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    public static byte[] sealText(String str, byte[] bArr) throws GeneralSecurityException, IOException {
        return seal(gzip(str), bArr);
    }

    public static byte[] seal(byte[] bArr, byte[] bArr2) throws GeneralSecurityException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("EC");
        ECGenParameterSpec eCGenParameterSpec = new ECGenParameterSpec("secp256r1");
        SecureRandom secureRandom = RNG;
        keyPairGenerator.initialize(eCGenParameterSpec, secureRandom);
        KeyPair generateKeyPair = keyPairGenerator.generateKeyPair();
        byte[] bArr3 = new byte[12];
        secureRandom.nextBytes(bArr3);
        return sealWith(bArr, bArr2, generateKeyPair, bArr3);
    }

    static byte[] sealWith(byte[] bArr, byte[] bArr2, KeyPair keyPair, byte[] bArr3) throws GeneralSecurityException {
        byte[] uncompressed = uncompressed((ECPublicKey) keyPair.getPublic());
        KeyAgreement keyAgreement = KeyAgreement.getInstance("ECDH");
        keyAgreement.init(keyPair.getPrivate());
        keyAgreement.doPhase(publicKey(bArr2), true);
        byte[] hkdf = hkdf(keyAgreement.generateSecret(), concat(uncompressed, bArr2), INFO, 32);
        byte[] concat = concat(MAGIC, new byte[]{1, 1}, keyId(bArr2), uncompressed, bArr3);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(1, new SecretKeySpec(hkdf, "AES"), new GCMParameterSpec(128, bArr3));
        cipher.updateAAD(concat);
        return concat(concat, cipher.doFinal(bArr));
    }

    static KeyPair keyPair(byte[] bArr, byte[] bArr2) throws GeneralSecurityException {
        return new KeyPair(publicKey(bArr2), KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, bArr), params())));
    }

    static ECParameterSpec params() throws GeneralSecurityException {
        AlgorithmParameters algorithmParameters = AlgorithmParameters.getInstance("EC");
        algorithmParameters.init(new ECGenParameterSpec("secp256r1"));
        return (ECParameterSpec) algorithmParameters.getParameterSpec(ECParameterSpec.class);
    }

    static ECPublicKey publicKey(byte[] bArr) throws GeneralSecurityException {
        if (bArr == null || bArr.length != 65 || bArr[0] != 4) {
            throw new GeneralSecurityException("public key must be a 65-byte uncompressed P-256 point");
        }
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(new BigInteger(1, Arrays.copyOfRange(bArr, 1, 33)), new BigInteger(1, Arrays.copyOfRange(bArr, 33, 65))), params()));
    }

    public static byte[] uncompressed(ECPublicKey eCPublicKey) {
        byte[] bArr = new byte[65];
        bArr[0] = 4;
        copyFixed(eCPublicKey.getW().getAffineX(), bArr, 1);
        copyFixed(eCPublicKey.getW().getAffineY(), bArr, 33);
        return bArr;
    }

    private static void copyFixed(BigInteger bigInteger, byte[] bArr, int i) {
        byte[] byteArray = bigInteger.toByteArray();
        int max = Math.max(0, byteArray.length - 32);
        int length = byteArray.length - max;
        System.arraycopy(byteArray, max, bArr, (i + 32) - length, length);
    }

    static byte[] hkdf(byte[] bArr, byte[] bArr2, byte[] bArr3, int i) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(bArr2, "HmacSHA256"));
        mac.init(new SecretKeySpec(mac.doFinal(bArr), "HmacSHA256"));
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr4 = new byte[0];
        int i2 = 1;
        while (byteArrayOutputStream.size() < i) {
            mac.update(bArr4);
            mac.update(bArr3);
            mac.update((byte) i2);
            bArr4 = mac.doFinal();
            byteArrayOutputStream.write(bArr4, 0, bArr4.length);
            i2++;
        }
        return Arrays.copyOf(byteArrayOutputStream.toByteArray(), i);
    }

    static byte[] sha256(byte[] bArr) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bArr);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] concat(byte[]... bArr) {
        int i = 0;
        for (byte[] bArr2 : bArr) {
            i += bArr2.length;
        }
        byte[] bArr3 = new byte[i];
        int i2 = 0;
        for (byte[] bArr4 : bArr) {
            System.arraycopy(bArr4, 0, bArr3, i2, bArr4.length);
            i2 += bArr4.length;
        }
        return bArr3;
    }

    public static String hex(byte[] bArr) {
        StringBuilder sb = new StringBuilder(bArr.length * 2);
        for (byte b : bArr) {
            sb.append(Character.forDigit((b >> 4) & 15, 16));
            sb.append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }

    public static byte[] unhex(String str) {
        int length = str.length() / 2;
        byte[] bArr = new byte[length];
        for (int i = 0; i < length; i++) {
            int i2 = i * 2;
            bArr[i] = (byte) Integer.parseInt(str.substring(i2, i2 + 2), 16);
        }
        return bArr;
    }
}
