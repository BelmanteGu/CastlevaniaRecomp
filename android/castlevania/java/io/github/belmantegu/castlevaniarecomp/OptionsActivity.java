package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.StatFs;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import io.github.belmantegu.castlevaniarecomp.AppFiles;
import io.github.belmantegu.castlevaniarecomp.FeedbackFlow;
import io.github.belmantegu.castlevaniarecomp.OptionsModel;
import io.github.belmantegu.castlevaniarecomp.Props;
import io.github.belmantegu.dsold.android.Ds;
import io.github.belmantegu.dsold.android.DsDialog;
import io.github.belmantegu.dsold.android.DsNotice;
import io.github.belmantegu.dsold.android.DsToast;
import io.github.belmantegu.dsold.android.OptionsScreen;
import io.github.belmantegu.dsold.core.LinksConfig;
import io.github.belmantegu.dsold.core.MiniJson;
import io.github.belmantegu.logrelay.LogEnvelope;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

/* loaded from: classes.dex */
public class OptionsActivity extends Activity implements OptionsScreen.Host {
    static final String EXTRA_HOME = "home";
    private static final int REQUEST_DIAGNOSTICS = 23842;
    private static final int REQUEST_SAVE_EXPORT = 23843;
    private static final int REQUEST_SAVE_IMPORT = 23844;
    private static final int REQUEST_DRIVER_ZIP = 23841;
    static final String RESULT_ACTION = "action";
    private static final String STATE_TAB = "tab";
    private boolean fromHome;
    private OptionsModel model;
    private Settings settings;
    private AppFiles.FileBackend store;
    private OptionsScreen view;

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        Settings.applyLanguage(this);
        this.settings = new Settings(this);
        this.store = new AppFiles.FileBackend(this);
        this.fromHome = getIntent().getBooleanExtra(EXTRA_HOME, false);
        this.model = new OptionsModel(this.store, new Environment());
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(Ds.theme().bg);
        OptionsScreen optionsScreen = new OptionsScreen(this, Ds.kit(this), this.model, this);
        this.view = optionsScreen;
        frameLayout.addView(optionsScreen, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frameLayout);
        Ds.hideSystemBars(frameLayout);
        this.model.reset();
        if (bundle != null) {
            this.model.selectTab(bundle.getInt(STATE_TAB, 0));
        }
        this.view.refresh();
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putInt(STATE_TAB, this.model.tabIndex());
    }

    private final class Environment implements OptionsModel.Env {
        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Env
        public boolean channelsAvailable() {
            return true;
        }

        private Environment() {
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Env
        public boolean inGame() {
            return !OptionsActivity.this.fromHome;
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Env
        public boolean feedbackAvailable() {
            return FeedbackFlow.available();
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Env
        public boolean driversAvailable() {
            return Settings.qualcomm();
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Env
        public boolean driversSupported() {
            return DriverUi.unavailable(OptionsActivity.this) == null;
        }

        @Override // io.github.belmantegu.castlevaniarecomp.OptionsModel.Env
        public String external(String str) {
            String str2;
            String str3;
            str.hashCode();
            switch (str) {
                case "driver":
                    return DriverStore.activeName(OptionsActivity.this);
                case "build":
                    return "debug · " + OptionsActivity.this.versionCode();
                case "space":
                    return OptionsActivity.this.freeSpace();
                case "state":
                    if (AppFiles.ready(OptionsActivity.this)) {
                        return Lang.s("Ready", "Pronto");
                    }
                    if (AppFiles.hasAnalysis(OptionsActivity.this) || AppFiles.hasRomfs(OptionsActivity.this)) {
                        str2 = "Incomplete";
                        str3 = "Incompleto";
                    } else {
                        str2 = "Not found";
                        str3 = "Não encontrado";
                    }
                    return Lang.s(str2, str3);
                case "version":
                    return OptionsActivity.this.versionName();
                case "consent":
                    return OptionsText.onOff(OptionsActivity.this.settings.reportConsent());
                default:
                    return null;
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String freeSpace() {
        try {
            File dataDir = AppFiles.dataDir(this);
            if (!dataDir.exists()) {
                dataDir = getFilesDir();
            }
            return String.format(Locale.US, "%.1f GB", Double.valueOf(new StatFs(dataDir.getPath()).getAvailableBytes() / 1.073741824E9d));
        } catch (RuntimeException unused) {
            return "?";
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unused) {
            return "?";
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public long versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException unused) {
            return 0L;
        }
    }

    @Override // io.github.belmantegu.dsold.android.OptionsScreen.Host
    public void onChanged(String str) {
        Props.Prop find = Props.find(Props.all(), str);
        if (str.equals("lang")) {
            Settings.applyLanguage(this);
            recreate();
        } else if (str.equals("advanced") || str.equals("fsr")) {
            recreate();
        } else {
            if (find == null || !find.restart || this.fromHome) {
                return;
            }
            say(Lang.s("Takes effect the next time the game starts", "Vale na próxima vez que o jogo abrir"));
        }
    }

    @Override // io.github.belmantegu.dsold.android.OptionsScreen.Host
    public void onClosed() {
        finish();
    }

    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    @Override // io.github.belmantegu.dsold.android.OptionsScreen.Host
    public void onAction(String str) {
        if (str.equals("save_export")) {
            if (!SaveTransfer.hasSaves(this)) {
                say(Lang.s("There are no saves yet", "Ainda não há saves"));
                return;
            }
            startActivityForResult(new Intent("android.intent.action.CREATE_DOCUMENT").addCategory("android.intent.category.OPENABLE").setType("application/zip").putExtra("android.intent.extra.TITLE", SaveTransfer.fileName()), REQUEST_SAVE_EXPORT);
            return;
        }
        if (str.equals("save_import")) {
            DsDialog.confirm(this, Lang.s("Import saves", "Importar saves"), Lang.s("The saves in the zip replace the current ones. A copy of the current saves is kept in user/save_backups.", "Os saves do zip substituem os atuais. Uma cópia dos atuais fica guardada em user/save_backups."), Lang.s("Choose the zip", "Escolher o zip"), Lang.s("Cancel", "Cancelar"), () -> pick(REQUEST_SAVE_IMPORT));
            return;
        }
        char c;
        str.hashCode();
        switch (str.hashCode()) {
            case -1323526104:
                if (str.equals("driver")) {
                    c = 0;
                    break;
                }
                c = 65535;
                break;
            case -1184795739:
                if (str.equals("import")) {
                    c = 1;
                    break;
                }
                c = 65535;
                break;
            case -1183315838:
                if (str.equals("yt_bruno")) {
                    c = 2;
                    break;
                }
                c = 65535;
                break;
            case -1117382559:
                if (str.equals("gpu_info")) {
                    c = 3;
                    break;
                }
                c = 65535;
                break;
            case -1109722326:
                if (str.equals("layout")) {
                    c = 4;
                    break;
                }
                c = 65535;
                break;
            case -1073910849:
                if (str.equals("mirror")) {
                    c = 5;
                    break;
                }
                c = 65535;
                break;
            case -934521548:
                if (str.equals("report")) {
                    c = 6;
                    break;
                }
                c = 65535;
                break;
            case -729685675:
                if (str.equals("clearcache")) {
                    c = 7;
                    break;
                }
                c = 65535;
                break;
            case -353324457:
                if (str.equals("reportdel")) {
                    c = '\b';
                    break;
                }
                c = 65535;
                break;
            case -276296001:
                if (str.equals("driver_download")) {
                    c = '\t';
                    break;
                }
                c = 65535;
                break;
            case -74211015:
                if (str.equals("resetlayout")) {
                    c = '\n';
                    break;
                }
                c = 65535;
                break;
            case 3083115:
                if (str.equals("diag")) {
                    c = 11;
                    break;
                }
                c = 65535;
                break;
            case 3649607:
                if (str.equals("wipe")) {
                    c = '\f';
                    break;
                }
                c = 65535;
                break;
            case 108404047:
                if (str.equals("reset")) {
                    c = '\r';
                    break;
                }
                c = 65535;
                break;
            case 342541673:
                if (str.equals("logpath")) {
                    c = 14;
                    break;
                }
                c = 65535;
                break;
            case 874513490:
                if (str.equals("licenses")) {
                    c = 15;
                    break;
                }
                c = 65535;
                break;
            case 951500826:
                if (str.equals("consent")) {
                    c = 16;
                    break;
                }
                c = 65535;
                break;
            case 1028633754:
                if (str.equals("credits")) {
                    c = 17;
                    break;
                }
                c = 65535;
                break;
            case 1253391945:
                if (str.equals("driver_test")) {
                    c = 18;
                    break;
                }
                c = 65535;
                break;
            case 1611193244:
                if (str.equals("driver_import")) {
                    c = 19;
                    break;
                }
                c = 65535;
                break;
            case 1932383705:
                if (str.equals("reportview")) {
                    c = 20;
                    break;
                }
                c = 65535;
                break;
            case 2017896198:
                if (str.equals("yt_belmante")) {
                    c = 21;
                    break;
                }
                c = 65535;
                break;
            default:
                c = 65535;
                break;
        }
        switch (c) {
            case DsNotice.INFO /* 0 */:
                OptionsScreen optionsScreen = this.view;
                Objects.requireNonNull(optionsScreen);
                DriverUi.show(this, optionsScreen::refresh, new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda3
                    @Override // java.lang.Runnable
                    public final void run() {
                        OptionsActivity.this.m48xfb0b5d1();
                    }
                });
                break;
            case DsNotice.OK /* 1 */:
                setResult(-1, new Intent().putExtra(RESULT_ACTION, "import"));
                finish();
                break;
            case 2:
            case 21:
                openChannel(OptionsText.channelUrl(str));
                break;
            case DsNotice.ERROR /* 3 */:
                showGpuInfo();
                break;
            case 4:
                startActivity(new Intent(this, (Class<?>) LayoutEditorActivity.class));
                break;
            case 5:
                this.store.layout().mirror();
                this.store.layoutChanged();
                say(Lang.s("Layout mirrored", "Layout espelhado"));
                this.view.refresh();
                break;
            case MiniJson.MAX_DEPTH /* 6 */:
                FeedbackFlow.start(this, new FeedbackFlow.Done() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda5
                    @Override // io.github.belmantegu.castlevaniarecomp.FeedbackFlow.Done
                    public final void done(String str2, boolean z) {
                        OptionsActivity.this.reportDone(str2, z);
                    }
                });
                break;
            case 7:
                confirmClearCache();
                break;
            case '\b':
                FeedbackFlow.deleteMine(this, new FeedbackFlow.Done() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda5
                    @Override // io.github.belmantegu.castlevaniarecomp.FeedbackFlow.Done
                    public final void done(String str2, boolean z) {
                        OptionsActivity.this.reportDone(str2, z);
                    }
                });
                break;
            case '\t':
                OptionsScreen optionsScreen2 = this.view;
                Objects.requireNonNull(optionsScreen2);
                DriverDownloadUi.start(this, optionsScreen2::refresh);
                break;
            case '\n':
                this.store.layout().resetAll();
                this.store.layoutChanged();
                say(Lang.s("Layout restored", "Layout restaurado"));
                this.view.refresh();
                break;
            case 11:
                saveDiagnostics();
                break;
            case '\f':
                confirmWipe();
                break;
            case '\r':
                confirmReset();
                break;
            case 14:
                showLogPath();
                break;
            case 15:
                text(Lang.s("Licenses", "Licenças"), licenses());
                break;
            case LogEnvelope.TAG_LEN /* 16 */:
                if (this.settings.reportConsent()) {
                    FeedbackFlow.revokeConsent(this);
                } else {
                    say(Lang.s("You are asked when you share a report", "Você será perguntado ao enviar um relatório"));
                }
                this.view.refresh();
                break;
            case 17:
                text(Lang.s("Credits", "Créditos"), credits());
                break;
            case 18:
                String unavailable = DriverUi.unavailable(this);
                if (unavailable != null) {
                    DsDialog.alert(this, Lang.s("GPU driver", "Driver de GPU"), unavailable, null);
                    break;
                } else {
                    DriverUi.testActive(this);
                    break;
                }
            case 19:
                String unavailable2 = DriverUi.unavailable(this);
                if (unavailable2 != null) {
                    DsDialog.alert(this, Lang.s("GPU driver", "Driver de GPU"), unavailable2, null);
                    break;
                } else {
                    pick(REQUEST_DRIVER_ZIP);
                    break;
                }
            case 20:
                FeedbackFlow.showSummary(this, new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda4
                    @Override // java.lang.Runnable
                    public final void run() {
                        OptionsActivity.this.saveDiagnostics();
                    }
                }, new FeedbackFlow.Done() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda5
                    @Override // io.github.belmantegu.castlevaniarecomp.FeedbackFlow.Done
                    public final void done(String str2, boolean z) {
                        OptionsActivity.this.reportDone(str2, z);
                    }
                });
                break;
        }
    }

    /* renamed from: lambda$onAction$0$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m48xfb0b5d1() {
        pick(REQUEST_DRIVER_ZIP);
    }

    private void say(String str) {
        DsToast.info(this, str);
    }

    private void openChannel(String str) {
        if (str == null) {
            return;
        }
        try {
            startActivity(new Intent("android.intent.action.VIEW", Uri.parse(str)));
        } catch (ActivityNotFoundException unused) {
            say(Lang.s("No app can open this link: ", "Nenhum app abre este link: ") + str);
        }
    }

    private void text(String str, String str2) {
        DsDialog.alert(this, str, str2, null);
    }

    private void confirmReset() {
        final String str = this.model.tab().id;
        DsDialog.confirm(this, Lang.s("Restore defaults", "Restaurar padrões"), Lang.s("Put every option of the tab " + OptionsText.tabName(str) + " back to its default?", "Voltar todas as opções da aba " + OptionsText.tabName(str) + " ao padrão?"), Lang.s("Restore", "Restaurar"), Lang.s("Cancel", "Cancelar"), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                OptionsActivity.this.m44x6661af6(str);
            }
        });
    }

    /* renamed from: lambda$confirmReset$1$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m44x6661af6(String str) {
        this.model.resetTab(str);
        if (str.equals("driver")) {
            DriverStore.setActive(this, "");
        }
        this.store.reload();
        Settings.applyLanguage(this);
        recreate();
    }

    private void confirmWipe() {
        if (ImportJob.current() != null && !ImportJob.current().finished) {
            say(Lang.s("An import is running", "Há uma importação rodando"));
            return;
        }
        final File dataDir = AppFiles.dataDir(this);
        DsDialog.confirm(this, Lang.s("Delete the imported data?", "Apagar os dados importados?"), Lang.s("Removes analysis, extract and spirv from " + String.valueOf(dataDir) + ". The saves (user/) and config.txt are kept. You will have to import the .zip again.", "Remove analysis, extract e spirv de " + String.valueOf(dataDir) + ". Os saves (user/) e o config.txt são mantidos. Será preciso importar o .zip de novo."), Lang.s("Delete", "Apagar"), Lang.s("Cancel", "Cancelar"), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                OptionsActivity.this.m47x696fdbb5(dataDir);
            }
        });
    }

    /* renamed from: lambda$confirmWipe$4$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m47x696fdbb5(final File file) {
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda10
            @Override // java.lang.Runnable
            public final void run() {
                OptionsActivity.this.m46x683988d6(file);
            }
        }, "castlevania-wipe").start();
    }

    /* renamed from: lambda$confirmWipe$3$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m46x683988d6(File file) {
        String[] strArr = {"analysis", "extract", "spirv", ZipImporter.INDEX};
        for (int i = 0; i < 4; i++) {
            deleteTree(new File(file, strArr[i]));
        }
        runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda6
            @Override // java.lang.Runnable
            public final void run() {
                OptionsActivity.this.m45x670335f7();
            }
        });
    }

    /* renamed from: lambda$confirmWipe$2$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m45x670335f7() {
        say(Lang.s("Imported data deleted", "Dados importados apagados"));
        this.view.refresh();
    }

    static void deleteTree(File file) {
        File[] listFiles = file.listFiles();
        if (listFiles != null) {
            for (File file2 : listFiles) {
                deleteTree(file2);
            }
        }
        file.delete();
    }

    private void confirmClearCache() {
        DsDialog.confirm(this, Lang.s("Pipeline cache", "Cache de pipelines"), Lang.s("Delete the saved GPU pipelines (pipelines_*.bin)? They are rebuilt as you play, with some stutter at first.", "Apagar os pipelines de GPU salvos (pipelines_*.bin)? Eles são refeitos enquanto você joga, com algum engasgo no começo."), Lang.s("Delete", "Apagar"), Lang.s("Cancel", "Cancelar"), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                OptionsActivity.this.m43x299653a6();
            }
        });
    }

    /* renamed from: lambda$confirmClearCache$5$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m43x299653a6() {
        String str;
        String str2;
        File[] listFiles = AppFiles.dataDir(this).listFiles();
        int i = 0;
        if (listFiles != null) {
            int length = listFiles.length;
            int i2 = 0;
            while (i < length) {
                File file = listFiles[i];
                if (file.isFile() && file.getName().startsWith("pipelines_") && file.getName().endsWith(".bin") && file.delete()) {
                    i2++;
                }
                i++;
            }
            i = i2;
        }
        if (i > 0) {
            str = "Cache deleted";
            str2 = "Cache apagado";
        } else {
            str = "There is no cache yet";
            str2 = "Ainda não há cache";
        }
        say(Lang.s(str, str2));
        this.view.refresh();
    }

    private void showGpuInfo() {
        String str;
        String deviceName = LogFiles.deviceName(LogFiles.headText(new File(AppFiles.dataDir(this), "nx.log"), LinksConfig.MAX_ENVELOPE));
        String unavailable = DriverUi.unavailable(this);
        String s = Lang.s("Phone: ", "Aparelho: ");
        String str2 = Build.MANUFACTURER;
        String str3 = Build.MODEL;
        String str4 = Settings.qualcomm() ? "Qualcomm" : Build.HARDWARE;
        long j = this.settings.totalRamMb();
        String s2 = Lang.s("GPU in the last run: ", "GPU na última execução: ");
        if (deviceName.isEmpty()) {
            deviceName = Lang.s("no log yet", "ainda sem log");
        }
        String s3 = Lang.s("Driver: ", "Driver: ");
        String activeName = DriverStore.activeName(this);
        if (unavailable == null) {
            str = "";
        } else {
            str = "\n" + unavailable;
        }
        text(Lang.s("GPU information", "Informações da GPU"), s + str2 + " " + str3 + " · " + str4 + " · " + j + " MB\n" + s2 + deviceName + "\n" + s3 + activeName + "\n" + str);
    }

    private void pick(int i) {
        startActivityForResult(new Intent("android.intent.action.OPEN_DOCUMENT").addCategory("android.intent.category.OPENABLE").setType("*/*"), i);
    }

    private void showLogPath() {
        String s;
        File file = new File(AppFiles.dataDir(this), "nx.log");
        String s2 = Lang.s("Log file", "Arquivo de log");
        String path = file.getPath();
        if (file.isFile()) {
            s = String.format(Locale.US, "%d KB", Long.valueOf(file.length() / 1024));
        } else {
            s = Lang.s("Not written yet: start the game once.", "Ainda não escrito: inicie o jogo uma vez.");
        }
        text(s2, path + "\n\n" + s);
    }

    private static String credits() {
        return Lang.s("Castlevania: Belmont's Curse is a game by Konami. This is an unofficial, free fan port; it contains no game files: you bring your own copy.\n\nPort and app: Belmantegu (YouTube @belmante).\nThanks: @BrunoSousaf (YouTube).\n\nFonts: Anton and Barlow (OFL). Icons: Lucide (ISC).", "Castlevania: Belmont's Curse é um jogo da Konami. Este é um port de fã, gratuito e não oficial; não contém arquivos do jogo: você traz a sua cópia.\n\nPort e app: Belmantegu (YouTube @belmante).\nAgradecimentos: @BrunoSousaf (YouTube).\n\nFontes: Anton e Barlow (OFL). Ícones: Lucide (ISC).");
    }

    private static String licenses() {
        return Lang.s("Third-party software keeps its own licenses: Anton and Barlow fonts (SIL Open Font License 1.1), Lucide icons (ISC). See docs/ in the project's repository.\n\nThe game, its art and its sounds belong to their owners; please buy the official release.", "Os programas de terceiros mantêm as próprias licenças: fontes Anton e Barlow (SIL Open Font License 1.1), ícones Lucide (ISC). Veja docs/ no repositório do projeto.\n\nO jogo, sua arte e seus sons pertencem aos seus donos; compre a versão oficial.");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void saveDiagnostics() {
        String format = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        startActivityForResult(new Intent("android.intent.action.CREATE_DOCUMENT").addCategory("android.intent.category.OPENABLE").setType("application/zip").putExtra("android.intent.extra.TITLE", "Castlevania-diagnostics-" + format + ".zip"), REQUEST_DIAGNOSTICS);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reportDone(String str, boolean z) {
        String str2;
        String str3;
        if (z) {
            str2 = "Report: not completed";
            str3 = "Relatório: não concluído";
        } else {
            str2 = "Report";
            str3 = "Relatório";
        }
        DsDialog.alert(this, Lang.s(str2, str3), str, null);
        this.view.refresh();
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i2 != -1 || intent == null || intent.getData() == null) {
            return;
        }
        final Uri data = intent.getData();
        if (i == REQUEST_DRIVER_ZIP) {
            OptionsScreen optionsScreen = this.view;
            Objects.requireNonNull(optionsScreen);
            DriverUi.importZip(this, data, optionsScreen::refresh);
        } else if (i == REQUEST_SAVE_EXPORT || i == REQUEST_SAVE_IMPORT) {
            final boolean export = i == REQUEST_SAVE_EXPORT;
            new Thread(() -> {
                String msg;
                try {
                    if (export) {
                        try (OutputStream out = getContentResolver().openOutputStream(data)) {
                            if (out == null) throw new IOException("cannot write the file");
                            int n = SaveTransfer.export(this, out);
                            msg = Lang.s("Saves exported (" + n + " files)", "Saves exportados (" + n + " arquivos)");
                        }
                    } else {
                        try (java.io.InputStream in = getContentResolver().openInputStream(data)) {
                            if (in == null) throw new IOException("cannot read the file");
                            int n = SaveTransfer.importZip(this, in);
                            msg = Lang.s("Saves imported (" + n + " files)", "Saves importados (" + n + " arquivos)");
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    msg = (export ? Lang.s("Export failed: ", "A exportação falhou: ") : Lang.s("Import failed: ", "A importação falhou: ")) + e.getMessage();
                }
                final String m = msg;
                runOnUiThread(() -> say(m));
            }, "saves").start();
        } else if (i == REQUEST_DIAGNOSTICS) {
            say(Lang.s("Saving the diagnostics…", "Salvando o diagnóstico…"));
            new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda9
                @Override // java.lang.Runnable
                public final void run() {
                    OptionsActivity.this.m50xd50c48d4(data);
                }
            }, "diagnostics").start();
        }
    }

    /* renamed from: lambda$onActivityResult$7$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m50xd50c48d4(Uri uri) {
        String v0;
        try (OutputStream openOutputStream = getContentResolver().openOutputStream(uri)) {
            if (openOutputStream == null) {
                throw new IOException("cannot write the file");
            }
            Diagnostics.write(this, openOutputStream);
            v0 = null;
        } catch (IOException | RuntimeException e) {
            v0 = String.valueOf(e.getMessage());
        }
        final String valueOf = v0;
        runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.OptionsActivity$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                OptionsActivity.this.m49xd3d5f5f5(valueOf);
            }
        });
    }

    /* renamed from: lambda$onActivityResult$6$io-github-belmantegu-castlevaniarecomp-OptionsActivity, reason: not valid java name */
    /* synthetic */ void m49xd3d5f5f5(String str) {
        if (str == null) {
            say(Lang.s("Diagnostics saved", "Diagnóstico salvo"));
        } else {
            DsDialog.alert(this, Lang.s("Diagnostics", "Diagnóstico"), str, null);
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.store.reload();
        this.view.refresh();
    }

    @Override // android.app.Activity, android.view.KeyEvent.Callback
    public boolean onKeyDown(int i, KeyEvent keyEvent) {
        if (this.view.onKey(i, keyEvent.getRepeatCount() > 0)) {
            return true;
        }
        return super.onKeyDown(i, keyEvent);
    }

    @Override // android.app.Activity
    public boolean onGenericMotionEvent(MotionEvent motionEvent) {
        if (this.view.onMotion(motionEvent)) {
            return true;
        }
        return super.onGenericMotionEvent(motionEvent);
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            Ds.hideSystemBars(getWindow().getDecorView());
        }
    }
}
