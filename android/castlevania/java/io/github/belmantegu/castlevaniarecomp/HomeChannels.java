package io.github.belmantegu.castlevaniarecomp;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import io.github.belmantegu.ds.android.ChannelButtons;
import io.github.belmantegu.ds.android.DsKit;
import io.github.belmantegu.ds.android.HomeScreen;
import io.github.belmantegu.ds.android.HttpsTransport;
import io.github.belmantegu.ds.android.LinksPrefsStore;
import io.github.belmantegu.ds.core.DriverApproval;
import io.github.belmantegu.ds.core.LinkSpec;
import io.github.belmantegu.ds.core.LinksClient;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/* loaded from: classes.dex */
final class HomeChannels {
    static final String APP = "castlevania";
    private static final AtomicBoolean refreshed = new AtomicBoolean();

    private HomeChannels() {
    }

    static List<LinkSpec> defaults() {
        ArrayList arrayList = new ArrayList();
        arrayList.add(new LinkSpec("belmante", "Belmante", "https://www.youtube.com/@belmante", null));
        arrayList.add(new LinkSpec("bruno", "Bruno", "https://www.youtube.com/@BrunoSousaf", null));
        return arrayList;
    }

    private static LinksClient client(Activity activity) {
        try {
            String host = new URI(BuildConfig.LINKS_URL).getHost();
            if (host == null) {
                return null;
            }
            return new LinksClient(new HttpsTransport(host), new LinksPrefsStore(activity), Arrays.asList(BuildConfig.LINKS_PUBLIC_KEYS.split(",")), APP, BuildConfig.LINKS_URL, "/functions/v1/links/v1/links", defaults(), new LinksClient.Clock() { // from class: io.github.belmantegu.castlevaniarecomp.HomeChannels$$ExternalSyntheticLambda4
                @Override // io.github.belmantegu.ds.core.LinksClient.Clock
                public final long nowSeconds() {
                    return HomeChannels.lambda$client$0();
                }
            });
        } catch (IllegalArgumentException | URISyntaxException unused) {
            return null;
        }
    }

    static /* synthetic */ long lambda$client$0() {
        return System.currentTimeMillis() / 1000;
    }

    static List<DriverApproval> approvedDrivers(Activity activity) {
        LinksClient client = client(activity);
        return client == null ? new ArrayList() : client.cached().drivers;
    }

    static void attach(final Activity activity, DsKit dsKit, HomeScreen homeScreen, final Settings settings) {
        final LinksClient client = client(activity);
        final ChannelButtons channelButtons = new ChannelButtons(activity, dsKit, Lang.s("Follow the channels", "Siga os canais"), client != null ? client.cached() : LinksClient.Snapshot.embedded(defaults()), new ChannelButtons.Fallback() { // from class: io.github.belmantegu.castlevaniarecomp.HomeChannels$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.ds.android.ChannelButtons.Fallback
            public final Bitmap image(String str) {
                Bitmap embedded;
                embedded = HomeChannels.embedded(activity, str);
                return embedded;
            }
        }, new BooleanSupplier() { // from class: io.github.belmantegu.castlevaniarecomp.HomeChannels$$ExternalSyntheticLambda1
            @Override // java.util.function.BooleanSupplier
            public final boolean getAsBoolean() {
                boolean confirmLinks;
                confirmLinks = Settings.this.confirmLinks();
                return confirmLinks;
            }
        });
        homeScreen.setChannels(channelButtons);
        if (client != null && settings.onlineChannels() && refreshed.compareAndSet(false, true)) {
            Thread thread = new Thread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.HomeChannels$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    HomeChannels.lambda$attach$4(LinksClient.this, activity, channelButtons);
                }
            }, "channels-refresh");
            thread.setDaemon(true);
            thread.start();
        }
    }

    static /* synthetic */ void lambda$attach$4(LinksClient linksClient, final Activity activity, final ChannelButtons channelButtons) {
        final LinksClient.Snapshot refresh = linksClient.refresh();
        if (refresh.remote) {
            activity.runOnUiThread(new Runnable() { // from class: io.github.belmantegu.castlevaniarecomp.HomeChannels$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    HomeChannels.lambda$attach$3(activity, channelButtons, refresh);
                }
            });
        }
    }

    static /* synthetic */ void lambda$attach$3(Activity activity, ChannelButtons channelButtons, LinksClient.Snapshot snapshot) {
        if (activity.isDestroyed()) {
            return;
        }
        channelButtons.apply(snapshot);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Bitmap embedded(Activity activity, String str) {
        InputStream open;
        Bitmap decodeStream;
        String[] strArr = {".jpg", ".png"};
        for (int i = 0; i < 2; i++) {
            String str2 = strArr[i];
            try {
                open = activity.getAssets().open("links/" + str + str2);
                try {
                    decodeStream = BitmapFactory.decodeStream(open);
                } finally {
                }
            } catch (IOException unused) {
                continue;
            }
            if (decodeStream != null) {
                if (open != null) {
                    open.close();
                }
                return decodeStream;
            }
            if (open != null) {
                open.close();
            }
        }
        int identifier = activity.getResources().getIdentifier("channel_" + str, "drawable", activity.getPackageName());
        if (identifier == 0) {
            return null;
        }
        return BitmapFactory.decodeResource(activity.getResources(), identifier);
    }
}
