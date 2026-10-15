package io.github.belmantegu.ds.core;

/* loaded from: classes.dex */
public final class EditorSheet {
    private static final float SELECTED_WEIGHT = 1000.0f;
    private static final int STEPS = 12;

    public enum Side {
        TOP,
        BOTTOM,
        LEFT,
        RIGHT
    }

    private EditorSheet() {
    }

    public static final class Rect {
        public final float b;
        public final float l;
        public final float r;
        public final float t;

        public Rect(float f, float f2, float f3, float f4) {
            this.l = f;
            this.t = f2;
            this.r = f3;
            this.b = f4;
        }

        public static Rect around(float f, float f2, float f3) {
            return new Rect(f - f3, f2 - f3, f + f3, f2 + f3);
        }

        public float overlap(Rect rect) {
            float min = Math.min(this.r, rect.r) - Math.max(this.l, rect.l);
            float min2 = Math.min(this.b, rect.b) - Math.max(this.t, rect.t);
            if (min <= 0.0f || min2 <= 0.0f) {
                return 0.0f;
            }
            return min * min2;
        }
    }

    public static final class Placement {
        public final float coversOthers;
        public final float coversSelected;
        public final Side side;
        public final float x;
        public final float y;

        Placement(Side side, float f, float f2, float f3, float f4) {
            this.side = side;
            this.x = f;
            this.y = f2;
            this.coversSelected = f3;
            this.coversOthers = f4;
        }

        public Rect rect(float f, float f2) {
            float f3 = this.x;
            float f4 = this.y;
            return new Rect(f3, f4, f + f3, f2 + f4);
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:43:0x00b6  */
    /* JADX WARN: Removed duplicated region for block: B:53:0x00e1  */
    /* JADX WARN: Removed duplicated region for block: B:61:0x00f5 A[SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public static io.github.belmantegu.ds.core.EditorSheet.Placement place(float r21, float r22, float r23, float r24, float r25, java.util.List<io.github.belmantegu.ds.core.EditorSheet.Rect> r26, int r27, io.github.belmantegu.ds.core.EditorSheet.Side r28) {
        /*
            Method dump skipped, instructions count: 262
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.ds.core.EditorSheet.place(float, float, float, float, float, java.util.List, int, io.github.belmantegu.ds.core.EditorSheet$Side):io.github.belmantegu.ds.core.EditorSheet$Placement");
    }
}
