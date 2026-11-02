package io.github.belmantegu.dsold.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/* loaded from: classes.dex */
public final class TabSpec {
    public final String icon;
    public final String id;
    public final List<OptionSpec> options;

    public TabSpec(String str, String str2, List<OptionSpec> list) {
        this.id = str;
        this.icon = str2;
        ArrayList arrayList = new ArrayList();
        for (OptionSpec optionSpec : list) {
            if (optionSpec.isVisible()) {
                arrayList.add(optionSpec);
            }
        }
        this.options = Collections.unmodifiableList(arrayList);
    }
}
