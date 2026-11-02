package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import io.github.belmantegu.dsold.android.Ds;
import io.github.belmantegu.dsold.android.DsKit;
import io.github.belmantegu.dsold.android.MenuSheet;
import io.github.belmantegu.dsold.core.MenuEntry;
import io.github.belmantegu.dsold.core.MenuSheetSpec;
import java.util.ArrayList;

/* loaded from: classes.dex */
public class MenuActivity extends Activity {
    static final String ACTION_CLOSE = "close";
    static final String ACTION_HOME = "home";
    private static final int CLOSE = 4;
    private static final int EDIT = 2;
    private static final int HOME = 3;
    private static final int OPTIONS = 1;
    static final String RESULT_ACTION = "action";
    private static final int RESUME = 0;
    private DsKit ds;
    private FrameLayout root;
    private int selected;
    private MenuSheet sheet;

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        Settings.applyLanguage(this);
        this.ds = Ds.kit(this);
        FrameLayout frameLayout = new FrameLayout(this);
        this.root = frameLayout;
        frameLayout.setBackgroundColor(this.ds.theme.bg);
        new LauncherBackground(this).addTo(this.root);
        setContentView(this.root);
        Ds.hideSystemBars(this.root);
        build();
    }

    private int fpsMode() {
        String app = AppFiles.getApp(this, "fps_mode");
        if (app == null) {
            return 0;
        }
        try {
            return Math.max(0, Math.min(2, Integer.parseInt(app)));
        } catch (NumberFormatException unused) {
            return 0;
        }
    }

    private String fpsName(int i) {
        String str;
        String str2;
        if (i == 0) {
            str = "off";
            str2 = "desligado";
        } else if (i == 1) {
            str = "simple";
            str2 = "simples";
        } else {
            str = "full";
            str2 = "completo";
        }
        return Lang.s(str, str2);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unused) {
            return "";
        }
    }

    private void build() {
        MenuSheet menuSheet = this.sheet;
        if (menuSheet != null) {
            this.root.removeView(menuSheet);
        }
        ArrayList arrayList = new ArrayList();
        arrayList.add(new MenuEntry("resume", "play", Lang.s("Resume", "Retomar")));
        arrayList.add(new MenuEntry("options", "sliders", Lang.s("Options", "Opções")));
        arrayList.add(new MenuEntry("edit", "pad", Lang.s("Edit the buttons", "Editar os botões")));
        arrayList.add(new MenuEntry(ACTION_HOME, "back", Lang.s("Back to the home screen", "Voltar à tela inicial")));
        arrayList.add(new MenuEntry(ACTION_CLOSE, "logout", Lang.s("Close the app", "Fechar o aplicativo")));
        MenuSheet menuSheet2 = new MenuSheet(this, this.ds, new MenuSheetSpec(Lang.s("Paused", "Pausado"), "Castlevania: Belmont's Curse", arrayList, Lang.s("Version ", "Versão ") + versionName(), Lang.s("Game paused", "Jogo em pausa")), new MenuSheet.Listener() { // from class: io.github.belmantegu.castlevaniarecomp.MenuActivity.1
            @Override // io.github.belmantegu.dsold.android.MenuSheet.Listener
            public void onEntry(int i) {
                MenuActivity.this.choose(i);
            }

            @Override // io.github.belmantegu.dsold.android.MenuSheet.Listener
            public void onOutside() {
                MenuActivity.this.finish();
            }
        });
        this.sheet = menuSheet2;
        this.root.addView(menuSheet2, new FrameLayout.LayoutParams(-1, -1));
        MenuSheet menuSheet3 = this.sheet;
        menuSheet3.move(this.selected - menuSheet3.selected());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void choose(int i) {
        this.selected = i;
        if (i == 1) {
            startActivity(new Intent(this, (Class<?>) OptionsActivity.class));
            return;
        }
        if (i == 2) {
            startActivity(new Intent(this, (Class<?>) LayoutEditorActivity.class));
            return;
        }
        if (i == 3) {
            setResult(-1, new Intent().putExtra(RESULT_ACTION, ACTION_HOME));
            finish();
        } else if (i == 4) {
            setResult(-1, new Intent().putExtra(RESULT_ACTION, ACTION_CLOSE));
            finish();
        } else {
            finish();
        }
    }

    @Override // android.app.Activity, android.view.KeyEvent.Callback
    public boolean onKeyDown(int i, KeyEvent keyEvent) {
        if (i != 4) {
            if (i != 23 && i != 62 && i != 66) {
                if (i != 108 && i != 111) {
                    if (i == 19) {
                        this.sheet.move(-1);
                        return true;
                    }
                    if (i == 20) {
                        this.sheet.move(1);
                        return true;
                    }
                    if (i != 96) {
                        if (i != 97) {
                            return super.onKeyDown(i, keyEvent);
                        }
                    }
                }
            }
            choose(this.sheet.selected());
            return true;
        }
        finish();
        return true;
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        Settings.applyLanguage(this);
        if (this.sheet != null) {
            build();
        }
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            Ds.hideSystemBars(getWindow().getDecorView());
        }
    }
}
