package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Settings destination for tapping the home widget's "⏱ recording length".
 * A recording length of zero has no app-defined automatic stop. Waiting for
 * the live program is an unrelated, separately configured interval.
 */
public final class WidgetDurationActivity extends Activity {
    private boolean renderedDark;

    private EditText durationInput;
    private EditText waitInput;

    private int dp(int n){
        return (int)(n*getResources().getDisplayMetrics().density+0.5f);
    }
    private TextView label(String message,int size,int color){
        TextView t=new TextView(this);
        t.setText(message);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }
    private Button action(String name){
        return AppleStyle.button(this,name,false);
    }
    private LinearLayout vertical(){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout.LayoutParams margins(int top,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);p.bottomMargin=dp(bottom);
        return p;
    }
    private EditText integerInput(int current,String hint){
        EditText field=new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
        field.setTextColor(AppleStyle.INK);
        field.setHintTextColor(AppleStyle.SECONDARY);
        field.setSelectAllOnFocus(true);
        field.setText(String.valueOf(current));
        field.setHint(hint);
        field.setPadding(dp(14),dp(6),dp(14),dp(6));
        field.setBackground(AppleStyle.bordered(this,AppleStyle.SURFACE,12));
        return field;
    }

    @Override public void onBackPressed(){
        LogosNavigation.backOrHome(this);
    }
    @Override public void onCreate(Bundle state){
        renderedDark=AppleStyle.prepare(this);
        super.onCreate(state);
        AppSettings.applyOrientation(this);
        AppleStyle.window(this);
        showEditor();
        if(state!=null){
            if(state.containsKey("theme_widget_duration"))
                durationInput.setText(state.getString("theme_widget_duration",""));
            if(state.containsKey("theme_widget_wait"))
                waitInput.setText(state.getString("theme_widget_wait",""));
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(durationInput!=null)out.putString("theme_widget_duration",durationInput.getText().toString());
        if(waitInput!=null)out.putString("theme_widget_wait",waitInput.getText().toString());
        super.onSaveInstanceState(out);
    }

    private void showEditor(){
        ScrollView sc=new ScrollView(this);
        sc.setFillViewport(true);
        sc.setBackgroundColor(AppleStyle.CANVAS);
        LinearLayout root=vertical();
        root.setPadding(dp(18),dp(20),dp(18),dp(30));
        sc.addView(root);
        setContentView(sc);
        Button backTop=action("‹ 뒤로");
        backTop.setOnClickListener(v->LogosNavigation.backOrHome(this));
        root.addView(backTop,margins(0,17));
        TextView heading=label("위젯 녹화 설정",23,AppleStyle.INK);
        heading.setTypeface(null,1);
        root.addView(heading,margins(0,9));
        TextView intro=label(
            "위젯의 ● 라이브 녹화 또는 ♫ 라이브 녹음을 누르면 현재 방송을 녹화합니다. 방송이 없으면 녹화할 수 없어요.",
            14,AppleStyle.SECONDARY);
        root.addView(intro,margins(0,15));

        TextView title=label("실제 녹화 길이 (분)",17,AppleStyle.INK);
        title.setTypeface(null,1);
        root.addView(title,margins(4,6));
        durationInput=integerInput(AppSettings.widgetDuration(this),"0 = 무제한");
        root.addView(durationInput,margins(0,7));
        TextView hint=label(
            "0분 = 자동 종료 없음. 알림창이나 위젯에서 직접 ■ 중지할 때까지 계속 녹화합니다.\n"+
            "1~10080분은 설정한 길이에 맞춰 자동 저장합니다. 길이는 방송이 열린 후부터 계산합니다.",
            12,AppleStyle.SECONDARY);
        root.addView(hint,margins(2,8));

        Button presets=action("녹화 시간 빠른 선택  ›");
        presets.setTextSize(12);
        presets.setOnClickListener(v->{
            int[] minutes={0,30,60,120,180,360,720,1440};
            String[] names={"0분 · 계속 녹화","30분","1시간","2시간","3시간","6시간","12시간","24시간"};
            int selected=0;
            try{
                selected=java.util.Arrays.binarySearch(minutes,AppSettings.widgetDuration(this));
                if(selected<0)selected=0;
            }catch(Exception ignored){}
            new AlertDialog.Builder(this).setTitle("녹화 길이 빠른 선택")
                .setSingleChoiceItems(names,selected,(dialog,index)->{
                    durationInput.setText(String.valueOf(minutes[index]));
                    dialog.dismiss();
                }).setNegativeButton("취소",null).show();
        });
        root.addView(presets,margins(0,16));

        TextView waiting=label("방송이 시작되기를 기다리는 시간 (분)",17,AppleStyle.INK);
        waiting.setTypeface(null,1);
        root.addView(waiting,margins(4,7));
        waitInput=integerInput(AppSettings.widgetWaitMinutes(this),"0 = 즉시 확인만");
        root.addView(waitInput,margins(0,8));
        TextView waitDesc=label(
            "방송을 아직 열지 않았다면 이 시간 동안 서버 상태를 확인합니다. "+
            "0분은 즉시 한 번만 확인하며, 이 시간은 녹화 길이에 포함되지 않습니다.\n"+
            "최대 120분까지 설정할 수 있습니다.",
            12,AppleStyle.SECONDARY);
        root.addView(waitDesc,margins(0,16));

        TextView currently=label(
            "현재 위젯: "+AppSettings.widgetDurationLabel(AppSettings.widgetDuration(this))+
            " 녹화 · 방송 시작 대기 "+AppSettings.widgetWaitMinutes(this)+"분",
            13,AppleStyle.ACCENT);
        root.addView(currently,margins(0,12));
        if(RecordingService.activeNow){
            root.addView(label(
                "현재 녹화는 진행 중입니다. 이 화면에서 변경한 길이는 다음 녹화부터 적용돼요.",
                12,AppleStyle.ACCENT),margins(0,12));
        }

        Button save=action("위젯 설정 저장");
        AppleStyle.accent(save,true);
        save.setOnClickListener(v->save());
        root.addView(save,margins(3,11));
        Button back=action("뒤로 가기");
        back.setOnClickListener(v->LogosNavigation.backOrHome(this));
        root.addView(back,margins(0,10));
        root.addView(label(
            "※ 무제한 녹화도 인터넷, 방송 서버, 휴대폰 용량·배터리·안드로이드 정책에 따라 중단될 수 있어요. "+
            "시스템을 우회하거나 파일 손실을 완전히 방지하지는 않습니다.",
            12,AppleStyle.SECONDARY),margins(8,0));
    }

    private int parse(EditText field,int min,int max,String name){
        String raw=field.getText().toString().trim();
        if(raw.isEmpty())throw new IllegalArgumentException(name+"을(를) 입력해 주세요");
        try{
            int value=Integer.parseInt(raw);
            if(value<min||value>max)throw new NumberFormatException();
            return value;
        }catch(NumberFormatException error){
            throw new IllegalArgumentException(name+"은(는) "+min+"~"+max+"분으로 설정해 주세요");
        }
    }
    private void save(){
        try{
            int duration=parse(durationInput,0,AppSettings.MAX_WIDGET_DURATION_MINUTES,"녹화 길이");
            int waiting=parse(waitInput,0,120,"방송 시작 대기");
            AppSettings.saveWidgetDuration(this,duration);
            AppSettings.saveWidgetWaitMinutes(this,waiting);
            ChurchQuickWidget.updateAll(this);
            Toast.makeText(this,
                "위젯 설정 저장: "+AppSettings.widgetDurationLabel(duration)+
                " · 라이브 대기 "+waiting+"분",Toast.LENGTH_LONG).show();
            LogosNavigation.backOrHome(this);
        }catch(Exception error){
            new AlertDialog.Builder(this).setTitle("설정 오류")
                .setMessage(error.getMessage()).setPositiveButton("확인",null).show();
        }
    }
}
