package io.github.belmantegu.dsold.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.belmantegu.dsold.android.DsHome;
import io.github.belmantegu.dsold.core.DsSize;
import io.github.belmantegu.dsold.core.GameTheme;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
public final class HomeDetails {

    public interface Copied {
        void done();
    }

    private HomeDetails() {
    }

    public static final class Section {
        public final String heading;
        public String path;
        public final List<String[]> rows = new ArrayList();
        public String text;

        public Section(String str) {
            this.heading = str;
        }

        public Section row(String str, String str2) {
            this.rows.add(new String[]{str, str2});
            return this;
        }

        public Section text(String str) {
            this.text = str;
            return this;
        }

        public Section path(String str) {
            this.path = str;
            return this;
        }
    }

    public static Dialog show(Activity activity, DsKit dsKit, String str, int i, String str2, List<Section> list, Copied copied) {
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        ArrayList arrayList = new ArrayList();
        Iterator<Section> it = list.iterator();
        while (it.hasNext()) {
            addSection(activity, dsKit, linearLayout, it.next(), arrayList, copied);
        }
        return DsDialog.show(activity, 56.0f, str, Integer.valueOf(i), str2, linearLayout, new String[]{Ds.tr("Close", "Fechar")}, new String[]{"close"}, 0, arrayList, null);
    }

    private static void addSection(final Activity activity, DsKit dsKit, LinearLayout linearLayout, Section section, List<DsHome.ActionButton> list, final Copied copied) {
        int i;
        GameTheme gameTheme = dsKit.theme;
        if (section.heading != null) {
            TextView label = DsHome.label(dsKit, section.heading.toUpperCase(Locale.ROOT), 1.3f, gameTheme.dim, true);
            label.setLetterSpacing(0.12f);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            layoutParams.topMargin = linearLayout.getChildCount() == 0 ? 0 : dsKit.sp(1.5f);
            layoutParams.bottomMargin = dsKit.sp(0.5f);
            linearLayout.addView(label, layoutParams);
        }
        for (String[] strArr : section.rows) {
            LinearLayout linearLayout2 = new LinearLayout(activity);
            linearLayout2.setGravity(16);
            linearLayout2.setPadding(0, dsKit.sp(1.0f), 0, dsKit.sp(1.0f));
            linearLayout2.addView(dsKit.text(strArr[0], 1.5f, gameTheme.dim, dsKit.ui), new LinearLayout.LayoutParams(dsKit.px(18.0f), -2));
            TextView text = dsKit.text(strArr[1], 1.5f, gameTheme.fg, dsKit.ui);
            text.setTypeface(dsKit.ui, 1);
            linearLayout2.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
            linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
            linearLayout.addView(line(activity, dsKit), new LinearLayout.LayoutParams(-1, Math.max(1, dsKit.px(0.1f))));
        }
        if (section.path != null) {
            LinearLayout linearLayout3 = new LinearLayout(activity);
            linearLayout3.setGravity(16);
            linearLayout3.setPadding(0, dsKit.sp(1.0f), 0, dsKit.sp(1.0f));
            linearLayout3.addView(dsKit.text(section.path, 1.5f, gameTheme.fg, dsKit.ui), new LinearLayout.LayoutParams(0, -2, 1.0f));
            final String str = section.path;
            DsHome.ActionButton actionButton = new DsHome.ActionButton(dsKit, DsSize.S, "copy", Ds.tr("Copy", "Copiar"), false);
            actionButton.setOnClickListener(new View.OnClickListener() { // from class: io.github.belmantegu.dsold.android.HomeDetails$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    HomeDetails.lambda$addSection$0(activity, str, copied, view);
                }
            });
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.leftMargin = dsKit.sp(1.5f);
            linearLayout3.addView(actionButton, layoutParams2);
            list.add(actionButton);
            i = -1;
            linearLayout.addView(linearLayout3, new LinearLayout.LayoutParams(-1, -2));
            linearLayout.addView(line(activity, dsKit), new LinearLayout.LayoutParams(-1, Math.max(1, dsKit.px(0.1f))));
        } else {
            i = -1;
        }
        if (section.text != null) {
            TextView text2 = dsKit.text(section.text, 1.5f, gameTheme.fg, dsKit.ui);
            text2.setLineSpacing(0.0f, 1.1f);
            text2.setPadding(0, dsKit.sp(1.0f), 0, dsKit.sp(0.5f));
            linearLayout.addView(text2, new LinearLayout.LayoutParams(i, -2));
        }
    }

    static /* synthetic */ void lambda$addSection$0(Activity activity, String str, Copied copied, View view) {
        ClipboardManager clipboardManager = (ClipboardManager) activity.getSystemService("clipboard");
        if (clipboardManager != null) {
            clipboardManager.setPrimaryClip(ClipData.newPlainText("path", str));
        }
        if (copied != null) {
            copied.done();
        }
    }

    private static View line(Activity activity, DsKit dsKit) {
        View view = new View(activity);
        view.setBackgroundColor(dsKit.theme.line);
        return view;
    }
}
