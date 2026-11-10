#!/usr/bin/env python3
"""Patch an Apktool-decoded copy of Yonsei Church Smart TV v1.0.7.
Personal testing only. It intentionally doesn't bypass DRM or private authentication.
"""
import re
import sys
from pathlib import Path

root=Path(sys.argv[1])
if not root.is_dir(): raise SystemExit('decoded APK folder missing')
activity=root/'smali/yonsei_church/yonsei/tv/view/playback/activity/PlaybackActivity.smali'
fragment=root/'smali/yonsei_church/yonsei/tv/view/playback/fragment/PlaybackVideoFragment.smali'
manifest=root/'AndroidManifest.xml'
for f in (activity,fragment,manifest):
    if not f.is_file(): raise SystemExit('expected input file missing: '+str(f))

s=activity.read_text(encoding='utf8')
match=re.search(r'(?ms)^\.method[^\n]*\bonCreate\(Landroid/os/Bundle;\)V\s*\n.*?^\.end method',s)
if not match: raise SystemExit('Activity.onCreate not found')
method=match.group()
returns=list(re.finditer(r'(?m)^(\s*)return-void\s*$',method))
if not returns: raise SystemExit('Activity.onCreate has no return')
last=returns[-1]
method=method[:last.start()]+'    invoke-static {p0}, Lcom/church/recordmod/NativeHooks;->install(Landroid/app/Activity;)V\n'+method[last.start():]
s=s[:match.start()]+method+s[match.end():]
for m in ('onUserLeaveHint','onPause','onResume','onDestroy'):
    if re.search(r'(?m)^\.method .*\b'+m+r'\(\)V',s):
        raise SystemExit('Unexpected existing lifecycle method: '+m)
s += '''
.method protected onUserLeaveHint()V
    .locals 0
    invoke-super {p0}, Landroid/support/v4/app/FragmentActivity;->onUserLeaveHint()V
    invoke-static {p0}, Lcom/church/recordmod/NativeHooks;->enterAutoPip(Landroid/app/Activity;)V
    return-void
.end method

.method protected onPause()V
    .locals 0
    invoke-super {p0}, Landroid/support/v4/app/FragmentActivity;->onPause()V
    invoke-static {p0}, Lcom/church/recordmod/NativeHooks;->onAppPause(Landroid/app/Activity;)V
    return-void
.end method

.method protected onResume()V
    .locals 0
    invoke-super {p0}, Landroid/support/v4/app/FragmentActivity;->onResume()V
    invoke-static {p0}, Lcom/church/recordmod/NativeHooks;->onAppResume(Landroid/app/Activity;)V
    return-void
.end method

.method protected onDestroy()V
    .locals 0
    invoke-static {p0}, Lcom/church/recordmod/NativeHooks;->onAppDestroy(Landroid/app/Activity;)V
    invoke-super {p0}, Landroid/support/v4/app/FragmentActivity;->onDestroy()V
    return-void
.end method
'''
activity.write_text(s,encoding='utf8')

# Attach a visible settings entry to the main menu and navigation screens.
# Intro only applies the saved display orientation; it is a splash screen.
def add_settings_hook(relative_path, hook,required=False):
    path=root/'smali'/relative_path
    if not path.is_file():
        if required:raise SystemExit('Main-menu Activity missing: '+str(path))
        print('Optional Activity not found:',path)
        return
    body=path.read_text(encoding='utf8')
    found=re.search(r'(?ms)^\\.method[^\\n]*\\bonCreate\\(Landroid/os/Bundle;\\)V\\s*\\n.*?^\\.end method',body)
    if not found:
        if required:raise SystemExit('Main-menu onCreate missing: '+str(path))
        print('No onCreate to hook:',path)
        return
    method=found.group()
    exits=list(re.finditer(r'(?m)^\\s*return-void\\s*

# Live tab auto-wait: call the same official live API every 20 seconds until Y.
live=root/'smali/yonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment.smali'
cbpath=root/'smali/yonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment$1.smali'
if not live.is_file() or not cbpath.is_file():
    raise SystemExit('Live streaming classes not found')
ls=live.read_text(encoding='utf8')
mm=re.search(r'(?ms)^\.method[^\n]*getLiveUrl\(Ljava/lang/String;\)V\s*\n.*?^\.end method',ls)
if not mm:raise SystemExit('getLiveUrl method not found')
lm=mm.group()
loc=re.search(r'(?m)^    \.locals \d+$',lm)
if not loc:raise SystemExit('getLiveUrl local register count not found')
lm=lm[:loc.end()]+'\n    invoke-static {p0, p1}, Lcom/church/recordmod/LiveWaitHooks;->noteRequest(Ljava/lang/Object;Ljava/lang/String;)V'+lm[loc.end():]
ls=ls[:mm.start()]+lm+ls[mm.end():]
live.write_text(ls,encoding='utf8')
cb=cbpath.read_text(encoding='utf8')
inner='Lyonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment$1;'
parent='Lyonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment;'
mark='    :cond_0'
if cb.count(mark)!=1:raise SystemExit('Unexpected live callback branch count')
inject=('    :cond_0\n'
        '    iget-object v0, p0, '+inner+'->this$0:'+parent+'\n'
        '    invoke-static {v0, p1}, Lcom/church/recordmod/LiveWaitHooks;->unavailable(Ljava/lang/Object;Ljava/lang/Object;)Z\n'
        '    move-result v0\n'
        '    if-eqz v0, :live_wait_original_message\n'
        '    goto :goto_0\n'
        '    :live_wait_original_message')
cb=cb.replace(mark,inject,1)
start='    invoke-virtual {p1, p2}, Landroid/app/Activity;->startActivity(Landroid/content/Intent;)V'
if cb.count(start)!=1:raise SystemExit('Live startActivity not found')
available=('    iget-object v0, p0, '+inner+'->this$0:'+parent+'\n'
           '    invoke-static {v0}, Lcom/church/recordmod/LiveWaitHooks;->available(Ljava/lang/Object;)V\n')
cb=cb.replace(start,available+start,1)
cbpath.write_text(cb,encoding='utf8')


s=fragment.read_text(encoding='utf8')
m=re.search(r'(?ms)^\.method[^\n]*\bonPause\(\)V\s*\n.*?^\.end method',s)
if not m: raise SystemExit('Fragment.onPause not found')
old=m.group()
new,num=re.subn(r'(?m)^\s*invoke-virtual\s+\{[^}]+\},\s+Landroid/support/v17/leanback/media/PlaybackTransportControlGlue;->pause\(\)V\s*$',
                  '\n    # MOD PIP: keep original player running',old)
if num != 1: raise SystemExit(f'Expected one explicit pause, found {num}')
s=s[:m.start()]+new+s[m.end():]
fragment.write_text(s,encoding='utf8')

s=manifest.read_text(encoding='utf8')
# Allow portrait and landscape on phone rather than TV-only landscape.
s=s.replace('android:screenOrientation="landscape"','android:screenOrientation="portrait"')
oldpkg='package="yonsei_church.yonsei.tv"'
if s.count(oldpkg)!=1: raise SystemExit('App package differs from expected version')
s=s.replace(oldpkg,'package="yonsei_church.yonsei.tv.mod"',1)
s,count=re.subn(r'android:versionName="[^"]+"','android:versionName="1.0.7-PIP-REC"',s,count=1)
if count!=1: print('Version name is stored in apktool.yml instead of manifest')
s,count=re.subn(r'android:versionCode="\d+"','android:versionCode="10701"',s,count=1)
if count!=1: print('Version code is stored in apktool.yml instead of manifest')
s,count=re.subn(r'(<application\b[^>]*?)android:label="[^"]+"',r'\1android:label="연세중앙교회 녹화판"',s,count=1,flags=re.S)
if count!=1: raise SystemExit('application label not found')
# The launcher activity has its own app label, overriding <application>.
# Change this too so users can distinguish the modified app from the original.
intro_tag = r'<activity\b[^>]*android:name="yonsei_church.yonsei.tv.view.Intro.IntroActivity"[^>]*>'
def replace_intro_label(m):
    tag = m.group()
    updated, n = re.subn(r'android:label="[^"]+"',
                         'android:label="연세중앙교회 녹화판"', tag, count=1)
    if n != 1: raise SystemExit('Intro launcher label not found')
    return updated
s, changed = re.subn(intro_tag, replace_intro_label, s, count=1)
if changed != 1: raise SystemExit('Intro launcher activity not found')

permissions=['ACCESS_NETWORK_STATE','WAKE_LOCK','FOREGROUND_SERVICE','FOREGROUND_SERVICE_MEDIA_PLAYBACK','FOREGROUND_SERVICE_DATA_SYNC','POST_NOTIFICATIONS']
addition='\n'.join('    <uses-permission android:name="android.permission.'+p+'" />' for p in permissions)
if s.count('<application')!=1: raise SystemExit('application tag unexpected')
s=s.replace('<application',addition+'\n    <application',1)
actname='yonsei_church.yonsei.tv.view.playback.activity.PlaybackActivity'
pattern=r'(<activity\b[^>]*android:name="'+re.escape(actname)+r'"[^>]*?)(\s*/?>)'
s,count=re.subn(pattern,lambda m: m.group(1)+' android:supportsPictureInPicture="true" android:resizeableActivity="true" android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation"'+m.group(2),s,count=1)
if count!=1: raise SystemExit('PlaybackActivity manifest entry not found')
services='''
        <service android:name="com.church.recordmod.RecordingService"
                 android:exported="false" android:foregroundServiceType="dataSync" />
        <service android:name="com.church.recordmod.BackgroundAudioService"
                 android:exported="false" android:foregroundServiceType="mediaPlayback" />
'''
services+='''
        <activity android:name="com.church.recordmod.SettingsActivity"
                  android:exported="false"
                  android:screenOrientation="portrait"
                  android:theme="@android:style/Theme.Material.NoActionBar"
                  android:label="설정" />
'''
if s.count('</application>')!=1: raise SystemExit('application closing tag unexpected')
s=s.replace('</application>',services+'    </application>',1)
import xml.etree.ElementTree as ET
ET.fromstring(s)
manifest.write_text(s,encoding='utf8')

# Bump version metadata saved in apktool.yml.
meta=root/'apktool.yml'
y=meta.read_text(encoding='utf8')
y,n=re.subn(r'(?m)^(\s*versionCode:\s*)[^\n]+$',lambda m:m.group(1)+"10730",y,count=1)
if n!=1:raise SystemExit('apktool.yml versionCode not found')
y,n=re.subn(r'(?m)^(\s*versionName:\s*)[^\n]+$',lambda m:m.group(1)+"1.0.7-PORTRAIT-OPTIONS",y,count=1)
if n!=1:raise SystemExit('apktool.yml versionName not found')
meta.write_text(y,encoding='utf8')

print('Patched original Activity, Fragment and Manifest')
,method))
    if not exits:raise SystemExit('onCreate has no return: '+str(path))
    last=exits[-1]
    method=method[:last.start()]+'    invoke-static {p0}, Lcom/church/recordmod/AppSettings;->'+hook+'(Landroid/app/Activity;)V\\n'+method[last.start():]
    body=body[:found.start()]+method+body[found.end():]
    path.write_text(body,encoding='utf8')
    print('Added settings/orientation hook:',path)

add_settings_hook('yonsei_church/yonsei/tv/view/Intro/IntroActivity.smali','base')
add_settings_hook('yonsei_church/yonsei/tv/view/landing/activity/PageAndListRowActivity.smali','menu',True)
add_settings_hook('yonsei_church/yonsei/tv/view/landing/activity/VerticalGridActivity.smali','menu')
add_settings_hook('yonsei_church/yonsei/tv/view/search/activity/SearchActivity.smali','menu')


# Live tab auto-wait: call the same official live API every 20 seconds until Y.
live=root/'smali/yonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment.smali'
cbpath=root/'smali/yonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment$1.smali'
if not live.is_file() or not cbpath.is_file():
    raise SystemExit('Live streaming classes not found')
ls=live.read_text(encoding='utf8')
mm=re.search(r'(?ms)^\.method[^\n]*getLiveUrl\(Ljava/lang/String;\)V\s*\n.*?^\.end method',ls)
if not mm:raise SystemExit('getLiveUrl method not found')
lm=mm.group()
loc=re.search(r'(?m)^    \.locals \d+$',lm)
if not loc:raise SystemExit('getLiveUrl local register count not found')
lm=lm[:loc.end()]+'\n    invoke-static {p0, p1}, Lcom/church/recordmod/LiveWaitHooks;->noteRequest(Ljava/lang/Object;Ljava/lang/String;)V'+lm[loc.end():]
ls=ls[:mm.start()]+lm+ls[mm.end():]
live.write_text(ls,encoding='utf8')
cb=cbpath.read_text(encoding='utf8')
inner='Lyonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment$1;'
parent='Lyonsei_church/yonsei/tv/view/landing/fragment/PageAndListRowFragment$LiveStreamingFragment;'
mark='    :cond_0'
if cb.count(mark)!=1:raise SystemExit('Unexpected live callback branch count')
inject=('    :cond_0\n'
        '    iget-object v0, p0, '+inner+'->this$0:'+parent+'\n'
        '    invoke-static {v0, p1}, Lcom/church/recordmod/LiveWaitHooks;->unavailable(Ljava/lang/Object;Ljava/lang/Object;)Z\n'
        '    move-result v0\n'
        '    if-eqz v0, :live_wait_original_message\n'
        '    goto :goto_0\n'
        '    :live_wait_original_message')
cb=cb.replace(mark,inject,1)
start='    invoke-virtual {p1, p2}, Landroid/app/Activity;->startActivity(Landroid/content/Intent;)V'
if cb.count(start)!=1:raise SystemExit('Live startActivity not found')
available=('    iget-object v0, p0, '+inner+'->this$0:'+parent+'\n'
           '    invoke-static {v0}, Lcom/church/recordmod/LiveWaitHooks;->available(Ljava/lang/Object;)V\n')
cb=cb.replace(start,available+start,1)
cbpath.write_text(cb,encoding='utf8')


s=fragment.read_text(encoding='utf8')
m=re.search(r'(?ms)^\.method[^\n]*\bonPause\(\)V\s*\n.*?^\.end method',s)
if not m: raise SystemExit('Fragment.onPause not found')
old=m.group()
new,num=re.subn(r'(?m)^\s*invoke-virtual\s+\{[^}]+\},\s+Landroid/support/v17/leanback/media/PlaybackTransportControlGlue;->pause\(\)V\s*$',
                  '\n    # MOD PIP: keep original player running',old)
if num != 1: raise SystemExit(f'Expected one explicit pause, found {num}')
s=s[:m.start()]+new+s[m.end():]
fragment.write_text(s,encoding='utf8')

s=manifest.read_text(encoding='utf8')
# Allow portrait and landscape on phone rather than TV-only landscape.
s=s.replace('android:screenOrientation="landscape"','android:screenOrientation="unspecified"')
oldpkg='package="yonsei_church.yonsei.tv"'
if s.count(oldpkg)!=1: raise SystemExit('App package differs from expected version')
s=s.replace(oldpkg,'package="yonsei_church.yonsei.tv.mod"',1)
s,count=re.subn(r'android:versionName="[^"]+"','android:versionName="1.0.7-PIP-REC"',s,count=1)
if count!=1: print('Version name is stored in apktool.yml instead of manifest')
s,count=re.subn(r'android:versionCode="\d+"','android:versionCode="10701"',s,count=1)
if count!=1: print('Version code is stored in apktool.yml instead of manifest')
s,count=re.subn(r'(<application\b[^>]*?)android:label="[^"]+"',r'\1android:label="연세중앙교회 녹화판"',s,count=1,flags=re.S)
if count!=1: raise SystemExit('application label not found')
# The launcher activity has its own app label, overriding <application>.
# Change this too so users can distinguish the modified app from the original.
intro_tag = r'<activity\b[^>]*android:name="yonsei_church.yonsei.tv.view.Intro.IntroActivity"[^>]*>'
def replace_intro_label(m):
    tag = m.group()
    updated, n = re.subn(r'android:label="[^"]+"',
                         'android:label="연세중앙교회 녹화판"', tag, count=1)
    if n != 1: raise SystemExit('Intro launcher label not found')
    return updated
s, changed = re.subn(intro_tag, replace_intro_label, s, count=1)
if changed != 1: raise SystemExit('Intro launcher activity not found')

permissions=['WAKE_LOCK','FOREGROUND_SERVICE','FOREGROUND_SERVICE_MEDIA_PLAYBACK','FOREGROUND_SERVICE_DATA_SYNC','POST_NOTIFICATIONS']
addition='\n'.join('    <uses-permission android:name="android.permission.'+p+'" />' for p in permissions)
if s.count('<application')!=1: raise SystemExit('application tag unexpected')
s=s.replace('<application',addition+'\n    <application',1)
actname='yonsei_church.yonsei.tv.view.playback.activity.PlaybackActivity'
pattern=r'(<activity\b[^>]*android:name="'+re.escape(actname)+r'"[^>]*?)(\s*/?>)'
s,count=re.subn(pattern,lambda m: m.group(1)+' android:supportsPictureInPicture="true" android:resizeableActivity="true" android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation"'+m.group(2),s,count=1)
if count!=1: raise SystemExit('PlaybackActivity manifest entry not found')
services='''
        <service android:name="com.church.recordmod.RecordingService"
                 android:exported="false" android:foregroundServiceType="dataSync" />
        <service android:name="com.church.recordmod.BackgroundAudioService"
                 android:exported="false" android:foregroundServiceType="mediaPlayback" />
'''
if s.count('</application>')!=1: raise SystemExit('application closing tag unexpected')
s=s.replace('</application>',services+'    </application>',1)
import xml.etree.ElementTree as ET
ET.fromstring(s)
manifest.write_text(s,encoding='utf8')

# Bump version metadata saved in apktool.yml.
meta=root/'apktool.yml'
y=meta.read_text(encoding='utf8')
y,n=re.subn(r'(?m)^(\s*versionCode:\s*)[^\n]+$',lambda m:m.group(1)+"10720",y,count=1)
if n!=1:raise SystemExit('apktool.yml versionCode not found')
y,n=re.subn(r'(?m)^(\s*versionName:\s*)[^\n]+$',lambda m:m.group(1)+"1.0.7-MP4-M4A-LIVE",y,count=1)
if n!=1:raise SystemExit('apktool.yml versionName not found')
meta.write_text(y,encoding='utf8')

print('Patched original Activity, Fragment and Manifest')
