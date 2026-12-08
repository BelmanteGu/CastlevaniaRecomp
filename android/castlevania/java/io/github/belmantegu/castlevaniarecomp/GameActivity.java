package io.github.belmantegu.castlevaniarecomp;

import android.app.NativeActivity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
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

    /** "play <id> <file>" while a cutscene is wanted on the phone's player, else null (video_stub.cpp). */
    static native String nativeVideoPoll();

    static native void nativeVideoDone(int id);

    /** The next achievement notice ("id\ttitle\ttext\timage\t1 if 100%"), else null (achievements.cpp). */
    static native String nativeAchievementPoll();

    private AchievementToast achievementToast;
    private boolean achievementPolling = true;

    // The cutscenes: the game's MP4 (copied out by the runtime) played by the phone under the touch controls.
    private FrameLayout videoHolder;
    private MediaPlayer videoPlayer;
    private int videoId;
    private boolean videoPolling;
    private final Runnable videoTick = new Runnable() {
        @Override
        public void run() {
            if (videoPolling) {
                pollVideo();
            }
            pollAchievements();
            if (videoPolling || achievementPolling) {
                stableTimer.postDelayed(this, 150L);
            }
        }
    };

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
            this.achievementToast = new AchievementToast(this);  // over everything, the controls included
            this.overlay.addView(this.achievementToast, new FrameLayout.LayoutParams(-1, -1));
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
            this.videoPolling = true;
            this.stableTimer.post(this.videoTick);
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

    private void pollAchievements() {
        if (!this.achievementPolling || this.achievementToast == null) {
            return;
        }
        try {
            for (String n; (n = nativeAchievementPoll()) != null; ) {
                Log.i(TAG, "achievement notice: " + n.split("\t", 2)[0]);
                this.achievementToast.post(n);
            }
        } catch (Throwable th) {
            this.achievementPolling = false;  // a library without achievements
        }
    }

    private void pollVideo() {
        String req;
        try {
            req = nativeVideoPoll();
        } catch (Throwable th) {
            this.videoPolling = false;  // a library without the phone player
            return;
        }
        if (req == null || !req.startsWith("play ")) {
            if (this.videoHolder != null) {
                Log.i(TAG, "cutscene " + this.videoId + " stopped by the game");
                removeVideo();
            }
            return;
        }
        String[] p = req.split(" ", 3);
        if (p.length < 3) {
            return;
        }
        int id;
        try {
            id = Integer.parseInt(p[1]);
        } catch (NumberFormatException e) {
            return;
        }
        if (id != this.videoId) {
            startVideo(id, p[2]);
        }
    }

    private void startVideo(final int id, final String file) {
        removeVideo();
        this.videoId = id;
        if (this.overlay == null) {
            nativeVideoDone(id);
            return;
        }
        Log.i(TAG, "cutscene " + id + ": " + file);
        final FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundColor(Color.BLACK);
        final TextureView view = new TextureView(this);
        holder.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        this.overlay.addView(holder, 0, new FrameLayout.LayoutParams(-1, -1));
        this.videoHolder = holder;
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                if (videoHolder != holder) {
                    return;
                }
                MediaPlayer mp = new MediaPlayer();
                videoPlayer = mp;
                try {
                    mp.setSurface(new Surface(texture));
                    mp.setDataSource(file);
                    mp.setOnPreparedListener(m -> {
                        fitVideo(holder, view, m.getVideoWidth(), m.getVideoHeight());
                        m.start();
                    });
                    mp.setOnCompletionListener(m -> videoEnded(id));
                    mp.setOnErrorListener((m, what, extra) -> {
                        Log.w(TAG, "cutscene " + id + " failed (" + what + ", " + extra + ")");
                        videoEnded(id);
                        return true;
                    });
                    mp.prepareAsync();
                } catch (Exception e) {
                    Log.w(TAG, "cutscene " + id + " could not start", e);
                    videoEnded(id);
                }
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture texture) {
            }
        });
    }

    private void fitVideo(FrameLayout holder, TextureView view, int vw, int vh) {
        int w = holder.getWidth(), h = holder.getHeight();
        if (vw <= 0 || vh <= 0 || w <= 0 || h <= 0) {
            return;
        }
        float s = Math.min(w / (float) vw, h / (float) vh);
        view.setLayoutParams(new FrameLayout.LayoutParams(Math.round(vw * s), Math.round(vh * s), Gravity.CENTER));
    }

    private void videoEnded(int id) {
        Log.i(TAG, "cutscene " + id + " ended");
        try {
            nativeVideoDone(id);
        } catch (Throwable ignored) {
        }
        if (id == this.videoId) {
            removeVideo();
        }
    }

    private void removeVideo() {
        MediaPlayer mp = this.videoPlayer;
        this.videoPlayer = null;
        if (mp != null) {
            try {
                mp.release();
            } catch (Throwable ignored) {
            }
        }
        if (this.videoHolder != null && this.overlay != null) {
            try {
                this.overlay.removeView(this.videoHolder);
            } catch (Throwable ignored) {
            }
        }
        this.videoHolder = null;
    }

    @Override // android.app.NativeActivity, android.app.Activity
    protected void onPause() {
        MediaPlayer mp = this.videoPlayer;
        if (mp != null) {
            try {
                mp.pause();
            } catch (Throwable ignored) {
            }
        }
        super.onPause();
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
        MediaPlayer mp = this.videoPlayer;
        if (mp != null) {
            try {
                mp.start();
            } catch (Throwable ignored) {
            }
        }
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
        this.videoPolling = false;
        removeVideo();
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
