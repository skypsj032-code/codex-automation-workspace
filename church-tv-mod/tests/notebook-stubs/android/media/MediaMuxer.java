package android.media;
import java.nio.*;import java.io.*;import java.util.*;
public class MediaMuxer {
 public static class OutputFormat {public static final int MUXER_OUTPUT_MPEG_4=0;}
 public static List<MediaFormat> lastTracks;public static List<Long> lastTimes;private final String path;private final List<MediaFormat> tracks=new ArrayList<>();private final List<Long> times=new ArrayList<>();private final FileOutputStream file;
 public MediaMuxer(String p,int fmt)throws IOException{path=p;file=new FileOutputStream(p);}
 public int addTrack(MediaFormat f){tracks.add(f);return tracks.size()-1;}public void start(){}
 public void writeSampleData(int track,ByteBuffer data,MediaCodec.BufferInfo info){try{byte[] bytes=new byte[info.size];ByteBuffer copy=data.duplicate();copy.position(info.offset);copy.get(bytes);file.write(bytes);times.add(info.presentationTimeUs);}catch(IOException e){throw new RuntimeException(e);}}
 public void stop(){lastTracks=new ArrayList<>(tracks);lastTimes=new ArrayList<>(times);MediaExtractor.registry.put(path,new ArrayList<>(tracks));}
 public void release(){try{file.close();}catch(IOException ignored){}}
}
