package io.github.belmantegu.dsold.core;

/* loaded from: classes.dex */
public final class GameTheme {
    public static final int BAD = -42428;
    public static final int BLACK = -16777216;
    public static final int CAUTION = -12242;
    public static final int OK = -8462230;
    public static final int PAD_A = -13722049;
    public static final int PAD_B = -4049621;
    public static final int PAD_X = -13668389;
    public static final int PAD_Y = -4617710;
    public static final int PRESS_ADD = 4730880;
    public static final float S1 = 0.5f;
    public static final float S2 = 1.0f;
    public static final float S3 = 1.5f;
    public static final float S4 = 2.5f;
    public static final float S5 = 4.0f;
    public static final int WHITE = -1;
    public final int accent;
    public final int accentFg;
    public final int bg;
    public final String brand;
    public final String brandShort;
    public final int danger;
    public final int dim;
    public final int fg;
    public final int focus;
    public final int glow;
    public final String id;
    public final int line;
    public final float rLg;
    public final float rMd;
    public final float rSm;
    public final int[] sel;
    public final int selFg;
    public final int side;
    public final int surface;
    public final int surface2;
    public final String titleFont;
    public final float titleSpacing;
    public final String uiFont;
    public final boolean upperTitles;
    public final int warn;

    public GameTheme(String str, String str2, String str3, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8, int i9, int i10, int i11, int i12, int[] iArr, int i13, int i14, float f, float f2, float f3, String str4, String str5, boolean z, float f4) {
        this.id = str;
        this.brand = str2;
        this.brandShort = str3;
        this.bg = i;
        this.side = i2;
        this.surface = i3;
        this.surface2 = i4;
        this.line = i5;
        this.fg = i6;
        this.dim = i7;
        this.accent = i8;
        this.accentFg = i9;
        this.focus = i10;
        this.warn = i11;
        this.danger = i12;
        this.sel = iArr;
        this.selFg = i13;
        this.glow = i14;
        this.rSm = f;
        this.rMd = f2;
        this.rLg = f3;
        this.titleFont = str4;
        this.uiFont = str5;
        this.upperTitles = z;
        this.titleSpacing = f4;
    }

    public static int withAlpha(int i, float f) {
        return (i & 16777215) | (Math.round(f * 255.0f) << 24);
    }

    public static double contrast(int i, int i2) {
        double luminance = luminance(i);
        double luminance2 = luminance(i2);
        return (Math.max(luminance, luminance2) + 0.05d) / (Math.min(luminance, luminance2) + 0.05d);
    }

    private static double luminance(int i) {
        return (lin((i >> 16) & 255) * 0.2126d) + (lin((i >> 8) & 255) * 0.7152d) + (lin(i & 255) * 0.0722d);
    }

    private static double lin(int i) {
        double d = i / 255.0d;
        return d <= 0.03928d ? d / 12.92d : Math.pow((d + 0.055d) / 1.055d, 2.4d);
    }
}
