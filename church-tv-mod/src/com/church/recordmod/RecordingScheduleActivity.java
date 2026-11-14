package com.church.recordmod;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.net.Uri;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** User-facing schedules: date, time, duration, weekly/daily, video/audio. */
public final class RecordingScheduleActivity extends Activity {
    private boolean renderedDark;
    private final Calendar chosen=Calendar.getInstance();
    private int minutes=120;
    private String mode="video";
    private String repeat=ScheduledRecordingManager.ONCE;
    private boolean wait=true;
    private LinearLayout root;
    private TextView summary,modeView,repeatView,durationView;
    private boolean opened=false;

    @Override public void onCreate(Bundle b){
        renderedDark=AppleStyle.prepare(this);
        super.onCreate(b);
        AppSettings.applyOrientation(this);
        AppleStyle.window(this);
        // A user configuring timed recording should know whether Android can
        // actually show its start/progress/completion notifications.
        if(Build.VERSION.SDK_INT>=33 &&
           checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=
               android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},6201);
        }
        chosen.setTimeInMillis(System.currentTimeMillis()+3600000L);
        chosen.set(Calendar.SECOND,0);
        chosen.set(Calendar.MILLISECOND,0);
        render();
    }
    @Override public void onBackPressed(){
        LogosNavigation.backOrHome(this);
    }
    @Override public void onResume(){
        super.onResume();
        if(AppleStyle.refreshIfChanged(this,renderedDark))return;
        if(opened)render();
        opened=true;
    }
    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
    private TextView label(String text,int size,int color){
        TextView t=new TextView(this);
        t.setText(text);t.setTextSize(size);t.setTextColor(color);
        return t;
    }
    private LinearLayout.LayoutParams block(int top,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);p.bottomMargin=dp(bottom);
        return p;
    }
    private Button button(String text){
        return AppleStyle.button(this,text,false);
    }
    private String stamp(long millis){
        return new SimpleDateFormat("yyyy-MM-dd (E) HH:mm",Locale.KOREA)
            .format(new Date(millis));
    }
    private void render(){
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(AppleStyle.CANVAS);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(17),dp(15),dp(17),dp(27));
        scroll.addView(root);
        setContentView(scroll);
        Button backTop=button("‹ 뒤로");
        backTop.setOnClickListener(v->LogosNavigation.backOrHome(this));
        root.addView(backTop,block(0,15));
        TextView title=label("녹화 예약",25,AppleStyle.INK);
        title.setTypeface(null,1);
        root.addView(title,block(2,8));
        root.addView(label(
            "시작 날짜와 시간, 녹화 종류, 길이를 정하면 방송이 열릴 때 자동 녹화를 시도합니다.",
            13,AppleStyle.SECONDARY),block(1,12));

        String lastProblem=ScheduledRecordingManager.lastProblem(this);
        if(lastProblem!=null&&!lastProblem.isEmpty()){
            TextView problem=label("최근 예약 실패\n"+lastProblem,13,AppleStyle.ACCENT);
            problem.setPadding(dp(9),dp(12),dp(9),dp(12));
            problem.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,16));
            root.addView(problem,block(1,8));
            Button clearProblem=button("실패 기록 확인했어요");
            clearProblem.setOnClickListener(v->{ScheduledRecordingManager.clearLastProblem(this);render();});
            root.addView(clearProblem,block(0,8));
        }

        boolean exact=ScheduledRecordingManager.exactAvailable(this);
        TextView alarm=label(exact?"✓ 정확한 예약 실행 사용 가능":
                "⚠ 정확한 알람 권한이 꺼져 있어 예약 시각이 지연될 수 있습니다",
                13,exact?AppleStyle.GREEN:AppleStyle.ACCENT);
        alarm.setPadding(dp(9),dp(12),dp(9),dp(12));
        alarm.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,16));
        root.addView(alarm,block(2,7));
        if(!exact && Build.VERSION.SDK_INT>=31){
            Button permission=button("알람 및 리마인더 권한 열기");
            permission.setOnClickListener(v->{
                try{
                    Intent i=new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    i.setData(Uri.parse("package:"+getPackageName()));
                    startActivity(i);
                }catch(Exception error){
                    Toast.makeText(this,"휴대폰 설정 → 앱 → 특별한 접근 → 알람 및 리마인더에서 허용하세요",
                        Toast.LENGTH_LONG).show();
                }
            });
            root.addView(permission,block(1,10));
        }

        TextView header=label("새 녹화 예약",18,AppleStyle.INK);
        header.setTypeface(null,1);
        root.addView(header,block(12,6));
        summary=label("시작  "+stamp(chosen.getTimeInMillis()),15,AppleStyle.ACCENT);
        root.addView(summary,block(1,3));

        Button date=button("날짜와 시작 시간 선택");
        date.setOnClickListener(v->chooseDateTime());
        root.addView(date,block(1,7));
        modeView=buttonTitle("녹화 종류",()->chooseMode());
        durationView=buttonTitle("녹화 길이",()->chooseDuration());
        repeatView=buttonTitle("반복 예약",()->chooseRepeat());
        updateLabels();

        Switch waiting=new Switch(this);
        waiting.setText("방송 시작까지 기다리기");
        waiting.setTextColor(AppleStyle.INK);
        waiting.setTextSize(14);
        waiting.setChecked(wait);
        waiting.setThumbTintList(AppleStyle.switchThumb());
        waiting.setTrackTintList(AppleStyle.switchTrack());
        waiting.setOnCheckedChangeListener((compound,checked)->wait=checked);
        root.addView(waiting,block(10,10));
        TextView note=label(
            "방송이 예약 시각에 열리지 않았을 때 대기하도록 설정할 수 있습니다. 예약한 종료 시각 이후에는 녹화를 시작하지 않습니다.",
            12,AppleStyle.SECONDARY);
        root.addView(note,block(0,12));

        Button add=button("이 일정으로 녹화 예약");
        AppleStyle.accent(add,true);
        add.setOnClickListener(v->{
            try{
                ScheduledRecordingManager.Job job=ScheduledRecordingManager.add(this,
                    chosen.getTimeInMillis(),minutes,repeat,mode,wait);
                Toast.makeText(this,"예약 완료 · "+job.description(),Toast.LENGTH_LONG).show();
                chosen.setTimeInMillis(System.currentTimeMillis()+3600000L);
                chosen.set(Calendar.SECOND,0);
                render();
            }catch(Exception e){
                new AlertDialog.Builder(this).setTitle("예약할 수 없습니다")
                    .setMessage(e.getMessage()).setPositiveButton("확인",null).show();
            }
        });
        root.addView(add,block(1,17));
        Button quick=button("1분 뒤 테스트 예약 · 고급");
        quick.setOnClickListener(v->{
            try{
                ScheduledRecordingManager.Job job=ScheduledRecordingManager.add(this,
                    System.currentTimeMillis()+60000L,5,ScheduledRecordingManager.ONCE,
                    mode,true);
                Toast.makeText(this,"1분 후 예약 테스트 등록",Toast.LENGTH_LONG).show();
                render();
            }catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}
        });
        // Keep diagnostic test reservation available below the actual booking list.


        TextView listTitle=label("등록된 예약",19,AppleStyle.INK);
        listTitle.setTypeface(null,1);
        root.addView(listTitle,block(7,8));
        List<ScheduledRecordingManager.Job> jobs=ScheduledRecordingManager.list(this);
        if(jobs.isEmpty())root.addView(label("아직 예약된 녹화가 없어요.",13,
            AppleStyle.SECONDARY),block(4,12));
        for(ScheduledRecordingManager.Job job:jobs){
            LinearLayout item=new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(10),dp(10),dp(7),dp(10));
            item.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,15));
            long next=ScheduledRecordingManager.nextStart(job,System.currentTimeMillis());
            String when=next>0?stamp(next):"지난 예약";
            TextView entry=label((RecordingService.MODE_AUDIO.equals(job.mode)?"♫ 음성":"● 영상")+
                " · "+when+"\n"+job.durationMinutes+"분 · "+
                (ScheduledRecordingManager.ONCE.equals(job.repeat)?"1회":
                ScheduledRecordingManager.DAILY.equals(job.repeat)?"매일":"매주")+
                (job.waitForLive?" · 방송 시작 대기":""),13,AppleStyle.INK);
            item.addView(entry,new LinearLayout.LayoutParams(0,-2,1));
            Button delete=button("삭제");
            delete.setTextSize(12);
            delete.setOnClickListener(v->new AlertDialog.Builder(this)
                .setTitle("예약 삭제")
                .setMessage(job.description()+"\n이 예약을 삭제할까요?")
                .setNegativeButton("취소",null)
                .setPositiveButton("삭제",(dialog,which)->{
                    ScheduledRecordingManager.delete(this,job.id);
                    render();
                }).show());
            item.addView(delete,new LinearLayout.LayoutParams(dp(67),dp(43)));
            root.addView(item,block(0,8));
        }
        root.addView(quick,block(9,15));
        Button widget=button("홈 화면 위젯 추가");
        widget.setOnClickListener(v->requestWidget());
        root.addView(widget,block(14,7));
        Button battery=button("배터리 제한 설정 확인");
        battery.setOnClickListener(v->{
            try{
                Intent appDetails=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                appDetails.setData(Uri.parse("package:"+getPackageName()));
                startActivity(appDetails);
            }catch(Exception error){
                Toast.makeText(this,"휴대폰 설정에서 앱 배터리 제한을 확인해 주세요",
                    Toast.LENGTH_LONG).show();
            }
        });
        root.addView(battery,block(2,7));
        Button back=button("뒤로 가기");
        back.setOnClickListener(v->LogosNavigation.backOrHome(this));
        root.addView(back,block(2,5));
        root.addView(label("※ Wi-Fi 전용 녹화가 켜져 있으면 모바일 데이터에서 자동 녹화가 시작되지 않습니다. 인터넷·배터리 상태와 방송 서버에 따라 지연될 수 있습니다.",
            12,AppleStyle.SECONDARY),block(7,0));
    }
    private TextView buttonTitle(String title,Runnable click){
        Button b=button(title);
        root.addView(b,block(1,8));
        b.setOnClickListener(v->click.run());
        return b;
    }
    private void updateLabels(){
        if(summary!=null)summary.setText("시작  "+stamp(chosen.getTimeInMillis()));
        if(modeView!=null)modeView.setText("● 녹화 종류: "+
            (RecordingService.MODE_AUDIO.equals(mode)?"M4A 음성만":"MP4 영상"));
        if(durationView!=null)durationView.setText("⏱ 녹화 길이: "+minutes+"분");
        if(repeatView!=null)repeatView.setText("🔁 반복: "+
            (ScheduledRecordingManager.ONCE.equals(repeat)?"1회":
             ScheduledRecordingManager.DAILY.equals(repeat)?"매일":"매주"));
    }
    private void chooseDateTime(){
        final Calendar temp=(Calendar)chosen.clone();
        DatePickerDialog date=new DatePickerDialog(this,(view,y,m,d)->{
            temp.set(Calendar.YEAR,y);temp.set(Calendar.MONTH,m);
            temp.set(Calendar.DAY_OF_MONTH,d);
            TimePickerDialog time=new TimePickerDialog(this,(picker,h,min)->{
                temp.set(Calendar.HOUR_OF_DAY,h);
                temp.set(Calendar.MINUTE,min);
                temp.set(Calendar.SECOND,0);
                temp.set(Calendar.MILLISECOND,0);
                chosen.setTimeInMillis(temp.getTimeInMillis());
                updateLabels();
            },temp.get(Calendar.HOUR_OF_DAY),temp.get(Calendar.MINUTE),true);
            time.show();
        },temp.get(Calendar.YEAR),temp.get(Calendar.MONTH),temp.get(Calendar.DAY_OF_MONTH));
        date.getDatePicker().setMinDate(System.currentTimeMillis()-1000);
        date.show();
    }
    private void chooseMode(){
        new AlertDialog.Builder(this).setTitle("녹화 종류")
            .setSingleChoiceItems(new String[]{"● MP4 영상 녹화","♫ M4A 음성 녹음"},
            RecordingService.MODE_AUDIO.equals(mode)?1:0,(d,index)->{
                mode=index==0?"video":RecordingService.MODE_AUDIO;
                updateLabels();d.dismiss();
            }).setNegativeButton("취소",null).show();
    }
    private void chooseDuration(){
        final int[] values={15,30,60,90,120,180,240,360};
        String[] labels=new String[values.length];
        int selected=4;
        for(int i=0;i<values.length;i++){
            labels[i]=values[i]+"분";
            if(values[i]==minutes)selected=i;
        }
        new AlertDialog.Builder(this).setTitle("녹화 시간")
            .setSingleChoiceItems(labels,selected,(d,index)->{
                minutes=values[index];updateLabels();d.dismiss();
            }).setNegativeButton("취소",null).show();
    }
    private void chooseRepeat(){
        String[] labels={"한 번만","매일 같은 시각","매주 같은 요일"};
        int selected=ScheduledRecordingManager.DAILY.equals(repeat)?1:
            ScheduledRecordingManager.WEEKLY.equals(repeat)?2:0;
        new AlertDialog.Builder(this).setTitle("반복 예약")
            .setSingleChoiceItems(labels,selected,(d,index)->{
                repeat=index==0?ScheduledRecordingManager.ONCE:
                    index==1?ScheduledRecordingManager.DAILY:ScheduledRecordingManager.WEEKLY;
                updateLabels();d.dismiss();
            }).setNegativeButton("취소",null).show();
    }
    private void requestWidget(){
        if(Build.VERSION.SDK_INT>=26){
            try{
                AppWidgetManager mgr=AppWidgetManager.getInstance(this);
                ComponentName widget=new ComponentName(this,ChurchQuickWidget.class);
                if(mgr.isRequestPinAppWidgetSupported()&&mgr.requestPinAppWidget(widget,null,null))
                    return;
            }catch(Exception ignored){}
        }
        new AlertDialog.Builder(this).setTitle("홈 화면 위젯 추가")
            .setMessage("갤럭시 홈 화면의 빈 곳을 길게 누르고 → 위젯 → 연세중앙교회 로고스박스 → 빠른 녹화 위젯을 선택하세요.")
            .setPositiveButton("확인",null).show();
    }
}
