package io.github.belmantegu.dsold.android;

import io.github.belmantegu.dsold.core.LinksClient;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/* loaded from: classes.dex */
public final class HttpsTransport implements LinksClient.Transport {
    private static final int CONNECT_MS = 5000;
    private static final int READ_MS = 5000;
    private final String host;

    public HttpsTransport(String str) {
        this.host = str;
    }

    @Override // io.github.belmantegu.dsold.core.LinksClient.Transport
    public LinksClient.Response get(String str, String str2, int i) throws IOException {
        URL url = new URL(str);
        if (!"https".equals(url.getProtocol()) || !this.host.equals(url.getHost()) || url.getUserInfo() != null || (url.getPort() != -1 && url.getPort() != 443)) {
            throw new IOException("refused: not the project's https host");
        }
        HttpURLConnection httpURLConnection = (HttpURLConnection) url.openConnection();
        try {
            httpURLConnection.setInstanceFollowRedirects(false);
            httpURLConnection.setConnectTimeout(5000);
            httpURLConnection.setReadTimeout(5000);
            httpURLConnection.setUseCaches(false);
            httpURLConnection.setRequestMethod("GET");
            httpURLConnection.setRequestProperty("Accept-Encoding", "identity");
            httpURLConnection.setRequestProperty("User-Agent", "ds-links/1");
            if (str2 != null) {
                httpURLConnection.setRequestProperty("If-None-Match", str2);
            }
            int responseCode = httpURLConnection.getResponseCode();
            if (responseCode != 200) {
                return new LinksClient.Response(responseCode, null, null);
            }
            if (httpURLConnection.getContentLengthLong() > i) {
                throw new IOException("response larger than allowed");
            }
            InputStream inputStream = httpURLConnection.getInputStream();
            try {
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                byte[] bArr = new byte[4096];
                do {
                    int read = inputStream.read(bArr);
                    if (read > 0) {
                        byteArrayOutputStream.write(bArr, 0, read);
                    } else {
                        LinksClient.Response response = new LinksClient.Response(responseCode, byteArrayOutputStream.toByteArray(), httpURLConnection.getHeaderField("ETag"));
                        if (inputStream != null) {
                            inputStream.close();
                        }
                        return response;
                    }
                } while (byteArrayOutputStream.size() <= i);
                throw new IOException("response larger than allowed");
            } finally {
            }
        } finally {
            httpURLConnection.disconnect();
        }
    }
}
