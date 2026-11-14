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
import android.widget.Button;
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

/** File naming is a dedicated user-requested step, not a global blocking dialog. */
public final class RecordingNameActivity extends Activity {
    private boolean renderedDark;
    public static final String EXTRA_DIRECT_URI="rename_uri";
    public static final String EXTRA_DIRECT_NAME="rename_name";
    public static final String EXTRA_DIRECT_MIME="rename_mime";
    private JSONObject item;
    private boolean fromQueue;
    private EditText input;
    private String mime;
    static void maybeLaunch(Activity activity){
        // Historical entry point: only explicit user actions open the editor.
        // Playback and background recording must never be interrupted.
    }
    @Override public void onBackPressed(){
        LogosNavigation.backOrHome(this);
    }
    @Override public void onCreate(Bundle state){
        renderedDark=AppleStyle.prepare(this);
        super.onCreate(state);
        AppSettings.base(this);
        AppleStyle.window(this);
        String uri=getIntent().getStringExtra(EXTRA_DIRECT_URI);
        if(uri!=null&&!uri.isEmpty()){
            try{
                item=new JSONObject();
                item.put("uri",uri);
                item.put("name",getIntent().getStringExtra(EXTRA_DIRECT_NAME));
                mime=getIntent().getStringExtra(EXTRA_DIRECT_MIME);
            }catch(Exception ex){finish();return;}
            fromQueue=false;
        }else{
            item=RecordingNames.peek(this);
            fromQueue=true;
            mime=item==null?"video/mp4":item.optString("mime","video/mp4");
        }
        if(item==null){LogosNavigation.go(this,"library");finish();return;}
        draw();
        if(state!=null&&state.containsKey("theme_name_input")){
            input.setText(state.getString("theme_name_input",""));
            input.setSelection(input.length());
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(input!=null)out.putString("theme_name_input",input.getText().toString());
        super.onSaveInstanceState(out);
    }
    private int dp(int n){return AppleStyle.dp(this,n);}
    private void draw(){
        final String uri=item.optString("uri","");
        final String filename=item.optString("name","녹화 파일.mp4");
        final String extension=RecordingNames.extension(filename);
        final String base=filename.substring(0,Math.max(0,filename.length()-extension.length()));

        android.widget.ScrollView scrolling=new android.widget.ScrollView(this);
        scrolling.setFillViewport(true);
        scrolling.setBackgroundColor(AppleStyle.CANVAS);
        LinearLayout screen=new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(AppleStyle.CANVAS);
        screen.setPadding(dp(19),dp(19),dp(19),dp(27));
        scrolling.addView(screen,new android.widget.ScrollView.LayoutParams(-1,-2));
        setContentView(scrolling);
        LinearLayout toolbar=new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        Button back=AppleStyle.button(this,"‹ 뒤로",false);
        back.setOnClickListener(v->LogosNavigation.backOrHome(this));
        toolbar.addView(back,new LinearLayout.LayoutParams(dp(82),dp(44)));
        screen.addView(toolbar);
        TextView title=AppleStyle.label(this,
            fromQueue?"파일 저장 완료":"파일 이름 변경",24,AppleStyle.INK,true);
        LinearLayout.LayoutParams titleP=new LinearLayout.LayoutParams(-1,-2);
        titleP.topMargin=dp(21);
        screen.addView(title,titleP);
        TextView help=AppleStyle.label(this,
            fromQueue?"파일이 저장됐어요. 이름을 변경하거나 그대로 재생할 수 있습니다.":
                "파일 형식과 원본 내용은 바뀌지 않고 이름만 변경됩니다.",
            14,AppleStyle.SECONDARY,false);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
        hp.topMargin=dp(8);hp.bottomMargin=dp(24);
        screen.addView(help,hp);

        TextView label=AppleStyle.label(this,"파일 이름",14,AppleStyle.INK,true);
        screen.addView(label);
        input=new EditText(this);
        input.setSingleLine(true);
        input.setText(base);
        input.setSelection(input.length());
        input.setHint("파일 이름 입력");
        input.setTextSize(16);
        input.setTextColor(AppleStyle.INK);
        input.setPadding(dp(14),0,dp(14),0);
        input.setBackground(AppleStyle.bordered(this,AppleStyle.SURFACE,12));
        LinearLayout.LayoutParams field=new LinearLayout.LayoutParams(-1,dp(55));
        field.topMargin=dp(9);
        screen.addView(input,field);
        TextView suffix=AppleStyle.label(this,
            "파일 형식 "+extension+"  ·  이름을 바꿔도 형식은 그대로 유지돼요",12,AppleStyle.SECONDARY,false);
        LinearLayout.LayoutParams ext=new LinearLayout.LayoutParams(-1,-2);
        ext.topMargin=dp(9);ext.bottomMargin=dp(25);
        screen.addView(suffix,ext);

        Button save=AppleStyle.button(this,"이름 저장",true);
        save.setOnClickListener(v->{
            try{
                String renamed=RecordingNames.rename(this,item,input.getText().toString());
                Toast.makeText(this,"이름 변경 완료",Toast.LENGTH_SHORT).show();
                showResult(renamed,uri);
            }catch(Exception error){
                input.setError(error.getMessage()==null?
                    "이름을 확인해 주세요":error.getMessage());
            }
        });
        screen.addView(save,new LinearLayout.LayoutParams(-1,dp(49)));
        Button play=AppleStyle.button(this,fromQueue?"이름 그대로 사용하고 재생":"▶ 파일 재생",false);
        LinearLayout.LayoutParams playP=new LinearLayout.LayoutParams(-1,dp(48));
        playP.topMargin=dp(10);
        screen.addView(play,playP);
        play.setOnClickListener(v->{
            if(fromQueue)RecordingNames.complete(this,uri);
            play(uri,filename);
        });
        Button library=AppleStyle.button(this,"보관함으로",false);
        LinearLayout.LayoutParams libP=new LinearLayout.LayoutParams(-1,dp(46));
        libP.topMargin=dp(11);
        screen.addView(library,libP);
        library.setOnClickListener(v->{
            LogosNavigation.go(this,"library");
            finish();
        });
        TextView note=AppleStyle.label(this,
            "녹화파일 이름을 나중에 변경하려면 보관함의 ⋮ 메뉴를 이용하세요.",
            12,AppleStyle.TERTIARY,false);
        LinearLayout.LayoutParams n=new LinearLayout.LayoutParams(-1,-2);
        n.topMargin=dp(17);
        screen.addView(note,n);
    }
    private void showResult(String name,String uri){
        new AlertDialog.Builder(this)
            .setTitle("파일 이름 저장 완료")
            .setMessage(name)
            .setPositiveButton("▶ 재생",(d,w)->play(uri,name))
            .setNegativeButton("보관함",(d,w)->{
                LogosNavigation.go(this,"library");
                finish();
            }).show();
    }
    private void play(String uri,String name){
        Intent i=new Intent(this,RecordedMediaActivity.class);
        i.putExtra(RecordedMediaActivity.EXTRA_MEDIA_URI,uri);
        i.putExtra(RecordedMediaActivity.EXTRA_MIME,mime);
        i.putExtra(RecordedMediaActivity.EXTRA_FILENAME,name);
        i.setData(Uri.parse(uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        LogosMotion.start(this,i);
        finish();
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
        return generatedName(audio,extension,recordedAt,recordedAt);
    }
    static String generatedName(boolean audio,String extension,long startedAt,long endedAt){
        return RecordingNamePolicy.generate(audio,extension,startedAt,endedAt);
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
