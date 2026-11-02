package io.github.belmantegu.dsold.core;

/* loaded from: classes.dex */
public final class MenuEntry {
    public final String hint;
    public final String icon;
    public final String id;
    public final String label;

    public MenuEntry(String str, String str2, String str3, String str4) {
        this.id = str;
        this.icon = str2;
        this.label = str3;
        this.hint = str4 == null ? "" : str4;
    }

    public MenuEntry(String str, String str2, String str3) {
        this(str, str2, str3, "");
    }
}
