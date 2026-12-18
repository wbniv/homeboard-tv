#!/usr/bin/env python3
"""Host-side MKV conversion check: no phone, no Cast device.

For each fixture written by dev/mkv-fixtures.sh it makes the MP4 a converter would have
to produce, with ffmpeg standing in for the converter, then checks that MP4:

  * ffprobe and a full ffmpeg decode accept it; video and audio durations agree
  * where the moov index sits (before or after mdat)
  * audio/video sync, from the fixtures' white-frame flash and 1 kHz beep every 5 s
  * desktop Google Chrome (headless) plays it over HTTP with byte ranges: start,
    advance, seek to 70 % and resume, with every range request logged and the
    server rate-limited to a Wi-Fi-like speed

ffmpeg is a stand-in. The phone's MkvPreparation uses Android's MediaExtractor and
MediaMuxer, which cannot run on the host; its own output is a device check (see
docs/testing/2026-12-18-nest-mkv-conversion.md).

usage: dev/mkv-host-check.py [--fixtures DIR] [--out DIR] [--rate MBYTES_PER_S]
                             [--only NAME ...] [--no-chrome] [--summarize]

--summarize prints the Markdown tables from an existing results.json without rerunning.
"""
import argparse
import http.server
import json
import os
import re
import shutil
import socketserver
import subprocess
import sys
import tempfile
import threading
import time
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import parse_qs, urlparse

ROOT = Path(__file__).resolve().parent.parent


def log(msg):
    print(f"{datetime.now(timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')} {msg}", flush=True)


def run(cmd, **kw):
    return subprocess.run(cmd, capture_output=True, text=True, **kw)


# ---------------------------------------------------------------- conversions
# Each fixture maps to the conversions a phone-side converter would need. "remux" copies
# both streams (what MkvPreparation does); the others are the extra work the refused
# fixtures would need before a Cast receiver or browser could play them.
COPY = ["-c", "copy"]
CONVERSIONS = {
    "h264_aac.mkv": [("remux", ["-map", "0:v:0", "-map", "0:a:0", *COPY]),
                     ("remux_faststart", ["-map", "0:v:0", "-map", "0:a:0", *COPY, "-movflags", "+faststart"])],
    "h264_aac_live.mkv": [("remux", ["-map", "0:v:0", "-map", "0:a:0", *COPY])],
    "long_h264_aac.mkv": [("remux", ["-map", "0:v:0", "-map", "0:a:0", *COPY]),
                          ("remux_faststart", ["-map", "0:v:0", "-map", "0:a:0", *COPY, "-movflags", "+faststart"])],
    "h264_ac3.mkv": [("remux", ["-map", "0:v:0", "-map", "0:a:0", *COPY]),
                     ("audio_to_aac", ["-map", "0:v:0", "-map", "0:a:0", "-c:v", "copy", "-c:a", "aac", "-ac", "2", "-b:a", "192k"])],
    "h264_eac3.mkv": [("remux", ["-map", "0:v:0", "-map", "0:a:0", *COPY]),
                      ("audio_to_aac", ["-map", "0:v:0", "-map", "0:a:0", "-c:v", "copy", "-c:a", "aac", "-ac", "2", "-b:a", "192k"])],
    "hevc_aac.mkv": [("remux", ["-map", "0:v:0", "-map", "0:a:0", *COPY, "-tag:v", "hvc1"]),
                     ("video_to_h264", ["-map", "0:v:0", "-map", "0:a:0", "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
                                        "-pix_fmt", "yuv420p", "-c:a", "copy"])],
    "h264_aac_2audio.mkv": [("remux_all_audio", ["-map", "0:v:0", "-map", "0:a", *COPY]),
                            ("remux_first_audio", ["-map", "0:v:0", "-map", "0:a:0", *COPY])],
    "h264_aac_srt.mkv": [("remux_av_vtt", ["-map", "0:v:0", "-map", "0:a:0", *COPY])],
    "h264_aac_ass_font.mkv": [("remux_av_vtt", ["-map", "0:v:0", "-map", "0:a:0", *COPY])],
}


def convert(src, kind, args, out_dir):
    out = out_dir / f"{src.stem}.{kind}.mp4"
    t = time.monotonic()
    r = run(["ffmpeg", "-y", "-hide_banner", "-nostdin", "-loglevel", "error", "-i", str(src), *args, "-f", "mp4", str(out)])
    took = time.monotonic() - t
    res = {"kind": kind, "file": out.name, "ok": r.returncode == 0, "stderr": r.stderr.strip()[-400:], "seconds": round(took, 2)}
    if kind.endswith("_vtt") and r.returncode == 0:
        vtt = out_dir / f"{src.stem}.vtt"
        v = run(["ffmpeg", "-y", "-hide_banner", "-nostdin", "-loglevel", "error", "-i", str(src), "-map", "0:s:0", "-c:s", "webvtt", str(vtt)])
        res["vtt"] = vtt.name if v.returncode == 0 else None
        res["vtt_stderr"] = v.stderr.strip()[-300:]
    return out, res


# ---------------------------------------------------------------- validation
def boxes(path):
    """Top-level MP4 boxes: [(type, offset, size)]."""
    out, size_total = [], path.stat().st_size
    with open(path, "rb") as f:
        pos = 0
        while pos + 8 <= size_total:
            f.seek(pos)
            hdr = f.read(8)
            size, typ = int.from_bytes(hdr[:4], "big"), hdr[4:8].decode("latin-1")
            if size == 1:
                size = int.from_bytes(f.read(8), "big")
            elif size == 0:
                size = size_total - pos
            if size < 8:
                out.append(("INVALID", pos, size))
                break
            out.append((typ, pos, size))
            pos += size
    return out


def probe(path):
    r = run(["ffprobe", "-v", "error", "-print_format", "json", "-show_format", "-show_streams", str(path)])
    if r.returncode:
        return {"error": r.stderr.strip()[-300:]}
    j = json.loads(r.stdout)
    streams = []
    for s in j.get("streams", []):
        streams.append({k: s.get(k) for k in ("codec_type", "codec_name", "profile", "width", "height", "channels",
                                               "sample_rate", "start_time", "duration", "nb_frames")}
                       | {"language": s.get("tags", {}).get("language")})
    fmt = j.get("format", {})
    return {"format": fmt.get("format_name"), "duration": fmt.get("duration"), "size": int(fmt.get("size", 0)), "streams": streams}


def decode_errors(path):
    r = run(["ffmpeg", "-hide_banner", "-nostdin", "-v", "error", "-i", str(path), "-map", "0:v?", "-map", "0:a?", "-f", "null", "-"])
    lines = [l for l in r.stderr.splitlines() if l.strip()]
    return {"exit": r.returncode, "errors": len(lines), "first": lines[:2]}


def window(start, length):
    """Input options to analyse only part of a long file, keeping its own timestamps."""
    return [] if start is None else ["-ss", str(start), "-t", str(length), "-copyts"]


def flashes(path, start=None, length=None):
    r = run(["ffmpeg", "-hide_banner", "-nostdin", *window(start, length), "-i", str(path), "-map", "0:v:0", "-vf",
             "signalstats,metadata=print:key=lavfi.signalstats.YAVG:file=-", "-f", "null", "-"])
    times, t = [], None
    for line in r.stdout.splitlines():
        m = re.search(r"pts_time:([-\d.]+)", line)
        if m:
            t = float(m.group(1))
            continue
        m = re.search(r"YAVG=([\d.]+)", line)
        if m and t is not None and float(m.group(1)) > 200 and (not times or t - times[-1] > 1):
            times.append(t)
    return times


def beeps(path, start=None, length=None):
    """Beep onsets at 10 ms resolution, from per-chunk RMS level."""
    r = run(["ffmpeg", "-hide_banner", "-nostdin", *window(start, length), "-i", str(path), "-map", "0:a:0", "-af",
             "aresample=48000,asetnsamples=480,astats=metadata=1:reset=1,ametadata=print:key=lavfi.astats.Overall.RMS_level:file=-",
             "-f", "null", "-"])
    times, t, quiet = [], None, True
    for line in r.stdout.splitlines():
        m = re.search(r"pts_time:([-\d.]+)", line)
        if m:
            t = float(m.group(1))
            continue
        m = re.search(r"RMS_level=(-?[\d.]+|-inf)", line)
        if m and t is not None:
            level = -999.0 if m.group(1) == "-inf" else float(m.group(1))
            if level > -30 and quiet:
                times.append(t)
                quiet = False
            elif level < -50:
                quiet = True
    return times


def sync(path):
    """Pairs each flash with the nearest beep. Files over 5 minutes are checked in their first and
    last minute, which is where drift would show."""
    try:
        duration = float(probe(path).get("duration") or 0)
    except (TypeError, ValueError):
        duration = 0
    if duration > 300:
        spans = [(0, 60), (int(duration) - 60, 60)]
    else:
        spans = [(None, None)]
    v, a = [], []
    for start, length in spans:
        v += flashes(path, start, length)
        a += beeps(path, start, length)
    pairs = []
    for ft in v:
        if a:
            nearest = min(a, key=lambda x: abs(x - ft))
            if abs(nearest - ft) < 1:
                pairs.append(round((nearest - ft) * 1000))
    return {"flashes": len(v), "beeps": len(a), "windows": [w for w in spans if w[0] is not None],
            "offsets_ms": pairs[:8] + (["…"] if len(pairs) > 8 else []),
            "max_abs_ms": max((abs(p) for p in pairs), default=None), "paired": len(pairs)}


def validate(path):
    p = probe(path)
    bx = boxes(path)
    order = [b[0] for b in bx]
    moov = next((b for b in bx if b[0] == "moov"), None)
    mdat = next((b for b in bx if b[0] == "mdat"), None)
    where = None
    if moov and mdat:
        where = "start" if moov[1] < mdat[1] else "end"
    durs = {s["codec_type"]: float(s["duration"]) for s in p.get("streams", []) if s.get("duration")}
    return {"probe": p, "boxes": order, "moov": where, "moov_bytes": moov[2] if moov else None,
            "decode": decode_errors(path), "sync": sync(path),
            "av_duration_gap_ms": round(abs(durs["video"] - durs["audio"]) * 1000) if {"video", "audio"} <= durs.keys() else None}


# ---------------------------------------------------------------- browser check
PAGE = """<!doctype html><meta charset=utf-8><title>mkv-host-check</title>
<video id=v preload=auto playsinline></video>
<script>
const q = new URLSearchParams(location.search), v = document.getElementById('v');
const t0 = performance.now(), ev = [], rep = {src: q.get('src')};
let phase = 'start', done = false;
const now = () => Math.round(performance.now() - t0);
function mark(n) { ev.push([n, now()]); return fetch('/mark?ev=' + n, {cache: 'no-store'}); }
function finish(status) {
  if (done) return; done = true;
  const tt = v.textTracks[0];
  Object.assign(rep, {status, events: ev, error: v.error && {code: v.error.code, message: v.error.message},
    duration: v.duration, width: v.videoWidth, height: v.videoHeight,
    audioBytes: v.webkitAudioDecodedByteCount, videoFrames: v.webkitDecodedFrameCount,
    textCues: tt && tt.cues ? tt.cues.length : null, currentTime: v.currentTime});
  fetch('/result', {method: 'POST', body: JSON.stringify(rep)});
}
if (q.get('vtt')) { const t = document.createElement('track'); t.kind = 'subtitles'; t.src = q.get('vtt'); t.default = true; v.appendChild(t); }
for (const n of ['loadedmetadata', 'playing', 'seeked', 'waiting']) v.addEventListener(n, () => mark(n));
v.addEventListener('error', () => finish('error'));
v.addEventListener('timeupdate', async () => {
  if (phase === 'start' && v.currentTime >= 1.0) {
    phase = 'seek'; rep.seekTarget = Math.floor(v.duration * 0.7); await mark('seek');
    v.currentTime = rep.seekTarget;
  } else if (phase === 'seek' && v.currentTime >= rep.seekTarget + 1.0) {
    phase = 'done'; await mark('resumed'); finish('ok');
  }
});
v.addEventListener('ended', () => finish(phase === 'done' ? 'ok' : 'ended-early'));
v.src = q.get('src');
v.play().catch(e => { rep.playError = String(e); });
</script>"""

MIME = {".mp4": "video/mp4", ".mkv": "video/x-matroska", ".vtt": "text/vtt", ".html": "text/html"}


class Harness:
    def __init__(self, media_dir, rate):
        self.media_dir, self.rate = media_dir, rate
        self.log, self.lock = [], threading.Lock()
        self.result, self.done = None, threading.Event()
        harness = self

        class Handler(http.server.BaseHTTPRequestHandler):
            protocol_version = "HTTP/1.1"

            def log_message(self, *a):
                pass

            def _record(self, t=None, **kw):
                with harness.lock:
                    harness.log.append({"t": time.monotonic() if t is None else t, **kw})

            def do_POST(self):
                body = self.rfile.read(int(self.headers.get("Content-Length", 0)))
                self.send_response(204); self.send_header("Content-Length", "0"); self.end_headers()
                harness.result = json.loads(body)
                harness.done.set()

            def do_GET(self):
                u = urlparse(self.path)
                if u.path == "/play.html":
                    data = PAGE.encode()
                    self.send_response(200); self.send_header("Content-Type", "text/html"); self.send_header("Content-Length", str(len(data)))
                    self.end_headers(); self.wfile.write(data); return
                if u.path == "/mark":
                    self._record(mark=parse_qs(u.query).get("ev", ["?"])[0])
                    self.send_response(204); self.send_header("Content-Length", "0"); self.end_headers(); return
                path = harness.media_dir / Path(u.path).name
                if not path.is_file():
                    self.send_response(404); self.send_header("Content-Length", "0"); self.end_headers(); return
                size = path.stat().st_size
                rng = self.headers.get("Range")
                start, end, status = 0, size - 1, 200
                if rng:
                    m = re.match(r"bytes=(\d*)-(\d*)", rng)
                    if m and m.group(1):
                        start = int(m.group(1)); end = int(m.group(2)) if m.group(2) else size - 1
                    elif m and m.group(2):
                        start = max(0, size - int(m.group(2)))
                    end = min(end, size - 1); status = 206
                self.send_response(status)
                self.send_header("Content-Type", MIME.get(path.suffix, "application/octet-stream"))
                self.send_header("Accept-Ranges", "bytes"); self.send_header("Cache-Control", "no-store")
                self.send_header("Content-Length", str(end - start + 1))
                if status == 206:
                    self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
                self.end_headers()
                sent, t_start = 0, time.monotonic()  # a request is attributed to the phase it started in
                try:
                    with open(path, "rb") as f:
                        f.seek(start)
                        while sent < end - start + 1:
                            chunk = f.read(min(65536, end - start + 1 - sent))
                            self.wfile.write(chunk); sent += len(chunk)
                            # Deliberate rate limit: model the phone's Wi-Fi, not localhost.
                            ahead = sent / harness.rate - (time.monotonic() - t_start)
                            if ahead > 0:
                                time.sleep(ahead)
                except (BrokenPipeError, ConnectionResetError):
                    pass
                self._record(t=t_start, file=path.name, range=rng, start=start, sent=sent, size=size)

        class Server(socketserver.ThreadingMixIn, http.server.HTTPServer):
            daemon_threads = True
            allow_reuse_address = True

            def handle_error(self, request, client_address):
                # Ending Chrome resets its idle keep-alive connections mid-readline; that is expected.
                if not isinstance(sys.exc_info()[1], ConnectionResetError):
                    super().handle_error(request, client_address)

        self.server = Server(("127.0.0.1", 0), Handler)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.port = self.server.server_address[1]

    def play(self, media, vtt=None, deadline=120):
        self.log, self.result = [], None
        self.done.clear()
        url = f"http://127.0.0.1:{self.port}/play.html?src=/{media}" + (f"&vtt=/{vtt}" if vtt else "")
        profile = tempfile.mkdtemp(prefix="mkv-chrome-", dir=os.environ.get("TMPDIR"))
        t0 = time.monotonic()
        chrome = subprocess.Popen(["google-chrome", "--headless=new", "--no-first-run", "--no-default-browser-check",
                                   f"--user-data-dir={profile}", "--autoplay-policy=no-user-gesture-required",
                                   "--disable-gpu", "--mute-audio", url],
                                  stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        finished = self.done.wait(deadline)  # failure guard only: success is the page's POST
        chrome.terminate()
        try:
            chrome.wait(10)
        except subprocess.TimeoutExpired:
            chrome.kill()
        shutil.rmtree(profile, ignore_errors=True)
        res = self.result or {"status": "timeout"}
        res["finished"] = finished
        # Attribute bytes to phases using the page's marks.
        phase, acc = "to_playing", {"to_playing": [0, 0], "playing_to_seek": [0, 0], "seek_to_resumed": [0, 0], "after": [0, 0]}
        nxt = {"playing": "playing_to_seek", "seek": "seek_to_resumed", "resumed": "after"}
        ranges = []
        for e in sorted(self.log, key=lambda e: e["t"]):
            if "mark" in e:
                phase = nxt.get(e["mark"], phase)
                ranges.append(f"[{e['mark']}]")
            elif e.get("file") == media:
                acc[phase][0] += 1; acc[phase][1] += e["sent"]
                ranges.append(f"{e['start']}+{e['sent']}")
        res["requests"] = {k: {"count": v[0], "bytes": v[1]} for k, v in acc.items()}
        res["range_log"] = ranges[:24]
        res["wall_s"] = round(time.monotonic() - t0, 2)
        return res


def verdict(c):
    if not c or c.get("status") != "ok":
        return "FAIL"
    if not c.get("width") or not c.get("videoFrames"):
        return "FAIL (no picture)"
    if not c.get("audioBytes"):
        return "FAIL (no sound)"
    return "PASS"


def mb(n):
    return f"{n / 1e6:.2f}\u00a0MB"


def summarize(report):
    print(f"ffmpeg: {report['ffmpeg']}  \nchrome: {report['chrome']}  \nserver rate limit: {report['rate_MBps']}\u00a0MB/s\n")
    print("| Fixture | Output | Streams | moov | Decode errors | A/V gap at end | Sync, worst | Chrome | Start → playing | Seek → resumed | Requests before playing | Range pattern |")
    print("|---|---|---|---|---|---|---|---|---|---|---|---|")
    for name, e in report["fixtures"].items():
        rows = [("original MKV", None, e.get("source_chrome"), e["source"], e["source_sync"])]
        for o in e["outputs"]:
            if not o["ok"]:
                rows.append((o["kind"], None, None, {"streams": []}, {}))
                continue
            rows.append((o["kind"], o["check"], o.get("chrome"), o["check"]["probe"], o["check"]["sync"]))
        for kind, chk, c, p, sy in rows:
            streams = " + ".join(f"{s['codec_name']}" + (f" {s['channels']}ch" if s.get("channels") else "")
                                 for s in p.get("streams", []))
            ev = {}
            for n, t in (c or {}).get("events") or []:
                ev.setdefault(n, t)  # first occurrence: "playing" fires again after the seek
            def gap(a, b):
                return f"{(ev[b] - ev[a])}\u00a0ms" if a in ev and b in ev else "—"
            start = f"{ev['playing']}\u00a0ms" if "playing" in ev else "—"
            req = c["requests"]["to_playing"] if c else None
            pattern = " ".join(x for x in (c or {}).get("range_log", []) if not x.startswith("[w"))[:90] if c else "—"
            verdict = (c or {}).get("verdict", "not run")
            if c and c.get("error"):
                verdict += f" (error {c['error']['code']})"
            if c and c.get("textCues") is not None:
                verdict += f", {c['textCues']} cue(s)"
            print(f"| {name} | {kind} | {streams} | {chk['moov'] if chk else '—'} | "
                  f"{chk['decode']['errors'] if chk else '—'} | {str(chk['av_duration_gap_ms']) + chr(160) + 'ms' if chk and chk['av_duration_gap_ms'] is not None else '—'} | "
                  f"{str(sy.get('max_abs_ms')) + chr(160) + 'ms' if sy.get('max_abs_ms') is not None else '—'} ({sy.get('paired', 0)}/{sy.get('flashes', 0)}) | "
                  f"{verdict} | {start} | {gap('seek', 'resumed')} | "
                  f"{(str(req['count']) + ', ' + mb(req['bytes'])) if req else '—'} | `{pattern}` |")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--fixtures", type=Path, default=ROOT / "artifacts/mkv-fixtures")
    ap.add_argument("--out", type=Path, default=ROOT / "artifacts/mkv-host-check")
    ap.add_argument("--rate", type=float, default=4.0, help="server rate limit in MB/s (default 4, about 32 Mbit/s)")
    ap.add_argument("--only", nargs="*", help="fixture names to run")
    ap.add_argument("--no-chrome", action="store_true")
    ap.add_argument("--summarize", action="store_true", help="print tables from an existing results.json")
    a = ap.parse_args()
    if a.summarize:
        summarize(json.loads((a.out / "results.json").read_text()))
        return
    for tool in ("ffmpeg", "ffprobe") + (() if a.no_chrome else ("google-chrome",)):
        if not shutil.which(tool):
            sys.exit(f"{tool} not found")
    a.out.mkdir(parents=True, exist_ok=True)
    names = [n for n in CONVERSIONS if (a.fixtures / n).is_file() and (not a.only or n in a.only)]
    missing = [n for n in CONVERSIONS if not (a.fixtures / n).is_file()]
    if missing:
        log(f"missing fixtures (run dev/mkv-fixtures.sh): {' '.join(missing)}")
    harness = None if a.no_chrome else Harness(a.out, a.rate * 1_000_000)
    results = a.out / "results.json"
    previous = json.loads(results.read_text())["fixtures"] if results.is_file() else {}
    report = {"generated": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"), "rate_MBps": a.rate,
              "ffmpeg": run(["ffmpeg", "-version"]).stdout.splitlines()[0],
              "chrome": None if a.no_chrome else run(["google-chrome", "--version"]).stdout.strip(),
              "fixtures": dict(previous)}  # --only updates its fixtures and keeps the rest
    for name in names:
        src = a.fixtures / name
        log(f"fixture {name}")
        entry = {"source": probe(src), "source_sync": sync(src), "outputs": []}
        if harness:
            shutil.copy(src, a.out / name)
            entry["source_chrome"] = harness.play(name)
            entry["source_chrome"]["verdict"] = verdict(entry["source_chrome"])
            (a.out / name).unlink()
        for kind, args in CONVERSIONS[name]:
            out, res = convert(src, kind, args, a.out)
            if res["ok"]:
                res["check"] = validate(out)
                if harness:
                    c = harness.play(out.name, vtt=res.get("vtt"))
                    c["verdict"] = verdict(c)
                    res["chrome"] = c
                log(f"  {kind}: moov {res['check']['moov']}, sync max {res['check']['sync']['max_abs_ms']} ms, "
                    f"chrome {res.get('chrome', {}).get('verdict')}")
            else:
                log(f"  {kind}: conversion failed: {res['stderr']}")
            entry["outputs"].append(res)
        report["fixtures"][name] = entry
        results.write_text(json.dumps(report, indent=1))  # after each fixture, so a long run keeps its progress
    log(f"wrote {results}")
    summarize(report)


if __name__ == "__main__":
    main()
