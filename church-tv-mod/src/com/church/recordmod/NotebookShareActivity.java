package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Device-owned file handoff; Google owns notebook choice, upload and slide generation. */
public final class NotebookShareActivity extends Activity {
    private static final int PICK_MEDIA=6412,SAVE_AUDIO=6413;
    private static final String NOTEBOOK_URL="notebooklm_target_url";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private TextView status,targetLabel;
    private Button choose,library,resend,saveCopy,edit,cancel;
    private Uri source,ready;
    private String sourceName="선택한 파일",sourceMime="",readyName="",readyMime="";
    private long readyBytes=-1;
    private boolean busy,copying;
    private int workVersion;
    private Future<?> currentTask;

    @Override public void onCreate(Bundle state){
        AppleStyle.prepare(this);super.onCreate(state);AppSettings.base(this);AppleStyle.window(this);build();
        if(state!=null){
            String s=state.getString("source"),r=state.getString("ready");
            source=s==null?null:Uri.parse(s);ready=r==null?null:Uri.parse(r);
            sourceName=state.getString("source_name","선택한 파일");sourceMime=state.getString("source_mime","");
            readyName=state.getString("ready_name","");readyMime=state.getString("ready_mime","");readyBytes=state.getLong("ready_bytes",-1);
            String message=state.getString("status","");if(!message.isEmpty())status.setText(message);
            if(state.getBoolean("copying"))status.setText("화면이 바뀌어 파일 저장이 중단됐어요. 선택한 위치를 확인하고 다시 저장해 주세요.");
            refreshActions();
            if(state.getBoolean("busy")&&!state.getBoolean("copying")&&source!=null)ui.post(()->prepare(source,sourceMime,sourceName));
        }else if(getIntent()!=null&&getIntent().getData()!=null){
            Intent intent=getIntent();Uri uri=intent.getData();
            String mime=intent.getStringExtra("notebook_media_mime"),name=intent.getStringExtra("notebook_media_name");
            ui.post(()->prepare(uri,mime,name));
        }
    }
    private int dp(int n){return AppleStyle.dp(this,n);}
    private LinearLayout.LayoutParams space(int top,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);p.bottomMargin=dp(bottom);return p;
    }
    private TextView label(String value,int size,int color,boolean bold){return AppleStyle.label(this,value,size,color,bold);}
    private void build(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(AppleStyle.CANVAS);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(16),dp(16),dp(16),dp(25));
        scroll.addView(page);setContentView(scroll);
        Button back=AppleStyle.button(this,"‹ 뒤로",false);back.setOnClickListener(v->onBackPressed());
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(dp(100),dp(48));page.addView(back,bp);
        TextView title=label("NotebookLM · 말씀 정리",22,AppleStyle.INK,true);title.setPadding(0,dp(18),0,dp(8));page.addView(title);
        TextView description=label("녹음·녹화·다운로드를 노트북의 자료로 보내고 슬라이드로 정리해 보세요. 영상은 음성만 추출해요.",14,AppleStyle.SECONDARY,false);
        page.addView(description,space(0,15));
        library=AppleStyle.button(this,"보관함에서 파일 선택",true);
        library.setOnClickListener(v->{Intent intent=new Intent(this,RecordingLibraryActivity.class);intent.putExtra("notebook_select",true);LogosMotion.start(this,intent);});
        page.addView(library,space(0,8));
        choose=AppleStyle.button(this,"휴대폰에서 음성·영상 선택",false);choose.setOnClickListener(v->pick());page.addView(choose,space(0,14));
        status=label("파일을 보낸 뒤 NotebookLM에서 노트북을 선택하고 업로드를 완료해 주세요.\n그다음 스튜디오 → 슬라이드 자료를 선택하세요.",14,AppleStyle.INK,false);
        status.setPadding(dp(14),dp(14),dp(14),dp(14));status.setBackground(AppleStyle.bordered(this,AppleStyle.SURFACE,15));page.addView(status,space(0,9));
        cancel=AppleStyle.button(this,"진행 취소",false);cancel.setOnClickListener(v->cancelWork());page.addView(cancel,space(0,7));
        resend=AppleStyle.button(this,"준비한 음성 다시 보내기",false);resend.setOnClickListener(v->sendReady());page.addView(resend,space(0,7));
        saveCopy=AppleStyle.button(this,"음성 파일을 직접 저장",false);saveCopy.setOnClickListener(v->chooseSaveLocation());page.addView(saveCopy,space(0,7));
        edit=AppleStyle.button(this,"음성 구간 편집하기",false);edit.setOnClickListener(v->openEditor());page.addView(edit,space(0,13));
        Button open=AppleStyle.button(this,"노트북 열어 슬라이드 만들기  ›",true);open.setOnClickListener(v->openNotebook());page.addView(open,space(0,8));
        Button configure=AppleStyle.button(this,"내 노트북 주소 연결",false);configure.setOnClickListener(v->configureNotebook());page.addView(configure,space(0,5));
        targetLabel=label("",12,AppleStyle.SECONDARY,false);targetLabel.setPadding(dp(3),dp(3),dp(3),dp(5));page.addView(targetLabel);
        TextView note=label("노트북 선택과 업로드는 NotebookLM에서 진행돼요. 현재 자료당 최대 200MB이며, 음성 없는 영상은 보낼 수 없어요.",12,AppleStyle.SECONDARY,false);
        note.setPadding(dp(3),dp(8),dp(3),dp(5));page.addView(note);updateTarget();refreshActions();
    }
    private void updateTarget(){
        if(targetLabel==null)return;
        String saved=AppSettings.get(this,NOTEBOOK_URL,"");
        targetLabel.setText(NotebookPolicy.notebookUrl(saved).isEmpty()?"주소를 연결하지 않으면 NotebookLM 첫 화면이 열려요.":
            "이 기기에서 연결한 내 노트북이 열려요.");
    }
    private void configureNotebook(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setTextSize(15);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://notebook.google.com/notebook/…");input.setText(AppSettings.get(this,NOTEBOOK_URL,""));
        int pad=dp(18);input.setPadding(pad,dp(8),pad,dp(8));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("내 노트북 주소 연결")
            .setMessage("NotebookLM에서 노트북 주소를 복사해 붙여 넣으세요. 주소는 이 기기에만 저장됩니다.")
            .setView(input).setNegativeButton("취소",null)
            .setNeutralButton("연결 해제",(d,w)->{AppSettings.prefs(this).edit().remove(NOTEBOOK_URL).apply();updateTarget();})
            .setPositiveButton("저장",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
            String value=NotebookPolicy.notebookUrl(input.getText().toString());
            if(value.isEmpty()){input.setError("NotebookLM 노트북 주소를 확인해 주세요");return;}
            AppSettings.prefs(this).edit().putString(NOTEBOOK_URL,value).apply();updateTarget();dialog.dismiss();
        }));dialog.show();
    }
    private void openNotebook(){
        String value=NotebookPolicy.notebookUrl(AppSettings.get(this,NOTEBOOK_URL,""));
        if(value.isEmpty())value="https://notebook.google.com/";
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(value)));}
        catch(Exception error){Toast.makeText(this,"NotebookLM을 열 앱을 찾지 못했어요",Toast.LENGTH_LONG).show();}
    }
    private void pick(){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");picker.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"});
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(picker,PICK_MEDIA);}
        catch(Exception error){Toast.makeText(this,"파일 선택기를 열지 못했어요",Toast.LENGTH_LONG).show();}
    }
    private void prepare(Uri uri,String mime,String name){
        if(uri==null||busy)return;
        source=uri;sourceMime=mime==null?"":mime;sourceName=name==null||name.isEmpty()?"선택한 파일":name;
        ready=null;readyBytes=-1;busy=true;copying=false;final int task=++workVersion;refreshActions();
        status.setText("파일을 확인하고 있어요. 영상이면 말씀 음성을 준비합니다…\n준비가 끝날 때까지 이 화면을 유지해 주세요.");
        currentTask=worker.submit(()->{
            NotebookMedia.Prepared result=null;String failure=null;
            try{
                String detected=sourceMime;
                if(detected.isEmpty())try{detected=getContentResolver().getType(uri);}catch(Exception ignored){}
                String display=sourceName.equals("선택한 파일")?NotebookMedia.name(this,uri):sourceName;
                int kind=NotebookPolicy.kind(detected,display);
                if(kind==NotebookPolicy.VIDEO)result=NotebookMedia.videoAudio(this,uri,display);
                else if(kind==NotebookPolicy.AUDIO)result=new NotebookMedia.Prepared(uri,display,NotebookMedia.audioMime(detected,display),NotebookMedia.size(this,uri));
                else failure="지원되는 음성 또는 영상 파일인지 확인해 주세요.";
            }catch(Exception error){failure="음성을 준비하지 못했어요. 영상에 AAC 음성이 있는지 확인하거나 음성 편집을 이용해 주세요.";}
            final NotebookMedia.Prepared prepared=result;final String message=failure;
            ui.post(()->{
                if(task!=workVersion||isFinishing()||isDestroyed())return;
                busy=false;
                if(prepared==null){status.setText(message==null?"음성을 준비하지 못했어요.":message);refreshActions();return;}
                ready=prepared.uri;readyName=prepared.name;readyMime=prepared.mime;readyBytes=prepared.bytes;refreshActions();sendReady();
            });
        });
    }
    private void refreshActions(){
        if(resend==null)return;
        choose.setEnabled(!busy);library.setEnabled(!busy);
        cancel.setVisibility(busy?android.view.View.VISIBLE:android.view.View.GONE);
        resend.setVisibility(ready!=null&&!busy?android.view.View.VISIBLE:android.view.View.GONE);
        saveCopy.setVisibility(ready!=null&&!busy?android.view.View.VISIBLE:android.view.View.GONE);
        edit.setVisibility((ready!=null||source!=null)&&!busy?android.view.View.VISIBLE:android.view.View.GONE);
    }
    private void sendReady(){
        if(ready==null||busy)return;
        if(NotebookPolicy.tooLarge(readyBytes)){
            status.setText("음성 파일이 200MB를 넘어 NotebookLM에 올리기 어려워요. 구간을 나눠 편집한 뒤 보내 주세요.");
            new AlertDialog.Builder(this).setTitle("음성 파일이 너무 커요")
                .setMessage("NotebookLM의 현재 파일 한도는 200MB예요. 원하는 구간을 선택해 더 작게 저장할 수 있어요.")
                .setNegativeButton("닫기",null).setPositiveButton("음성 구간 편집",(d,w)->openEditor()).show();return;
        }
        if(NotebookShare.tryShareAudio(this,ready,readyMime,readyName)){
            status.setText("NotebookLM에서 노트북을 선택하고 업로드를 완료해 주세요.\n업로드 후 스튜디오 → 슬라이드 자료를 선택하세요.");
        }else{
            status.setText("NotebookLM 앱이 이 파일을 바로 받지 못했어요. 음성 파일을 저장한 뒤 NotebookLM의 소스 추가에서 선택할 수 있어요.");
            new AlertDialog.Builder(this).setTitle("직접 파일 선택으로 이어가기")
                .setMessage("음성 파일을 원하는 위치에 저장한 뒤 NotebookLM에서 소스 추가 → 오디오 파일을 선택해 주세요.")
                .setNegativeButton("닫기",null).setPositiveButton("음성 파일 저장",(d,w)->chooseSaveLocation()).show();
        }
    }
    private void chooseSaveLocation(){
        if(ready==null||busy)return;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(readyMime.equals("audio/*")?"application/octet-stream":readyMime);
        intent.putExtra(Intent.EXTRA_TITLE,readyName.isEmpty()?"NotebookLM_음성.m4a":readyName);
        try{startActivityForResult(intent,SAVE_AUDIO);}
        catch(Exception error){Toast.makeText(this,"파일 저장 화면을 열지 못했어요",Toast.LENGTH_LONG).show();}
    }
    private void saveTo(Uri destination){
        if(destination==null||ready==null||busy)return;
        final Uri input=ready;busy=true;copying=true;final int task=++workVersion;refreshActions();status.setText("음성 파일을 저장하고 있어요…");
        currentTask=worker.submit(()->{
            String failure=null;try{NotebookMedia.saveCopy(this,input,destination);}catch(Exception error){failure=error.getMessage();}
            final String problem=failure;
            ui.post(()->{
                if(task!=workVersion||isFinishing()||isDestroyed())return;
                busy=false;copying=false;refreshActions();
                status.setText(problem==null?"음성 파일을 저장했어요. NotebookLM에서 소스 추가 → 오디오 파일을 선택해 주세요.":
                    "저장을 완료하지 못했어요. 선택한 위치의 파일을 확인해 주세요.");
            });
        });
    }
    private void cancelWork(){
        if(!busy)return;
        boolean wasCopying=copying;++workVersion;
        if(currentTask!=null)currentTask.cancel(true);
        busy=false;copying=false;refreshActions();
        status.setText(wasCopying?"저장을 취소했어요. 선택한 위치에 일부 파일이 남았는지 확인해 주세요.":
            "음성 준비를 취소했어요. 원본은 그대로 보관됩니다.");
    }
    private void openEditor(){
        Uri uri=ready!=null?ready:source;if(uri==null)return;
        Intent intent=new Intent(this,AudioEditorActivity.class);intent.putExtra(AudioEditorActivity.EXTRA_URI,uri.toString());
        intent.putExtra(AudioEditorActivity.EXTRA_NAME,ready!=null?readyName:sourceName);intent.setData(uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);LogosMotion.start(this,intent);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(request==PICK_MEDIA){Uri uri=data.getData();String mime=null;try{mime=getContentResolver().getType(uri);}catch(Exception ignored){}
            prepare(uri,mime,NotebookMedia.name(this,uri));}
        else if(request==SAVE_AUDIO)saveTo(data.getData());
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        if(source!=null)out.putString("source",source.toString());if(ready!=null)out.putString("ready",ready.toString());
        out.putString("source_name",sourceName);out.putString("source_mime",sourceMime);out.putString("ready_name",readyName);
        out.putString("ready_mime",readyMime);out.putLong("ready_bytes",readyBytes);out.putBoolean("busy",busy);out.putBoolean("copying",copying);
        if(status!=null)out.putString("status",status.getText().toString());
    }
    @Override public void onBackPressed(){if(busy)cancelWork();LogosNavigation.backOrHome(this);}
    @Override protected void onDestroy(){++workVersion;worker.shutdownNow();super.onDestroy();}
}
