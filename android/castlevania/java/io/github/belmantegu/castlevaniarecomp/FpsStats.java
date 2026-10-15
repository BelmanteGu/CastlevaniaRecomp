package io.github.belmantegu.castlevaniarecomp;

import java.util.Locale;

/* loaded from: classes.dex */
final class FpsStats {
    static final int BAD = 2;
    static final int GOOD = 0;
    static final int OK = 1;

    static double frameMs(double d) {
        if (d > 0.5d) {
            return 1000.0d / d;
        }
        return -1.0d;
    }

    static int level(double d) {
        if (d >= 55.0d) {
            return 0;
        }
        return d >= 28.0d ? 1 : 2;
    }

    static double rate(long j, long j2, long j3, long j4) {
        if (j4 <= j3 || j2 < j) {
            return 0.0d;
        }
        return ((j2 - j) * 1.0E9d) / (j4 - j3);
    }

    private FpsStats() {
    }

    static double gpuMs(int i, double d) {
        if (i < 0 || d <= 0.0d) {
            return -1.0d;
        }
        return (d * Math.min(100, i)) / 100.0d;
    }

    static String ms(double d) {
        return d < 0.0d ? "-" : String.format(Locale.US, "%.1f", Double.valueOf(d));
    }

    static final class History {
        private int count;
        private int next;
        private final float[] ring;

        History(int i) {
            this.ring = new float[i];
        }

        void add(float f) {
            float[] fArr = this.ring;
            int i = this.next;
            fArr[i] = f;
            this.next = (i + 1) % fArr.length;
            int i2 = this.count;
            if (i2 < fArr.length) {
                this.count = i2 + 1;
            }
        }

        int size() {
            return this.count;
        }

        float[] values() {
            int i = this.count;
            float[] fArr = new float[i];
            int i2 = this.next - i;
            float[] fArr2 = this.ring;
            int length = (i2 + fArr2.length) % fArr2.length;
            for (int i3 = 0; i3 < this.count; i3++) {
                float[] fArr3 = this.ring;
                fArr[i3] = fArr3[(length + i3) % fArr3.length];
            }
            return fArr;
        }

        double worstFps() {
            float f = -1.0f;
            for (float f2 : values()) {
                if (f2 > f) {
                    f = f2;
                }
            }
            if (f > 0.0f) {
                return 1000.0d / f;
            }
            return -1.0d;
        }
    }
}
