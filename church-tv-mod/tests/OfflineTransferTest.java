package com.church.recordmod;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class OfflineTransferTest {
    private static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",exchange->{
            String path=exchange.getRequestURI().getPath();
            if(path.equals("/missing.ts")){exchange.sendResponseHeaders(404,-1);exchange.close();return;}
            if(path.equals("/truncated.mp4")){
                exchange.sendResponseHeaders(200,100);
                try(java.io.OutputStream out=exchange.getResponseBody()){out.write(new byte[]{1,2,3});}
                catch(java.io.IOException ignored){}
                exchange.close();return;
            }
            String body;
            if(path.equals("/master.m3u8"))body="#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000\nmedia.m3u8\n";
            else if(path.equals("/mixed.m3u8"))body="#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=3000000,CODECS=\"mp4a.40.2\"\naudio.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=1280x720\nmedia.m3u8\n";
            else if(path.equals("/audio.m3u8"))body="#EXTM3U\n#EXTINF:1,\none.ts\n#EXT-X-ENDLIST\n";
            else if(path.equals("/media.m3u8"))body="#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:3.0,\none.ts\n#EXTINF:2.0,\ntwo.ts\n#EXT-X-ENDLIST\n";
            else if(path.equals("/fragment.m3u8"))body="#EXTM3U\n#EXT-X-MAP:URI=\"init.mp4\"\n#EXTINF:2,\nfrag.m4s\n#EXT-X-ENDLIST\n";
            else if(path.equals("/live.m3u8"))body="#EXTM3U\n#EXTINF:2,\none.ts\n";
            else if(path.equals("/encrypted.m3u8"))body="#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n#EXTINF:2,\none.ts\n#EXT-X-ENDLIST\n";
            else if(path.equals("/range.m3u8"))body="#EXTM3U\n#EXT-X-BYTERANGE:10@0\n#EXTINF:2,\none.ts\n#EXT-X-ENDLIST\n";
            else if(path.equals("/separate.m3u8"))body="#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",URI=\"audio.m3u8\"\n#EXT-X-STREAM-INF:BANDWIDTH=800000,AUDIO=\"a\"\nmedia.m3u8\n";
            else if(path.equals("/missing.m3u8"))body="#EXTM3U\n#EXTINF:2,\none.ts\n#EXTINF:2,\nmissing.ts\n#EXT-X-ENDLIST\n";
            else if(path.equals("/one.ts"))body="FIRST";
            else if(path.equals("/two.ts"))body="SECOND";
            else if(path.equals("/init.mp4"))body="INIT";
            else if(path.equals("/frag.m4s"))body="FRAGMENT";
            else body="DIRECT";
            byte[] b=body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200,b.length);
            try(java.io.OutputStream out=exchange.getResponseBody()){out.write(b);}
        });
        server.start();
        File folder=Files.createTempDirectory("offline-transfer-test").toFile();
        try{
            String base="http://127.0.0.1:"+server.getAddress().getPort();
            File data=new File(folder,"test.part");
            OfflineTransfer.Result hls=OfflineTransfer.download(base+"/master.m3u8",data,null,null);
            check(hls.kind==OfflineTransfer.Kind.HLS_TS,"TS HLS selected");
            check("FIRSTSECOND".equals(new String(Files.readAllBytes(data.toPath()),StandardCharsets.UTF_8)),"every segment in order");
            check(hls.segments==2&&hls.durationMs==5000,"complete segment count and duration");
            OfflineTransfer.Result mixed=OfflineTransfer.download(base+"/mixed.m3u8",data,null,null);
            check(mixed.segments==2,"video variant preferred over audio-only variant");
            OfflineTransfer.Result audio=OfflineTransfer.download(base+"/mixed.m3u8",data,null,null,true);
            check(audio.segments==1,"audio download uses an audio-only variant when the server offers one");
            OfflineTransfer.Result separate=OfflineTransfer.download(base+"/separate.m3u8",data,null,null,true);
            check(separate.segments==1,"audio download follows the separate audio group");
            check(OfflineTransfer.download(base+"/master.m3u8",data,null,null,true).segments==2,
                "a combined stream is still usable for audio extraction");
            OfflineTransfer.Result mp4=OfflineTransfer.download(base+"/fragment.m3u8",data,null,null);
            check(mp4.kind==OfflineTransfer.Kind.HLS_FMP4,"fMP4 HLS selected");
            check("INITFRAGMENT".equals(new String(Files.readAllBytes(data.toPath()),StandardCharsets.UTF_8)),"initialization segment saved");
            OfflineTransfer.Result direct=OfflineTransfer.download(base+"/file.mp4",data,null,null);
            check(direct.kind==OfflineTransfer.Kind.DIRECT&&data.length()==6,"direct download");
            for(String path:new String[]{"live.m3u8","encrypted.m3u8","range.m3u8","separate.m3u8","missing.m3u8","truncated.mp4"}){
                boolean failed=false;
                try{OfflineTransfer.download(base+"/"+path,data,null,null);}catch(java.io.IOException expected){failed=true;}
                check(failed&&!data.exists(),"incomplete or unsupported download must not publish: "+path);
            }
            boolean cancelled=false;
            try{OfflineTransfer.download(base+"/file.mp4",data,null,()->true);}
            catch(java.io.IOException expected){cancelled=true;}
            check(cancelled&&!data.exists(),"cancelled download must not publish");
            System.out.println("OFFLINE_TRANSFER_PASS");
        }finally{server.stop(0);File[] files=folder.listFiles();if(files!=null)for(File f:files)f.delete();folder.delete();}
    }
}
