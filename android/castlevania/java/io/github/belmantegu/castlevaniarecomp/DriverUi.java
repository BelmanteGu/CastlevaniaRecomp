package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.app.Dialog;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import io.github.belmantegu.castlevaniarecomp.DriverProbe;
import io.github.belmantegu.castlevaniarecomp.DriverStore;
import io.github.belmantegu.ds.android.Ds;
import io.github.belmantegu.ds.android.DsDialog;
import io.github.belmantegu.ds.android.DsHome;
import io.github.belmantegu.ds.android.DsKit;
import io.github.belmantegu.ds.android.DsToast;
import io.github.belmantegu.ds.core.DsSize;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
final class DriverUi {
    private static final String[] RATINGS = {"nt", "ok", "black", "crash"};

    private DriverUi() {
    }

    static String unavailable(Activity activity) {
        if (!Settings.qualcomm()) {
            return Lang.s("Custom Vulkan drivers (Turnip) only work on Qualcomm Adreno phones.", "Drivers Vulkan personalizados (Turnip) só funcionam em aparelhos Qualcomm Adreno.");
        }
        if (DriverStore.nativeReady(activity)) {
            return null;
        }
        return Lang.s("This build has no custom-driver support (the adrenotools hook libraries are not in the APK).", "Esta versão não tem suporte a drivers personalizados (as bibliotecas de hook do adrenotools não estão no APK).");
    }

    static String ratingName(String str) {
        str.hashCode();
        switch (str) {
            case "ok":
                return Lang.s("Worked", "Funcionou");
            case "black":
                return Lang.s("Black screen", "Tela preta");
            case "crash":
                return Lang.s("Crashed", "Travou");
            default:
                return Lang.s("Not tested", "Não testado");
        }
    }

    private static String shortRating(String str) {
        if ("nt".equals(str)) {
            return "";
        }
        return "  [" + ratingName(str).toLowerCase(Lang.portuguese() ? new Locale("pt", "BR") : Locale.ENGLISH) + "]";
    }

    static void show(final Activity activity, final Runnable runnable, final Runnable runnable2) {
        String unavailable = unavailable(activity);
        if (unavailable != null) {
            DsDialog.alert(activity, Lang.s("GPU driver", "Driver de GPU"), unavailable, null);
            return;
        }
        DsKit kit = Ds.kit(activity);
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        linearLayout.addView(DsDialog.body(activity, Lang.s("The system driver is the safe choice. A custom driver (a Turnip .zip in the AdrenoTools format) can be faster or fix bugs on Adreno phones. It is tested before it is chosen, and if the game fails twice with it, the system driver comes back by itself.", "O driver do sistema é a escolha segura. Um driver personalizado (um .zip do Turnip no formato AdrenoTools) pode ser mais rápido ou corrigir erros em aparelhos Adreno. Ele é testado antes de ser escolhido e, se o jogo falhar duas vezes com ele, o driver do sistema volta sozinho.")));
        final Dialog[] dialogArr = new Dialog[1];
        String activeId = DriverStore.activeId(activity);
        final List<DriverStore.Info> list = DriverStore.list(activity);
        addRow(kit, linearLayout, Lang.s("System driver", "Driver do sistema"), activeId.isEmpty(), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                DriverUi.lambda$show$0(dialogArr, activity, runnable);
            }
        });
        for (final DriverStore.Info info : list) {
            addRow(kit, linearLayout, info.name + shortRating(DriverStore.rating(activity, DriverStore.ratingKey(info))), info.id.equals(activeId), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    DriverUi.lambda$show$1(dialogArr, activity, info, runnable);
                }
            });
        }
        addRow(kit, linearLayout, Lang.s("Import a driver (.zip)…", "Importar um driver (.zip)…"), false, new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                DriverUi.lambda$show$2(dialogArr, runnable2);
            }
        });
        addRow(kit, linearLayout, Lang.s("Test the driver in use", "Testar o driver em uso"), false, new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                DriverUi.lambda$show$3(dialogArr, activity);
            }
        });
        final DriverStore.Info info2 = DriverStore.get(activity, activeId);
        if (info2 != null) {
            addRow(kit, linearLayout, Lang.s("Rate ", "Avaliar ") + info2.name + "…", false, new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda6
                @Override // java.lang.Runnable
                public final void run() {
                    DriverUi.lambda$show$4(dialogArr, activity, info2, runnable);
                }
            });
        }
        if (!list.isEmpty()) {
            addRow(kit, linearLayout, Lang.s("Delete a driver…", "Apagar um driver…"), false, new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda7
                @Override // java.lang.Runnable
                public final void run() {
                    DriverUi.lambda$show$5(dialogArr, activity, list, runnable);
                }
            });
        }
        dialogArr[0] = DsDialog.show(activity, Lang.s("GPU driver (Adreno: Turnip)", "Driver de GPU (Adreno: Turnip)"), linearLayout, new String[]{Lang.s("Close", "Fechar")}, 0, null);
    }

    static /* synthetic */ void lambda$show$0(Dialog[] dialogArr, Activity activity, Runnable runnable) {
        dialogArr[0].dismiss();
        DriverStore.setActive(activity, "");
        DsToast.show(activity, 1, Lang.s("System driver. Takes effect when the game restarts", "Driver do sistema. Vale ao reabrir o jogo"));
        runnable.run();
    }

    static /* synthetic */ void lambda$show$1(Dialog[] dialogArr, Activity activity, DriverStore.Info info, Runnable runnable) {
        dialogArr[0].dismiss();
        choose(activity, info, runnable);
    }

    static /* synthetic */ void lambda$show$2(Dialog[] dialogArr, Runnable runnable) {
        dialogArr[0].dismiss();
        runnable.run();
    }

    static /* synthetic */ void lambda$show$3(Dialog[] dialogArr, Activity activity) {
        dialogArr[0].dismiss();
        testActive(activity);
    }

    static /* synthetic */ void lambda$show$4(Dialog[] dialogArr, Activity activity, DriverStore.Info info, Runnable runnable) {
        dialogArr[0].dismiss();
        rate(activity, info, runnable);
    }

    static /* synthetic */ void lambda$show$5(Dialog[] dialogArr, Activity activity, List list, Runnable runnable) {
        dialogArr[0].dismiss();
        delete(activity, list, runnable);
    }

    private static void addRow(DsKit dsKit, LinearLayout linearLayout, String str, boolean z, final Runnable runnable) {
        DsHome.MenuItem menuItem = new DsHome.MenuItem(dsKit, DsSize.M, null, str, "", false, false);
        menuItem.setOn(z);
        menuItem.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                runnable.run();
            }
        });
        linearLayout.addView(menuItem, new LinearLayout.LayoutParams(-1, menuItem.height()));
    }

    static void choose(final Activity activity, final DriverStore.Info info, final Runnable runnable) {
        DsToast.info(activity, Lang.s("Testing " + info.name + "… (up to 20 s)", "Testando " + info.name + "… (até 20 s)"));
        DriverProbe.test(activity, info.id, new DriverProbe.Callback() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda13
            @Override // io.github.belmantegu.castlevaniarecomp.DriverProbe.Callback
            public final void done(boolean z, String str) {
                DriverUi.lambda$choose$7(activity, info, runnable, z, str);
            }
        });
    }

    static /* synthetic */ void lambda$choose$7(Activity activity, DriverStore.Info info, Runnable runnable, boolean z, String str) {
        if (activity.isDestroyed()) {
            return;
        }
        if (z) {
            DriverStore.setActive(activity, info.id);
            DriverStore.setRating(activity, DriverStore.ratingKey(info), "ok");
            DsDialog.alert(activity, info.name, str.replaceFirst("^OK: ?", "") + "\n\n" + Lang.s("It is the driver in use. Takes effect when the game restarts.", "É o driver em uso. Vale ao reabrir o jogo."), null);
        } else {
            if (str.contains("crashed") || str.contains("derrubou")) {
                DriverStore.setRating(activity, DriverStore.ratingKey(info), "crash");
            }
            DsDialog.alert(activity, info.name, Lang.s("The test failed, so it was NOT chosen.\n\n", "O teste falhou, então ele NÃO foi escolhido.\n\n") + str.replaceFirst("^ERROR: ?|^ERRO: ?", ""), null);
        }
        runnable.run();
    }

    static void testActive(final Activity activity) {
        final DriverStore.Info info = DriverStore.get(activity, DriverStore.activeId(activity));
        DsToast.info(activity, Lang.s("Testing… (up to 20 s)", "Testando… (até 20 s)"));
        DriverProbe.test(activity, info == null ? "" : info.id, new DriverProbe.Callback() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda12
            @Override // io.github.belmantegu.castlevaniarecomp.DriverProbe.Callback
            public final void done(boolean z, String str) {
                DriverUi.lambda$testActive$8(activity, info, z, str);
            }
        });
    }

    static /* synthetic */ void lambda$testActive$8(Activity activity, DriverStore.Info info, boolean z, String str) {
        if (activity.isDestroyed()) {
            return;
        }
        if (info != null && !z && (str.contains("crashed") || str.contains("derrubou"))) {
            DriverStore.setRating(activity, DriverStore.ratingKey(info), "crash");
        }
        DsDialog.alert(activity, info == null ? Lang.s("System driver", "Driver do sistema") : info.name, str, null);
    }

    private static void rate(final Activity activity, final DriverStore.Info info, final Runnable runnable) {
        DsKit kit = Ds.kit(activity);
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        linearLayout.addView(DsDialog.body(activity, Lang.s("Your note on how it ran; kept even if you delete the driver. It is the default answer of a report.", "Sua nota de como funcionou; fica mesmo se você apagar o driver. É a resposta padrão de um relatório.")));
        final Dialog[] dialogArr = new Dialog[1];
        String rating = DriverStore.rating(activity, DriverStore.ratingKey(info));
        for (final String str : RATINGS) {
            addRow(kit, linearLayout, ratingName(str), str.equals(rating), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    DriverUi.lambda$rate$9(dialogArr, activity, info, str, runnable);
                }
            });
        }
        dialogArr[0] = DsDialog.show(activity, Lang.s("Rate ", "Avaliar ") + info.name, linearLayout, new String[]{Lang.s("Close", "Fechar")}, 0, null);
    }

    static /* synthetic */ void lambda$rate$9(Dialog[] dialogArr, Activity activity, DriverStore.Info info, String str, Runnable runnable) {
        dialogArr[0].dismiss();
        DriverStore.setRating(activity, DriverStore.ratingKey(info), str);
        runnable.run();
    }

    private static void delete(final Activity activity, List<DriverStore.Info> list, final Runnable runnable) {
        DsKit kit = Ds.kit(activity);
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        final Dialog[] dialogArr = new Dialog[1];
        for (final DriverStore.Info info : list) {
            addRow(kit, linearLayout, info.name + "  ·  " + String.format(Locale.US, "%.1f MB", Double.valueOf(info.size / 1048576.0d)), false, new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda9
                @Override // java.lang.Runnable
                public final void run() {
                    DriverUi.lambda$delete$11(dialogArr, activity, info, runnable);
                }
            });
        }
        dialogArr[0] = DsDialog.show(activity, Lang.s("Delete a driver", "Apagar um driver"), linearLayout, new String[]{Lang.s("Cancel", "Cancelar")}, 0, null);
    }

    static /* synthetic */ void lambda$delete$11(Dialog[] dialogArr, final Activity activity, final DriverStore.Info info, final Runnable runnable) {
        dialogArr[0].dismiss();
        DsDialog.confirm(activity, Lang.s("Delete driver", "Apagar driver"), Lang.s("Delete the driver " + info.name + "?", "Apagar o driver " + info.name + "?"), Lang.s("Delete", "Apagar"), Lang.s("Cancel", "Cancelar"), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                DriverUi.lambda$delete$10(activity, info, runnable);
            }
        });
    }

    static /* synthetic */ void lambda$delete$10(Activity activity, DriverStore.Info info, Runnable runnable) {
        DriverStore.delete(activity, info.id);
        runnable.run();
    }

    static void importZip(final Activity activity, final Uri uri, final Runnable runnable) {
        DsToast.info(activity, Lang.s("Checking the driver…", "Verificando o driver…"));
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                DriverUi.lambda$importZip$13(activity, uri, runnable);
            }
        }, "driver-import").start();
    }

    static /* synthetic */ void lambda$importZip$13(final Activity activity, Uri uri, final Runnable runnable) {
        final String s;
        final String valueOf;
        InputStream openInputStream;
        try {
            openInputStream = activity.getContentResolver().openInputStream(uri);
        } catch (IOException | RuntimeException e) {
            s = Lang.s("Not a valid driver", "Driver inválido");
            valueOf = String.valueOf(e.getMessage());
        }
        try {
            if (openInputStream == null) {
                throw new IOException("cannot read the file");
            }
            DriverStore.Info install = DriverInstaller.install(activity, openInputStream, "import: " + uri.getLastPathSegment(), "", "");
            s = Lang.s("Driver installed", "Driver instalado");
            valueOf = install.name + "\n\n" + Lang.s("It is not in use yet: choose it in the driver window, which tests it first.", "Ele ainda não está em uso: escolha-o na janela de drivers, que o testa antes.");
            if (openInputStream != null) {
                openInputStream.close();
            }
            activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverUi$$ExternalSyntheticLambda8
                @Override // java.lang.Runnable
                public final void run() {
                    DriverUi.lambda$importZip$12(activity, runnable, s, valueOf);
                }
            });
        } catch (Throwable th) {
            if (openInputStream != null) {
                try {
                    openInputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
            }
            throw th;
        }
    }

    static /* synthetic */ void lambda$importZip$12(Activity activity, Runnable runnable, String str, String str2) {
        if (activity.isDestroyed()) {
            return;
        }
        runnable.run();
        DsDialog.alert(activity, str, str2, null);
    }
}
