package com.church.recordmod;

import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

public final class Mp3TagsTest {
    static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void main(String[] args)throws Exception{
        File source=File.createTempFile("mp3-in-",".bin"),out=File.createTempFile("mp3-out-",".mp3");
        byte[] audio={(byte)0xff,(byte)0xfb,(byte)0x90,0x64,1,2,3,4};
        Files.write(source.toPath(),audio);
        Mp3Tags tags=new Mp3Tags("은혜의 말씀","박세정","주일예배","2026","찬양","2",null);
        Mp3Tags.write(source,out,tags);
        byte[] bytes=Files.readAllBytes(out.toPath());
        check(bytes[0]=='I'&&bytes[1]=='D'&&bytes[2]=='3'&&bytes[3]==3,"ID3v2.3 header");
        int size=((bytes[6]&127)<<21)|((bytes[7]&127)<<14)|((bytes[8]&127)<<7)|(bytes[9]&127);
        check(bytes.length==10+size+audio.length,"tag size");
        for(int i=0;i<audio.length;i++)check(bytes[10+size+i]==audio[i],"audio bytes preserved");
        String raw=new String(bytes,StandardCharsets.ISO_8859_1);
        for(String id:new String[]{"TIT2","TPE1","TALB","TYER","TCON","TRCK"})
            check(raw.contains(id),"missing "+id);
        byte[] korean="은혜의 말씀".getBytes(StandardCharsets.UTF_16BE);
        boolean found=false;
        for(int i=0;i+korean.length<=bytes.length;i++){
            boolean match=true;for(int j=0;j<korean.length;j++)if(bytes[i+j]!=korean[j]){match=false;break;}
            if(match){found=true;break;}
        }
        check(found,"Korean title encoding");
        check(java.util.Arrays.equals(Files.readAllBytes(source.toPath()),audio),"source unchanged");
        if(args.length>=2){
            byte[] artwork=args.length>=3?Files.readAllBytes(new File(args[2]).toPath()):null;
            Mp3Tags withArt=new Mp3Tags(tags.title,tags.artist,tags.album,tags.year,tags.genre,tags.track,artwork);
            Mp3Tags.write(new File(args[0]),new File(args[1]),withArt);
        }
        source.delete();out.delete();
        System.out.println("MP3_TAG_WRITER_PASS");
    }
}
