package com.church.recordmod;
import java.io.*;import java.nio.file.*;import android.net.Uri;import android.media.*;
public class NotebookRemuxJvmTest {
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("notebook-remux").toFile();File out=new File(root,"sermon.m4a");String input="content://media/video/42";
  MediaFormat video=new MediaFormat("video/avc",0,0),audio=new MediaFormat("audio/mp4a-latm",48000,2);
  MediaExtractor.register(input,video,audio);
  StreamFinalizer.remux(new android.content.Context(),Uri.parse(input),out,true);
  check(out.isFile()&&out.length()==3072,"audio file produced");
  check(MediaMuxer.lastTracks.size()==1&&"audio/mp4a-latm".equals(MediaMuxer.lastTracks.get(0).getString(MediaFormat.KEY_MIME)),"video track is not included");
  check(MediaMuxer.lastTimes.equals(java.util.Arrays.asList(0L,21333L,42666L)),"positive input timestamps are normalized without losing samples");
  MediaExtractor.register("content://media/negative",video,audio);
  File primed=new File(root,"primed.m4a");StreamFinalizer.remux(new android.content.Context(),Uri.parse("content://media/negative"),primed,true);
  check(primed.length()==3072,"negative first audio timestamp must not be treated as EOF");
  check(MediaMuxer.lastTimes.equals(java.util.Arrays.asList(0L,21333L,42666L)),"negative encoder priming must not compress the first audio interval");
  File legacyInput=new File(root,"legacy.ts"),legacyOutput=new File(root,"legacy.mp4");
  Files.write(legacyInput.toPath(),new byte[]{1,2,3,4});
  MediaExtractor.register(legacyInput.getAbsolutePath(),video,audio);
  StreamFinalizer.remux(legacyInput,legacyOutput,false);
  check(MediaMuxer.lastTracks.size()==2&&Files.readAllBytes(legacyInput.toPath()).length==4,
      "file-based video finalization still keeps both tracks and leaves its source untouched");
  File limited=new File(root,"widget-timed.m4a");
  StreamFinalizer.remux(legacyInput,limited,true,60000L);
  check(MediaMuxer.lastTimes.equals(java.util.Arrays.asList(0L,21333L)),
      "a timed widget recording writes only complete frames within the selected duration");
  check(Files.readAllBytes(legacyInput.toPath()).length==4,"timed export must leave the capture intact");
  MediaExtractor.register("content://media/silent",video);
  boolean failed=false;try{StreamFinalizer.remux(new android.content.Context(),Uri.parse("content://media/silent"),new File(root,"silent.m4a"),true);}catch(IOException expected){failed=true;}
  check(failed,"a video without audio fails");
  System.out.println("NOTEBOOK_URI_REMUX_SIMULATION_PASS");
 }
}
