package io.github.belmantegu.castlevaniarecomp;

import io.github.belmantegu.castlevaniarecomp.FeedbackClient;
import io.github.belmantegu.logrelay.ErrorModel;
import io.github.belmantegu.logrelay.LogEnvelope;
import io.github.belmantegu.logrelay.RequestSigner;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
final class FeedbackClient {
    static final Sleeper REAL_SLEEPER = new Sleeper() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackClient$$ExternalSyntheticLambda0
        @Override // io.github.belmantegu.castlevaniarecomp.FeedbackClient.Sleeper
        public final void sleep(long j) {
            Thread.sleep(j);
        }
    };

    interface Sleeper {
        void sleep(long j) throws InterruptedException;
    }

    interface Transport {
        Response call(String str, String str2, Map<String, String> map, byte[] bArr) throws IOException;
    }

    private FeedbackClient() {
    }

    static final class Response {
        final String body;
        final int status;

        Response(int i, String str) {
            this.status = i;
            this.body = str == null ? "" : str;
        }
    }

    static final class Failure extends IOException {
        final int attempts;
        String endpoint;
        final ErrorModel error;

        Failure(ErrorModel errorModel, int i, Throwable th) {
            super(errorModel.code + " (HTTP " + errorModel.status + "): " + errorModel.message, th);
            this.endpoint = "";
            this.error = errorModel;
            this.attempts = i;
        }

        Failure at(String str) {
            this.endpoint = str;
            return this;
        }
    }

    static final class Config {
        final List<String> games = new ArrayList();
        final List<String> keyIds = new ArrayList();
        int maxBytes = 98304;
        int powBits = 16;
        long serverTime;

        Config() {
        }
    }

    static final class Sent {
        int attempts;
        boolean duplicate;
        int envelopeBytes;
        long expiresAt;
        int httpStatus;
        String receipt = "";
        String deleteToken = "";

        Sent() {
        }
    }

    static Config config(Transport transport, Sleeper sleeper, String str) throws Failure {
        Response retry = retry(transport, sleeper, "GET", str + "/v1/config", null, null, new int[1]);
        Config config = new Config();
        config.games.addAll(strings(retry.body, "games"));
        config.keyIds.addAll(strings(retry.body, "key_ids"));
        config.maxBytes = (int) Math.min(num(retry.body, "max_bytes", 98304L), 4194304L);
        config.powBits = (int) Math.max(0L, Math.min(num(retry.body, "pow_bits", 16L), 24L));
        config.serverTime = num(retry.body, "server_time", 0L);
        return config;
    }

    static Failure compatibility(Config config, String str, String str2) {
        if (!config.games.isEmpty() && !config.games.contains(str)) {
            return new Failure(ErrorModel.parse(403, "{\"error\":{\"code\":\"game_not_allowed\",\"message\":\"Game '" + str + "' is not in the server's list: " + String.valueOf(config.games) + "\",\"retryable\":false}}"), 0, null).at("GET /v1/config");
        }
        if (config.keyIds.isEmpty() || config.keyIds.contains(str2)) {
            return null;
        }
        return new Failure(ErrorModel.parse(400, "{\"error\":{\"code\":\"unknown_key\",\"message\":\"The server accepts keys " + String.valueOf(config.keyIds) + " and this build uses " + str2 + "\",\"retryable\":false}}"), 0, null).at("GET /v1/config");
    }

    static Sent send(Transport transport, Sleeper sleeper, LongSupplier longSupplier, String str, KeyPair keyPair, byte[] bArr, String str2, Config config) throws IOException {
        IOException iOException;
        Response response;
        try {
            byte[] sealText = LogEnvelope.sealText(str2, bArr);
            if (sealText.length > config.maxBytes) {
                throw new Failure(ErrorModel.parse(413, "{\"error\":{\"code\":\"too_large\",\"message\":\"envelope " + sealText.length + " bytes, server limit " + config.maxBytes + "\",\"retryable\":false}}"), 0, null).at("POST /v1/reports");
            }
            long asLong = (config.serverTime <= 0 || Math.abs(config.serverTime - longSupplier.getAsLong()) <= 120) ? 0L : config.serverTime - longSupplier.getAsLong();
            RequestSigner.Signed sign = sign(keyPair, sealText, longSupplier.getAsLong() + asLong, config.powBits);
            Failure failure = null;
            int i = 1;
            boolean z = false;
            boolean z2 = false;
            while (i <= 4) {
                LinkedHashMap linkedHashMap = new LinkedHashMap(sign.headers);
                linkedHashMap.put("Content-Type", "application/octet-stream");
                try {
                    response = transport.call("POST", str + "/v1/reports", linkedHashMap, sealText);
                    iOException = null;
                } catch (IOException e) {
                    iOException = e;
                    response = new Response(0, "");
                }
                if (response.status / 100 == 2) {
                    Sent sent = new Sent();
                    sent.receipt = str(response.body, "receipt");
                    sent.deleteToken = sign.deleteToken;
                    sent.expiresAt = num(response.body, "expires_at", 0L);
                    sent.duplicate = response.body.contains("\"duplicate\":true");
                    sent.httpStatus = response.status;
                    sent.attempts = i;
                    sent.envelopeBytes = sealText.length;
                    if (sent.receipt.isEmpty()) {
                        throw new Failure(ErrorModel.parse(response.status, "{\"error\":{\"code\":\"bad_reply\",\"message\":\"2xx without a receipt\"}}"), i, null).at("POST /v1/reports");
                    }
                    return sent;
                }
                ErrorModel parse = ErrorModel.parse(response.status, response.body);
                Failure at = new Failure(parse, i, iOException).at("POST /v1/reports");
                RequestSigner.Signed signed = sign;
                if ("clock_skew".equals(parse.code) && !z) {
                    long serverTimeOf = serverTimeOf(response.body);
                    if (serverTimeOf <= 0) {
                        serverTimeOf = config(transport, sleeper, str).serverTime;
                    }
                    if (serverTimeOf <= 0) {
                        serverTimeOf = longSupplier.getAsLong();
                    }
                    sign = sign(keyPair, sealText, serverTimeOf, config.powBits);
                    z = true;
                } else if ("pow_invalid".equals(parse.code) && !z2) {
                    sign = sign(keyPair, sealText, longSupplier.getAsLong() + asLong, config(transport, sleeper, str).powBits);
                    z2 = true;
                } else {
                    if (!parse.shouldRetry()) {
                        throw at;
                    }
                    if (i == 4) {
                        throw at;
                    }
                    long backoffMs = parse.retryAfterS >= 0 ? parse.retryAfterS * 1000 : Feedback.backoffMs(i);
                    if (backoffMs > 30000) {
                        throw at;
                    }
                    pause(sleeper, backoffMs);
                    sign = signed;
                }
                i++;
                failure = at;
            }
            if (failure != null) {
                throw failure;
            }
            throw new IOException("request failed");
        } catch (GeneralSecurityException e2) {
            throw new IOException("could not seal the report: " + e2.getMessage(), e2);
        }
    }

    private static RequestSigner.Signed sign(KeyPair keyPair, byte[] bArr, long j, int i) throws IOException {
        try {
            return RequestSigner.sign(keyPair, "castlevania", j, bArr, i);
        } catch (GeneralSecurityException e) {
            throw new IOException("could not sign the report: " + e.getMessage(), e);
        }
    }

    static boolean delete(Transport transport, Sleeper sleeper, String str, String str2, String str3) throws Failure {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        linkedHashMap.put("X-LR-Delete-Token", str3);
        try {
            retry(transport, sleeper, "DELETE", str + "/v1/reports/" + str2, linkedHashMap, null, new int[1]);
            return true;
        } catch (Failure e) {
            if ("not_found".equals(e.error.code) || e.error.status == 404) {
                return false;
            }
            throw e;
        }
    }

    private static Response retry(Transport transport, Sleeper sleeper, String str, String str2, Map<String, String> map, byte[] bArr, int[] iArr) throws Failure {
        Map<String, String> linkedHashMap;
        Response response;
        int i = 1;
        Failure failure = null;
        while (i <= 4) {
            iArr[0] = i;
            if (map == null) {
                try {
                    linkedHashMap = new LinkedHashMap<>();
                } catch (IOException e) {
                    e = e;
                    response = new Response(0, "");
                }
            } else {
                linkedHashMap = map;
            }
            response = transport.call(str, str2, linkedHashMap, bArr);
            e = null;
            if (response.status / 100 == 2) {
                return response;
            }
            ErrorModel parse = ErrorModel.parse(response.status, response.body);
            Failure at = new Failure(parse, i, e).at(str + " " + pathOf(str2));
            if (parse.shouldRetry() && i != 4) {
                long backoffMs = parse.retryAfterS >= 0 ? parse.retryAfterS * 1000 : Feedback.backoffMs(i);
                if (backoffMs <= 30000) {
                    pause(sleeper, backoffMs);
                    i++;
                    failure = at;
                }
            }
            throw at;
        }
        throw failure;
    }

    private static void pause(Sleeper sleeper, long j) throws Failure {
        try {
            sleeper.sleep(j);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Failure(ErrorModel.parse(0, ""), 0, e).at("(interrupted)");
        }
    }

    static String pathOf(String str) {
        try {
            String path = new URI(str).getPath();
            return path == null ? str : path;
        } catch (URISyntaxException unused) {
            return str;
        }
    }

    static long serverTimeOf(String str) {
        return num(str, "server_time", 0L);
    }

    private static String str(String str, String str2) {
        Matcher matcher = Pattern.compile("\"" + str2 + "\"\\s*:\\s*\"([^\"]{0,200})\"").matcher(str);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static long num(String str, String str2, long j) {
        Matcher matcher = Pattern.compile("\"" + str2 + "\"\\s*:\\s*(\\d{1,15})").matcher(str);
        return matcher.find() ? Long.parseLong(matcher.group(1)) : j;
    }

    private static List<String> strings(String str, String str2) {
        ArrayList arrayList = new ArrayList();
        Matcher matcher = Pattern.compile("\"" + str2 + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(str);
        if (!matcher.find()) {
            return arrayList;
        }
        Matcher matcher2 = Pattern.compile("\"([A-Za-z0-9_-]{1,64})\"").matcher(matcher.group(1));
        while (matcher2.find()) {
            arrayList.add(matcher2.group(1));
        }
        return arrayList;
    }

    static Transport https(final String str) {
        return new Transport() { // from class: io.github.belmantegu.castlevaniarecomp.FeedbackClient$$ExternalSyntheticLambda1
            @Override // io.github.belmantegu.castlevaniarecomp.FeedbackClient.Transport
            public final FeedbackClient.Response call(String str2, String str3, Map map, byte[] bArr) {
                return FeedbackClient.lambda$https$0(str, str2, str3, map, bArr);
            }
        };
    }

    static /* synthetic */ Response lambda$https$0(String str, String str2, String str3, Map map, byte[] bArr) throws IOException {
        if (!str3.startsWith("https://")) {
            throw new IOException("https only");
        }
        HttpURLConnection httpURLConnection = (HttpURLConnection) new URL(str3).openConnection();
        try {
            httpURLConnection.setConnectTimeout(15000);
            httpURLConnection.setReadTimeout(15000);
            httpURLConnection.setInstanceFollowRedirects(false);
            httpURLConnection.setRequestMethod(str2);
            httpURLConnection.setRequestProperty("User-Agent", "CastlevaniaRecomp/" + str + " (Android)");
            httpURLConnection.setRequestProperty("Accept", "application/json");
            for (Map.Entry entry : map.entrySet()) {
                httpURLConnection.setRequestProperty((String) entry.getKey(), (String) entry.getValue());
            }
            if (bArr != null) {
                httpURLConnection.setDoOutput(true);
                httpURLConnection.setFixedLengthStreamingMode(bArr.length);
                OutputStream outputStream = httpURLConnection.getOutputStream();
                try {
                    outputStream.write(bArr);
                    if (outputStream != null) {
                        outputStream.close();
                    }
                } finally {
                }
            }
            int responseCode = httpURLConnection.getResponseCode();
            return new Response(responseCode, read(responseCode >= 400 ? httpURLConnection.getErrorStream() : httpURLConnection.getInputStream()));
        } finally {
            httpURLConnection.disconnect();
        }
    }

    private static String read(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            return "";
        }
        try {
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] bArr = new byte[2048];
            while (true) {
                int read = inputStream.read(bArr);
                if (read <= 0 || byteArrayOutputStream.size() >= 65536) {
                    break;
                }
                byteArrayOutputStream.write(bArr, 0, read);
            }
            String str = new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8);
            if (inputStream != null) {
                inputStream.close();
            }
            return str;
        } catch (Throwable th) {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
            }
            throw th;
        }
    }
}
