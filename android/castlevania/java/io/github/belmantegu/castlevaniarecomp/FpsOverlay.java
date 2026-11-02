package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.View;
import io.github.belmantegu.dsold.android.Ds;
import io.github.belmantegu.dsold.android.DsKit;
import io.github.belmantegu.dsold.core.GameTheme;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Locale;

/* loaded from: classes.dex */
final class FpsOverlay extends View {
    private static final int BARS = 30;
    private static final int GREEN = -8462230;
    private static final int RED = -42428;
    private static final int YELLOW = -12242;
    private float[] bars;
    private final Paint bold;
    private final Paint dim;
    private final Paint fill;
    private double fps;
    private boolean full;
    private int gpuBusy;
    private final Handler handler;
    private final String[] labels;
    private int level;
    private String line1;
    private String line2;
    private int mode;
    private String number;
    private long prevCount;
    private long prevNs;
    private long ramAt;
    private long ramKb;
    private final RectF rect;
    private final int renderH;
    private final Paint row;
    private int rows;
    private boolean running;
    private final int screenH;
    private final int screenW;
    private final Paint small;
    private final GameTheme theme;
    private final Runnable tick;
    private final float u;
    private final String[] values;

    private static int color(int i) {
        if (i == 0) {
            return -8462230;
        }
        return i == 1 ? -12242 : -42428;
    }

    FpsOverlay(Context context, int i) {
        super(context);
        this.handler = new Handler(Looper.getMainLooper());
        this.gpuBusy = -1;
        this.prevCount = -1L;
        this.tick = new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.FpsOverlay.1
            @Override // java.lang.Runnable
            public void run() {
                FpsOverlay.this.update();
                if (FpsOverlay.this.running) {
                    FpsOverlay.this.handler.postDelayed(this, 500L);
                }
            }
        };
        this.number = "…";
        this.labels = new String[4];
        this.values = new String[4];
        this.line1 = "";
        this.line2 = "";
        this.bars = new float[0];
        this.fill = new Paint(1);
        this.rect = new RectF();
        GameTheme theme = Ds.theme();
        this.theme = theme;
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        float max = Math.max(displayMetrics.widthPixels, displayMetrics.heightPixels);
        float min = Math.min(displayMetrics.widthPixels, displayMetrics.heightPixels);
        this.screenW = (int) max;
        this.screenH = (int) min;
        this.renderH = i;
        this.u = Math.min(max / 100.0f, ((min * 19.5f) / 9.0f) / 100.0f);
        Typeface typeface = Ds.kit(context).ui;
        Typeface create = Typeface.create(typeface, 1);
        this.bold = text(create, 1.8f, theme.fg);
        this.dim = text(typeface, 1.5f, theme.dim);
        this.row = text(create, 1.5f, theme.fg);
        this.small = text(typeface, 1.3f, theme.dim);
        setDefaultFocusHighlightEnabled(false);
    }

    private Paint text(Typeface typeface, float f, int i) {
        Paint paint = new Paint(1);
        paint.setTypeface(typeface);
        paint.setTextSize(f * this.u);
        paint.setColor(i);
        return paint;
    }

    void setMode(int i) {
        int max = Math.max(0, Math.min(2, i));
        this.mode = max;
        setVisibility(max == 0 ? 8 : 0);
        this.handler.removeCallbacks(this.tick);
        if (this.mode != 0 && isAttachedToWindow()) {
            this.running = true;
            this.prevCount = -1L;
            this.handler.post(this.tick);
            return;
        }
        this.running = false;
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        int i = this.mode;
        if (i != 0) {
            setMode(i);
        }
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        this.running = false;
        this.handler.removeCallbacks(this.tick);
        super.onDetachedFromWindow();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void update() {
        int i;
        if (this.mode == 0) {
            return;
        }
        try {
            float[] nativeFrameStats = GameActivity.nativeFrameStats();
            if (nativeFrameStats == null || nativeFrameStats.length == 0) {
                return;
            }
            long j = (long) nativeFrameStats[0];
            long nanoTime = System.nanoTime();
            long j2 = this.prevCount;
            if (j2 >= 0) {
                long j3 = this.prevNs;
                if (nanoTime > j3) {
                    this.fps = FpsStats.rate(j2, j, j3, nanoTime);
                }
            }
            this.prevCount = j;
            this.prevNs = nanoTime;
            boolean z = this.full;
            this.full = this.mode == 2;
            this.level = FpsStats.level(this.fps);
            double d = this.fps;
            this.number = d > 0.5d ? String.valueOf(Math.round(d)) : "…";
            if (this.full) {
                double frameMs = FpsStats.frameMs(this.fps);
                long currentTimeMillis = System.currentTimeMillis();
                if (currentTimeMillis - this.ramAt > 2000) {
                    this.ramAt = currentTimeMillis;
                    this.ramKb = Debug.getPss();
                    this.gpuBusy = readGpuBusy();
                }
                double gpuMs = FpsStats.gpuMs(this.gpuBusy, frameMs);
                this.rows = 0;
                addRow("FPS", this.number);
                addRow(Lang.s("Frame", "Quadro"), FpsStats.ms(frameMs) + " ms");
                int min = Math.min(BARS, nativeFrameStats.length - 1);
                this.bars = new float[Math.max(0, min)];
                float f = 0.0f;
                for (int i2 = 0; i2 < min; i2++) {
                    float[] fArr = this.bars;
                    float f2 = nativeFrameStats[(nativeFrameStats.length - min) + i2];
                    fArr[i2] = f2;
                    if (f2 > f) {
                        f = f2;
                    }
                }
                if (f > 0.0f) {
                    addRow(Lang.s("Lowest", "Mínimo"), String.valueOf(Math.round(1000.0d / f)));
                }
                if (gpuMs >= 0.0d) {
                    addRow("GPU", FpsStats.ms(gpuMs) + " ms");
                }
                int i3 = this.renderH;
                int round = (i3 <= 0 || i3 >= (i = this.screenH)) ? this.screenW : Math.round((this.screenW * i3) / i);
                int i4 = this.renderH;
                if (i4 <= 0 || i4 >= this.screenH) {
                    i4 = this.screenH;
                }
                this.line1 = round + "×" + i4 + " → " + this.screenW + "×" + this.screenH + "  ·  RAM " + String.format(Locale.US, "%.1f GB", Double.valueOf(this.ramKb / 1048576.0d));
                StringBuilder sb = new StringBuilder();
                Intent registerReceiver = getContext().registerReceiver(null, new IntentFilter("android.intent.action.BATTERY_CHANGED"));
                if (registerReceiver != null) {
                    int intExtra = registerReceiver.getIntExtra("temperature", -1);
                    int intExtra2 = registerReceiver.getIntExtra("level", -1);
                    if (intExtra > 0) {
                        sb.append(String.format(Locale.US, "%.0f °C", Double.valueOf(intExtra / 10.0d)));
                    }
                    if (intExtra2 >= 0) {
                        sb.append(sb.length() > 0 ? " · " : "");
                        sb.append(intExtra2);
                        sb.append('%');
                    }
                }
                this.line2 = sb.toString();
            }
            boolean z2 = this.full;
            if (z2 != z || z2) {
                requestLayout();
            }
            invalidate();
        } catch (Throwable unused) {
        }
    }

    private void addRow(String str, String str2) {
        String[] strArr = this.labels;
        int i = this.rows;
        strArr[i] = str;
        this.values[i] = str2;
        this.rows = i + 1;
    }

    private static int readGpuBusy() {
        try {
            BufferedReader bufferedReader = new BufferedReader(new FileReader("/sys/class/kgsl/kgsl-3d0/gpubusy"));
            try {
                String[] split = bufferedReader.readLine().trim().split("\\s+");
                long parseLong = Long.parseLong(split[0]);
                long parseLong2 = Long.parseLong(split[1]);
                int min = parseLong2 > 0 ? (int) Math.min(100L, (parseLong * 100) / parseLong2) : -1;
                bufferedReader.close();
                return min;
            } catch (Throwable th) {
                try {
                    bufferedReader.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (IOException | RuntimeException unused) {
            return -1;
        }
    }

    private float padX() {
        return (this.full ? 1.3f : 1.1f) * this.u;
    }

    private float padY() {
        return (this.full ? 0.9f : 0.55f) * this.u;
    }

    private float fullWidth() {
        float f = this.u * 15.0f;
        for (int i = 0; i < this.rows; i++) {
            f = Math.max(f, this.row.measureText(this.labels[i]) + this.row.measureText(this.values[i]) + (this.u * 5.0f));
        }
        return Math.max(Math.max(f, this.small.measureText(this.line1)), this.small.measureText(this.line2)) + (padX() * 2.0f);
    }

    private float simpleWidth() {
        float padX = padX() * 2.0f;
        float f = this.u;
        return padX + (0.9f * f) + (f * 0.8f) + this.bold.measureText(this.number) + (this.u * 0.6f) + this.dim.measureText("fps");
    }

    private float rowHeight() {
        return this.u * 2.5f;
    }

    private float graphHeight() {
        return this.u * 2.8f;
    }

    private float contentHeight() {
        if (!this.full) {
            return this.u * 3.4f;
        }
        float padY = (padY() * 2.0f) + (this.rows * rowHeight()) + (this.u * 0.5f) + graphHeight();
        float f = this.u;
        return padY + (0.6f * f) + (f * 3.0f);
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        setMeasuredDimension(Math.round(this.full ? fullWidth() : simpleWidth()), Math.round(contentHeight()));
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        int i;
        float f;
        double d;
        float contentHeight = contentHeight();
        float f2 = this.theme.rMd * this.u;
        this.fill.setColor(GameTheme.withAlpha(GameTheme.BLACK, 0.55f));
        float f3 = 0.0f;
        this.rect.set(0.0f, 0.0f, getWidth(), contentHeight + 0.0f);
        canvas.drawRoundRect(this.rect, f2, f2, this.fill);
        float f4 = (contentHeight / 2.0f) + 0.0f;
        if (!this.full) {
            float padX = this.rect.left + padX();
            this.fill.setColor(color(this.level));
            float f5 = this.u;
            canvas.drawCircle(((f5 * 0.9f) / 2.0f) + padX, f4, (f5 * 0.9f) / 2.0f, this.fill);
            float f6 = this.u;
            float f7 = padX + (0.9f * f6) + (f6 * 0.8f);
            this.bold.setTextAlign(Paint.Align.LEFT);
            this.dim.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(this.number, f7, DsKit.baseline(this.bold, f4), this.bold);
            canvas.drawText("fps", f7 + this.bold.measureText(this.number) + (this.u * 0.6f), DsKit.baseline(this.dim, f4), this.dim);
            return;
        }
        float padX2 = this.rect.left + padX();
        float padX3 = this.rect.right - padX();
        float padY = padY() + 0.0f;
        int i2 = 0;
        int i3 = 0;
        while (true) {
            i = this.rows;
            if (i3 >= i) {
                break;
            }
            float rowHeight = (rowHeight() * (i3 + 0.5f)) + padY;
            this.dim.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(this.labels[i3], padX2, DsKit.baseline(this.dim, rowHeight), this.dim);
            this.row.setTextAlign(Paint.Align.RIGHT);
            this.row.setColor(i3 == 0 ? color(this.level) : this.theme.fg);
            canvas.drawText(this.values[i3], padX3, DsKit.baseline(this.row, rowHeight), this.row);
            i3++;
        }
        float rowHeight2 = padY + (i * rowHeight()) + (this.u * 0.5f);
        float graphHeight = graphHeight();
        float f8 = padX3 - padX2;
        int min = Math.min(BARS, this.bars.length);
        if (min > 0) {
            float f9 = this.u * 0.15f;
            float f10 = (f8 - (29.0f * f9)) / 30.0f;
            while (i2 < min) {
                float[] fArr = this.bars;
                float f11 = fArr[(fArr.length - min) + i2];
                float max = Math.max(this.u * 0.25f, Math.min(1.0f, f11 / 50.0f) * graphHeight);
                Paint paint = this.fill;
                if (f11 > f3) {
                    f = rowHeight2;
                    d = 1000.0d / f11;
                } else {
                    f = rowHeight2;
                    d = 0.0d;
                }
                paint.setColor(color(FpsStats.level(d)));
                this.fill.setAlpha(215);
                float f12 = (padX3 - ((min - i2) * (f10 + f9))) + f9;
                float f13 = f + graphHeight;
                this.rect.set(f12, f13 - max, f12 + f10, f13);
                canvas.drawRoundRect(this.rect, (this.theme.rSm * this.u) / 2.0f, (this.theme.rSm * this.u) / 2.0f, this.fill);
                i2++;
                rowHeight2 = f;
                f3 = 0.0f;
            }
        }
        float f14 = rowHeight2 + graphHeight + (this.u * 0.6f);
        this.small.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(this.line1, padX2, DsKit.baseline(this.small, ((this.u * 1.5f) / 2.0f) + f14), this.small);
        canvas.drawText(this.line2, padX2, DsKit.baseline(this.small, f14 + (this.u * 1.5f * 1.5f)), this.small);
    }
}
