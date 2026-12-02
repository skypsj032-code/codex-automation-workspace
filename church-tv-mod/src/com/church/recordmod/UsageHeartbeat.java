package com.church.recordmod;

import android.content.Context;
import android.content.pm.PackageManager;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** Once per KST day silent usage ping — no UI on failure. */
final class UsageHeartbeat {
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static volatile boolean running;

    private UsageHeartbeat(){}

    static void maybeSend(final Context context){
        if(!UsageStatsPolicy.sharingEnabled(
            AppSettings.prefs(context).getBoolean(UsageStatsPolicy.PREF_SEND,true)))return;
        final String endpoint=endpoint(context);
        if(endpoint.isEmpty())return;
        final String today=kstDay();
        if(today.equals(AppSettings.prefs(context).getString(UsageStatsPolicy.PREF_LAST_DAY,"")))return;
        if(running)return;
        running=true;
        WORKER.execute(new Runnable(){
            @Override public void run(){
                try{
                    if(send(context,endpoint,today)){
                        AppSettings.prefs(context).edit().putString(UsageStatsPolicy.PREF_LAST_DAY,today).apply();
                    }
                }catch(Exception ignored){
                }finally{running=false;}
            }
        });
    }

    static String endpoint(Context context){
        String trends=SearchTrends.endpoint(context);
        if(trends.isEmpty()||!trends.endsWith("/v1/trends"))return "";
        return trends.substring(0,trends.length()-"/v1/trends".length())+"/v1/heartbeat";
    }

    private static boolean send(Context context,String endpoint,String day)throws Exception{
        String version=versionName(context);
        if(version.isEmpty())return false;
        byte[] body=new JSONObject()
            .put("client",UsageClientId.resolve(context))
            .put("version",version)
            .put("day",day)
            .toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection=(HttpURLConnection)new URL(endpoint).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(7000);
        try{
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json");
            connection.setFixedLengthStreamingMode(body.length);
            try(OutputStream output=connection.getOutputStream()){output.write(body);}
            int code=connection.getResponseCode();
            return code==204;
        }finally{connection.disconnect();}
    }

    private static String versionName(Context context){
        try{
            return context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;
        }catch(PackageManager.NameNotFoundException ex){
            return "";
        }
    }

    private static String kstDay(){
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
        return fmt.format(new Date());
    }
}