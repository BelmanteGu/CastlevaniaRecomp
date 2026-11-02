package io.github.belmantegu.dsold.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import io.github.belmantegu.dsold.core.LinkPolicy;
import io.github.belmantegu.dsold.core.LinkSpec;
import io.github.belmantegu.dsold.core.LinksException;

/* loaded from: classes.dex */
public final class LinkOpener {
    private LinkOpener() {
    }

    public static void open(final Activity activity, LinkSpec linkSpec, boolean z) {
        try {
            final String check = LinkPolicy.check(linkSpec.url);
            if (!z) {
                view(activity, check);
                return;
            }
            String hostOf = LinkPolicy.hostOf(check);
            DsDialog.confirm(activity, Ds.tr("Open link", "Abrir link"), Ds.tr("Open ", "Abrir ") + hostOf + "\n" + linkSpec.name, Ds.tr("Open", "Abrir"), Ds.tr("Cancel", "Cancelar"), new Runnable() { // from class: io.github.belmantegu.dsold.android.LinkOpener$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    LinkOpener.view(activity, check);
                }
            });
        } catch (LinksException unused) {
            DsToast.info(activity, Ds.tr("This link is not allowed", "Este link não é permitido"));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void view(Activity activity, String str) {
        try {
            activity.startActivity(new Intent("android.intent.action.VIEW", Uri.parse(str)).addCategory("android.intent.category.BROWSABLE"));
        } catch (ActivityNotFoundException | SecurityException unused) {
            DsToast.info(activity, Ds.tr("No app can open this link", "Nenhum app abre este link"));
        }
    }
}
