package io.github.belmantegu.dsold.core;

/* loaded from: classes.dex */
public final class DsSize {
    public static final DsSize L = new DsSize(5.4f, 3.0f, 2.4f, 1.5f, 26.0f, 1.3f, 1);
    public static final DsSize M = new DsSize(4.4f, 2.4f, 1.8f, 1.6f, 12.0f, 0.9f, 1);
    public static final DsSize S = new DsSize(3.6f, 2.0f, 1.5f, 1.2f, 9.0f, 0.7f, 0);
    public final float font;
    public final float gap;
    public final float h;
    public final float icon;
    public final float minW;
    public final float pad;
    public final int radius;

    private DsSize(float f, float f2, float f3, float f4, float f5, float f6, int i) {
        this.h = f;
        this.icon = f2;
        this.font = f3;
        this.pad = f4;
        this.minW = f5;
        this.gap = f6;
        this.radius = i;
    }
}
