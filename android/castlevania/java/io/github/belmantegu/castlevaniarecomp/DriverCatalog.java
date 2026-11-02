package io.github.belmantegu.castlevaniarecomp;

import io.github.belmantegu.castlevaniarecomp.DriverCatalog;
import io.github.belmantegu.dsold.core.LinksConfig;
import io.github.belmantegu.dsold.core.LinksException;
import io.github.belmantegu.dsold.core.MiniJson;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
final class DriverCatalog {
    static final long CACHE_TTL_S = 3600;
    static final int CONNECT_MS = 15000;
    static final int MAX_ASSETS_PER_RELEASE = 12;
    static final long MAX_BYTES = 157286400;
    static final int MAX_ITEMS_PER_REPO = 40;
    static final int MAX_LISTING_BYTES = 2097152;
    static final int MAX_REDIRECTS = 5;
    static final int READ_MS = 30000;
    static final Source[] SOURCES = {new Source("MrPurple666/purple-turnip", "MrPurple666 / purple-turnip", "Turnip (Mesa) builds for Adreno", "Builds do Turnip (Mesa) para Adreno"), new Source("Weab-chan/freedreno_turnip-CI", "Weab-chan / freedreno_turnip-CI", "Automatic builds of Mesa's freedreno/Turnip", "Builds automáticos do freedreno/Turnip do Mesa"), new Source("whitebelyash/AdrenoToolsDrivers", "whitebelyash / AdrenoToolsDrivers", "Mainline Turnip packages in the AdrenoTools format", "Pacotes Turnip (mainline) no formato AdrenoTools"), new Source("K11MCH1/AdrenoToolsDrivers", "K11MCH1 / AdrenoToolsDrivers", "Qualcomm stock and Turnip packages", "Pacotes Qualcomm de fábrica e Turnip")};
    private static final Pattern REPO = Pattern.compile("[A-Za-z0-9._-]{1,40}/[A-Za-z0-9._-]{1,80}");
    private static final Pattern ASSET = Pattern.compile("[A-Za-z0-9._+-]{1,120}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");

    interface Cache {
        String get(String str);

        void put(String str, String str2, long j);

        long time(String str);
    }

    interface Http {
        Reply get(String str, String str2) throws IOException;
    }

    interface Progress {
        void update(long j, long j2) throws IOException;
    }

    enum Trust {
        APPROVED,
        RELEASE_HASH,
        UNVERIFIED
    }

    private DriverCatalog() {
    }

    static final class Source {
        final String noteEn;
        final String notePt;
        final String repo;
        final String title;

        Source(String str, String str2, String str3, String str4) {
            this.repo = str;
            this.title = str2;
            this.noteEn = str3;
            this.notePt = str4;
        }

        String note() {
            return Lang.s(this.noteEn, this.notePt);
        }
    }

    static final class Item {
        String asset;
        String date = "";
        String digest = "";
        boolean prerelease;
        String release;
        String repo;
        long size;
        String url;

        Item() {
        }
    }

    static final class Listing {
        final long fetchedS;
        final List<Item> items;
        final boolean stale;

        Listing(List<Item> list, boolean z, long j) {
            this.items = list;
            this.stale = z;
            this.fetchedS = j;
        }
    }

    static final class Downloaded {
        final String approvedName;
        final File file;
        final String sha256;
        final Trust trust;

        Downloaded(File file, String str, Trust trust, String str2) {
            this.file = file;
            this.sha256 = str;
            this.trust = trust;
            this.approvedName = str2;
        }
    }

    static final class Reply {
        final InputStream body;
        final long length;
        final String location;
        final long rateResetS;
        final int status;

        Reply(int i, String str, long j, long j2, InputStream inputStream) {
            this.status = i;
            this.location = str;
            this.length = j;
            this.rateResetS = j2;
            this.body = inputStream;
        }
    }

    static final class Row {
        final String hint;
        final String icon;
        final String label;

        Row(String str, String str2, String str3) {
            this.icon = str;
            this.label = str2;
            this.hint = str3;
        }
    }

    static List<Row> sourceRows() {
        ArrayList arrayList = new ArrayList();
        for (Source source : SOURCES) {
            arrayList.add(new Row("github", source.title, source.note()));
        }
        return arrayList;
    }

    static Row packageRow(Item item, Set<String> set) {
        String str;
        String str2;
        String s;
        StringBuilder sb;
        boolean z = (item.digest.isEmpty() || set == null || !set.contains(item.digest)) ? false : true;
        if (z) {
            str = "shieldok";
        } else {
            str = item.digest.isEmpty() ? "shieldwarn" : "download";
        }
        String format = String.format(Locale.US, "%.1f MB", Double.valueOf(item.size / 1048576.0d));
        if (z) {
            s = Lang.s("approved", "aprovado");
            sb = new StringBuilder(" · ");
        } else if (item.digest.isEmpty()) {
            s = Lang.s("no hash", "sem hash");
            sb = new StringBuilder(" · ");
        } else {
            str2 = "";
            return new Row(str, item.asset, format + str2);
        }
        sb.append(s);
        str2 = sb.toString();
        return new Row(str, item.asset, format + str2);
    }

    static boolean allowedRepo(String str) {
        if (str == null) {
            return false;
        }
        for (Source source : SOURCES) {
            if (source.repo.equalsIgnoreCase(str)) {
                return true;
            }
        }
        return false;
    }

    static boolean allowedAsset(String str) {
        if (str == null || !ASSET.matcher(str).matches() || str.startsWith(".")) {
            return false;
        }
        String lowerCase = str.toLowerCase(Locale.ROOT);
        return lowerCase.endsWith(".zip") || lowerCase.endsWith(".adpkg");
    }

    static boolean allowedDownloadUrl(String str, String str2) {
        String substring;
        int indexOf;
        if (str == null || str2 == null || !allowedRepo(str2) || str.length() > 600) {
            return false;
        }
        String str3 = "https://github.com/" + str2 + "/releases/download/";
        if (!str.regionMatches(true, 0, str3, 0, str3.length()) || (indexOf = (substring = str.substring(str3.length())).indexOf(47)) < 1) {
            return false;
        }
        int i = indexOf + 1;
        if (substring.indexOf(47, i) >= 0) {
            return false;
        }
        return substring.substring(0, indexOf).matches("[A-Za-z0-9._+%@-]{1,200}") && substring.substring(i).matches("[A-Za-z0-9._+%-]{1,200}");
    }

    static boolean allowedRedirect(String str) {
        if (str == null || !str.startsWith("https://") || str.length() > 2048) {
            return false;
        }
        for (int i = 0; i < str.length(); i++) {
            if (str.charAt(i) <= ' ' || str.charAt(i) >= 127 || str.charAt(i) == '\\') {
                return false;
            }
        }
        String substring = str.substring(8);
        int length = substring.length();
        char[] cArr = {'/', '?', '#'};
        for (int i2 = 0; i2 < 3; i2++) {
            int indexOf = substring.indexOf(cArr[i2]);
            if (indexOf >= 0 && indexOf < length) {
                length = indexOf;
            }
        }
        String lowerCase = substring.substring(0, length).toLowerCase(Locale.ROOT);
        if (lowerCase.contains("@") || lowerCase.contains(":")) {
            return false;
        }
        return lowerCase.equals("github.com") || (lowerCase.endsWith(".githubusercontent.com") && lowerCase.length() > 22);
    }

    static String listingUrl(String str) {
        return "https://api.github.com/repos/" + str + "/releases?per_page=20";
    }

    static Listing list(Source source, Http http, Cache cache, long j) throws IOException {
        Reply reply;
        if (!allowedRepo(source.repo)) {
            throw new IOException("repository not allowed");
        }
        String str = "listing:" + source.repo;
        String str2 = cache.get(str);
        long time = cache.time(str);
        if (str2 != null && time > 0 && j >= time && j - time < CACHE_TTL_S) {
            return new Listing(parse(source.repo, str2), false, time);
        }
        IOException failure;
        try {
            reply = http.get(listingUrl(source.repo), "application/vnd.github+json");
            failure = null;
        } catch (IOException e) {
            reply = null;
            failure = ((e instanceof UnknownHostException) || (e instanceof SocketTimeoutException) || (e instanceof ConnectException)) ? new IOException(Lang.s("No connection to GitHub. Check the internet and try again.", "Sem conexão com o GitHub. Verifique a internet e tente de novo."), e) : e;
        }
        if (reply != null) {
            try {
                if (reply.status == 200) {
                    String readText = readText(reply.body, MAX_LISTING_BYTES);
                    List<Item> parse = parse(source.repo, readText);
                    cache.put(str, readText, j);
                    return new Listing(parse, false, j);
                }
                failure = new IOException(statusText(reply, j));
            } finally {
                close(reply.body);
            }
        }
        if (str2 != null) {
            try {
                return new Listing(parse(source.repo, str2), true, time);
            } catch (IOException unused) {
                throw failure;
            }
        }
        throw failure;
    }

    private static String statusText(Reply reply, long j) {
        String str;
        String str2;
        if (reply.status == 403 || reply.status == 429) {
            long j2 = reply.rateResetS > j ? ((reply.rateResetS - j) + 59) / 60 : 0L;
            int i = reply.status;
            if (j2 > 0) {
                str = "; try again in about " + j2 + " min";
            } else {
                str = "; try again later";
            }
            String str3 = "GitHub's request limit was reached (HTTP " + i + ")" + str + ".";
            int i2 = reply.status;
            if (j2 > 0) {
                str2 = "; tente de novo em cerca de " + j2 + " min";
            } else {
                str2 = "; tente mais tarde";
            }
            return Lang.s(str3, "O limite de consultas do GitHub foi atingido (HTTP " + i2 + ")" + str2 + ".");
        }
        if (reply.status == 404) {
            return Lang.s("GitHub: repository or releases not found (HTTP 404).", "GitHub: repositório ou releases não encontrados (HTTP 404).");
        }
        return "GitHub: HTTP " + reply.status;
    }

    static List<Item> parse(String str, String str2) throws IOException {
        try {
            Object parse = MiniJson.parse(str2, 200000);
            if (!(parse instanceof List)) {
                throw new IOException(Lang.s("GitHub's answer is not a list of releases.", "A resposta do GitHub não é uma lista de releases."));
            }
            ArrayList arrayList = new ArrayList();
            loop0: for (Object obj : (List) parse) {
                if (obj instanceof Map) {
                    Map map = (Map) obj;
                    if (Boolean.TRUE.equals(map.get("draft"))) {
                        continue;
                    } else {
                        String clean = clean(str(map.get("name")), 80);
                        String clean2 = clean(str(map.get("tag_name")), 80);
                        if (clean.isEmpty()) {
                            clean = clean2;
                        }
                        String str3 = str(map.get("published_at"));
                        int i = 0;
                        String substring = (str3.length() < 10 || !str3.substring(0, 10).matches("\\d{4}-\\d{2}-\\d{2}")) ? "" : str3.substring(0, 10);
                        Object obj2 = map.get("assets");
                        if (obj2 instanceof List) {
                            for (Object obj3 : (List) obj2) {
                                if ((obj3 instanceof Map) && i < MAX_ASSETS_PER_RELEASE) {
                                    Map map2 = (Map) obj3;
                                    String str4 = str(map2.get("name"));
                                    String str5 = str(map2.get("browser_download_url"));
                                    if (allowedAsset(str4) && allowedDownloadUrl(str5, str)) {
                                        Item item = new Item();
                                        item.repo = str;
                                        item.release = clean;
                                        item.asset = str4;
                                        item.url = str5;
                                        item.date = substring;
                                        item.prerelease = Boolean.TRUE.equals(map.get("prerelease"));
                                        Object obj4 = map2.get("size");
                                        item.size = obj4 instanceof Long ? ((Long) obj4).longValue() : 0L;
                                        if (item.size >= 0 && item.size <= MAX_BYTES) {
                                            String lowerCase = str(map2.get("digest")).toLowerCase(Locale.ROOT);
                                            if (lowerCase.startsWith("sha256:") && SHA.matcher(lowerCase.substring(7)).matches()) {
                                                item.digest = lowerCase.substring(7);
                                            }
                                            arrayList.add(item);
                                            i++;
                                            if (arrayList.size() >= 40) {
                                                break loop0;
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            continue;
                        }
                    }
                }
            }
            return arrayList;
        } catch (LinksException | RuntimeException e) {
            throw new IOException(Lang.s("GitHub's answer could not be read.", "Não deu para ler a resposta do GitHub."), e);
        }
    }

    private static String str(Object obj) {
        return obj instanceof String ? (String) obj : "";
    }

    static String clean(String str, int i) {
        StringBuilder sb = new StringBuilder();
        for (int i2 = 0; i2 < str.length() && sb.length() < i; i2++) {
            char charAt = str.charAt(i2);
            if (charAt >= ' ' && charAt != 127 && ((charAt < 8203 || charAt > 8207) && ((charAt < 8234 || charAt > 8238) && (charAt < 8294 || charAt > 8297)))) {
                sb.append(charAt);
            }
        }
        return sb.toString().trim();
    }

    /* JADX WARN: Code restructure failed: missing block: B:109:0x0157, code lost:
    
        r4 = r26.get(r2);
     */
    /* JADX WARN: Code restructure failed: missing block: B:91:0x0151, code lost:
    
        if (r25.contains(r2) == false) goto L83;
     */
    /* JADX WARN: Code restructure failed: missing block: B:92:0x0153, code lost:
    
        if (r26 != null) goto L82;
     */
    /* JADX WARN: Code restructure failed: missing block: B:93:0x0155, code lost:
    
        r4 = "";
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    static Downloaded download(Item item, File file, Http http, Progress progress, Set<String> set, Map<String, String> map) throws IOException {
        if (!allowedDownloadUrl(item.url, item.repo) || !allowedAsset(item.asset)) {
            throw new IOException("package URL not allowed");
        }
        if (item.size > MAX_BYTES) {
            throw tooBig();
        }
        String str = item.url;
        for (int i = 0; i <= MAX_REDIRECTS; i++) {
            Reply reply = http.get(str, "application/octet-stream");
            try {
                if (reply.status / 100 == 3) {
                    str = reply.location == null ? "" : reply.location;
                    if (!allowedRedirect(str)) {
                        throw new IOException(Lang.s("The download was redirected somewhere that is not GitHub: refused.", "O download foi redirecionado para fora do GitHub: recusado."));
                    }
                    continue;
                }
                try {
                    if (reply.status != 200) {
                        if (reply.status != 403 && reply.status != 429) {
                            throw new IOException("GitHub: HTTP " + reply.status);
                        }
                        throw new IOException(statusText(reply, System.currentTimeMillis() / 1000));
                    }
                    long expected = reply.length > 0 ? reply.length : item.size;
                    if (reply.length > MAX_BYTES || expected > MAX_BYTES) {
                        throw tooBig();
                    }
                    MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
                    byte[] buf = new byte[65536];
                    long got = 0;
                    try (FileOutputStream out = new FileOutputStream(file)) {
                        boolean first = true;
                        int read;
                        while ((read = reply.body.read(buf)) > 0) {
                            if (first) {
                                if (read < 4 || buf[0] != 80 || buf[1] != 75 || buf[2] != 3 || buf[3] != 4) {
                                    throw new IOException(Lang.s("The file is not a zip package.", "O arquivo não é um pacote zip."));
                                }
                                first = false;
                            }
                            got += read;
                            if (got > MAX_BYTES) {
                                throw tooBig();
                            }
                            out.write(buf, 0, read);
                            messageDigest.update(buf, 0, read);
                            if (progress != null) {
                                progress.update(got, expected);
                            }
                        }
                    }
                    if (got == 0) {
                        throw new IOException(Lang.s("The download was empty.", "O download veio vazio."));
                    }
                    String hex = hex(messageDigest.digest());
                    if (!item.digest.isEmpty() && !item.digest.equals(hex)) {
                        throw new IOException(Lang.s("The download does not match the checksum the release publishes: discarded.", "O arquivo baixado não bate com o checksum publicado na release: descartado."));
                    }
                    boolean approved = set != null && set.contains(hex);
                    String note = approved ? (map == null ? "" : map.get(hex)) : null;
                    Trust trust = approved ? Trust.APPROVED : !item.digest.isEmpty() ? Trust.RELEASE_HASH : Trust.UNVERIFIED;
                    return new Downloaded(file, hex, trust, note == null ? "" : note);
                } catch (IOException | RuntimeException | NoSuchAlgorithmException e) {
                    try {
                        Files.deleteIfExists(file.toPath());
                    } catch (IOException unused) {
                    }
                    if (e instanceof IOException) {
                        throw (IOException) e;
                    }
                    if (e instanceof RuntimeException) {
                        throw (RuntimeException) e;
                    }
                    throw new IOException(e);
                }
            } finally {
                close(reply.body);
            }
        }
        throw new IOException(Lang.s("Too many redirects.", "Redirecionamentos demais."));
    }

    private static IOException tooBig() {
        return new IOException(Lang.s("The package is bigger than 150 MB: refused.", "O pacote tem mais de 150 MB: recusado."));
    }

    static String hex(byte[] bArr) {
        StringBuilder sb = new StringBuilder(bArr.length * 2);
        for (byte b : bArr) {
            sb.append(Character.forDigit((b >> 4) & 15, 16));
            sb.append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }

    private static String readText(InputStream inputStream, int i) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr = new byte[LinksConfig.MAX_PAYLOAD];
        while (true) {
            int read = inputStream.read(bArr);
            if (read > 0) {
                if (byteArrayOutputStream.size() + read > i) {
                    throw new IOException(Lang.s("GitHub's answer is too big.", "A resposta do GitHub é grande demais."));
                }
                byteArrayOutputStream.write(bArr, 0, read);
            } else {
                return new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }

    private static void close(InputStream inputStream) {
        if (inputStream != null) {
            try {
                inputStream.close();
            } catch (IOException unused) {
            }
        }
    }

    static Http https(final String str) {
        return new Http() { // from class: io.github.belmantegu.castlevaniarecomp.DriverCatalog$$ExternalSyntheticLambda0
            @Override // io.github.belmantegu.castlevaniarecomp.DriverCatalog.Http
            public final DriverCatalog.Reply get(String str2, String str3) throws IOException {
                return DriverCatalog.lambda$https$0(str, str2, str3);
            }
        };
    }

    static /* synthetic */ Reply lambda$https$0(String str, String str2, String str3) throws IOException {
        InputStream inputStream;
        if (!str2.startsWith("https://")) {
            throw new IOException("https only");
        }
        final HttpURLConnection httpURLConnection = (HttpURLConnection) new URL(str2).openConnection();
        httpURLConnection.setConnectTimeout(CONNECT_MS);
        httpURLConnection.setReadTimeout(READ_MS);
        httpURLConnection.setInstanceFollowRedirects(false);
        httpURLConnection.setRequestProperty("User-Agent", "CastlevaniaRecomp/" + str + " (Android; driver catalog)");
        httpURLConnection.setRequestProperty("Accept", str3);
        httpURLConnection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        int responseCode = httpURLConnection.getResponseCode();
        long j = 0;
        try {
            String headerField = httpURLConnection.getHeaderField("X-RateLimit-Reset");
            if (headerField != null) {
                j = Long.parseLong(headerField.trim());
            }
        } catch (NumberFormatException unused) {
        }
        long j2 = j;
        if (responseCode >= 400) {
            inputStream = httpURLConnection.getErrorStream();
        } else {
            inputStream = responseCode / 100 == 3 ? null : httpURLConnection.getInputStream();
        }
        if (inputStream == null) {
            inputStream = new ByteArrayInputStream(new byte[0]);
        }
        return new Reply(responseCode, httpURLConnection.getHeaderField("Location"), httpURLConnection.getContentLengthLong(), j2, new FilterInputStream(inputStream) { // from class: io.github.belmantegu.castlevaniarecomp.DriverCatalog.1
            @Override // java.io.FilterInputStream, java.io.InputStream, java.io.Closeable, java.lang.AutoCloseable
            public void close() throws IOException {
                try {
                    super.close();
                } finally {
                    httpURLConnection.disconnect();
                }
            }
        });
    }

    static final class FileCache implements Cache {
        private final File dir;

        FileCache(File file) {
            this.dir = file;
        }

        private File file(String str) {
            return new File(this.dir, "catalog-" + str.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
        }

        @Override // io.github.belmantegu.castlevaniarecomp.DriverCatalog.Cache
        public String get(String str) {
            File file = file(str);
            try {
                if (!file.isFile() || file.length() > 2097152) {
                    return null;
                }
                return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            } catch (IOException unused) {
                return null;
            }
        }

        @Override // io.github.belmantegu.castlevaniarecomp.DriverCatalog.Cache
        public long time(String str) {
            File file = file(str);
            if (file.isFile()) {
                return file.lastModified() / 1000;
            }
            return 0L;
        }

        @Override // io.github.belmantegu.castlevaniarecomp.DriverCatalog.Cache
        public void put(String str, String str2, long j) {
            try {
                this.dir.mkdirs();
                File file = file(str);
                Files.write(file.toPath(), str2.getBytes(StandardCharsets.UTF_8), new OpenOption[0]);
                file.setLastModified(j * 1000);
            } catch (IOException unused) {
            }
        }
    }
}
