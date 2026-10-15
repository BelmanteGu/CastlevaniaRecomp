package io.github.belmantegu.castlevaniarecomp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
final class ControlLayout {
    static final int MENU_BIT = 24;
    static final float R_MAX = 0.3f;
    static final float R_MIN = 0.02f;
    static final float STICK_KNOB_RATIO = 0.44117647f;
    static final String VERSION = "castlevania-layout/1";
    final Item[] items = defaults();
    float globalSize = 1.0f;
    float globalOpacity = 0.85f;
    boolean visible = true;

    static float clamp(float f, float f2, float f3) {
        return f < f2 ? f2 : f > f3 ? f3 : f;
    }

    ControlLayout() {
    }

    static final class Item {
        final String art;
        final int bit;
        final float dr;
        final float dx;
        final float dy;
        final String en;
        final String id;
        final String pt;
        float x;
        float y;
        float size = 1.0f;
        float opacity = 1.0f;

        Item(String str, String str2, String str3, String str4, int i, float f, float f2, float f3) {
            this.id = str;
            this.en = str2;
            this.pt = str3;
            this.art = str4;
            this.bit = i;
            this.dx = f;
            this.dy = f2;
            this.dr = f3;
            this.x = f;
            this.y = f2;
        }

        boolean isDefault() {
            return Math.abs(this.x - this.dx) < 1.0E-4f && Math.abs(this.y - this.dy) < 1.0E-4f && this.size == 1.0f && this.opacity == 1.0f;
        }

        boolean isStick() {
            return this.bit < 0;
        }

        boolean isMenu() {
            return this.bit == ControlLayout.MENU_BIT;
        }
    }

    private static Item[] defaults() {
        return new Item[]{new Item("X", "X  Spell", "X  Magia", "x_spell", 2, 0.87f, 0.5f, 0.085f), new Item("B", "B  Jump", "B  Pulo", "b_jump", 1, 0.87f, 0.86f, 0.095f), new Item("Y", "Y  Attack", "Y  Ataque", "y_attack", 3, 0.787f, 0.68f, 0.09f), new Item("A", "A  Dodge", "A  Esquiva", "a_dodge", 0, 0.953f, 0.68f, 0.095f), new Item("ZR", "ZR  Whip", "ZR  Chicote", "zr_whip", 9, 0.955f, 0.3f, 0.07f), new Item("ZL", "ZL  Holy light", "ZL  Luz sagrada", "zl_holy", 8, 0.835f, 0.3f, 0.07f), new Item("R", "R  Interact", "R  Interagir", "r_interact", 7, 0.95f, 0.1f, 0.058f), new Item("L", "L  Heal", "L  Curar", "l_heal", 6, 0.05f, 0.1f, 0.058f), new Item("PLUS", "+  Equipment", "+  Equipamento", "plus_equip", 10, 0.548f, 0.085f, 0.06f), new Item("MINUS", "-  Map", "-  Mapa", "minus_map", 11, 0.452f, 0.085f, 0.06f), new Item("MENU", "Menu", "Menu", null, MENU_BIT, 0.5f, 0.085f, 0.045f), new Item("STICK", "Analog stick", "Analógico", "stick_base", -1, 0.15f, 0.72f, 0.17f)};
    }

    static ControlLayout defaultLayout() {
        return new ControlLayout();
    }

    Item byId(String str) {
        for (Item item : this.items) {
            if (item.id.equals(str)) {
                return item;
            }
        }
        return null;
    }

    float radius(Item item) {
        return item.dr * this.globalSize * item.size;
    }

    float alpha(Item item) {
        return clamp(this.globalOpacity * item.opacity, 0.05f, 1.0f);
    }

    void clampItem(Item item, float f) {
        float radius = radius(item);
        float min = Math.min(0.5f, radius / Math.max(f, 0.5f));
        item.x = clamp(item.x, min, 1.0f - min);
        item.y = clamp(item.y, Math.min(0.5f, radius), 1.0f - Math.min(0.5f, radius));
    }

    void resetItem(Item item) {
        item.x = item.dx;
        item.y = item.dy;
        item.size = 1.0f;
        item.opacity = 1.0f;
    }

    void resetAll() {
        for (Item item : this.items) {
            resetItem(item);
        }
        this.globalSize = 1.0f;
        this.globalOpacity = 0.85f;
        this.visible = true;
    }

    void mirror() {
        for (Item item : this.items) {
            item.x = 1.0f - item.x;
        }
    }

    List<Item> nativeItems() {
        ArrayList arrayList = new ArrayList();
        for (Item item : this.items) {
            if (!item.isStick() && (this.visible || item.isMenu())) {
                arrayList.add(item);
            }
        }
        return arrayList;
    }

    float[] toNative() {
        List<Item> nativeItems = nativeItems();
        int i = 1;
        float[] fArr = new float[(nativeItems.size() * 4) + 1];
        fArr[0] = nativeItems.size();
        for (Item item : nativeItems) {
            fArr[i] = item.bit;
            fArr[i + 1] = clamp(item.x, 0.0f, 1.0f);
            int i2 = i + 3;
            fArr[i + 2] = clamp(item.y, 0.0f, 1.0f);
            i += 4;
            fArr[i2] = clamp(radius(item), R_MIN, 0.3f);
        }
        return fArr;
    }

    String serialize() {
        StringBuilder sb = new StringBuilder(VERSION);
        sb.append(String.format(Locale.ROOT, ";g=%.3f,%.3f,%d", Float.valueOf(this.globalSize), Float.valueOf(this.globalOpacity), Integer.valueOf(this.visible ? 1 : 0)));
        for (Item item : this.items) {
            if (!item.isDefault()) {
                sb.append(String.format(Locale.ROOT, ";%s=%.4f,%.4f,%.3f,%.3f", item.id, Float.valueOf(item.x), Float.valueOf(item.y), Float.valueOf(item.size), Float.valueOf(item.opacity)));
            }
        }
        return sb.toString();
    }

    static ControlLayout parse(String str) {
        ControlLayout controlLayout = new ControlLayout();
        if (str != null && str.startsWith(VERSION)) {
            String[] split = str.split(";");
            for (int i = 1; i < split.length; i++) {
                int indexOf = split[i].indexOf(61);
                if (indexOf > 0) {
                    String substring = split[i].substring(0, indexOf);
                    String[] split2 = split[i].substring(indexOf + 1).split(",");
                    try {
                        if (substring.equals("g") && split2.length >= 3) {
                            controlLayout.globalSize = clamp(Float.parseFloat(split2[0]), 0.5f, 1.6f);
                            controlLayout.globalOpacity = clamp(Float.parseFloat(split2[1]), 0.1f, 1.0f);
                            controlLayout.visible = !split2[2].trim().equals("0");
                        } else {
                            Item byId = controlLayout.byId(substring);
                            if (byId != null && split2.length >= 4) {
                                byId.x = clamp(Float.parseFloat(split2[0]), 0.0f, 1.0f);
                                byId.y = clamp(Float.parseFloat(split2[1]), 0.0f, 1.0f);
                                byId.size = clamp(Float.parseFloat(split2[2]), 0.5f, 2.0f);
                                byId.opacity = clamp(Float.parseFloat(split2[3]), 0.1f, 1.0f);
                            }
                        }
                    } catch (NumberFormatException unused) {
                    }
                }
            }
        }
        return controlLayout;
    }
}
