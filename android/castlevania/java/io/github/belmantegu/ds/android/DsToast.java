package io.github.belmantegu.ds.android;

import android.R;
import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/* loaded from: classes.dex */
public final class DsToast {
    private static final String TAG = "ds_toast";

    private DsToast() {
    }

    public static void show(Activity activity, final int i, String str) {
        final ViewGroup viewGroup = (ViewGroup) activity.findViewById(R.id.content);
        if (viewGroup == null) {
            return;
        }
        DsKit kit = Ds.kit(activity);
        View findViewWithTag = viewGroup.findViewWithTag(TAG);
        if (findViewWithTag != null) {
            findViewWithTag.animate().cancel();
            viewGroup.removeView(findViewWithTag);
        }
        final DsNotice dsNotice = new DsNotice(kit);
        dsNotice.setTag(TAG);
        dsNotice.set(i, str, null);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-2, -2, 81);
        layoutParams.bottomMargin = kit.px(9.0f);
        dsNotice.setClickable(false);
        dsNotice.setAlpha(0.0f);
        viewGroup.addView(dsNotice, layoutParams);
        dsNotice.animate().alpha(1.0f).setDuration(150L).withEndAction(new Runnable() { // from class: io.github.belmantegu.ds.android.DsToast$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                DsNotice dsNotice2 = DsNotice.this;
                int i2 = i;
                dsNotice2.animate().alpha(0.0f).setStartDelay(r4 == 3 ? 3200L : 1800L).setDuration(300L).withEndAction(new Runnable() { // from class: io.github.belmantegu.ds.android.DsToast$$ExternalSyntheticLambda1
                    @Override // java.lang.Runnable
                    public final void run() {
                        r1.removeView(dsNotice2);
                    }
                }).start();
            }
        }).start();
    }

    public static void info(Activity activity, String str) {
        show(activity, 0, str);
    }
}
