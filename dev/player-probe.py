#!/usr/bin/env python3
"""Drives the real VideoPlayerActivity on a device through the coordinator's owned remote session and judges what the screen
shows from real captures. In-app PixelCopy cannot see libvlc's video surface, so the judgement is made here, on the host.

  dev/player-probe.py subtitles [--device ID] [--base URL]    subtitle track selection under each decoding variant
  dev/player-probe.py matrix [SUBSTRING] [--device ID] [--base URL]   every fixture through the player, picture checked

The fixtures are served over HTTP (artifacts/video-fixtures/serve; a Range-capable server such as the one in the session
notes). Frames and a table are written under docs/diagnostics/player-probe-<mode>/ (the only place the coordinator writes
captures; git-ignored).
"""
import argparse
import json
import re
import subprocess
import sys
import time
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
MIMES = {'.mp4': 'video/mp4', '.mkv': 'video/x-matroska', '.webm': 'video/webm', '.avi': 'video/x-msvideo', '.mov': 'video/quicktime',
         '.ts': 'video/mp2t', '.mpg': 'video/mpeg', '.flv': 'video/x-flv', '.wmv': 'video/x-ms-wmv', '.ogv': 'video/ogg', '.3gp': 'video/3gpp',
         '.h264': 'video/avc', '.flac': 'audio/flac', '.mp3': 'audio/mpeg', '.ogg': 'audio/ogg', '.aac': 'audio/aac', '.ac3': 'audio/ac3'}
# Open the controls paused, move to Subtitles, open the panel, choose the first subtitle track, hide the controls.
SELECT_SUBTITLE = ['DPAD_CENTER,DPAD_DOWN,DPAD_RIGHT,DPAD_RIGHT,DPAD_RIGHT,DPAD_RIGHT,DPAD_CENTER', 'DPAD_DOWN,DPAD_DOWN,DPAD_CENTER,BACK']
VARIANTS = [  # name, intent extras
    ('hw-nosub', {}),
    ('hw-sub', {'sub': True}),
    ('hw-sub-nodr', {'sub': True, 'opts': ':no-mediacodec-dr'}),
    ('sw-nosub', {'software': True}),
    ('sw-sub', {'sub': True, 'software': True}),
]


def task(name, **kv):
    cmd = ['task', f'chromecast:{name}'] + [f'{k}={v}' for k, v in kv.items()]
    return subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, timeout=300)


def start(device):
    out = task('remote-start', DEVICE=device).stdout
    m = re.search(r'"id": "(J-[0-9a-f]+)"', out)
    if not m:
        sys.exit('could not start a remote session: ' + out[-300:])
    return m.group(1)


def launch(job, url, extras, tries=25):
    mime = MIMES.get(Path(url.split('?')[0]).suffix.lower(), 'video/*')
    # Always from the beginning: the player resumes a saved place, so without this each run starts wherever the last left
    # (docs/plans/2026-12-11-player-closes-early.md).
    extras = {'from_start': True, **extras}
    for _ in range(tries):
        r = task('remote-launch', JOB=job, APP='homeboard-tv', ACTION='android.intent.action.VIEW', DATA=url, MIME_TYPE=mime, EXTRAS=json.dumps(extras))
        if 'Opened' in r.stdout:
            return True
        time.sleep(3)
    return False


def keys(job, sequence):
    task('remote-sequence', JOB=job, KEYS=sequence)


def frame(job, path):
    result = task('remote-frame', JOB=job, OUT=str(path))
    if not Path(path).exists():
        sys.exit('remote-frame wrote nothing (it only writes inside docs/diagnostics): ' + (result.stdout + result.stderr)[-300:])
    return Image.open(path).convert('RGB')


def metrics(image):
    """flat: share of the middle of the screen in its most common colour; mean: its brightness; bright: bright pixels in its lower third."""
    w, h = image.size
    a = np.asarray(image.crop((w * 15 // 100, h * 10 // 100, w * 85 // 100, h * 90 // 100))).astype(int)
    quant = ((a[:, :, 0] >> 4) << 8) | ((a[:, :, 1] >> 4) << 4) | (a[:, :, 2] >> 4)
    top = np.bincount(quant.ravel()).max() / quant.size
    luma = 0.299 * a[:, :, 0] + 0.587 * a[:, :, 1] + 0.114 * a[:, :, 2]
    lower = luma[luma.shape[0] * 2 // 3:]
    dominant = np.bincount(quant.ravel()).argmax()
    return {'flat': round(float(top), 3), 'mean': round(float(luma.mean()), 1), 'bright': int((lower > 200).sum()),
            'dominant': ((dominant >> 8) * 17, ((dominant >> 4) & 15) * 17, (dominant & 15) * 17)}


def has_picture(m):
    """Something is drawn: brighter than black, or not one uniform fill (a dark video is mostly black but not uniform)."""
    return m['mean'] > 3 or m['flat'] < 0.97


def wait_for_picture(job, path, timeout=30):
    """Polls until the screen shows something (some videos start with seconds of black), then returns its metrics."""
    deadline = time.time() + timeout
    while True:
        m = metrics(frame(job, path))
        if has_picture(m) or time.time() > deadline:
            return m
        time.sleep(2)


def close(job):
    keys(job, 'BACK,BACK')
    time.sleep(2)


def subtitles(job, base, out):
    url = f'{base}/sub_static_srt.mkv'
    print('variant            picture(mean)  flat   text-pixels  verdict')
    for name, extras in VARIANTS:
        close(job)
        if not launch(job, url, extras):
            print(f'{name:18} launch failed')
            continue
        wait_for_picture(job, out / f'{name}-start.png')
        time.sleep(2)
        for step in SELECT_SUBTITLE:
            keys(job, step)
        m = metrics(frame(job, out / f'{name}.png'))
        picture_ok = abs(m['mean'] - 45) < 12          # the clip is flat 0x203040, luma about 45 (gray failure reads about 17)
        text = m['bright'] > 30
        print(f"{name:18} {m['mean']:>8}      {m['flat']:.2f}   {m['bright']:>8}     picture {'OK' if picture_ok else 'WRONG'}, subtitle {'DRAWN' if text else 'not drawn'}")


def matrix(job, base, only, out, device):
    rows = [l.rstrip('\n').split('\t') for l in (ROOT / 'artifacts/video-fixtures/assets/manifest.tsv').read_text().splitlines()[1:]]
    skip_flat = ('sync_', 'sub_static', 'layout_portrait', 'layout_square', 'layout_tiny')
    header = 'file\texpect\tflat\tmean\tdominant\tverdict'
    table = [header]
    done = set()
    previous = out / 'table.tsv'
    if previous.exists():                                   # resume: keep every row that really ran
        for line in previous.read_text().splitlines()[1:]:
            if line and not line.endswith('launch failed'):
                table.append(line)
                done.add(line.split('\t')[0])
    for name, _cont, video, _audio, _subs, expect in rows:
        if video == '-' or (only and only not in name) or name in done:
            continue
        close(job)
        if not launch(job, f'{base}/{name}', {}, tries=6):
            task('remote-stop', JOB=job)                    # a remote session has a lifetime; start a fresh one and retry once
            job = start(device)
            close(job)
            if not launch(job, f'{base}/{name}', {}):
                table.append(f'{name}\t{expect}\t-\t-\t-\tlaunch failed')
                continue
        m = wait_for_picture(job, out / f'{name}.png')
        refused_screen = m['dominant'] == (17, 34, 34) or abs(m['dominant'][0] - 17) < 9 and abs(m['dominant'][1] - 17) < 20 and m['dominant'][2] > m['dominant'][0]
        if expect == 'broken':
            verdict = 'PASS refused' if (refused_screen and m['flat'] > 0.5) or m['mean'] < 3 else 'FAIL shows a picture'
        elif name.startswith(skip_flat):
            verdict = 'PASS shown' if m['mean'] > 3 else 'FAIL blank'
        else:
            dark = sum(m['dominant']) < 40          # a dark video is mostly black; only a near-uniform fill is a failure then
            verdict = 'PASS' if has_picture(m) and m['flat'] < (0.97 if dark else 0.85) else 'FAIL flat/blank'
        table.append(f"{name}\t{expect}\t{m['flat']}\t{m['mean']}\t{m['dominant']}\t{verdict}")
        print(table[-1], flush=True)
        (out / 'table.tsv').write_text('\n'.join(table) + '\n')
    (out / 'table.tsv').write_text('\n'.join(table) + '\n')
    return job


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('mode', choices=['subtitles', 'matrix'])
    p.add_argument('only', nargs='?', default='')
    p.add_argument('--device', default='chromecast-test-01')
    p.add_argument('--base', default='http://192.168.4.25:8099')
    a = p.parse_args()
    out = ROOT / 'docs/diagnostics' / f'player-probe-{a.mode}'
    out.mkdir(parents=True, exist_ok=True)
    job = start(a.device)
    try:
        if a.mode == 'subtitles':
            subtitles(job, a.base, out)
        else:
            job = matrix(job, a.base, a.only, out, a.device) or job
    finally:
        task('remote-stop', JOB=job)


if __name__ == '__main__':
    main()
