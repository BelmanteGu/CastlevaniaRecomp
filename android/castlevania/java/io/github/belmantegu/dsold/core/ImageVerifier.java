package io.github.belmantegu.dsold.core;

import io.github.belmantegu.dsold.core.LinkSpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/* loaded from: classes.dex */
public final class ImageVerifier {
    public static final int MAX_DIMENSION = 512;

    private ImageVerifier() {
    }

    public static void verify(byte[] bArr, LinkSpec.ImageRef imageRef) throws LinksException {
        if (bArr == null || bArr.length == 0 || bArr.length > 262144) {
            throw new LinksException(LinksException.IMAGE_SIZE, "too large or empty");
        }
        if (bArr.length != imageRef.size) {
            throw new LinksException(LinksException.IMAGE_SIZE, "size differs from the signed size");
        }
        if (!sha256(bArr).equals(imageRef.sha256)) {
            throw new LinksException(LinksException.IMAGE_HASH, "hash differs from the signed hash");
        }
        if (magicMatches(bArr, imageRef.type)) {
            return;
        }
        throw new LinksException(LinksException.IMAGE_TYPE, "content does not match " + imageRef.type);
    }

    public static String sha256(byte[] bArr) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bArr);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 15, 16));
                sb.append(Character.forDigit(b & 15, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean magicMatches(byte[] bArr, String str) {
        str.hashCode();
        switch (str) {
            case "image/jpeg":
                if (bArr.length <= 4 || (bArr[0] & 255) != 255 || (bArr[1] & 255) != 216 || (bArr[2] & 255) != 255) {
                    break;
                }
                break;
            case "image/webp":
                if (bArr.length <= 16 || bArr[0] != 82 || bArr[1] != 73 || bArr[2] != 70 || bArr[3] != 70 || bArr[8] != 87 || bArr[9] != 69 || bArr[10] != 66 || bArr[11] != 80) {
                    break;
                }
                break;
            case "image/png":
                if (bArr.length <= 24 || (bArr[0] & 255) != 137 || bArr[1] != 80 || bArr[2] != 78 || bArr[3] != 71 || bArr[4] != 13 || bArr[5] != 10 || bArr[6] != 26 || bArr[7] != 10) {
                    break;
                }
                break;
        }
        return false;
    }
}
