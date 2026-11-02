package io.github.belmantegu.dsold.android;

import android.R;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.github.belmantegu.dsold.android.DsHome;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.GameTheme;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
public final class DsDialog {

    public interface Choice {
        void picked(int i);
    }

    static /* synthetic */ void lambda$show$5(View view) {
    }

    private DsDialog() {
    }

    public static Dialog alert(Activity activity, String str, String str2, final Runnable runnable) {
        return show(activity, str, body(activity, str2), new String[]{Ds.tr("OK", "OK")}, 0, new Choice() { // from class: io.github.belmantegu.dsold.android.DsDialog$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.dsold.android.DsDialog.Choice
            public final void picked(int i) {
                DsDialog.lambda$alert$0(runnable, i);
            }
        });
    }

    static /* synthetic */ void lambda$alert$0(Runnable runnable, int i) {
        if (runnable != null) {
            runnable.run();
        }
    }

    public static Dialog confirm(Activity activity, String str, String str2, String str3, String str4, final Runnable runnable) {
        return show(activity, 40.0f, "about", null, str, body(activity, str2), new String[]{str3, str4}, null, 0, null, new Choice() { // from class: io.github.belmantegu.dsold.android.DsDialog$$ExternalSyntheticLambda6
            @Override // io.github.belmantegu.dsold.android.DsDialog.Choice
            public final void picked(int i) {
                DsDialog.lambda$confirm$1(runnable, i);
            }
        });
    }

    static /* synthetic */ void lambda$confirm$1(Runnable runnable, int i) {
        if (i != 0 || runnable == null) {
            return;
        }
        runnable.run();
    }

    public static Dialog show(Activity activity, String str, View view, String[] strArr, int i, Choice choice) {
        return show(activity, 56.0f, null, null, str, view, strArr, null, i, null, choice);
    }

    public static Dialog show(Activity activity, float f, String str, Integer num, String str2, View view, String[] strArr, String[] strArr2, int i, List<DsHome.ActionButton> list, final Choice choice) {
        String[] strArr3 = strArr;
        DsKit kit = Ds.kit(activity);
        GameTheme gameTheme = kit.theme;
        final Dialog dialog = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        Window window = dialog.getWindow();
        int i2 = -1;
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(GameTheme.withAlpha(GameTheme.BLACK, 0.72f)));
            window.setLayout(-1, -1);
        }
        FrameLayout frameLayout = new FrameLayout(activity);
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        linearLayout.setClickable(true);
        linearLayout.setClipChildren(false);
        linearLayout.setBackground(kit.rounded(gameTheme.side, gameTheme.rLg));
        linearLayout.setPadding(kit.sp(2.5f), kit.sp(2.5f), kit.sp(2.5f), kit.sp(2.5f));
        float f2 = 1.5f;
        if (str2 != null) {
            LinearLayout linearLayout2 = new LinearLayout(activity);
            linearLayout2.setGravity(16);
            if (str != null) {
                ImageView imageView = new ImageView(activity);
                imageView.setImageDrawable(kit.icon(str, num != null ? num.intValue() : gameTheme.accent));
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(kit.px(3.0f), kit.px(3.0f));
                layoutParams.rightMargin = kit.sp(1.5f);
                linearLayout2.addView(imageView, layoutParams);
            }
            TextView text = kit.text(kit.caps(str2), 2.4f, gameTheme.fg, kit.title);
            text.setLetterSpacing(gameTheme.titleSpacing);
            linearLayout2.addView(text);
            i2 = -1;
            linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView scrollView = new ScrollView(activity);
        boolean z = false;
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.addView(view);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(i2, 0, 1.0f);
        layoutParams2.topMargin = kit.sp(1.5f);
        linearLayout.addView(scrollView, layoutParams2);
        final ArrayList arrayList = new ArrayList();
        LinearLayout linearLayout3 = new LinearLayout(activity);
        linearLayout3.setClipChildren(false);
        int i3 = 0;
        LinearLayout linearLayout4 = linearLayout;
        while (i3 < strArr3.length) {
            DsSize dsSize = DsSize.M;
            String str3 = strArr2 != null ? strArr2[i3] : null;
            String str4 = strArr3[i3];
            final int i4 = i3;
            LinearLayout linearLayout5 = linearLayout3;
            LinearLayout linearLayout6 = linearLayout4;
            FrameLayout frameLayout2 = frameLayout;
            int i5 = i2;
            DsHome.MenuItem menuItem = new DsHome.MenuItem(kit, dsSize, str3, str4, "", false, true);
            menuItem.setOn(i4 == i);
            menuItem.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.DsDialog$$ExternalSyntheticLambda1
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    DsDialog.lambda$show$2(dialog, choice, i4, view2);
                }
            });
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, menuItem.height(), 1.0f);
            if (i4 > 0) {
                layoutParams3.leftMargin = kit.sp(1.5f);
            }
            linearLayout5.addView(menuItem, layoutParams3);
            arrayList.add(menuItem);
            i3 = i4 + 1;
            i2 = i5;
            z = false;
            linearLayout3 = linearLayout5;
            linearLayout4 = linearLayout6;
            strArr3 = strArr;
            frameLayout = frameLayout2;
            f2 = 1.5f;
        }
        LinearLayout linearLayout7 = linearLayout4;
        FrameLayout frameLayout3 = frameLayout;
        boolean z2 = z;
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(i2, -2);
        layoutParams4.topMargin = kit.sp(f2);
        linearLayout7.addView(linearLayout3, layoutParams4);
        final List<DsHome.ActionButton> arrayList2 = list != null ? list : new ArrayList<>();
        final int size = arrayList2.size() + arrayList.size();
        final int[] iArr = {arrayList2.size() + Math.max(z2 ? 1 : 0, Math.min(i, arrayList.size() - 1))};
        final Runnable runnable = new Runnable() { // from class: io.github.belmantegu.dsold.android.DsDialog$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                DsDialog.lambda$show$3(arrayList2, iArr, arrayList);
            }
        };
        runnable.run();
        final List<DsHome.ActionButton> list2 = arrayList2;
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() { // from class: io.github.belmantegu.dsold.android.DsDialog$$ExternalSyntheticLambda3
            @Override // android.content.DialogInterface.OnKeyListener
            public final boolean onKey(DialogInterface dialogInterface, int i6, KeyEvent keyEvent) {
                return DsDialog.lambda$show$4(dialog, iArr, size, runnable, list2, arrayList, dialogInterface, i6, keyEvent);
            }
        });
        DisplayMetrics displayMetrics = activity.getResources().getDisplayMetrics();
        final int round = Math.round(Math.min(displayMetrics.widthPixels, displayMetrics.heightPixels) * 0.94f);
        final FrameLayout.LayoutParams layoutParams5 = new FrameLayout.LayoutParams(kit.px(f), -2, 17);
        frameLayout3.addView(linearLayout7, layoutParams5);
        frameLayout3.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.DsDialog$$ExternalSyntheticLambda4
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                DsDialog.lambda$show$5(view2);
            }
        });
        dialog.setContentView(frameLayout3);
        dialog.setCanceledOnTouchOutside(z2);
        linearLayout7.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: io.github.belmantegu.dsold.android.DsDialog$$ExternalSyntheticLambda5
            @Override // android.view.View.OnLayoutChangeListener
            public final void onLayoutChange(View view2, int i6, int i7, int i8, int i9, int i10, int i11, int i12, int i13) {
                DsDialog.lambda$show$6(round, layoutParams5, view2, i6, i7, i8, i9, i10, i11, i12, i13);
            }
        });
        dialog.show();
        if (window != null) {
            Ds.hideSystemBars(window.getDecorView());
        }
        return dialog;
    }

    static /* synthetic */ void lambda$show$2(Dialog dialog, Choice choice, int i, View view) {
        dialog.dismiss();
        if (choice != null) {
            choice.picked(i);
        }
    }

    static /* synthetic */ void lambda$show$3(List list, int[] iArr, List list2) {
        int i = 0;
        while (true) {
            boolean z = true;
            if (i >= list.size()) {
                break;
            }
            DsHome.ActionButton actionButton = (DsHome.ActionButton) list.get(i);
            if (iArr[0] != i) {
                z = false;
            }
            actionButton.setFocusLook(z);
            i++;
        }
        for (int i2 = 0; i2 < list2.size(); i2++) {
            ((DsHome.MenuItem) list2.get(i2)).setOn(iArr[0] == list.size() + i2);
        }
    }

    static /* synthetic */ boolean lambda$show$4(Dialog dialog, int[] iArr, int i, Runnable runnable, List list, List list2, DialogInterface dialogInterface, int i2, KeyEvent keyEvent) {
        if (keyEvent.getAction() != 0) {
            return false;
        }
        if (i2 != 4) {
            if (i2 != 66) {
                if (i2 != 111) {
                    if (i2 != 96) {
                        if (i2 != 97) {
                            switch (i2) {
                                case 19:
                                case 21:
                                    iArr[0] = ((iArr[0] - 1) + i) % i;
                                    runnable.run();
                                    break;
                                case 20:
                                case 22:
                                    iArr[0] = (iArr[0] + 1) % i;
                                    runnable.run();
                                    break;
                            }
                            return false;
                        }
                    }
                }
            }
            if (iArr[0] < list.size()) {
                ((DsHome.ActionButton) list.get(iArr[0])).performClick();
            } else {
                ((DsHome.MenuItem) list2.get(iArr[0] - list.size())).performClick();
            }
            return true;
        }
        dialog.dismiss();
        return true;
    }

    static /* synthetic */ void lambda$show$6(int i, FrameLayout.LayoutParams layoutParams, View view, int i2, int i3, int i4, int i5, int i6, int i7, int i8, int i9) {
        if (i5 - i3 <= i || layoutParams.height == i) {
            return;
        }
        layoutParams.height = i;
        view.setLayoutParams(layoutParams);
    }

    public static TextView body(Context context, String str) {
        DsKit kit = Ds.kit(context);
        TextView text = kit.text(str, 1.5f, kit.theme.fg, kit.ui);
        text.setLineSpacing(0.0f, 1.1f);
        return text;
    }
}
