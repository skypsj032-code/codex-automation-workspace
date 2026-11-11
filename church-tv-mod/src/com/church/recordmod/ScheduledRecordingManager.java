package com.church.recordmod;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Up to 12 date-based, recurring, independently cancellable recording jobs. */
public final class ScheduledRecordingManager {
    private static final String PREFS="church_scheduled_recordings_v1";
    private static final String LIST="jobs";
    private static final String NEXT_ID="next_id";
    public static final String ONCE="once";
    public static final String DAILY="daily";
    public static final String WEEKLY="weekly";
    public static final int MAX_JOBS=12;
    private ScheduledRecordingManager(){}

    public static final class Job {
        public final int id;
        public final long atMillis;
        public final int durationMinutes;
        public final String repeat,mode;
        public final boolean waitForLive;
        Job(int id,long atMillis,int durationMinutes,String repeat,String mode,boolean waitForLive){
            this.id=id;this.atMillis=atMillis;this.durationMinutes=durationMinutes;
            this.repeat=repeat;this.mode=mode;this.waitForLive=waitForLive;
        }
        JSONObject json(){
            JSONObject o=new JSONObject();
            try{
                o.put("id",id);o.put("at",atMillis);o.put("duration",durationMinutes);
                o.put("repeat",repeat);o.put("mode",mode);o.put("wait",waitForLive);
            }catch(Exception ignored){}
            return o;
        }
        public String description(){
            return new SimpleDateFormat("yyyy-MM-dd (E) HH:mm",Locale.KOREA)
                .format(new Date(atMillis))+" · "+durationMinutes+"분 · "+
                (RecordingService.MODE_AUDIO.equals(mode)?"M4A 음성":"MP4 영상")+" · "+
                (DAILY.equals(repeat)?"매일":WEEKLY.equals(repeat)?"매주":"1회");
        }
    }
    private static SharedPreferences prefs(Context c){
        return c.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }
    public static List<Job> list(Context c){
        ArrayList<Job> jobs=new ArrayList<>();
        try{
            JSONArray data=new JSONArray(prefs(c).getString(LIST,"[]"));
            for(int n=0;n<data.length();n++){
                JSONObject o=data.optJSONObject(n);
                if(o==null)continue;
                int id=o.optInt("id",-1);
                long at=o.optLong("at",0);
                int duration=o.optInt("duration",0);
                String repeat=o.optString("repeat",ONCE);
                String mode=o.optString("mode","video");
                if(id<0||at<=0||duration<=0)continue;
                jobs.add(new Job(id,at,duration,repeat,mode,o.optBoolean("wait",true)));
            }
        }catch(Exception ignored){}
        return jobs;
    }
    private static void save(Context c,List<Job> jobs){
        JSONArray arr=new JSONArray();
        for(Job j:jobs)arr.put(j.json());
        prefs(c).edit().putString(LIST,arr.toString()).apply();
    }
    public static Job find(Context c,int id){
        for(Job j:list(c))if(j.id==id)return j;
        return null;
    }
    public static synchronized Job add(Context c,long at,int duration,String repeat,
                                        String mode,boolean wait){
        if(at<=System.currentTimeMillis()+5000)
            throw new IllegalArgumentException("현재 시각 이후로 예약해 주세요.");
        if(duration<5||duration>360)
            throw new IllegalArgumentException("녹화 시간은 5~360분이어야 합니다.");
        if(!ONCE.equals(repeat)&&!DAILY.equals(repeat)&&!WEEKLY.equals(repeat))
            throw new IllegalArgumentException("반복 설정이 잘못됐습니다.");
        if(!"video".equals(mode)&&!RecordingService.MODE_AUDIO.equals(mode))
            throw new IllegalArgumentException("녹화 종류가 잘못됐습니다.");
        List<Job> jobs=list(c);
        if(jobs.size()>=MAX_JOBS)
            throw new IllegalArgumentException("예약은 최대 "+MAX_JOBS+"개까지 가능합니다.");
        int id=prefs(c).getInt(NEXT_ID,0)+1;
        prefs(c).edit().putInt(NEXT_ID,id).apply();
        Job job=new Job(id,at,duration,repeat,mode,wait);
        jobs.add(job);save(c,jobs);
        armNext(c,job,System.currentTimeMillis());
        ChurchQuickWidget.updateAll(c);
        return job;
    }
    public static synchronized void delete(Context c,int id){
        List<Job> jobs=list(c);
        ArrayList<Job> kept=new ArrayList<>();
        for(Job j:jobs)if(j.id!=id)kept.add(j);
        save(c,kept);
        cancel(c,id);
        ChurchQuickWidget.updateAll(c);
    }
    public static long nextStart(Job j,long after){
        if(ONCE.equals(j.repeat))return j.atMillis>after?j.atMillis:-1L;
        Calendar next=Calendar.getInstance();
        next.setTimeInMillis(j.atMillis);
        int unit=DAILY.equals(j.repeat)?Calendar.DAY_OF_YEAR:Calendar.WEEK_OF_YEAR;
        int count=0;
        while(next.getTimeInMillis()<=after && count++<400){
            next.add(unit,1);
        }
        return next.getTimeInMillis()>after?next.getTimeInMillis():-1L;
    }
    private static PendingIntent trigger(Context c,int id,boolean stop,int mode){
        Intent i=new Intent(c,RecordingAlarmReceiver.class);
        i.setAction(stop?RecordingAlarmReceiver.ACTION_STOP:RecordingAlarmReceiver.ACTION_START);
        i.setData(Uri.parse("churchtv://recording-schedule/"+
            id+(stop?"/stop":"/start")));
        i.putExtra("schedule_id",id);
        int flags=mode|PendingIntent.FLAG_UPDATE_CURRENT;
        if(Build.VERSION.SDK_INT>=23)flags|=PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c,(stop?200000:100000)+id,i,flags);
    }
    private static void scheduleAlarm(Context c,long when,PendingIntent p){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(am==null)return;
        if(Build.VERSION.SDK_INT>=23){
            if(Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms()){
                try{am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,p);return;}
                catch(SecurityException ignored){}
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,p);
        }else if(Build.VERSION.SDK_INT>=19){
            am.setExact(AlarmManager.RTC_WAKEUP,when,p);
        }else am.set(AlarmManager.RTC_WAKEUP,when,p);
    }
    public static void armNext(Context c,Job j,long after){
        long next=nextStart(j,after);
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pending=trigger(c,j.id,false,0);
        if(next>0) scheduleAlarm(c,next,pending);
        else if(am!=null)am.cancel(pending);
    }
    static void armStop(Context c,int id,long at){
        if(at>System.currentTimeMillis())
            scheduleAlarm(c,at,trigger(c,id,true,0));
    }
    private static void cancel(Context c,int id){
        AlarmManager manager=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(manager==null)return;
        manager.cancel(trigger(c,id,false,0));
        manager.cancel(trigger(c,id,true,0));
    }
    public static void rescheduleAll(Context c){
        for(Job j:list(c))armNext(c,j,System.currentTimeMillis());
        ChurchQuickWidget.updateAll(c);
    }
    public static boolean exactAvailable(Context c){
        if(Build.VERSION.SDK_INT<31)return true;
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        return am!=null&&am.canScheduleExactAlarms();
    }
    public static void fire(Context context,int id){
        Job j=find(context,id);
        if(j==null)return;
        long now=System.currentTimeMillis();
        // A stale, spoofed, or severely-delayed broadcast must not trigger a
        // recording outside its originally requested window.
        long latestDue=ONCE.equals(j.repeat)?j.atMillis:
             latestOccurrence(j,now);
        if(latestDue<=0||now<latestDue-120000L ||
            now>latestDue+j.durationMinutes*60000L){
            armNext(context,j,now);
            return;
        }
        long stopAt=latestDue+j.durationMinutes*60000L;
        armStop(context,id,stopAt);
        armNext(context,j,now+1000);
        Intent i=new Intent(context,RecordingService.class);
        i.setAction(RecordingService.ACTION_START);
        i.putExtra(RecordingService.EXTRA_MODE,j.mode);
        i.putExtra(RecordingService.EXTRA_RESOLVE_LIVE,true);
        i.putExtra(RecordingService.EXTRA_WAIT_LIVE,j.waitForLive);
        i.putExtra(RecordingService.EXTRA_WAIT_UNTIL,stopAt);
        i.putExtra(RecordingService.EXTRA_SCHEDULE_ID,j.id);
        try{
            if(Build.VERSION.SDK_INT>=26)context.startForegroundService(i);
            else context.startService(i);
        }catch(Exception error){
            android.util.Log.e("ChurchSchedule","Scheduled foreground recording start denied",error);
            ChurchQuickWidget.updateAll(context);
        }
    }
    private static long latestOccurrence(Job j,long now){
        Calendar c=Calendar.getInstance();
        c.setTimeInMillis(j.atMillis);
        int unit=DAILY.equals(j.repeat)?Calendar.DAY_OF_YEAR:Calendar.WEEK_OF_YEAR;
        int count=0;
        while(c.getTimeInMillis()<=now && count++<400)
            c.add(unit,1);
        c.add(unit,-1);
        return c.getTimeInMillis();
    }
    public static void stop(Context context,int scheduleId){
        Intent stop=new Intent(context,RecordingService.class);
        stop.setAction(RecordingService.ACTION_STOP_SCHEDULE);
        stop.putExtra(RecordingService.EXTRA_SCHEDULE_ID,scheduleId);
        try{context.startService(stop);}
        catch(Exception e){android.util.Log.w("ChurchSchedule","Stop action refused",e);}
    }
}
