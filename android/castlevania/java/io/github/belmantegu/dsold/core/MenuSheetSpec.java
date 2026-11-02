package io.github.belmantegu.dsold.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/* loaded from: classes.dex */
public final class MenuSheetSpec {
    public final List<MenuEntry> entries;
    public final String footer;
    public final String pill;
    public final String subtitle;
    public final String title;

    public MenuSheetSpec(String str, String str2, List<MenuEntry> list, String str3, String str4) {
        this.title = str;
        this.subtitle = str2;
        this.entries = Collections.unmodifiableList(new ArrayList(list));
        this.footer = str3 == null ? "" : str3;
        this.pill = str4;
    }
}
