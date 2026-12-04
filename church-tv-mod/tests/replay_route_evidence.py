"""Check natural replay transitions from the same Android QA capture format."""

import argparse
import hashlib
import json
from pathlib import Path
import re


def check_route(capture, route, next_title):
    case = f"{route}_natural"
    with (capture / f"{case}_summary.json").open(encoding="utf-8-sig") as source:
        summary = json.load(source)
    log = (capture / f"{case}_logcat.txt").read_text(encoding="utf-8-sig")
    eos = summary["eos_ms"]
    observed = summary["obs_end_ms"] - eos
    assert re.search(rf"elapsed={eos}\b[^\n]*\bCOMPLETION\b", log), f"{route}: missing EOS evidence"
    assert observed >= 12_000, f"{route}: observation ended before EOS +12s"
    starts = []
    for seconds, fraction, position in re.findall(
        r"(?m)^\s*(\d+)\.(\d{3})\s+.*?SESSION_START [^\n]*resumeMs=(\d+)", log
    ):
        delta = int(seconds) * 1000 + int(fraction) - eos
        if 0 <= delta <= observed:
            starts.append((delta, int(position)))
    assert len(starts) == 1, (
        f"{route}: expected one next playback after natural EOS; "
        f"observed {len(starts)} by +{observed}ms"
    )
    delay, position = starts[0]
    assert 10_000 <= delay <= 12_000, f"{route}: next session started at EOS +{delay}ms"
    assert position == 0, f"{route}: next session did not start at zero"
    assert next_title in summary["end_ui_texts"], f"{route}: next title absent from final UI"
    print(f"{route}: next session at EOS +{delay}ms, start=0ms")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("capture", type=Path)
    parser.add_argument("apk", type=Path)
    parser.add_argument("sha256")
    parser.add_argument("--next-title", required=True)
    args = parser.parse_args()
    digest = hashlib.sha256(args.apk.read_bytes()).hexdigest()
    assert digest.lower() == args.sha256.lower(), "APK SHA-256 did not match this QA run"
    failures = []
    for route in ("direct", "mini", "resume"):
        try:
            check_route(args.capture, route, args.next_title)
        except AssertionError as failure:
            failures.append(str(failure))
    if failures:
        raise AssertionError("\n".join(failures))
    print("REPLAY_ROUTE_EVIDENCE_PASS")


if __name__ == "__main__":
    main()
