package io.github.belmantegu.castlevaniarecomp;

import io.github.belmantegu.logrelay.LogEnvelope;
import io.github.belmantegu.logrelay.RequestSigner;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

/* loaded from: classes.dex */
final class InstallKey {
    private InstallKey() {
    }

    static synchronized KeyPair load(File file) throws IOException, GeneralSecurityException {
        synchronized (InstallKey.class) {
            if (file.isFile()) {
                try {
                    String[] split = new String(Files.readAllBytes(file.toPath()), StandardCharsets.US_ASCII).trim().split("\\s+");
                    if (split.length == 2) {
                        KeyFactory keyFactory = KeyFactory.getInstance("EC");
                        return new KeyPair(keyFactory.generatePublic(new X509EncodedKeySpec(LogEnvelope.unhex(split[0]))), keyFactory.generatePrivate(new PKCS8EncodedKeySpec(LogEnvelope.unhex(split[1]))));
                    }
                } catch (RuntimeException | GeneralSecurityException unused) {
                }
            }
            KeyPair newInstallKey = RequestSigner.newInstallKey();
            File file2 = new File(file.getPath() + ".tmp");
            Files.write(file2.toPath(), (LogEnvelope.hex(newInstallKey.getPublic().getEncoded()) + "\n" + LogEnvelope.hex(newInstallKey.getPrivate().getEncoded()) + "\n").getBytes(StandardCharsets.US_ASCII), new OpenOption[0]);
            Files.move(file2.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return newInstallKey;
        }
    }
}
