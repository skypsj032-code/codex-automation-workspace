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
import android.widget.ImageView;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Library for media created by Logosbox; no external-media scraping. */
public final class RecordingLibraryActivity extends Activity {
    private boolean renderedDark;
    private boolean notebookSelection;
    private static final int DELETE_REQUEST=781;
    private static final class Entry {
        final Uri uri;final String name,mime,sourceDate,thumbnailPath;final long bytes,date,durationMs;final boolean offline;
        Entry(Uri uri,String name,String mime,long bytes,long date,long durationMs){
            this(uri,name,mime,bytes,date,durationMs,false,"");
        }
        Entry(Uri uri,String name,String mime,long bytes,long date,long durationMs,boolean offline,String sourceDate){
            this(uri,name,mime,bytes,date,durationMs,offline,sourceDate,"");
        }
        Entry(Uri uri,String name,String mime,long bytes,long date,long durationMs,boolean offline,String sourceDate,String thumbnailPath){
            this.uri=uri;this.name=name;this.mime=mime;
            this.bytes=bytes;this.date=date;this.durationMs=durationMs;this.offline=offline;
            this.sourceDate=sourceDate==null?"":sourceDate;
            this.thumbnailPath=thumbnailPath==null?"":thumbnailPath;
        }
        boolean isAudio(){return mime.startsWith("audio/");}
    }
    private final List<Entry> files=new ArrayList<Entry>();
    private final SimpleDateFormat dates=new SimpleDateFormat("yyyy.MM.dd HH:mm",Locale.KOREA);
    private LinearLayout list;
    private ScrollView listScroll;
    private String filter="all";
    private int resumeCount=0;
    private String lastFingerprint="";
    private boolean lastPendingNaming=false;
    private String lastRecoveryFingerprint="";
    private String lastQueueFingerprint="";
    private final android.os.Handler offlineUi=new android.os.Handler(android.os.Looper.getMainLooper());
    private TextView offlineProgress;
    private boolean wasDownloading;
    private final Runnable offlinePoll=new Runnable(){
        @Override public void run(){
            boolean active=OfflineDownloadService.isActive();
            if(active&&offlineProgress!=null)offlineProgress.setText("↓ "+OfflineDownloadService.status());
            boolean finished=wasDownloading&&!active;
            if(finished||!queueFingerprint().equals(lastQueueFingerprint)){
                String status=OfflineDownloadService.status();
                show();
                if(finished&&status!=null&&!status.isEmpty())Toast.makeText(RecordingLibraryActivity.this,status,Toast.LENGTH_LONG).show();
            }
            wasDownloading=active;
            offlineUi.postDelayed(this,1500);
        }
    };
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
    @Override public void onCreate(Bundle b){
        renderedDark=AppleStyle.prepare(this);super.onCreate(b);
        notebookSelection=getIntent()!=null&&getIntent().getBooleanExtra("notebook_select",false);show();
    }
    @Override public void onBackPressed(){
        // Normal tab navigation reveals the already-running Home.
        // Avoid CLEAR_TOP/new launcher stack and unwanted splash replay.
        LogosNavigation.backOrHome(this);
    }
    /** Do not rebuild the entire file list every time a saved player returns.
     * Keep the scroll position and the same button elements unless the file
     * collection or pending naming state actually changed.
     */
    @Override public void onResume(){
        super.onResume();
        if(AppleStyle.refreshIfChanged(this,renderedDark))return;
        offlineUi.removeCallbacks(offlinePoll);offlineUi.post(offlinePoll);
        if(++resumeCount<=1||list==null)return;
        files.clear();
        query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"연세중앙교회 녹화");
        query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"연세중앙교회 녹음");
        query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"로고스박스 편집");
        queryOffline();
        String signature=fingerprint();
        boolean pending=RecordingNames.hasPending(this);
        String recovery=recoveryFingerprint();
        if(!signature.equals(lastFingerprint)||pending!=lastPendingNaming||
           !recovery.equals(lastRecoveryFingerprint))show();
    }
    @Override protected void onPause(){
        offlineUi.removeCallbacks(offlinePoll);
        super.onPause();
    }
    private String recoveryFingerprint(){
        StringBuilder result=new StringBuilder();
        for(File f:RecordingRecovery.pending(this))
            result.append(f.getName()).append(':').append(f.length()).append(';');
        return result.toString();
    }
    private String queueFingerprint(){
        StringBuilder result=new StringBuilder();
        for(OfflineQueue.Job j:OfflineJobs.list(this))
            result.append(j.id).append(':').append(j.state).append(':').append(j.message).append(';');
        return result.toString();
    }
    private String fingerprint(){
        java.util.ArrayList<String> items=new java.util.ArrayList<String>();
        for(Entry e:files){
            items.add(e.uri.toString()+"|"+e.name+"|"+e.date+"|"+
                e.bytes+"|"+e.durationMs+"|"+e.mime);
        }
        java.util.Collections.sort(items);
        return items.toString();
    }
    private void query(Uri table,String folder){
        if(Build.VERSION.SDK_INT<29)return;
        String[] columns={MediaStore.MediaColumns._ID,MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,MediaStore.MediaColumns.DURATION};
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
                    mime==null?"video/mp4":mime,Math.max(0,c.getLong(3)),
                    c.getLong(4)*1000,Math.max(0,c.getLong(5))));
            }
        }catch(Exception ex){android.util.Log.w("Logosbox","Recordings query failed",ex);}
    }
    private void show(){
        int previousScroll=listScroll==null?0:listScroll.getScrollY();
        AppleStyle.window(this);
        files.clear();
        query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"연세중앙교회 녹화");
        query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"연세중앙교회 녹음");
        query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,"로고스박스 편집");
        queryOffline();
        Collections.sort(files,new Comparator<Entry>(){
            public int compare(Entry a,Entry b){return Long.compare(b.date,a.date);}
        });
        lastFingerprint=fingerprint();
        lastPendingNaming=RecordingNames.hasPending(this);
        lastRecoveryFingerprint=recoveryFingerprint();
        lastQueueFingerprint=queueFingerprint();
        LinearLayout whole=col();
        whole.setBackgroundColor(AppleStyle.CANVAS);
        setContentView(whole);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        listScroll=scroll;
        scroll.setVerticalScrollBarEnabled(false);
        list=col();list.setPadding(dp(16),dp(19),dp(16),dp(27));
        scroll.addView(list,new ScrollView.LayoutParams(-1,-2));
        if(previousScroll>0)scroll.post(()->scroll.scrollTo(0,previousScroll));
        whole.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout header=row();
        TextView title=AppleStyle.label(this,notebookSelection?"보낼 파일 선택":"내 보관함",24,AppleStyle.INK,true);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(46),1));
        Button refresh=AppleStyle.button(this,"새로고침",false);
        refresh.setTextSize(13);
        refresh.setContentDescription("보관함 새로고침");
        refresh.setOnClickListener(v->show());
        header.addView(refresh,new LinearLayout.LayoutParams(dp(91),dp(43)));
        list.addView(header,block(0,2));
        long bytes=0;for(Entry e:files)bytes+=e.bytes;
        TextView summary=AppleStyle.label(this,
            (notebookSelection?"파일을 누르면 NotebookLM으로 보낼 준비를 해요.\n":"")+
            "저장한 영상·음성 "+files.size()+"개  ·  "+size(bytes),
            13,AppleStyle.SECONDARY,false);
        list.addView(summary,block(0,14));
        wasDownloading=OfflineDownloadService.isActive();
        offlineProgress=null;
        if(wasDownloading){
            offlineProgress=AppleStyle.label(this,"↓ "+OfflineDownloadService.status(),13,AppleStyle.ACCENT,true);
            offlineProgress.setPadding(dp(12),dp(10),dp(12),dp(10));
            offlineProgress.setBackground(AppleStyle.rounded(this,AppleStyle.SOFT_RED,12));
            list.addView(offlineProgress,block(0,10));
        }
        for(OfflineQueue.Job job:OfflineJobs.list(this))addDownloadJob(job);

        final List<File> recoverable=RecordingRecovery.pending(this);
        if(!recoverable.isEmpty()){
            Button recover=AppleStyle.button(this,
                "저장되지 않은 녹화 원본 "+recoverable.size()+"개 · 복구하기  ›",true);
            recover.setOnClickListener(v->showRecoveryList());
            list.addView(recover,block(0,13));
        }
        if(RecordingNames.hasPending(this)){
            Button rename=AppleStyle.button(this,"새 녹화 파일 이름 정하기  ›",false);
            rename.setTextColor(AppleStyle.ACCENT);
            rename.setOnClickListener(v->
                startActivity(new Intent(this,RecordingNameActivity.class)));
            list.addView(rename,block(0,13));
        }
        LinearLayout filters=row();
        addFilter(filters,"전체","all");
        addFilter(filters,"다운로드","offline");
        addFilter(filters,"녹화","video");
        addFilter(filters,"녹음","audio");
        list.addView(filters,block(0,12));
        int visible=0;
        for(Entry e:files){
            if(("audio".equals(filter)&&(!e.isAudio()||e.offline))||
               ("video".equals(filter)&&(e.isAudio()||e.offline))||
               ("offline".equals(filter)&&!e.offline))continue;
            item(e);visible++;
        }
        if(visible==0){
            TextView empty=AppleStyle.label(this,
                Build.VERSION.SDK_INT<29&&!"offline".equals(filter)?
                "이전 안드로이드의 녹화 파일은 내 파일에서 확인해 주세요.\n"+
                "다운로드한 영상은 보관함에서 볼 수 있어요.":
                "저장한 "+("audio".equals(filter)?"음성 파일":"video".equals(filter)?"영상":"파일")+
                "이 없어요.\n녹화하거나 다운로드하면 이곳에서 바로 재생할 수 있어요.",
                14,AppleStyle.SECONDARY,false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(18),dp(36),dp(18),dp(36));
            empty.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,15));
            list.addView(empty,block(6,12));
        }
        TextView note=AppleStyle.label(this,
            "파일을 누르면 재생합니다. 편집·이름 변경·공유·삭제는 ⋮ 메뉴에서 사용할 수 있어요.\n다운로드 영상은 앱을 삭제하면 함께 삭제됩니다.",
            12,AppleStyle.TERTIARY,false);
        list.addView(note,block(12,0));

        whole.addView(LogosNavigation.create(this,"library"),
            new LinearLayout.LayoutParams(-1,dp(61)));
        if(resumeCount>1)LogosMotion.reveal(list);
    }
    private void queryOffline(){
        for(OfflineStore.Item item:OfflineStore.list(this)){
            String thumbnail="";try{thumbnail=OfflineStore.thumbnail(this,item).getAbsolutePath();}catch(Exception ignored){}
            files.add(new Entry(item.uri(),item.title,item.mime,item.bytes,item.created,item.durationMs,true,item.date,thumbnail));
        }
    }
    private void addDownloadJob(OfflineQueue.Job job){
        LinearLayout box=col();box.setPadding(dp(12),dp(10),dp(12),dp(10));
        box.setBackground(AppleStyle.bordered(this,AppleStyle.SURFACE,14));
        TextView name=AppleStyle.label(this,job.title,14,AppleStyle.INK,true);
        name.setMaxLines(2);box.addView(name);
        String status="failed".equals(job.state)?job.message:
            "downloading".equals(job.state)?"다운로드 중":"다운로드 대기 중";
        TextView detail=AppleStyle.label(this,status,12,AppleStyle.SECONDARY,false);
        detail.setPadding(0,dp(5),0,dp(6));box.addView(detail);
        LinearLayout actions=row();
        if("failed".equals(job.state)||("waiting".equals(job.state)&&!OfflineDownloadService.isActive())){
            Button retry=AppleStyle.button(this,"failed".equals(job.state)?"다시 시도":"다운로드 시작",true);
            retry.setOnClickListener(v->{
                String message="failed".equals(job.state)?OfflineDownloadService.retry(this,job.id):OfflineDownloadService.resume(this);
                Toast.makeText(this,message,Toast.LENGTH_LONG).show();show();
            });
            actions.addView(retry,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        Button cancel=AppleStyle.button(this,"failed".equals(job.state)?"목록에서 삭제":"취소",false);
        cancel.setOnClickListener(v->{OfflineDownloadService.cancel(this,job.id);show();});
        LinearLayout.LayoutParams cancelSize=new LinearLayout.LayoutParams(0,dp(48),1);
        cancelSize.leftMargin=dp(6);actions.addView(cancel,cancelSize);
        box.addView(actions);list.addView(box,block(0,9));
    }
    private void showRecoveryList(){
        final List<File> files=RecordingRecovery.pending(this);
        if(files.isEmpty()){show();return;}
        String[] labels=new String[files.size()];
        for(int i=0;i<files.size();i++){
            File file=files.get(i);
            labels[i]=(file.getName().startsWith("capture_audio_")?"음성 녹음":"영상 녹화")+
                " · "+dates.format(new Date(file.lastModified()))+" · "+size(file.length());
        }
        new AlertDialog.Builder(this).setTitle("저장되지 않은 녹화 원본")
            .setItems(labels,(dialog,index)->showRecoveryOptions(files.get(index),labels[index]))
            .setNegativeButton("닫기",null).show();
    }
    private void showRecoveryOptions(File file,String label){
        new AlertDialog.Builder(this).setTitle("녹화 원본 복구")
            .setMessage(label+"\n\n다시 저장을 시도합니다. 저장에 실패하면 원본은 그대로 보관됩니다.")
            .setNegativeButton("취소",null)
            .setNeutralButton("원본 삭제",(d,w)->new AlertDialog.Builder(this)
                .setTitle("녹화 원본을 삭제할까요?")
                .setMessage("삭제한 원본은 복구할 수 없어요.")
                .setNegativeButton("취소",null)
                .setPositiveButton("삭제",(confirm,which)->{
                    try{
                        if(!RecordingRecovery.discard(this,file))throw new java.io.IOException("삭제하지 못했습니다");
                        show();
                    }catch(Exception error){Toast.makeText(this,error.getMessage(),Toast.LENGTH_LONG).show();}
                }).show())
            .setPositiveButton("다시 저장",(d,w)->restoreCapture(file)).show();
    }
    private void restoreCapture(File file){
        final AlertDialog waiting=new AlertDialog.Builder(this)
            .setTitle("녹화 원본 저장 중")
            .setMessage("파일을 확인하고 있습니다. 잠시만 기다려 주세요.")
            .setCancelable(false).show();
        final android.content.Context app=getApplicationContext();
        new Thread(()->{
            RecordingRecovery.Result value=null;String failure=null;
            try{value=RecordingRecovery.restore(app,file);}
            catch(Exception error){failure=error.getMessage();}
            final RecordingRecovery.Result saved=value;final String why=failure;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                if(waiting.isShowing())waiting.dismiss();
                show();
                if(saved==null){
                    new AlertDialog.Builder(this).setTitle("다시 저장하지 못했어요")
                        .setMessage((why==null?"저장 상태를 확인해 주세요":why)+
                            "\n\n원본은 복구 보관함에 남아 있습니다.")
                        .setPositiveButton("확인",null).show();
                }else{
                    new AlertDialog.Builder(this).setTitle("녹화 원본을 저장했어요")
                        .setMessage(saved.name+(saved.rawFallback?
                            "\n원본 형식으로 저장했어요. 재생 여부를 확인해 주세요.":""))
                        .setPositiveButton("확인",null).show();
                }
            });
        },"LogosboxRecoverySave").start();
    }
    private void addFilter(LinearLayout parent,String name,String id){
        Button button=AppleStyle.button(this,name,id.equals(filter));
        button.setTextSize(13);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);
        p.leftMargin=dp(3);p.rightMargin=dp(3);parent.addView(button,p);
        button.setOnClickListener(v->{filter=id;show();});
    }
    private String duration(long ms){
        if(ms<=0)return "";
        long t=ms/1000;
        return String.format(Locale.US,"%d:%02d",t/60,t%60);
    }
    private void item(Entry entry){
        LinearLayout line=row();
        line.setPadding(dp(11),dp(12),dp(7),dp(12));
        line.setBackground(AppleStyle.bordered(this,AppleStyle.SURFACE,14));
        line.setClickable(true);
        line.setFocusable(true);
        line.setContentDescription(entry.name+" 재생");
        android.graphics.Bitmap thumbnail=null;
        if(!entry.thumbnailPath.isEmpty())try{
            android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            android.graphics.BitmapFactory.decodeFile(entry.thumbnailPath,bounds);
            android.graphics.BitmapFactory.Options scaled=new android.graphics.BitmapFactory.Options();
            scaled.inSampleSize=1;
            while(bounds.outWidth/scaled.inSampleSize>256||bounds.outHeight/scaled.inSampleSize>256)scaled.inSampleSize*=2;
            thumbnail=android.graphics.BitmapFactory.decodeFile(entry.thumbnailPath,scaled);
        }catch(Exception ignored){}
        if(thumbnail!=null){
            ImageView image=new ImageView(this);image.setImageBitmap(thumbnail);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            line.addView(image,new LinearLayout.LayoutParams(dp(72),dp(52)));
        }else{
            TextView symbol=AppleStyle.label(this,entry.isAudio()?"♫":"▶",20,AppleStyle.ACCENT,true);
            symbol.setGravity(Gravity.CENTER);symbol.setBackground(AppleStyle.rounded(this,AppleStyle.SOFT_RED,11));
            line.addView(symbol,new LinearLayout.LayoutParams(dp(46),dp(46)));
        }

        LinearLayout info=col();info.setPadding(dp(11),0,dp(4),0);
        TextView title=AppleStyle.label(this,entry.name,14,AppleStyle.INK,true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(title);
        String detail=(entry.offline&&!entry.sourceDate.isEmpty()?entry.sourceDate:
            dates.format(new Date(entry.date)))+"  ·  "+size(entry.bytes)+(entry.offline?"  ·  오프라인":"");
        if(entry.durationMs>0)detail+="  ·  "+duration(entry.durationMs);
        TextView meta=AppleStyle.label(this,detail,12,AppleStyle.SECONDARY,false);
        meta.setPadding(0,dp(6),0,0);
        info.addView(meta);
        line.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        line.setOnClickListener(v->{if(notebookSelection)sendNotebook(entry);else open(entry);});
        Button more=AppleStyle.button(this,"⋮",false);
        more.setTextSize(21);
        more.setContentDescription(entry.name+" 더보기");
        more.setOnClickListener(v->showActions(entry));
        line.addView(more,new LinearLayout.LayoutParams(dp(45),dp(46)));
        list.addView(line,block(0,8));
    }
    private void showActions(Entry entry){
        String[] options=entry.offline?new String[]{"재생","NotebookLM으로 보내기","공유","삭제"}:entry.isAudio()?
            new String[]{"재생","이름 변경","음성 편집","NotebookLM으로 보내기","공유","삭제"}:
            new String[]{"재생","이름 변경","NotebookLM으로 보내기","공유","삭제"};
        new AlertDialog.Builder(this)
            .setTitle(entry.name)
            .setItems(options,(dialog,which)->{
                String selected=options[which];
                if("재생".equals(selected))open(entry);
                else if("이름 변경".equals(selected)){
                    Intent i=new Intent(this,RecordingNameActivity.class);
                    i.putExtra(RecordingNameActivity.EXTRA_DIRECT_URI,entry.uri.toString());
                    i.putExtra(RecordingNameActivity.EXTRA_DIRECT_NAME,entry.name);
                    i.putExtra(RecordingNameActivity.EXTRA_DIRECT_MIME,entry.mime);
                    LogosMotion.start(this,i);
                }else if("음성 편집".equals(selected)){
                    Intent i=new Intent(this,AudioEditorActivity.class);
                    i.putExtra(AudioEditorActivity.EXTRA_URI,entry.uri.toString());
                    i.putExtra(AudioEditorActivity.EXTRA_NAME,entry.name);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    LogosMotion.start(this,i);
                }else if("NotebookLM으로 보내기".equals(selected))
                    sendNotebook(entry);
                else if("공유".equals(selected))share(entry);
                else if("삭제".equals(selected))delete(entry);
            }).setNegativeButton("닫기",null).show();
    }
    private void sendNotebook(Entry entry){
        LogosMotion.start(this,NotebookShare.mediaIntent(this,entry.uri,entry.mime,entry.name));
    }
    private void open(Entry e){
        Intent i=new Intent(this,RecordedMediaActivity.class);
        i.putExtra(RecordedMediaActivity.EXTRA_MEDIA_URI,e.uri.toString());
        i.putExtra(RecordedMediaActivity.EXTRA_MIME,e.mime);
        i.putExtra(RecordedMediaActivity.EXTRA_FILENAME,e.name);
        i.setData(e.uri);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        LogosMotion.start(this,i);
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
        new AlertDialog.Builder(this).setTitle(e.offline?"다운로드 삭제":"녹화 파일 삭제")
            .setMessage(e.name+"\n삭제한 파일은 복구할 수 없어요.")
            .setNegativeButton("취소",null)
            .setPositiveButton("삭제",(d,w)->{
                try{
                    if(e.offline){
                        if(OfflineStore.remove(this,e.uri))show();
                        else Toast.makeText(this,"삭제할 파일을 찾지 못했어요",Toast.LENGTH_SHORT).show();
                    }else if(Build.VERSION.SDK_INT>=30){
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
