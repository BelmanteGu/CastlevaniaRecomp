package io.github.belmantegu.castlevaniarecomp;

import android.app.NativeActivity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import io.github.belmantegu.castlevaniarecomp.ControlsView;

/* loaded from: classes.dex */
public class GameActivity extends NativeActivity {
    private static final int REQ_MENU = 71;
    private static final String TAG = "castlevania";
    private boolean attached;
    private ControlsView controls;
    private FpsOverlay fps;
    private String layoutText;
    private boolean menuOpen;
    private boolean nativeControls;
    private FrameLayout overlay;
    private final Handler stableTimer = new Handler(Looper.getMainLooper());
    private long started;

    static native float[] nativeFrameStats();

    static native float[] nativeLayout();

    static native void nativeSetJavaControls(boolean z);

    static native boolean nativeSetLayout(float[] fArr);

    static native float[] nativeState();

    static {
        System.loadLibrary(TAG);
    }

    @Override // android.app.NativeActivity, android.app.Activity
    protected void onCreate(Bundle bundle) {
        if (SignatureGuard.blockIfInvalid(this)) {
            finish();
            android.os.Process.killProcess(android.os.Process.myPid());
            return;
        }
        Settings.applyLanguage(this);
        this.nativeControls = nativeControls();
        Diagnostics.sessionBegin(this);
        this.layoutText = AppFiles.getApp(this, "layout");
        this.started = System.currentTimeMillis();
        this.stableTimer.postDelayed(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.GameActivity.1
            @Override // java.lang.Runnable
            public void run() {
                DriverStore.markStable(GameActivity.this);
            }
        }, 30000L);
        sendLayout(ControlLayout.parse(this.layoutText));
        super.onCreate(bundle);
        final View decorView = getWindow().getDecorView();
        decorView.post(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.GameActivity.2
            @Override // java.lang.Runnable
            public void run() {
                GameActivity.this.attachOverlay(decorView);
            }
        });
    }

    private boolean nativeControls() {
        GameConfig load = GameConfig.load(AppFiles.configFile(this));
        return "native".equalsIgnoreCase(load.get("controls")) || "native".equalsIgnoreCase(load.get("NX_CONTROLS"));
    }

    private int renderHeight() {
        // The FPS overlay's size line: render_height when set, else the console mode's own (NX_HANDHELD: 720, docked 1080).
        GameConfig cfg = GameConfig.load(AppFiles.configFile(this));
        String mode = cfg.get("NX_HANDHELD");
        int own = (mode == null || mode.isEmpty() || mode.charAt(0) != '0') ? 720 : 1080;
        String str = cfg.get("render_height");
        if (str == null) {
            return own;
        }
        try {
            return Integer.parseInt(str.trim());
        } catch (NumberFormatException unused) {
            return own;
        }
    }

    private void sendLayout(ControlLayout controlLayout) {
        try {
            Log.i(TAG, "layout sent to the runtime: " + nativeSetLayout(controlLayout.toNative()) + " " + controlLayout.serialize());
        } catch (Throwable th) {
            Log.e(TAG, "nativeSetLayout failed, the default layout stays", th);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void attachOverlay(View view) {
        if (this.attached || isFinishing()) {
            return;
        }
        this.attached = true;
        try {
            ControlLayout parse = ControlLayout.parse(this.layoutText);
            this.overlay = new FrameLayout(this);
            ControlsView controlsView = new ControlsView(this, parse, !this.nativeControls, new ControlsView.MenuListener() { // from class: io.github.belmantegu.castlevaniarecomp.GameActivity.3
                @Override // io.github.belmantegu.castlevaniarecomp.ControlsView.MenuListener
                public void onMenuPressed() {
                    GameActivity.this.openMenu();
                }
            });
            this.controls = controlsView;
            this.overlay.addView(controlsView, new FrameLayout.LayoutParams(-1, -1));
            FpsOverlay fpsOverlay = new FpsOverlay(this, renderHeight());
            this.fps = fpsOverlay;
            this.overlay.addView(fpsOverlay, fpsParams());
            this.fps.setMode(fpsMode());
            WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(-1, -1, 1000, 16778008, -3);
            layoutParams.token = view.getWindowToken();
            layoutParams.layoutInDisplayCutoutMode = 1;
            layoutParams.setTitle("castlevania-overlay");
            getWindowManager().addView(this.overlay, layoutParams);
            if (!this.nativeControls) {
                float[] nativeLayout = nativeLayout();
                if (nativeLayout == null || nativeLayout.length < 5 || ((int) nativeLayout[4]) <= 0) {
                    Log.w(TAG, "no native layout: the C++ circles stay");
                } else {
                    nativeSetJavaControls(true);
                }
            }
            String str = this.nativeControls ? "native" : "java";
            Log.i(TAG, "overlay attached (controls " + str + ", fps mode " + fpsMode() + ")");
        } catch (Throwable th) {
            Log.e(TAG, "overlay failed, the C++ circles stay", th);
            try {
                nativeSetJavaControls(false);
            } catch (Throwable unused) {
            }
        }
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

    private FrameLayout.LayoutParams fpsParams() {
        boolean equals = "1".equals(AppFiles.getApp(this, "fps_pos"));
        float f = getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2, (equals ? 8388613 : 8388611) | 48);
        int max = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        layoutParams.topMargin = Math.round(f * 6.0f);
        if (equals) {
            layoutParams.rightMargin = Math.round(max * 0.12f);
        } else {
            layoutParams.leftMargin = Math.round(max * 0.12f);
        }
        return layoutParams;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openMenu() {
        if (this.menuOpen || isFinishing()) {
            return;
        }
        this.menuOpen = true;
        startActivityForResult(new Intent(this, (Class<?>) MenuActivity.class), REQ_MENU);
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i != REQ_MENU) {
            return;
        }
        this.menuOpen = false;
        String stringExtra = intent == null ? null : intent.getStringExtra("action");
        if ("home".equals(stringExtra)) {
            startActivity(new Intent(this, (Class<?>) LauncherActivity.class).addFlags(603979776));
            finish();
        } else if ("close".equals(stringExtra)) {
            finishAffinity();
        }
    }

    @Override // android.app.NativeActivity, android.app.Activity
    protected void onResume() {
        super.onResume();
        this.menuOpen = false;
        if (!this.attached || this.controls == null) {
            return;
        }
        String app = AppFiles.getApp(this, "layout");
        String str = this.layoutText;
        if (app != null ? !app.equals(str) : str != null) {
            this.layoutText = app;
            ControlLayout parse = ControlLayout.parse(app);
            sendLayout(parse);
            this.controls.setLayout(parse);
        }
        FpsOverlay fpsOverlay = this.fps;
        if (fpsOverlay != null) {
            this.overlay.updateViewLayout(fpsOverlay, fpsParams());
            this.fps.setMode(fpsMode());
        }
    }

    @Override // android.app.NativeActivity, android.app.Activity
    protected void onDestroy() {
        if (System.currentTimeMillis() - this.started > 10000) {
            DriverStore.markStable(this);
        }
        if (isFinishing()) {
            Diagnostics.sessionEnd(this);
        }
        if (this.overlay != null) {
            try {
                getWindowManager().removeViewImmediate(this.overlay);
            } catch (Throwable unused) {
            }
            this.overlay = null;
        }
        this.attached = false;
        super.onDestroy();
    }
}
