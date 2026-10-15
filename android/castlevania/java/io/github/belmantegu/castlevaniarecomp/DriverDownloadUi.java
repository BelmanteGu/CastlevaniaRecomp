package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.castlevaniarecomp.DriverCatalog;
import io.github.belmantegu.castlevaniarecomp.DriverProbe;
import io.github.belmantegu.castlevaniarecomp.DriverStore;
import io.github.belmantegu.ds.android.Ds;
import io.github.belmantegu.ds.android.DsDialog;
import io.github.belmantegu.ds.android.DsHome;
import io.github.belmantegu.ds.android.DsKit;
import io.github.belmantegu.ds.android.DsNotice;
import io.github.belmantegu.ds.android.DsToast;
import io.github.belmantegu.ds.core.DriverApproval;
import io.github.belmantegu.ds.core.DsSize;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/* loaded from: classes.dex */
final class DriverDownloadUi {
    private DriverDownloadUi() {
    }

    private static String mb(long j) {
        return String.format(Locale.US, "%.1f MB", Double.valueOf(j / 1048576.0d));
    }

    private static String appVersion(Activity activity) {
        try {
            return activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unused) {
            return "?";
        }
    }

    private static String friendly(Throwable th) {
        if ((th instanceof UnknownHostException) || (th instanceof ConnectException) || (th instanceof SocketTimeoutException)) {
            return Lang.s("No connection to GitHub. Check the internet and try again.", "Sem conexão com o GitHub. Verifique a internet e tente de novo.");
        }
        String message = th.getMessage();
        return (message == null || message.isEmpty()) ? th.getClass().getSimpleName() : message;
    }

    static void start(final Activity activity, final Runnable runnable) {
        String unavailable = DriverUi.unavailable(activity);
        if (unavailable != null) {
            DsDialog.alert(activity, Lang.s("Download a driver", "Baixar driver"), unavailable, null);
            return;
        }
        DsKit kit = Ds.kit(activity);
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        linearLayout.addView(DsDialog.body(activity, Lang.s("Only these four public repositories are contacted. Nothing installs by itself.", "Só estes quatro repositórios públicos são consultados. Nada é instalado sozinho.")));
        final Dialog[] dialogArr = new Dialog[1];
        List<DriverCatalog.Row> sourceRows = DriverCatalog.sourceRows();
        int i = 0;
        while (i < sourceRows.size()) {
            final DriverCatalog.Source source = DriverCatalog.SOURCES[i];
            DriverCatalog.Row row = sourceRows.get(i);
            DsHome.MenuItem menuItem = new DsHome.MenuItem(kit, DsSize.M, row.icon, row.label, row.hint, false, false);
            menuItem.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda11
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    DriverDownloadUi.lambda$start$0(dialogArr, activity, source, runnable, view);
                }
            });
            linearLayout.addView(menuItem, new LinearLayout.LayoutParams(-1, menuItem.height()));
            i++;
            kit = kit;
        }
        dialogArr[0] = DsDialog.show(activity, Lang.s("Download a driver", "Baixar driver"), linearLayout, new String[]{Lang.s("Close", "Fechar")}, 0, null);
    }

    static /* synthetic */ void lambda$start$0(Dialog[] dialogArr, Activity activity, DriverCatalog.Source source, Runnable runnable, View view) {
        dialogArr[0].dismiss();
        loadListing(activity, source, runnable);
    }

    private static void loadListing(final Activity activity, final DriverCatalog.Source source, final Runnable runnable) {
        DsToast.info(activity, Lang.s("Asking GitHub…", "Consultando o GitHub…"));
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                DriverDownloadUi.lambda$loadListing$2(DriverCatalog.Source.this, activity, runnable);
            }
        }, "driver-catalog").start();
    }

    static /* synthetic */ void lambda$loadListing$2(final DriverCatalog.Source source, final Activity activity, final Runnable runnable) {
        final DriverCatalog.Listing listing;
        final String friendly;
        try {
            friendly = null;
            listing = DriverCatalog.list(source, DriverCatalog.https(appVersion(activity)), new DriverCatalog.FileCache(activity.getCacheDir()), System.currentTimeMillis() / 1000);
        } catch (IOException | RuntimeException e) {
            listing = null;
            friendly = friendly(e);
        }
        activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                DriverDownloadUi.lambda$loadListing$1(activity, friendly, source, listing, runnable);
            }
        });
    }

    static /* synthetic */ void lambda$loadListing$1(Activity activity, String str, DriverCatalog.Source source, DriverCatalog.Listing listing, Runnable runnable) {
        if (activity.isDestroyed()) {
            return;
        }
        if (str != null) {
            DsDialog.alert(activity, source.title, str, null);
        } else {
            showListing(activity, source, listing, runnable);
        }
    }

    private static Set<String> approvedHashes(Activity activity, Map<String, String> map) {
        HashSet hashSet = new HashSet();
        for (DriverApproval driverApproval : HomeChannels.approvedDrivers(activity)) {
            hashSet.add(driverApproval.sha256);
            map.put(driverApproval.sha256, driverApproval.name);
        }
        return hashSet;
    }

    private static void showListing(final Activity activity, DriverCatalog.Source source, DriverCatalog.Listing listing, final Runnable runnable) {
        DsKit kit = Ds.kit(activity);
        Set<String> approvedHashes = approvedHashes(activity, new HashMap());
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        if (listing.stale) {
            DsNotice dsNotice = new DsNotice(kit);
            dsNotice.set(2, Lang.s("Older list", "Lista antiga"), Lang.s("GitHub could not be reached or its limit was reached: this is the list saved less than a day ago.", "Não deu para falar com o GitHub ou o limite foi atingido: esta é a lista salva anteriormente."));
            linearLayout.addView(dsNotice, new LinearLayout.LayoutParams(-1, -2));
        }
        if (listing.items.isEmpty()) {
            linearLayout.addView(DsDialog.body(activity, Lang.s("This repository has no .zip / .adpkg package in its latest releases.", "Este repositório não tem pacote .zip / .adpkg nas últimas releases.")));
        }
        final Dialog[] dialogArr = new Dialog[1];
        for (final DriverCatalog.Item item : listing.items) {
            DriverCatalog.Row packageRow = DriverCatalog.packageRow(item, approvedHashes);
            DsHome.MenuItem menuItem = new DsHome.MenuItem(kit, DsSize.M, packageRow.icon, packageRow.label, packageRow.hint, false, false);
            menuItem.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    DriverDownloadUi.lambda$showListing$3(dialogArr, activity, item, runnable, view);
                }
            });
            linearLayout.addView(menuItem, new LinearLayout.LayoutParams(-1, menuItem.height()));
        }
        dialogArr[0] = DsDialog.show(activity, source.title, linearLayout, new String[]{Lang.s("Close", "Fechar")}, 0, null);
    }

    static /* synthetic */ void lambda$showListing$3(Dialog[] dialogArr, Activity activity, DriverCatalog.Item item, Runnable runnable, View view) {
        dialogArr[0].dismiss();
        confirmDownload(activity, item, runnable);
    }

    private static String facts(DriverCatalog.Item item) {
        String str = item.repo;
        String str2 = item.release;
        String str3 = "";
        String str4 = item.prerelease ? " (pre-release)" : "";
        String str5 = item.asset;
        String mb = mb(item.size);
        if (!item.date.isEmpty()) {
            str3 = "\ndate: " + item.date;
        }
        return "repo: " + str + "\nrelease: " + str2 + str4 + "\nfile: " + str5 + "\nsize: " + mb + str3;
    }

    private static void confirmDownload(final Activity activity, final DriverCatalog.Item item, final Runnable runnable) {
        String str;
        if (item.digest.isEmpty()) {
            str = Lang.s("SHA-256: the release publishes none (NOT VERIFIED)", "SHA-256: a release não publica nenhum (NÃO VERIFICADO)");
        } else {
            str = "SHA-256 (" + Lang.s("published by the release", "publicado pela release") + "):\n" + item.digest;
        }
        DsDialog.show(activity, Lang.s("Download this package?", "Baixar este pacote?"), DsDialog.body(activity, facts(item) + "\n" + str + "\n\n" + Lang.s("It is only downloaded now; installing is a separate step.", "Só será baixado agora; instalar é um passo separado.")), new String[]{Lang.s("Download", "Baixar"), Lang.s("Cancel", "Cancelar")}, 0, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda7
            @Override // io.github.belmantegu.ds.android.DsDialog.Choice
            public final void picked(int i) {
                DriverDownloadUi.lambda$confirmDownload$4(activity, item, runnable, i);
            }
        });
    }

    static /* synthetic */ void lambda$confirmDownload$4(Activity activity, DriverCatalog.Item item, Runnable runnable, int i) {
        if (i == 0) {
            download(activity, item, runnable);
        }
    }

    private static void download(final Activity activity, final DriverCatalog.Item item, final Runnable runnable) {
        final TextView body = DsDialog.body(activity, Lang.s("Starting…", "Iniciando…"));
        final AtomicBoolean atomicBoolean = new AtomicBoolean();
        final Dialog show = DsDialog.show(activity, Lang.s("Downloading", "Baixando"), body, new String[]{Lang.s("Cancel", "Cancelar")}, 0, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda2
            @Override // io.github.belmantegu.ds.android.DsDialog.Choice
            public final void picked(int i) {
                atomicBoolean.set(true);
            }
        });
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                DriverDownloadUi.lambda$download$9(activity, item, atomicBoolean, body, show, runnable);
            }
        }, "driver-download").start();
    }

    static /* synthetic */ void lambda$download$9(final Activity activity, final DriverCatalog.Item item, final AtomicBoolean atomicBoolean, final TextView textView, final Dialog dialog, final Runnable runnable) {
        final String friendly;
        File file = new File(activity.getCacheDir(), "driver-download.zip");
        HashMap hashMap = new HashMap();
        final DriverCatalog.Downloaded downloaded = null;
        try {
            friendly = null;
            downloaded = DriverCatalog.download(item, file, DriverCatalog.https(appVersion(activity)), new DriverCatalog.Progress() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda9
                @Override // io.github.belmantegu.castlevaniarecomp.DriverCatalog.Progress
                public final void update(long j, long j2) {
                    DriverDownloadUi.lambda$download$7(atomicBoolean, activity, textView, j, j2);
                }
            }, approvedHashes(activity, hashMap), hashMap);
        } catch (IOException | RuntimeException e) {
            friendly = friendly(e);
        }
        activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda10
            @Override // java.lang.Runnable
            public final void run() {
                DriverDownloadUi.lambda$download$8(dialog, activity, friendly, atomicBoolean, item, downloaded, runnable);
            }
        });
    }

    static /* synthetic */ void lambda$download$7(AtomicBoolean atomicBoolean, Activity activity, final TextView textView, long j, long j2) throws IOException {
        if (atomicBoolean.get()) {
            throw new IOException(Lang.s("Cancelled.", "Cancelado."));
        }
        final String format = j2 > 0 ? String.format(Locale.US, "%d%%  (%s / %s)", Long.valueOf((100 * j) / j2), mb(j), mb(j2)) : mb(j);
        activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda15
            @Override // java.lang.Runnable
            public final void run() {
                textView.setText(format);
            }
        });
    }

    static /* synthetic */ void lambda$download$8(Dialog dialog, Activity activity, String str, AtomicBoolean atomicBoolean, DriverCatalog.Item item, DriverCatalog.Downloaded downloaded, Runnable runnable) {
        dialog.dismiss();
        if (activity.isDestroyed()) {
            return;
        }
        if (str != null) {
            if (atomicBoolean.get()) {
                return;
            }
            DsDialog.alert(activity, Lang.s("Download failed", "Falha no download"), str, null);
            return;
        }
        review(activity, item, downloaded, runnable);
    }

    private static void review(final Activity activity, final DriverCatalog.Item item, final DriverCatalog.Downloaded downloaded, final Runnable runnable) {
        String str;
        DsKit kit = Ds.kit(activity);
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        DsNotice dsNotice = new DsNotice(kit);
        int i = AnonymousClass1.$SwitchMap$io$github$belmantegu$castlevaniarecomp$DriverCatalog$Trust[downloaded.trust.ordinal()];
        if (i == 1) {
            String s = Lang.s("Verified", "Verificado");
            String str2 = ".";
            if (downloaded.approvedName.isEmpty()) {
                str = ".";
            } else {
                str = ": " + downloaded.approvedName + ".";
            }
            String str3 = "Its SHA-256 is in the project's signed list of approved packages" + str;
            if (!downloaded.approvedName.isEmpty()) {
                str2 = ": " + downloaded.approvedName + ".";
            }
            dsNotice.set(1, s, Lang.s(str3, "O SHA-256 está na lista assinada de pacotes aprovados do projeto" + str2));
        } else if (i == 2) {
            dsNotice.set(0, Lang.s("Hash matches the release", "Hash confere com a release"), Lang.s("The download matches the checksum the release publishes. That proves the transfer, not that the package is good: it comes from the repository's owner, and it is tested before you choose it.", "O arquivo confere com o checksum publicado na release. Isso prova a transferência, não que o pacote é bom: ele vem do dono do repositório e é testado antes de você escolhê-lo."));
        } else {
            dsNotice.set(2, Lang.s("Not verified", "Não verificado"), Lang.s("Neither the release nor the project's list has a hash for this file: nothing proves what it is. Install only if you trust the repository.", "Nem a release nem a lista do projeto têm hash deste arquivo: nada prova o que ele é. Instale só se confiar no repositório."));
        }
        linearLayout.addView(dsNotice, new LinearLayout.LayoutParams(-1, -2));
        TextView body = DsDialog.body(activity, facts(item) + "\nSHA-256:\n" + downloaded.sha256);
        body.setTypeface(Typeface.MONOSPACE);
        linearLayout.addView(body);
        DsDialog.show(activity, 56.0f, downloaded.trust == DriverCatalog.Trust.UNVERIFIED ? "shieldwarn" : "shieldok", Integer.valueOf(DsNotice.color(kit.theme, downloaded.trust != DriverCatalog.Trust.UNVERIFIED ? 1 : 2)), Lang.s("Install this driver?", "Instalar este driver?"), linearLayout, new String[]{Lang.s("Install", "Instalar"), Lang.s("Discard", "Descartar")}, null, downloaded.trust == DriverCatalog.Trust.UNVERIFIED ? 1 : 0, null, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda1
            @Override // io.github.belmantegu.ds.android.DsDialog.Choice
            public final void picked(int i2) {
                DriverDownloadUi.lambda$review$11(DriverCatalog.Downloaded.this, activity, item, runnable, i2);
            }
        });
    }

    /* renamed from: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$1, reason: invalid class name */
    static /* synthetic */ class AnonymousClass1 {
        static final /* synthetic */ int[] $SwitchMap$io$github$belmantegu$castlevaniarecomp$DriverCatalog$Trust;

        static {
            int[] iArr = new int[DriverCatalog.Trust.values().length];
            $SwitchMap$io$github$belmantegu$castlevaniarecomp$DriverCatalog$Trust = iArr;
            try {
                iArr[DriverCatalog.Trust.APPROVED.ordinal()] = 1;
            } catch (NoSuchFieldError unused) {
            }
            try {
                $SwitchMap$io$github$belmantegu$castlevaniarecomp$DriverCatalog$Trust[DriverCatalog.Trust.RELEASE_HASH.ordinal()] = 2;
            } catch (NoSuchFieldError unused2) {
            }
        }
    }

    static /* synthetic */ void lambda$review$11(final DriverCatalog.Downloaded downloaded, final Activity activity, final DriverCatalog.Item item, final Runnable runnable, int i) {
        if (i != 0) {
            downloaded.file.delete();
        } else if (downloaded.trust == DriverCatalog.Trust.UNVERIFIED) {
            DsDialog.show(activity, Lang.s("Install without verification?", "Instalar sem verificação?"), DsDialog.body(activity, Lang.s("This package has no hash to check. The app still checks what is inside (a 64-bit ARM driver library, no unsafe paths) and tests it in a separate process, but it cannot know who made it.", "Este pacote não tem hash para conferir. O app ainda confere o conteúdo (uma biblioteca de driver ARM de 64 bits, sem caminhos inseguros) e o testa em um processo separado, mas não tem como saber quem o fez.")), new String[]{Lang.s("Install anyway", "Instalar mesmo assim"), Lang.s("Cancel", "Cancelar")}, 1, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda13
                @Override // io.github.belmantegu.ds.android.DsDialog.Choice
                public final void picked(int i2) {
                    DriverDownloadUi.lambda$review$10(activity, item, downloaded, runnable, i2);
                }
            });
        } else {
            install(activity, item, downloaded, runnable);
        }
    }

    static /* synthetic */ void lambda$review$10(Activity activity, DriverCatalog.Item item, DriverCatalog.Downloaded downloaded, Runnable runnable, int i) {
        if (i == 0) {
            install(activity, item, downloaded, runnable);
        } else {
            downloaded.file.delete();
        }
    }

    private static void install(final Activity activity, final DriverCatalog.Item item, final DriverCatalog.Downloaded downloaded, final Runnable runnable) {
        DsToast.info(activity, Lang.s("Checking the driver…", "Verificando o driver…"));
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda6
            @Override // java.lang.Runnable
            public final void run() {
                DriverDownloadUi.lambda$install$13(DriverCatalog.Downloaded.this, activity, item, runnable);
            }
        }, "driver-install").start();
    }

    static /* synthetic */ void lambda$install$13(DriverCatalog.Downloaded downloaded, final Activity activity, DriverCatalog.Item item, final Runnable runnable) {
        Throwable e;
        final DriverStore.Info info;
        FileInputStream fileInputStream;
        final String str = null;
        try {
            try {
                fileInputStream = new FileInputStream(downloaded.file);
            } catch (Throwable th) {
                downloaded.file.delete();
                throw th;
            }
        } catch (IOException | RuntimeException e2) {
            e = e2;
            info = null;
        }
        try {
            info = DriverInstaller.install(activity, fileInputStream, item.repo, item.url, downloaded.sha256);
            try {
                fileInputStream.close();
            } catch (IOException | RuntimeException e3) {
                e = e3;
                str = friendly(e);
                downloaded.file.delete();
                activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda4
                    @Override // java.lang.Runnable
                    public final void run() {
                        DriverDownloadUi.lambda$install$12(activity, runnable, str, info);
                    }
                });
            }
            downloaded.file.delete();
            activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    DriverDownloadUi.lambda$install$12(activity, runnable, str, info);
                }
            });
        } finally {
        }
    }

    static /* synthetic */ void lambda$install$12(Activity activity, Runnable runnable, String str, DriverStore.Info info) {
        if (activity.isDestroyed()) {
            return;
        }
        runnable.run();
        if (str != null) {
            DsDialog.alert(activity, Lang.s("Not a valid driver", "Driver inválido"), str, null);
        } else {
            test(activity, info, runnable);
        }
    }

    private static void test(final Activity activity, final DriverStore.Info info, final Runnable runnable) {
        DsToast.info(activity, Lang.s("Testing " + info.name + "…", "Testando " + info.name + "…"));
        DriverProbe.test(activity, info.id, new DriverProbe.Callback() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda14
            @Override // io.github.belmantegu.castlevaniarecomp.DriverProbe.Callback
            public final void done(boolean z, String str) {
                DriverDownloadUi.lambda$test$15(activity, info, runnable, z, str);
            }
        });
    }

    static /* synthetic */ void lambda$test$15(final Activity activity, final DriverStore.Info info, final Runnable runnable, boolean z, String str) {
        DriverStore.setRating(activity, DriverStore.ratingKey(info), z ? "ok" : "crash");
        if (!z) {
            DsDialog.alert(activity, info.name, Lang.s("The test failed, so it was NOT selected. It stays installed; delete it in the driver window.\n\n", "O teste falhou, então ele NÃO foi selecionado. Continua instalado; apague-o na janela de drivers.\n\n") + str, null);
            return;
        }
        DsDialog.show(activity, Lang.s("Use this driver?", "Usar este driver?"), DsDialog.body(activity, info.name + "\n" + str + "\n\n" + Lang.s("The test passed. It takes effect the next time the game starts; the system driver comes back by itself if the game fails twice.", "O teste passou. Vale na próxima vez que o jogo iniciar; o driver do sistema volta sozinho se o jogo falhar duas vezes.")), new String[]{Lang.s("Use it", "Usar"), Lang.s("Keep it unselected", "Manter sem selecionar")}, 0, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.DriverDownloadUi$$ExternalSyntheticLambda12
            @Override // io.github.belmantegu.ds.android.DsDialog.Choice
            public final void picked(int i) {
                DriverDownloadUi.lambda$test$14(activity, info, runnable, i);
            }
        });
    }

    static /* synthetic */ void lambda$test$14(Activity activity, DriverStore.Info info, Runnable runnable, int i) {
        if (i == 0) {
            DriverStore.setActive(activity, info.id);
            runnable.run();
        }
    }
}
