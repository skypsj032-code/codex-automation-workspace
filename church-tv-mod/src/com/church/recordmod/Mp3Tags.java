package com.church.recordmod;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** ID3v2.3 Unicode tags, applied to a new MP3 without re-encoding audio. */
final class Mp3Tags {
    final String title,artist,album,year,genre,track;
    final byte[] artwork;
    Mp3Tags(String title,String artist,String album,String year,String genre,String track,byte[] artwork){
        this.title=clean(title);this.artist=clean(artist);this.album=clean(album);
        this.year=clean(year);this.genre=clean(genre);this.track=clean(track);
        this.artwork=artwork;
    }
    private static String clean(String value){
        if(value==null)return "";
        String v=value.replace('\u0000',' ').trim();
        if(v.length()>2048)throw new IllegalArgumentException("태그가 너무 깁니다");
        return v;
    }
    private static void int32(ByteArrayOutputStream out,int value){
        out.write((value>>>24)&255);out.write((value>>>16)&255);
        out.write((value>>>8)&255);out.write(value&255);
    }
    private static void frame(ByteArrayOutputStream all,String id,byte[] body)throws IOException{
        all.write(id.getBytes(StandardCharsets.ISO_8859_1));int32(all,body.length);
        all.write(0);all.write(0);all.write(body);
    }
    private static void text(ByteArrayOutputStream all,String id,String value)throws IOException{
        if(value.isEmpty())return;
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        body.write(1); // ID3v2.3 UTF-16 with BOM
        body.write(value.getBytes(StandardCharsets.UTF_16));
        frame(all,id,body.toByteArray());
    }
    static void write(File audio,File target,Mp3Tags tags)throws IOException{
        if(audio.equals(target))throw new IOException("원본 MP3를 덮어쓸 수 없습니다");
        ByteArrayOutputStream frames=new ByteArrayOutputStream();
        text(frames,"TIT2",tags.title);text(frames,"TPE1",tags.artist);
        text(frames,"TALB",tags.album);text(frames,"TYER",tags.year);
        text(frames,"TCON",tags.genre);text(frames,"TRCK",tags.track);
        if(tags.artwork!=null&&tags.artwork.length>0){
            if(tags.artwork.length>10*1024*1024)throw new IOException("앨범 이미지가 너무 큽니다");
            boolean png=tags.artwork.length>=8&&(tags.artwork[0]&255)==0x89&&tags.artwork[1]=='P';
            boolean jpg=tags.artwork.length>=3&&(tags.artwork[0]&255)==0xff&&(tags.artwork[1]&255)==0xd8;
            if(png||jpg){
                ByteArrayOutputStream picture=new ByteArrayOutputStream();
                picture.write(0);picture.write((png?"image/png":"image/jpeg").getBytes(StandardCharsets.ISO_8859_1));
                picture.write(0);picture.write(3);picture.write(0);picture.write(tags.artwork);
                frame(frames,"APIC",picture.toByteArray());
            }
        }
        byte[] body=frames.toByteArray();int size=body.length;
        if(size>=0x10000000)throw new IOException("태그가 너무 큽니다");
        try(FileOutputStream output=new FileOutputStream(target);FileInputStream input=new FileInputStream(audio)){
            output.write(new byte[]{'I','D','3',3,0,0,(byte)((size>>>21)&127),
                (byte)((size>>>14)&127),(byte)((size>>>7)&127),(byte)(size&127)});
            output.write(body);byte[] buf=new byte[65536];int n;
            while((n=input.read(buf))!=-1){
                if(Thread.currentThread().isInterrupted())throw new IOException("MP3 저장이 중단되었습니다");
                output.write(buf,0,n);
            }
        }catch(IOException error){target.delete();throw error;}
    }
}
