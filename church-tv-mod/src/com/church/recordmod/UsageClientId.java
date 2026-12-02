package com.church.recordmod;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.UUID;

/** Reuses the same anonymous install UUID as search trends (7-day rotation). */
final class UsageClientId {
    private static final String INSTALL="video_trend_install";
    private static final String ISSUED="video_trend_install_issued";

    private UsageClientId(){}

    static String resolve(Context context){
        SharedPreferences prefs=AppSettings.prefs(context);
        String token=prefs.getString(INSTALL,"");
        long now=System.currentTimeMillis(),age=now-prefs.getLong(ISSUED,0);
        if(token.isEmpty()||age<0||age>=7L*24*60*60*1000){
            token=UUID.randomUUID().toString();
            prefs.edit().putString(INSTALL,token).putLong(ISSUED,now).apply();
        }
        return token;
    }
}