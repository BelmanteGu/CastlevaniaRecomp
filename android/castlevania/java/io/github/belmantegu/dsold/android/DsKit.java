package io.github.belmantegu.dsold.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.widget.TextView;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.GameTheme;
import java.util.Locale;

/* loaded from: classes.dex */
public final class DsKit {
    public final Context context;
    public final float cq;
    public final float density;
    public final GameTheme theme;
    public final Typeface title;
    public final Typeface ui;

    public DsKit(Context context, GameTheme gameTheme) {
        this.context = context;
        this.theme = gameTheme;
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        this.cq = Math.min(Math.max(displayMetrics.widthPixels, displayMetrics.heightPixels) / 100.0f, ((Math.min(displayMetrics.widthPixels, displayMetrics.heightPixels) * 19.5f) / 9.0f) / 100.0f);
        this.density = displayMetrics.density;
        this.title = font(gameTheme.titleFont, Typeface.DEFAULT_BOLD);
        this.ui = font(gameTheme.uiFont, Typeface.DEFAULT);
    }

    private Typeface font(String str, Typeface typeface) {
        int identifier = resId(this.context, str, "font");
        if (identifier != 0) {
            try {
                return this.context.getResources().getFont(identifier);
            } catch (RuntimeException unused) {
            }
        }
        return typeface;
    }

    /**
     * A resource of this APK by name. The build renames the application id (io.github.belmantegu.castlevaniarecomp.full,
     * tools/build_castlevania_apk.sh --rename-manifest-package) but the resource table keeps the manifest's package
     * (io.github.belmantegu.castlevaniarecomp), and getIdentifier matches on the table's name: with getPackageName() every
     * lookup returned 0 (no Lucide icons, the Anton/Barlow fonts replaced by the wider system ones). The table's own name
     * comes from a resource we know is ours (the launcher icon); getPackageName() stays the fallback.
     */
    public static int resId(Context context, String name, String type) {
        android.content.res.Resources res = context.getResources();
        String pkg = null;
        int known = context.getApplicationInfo().icon;
        if (known != 0) {
            try {
                pkg = res.getResourcePackageName(known);
            } catch (android.content.res.Resources.NotFoundException ignored) {
            }
        }
        int id = pkg != null ? res.getIdentifier(name, type, pkg) : 0;
        return id != 0 ? id : res.getIdentifier(name, type, context.getPackageName());
    }

    public int px(float f) {
        return Math.round(f * this.cq);
    }

    public int dp(float f) {
        return Math.round(f * this.density);
    }

    public int touch() {
        return Math.max(px(5.2f), dp(48.0f));
    }

    public int hit(DsSize dsSize) {
        return Math.max(px(dsSize.h), dp(48.0f));
    }

    public float radius(DsSize dsSize) {
        return px(dsSize.radius == 0 ? this.theme.rSm : this.theme.rMd);
    }

    public int sp(float f) {
        return px(f);
    }

    public GradientDrawable rounded(int i, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(f * this.cq);
        return gradientDrawable;
    }

    public Drawable icon(String str, int i) {
        Drawable drawable;
        int identifier = resId(this.context, "ds_ic_" + str, "drawable");
        if (identifier == 0 || (drawable = this.context.getDrawable(identifier)) == null) {
            return null;
        }
        Drawable mutate = drawable.mutate();
        mutate.setTint(i);
        return mutate;
    }

    public boolean drawIcon(Canvas canvas, String str, int i, float f, float f2, float f3) {
        Drawable icon = icon(str, i);
        if (icon == null) {
            return false;
        }
        int round = Math.round(f3 / 2.0f);
        icon.setBounds(Math.round(f) - round, Math.round(f2) - round, Math.round(f) + round, Math.round(f2) + round);
        icon.draw(canvas);
        return true;
    }

    public String caps(String str) {
        return this.theme.upperTitles ? str.toUpperCase(Locale.ROOT) : str;
    }

    public Paint textPaint(Typeface typeface, float f, int i) {
        Paint paint = new Paint(1);
        paint.setTypeface(typeface);
        paint.setTextSize(f * this.cq);
        paint.setColor(i);
        return paint;
    }

    public static float baseline(Paint paint, float f) {
        return f - ((paint.descent() + paint.ascent()) / 2.0f);
    }

    public static void fit(Paint paint, String str, float f) {
        float textSize = paint.getTextSize();
        for (int i = 0; i < 6 && paint.measureText(str) > f; i++) {
            textSize *= 0.92f;
            paint.setTextSize(textSize);
        }
    }

    public TextView text(String str, float f, int i, Typeface typeface) {
        TextView textView = new TextView(this.context);
        textView.setText(str);
        textView.setTextSize(0, f * this.cq);
        textView.setTextColor(i);
        textView.setTypeface(typeface);
        textView.setIncludeFontPadding(false);
        return textView;
    }
}
