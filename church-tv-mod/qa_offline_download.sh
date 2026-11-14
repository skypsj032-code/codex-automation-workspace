#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/media"
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java com.sun.tools.javac.Main); fi
"${compiler[@]}" --add-modules jdk.httpserver -encoding UTF-8 -d "$tmp/classes" \
  "$root/src/com/church/recordmod/OfflineTransfer.java" \
  "$root/src/com/church/recordmod/MergedSermons.java" \
  "$root/src/com/church/recordmod/ArchivePageOrder.java" \
  "$root/src/com/church/recordmod/SermonResults.java" \
  "$root/src/com/church/recordmod/SermonTopics.java" \
  "$root/src/com/church/recordmod/SermonPublisher.java" \
  "$root/src/com/church/recordmod/PublisherCatalog.java" \
  "$root/src/com/church/recordmod/OfflineIdentity.java" \
  "$root/src/com/church/recordmod/NotebookPolicy.java" \
  "$root/src/com/church/recordmod/SermonCatalog.java" \
  "$root/src/com/church/recordmod/SermonCatalogSync.java" \
  "$root/src/com/church/recordmod/SermonPageCache.java" \
  "$root/src/com/church/recordmod/YbsCatalog.java" \
  "$root/src/com/church/recordmod/OfflineQueue.java" \
  "$root/tests/OfflineTransferTest.java" "$root/tests/OfflineTransferSmoke.java" \
  "$root/tests/MergedSermonsTest.java" "$root/tests/MergedSermonsLatencyTest.java" "$root/tests/SermonResultsTest.java" \
  "$root/tests/MergedSermonsParallelTest.java" "$root/tests/SermonPageCacheTest.java" "$root/tests/YbsCatalogTest.java" \
  "$root/tests/SermonResultsScaleTest.java" "$root/tests/ArchivePageOrderTest.java" \
  "$root/tests/SermonCatalogTest.java" "$root/tests/SermonCatalogSyncTest.java" "$root/tests/SermonTopicsTest.java" \
  "$root/tests/OfflineQueueTest.java" "$root/tests/SermonPublisherTest.java" \
  "$root/tests/PublisherCatalogTest.java" "$root/tests/OfflineIdentityTest.java" \
  "$root/tests/SermonTopicPraiseTest.java" "$root/tests/NotebookPolicyTest.java"
java --add-modules jdk.httpserver -cp "$tmp/classes" com.church.recordmod.OfflineTransferTest
java -cp "$tmp/classes" com.church.recordmod.MergedSermonsTest
java -cp "$tmp/classes" com.church.recordmod.MergedSermonsLatencyTest
java -cp "$tmp/classes" com.church.recordmod.MergedSermonsParallelTest
java -cp "$tmp/classes" com.church.recordmod.ArchivePageOrderTest
java -cp "$tmp/classes" com.church.recordmod.SermonResultsTest
java -cp "$tmp/classes" com.church.recordmod.SermonResultsScaleTest
java -cp "$tmp/classes" com.church.recordmod.SermonCatalogTest
java -cp "$tmp/classes" com.church.recordmod.SermonCatalogSyncTest
java -cp "$tmp/classes" com.church.recordmod.SermonTopicsTest
java -cp "$tmp/classes" com.church.recordmod.SermonTopicPraiseTest
java -cp "$tmp/classes" com.church.recordmod.NotebookPolicyTest
java -cp "$tmp/classes" com.church.recordmod.SermonPublisherTest
java -cp "$tmp/classes" com.church.recordmod.PublisherCatalogTest
java -cp "$tmp/classes" com.church.recordmod.OfflineIdentityTest
java -cp "$tmp/classes" com.church.recordmod.SermonPageCacheTest
java -cp "$tmp/classes" com.church.recordmod.YbsCatalogTest
java -cp "$tmp/classes" com.church.recordmod.OfflineQueueTest
for type in ts fmp4; do
  args=()
  if [[ "$type" == fmp4 ]]; then
    args=(-hls_segment_type fmp4 -hls_fmp4_init_filename init.mp4)
    playlist="$tmp/media/test-fmp4.m3u8"
    segments="$tmp/media/frag%03d.m4s"
  else
    playlist="$tmp/media/test.m3u8"
    segments="$tmp/media/seg%03d.ts"
  fi
  ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=320x180:rate=15 \
    -f lavfi -i sine=frequency=500:sample_rate=44100 -t 6 -c:v libx264 -threads 1 \
    -pix_fmt yuv420p -g 30 -keyint_min 30 -sc_threshold 0 -c:a aac -b:a 64k \
    -hls_time 2 -hls_playlist_type vod "${args[@]}" -hls_segment_filename "$segments" -f hls "$playlist"
done
java --add-modules jdk.httpserver -cp "$tmp/classes" com.church.recordmod.OfflineTransferSmoke "$tmp/media"
# The fixture HTTP server has stopped. Both streams must decode locally.
python3 - "$tmp/media" <<'PY'
import json,subprocess,sys
from pathlib import Path
for name in ("offline.ts","offline.mp4"):
    path=Path(sys.argv[1])/name
    info=json.loads(subprocess.check_output(["ffprobe","-v","error","-show_entries",
        "stream=codec_type:format=duration","-of","json",str(path)]))
    assert {"audio","video"} <= {s["codec_type"] for s in info["streams"]}
    assert 5.8 <= float(info["format"]["duration"]) <= 6.3
    subprocess.run(["ffmpeg","-v","error","-i",str(path),"-f","null","-"],check=True)
    print("OFFLINE_DECODE_PASS",name)
PY
