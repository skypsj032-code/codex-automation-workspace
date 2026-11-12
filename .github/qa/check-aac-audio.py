#!/usr/bin/env python3
"""Check synthetic fixture packets and actual decoded PCM, not just tracks."""
import array
import json
import subprocess
import sys

path, expected = sys.argv[1:]
p = subprocess.run(['ffprobe','-v','error','-select_streams','a:0',
    '-show_entries','packet=pos,size','-of','json',path],check=True,capture_output=True)
packets=json.loads(p.stdout)['packets']
assert packets, 'no audio packets'
with open(path,'rb') as f:
    pos=int(packets[0]['pos']); size=int(packets[0]['size'])
    f.seek(pos); data=f.read(size)
def count_adts(buf):
    pos=count=0
    while pos<len(buf):
        if len(buf)-pos<7 or buf[pos]!=255 or buf[pos+1]&0xf6!=0xf0:return 0
        header=7 if buf[pos+1]&1 else 9
        length=((buf[pos+3]&3)<<11)|(buf[pos+4]<<3)|(buf[pos+5]>>5)
        if length<=header or pos+length>len(buf):return 0
        pos+=length;count+=1
    return count
units=count_adts(data)
if expected=='legacy':assert units>1, f'fixture must reproduce grouped ADTS, got {units}'
else:assert units==0, f'ADTS framing must not be muxed into MP4 packets: {units}'
p=subprocess.run(['ffmpeg','-v','error','-xerror','-i',path,'-map','0:a:0',
    '-t','5','-ac','1','-f','s16le','-'],check=True,capture_output=True)
pcm=array.array('h');pcm.frombytes(p.stdout)
assert len(pcm)>10000, f'only {len(pcm)} samples decoded'
assert max(map(abs,pcm))>200, 'decoded PCM is silent'
print('AAC_PCM_CHECK_PASS',expected,'adts_units',units,'samples',len(pcm),'peak',max(map(abs,pcm)))
