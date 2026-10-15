package io.github.belmantegu.castlevaniarecomp;

/* loaded from: classes.dex */
final class DriverInstaller {
    private static final long MAX_BYTES = 419430400;

    private DriverInstaller() {
    }

    /* JADX WARN: Code restructure failed: missing block: B:100:0x019d, code lost:
    
        return r4;
     */
    /* JADX WARN: Code restructure failed: missing block: B:102:0x01ab, code lost:
    
        throw new java.io.IOException(io.github.belmantegu.castlevaniarecomp.Lang.s("Could not put the driver in place", "Não deu para guardar o driver"));
     */
    /* JADX WARN: Code restructure failed: missing block: B:103:0x014b, code lost:
    
        r3 = "-" + r4.version;
     */
    /* JADX WARN: Code restructure failed: missing block: B:104:0x0135, code lost:
    
        r2 = r19;
     */
    /* JADX WARN: Code restructure failed: missing block: B:105:0x012d, code lost:
    
        r2 = r18;
     */
    /* JADX WARN: Code restructure failed: missing block: B:107:0x01b9, code lost:
    
        throw new java.io.IOException(io.github.belmantegu.castlevaniarecomp.Lang.s("The library is not ARM64 (64-bit)", "A biblioteca não é ARM64 (64 bits)"));
     */
    /* JADX WARN: Code restructure failed: missing block: B:109:0x01ba, code lost:
    
        r0 = move-exception;
     */
    /* JADX WARN: Code restructure failed: missing block: B:120:0x01cb, code lost:
    
        throw new java.io.IOException(r4);
     */
    /* JADX WARN: Code restructure failed: missing block: B:122:0x01d9, code lost:
    
        throw new java.io.IOException(io.github.belmantegu.castlevaniarecomp.Lang.s("The package has no driver library", "O pacote não tem a biblioteca do driver"));
     */
    /* JADX WARN: Code restructure failed: missing block: B:124:0x01df, code lost:
    
        throw new java.io.IOException(r3);
     */
    /* JADX WARN: Code restructure failed: missing block: B:38:0x009c, code lost:
    
        throw new java.io.IOException(io.github.belmantegu.castlevaniarecomp.Lang.s("The package is too big", "O pacote é grande demais"));
     */
    /* JADX WARN: Code restructure failed: missing block: B:70:0x00d1, code lost:
    
        r2.close();
     */
    /* JADX WARN: Code restructure failed: missing block: B:72:0x00d6, code lost:
    
        if (r8 != null) goto L51;
     */
    /* JADX WARN: Code restructure failed: missing block: B:73:0x00d8, code lost:
    
        r8 = "";
     */
    /* JADX WARN: Code restructure failed: missing block: B:74:0x00d9, code lost:
    
        r2 = io.github.belmantegu.castlevaniarecomp.DriverChecks.parseMeta(r8);
        r3 = io.github.belmantegu.castlevaniarecomp.DriverChecks.validate(r2, android.os.Build.VERSION.SDK_INT);
     */
    /* JADX WARN: Code restructure failed: missing block: B:75:0x00e3, code lost:
    
        if (r3 != null) goto L96;
     */
    /* JADX WARN: Code restructure failed: missing block: B:76:0x00e5, code lost:
    
        r3 = new java.io.File(r1, r2.libraryName);
     */
    /* JADX WARN: Code restructure failed: missing block: B:77:0x00f0, code lost:
    
        if (r3.isFile() == false) goto L94;
     */
    /* JADX WARN: Code restructure failed: missing block: B:78:0x00f2, code lost:
    
        r4 = io.github.belmantegu.castlevaniarecomp.DriverChecks.checkLibrarySize(r3.length());
     */
    /* JADX WARN: Code restructure failed: missing block: B:79:0x00fa, code lost:
    
        if (r4 != null) goto L92;
     */
    /* JADX WARN: Code restructure failed: missing block: B:80:0x00fc, code lost:
    
        r4 = new byte[20];
        r5 = new java.io.FileInputStream(r3);
     */
    /* JADX WARN: Code restructure failed: missing block: B:82:0x0105, code lost:
    
        r6 = r5.read(r4);
     */
    /* JADX WARN: Code restructure failed: missing block: B:83:0x0109, code lost:
    
        r5.close();
     */
    /* JADX WARN: Code restructure failed: missing block: B:84:0x0110, code lost:
    
        if (io.github.belmantegu.castlevaniarecomp.DriverChecks.isAarch64Elf(r4, r6) == false) goto L82;
     */
    /* JADX WARN: Code restructure failed: missing block: B:85:0x0112, code lost:
    
        r4 = new io.github.belmantegu.castlevaniarecomp.DriverStore.Info();
        r4.library = r2.libraryName;
        r4.name = r2.name;
        r4.version = r2.version();
        r4.source = r17;
     */
    /* JADX WARN: Code restructure failed: missing block: B:86:0x0129, code lost:
    
        if (r18 != null) goto L64;
     */
    /* JADX WARN: Code restructure failed: missing block: B:87:0x012b, code lost:
    
        r2 = "";
     */
    /* JADX WARN: Code restructure failed: missing block: B:88:0x012f, code lost:
    
        r4.url = r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:89:0x0131, code lost:
    
        if (r19 != null) goto L68;
     */
    /* JADX WARN: Code restructure failed: missing block: B:90:0x0133, code lost:
    
        r2 = "";
     */
    /* JADX WARN: Code restructure failed: missing block: B:91:0x0137, code lost:
    
        r4.sha256 = r2;
        r4.size = r3.length();
        r2 = r4.name;
     */
    /* JADX WARN: Code restructure failed: missing block: B:92:0x0147, code lost:
    
        if (r4.version.isEmpty() == false) goto L72;
     */
    /* JADX WARN: Code restructure failed: missing block: B:93:0x0149, code lost:
    
        r3 = "";
     */
    /* JADX WARN: Code restructure failed: missing block: B:94:0x015e, code lost:
    
        r4.id = io.github.belmantegu.castlevaniarecomp.DriverChecks.sanitizeId(r2 + r3);
        io.github.belmantegu.castlevaniarecomp.DriverStore.write(r1, r4);
        r2 = new java.io.File(io.github.belmantegu.castlevaniarecomp.DriverStore.root(r15), r4.id);
     */
    /* JADX WARN: Code restructure failed: missing block: B:95:0x018b, code lost:
    
        if (r4.id.equals(io.github.belmantegu.castlevaniarecomp.DriverStore.activeId(r15)) == false) goto L76;
     */
    /* JADX WARN: Code restructure failed: missing block: B:96:0x018d, code lost:
    
        io.github.belmantegu.castlevaniarecomp.DriverStore.setActive(r15, "");
     */
    /* JADX WARN: Code restructure failed: missing block: B:97:0x0191, code lost:
    
        io.github.belmantegu.castlevaniarecomp.DriverStore.deleteTree(r2);
     */
    /* JADX WARN: Code restructure failed: missing block: B:98:0x0198, code lost:
    
        if (r1.renameTo(r2) == false) goto L80;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    static io.github.belmantegu.castlevaniarecomp.DriverStore.Info install(android.content.Context r15, java.io.InputStream r16, java.lang.String r17, java.lang.String r18, java.lang.String r19) throws java.io.IOException {
        /*
            Method dump skipped, instructions count: 497
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: io.github.belmantegu.castlevaniarecomp.DriverInstaller.install(android.content.Context, java.io.InputStream, java.lang.String, java.lang.String, java.lang.String):io.github.belmantegu.castlevaniarecomp.DriverStore$Info");
    }
}
