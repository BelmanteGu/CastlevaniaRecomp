package io.github.belmantegu.ds.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/* loaded from: classes.dex */
public final class LinksClient {
    public static final String BUCKET = "site-links";
    private static final String K_ENV = "env";
    private static final String K_ETAG = "etag";
    private static final String K_FETCH = "last_fetch";
    private static final String K_VER = "last_ver";
    public static final long MIN_INTERVAL_S = 86400;
    private final String app;
    private final Clock clock;
    private final List<LinkSpec> defaults;
    private final String endpoint;
    private final String imageBase;
    private final List<String> publicKeys;
    private final Store store;
    private final Transport transport;

    public interface Clock {
        long nowSeconds();
    }

    public interface Store {
        String get(String str);

        byte[] getBlob(String str);

        void pruneBlobs(Set<String> set);

        void put(String str, String str2);

        void putBlob(String str, byte[] bArr);
    }

    public interface Transport {
        Response get(String str, String str2, int i) throws IOException;
    }

    public static final class Response {
        public final byte[] body;
        public final String etag;
        public final int status;

        public Response(int i, byte[] bArr, String str) {
            this.status = i;
            this.body = bArr;
            this.etag = str;
        }
    }

    public static final class Snapshot {
        public final List<DriverApproval> drivers;
        public final Map<String, byte[]> images;
        public final List<LinkSpec> links;
        public final boolean remote;
        public final long version;

        public static Snapshot embedded(List<LinkSpec> list) {
            return new Snapshot(list, new LinkedHashMap(), false, 0L);
        }

        Snapshot(List<LinkSpec> list, Map<String, byte[]> map, boolean z, long j) {
            this(list, map, z, j, new ArrayList());
        }

        Snapshot(List<LinkSpec> list, Map<String, byte[]> map, boolean z, long j, List<DriverApproval> list2) {
            this.drivers = Collections.unmodifiableList(list2);
            this.links = Collections.unmodifiableList(list);
            this.images = Collections.unmodifiableMap(map);
            this.remote = z;
            this.version = j;
        }
    }

    public LinksClient(Transport transport, Store store, List<String> list, String str, String str2, String str3, List<LinkSpec> list2, Clock clock) {
        String replaceAll = str2.replaceAll("/+$", "");
        if (!replaceAll.startsWith("https://") || replaceAll.indexOf(64) >= 0 || replaceAll.indexOf(63) >= 0 || replaceAll.indexOf(35) >= 0 || replaceAll.substring(8).contains("/") || replaceAll.length() < 12) {
            throw new IllegalArgumentException("base URL must be https://host");
        }
        this.transport = transport;
        this.store = store;
        this.publicKeys = list;
        this.app = str;
        this.endpoint = replaceAll + str3 + "?app=" + str + "&v=1";
        StringBuilder sb = new StringBuilder();
        sb.append(replaceAll);
        sb.append("/storage/v1/object/public/site-links/");
        this.imageBase = sb.toString();
        this.defaults = list2;
        this.clock = clock;
    }

    public Snapshot defaults() {
        return new Snapshot(this.defaults, new LinkedHashMap(), false, 0L);
    }

    public Snapshot cached() {
        byte[] blob;
        try {
            String str = this.store.get(K_ENV);
            if (str == null) {
                return defaults();
            }
            LinksConfig parse = LinksConfig.parse(str, this.publicKeys, this.app, this.clock.nowSeconds(), lastVersion());
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            for (LinkSpec linkSpec : parse.links) {
                if (linkSpec.image != null && (blob = this.store.getBlob(linkSpec.image.sha256)) != null) {
                    try {
                        ImageVerifier.verify(blob, linkSpec.image);
                        linkedHashMap.put(linkSpec.id, blob);
                    } catch (LinksException unused) {
                    }
                }
            }
            return new Snapshot(parse.links, linkedHashMap, true, parse.version, parse.drivers);
        } catch (LinksException | RuntimeException unused2) {
            return defaults();
        }
    }

    public Snapshot refresh() {
        char c;
        Response response;
        try {
            long nowSeconds = this.clock.nowSeconds();
            Snapshot cached = cached();
            long longOf = longOf(this.store.get(K_FETCH));
            boolean z = cached.remote;
            for (LinkSpec linkSpec : cached.links) {
                if (linkSpec.image != null && !cached.images.containsKey(linkSpec.id)) {
                    z = false;
                }
            }
            if (z && longOf > 0 && nowSeconds >= longOf && nowSeconds - longOf < 86400) {
                return cached;
            }
            Response response2 = this.transport.get(this.endpoint, cached.remote ? this.store.get(K_ETAG) : null, LinksConfig.MAX_ENVELOPE);
            if (response2 == null) {
                return cached;
            }
            if (response2.status == 304 && cached.remote) {
                this.store.put(K_FETCH, Long.toString(nowSeconds));
                return cached;
            }
            char c2 = 200;
            if (response2.status == 200 && response2.body != null) {
                String strictUtf8 = strictUtf8(response2.body);
                LinksConfig parse = LinksConfig.parse(strictUtf8, this.publicKeys, this.app, nowSeconds, lastVersion());
                HashSet hashSet = new HashSet();
                for (LinkSpec linkSpec2 : parse.links) {
                    if (linkSpec2.image != null) {
                        hashSet.add(linkSpec2.image.sha256);
                        if (this.store.getBlob(linkSpec2.image.sha256) == null) {
                            try {
                                try {
                                    response = this.transport.get(this.imageBase + linkSpec2.image.path, null, 262144);
                                } catch (LinksException | IOException unused) {
                                }
                            } catch (LinksException | IOException unused2) {
                                c = c2;
                            }
                            if (response != null) {
                                c = 200;
                                if (response.status == 200) {
                                    try {
                                        ImageVerifier.verify(response.body, linkSpec2.image);
                                        this.store.putBlob(linkSpec2.image.sha256, response.body);
                                    } catch (LinksException | IOException unused3) {
                                    }
                                }
                                c2 = c;
                            }
                            c = 200;
                            c2 = c;
                        }
                    }
                }
                this.store.put(K_ENV, strictUtf8);
                this.store.put(K_VER, Long.toString(Math.max(parse.version, lastVersion())));
                this.store.put(K_FETCH, Long.toString(nowSeconds));
                if (response2.etag != null && response2.etag.length() < 128) {
                    this.store.put(K_ETAG, response2.etag);
                }
                this.store.pruneBlobs(hashSet);
                return cached();
            }
            return cached;
        } catch (LinksException | IOException | RuntimeException unused4) {
            return cached();
        }
    }

    private long lastVersion() {
        return longOf(this.store.get(K_VER));
    }

    private static long longOf(String str) {
        if (str == null) {
            return 0L;
        }
        try {
            return Long.parseLong(str);
        } catch (NumberFormatException unused) {
            return 0L;
        }
    }

    private static String strictUtf8(byte[] bArr) throws LinksException {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bArr)).toString();
        } catch (CharacterCodingException unused) {
            throw new LinksException(LinksException.BAD_JSON, "not UTF-8");
        }
    }

    public List<String> urls() {
        ArrayList arrayList = new ArrayList();
        arrayList.add(this.endpoint);
        arrayList.add(this.imageBase);
        return arrayList;
    }
}
