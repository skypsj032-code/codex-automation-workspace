package com.church.recordmod;

public final class ChurchHttpTest {
    public static void main(String[] args) {
        check(ChurchHttp.HTTPS_API.equals("https://app.yonsei.or.kr/pro/"), "HTTPS API base");
        check(!ChurchHttp.HTTPS_API.startsWith("http://"), "no cleartext API base");
        check(ChurchHttp.apiUrl("liveurl.php?userid=x").equals(
                "https://app.yonsei.or.kr/pro/liveurl.php?userid=x"), "apiUrl joins path");
        check(ChurchHttp.apiUrl("").equals(ChurchHttp.HTTPS_API), "empty path");
        try {
            ChurchHttp.connect("https://127.0.0.1:9/ping", true).getResponseCode();
            check(false, "refused port should not connect");
        } catch (Exception ok) {
            // connection refused or unknown host
        }
        System.out.println("ChurchHttpTest PASS");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}