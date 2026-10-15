package io.github.belmantegu.castlevaniarecomp;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import io.github.belmantegu.castlevaniarecomp.DriverProbeService;
import io.github.belmantegu.castlevaniarecomp.DriverStore;
import java.io.File;

/* loaded from: classes.dex */
public class DriverProbeService extends Service {
    static final int RESULT = 2;
    static final int TEST = 1;
    private static final long WATCHDOG_MS = 20000;
    private static boolean loaded;
    private Messenger messenger;

    static native String nativeTest(String str, String str2, String str3);

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        try {
            System.loadLibrary("castleprobe");
            loaded = true;
        } catch (Throwable unused) {
            loaded = false;
        }
        HandlerThread handlerThread = new HandlerThread("probe");
        handlerThread.start();
        this.messenger = new Messenger(new AnonymousClass1(handlerThread.getLooper()));
    }

    /* renamed from: io.github.belmantegu.castlevaniarecomp.DriverProbeService$1, reason: invalid class name */
    class AnonymousClass1 extends Handler {
        AnonymousClass1(Looper looper) {
            super(looper);
        }

        @Override // android.os.Handler
        public void handleMessage(Message message) {
            String nativeTest;
            if (message.what != 1 || message.replyTo == null) {
                return;
            }
            DriverStore.Info info = DriverStore.get(DriverProbeService.this, message.getData().getString("id", ""));
            if (info == null) {
                nativeTest = "ERRO: driver não encontrado";
            } else if (DriverProbeService.loaded) {
                Thread thread = new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverProbeService$1$$ExternalSyntheticLambda0
                    @Override // java.lang.Runnable
                    public final void run() {
                        DriverProbeService.watchdog();
                    }
                });
                thread.setDaemon(true);
                thread.start();
                nativeTest = DriverProbeService.nativeTest(DriverProbeService.this.getApplicationInfo().nativeLibraryDir, new File(DriverStore.root(DriverProbeService.this), info.id).getPath() + "/", info.library);
                thread.interrupt();
            } else {
                nativeTest = "ERRO: a biblioteca de teste não carregou";
            }
            Message obtain = Message.obtain((Handler) null, 2);
            Bundle bundle = new Bundle();
            bundle.putString("result", nativeTest);
            obtain.setData(bundle);
            try {
                message.replyTo.send(obtain);
            } catch (RemoteException unused) {
            }
        }

        void unused_watchdog() {
            try {
                Thread.sleep(DriverProbeService.WATCHDOG_MS);
                System.exit(3);
            } catch (InterruptedException unused) {
            }
        }
    }

    static void watchdog() {
        try {
            Thread.sleep(WATCHDOG_MS);
            System.exit(3);
        } catch (InterruptedException unused) {
        }
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return this.messenger.getBinder();
    }
}
