package com.church.recordmod;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

final class SearchTrends {
    private static final String CONSENT="video_trend_consent";
    private static final String INSTALL="video_trend_install";
    private static final String ISSUED="video_trend_install_issued";
    private static final Pattern TERM=Pattern.compile("[\\p{L} ]{2,36}");

    static String endpoint(Context context){
        int id=context.getResources().getIdentifier("logosbox_trends_url","string",context.getPackageName());
        return id==0?"":context.getString(id);
    }
    static boolean participating(Context context){
        SharedPreferences prefs=AppSettings.prefs(context);
        boolean stored=prefs.getBoolean(CONSENT,true);
        if(SearchTrendsPolicy.needsDeclineMigration(prefs.contains(CONSENT),stored)){
            prefs.edit().putBoolean(CONSENT,true).apply();
        }
        return SearchTrendsPolicy.participates();
    }
    static String publicTerm(String title,String query){
        if(!TERM.matcher(query).matches()||!VideoSearch.matches(title,query))return "";
        StringBuilder spaced=new StringBuilder();
        for(int offset=0;offset<query.length();){
            int letter=query.codePointAt(offset);
            if(letter!=' '){
                if(spaced.length()>0)spaced.append("[\\s\\p{Z}]*");
                spaced.append(Pattern.quote(new String(Character.toChars(letter))));
            }
            offset+=Character.charCount(letter);
        }
        Matcher match=Pattern.compile("(?iu)"+spaced).matcher(title);
        if(!match.find())return "";
        String label=VideoSearch.clean(match.group());
        return TERM.matcher(label).matches()?label:"";
    }

    static void vote(Context context,String endpoint,String term)throws Exception{
        if(!participating(context))return;
        SharedPreferences prefs=AppSettings.prefs(context);
        String token=prefs.getString(INSTALL,"");
        long now=System.currentTimeMillis(),age=now-prefs.getLong(ISSUED,0);
        if(token.isEmpty()||age<0||age>=7L*24*60*60*1000){
            token=UUID.randomUUID().toString();
            prefs.edit().putString(INSTALL,token).putLong(ISSUED,now).apply();
        }
        byte[] body=new JSONObject().put("term",term).put("client",token).toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection=connection(endpoint);
        try{
            connection.setRequestMethod("POST");connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json");
            connection.setFixedLengthStreamingMode(body.length);
            try(OutputStream output=connection.getOutputStream()){output.write(body);}
            connection.getResponseCode();
        }finally{connection.disconnect();}
    }

    static List<String> read(String endpoint)throws Exception{
        HttpURLConnection connection=connection(endpoint);
        try(InputStream input=connection.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
            byte[] chunk=new byte[1024];
            for(int count;(count=input.read(chunk))!=-1;){
                if(buffer.size()+count>8192)throw new IOException("Invalid trends response");
                buffer.write(chunk,0,count);
            }
            JSONArray terms=new JSONObject(buffer.toString("UTF-8")).getJSONArray("terms");
            List<String> result=new ArrayList<>();
            for(int i=0;i<Math.min(10,terms.length());i++){
                String term=terms.getString(i);
                if(TERM.matcher(term).matches())result.add(term);
            }
            return result;
        }finally{connection.disconnect();}
    }

    private static HttpURLConnection connection(String endpoint)throws IOException{
        URL url=new URL(endpoint);
        if(!url.getProtocol().equals("https")||url.getUserInfo()!=null||!url.getPath().equals("/v1/trends")||
                url.getQuery()!=null||url.getRef()!=null)throw new IOException("Invalid trends endpoint");
        HttpURLConnection connection=(HttpURLConnection)url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);connection.setReadTimeout(7000);
        return connection;
    }
}
