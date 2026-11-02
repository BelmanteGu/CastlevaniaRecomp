package io.github.belmantegu.dsold.android;

import android.graphics.Typeface;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.dsold.android.DsHome;
import io.github.belmantegu.dsold.core.GameTheme;

/* loaded from: classes.dex */
public final class DsNotice extends LinearLayout {
    public static final int ERROR = 3;
    public static final int INFO = 0;
    public static final int OK = 1;
    public static final int OK_COLOR = -8462230;
    public static final int WARN = 2;
    private final LinearLayout actions;
    private final LinearLayout head;
    private final ImageView icon;
    private final DsKit kit;
    private final TextView text;
    private final TextView title;

    public DsNotice(DsKit dsKit) {
        super(dsKit.context);
        this.kit = dsKit;
        GameTheme gameTheme = dsKit.theme;
        setOrientation(1);
        setBackground(dsKit.rounded(GameTheme.withAlpha(gameTheme.side, 0.94f), gameTheme.rMd));
        setPadding(dsKit.sp(2.5f), dsKit.sp(1.5f), dsKit.sp(2.5f), dsKit.sp(1.5f));
        setMinimumHeight(dsKit.px(5.2f));
        LinearLayout linearLayout = new LinearLayout(dsKit.context);
        this.head = linearLayout;
        linearLayout.setGravity(16);
        ImageView imageView = new ImageView(dsKit.context);
        this.icon = imageView;
        linearLayout.addView(imageView, new LinearLayout.LayoutParams(dsKit.px(3.0f), dsKit.px(3.0f)));
        TextView label = DsHome.label(dsKit, "", 2.4f, gameTheme.fg, true);
        this.title = label;
        label.setPadding(dsKit.sp(1.5f), 0, 0, 0);
        linearLayout.addView(label);
        addView(linearLayout, new LinearLayout.LayoutParams(-2, -2));
        TextView text = dsKit.text("", 1.5f, gameTheme.dim, dsKit.ui);
        this.text = text;
        text.setLineSpacing(0.0f, 1.1f);
        text.setMaxWidth(dsKit.px(55.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = dsKit.sp(1.0f);
        addView(text, layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(dsKit.context);
        this.actions = linearLayout2;
        linearLayout2.setGravity(8388613);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = dsKit.sp(1.5f);
        addView(linearLayout2, layoutParams2);
        linearLayout2.setVisibility(8);
    }

    public static int color(GameTheme gameTheme, int i) {
        if (i == 1) {
            return -8462230;
        }
        if (i == 2) {
            return gameTheme.warn;
        }
        return i == 3 ? gameTheme.danger : gameTheme.accent;
    }

    public static String iconName(int i) {
        if (i == 1) {
            return "ok";
        }
        return i == 2 ? "warn" : i == 3 ? "error" : "about";
    }

    public void set(int i, String str, String str2) {
        this.icon.setImageDrawable(this.kit.icon(iconName(i), color(this.kit.theme, i)));
        this.title.setText(str);
        boolean z = (str2 == null || str2.isEmpty()) ? false : true;
        TextView textView = this.text;
        if (!z) {
            str2 = "";
        }
        textView.setText(str2);
        this.text.setVisibility(z ? 0 : 8);
    }

    public void addAction(DsHome.ActionButton actionButton) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        if (this.actions.getChildCount() > 0) {
            layoutParams.leftMargin = this.kit.sp(1.5f);
        }
        this.actions.addView(actionButton, layoutParams);
        this.actions.setVisibility(0);
        int i = 0;
        for (int i2 = 0; i2 < this.actions.getChildCount(); i2++) {
            i = Math.max(i, ((DsHome.ActionButton) this.actions.getChildAt(i2)).contentWidth());
        }
        for (int i3 = 0; i3 < this.actions.getChildCount(); i3++) {
            ((DsHome.ActionButton) this.actions.getChildAt(i3)).setMinWidthPx(i);
        }
    }

    public void setActionVisible(DsHome.ActionButton actionButton, boolean z) {
        actionButton.setVisibility(z ? 0 : 8);
        boolean z2 = true;
        for (int i = 0; i < this.actions.getChildCount(); i++) {
            View childAt = this.actions.getChildAt(i);
            if (childAt.getVisibility() == 0) {
                ((LinearLayout.LayoutParams) childAt.getLayoutParams()).leftMargin = z2 ? 0 : this.kit.sp(1.5f);
                z2 = false;
            }
        }
        this.actions.requestLayout();
    }

    public TextView titleView() {
        return this.title;
    }

    public static Typeface boldOf(DsKit dsKit) {
        return Typeface.create(dsKit.ui, 1);
    }
}
