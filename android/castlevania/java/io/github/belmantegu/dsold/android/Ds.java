package io.github.belmantegu.dsold.android;

import android.content.Context;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import io.github.belmantegu.dsold.core.GameTheme;

/* loaded from: classes.dex */
public final class Ds {
    private static GameTheme theme;
    private static Translator translator = new Translator() { // from class: io.github.belmantegu.dsold.android.Ds$$ExternalSyntheticLambda0
        @Override // io.github.belmantegu.dsold.android.Ds.Translator
        public final String s(String str, String str2) {
            return Ds.lambda$static$0(str, str2);
        }
    };

    public interface Translator {
        String s(String str, String str2);
    }

    static /* synthetic */ String lambda$static$0(String str, String str2) {
        return str;
    }

    private Ds() {
    }

    public static void init(GameTheme gameTheme, Translator translator2) {
        theme = gameTheme;
        if (translator2 != null) {
            translator = translator2;
        }
    }

    public static GameTheme theme() {
        GameTheme gameTheme = theme;
        if (gameTheme != null) {
            return gameTheme;
        }
        throw new IllegalStateException("Ds.init(theme, translator) was not called");
    }

    public static String tr(String str, String str2) {
        return translator.s(str, str2);
    }

    public static DsKit kit(Context context) {
        return new DsKit(context, theme());
    }

    public static void hideSystemBars(View view) {
        WindowInsetsController windowInsetsController = view.getWindowInsetsController();
        if (windowInsetsController != null) {
            windowInsetsController.hide(WindowInsets.Type.systemBars());
            windowInsetsController.setSystemBarsBehavior(2);
        }
    }
}
