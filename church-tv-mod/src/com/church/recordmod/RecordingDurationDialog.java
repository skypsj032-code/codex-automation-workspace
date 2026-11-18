package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

final class RecordingDurationDialog {
    interface Selection { void set(int minutes); }

    static void show(Activity activity,String title,int current,boolean manual,Selection selection){
        EditText field=new EditText(activity);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setHint("예: 75");
        field.setContentDescription("시간 입력 (분)");
        if(current>0)field.setText(String.valueOf(current));
        field.setSelectAllOnFocus(true);
        LinearLayout inset=new LinearLayout(activity);
        int gap=AppleStyle.dp(activity,24);
        inset.setPadding(gap,0,gap,0);
        inset.addView(field,new LinearLayout.LayoutParams(-1,-2));
        String hint=manual?"다음 녹음부터 이 시간이 지나면 저장해요. 원하는 분 수를 입력해 주세요.":
            "자동으로 저장할 시간을 분 단위로 입력해 주세요.";
        AlertDialog.Builder builder=new AlertDialog.Builder(activity).setTitle(title)
            .setMessage(hint)
            .setView(inset).setNegativeButton("취소",null).setPositiveButton("적용",null);
        if(manual)builder.setNeutralButton("직접 중지",(d,w)->selection.set(0));
        AlertDialog dialog=builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                int minutes=Integer.parseInt(field.getText().toString().trim());
                if(minutes<1)throw new NumberFormatException();
                selection.set(minutes);
                dialog.dismiss();
            }catch(NumberFormatException e){field.setError("1 이상의 분 수를 입력해 주세요.");}
        });
    }

    static Button audioSetting(Activity activity){
        Button button=AppleStyle.button(activity,"",false);
        updateAudioSetting(button);
        button.setOnClickListener(v->show(activity,"바로 녹음 길이",AppSettings.audioDuration(activity),true,minutes->{
            AppSettings.prefs(activity).edit().putInt(AppSettings.AUDIO_DURATION_MINUTES,minutes).apply();
            updateAudioSetting(button);
        }));
        return button;
    }
    static void updateAudioSetting(Button button){
        int minutes=AppSettings.audioDuration(button.getContext());
        button.setText("녹음 길이 · "+(minutes==0?"직접 중지":AppSettings.widgetDurationLabel(minutes)));
    }
}
