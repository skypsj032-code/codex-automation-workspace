package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Library for media created by Logosbox; no external-media scraping. */
public final class RecordingLibraryActivity extends Activity {
    private static final int DELETE_REQUEST=781;
    private static final class Entry {
        final Uri uri;final String name,mime;final long bytes,date;
        Entry(Uri uri,String name,String mime,long bytes,long date){
            this.uri=uri;this.name=name;this.mime=mime;this.bytes=bytes;this.date=date;
        }
        boolean isAudio(){return mime.startsWith("audio/");}
    }
    private final List<Entry> files=new ArrayList<Entry>();
    private final SimpleDateFormat dates=new SimpleDateFormat("yyyy.MM.dd HH:mm",Locale.KOREA);
    private LinearLayout list;
    private String filter="all";
    private int dp(int n){return AppleStyle.dp(this,n);}
    private LinearLayout col(){
        LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;
    }
    private LinearLayout row(){
        LinearLayout x=new LinearLayout(this);
        x.setOrientation(LinearLayout.HORIZONTAL);
        x.setGravity(Gravity.CENTER_VERTICAL);
        return x;
    }
    private LinearLayout.LayoutParams block(int top,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);p.bottomMargin=dp(bottom);return p;
    }
    private String size(long n){
        if(n>=1073741824L)return String.format(Locale.US,"%.1fGB",n/1073741824d);
        if(n>=1048576L)return String.format(Locale.US,"%.1fMB",n/1048576d);
        return Math.max(0,n)/1024L+"KB";
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);show();}
    @Override public void onResume(){super.onResume();if(list!=null)show();}
    private void query(Uri table,String folder){
        if(Build.VERSION.SDK_INT<29)return;
        String[] columns={MediaStore.MediaColumns._ID,MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED};
        // Only our app's *finished* recordings in our exact folder.
        // Folder-only LIKE queries can accidentally include a file from
        // another app, and unfinished IS_PENDING entries are not playable.
        String base=table.equals(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)?
            android.os.Environment.DIRECTORY_MUSIC:android.os.Environment.DIRECTORY_MOVIES;
        String path=base+"/"+folder+"/";
        String where=MediaStore.MediaColumns.RELATIVE_PATH+" = ? AND "+
            MediaStore.MediaColumns.OWNER_PACKAGE_NAME+" = ? AND "+
            MediaStore.MediaColumns.IS_PENDING+" = 0";
        try(Cursor c=getContentResolver().query(table,columns,
                where,new String[]{path,getPackageName()},
                MediaStore.MediaColumns.DATE_ADDED+" DESC")){
            if(c==null)return;
            while(c.moveToNext()){
                String name=c.getString(1),mime=c.getString(2);
                // Some Android media providers classify MPEG-4 audio as
                // video/mp4. Audio entries queried from the audio collection
                // must still open in the recorded-audio player.
                boolean audioCollection=table.equals(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI);
                if(audioCollection&&(mime==null||!mime.startsWith("audio/")))
                    mime="audio/mp4";
                if(name==null||name.length()==0)continue;
                files.add(new Entry(ContentUris.withAppendedId(table,c.getLong(0)),name,
                    mime==null?"video/mp4":mime,Math.max(0,c.getLong(3)),c.getLong(4)*1000));
            }
        }catch(Exception ex){android.util.Log.w("Logosbox","Recordings query failed",ex);}
    }
    private void show(){
        AppleStyle.window(this);
        files.clear();
        query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"연세중앙교회 녹화");
        query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"연세중앙교회 녹음");
        Collections.sort(files,new Comparator<Entry>(){
            public int compare(Entry a,Entry b){return Long.compare(b.date,a.date);}
        });
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setBackgroundColor(AppleStyle.CANVAS);
        list=col();list.setPadding(dp(16),dp(16),dp(16),dp(28));
        scroll.addView(list);setContentView(scroll);
        LinearLayout header=row();
        Button back=AppleStyle.button(this,"‹ 홈",false);
        back.setOnClickListener(v->finish());
        header.addView(back,new LinearLayout.LayoutParams(dp(78),dp(44)));
        TextView title=AppleStyle.label(this,"녹화 보관함",22,AppleStyle.INK,true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(12),0,0,0);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(44),1));
        Button refresh=AppleStyle.button(this,"⟳",false);
        refresh.setContentDescription("목록 새로고침");
        refresh.setOnClickListener(v->show());
        header.addView(refresh,new LinearLayout.LayoutParams(dp(44),dp(44)));
        list.addView(header,block(0,12));
        long bytes=0;for(Entry e:files)bytes+=e.bytes;
        TextView summary=AppleStyle.label(this,
            "저장 파일 "+files.size()+"개 · "+size(bytes)+" 사용 중",
            13,AppleStyle.SECONDARY,false);
        list.addView(summary,block(0,16));

        LinearLayout filters=row();
        addFilter(filters,"전체","all");addFilter(filters,"영상","video");addFilter(filters,"음성","audio");
        list.addView(filters,block(0,15));
        int visible=0;
        for(Entry e:files){
            if(("audio".equals(filter)&&!e.isAudio())||
               ("video".equals(filter)&&e.isAudio()))continue;
            item(e);visible++;
        }
        if(visible==0){
            TextView empty=AppleStyle.label(this,
                Build.VERSION.SDK_INT<29?
                "이 보관함은 Android 10 이상에서 직접 저장한 파일을 표시해요.\\n"+
                "이전 기기의 녹화 파일은 내 파일에서 확인해 주세요.":
                "저장된 "+("audio".equals(filter)?"음성":"video".equals(filter)?"영상":"녹화 파일")+
                "이 없어요.\n녹화 완료 알림이 뜬 뒤 확인해 주세요.",
                14,AppleStyle.SECONDARY,false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(17),dp(35),dp(17),dp(35));
            empty.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,18));
            list.addView(empty,block(3,12));
        }
        list.addView(AppleStyle.label(this,
            "파일 삭제는 확인 후 실행되며, 원본 교회 앱이나 다른 앱의 파일에는 접근하지 않아요.",
            12,AppleStyle.TERTIARY,false),block(12,0));
    }
    private void addFilter(LinearLayout parent,String name,String id){
        Button b=AppleStyle.button(this,name,id.equals(filter));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(43),1);
        p.leftMargin=dp(3);p.rightMargin=dp(3);parent.addView(b,p);
        b.setOnClickListener(v->{filter=id;show();});
    }
    private void item(Entry e){
        LinearLayout card=col();
        card.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,17));
        card.setPadding(dp(13),dp(13),dp(13),dp(13));
        LinearLayout head=row();
        TextView symbol=AppleStyle.label(this,e.isAudio()?"♫":"▶",21,AppleStyle.ACCENT,true);
        symbol.setGravity(Gravity.CENTER);
        symbol.setBackground(AppleStyle.rounded(this,AppleStyle.SOFT_RED,12));
        head.addView(symbol,new LinearLayout.LayoutParams(dp(43),dp(43)));
        LinearLayout details=col();details.setPadding(dp(11),0,0,0);
        TextView name=AppleStyle.label(this,e.name,14,AppleStyle.INK,true);
        name.setMaxLines(2);details.addView(name);
        TextView meta=AppleStyle.label(this,dates.format(new Date(e.date))+" · "+size(e.bytes),
            12,AppleStyle.SECONDARY,false);
        meta.setPadding(0,dp(5),0,0);details.addView(meta);
        head.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        card.addView(head);
        LinearLayout actions=row();
        Button open=AppleStyle.button(this,"▶ 재생",true);
        open.setOnClickListener(v->open(e));
        actions.addView(open,new LinearLayout.LayoutParams(0,dp(44),1));
        Button share=AppleStyle.button(this,"공유",false);
        share.setOnClickListener(v->share(e));
        LinearLayout.LayoutParams shareP=new LinearLayout.LayoutParams(dp(74),dp(44));
        shareP.leftMargin=dp(7);actions.addView(share,shareP);
        Button delete=AppleStyle.button(this,"삭제",false);
        delete.setTextColor(AppleStyle.ACCENT);
        delete.setOnClickListener(v->delete(e));
        LinearLayout.LayoutParams deleteP=new LinearLayout.LayoutParams(dp(65),dp(44));
        deleteP.leftMargin=dp(5);actions.addView(delete,deleteP);
        card.addView(actions,block(12,0));
        if(e.isAudio()){
            Button notebook=AppleStyle.button(this,"⇧ NotebookLM으로 보내기",false);
            notebook.setOnClickListener(v->
                NotebookShare.shareAudio(this,e.uri,e.mime,e.name));
            card.addView(notebook,block(7,0));
            Button edit=AppleStyle.button(this,"✂ 파형 편집·정밀 자르기",false);
            edit.setOnClickListener(v->{
                Intent intent=new Intent(this,AudioEditorActivity.class);
                intent.putExtra(AudioEditorActivity.EXTRA_URI,e.uri.toString());
                intent.putExtra(AudioEditorActivity.EXTRA_NAME,e.name);
                intent.setClipData(ClipData.newUri(getContentResolver(),e.name,e.uri));
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(intent);
            });
            card.addView(edit,block(7,0));
        }
        list.addView(card,block(0,9));
    }
    private void open(Entry e){
        Intent i=new Intent(this,RecordedMediaActivity.class);
        i.putExtra(RecordedMediaActivity.EXTRA_MEDIA_URI,e.uri.toString());
        i.putExtra(RecordedMediaActivity.EXTRA_MIME,e.mime);
        i.putExtra(RecordedMediaActivity.EXTRA_FILENAME,e.name);
        i.setData(e.uri);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(i);
    }
    private void share(Entry e){
        Intent i=new Intent(Intent.ACTION_SEND);
        i.setType(e.mime);i.putExtra(Intent.EXTRA_STREAM,e.uri);
        i.setClipData(ClipData.newUri(getContentResolver(),e.name,e.uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivity(Intent.createChooser(i,"녹화 파일 공유"));}
        catch(Exception ex){Toast.makeText(this,"공유할 앱이 없어요",Toast.LENGTH_SHORT).show();}
    }
    private void delete(Entry e){
        new AlertDialog.Builder(this).setTitle("녹화 파일 삭제")
            .setMessage(e.name+"\n삭제한 파일은 복구할 수 없어요.")
            .setNegativeButton("취소",null)
            .setPositiveButton("삭제",(d,w)->{
                try{
                    if(Build.VERSION.SDK_INT>=30){
                        PendingIntent request=MediaStore.createDeleteRequest(
                            getContentResolver(),Collections.singletonList(e.uri));
                        startIntentSenderForResult(request.getIntentSender(),DELETE_REQUEST,
                            null,0,0,0);
                    }else{
                        if(getContentResolver().delete(e.uri,null,null)>0)show();
                        else Toast.makeText(this,"삭제되지 않았어요",Toast.LENGTH_SHORT).show();
                    }
                }catch(Exception ex){
                    Toast.makeText(this,"삭제 권한을 확인해 주세요",Toast.LENGTH_LONG).show();
                }
            }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==DELETE_REQUEST&&result==RESULT_OK)show();
    }
}
