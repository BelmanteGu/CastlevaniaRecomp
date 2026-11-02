package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.castlevaniarecomp.Feedback;
import io.github.belmantegu.castlevaniarecomp.FeedbackClient;
import io.github.belmantegu.castlevaniarecomp.FeedbackFlow;
import io.github.belmantegu.castlevaniarecomp.ReportReceipts;
import io.github.belmantegu.dsold.android.Ds;
import io.github.belmantegu.dsold.android.DsDialog;
import io.github.belmantegu.dsold.android.DsHome;
import io.github.belmantegu.dsold.android.DsKit;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.LinkPolicy;
import io.github.belmantegu.dsold.core.LinksConfig;
import io.github.belmantegu.logrelay.ReportPayload;
import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;

/* loaded from: classes.dex */
final class FeedbackFlow {

    interface Done {
        void done(String str, boolean z);
    }

    private FeedbackFlow() {
    }

    static boolean available() {
        return Feedback.available();
    }

    private static String appVersion(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unused) {
            return "?";
        }
    }

    private static ReportReceipts receipts(Context context) {
        return new ReportReceipts(new File(context.getFilesDir(), "logrelay_receipts.txt"));
    }

    private static String notConfigured() {
        return Lang.s("Reports are not set up in this build.", "O envio de relatórios não está configurado nesta versão.");
    }

    static String describe(Throwable th) {
        String str;
        String str2;
        String str3;
        String str4;
        if (th instanceof FeedbackClient.Failure) {
            FeedbackClient.Failure failure = (FeedbackClient.Failure) th;
            String str5 = "";
            if (failure.endpoint.isEmpty()) {
                str = "";
            } else {
                str = failure.endpoint + ": ";
            }
            String str6 = failure.error.code;
            int i = failure.error.status;
            if (failure.error.message.equals(failure.error.code)) {
                str2 = "";
            } else {
                str2 = ": " + failure.error.message;
            }
            if (failure.error.requestId == null) {
                str3 = "";
            } else {
                str3 = ", request " + failure.error.requestId;
            }
            if (failure.attempts > 1) {
                str4 = ", " + failure.attempts + " " + Lang.s("attempts", "tentativas");
            } else {
                str4 = "";
            }
            if (failure.getCause() != null) {
                str5 = ", " + failure.getCause().getClass().getSimpleName() + ": " + failure.getCause().getMessage();
            }
            String str7 = str + str6 + ", HTTP " + i + str2 + str3 + str4 + str5;
            return failure.error.userMessage(Lang.portuguese()) + "\n(" + str7 + ")";
        }
        return th.getClass().getSimpleName() + ": " + th.getMessage();
    }

    static String summaryText(Context context, int i) {
        File dataDir = AppFiles.dataDir(context);
        String str = "";
        String tailText = dataDir == null ? "" : LogFiles.tailText(new File(dataDir, "nx.log"), 49152L);
        if (dataDir != null) {
            str = LogFiles.headText(new File(dataDir, "nx.log"), LinksConfig.MAX_ENVELOPE);
        }
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        DisplayManager displayManager = (DisplayManager) context.getSystemService(DisplayManager.class);
        Display display = displayManager == null ? null : displayManager.getDisplay(0);
        float refreshRate = display == null ? 0.0f : display.getRefreshRate();
        ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
        ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
        if (activityManager != null) {
            activityManager.getMemoryInfo(memoryInfo);
        }
        String deviceName = LogFiles.deviceName(str);
        StringBuilder sb = new StringBuilder();
        sb.append(Lang.s("Device: ", "Aparelho: "));
        sb.append(Build.MANUFACTURER);
        sb.append(' ');
        sb.append(Build.MODEL);
        sb.append("\nAndroid: ");
        sb.append(Build.VERSION.RELEASE);
        sb.append(" (sdk ");
        sb.append(Build.VERSION.SDK_INT);
        sb.append(")\n");
        sb.append(Lang.s("App: ", "App: "));
        sb.append(appVersion(context));
        sb.append("\nRAM: ");
        sb.append(String.format(Locale.US, "%.1f GB", Double.valueOf(memoryInfo.totalMem / 1.073741824E9d)));
        sb.append('\n');
        sb.append(Lang.s("Screen: ", "Tela: "));
        sb.append(Math.max(displayMetrics.widthPixels, displayMetrics.heightPixels));
        sb.append('x');
        sb.append(Math.min(displayMetrics.widthPixels, displayMetrics.heightPixels));
        sb.append(" @ ");
        sb.append(Math.round(refreshRate));
        sb.append(" Hz\nGPU: ");
        if (deviceName.isEmpty()) {
            deviceName = Build.HARDWARE;
        }
        sb.append(deviceName);
        sb.append('\n');
        sb.append(Lang.s("Settings: ", "Ajustes: "));
        sb.append(AppFiles.settingsSummary(context));
        sb.append("\n\n");
        sb.append(Lang.s("Last lines of the log:", "Últimas linhas do log:"));
        sb.append('\n');
        String[] split = tailText.split("\n");
        for (int max = Math.max(0, split.length - i); max < split.length; max++) {
            sb.append(Feedback.redact(split[max]));
            sb.append('\n');
        }
        return sb.toString();
    }

    static void showSummary(final Activity activity, final Runnable runnable, final Done done) {
        String[] strArr;
        final boolean available = available();
        if (available) {
            strArr = new String[]{Lang.s("Copy", "Copiar"), Lang.s("Save ZIP", "Salvar ZIP"), Lang.s("Share", "Enviar"), Lang.s("Close", "Fechar")};
        } else {
            strArr = new String[]{Lang.s("Copy", "Copiar"), Lang.s("Save ZIP", "Salvar ZIP"), Lang.s("Close", "Fechar")};
        }
        DsKit kit = Ds.kit(activity);
        TextView text = kit.text(summaryText(activity, 40), 1.15f, kit.theme.fg, kit.ui);
        text.setTypeface(Typeface.MONOSPACE);
        DsDialog.show(activity, Lang.s("Report", "Relatório"), text, strArr, 0, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.dsold.android.DsDialog.Choice
            public final void picked(int i) {
                FeedbackFlow.lambda$showSummary$0(activity, done, runnable, available, i);
            }
        });
    }

    static /* synthetic */ void lambda$showSummary$0(Activity activity, Done done, Runnable runnable, boolean z, int i) {
        if (i == 0) {
            ClipboardManager clipboardManager = (ClipboardManager) activity.getSystemService("clipboard");
            if (clipboardManager != null) {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("Castlevania report", summaryText(activity, LinkPolicy.MAX_URL_LENGTH)));
                done.done(Lang.s("Report copied", "Relatório copiado"), false);
                return;
            }
            return;
        }
        if (i == 1) {
            runnable.run();
        } else if (z && i == 2) {
            start(activity, done);
        }
    }

    private static String consentText() {
        return Lang.s("You can send a small report to the project's server so the developer can fix problems on your phone.\n\nWhat is sent: the phone model, the Android version, the GPU and the Vulkan driver in use, the app version, your rating (worked / black screen / crashed) and the last lines of the game's log. Nothing else: no game files, no screenshots, no name, no account.\n\nThe report is encrypted on your phone for the developer's key before it leaves it: nobody on the way, and not even the server's host, can read it. Before that, folder paths keep only their last part and e-mails, IP and MAC addresses, user names, network names and long ids are removed. You will see the exact text, the destination and the size, and can cancel.\n\nThe server keeps a report for 30 days. You get a receipt and a delete token that stay on this phone: \"Delete my reports\" in the settings erases what this phone sent. Nothing is ever sent without your tap on Send. You can take this permission back in the settings.", "Você pode enviar um relatório pequeno ao servidor do projeto, para o desenvolvedor corrigir problemas no seu aparelho.\n\nO que é enviado: o modelo do aparelho, a versão do Android, a GPU e o driver Vulkan em uso, a versão do app, sua avaliação (funcionou / tela preta / travou) e as últimas linhas do log do jogo. Nada além disso: sem arquivos do jogo, sem capturas de tela, sem nome, sem conta.\n\nO relatório é cifrado no seu aparelho com a chave do desenvolvedor antes de sair: ninguém no caminho, nem o próprio servidor, consegue lê-lo. Antes disso, caminhos de pastas ficam só com a última parte e e-mails, endereços IP e MAC, nomes de usuário, nomes de rede e ids longos são removidos. Você vê o texto exato, o destino e o tamanho, e pode cancelar.\n\nO servidor guarda um relatório por 30 dias. Você recebe um recibo e um token de exclusão que ficam neste aparelho: \"Apagar meus envios\" nas configurações apaga o que este aparelho enviou. Nada é enviado sem o seu toque em Enviar. Você pode retirar esta permissão nas configurações.");
    }

    static void start(final Activity activity, final Done done) {
        if (!available()) {
            done.done(notConfigured(), true);
            return;
        }
        final Settings settings = new Settings(activity);
        if (settings.reportConsent()) {
            prepare(activity, done);
        } else {
            DsDialog.show(activity, Lang.s("Share a report?", "Enviar um relatório?"), DsDialog.body(activity, consentText()), new String[]{Lang.s("Agree", "Concordo"), Lang.s("Cancel", "Cancelar")}, 0, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda3
                @Override // io.github.belmantegu.dsold.android.DsDialog.Choice
                public final void picked(int i) {
                    FeedbackFlow.lambda$start$1(settings, activity, done, i);
                }
            });
        }
    }

    static /* synthetic */ void lambda$start$1(Settings settings, Activity activity, Done done, int i) {
        if (i == 0) {
            settings.setReportConsent(true);
            prepare(activity, done);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class Report {
        String appVersion;
        FeedbackClient.Config config;
        long createdS;
        String driverKey;
        Map<String, String> meta;
        Feedback.Prepared prepared;
        String rating;

        private Report() {
        }
    }

    private static void prepare(final Activity activity, final Done done) {
        final ProgressDialog progressDialog = new ProgressDialog(activity);
        progressDialog.setMessage(Lang.s("Preparing the report…", "Preparando o relatório…"));
        progressDialog.setCancelable(false);
        progressDialog.show();
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                FeedbackFlow.lambda$prepare$3(activity, progressDialog, done);
            }
        }, "report-build").start();
    }

    static /* synthetic */ void lambda$prepare$3(final Activity activity, final ProgressDialog progressDialog, final Done done) {
        Report report0;
        String describe0;
        try {
            describe0 = null;
            report0 = build(activity);
        } catch (IOException | RuntimeException e) {
            report0 = null;
            describe0 = describe(e);
        }
        final Report report = report0;
        final String describe = describe0;
        activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda6
            @Override // java.lang.Runnable
            public final void run() {
                FeedbackFlow.lambda$prepare$2(progressDialog, describe, done, activity, report);
            }
        });
    }

    static /* synthetic */ void lambda$prepare$2(ProgressDialog progressDialog, String str, Done done, Activity activity, Report report) {
        progressDialog.dismiss();
        if (str != null) {
            done.done(str, true);
        } else {
            review(activity, report, done);
        }
    }

    private static Report build(Context context) throws IOException {
        File dataDir = AppFiles.dataDir(context);
        Report report = new Report();
        String str = Build.MANUFACTURER + " " + Build.MODEL;
        String str2 = Build.VERSION.RELEASE + " (sdk " + Build.VERSION.SDK_INT + ")";
        report.appVersion = appVersion(context);
        report.driverKey = "system";
        String tailText = dataDir == null ? "" : LogFiles.tailText(new File(dataDir, "nx.log"), 57344L);
        String headText = dataDir == null ? "" : LogFiles.headText(new File(dataDir, "nx.log"), 7168);
        String tailText2 = dataDir == null ? "" : LogFiles.tailText(new File(dataDir, "nx.log.prev"), 17408L);
        String deviceName = LogFiles.deviceName(headText);
        if (deviceName.isEmpty()) {
            deviceName = LogFiles.deviceName(tailText);
        }
        if (deviceName.isEmpty()) {
            deviceName = Build.HARDWARE;
        }
        String str3 = deviceName;
        report.meta = new LinkedHashMap();
        report.meta.put("model", str);
        report.meta.put("android", str2);
        report.meta.put("gpu", str3);
        report.meta.put("driver_key", report.driverKey);
        report.meta.put("driver_name", "System driver");
        report.meta.put("driver_version", "");
        String assemble = ReportText.assemble(ReportText.header(context.getPackageName() + " " + report.appVersion, str, str2, str3, report.driverKey, "System driver", AppFiles.settingsSummary(context)), Diagnostics.exits(context), headText, tailText2, tailText);
        report.rating = "ok";
        if (!Feedback.validRating(report.rating)) {
            report.rating = "ok";
        }
        report.config = FeedbackClient.config(FeedbackClient.https(report.appVersion), FeedbackClient.REAL_SLEEPER, Feedback.url());
        FeedbackClient.Failure compatibility = FeedbackClient.compatibility(report.config, "castlevania", Feedback.keyId());
        if (compatibility != null) {
            throw compatibility;
        }
        report.createdS = System.currentTimeMillis() / 1000;
        report.prepared = Feedback.prepare(report.appVersion, report.createdS, report.rating, report.meta, assemble, report.config.maxBytes);
        return report;
    }

    private static String sizes(Feedback.Prepared prepared) {
        return Lang.s(prepared.jsonBytes + " bytes of text, " + prepared.gzBytes + " compressed, " + prepared.envelopeBytes + " bytes encrypted" + (prepared.cut ? " (the oldest lines were left out to fit)" : ""), prepared.jsonBytes + " bytes de texto, " + prepared.gzBytes + " comprimidos, " + prepared.envelopeBytes + " bytes cifrados" + (prepared.cut ? " (as linhas mais antigas ficaram de fora para caber)" : ""));
    }

    private static void review(final Activity activity, final Report report, final Done done) {
        final Settings settings = new Settings(activity);
        final String[] strArr = {report.rating};
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        StringBuilder sb = new StringBuilder();
        sb.append(Lang.s("destination: ", "destino: "));
        sb.append(Feedback.host());
        sb.append(" (LogRelay, key ");
        sb.append(Feedback.keyId());
        sb.append(")\ngame: castlevania\napp: ");
        sb.append(report.appVersion);
        sb.append('\n');
        for (Map.Entry<String, String> entry : report.meta.entrySet()) {
            sb.append(entry.getKey());
            sb.append(": ");
            sb.append(Feedback.redact(entry.getValue()));
            sb.append('\n');
        }
        sb.append(sizes(report.prepared));
        linearLayout.addView(DsDialog.body(activity, sb.toString()));
        DsKit kit = Ds.kit(activity);
        View text = kit.text(Lang.s("How did the game run?", "Como o jogo rodou?"), 1.8f, kit.theme.fg, kit.ui);
        int i = -2;
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = kit.sp(1.5f);
        linearLayout.addView(text, layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(activity);
        int length = Feedback.RATINGS.length;
        DsHome.MenuItem[] menuItemArr = new DsHome.MenuItem[length];
        String[] strArr2 = {Lang.s("Worked", "Funcionou"), Lang.s("Black screen", "Tela preta"), Lang.s("Crashed", "Travou")};
        boolean z = false;
        int i2 = 0;
        while (i2 < length) {
            final int i3 = i2;
            final DsHome.MenuItem[] menuItemArr2 = menuItemArr;
            int i4 = length;
            int i5 = i;
            DsHome.MenuItem menuItem = new DsHome.MenuItem(kit, DsSize.M, null, strArr2[i2], "", false, true);
            menuItemArr2[i3] = menuItem;
            menuItem.setOn(Feedback.RATINGS[i3].equals(strArr[0]));
            menuItemArr2[i3].setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda10
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    FeedbackFlow.lambda$review$4(strArr, i3, menuItemArr2, view);
                }
            });
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, menuItemArr2[i3].height(), 1.0f);
            if (i3 > 0) {
                layoutParams2.leftMargin = kit.sp(1.0f);
            }
            linearLayout2.addView(menuItemArr2[i3], layoutParams2);
            i = i5;
            menuItemArr = menuItemArr2;
            z = false;
            length = i4;
            i2 = i3 + 1;
        }
        boolean z2 = z;
        int i6 = i;
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, i6);
        layoutParams3.topMargin = kit.sp(1.0f);
        linearLayout.addView(linearLayout2, layoutParams3);
        String str = report.prepared.log;
        View text2 = kit.text(Lang.s("Log text that will be encrypted and sent (" + str.length() + " characters, personal data removed):", "Texto do log que será cifrado e enviado (" + str.length() + " caracteres, dados pessoais removidos):"), 1.3f, kit.theme.dim, kit.ui);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(i6, i6);
        layoutParams4.topMargin = kit.sp(1.5f);
        linearLayout.addView(text2, layoutParams4);
        if (str.length() > 60000) {
            str = "…\n" + str.substring(str.length() - 60000);
        }
        TextView text3 = kit.text(str, 1.15f, kit.theme.fg, kit.ui);
        text3.setTypeface(Typeface.MONOSPACE);
        text3.setTextIsSelectable(z2);
        linearLayout.addView(text3);
        DsDialog.show(activity, Lang.s("Review the report", "Revise o relatório"), linearLayout, new String[]{Lang.s("Send", "Enviar"), Lang.s("Cancel", "Cancelar")}, 0, new DsDialog.Choice() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda11
            @Override // io.github.belmantegu.dsold.android.DsDialog.Choice
            public final void picked(int i7) {
                FeedbackFlow.lambda$review$5(activity, settings, report, strArr, done, i7);
            }
        });
    }

    static /* synthetic */ void lambda$review$4(String[] strArr, int i, DsHome.MenuItem[] menuItemArr, View view) {
        strArr[0] = Feedback.RATINGS[i];
        int i2 = 0;
        while (i2 < menuItemArr.length) {
            menuItemArr[i2].setOn(i2 == i);
            i2++;
        }
    }

    static /* synthetic */ void lambda$review$5(Activity activity, Settings settings, Report report, String[] strArr, Done done, int i) {
        if (i == 0) {
            send(activity, settings, report, strArr[0], done);
        }
    }

    private static void send(final Activity activity, Settings settings, final Report report, final String str, final Done done) {
        final ProgressDialog progressDialog = new ProgressDialog(activity);
        progressDialog.setMessage(Lang.s("Encrypting and sending…", "Cifrando e enviando…"));
        progressDialog.setCancelable(false);
        progressDialog.show();
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                FeedbackFlow.lambda$send$8(activity, report, str, progressDialog, done);
            }
        }, "report-send").start();
    }

    static /* synthetic */ void lambda$send$8(Activity activity, Report report, String str, final ProgressDialog progressDialog, final Done done) {
        boolean z0;
        String str20;
        try {
            FeedbackClient.Sent send = FeedbackClient.send(FeedbackClient.https(report.appVersion), FeedbackClient.REAL_SLEEPER, new LongSupplier() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda8
                @Override // java.util.function.LongSupplier
                public final long getAsLong() {
                    return FeedbackFlow.lambda$send$6();
                }
            }, Feedback.url(), InstallKey.load(new File(activity.getFilesDir(), "logrelay_install_key.txt")), Feedback.publicKey(), ReportPayload.toJson("castlevania", report.appVersion, report.createdS, str, report.meta, report.prepared.log), report.config);
            receipts(activity).add(send.receipt, send.deleteToken, System.currentTimeMillis() / 1000, send.expiresAt);
            str20 = Lang.s("The server accepted your report. Thank you!\n\nReceipt:\n" + send.receipt + "\n\nKept for 30 days. You can erase it any time in \"Delete my reports\".", "O servidor aceitou o seu relatório. Obrigado!\n\nRecibo:\n" + send.receipt + "\n\nGuardado por 30 dias. Você pode apagá-lo quando quiser em \"Apagar meus envios\".") + (send.duplicate ? Lang.s("\n(It had already arrived: sent once.)", "\n(Já tinha chegado: contado uma vez.)") : "");
            z0 = false;
        } catch (IOException | RuntimeException | GeneralSecurityException e) {
            str20 = Lang.s("The report was NOT confirmed by the server.\n", "O servidor NÃO confirmou o relatório.\n") + describe(e);
            z0 = true;
        }
        final String str2 = str20;
        final boolean z = z0;
        activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda9
            @Override // java.lang.Runnable
            public final void run() {
                FeedbackFlow.lambda$send$7(progressDialog, done, str2, z);
            }
        });
    }

    static /* synthetic */ long lambda$send$6() {
        return System.currentTimeMillis() / 1000;
    }

    static /* synthetic */ void lambda$send$7(ProgressDialog progressDialog, Done done, String str, boolean z) {
        progressDialog.dismiss();
        done.done(str, z);
    }

    static void deleteMine(final Activity activity, final Done done) {
        if (!available()) {
            done.done(notConfigured(), true);
            return;
        }
        int count = receipts(activity).count();
        if (count == 0) {
            done.done(Lang.s("This phone has no stored receipt: nothing to delete.", "Este aparelho não tem recibos guardados: nada a apagar."), false);
            return;
        }
        DsDialog.confirm(activity, Lang.s("Delete my reports", "Apagar meus envios"), Lang.s("Ask the server to delete the " + count + " report(s) this phone sent?", "Pedir ao servidor para apagar o(s) " + count + " relatório(s) enviado(s) por este aparelho?"), Lang.s("Delete", "Apagar"), Lang.s("Cancel", "Cancelar"), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda2
                    @Override // java.lang.Runnable
                    public final void run() {
                        FeedbackFlow.lambda$deleteMine$10(activity, done);
                    }
                }, "report-delete").start();
            }
        });
    }

    static /* synthetic */ void lambda$deleteMine$10(Activity activity, final Done done) {
        String str0;
        boolean z0;
        try {
            str0 = deleteAll(activity);
            z0 = false;
        } catch (IOException | RuntimeException e) {
            str0 = Lang.s("Not deleted: ", "Não apagado: ") + describe(e);
            z0 = true;
        }
        final String str = str0;
        final boolean z = z0;
        activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackFlow$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                done.done(str, z);
            }
        });
    }

    private static String deleteAll(Context context) throws IOException {
        ReportReceipts receipts = receipts(context);
        FeedbackClient.Transport https = FeedbackClient.https(appVersion(context));
        int i = 0;
        int i2 = 0;
        for (ReportReceipts.Entry entry : receipts.all()) {
            boolean delete = FeedbackClient.delete(https, FeedbackClient.REAL_SLEEPER, Feedback.url(), entry.receipt, entry.token);
            receipts.remove(entry.receipt);
            if (delete) {
                i++;
            } else {
                i2++;
            }
        }
        return Lang.s(i + " report(s) deleted" + (i2 > 0 ? ", " + i2 + " were already gone (expired or deleted)." : "."), i + " relatório(s) apagado(s)" + (i2 > 0 ? ", " + i2 + " já não existiam (expirados ou apagados)." : "."));
    }

    static void revokeConsent(Context context) {
        new Settings(context).setReportConsent(false);
    }
}
