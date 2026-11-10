#!/usr/bin/env python3
"""Generate Android launcher icons by applying a tiny REC mark to the real
ic_launcher image extracted from the exact original user-installed APK.

Never redraw the church emblem or its stripes. The default modified icon
differs only by one red record dot with a white ring.
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw

def main():
    root=Path(sys.argv[1])
    candidates=list(root.glob('res/mipmap*/ic_launcher.png'))
    candidates+=list(root.glob('res/drawable*/ic_launcher.png'))
    if not candidates:
        raise SystemExit('original APK icon ic_launcher.png not found')
    src=max(candidates,key=lambda p:Image.open(p).size[0])
    original=Image.open(src).convert('RGBA')
    side=432
    original=original.resize((side,side),Image.Resampling.LANCZOS)
    output=root/'res'/'drawable-nodpi'
    output.mkdir(exist_ok=True)
    original.save(output/'church_launcher_original.png',optimize=True)

    # Supersample only the small REC symbol for clear edges on Galaxy launchers.
    factor=3
    canvas=original.resize((side*factor,side*factor),Image.Resampling.LANCZOS)
    draw=ImageDraw.Draw(canvas)
    x=int(side*.835*factor)
    y=int(side*.830*factor)
    white_radius=int(side*.077*factor)
    red_radius=int(side*.052*factor)
    draw.ellipse([x-white_radius,y-white_radius,x+white_radius,y+white_radius],
                 fill=(255,255,255,255))
    draw.ellipse([x-red_radius,y-red_radius,x+red_radius,y+red_radius],
                 fill=(255,0,0,255))
    marked=canvas.resize((side,side),Image.Resampling.LANCZOS)
    marked.save(output/'church_launcher_record.png',optimize=True)
    print('LAUNCHER_ICON_BUILT from',str(src),'source',Image.open(src).size,
          'outputs',output/'church_launcher_original.png',
          output/'church_launcher_record.png')

if __name__=='__main__':
    main()
