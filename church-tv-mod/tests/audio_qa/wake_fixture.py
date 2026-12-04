"""Synthetic LogosBox fixture: no input media or dependencies.

Each 100 ms slot has a steady 997 Hz carrier and two quieter marker tones
encoding its 0-based slot index (base 32). Analyze capture normalized to mono
16-bit PCM, same rate, with 0-based seconds to the first slot (--start).
Detector recognizes whole-slot repeats/skips only; real capture not validated.
Use the regular tone probe separately for clicks and sub-slot dropouts.
"""
import argparse
import array
import json
import math
import sys
import wave

RATE = 16000
SLOT = RATE // 10
BANKS = (tuple(range(1400, 3000, 50)), tuple(range(3200, 4800, 50)))
CARRIER = 997
OMEGA = math.tau / RATE

def make(slots):
    if not 1 <= slots <= 1024:
        raise ValueError("slots must be 1..1024")
    out = array.array("h")
    for i in range(slots):
        low, high = BANKS[0][i % 32], BANKS[1][i // 32]
        out.extend(round(9000 * math.sin(OMEGA * CARRIER * (i * SLOT + j))
                         + 360 * math.sin(OMEGA * low * j)
                         + 360 * math.sin(OMEGA * high * j)) for j in range(SLOT))
    return out

def scan(samples, start=0):
    if not math.isfinite(start) or start < 0:
        raise ValueError("start must be a nonnegative time")
    origin = round(start * RATE)
    # An 80 ms centered window puts marker tones on exact DFT bins.
    n = SLOT * 8 // 10
    margin = (SLOT - n) // 2
    coeff = [[2 * math.cos(OMEGA * f) for f in bank] for bank in BANKS]

    def energy(chunk, c):
        s1 = s2 = 0.0
        for v in chunk:
            s0 = v + c * s1 - s2
            s2, s1 = s1, s0
        return max(0.0, s1*s1 + s2*s2 - c*s1*s2)

    decoded = []
    for pos in range(origin, len(samples)-SLOT+1, SLOT):
        chunk = samples[pos+margin:pos+SLOT-margin]
        vals = []
        for cs in coeff:
            scores = sorted(((energy(chunk, c), i) for i,c in enumerate(cs)), reverse=True)
            (p, idx), (runner, _) = scores[:2]
            vals.append(idx if p >= (n*25)**2 and p >= 6*runner else None)
        decoded.append(vals[0] + 32*vals[1] if None not in vals else None)
    events = []
    last = None
    for i, cur in enumerate(decoded):
        if cur is None:
            events.append({"at_slot": i, "type": "marker_unreadable"})
            continue
        if last is not None:
            prev_i, prev = last
            elapsed = i - prev_i
            if cur <= prev:
                kind = ("duplicate_slot" if cur == prev else
                        "repeated_slot" if cur in decoded[:i] else "out_of_order")
                events.append({"at_slot": i, "type": kind, "previous": prev, "actual": cur})
            elif cur-prev != elapsed:
                events.append({"at_slot": i, "type": "timing_discontinuity", "expected": prev+elapsed, "actual": cur})
        last = (i, cur)
    unreadable = sum(x is None for x in decoded)
    status = ("inconclusive" if len(decoded)-unreadable < 2 or unreadable else
              "timing_anomaly" if events else "no_slot_anomaly")
    return {"status": status, "slot_ms": 100, "decoded": decoded, "events": events}

def wav(path, samples=None):
    if samples is None:
        with wave.open(path, "rb") as f:
            if (f.getnchannels(), f.getsampwidth(), f.getframerate()) != (1, 2, RATE):
                raise ValueError("Expected mono PCM16 WAV at 16000 Hz")
            out = array.array("h", f.readframes(f.getnframes()))
    else:
        out = samples[:]
    if sys.byteorder != "little":
        out.byteswap()
    if samples is not None:
        with wave.open(path, "wb") as f:
            f.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
            f.writeframes(out.tobytes())
    return out

def selftest():
    x = make(39)
    def order(*ids):
        return array.array("h", (s for i in ids for s in x[i*SLOT:(i+1)*SLOT]))
    assert scan(order(29,30,31,32,33,34))["decoded"] == [29,30,31,32,33,34]
    assert scan(order(0,1,2,2,3))["events"] == [{"at_slot":3,"type":"duplicate_slot","previous":2,"actual":2}]
    assert scan(order(0,1,2,1,2,3))["events"][0]["type"] == "repeated_slot"
    assert scan(order(2,3,1,2))["events"][0]["type"] == "out_of_order"
    assert scan(order(0,1,4,5))["events"][0]["type"] == "timing_discontinuity"
    assert scan(array.array("h", [0])*3*SLOT)["status"] == "inconclusive"
    assert scan(array.array("h", [0])*1234+order(36,37,38), 1234/RATE)["decoded"] == [36,37,38]
    print("7 synthetic tests passed")

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest="mode", required=True)
    gen = sub.add_parser("write")
    gen.add_argument("path")
    gen.add_argument("--slots", type=int, default=450)
    check = sub.add_parser("scan")
    check.add_argument("path")
    check.add_argument("--start", type=float, default=0)
    sub.add_parser("selftest")
    a = p.parse_args()
    if a.mode == "selftest":
        selftest()
    elif a.mode == "write":
        wav(a.path, make(a.slots))
    else:
        print(json.dumps(scan(wav(a.path), a.start), indent=2))

