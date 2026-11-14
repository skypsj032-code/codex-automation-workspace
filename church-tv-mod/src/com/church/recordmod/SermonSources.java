package com.church.recordmod;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Network sources for the background catalog, independent of any Activity lifecycle. */
final class SermonSources implements SermonCatalogSync.Factory {
    private static final String API="https://app.yonsei.or.kr/pro/";
    private final String account;private final File cacheRoot;
    SermonSources(String account,File cacheRoot){this.account=account==null?"":account;this.cacheRoot=cacheRoot;}
    public List<SermonCatalogSync.Plan> create(){
        List<SermonCatalogSync.Plan> plans=new ArrayList<>();
        SermonPageCache cache=new SermonPageCache(cacheRoot);
        MergedSermons.Source logos=number->{
            String endpoint="tv_list.php?mt="+URLEncoder.encode(account,"UTF-8")+"&pg="+number+"&key=B139&list_qty=1000";
            JSONArray items=new JSONArray(request(API+endpoint,false));
            List<MergedSermons.Entry> found=new ArrayList<>();
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);if(item==null)continue;
                String url=item.optString("url",""),title=item.optString("title","");
                if(url.isEmpty()||title.isEmpty())continue;
                found.add(new MergedSermons.Entry(item.optString("seq",""),title,item.optString("date",""),
                    item.optString("thumbnail",""),url,"",MergedSermons.LOGOS));
            }
            return found;
        };
        // Page numbers have different contents at this size; keep them separate from old 50-item caches.
        MergedSermons.Source cachedLogos=number->cache.load("logos-index-1000:"+account,number,logos);
        plans.add(new SermonCatalogSync.Plan("logos",cachedLogos));
        for(YbsCatalog.Section section:YbsCatalog.group("B139").sections){
            MergedSermons.BoundedSource website=new MergedSermons.BoundedSource(){
                private volatile int last;
                public int lastPage(){return last;}
                public void restoreLastPage(int page){last=page;}
                public List<MergedSermons.Entry> load(int number)throws Exception{
                    String html=request(YbsCatalog.listUrl(section,number),true);
                    if(number==1)last=YbsCatalog.lastPage(html,section.code);
                    List<YbsCatalog.Video> videos=YbsCatalog.parseList(html,section.code);
                    if(number==1&&videos.isEmpty())throw new java.io.IOException("예배 목록을 확인하지 못했습니다");
                    List<MergedSermons.Entry> found=new ArrayList<>();
                    for(YbsCatalog.Video video:videos)found.add(new MergedSermons.Entry(
                        YbsCatalog.sequence(video.pageUrl),video.title,video.date,video.thumbnail,"",video.pageUrl,
                        MergedSermons.YBS,section.title));
                    return found;
                }
            };
            String key="ybs:"+section.code;
            MergedSermons.BoundedSource cached=new MergedSermons.BoundedSource(){
                public int lastPage(){return website.lastPage();}
                public void restoreLastPage(int page){website.restoreLastPage(page);}
                public List<MergedSermons.Entry> load(int number)throws Exception{return cache.load(key,number,website);}
            };
            plans.add(new SermonCatalogSync.Plan(key,cached));
        }
        return plans;
    }
    private static String request(String address,boolean ybs)throws Exception{
        String current=address;
        for(int redirects=0;redirects<4;redirects++){
            if(ybs&&!YbsCatalog.isOfficialUrl(current))throw new java.io.IOException("허용되지 않은 주소");
            HttpURLConnection connection=(HttpURLConnection)new URL(current).openConnection();
            connection.setInstanceFollowRedirects(!ybs);connection.setConnectTimeout(5000);connection.setReadTimeout(8000);
            connection.setRequestProperty("User-Agent",ybs?
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36":"YonseiChurchMobile/1.0 Android");
            connection.setRequestProperty("Accept",ybs?"text/html,application/xhtml+xml":"application/json");
            try{
                int status=connection.getResponseCode();
                if(ybs&&status>=300&&status<400){
                    String location=connection.getHeaderField("Location");
                    if(location==null)throw new java.io.IOException("페이지 주소가 없습니다");
                    current=new URL(new URL(current),location).toExternalForm();continue;
                }
                if(status<200||status>=300)throw new java.io.IOException("서버 HTTP "+status);
                try(InputStream input=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buffer=new byte[8192];int count;int limit=ybs?4*1024*1024:3*1024*1024;
                    while((count=input.read(buffer))!=-1){if(out.size()+count>limit)throw new java.io.IOException("응답이 너무 큽니다");out.write(buffer,0,count);}
                    return new String(out.toByteArray(),StandardCharsets.UTF_8);
                }
            }finally{connection.disconnect();}
        }
        throw new java.io.IOException("페이지 이동이 너무 많습니다");
    }
}
