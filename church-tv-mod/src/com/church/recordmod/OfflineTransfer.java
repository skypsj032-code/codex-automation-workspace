package com.church.recordmod;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Complete, finite, unprotected downloads; never reports a partial file as done. */
final class OfflineTransfer {
    enum Kind { DIRECT,HLS_TS,HLS_FMP4 }
    interface Progress {void update(int finished,int total,long bytes)throws IOException;}
    interface Cancel {boolean cancelled();}
    static final class Result {
        final Kind kind;final int segments;final long durationMs,bytes;
        Result(Kind kind,int segments,long durationMs,long bytes){
            this.kind=kind;this.segments=segments;this.durationMs=durationMs;this.bytes=bytes;
        }
    }
    private static final int PLAYLIST_LIMIT=4*1024*1024;
    private static final int SEGMENT_LIMIT=20000;
    private static final Pattern ATTRIBUTE=Pattern.compile("(?i)(?:^|,)\\s*([A-Z0-9-]+)=(?:\"([^\"]*)\"|([^,]*))");
    private OfflineTransfer(){}
    static Result download(String url,File destination,Progress progress,Cancel cancel)throws IOException{
        return download(url,destination,progress,cancel,false);
    }
    static Result download(String url,File destination,Progress progress,Cancel cancel,boolean audioOnly)throws IOException{
        if(destination==null)throw new IOException("저장 위치가 없습니다");
        try{
            return transfer(url,destination,progress,cancel,audioOnly);
        }catch(Exception error){
            destination.delete();
            if(error instanceof IOException)throw (IOException)error;
            throw new IOException("다운로드 오류: "+error.getMessage(),error);
        }
    }
    private static Result transfer(String url,File destination,Progress progress,Cancel cancel,boolean audioOnly)throws IOException{
        String target=validUrl(url,null);
        for(int depth=0;depth<6;depth++){
            check(cancel);
            HttpURLConnection connection=connect(target);
            try{
                String type=connection.getContentType();
                long expected=contentLength(connection);
                try(PushbackInputStream in=new PushbackInputStream(connection.getInputStream(),16)){
                    byte[] magic=new byte[7];int got=0,n;
                    while(got<magic.length&&(n=in.read(magic,got,magic.length-got))>0)got+=n;
                    if(got>0)in.unread(magic,0,got);
                    boolean hls=(got==7&&"#EXTM3U".equals(new String(magic,"UTF-8")))||
                        target.toLowerCase(Locale.US).contains(".m3u8")||
                        (type!=null&&type.toLowerCase(Locale.US).contains("mpegurl"));
                    if(!hls){
                        verifyKnownEnd(connection,expected);
                        long bytes;
                        try(OutputStream out=new FileOutputStream(destination,false)){
                            bytes=copy(in,out,expected,progress,cancel,0,0,0);
                        }
                        if(bytes==0)throw new IOException("빈 영상입니다");
                        return new Result(Kind.DIRECT,0,0,bytes);
                    }
                    String playlist=readPlaylist(in,cancel);
                    if(!playlist.trim().startsWith("#EXTM3U"))throw new IOException("HLS 목록을 확인하지 못했습니다");
                    String variant=chooseVariant(playlist,target,audioOnly);
                    if(variant!=null){target=variant;continue;}
                    return downloadPlaylist(playlist,target,destination,progress,cancel);
                }
            }finally{connection.disconnect();}
        }
        throw new IOException("영상 주소가 너무 여러 단계로 연결됩니다");
    }
    private static HttpURLConnection connect(String value)throws IOException{
        URL url=new URL(validUrl(value,null));
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent","Mozilla/5.0 (Android) Logosbox/1.0");
        c.setRequestProperty("Accept-Encoding","identity");
        int code=c.getResponseCode();
        if(code<200||code>=300){c.disconnect();throw new IOException("서버 HTTP "+code);}
        return c;
    }
    private static String validUrl(String value,String base)throws IOException{
        try{
            URI uri=base==null?URI.create(value):URI.create(base).resolve(value);
            if(uri.getHost()==null||uri.getUserInfo()!=null||
               !("http".equalsIgnoreCase(uri.getScheme())||"https".equalsIgnoreCase(uri.getScheme())))
                throw new IllegalArgumentException();
            return uri.toASCIIString();
        }catch(Exception error){throw new IOException("지원하지 않는 영상 주소입니다",error);}
    }
    private static String readPlaylist(InputStream in,Cancel cancel)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[8192];int count;
        while((count=in.read(bytes))!=-1){
            check(cancel);
            if(out.size()+count>PLAYLIST_LIMIT)throw new IOException("영상 목록이 너무 큽니다");
            out.write(bytes,0,count);
        }
        return out.toString("UTF-8");
    }
    private static String attr(String line,String name){
        int colon=line.indexOf(':');
        Matcher m=ATTRIBUTE.matcher(colon<0?line:line.substring(colon+1));
        while(m.find())if(name.equalsIgnoreCase(m.group(1)))return m.group(2)!=null?m.group(2):m.group(3).trim();
        return null;
    }
    private static String chooseVariant(String playlist,String base,boolean audioOnly)throws IOException{
        String best=null,audioGroup=null;long bestRate=-1;boolean bestBelow=false,bestPreferred=false;
        String[] lines=playlist.split("\\r?\\n");
        for(String raw:lines){
            String line=raw.trim();
            if(line.startsWith("#EXT-X-SESSION-KEY:"))
                throw new IOException("보호된 영상은 다운로드할 수 없습니다");
            String mediaType=line.startsWith("#EXT-X-MEDIA:")?attr(line,"TYPE"):null;
            if(!audioOnly&&("AUDIO".equalsIgnoreCase(mediaType)||"VIDEO".equalsIgnoreCase(mediaType))&&attr(line,"URI")!=null)
                throw new IOException("영상과 음성이 분리된 형식은 아직 저장할 수 없습니다");
        }
        for(int i=0;i<lines.length;i++){
            String line=lines[i].trim();
            if(!line.startsWith("#EXT-X-STREAM-INF:"))continue;
            String rateText=attr(line,"BANDWIDTH");
            long rate=0;
            try{if(rateText!=null)rate=Long.parseLong(rateText);}catch(NumberFormatException ignored){}
            int j=i+1;
            while(j<lines.length&&(lines[j].trim().isEmpty()||lines[j].trim().startsWith("#")))j++;
            if(j>=lines.length)throw new IOException("영상 화질 주소가 없습니다");
            String candidate=validUrl(lines[j].trim(),base);
            String codecs=attr(line,"CODECS");
            String codecNames=codecs==null?"":codecs.toLowerCase(Locale.US);
            boolean video=attr(line,"RESOLUTION")!=null||codecNames.contains("avc")||
                codecNames.contains("hvc")||codecNames.contains("hev")||
                codecNames.contains("vp09")||codecNames.contains("av01");
            boolean preferred=audioOnly?(!video&&codecNames.startsWith("mp4a")):video;
            // Prefer the best stream up to roughly 4 Mbps; fall back to the smallest above it.
            boolean below=rate<=4000000L;
            if(best==null||(preferred&&!bestPreferred)||(preferred==bestPreferred&&
                ((below&&!bestBelow)||(below==bestBelow&&(below?rate>bestRate:rate<bestRate))))){
                best=candidate;bestRate=rate;bestBelow=below;bestPreferred=preferred;audioGroup=attr(line,"AUDIO");
            }
            i=j;
        }
        if(audioOnly&&!bestPreferred&&audioGroup!=null){
            String first=null;
            for(String raw:lines){
                String line=raw.trim();
                if(!line.startsWith("#EXT-X-MEDIA:")||!"AUDIO".equalsIgnoreCase(attr(line,"TYPE"))||
                    !audioGroup.equals(attr(line,"GROUP-ID")))continue;
                String uri=attr(line,"URI");
                if(uri==null)continue;
                if("YES".equalsIgnoreCase(attr(line,"DEFAULT")))return validUrl(uri,base);
                if(first==null)first=uri;
            }
            if(first!=null)return validUrl(first,base);
        }
        return best;
    }
    private static Result downloadPlaylist(String playlist,String base,File output,Progress progress,Cancel cancel)throws IOException{
        if(!playlist.contains("#EXT-X-ENDLIST"))throw new IOException("생방송은 다운로드할 수 없습니다. 녹화 기능을 이용해 주세요");
        List<String> segments=new ArrayList<>();String init=null;boolean wantsSegment=false;
        long duration=0;
        for(String raw:playlist.split("\\r?\\n")){
            String line=raw.trim();
            if(line.startsWith("#EXT-X-KEY:")){
                String method=attr(line,"METHOD");
                if(!"NONE".equalsIgnoreCase(method))throw new IOException("암호화된 영상은 다운로드할 수 없습니다");
            }
            if(line.startsWith("#EXT-X-BYTERANGE")||line.startsWith("#EXT-X-GAP")||
               line.startsWith("#EXT-X-SKIP")||line.startsWith("#EXT-X-SESSION-KEY"))
                throw new IOException("이 영상의 조각 형식은 아직 다운로드할 수 없습니다");
            if(line.startsWith("#EXT-X-MAP:")){
                if(attr(line,"BYTERANGE")!=null)throw new IOException("이 영상의 초기화 형식은 아직 저장할 수 없습니다");
                String path=attr(line,"URI");
                if(path==null)throw new IOException("영상 초기화 조각이 없습니다");
                String map=validUrl(path,base);
                if(init!=null&&!init.equals(map))throw new IOException("초기화 조각이 바뀌는 영상은 아직 저장할 수 없습니다");
                init=map;
            }else if(line.startsWith("#EXTINF:")){
                if(wantsSegment)throw new IOException("영상 조각 주소가 빠졌습니다");
                wantsSegment=true;
                try{String d=line.substring(8).split(",",2)[0];duration+=(long)(Double.parseDouble(d)*1000);}
                catch(Exception invalid){throw new IOException("영상 길이를 읽지 못했습니다",invalid);}
            }else if(wantsSegment&&!line.isEmpty()&&!line.startsWith("#")){
                wantsSegment=false;segments.add(validUrl(line,base));
                if(segments.size()>SEGMENT_LIMIT)throw new IOException("영상 조각이 너무 많습니다");
            }
        }
        if(wantsSegment||segments.isEmpty())throw new IOException("영상 조각이 완전하지 않습니다");
        long bytes=0;int done=0;
        try(OutputStream out=new FileOutputStream(output,false)){
            if(init!=null)bytes+=downloadPart(init,out,progress,cancel,0,segments.size(),bytes);
            for(String segment:segments){
                check(cancel);
                bytes+=downloadPart(segment,out,progress,cancel,done,segments.size(),bytes);
                done++;
                if(progress!=null)progress.update(done,segments.size(),bytes);
            }
            out.flush();
        }
        if(bytes==0)throw new IOException("저장된 영상이 비어 있습니다");
        return new Result(init==null?Kind.HLS_TS:Kind.HLS_FMP4,done,duration,bytes);
    }
    private static long downloadPart(String url,OutputStream out,Progress progress,Cancel cancel,int done,int total,long previous)throws IOException{
        HttpURLConnection c=connect(url);
        try(InputStream in=c.getInputStream()){
            long expected=contentLength(c);
            verifyKnownEnd(c,expected);
            return copy(in,out,expected,progress,cancel,done,total,previous);
        }finally{c.disconnect();}
    }
    private static long copy(InputStream in,OutputStream out,long expected,Progress progress,Cancel cancel,
                             int done,int total,long previous)throws IOException{
        byte[] block=new byte[65536];long bytes=0;int n;
        while((n=in.read(block))!=-1){
            check(cancel);out.write(block,0,n);bytes+=n;
            if(progress!=null)progress.update(done,total,previous+bytes);
        }
        check(cancel);
        if(expected>=0&&bytes!=expected)throw new IOException("영상 데이터가 끝까지 전송되지 않았습니다");
        return bytes;
    }
    private static void check(Cancel cancel)throws IOException{
        if(Thread.currentThread().isInterrupted()||(cancel!=null&&cancel.cancelled()))
            throw new IOException("다운로드가 취소되었습니다");
    }
    private static long contentLength(HttpURLConnection c){
        try{String value=c.getHeaderField("Content-Length");return value==null?-1:Long.parseLong(value.trim());}
        catch(NumberFormatException ignored){return -1;}
    }
    private static void verifyKnownEnd(HttpURLConnection c,long length)throws IOException{
        String encoding=c.getHeaderField("Transfer-Encoding");
        if(length<0&&(encoding==null||!encoding.toLowerCase(Locale.US).contains("chunked")))
            throw new IOException("파일 전체 길이를 확인할 수 없어 저장하지 않았습니다");
    }
}
