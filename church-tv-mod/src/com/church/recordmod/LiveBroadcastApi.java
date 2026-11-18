package com.church.recordmod;

import android.content.Context;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Reads the ORIGINAL church app's public live-status response.
 * liveflag=Y and a public URL are required before any automatic capture.
 */
public final class LiveBroadcastApi {
    private LiveBroadcastApi(){}
    public static final class LiveInfo {
        public final boolean open;
        public final String url;
        public final String message;
        public LiveInfo(boolean open,String url,String message){
            this.open=open;this.url=url;this.message=message;
        }
    }
    public static String userId(Context context){
        try{
            Class<?> clazz=Class.forName("yonsei_church.yonsei.tv.utils.PreferenceManager");
            Object saved=clazz.getMethod("getInstance",Context.class).invoke(null,context);
            Object id=clazz.getMethod("getString",String.class,String.class)
                .invoke(saved,"userId","");
            return id instanceof String?(String)id:"";
        }catch(Exception ignored){return "";}
    }
    public static LiveInfo current(Context context) throws Exception{
        String endpoint="http://app.yonsei.or.kr/pro/liveurl.php?userid="+
            URLEncoder.encode(userId(context),"UTF-8");
        HttpURLConnection con=(HttpURLConnection)new URL(endpoint).openConnection();
        con.setConnectTimeout(10000);
        con.setReadTimeout(10000);
        con.setInstanceFollowRedirects(true);
        con.setRequestProperty("User-Agent","Mozilla/5.0 (Android) YonseiChurchMobile");
        try{
            int status=con.getResponseCode();
            if(status<200||status>=300)
                throw new IllegalStateException("방송 서버 HTTP "+status);
            try(InputStream in=con.getInputStream();
                ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];
                int n;
                while((n=in.read(buf))!=-1){
                    if(out.size()+n>100*1024)
                        throw new IllegalStateException("방송 응답이 너무 깁니다");
                    out.write(buf,0,n);
                }
                JSONObject json=new JSONObject(out.toString("UTF-8"));
                String flag=json.optString("liveflag","");
                String url=json.optString("url","");
                String msg=json.optString("livebr","");
                boolean valid="Y".equalsIgnoreCase(flag)&&
                    (url.startsWith("https://")||url.startsWith("http://"));
                publishWatchCheck(context,flag,valid);
                return new LiveInfo(valid,valid?url:null,
                    msg.isEmpty()?"방송 시작 대기":msg);
            }
        }finally{con.disconnect();}
    }
    static void publishWatchCheck(Context context,String flag,boolean open){
        if(open||"N".equalsIgnoreCase(flag))ChurchQuickWidget.showWatchCheck(context,open);
    }
}
