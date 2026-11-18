package com.church.recordmod;
import android.app.Activity;import android.content.Intent;import android.net.Uri;
public final class NotebookShareJvmTest {
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 public static void main(String[] args){
  Activity activity=new Activity();Uri media=Uri.parse("content://example/audio/123");
  check(NotebookShare.tryShareAudio(activity,media,"audio/mp4","말씀.m4a"),"available NotebookLM accepts the handoff");
  Intent send=activity.launched;
  check(Intent.ACTION_SEND.equals(send.action)&&"com.google.android.apps.labs.language.tailwind".equals(send.packageName),"send to the official Google app");
  check("audio/mp4".equals(send.mime)&&send.extras.get(Intent.EXTRA_STREAM)==media,"audio URI and MIME reach the receiver");
  check((send.flags&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0&&send.clip.uri==media,"receiver can read the shared content URI");
  activity.cannotLaunch=true;
  check(!NotebookShare.tryShareAudio(activity,media,"audio/mp4","말씀.m4a"),"missing receiver is reported for manual fallback");
  Intent screen=NotebookShare.mediaIntent(activity,media,"video/mp4","녹화.mp4");
  check(screen.target==NotebookShareActivity.class&&screen.data==media&&screen.clip.uri==media,
      "player hands the selected video to the preparation screen");
  Intent selection=NotebookShare.mediaData(activity,media,"audio/mp4","녹음.m4a");
  check(selection.target==null&&selection.data==media&&selection.clip.uri==media
          &&(selection.flags&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0
          &&"녹음.m4a".equals(selection.extras.get("notebook_media_name")),
      "library selection returns readable media to its caller");
  System.out.println("NOTEBOOK_SHARE_INTENT_SIMULATION_PASS");
 }
}
