package io.github.belmantegu.castlevaniarecomp;

import android.app.Application;
import io.github.belmantegu.ds.android.Ds;

/* loaded from: classes.dex */
public class CastlevaniaApp extends Application {
    @Override // android.app.Application
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                Diagnostics.recordJavaCrash(CastlevaniaApp.this, thread, error);
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                }
            }
        });
        Ds.init(CastlevaniaTheme.castlevania(), new Ds.Translator() { // from class: io.github.belmantegu.castlevaniarecomp.CastlevaniaApp$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.ds.android.Ds.Translator
            public final String s(String str, String str2) {
                return Lang.s(str, str2);
            }
        });
    }
}
