package io.github.belmantegu.dsold.android;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.GameTheme;

/* loaded from: classes.dex */
public final class DsHome {
    private DsHome() {
    }

    public static final class MenuItem extends View {
        private final boolean center;
        private final Path clip;
        private final Paint fill;
        private final boolean flat;
        private String hint;
        private final String icon;
        private final DsKit kit;
        private final String label;
        private Shader lightShader;
        private boolean locked;
        private String lockedHint;
        private boolean on;
        private final RectF rect;
        private Shader selShader;
        private final DsSize size;
        private final Paint small;
        private final Paint title;

        public MenuItem(DsKit dsKit, String str, String str2, String str3, boolean z, boolean z2) {
            this(dsKit, DsSize.L, str, str2, str3, z, z2);
        }

        public MenuItem(DsKit dsKit, DsSize dsSize, String str, String str2, String str3, boolean z, boolean z2) {
            super(dsKit.context);
            this.fill = new Paint(1);
            this.rect = new RectF();
            this.clip = new Path();
            this.kit = dsKit;
            this.size = dsSize;
            this.icon = str;
            this.label = dsSize == DsSize.L ? dsKit.caps(str2) : str2;
            this.hint = str3 == null ? "" : str3;
            this.flat = z;
            this.center = z2;
            Paint textPaint = dsKit.textPaint(dsSize == DsSize.L ? dsKit.title : boldUi(dsKit), dsSize.font, dsKit.theme.fg);
            this.title = textPaint;
            if (dsSize == DsSize.L) {
                textPaint.setLetterSpacing(dsKit.theme.titleSpacing);
            }
            this.small = dsKit.textPaint(dsKit.ui, 1.3f, dsKit.theme.dim);
            setClickable(true);
            setFocusable(false);
            setContentDescription(str2);
            setDefaultFocusHighlightEnabled(false);
        }

        private static Typeface boldUi(DsKit dsKit) {
            return Typeface.create(dsKit.ui, 1);
        }

        public void setOn(boolean z) {
            this.on = z;
            invalidate();
        }

        public void setLocked(boolean z, String str) {
            this.locked = z;
            this.lockedHint = str;
            setAlpha(z ? 0.8f : 1.0f);
            invalidate();
        }

        public boolean isLocked() {
            return this.locked;
        }

        public int height() {
            return this.kit.hit(this.size);
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            setMeasuredDimension(getDefaultSize(0, i), height());
        }

        @Override // android.view.View
        protected void onSizeChanged(int i, int i2, int i3, int i4) {
            float px = this.kit.px(this.size.h);
            float f = (i2 - px) / 2.0f;
            this.selShader = new LinearGradient(0.0f, 0.0f, i, 0.0f, this.kit.theme.sel, new float[]{0.0f, 0.55f, 1.0f}, Shader.TileMode.CLAMP);
            this.lightShader = new LinearGradient(0.0f, f, 0.0f, f + (px * 0.6f), GameTheme.withAlpha(-1, 0.25f), GameTheme.withAlpha(-1, 0.0f), Shader.TileMode.CLAMP);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            String str;
            float f;
            GameTheme gameTheme = this.kit.theme;
            float width = getWidth();
            float px = this.kit.px(this.size.h);
            float height = (getHeight() - px) / 2.0f;
            float radius = this.kit.radius(this.size);
            this.rect.set(0.0f, height, width, px + height);
            if (this.on) {
                canvas.save();
                this.clip.reset();
                this.clip.addRoundRect(this.rect, radius, radius, Path.Direction.CW);
                canvas.clipPath(this.clip);
                this.fill.setStyle(Paint.Style.FILL);
                this.fill.setColor(-1);
                this.fill.setShader(this.selShader);
                canvas.drawRect(this.rect, this.fill);
                this.fill.setShader(this.lightShader);
                canvas.drawRect(this.rect, this.fill);
                this.fill.setShader(null);
                canvas.restore();
                float max = Math.max(1.5f, this.kit.cq * 0.16f);
                this.fill.setStyle(Paint.Style.STROKE);
                this.fill.setStrokeWidth(max);
                this.fill.setColor(GameTheme.withAlpha(-1, 0.4f));
                float f2 = max / 2.0f;
                canvas.drawRoundRect(this.rect.left + f2, this.rect.top + f2, this.rect.right - f2, this.rect.bottom - f2, radius, radius, this.fill);
                this.fill.setStyle(Paint.Style.FILL);
            } else if (!this.flat) {
                this.fill.setShader(null);
                this.fill.setStyle(Paint.Style.FILL);
                this.fill.setColor(GameTheme.withAlpha(gameTheme.surface, 0.82f));
                canvas.drawRoundRect(this.rect, radius, radius, this.fill);
            }
            int i = this.on ? gameTheme.selFg : gameTheme.fg;
            float px2 = this.kit.px(this.size.pad);
            float px3 = this.kit.px(this.size.icon);
            float px4 = this.kit.px(this.size.gap);
            float centerY = this.rect.centerY();
            boolean z = this.locked;
            if (!z || (str = this.lockedHint) == null) {
                str = this.hint;
            }
            String str2 = str;
            String str3 = z ? "lock" : this.icon;
            this.title.setColor(i);
            this.title.setTextSize(this.size.font * this.kit.cq);
            if (str2.isEmpty()) {
                f = 0.0f;
            } else {
                this.small.setColor(this.on ? gameTheme.selFg : gameTheme.dim);
                f = this.small.measureText(str2) + this.kit.sp(1.0f);
            }
            float f3 = str3 != null ? px3 + px4 : 0.0f;
            DsKit.fit(this.title, this.label, ((width - (px2 * 2.0f)) - f) - f3);
            float measureText = this.center ? ((width - this.title.measureText(this.label)) - f3) / 2.0f : px2;
            if (str3 != null) {
                this.kit.drawIcon(canvas, str3, i, measureText + (px3 / 2.0f), centerY, px3);
                measureText += f3;
            }
            this.title.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(this.label, measureText, DsKit.baseline(this.title, centerY), this.title);
            if (str2.isEmpty()) {
                return;
            }
            this.small.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(str2, width - px2, DsKit.baseline(this.small, centerY), this.small);
        }
    }

    public static final class ActionButton extends View {
        private final Paint fill;
        private boolean focusLook;
        private final String icon;
        private final DsKit kit;
        private final String label;
        private int minWidthPx;
        private final boolean primary;
        private final RectF rect;
        private final DsSize size;
        private final Paint text;

        public ActionButton(DsKit dsKit, DsSize dsSize, String str, String str2, boolean z) {
            super(dsKit.context);
            this.fill = new Paint(1);
            this.rect = new RectF();
            this.kit = dsKit;
            this.size = dsSize;
            this.icon = str;
            this.label = str2;
            this.primary = z;
            this.text = dsKit.textPaint(Typeface.create(dsKit.ui, 1), dsSize.font, z ? dsKit.theme.accentFg : dsKit.theme.fg);
            setClickable(true);
            setFocusable(false);
            setContentDescription(str2);
            setDefaultFocusHighlightEnabled(false);
        }

        public void setFocusLook(boolean z) {
            this.focusLook = z;
            invalidate();
        }

        public int contentWidth() {
            return Math.round((this.kit.px(this.size.pad) * 2) + (this.icon != null ? this.kit.px(this.size.icon) + this.kit.px(this.size.gap) : 0) + this.text.measureText(this.label));
        }

        public void setMinWidthPx(int i) {
            this.minWidthPx = i;
            requestLayout();
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int max = Math.max(Math.max(contentWidth(), this.kit.px(this.size.minW)), this.minWidthPx);
            if (View.MeasureSpec.getMode(i) == 1073741824) {
                max = View.MeasureSpec.getSize(i);
            }
            setMeasuredDimension(max, this.kit.hit(this.size));
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            float px = this.kit.px(this.size.h);
            float height = (getHeight() - px) / 2.0f;
            float radius = this.kit.radius(this.size);
            this.rect.set(0.0f, height, getWidth(), px + height);
            this.fill.setStyle(Paint.Style.FILL);
            this.fill.setColor(this.primary ? gameTheme.accent : gameTheme.surface2);
            canvas.drawRoundRect(this.rect, radius, radius, this.fill);
            int i = this.primary ? gameTheme.accentFg : gameTheme.fg;
            float px2 = this.kit.px(this.size.icon);
            float px3 = this.kit.px(this.size.gap);
            float width = (getWidth() - ((this.icon != null ? px2 + px3 : 0.0f) + this.text.measureText(this.label))) / 2.0f;
            String str = this.icon;
            if (str != null) {
                this.kit.drawIcon(canvas, str, i, width + (px2 / 2.0f), this.rect.centerY(), px2);
                width += px2 + px3;
            }
            this.text.setColor(i);
            this.text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(this.label, width, DsKit.baseline(this.text, this.rect.centerY()), this.text);
            if (this.focusLook) {
                float max = Math.max(2.0f, this.kit.cq * 0.28f);
                this.fill.setStyle(Paint.Style.STROKE);
                this.fill.setStrokeWidth(max);
                this.fill.setColor(gameTheme.focus);
                float f = max / 2.0f;
                canvas.drawRoundRect(this.rect.left + f, this.rect.top + f, this.rect.right - f, this.rect.bottom - f, radius, radius, this.fill);
            }
        }
    }

    public static final class Vignette extends Drawable {
        private final Paint paint = new Paint(1);

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -3;
        }

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int i) {
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float width = bounds.width();
            float height = bounds.height();
            this.paint.setShader(new LinearGradient(0.0f, 0.0f, width, 0.0f, new int[]{GameTheme.withAlpha(GameTheme.BLACK, 0.72f), GameTheme.withAlpha(GameTheme.BLACK, 0.35f), GameTheme.withAlpha(GameTheme.BLACK, 0.0f)}, new float[]{0.0f, 0.38f, 0.62f}, Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, this.paint);
            this.paint.setShader(new LinearGradient(0.0f, height, 0.0f, height * 0.72f, GameTheme.withAlpha(GameTheme.BLACK, 0.69f), GameTheme.withAlpha(GameTheme.BLACK, 0.0f), Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, this.paint);
            this.paint.setShader(null);
        }
    }

    public static LinearLayout pill(DsKit dsKit, float f) {
        LinearLayout linearLayout = new LinearLayout(dsKit.context);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setBackground(dsKit.rounded(GameTheme.withAlpha(dsKit.theme.surface, 0.82f), f));
        linearLayout.setPadding(dsKit.sp(1.5f), dsKit.sp(1.0f), dsKit.sp(1.5f), dsKit.sp(1.0f));
        return linearLayout;
    }

    public static TextView label(DsKit dsKit, String str, float f, int i, boolean z) {
        TextView text = dsKit.text(str, f, i, dsKit.ui);
        if (z) {
            text.setTypeface(dsKit.ui, 1);
        }
        text.setMaxLines(1);
        return text;
    }

    public static LinearLayout hint(DsKit dsKit, String str, String str2, int i) {
        LinearLayout linearLayout = new LinearLayout(dsKit.context);
        linearLayout.setGravity(16);
        TextView text = dsKit.text(str, 1.5f, -1, dsKit.ui);
        text.setTypeface(dsKit.ui, 1);
        text.setGravity(17);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setShape(1);
        gradientDrawable.setColor(i);
        text.setBackground(gradientDrawable);
        linearLayout.addView(text, new LinearLayout.LayoutParams(dsKit.px(2.8f), dsKit.px(2.8f)));
        TextView label = label(dsKit, str2, 1.5f, dsKit.theme.fg, true);
        label.setPadding(dsKit.sp(0.5f), 0, 0, 0);
        linearLayout.addView(label);
        return linearLayout;
    }
}
