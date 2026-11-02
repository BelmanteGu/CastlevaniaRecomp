package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import io.github.belmantegu.dsold.android.Ds;
import io.github.belmantegu.dsold.android.DsHome;
import java.io.IOException;
import java.io.InputStream;

/* loaded from: classes.dex */
final class LauncherBackground {
    private final Activity activity;
    private MediaPlayer player;
    private TextureView video;

    LauncherBackground(Activity activity) {
        this.activity = activity;
    }

    void addTo(FrameLayout frameLayout) {
        try {
            AssetFileDescriptor openFd = this.activity.getAssets().openFd("launcher/bg.mp4");
            if (openFd != null) {
                openFd.close();
            }
            TextureView textureView = new TextureView(this.activity);
            this.video = textureView;
            textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherBackground.1
                @Override // android.view.TextureView.SurfaceTextureListener
                public void onSurfaceTextureUpdated(SurfaceTexture surfaceTexture) {
                }

                @Override // android.view.TextureView.SurfaceTextureListener
                public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int i, int i2) {
                    LauncherBackground.this.startVideo(surfaceTexture);
                }

                @Override // android.view.TextureView.SurfaceTextureListener
                public void onSurfaceTextureSizeChanged(SurfaceTexture surfaceTexture, int i, int i2) {
                    LauncherBackground.this.fitVideo();
                }

                @Override // android.view.TextureView.SurfaceTextureListener
                public boolean onSurfaceTextureDestroyed(SurfaceTexture surfaceTexture) {
                    LauncherBackground.this.stopVideo();
                    return true;
                }
            });
            frameLayout.addView(this.video, new FrameLayout.LayoutParams(-1, -1));
        } catch (IOException unused) {
            Bitmap loadAsset = loadAsset("launcher/background.jpg");
            if (loadAsset != null) {
                ImageView imageView = new ImageView(this.activity);
                imageView.setImageBitmap(loadAsset);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                frameLayout.addView(imageView, new FrameLayout.LayoutParams(-1, -1));
            } else {
                View view = new View(this.activity);
                view.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Ds.theme().bg, Ds.theme().surface, Ds.theme().side}));
                frameLayout.addView(view, new FrameLayout.LayoutParams(-1, -1));
            }
        }
        View view2 = new View(this.activity);
        view2.setBackground(new DsHome.Vignette());
        frameLayout.addView(view2, new FrameLayout.LayoutParams(-1, -1));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startVideo(SurfaceTexture surfaceTexture) {
        try {
            AssetFileDescriptor openFd = this.activity.getAssets().openFd("launcher/bg.mp4");
            try {
                MediaPlayer mediaPlayer = new MediaPlayer();
                this.player = mediaPlayer;
                mediaPlayer.setDataSource(openFd.getFileDescriptor(), openFd.getStartOffset(), openFd.getLength());
                this.player.setSurface(new Surface(surfaceTexture));
                this.player.setLooping(true);
                this.player.setVolume(0.0f, 0.0f);
                this.player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() { // from class: io.github.belmantegu.castlevaniarecomp.LauncherBackground$$ExternalSyntheticLambda0
                    @Override // android.media.MediaPlayer.OnPreparedListener
                    public final void onPrepared(MediaPlayer mediaPlayer2) {
                        LauncherBackground.this.m18xd1f2536e(mediaPlayer2);
                    }
                });
                this.player.prepareAsync();
                if (openFd != null) {
                    openFd.close();
                }
            } catch (Throwable th) {
                if (openFd != null) {
                    try {
                        openFd.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        } catch (IOException | RuntimeException unused) {
            stopVideo();
        }
    }

    /* renamed from: lambda$startVideo$0$io-github-belmantegu-castlevaniarecomp-LauncherBackground, reason: not valid java name */
    /* synthetic */ void m18xd1f2536e(MediaPlayer mediaPlayer) {
        fitVideo();
        mediaPlayer.start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fitVideo() {
        TextureView textureView;
        if (this.player == null || (textureView = this.video) == null || textureView.getWidth() == 0) {
            return;
        }
        float videoWidth = this.player.getVideoWidth();
        float videoHeight = this.player.getVideoHeight();
        if (videoWidth <= 0.0f || videoHeight <= 0.0f) {
            return;
        }
        float width = this.video.getWidth();
        float height = this.video.getHeight();
        float max = Math.max(width / videoWidth, height / videoHeight);
        Matrix matrix = new Matrix();
        matrix.setScale((videoWidth * max) / width, (videoHeight * max) / height, width / 2.0f, height / 2.0f);
        this.video.setTransform(matrix);
    }

    void resume() {
        MediaPlayer mediaPlayer = this.player;
        if (mediaPlayer != null) {
            mediaPlayer.start();
        }
    }

    void pause() {
        MediaPlayer mediaPlayer = this.player;
        if (mediaPlayer == null || !mediaPlayer.isPlaying()) {
            return;
        }
        this.player.pause();
    }

    void stopVideo() {
        MediaPlayer mediaPlayer = this.player;
        if (mediaPlayer != null) {
            mediaPlayer.release();
            this.player = null;
        }
    }

    Bitmap loadAsset(String str) {
        try {
            InputStream open = this.activity.getAssets().open(str);
            try {
                Bitmap decodeStream = BitmapFactory.decodeStream(open);
                if (open != null) {
                    open.close();
                }
                return decodeStream;
            } finally {
            }
        } catch (IOException unused) {
            return null;
        }
    }
}
