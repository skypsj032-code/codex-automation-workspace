#!/usr/bin/env python3
"""Fail when captured app content vanishes during primary-tab navigation."""
from pathlib import Path
import sys
from PIL import Image

frames = sorted(Path(sys.argv[1]).glob("frame-*.png"))
if len(frames) < 6:
    raise SystemExit(f"Too few screenshots: {len(frames)}")
failed = []
for path in frames:
    image = Image.open(path).convert("RGB")
    width, height = image.size
    body = image.crop((int(width*.05), int(height*.125),
                       int(width*.95), int(height*.65))).convert("L")
    visible = sum(body.histogram()[:180])
    if visible < 200:
        failed.append((path.name, visible))
if failed:
    for name, visible in failed:
        print(f"FAIL blank content: {name}, visible_dark_pixels={visible}")
    raise SystemExit(1)
print(f"PASS: content remains visible in all {len(frames)} captured frames")
