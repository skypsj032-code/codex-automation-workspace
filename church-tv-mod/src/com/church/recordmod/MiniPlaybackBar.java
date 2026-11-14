package com.church.recordmod;

import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Home's small video uses the same foreground player, never a second stream. */
final class MiniPlaybackBar extends LinearLayout {
    private final MobileHomeActivity home;
    private final FrameLayout videoHost;
    private final LinearLayout info;
    private final TextView title,subtitle,audioSymbol;
    private final Button toggle,close;
    private PersistentVideoSurface surface;
    private boolean pip;
    MiniPlaybackBar(MobileHomeActivity activity){
        super(activity);home=activity;
        setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(12),dp(7),dp(12),dp(7));setBackgroundColor(AppleStyle.SURFACE);
        setElevation(dp(7));setContentDescription("재생 중인 영상 미니 플레이어");
        videoHost=new FrameLayout(activity);videoHost.setBackgroundColor(Color.BLACK);
        audioSymbol=AppleStyle.label(activity,"♫",26,AppleStyle.INK,true);
        audioSymbol.setGravity(Gravity.CENTER);audioSymbol.setBackgroundColor(AppleStyle.CANVAS);
        audioSymbol.setContentDescription("듣기 모드 재생 화면 열기");audioSymbol.setVisibility(GONE);
        videoHost.addView(audioSymbol,new FrameLayout.LayoutParams(-1,-1));
        addView(videoHost,new LayoutParams(dp(96),dp(54)));
        info=new LinearLayout(activity);info.setOrientation(VERTICAL);
        info.setPadding(dp(10),0,dp(5),0);info.setGravity(Gravity.CENTER_VERTICAL);
        title=AppleStyle.label(activity,"재생 중인 영상",13,AppleStyle.INK,true);
        title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);
        subtitle=AppleStyle.label(activity,"재생 화면 열기",11,AppleStyle.SECONDARY,false);
        info.addView(title);info.addView(subtitle);
        addView(info,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1));
        info.setContentDescription("재생 화면 열기");
        info.setOnClickListener(v->home.openCurrentPlayback());
        videoHost.setOnClickListener(v->home.openCurrentPlayback());
        toggle=AppleStyle.button(activity,"Ⅱ",false);toggle.setTextSize(16);
        toggle.setOnClickListener(v->{
            PlaybackSessionService s=PlaybackSessionService.get();
            if(s!=null){if(s.isPlaying())s.userPause();else s.userResume();}
            refresh();home.refreshMiniPipParams();
        });
        addView(toggle,new LayoutParams(dp(48),dp(48)));
        close=AppleStyle.button(activity,"×",false);close.setTextSize(20);
        close.setContentDescription("미니 플레이어 닫고 재생 종료");
        close.setOnClickListener(v->{
            PlaybackSessionService.command(home,PlaybackSessionService.ACTION_STOP);
            releaseSurface();setVisibility(GONE);home.refreshMiniPipParams();
        });
        LayoutParams x=new LayoutParams(dp(48),dp(48));x.leftMargin=dp(4);addView(close,x);
        setVisibility(GONE);
    }
    private int dp(float n){return AppleStyle.dp(home,n);}
    void refresh(){
        PlaybackSessionService session=PlaybackSessionService.get();
        boolean active=session!=null&&PlaybackSessionService.hasSession()&&!MobilePlayerActivity.hasActivePip();
        if(!active){releaseSurface();setVisibility(GONE);return;}
        setVisibility(VISIBLE);
        title.setText(session.getTitle());
        String position=session.isLive()?"실시간":clock(session.getPosition());
        subtitle.setText(session.isListeningMode()?"듣기 모드 · "+position:
            session.isPlaying()?position:"일시정지 · "+position);
        toggle.setText(session.isPlaying()?"Ⅱ":"▶");
        toggle.setContentDescription(session.isPlaying()?"일시정지":"재생");
        if(session.isListeningMode()){
            releaseSurface();
            audioSymbol.setVisibility(VISIBLE);
        }else if(surface==null){
            audioSymbol.setVisibility(GONE);
            surface=new PersistentVideoSurface(home);
            surface.setContentDescription("재생 중인 영상 화면");
            surface.setOnClickListener(v->home.openCurrentPlayback());
            videoHost.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        }
    }
    private String clock(int ms){
        long seconds=Math.max(0,ms)/1000L;
        return String.format(java.util.Locale.US,"%02d:%02d",seconds/60,seconds%60);
    }
    void releaseSurface(){
        if(surface!=null){
            surface.disposeSurface();videoHost.removeView(surface);surface=null;
        }
    }
    View videoView(){return surface==null?videoHost:surface;}
    void setPipLayout(boolean enabled){
        pip=enabled;
        info.setVisibility(enabled?GONE:VISIBLE);toggle.setVisibility(enabled?GONE:VISIBLE);
        close.setVisibility(enabled?GONE:VISIBLE);
        setPadding(enabled?0:dp(12),enabled?0:dp(7),enabled?0:dp(12),enabled?0:dp(7));
        setBackgroundColor(enabled?Color.BLACK:AppleStyle.SURFACE);
        videoHost.setLayoutParams(new LayoutParams(enabled?-1:dp(96),enabled?-1:dp(54)));
    }
}
