package io.github.belmantegu.dsold.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.github.belmantegu.dsold.android.DsControls;
import io.github.belmantegu.dsold.android.DsLayout;
import io.github.belmantegu.dsold.core.GameTheme;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public final class DsLayout {
    private DsLayout() {
    }

    /**
     * The tab column of the Options screen: the brand on top, one row per tab (Lucide icon + label), the version below.
     * Its width follows the longest label (between 19 and 26 cq, plus the display cutout on that side); every label is
     * drawn at ONE common size (the largest that lets each of them fit in one line, or in two lines split at a space),
     * so no label is clipped and a short one ("Som") is not bigger than the rest. The brand shrinks to fit its line.
     */
    public static final class SideNav extends LinearLayout {
        private static final float LABEL = 1.8f, LABEL_MIN = 1.25f, BRAND = 2.4f, BRAND_MIN = 1.4f;
        private static final float MIN_W = 19.0f, MAX_W = 26.0f;
        private int active;
        private final TextView brand;
        private int cutout;
        private boolean focused;
        private final LinearLayout items;
        private final DsKit kit;
        private final List<String> labels;
        private float labelAvail = -1.0f;
        private float labelSize;
        private DsControls.IndexListener listener;
        private final ScrollView scroll;
        private final List<Item> views;

        public SideNav(DsKit dsKit, String str) {
            super(dsKit.context);
            this.views = new ArrayList();
            this.labels = new ArrayList();
            this.active = -1;
            this.kit = dsKit;
            GameTheme gameTheme = dsKit.theme;
            setOrientation(1);
            setBackgroundColor(gameTheme.side);
            setPadding(dsKit.px(2.5f), dsKit.px(2.5f), dsKit.px(2.5f), dsKit.px(2.5f));
            TextView text = dsKit.text(dsKit.caps(gameTheme.brandShort), BRAND, gameTheme.fg, dsKit.title);
            this.brand = text;
            text.setLetterSpacing(gameTheme.titleSpacing);
            text.setPadding(dsKit.px(0.8f), 0, dsKit.px(0.4f), 0);
            text.setSingleLine(true);
            text.setContentDescription(gameTheme.brand);
            addView(text, new LinearLayout.LayoutParams(-1, -2));
            text.setVisibility(8);  // no game name over the tabs (the user's choice, 2026-12-04)
            LinearLayout linearLayout = new LinearLayout(dsKit.context);
            this.items = linearLayout;
            linearLayout.setOrientation(1);
            ScrollView scrollView = new ScrollView(dsKit.context);
            this.scroll = scrollView;
            scrollView.setVerticalScrollBarEnabled(false);
            scrollView.setDefaultFocusHighlightEnabled(false);
            scrollView.setFocusable(false);
            scrollView.setOverScrollMode(2);
            scrollView.addView(linearLayout, new FrameLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, 0, 1.0f);
            layoutParams.topMargin = dsKit.px(1.6f);
            addView(scrollView, layoutParams);
            TextView text2 = dsKit.text(str, 1.3f, gameTheme.dim, dsKit.ui);
            text2.setPadding(dsKit.px(0.9f), dsKit.px(0.6f), 0, 0);
            addView(text2, new LinearLayout.LayoutParams(-1, -2));
        }

        public void setCutout(int i) {
            this.cutout = i;
            setPadding(this.kit.px(2.5f) + i, this.kit.px(2.5f), this.kit.px(2.5f), this.kit.px(2.5f));
            ViewGroup.LayoutParams lp = getLayoutParams();
            if (lp != null && lp.width != wantedWidth()) {
                lp.width = wantedWidth();
                setLayoutParams(lp);
            }
        }

        /** The column's width: room for the longest label at full size (cutout included), 19..26 cq. */
        public int wantedWidth() {
            float pad = this.kit.px(0.9f);
            float text = pad + this.kit.px(2.4f) + this.kit.px(1.1f) + (pad * 0.6f);
            Paint paint = this.kit.textPaint(this.kit.ui, LABEL, -1);
            float widest = 0.0f;
            for (String label : this.labels) {
                widest = Math.max(widest, paint.measureText(label));
            }
            float w = text + widest + (this.kit.px(2.5f) * 2);
            w = Math.max(this.kit.px(MIN_W), Math.min(this.kit.px(MAX_W), w));
            return Math.round(w) + this.cutout;
        }

        @Override // android.view.View
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            post(new Runnable() { // the brand's size changes the layout: not during this pass
                @Override // java.lang.Runnable
                public void run() {
                    SideNav.this.fitBrand();
                }
            });
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void fitBrand() {
            float avail = ((getWidth() - getPaddingLeft()) - getPaddingRight()) - this.brand.getPaddingLeft() - this.brand.getPaddingRight();
            if (avail <= 0.0f) {
                return;
            }
            Paint paint = new Paint(this.brand.getPaint());
            String text = this.brand.getText().toString();
            float size = this.kit.cq * BRAND;
            paint.setTextSize(size);
            while (size > this.kit.cq * BRAND_MIN && paint.measureText(text) > avail) {
                size *= 0.95f;
                paint.setTextSize(size);
            }
            if (Math.abs(this.brand.getTextSize() - size) > 0.5f) {
                this.brand.setTextSize(0, size);
            }
        }

        public void addItem(String str, String str2) {
            Item item = new Item(this.kit.context, str, str2, this.views.size());
            this.views.add(item);
            this.labels.add(str2);
            this.labelAvail = -1.0f;
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, itemHeight());
            layoutParams.topMargin = this.views.size() == 1 ? 0 : this.kit.px(0.3f);
            this.items.addView(item, layoutParams);
        }

        private int itemHeight() {
            return this.kit.px(4.6f);
        }

        /** The label lines of one label at the paint's size: one, or two split at the space that fits best. */
        static String[] lines(Paint paint, String label, float avail) {
            if (paint.measureText(label) <= avail) {
                return new String[]{label};
            }
            String[] best = null;
            float bestW = Float.MAX_VALUE;
            for (int k = label.indexOf(32); k > 0; k = label.indexOf(32, k + 1)) {
                String a = label.substring(0, k), b = label.substring(k + 1);
                float w = Math.max(paint.measureText(a), paint.measureText(b));
                if (w < bestW) {
                    bestW = w;
                    best = new String[]{a, b};
                }
            }
            return best != null ? best : new String[]{label};
        }

        private static boolean fits(Paint paint, String label, float avail, float height) {
            String[] l = lines(paint, label, avail);
            float w = 0.0f;
            for (String s : l) {
                w = Math.max(w, paint.measureText(s));
            }
            return w <= avail && (l.length == 1 || paint.getTextSize() * 1.15f * l.length <= height);
        }

        /** The one size every label is drawn at, for a text room of avail x height (cached per width). */
        float labelSize(float avail, float height) {
            if (avail == this.labelAvail) {
                return this.labelSize;
            }
            Paint paint = this.kit.textPaint(this.kit.ui, LABEL, -1);
            float size = this.kit.cq * LABEL;
            for (String label : this.labels) {
                paint.setTextSize(size);
                while (size > this.kit.cq * LABEL_MIN && !fits(paint, label, avail, height)) {
                    size *= 0.95f;
                    paint.setTextSize(size);
                }
            }
            this.labelAvail = avail;
            this.labelSize = size;
            return size;
        }

        public void setListener(DsControls.IndexListener indexListener) {
            this.listener = indexListener;
        }

        public void setActive(int i, boolean z) {
            this.active = i;
            this.focused = z;
            Iterator<Item> it = this.views.iterator();
            while (it.hasNext()) {
                it.next().invalidate();
            }
            if (i < 0 || i >= this.views.size()) {
                return;
            }
            final Item item = this.views.get(i);
            this.scroll.post(new Runnable() { // from class: io.github.belmantegu.dsold.android.DsLayout$SideNav$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    DsLayout.SideNav.this.m59x33a68b70(item);
                }
            });
        }

        /* renamed from: lambda$setActive$0$io-github-belmantegu-ds-android-DsLayout$SideNav, reason: not valid java name */
        /* synthetic */ void m59x33a68b70(Item item) {
            int top = item.getTop();
            int bottom = item.getBottom();
            int scrollY = this.scroll.getScrollY();
            int height = this.scroll.getHeight();
            if (top < scrollY) {
                this.scroll.smoothScrollTo(0, top);
            } else if (bottom > scrollY + height) {
                this.scroll.smoothScrollTo(0, bottom - height);
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        final class Item extends View {
            private final String icon;
            private final int index;
            private final String label;
            private final Paint paint;

            Item(Context context, String str, String str2, int i) {
                super(context);
                this.paint = new Paint(1);
                this.icon = str;
                this.label = str2;
                this.index = i;
                setContentDescription(str2);
                setDefaultFocusHighlightEnabled(false);
                setFocusable(false);
                setClickable(true);
                setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.DsLayout$SideNav$Item$$ExternalSyntheticLambda0
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        DsLayout.SideNav.Item.this.m60xd757c9bf(view);
                    }
                });
            }

            /* renamed from: lambda$new$0$io-github-belmantegu-ds-android-DsLayout$SideNav$Item, reason: not valid java name */
            /* synthetic */ void m60xd757c9bf(View view) {
                if (SideNav.this.listener != null) {
                    SideNav.this.listener.picked(this.index);
                }
            }

            @Override // android.view.View
            protected void onDraw(Canvas canvas) {
                GameTheme t = SideNav.this.kit.theme;
                boolean on = this.index == SideNav.this.active;
                float w = getWidth();
                float h = getHeight();
                float r = SideNav.this.kit.px(t.rMd);
                if (on) {
                    this.paint.setStyle(Paint.Style.FILL);
                    this.paint.setColor(t.surface2);
                    canvas.drawRoundRect(0.0f, 0.0f, w, h, r, r, this.paint);
                    if (SideNav.this.focused) {
                        float sw = Math.max(2.0f, SideNav.this.kit.cq * 0.28f);
                        this.paint.setStyle(Paint.Style.STROKE);
                        this.paint.setStrokeWidth(sw);
                        this.paint.setColor(t.focus);
                        float in = sw / 2.0f;
                        canvas.drawRoundRect(in, in, w - in, h - in, r, r, this.paint);
                    }
                }
                float pad = SideNav.this.kit.px(0.9f);
                float icon = SideNav.this.kit.px(2.4f);
                float cy = h / 2.0f;
                SideNav.this.kit.drawIcon(canvas, this.icon, on ? t.accent : t.dim, pad + (icon / 2.0f), cy, icon);
                float x = icon + pad + SideNav.this.kit.px(1.1f);
                float avail = (w - x) - (pad * 0.6f);
                Paint tp = SideNav.this.kit.textPaint(SideNav.this.kit.ui, LABEL, on ? t.fg : t.dim);
                tp.setTextSize(SideNav.this.labelSize(avail, h * 0.94f));
                String[] l = lines(tp, this.label, avail);
                for (String s : l) {
                    DsKit.fit(tp, s, avail);  // only a single word wider than the column at the minimum size
                }
                if (l.length == 1) {
                    canvas.drawText(l[0], x, DsKit.baseline(tp, cy), tp);
                } else {
                    float lh = tp.getTextSize() * 1.1f;
                    canvas.drawText(l[0], x, DsKit.baseline(tp, cy - (lh / 2.0f)), tp);
                    canvas.drawText(l[1], x, DsKit.baseline(tp, cy + (lh / 2.0f)), tp);
                }
            }
        }
    }

    public static class OptionRow extends LinearLayout {
        private final TextView desc;
        private final boolean first;
        private boolean focused;
        private final Flow head;
        private final FrameLayout holder;
        private final DsKit kit;
        private final TextView label;
        private final Paint paint;

        public OptionRow(DsKit dsKit, boolean z) {
            super(dsKit.context);
            this.paint = new Paint(1);
            this.kit = dsKit;
            this.first = z;
            GameTheme gameTheme = dsKit.theme;
            setOrientation(0);
            setGravity(16);
            setWillNotDraw(false);
            setDefaultFocusHighlightEnabled(false);
            setFocusable(false);
            setPadding(dsKit.px(1.0f), dsKit.px(0.3f), dsKit.px(1.0f), dsKit.px(0.3f));
            LinearLayout linearLayout = new LinearLayout(dsKit.context);
            linearLayout.setOrientation(1);
            Flow flow = new Flow(dsKit.context, dsKit.px(0.8f), dsKit.px(0.3f));
            this.head = flow;
            TextView text = dsKit.text("", 1.8f, gameTheme.fg, dsKit.ui);
            this.label = text;
            flow.addView(text, new LinearLayout.LayoutParams(-2, -2));
            linearLayout.addView(flow, new LinearLayout.LayoutParams(-1, -2));
            TextView text2 = dsKit.text("", 1.3f, gameTheme.dim, dsKit.ui);
            this.desc = text2;
            text2.setLineSpacing(0.0f, 1.12f);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = dsKit.px(0.2f);
            linearLayout.addView(text2, layoutParams);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dsKit.px(33.0f), -2);
            layoutParams2.topMargin = dsKit.px(0.7f);
            layoutParams2.bottomMargin = dsKit.px(0.7f);
            addView(linearLayout, layoutParams2);
            FrameLayout frameLayout = new FrameLayout(dsKit.context);
            this.holder = frameLayout;
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, -2, 1.0f);
            layoutParams3.leftMargin = dsKit.px(2.0f);
            addView(frameLayout, layoutParams3);
            setMinimumHeight(dsKit.touch() + dsKit.px(0.6f));
        }

        public void setTexts(String str, String str2, boolean z) {
            this.label.setText(str);
            this.label.setTextColor(z ? this.kit.theme.dim : this.kit.theme.fg);
            this.desc.setText(str2);
            this.desc.setVisibility(str2.isEmpty() ? 8 : 0);
        }

        public void addBadge(DsControls.Badge badge) {
            this.head.addView(badge, new LinearLayout.LayoutParams(-2, -2));
        }

        public void setControl(View view, int i) {
            this.holder.removeAllViews();
            this.holder.addView(view, new FrameLayout.LayoutParams(i, -2, 8388627));
        }

        public void setFocused(boolean z) {
            if (z != this.focused) {
                this.focused = z;
                invalidate();
            }
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = this.kit.theme;
            float width = getWidth();
            float height = getHeight();
            if (this.focused) {
                float px = this.kit.px(gameTheme.rMd);
                this.paint.setStyle(Paint.Style.FILL);
                this.paint.setColor(gameTheme.surface);
                canvas.drawRoundRect(new RectF(0.0f, this.kit.px(0.15f), width, height - this.kit.px(0.15f)), px, px, this.paint);
                this.paint.setColor(gameTheme.accent);
                float max = Math.max(3.0f, this.kit.cq * 0.3f);
                RectF rectF = new RectF(0.0f, 0.2f * height, max, height * 0.8f);
                float f = max / 2.0f;
                canvas.drawRoundRect(rectF, f, f, this.paint);
                return;
            }
            if (this.first) {
                return;
            }
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setColor(gameTheme.line);
            canvas.drawRect(this.kit.px(1.0f), 0.0f, width - this.kit.px(1.0f), Math.max(1.0f, this.kit.cq * 0.1f), this.paint);
        }
    }

    public static final class Flow extends ViewGroup {
        private final int hGap;
        private final int vGap;

        public Flow(Context context, int i, int i2) {
            super(context);
            this.hGap = i;
            this.vGap = i2;
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int size = View.MeasureSpec.getSize(i);
            int i3 = 0;
            int i4 = 0;
            int i5 = 0;
            int i6 = 0;
            for (int i7 = 0; i7 < getChildCount(); i7++) {
                View childAt = getChildAt(i7);
                if (childAt.getVisibility() != 8) {
                    childAt.measure(View.MeasureSpec.makeMeasureSpec(size, Integer.MIN_VALUE), 0);
                    int measuredWidth = childAt.getMeasuredWidth();
                    if (i6 > 0 && i6 + measuredWidth > size) {
                        i4 += i5 + this.vGap;
                        i5 = 0;
                        i6 = 0;
                    }
                    i6 += measuredWidth + this.hGap;
                    i5 = Math.max(i5, childAt.getMeasuredHeight());
                    i3 = Math.max(i3, i6 - this.hGap);
                }
            }
            setMeasuredDimension(resolveSize(i3, i), i4 + i5);
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
            int i5 = i3 - i;
            int i6 = 0;
            int i7 = 0;
            int i8 = 0;
            int i9 = 0;
            int i10 = 0;
            while (i6 <= getChildCount()) {
                View childAt = i6 < getChildCount() ? getChildAt(i6) : null;
                if (childAt == null || childAt.getVisibility() != 8) {
                    int measuredWidth = childAt == null ? 0 : childAt.getMeasuredWidth();
                    if (childAt == null || (i7 > 0 && i7 + measuredWidth > i5)) {
                        int i11 = 0;
                        while (i8 < i6) {
                            View childAt2 = getChildAt(i8);
                            if (childAt2.getVisibility() != 8) {
                                int measuredHeight = ((i9 - childAt2.getMeasuredHeight()) / 2) + i10;
                                childAt2.layout(i11, measuredHeight, childAt2.getMeasuredWidth() + i11, childAt2.getMeasuredHeight() + measuredHeight);
                                i11 += childAt2.getMeasuredWidth() + this.hGap;
                            }
                            i8++;
                        }
                        i10 += i9 + this.vGap;
                        if (childAt == null) {
                            return;
                        }
                        i7 = 0;
                        i9 = 0;
                        i8 = i6;
                    }
                    i7 += measuredWidth + this.hGap;
                    i9 = Math.max(i9, childAt.getMeasuredHeight());
                }
                i6++;
            }
        }
    }
}
