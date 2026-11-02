package io.github.belmantegu.dsold.core;

import java.util.function.BooleanSupplier;

/* loaded from: classes.dex */
public final class OptionSpec {
    public final String defaultValue;
    public final boolean experimental;
    public final String icon;
    public final String id;
    public final Kind kind;
    public final int max;
    public final int min;
    public final boolean restart;
    public final int step;
    public final Style style;
    private final BooleanSupplier visible;

    public enum Kind {
        TOGGLE,
        CHOICE,
        SLIDER,
        ACTION,
        INFO
    }

    public enum Style {
        AUTO,
        CARDS,
        SELECT
    }

    public OptionSpec(String str, Kind kind, Style style, String str2, String str3, boolean z, boolean z2, int i, int i2, int i3, BooleanSupplier booleanSupplier) {
        this.id = str;
        this.kind = kind;
        this.style = style;
        this.icon = str2;
        this.defaultValue = str3;
        this.restart = z;
        this.experimental = z2;
        this.min = i;
        this.max = i2;
        this.step = i3;
        this.visible = booleanSupplier;
    }

    public boolean isVisible() {
        BooleanSupplier booleanSupplier = this.visible;
        return booleanSupplier == null || booleanSupplier.getAsBoolean();
    }

    public static OptionSpec toggle(String str, boolean z) {
        return new OptionSpec(str, Kind.TOGGLE, Style.AUTO, null, null, z, false, 0, 0, 0, null);
    }

    public static OptionSpec choice(String str, Style style, boolean z) {
        return new OptionSpec(str, Kind.CHOICE, style, null, null, z, false, 0, 0, 0, null);
    }

    public static OptionSpec slider(String str, int i, int i2, int i3) {
        return new OptionSpec(str, Kind.SLIDER, Style.AUTO, null, null, false, false, i, i2, i3, null);
    }

    public static OptionSpec action(String str, String str2) {
        return new OptionSpec(str, Kind.ACTION, Style.AUTO, str2, null, false, false, 0, 0, 0, null);
    }

    public static OptionSpec info(String str) {
        return new OptionSpec(str, Kind.INFO, Style.AUTO, null, null, false, false, 0, 0, 0, null);
    }

    public OptionSpec when(BooleanSupplier booleanSupplier) {
        return new OptionSpec(this.id, this.kind, this.style, this.icon, this.defaultValue, this.restart, this.experimental, this.min, this.max, this.step, booleanSupplier);
    }

    public OptionSpec withDefault(String str) {
        return new OptionSpec(this.id, this.kind, this.style, this.icon, str, this.restart, this.experimental, this.min, this.max, this.step, this.visible);
    }

    public OptionSpec asExperimental() {
        return new OptionSpec(this.id, this.kind, this.style, this.icon, this.defaultValue, this.restart, true, this.min, this.max, this.step, this.visible);
    }
}
