"""QA-001: run only in-memory synthetic PCM controls; Python 3 stdlib only.

No input audio option. The amplitude test below measures long, near-silent runs
within this continuously driven fixture; slot identity comes independently from
the original marker decoder. Neither channel diagnoses a device or an app.
"""
import argparse
import array
import hashlib
import json
import math
from pathlib import Path
import runpy
import statistics


REF = Path(__file__).with_name("wake_fixture.py")
SHA256 = "72fa37f61c14b9ceefb42fc224c5d7f19abc93a0cb126a5881efb6c43b77e161"
if hashlib.sha256(REF.read_bytes()).hexdigest() != SHA256:
    raise RuntimeError("Reference fixture hash changed; re-review before testing.")
wake = runpy.run_path(str(REF))
RATE, SLOT = wake["RATE"], wake["SLOT"]
MS = RATE // 1000  # exactly 16 samples for the pinned 16 kHz PCM fixture
MIN_GAP = RATE * 40 // 1000
EDGE = RATE * 10 // 1000


def require(condition, detail):
    if not condition:
        raise AssertionError(detail)


def rms(pcm):
    return math.sqrt(sum(x*x for x in pcm) / len(pcm))


def amplitude(pcm):
    """Sample-domain dropout control; no ID, sequence, or marker input."""
    # First 200 ms is known to be active in valid fixtures. Refuse a missing
    # or unstable baseline, rather than calling e.g. digital silence clean.
    base_end = 20 * EDGE
    if len(pcm) < base_end + MIN_GAP + EDGE:
        return "inconclusive", []
    blocks = [rms(pcm[i:i+EDGE]) for i in range(0, base_end, EDGE)]
    ref = statistics.median(blocks)
    if ref < 1000 or sum(.65*ref <= x <= 1.45*ref for x in blocks) < 18:
        return "inconclusive", []
    floor, runs, start, uncertain = .05*ref, [], None, False
    for i in range(base_end, len(pcm)+1):
        if i < len(pcm) and abs(pcm[i]) <= floor:
            if start is None:
                start = i
        elif start is not None:
            if i-start >= MIN_GAP:
                if (start-EDGE >= 0 and i+EDGE <= len(pcm)
                        and min(rms(pcm[start-EDGE:start]), rms(pcm[i:i+EDGE])) >= .5*ref):
                    runs.append((start, i-start))
                else:
                    uncertain = True
            start = None
    status = "gap" if runs else "inconclusive" if uncertain else "no_gap_ge_40ms"
    return status, runs


def mute(pcm, start, length):
    """Physically replace samples with digital zero; preserve total duration."""
    stop = start + length
    require(0 <= start < stop <= len(pcm), "invalid injected range")
    require(sum(v != 0 for v in pcm[start:stop]) > .95*length, "source already muted")
    changed = pcm[:]
    changed[start:stop] = array.array("h", [0])*length
    require(len(changed) == len(pcm) and not any(changed[start:stop])
            and changed[:start] == pcm[:start] and changed[stop:] == pcm[stop:], "mute construction")
    return changed


def test():
    nslots = 16
    clean = wake["make"](nslots)
    normal = list(range(nslots))
    restarted = normal[:8]*2  # capture order 0..7,0..7 with no inserted silence
    restart = clean[:8*SLOT]*2
    flat = array.array("h", [0])*len(clean)
    carrier_only = array.array("h", (round(9000*math.sin(math.tau*997*i/RATE)) for i in range(len(clean))))
    rows = []

    def check(name, pcm, amp_expected, seq_expected, ids, gap=None, restarted_here=False):
        require(len(pcm) == len(clean), name+": capture length changed")
        amp, runs = amplitude(pcm)
        seq = wake["scan"](pcm)
        require((amp, seq["status"]) == (amp_expected, seq_expected), (name, amp, runs, seq))
        require(seq["decoded"] == ids, (name, "wrong marker IDs", seq))
        if restarted_here:
            require(seq["events"] == [{"at_slot": 8, "type": "repeated_slot", "previous": 7, "actual": 0}], (name, seq))
        elif ids == normal:
            require(not seq["events"], (name, seq))
        else:
            require(len(seq["events"]) == nslots and all(e["type"] == "marker_unreadable" for e in seq["events"]), (name, seq))
        if gap:
            # The fixture's natural zero crossings can extend either edge by a
            # sample. Require start and end independently within one sample.
            require(len(runs) == 1, (name, runs))
            s, n = runs[0]
            require(abs(s-gap[0]) <= 1 and abs((s+n)-(gap[0]+gap[1])) <= 1, (name, gap, runs))
        else:
            require(not runs, (name, runs))
        rows.append({"case": name, "amplitude": amp, "gaps_samples": runs,
                     "gap_durations_ms": [round(n*1000/RATE, 4) for _, n in runs],
                     "sequence": seq["status"], "decoded": seq["decoded"], "sequence_events": seq["events"]})

    check("clean", clean, "no_gap_ge_40ms", "no_slot_anomaly", normal)
    for ms, start in [(40, 680*MS+5), (45, 775*MS+3), (50, 873*MS+5)]:
        gap = (start, ms*RATE//1000)  # deliberately off the millisecond/slot grid
        check(f"PCM_zero_{ms}ms", mute(clean, *gap), "gap", "no_slot_anomaly", normal, gap)
    check("slot_restart_only", restart, "no_gap_ge_40ms", "timing_anomaly", restarted, restarted_here=True)
    gap = (1176*MS+5, 45*RATE//1000)
    check("restart_and_PCM_zero_45ms", mute(restart, *gap), "gap", "timing_anomaly", restarted, gap, True)
    check("PCM_zero_39ms_below_gate", mute(clean, 675*MS+3, 39*MS), "no_gap_ge_40ms", "no_slot_anomaly", normal)
    check("carrier_without_markers", carrier_only, "no_gap_ge_40ms", "inconclusive", [None]*nslots)
    check("no_signal", flat, "inconclusive", "inconclusive", [None]*nslots)
    return rows


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--json", action="store_true", help="emit individual observations as JSON")
    args = p.parse_args()
    results = test()
    if args.json:
        print(json.dumps({"test": "QA-001", "pass": len(results), "rate_hz": RATE,
                          "synthetic_only": True, "results": results}, indent=2))
    else:
        for row in results:
            print(f'{row["case"]}: {row["amplitude"]} {row["gap_durations_ms"]} | {row["sequence"]}')
        print(f'{len(results)}/{len(results)} synthetic controls passed')
