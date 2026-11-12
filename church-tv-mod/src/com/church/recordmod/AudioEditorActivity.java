package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Precise waveform selection and non-destructive audio trimming UI. */
public final class AudioEditorActivity extends Activity {
    public static final String EXTRA_URI="audio_editor_uri";
    public static final String EXTRA_NAME="audio_editor_name";
    private static final int PICK_AUDIO=9214;
    private final ExecutorService jobs=Executors.newSingleThreadExecutor();
    private final ExecutorService waveformJobs=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Future<?> analysis;
    private Uri source;
    private String sourceName="음악 파일";
    private AudioClipEngine.Saved lastSaved;
    private long savedStartMs=-1,savedEndMs=-1;
    private AudioWaveformView waveform;
    private TextView status,filename,selection,selectedRange,waveformStatus;
    private Button startButton,endButton,previewButton,shareButton,exportButton;
    private CheckBox preciseCut;
    private MediaPlayer preview;
    private long durationMs=1;
    private long sourceRevision=0;
    private boolean metadataReady=false;
    private boolean busy;
    private final Runnable previewTick=new Runnable(){
        @Override public void run(){
            if(preview==null)return;
            try{
                if(preview.isPlaying()&&preview.getCurrentPosition()>=waveform.endMs()){
                    stopPreview();return;
                }
                handler.postDelayed(this,75);
            }catch(Exception ignored){stopPreview();}
        }
    };
    private int dp(int n){return AppleStyle.dp(this,n);}
    private LinearLayout vertical(){
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    private LinearLayout horizontal(){
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    private LinearLayout.LayoutParams space(int before,int after){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(before);p.bottomMargin=dp(after);return p;
    }
    private TextView label(String t,int sp){
        return AppleStyle.label(this,t,sp,AppleStyle.INK,false);
    }
    private Button button(String t,boolean primary){return AppleStyle.button(this,t,primary);}
    private void rowButton(LinearLayout row,Button b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(49),1);
        p.leftMargin=dp(3);p.rightMargin=dp(3);
        row.addView(b,p);
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        AppSettings.base(this);AppleStyle.window(this);
        build();
        Intent i=getIntent();
        String given=i.getStringExtra(EXTRA_URI);
        Uri initial=given==null?i.getData():Uri.parse(given);
        if(initial!=null)openAudio(initial,i.getStringExtra(EXTRA_NAME));
        else{
            exportButton.setEnabled(false);
            shareButton.setEnabled(false);
            status.setText("편집할 음악을 선택해 주세요. 원본 파일은 변경되지 않습니다.");
        }
    }
    private void build(){
        LinearLayout screen=vertical();
        screen.setBackgroundColor(AppleStyle.CANVAS);
        setContentView(screen);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root=vertical();
        root.setPadding(dp(16),dp(13),dp(16),dp(18));
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout toolbar=horizontal();
        Button back=button("‹ 뒤로",false);
        back.setOnClickListener(v->LogosNavigation.backOrHome(this));
        toolbar.addView(back,new LinearLayout.LayoutParams(dp(108),dp(47)));
        TextView heading=AppleStyle.label(this,"음악 파형 편집",21,AppleStyle.INK,true);
        heading.setGravity(Gravity.CENTER);
        toolbar.addView(heading,new LinearLayout.LayoutParams(0,dp(47),1));
        root.addView(toolbar,space(0,13));

        Button choose=button("휴대폰 음악파일 열기",false);
        choose.setOnClickListener(v->pick());
        root.addView(choose,new LinearLayout.LayoutParams(-1,dp(50)));
        filename=label("음악 파일을 선택해 주세요",14);
        filename.setPadding(dp(4),dp(13),dp(4),dp(10));
        filename.setMaxLines(3);
        root.addView(filename);
        waveformStatus=label("파일을 열면 파형을 표시합니다.",12);
        waveformStatus.setTextColor(AppleStyle.SECONDARY);
        waveformStatus.setPadding(dp(4),0,dp(4),dp(7));
        root.addView(waveformStatus);
        waveform=new AudioWaveformView(this);
        waveform.setElevation(dp(2));
        waveform.setWaveform(new float[0],1000);
        root.addView(waveform,new LinearLayout.LayoutParams(-1,dp(235)));
        waveform.setOnSelectionChanged((start,end)->updateSelection());

        LinearLayout zoom=horizontal();
        rowButton(zoom,button("− 축소",false));
        ((Button)zoom.getChildAt(0)).setOnClickListener(v->waveform.zoom(1.7f));
        rowButton(zoom,button("+ 확대",false));
        ((Button)zoom.getChildAt(1)).setOnClickListener(v->waveform.zoom(.6f));
        rowButton(zoom,button("전체",false));
        ((Button)zoom.getChildAt(2)).setOnClickListener(v->waveform.showAll());
        root.addView(zoom,space(13,4));
        Button zoomSelection=button("선택 구간 화면에 맞추기",false);
        zoomSelection.setOnClickListener(v->waveform.focusOnSelection());
        root.addView(zoomSelection,new LinearLayout.LayoutParams(-1,dp(45)));

        selectedRange=label("선택 구간",16);
        selectedRange.setPadding(dp(3),dp(14),0,dp(7));
        root.addView(selectedRange);
        LinearLayout timing=horizontal();
        startButton=button("시작 00:00:00.000",false);
        endButton=button("끝 00:00:01.000",false);
        rowButton(timing,startButton);rowButton(timing,endButton);
        startButton.setOnClickListener(v->editTime(true));
        endButton.setOnClickListener(v->editTime(false));
        root.addView(timing);
        selection=label("선택한 구간 길이",13);
        selection.setPadding(dp(4),dp(9),0,dp(8));
        root.addView(selection);
        previewButton=button("▶ 선택 구간 미리 듣기",false);
        previewButton.setOnClickListener(v->togglePreview());
        root.addView(previewButton,new LinearLayout.LayoutParams(-1,dp(49)));
        preciseCut=new CheckBox(this);
        preciseCut.setText("🎯 정밀 자르기 (WAV 저장 · 파일 용량 증가)");
        preciseCut.setTextColor(AppleStyle.INK);
        preciseCut.setTextSize(14);
        preciseCut.setChecked(false);
        root.addView(preciseCut,space(9,0));
        TextView instructions=label(
            "두 손가락으로 파형을 확대하고 빨간 선을 움직여 구간을 선택하세요. "+
            "원본은 수정하지 않고 편집본을 새 파일로 저장합니다.",12);
        instructions.setTextColor(AppleStyle.SECONDARY);
        instructions.setPadding(dp(3),dp(15),dp(3),dp(8));
        root.addView(instructions);

        LinearLayout footer=vertical();
        footer.setPadding(dp(16),dp(9),dp(16),dp(14));
        footer.setBackgroundColor(AppleStyle.SURFACE);
        View divider=new View(this);
        divider.setBackgroundColor(AppleStyle.SEPARATOR);
        screen.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        status=label("파일을 선택하면 파형을 분석합니다.",12);
        status.setTextColor(AppleStyle.SECONDARY);
        status.setMaxLines(2);
        footer.addView(status,space(0,7));
        exportButton=button("✂ 선택 구간 저장",true);
        exportButton.setOnClickListener(v->saveTrim());
        footer.addView(exportButton,new LinearLayout.LayoutParams(-1,dp(48)));
        shareButton=button("NotebookLM으로 보내기",false);
        shareButton.setOnClickListener(v->share());
        footer.addView(shareButton,space(7,0));
        screen.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        updateSelection();
    }
    private String time(long ms){
        long t=Math.max(0,ms);
        return String.format(Locale.US,"%02d:%02d:%02d.%03d",
            t/3600000,(t/60000)%60,(t/1000)%60,t%1000);
    }
    private long parseTime(String value){
        String[] tokens=value.trim().split(":");
        if(tokens.length!=3)throw new IllegalArgumentException("시:분:초.밀리초 형식으로 입력해 주세요");
        int hours=Integer.parseInt(tokens[0]);
        int minutes=Integer.parseInt(tokens[1]);
        String[] seconds=tokens[2].split("\\.",2);
        int secs=Integer.parseInt(seconds[0]);
        if(minutes<0||minutes>=60||secs<0||secs>=60||hours<0)
            throw new IllegalArgumentException("시간 값이 올바르지 않아요");
        int millis=0;
        if(seconds.length>1){
            String frac=(seconds[1]+"000").substring(0,3);
            millis=Integer.parseInt(frac);
        }
        return hours*3600000L+minutes*60000L+secs*1000L+millis;
    }
    private void updateSelection(){
        if(startButton==null||waveform==null)return;
        if(lastSaved!=null&&(waveform.startMs()!=savedStartMs||waveform.endMs()!=savedEndMs)){
            lastSaved=null;
            if(status!=null&&!busy)status.setText("선택 구간이 바뀌었어요. 전송하려면 다시 저장해 주세요.");
        }
        startButton.setText("시작 "+time(waveform.startMs()));
        endButton.setText("끝 "+time(waveform.endMs()));
        selection.setText("선택한 길이: "+time(waveform.endMs()-waveform.startMs()));
        if(selectedRange!=null)selectedRange.setText("선택 구간 · "+time(waveform.startMs())+
            " ~ "+time(waveform.endMs()));
        if(shareButton!=null){
            boolean changed=waveform.startMs()>0||waveform.endMs()<durationMs;
            shareButton.setText(lastSaved!=null?"⇧ 편집본 NotebookLM으로 보내기":
                changed?"선택 구간 저장 후 NotebookLM으로 보내기":"원본 파일 NotebookLM으로 보내기");
        }
    }
    private void editTime(boolean start){
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setText(time(start?waveform.startMs():waveform.endMs()));
        input.selectAll();
        int padding=dp(20);input.setPadding(padding,dp(12),padding,dp(12));
        new AlertDialog.Builder(this)
            .setTitle(start?"시작 시간 정확히 입력":"끝 시간 정확히 입력")
            .setMessage("시:분:초.밀리초 · 예: 00:01:23.450")
            .setView(input)
            .setNegativeButton("취소",null)
            .setPositiveButton("적용",(d,which)->{
                try{
                    long t=parseTime(input.getText().toString());
                    if(t>durationMs || t<0)throw new IllegalArgumentException("음악 길이를 벗어났어요");
                    if(start)waveform.setSelection(Math.min(t,waveform.endMs()-1),waveform.endMs());
                    else waveform.setSelection(waveform.startMs(),Math.max(t,waveform.startMs()+1));
                    waveform.focusOnSelection();
                }catch(Exception e){toast("시간 입력 오류: "+e.getMessage());}
            }).show();
    }
    private void toast(String message){
        Toast.makeText(this,message,Toast.LENGTH_LONG).show();
    }
    private void pick(){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("audio/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(picker,PICK_AUDIO);}
        catch(Exception e){toast("음악 파일 선택기를 열 수 없어요");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_AUDIO && result==RESULT_OK && data!=null&&data.getData()!=null){
            openAudio(data.getData(),null);
        }
    }
    private String fileName(Uri uri){
        if(uri==null)return "음악 파일";
        try(Cursor c=getContentResolver().query(uri,
            new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())return c.getString(0);
        }catch(Exception ignored){}
        return uri.getLastPathSegment()==null?"음악 파일":uri.getLastPathSegment();
    }
    private void openAudio(Uri uri,String name){
        stopPreview();
        final long revision=++sourceRevision;
        if(analysis!=null)analysis.cancel(true);
        source=uri;sourceName=name==null?fileName(uri):name;lastSaved=null;
        savedStartMs=-1;savedEndMs=-1;
        durationMs=1;metadataReady=false;
        waveform.setWaveform(new float[0],durationMs);
        shareButton.setText("원본 파일 NotebookLM으로 보내기");
        filename.setText("원본 · "+sourceName);
        waveformStatus.setText("파일 정보를 확인하고 있어요...");
        status.setText("파일을 여는 중입니다...");
        busy=true;exportButton.setEnabled(false);shareButton.setEnabled(false);
        analysis=waveformJobs.submit(()->{
            try{
                AudioClipEngine.Info info=AudioClipEngine.probe(this,uri);
                handler.post(()->{
                    if(!isCurrentSource(revision,uri))return;
                    durationMs=info.durationMs;
                    waveform.setWaveform(new float[0],durationMs);
                    waveform.showBeginning();
                    metadataReady=true;
                    busy=false;exportButton.setEnabled(true);shareButton.setEnabled(true);
                    waveformStatus.setText(durationMs>120000?
                        "파형을 앞부분부터 표시해요 · 전체 버튼으로 전체 보기":
                        "실제 소리로 파형을 만들고 있어요...");
                    status.setText("파형 분석 중에도 구간 선택과 미리 듣기, 저장을 사용할 수 있어요.");
                });
                AudioClipEngine.Scan scanned=AudioClipEngine.scanProgressively(this,uri,info,
                    (peaks,totalPeaks,decodedMs,percent,hasSignal)->handler.post(()->{
                        if(!isCurrentSource(revision,uri))return;
                        waveform.updateWaveform(peaks,totalPeaks,percent,hasSignal);
                        waveformStatus.setText(percent>=100?
                            "파형 분석 완료 · 전체 버튼으로 전체 보기":
                            "파형 분석 "+percent+"% · "+time(decodedMs)+" / "+time(durationMs));
                    }));
                handler.post(()->{
                    if(!isCurrentSource(revision,uri))return;
                    // Progress updates do not reset a selection made while scanning.
                    waveform.updateWaveform(scanned.peaks,scanned.peaks.length,100,scanned.hasSignal);
                    waveformStatus.setText("파형 분석 완료 · 전체 버튼으로 전체 보기");
                    if(!busy&&lastSaved==null&&status.getText().toString().startsWith("파형 분석 중에도"))
                        status.setText("파형 분석 완료 · 시작과 끝을 조절해 주세요");
                });
            }catch(Exception e){
                handler.post(()->{
                    if(!isCurrentSource(revision,uri))return;
                    String why=e.getMessage()==null?"오디오를 읽지 못했습니다":e.getMessage();
                    waveformStatus.setText("파형 분석 실패: "+why);
                    if(!metadataReady){
                        status.setText("파일을 열지 못했어요: "+why);
                        busy=false;exportButton.setEnabled(false);shareButton.setEnabled(true);
                    }else if(!busy){
                        status.setText("파형 분석을 마치지 못했어요. 선택과 미리 듣기는 사용할 수 있어요.");
                    }
                });
            }
        });
    }
    private boolean isCurrentSource(long revision,Uri uri){
        return revision==sourceRevision && uri.equals(source) && !isFinishing() && !isDestroyed();
    }
    private void togglePreview(){
        if(preview!=null){stopPreview();return;}
        if(source==null||busy){toast("파일을 연 뒤 미리 들어 주세요");return;}
        PlaybackSessionService playback=PlaybackSessionService.get();
        if(playback!=null&&playback.isPlaying())playback.userPause();
        try{
            MediaPlayer player=new MediaPlayer();
            preview=player;
            player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(this,source);
            player.setOnSeekCompleteListener(p->{
                if(preview==p)try{p.start();handler.post(previewTick);}
                catch(Exception e){stopPreview();}
            });
            player.setOnPreparedListener(p->{
                if(preview!=p)return;
                try{
                    previewButton.setText("■ 미리 듣기 종료");
                    long s=waveform.startMs();
                    if(s>0)p.seekTo((int)Math.min(Integer.MAX_VALUE,s));
                    else{p.start();handler.post(previewTick);}
                }catch(Exception e){stopPreview();}
            });
            player.setOnCompletionListener(p->stopPreview());
            player.setOnErrorListener((p,w,ex)->{
                handler.post(()->toast("이 오디오를 재생할 수 없어요"));
                stopPreview();return true;
            });
            player.prepareAsync();
        }catch(Exception e){stopPreview();toast("미리 듣기 실패: "+e.getMessage());}
    }
    private void stopPreview(){
        handler.removeCallbacks(previewTick);
        if(preview!=null){
            try{preview.reset();preview.release();}catch(Exception ignored){}
            preview=null;
        }
        if(previewButton!=null)previewButton.setText("▶ 선택 구간 미리 듣기");
    }
    private void saveTrim(){
        if(busy||source==null||!metadataReady){toast("파일 정보를 확인한 뒤 저장해 주세요");return;}
        if(waveform.endMs()-waveform.startMs()<100){toast("100ms 이상 선택해 주세요");return;}
        stopPreview();
        busy=true;exportButton.setEnabled(false);shareButton.setEnabled(false);
        final Uri uri=source;
        final long revision=sourceRevision;
        final String name=sourceName;
        final long begin=waveform.startMs(),end=waveform.endMs();
        final boolean precise=preciseCut.isChecked();
        status.setText("선택한 구간 저장 중...");
        jobs.submit(()->{
            try{
                AudioClipEngine.Saved saved=AudioClipEngine.trim(this,uri,name,begin,end,precise,
                    p->{if(p%10==0)handler.post(()->{
                        if(isCurrentSource(revision,uri)&&status!=null)
                            status.setText("선택 구간 저장 중 "+p+"%");
                    });});
                handler.post(()->{
                    if(!isCurrentSource(revision,uri))return;
                    boolean sameSelection=waveform.startMs()==begin&&waveform.endMs()==end;
                    lastSaved=sameSelection?saved:null;
                    savedStartMs=begin;savedEndMs=end;
                    busy=false;exportButton.setEnabled(true);
                    shareButton.setEnabled(true);
                    updateSelection();
                    status.setText(sameSelection?
                        "저장 완료 · 보관함 또는 내 파일 → 음악 → 로고스박스 편집 → "+saved.name:
                        "이전 구간은 저장됐어요. 현재 선택한 구간은 다시 저장해 주세요.");
                    toast("자르기 완료! 원본은 그대로 유지했어요");
                });
            }catch(Exception error){
                handler.post(()->{
                    if(!isCurrentSource(revision,uri))return;
                    busy=false;exportButton.setEnabled(true);shareButton.setEnabled(true);
                    status.setText("저장 실패: "+error.getMessage());
                });
            }
        });
    }
    private void share(){
        if(source==null)return;
        if(busy){toast("작업이 끝난 뒤 전송해 주세요");return;}
        if(lastSaved==null){
            if(waveform.startMs()>0||waveform.endMs()<durationMs){
                new AlertDialog.Builder(this).setTitle("선택 구간을 먼저 저장해 주세요")
                    .setMessage("현재 선택한 구간을 저장한 뒤 NotebookLM으로 보낼 수 있어요.")
                    .setNegativeButton("취소",null)
                    .setPositiveButton("선택 구간 저장",(d,w)->saveTrim()).show();
                return;
            }
            final Uri original=source;
            final String originalName=sourceName;
            new AlertDialog.Builder(this).setTitle("원본 전체를 보낼까요?")
                .setMessage(originalName+"\n\nNotebookLM 앱에서 노트북 선택과 업로드를 진행합니다.")
                .setNegativeButton("취소",null)
                .setPositiveButton("원본 보내기",(d,w)->{
                    try{
                        String mime=getContentResolver().getType(original);
                        NotebookShare.shareAudio(this,original,mime,originalName);
                    }catch(Exception error){toast("원본 파일을 열 수 없습니다");}
                }).show();
            return;
        }
        NotebookShare.shareAudio(this,lastSaved.uri,lastSaved.mime,lastSaved.name);
    }
    @Override public void onBackPressed(){
        stopPreview();
        LogosNavigation.backOrHome(this);
    }
    @Override protected void onPause(){stopPreview();super.onPause();}
    @Override protected void onDestroy(){
        stopPreview();if(analysis!=null)analysis.cancel(true);
        waveformJobs.shutdownNow();jobs.shutdownNow();handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
