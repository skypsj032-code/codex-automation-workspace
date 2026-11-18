package android.content;
import android.net.Uri;import java.util.*;
public class Intent {
 public static final String ACTION_SEND="android.intent.action.SEND",EXTRA_STREAM="android.intent.extra.STREAM";
 public static final int FLAG_GRANT_READ_URI_PERMISSION=1;
 public String action,packageName,mime;public Class<?> target;public Uri data;public ClipData clip;public int flags;public Map<String,Object> extras=new HashMap<>();
 public Intent(){}public Intent(String action){this.action=action;}public Intent(Context c,Class<?> target){this.target=target;}
 public Intent setClass(Context c,Class<?> target){this.target=target;return this;}
 public Intent setPackage(String s){packageName=s;return this;}public Intent setType(String s){mime=s;return this;}
 public Intent setData(Uri u){data=u;return this;}public Intent setClipData(ClipData c){clip=c;return this;}
 public Intent putExtra(String k,Uri v){extras.put(k,v);return this;}public Intent putExtra(String k,String v){extras.put(k,v);return this;}
 public Intent addFlags(int f){flags|=f;return this;}
}
