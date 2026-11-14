package com.church.recordmod;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Caches only publicly displayed product titles; never requests purchased audio. */
final class PublisherCatalog {
    interface Loader {String load(String url)throws Exception;}
    interface Listener {void update(Set<String> titles,String state);}
    private static final int MAGIC=0x50554231,MAX_PAGES=12;
    private static final Pattern LINKS=Pattern.compile("(?is)href\\s*=\\s*['\"]([^'\"]*list\\.php\\?[^'\"]*)['\"]");
    private final File directory;
    PublisherCatalog(File directory){this.directory=directory;}
    static int lastPage(String html,String category){
        int last=1;Matcher m=LINKS.matcher(html==null?"":html);
        while(m.find()){
            String u=m.group(1).replace("&amp;","&");
            if(!Pattern.compile("(?:\\?|&)ca_id="+Pattern.quote(category)+"(?:&|$)").matcher(u).find())continue;
            Matcher p=Pattern.compile("(?:\\?|&)page=([0-9]+)(?:&|$)").matcher(u);
            if(p.find())try{last=Math.max(last,Math.min(10000,Integer.parseInt(p.group(1))));}catch(Exception ignored){}
        }
        return last;
    }
    Set<String> read(String topic){
        LinkedHashSet<String> result=new LinkedHashSet<>();File f=file(topic);
        if(!f.isFile()||f.length()>512*1024)return result;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
            if(in.readInt()!=MAGIC)return result;
            int count=in.readInt();if(count<0||count>10000)return result;
            for(int i=0;i<count;i++)result.add(in.readUTF());
        }catch(Exception error){result.clear();}
        return result;
    }
    void update(String topic,Loader loader,Listener listener){
        Set<String> cached=read(topic);
        if(!cached.isEmpty())listener.update(new LinkedHashSet<>(cached),"cached");
        if(!SermonTopics.labels().contains(topic)){listener.update(cached,"failed");return;}
        String base=SermonTopics.publisherUrl(topic),category=base.substring(base.lastIndexOf('=')+1);
        LinkedHashSet<String> found=new LinkedHashSet<>();
        try{
            int last=1;
            for(int page=1;page<=last&&page<=MAX_PAGES;page++){
                String html=loader.load(base+"&page="+page);
                List<String> items=SermonPublisher.parseTitles(html);
                if(items.isEmpty())throw new IOException("주제 목록이 비었거나 형식이 변경됐습니다");
                found.addAll(items);last=Math.max(last,lastPage(html,category));
                LinkedHashSet<String> visible=new LinkedHashSet<>(cached);visible.addAll(found);
                listener.update(visible,"loading");
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            }
            if(last>MAX_PAGES)listener.update(new LinkedHashSet<>(found),"partial");
            else{write(topic,found);listener.update(new LinkedHashSet<>(found),"done");}
        }catch(Exception error){
            LinkedHashSet<String> available=new LinkedHashSet<>(cached);available.addAll(found);
            listener.update(available,"failed");
        }
    }
    private File file(String topic){return new File(directory,SermonTopics.publisherUrl(topic).replaceAll(".*=","")+".bin");}
    private void write(String topic,Set<String> titles){
        File tmp=null;
        try{
            if(!directory.isDirectory()&&!directory.mkdirs())return;
            tmp=File.createTempFile("publisher-",".tmp",directory);
            try(FileOutputStream f=new FileOutputStream(tmp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(f))){
                out.writeInt(MAGIC);out.writeInt(titles.size());for(String title:titles)out.writeUTF(title);out.flush();f.getFD().sync();
            }
            if(tmp.renameTo(file(topic)))tmp=null;
        }catch(Exception ignored){}finally{if(tmp!=null)tmp.delete();}
    }
    static String request(String address)throws Exception{
        URL url=new URL(address);
        if(!"https".equals(url.getProtocol())||!"www.yonseibooks.com".equals(url.getHost())||!"/shop/list.php".equals(url.getPath()))
            throw new IOException("허용되지 않은 주소");
        HttpURLConnection conn=(HttpURLConnection)url.openConnection();conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(5000);conn.setReadTimeout(8000);conn.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36");
        try{
            if(conn.getResponseCode()!=200)throw new IOException("목록 응답 오류");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("응답이 너무 큽니다");out.write(buffer,0,n);}
                return new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{conn.disconnect();}
    }
}
