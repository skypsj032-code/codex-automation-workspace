package android.media;
import android.content.Context;import android.net.Uri;import java.io.*;import java.nio.*;import java.util.*;
public class MediaExtractor {
 public static final int SEEK_TO_CLOSEST_SYNC=0;
 static final Map<String,List<MediaFormat>> registry=new HashMap<>();
 public static void register(String uri,MediaFormat... formats){registry.put(uri,Arrays.asList(formats));}
 private List<MediaFormat> tracks;private boolean[] selected;private int pos;private long first=4000000L;
 private void open(String key)throws IOException{first=key.contains("negative")?-21000L:4000000L;tracks=registry.get(key);if(tracks==null)throw new IOException("missing fake source");selected=new boolean[tracks.size()];pos=0;}
 public void setDataSource(String key)throws IOException{open(key);}
 public void setDataSource(Context c,Uri uri,Map<String,String> headers)throws IOException{open(uri.toString());}
 public int getTrackCount(){return tracks.size();}public MediaFormat getTrackFormat(int i){return tracks.get(i);}
 public void selectTrack(int i){selected[i]=true;pos=0;}public void unselectTrack(int i){selected[i]=false;pos=0;}
 public int getSampleTrackIndex(){if(pos>=3)return -1;for(int i=0;i<selected.length;i++)if(selected[i])return i;return -1;}
 public int readSampleData(ByteBuffer b,int offset){if(getSampleTrackIndex()<0)return -1;for(int i=0;i<1024;i++)b.put(offset+i,(byte)0x11);return 1024;}
 public long getSampleTime(){return getSampleTrackIndex()<0?-1:first+pos*21333L;}
 public int getSampleFlags(){return 0;}public boolean advance(){return ++pos<3;}
 public void seekTo(long time,int mode){pos=0;}public void release(){}
}
