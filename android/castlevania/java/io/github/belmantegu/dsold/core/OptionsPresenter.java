package io.github.belmantegu.dsold.core;

import java.util.List;

/* loaded from: classes.dex */
public interface OptionsPresenter {

    public enum Nav {
        UP,
        DOWN,
        LEFT,
        RIGHT,
        SELECT,
        BACK,
        PREV_TAB,
        NEXT_TAB
    }

    public enum Outcome {
        NONE,
        MOVED,
        CHANGED,
        ACTION,
        CLOSE
    }

    String[] cardIcons(OptionSpec optionSpec);

    String[] cardNotes(OptionSpec optionSpec);

    int choiceIndex(OptionSpec optionSpec);

    List<String> choiceNames(OptionSpec optionSpec);

    String description(OptionSpec optionSpec);

    boolean disabled(OptionSpec optionSpec);

    boolean focusOnRows();

    int intValue(OptionSpec optionSpec);

    String label(OptionSpec optionSpec);

    OptionSpec lastOption();

    Outcome nav(Nav nav);

    String onOffText(boolean z);

    boolean restartPending();

    int rowIndex();

    void selectRow(int i, int i2);

    void selectTab(int i);

    boolean setChoice(OptionSpec optionSpec, int i);

    boolean setRange(OptionSpec optionSpec, int i);

    Outcome stepSelected(int i);

    int tabIndex();

    String tabNote(TabSpec tabSpec);

    String tabTitle(TabSpec tabSpec);

    String tabWarning(TabSpec tabSpec);

    List<TabSpec> tabs();

    boolean toggleLike(OptionSpec optionSpec);

    boolean toggleOn(OptionSpec optionSpec);

    String valueText(OptionSpec optionSpec);

    String versionText();
}
