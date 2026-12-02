package com.church.recordmod;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/** Church API requests prefer HTTPS; HTTP is used only when HTTPS fails. */
public final class ChurchHttp {
    public static final String HTTPS_API = "https://app.yonsei.or.kr/pro/";
    public static final String HTTP_API = "http://app.yonsei.or.kr/pro/";

    private ChurchHttp() {}

    public static HttpURLConnection openApiConnection(String pathAndQuery) throws IOException {
        IOException httpsFailure = null;
        try {
            return connect(HTTPS_API + pathAndQuery, true);
        } catch (IOException error) {
            httpsFailure = error;
        }
        try {
            return connect(HTTP_API + pathAndQuery, true);
        } catch (IOException httpFailure) {
            if (httpsFailure != null) {
                httpFailure.addSuppressed(httpsFailure);
            }
            throw httpFailure;
        }
    }

    static HttpURLConnection connect(String fullUrl, boolean followRedirects) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(fullUrl).openConnection();
        connection.setInstanceFollowRedirects(followRedirects);
        return connection;
    }
}