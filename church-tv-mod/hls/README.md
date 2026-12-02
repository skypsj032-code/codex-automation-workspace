# QA HLS sample for `qa_pip_notification.sh`

The PiP/notification QA script starts a local server:

```bash
python3 church-tv-mod/qa6_continuous_stream.py --sample hls/sample.ts --port 8765
```

`qa6_continuous_stream.py` requires a **binary MPEG-TS** file (first byte `0x47`). The repo does not ship `hls/sample.ts` (binary).

## Prepare `hls/sample.ts` on the laptop

From `church-tv-mod/`:

```bash
mkdir -p hls
# Any short H.264/AAC clip; 2–10 seconds is enough for QA.
ffmpeg -f lavfi -i testsrc=duration=6:size=640x360:rate=30 \
  -f lavfi -i sine=frequency=440:duration=6 \
  -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest -f mpegts hls/sample.ts
```

Verify:

```bash
python3 -c "d=open('hls/sample.ts','rb').read(1); assert d and d[0]==0x47"
```

Then run `church-tv-mod/qa_pip_notification.sh` from the repo root (with the built APK under `qa-apk/` and an emulator).

On the **emulator**, the script passes `http://10.0.2.2:8765/live.m3u8` to the app (host loopback). `adb reverse` is still attempted but is not required when `10.0.2.2` works.

The app allows cleartext HTTP only for `10.0.2.2` / `127.0.0.1` / `localhost` in `logos_network_security.xml` so local QA streams can play; other hosts stay HTTPS-only.

If the stream is missing, the player shows **MediaPlayer Error (1,-1004)** and **`SESSION_READY player prepared`** never appears — that is a test-harness failure, not necessarily an app defect.