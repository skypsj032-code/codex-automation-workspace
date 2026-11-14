package android.media; import java.util.*;
public class MediaFormat {
 public static final String KEY_MIME="mime",KEY_SAMPLE_RATE="sample-rate",KEY_FRAME_RATE="frame-rate",KEY_CHANNEL_COUNT="channels";
 private final Map<String,Object> values=new HashMap<>();
 public MediaFormat(String mime,int rate,int channels){values.put(KEY_MIME,mime);if(rate>0)values.put(KEY_SAMPLE_RATE,rate);if(channels>0)values.put(KEY_CHANNEL_COUNT,channels);}
 public String getString(String k){return (String)values.get(k);}public int getInteger(String k){return (Integer)values.get(k);}public boolean containsKey(String k){return values.containsKey(k);}
}
