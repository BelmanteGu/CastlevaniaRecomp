package io.github.belmantegu.castlevaniarecomp;

import java.util.Locale;

/* loaded from: classes.dex */
final class Lang {
    static final String AUTO = "auto";
    static final String EN = "en";
    static final String PT = "pt";
    private static volatile String mode = "auto";

    private Lang() {
    }

    static void set(String str) {
        if (!EN.equals(str) && !PT.equals(str)) {
            str = AUTO;
        }
        mode = str;
    }

    static String mode() {
        return mode;
    }

    static boolean portuguese() {
        if (PT.equals(mode)) {
            return true;
        }
        if (EN.equals(mode)) {
            return false;
        }
        return PT.equals(Locale.getDefault().getLanguage());
    }

    static String s(String str, String str2) {
        return portuguese() ? str2 : str;
    }
}
