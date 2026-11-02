package io.github.belmantegu.dsold.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/* loaded from: classes.dex */
public final class HomeSpec {
    public final Hint detailsHint;
    public final String detailsLabel;
    public final String fallbackTitle;
    public final List<Hint> hints;
    public final Hint importHint;
    public final String importLabel;
    public final String kicker;
    public final List<MenuEntry> menu;
    public final String versionText;

    public static final class Hint {
        public final String caption;
        public final int color;
        public final String letter;

        public Hint(String str, String str2, int i) {
            this.letter = str;
            this.caption = str2;
            this.color = i;
        }
    }

    public HomeSpec(String str, String str2, List<MenuEntry> list, List<Hint> list2, Hint hint, Hint hint2, String str3, String str4, String str5) {
        this.kicker = str;
        this.fallbackTitle = str2;
        this.menu = Collections.unmodifiableList(new ArrayList(list));
        this.hints = Collections.unmodifiableList(new ArrayList(list2));
        this.importHint = hint;
        this.detailsHint = hint2;
        this.importLabel = str3;
        this.detailsLabel = str4;
        this.versionText = str5;
    }
}
