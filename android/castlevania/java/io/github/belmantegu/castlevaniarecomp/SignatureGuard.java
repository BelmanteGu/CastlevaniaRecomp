package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;

import java.security.MessageDigest;

/**
 * Confere que o APK foi assinado com a chave original: SHA-256 do certificado de assinatura contra
 * a impressao digital esperada ({@link SigExpected}, dois vetores em XOR). Falha fechada: qualquer
 * excecao, varios assinantes ou ausencia de dados contam como assinatura invalida.
 */
final class SignatureGuard {
    private SignatureGuard() {}

    private static byte[] currentDigest(Context c) throws Exception {
        final PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(),
            PackageManager.GET_SIGNING_CERTIFICATES);
        final SigningInfo si = pi.signingInfo;
        if (si == null || si.hasMultipleSigners()) return null;
        final Signature[] sigs = si.getApkContentsSigners();
        if (sigs == null || sigs.length != 1) return null;
        return MessageDigest.getInstance("SHA-256").digest(sigs[0].toByteArray());
    }

    /** True so se o certificado atual e exatamente o esperado. */
    static boolean valid(Context c) {
        try {
            final byte[] cur = currentDigest(c);
            if (cur == null || SigExpected.A.length != SigExpected.B.length) return false;
            final byte[] exp = new byte[SigExpected.A.length];
            for (int i = 0; i < exp.length; i++) exp[i] = (byte) (SigExpected.A[i] ^ SigExpected.B[i]);
            return MessageDigest.isEqual(cur, exp);
        } catch (Throwable t) {
            return false;
        }
    }

    /** SHA-256 do certificado atual em hex com dois pontos (mostrado na tela de bloqueio). */
    static String currentHex(Context c) {
        try {
            final byte[] d = currentDigest(c);
            if (d == null) return "indisponivel";
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) sb.append(i > 0 ? ":" : "").append(String.format("%02X", d[i] & 0xFF));
            return sb.toString();
        } catch (Throwable t) {
            return "indisponivel";
        }
    }

    /** Abre a tela de bloqueio (processo separado) e devolve true se a assinatura for invalida. */
    static boolean blockIfInvalid(android.app.Activity a) {
        if (valid(a)) return false;
        a.startActivity(new android.content.Intent(a, BlockActivity.class)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
        return true;
    }
}
