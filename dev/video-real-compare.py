#!/usr/bin/env python3
"""Compares a device screenshot with the matching frame of its source video, on the host.

  dev/video-real-compare.py DEVICE.png SOURCE.mp4 SECONDS [--search S] [--rect X,Y,W,H] [--json]

DEVICE.png is the coordinator's capture (normally 1920x1080, the video letterboxed in the middle). SECONDS is the media
position the screenshot is expected to show. The picture rectangle is the source's aspect ratio fitted and centred in the
screenshot (a 4:3 video on 1920x1080 is 1440x1080 at x=240), or --rect. Both pictures are reduced to 64x48 grayscale by the
same route (box filter) and scored:

  mad   mean absolute difference, 0..255 (0 = identical)
  corr  Pearson correlation of the two 64x48 grids, -1..1 (null when either picture is flat, std below FLAT_STD)

Because the capture time and the media position differ by the start-up latency, the source is sampled over SECONDS +/-
--search (default 3 s), frame by frame, and the best match is judged; its offset is reported (a steady offset is start
latency, one that changes between captures is the picture drifting against the clock). Verdict, on the best match:

  PASS  corr >= 0.90 and mad <= 12          the same picture
  WEAK  corr >= 0.75 and mad <= 25          similar (heavy compression, a dark scene, a transition); look at it
  FAIL  anything else                       a different picture, or a black or wrong screen
  WEAK  also when both pictures are low-contrast (std < 8, a dark scene) and corr >= 0.5 and mad <= 8: with so little
        signal a correlation is noisy, so a dark match is never better than WEAK
  FLAT  both pictures flat (std < 2)        carries no information (black against black); judged on mad alone:
                                            PASS-FLAT when mad <= 6, else FAIL

Exit status: 0 PASS (or PASS-FLAT), 10 WEAK, 11 FAIL, 2 error.
"""
import argparse
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image

GRID = (64, 48)
FLAT_STD = 2.0
PASS_CORR, PASS_MAD = 0.90, 12.0
WEAK_CORR, WEAK_MAD = 0.75, 25.0
FLAT_MAD = 6.0
LOW_STD = 8.0        # both pictures below this: a dark, low-contrast scene
LOW_CORR, LOW_MAD = 0.5, 8.0
BRIGHT = 24          # a pixel above this counts as picture when looking for drawing outside the rectangle
OUTSIDE_WARN = 0.02  # fraction of bright pixels outside the rectangle that is worth a warning
EXIT = {'PASS': 0, 'PASS-FLAT': 0, 'WEAK': 10, 'FAIL': 11}


def ffprobe_size(src):
    p = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v:0', '-show_entries', 'stream=width,height,avg_frame_rate:format=duration',
                        '-of', 'json', str(src)], capture_output=True, text=True)
    if p.returncode != 0:
        raise SystemExit(f'ffprobe failed on {src}: {p.stderr.strip()}')
    j = json.loads(p.stdout)
    num, den = j['streams'][0]['avg_frame_rate'].split('/')
    return j['streams'][0]['width'], j['streams'][0]['height'], float(j['format']['duration']), int(num) / int(den)


def expected_rect(src_w, src_h, dev_w, dev_h):
    """The source's aspect fitted and centred in the device frame, as (x, y, w, h)."""
    scale = min(dev_w / src_w, dev_h / src_h)
    w, h = round(src_w * scale), round(src_h * scale)
    return (dev_w - w) // 2, (dev_h - h) // 2, w, h


def reduce_gray(img, rect=None):
    """Crop to rect (x, y, w, h), box-filter to GRID, return float32 (48, 64) grayscale."""
    img = img.convert('RGB')
    if rect:
        x, y, w, h = rect
        img = img.crop((x, y, x + w, y + h))
    return np.asarray(img.resize(GRID, Image.BOX).convert('L'), dtype=np.float32)


def outside_fraction(img, rect):
    """Share of bright pixels (> BRIGHT) lying outside rect, measured at reduced size."""
    img = img.convert('L')
    sx, sy = 480 / img.width, 270 / img.height
    small = np.asarray(img.resize((480, 270), Image.BOX), dtype=np.float32)
    x, y, w, h = rect
    inside = np.zeros_like(small, dtype=bool)
    inside[max(0, int(y * sy) - 2):int((y + h) * sy) + 2, max(0, int(x * sx) - 2):int((x + w) * sx) + 2] = True
    bright = small > BRIGHT
    total = int(bright.sum())
    return float((bright & ~inside).sum() / total) if total else 0.0


def host_frames(src, start, span):
    """Reduced grayscale frames of src from start for span seconds, every frame: list of (time, array).
    Frame i is taken to be at start + i / fps (checked: a frame extracted alone at that time is identical)."""
    w, h, _, fps = ffprobe_size(src)
    p = subprocess.run(['ffmpeg', '-v', 'error', '-ss', f'{start:.3f}', '-t', f'{span:.3f}', '-i', str(src), '-an',
                        '-vf', 'format=rgb24', '-vsync', 'passthrough', '-f', 'rawvideo', '-'], capture_output=True)
    if p.returncode != 0:
        raise SystemExit(f'ffmpeg failed on {src}: {p.stderr.decode()[-300:]}')
    size = w * h * 3
    n = len(p.stdout) // size
    out = []
    for i in range(n):
        img = Image.frombytes('RGB', (w, h), p.stdout[i * size:(i + 1) * size])
        out.append((start + i / fps, reduce_gray(img)))
    return out


def similarity(a, b):
    """(mad, corr) of two equal-size grids; corr is None when either is flat."""
    mad = float(np.abs(a - b).mean())
    if a.std() < FLAT_STD or b.std() < FLAT_STD:
        return mad, None
    return mad, float(np.corrcoef(a.ravel(), b.ravel())[0, 1])


def verdict(mad, corr, dev_std, host_std):
    if dev_std < FLAT_STD and host_std < FLAT_STD:
        return 'PASS-FLAT' if mad <= FLAT_MAD else 'FAIL'
    if corr is None:  # one flat, one not: a black or blank screen against a real picture
        return 'FAIL'
    if corr >= PASS_CORR and mad <= PASS_MAD:
        return 'PASS'
    if corr >= WEAK_CORR and mad <= WEAK_MAD:
        return 'WEAK'
    if dev_std < LOW_STD and host_std < LOW_STD and corr >= LOW_CORR and mad <= LOW_MAD:
        return 'WEAK'
    return 'FAIL'


def compare(device_png, src, seconds, search=3.0, rect=None):
    sw, sh, dur, _ = ffprobe_size(src)
    img = Image.open(device_png)
    rect = rect or expected_rect(sw, sh, img.width, img.height)
    dev = reduce_gray(img, rect)
    start = max(0.0, seconds - search)
    end = min(dur, seconds + search)
    frames = host_frames(src, start, max(end - start, 0.1))
    if not frames:
        raise SystemExit(f'no host frames between {start:.2f} s and {end:.2f} s')
    scored = []
    for t, f in frames:
        mad, corr = similarity(dev, f)
        scored.append((t, mad, corr, float(f.std())))
    # Best = highest corr, flat or undefined corr ranks by lowest mad; ties go to the smallest offset.
    best = min(scored, key=lambda s: (-(s[2] if s[2] is not None else -1.0), s[1], abs(s[0] - seconds)))
    if all(s[2] is None for s in scored):
        best = min(scored, key=lambda s: (s[1], abs(s[0] - seconds)))
    at = min(scored, key=lambda s: abs(s[0] - seconds))
    dev_std = float(dev.std())
    return {
        'device': str(device_png), 'source': str(src), 'seconds': seconds, 'rect': list(rect),
        'device_size': [img.width, img.height], 'device_std': round(dev_std, 2),
        'outside_fraction': round(outside_fraction(img, rect), 4),
        'best_time': round(best[0], 3), 'offset': round(best[0] - seconds, 3),
        'mad': round(best[1], 2), 'corr': None if best[2] is None else round(best[2], 4), 'host_std': round(best[3], 2),
        'mad_at_seconds': round(at[1], 2), 'corr_at_seconds': None if at[2] is None else round(at[2], 4),
        'verdict': verdict(best[1], best[2], dev_std, best[3]),
        'warnings': (['picture drawn outside the expected rectangle'] if outside_fraction(img, rect) > OUTSIDE_WARN else []),
    }


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n\n')[0], formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('device_png')
    ap.add_argument('source')
    ap.add_argument('seconds', type=float, help='media position the screenshot should show')
    ap.add_argument('--search', type=float, default=3.0, help='match source frames within +/- this many seconds (default 3)')
    ap.add_argument('--rect', help='picture rectangle in the screenshot as X,Y,W,H (default: aspect-fitted and centred)')
    ap.add_argument('--json', action='store_true', help='print the full result as JSON')
    args = ap.parse_args()
    rect = tuple(int(v) for v in args.rect.split(',')) if args.rect else None
    if rect and len(rect) != 4:
        ap.error('--rect needs X,Y,W,H')
    for f in (args.device_png, args.source):
        if not Path(f).is_file():
            print(f'missing {f}', file=sys.stderr)
            return 2
    r = compare(args.device_png, args.source, args.seconds, args.search, rect)
    if args.json:
        print(json.dumps(r, indent=1))
    else:
        corr = 'n/a' if r['corr'] is None else f"{r['corr']:.3f}"
        print(f"{r['verdict']}  corr={corr} mad={r['mad']:.1f}  best source time {r['best_time']:.2f} s (offset {r['offset']:+.2f} s)"
              f"  at {r['seconds']:g} s: corr={r['corr_at_seconds']} mad={r['mad_at_seconds']}"
              + ''.join(f'  WARNING: {w}' for w in r['warnings']))
    return EXIT[r['verdict']]


if __name__ == '__main__':
    sys.exit(main())
