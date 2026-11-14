package com.church.recordmod;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.net.InetSocketAddress;
import java.nio.file.Files;

/** Downloads two real local media fixtures, then stops their HTTP server. */
public final class OfflineTransferSmoke {
    public static void main(String[] args)throws Exception{
        File root=new File(args[0]);
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",exchange->{
            File file=new File(root,exchange.getRequestURI().getPath().substring(1));
            if(!file.isFile()){exchange.sendResponseHeaders(404,-1);return;}
            byte[] data=Files.readAllBytes(file.toPath());
            exchange.sendResponseHeaders(200,data.length);
            try(java.io.OutputStream out=exchange.getResponseBody()){out.write(data);}
        });
        server.start();
        try{
            String base="http://127.0.0.1:"+server.getAddress().getPort();
            for(String type:new String[]{"test","test-fmp4"}){
                File out=new File(root,type.equals("test")?"offline.ts":"offline.mp4");
                OfflineTransfer.Result result=OfflineTransfer.download(base+"/"+type+".m3u8",out,null,null);
                if(result.segments!=3||result.durationMs<5900||result.durationMs>6100)
                    throw new AssertionError("Missing segments or wrong duration");
                System.out.println(result.kind+" download: "+result.segments+" segments");
            }
        }finally{server.stop(0);}
    }
}
