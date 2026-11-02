package io.github.belmantegu.castlevaniarecomp;

import android.app.Application;
import io.github.belmantegu.dsold.android.Ds;

/* loaded from: classes.dex */
public class CastlevaniaApp extends Application {
    @Override // android.app.Application
    public void onCreate() {
        super.onCreate();
        Ds.init(CastlevaniaTheme.castlevania(), new Ds.Translator() { // from class: io.github.belmantegu.castlevaniarecomp.CastlevaniaApp$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.dsold.android.Ds.Translator
            public final String s(String str, String str2) {
                return Lang.s(str, str2);
            }
        });
    }
}
