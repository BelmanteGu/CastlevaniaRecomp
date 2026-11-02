package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.castlevaniarecomp.ControlLayout;
import io.github.belmantegu.dsold.android.Ds;
import io.github.belmantegu.dsold.android.DsControls;
import io.github.belmantegu.dsold.android.DsHome;
import io.github.belmantegu.dsold.android.DsKit;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.EditorSheet;
import io.github.belmantegu.dsold.core.GameTheme;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;

/* loaded from: classes.dex */
public class LayoutEditorActivity extends Activity {
    private static final int NONE = -1;
    private Bitmap backdrop;
    private DsKit ds;
    private TextView hint;
    private Bitmap knob;
    private float[] knobBox;
    private ControlLayout layout;
    private DsControls.SliderBar opacityBar;
    private LinearLayout plate;
    private DsHome.ActionButton restoreAll;
    private FrameLayout root;
    private DsControls.SliderBar sizeBar;
    private LinearLayout sliders;
    private Surface surface;
    private boolean updating;
    private EditorSheet.Side side = EditorSheet.Side.TOP;
    private int selected = -1;
    private final Bitmap[] art = new Bitmap[12];
    private final float[][] artBox = new float[12][];

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        Settings.applyLanguage(this);
        DsKit kit = Ds.kit(this);
        this.ds = kit;
        GameTheme gameTheme = kit.theme;
        this.layout = AppFiles.loadLayout(this);
        AssetManager assets = getAssets();
        for (int i = 0; i < this.layout.items.length; i++) {
            if (this.layout.items[i].art != null) {
                this.art[i] = bitmap(assets, "controls/" + this.layout.items[i].art + ".png");
                Bitmap bitmap = this.art[i];
                if (bitmap != null) {
                    this.artBox[i] = ControlsView.visualBox(bitmap);
                }
            }
        }
        Bitmap bitmap2 = bitmap(assets, "controls/stick_knob.png");
        this.knob = bitmap2;
        if (bitmap2 != null) {
            this.knobBox = ControlsView.visualBox(bitmap2);
        }
        this.backdrop = bitmap(assets, "launcher/background.jpg");
        FrameLayout frameLayout = new FrameLayout(this) { // from class: io.github.belmantegu.castlevaniarecomp.LayoutEditorActivity.1
            private boolean toSurface;

            @Override // android.view.ViewGroup, android.view.View
            public boolean dispatchTouchEvent(MotionEvent motionEvent) {
                if (motionEvent.getActionMasked() == 0) {
                    this.toSurface = LayoutEditorActivity.this.surface.hitAt(motionEvent.getX(), motionEvent.getY()) != -1;
                }
                if (!this.toSurface) {
                    return super.dispatchTouchEvent(motionEvent);
                }
                boolean dispatchTouchEvent = LayoutEditorActivity.this.surface.dispatchTouchEvent(motionEvent);
                int actionMasked = motionEvent.getActionMasked();
                if (actionMasked == 1 || actionMasked == 3) {
                    this.toSurface = false;
                }
                return dispatchTouchEvent;
            }
        };
        this.root = frameLayout;
        frameLayout.setBackgroundColor(gameTheme.bg);
        Surface surface = new Surface();
        this.surface = surface;
        this.root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout linearLayout = new LinearLayout(this);
        this.plate = linearLayout;
        linearLayout.setOrientation(1);
        this.plate.setClickable(true);
        this.plate.setBackground(this.ds.rounded(gameTheme.side, gameTheme.rLg));
        this.plate.setPadding(this.ds.sp(1.5f), this.ds.sp(1.0f), this.ds.sp(1.5f), this.ds.sp(1.0f));
        TextView text = this.ds.text("", 1.5f, gameTheme.dim, this.ds.ui);
        this.hint = text;
        text.setGravity(17);
        this.plate.addView(this.hint, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout linearLayout2 = new LinearLayout(this);
        this.sliders = linearLayout2;
        linearLayout2.setOrientation(1);
        this.sizeBar = slider(this.sliders, Lang.s("Size", "Tamanho"), 150);
        this.opacityBar = slider(this.sliders, Lang.s("Opacity", "Opacidade"), 90);
        this.plate.addView(this.sliders, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.addView(button(Lang.s("Restore", "Restaurar"), "reset", false, new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.LayoutEditorActivity$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                LayoutEditorActivity.this.m31x11c56a28(view);
            }
        }));
        DsHome.ActionButton button = button(Lang.s("All", "Tudo"), "reset", false, new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.LayoutEditorActivity$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                LayoutEditorActivity.this.m32xcc3b0aa9(view);
            }
        });
        this.restoreAll = button;
        linearLayout3.addView(button);
        linearLayout3.addView(button(Lang.s("Cancel", "Cancelar"), "close", false, new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.LayoutEditorActivity$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                LayoutEditorActivity.this.m33x86b0ab2a(view);
            }
        }));
        linearLayout3.addView(button(Lang.s("Save", "Salvar"), "check", true, new View.OnClickListener() { // from class: io.github.belmantegu.castlevaniarecomp.LayoutEditorActivity$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                LayoutEditorActivity.this.m34x41264bab(view);
            }
        }));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = this.ds.sp(0.5f);
        this.plate.addView(linearLayout3, layoutParams);
        this.root.addView(this.plate, new FrameLayout.LayoutParams(this.ds.px(46.0f), -2, 8388659));
        this.root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: io.github.belmantegu.castlevaniarecomp.LayoutEditorActivity$$ExternalSyntheticLambda4
            @Override // android.view.View.OnLayoutChangeListener
            public final void onLayoutChange(View view, int i2, int i3, int i4, int i5, int i6, int i7, int i8, int i9) {
                LayoutEditorActivity.this.m35xfb9bec2c(view, i2, i3, i4, i5, i6, i7, i8, i9);
            }
        });
        setContentView(this.root);
        Ds.hideSystemBars(this.root);
        refresh();
    }

    /* renamed from: lambda$onCreate$0$io-github-belmantegu-castlevaniarecomp-LayoutEditorActivity, reason: not valid java name */
    /* synthetic */ void m31x11c56a28(View view) {
        if (this.selected != -1) {
            ControlLayout controlLayout = this.layout;
            controlLayout.resetItem(controlLayout.items[this.selected]);
        } else {
            this.layout.resetAll();
        }
        refresh();
    }

    /* renamed from: lambda$onCreate$1$io-github-belmantegu-castlevaniarecomp-LayoutEditorActivity, reason: not valid java name */
    /* synthetic */ void m32xcc3b0aa9(View view) {
        this.layout.resetAll();
        refresh();
    }

    /* renamed from: lambda$onCreate$2$io-github-belmantegu-castlevaniarecomp-LayoutEditorActivity, reason: not valid java name */
    /* synthetic */ void m33x86b0ab2a(View view) {
        finish();
    }

    /* renamed from: lambda$onCreate$3$io-github-belmantegu-castlevaniarecomp-LayoutEditorActivity, reason: not valid java name */
    /* synthetic */ void m34x41264bab(View view) {
        save();
    }

    /* renamed from: lambda$onCreate$4$io-github-belmantegu-castlevaniarecomp-LayoutEditorActivity, reason: not valid java name */
    /* synthetic */ void m35xfb9bec2c(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
        placePlate();
    }

    private static Bitmap bitmap(AssetManager assetManager, String str) {
        try {
            InputStream open = assetManager.open(str);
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

    private DsControls.SliderBar slider(LinearLayout linearLayout, String str, int i) {
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setGravity(16);
        DsKit dsKit = this.ds;
        TextView text = dsKit.text(str, 1.5f, dsKit.theme.dim, this.ds.ui);
        text.setMinWidth(this.ds.px(9.0f));
        linearLayout2.addView(text);
        final DsControls.SliderBar sliderBar = new DsControls.SliderBar(this.ds);
        sliderBar.setMax(i);
        sliderBar.setListener(new DsControls.SliderBar.Listener() { // from class: io.github.belmantegu.castlevaniarecomp.LayoutEditorActivity$$ExternalSyntheticLambda5
            @Override // io.github.belmantegu.dsold.android.DsControls.SliderBar.Listener
            public final void changed(int i2, boolean z) {
                LayoutEditorActivity.this.m36x2b842a93(sliderBar, i2, z);
            }
        });
        linearLayout2.addView(sliderBar, new LinearLayout.LayoutParams(0, this.ds.touch(), 1.0f));
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
        return sliderBar;
    }

    /* renamed from: lambda$slider$5$io-github-belmantegu-castlevaniarecomp-LayoutEditorActivity, reason: not valid java name */
    /* synthetic */ void m36x2b842a93(DsControls.SliderBar sliderBar, int i, boolean z) {
        if (!z || this.updating || this.selected == -1) {
            return;
        }
        ControlLayout.Item item = this.layout.items[this.selected];
        if (sliderBar == this.sizeBar) {
            item.size = (i + 50) / 100.0f;
        } else {
            item.opacity = (i + 10) / 100.0f;
        }
        this.layout.clampItem(item, this.surface.aspect());
        placePlate();
        this.surface.invalidate();
    }

    private DsHome.ActionButton button(String str, String str2, boolean z, View.OnClickListener onClickListener) {
        DsHome.ActionButton actionButton = new DsHome.ActionButton(this.ds, DsSize.S, str2, str, z);
        actionButton.setOnClickListener(onClickListener);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, this.ds.hit(DsSize.S), 1.0f);
        layoutParams.leftMargin = this.ds.sp(0.5f);
        layoutParams.rightMargin = this.ds.sp(0.5f);
        actionButton.setLayoutParams(layoutParams);
        return actionButton;
    }

    private void save() {
        AppFiles.saveLayout(this, this.layout);
        finish();
    }

    @Override // android.app.Activity, android.view.KeyEvent.Callback
    public boolean onKeyDown(int i, KeyEvent keyEvent) {
        if (i == 97 || i == 111 || i == 4) {
            finish();
            return true;
        }
        return super.onKeyDown(i, keyEvent);
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            Ds.hideSystemBars(getWindow().getDecorView());
        }
    }

    private String nameOf(int i) {
        ControlLayout.Item item = this.layout.items[i];
        return Lang.portuguese() ? item.pt : item.en;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refresh() {
        this.updating = true;
        boolean z = this.selected != -1;
        this.sliders.setVisibility(z ? 0 : 8);
        this.restoreAll.setVisibility(z ? 0 : 8);
        if (z) {
            ControlLayout.Item item = this.layout.items[this.selected];
            this.sizeBar.setProgress(Math.max(0, Math.min(150, Math.round(item.size * 100.0f) - 50)));
            this.opacityBar.setProgress(Math.max(0, Math.min(90, Math.round(item.opacity * 100.0f) - 10)));
        }
        this.hint.setText(z ? nameOf(this.selected) : Lang.s("Tap a control to select it, drag to move it", "Toque num controle para selecionar, arraste para mover"));
        this.hint.setTextColor(z ? this.ds.theme.accent : this.ds.theme.dim);
        this.updating = false;
        placePlate();
        this.surface.invalidate();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void placePlate() {
        int width = this.root.getWidth();
        int height = this.root.getHeight();
        if (width == 0 || height == 0) {
            return;
        }
        int px = this.ds.px(46.0f);
        int i = 0;
        this.plate.measure(View.MeasureSpec.makeMeasureSpec(px, 1073741824), View.MeasureSpec.makeMeasureSpec(0, 0));
        float sp = this.ds.sp(1.5f);
        ArrayList arrayList = new ArrayList();
        ControlLayout.Item[] itemArr = this.layout.items;
        int length = itemArr.length;
        while (i < length) {
            ControlLayout.Item item = itemArr[i];
            float f = height;
            float radius = this.layout.radius(item) * f * 1.2f;
            float f2 = width;
            arrayList.add(new EditorSheet.Rect(((item.x * f2) - radius) - sp, ((item.y * f) - radius) - sp, (item.x * f2) + radius + sp, (item.y * f) + radius + sp));
            i++;
            itemArr = itemArr;
        }
        EditorSheet.Placement place = EditorSheet.place(width, height, px, this.plate.getMeasuredHeight(), this.ds.sp(1.5f), arrayList, this.selected, this.side);
        this.side = place.side;
        FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.plate.getLayoutParams();
        int round = Math.round(place.x);
        int round2 = Math.round(place.y);
        if (layoutParams.leftMargin == round && layoutParams.topMargin == round2) {
            return;
        }
        layoutParams.leftMargin = round;
        layoutParams.topMargin = round2;
        this.plate.setLayoutParams(layoutParams);
    }

    private final class Surface extends View {
        private final Paint disc;
        private boolean dragging;
        private float grabX;
        private float grabY;
        private final Paint mark;
        private final Paint p;
        private final Paint ring;
        private float startX;
        private float startY;
        private int touched;

        Surface() {
            super(LayoutEditorActivity.this);
            this.p = new Paint(3);
            Paint paint = new Paint(1);
            this.mark = paint;
            this.disc = new Paint(1);
            this.ring = new Paint(1);
            this.touched = -1;
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(LayoutEditorActivity.this.ds.theme.accent);
        }

        float aspect() {
            if (getHeight() == 0) {
                return 2.0f;
            }
            return getWidth() / getHeight();
        }

        int hitAt(float f, float f2) {
            if (getWidth() == 0) {
                return -1;
            }
            return hit(f, f2);
        }

        private int alpha(ControlLayout.Item item) {
            return Math.max(110, Math.round(LayoutEditorActivity.this.layout.alpha(item) * 255.0f));
        }

        /* JADX WARN: Removed duplicated region for block: B:13:0x0161  */
        /* JADX WARN: Removed duplicated region for block: B:16:0x0183 A[SYNTHETIC] */
        @Override // android.view.View
        /*
            Code decompiled incorrectly, please refer to instructions dump.
            To view partially-correct add '--show-bad-code' argument
        */
        protected void onDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            canvas.drawColor(LayoutEditorActivity.this.ds.theme.bg);
            if (LayoutEditorActivity.this.backdrop != null) {
                float f3 = width;
                float f4 = height;
                float max = Math.max(f3 / LayoutEditorActivity.this.backdrop.getWidth(), f4 / LayoutEditorActivity.this.backdrop.getHeight());
                float width2 = LayoutEditorActivity.this.backdrop.getWidth() * max;
                float height2 = LayoutEditorActivity.this.backdrop.getHeight() * max;
                canvas.drawBitmap(LayoutEditorActivity.this.backdrop, (Rect) null, new Rect((int) ((f3 - width2) / 2.0f), (int) ((f4 - height2) / 2.0f), (int) ((f3 + width2) / 2.0f), (int) ((f4 + height2) / 2.0f)), this.p);
            }
            canvas.drawColor(GameTheme.withAlpha(LayoutEditorActivity.this.ds.theme.bg, 0.25f));
            for (int i = 0; i < LayoutEditorActivity.this.layout.items.length; i++) {
                ControlLayout.Item item = LayoutEditorActivity.this.layout.items[i];
                float x = item.x * width;
                float y = item.y * height;
                float radius = LayoutEditorActivity.this.layout.radius(item) * height;
                if (item.isMenu()) {
                    ControlsView.drawMenuButton(canvas, LayoutEditorActivity.this.ds, this.disc, this.ring, x, y, radius, Math.max(0.6f, LayoutEditorActivity.this.layout.alpha(item)), false);
                } else if (LayoutEditorActivity.this.art[i] != null) {
                    this.p.setAlpha(alpha(item));
                    drawArt(canvas, LayoutEditorActivity.this.art[i], LayoutEditorActivity.this.artBox[i], x, y, radius, this.p);
                    if (item.isStick() && LayoutEditorActivity.this.knob != null) {
                        drawArt(canvas, LayoutEditorActivity.this.knob, LayoutEditorActivity.this.knobBox, x, y, radius * 0.44117647f, this.p);
                    }
                }
                if (i == LayoutEditorActivity.this.selected) {
                    this.mark.setStrokeWidth(Math.max(3.0f, (LayoutEditorActivity.this.ds.cq * 0.5f) / 2.0f));
                    canvas.drawCircle(x, y, 1.18f * radius, this.mark);
                }
            }
        }

        private void drawArt(Canvas canvas, Bitmap bitmap, float[] fArr, float f, float f2, float f3, Paint paint) {
            float f4 = f3 * 2.0f;
            float width = f4 / bitmap.getWidth();
            float[] fArr2 = ArtGeometry.topLeft(f, f2, new float[]{fArr[0] * width, fArr[1] * width});
            canvas.drawBitmap(bitmap, (Rect) null, new Rect(Math.round(fArr2[0]), Math.round(fArr2[1]), Math.round(fArr2[0] + f4), Math.round(fArr2[1] + f4)), paint);
        }

        private int hit(float f, float f2) {
            int width = getWidth();
            int height = getHeight();
            int i = -1;
            float f3 = Float.MAX_VALUE;
            for (int i2 = 0; i2 < LayoutEditorActivity.this.layout.items.length; i2++) {
                float f4 = height;
                ControlLayout.Item r5 = LayoutEditorActivity.this.layout.items[i2];
                float radius = LayoutEditorActivity.this.layout.radius(r5) * f4 * 1.2f;
                float hypot = (float) Math.hypot(f - (r5.x * width), f2 - (r5.y * f4));
                if (hypot <= radius) {
                    float f5 = hypot / radius;
                    if (f5 < f3) {
                        i = i2;
                        f3 = f5;
                    }
                }
            }
            return i;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            int width = getWidth();
            int height = getHeight();
            float x = motionEvent.getX();
            float y = motionEvent.getY();
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                int hit = hit(x, y);
                this.touched = hit;
                this.dragging = false;
                this.startX = x;
                this.startY = y;
                if (hit != -1) {
                    this.grabX = x - (LayoutEditorActivity.this.layout.items[this.touched].x * width);
                    this.grabY = y - (LayoutEditorActivity.this.layout.items[this.touched].y * height);
                    LayoutEditorActivity.this.selected = this.touched;
                    LayoutEditorActivity.this.refresh();
                }
                return true;
            }
            if (actionMasked == 1) {
                if (this.touched == -1) {
                    LayoutEditorActivity.this.selected = -1;
                    LayoutEditorActivity.this.refresh();
                } else if (this.dragging) {
                    LayoutEditorActivity.this.refresh();
                }
                this.touched = -1;
                return true;
            }
            if (actionMasked != 2) {
                if (actionMasked != 3) {
                    return true;
                }
                this.touched = -1;
                return true;
            }
            if (this.touched == -1) {
                return true;
            }
            if (!this.dragging && Math.hypot(x - this.startX, y - this.startY) > LayoutEditorActivity.this.ds.cq * 0.8f) {
                this.dragging = true;
            }
            if (this.dragging) {
                ControlLayout.Item item = LayoutEditorActivity.this.layout.items[this.touched];
                item.x = (x - this.grabX) / width;
                item.y = (y - this.grabY) / height;
                LayoutEditorActivity.this.layout.clampItem(item, aspect());
                LayoutEditorActivity.this.placePlate();
                invalidate();
            }
            return true;
        }
    }
}
