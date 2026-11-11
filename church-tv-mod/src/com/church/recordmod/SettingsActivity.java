package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.Toast;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Fully native, phone-friendly settings menu. All options are persisted and
 * read at the point of playback/recording/live/picture-in-picture behaviour.
 */
public class SettingsActivity extends Activity {
    private static final int BG=Color.rgb(18,24,35);
    private static final int CARD=Color.rgb(30,40,55);
    private static final int SUB=Color.rgb(177,192,209);
    private static final int ACCENT=Color.rgb(111,205,255);
    private LinearLayout root;
    private Button widgetLengthButton;

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        AppSettings.applyOrientation(this);
        showMenu();
    }
    @Override public void onResume(){
        super.onResume();
        if(widgetLengthButton!=null)
            widgetLengthButton.setText("⏱ 홈 위젯 녹화시간 · "+
                AppSettings.widgetDurationLabel(AppSettings.widgetDuration(this)));
    }

    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private LinearLayout.LayoutParams full(){return new LinearLayout.LayoutParams(-1,-2);}

    private void showMenu(){
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(18),dp(16),dp(28));
        scroll.addView(root);
        setContentView(scroll);
        TextView heading=makeText("⚙  로고스박스 설정",22,Color.WHITE);
        heading.setTypeface(null,1);
        root.addView(heading,full());
        TextView desc=makeText("모든 변경사항은 자동 저장돼요. 일부 재생 화면 설정은 영상을 다시 열 때 적용됩니다.",12,SUB);
        desc.setPadding(0,dp(8),0,dp(6));
        root.addView(desc,full());

        section("앱 아이콘");
        iconChooser();

        section("화면 · 재생");
        selection("영상 재생 방식","playback_engine",
                new String[]{"휴대폰 전용 플레이어 (권장)","기존 TV용 플레이어"},
                new String[]{"mobile","tv"},
                "기존 TV용은 세로 화면에서 조작이 불편할 수 있습니다.");
        selection("기본 화면 방향","orientation",new String[]{"세로 화면 (기본)","가로 화면","자동 회전"},new String[]{"portrait","landscape","auto"},
                "앱 실행과 영상 재생 화면에 적용됩니다.");
        toggle("홈 버튼 누르면 PIP","pip_home",true,
            "영상 재생 중 홈 제스처/버튼을 누르면 작은 창으로 전환");
        toggle("작은창 버튼 표시","pip_button",true,
            "영상 재생 화면에서 PIP를 수동 실행하는 버튼");
        toggle("화면 꺼짐 음성 재생","background_audio",true,
            "작은창을 사용하지 않거나 화면을 잠그면 오디오 서비스를 이용해 재생");
        toggle("영상 화면 기능 버튼 표시","show_controls",true,
            "녹화·음성 녹음·화면 방향 버튼을 표시합니다. 설정은 홈 메뉴에서도 열 수 있어요.");

        section("⏰ 자동 예약 녹화 · 홈 위젯");
        Button planner=new Button(this);
        planner.setAllCaps(false);
        planner.setText("📅 자동 녹화 예약 관리");
        planner.setTextColor(Color.WHITE);
        planner.setBackgroundColor(Color.rgb(158,0,26));
        planner.setOnClickListener(v->startActivity(
            new android.content.Intent(this,RecordingScheduleActivity.class)));
        root.addView(planner,full());
        Button widgetLength=new Button(this);
        widgetLength.setAllCaps(false);
        widgetLength.setText("⏱ 홈 위젯 녹화시간 · "+AppSettings.widgetDurationLabel(AppSettings.widgetDuration(this)));
        widgetLength.setTextColor(Color.WHITE);
        widgetLength.setBackgroundColor(Color.rgb(54,75,99));
        widgetLength.setOnClickListener(v->startActivity(
            new android.content.Intent(this,WidgetDurationActivity.class)));
        widgetLengthButton=widgetLength;
        root.addView(widgetLength,full());
        TextView widgetWaitNote=makeText(
            "위젯 녹화길이 0분 = 자동 종료 없음. 방송 시작 대기시간은 별도로 설정할 수 있어요.",
            12,SUB);
        root.addView(widgetWaitNote,full());
        toggle("자동 예약 녹화 사용","schedule_enabled",true,
            "꺼두면 등록된 예약을 보관하지만 시간이 되어도 자동 녹화를 시작하지 않습니다.");
        toggle("녹화 알림 자세히 표시","notification_detail",true,
            "알림창에 경과 시간, 저장 용량, 예약 정보 및 바로가기 버튼을 보여 줍니다.");
        if(android.os.Build.VERSION.SDK_INT>=33 &&
           checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=
             android.content.pm.PackageManager.PERMISSION_GRANTED){
            Button permission=new Button(this);
            permission.setAllCaps(false);
            permission.setText("🔔 알림 표시 권한 허용");
            permission.setTextColor(Color.WHITE);
            permission.setOnClickListener(v->
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},4300));
            root.addView(permission,full());
        }
        TextView widgetHint=makeText(
            "위젯은 홈 화면을 길게 누른 뒤 → 위젯 → 연세중앙교회 로고스박스에서 추가하거나 예약 관리 화면에서 바로 추가할 수 있어요.",
            12,SUB);
        widgetHint.setPadding(dp(3),dp(8),dp(3),dp(16));
        root.addView(widgetHint,full());

        section("녹화 · 음성 저장");
        toggle("MP4/TS 영상 녹화 사용","video_record",true,
            "권한이 허용된 비암호화 영상의 녹화 버튼");
        toggle("M4A 음성 녹음 사용","audio_record",true,
            "지원되는 AAC 스트림에서 음성만 추출");
        selection("영상 녹화 파일 형식","video_format",
                new String[]{"MP4 우선 · 변환 불가 시 TS","원본 TS 저장 (HLS)"},new String[]{"mp4","ts"},
                "비호환 스트림은 MP4가 보장되지 않습니다.");
        toggle("다른 앱·화면 잠금 중 녹화","background_record",true,
            "녹화 서비스를 유지합니다. 끄면 재생 화면을 벗어날 때 녹화를 종료합니다.");
        toggle("Wi-Fi에서만 새 녹화 시작","wifi_only",false,
            "켜면 모바일 데이터에서는 녹화를 시작하지 않습니다.");

        section("라이브 방송 자동 입장");
        toggle("방송 시작까지 자동 대기","live_wait",true,
            "라이브 탭을 화면에 열어둔 상태에서 서버 상태를 다시 확인");
        selection("라이브 상태 확인 간격","live_interval",
                new String[]{"10초","20초 (기본)","30초","60초","120초"},
                new String[]{"10","20","30","60","120"},
                "너무 짧은 확인 간격은 방송 서버에 부담을 줄 수 있습니다.");
        selection("라이브 입장 시 자동 녹화","live_auto_record",
                new String[]{"자동 녹화 안 함 (기본)","라이브 영상 녹화","라이브 음성만 녹음"},
                new String[]{"off","video","audio"},
                "방송이 정상적으로 열리고 재생 화면에 진입할 때만 시작");

        section("설정 관리");
        Button reset=new Button(this);
        reset.setText("설정 초기화");
        reset.setAllCaps(false);
        reset.setTextColor(Color.WHITE);
        reset.setBackgroundColor(Color.rgb(66,75,93));
        reset.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("모든 설정 초기화")
            .setMessage("세로모드와 기본 재생·녹화 설정으로 되돌릴까요?")
            .setNegativeButton("취소",null)
            .setPositiveButton("초기화",(dialog,which)->{
                AppSettings.prefs(this).edit().clear().apply();
                ScheduledRecordingManager.rescheduleAll(this);
                ChurchQuickWidget.updateAll(this);
                LauncherIconManager.ensure(this);
                AppSettings.applyOrientation(this);
                showMenu();
            }).show());
        root.addView(reset,full());
        TextView foot=makeText(
            "※ 녹화는 비암호화 영상만 지원하며 DRM/접근 제한은 우회하지 않습니다. "+
            "정해진 시간에 앱을 자동으로 실행하는 기능은 포함되지 않습니다. "+
            "백그라운드 녹화 중에도 알림창에서 중지할 수 있습니다.",11,SUB);
        foot.setPadding(0,dp(18),0,0);
        root.addView(foot,full());
        Button close=new Button(this);
        close.setAllCaps(false);
        close.setText("← 영상/메뉴로 돌아가기");
        close.setOnClickListener(v->finish());
        root.addView(close,full());
    }
    /**
     * Launcher icon selector: each row is a real Android activity-alias switch,
     * not an in-app preview-only preference.
     */
    private void iconChooser(){
        TextView explanation=makeText(
            "홈 화면 앱 아이콘을 선택하세요. 선택하면 자동 저장되며, 삼성 홈 화면에 반영되기까지 잠시 걸릴 수 있어요.",
            12,SUB);
        explanation.setPadding(dp(2),0,dp(2),dp(10));
        root.addView(explanation,full());
        String chosen=LauncherIconManager.selected(this);
        LinearLayout pair=new LinearLayout(this);
        pair.setOrientation(LinearLayout.HORIZONTAL);
        for(final String id:new String[]{LauncherIconManager.RECORD,LauncherIconManager.ORIGINAL}){
            boolean selected=id.equals(chosen);
            LinearLayout card=new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER);
            card.setBackgroundColor(selected?Color.rgb(30,80,107):CARD);
            card.setPadding(dp(8),dp(8),dp(8),dp(10));
            ImageView preview=new ImageView(this);
            String asset=LauncherIconManager.RECORD.equals(id)?
                "church_launcher_record":"church_launcher_original";
            int resource=getResources().getIdentifier(asset,"drawable",getPackageName());
            if(resource!=0)preview.setImageResource(resource);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            card.addView(preview,new LinearLayout.LayoutParams(dp(78),dp(78)));
            TextView label=makeText(LauncherIconManager.RECORD.equals(id)?
                "● 녹화 표시 (기본)":"원본 스타일",12,Color.WHITE);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0,dp(7),0,0);
            card.addView(label,new LinearLayout.LayoutParams(-1,-2));
            if(selected){
                TextView check=makeText("✓ 사용 중",12,ACCENT);
                check.setGravity(Gravity.CENTER);
                card.addView(check,new LinearLayout.LayoutParams(-1,-2));
            }
            LinearLayout.LayoutParams width=new LinearLayout.LayoutParams(0,dp(145),1);
            width.leftMargin=dp(4);width.rightMargin=dp(4);
            pair.addView(card,width);
            View.OnClickListener switcher=v->{
                android.util.Log.i("ChurchIcon","ICON_UI_CLICK "+id);
                if(LauncherIconManager.choose(this,id)){
                    Toast.makeText(this,"홈 화면 앱 아이콘을 변경했어요",Toast.LENGTH_SHORT).show();
                    showMenu();
                }else{
                    Toast.makeText(this,"아이콘 변경이 실패했어요. 홈 화면 설정을 확인해 주세요.",
                        Toast.LENGTH_LONG).show();
                }
            };
            card.setOnClickListener(switcher);
            preview.setOnClickListener(switcher);
            label.setOnClickListener(switcher);
        }
        root.addView(pair,full());
    }

    private TextView makeText(String value,int size,int color){
        TextView t=new TextView(this);
        t.setText(value);t.setTextColor(color);t.setTextSize(size);
        return t;
    }
    private void section(String label){
        TextView title=makeText(label,16,ACCENT);
        title.setTypeface(null,1);
        title.setPadding(dp(2),dp(23),0,dp(10));
        root.addView(title,full());
    }
    private void toggle(String label,String key,boolean def,String description){
        LinearLayout card=new LinearLayout(this);
        card.setBackgroundColor(CARD);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12),dp(9),dp(12),dp(10));
        LinearLayout head=new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setOrientation(LinearLayout.HORIZONTAL);
        TextView title=makeText(label,14,Color.WHITE);
        title.setTypeface(null,1);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=new Switch(this);
        sw.setContentDescription(label);
        sw.setChecked(AppSettings.prefs(this).getBoolean(key,def));
        sw.setOnCheckedChangeListener((CompoundButton v,boolean checked)->{
            AppSettings.prefs(this).edit().putBoolean(key,checked).apply();
            if(AppSettings.LIVE_WAIT.equals(key)&&!checked)LiveWaitHooks.cancel();
            if(AppSettings.SCHEDULE_ENABLED.equals(key))ScheduledRecordingManager.rescheduleAll(this);
        });
        head.addView(sw);
        card.addView(head,full());
        TextView detail=makeText(description,11,SUB);
        detail.setPadding(0,dp(3),0,0);
        card.addView(detail,full());
        LinearLayout.LayoutParams margin=full();
        margin.bottomMargin=dp(7);
        root.addView(card,margin);
        card.setOnClickListener(v->sw.setChecked(!sw.isChecked()));
    }

    private void selection(String label,String key,String[] choices,
                           String[] values,String detail){
        LinearLayout card=new LinearLayout(this);
        card.setBackgroundColor(CARD);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12),dp(12),dp(12),dp(12));
        TextView title=makeText(label,14,Color.WHITE);
        title.setTypeface(null,1);
        card.addView(title,full());
        String defaultValue=defaultOption(key);
        TextView current=makeText("선택: "+labelFor(key,choices,values),13,ACCENT);
        current.setPadding(0,dp(6),0,dp(4));
        card.addView(current,full());
        card.addView(makeText(detail,11,SUB),full());
        card.setOnClickListener(v->{
            String saved=AppSettings.get(this,key,defaultValue);
            int selected=0;
            for(int i=0;i<values.length;i++)if(values[i].equals(saved)){selected=i;break;}
            new AlertDialog.Builder(this)
                .setTitle(label)
                .setSingleChoiceItems(choices,selected,(dialog,index)->{
                    AppSettings.prefs(this).edit().putString(key,values[index]).apply();
                    current.setText("선택: "+choices[index]);
                    dialog.dismiss();
                    if(AppSettings.ORIENTATION.equals(key)){
                        AppSettings.applyOrientation(this);
                    }
                }).setNegativeButton("취소",null).show();
        });
        LinearLayout.LayoutParams margin=full();
        margin.bottomMargin=dp(7);
        root.addView(card,margin);
    }
    private static String defaultOption(String key) {
        if(AppSettings.ORIENTATION.equals(key))return "portrait";
        if(AppSettings.LIVE_INTERVAL.equals(key))return "20";
        if(AppSettings.VIDEO_FORMAT.equals(key))return "mp4";
        return "off";
    }
    private String labelFor(String key,String[] choices,String[] values) {
        String saved=AppSettings.get(this,key,defaultOption(key));
        for(int i=0;i<values.length;i++)if(values[i].equals(saved))return choices[i];
        return choices[0];
    }
}
