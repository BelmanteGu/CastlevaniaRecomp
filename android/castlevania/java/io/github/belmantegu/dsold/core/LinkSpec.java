package io.github.belmantegu.dsold.core;

/* loaded from: classes.dex */
public final class LinkSpec {
    public final String id;
    public final ImageRef image;
    public final String name;
    public final String url;

    public static final class ImageRef {
        public final String path;
        public final String sha256;
        public final int size;
        public final String type;

        public ImageRef(String str, String str2, int i, String str3) {
            this.path = str;
            this.sha256 = str2;
            this.size = i;
            this.type = str3;
        }
    }

    public LinkSpec(String str, String str2, String str3, ImageRef imageRef) {
        this.id = str;
        this.name = str2;
        this.url = str3;
        this.image = imageRef;
    }

    public String host() {
        return LinkPolicy.hostOf(this.url);
    }
}
