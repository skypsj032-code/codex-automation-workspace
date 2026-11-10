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
    invoke-static {p0}, Lcom/church/recordmod/NativeHooks;->enterPip(Landroid/app/Activity;)V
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
# Allow device auto rotation. Manual portrait/landscape toggle is in NativeHooks.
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
# Bump the generated APK version (this source stores it in apktool.yml).
meta=root/'apktool.yml'
y=meta.read_text(encoding='utf8')
y,n=re.subn(r'(?m)^(\s*versionCode:\s*)[^\n]+
print('Patched original Activity, Fragment and Manifest')
,lambda m:m.group(1)+"'10720'",y,count=1)
if n!=1:raise SystemExit('apktool.yml versionCode not found')
y,n=re.subn(r'(?m)^(\s*versionName:\s*)[^\n]+
print('Patched original Activity, Fragment and Manifest')
,lambda m:m.group(1)+"'1.0.7-MP4-M4A-LIVE'",y,count=1)
if n!=1:raise SystemExit('apktool.yml versionName not found')
meta.write_text(y,encoding='utf8')
print('Patched original Activity, Fragment and Manifest')
