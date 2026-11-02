package io.github.belmantegu.dsold.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.GameTheme;
import java.util.Locale;

/* loaded from: classes.dex */
public final class DsControls {

    public interface IndexListener {
        void picked(int i);
    }

    private DsControls() {
    }

    private static abstract class Base extends View {
        public final DsKit kit;

        public Base(DsKit dsKit) {
            super(dsKit.context);
            this.kit = dsKit;
            setDefaultFocusHighlightEnabled(false);
        }

        public RectF plate(float f, float f2, float f3) {
            float height = (getHeight() - f3) / 2.0f;
            return new RectF(f, height, f2 + f, f3 + height);
        }
    }

    public static final class Toggle extends Base {
        private boolean on;
        private final Paint paint;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public Toggle(DsKit dsKit) {
            super(dsKit);
            this.paint = new Paint(1);
        }

        public void setOn(boolean z) {
            this.on = z;
            invalidate();
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(this.kit.px(5.4f), this.kit.touch());
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            RectF plate = plate(0.0f, this.kit.px(5.4f), this.kit.px(3.0f));
            this.paint.setColor(this.on ? gameTheme.accent : gameTheme.surface2);
            canvas.drawRoundRect(plate, plate.height() / 2.0f, plate.height() / 2.0f, this.paint);
            float px = this.kit.px(2.3f);
            float px2 = this.kit.px(0.35f);
            this.paint.setColor(this.on ? gameTheme.accentFg : gameTheme.dim);
            canvas.drawCircle(plate.left + (this.on ? (plate.width() - px2) - (px / 2.0f) : (px / 2.0f) + px2), plate.centerY(), px / 2.0f, this.paint);
        }
    }

    public static final class Segmented extends Base {
        private final Paint fill;
        private IndexListener listener;
        private final String[] names;
        private int selected;
        private final Paint text;
        private final float[] widths;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public Segmented(DsKit dsKit, String[] strArr) {
            super(dsKit);
            this.selected = -1;
            this.fill = new Paint(1);
            this.names = strArr;
            this.text = dsKit.textPaint(dsKit.ui, 1.5f, dsKit.theme.dim);
            this.widths = new float[strArr.length];
            for (int i = 0; i < strArr.length; i++) {
                this.widths[i] = this.text.measureText(strArr[i]) + dsKit.px(2.8f);
            }
            setClickable(true);
        }

        public float wantedWidth() {
            float px = this.kit.px(0.6f);
            for (float f : this.widths) {
                px += f + this.kit.px(0.2f);
            }
            return px;
        }

        public void setSelected(int i) {
            this.selected = i;
            invalidate();
        }

        public void setListener(IndexListener indexListener) {
            this.listener = indexListener;
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(Math.round(wantedWidth()), this.kit.touch());
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            RectF plate = plate(0.0f, getWidth(), this.kit.px(3.8f));
            this.fill.setColor(gameTheme.surface);
            canvas.drawRoundRect(plate, this.kit.px(gameTheme.rMd), this.kit.px(gameTheme.rMd), this.fill);
            float px = plate.left + this.kit.px(0.3f);
            this.text.setTextAlign(Paint.Align.CENTER);
            int i = 0;
            while (i < this.names.length) {
                RectF rectF = new RectF(px, plate.top + this.kit.px(0.3f), this.widths[i] + px, plate.bottom - this.kit.px(0.3f));
                if (i == this.selected) {
                    this.fill.setColor(gameTheme.accent);
                    canvas.drawRoundRect(rectF, this.kit.px(gameTheme.rSm), this.kit.px(gameTheme.rSm), this.fill);
                }
                this.text.setColor(i == this.selected ? gameTheme.accentFg : gameTheme.dim);
                canvas.drawText(this.names[i], rectF.centerX(), DsKit.baseline(this.text, rectF.centerY()), this.text);
                px += this.widths[i] + this.kit.px(0.2f);
                i++;
            }
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            if (motionEvent.getActionMasked() == 1 && this.listener != null) {
                float px = this.kit.px(0.3f);
                for (int i = 0; i < this.names.length; i++) {
                    if (motionEvent.getX() < this.widths[i] + px + this.kit.px(0.1f) || i == this.names.length - 1) {
                        performClick();
                        this.listener.picked(i);
                        break;
                    }
                    px += this.widths[i] + this.kit.px(0.2f);
                }
            }
            return super.onTouchEvent(motionEvent);
        }
    }

    public static final class Select extends Base {
        private final Paint fill;
        private final Paint text;
        private String value;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public Select(DsKit dsKit) {
            super(dsKit);
            this.value = "";
            this.fill = new Paint(1);
            this.text = dsKit.textPaint(dsKit.ui, 1.5f, dsKit.theme.fg);
        }

        public void setValue(String str) {
            this.value = str;
            requestLayout();
            invalidate();
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(Math.round(Math.max(this.kit.px(16.0f), (this.kit.px(1.2f) * 2) + this.text.measureText(this.value) + this.kit.px(1.6f) + this.kit.px(2.0f))), this.kit.touch());
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            RectF plate = plate(0.0f, getWidth(), this.kit.px(3.9f));
            this.fill.setColor(gameTheme.surface);
            canvas.drawRoundRect(plate, this.kit.px(gameTheme.rMd), this.kit.px(gameTheme.rMd), this.fill);
            this.text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(this.value, plate.left + this.kit.px(1.2f), DsKit.baseline(this.text, plate.centerY()), this.text);
            this.kit.drawIcon(canvas, "chev", gameTheme.dim, (plate.right - this.kit.px(1.2f)) - (this.kit.px(2.0f) / 2.0f), plate.centerY(), this.kit.px(2.0f));
        }
    }

    public static final class SliderBar extends Base {
        private Listener listener;
        private int max;
        private final Paint paint;
        private int progress;

        public interface Listener {
            void changed(int i, boolean z);
        }

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public SliderBar(DsKit dsKit) {
            super(dsKit);
            this.max = 100;
            this.paint = new Paint(1);
            setClickable(true);
        }

        public void setMax(int i) {
            this.max = Math.max(1, i);
            invalidate();
        }

        public void setProgress(int i) {
            this.progress = Math.max(0, Math.min(this.max, i));
            invalidate();
        }

        public void setListener(Listener listener) {
            this.listener = listener;
        }

        private float inset() {
            return this.kit.px(2.2f) / 2.0f;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            float inset = inset();
            float width = getWidth() - (inset * 2.0f);
            float height = getHeight() / 2.0f;
            float px = this.kit.px(0.9f);
            this.paint.setColor(gameTheme.surface2);
            float f = px / 2.0f;
            float f2 = height - f;
            float f3 = height + f;
            canvas.drawRoundRect(inset, f2, inset + width, f3, px, px, this.paint);
            float f4 = ((width * this.progress) / this.max) + inset;
            this.paint.setColor(gameTheme.accent);
            canvas.drawRoundRect(inset, f2, Math.max(inset + px, f4), f3, px, px, this.paint);
            this.paint.setColor(gameTheme.fg);
            canvas.drawCircle(f4, height, this.kit.px(1.1f), this.paint);
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if (actionMasked != 2) {
                return true;
            }
            float inset = inset();
            int round = Math.round(this.max * Math.max(0.0f, Math.min(1.0f, (motionEvent.getX() - inset) / Math.max(1.0f, getWidth() - (2.0f * inset)))));
            if (round != this.progress) {
                this.progress = round;
                invalidate();
                Listener listener = this.listener;
                if (listener != null) {
                    listener.changed(round, true);
                }
            }
            return true;
        }
    }

    public static final class ChoiceCards extends Base {
        private final Paint fill;
        private final String[] icons;
        private IndexListener listener;
        private final Paint name;
        private final String[] names;
        private final Paint note;
        private final String[] notes;
        private int selected;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public ChoiceCards(DsKit dsKit, String[] strArr, String[] strArr2, String[] strArr3) {
            super(dsKit);
            this.selected = -1;
            this.fill = new Paint(1);
            this.icons = strArr;
            this.names = strArr2;
            this.notes = strArr3;
            this.name = dsKit.textPaint(dsKit.ui, 1.5f, dsKit.theme.fg);
            this.note = dsKit.textPaint(dsKit.ui, 1.3f, dsKit.theme.dim);
            setClickable(true);
        }

        public void setSelected(int i) {
            this.selected = i;
            invalidate();
        }

        public void setNote(int i, String str) {
            this.notes[i] = str;
            invalidate();
        }

        public void setListener(IndexListener indexListener) {
            this.listener = indexListener;
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(View.getDefaultSize(0, i), this.kit.px(8.4f));
        }

        private float cardWidth() {
            float px = this.kit.px(1.0f);
            float width = getWidth();
            String[] strArr = this.names;
            return (width - (px * (strArr.length - 1))) / strArr.length;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            float px = this.kit.px(1.0f);
            float cardWidth = cardWidth();
            float px2 = this.kit.px(1.1f);
            float px3 = this.kit.px(1.0f);
            int i = 0;
            while (i < this.names.length) {
                boolean z = i == this.selected;
                float f = i * (cardWidth + px);
                this.fill.setColor(z ? gameTheme.surface2 : gameTheme.surface);
                float f2 = f + cardWidth;
                int i2 = i;
                canvas.drawRoundRect(f, 0.0f, f2, getHeight(), this.kit.px(gameTheme.rMd), this.kit.px(gameTheme.rMd), this.fill);
                float px4 = this.kit.px(2.4f);
                float f3 = f + px2;
                float f4 = px4 / 2.0f;
                this.kit.drawIcon(canvas, this.icons[i2], z ? gameTheme.accent : gameTheme.dim, f3 + f4, px3 + f4, px4);
                this.name.setTextSize(this.kit.cq * 1.5f);
                float f5 = cardWidth - (px2 * 2.0f);
                DsKit.fit(this.name, this.names[i2], f5);
                this.name.setTextAlign(Paint.Align.LEFT);
                float f6 = px4 + px3;
                canvas.drawText(this.names[i2], f3, DsKit.baseline(this.name, this.kit.px(0.3f) + f6 + this.kit.px(0.95f)), this.name);
                this.note.setTextSize(this.kit.cq * 1.3f);
                DsKit.fit(this.note, this.notes[i2], f5);
                canvas.drawText(this.notes[i2], f3, DsKit.baseline(this.note, f6 + this.kit.px(0.3f) + this.kit.px(1.9f) + this.kit.px(0.3f) + this.kit.px(0.75f)), this.note);
                if (z) {
                    float px5 = this.kit.px(2.0f);
                    float f7 = px5 / 2.0f;
                    float px6 = (f2 - this.kit.px(0.9f)) - f7;
                    float px7 = this.kit.px(0.9f) + f7;
                    this.fill.setColor(gameTheme.accent);
                    canvas.drawCircle(px6, px7, f7, this.fill);
                    this.kit.drawIcon(canvas, "check", gameTheme.accentFg, px6, px7, px5 * 0.62f);
                }
                i = i2 + 1;
            }
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            if (motionEvent.getActionMasked() == 1 && this.listener != null) {
                int x = (int) (motionEvent.getX() / (cardWidth() + this.kit.px(1.0f)));
                performClick();
                this.listener.picked(Math.max(0, Math.min(this.names.length - 1, x)));
            }
            return super.onTouchEvent(motionEvent);
        }
    }

    public static final class GhostButton extends Base {
        private String caption;
        private final Paint fill;
        private final String icon;
        private final Paint text;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public GhostButton(DsKit dsKit, String str) {
            super(dsKit);
            this.caption = "";
            this.fill = new Paint(1);
            this.icon = str;
            this.text = dsKit.textPaint(dsKit.ui, DsSize.S.font, dsKit.theme.fg);
        }

        public void setCaption(String str) {
            this.caption = str;
            requestLayout();
            invalidate();
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(Math.round(Math.max((this.kit.px(DsSize.S.pad) * 2) + (this.icon != null ? this.kit.px(DsSize.S.icon) + this.kit.px(DsSize.S.gap) : 0) + this.text.measureText(this.caption), this.kit.px(11.0f))), this.kit.touch());
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            RectF plate = plate(0.0f, getWidth(), this.kit.px(DsSize.S.h));
            this.fill.setColor(gameTheme.surface);
            canvas.drawRoundRect(plate, this.kit.radius(DsSize.S), this.kit.radius(DsSize.S), this.fill);
            float px = plate.left + this.kit.px(DsSize.S.pad);
            if (this.icon != null) {
                this.kit.drawIcon(canvas, this.icon, gameTheme.dim, px + (this.kit.px(DsSize.S.icon) / 2.0f), plate.centerY(), this.kit.px(DsSize.S.icon));
                px += this.kit.px(DsSize.S.icon) + this.kit.px(DsSize.S.gap);
            }
            this.text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(this.caption, px, DsKit.baseline(this.text, plate.centerY()), this.text);
        }
    }

    public static final class Badge extends Base {
        private final int color;
        private final String icon;
        private final String label;
        private final Paint text;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public Badge(DsKit dsKit, String str, String str2, int i) {
            super(dsKit);
            this.icon = str;
            this.label = dsKit.caps(str2).toUpperCase(Locale.ROOT);
            this.color = i;
            Paint textPaint = dsKit.textPaint(dsKit.ui, 1.15f, i);
            this.text = textPaint;
            textPaint.setLetterSpacing(0.05f);
            setContentDescription(str2);
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(Math.round(this.text.measureText(this.label) + (this.icon != null ? this.kit.px(2.0f) + this.kit.px(0.3f) : 0)) + 1, Math.round(this.kit.px(2.6f)));
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float f;
            if (this.icon != null) {
                this.kit.drawIcon(canvas, this.icon, this.color, this.kit.px(2.0f) / 2.0f, getHeight() / 2.0f, this.kit.px(2.0f));
                f = this.kit.px(2.0f) + this.kit.px(0.3f);
            } else {
                f = 0.0f;
            }
            this.text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(this.label, f, DsKit.baseline(this.text, getHeight() / 2.0f), this.text);
        }
    }

    public static final class IconView extends Base {
        private final int color;
        private final String icon;
        private final float sizeCqw;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public IconView(DsKit dsKit, String str, int i, float f) {
            super(dsKit);
            this.icon = str;
            this.color = i;
            this.sizeCqw = f;
            setImportantForAccessibility(2);
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(this.kit.px(this.sizeCqw), this.kit.px(this.sizeCqw));
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            this.kit.drawIcon(canvas, this.icon, this.color, getWidth() / 2.0f, getHeight() / 2.0f, getWidth());
        }
    }

    public static final class IconButton extends Base {
        private boolean focusLook;
        private final String icon;
        private final Paint paint;

        @Override // io.github.belmantegu.dsold.android.DsControls.Base
        public /* bridge */ /* synthetic */ RectF plate(float f, float f2, float f3) {
            return super.plate(f, f2, f3);
        }

        public IconButton(Context context, DsKit dsKit, String str, String str2) {
            super(dsKit);
            this.paint = new Paint(1);
            this.icon = str;
            setContentDescription(str2);
            setClickable(true);
            setFocusable(true);
        }

        public int side() {
            return Math.max(this.kit.px(4.6f), this.kit.dp(48.0f));
        }

        public void setFocusLook(boolean z) {
            this.focusLook = z;
            invalidate();
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(side(), side());
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            boolean z = this.focusLook || isFocused();
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setColor(z ? gameTheme.surface2 : gameTheme.surface);
            canvas.drawRoundRect(0.0f, 0.0f, getWidth(), getHeight(), this.kit.radius(DsSize.M), this.kit.radius(DsSize.M), this.paint);
            this.kit.drawIcon(canvas, this.icon, z ? gameTheme.accent : gameTheme.fg, getWidth() / 2.0f, getHeight() / 2.0f, Math.max(this.kit.px(2.4f), side() * 0.5f));
            if (z) {
                float max = Math.max(2.0f, this.kit.cq * 0.28f);
                this.paint.setStyle(Paint.Style.STROKE);
                this.paint.setStrokeWidth(max);
                this.paint.setColor(gameTheme.focus);
                float f = max / 2.0f;
                canvas.drawRoundRect(f, f, getWidth() - f, getHeight() - f, this.kit.px(gameTheme.rMd), this.kit.px(gameTheme.rMd), this.paint);
            }
        }

        @Override // android.view.View
        protected void onFocusChanged(boolean z, int i, Rect rect) {
            super.onFocusChanged(z, i, rect);
            invalidate();
        }
    }
}
