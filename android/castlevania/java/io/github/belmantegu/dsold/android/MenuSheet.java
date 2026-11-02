package io.github.belmantegu.dsold.android;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.dsold.android.DsHome;
import io.github.belmantegu.dsold.android.MenuSheet;
import io.github.belmantegu.dsold.core.GameTheme;
import io.github.belmantegu.dsold.core.MenuEntry;
import io.github.belmantegu.dsold.core.MenuSheetSpec;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
public final class MenuSheet extends FrameLayout {
    private final List<DsHome.MenuItem> items;
    private int selected;

    public interface Listener {
        void onEntry(int i);

        void onOutside();
    }

    public MenuSheet(Context context, DsKit dsKit, MenuSheetSpec menuSheetSpec, final Listener listener) {
        super(context);
        int i;
        this.items = new ArrayList();
        GameTheme gameTheme = dsKit.theme;
        setBackgroundColor(GameTheme.withAlpha(GameTheme.BLACK, 0.55f));
        setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.MenuSheet$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                listener.onOutside();
            }
        });
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setClickable(true);
        linearLayout.setClipChildren(false);
        linearLayout.setClipToPadding(false);
        linearLayout.setBackgroundColor(GameTheme.withAlpha(gameTheme.surface, 0.88f));
        float f = 2.5f;
        linearLayout.setPadding(dsKit.sp(4.0f), dsKit.sp(2.5f), dsKit.sp(4.0f), dsKit.sp(2.5f));
        TextView text = dsKit.text(dsKit.caps(menuSheetSpec.title), 3.2f, gameTheme.fg, dsKit.title);
        text.setLetterSpacing(gameTheme.titleSpacing);
        int i2 = -1;
        linearLayout.addView(text, new LinearLayout.LayoutParams(-1, -2));
        TextView text2 = dsKit.text(menuSheetSpec.subtitle, 1.3f, gameTheme.dim, dsKit.ui);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dsKit.sp(0.5f);
        linearLayout.addView(text2, layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(1);
        linearLayout2.setClipChildren(false);
        int i3 = 0;
        while (i3 < menuSheetSpec.entries.size()) {
            MenuEntry menuEntry = menuSheetSpec.entries.get(i3);
            final int i4 = i3;
            LinearLayout linearLayout3 = linearLayout2;
            DsHome.MenuItem menuItem = new DsHome.MenuItem(dsKit, menuEntry.icon, menuEntry.label, menuEntry.hint, true, false);
            menuItem.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.MenuSheet$$ExternalSyntheticLambda1
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MenuSheet.this.m62lambda$new$1$iogithubbelmantegudsandroidMenuSheet(i4, listener, view);
                }
            });
            linearLayout3.addView(menuItem, new LinearLayout.LayoutParams(-1, menuItem.height()));
            this.items.add(menuItem);
            f = f;
            i2 = -1;
            linearLayout2 = linearLayout3;
            i3 = i4 + 1;
        }
        LinearLayout linearLayout4 = linearLayout2;
        int i5 = i2;
        float f2 = f;
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(i5, 0, 1.0f);
        layoutParams2.topMargin = dsKit.sp(f2);
        linearLayout.addView(linearLayout4, layoutParams2);
        if (menuSheetSpec.footer.isEmpty()) {
            i = -2;
        } else {
            i = -2;
            linearLayout.addView(dsKit.text(menuSheetSpec.footer, 1.3f, gameTheme.dim, dsKit.ui), new LinearLayout.LayoutParams(i5, -2));
        }
        addView(linearLayout, new FrameLayout.LayoutParams(dsKit.px(34.0f), i5, 8388611));
        if (menuSheetSpec.pill != null) {
            LinearLayout pill = DsHome.pill(dsKit, gameTheme.rMd);
            View view = new View(context);
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setShape(1);
            gradientDrawable.setColor(gameTheme.accent);
            view.setBackground(gradientDrawable);
            pill.addView(view, new LinearLayout.LayoutParams(dsKit.sp(1.0f), dsKit.sp(1.0f)));
            TextView label = DsHome.label(dsKit, menuSheetSpec.pill, 1.5f, gameTheme.fg, true);
            label.setPadding(dsKit.sp(1.0f), 0, 0, 0);
            pill.addView(label);
            FrameLayout.LayoutParams layoutParams3 = new FrameLayout.LayoutParams(i, i, 8388693);
            layoutParams3.rightMargin = dsKit.sp(4.0f);
            layoutParams3.bottomMargin = dsKit.sp(f2);
            addView(pill, layoutParams3);
        }
        select(0);
    }

    /* renamed from: lambda$new$1$io-github-belmantegu-ds-android-MenuSheet, reason: not valid java name */
    /* synthetic */ void m62lambda$new$1$iogithubbelmantegudsandroidMenuSheet(int i, Listener listener, View view) {
        select(i);
        listener.onEntry(i);
    }

    public void select(int i) {
        this.selected = (i + this.items.size()) % this.items.size();
        int i2 = 0;
        while (i2 < this.items.size()) {
            this.items.get(i2).setOn(i2 == this.selected);
            i2++;
        }
    }

    public int selected() {
        return this.selected;
    }

    public void move(int i) {
        select(this.selected + i);
    }
}
