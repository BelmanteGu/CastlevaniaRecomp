package io.github.belmantegu.castlevaniarecomp;

/**
 * The on-device importer (android/castlevania/importer, libnximport.so): the player's own prod.keys/title.keys and
 * NSPs (base game + update) -> analysis/*.bin and extract/romfs/ in the app's data folder. Streams, checks every block
 * against the NCA's own hashes, resumes where it stopped, never logs key values.
 */
final class NativeImporter {
    /** The full game's application title (the update 0100BA4026E94800 belongs to it). */
    static final String TITLE_ID = "0100BA4026E94000";

    interface Callback {
        void progress(String phase, long done, long total, String item);

        void log(String line);
    }

    private static boolean loaded;
    private static String loadError;

    static synchronized boolean load() {
        if (!loaded && loadError == null) {
            try {
                System.loadLibrary("nximport");
                loaded = true;
            } catch (Throwable t) {
                loadError = String.valueOf(t);
            }
        }
        return loaded;
    }

    static String loadError() {
        return loadError;
    }

    /** 0 on success, else see lastError(); 4 = cancelled. The fds stay open (the caller closes them). */
    static native int run(String outDir, String[] names, int[] fds, String titleId, boolean verify, Callback cb);

    static native void cancel();

    static native String lastError();

    private NativeImporter() {
    }
}
