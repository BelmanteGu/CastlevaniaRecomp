package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import io.github.belmantegu.castlevaniarecomp.ZipImporter;
import io.github.belmantegu.ds.android.Ds;
import io.github.belmantegu.ds.android.DsDialog;
import io.github.belmantegu.ds.android.DsKit;
import io.github.belmantegu.ds.android.DsToast;
import io.github.belmantegu.ds.android.HomeDetails;
import io.github.belmantegu.ds.android.HomeScreen;
import io.github.belmantegu.ds.core.GameTheme;
import io.github.belmantegu.ds.core.HomeSpec;
import io.github.belmantegu.ds.core.MenuEntry;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

/* loaded from: classes.dex */
public class LauncherActivity extends Activity {
    private static final int MENU_FILES = 2;
    private static final int MENU_OPTIONS = 1;
    private static final int MENU_PLAY = 0;
    private static final int MENU_QUIT = 3;
    private static final int MISSING = 2;
    private static final int NOT_READY = 1;
    private static final int PICK_ZIP = 1;
    private static final int READY = 0;
    private static final int REQUEST_OPTIONS = 4;
    private LauncherBackground background;
    private boolean counting;
    private String driverNotice;
    private DsKit ds;
    private volatile long fileBytes;
    private String forcedState;
    private HomeScreen home;
    private int lastStick;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile long fileCount = -1;
    private final Runnable tick = new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity.1
        @Override // java.lang.Runnable
        public void run() {
            LauncherActivity.this.refresh();
            ImportJob current = ImportJob.current();
            if (current != null) {
                if (current.finished && current.acknowledged) {
                    return;
                }
                LauncherActivity.this.ui.postDelayed(this, 250L);
            }
        }
    };

    private boolean importing() {
        ImportJob current = ImportJob.current();
        return (current == null || current.finished) ? false : true;
    }

    private int gameState() {
        if ("missing".equals(this.forcedState)) {
            return 2;
        }
        if ("notready".equals(this.forcedState)) {
            return 1;
        }
        if (this.forcedState == null && !AppFiles.ready(this)) {
            return (AppFiles.hasAnalysis(this) || AppFiles.hasRomfs(this)) ? 1 : 2;
        }
        return 0;
    }

    private boolean gameReady() {
        return gameState() == 0 && !importing();
    }

    private boolean abnormal() {
        return "abnormal".equals(this.forcedState) || Diagnostics.lastEndedAbnormally(this);
    }

    private HomeSpec homeSpec() {
        ArrayList arrayList = new ArrayList();
        arrayList.add(new MenuEntry("play", "play", Lang.s("Play", "Jogar")));
        arrayList.add(new MenuEntry("options", "sliders", Lang.s("Options", "Opções")));
        arrayList.add(new MenuEntry("files", "folder", Lang.s("Game files", "Arquivos"), ".zip"));
        arrayList.add(new MenuEntry("quit", "logout", Lang.s("Quit", "Sair")));
        ArrayList arrayList2 = new ArrayList();
        arrayList2.add(new HomeSpec.Hint("A", Lang.s("Select", "Selecionar"), GameTheme.PAD_A));
        arrayList2.add(new HomeSpec.Hint("B", Lang.s("Back", "Voltar"), GameTheme.PAD_B));
        return new HomeSpec("PROJETO BELMANTE", "Castlevania", arrayList, arrayList2, new HomeSpec.Hint("X", Lang.s("Import", "Importar"), GameTheme.PAD_X), new HomeSpec.Hint("Y", Lang.s("Details", "Detalhes"), GameTheme.PAD_Y), Lang.s("Import the .zip", "Importar o .zip"), Lang.s("Details", "Detalhes"), Lang.s("Version ", "Versão ") + versionName());
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        AppFiles.migrateLegacy(this);
        Settings.applyLanguage(this);
        getWindow().addFlags(128);
        if ((getApplicationInfo().flags & 2) != 0) {
            this.forcedState = getIntent().getStringExtra("ui_state");
        }
        this.ds = Ds.kit(this);
        this.background = new LauncherBackground(this);
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(this.ds.theme.bg);
        this.background.addTo(frameLayout);
        HomeScreen homeScreen = new HomeScreen(this, this.ds, homeSpec(), this.background.loadAsset("launcher/logo.png"), new HomeScreen.Listener() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity.2
            @Override // io.github.belmantegu.ds.android.HomeScreen.Listener
            public void onMenu(int i) {
                LauncherActivity.this.activate();
            }

            @Override // io.github.belmantegu.ds.android.HomeScreen.Listener
            public void onImport() {
                LauncherActivity.this.importPack();
            }

            @Override // io.github.belmantegu.ds.android.HomeScreen.Listener
            public void onDetails() {
                LauncherActivity.this.showDetails();
            }
        });
        this.home = homeScreen;
        frameLayout.addView(homeScreen, new FrameLayout.LayoutParams(-1, -1));
        HomeChannels.attach(this, this.ds, this.home, new Settings(this));
        setContentView(frameLayout);
        Ds.hideSystemBars(frameLayout);
        this.home.select(0);
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void activate() {
        int selected = this.home.selected();
        if (selected == 0) {
            if (gameReady()) {
                startGame();
                return;
            } else if (importing()) {
                say(Lang.s("The import is still running", "A importação ainda está rodando"));
                return;
            } else {
                say(Lang.s("Import the game's data first: Game files, or Options", "Importe os dados do jogo primeiro: Arquivos ou Opções"));
                return;
            }
        }
        if (selected == 1) {
            startActivityForResult(new Intent(this, (Class<?>) OptionsActivity.class).putExtra("home", true), 4);
        } else if (selected == 2) {
            importPack();
        } else {
            if (selected != 3) {
                return;
            }
            finishAffinity();
        }
    }

    private void say(String str) {
        DsToast.info(this, str);
    }

    @Override // android.app.Activity, android.view.KeyEvent.Callback
    public boolean onKeyDown(int i, KeyEvent keyEvent) {
        if (i != 62 && i != 66 && i != 96) {
            if (i == 99) {
                importPack();
                return true;
            }
            if (i != 100) {
                switch (i) {
                    case 19:
                        this.home.move(-1);
                        return true;
                    case 20:
                        this.home.move(1);
                        return true;
                    case 21:
                        return this.home.moveSide(-1) || super.onKeyDown(i, keyEvent);
                    case 22:
                        return this.home.moveSide(1) || super.onKeyDown(i, keyEvent);
                    case 23:
                        break;
                    default:
                        return super.onKeyDown(i, keyEvent);
                }
            } else {
                if (this.home.cardVisible()) {
                    showDetails();
                }
                return true;
            }
        }
        if (!this.home.activateChannel()) {
            activate();
        }
        return true;
    }

    @Override // android.app.Activity
    public boolean onGenericMotionEvent(MotionEvent motionEvent) {
        if ((motionEvent.getSource() & 16777232) != 0 && motionEvent.getAction() == 2) {
            float axisValue = motionEvent.getAxisValue(1);
            float axisValue2 = motionEvent.getAxisValue(16);
            int i = 0;
            float axisValue3 = motionEvent.getAxisValue(0);
            float axisValue4 = motionEvent.getAxisValue(15);
            int i2 = (axisValue < -0.6f || axisValue2 < -0.5f) ? -1 : (axisValue > 0.6f || axisValue2 > 0.5f) ? 1 : 0;
            if (axisValue3 < -0.6f || axisValue4 < -0.5f) {
                i = -1;
            } else if (axisValue3 > 0.6f || axisValue4 > 0.5f) {
                i = 1;
            }
            int i3 = i2 != 0 ? i2 * 10 : i;
            if (i3 != this.lastStick) {
                if (i2 != 0) {
                    this.home.move(i2);
                } else if (i != 0) {
                    this.home.moveSide(i);
                }
            }
            this.lastStick = i3;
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

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        Settings.applyLanguage(this);
        this.background.resume();
        String takeNotice = DriverStore.takeNotice(this);
        if (takeNotice != null) {
            this.driverNotice = takeNotice;
        }
        this.fileCount = -1L;
        this.ui.removeCallbacks(this.tick);
        this.ui.post(this.tick);
    }

    @Override // android.app.Activity
    protected void onPause() {
        this.ui.removeCallbacks(this.tick);
        this.background.pause();
        super.onPause();
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        this.background.stopVideo();
        super.onDestroy();
    }

    private void countFiles() {
        if (this.fileCount >= 0 || this.counting || !AppFiles.ready(this)) {
            return;
        }
        this.counting = true;
        final File dataDir = AppFiles.dataDir(this);
        new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                LauncherActivity.this.m12x9e2e05fe(dataDir);
            }
        }, "castlevania-count").start();
    }

    /* renamed from: lambda$countFiles$0$io-github-belmantegu-castlevaniarecomp-LauncherActivity, reason: not valid java name */
    /* synthetic */ void m12x9e2e05fe(File file) {
        long[] jArr = new long[2];
        AppFiles.tally(file, jArr);
        this.fileBytes = jArr[1];
        this.fileCount = jArr[0];
        this.counting = false;
        this.ui.post(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                LauncherActivity.this.refresh();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refresh() {
        String str;
        String s;
        final ImportJob current = ImportJob.current();
        if (current != null && !current.finished) {
            this.home.setLocked(0, true, Lang.s("Importing…", "Importando…"));
            this.home.hideCard();
            this.home.showBusy(Lang.s("Importing the game data…", "Importando os dados do jogo…"));
            this.home.setProgress(current.done / Math.max(1L, current.total));
            this.home.setMeta(String.format(Locale.US, "%.2f / %.2f GB  ·  " + Lang.s("file %d of %d", "arquivo %d de %d"), Double.valueOf(current.done / 1.073741824E9d), Double.valueOf(current.total / 1.073741824E9d), Integer.valueOf(current.files), Integer.valueOf(current.filesTotal)));
            return;
        }
        if (current != null && !current.acknowledged) {
            current.acknowledged = true;
            this.fileCount = -1L;
            this.ui.post(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    LauncherActivity.this.m14xb483b518(current);
                }
            });
        }
        int gameState = gameState();
        this.home.setLocked(0, gameState != 0, Lang.s("Import the game", "Importe o jogo"));
        if (gameState == 2) {
            this.home.hideStatus();
            this.home.showCard(3, Lang.s("Game data not found", "Dados do jogo não encontrados"), Lang.s("Import Castlevania-data.zip (Game files). It is read from the file and goes to the app's own folder.", "Importe o Castlevania-data.zip (Arquivos). Ele é lido do arquivo e vai para a pasta própria do app."), true);
            return;
        }
        if (gameState == 1) {
            this.home.hideStatus();
            HomeScreen homeScreen = this.home;
            String s2 = Lang.s("Game data incomplete", "Dados do jogo incompletos");
            if (AppFiles.hasAnalysis(this)) {
                s = Lang.s("The extract/romfs/Data folder is missing. Import the full data .zip.", "Falta a pasta extract/romfs/Data. Importe o .zip completo dos dados.");
            } else {
                s = Lang.s("analysis/main.bin is missing. Import the full data .zip.", "Falta o analysis/main.bin. Importe o .zip completo dos dados.");
            }
            homeScreen.showCard(2, s2, s, true);
            return;
        }
        if (this.driverNotice != null) {
            this.home.showReady(Lang.s("Game ready", "Jogo pronto"), "");
            this.home.showCard(2, Lang.s("Driver notice", "Aviso do driver"), Lang.s("The custom driver did not work; the system driver is in use.", "O driver personalizado não funcionou; o driver do sistema está em uso."), false);
            return;
        }
        if (abnormal()) {
            this.home.showReady(Lang.s("Game ready", "Jogo pronto"), "");
            this.home.showCard(2, Lang.s("Last session ended unexpectedly", "A última sessão terminou de forma inesperada"), Lang.s("The game did not exit normally. Details has what Android recorded; Options > Diagnostics can send a report.", "O jogo não saiu normalmente. Detalhes mostra o que o Android registrou; Opções > Diagnóstico pode enviar um relatório."), false);
            return;
        }
        this.home.hideCard();
        countFiles();
        HomeScreen homeScreen2 = this.home;
        String s3 = Lang.s("Game ready", "Jogo pronto");
        if (this.fileCount >= 0) {
            str = String.format(Locale.US, Lang.s("Nintendo Switch • %d files • %.1f GB", "Nintendo Switch • %d arquivos • %.1f GB"), Long.valueOf(this.fileCount), Double.valueOf(this.fileBytes / 1.073741824E9d));
        } else {
            str = "Nintendo Switch";
        }
        homeScreen2.showReady(s3, str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: importFinished, reason: merged with bridge method [inline-methods] */
    public void m14xb483b518(ImportJob importJob) {
        String str;
        String str2;
        if (importJob.error != null) {
            if (importJob.cancelled) {
                str = "Import cancelled";
                str2 = "Importação cancelada";
            } else {
                str = "Import failed";
                str2 = "Falha na importação";
            }
            DsDialog.alert(this, Lang.s(str, str2), importJob.error, null);
        } else if (importJob.result != null) {
            ZipImporter.Result result = importJob.result;
            say(String.format(Locale.US, Lang.s("Import done: %d files (%d copied, %d already there) in %.0f s", "Importação concluída: %d arquivos (%d copiados, %d já existiam) em %.0f s"), Integer.valueOf(result.files), Integer.valueOf(result.copied), Integer.valueOf(result.skipped), Double.valueOf(importJob.seconds)));
        }
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void importPack() {
        if (importing()) {
            DsDialog.confirm(this, Lang.s("Cancel the import?", "Cancelar a importação?"), Lang.s("The files already copied are kept; the next import continues from them.", "Os arquivos já copiados são mantidos; a próxima importação continua deles."), Lang.s("Cancel the import", "Cancelar a importação"), Lang.s("Keep going", "Continuar"), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    LauncherActivity.lambda$importPack$2();
                }
            });
            return;
        }
        DsDialog.confirm(this, Lang.s("Choose a file", "Escolher um arquivo"), Lang.s("Choose Castlevania-data.zip, made from your own copy of the game (it is usually in Downloads).", "Escolha o Castlevania-data.zip, feito da sua própria cópia do jogo (costuma estar em Downloads).") + "\n\n" + Lang.s("The next screen is Android's own file chooser.", "A próxima tela é o seletor de arquivos do próprio Android."), Lang.s("Continue", "Continuar"), Lang.s("Cancel", "Cancelar"), new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                LauncherActivity.this.m13xf4f7d637();
            }
        });
    }

    static /* synthetic */ void lambda$importPack$2() {
        ImportJob current = ImportJob.current();
        if (current != null) {
            current.cancel.set(true);
        }
    }

    /* renamed from: lambda$importPack$3$io-github-belmantegu-castlevaniarecomp-LauncherActivity, reason: not valid java name */
    /* synthetic */ void m13xf4f7d637() {
        Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT");
        intent.addCategory("android.intent.category.OPENABLE");
        intent.setType("*/*");
        intent.putExtra("android.intent.extra.MIME_TYPES", new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try {
            startActivityForResult(intent, 1);
        } catch (RuntimeException e) {
            say(Lang.s("No file chooser available: ", "Nenhum seletor de arquivos disponível: ") + e.getMessage());
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i == 4) {
            if (i2 == -1 && intent != null && "import".equals(intent.getStringExtra("action"))) {
                importPack();
                return;
            }
            return;
        }
        if (i != 1 || i2 != -1 || intent == null || intent.getData() == null) {
            return;
        }
        ImportJob.start(getContentResolver(), intent.getData(), AppFiles.dataDir(this));
        this.ui.removeCallbacks(this.tick);
        this.ui.post(this.tick);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showDetails() {
        String s;
        String str;
        String str2;
        String s2;
        ArrayList arrayList = new ArrayList();
        int gameState = gameState();
        File dataDir = AppFiles.dataDir(this);
        if (gameState != 0) {
            if (gameState == 2) {
                s2 = Lang.s("Game data not found", "Dados do jogo não encontrados");
            } else {
                s2 = Lang.s("Game data incomplete", "Dados do jogo incompletos");
            }
            String str3 = gameState == 2 ? "foldersearch" : "warn";
            String s3 = Lang.s("Found", "Encontrado");
            String s4 = Lang.s("Missing", "Ausente");
            HomeDetails.Section row = new HomeDetails.Section(Lang.s("Game data", "Dados do jogo")).row("analysis/main.bin", AppFiles.hasAnalysis(this) ? s3 : s4);
            if (!AppFiles.hasRomfs(this)) {
                s3 = s4;
            }
            arrayList.add(row.row("extract/romfs/Data", s3));
            arrayList.add(new HomeDetails.Section(Lang.s("Game folder", "Pasta do jogo")).path(dataDir.getAbsolutePath()));
            arrayList.add(new HomeDetails.Section(Lang.s("How to fix it", "Como resolver")).text(Lang.s("Import Castlevania-data.zip with Game files: it is read from the file and goes to the folder above; no permission is needed. The .zip comes from your own copy of the game (docs/nvn/CASTLEVANIA.md of the project).", "Importe o Castlevania-data.zip em Arquivos: ele é lido do arquivo e vai para a pasta acima; não precisa de permissão. O .zip vem da sua própria cópia do jogo (docs/nvn/CASTLEVANIA.md do projeto).")));
            str = str3;
            str2 = s2;
        } else {
            if (this.driverNotice != null) {
                s = Lang.s("Driver notice", "Aviso do driver");
                arrayList.add(new HomeDetails.Section(Lang.s("Notice", "Aviso")).text(this.driverNotice));
                arrayList.add(new HomeDetails.Section(Lang.s("Active driver", "Driver ativo")).row("Driver", DriverStore.activeName(this)));
            } else {
                s = Lang.s("Last session ended unexpectedly", "A última sessão terminou de forma inesperada");
                arrayList.add(new HomeDetails.Section(Lang.s("What Android recorded", "O que o Android registrou")).text(Diagnostics.exits(this)));
                arrayList.add(new HomeDetails.Section(Lang.s("Game folder", "Pasta do jogo")).path(dataDir.getAbsolutePath()));
            }
            str = "warn";
            str2 = s;
        }
        DsKit dsKit = this.ds;
        HomeDetails.show(this, dsKit, str, dsKit.theme.warn, str2, arrayList, new HomeDetails.Copied() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherActivity$$ExternalSyntheticLambda1
            @Override // io.github.belmantegu.ds.android.HomeDetails.Copied
            public final void done() {
                LauncherActivity.this.m15xa954d3c5();
            }
        });
    }

    /* renamed from: lambda$showDetails$4$io-github-belmantegu-castlevaniarecomp-LauncherActivity, reason: not valid java name */
    /* synthetic */ void m15xa954d3c5() {
        say(Lang.s("Path copied", "Caminho copiado"));
    }

    private void startGame() {
        if (gameReady()) {
            String prepareLaunch = DriverStore.prepareLaunch(this);
            if (prepareLaunch != null) {
                this.driverNotice = prepareLaunch;
                say(prepareLaunch);
            }
            startActivity(new Intent(this, (Class<?>) GameActivity.class));
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unused) {
            return "";
        }
    }
}
