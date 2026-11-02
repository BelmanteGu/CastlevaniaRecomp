package io.github.belmantegu.dsold.core;

/* loaded from: classes.dex */
public final class DriverApproval {
    public static final int MAX_DRIVERS = 64;
    public static final int MAX_NAME = 48;
    public final String name;
    public final String repo;
    public final String sha256;

    public DriverApproval(String str, String str2, String str3) {
        this.sha256 = str;
        this.name = str2;
        this.repo = str3;
    }
}
