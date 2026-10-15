package io.github.belmantegu.castlevaniarecomp;

/* loaded from: classes.dex */
final class ArtGeometry {
    static final int ALPHA_MIN = 40;

    private ArtGeometry() {
    }

    static float[] visualBox(int[] iArr, int i, int i2) {
        int i3 = -1;
        int i4 = i;
        int i5 = i2;
        int i6 = -1;
        for (int i7 = 0; i7 < i2; i7++) {
            for (int i8 = 0; i8 < i; i8++) {
                if ((iArr[(i7 * i) + i8] >>> 24) > 40) {
                    if (i8 < i4) {
                        i4 = i8;
                    }
                    if (i8 > i3) {
                        i3 = i8;
                    }
                    if (i7 < i5) {
                        i5 = i7;
                    }
                    if (i7 > i6) {
                        i6 = i7;
                    }
                }
            }
        }
        if (i3 < 0) {
            float f = i;
            float f2 = i2;
            return new float[]{f / 2.0f, f2 / 2.0f, f, f2};
        }
        return new float[]{((i4 + i3) + 1) / 2.0f, ((i5 + i6) + 1) / 2.0f, (i3 - i4) + 1, (i6 - i5) + 1};
    }

    static float[] topLeft(float f, float f2, float[] fArr) {
        return new float[]{f - fArr[0], f2 - fArr[1]};
    }

    static float[] knob(float f, float f2, float f3, float f4, float f5, float f6) {
        float f7 = f3 - f;
        float f8 = f4 - f2;
        float hypot = (float) Math.hypot(f7, f8);
        if (hypot < 0.5f || f5 <= 0.0f || f6 <= 0.0f) {
            return new float[]{f, f2};
        }
        float min = Math.min(1.0f, hypot / f5);
        return new float[]{f + ((f7 / hypot) * min * f6), f2 + ((f8 / hypot) * min * f6)};
    }

    static float travel(float f, float f2) {
        return Math.max(0.0f, (f - f2) / 2.0f);
    }
}
