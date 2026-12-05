package io.github.belmantegu.castlevaniarecomp;

import io.github.belmantegu.castlevaniarecomp.Props;
import io.github.belmantegu.dsold.android.DsNotice;
import io.github.belmantegu.dsold.core.MiniJson;
import io.github.belmantegu.dsold.core.OptionSpec;
import io.github.belmantegu.dsold.core.OptionsPresenter;
import io.github.belmantegu.dsold.core.TabSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public final class OptionsModel implements OptionsPresenter {
    private final Env env;
    private boolean inRows;
    private OptionSpec lastRow;
    private int row;
    private final Backend store;
    private int tab;
    private final List<Props.Prop> props = Props.all();
    private final List<TabSpec> tabs = new ArrayList();

    interface Backend {
        String app(String str);

        String cfg(String str);

        ControlLayout layout();

        void layoutChanged();

        void setApp(String str, String str2);

        void setCfg(String str, String str2);
    }

    interface Env {
        boolean channelsAvailable();

        boolean driversAvailable();

        boolean driversSupported();

        String external(String str);

        boolean feedbackAvailable();

        boolean inGame();
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public boolean restartPending() {
        return false;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String tabWarning(TabSpec tabSpec) {
        return null;
    }

    static String actionIcon(String str) {
        str.hashCode();
        switch (str) {
            case "driver":
                return "driver";
            case "import":
                return "folder";
            case "yt_bruno":
            case "yt_belmante":
                return "link";
            case "gpu_info":
                return "eye";
            case "layout":
            case "mirror":
                return "layout";
            case "report":
                return "share";
            case "clearcache":
            case "diag":
                return "archive";
            case "reportdel":
            case "wipe":
                return "trash";
            case "driver_download":
                return "download";
            case "resetlayout":
            case "reset":
                return "reset";
            case "logpath":
            case "licenses":
            case "reportview":
                return "eye";
            case "consent":
                return "about";
            case "credits":
                return "heart";
            case "driver_test":
                return "flask";
            case "save_import":
            case "driver_import":
                return "upload";
            case "save_export":
                return "download";
            default:
                return "go";
        }
    }

    static String tabIcon(String str) {
        str.hashCode();
        switch (str) {
            case "driver":
                return "driver";
            case "controls":
                return "pad";
            case "data":
                return "folder";
            case "diag":
                return "diag";
            case "perf":
                return "perf";
            case "audio":
                return "play";
            case "image":
                return "video";
            default:
                return "about";
        }
    }

    OptionsModel(Backend backend, Env env) {
        OptionSpec optionSpec;
        Props.Prop find;
        this.store = backend;
        this.env = env;
        // The keys written explicitly (console mode, GPU submits) get their line now when config.txt lacks it, so what
        // the screen shows is what the runtime reads (platform_android.cpp: config.txt first, variant.txt after).
        for (Props.Prop p : this.props) {
            if (p.explicit && p.store == Props.Store.CONFIG && backend.cfg(p.key) == null) {
                backend.setCfg(p.key, p.dflt);
            }
        }
        boolean equals = "1".equals(backend.app("ui_advanced"));
        for (String str : Props.TABS) {
            if (!str.equals("driver") || env.driversAvailable()) {
                ArrayList arrayList = new ArrayList();
                boolean z = false;
                for (Props.Prop prop : this.props) {
                    if (prop.tab.equals(str) && (!prop.advanced || equals)) {
                        if (prop.requires == null || ((find = Props.find(this.props, prop.requires)) != null && isOn(find))) {
                            if (!inGameHidden(prop)) {
                                if (prop.kind == Props.Kind.ACTION || prop.kind == Props.Kind.INFO) {
                                    OptionSpec info = prop.kind == Props.Kind.INFO ? OptionSpec.info(prop.id) : OptionSpec.action(prop.id, actionIcon(prop.id));
                                    if (!isFeedback(prop.id) || env.feedbackAvailable()) {
                                        arrayList.add(info);
                                    }
                                } else {
                                    int i = AnonymousClass1.$SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Kind[prop.kind.ordinal()];
                                    if (i == 1) {
                                        optionSpec = OptionSpec.toggle(prop.id, prop.restart);
                                    } else if (i == 2) {
                                        optionSpec = OptionSpec.slider(prop.id, prop.min, prop.max, prop.step);
                                    } else {
                                        optionSpec = OptionSpec.choice(prop.id, prop.values.length >= 5 ? OptionSpec.Style.SELECT : OptionSpec.Style.AUTO, prop.restart);
                                    }
                                    optionSpec = prop.experimental ? optionSpec.asExperimental() : optionSpec;
                                    if (!prop.id.equals("channels") || env.channelsAvailable()) {
                                        arrayList.add(optionSpec);
                                    }
                                    z = true;
                                }
                            }
                        }
                    }
                }
                if (str.equals("driver")) {
                    arrayList.add(OptionSpec.action("reset", actionIcon("reset")));
                } else if (z && !str.equals("data")) {
                    arrayList.add(OptionSpec.action("reset", actionIcon("reset")));
                }
                this.tabs.add(new TabSpec(str, tabIcon(str), arrayList));
            }
        }
    }

    private boolean inGameHidden(Props.Prop prop) {
        return this.env.inGame() && (prop.id.equals("import") || prop.id.equals("wipe"));
    }

    private static boolean isFeedback(String str) {
        return str.equals("report") || str.equals("reportdel") || str.equals("consent");
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public List<TabSpec> tabs() {
        return Collections.unmodifiableList(this.tabs);
    }

    TabSpec tab() {
        return this.tabs.get(this.tab);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public int tabIndex() {
        return this.tab;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public int rowIndex() {
        return this.row;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public boolean focusOnRows() {
        return this.inRows;
    }

    OptionSpec selectedRow() {
        return this.tabs.get(this.tab).options.get(this.row);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public OptionSpec lastOption() {
        return this.lastRow;
    }

    Props.Prop prop(String str) {
        return Props.find(this.props, str);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String tabTitle(TabSpec tabSpec) {
        return OptionsText.tabName(tabSpec.id);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String tabNote(TabSpec tabSpec) {
        return "";  // no explanation text under the tabs or the options (the user's choice, 2026-12-04)
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String label(OptionSpec optionSpec) {
        return OptionsText.label(optionSpec.id);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String description(OptionSpec optionSpec) {
        return "";
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String onOffText(boolean z) {
        return OptionsText.onOff(z);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String versionText() {
        String external = this.env.external("version");
        String s = Lang.s("Version ", "Versão ");
        if (external == null) {
            external = "";
        }
        return s + external;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String[] cardIcons(OptionSpec optionSpec) {
        return new String[0];
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String[] cardNotes(OptionSpec optionSpec) {
        return new String[0];
    }

    private String raw(Props.Prop prop) {
        int i = AnonymousClass1.$SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Store[prop.store.ordinal()];
        if (i == 1) {
            return this.store.cfg(prop.key);
        }
        if (i != 2) {
            return null;
        }
        return this.store.app(prop.key);
    }

    int index(Props.Prop prop) {
        if (AnonymousClass1.$SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Store[prop.store.ordinal()] == 3) {
            if (prop.id.equals("touch_show")) {
                return this.store.layout().visible ? 1 : 0;
            }
            return 0;
        }
        String raw = raw(prop);
        if (raw == null) {
            raw = prop.dflt;
        }
        int indexOf = prop.indexOf(raw);
        if (indexOf < 0) {
            indexOf = prop.indexOf(prop.dflt);
        }
        return Math.max(indexOf, 0);
    }

    boolean isOn(Props.Prop prop) {
        return prop.kind == Props.Kind.TOGGLE && index(prop) == 1;
    }

    private boolean write(Props.Prop prop, int i) {
        if (i >= 0 && i < prop.values.length && i != index(prop)) {
            String str = prop.values[i];
            String str2 = prop.dflt;
            if (!prop.explicit && (str == null ? str2 == null : str.equals(str2))) {
                str = null;
            }
            if (prop.store == Props.Store.CONFIG) {
                this.store.setCfg(prop.key, str);
            } else if (prop.store == Props.Store.APP) {
                this.store.setApp(prop.key, str);
            }
            return true;
        }
        return false;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public boolean toggleLike(OptionSpec optionSpec) {
        return optionSpec.kind == OptionSpec.Kind.TOGGLE;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public boolean toggleOn(OptionSpec optionSpec) {
        Props.Prop prop = prop(optionSpec.id);
        return prop != null && prop.kind == Props.Kind.TOGGLE && index(prop) == 1;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public int intValue(OptionSpec optionSpec) {
        ControlLayout layout = this.store.layout();
        String str = optionSpec.id;
        str.hashCode();
        if (str.equals("opacity")) {
            return Math.round(layout.globalOpacity * 100.0f);
        }
        if (str.equals("size")) {
            return Math.round(layout.globalSize * 100.0f);
        }
        return 0;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public boolean setRange(OptionSpec optionSpec, int i) {
        int max = Math.max(optionSpec.min, Math.min(optionSpec.max, Math.round(i / optionSpec.step) * optionSpec.step));
        if (max == intValue(optionSpec)) {
            return false;
        }
        ControlLayout layout = this.store.layout();
        if (optionSpec.id.equals("opacity")) {
            layout.globalOpacity = max / 100.0f;
        } else {
            if (!optionSpec.id.equals("size")) {
                return false;
            }
            layout.globalSize = max / 100.0f;
        }
        this.store.layoutChanged();
        return true;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public List<String> choiceNames(OptionSpec optionSpec) {
        ArrayList arrayList = new ArrayList();
        Props.Prop prop = prop(optionSpec.id);
        if (prop != null && optionSpec.kind == OptionSpec.Kind.CHOICE) {
            for (String str : (!Lang.portuguese() || prop.pt == null) ? prop.en : prop.pt) {
                arrayList.add(str);
            }
        }
        return arrayList;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public int choiceIndex(OptionSpec optionSpec) {
        Props.Prop prop = prop(optionSpec.id);
        if (prop == null || optionSpec.kind != OptionSpec.Kind.CHOICE) {
            return -1;
        }
        return index(prop);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public boolean setChoice(OptionSpec optionSpec, int i) {
        Props.Prop prop = prop(optionSpec.id);
        return prop != null && optionSpec.kind == OptionSpec.Kind.CHOICE && write(prop, i);
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public String valueText(OptionSpec optionSpec) {
        Props.Prop prop = prop(optionSpec.id);
        int i = AnonymousClass1.$SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind[optionSpec.kind.ordinal()];
        if (i == 1) {
            return OptionsText.onOff(toggleOn(optionSpec));
        }
        if (i == 2) {
            return intValue(optionSpec) + "%";
        }
        if (i == 3) {
            List<String> choiceNames = choiceNames(optionSpec);
            int choiceIndex = choiceIndex(optionSpec);
            return (choiceIndex < 0 || choiceIndex >= choiceNames.size()) ? "" : choiceNames.get(choiceIndex);
        }
        if (i == 4) {
            String external = this.env.external(optionSpec.id);
            return external == null ? "" : external;
        }
        String external2 = this.env.external(optionSpec.id);
        return (external2 == null || external2.isEmpty()) ? (prop != null || optionSpec.id.equals("reset")) ? OptionsText.actionCaption(optionSpec.id) : "" : external2;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public boolean disabled(OptionSpec optionSpec) {
        if (optionSpec.kind == OptionSpec.Kind.INFO) {
            return true;
        }
        String str = optionSpec.id;
        str.hashCode();
        switch (str) {
            case "driver":
            case "driver_download":
            case "driver_test":
            case "driver_import":
                return !this.env.driversSupported();
            default:
                return false;
        }
    }

    boolean step(OptionSpec optionSpec, int i) {
        if (optionSpec.kind == OptionSpec.Kind.ACTION || optionSpec.kind == OptionSpec.Kind.INFO) {
            return false;
        }
        if (optionSpec.kind == OptionSpec.Kind.SLIDER) {
            return setRange(optionSpec, intValue(optionSpec) + (i * optionSpec.step));
        }
        Props.Prop prop = prop(optionSpec.id);
        if (prop == null) {
            return false;
        }
        if (optionSpec.kind == OptionSpec.Kind.TOGGLE) {
            if (prop.store == Props.Store.LAYOUT) {
                ControlLayout r4 = this.store.layout();
                r4.visible = !r4.visible;
                this.store.layoutChanged();
                return true;
            }
            return write(prop, 1 - index(prop));
        }
        int length = prop.values.length;
        return write(prop, (((index(prop) + i) % length) + length) % length);
    }

    void resetTab(String str) {
        boolean z = false;
        for (Props.Prop prop : this.props) {
            if (prop.tab.equals(str)) {
                if (prop.store == Props.Store.CONFIG) {
                    this.store.setCfg(prop.key, prop.explicit ? prop.dflt : null);
                } else if (prop.store == Props.Store.APP) {
                    if (!prop.id.equals("advanced") || str.equals("about")) {
                        this.store.setApp(prop.key, null);
                    }
                } else if (prop.store == Props.Store.LAYOUT) {
                    ControlLayout layout = this.store.layout();
                    layout.globalOpacity = 0.85f;
                    layout.globalSize = 1.0f;
                    layout.visible = true;
                    z = true;
                }
            }
        }
        if (z) {
            this.store.layoutChanged();
        }
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public void selectTab(int i) {
        this.tab = Math.max(0, Math.min(this.tabs.size() - 1, i));
        this.row = 0;
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public void selectRow(int i, int i2) {
        selectTab(i);
        this.row = Math.max(0, Math.min(this.tabs.get(this.tab).options.size() - 1, i2));
        this.inRows = true;
    }

    void reset() {
        this.tab = 0;
        this.row = 0;
        this.inRows = false;
        this.lastRow = null;
    }

    // A controller / keyboard on the Options screen (touch goes through the rows' own listeners). The decompiled body
    // had lost its outcomes (every key returned MOVED: A did nothing on a row, B never closed the screen).
    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public OptionsPresenter.Outcome nav(OptionsPresenter.Nav nav) {
        this.lastRow = null;
        int size = this.tabs.get(this.tab).options.size();
        boolean rows = this.inRows && size > 0;
        switch (nav) {
            case PREV_TAB:
            case NEXT_TAB:
                selectTab(((this.tab + (nav != OptionsPresenter.Nav.PREV_TAB ? 1 : -1)) + this.tabs.size()) % this.tabs.size());
                this.inRows = false;
                return OptionsPresenter.Outcome.MOVED;
            case UP:
            case DOWN: {
                int i = nav != OptionsPresenter.Nav.UP ? 1 : -1;
                if (rows) {
                    this.row = ((this.row + i) + size) % size;
                } else {
                    selectTab(((this.tab + i) + this.tabs.size()) % this.tabs.size());
                }
                return OptionsPresenter.Outcome.MOVED;
            }
            case LEFT:
            case RIGHT: {
                if (!rows) {
                    if (nav == OptionsPresenter.Nav.RIGHT && size > 0) {
                        this.inRows = true;
                    }
                    return OptionsPresenter.Outcome.MOVED;
                }
                OptionSpec.Kind kind = selectedRow().kind;
                if (kind == OptionSpec.Kind.CHOICE || kind == OptionSpec.Kind.SLIDER) {
                    return stepSelected(nav == OptionsPresenter.Nav.RIGHT ? 1 : -1);
                }
                if (nav == OptionsPresenter.Nav.LEFT) {
                    this.inRows = false;
                }
                return OptionsPresenter.Outcome.MOVED;
            }
            case SELECT:
                if (!rows) {
                    if (size > 0) {
                        this.inRows = true;
                    }
                    return OptionsPresenter.Outcome.MOVED;
                }
                return stepSelected(1);
            default:  // BACK
                if (this.inRows) {
                    this.inRows = false;
                    return OptionsPresenter.Outcome.MOVED;
                }
                return OptionsPresenter.Outcome.CLOSE;
        }
    }

    /* renamed from: io.github.belmantegu.castlevaniarecomp.OptionsModel$1, reason: invalid class name */
    static /* synthetic */ class AnonymousClass1 {
        static final /* synthetic */ int[] $SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Kind;
        static final /* synthetic */ int[] $SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Store;
        static final /* synthetic */ int[] $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind;
        static final /* synthetic */ int[] $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav;

        static {
            int[] iArr = new int[OptionsPresenter.Nav.values().length];
            $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav = iArr;
            try {
                iArr[OptionsPresenter.Nav.PREV_TAB.ordinal()] = 1;
            } catch (NoSuchFieldError unused) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav[OptionsPresenter.Nav.NEXT_TAB.ordinal()] = 2;
            } catch (NoSuchFieldError unused2) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav[OptionsPresenter.Nav.UP.ordinal()] = 3;
            } catch (NoSuchFieldError unused3) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav[OptionsPresenter.Nav.DOWN.ordinal()] = 4;
            } catch (NoSuchFieldError unused4) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav[OptionsPresenter.Nav.LEFT.ordinal()] = 5;
            } catch (NoSuchFieldError unused5) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav[OptionsPresenter.Nav.RIGHT.ordinal()] = 6;
            } catch (NoSuchFieldError unused6) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionsPresenter$Nav[OptionsPresenter.Nav.SELECT.ordinal()] = 7;
            } catch (NoSuchFieldError unused7) {
            }
            int[] iArr2 = new int[OptionSpec.Kind.values().length];
            $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind = iArr2;
            try {
                iArr2[OptionSpec.Kind.TOGGLE.ordinal()] = 1;
            } catch (NoSuchFieldError unused8) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind[OptionSpec.Kind.SLIDER.ordinal()] = 2;
            } catch (NoSuchFieldError unused9) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind[OptionSpec.Kind.CHOICE.ordinal()] = 3;
            } catch (NoSuchFieldError unused10) {
            }
            try {
                $SwitchMap$io$github$belmantegu$ds$core$OptionSpec$Kind[OptionSpec.Kind.INFO.ordinal()] = 4;
            } catch (NoSuchFieldError unused11) {
            }
            int[] iArr3 = new int[Props.Store.values().length];
            $SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Store = iArr3;
            try {
                iArr3[Props.Store.CONFIG.ordinal()] = 1;
            } catch (NoSuchFieldError unused12) {
            }
            try {
                $SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Store[Props.Store.APP.ordinal()] = 2;
            } catch (NoSuchFieldError unused13) {
            }
            try {
                $SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Store[Props.Store.LAYOUT.ordinal()] = 3;
            } catch (NoSuchFieldError unused14) {
            }
            int[] iArr4 = new int[Props.Kind.values().length];
            $SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Kind = iArr4;
            try {
                iArr4[Props.Kind.TOGGLE.ordinal()] = 1;
            } catch (NoSuchFieldError unused15) {
            }
            try {
                $SwitchMap$io$github$belmantegu$castlevaniarecomp$Props$Kind[Props.Kind.SLIDER.ordinal()] = 2;
            } catch (NoSuchFieldError unused16) {
            }
        }
    }

    @Override // io.github.belmantegu.dsold.core.OptionsPresenter
    public OptionsPresenter.Outcome stepSelected(int i) {
        OptionSpec selectedRow = selectedRow();
        this.lastRow = selectedRow;
        return selectedRow.kind == OptionSpec.Kind.INFO ? OptionsPresenter.Outcome.NONE : selectedRow.kind == OptionSpec.Kind.ACTION ? i > 0 ? OptionsPresenter.Outcome.ACTION : OptionsPresenter.Outcome.NONE : step(selectedRow, i) ? OptionsPresenter.Outcome.CHANGED : OptionsPresenter.Outcome.NONE;
    }

    List<String> allKeys() {
        ArrayList arrayList = new ArrayList();
        Iterator<TabSpec> it = this.tabs.iterator();
        while (it.hasNext()) {
            for (OptionSpec optionSpec : it.next().options) {
                if (!arrayList.contains(optionSpec.id)) {
                    arrayList.add(optionSpec.id);
                }
            }
        }
        return arrayList;
    }
}
