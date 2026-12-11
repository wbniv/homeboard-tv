#!/usr/bin/env python3
"""Host-side profile of the WorldFoundryGDK channel videos (no device).

For each artifacts/video-fixtures/serve/real_<id>.mp4 it records what a correct playback should look and
sound like: ffprobe facts, a per-second mean-luma timeline (ffmpeg signalstats), the black stretches of
BLACK_MIN_S or more, the silent stretches of SILENT_MIN_S or more (ffmpeg silencedetect) and the
loudness (ffmpeg ebur128). Writes one JSON per video and prints a markdown table.

Usage: dev/video-real-profile.py [-h] [--out DIR] [--serve DIR] [ID ...]   (default: every real_*.mp4)
"""
import argparse
import json
import re
import statistics
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BLACK_MIN_S = 3.0      # a stretch shorter than this is not worth documenting
SILENT_MIN_S = 2.0
# A frame is "black" when its 90th-percentile luma (signalstats YHIGH, full 0..255 scale) is at most this.
# Mean luma alone cannot tell black from a dark scene; YHIGH can (a dark demo still has bright text).
BLACK_YHIGH = 24
# A good capture instant has a picture with contrast (YHIGH - YLOW, the 90th minus 10th percentile luma) and is
# not mid-cut (low frame-to-frame difference, YDIF), judged over a window of CAPTURE_WINDOW_S either side.
MIN_CONTRAST = 30
CAPTURE_WINDOW_S = 1.0
CAPTURE_FRACTIONS = (0.2, 0.4, 0.6, 0.8)
SILENCE_DB = -50


def run(cmd):
    p = subprocess.run(cmd, capture_output=True, text=True)
    if p.returncode != 0:
        sys.exit(f"{' '.join(cmd[:3])} failed: {p.stderr[-400:]}")
    return p


def probe(path):
    out = run(["ffprobe", "-v", "error", "-show_entries",
               "format=duration:stream=codec_type,codec_name,profile,width,height,avg_frame_rate,sample_rate,channels,channel_layout",
               "-of", "json", str(path)]).stdout
    j = json.loads(out)
    v = next(s for s in j["streams"] if s["codec_type"] == "video")
    a = next((s for s in j["streams"] if s["codec_type"] == "audio"), None)
    num, den = v["avg_frame_rate"].split("/")
    return {
        "duration": float(j["format"]["duration"]),
        "video": f'{v["codec_name"]} {v.get("profile", "")} {v["width"]}x{v["height"]}'.replace("  ", " "),
        "fps": round(int(num) / int(den), 3),
        "audio": f'{a["codec_name"]} {a.get("profile", "")} {a["sample_rate"]} Hz {a["channel_layout"]}'.replace("  ", " ") if a else None,
    }


def luma_frames(path):
    """Per-frame (time, YAVG, YHIGH, YLOW, YDIF) from signalstats."""
    p = run(["ffmpeg", "-v", "error", "-i", str(path), "-an", "-vf",
             "signalstats,metadata=print:file=-",
             "-f", "null", "-"])
    frames, cur = [], {}
    for line in p.stdout.splitlines():
        m = re.match(r"frame:\d+\s+pts:\d+\s+pts_time:([\d.]+)", line)
        if m:
            cur = {"t": float(m.group(1))}
            frames.append(cur)
            continue
        m = re.match(r"lavfi\.signalstats\.(YAVG|YHIGH|YLOW|YDIF)=([\d.]+)", line)
        if m and frames:
            cur[m.group(1)] = float(m.group(2))
    keys = ("YAVG", "YHIGH", "YLOW", "YDIF")
    return [(f["t"],) + tuple(f[k] for k in keys) for f in frames if all(k in f for k in keys)]


def black_stretches(frames, duration):
    out, start = [], None
    for t, _, yhigh, _, _ in frames:
        if yhigh <= BLACK_YHIGH:
            if start is None:
                start = t
        elif start is not None:
            out.append((start, t))
            start = None
    if start is not None:
        out.append((start, duration))
    return [(round(a, 1), round(b, 1)) for a, b in out if b - a >= BLACK_MIN_S]


def per_second(frames, duration):
    secs = [[] for _ in range(int(duration) + 1)]
    for t, yavg, _, _, _ in frames:
        secs[min(int(t), len(secs) - 1)].append(yavg)
    return [round(statistics.fmean(s), 1) if s else None for s in secs]


def capture_candidates(frames, duration):
    """One planned capture instant near each CAPTURE_FRACTIONS point: the best-scoring second within 10 % of the
    duration, scored by contrast then calm. Returns [(seconds, contrast, motion)]; empty slots are dropped."""
    secs = {}
    for t, _, yhigh, ylow, ydif in frames:
        secs.setdefault(int(t), []).append((yhigh - ylow, ydif))
    scored = []
    for s, v in secs.items():
        # Window around the second, not just the second itself.
        w = [x for k in range(s - int(CAPTURE_WINDOW_S), s + int(CAPTURE_WINDOW_S) + 1) for x in secs.get(k, [])]
        contrast = min(c for c, _ in w)          # every frame in the window has contrast
        motion = statistics.fmean(d for _, d in w)
        scored.append((s + 0.5, contrast, motion))
    out = []
    for frac in CAPTURE_FRACTIONS:
        near = [x for x in scored if abs(x[0] - frac * duration) <= 0.1 * duration and x[1] >= MIN_CONTRAST]
        if near:
            best = min(near, key=lambda x: (x[2], abs(x[0] - frac * duration)))
            out.append((best[0], round(best[1], 1), round(best[2], 2)))
    return out


def audio_facts(path):
    p = run(["ffmpeg", "-v", "info", "-nostats", "-i", str(path), "-vn", "-af",
             f"silencedetect=noise={SILENCE_DB}dB:d={SILENT_MIN_S},ebur128", "-f", "null", "-"])
    log = p.stderr
    silences, start = [], None
    for line in log.splitlines():
        m = re.search(r"silence_start: ([\d.\-]+)", line)
        if m:
            start = max(float(m.group(1)), 0.0)
        m = re.search(r"silence_end: ([\d.\-]+)", line)
        if m and start is not None:
            silences.append((round(start, 1), round(float(m.group(1)), 1)))
            start = None
    summary = log[log.rfind("Summary:"):] if "Summary:" in log else ""
    i = re.search(r"I:\s+(-?[\d.]+) LUFS", summary)
    lra = re.search(r"LRA:\s+([\d.]+) LU", summary)
    return {
        "silences": silences,
        "lufs": float(i.group(1)) if i else None,
        "lra": float(lra.group(1)) if lra else None,
        "silence_threshold_db": SILENCE_DB,
        "silence_min_s": SILENT_MIN_S,
    }


def profile(path):
    info = probe(path)
    frames = luma_frames(path)
    secs = per_second(frames, info["duration"])
    vals = [x for x in secs if x is not None]
    info.update({
        "file": path.name,
        "frames": len(frames),
        "luma_min": min(vals), "luma_max": max(vals), "luma_mean": round(statistics.fmean(vals), 1),
        "luma_per_second": secs,
        "black": black_stretches(frames, info["duration"]),
        "capture_candidates": capture_candidates(frames, info["duration"]),
        "audio_facts": audio_facts(path),
    })
    return info


def fmt_ranges(rs):
    return ", ".join(f"{a}–{b}" for a, b in rs) if rs else "none"


NB = "\u00a0"   # the docs keep a number and its unit together


def markdown_row(p):
    a = p["audio_facts"]
    return (f'| `{p["file"]}` | {p["duration"]:.1f}{NB}s | {p["fps"]:g} | {p["video"]} | {p["audio"].replace(" Hz", NB + "Hz")} | '
            f'{p["luma_min"]:g}–{p["luma_max"]:g} (mean {p["luma_mean"]:g}) | {fmt_ranges(p["black"])} | '
            f'{fmt_ranges(a["silences"])} | {a["lufs"]}{NB}LUFS | '
            + ", ".join(f"{t:g}" for t, _, _ in p["capture_candidates"]) + " |")


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("ids", nargs="*", help="video ids (default: every real_*.mp4)")
    ap.add_argument("--serve", default=str(ROOT / "artifacts/video-fixtures/serve"))
    ap.add_argument("--out", default=str(ROOT / "artifacts/video-fixtures/profile"))
    args = ap.parse_args()
    serve, out = Path(args.serve), Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    files = [serve / f"real_{i}.mp4" for i in args.ids] or sorted(serve.glob("real_*.mp4"))
    if not files:
        sys.exit(f"no real_*.mp4 under {serve}")
    for f in files:
        if not f.is_file():
            sys.exit(f"missing {f}")
        p = profile(f)
        (out / f"{f.stem}.json").write_text(json.dumps(p, indent=1) + "\n")
        print(markdown_row(p), flush=True)


if __name__ == "__main__":
    main()
