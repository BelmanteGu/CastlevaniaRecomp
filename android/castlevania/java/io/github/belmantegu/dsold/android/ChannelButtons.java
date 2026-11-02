package io.github.belmantegu.dsold.android;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.widget.LinearLayout;
import io.github.belmantegu.dsold.android.ChannelButtons;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.GameTheme;
import io.github.belmantegu.dsold.core.LinkSpec;
import io.github.belmantegu.dsold.core.LinksClient;
import io.github.belmantegu.dsold.core.LinksConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/* loaded from: classes.dex */
public final class ChannelButtons extends LinearLayout {
    private final Activity activity;
    private final List<Button> buttons;
    private final BooleanSupplier confirm;
    private final Fallback fallback;
    private final Map<String, Bitmap> fallbackCache;
    private int focused;
    private final DsKit kit;
    private final LinearLayout row;

    public interface Fallback {
        Bitmap image(String str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    final class Button extends View {
        Bitmap bitmap;
        private final Path clip;
        final LinkSpec link;
        boolean on;
        private final Paint paint;
        private final RectF plate;

        Button(LinkSpec linkSpec, Bitmap bitmap) {
            super(ChannelButtons.this.kit.context);
            this.paint = new Paint(1);
            this.plate = new RectF();
            this.clip = new Path();
            this.link = linkSpec;
            this.bitmap = bitmap;
            setClickable(true);
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(linkSpec.name);
            setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.ChannelButtons$Button$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    ChannelButtons.Button.this.m54xc960f8a1(view);
                }
            });
        }

        /* renamed from: lambda$new$0$io-github-belmantegu-ds-android-ChannelButtons$Button, reason: not valid java name */
        /* synthetic */ void m54xc960f8a1(View view) {
            LinkOpener.open(ChannelButtons.this.activity, this.link, ChannelButtons.this.confirm.getAsBoolean());
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int hit = ChannelButtons.this.kit.hit(DsSize.L);
            setMeasuredDimension(hit, hit);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            GameTheme gameTheme = ChannelButtons.this.kit.theme;
            float px = ChannelButtons.this.kit.px(DsSize.L.h);
            float width = (getWidth() - px) / 2.0f;
            float height = (getHeight() - px) / 2.0f;
            float radius = ChannelButtons.this.kit.radius(DsSize.L);
            this.plate.set(width, height, width + px, px + height);
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setColor(GameTheme.withAlpha(gameTheme.surface, 0.82f));
            canvas.drawRoundRect(this.plate, radius, radius, this.paint);
            if (this.bitmap != null) {
                float px2 = ChannelButtons.this.kit.px(0.3f);
                RectF rectF = new RectF(this.plate.left + px2, this.plate.top + px2, this.plate.right - px2, this.plate.bottom - px2);
                float max = Math.max(0.0f, radius - px2);
                canvas.save();
                this.clip.reset();
                this.clip.addRoundRect(rectF, max, max, Path.Direction.CW);
                canvas.clipPath(this.clip);
                canvas.drawBitmap(this.bitmap, (Rect) null, rectF, this.paint);
                canvas.restore();
            }
            if (this.on) {
                float max2 = Math.max(2.0f, ChannelButtons.this.kit.cq * 0.28f);
                this.paint.setStyle(Paint.Style.STROKE);
                this.paint.setStrokeWidth(max2);
                this.paint.setColor(gameTheme.focus);
                float f = max2 / 2.0f;
                canvas.drawRoundRect(this.plate.left + f, this.plate.top + f, this.plate.right - f, this.plate.bottom - f, radius, radius, this.paint);
            }
        }
    }

    public ChannelButtons(Activity activity, DsKit dsKit, String str, LinksClient.Snapshot snapshot, Fallback fallback, BooleanSupplier booleanSupplier) {
        super(activity);
        this.buttons = new ArrayList();
        this.fallbackCache = new HashMap();
        this.focused = -1;
        this.activity = activity;
        this.kit = dsKit;
        this.fallback = fallback;
        this.confirm = booleanSupplier;
        setOrientation(1);
        setGravity(8388613);
        LinearLayout pill = DsHome.pill(dsKit, dsKit.theme.rMd);
        pill.addView(DsHome.label(dsKit, str, 1.3f, dsKit.theme.fg, true));
        addView(pill, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout linearLayout = new LinearLayout(activity);
        this.row = linearLayout;
        linearLayout.setGravity(8388613);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = dsKit.sp(0.5f);
        addView(linearLayout, layoutParams);
        apply(snapshot);
    }

    public void apply(LinksClient.Snapshot snapshot) {
        int i = this.focused;
        this.row.removeAllViews();
        this.buttons.clear();
        for (LinkSpec linkSpec : snapshot.links) {
            byte[] bArr = snapshot.images.get(linkSpec.id);
            Bitmap decode = bArr != null ? ImageDecoder.decode(bArr) : null;
            if (decode == null) {
                decode = embedded(linkSpec.id);
            }
            Button button = new Button(linkSpec, decode);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            if (!this.buttons.isEmpty()) {
                layoutParams.leftMargin = this.kit.sp(1.0f);
            }
            this.row.addView(button, layoutParams);
            this.buttons.add(button);
        }
        if (i >= this.buttons.size()) {
            i = -1;
        }
        setFocused(i);
    }

    private Bitmap embedded(String str) {
        if (!this.fallbackCache.containsKey(str)) {
            Map<String, Bitmap> map = this.fallbackCache;
            Fallback fallback = this.fallback;
            map.put(str, fallback == null ? null : fallback.image(str));
        }
        return this.fallbackCache.get(str);
    }

    public int count() {
        return this.buttons.size();
    }

    public int focused() {
        return this.focused;
    }

    public void setFocused(int i) {
        if (i < 0 || i >= this.buttons.size()) {
            i = -1;
        }
        this.focused = i;
        int i2 = 0;
        while (i2 < this.buttons.size()) {
            this.buttons.get(i2).on = i2 == this.focused;
            this.buttons.get(i2).invalidate();
            i2++;
        }
    }

    public boolean activate() {
        int i = this.focused;
        if (i < 0) {
            return false;
        }
        LinkOpener.open(this.activity, this.buttons.get(i).link, this.confirm.getAsBoolean());
        return true;
    }

    public LinkSpec link(int i) {
        return this.buttons.get(i).link;
    }

    static final class ImageDecoder {
        private ImageDecoder() {
        }

        static Bitmap decode(byte[] bArr) {
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options);
                if (options.outWidth >= 1 && options.outHeight >= 1 && options.outWidth <= 512 && options.outHeight <= 512 && options.outMimeType != null && Arrays.asList(LinksConfig.IMAGE_TYPES).contains(options.outMimeType)) {
                    options.inJustDecodeBounds = false;
                    options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    return BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options);
                }
            } catch (OutOfMemoryError | RuntimeException unused) {
            }
            return null;
        }
    }
}
