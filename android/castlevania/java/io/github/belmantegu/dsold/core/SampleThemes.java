package io.github.belmantegu.dsold.core;

/* loaded from: classes.dex */
public final class SampleThemes {
    public static final GameTheme[] ALL;
    public static final GameTheme DMC;
    public static final GameTheme RAYMAN;

    private SampleThemes() {
    }

    static {
        GameTheme gameTheme = new GameTheme("dmc", "DMC4 Recomp", "DMC4", -15988213, -15593968, -15002345, -14214113, -13885148, -790802, -6582383, -2087377, -1, -10835969, -26052, -38324, new int[]{-7466984, -2087377, -5040353}, -1, 1944069679, 0.25f, 0.5f, 0.8f, "anton", "barlow_semi_condensed_semibold", true, 0.04f);
        DMC = gameTheme;
        GameTheme gameTheme2 = new GameTheme("rayman", "Rayman Origins", "Rayman", -15920872, -15657182, -15195856, -14471100, -14273974, -854273, -7102022, -14275, -14017280, -8600321, -30117, -38324, new int[]{-49781, -26081, GameTheme.CAUTION}, -14020096, -1929404366, 0.8f, 1.4f, 2.2f, "baloo2", "barlow_semi_condensed_semibold", false, 0.0f);
        RAYMAN = gameTheme2;
        ALL = new GameTheme[]{gameTheme, gameTheme2};
    }
}
