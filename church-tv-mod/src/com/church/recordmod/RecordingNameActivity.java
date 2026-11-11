package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/** Name editor shown for every completed recording, including audio-only files. */
public final class RecordingNameActivity extends Activity {
    private static boolean launching;
    private AlertDialog dialog;

    static void maybeLaunch(Activity activity) {
        if(activity==null || activity instanceof RecordingNameActivity ||
           launching || activity.isFinishing())return;
        if(Build.VERSION.SDK_INT>=17 && activity.isDestroyed())return;
        if(Build.VERSION.SDK_INT>=26 && activity.isInPictureInPictureMode())return;
        if(!RecordingNames.hasPending(activity))return;
        launching=true;
        try {
            Intent i=new Intent(activity,RecordingNameActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(i);
        }catch(Exception ex){
            launching=false;
            android.util.Log.w("Logosbox","Could not open recording name dialog",ex);
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        AppSettings.base(this);
        AppleStyle.window(this);
        showNext(true);
    }
    private int dp(int n){return AppleStyle.dp(this,n);}
    private void showNext(boolean first) {
        JSONObject pending=RecordingNames.peek(this);
        if(pending==null){
            if(first){
                // The completion notification may be tapped again after naming.
                startActivity(new Intent(this,RecordingLibraryActivity.class));
            }
            finish();
            return;
        }
        final String uri=pending.optString("uri","");
        final String filename=pending.optString("name","녹화 파일.mp4");
        final String ext=RecordingNames.extension(filename);
        String base=filename.substring(0,Math.max(0,filename.length()-ext.length()));
        LinearLayout wrapper=new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(dp(22),dp(8),dp(22),dp(4));
        TextView info=AppleStyle.label(this,
            "녹화가 저장됐어요. 예배명이 자동 입력됐으니 원하는 파일명으로 바꿔 주세요.",
            14,AppleStyle.SECONDARY,false);
        wrapper.addView(info,new LinearLayout.LayoutParams(-1,-2));
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setText(base);
        input.setSelectAllOnFocus(false);
        input.setSelection(input.length());
        input.setHint("녹화 파일 이름");
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        LinearLayout.LayoutParams field=new LinearLayout.LayoutParams(-1,dp(55));
        field.topMargin=dp(14);
        wrapper.addView(input,field);
        TextView suffix=AppleStyle.label(this,"파일 형식 "+ext+" · 이름만 변경해요",
            12,AppleStyle.TERTIARY,false);
        suffix.setGravity(Gravity.END);
        wrapper.addView(suffix,new LinearLayout.LayoutParams(-1,-2));
        dialog=new AlertDialog.Builder(this)
            .setTitle("녹화 파일 이름 정하기")
            .setView(wrapper)
            .setCancelable(false)
            .setNegativeButton("기본 이름 사용",(d,which)->{
                RecordingNames.complete(this,uri);
                if(RecordingNames.hasPending(this))showNext(false);
                else finish();
            })
            .setPositiveButton("이름 저장",null)
            .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                String saved=RecordingNames.rename(this,pending,input.getText().toString());
                Toast.makeText(this,"파일명 저장: "+saved,Toast.LENGTH_LONG).show();
                dialog.dismiss();
                if(RecordingNames.hasPending(this))showNext(false);
                else finish();
            }catch(Exception ex){
                input.setError(ex.getMessage()==null?"파일명을 다시 확인해 주세요":ex.getMessage());
            }
        });
    }
    @Override public void onBackPressed(){
        Toast.makeText(this,"파일 이름을 저장하거나 기본 이름을 선택해 주세요",Toast.LENGTH_SHORT).show();
    }
    @Override protected void onDestroy(){
        if(dialog!=null){dialog.dismiss();dialog=null;}
        launching=false;
        super.onDestroy();
    }
}

/** Persist prompts across background, lock screen and scheduled recordings. */
final class RecordingNames {
    static final String ACTION_READY="com.church.recordmod.RECORDING_NAME_READY";
    private static final String PREFS="logosbox_recording_naming_v1";
    private static final String KEY="pending";
    private static final TimeZone SEOUL=TimeZone.getTimeZone("Asia/Seoul");
    private RecordingNames(){}

    static String generatedName(boolean audio,String extension,long recordedAt){
        Calendar c=Calendar.getInstance(SEOUL,Locale.KOREA);
        c.setTimeInMillis(recordedAt);
        int day=c.get(Calendar.DAY_OF_WEEK);
        int minute=c.get(Calendar.HOUR_OF_DAY)*60+c.get(Calendar.MINUTE);
        String prefix="";
        if(day==Calendar.SUNDAY)prefix="주일예배";
        else if(day==Calendar.WEDNESDAY && minute>=19*60)prefix="삼일예배";
        else if(day==Calendar.FRIDAY && minute>=20*60+30)prefix="금요철야예배";
        SimpleDateFormat fmt=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.KOREA);
        fmt.setTimeZone(SEOUL);
        String type=audio?"음성":"영상";
        return (prefix.isEmpty()?"연세중앙교회":prefix)+"_"+type+"_"+
            fmt.format(c.getTime())+extension;
    }
    static String extension(String filename){
        if(filename==null)return ".mp4";
        int i=filename.lastIndexOf('.');
        return i>=0?filename.substring(i):".mp4";
    }
    private static SharedPreferences pref(Context c){
        return c.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }
    private static JSONArray load(Context c){
        try{return new JSONArray(pref(c).getString(KEY,"[]"));}
        catch(Exception ignored){return new JSONArray();}
    }
    static synchronized boolean hasPending(Context c){return load(c).length()>0;}
    static synchronized JSONObject peek(Context c){
        JSONArray a=load(c);
        return a.length()==0?null:a.optJSONObject(0);
    }
    private static String actualName(Context c,Uri uri,String fallback){
        if(!"content".equals(uri.getScheme()))return fallback;
        try(Cursor q=c.getContentResolver().query(uri,
            new String[]{MediaStore.MediaColumns.DISPLAY_NAME},null,null,null)){
            if(q!=null&&q.moveToFirst()&&q.getString(0)!=null)return q.getString(0);
        }catch(Exception ignored){}
        return fallback;
    }
    static synchronized void enqueue(Context c,Uri uri,String name,String mime){
        if(uri==null||name==null)return;
        JSONArray a=load(c);
        String key=uri.toString();
        for(int i=0;i<a.length();i++){
            JSONObject old=a.optJSONObject(i);
            if(old!=null&&key.equals(old.optString("uri")))return;
        }
        try {
            JSONObject p=new JSONObject();
            p.put("uri",key);
            p.put("name",actualName(c,uri,name));
            p.put("mime",mime==null?"video/mp4":mime);
            p.put("at",System.currentTimeMillis());
            a.put(p);
            if(!pref(c).edit().putString(KEY,a.toString()).commit())
                android.util.Log.e("Logosbox","Pending filename prompt was not persisted");
        }catch(Exception e){android.util.Log.e("Logosbox","Cannot queue recording name",e);}
    }
    static synchronized void complete(Context c,String uri){
        JSONArray before=load(c),after=new JSONArray();
        for(int i=0;i<before.length();i++){
            JSONObject p=before.optJSONObject(i);
            if(p!=null&&!uri.equals(p.optString("uri")))after.put(p);
        }
        pref(c).edit().putString(KEY,after.toString()).commit();
    }
    private static String safeBase(String raw){
        if(raw==null)return "";
        StringBuilder out=new StringBuilder();
        for(int i=0;i<raw.length();i++){
            char ch=raw.charAt(i);
            if(ch=='/'||ch=='\\'||ch==':'||ch=='*'||ch=='?'||
               ch=='"'||ch=='<'||ch=='>'||ch=='|'||
               Character.isISOControl(ch))out.append(' ');
            else out.append(ch);
        }
        String val=out.toString().trim();
        while(val.endsWith("."))val=val.substring(0,val.length()-1).trim();
        return val.length()>110?val.substring(0,110).trim():val;
    }
    static synchronized String rename(Context c,JSONObject pending,String typed)throws IOException{
        String old=pending.optString("name","");
        String ext=extension(old);
        String base=typed==null?"":typed.trim();
        if(base.toLowerCase(Locale.ROOT).endsWith(ext.toLowerCase(Locale.ROOT)))
            base=base.substring(0,base.length()-ext.length());
        base=safeBase(base);
        if(base.length()==0)throw new IOException("이름을 입력해 주세요");
        String target=base+ext;
        String key=pending.optString("uri","");
        if(key.length()==0)throw new IOException("저장된 파일 주소가 없습니다");
        Uri uri=Uri.parse(key);
        if(!old.equals(target)){
            if("content".equals(uri.getScheme())){
                ContentValues change=new ContentValues();
                change.put(MediaStore.MediaColumns.DISPLAY_NAME,target);
                try {
                    if(c.getContentResolver().update(uri,change,null,null)<1)
                        throw new IOException("파일명 변경 권한을 확인해 주세요");
                }catch(SecurityException ex){throw new IOException("파일명 변경 권한이 없습니다",ex);}
            }else if("file".equals(uri.getScheme())){
                File previous=new File(uri.getPath());
                File destination=new File(previous.getParentFile(),target);
                if(!previous.exists()||destination.exists()||!previous.renameTo(destination))
                    throw new IOException("기존 파일을 찾거나 이름을 변경할 수 없어요");
            }else throw new IOException("지원하지 않는 저장 경로예요");
        }
        complete(c,key);
        return target;
    }
}
