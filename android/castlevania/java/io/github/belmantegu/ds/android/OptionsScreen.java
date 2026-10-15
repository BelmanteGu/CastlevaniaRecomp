package io.github.belmantegu.ds.android;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.github.belmantegu.ds.android.DsControls;
import io.github.belmantegu.ds.android.DsLayout;
import io.github.belmantegu.ds.android.OptionsScreen;
import io.github.belmantegu.ds.core.GameTheme;
import io.github.belmantegu.ds.core.OptionSpec;
import io.github.belmantegu.ds.core.OptionsPresenter;
import io.github.belmantegu.ds.core.TabSpec;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public final class OptionsScreen extends FrameLayout {
    private final DsControls.IconButton backButton;
    private boolean backFocused;
    private final DsKit ds;
    private final Host host;
    private int lastStick;
    private final LinearLayout main;
    private final OptionsPresenter model;
    private final FrameLayout pendingHolder;
    private final LinearLayout rowList;
    private final ScrollView rowScroll;
    private final List<RowView> rowViews;
    private int shownTab;
    private final DsLayout.SideNav sideNav;
    private final TextView subtitle;
    private final TextView title;

    public interface Host {
        void onAction(String str);

        void onChanged(String str);

        void onClosed();
    }

    public OptionsScreen(Context context, DsKit dsKit, final OptionsPresenter optionsPresenter, final Host host) {
        super(context);
        this.rowViews = new ArrayList();
        this.shownTab = -1;
        this.model = optionsPresenter;
        this.host = host;
        this.ds = dsKit;
        GameTheme gameTheme = dsKit.theme;
        setBackgroundColor(gameTheme.bg);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setFocusable(false);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(0);
        this.sideNav = new DsLayout.SideNav(dsKit, optionsPresenter.versionText());
        for (TabSpec tabSpec : optionsPresenter.tabs()) {
            this.sideNav.addItem(tabSpec.icon, optionsPresenter.tabTitle(tabSpec));
        }
        this.sideNav.setListener(new DsControls.IndexListener() { // from class: io.github.belmantegu.ds.android.OptionsScreen$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.ds.android.DsControls.IndexListener
            public final void picked(int i) {
                OptionsScreen.this.m69lambda$new$0$iogithubbelmantegudsandroidOptionsScreen(optionsPresenter, i);
            }
        });
        linearLayout.addView(this.sideNav, new LinearLayout.LayoutParams(this.ds.px(19.0f), -1));
        LinearLayout linearLayout2 = new LinearLayout(context);
        this.main = linearLayout2;
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(this.ds.px(2.5f), 0, this.ds.px(4.0f), 0);
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setGravity(16);
        linearLayout3.setPadding(0, this.ds.px(2.5f), 0, this.ds.px(1.2f));
        DsControls.IconButton iconButton = new DsControls.IconButton(context, this.ds, "back", Ds.tr("Back", "Voltar"));
        this.backButton = iconButton;
        iconButton.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.ds.android.OptionsScreen$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                OptionsScreen.Host.this.onClosed();
            }
        });
        linearLayout3.addView(iconButton, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout linearLayout4 = new LinearLayout(context);
        linearLayout4.setOrientation(1);
        TextView text = this.ds.text("", 3.2f, gameTheme.fg, this.ds.title);
        this.title = text;
        text.setLetterSpacing(gameTheme.titleSpacing);
        TextView text2 = this.ds.text("", 1.5f, gameTheme.dim, this.ds.ui);
        this.subtitle = text2;
        linearLayout4.addView(text, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = this.ds.px(0.2f);
        linearLayout4.addView(text2, layoutParams);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams2.leftMargin = this.ds.px(1.4f);
        linearLayout3.addView(linearLayout4, layoutParams2);
        FrameLayout frameLayout = new FrameLayout(context);
        this.pendingHolder = frameLayout;
        linearLayout3.addView(frameLayout, new LinearLayout.LayoutParams(-2, -2));
        linearLayout2.addView(linearLayout3, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout linearLayout5 = new LinearLayout(context);
        this.rowList = linearLayout5;
        linearLayout5.setOrientation(1);
        linearLayout5.setPadding(0, 0, 0, this.ds.px(3.5f));
        ScrollView scrollView = new ScrollView(context);
        this.rowScroll = scrollView;
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setDefaultFocusHighlightEnabled(false);
        scrollView.setFocusable(false);
        scrollView.setOverScrollMode(2);
        scrollView.addView(linearLayout5, new FrameLayout.LayoutParams(-1, -2));
        linearLayout2.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(0, -1, 1.0f));
        addView(linearLayout, new FrameLayout.LayoutParams(-1, -1));
    }

    /* renamed from: lambda$new$0$io-github-belmantegu-ds-android-OptionsScreen, reason: not valid java name */
    /* synthetic */ void m69lambda$new$0$iogithubbelmantegudsandroidOptionsScreen(OptionsPresenter optionsPresenter, int i) {
        setBackFocused(false);
        optionsPresenter.selectTab(i);
        refresh();
    }

    @Override // android.view.View
    public WindowInsets onApplyWindowInsets(WindowInsets windowInsets) {
        int i;
        int i2;
        if (windowInsets.getDisplayCutout() != null) {
            i = windowInsets.getDisplayCutout().getSafeInsetLeft();
            i2 = windowInsets.getDisplayCutout().getSafeInsetRight();
        } else {
            i = 0;
            i2 = 0;
        }
        this.sideNav.setCutout(i);
        this.main.setPadding(this.ds.px(2.5f), 0, this.ds.px(4.0f) + i2, 0);
        return super.onApplyWindowInsets(windowInsets);
    }

    public void refresh() {
        GameTheme gameTheme = this.ds.theme;
        TabSpec tabSpec = this.model.tabs().get(this.model.tabIndex());
        boolean z = false;
        if (this.shownTab != this.model.tabIndex()) {
            this.shownTab = this.model.tabIndex();
            this.rowList.removeAllViews();
            this.rowViews.clear();
            this.title.setText(this.ds.caps(this.model.tabTitle(tabSpec)));
            this.subtitle.setText(this.model.tabNote(tabSpec));
            String tabWarning = this.model.tabWarning(tabSpec);
            if (tabWarning != null) {
                LinearLayout linearLayout = new LinearLayout(getContext());
                linearLayout.setPadding(this.ds.px(1.0f), 0, this.ds.px(1.0f), this.ds.px(1.0f));
                linearLayout.addView(new DsControls.IconView(this.ds, "warn", gameTheme.warn, 2.0f), new LinearLayout.LayoutParams(-2, -2));
                TextView text = this.ds.text(tabWarning, 1.3f, gameTheme.warn, this.ds.ui);
                text.setLineSpacing(0.0f, 1.1f);
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
                layoutParams.leftMargin = this.ds.px(0.8f);
                linearLayout.addView(text, layoutParams);
                this.rowList.addView(linearLayout, new LinearLayout.LayoutParams(-1, -2));
            }
            List<OptionSpec> list = tabSpec.options;
            for (int i = 0; i < list.size(); i++) {
                RowView rowView = new RowView(getContext(), list.get(i), i);
                this.rowViews.add(rowView);
                this.rowList.addView(rowView, new LinearLayout.LayoutParams(-1, -2));
            }
            this.rowScroll.scrollTo(0, 0);
        }
        DsLayout.SideNav sideNav = this.sideNav;
        int tabIndex = this.model.tabIndex();
        if (!this.model.focusOnRows() && !this.backFocused) {
            z = true;
        }
        sideNav.setActive(tabIndex, z);
        this.backButton.setFocusLook(this.backFocused);
        Iterator<RowView> it = this.rowViews.iterator();
        while (it.hasNext()) {
            it.next().update();
        }
        this.pendingHolder.removeAllViews();
        if (this.model.restartPending()) {
            this.pendingHolder.addView(new DsControls.Badge(this.ds, "restart", Ds.tr("Restart the game to apply the changes", "Reinicie o jogo para aplicar as mudanças"), gameTheme.warn), new FrameLayout.LayoutParams(-2, -2, 16));
        }
        if (!this.model.focusOnRows() || this.model.rowIndex() >= this.rowViews.size()) {
            return;
        }
        final RowView rowView2 = this.rowViews.get(this.model.rowIndex());
        this.rowScroll.post(new Runnable() { // from class: io.github.belmantegu.ds.android.OptionsScreen$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                OptionsScreen.this.m70lambda$refresh$2$iogithubbelmantegudsandroidOptionsScreen(rowView2);
            }
        });
    }

    /* renamed from: lambda$refresh$2$io-github-belmantegu-ds-android-OptionsScreen, reason: not valid java name */
    /* synthetic */ void m70lambda$refresh$2$iogithubbelmantegudsandroidOptionsScreen(View view) {
        int top = view.getTop();
        int bottom = view.getBottom();
        int scrollY = this.rowScroll.getScrollY();
        int height = this.rowScroll.getHeight();
        if (top < scrollY) {
            this.rowScroll.smoothScrollTo(0, top);
        } else if (bottom > scrollY + height) {
            this.rowScroll.smoothScrollTo(0, bottom - height);
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:29:0x0052  */
    /* JADX WARN: Removed duplicated region for block: B:44:0x0071  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public boolean onKey(int r4, boolean r5) {
        /*
            r3 = this;
            r0 = 4
            r1 = 0
            r2 = 1
            if (r4 == r0) goto L49
            r0 = 66
            if (r4 == r0) goto L43
            r0 = 111(0x6f, float:1.56E-43)
            if (r4 == r0) goto L49
            r0 = 61
            if (r4 == r0) goto L40
            r0 = 62
            if (r4 == r0) goto L43
            r0 = 92
            if (r4 == r0) goto L3d
            r0 = 93
            if (r4 == r0) goto L40
            r0 = 96
            if (r4 == r0) goto L43
            r0 = 97
            if (r4 == r0) goto L49
            r0 = 102(0x66, float:1.43E-43)
            if (r4 == r0) goto L3d
            r0 = 103(0x67, float:1.44E-43)
            if (r4 == r0) goto L40
            switch(r4) {
                case 19: goto L3a;
                case 20: goto L37;
                case 21: goto L34;
                case 22: goto L31;
                case 23: goto L43;
                default: goto L30;
            }
        L30:
            return r1
        L31:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.RIGHT
            goto L4e
        L34:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.LEFT
            goto L4e
        L37:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.DOWN
            goto L4e
        L3a:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.UP
            goto L4e
        L3d:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.PREV_TAB
            goto L4e
        L40:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.NEXT_TAB
            goto L4e
        L43:
            if (r5 == 0) goto L46
            return r2
        L46:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.SELECT
            goto L4e
        L49:
            if (r5 == 0) goto L4c
            return r2
        L4c:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r4 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.BACK
        L4e:
            boolean r5 = r3.backFocused
            if (r5 == 0) goto L71
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r5 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.SELECT
            if (r4 == r5) goto L6b
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r5 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.BACK
            if (r4 != r5) goto L5b
            goto L6b
        L5b:
            r3.setBackFocused(r1)
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r5 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.DOWN
            if (r4 == r5) goto L6a
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r5 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.LEFT
            if (r4 == r5) goto L6a
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r5 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.RIGHT
            if (r4 != r5) goto L89
        L6a:
            return r2
        L6b:
            io.github.belmantegu.ds.android.OptionsScreen$Host r3 = r3.host
            r3.onClosed()
            return r2
        L71:
            io.github.belmantegu.ds.core.OptionsPresenter$Nav r5 = io.github.belmantegu.ds.core.OptionsPresenter.Nav.UP
            if (r4 != r5) goto L89
            io.github.belmantegu.ds.core.OptionsPresenter r5 = r3.model
            boolean r5 = r5.focusOnRows()
            if (r5 != 0) goto L89
            io.github.belmantegu.ds.core.OptionsPresenter r5 = r3.model
            int r5 = r5.tabIndex()
            if (r5 != 0) goto L89
            r3.setBackFocused(r2)
            return r2
        L89:
            io.github.belmantegu.ds.core.OptionsPresenter r5 = r3.model
            io.github.belmantegu.ds.core.OptionsPresenter$Outcome r4 = r5.nav(r4)
            r3.handle(r4)
            return r2
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.ds.android.OptionsScreen.onKey(int, boolean):boolean");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setBackFocused(boolean z) {
        this.backFocused = z;
        this.backButton.setFocusLook(z);
        this.sideNav.setActive(this.model.tabIndex(), (this.model.focusOnRows() || this.backFocused) ? false : true);
    }

    public boolean onMotion(MotionEvent motionEvent) {
        if ((motionEvent.getSource() & 16777232) == 0 || motionEvent.getAction() != 2) {
            return false;
        }
        float axisValue = motionEvent.getAxisValue(1);
        float axisValue2 = motionEvent.getAxisValue(16);
        float axisValue3 = motionEvent.getAxisValue(0);
        float axisValue4 = motionEvent.getAxisValue(15);
        int i = -1;
        int i2 = (axisValue < -0.6f || axisValue2 < -0.5f) ? -1 : (axisValue > 0.6f || axisValue2 > 0.5f) ? 1 : 0;
        if (axisValue3 >= -0.6f && axisValue4 >= -0.5f) {
            i = (axisValue3 > 0.6f || axisValue4 > 0.5f) ? 1 : 0;
        }
        int i3 = i2 != 0 ? i2 * 10 : i;
        if (i3 != this.lastStick) {
            if (i2 != 0) {
                onKey(i2 < 0 ? 19 : 20, false);
            } else if (i != 0) {
                onKey(i < 0 ? 21 : 22, false);
            }
        }
        this.lastStick = i3;
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void handle(OptionsPresenter.Outcome outcome) {
        OptionSpec lastOption = this.model.lastOption();
        int i = AnonymousClass1.$SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Outcome[outcome.ordinal()];
        if (i == 1) {
            this.host.onClosed();
            return;
        }
        if (i == 2) {
            refresh();
            if (lastOption != null) {
                this.host.onChanged(lastOption.id);
                return;
            }
            return;
        }
        if (i == 3) {
            refresh();
            if (lastOption != null) {
                this.host.onAction(lastOption.id);
                return;
            }
            return;
        }
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    final class RowView extends DsLayout.OptionRow {
        DsControls.ChoiceCards cards;
        TextView chip;
        DsControls.GhostButton ghost;
        final int index;
        TextView info;
        final OptionSpec row;
        DsControls.Segmented segmented;
        DsControls.Select select;
        DsControls.SliderBar slider;
        DsControls.Toggle toggle;

        RowView(Context context, OptionSpec optionSpec, final int i) {
            super(OptionsScreen.this.ds, i == 0);
            this.row = optionSpec;
            this.index = i;
            GameTheme gameTheme = OptionsScreen.this.ds.theme;
            if (optionSpec.restart) {
                addBadge(new DsControls.Badge(OptionsScreen.this.ds, "restart", Ds.tr("restarts", "reinicia"), gameTheme.warn));
            }
            if (optionSpec.experimental) {
                addBadge(new DsControls.Badge(OptionsScreen.this.ds, "warn", Ds.tr("EXPERIMENTAL", "EXPERIMENTAL"), gameTheme.danger));
            }
            buildControl(context);
            setClickable(true);
            setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.ds.android.OptionsScreen$RowView$$ExternalSyntheticLambda2
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    OptionsScreen.RowView.this.m72x64c7986e(i, view);
                }
            });
        }

        /* renamed from: lambda$new$0$io-github-belmantegu-ds-android-OptionsScreen$RowView, reason: not valid java name */
        /* synthetic */ void m72x64c7986e(int i, View view) {
            OptionsScreen.this.model.selectRow(OptionsScreen.this.model.tabIndex(), i);
            if (this.toggle != null || this.select != null || this.ghost != null) {
                OptionsScreen optionsScreen = OptionsScreen.this;
                optionsScreen.handle(optionsScreen.model.stepSelected(1));
            } else {
                OptionsScreen.this.refresh();
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void picked(int i) {
            OptionsScreen.this.setBackFocused(false);
            OptionsScreen.this.model.selectRow(OptionsScreen.this.model.tabIndex(), this.index);
            if (OptionsScreen.this.model.setChoice(this.row, i)) {
                OptionsScreen.this.host.onChanged(this.row.id);
            }
            OptionsScreen.this.refresh();
        }

        private void buildControl(Context context) {
            int i = AnonymousClass1.$SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind[this.row.kind.ordinal()];
            if (i == 1) {
                LinearLayout linearLayout = new LinearLayout(context);
                linearLayout.setGravity(16);
                DsControls.SliderBar sliderBar = new DsControls.SliderBar(OptionsScreen.this.ds);
                this.slider = sliderBar;
                sliderBar.setMax((this.row.max - this.row.min) / this.row.step);
                this.slider.setListener(new DsControls.SliderBar.Listener() { // from class: io.github.belmantegu.ds.android.OptionsScreen$RowView$$ExternalSyntheticLambda0
                    @Override // io.github.belmantegu.ds.android.DsControls.SliderBar.Listener
                    public final void changed(int i2, boolean z) {
                        OptionsScreen.RowView.this.m71x939c9038(i2, z);
                    }
                });
                linearLayout.addView(this.slider, new LinearLayout.LayoutParams(0, OptionsScreen.this.ds.touch(), 1.0f));
                TextView text = OptionsScreen.this.ds.text("", 1.5f, OptionsScreen.this.ds.theme.fg, OptionsScreen.this.ds.ui);
                this.chip = text;
                text.setGravity(17);
                this.chip.setMinWidth(OptionsScreen.this.ds.px(10.0f));
                this.chip.setBackground(OptionsScreen.this.ds.rounded(OptionsScreen.this.ds.theme.surface, OptionsScreen.this.ds.theme.rSm));
                this.chip.setPadding(OptionsScreen.this.ds.px(1.0f), OptionsScreen.this.ds.sp(0.5f), OptionsScreen.this.ds.px(1.0f), OptionsScreen.this.ds.sp(0.5f));
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
                layoutParams.leftMargin = OptionsScreen.this.ds.px(1.2f);
                linearLayout.addView(this.chip, layoutParams);
                setControl(linearLayout, -1);
                return;
            }
            if (i == 2) {
                DsControls.GhostButton ghostButton = new DsControls.GhostButton(OptionsScreen.this.ds, this.row.icon);
                this.ghost = ghostButton;
                setControl(ghostButton, -2);
                return;
            }
            if (i == 3) {
                TextView text2 = OptionsScreen.this.ds.text("", 1.8f, OptionsScreen.this.ds.theme.fg, OptionsScreen.this.ds.ui);
                this.info = text2;
                setControl(text2, -2);
                return;
            }
            if (this.row.kind == OptionSpec.Kind.TOGGLE || OptionsScreen.this.model.toggleLike(this.row)) {
                DsControls.Toggle toggle = new DsControls.Toggle(OptionsScreen.this.ds);
                this.toggle = toggle;
                setControl(toggle, -2);
                return;
            }
            List<String> choiceNames = OptionsScreen.this.model.choiceNames(this.row);
            if (this.row.style == OptionSpec.Style.CARDS) {
                DsControls.ChoiceCards choiceCards = new DsControls.ChoiceCards(OptionsScreen.this.ds, OptionsScreen.this.model.cardIcons(this.row), (String[]) choiceNames.toArray(new String[0]), OptionsScreen.this.model.cardNotes(this.row));
                this.cards = choiceCards;
                choiceCards.setListener(new DsControls.IndexListener() { // from class: io.github.belmantegu.ds.android.OptionsScreen$RowView$$ExternalSyntheticLambda1
                    @Override // io.github.belmantegu.ds.android.DsControls.IndexListener
                    public final void picked(int i2) {
                        OptionsScreen.RowView.this.picked(i2);
                    }
                });
                setControl(this.cards, -1);
                return;
            }
            Iterator<String> it = choiceNames.iterator();
            int i2 = 0;
            while (it.hasNext()) {
                i2 += it.next().length();
            }
            if (this.row.style == OptionSpec.Style.AUTO && choiceNames.size() <= 4 && choiceNames.size() > 1 && i2 <= 32) {
                DsControls.Segmented segmented = new DsControls.Segmented(OptionsScreen.this.ds, (String[]) choiceNames.toArray(new String[0]));
                this.segmented = segmented;
                segmented.setListener(new DsControls.IndexListener() { // from class: io.github.belmantegu.ds.android.OptionsScreen$RowView$$ExternalSyntheticLambda1
                    @Override // io.github.belmantegu.ds.android.DsControls.IndexListener
                    public final void picked(int i22) {
                        OptionsScreen.RowView.this.picked(i22);
                    }
                });
                if (this.segmented.wantedWidth() > OptionsScreen.this.ds.px(34.0f)) {
                    this.segmented = null;
                }
            }
            View view = this.segmented;
            if (view != null) {
                setControl(view, -2);
                return;
            }
            DsControls.Select select = new DsControls.Select(OptionsScreen.this.ds);
            this.select = select;
            setControl(select, -2);
        }

        /* renamed from: lambda$buildControl$1$io-github-belmantegu-ds-android-OptionsScreen$RowView, reason: not valid java name */
        /* synthetic */ void m71x939c9038(int i, boolean z) {
            if (z) {
                OptionsScreen.this.setBackFocused(false);
                OptionsScreen.this.model.selectRow(OptionsScreen.this.model.tabIndex(), this.index);
                OptionsPresenter optionsPresenter = OptionsScreen.this.model;
                OptionSpec optionSpec = this.row;
                if (optionsPresenter.setRange(optionSpec, optionSpec.min + (i * this.row.step))) {
                    OptionsScreen.this.host.onChanged(this.row.id);
                }
                OptionsScreen.this.refresh();
            }
        }

        void update() {
            String str;
            setFocused(OptionsScreen.this.model.focusOnRows() && OptionsScreen.this.model.rowIndex() == this.index && OptionsScreen.this.model.tabIndex() == OptionsScreen.this.shownTab);
            String label = OptionsScreen.this.model.label(this.row);
            String valueText = OptionsScreen.this.model.valueText(this.row);
            setTexts(label, OptionsScreen.this.model.description(this.row), OptionsScreen.this.model.disabled(this.row) && this.row.kind != OptionSpec.Kind.ACTION);
            if (this.row.kind == OptionSpec.Kind.ACTION || valueText.isEmpty()) {
                str = "";
            } else {
                str = ": " + valueText;
            }
            String str2 = label + str;
            DsControls.Toggle toggle = this.toggle;
            if (toggle != null) {
                toggle.setOn(OptionsScreen.this.model.toggleOn(this.row));
                this.toggle.setContentDescription(label + ": " + OptionsScreen.this.model.onOffText(OptionsScreen.this.model.toggleOn(this.row)));
            }
            DsControls.Segmented segmented = this.segmented;
            if (segmented != null) {
                segmented.setSelected(OptionsScreen.this.model.choiceIndex(this.row));
                this.segmented.setContentDescription(str2);
            }
            DsControls.Select select = this.select;
            if (select != null) {
                select.setValue(valueText);
                this.select.setContentDescription(str2);
            }
            DsControls.ChoiceCards choiceCards = this.cards;
            if (choiceCards != null) {
                choiceCards.setSelected(OptionsScreen.this.model.choiceIndex(this.row));
                this.cards.setContentDescription(str2);
            }
            DsControls.SliderBar sliderBar = this.slider;
            if (sliderBar != null) {
                sliderBar.setProgress((OptionsScreen.this.model.intValue(this.row) - this.row.min) / this.row.step);
                this.chip.setText(valueText);
                this.slider.setContentDescription(str2);
            }
            DsControls.GhostButton ghostButton = this.ghost;
            if (ghostButton != null) {
                ghostButton.setCaption(valueText);
                this.ghost.setContentDescription(label + ", " + valueText);
                this.ghost.setAlpha(OptionsScreen.this.model.disabled(this.row) ? 0.5f : 1.0f);
            }
            TextView textView = this.info;
            if (textView != null) {
                textView.setText(valueText);
            }
        }
    }

    /* renamed from: io.github.belmantegu.ds.android.OptionsScreen$1, reason: invalid class name */
    static /* synthetic */ class AnonymousClass1 {
        static final /* synthetic */ int[] $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind;
        static final /* synthetic */ int[] $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Outcome;

        static {
            int[] iArr = new int[OptionSpec.Kind.values().length];
            $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind = iArr;
            try {
                iArr[OptionSpec.Kind.SLIDER.ordinal()] = 1;
            } catch (NoSuchFieldError unused) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind[OptionSpec.Kind.ACTION.ordinal()] = 2;
            } catch (NoSuchFieldError unused2) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind[OptionSpec.Kind.INFO.ordinal()] = 3;
            } catch (NoSuchFieldError unused3) {
            }
            int[] iArr2 = new int[OptionsPresenter.Outcome.values().length];
            $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Outcome = iArr2;
            try {
                iArr2[OptionsPresenter.Outcome.CLOSE.ordinal()] = 1;
            } catch (NoSuchFieldError unused4) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Outcome[OptionsPresenter.Outcome.CHANGED.ordinal()] = 2;
            } catch (NoSuchFieldError unused5) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Outcome[OptionsPresenter.Outcome.ACTION.ordinal()] = 3;
            } catch (NoSuchFieldError unused6) {
            }
        }
    }
}
