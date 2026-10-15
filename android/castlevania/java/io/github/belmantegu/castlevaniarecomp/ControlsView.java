package io.github.belmantegu.castlevaniarecomp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.util.Log;
import android.view.Choreographer;
import android.view.View;
import io.github.belmantegu.castlevaniarecomp.ControlLayout;
import io.github.belmantegu.ds.android.Ds;
import io.github.belmantegu.ds.android.DsKit;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

/* loaded from: classes.dex */
final class ControlsView extends View implements Choreographer.FrameCallback {
    private static final float PRESSED_BRIGHT = 1.3f;
    private static final float PRESSED_SCALE = 0.94f;
    private static final String TAG = "castlevania";
    private final Bitmap[] bmp;
    private final float[][] box;
    private final Paint disc;
    private final boolean drawArt;
    private float[] drawn;
    private final DsKit ds;
    private int lastH;
    private int lastW;
    private ControlLayout layout;
    private final MenuListener menu;
    private boolean menuWasDown;
    private List<ControlLayout.Item> nativeItems;
    private final Paint paint;
    private final Paint paintOn;
    private final Paint ring;
    private boolean running;
    private float[] state;
    private Bitmap stickBase;
    private float[] stickBaseBox;
    private Bitmap stickKnob;
    private float[] stickKnobBox;

    interface MenuListener {
        void onMenuPressed();
    }

    ControlsView(Context context, ControlLayout controlLayout, boolean z, MenuListener menuListener) {
        super(context);
        this.paint = new Paint(3);
        Paint paint = new Paint(3);
        this.paintOn = paint;
        this.disc = new Paint(1);
        Paint paint2 = new Paint(1);
        this.ring = paint2;
        this.drawArt = z;
        this.menu = menuListener;
        this.ds = Ds.kit(context);
        this.layout = controlLayout;
        this.nativeItems = controlLayout.nativeItems();
        this.bmp = new Bitmap[controlLayout.items.length];
        this.box = new float[controlLayout.items.length][];
        paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{1.3f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.3f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.3f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f})));
        paint2.setStyle(Paint.Style.STROKE);
        setWillNotDraw(false);
    }

    void setLayout(ControlLayout controlLayout) {
        this.layout = controlLayout;
        this.nativeItems = controlLayout.nativeItems();
        this.lastH = 0;
        this.lastW = 0;
        this.drawn = null;
        if (getWidth() > 0) {
            loadArt(getWidth(), getHeight());
        }
        invalidate();
    }

    private Bitmap load(String str, int i) {
        if (str != null && i >= 2) {
            try {
                InputStream open = getContext().getAssets().open("controls/" + str + ".png");
                try {
                    Bitmap decodeStream = BitmapFactory.decodeStream(open);
                    if (decodeStream == null) {
                        if (open != null) {
                            open.close();
                        }
                        return null;
                    }
                    Bitmap createScaledBitmap = Bitmap.createScaledBitmap(decodeStream, i, i, true);
                    if (createScaledBitmap != decodeStream) {
                        decodeStream.recycle();
                    }
                    if (open != null) {
                        open.close();
                    }
                    return createScaledBitmap;
                } finally {
                }
            } catch (Exception e) {
                Log.w(TAG, "controls art " + str + " missing: " + String.valueOf(e));
            }
        }
        return null;
    }

    static float[] visualBox(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] iArr = new int[width * height];
        bitmap.getPixels(iArr, 0, width, 0, 0, width, height);
        return ArtGeometry.visualBox(iArr, width, height);
    }

    private void loadArt(int i, int i2) {
        this.lastW = i;
        this.lastH = i2;
        if (this.drawArt) {
            int i3 = 0;
            while (true) {
                if (i3 >= this.layout.items.length) {
                    break;
                }
                ControlLayout.Item item = this.layout.items[i3];
                if (item.art != null) {
                    this.bmp[i3] = load(item.art, Math.round(this.layout.radius(item) * 2.0f * i2));
                    float[][] fArr = this.box;
                    Bitmap bitmap = this.bmp[i3];
                    fArr[i3] = bitmap != null ? visualBox(bitmap) : null;
                }
                i3++;
            }
            int indexOf = indexOf("STICK");
            this.stickBase = this.bmp[indexOf];
            this.stickBaseBox = this.box[indexOf];
            ControlLayout controlLayout = this.layout;
            Bitmap load = load("stick_knob", Math.round(controlLayout.radius(controlLayout.byId("STICK")) * 2.0f * 0.44117647f * i2));
            this.stickKnob = load;
            this.stickKnobBox = load != null ? visualBox(load) : null;
        }
    }

    private static void drawCentered(Canvas canvas, Bitmap bitmap, float[] fArr, float f, float f2, Paint paint) {
        if (fArr == null) {
            fArr = new float[]{bitmap.getWidth() / 2.0f, bitmap.getHeight() / 2.0f};
        }
        float[] fArr2 = ArtGeometry.topLeft(f, f2, fArr);
        canvas.drawBitmap(bitmap, fArr2[0], fArr2[1], paint);
    }

    private int indexOf(String str) {
        for (int i = 0; i < this.layout.items.length; i++) {
            if (this.layout.items[i].id.equals(str)) {
                return i;
            }
        }
        return 0;
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        if (i == this.lastW && i2 == this.lastH) {
            return;
        }
        loadArt(i, i2);
        this.drawn = null;
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        this.running = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        this.running = false;
        Choreographer.getInstance().removeFrameCallback(this);
        super.onDetachedFromWindow();
    }

    private int menuIndex() {
        for (int i = 0; i < this.nativeItems.size(); i++) {
            if (this.nativeItems.get(i).isMenu()) {
                return i;
            }
        }
        return -1;
    }

    @Override // android.view.Choreographer.FrameCallback
    public void doFrame(long j) {
        MenuListener menuListener;
        int i;
        if (this.running) {
            float[] nativeState = GameActivity.nativeState();
            if (nativeState != null) {
                int menuIndex = menuIndex();
                boolean z = false;
                if (menuIndex >= 0 && nativeState.length > (i = menuIndex + 7) && nativeState[i] != 0.0f && nativeState[0] != 0.0f) {
                    z = true;
                }
                if (z && !this.menuWasDown && (menuListener = this.menu) != null) {
                    menuListener.onMenuPressed();
                }
                this.menuWasDown = z;
                if (!Arrays.equals(nativeState, this.drawn)) {
                    this.state = nativeState;
                    invalidate();
                }
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        boolean z;
        Bitmap bitmap;
        float[] fArr;
        float[] fArr2 = this.state;
        this.drawn = fArr2;
        if (fArr2 == null || fArr2.length < this.nativeItems.size() + 7) {
            return;
        }
        boolean z2 = false;
        if (fArr2[0] == 0.0f) {
            return;
        }
        int width = getWidth();
        int height = getHeight();
        if (this.drawArt && this.layout.visible) {
            ControlLayout.Item byId = this.layout.byId("STICK");
            Object[] objArr = fArr2[1] != 0.0f;
            float radius = this.layout.radius(byId);
            float f = 0.44117647f * radius;
            float f2 = width;
            float f3 = (objArr != false ? fArr2[2] : byId.x) * f2;
            float f4 = height;
            float f5 = (objArr != false ? fArr2[3] : byId.y) * f4;
            this.paint.setAlpha(Math.round(this.layout.alpha(byId) * 255.0f));
            this.paintOn.setAlpha(Math.round(this.layout.alpha(byId) * 255.0f));
            Bitmap bitmap2 = this.stickBase;
            if (bitmap2 != null) {
                drawCentered(canvas, bitmap2, this.stickBaseBox, f3, f5, this.paint);
            }
            float max = Math.max(1.0f, fArr2[6] * f4);
            float[] fArr3 = this.stickBaseBox;
            float f6 = fArr3 != null ? fArr3[2] : radius * 2.0f * f4;
            float[] fArr4 = this.stickKnobBox;
            float travel = ArtGeometry.travel(f6, fArr4 != null ? fArr4[2] : f * 2.0f * f4);
            if (objArr == true) {
                fArr = ArtGeometry.knob(f3, f5, fArr2[4] * f2, fArr2[5] * f4, max, travel);
                z = true;
            } else {
                z = true;
                fArr = new float[]{f3, f5};
            }
            Bitmap bitmap3 = this.stickKnob;
            if (bitmap3 != null) {
                drawCentered(canvas, bitmap3, this.stickKnobBox, fArr[0], fArr[z ? 1 : 0], objArr != false ? this.paintOn : this.paint);
            }
        } else {
            z = true;
        }
        int i = 0;
        while (i < this.nativeItems.size()) {
            ControlLayout.Item item = this.nativeItems.get(i);
            boolean z3 = fArr2[i + 7] != 0.0f ? z : z2;
            float f7 = item.x * width;
            float f8 = height;
            float f9 = item.y * f8;
            float alpha = this.layout.alpha(item);
            if (item.isMenu()) {
                drawMenuButton(canvas, this.ds, this.disc, this.ring, f7, f9, this.layout.radius(item) * f8, alpha, z3);
            } else if (this.drawArt && (bitmap = this.bmp[indexOf(item.id)]) != null) {
                Paint paint = z3 ? this.paintOn : this.paint;
                paint.setAlpha(Math.round(alpha * 255.0f));
                canvas.save();
                if (z3) {
                    canvas.scale(0.94f, 0.94f, f7, f9);
                }
                drawCentered(canvas, bitmap, this.box[indexOf(item.id)], f7, f9, paint);
                canvas.restore();
            }
            i++;
            z2 = false;
        }
    }

    static void drawMenuButton(Canvas canvas, DsKit dsKit, Paint paint, Paint paint2, float f, float f2, float f3, float f4, boolean z) {
        int round = Math.round(Math.max(0.35f, f4) * 255.0f) << 24;
        paint.setColor((dsKit.theme.surface & 16777215) | round);
        paint2.setColor((dsKit.theme.accent & 16777215) | round);
        paint2.setStyle(Paint.Style.STROKE);
        paint2.setStrokeWidth(Math.max(2.0f, 0.1f * f3));
        if (z) {
            f3 *= 0.94f;
        }
        canvas.drawCircle(f, f2, f3, paint);
        canvas.drawCircle(f, f2, f3 - (paint2.getStrokeWidth() / 2.0f), paint2);
        dsKit.drawIcon(canvas, "sliders", round | (dsKit.theme.accent & 16777215), f, f2, f3 * 1.15f);
    }
}
