#!/usr/bin/env python3
"""Writes one coordinator check recipe per channel video: dev/device/video-real-<id>.json.

Each plays the whole video in the real VideoPlayerActivity over HTTP with from_start (so a saved place cannot shift it),
in observe-foreground mode (so logcat and the foreground timeline survive the player's own close at the end of media), with
captures at instants chosen from the host profile (dev/video-real-profile.py): the capture clock starts about LEAD_S after the
media does (measured on Cast1: a capture at "at" = 12 shows media 19.5), so each capture candidate gets at = candidate - LEAD_S;
candidates earlier than MIN_AT_S + LEAD_S are skipped. A last capture TAIL_S after the expected end shows the player gone.

Usage: dev/video-real-recipes.py [-h] [--base URL] [ID ...]   (default: every profile under artifacts/video-fixtures/profile)
"""
import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROFILES = ROOT / "artifacts/video-fixtures/profile"
OUT = ROOT / "dev/device"
LEAD_S = 7          # media time shown at capture time "at" is about at + LEAD_S (6.9 s measured; compare searches +/- 5 s)
MIN_AT_S = 3        # the first capture the coordinator can take reliably
TAIL_S = 2          # last capture this long after the media's own length on the capture clock (the player has closed by then)
MARGIN_S = 25       # job duration beyond the video: start-up, close, evidence
MAX_CAPTURES = 3    # of the candidates, spread across the video


def pick(cands):
    if len(cands) <= MAX_CAPTURES:
        return [c[0] for c in cands]
    first, last = cands[0][0], cands[-1][0]
    mid = min(cands[1:-1], key=lambda c: abs(c[0] - (first + last) / 2))[0]
    return [first, mid, last]


def recipe(p, base):
    cands = [c for c in p["capture_candidates"] if c[0] - LEAD_S >= MIN_AT_S]
    ats = sorted({round(m - LEAD_S) for m in pick(cands)} | {round(p["duration"] - LEAD_S + TAIL_S + 4)})
    return {
        "workflow": "check", "app": "homeboard-tv", "activity": "com.gathin.tvhome.VideoPlayerActivity",
        "duration": round(p["duration"]) + MARGIN_S, "panel": "require-hidden", "foreground": "observe",
        "input_script": [{"at": a, "capture": f"player-{a:03d}s"} for a in ats],
        "intent": {"action": "android.intent.action.VIEW", "data": f"{base}/{p['file']}", "mime_type": "video/mp4",
                   "extras": {"from_start": True}},
    }


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("ids", nargs="*")
    ap.add_argument("--base", default="http://192.168.4.25:8099")
    args = ap.parse_args()
    files = [PROFILES / f"real_{i}.json" for i in args.ids] or sorted(PROFILES.glob("real_*.json"))
    if not files:
        sys.exit(f"no profiles under {PROFILES}; run dev/video-real-profile.py first")
    for f in files:
        if not f.is_file():
            sys.exit(f"missing {f}")
        p = json.loads(f.read_text())
        out = OUT / f"video-real-{f.stem.removeprefix('real_')}.json"
        out.write_text(json.dumps(recipe(p, args.base), indent=2) + "\n")
        print(out.relative_to(ROOT))


if __name__ == "__main__":
    main()
