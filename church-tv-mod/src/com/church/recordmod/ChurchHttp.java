package com.church.recordmod;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/** Church app API calls use HTTPS only ({@value #HTTPS_API}). */
public final class ChurchHttp {
    public static final String HTTPS_API = "https://app.yonsei.or.kr/pro/";

    private ChurchHttp() {}

    public static HttpURLConnection openApiConnection(String pathAndQuery) throws IOException {
        return connect(apiUrl(pathAndQuery), true);
    }

    static String apiUrl(String pathAndQuery) {
        if (pathAndQuery == null || pathAndQuery.isEmpty()) {
            return HTTPS_API;
        }
        return HTTPS_API + pathAndQuery;
    }

    static HttpURLConnection connect(String fullUrl, boolean followRedirects) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(fullUrl).openConnection();
        connection.setInstanceFollowRedirects(followRedirects);
        return connection;
    }
}