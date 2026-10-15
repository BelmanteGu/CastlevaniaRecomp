package io.github.belmantegu.castlevaniarecomp;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.util.function.BiConsumer;

/* loaded from: classes.dex */
final class DriverProbe {

    interface Callback {
        void done(boolean z, String str);
    }

    private DriverProbe() {
    }

    static void test(final Context context, final String str, final Callback callback) {
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] zArr = {false};
        final ServiceConnection[] serviceConnectionArr = {null};
        final Runnable[] runnableArr = {null};
        final BiConsumer biConsumer = new BiConsumer() { // from class: io.github.belmantegu.castlevaniarecomp.DriverProbe$$ExternalSyntheticLambda0
            @Override // java.util.function.BiConsumer
            public final void accept(Object obj, Object obj2) {
                DriverProbe.lambda$test$0(zArr, handler, runnableArr, context, serviceConnectionArr, callback, (Boolean) obj, (String) obj2);
            }
        };
        final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper()) { // from class: io.github.belmantegu.castlevaniarecomp.DriverProbe.1
            @Override // android.os.Handler
            public void handleMessage(Message message) {
                if (message.what != 2) {
                    return;
                }
                String string = message.getData().getString("result", "ERRO: sem resposta");
                biConsumer.accept(Boolean.valueOf(string.startsWith("OK")), string);
            }
        });
        runnableArr[0] = new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.DriverProbe$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                biConsumer.accept(false, Lang.s("ERROR: the driver did not answer in time (it hung)", "ERRO: o driver não respondeu a tempo (travou)"));
            }
        };
        serviceConnectionArr[0] = new ServiceConnection() { // from class: io.github.belmantegu.castlevaniarecomp.DriverProbe.2
            @Override // android.content.ServiceConnection
            public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
                Message obtain = Message.obtain((Handler) null, 1);
                Bundle bundle = new Bundle();
                bundle.putString("id", str);
                obtain.setData(bundle);
                obtain.replyTo = messenger;
                try {
                    new Messenger(iBinder).send(obtain);
                } catch (RemoteException e) {
                    biConsumer.accept(false, "ERRO: " + e.getMessage());
                }
            }

            @Override // android.content.ServiceConnection
            public void onServiceDisconnected(ComponentName componentName) {
                biConsumer.accept(false, Lang.s("ERROR: the driver crashed the test process", "ERRO: o driver derrubou o processo de teste"));
            }
        };
        handler.postDelayed(runnableArr[0], 25000L);
        if (context.bindService(new Intent(context, (Class<?>) DriverProbeService.class), serviceConnectionArr[0], 1)) {
            return;
        }
        biConsumer.accept(false, "ERRO: não deu para iniciar o teste");
    }

    static /* synthetic */ void lambda$test$0(boolean[] zArr, Handler handler, Runnable[] runnableArr, Context context, ServiceConnection[] serviceConnectionArr, Callback callback, Boolean bool, String str) {
        if (zArr[0]) {
            return;
        }
        zArr[0] = true;
        handler.removeCallbacks(runnableArr[0]);
        try {
            context.unbindService(serviceConnectionArr[0]);
        } catch (RuntimeException unused) {
        }
        callback.done(bool.booleanValue(), str);
    }
}
