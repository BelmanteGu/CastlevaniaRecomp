package io.github.belmantegu.dsold.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.dsold.android.DsHome;
import io.github.belmantegu.dsold.android.HomeScreen;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.GameTheme;
import io.github.belmantegu.dsold.core.HomeSpec;
import io.github.belmantegu.dsold.core.MenuEntry;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
public final class HomeScreen extends FrameLayout {
    private final DsNotice card;
    private ChannelButtons channels;
    private final DsHome.ActionButton detailsButton;
    private final View detailsHint;
    private final DsKit ds;
    private final DsHome.ActionButton importButton;
    private final View importHint;
    private final List<DsHome.MenuItem> items;
    private final Listener listener;
    private final TextView metaText;
    private int pillHeight;
    private final ProgressLine progress;
    private int selected;
    private final HomeSpec spec;
    private final ImageView stateIcon;
    private final TextView stateText;
    private final LinearLayout statusBox;

    public interface Listener {
        void onDetails();

        void onImport();

        void onMenu(int i);
    }

    private static final class ProgressLine extends View {
        private final DsKit kit;
        private final Paint paint;
        private float value;

        ProgressLine(DsKit dsKit) {
            super(dsKit.context);
            this.value = -1.0f;
            this.paint = new Paint(1);
            this.kit = dsKit;
            setVisibility(8);
        }

        void set(float f) {
            this.value = f;
            setVisibility(f < 0.0f ? 8 : 0);
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float height = getHeight();
            float f = height / 2.0f;
            this.paint.setColor(this.kit.theme.surface2);
            canvas.drawRoundRect(0.0f, 0.0f, getWidth(), height, f, f, this.paint);
            this.paint.setShader(new LinearGradient(0.0f, 0.0f, getWidth(), 0.0f, this.kit.theme.sel, (float[]) null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(0.0f, 0.0f, Math.max(height, getWidth() * Math.min(1.0f, this.value)), height, f, f, this.paint);
            this.paint.setShader(null);
        }
    }

    public HomeScreen(Context context, DsKit dsKit, HomeSpec homeSpec, Bitmap bitmap, final Listener listener) {
        super(context);
        this.items = new ArrayList();
        this.ds = dsKit;
        this.spec = homeSpec;
        this.listener = listener;
        GameTheme gameTheme = dsKit.theme;
        TextView label = DsHome.label(dsKit, homeSpec.kicker, 1.3f, gameTheme.dim, true);
        label.setLetterSpacing(0.22f);
        label.setGravity(16);
        addView(label, at(4.0f, 2.5f, -2.0f, 2.8f));
        LinearLayout linearLayout = new LinearLayout(context);
        boolean z = true;
        for (HomeSpec.Hint hint : homeSpec.hints) {
            LinearLayout hint2 = DsHome.hint(this.ds, hint.letter, hint.caption, hint.color);
            if (!z) {
                hint2.setPadding(this.ds.sp(2.5f), 0, 0, 0);
            }
            linearLayout.addView(hint2);
            z = false;
        }
        View optionalHint = optionalHint(homeSpec.importHint);
        this.importHint = optionalHint;
        View optionalHint2 = optionalHint(homeSpec.detailsHint);
        this.detailsHint = optionalHint2;
        linearLayout.addView(optionalHint);
        linearLayout.addView(optionalHint2);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, this.ds.px(2.8f), 8388661);
        layoutParams.rightMargin = this.ds.sp(4.0f);
        layoutParams.topMargin = this.ds.sp(2.5f);
        addView(linearLayout, layoutParams);
        int hit = this.ds.hit(DsSize.L);
        float size = (homeSpec.menu.size() * hit) / this.ds.cq;
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        float min = Math.min(46.2f, Math.min(displayMetrics.heightPixels, displayMetrics.widthPixels) / this.ds.cq);
        int max = Math.max(this.ds.px(4.2f), this.ds.dp(36.0f));
        float f = 6.3f;
        float max2 = Math.max(5.0f, (((((min - 2.5f) - (max / this.ds.cq)) - 1.5f) - size) - 1.0f) - 6.3f);
        if (bitmap != null) {
            float min2 = Math.min(22.0f, (max2 * bitmap.getWidth()) / bitmap.getHeight());
            float height = (bitmap.getHeight() * min2) / bitmap.getWidth();
            ImageView imageView = new ImageView(context);
            imageView.setImageBitmap(bitmap);
            imageView.setAdjustViewBounds(true);
            imageView.setScaleType(ImageView.ScaleType.FIT_START);
            addView(imageView, at(4.0f, 6.3f, min2, height));
            max2 = height;
        } else {
            DsKit dsKit2 = this.ds;
            TextView text = dsKit2.text(dsKit2.caps(homeSpec.fallbackTitle), Math.min(5.2f, max2 / 2.1f), gameTheme.fg, this.ds.title);
            text.setLetterSpacing(gameTheme.titleSpacing);
            text.setLineSpacing(0.0f, 0.9f);
            addView(text, at(4.0f, 6.3f, -2.0f, -2.0f));
        }
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(1);
        int i = 0;
        while (i < homeSpec.menu.size()) {
            final int idx = i;
            MenuEntry menuEntry = homeSpec.menu.get(i);
            DsHome.MenuItem menuItem = new DsHome.MenuItem(this.ds, menuEntry.icon, menuEntry.label, menuEntry.hint, false, false);
            menuItem.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.HomeScreen$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    HomeScreen.this.m61lambda$new$0$iogithubbelmantegudsandroidHomeScreen(idx, listener, view);
                }
            });
            linearLayout2.addView(menuItem, new LinearLayout.LayoutParams(-1, hit));
            this.items.add(menuItem);
            i++;
            f = 6.3f;
        }
        addView(linearLayout2, at(4.0f, f + max2 + 1.0f, 26.0f, -2.0f));
        LinearLayout linearLayout3 = new LinearLayout(context);
        this.statusBox = linearLayout3;
        linearLayout3.setOrientation(1);
        linearLayout3.setBackground(this.ds.rounded(GameTheme.withAlpha(gameTheme.surface, 0.82f), gameTheme.rMd));
        linearLayout3.setPadding(this.ds.sp(1.5f), this.ds.sp(1.0f), this.ds.sp(1.5f), this.ds.sp(1.0f));
        linearLayout3.setGravity(16);
        linearLayout3.setMinimumHeight(max);
        LinearLayout linearLayout4 = new LinearLayout(context);
        linearLayout4.setGravity(16);
        ImageView imageView2 = new ImageView(context);
        this.stateIcon = imageView2;
        linearLayout4.addView(imageView2, new LinearLayout.LayoutParams(this.ds.px(2.4f), this.ds.px(2.4f)));
        TextView label2 = DsHome.label(this.ds, "", 1.5f, gameTheme.fg, true);
        this.stateText = label2;
        label2.setPadding(this.ds.sp(0.5f), 0, 0, 0);
        linearLayout4.addView(label2);
        TextView label3 = DsHome.label(this.ds, "", 1.5f, gameTheme.dim, false);
        this.metaText = label3;
        label3.setPadding(this.ds.sp(1.5f), 0, 0, 0);
        linearLayout4.addView(label3);
        linearLayout3.addView(linearLayout4);
        ProgressLine progressLine = new ProgressLine(this.ds);
        this.progress = progressLine;
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, this.ds.px(0.7f));
        layoutParams2.topMargin = this.ds.sp(0.5f);
        linearLayout3.addView(progressLine, layoutParams2);
        FrameLayout.LayoutParams layoutParams3 = new FrameLayout.LayoutParams(-2, -2, 8388691);
        layoutParams3.leftMargin = this.ds.sp(4.0f);
        layoutParams3.bottomMargin = this.ds.sp(2.5f);
        addView(linearLayout3, layoutParams3);
        DsNotice dsNotice = new DsNotice(this.ds);
        this.card = dsNotice;
        DsHome.ActionButton actionButton = new DsHome.ActionButton(this.ds, DsSize.M, "upload", homeSpec.importLabel, true);
        this.importButton = actionButton;
        actionButton.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.HomeScreen$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                listener.onImport();
            }
        });
        DsHome.ActionButton actionButton2 = new DsHome.ActionButton(this.ds, DsSize.M, "about", homeSpec.detailsLabel, false);
        this.detailsButton = actionButton2;
        actionButton2.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.HomeScreen$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                listener.onDetails();
            }
        });
        dsNotice.addAction(actionButton);
        dsNotice.addAction(actionButton2);
        dsNotice.setVisibility(8);
        FrameLayout.LayoutParams layoutParams4 = new FrameLayout.LayoutParams(-2, -2, 8388691);
        layoutParams4.leftMargin = this.ds.sp(32.5f);
        layoutParams4.bottomMargin = this.ds.sp(2.5f);
        addView(dsNotice, layoutParams4);
        LinearLayout pill = DsHome.pill(this.ds, gameTheme.rMd);
        pill.setMinimumHeight(max);
        this.pillHeight = max;
        pill.addView(DsHome.label(this.ds, homeSpec.versionText, 1.5f, gameTheme.fg, true));
        FrameLayout.LayoutParams layoutParams5 = new FrameLayout.LayoutParams(-2, -2, 8388693);
        layoutParams5.rightMargin = this.ds.sp(4.0f);
        layoutParams5.bottomMargin = this.ds.sp(2.5f);
        addView(pill, layoutParams5);
        select(0);
    }

    /* renamed from: lambda$new$0$io-github-belmantegu-ds-android-HomeScreen, reason: not valid java name */
    /* synthetic */ void m61lambda$new$0$iogithubbelmantegudsandroidHomeScreen(int i, Listener listener, View view) {
        select(i);
        listener.onMenu(i);
    }

    private View optionalHint(HomeSpec.Hint hint) {
        if (hint == null) {
            View view = new View(getContext());
            view.setVisibility(8);
            return view;
        }
        LinearLayout hint2 = DsHome.hint(this.ds, hint.letter, hint.caption, hint.color);
        hint2.setPadding(this.ds.sp(2.5f), 0, 0, 0);
        hint2.setVisibility(8);
        return hint2;
    }

    private FrameLayout.LayoutParams at(float f, float f2, float f3, float f4) {
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(f3 < 0.0f ? (int) f3 : this.ds.px(f3), f4 < 0.0f ? (int) f4 : this.ds.px(f4), 8388659);
        layoutParams.leftMargin = this.ds.px(f);
        layoutParams.topMargin = this.ds.px(f2);
        return layoutParams;
    }

    public void setChannels(ChannelButtons channelButtons) {
        View view = this.channels;
        if (view != null) {
            removeView(view);
        }
        this.channels = channelButtons;
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2, 8388693);
        layoutParams.rightMargin = this.ds.sp(4.0f);
        layoutParams.bottomMargin = this.ds.sp(2.5f) + this.pillHeight + this.ds.sp(1.0f);
        addView(channelButtons, layoutParams);
    }

    public boolean channelsFocused() {
        ChannelButtons channelButtons = this.channels;
        return channelButtons != null && channelButtons.focused() >= 0;
    }

    public boolean moveSide(int i) {
        ChannelButtons channelButtons = this.channels;
        if (channelButtons == null || channelButtons.count() == 0) {
            return false;
        }
        int focused = this.channels.focused();
        if (focused < 0) {
            if (i <= 0) {
                return false;
            }
            this.channels.setFocused(0);
            select(this.selected);
            return true;
        }
        if (i < 0 && focused == 0) {
            this.channels.setFocused(-1);
            select(this.selected);
        } else {
            ChannelButtons channelButtons2 = this.channels;
            channelButtons2.setFocused(Math.min(channelButtons2.count() - 1, Math.max(0, focused + i)));
        }
        return true;
    }

    public boolean activateChannel() {
        return channelsFocused() && this.channels.activate();
    }

    public void select(int i) {
        this.selected = (i + this.items.size()) % this.items.size();
        boolean z = !channelsFocused();
        int i2 = 0;
        while (i2 < this.items.size()) {
            this.items.get(i2).setOn(z && i2 == this.selected);
            i2++;
        }
    }

    public int selected() {
        return this.selected;
    }

    public void move(int i) {
        if (channelsFocused()) {
            this.channels.setFocused(-1);
        }
        select(this.selected + i);
    }

    public void setLocked(int i, boolean z, String str) {
        this.items.get(i).setLocked(z, str);
    }

    public void showReady(String str, String str2) {
        this.stateText.setText(str);
        this.stateText.setTextColor(-8462230);
        this.stateIcon.setImageDrawable(this.ds.icon("ok", -8462230));
        this.stateIcon.setVisibility(0);
        this.metaText.setText(str2);
        this.progress.set(-1.0f);
        this.statusBox.setVisibility(0);
    }

    public void showBusy(String str) {
        this.stateText.setText(str);
        this.stateText.setTextColor(this.ds.theme.fg);
        this.stateIcon.setVisibility(8);
        this.metaText.setText("");
        this.statusBox.setVisibility(0);
        hideCard();
    }

    public void setMeta(String str) {
        this.metaText.setText(str);
    }

    public void setProgress(float f) {
        this.progress.set(f);
    }

    public void hideStatus() {
        this.statusBox.setVisibility(8);
    }

    public void showCard(int i, String str, String str2, boolean z) {
        this.card.set(i, str, str2);
        this.card.setActionVisible(this.importButton, z);
        this.card.setVisibility(0);
        this.importHint.setVisibility(z ? 0 : 8);
        this.detailsHint.setVisibility(0);
    }

    public void hideCard() {
        this.card.setVisibility(8);
        this.importHint.setVisibility(8);
        this.detailsHint.setVisibility(8);
    }

    public boolean cardVisible() {
        return this.card.getVisibility() == 0;
    }

    public MenuEntry entry(int i) {
        return this.spec.menu.get(i);
    }
}
