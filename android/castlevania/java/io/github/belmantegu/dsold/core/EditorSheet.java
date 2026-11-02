package io.github.belmantegu.dsold.core;

import java.util.ArrayList;
import java.util.List;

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
    public static Placement place(float f, float f2, float f3, float f4, float f5, List<Rect> list, int i, Side side) {
        float f9 = 2.0f * f5;
        float f10 = f - f9;
        float min = Math.min(f3, f10);
        float f11 = f2 - f9;
        float min2 = Math.min(f4, f11);
        ArrayList<Side> sides = new ArrayList<>();
        if (side != null) {
            sides.add(side);
        }
        for (Side side2 : Side.values()) {
            if (side2 != side) {
                sides.add(side2);
            }
        }
        Placement placement = null;
        float best = Float.MAX_VALUE;
        for (Side side3 : sides) {
            boolean z = side3 == Side.TOP || side3 == Side.BOTTOM;
            float span = z ? f10 - min : f11 - min2;
            for (int i3 = 0; i3 <= 12; i3++) {
                float t = (((i3 % 2 == 0 ? 1 : -1) * ((i3 + 1) / 2)) / 12.0f) + 0.5f;
                if (t < 0.0f || t > 1.0f) {
                    continue;
                }
                float along = f5 + (t * span);
                float x = z ? along : (side3 == Side.LEFT ? f5 : (f - f5) - min);
                float y = z ? (side3 == Side.TOP ? f5 : (f2 - f5) - min2) : along;
                Rect rect = new Rect(x, y, x + min, y + min2);
                float selected = 0.0f;
                float others = 0.0f;
                for (int k = 0; k < list.size(); k++) {
                    float overlap = rect.overlap(list.get(k));
                    if (k == i) {
                        selected += overlap;
                    } else {
                        others += overlap;
                    }
                }
                float score = (1000.0f * selected) + others;
                if (score < best) {
                    placement = new Placement(side3, x, y, selected, others);
                    if (score == 0.0f) {
                        return placement;
                    }
                    best = score;
                }
            }
        }
        return placement;
    }
}
