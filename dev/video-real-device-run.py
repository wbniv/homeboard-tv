#!/usr/bin/env python3
"""Plays the channel videos to the end in the real player on a device and judges each run from its evidence.

  dev/video-real-device-run.py run [ID ...] [--device D] [--apk PATH]   submit one job per video (recipes from
                                                                         dev/video-real-recipes.py), fetch the evidence, analyse
  dev/video-real-device-run.py analyse [ID ...]                          re-analyse evidence already under artifacts/channel-videos/<id>

A job is `task chromecast:check ... RECIPE=dev/device/video-real-<id>.json` (observe mode, from_start); its evidence goes to
artifacts/channel-videos/<id>/ and the verdict to artifacts/channel-videos/<id>/result.json (git-ignored). The job often ends
`runtime-log-failure` because the device's crash buffer holds an old, fixed crash; the verdict here comes from the player's own
HB_PLAYER log lines and the captures, never from the job status.

Per video it reports: the player's `ended` and `close` lines (end of media reached when `ended ... output=true` and the media time
at the end is within END_TOLERANCE_MS of the length), the wall time from open to close, the audio frames libvlc's AudioTrack delivered
(against the length, at OUT_RATE), and for each capture taken while the player was in front the picture score from
dev/video-real-compare.py with the lead (media time shown minus the capture's input-clock time; steady when picture and clock agree).
"""
import argparse
import datetime
import importlib.util
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "artifacts/channel-videos"
SERVE = ROOT / "artifacts/video-fixtures/serve"
PROFILES = ROOT / "artifacts/video-fixtures/profile"
END_TOLERANCE_MS = 2000   # the media time at "ended" must be this close to the length
OUT_RATE = 48000          # AudioTrack output rate assumed (Cast1 resamples to 48 kHz; the delivered/length ratio checks it)
SEARCH_S = 5.0            # compare window either side of the expected media time
LEAD_GUESS_S = 6.9        # media time shown is about (capture time - input clock start) + this; the measured value is reported

spec = importlib.util.spec_from_file_location("vrc", Path(__file__).with_name("video-real-compare.py"))
vrc = importlib.util.module_from_spec(spec)
spec.loader.exec_module(vrc)


def sh(cmd, **kw):
    return subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, **kw)


def latest_apk():
    apks = sorted((ROOT / "artifacts/deployments").glob("*/homeboard.apk"), key=lambda p: tuple(int(x) for x in p.parent.name.split(".")))
    if not apks:
        sys.exit("no artifacts/deployments/*/homeboard.apk; pass --apk")
    return apks[-1]


def submit(vid, device, apk):
    recipe = ROOT / f"dev/device/video-real-{vid}.json"
    if not recipe.is_file():
        sys.exit(f"missing {recipe}; run dev/video-real-recipes.py")
    p = sh(["task", "chromecast:check", f"DEVICE={device}", "APP=homeboard-tv", f"APK={apk}",
            f"LARGE_APK={apk.stat().st_size}", f"RECIPE={recipe}"])
    text = p.stdout + p.stderr
    m = re.search(r"Accepted (J-[0-9a-f]+)", text)
    if not m:
        sys.exit(f"job not accepted for {vid}:\n{text[-600:]}")
    status = "succeeded" if p.returncode == 0 else (re.findall(r"failed: (\S+)", text) or ["failed"])[-1]
    return m.group(1), status


def fetch(vid, job):
    d = OUT / vid
    p = sh(["task", "chromecast:evidence", f"JOB={job}", f"OUT={d}"])
    if p.returncode != 0:
        sys.exit(f"evidence failed for {job}: {(p.stdout + p.stderr)[-400:]}")
    return d


def epoch(stamp):
    """logcat 'MM-DD HH:MM:SS.mmm' (device local time, taken to equal the host's) to epoch seconds."""
    t = datetime.datetime.strptime(f"{datetime.datetime.now().year}-{stamp}", "%Y-%m-%d %H:%M:%S.%f")
    return t.timestamp()


def player_events(logcat):
    """HB_PLAYER lines of the last open onward, as (epoch, text)."""
    ev = []
    for line in logcat.splitlines():
        m = re.match(r"(\d\d-\d\d \d\d:\d\d:\d\d\.\d+)\s+\d+\s+\d+ \w HB_PLAYER: (.*)", line)
        if m:
            ev.append((epoch(m.group(1)), m.group(2)))
    last = max((i for i, (_, t) in enumerate(ev) if t.startswith("open ")), default=None)
    return ev[last:] if last is not None else []


def audio_frames(logcat, since):
    """Frames AudioTrack reports delivered at its stop, after `since` (epoch)."""
    best = 0
    for line in logcat.splitlines():
        m = re.match(r"(\d\d-\d\d \d\d:\d\d:\d\d\.\d+).*AudioTrack: stop\(\d+\): called with (\d+) frames delivered", line)
        if m and epoch(m.group(1)) >= since:
            best = max(best, int(m.group(2)))
    return best


def analyse(vid, device_dir=None):
    d = device_dir or OUT / vid
    src = SERVE / f"real_{vid}.mp4"
    prof = json.loads((PROFILES / f"real_{vid}.json").read_text())
    logcat = (d / "logcat.txt").read_text(errors="replace")
    ev = player_events(logcat)
    res = {"video": vid, "duration_s": prof["duration"], "events": [t for _, t in ev]}
    if not ev:
        res.update(verdict="NO-PLAYER-LOG", end_of_media=False)
        return res
    opened = ev[0][0]
    ended = next(((t, x) for t, x in ev if x.startswith("ended ")), None)
    closed = next(((t, x) for t, x in ev if x.startswith("close")), None)
    m = ended and re.search(r"at=(\d+) length=(\d+).*output=(\w+)", ended[1])
    at, length, output = (int(m.group(1)), int(m.group(2)), m.group(3) == "true") if m else (None, None, False)
    res.update(
        end_of_media=bool(m and output and "end of media" in (closed[1] if closed else "") and abs(length - at) <= END_TOLERANCE_MS),
        ended_at_ms=at, length_ms=length, short_by_ms=None if m is None else length - at,
        close_reason=closed[1] if closed else None, wall_open_to_close_s=round(closed[0] - opened, 1) if closed else None,
        errors=[t for _, t in ev if t.startswith(("error", "nothing playable"))])
    frames = audio_frames(logcat, opened)
    res.update(audio_frames=frames, audio_s_at_48k=round(frames / OUT_RATE, 2),
               audio_vs_length=round(frames / OUT_RATE / (length / 1000), 3) if length else None)
    capdoc = json.loads((d / "input-captures.json").read_text())
    clock0, caps = capdoc["host_start_wall"], capdoc["captures"]
    rows = []
    for c in caps:
        shown = (c.get("foreground") or "").find("VideoPlayerActivity") >= 0
        t = c["started"] - clock0          # seconds on the coordinator's input clock
        row = {"label": c["label"], "input_clock_s": round(t, 1), "player_in_front": shown}
        if shown:
            r = vrc.compare(d / c["file"], src, max(t + LEAD_GUESS_S, 0.0), search=SEARCH_S)
            row.update(best_media_s=r["best_time"], lead_s=round(r["best_time"] - t, 2), verdict=r["verdict"], corr=r["corr"],
                       mad=r["mad"], warnings=r["warnings"])
        rows.append(row)
    res["captures"] = rows
    leads = [r["lead_s"] for r in rows if "lead_s" in r and r["verdict"] in ("PASS", "WEAK")]
    res["lead_spread_s"] = round(max(leads) - min(leads), 2) if len(leads) > 1 else None
    return res


def row(res):
    cs = res.get("captures", [])
    pics = " ".join(f"{r['verdict']}({r['corr'] if r['corr'] is not None else 'n/a'}/{r['mad']:.0f})" if "verdict" in r
                    else ("gone" if not r["player_in_front"] else "?") for r in cs)
    return (f"{res['video']}: end={'yes' if res.get('end_of_media') else 'NO'} at={res.get('ended_at_ms')}/{res.get('length_ms')} ms "
            f"wall={res.get('wall_open_to_close_s')} s audio={res.get('audio_vs_length')} leadspread={res.get('lead_spread_s')} "
            f"errors={res.get('errors')} pics: {pics}")


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("mode", choices=["run", "analyse"])
    ap.add_argument("ids", nargs="*")
    ap.add_argument("--device", default="chromecast-test-01")
    ap.add_argument("--apk")
    args = ap.parse_args()
    ids = args.ids or sorted(p.stem.removeprefix("real_") for p in PROFILES.glob("real_*.json"))
    apk = Path(args.apk) if args.apk else latest_apk()
    for vid in ids:
        if args.mode == "run":
            job, status = submit(vid, args.device, apk)
            print(f"{vid}: {job} {status}", flush=True)
            fetch(vid, job)
        res = analyse(vid)
        if args.mode == "run":
            res.update(job=job, job_status=status, apk=str(apk))
        (OUT / vid / "result.json").write_text(json.dumps(res, indent=1) + "\n")
        print(row(res), flush=True)


if __name__ == "__main__":
    main()
