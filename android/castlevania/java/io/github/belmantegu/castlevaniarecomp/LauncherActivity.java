package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;

import io.github.belmantegu.ds.android.DsConfig;
import io.github.belmantegu.ds.android.DsDialog;
import io.github.belmantegu.ds.android.DsKit;
import io.github.belmantegu.ds.android.HomeScreen;
import io.github.belmantegu.ds.android.HomeUi;
import io.github.belmantegu.ds.android.Notice;
import io.github.belmantegu.ds.core.DsMetrics;
import io.github.belmantegu.ds.core.GameTheme;
import io.github.belmantegu.ds.core.HomeSpec;

import java.io.File;
import java.util.Locale;

/**
 * The home screen in the family's design system (the split layout of Ultra Street Fighter IV, Diablo III and Shinobi):
 * logo, channels and the state of the game files on the left, Play / Options / Game files / Quit on the right, over the
 * key art. The design system is the shared library (package io.github.belmantegu.ds, copied from the reference); the
 * Castlevania look is only GameTheme.castlevania(). Play starts GameActivity; the import (NSP folder or data .zip) runs
 * in ImportJob and shows its progress in the notice. Options still opens OptionsActivity (the older screens, package
 * dsold, until they move to the new library).
 */
public class LauncherActivity extends Activity {
    private static final int PICK_ZIP = 1, REQUEST_OPTIONS = 4, PICK_FOLDER = 5, REQUEST_CLOUD = 6;
    private static final int READY = 0, NOT_READY = 1, MISSING = 2;
    private static final int ITEM_PLAY = 0, ITEM_OPTIONS = 1, ITEM_FILES = 2, ITEM_QUIT = 3;

    private HomeUi homeUi;
    private HomeScreen home;
    private VideoBackground background;
    private Notice toast;
    private boolean counting;
    private String driverNotice;
    private volatile long fileBytes;
    private String forcedState;
    private int lastStick;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile long fileCount = -1;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            ImportJob current = ImportJob.current();
            if (current != null) {
                if (current.finished && current.acknowledged) return;
                ui.postDelayed(this, 250L);
            }
        }
    };

    private boolean importing() {
        ImportJob current = ImportJob.current();
        return current != null && !current.finished;
    }

    private int gameState() {
        if ("missing".equals(forcedState)) return MISSING;
        if ("notready".equals(forcedState)) return NOT_READY;
        if (forcedState == null && !AppFiles.ready(this)) {
            return (AppFiles.hasAnalysis(this) || AppFiles.hasRomfs(this)) ? NOT_READY : MISSING;
        }
        return READY;
    }

    private boolean gameReady() {
        return gameState() == READY && !importing();
    }

    private boolean abnormal() {
        return "abnormal".equals(forcedState) || Diagnostics.lastEndedAbnormally(this);
    }

    private HomeSpec homeSpec() {
        HomeSpec spec = new HomeSpec();
        spec.kicker = "PROJETO BELMANTE";
        spec.title = "Castlevania";
        spec.subtitle = Lang.s("Native Vulkan · Android", "Vulkan nativo · Android");
        spec.logoAsset = "launcher/logo.png";
        spec.version = Lang.s("Version ", "Versão ") + versionName();
        spec.hintSelect = getString(R.string.ds_hint_select);
        spec.hintBack = getString(R.string.ds_hint_back);
        spec.details = getString(R.string.ds_details);
        spec.menuRight = true;
        spec.item("play", "play", Lang.s("Play", "Jogar"), "")
                .item("options", "sliders-horizontal", Lang.s("Options", "Opções"), "")
                .item("files", "folder-open", Lang.s("Game files", "Arquivos do jogo"), "NSP")
                .item("quit", "log-out", Lang.s("Quit", "Sair"), "");
        return spec;
    }

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (SignatureGuard.blockIfInvalid(this)) {
            finish();
            return;
        }
        AppFiles.migrateLegacy(this);
        Settings.applyLanguage(this);
        getWindow().addFlags(128);
        if ((getApplicationInfo().flags & 2) != 0) {
            forcedState = getIntent().getStringExtra("ui_state");
        }
        DsConfig.install(GameTheme.castlevania(), new DsConfig.Fonts() {
            @Override public Typeface title(android.content.Context c) { return c.getResources().getFont(R.font.anton); }

            @Override public Typeface body(android.content.Context c) { return c.getResources().getFont(R.font.barlow_semi_condensed_semibold); }
        });
        homeUi = new HomeUi(this);
        FrameLayout base = new FrameLayout(this);
        base.setBackgroundColor(homeUi.theme.bg);
        background = new VideoBackground(this, homeUi);
        background.addTo(base, true);
        FrameLayout stage = homeUi.stage(base);
        home = new HomeScreen(homeUi, stage, homeSpec(), new HomeScreen.Listener() {
            @Override public void onItem(int index) { activate(index); }

            @Override public void onDetails() { showDetails(); }

            @Override public void onPrimary() { importPack(); }
        });
        // The channels block (logos and links) is no longer on the home screen (2026-12-03); ChannelsGroup stays for
        // the credits.
        toast = new Notice(DsKit.of(homeUi), homeUi, Notice.Variant.INFO).compact();
        toast.setAlpha(0);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        toastLp.bottomMargin = homeUi.gap.bottom + homeUi.px(DsMetrics.MARGIN);
        base.addView(toast, toastLp);
        setContentView(base);
        hideSystemBars(base);
        home.select(ITEM_PLAY);
        refresh();
    }

    private void hideSystemBars(View v) {
        WindowInsetsController c = v.getWindowInsetsController();
        if (c != null) {
            c.hide(WindowInsets.Type.systemBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    private void activate(int item) {
        switch (item) {
            case ITEM_PLAY:
                if (gameReady()) startGame();
                else if (importing()) say(Lang.s("The import is still running", "A importação ainda está rodando"));
                else say(Lang.s("Import the game's data first: Game files, or Options", "Importe os dados do jogo primeiro: Arquivos ou Opções"));
                break;
            case ITEM_OPTIONS:
                startActivityForResult(new Intent(this, OptionsActivity.class).putExtra("home", true), REQUEST_OPTIONS);
                break;
            case ITEM_FILES:
                importPack();
                break;
            case ITEM_QUIT:
                finishAffinity();
                break;
            default:
                break;
        }
    }

    private void say(String message) {
        toast.set(message, "");
        toast.bringToFront();
        toast.animate().cancel();
        toast.setAlpha(1);
        toast.animate().alpha(0).setStartDelay(1600).setDuration(300).start();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: home.select(home.selected() - 1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: home.select(home.selected() + 1); return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_SPACE:
                activate(home.selected());
                return true;
            case KeyEvent.KEYCODE_BUTTON_X: importPack(); return true;
            case KeyEvent.KEYCODE_BUTTON_Y: showDetails(); return true;
            default: return super.onKeyDown(keyCode, event);
        }
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != 0 && e.getAction() == MotionEvent.ACTION_MOVE) {
            float y = e.getAxisValue(MotionEvent.AXIS_Y), hat = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            int dir = (y < -.6f || hat < -.5f) ? -1 : (y > .6f || hat > .5f) ? 1 : 0;
            if (dir != lastStick && dir != 0) home.select(home.selected() + dir);
            lastStick = dir;
            return true;
        }
        return super.onGenericMotionEvent(e);
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideSystemBars(getWindow().getDecorView());
    }

    @Override
    protected void onResume() {
        super.onResume();
        Settings.applyLanguage(this);
        background.resume();
        String notice = DriverStore.takeNotice(this);
        if (notice != null) driverNotice = notice;
        fileCount = -1L;
        installShadersIfNeeded();
        AchievementIconFiles.ensureAsync(this);  // the achievement icons on the phone (notice + Station-Z)
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    /**
     * The game extracted but this APK's shaders not in spirv/ (an import that stopped at the shaders, an APK update, a
     * data folder copied by hand): install them from the APK now instead of reporting the game incomplete.
     */
    private boolean installShadersIfNeeded() {
        if (forcedState != null || importing() || !AppFiles.hasAnalysis(this) || !AppFiles.hasRomfs(this)) return false;
        if (!ImportJob.shadersMissing(this, AppFiles.dataDir(this))) return false;
        ImportJob.startShaders(this, AppFiles.dataDir(this));
        return true;
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(tick);
        background.pause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        background.release();
        super.onDestroy();
    }

    private void countFiles() {
        if (fileCount >= 0 || counting || !AppFiles.ready(this)) return;
        counting = true;
        final File dataDir = AppFiles.dataDir(this);
        new Thread(() -> {
            long[] tally = new long[2];
            AppFiles.tally(dataDir, tally);
            fileBytes = tally[1];
            fileCount = tally[0];
            counting = false;
            ui.post(this::refresh);
        }, "castlevania-count").start();
    }

    private void refresh() {
        final ImportJob current = ImportJob.current();
        if (current != null && !current.finished) {
            home.setLocked(ITEM_PLAY, Lang.s("Importing…", "Importando…"));
            home.setBar(Notice.Variant.BUSY, Lang.s("Importing the game data…", "Importando os dados do jogo…"), "", null);
            String meta;
            if (current.nsp) {
                meta = String.format(Locale.US, "%s  ·  %.2f / %.2f GB  ·  %s", phaseLabel(current.phase), current.done / 1.073741824E9d,
                        current.total / 1.073741824E9d, shortName(current.currentName));
            } else {
                meta = String.format(Locale.US, "%.2f / %.2f GB  ·  " + Lang.s("file %d of %d", "arquivo %d de %d"), current.done / 1.073741824E9d,
                        current.total / 1.073741824E9d, current.files, current.filesTotal);
            }
            home.setProgress(meta, ((float) current.done) / Math.max(1L, current.total));
            return;
        }
        if (current != null && !current.acknowledged) {
            current.acknowledged = true;
            fileCount = -1L;
            ui.post(() -> importFinished(current));
        }
        int state = gameState();
        home.setLocked(ITEM_PLAY, state != READY ? Lang.s("Import the game", "Importe o jogo") : null);
        String importCaption = Lang.s("Import the game", "Importar o jogo");
        if (state == MISSING) {
            home.setCard("folder-search", Notice.Variant.WARN, Lang.s("Game data not found", "Dados do jogo não encontrados"),
                    Lang.s("Game files: choose the folder with your prod.keys, title.keys and the game's NSPs (base + an update: 1.1.0 or the newer one). The phone extracts the game into the app's own folder.",
                            "Arquivos: escolha a pasta com o seu prod.keys, title.keys e os NSPs do jogo (base + uma atualização: a 1.1.0 ou a mais nova). O aparelho extrai o jogo para a pasta própria do app."),
                    "upload", importCaption);
            return;
        }
        if (state == NOT_READY) {
            String text;
            if (AppFiles.hasAnalysis(this)) {
                text = AppFiles.hasRomfs(this)
                        ? Lang.s("The shaders (spirv/) are missing. Run Game files again: it only adds what is missing.", "Faltam os shaders (spirv/). Rode Arquivos de novo: ela só completa o que falta.")
                        : Lang.s("The extract/romfs/Data folder is missing. Run Game files again: it continues where it stopped.", "Falta a pasta extract/romfs/Data. Rode Arquivos de novo: ela continua de onde parou.");
            } else {
                text = Lang.s("analysis/main.bin is missing. Run Game files again: it continues where it stopped.", "Falta o analysis/main.bin. Rode Arquivos de novo: ela continua de onde parou.");
            }
            home.setCard("triangle-alert", Notice.Variant.WARN, Lang.s("Game data incomplete", "Dados do jogo incompletos"), text, "upload", importCaption);
            return;
        }
        if (driverNotice != null) {
            home.setBar(Notice.Variant.OK, Lang.s("The custom driver did not work; the system driver is in use.", "O driver personalizado não funcionou; o driver do sistema está em uso."),
                    "", Lang.s("Driver notice", "Aviso do driver"));
            return;
        }
        if (false && abnormal()) {  // the "last session ended unexpectedly" notice is off (2026-12-03)
            home.setBar(Notice.Variant.OK, Lang.s("The game did not exit normally. Details has what Android recorded; Options > Diagnostics can send a report.",
                            "O jogo não saiu normalmente. Detalhes mostra o que o Android registrou; Opções > Diagnóstico pode enviar um relatório."),
                    "", Lang.s("Last session ended unexpectedly", "A última sessão terminou de forma inesperada"));
            return;
        }
        countFiles();
        String meta = fileCount >= 0
                ? String.format(Locale.US, Lang.s("Nintendo Switch • %d files • %.1f GB", "Nintendo Switch • %d arquivos • %.1f GB"), fileCount, fileBytes / 1.073741824E9d)
                : "Nintendo Switch";
        home.setBar(Notice.Variant.OK, Lang.s("Game ready", "Jogo pronto"), meta, null);
    }

    private void importFinished(ImportJob job) {
        if (job.error != null) {
            DsDialog.alert(this, job.cancelled ? Lang.s("Import cancelled", "Importação cancelada") : Lang.s("Import failed", "Falha na importação"), job.error, null);
        } else if (job.nsp) {
            say(String.format(Locale.US, Lang.s("Import done in %.0f s: the game is ready", "Importação concluída em %.0f s: o jogo está pronto"), job.seconds));
        } else if (job.result != null) {
            ZipImporter.Result r = job.result;
            say(String.format(Locale.US, Lang.s("Import done: %d files (%d copied, %d already there) in %.0f s", "Importação concluída: %d arquivos (%d copiados, %d já existiam) em %.0f s"),
                    r.files, r.copied, r.skipped, job.seconds));
        }
        refresh();
    }

    private void importPack() {
        if (importing()) {
            DsDialog.confirm(this, Lang.s("Cancel the import?", "Cancelar a importação?"),
                    Lang.s("The files already copied are kept; the next import continues from them.", "Os arquivos já copiados são mantidos; a próxima importação continua deles."),
                    Lang.s("Cancel the import", "Cancelar a importação"), () -> {
                        ImportJob job = ImportJob.current();
                        if (job != null) job.requestCancel();
                    });
            return;
        }
        DsDialog.with(this).icon("upload").title(Lang.s("Import the game", "Importar o jogo")).wide()
                .message(Lang.s("Choose the folder that has your prod.keys and title.keys and the game's NSPs: the base game (0100BA4026E94000) and the update 1.1.0 (0100BA4026E94800). Sub-folders are searched too. The phone reads them where they are and extracts about 3.6 GB into the app's own folder; it takes a few minutes and continues where it stopped if interrupted.",
                        "Escolha a pasta que tem o seu prod.keys e title.keys e os NSPs do jogo: o jogo base (0100BA4026E94000) e a atualização 1.1.0 (0100BA4026E94800). As subpastas também são procuradas. O aparelho lê os arquivos onde estão e extrai cerca de 3,6 GB para a pasta própria do app; leva alguns minutos e continua de onde parou se for interrompido.")
                        + "\n\n" + Lang.s("The next screen is Android's own folder chooser.", "A próxima tela é o seletor de pastas do próprio Android."))
                .button("folder-open", Lang.s("Choose the folder", "Escolher a pasta"), this::pickFolder)
                .button("archive", Lang.s("A data .zip", "Um .zip de dados"), this::pickZip)
                .button("x", Lang.s("Cancel", "Cancelar"), null).show();
    }

    private void pickFolder() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK_FOLDER);
        } catch (RuntimeException e) {
            say(Lang.s("No folder chooser available: ", "Nenhum seletor de pastas disponível: ") + e.getMessage());
        }
    }

    private void pickZip() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try {
            startActivityForResult(intent, PICK_ZIP);
        } catch (RuntimeException e) {
            say(Lang.s("No file chooser available: ", "Nenhum seletor de arquivos disponível: ") + e.getMessage());
        }
    }

    private static String phaseLabel(String phase) {
        if ("scan".equals(phase)) return Lang.s("Reading the NSPs", "Lendo os NSPs");
        if ("exefs".equals(phase)) return Lang.s("Program", "Programa");
        if ("romfs".equals(phase)) return Lang.s("Game files", "Arquivos do jogo");
        if ("shaders".equals(phase)) return Lang.s("Shaders", "Shaders");
        return phase == null ? "" : phase;
    }

    private static String shortName(String name) {
        if (name == null) return "";
        String n = name.substring(name.lastIndexOf('/') + 1);
        return n.length() > 28 ? n.substring(0, 27) + "…" : n;
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQUEST_CLOUD) {
            if (data != null && data.getBooleanExtra(br.com.stationz.cloud.StationCloudGate.EXTRA_RESTORED, false)) mergeAchievements();
            openGame();
            return;
        }
        if (request == REQUEST_OPTIONS) {
            if (result == RESULT_OK && data != null && "import".equals(data.getStringExtra("action"))) importPack();
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == PICK_FOLDER) {
            ImportJob.startNsp(this, data.getData(), AppFiles.dataDir(this));
        } else if (request == PICK_ZIP) {
            ImportJob.start(getContentResolver(), data.getData(), AppFiles.dataDir(this));
        } else {
            return;
        }
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    private void showDetails() {
        GameTheme t = home.theme();
        int state = gameState();
        File dataDir = AppFiles.dataDir(this);
        DsDialog.Builder d;
        if (state != READY) {
            String found = Lang.s("Found", "Encontrado"), missing = Lang.s("Missing", "Ausente");
            d = DsDialog.with(this).icon(state == MISSING ? "folder-search" : "triangle-alert").wide()
                    .title(state == MISSING ? Lang.s("Game data not found", "Dados do jogo não encontrados") : Lang.s("Game data incomplete", "Dados do jogo incompletos"));
            d.row("analysis/main.bin", AppFiles.hasAnalysis(this) ? found : missing, AppFiles.hasAnalysis(this) ? t.ok : t.warn);
            d.row("extract/romfs/Data", AppFiles.hasRomfs(this) ? found : missing, AppFiles.hasRomfs(this) ? t.ok : t.warn);
            d.row("spirv/results.tsv", AppFiles.hasShaders(this) ? found : missing, AppFiles.hasShaders(this) ? t.ok : t.warn);
            addPathRow(d, dataDir);
            d.text(Lang.s("Game files: choose the folder with your prod.keys, title.keys and the NSPs of the base game and of update 1.1.0. The phone extracts the game into the folder above (about 3.6 GB); no permission is needed. docs/castlevania/ANDROID.md of the project has the details.",
                    "Arquivos: escolha a pasta com o seu prod.keys, title.keys e os NSPs do jogo base e da atualização 1.1.0. O aparelho extrai o jogo para a pasta acima (cerca de 3,6 GB); não precisa de permissão. docs/castlevania/ANDROID.md do projeto tem os detalhes."));
        } else if (driverNotice != null) {
            d = DsDialog.with(this).icon("triangle-alert").wide().title(Lang.s("Driver notice", "Aviso do driver"));
            d.text(driverNotice);
            d.row(Lang.s("Active driver", "Driver ativo"), DriverStore.activeName(this));
        } else {
            d = DsDialog.with(this).icon("triangle-alert").wide().title(Lang.s("Last session ended unexpectedly", "A última sessão terminou de forma inesperada"));
            d.text(Diagnostics.exits(this));
            addPathRow(d, dataDir);
        }
        d.button("x", getString(R.string.ds_close), null).show();
    }

    private void addPathRow(DsDialog.Builder d, File dataDir) {
        final String path = dataDir.getAbsolutePath();
        d.rowAction(Lang.s("Game folder", "Pasta do jogo"), path, "copy", getString(R.string.ds_copy), () -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("game folder", path));
            say(Lang.s("Path copied", "Caminho copiado"));
        });
    }

    private void startGame() {
        if (installShadersIfNeeded()) {
            say(Lang.s("Installing this version's shaders; press Play again when done", "Instalando os shaders desta versão; aperte Jogar de novo ao terminar"));
            ui.removeCallbacks(tick);
            ui.post(tick);
            return;
        }
        if (gameReady()) {
            String prepared = DriverStore.prepareLaunch(this);
            if (prepared != null) {
                driverNotice = prepared;
                say(prepared);
            }
            // Station-Z first: it asks the cloud before the game reads the save (without the app, a login or a plan
            // it comes straight back), then the game opens from onActivityResult.
            try {
                startActivityForResult(br.com.stationz.cloud.StationCloudGate.intent(this), REQUEST_CLOUD);
            } catch (RuntimeException e) {
                openGame();
            }
        }
    }

    private void openGame() {
        startActivity(new Intent(this, GameActivity.class));
    }

    /**
     * After a cloud save replaced the one on the phone: the achievements unlocked here (stationz_conquistas.txt of the
     * save, in the backup the library made first) are added to the restored ones, the earliest date of each kept, so
     * restoring an older save never locks an achievement again (games/castlevania-full/achievements.cpp).
     */
    private void mergeAchievements() {
        File backup = br.com.stationz.cloud.StationCloud.lastBackup(this);
        if (backup == null) return;
        File state = new File(AppFiles.dataDir(this), "user/save/stationz_conquistas.txt");
        java.util.TreeMap<String, String> dates = new java.util.TreeMap<>();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(state))) {
            for (String line; (line = r.readLine()) != null; ) addDate(line, dates);
        } catch (java.io.IOException ignored) {
        }
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.FileInputStream(backup))) {
            for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if (!e.getName().endsWith("stationz_conquistas.txt")) continue;
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(z, "UTF-8"));
                for (String line; (line = r.readLine()) != null; ) addDate(line, dates);
            }
        } catch (java.io.IOException ignored) {
            return;
        }
        StringBuilder b = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : dates.entrySet()) b.append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(state)) {
            o.write(b.toString().getBytes("UTF-8"));
        } catch (java.io.IOException ignored) {
        }
    }

    /** "id date" (ISO 8601, so the smaller string is the earlier date). */
    private static void addDate(String line, java.util.Map<String, String> dates) {
        String[] p = line.trim().split("\\s+");
        if (p.length < 2) return;
        String old = dates.get(p[0]);
        if (old == null || p[1].compareTo(old) < 0) dates.put(p[0], p[1]);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unused) {
            return "";
        }
    }
}
