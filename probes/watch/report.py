#!/usr/bin/env python3
"""Turns Part 1 watch-together probe results into the plan's tables (docs/plans/2026-12-18-watch-together-measurements.md).

Reads every run directory under RESULTS (default ~/tmp/watch-measure/results) that probes/watch/run.sh wrote, and prints
Markdown: per run and browser, the time to first picture, stalls, bytes each home sent and received (its router's
counters), and for route C the peers, direct or relayed; then step 2 against the design's best possible times, and
step 4's census of every address the browser containers contacted (from their packet captures, read with tcpdump in
the probe image).

Usage: probes/watch/report.py [RESULTS] [--runs NAME,NAME] [--no-census]
"""
import json
import re
import subprocess
import sys
from collections import Counter, defaultdict
from pathlib import Path

IMAGE = 'homeboard-watch-probe:part1'
SERVICE, RELAY = '198.18.0.10', '198.18.0.20'
MDNS = '224.0.0.251'  # multicast DNS: link-local, never leaves the home network
ROUTERS = {f'198.18.0.10{n}': f'home {n} (browser b{n})' for n in range(1, 5)}
NBSP = '\u00a0'


def load_jsonl(path):
    if not path.exists():
        return []
    out = []
    for line in path.read_text().splitlines():
        try:
            out.append(json.loads(line))
        except json.JSONDecodeError:
            pass  # a line cut short when the container stopped
    return out


def mb(n):
    return f'{n / 1e6:,.1f}{NBSP}MB' if n is not None else '–'


def secs(ms):
    return f'{ms / 1000:.1f}{NBSP}s' if ms is not None else '–'


def best_time_s(size_bytes, host_mbit, friend_mbit, friends=3):
    """The design's arithmetic limit: the host must send one copy, and all uploads together must send one per friend."""
    s = size_bytes * 8 / 1e6
    return max(s / host_mbit, friends * s / (host_mbit + friends * friend_mbit))


def browser_row(run_dir, b, run):
    summary_path = run_dir / f'{b}-summary.json'
    if not summary_path.exists():
        return None
    s = json.loads(summary_path.read_text())
    events = {e['kind']: e for e in reversed(s.get('events', []))}  # first occurrence wins
    router = load_jsonl(run_dir / f'h{b[1:]}-router.jsonl')
    up = router[-1]['up'] - router[0]['up'] if len(router) > 1 else None
    down = router[-1]['down'] - router[0]['down'] if len(router) > 1 else None
    first = s.get('firstFrameAt')
    stalls = s.get('stalls', [])
    open_stall = None
    evs = s.get('events', [])
    if evs and any(e['kind'] == 'stall-start' for e in evs):
        last_start = max((e['t'] for e in evs if e['kind'] == 'stall-start'), default=None)
        last_end = max((e['t'] for e in evs if e['kind'] == 'stall-end'), default=0)
        if last_start and last_start > last_end:
            open_stall = last_start
    peers = [p for p in s.get('peers', []) if p.get('state') == 'connected']
    torrent = s.get('torrent') or {}
    sample = s.get('sample') or {}
    row = {
        'b': b, 'role': s['role'], 'outcome': s.get('outcome'),
        'join_to_source': (s['sourceAt'] - s['startedAt']) if s.get('sourceAt') else None,
        'ttfp': (first - s['sourceAt']) if first and s.get('sourceAt') else None,
        'stalls': len(stalls) + (1 if open_stall else 0),
        'stall_ms': sum(x['ms'] for x in stalls),
        'longest_ms': max([x['ms'] for x in stalls], default=0),
        'open_stall': open_stall,
        'ended': 'video-ended' in events,
        'pos': sample.get('pos'),
        'up': up, 'down': down,
        'direct': sum(1 for p in peers if not p['relayed']), 'relayed': sum(1 for p in peers if p['relayed']),
        'pairs': sorted({f"{p['local'].split()[0]}→{p['remote'].split()[0]}" for p in peers}),
        't_downloaded': torrent.get('downloaded'), 't_uploaded': torrent.get('uploaded'),
        'torrent_done_at': s.get('torrentDoneAt'), 'error': s.get('error'),
        'upload_ms': events.get('upload-done', {}).get('ms'),
        'seed_ready_at': events.get('seed-ready', {}).get('t'),
        'seed_ms': (events['seed-ready']['t'] - events['seed-start']['t']) if 'seed-ready' in events and 'seed-start' in events else None,
        'metadata': 'metadata' in events, 'magnet_at': events.get('magnet', {}).get('t'),
        'relay': s.get('relay'), 'video_error': events.get('video-error'),
    }
    return row


def run_table(run_dir):
    run = json.loads((run_dir / 'run.json').read_text())
    rows = [r for r in (browser_row(run_dir, f'b{n}', run) for n in range(1, 5)) if r]
    print(f"\n### Run `{run['label']}`\n")
    print(f"Route {run['route']}, {run['video']} ({mb(run['videoBytes'])}), host {run['hostUpMbit']}{NBSP}Mbit/s up, "
          f"friends {run['friendUpMbit']}{NBSP}Mbit/s up, friends pass on: {'yes' if run['share'] else 'no'}, "
          f"strict home: {run['strictHome'] or 'none'}, relay: {'yes' if run['relay'] else 'no'}, cap {run['capS']}{NBSP}s. "
          f"Exit codes: {(run_dir / 'exit-codes.txt').read_text().strip() if (run_dir / 'exit-codes.txt').exists() else '?'}\n")
    print('| Browser | Role | Time to first picture | Stalls (count, total, longest) | Played to | Home sent | Home received | Peers direct / relayed | Outcome |')
    print('| --- | --- | --- | --- | --- | --- | --- | --- | --- |')
    for r in rows:
        stall = f"{r['stalls']}, {secs(r['stall_ms'])}, {secs(r['longest_ms'])}"
        if r['open_stall']:
            stall += ' (one still open at the end)'
        played = 'the end' if r['ended'] else (f"{r['pos']:.0f}{NBSP}s" if r['pos'] is not None else '–')
        peers = f"{r['direct']} / {r['relayed']}" if run['route'] == 'C' else '–'
        outcome = r['outcome'] + (f"; error: {r['error'][:80]}" if r['error'] else '') + (f"; video error {r['video_error']}" if r['video_error'] else '')
        print(f"| {r['b']} | {r['role']} | {secs(r['ttfp'])} | {stall} | {played} | {mb(r['up'])} | {mb(r['down'])} | {peers} | {outcome} |")
    host = next((r for r in rows if r['role'] == 'host'), None)
    notes = []
    if run['route'] == 'A' and host and host['upload_ms']:
        notes.append(f"Host's upload to storage took {secs(host['upload_ms'])} "
                     f"({run['videoBytes'] * 8 / host['upload_ms'] / 1e3:.2f}{NBSP}Mbit/s); friends started when it finished.")
    if run['route'] == 'B':
        stats_path = run_dir / 'relay-stats.json'
        if stats_path.exists() and stats_path.read_text().strip():
            st = json.loads(stats_path.read_text())
            if st.get('started'):
                notes.append(f"Service memory: at most {mb(st['peakHeldBytes'])} ({st['peakHeldPieces']} pieces of 1{NBSP}MiB, window {st['windowPieces']}); "
                             f"received {mb(st['received'])} from the host, sent {mb(st['sent'])} to viewers, {st['aborted']} viewer streams ended early.")
        if host and host['relay']:
            rl = host['relay']
            if rl.get('doneAt'):
                notes.append(f"Host finished sending after {secs(rl['doneAt'] - rl['startedAt'])}; its two sending lanes together spent {secs(rl['waitedMs'])} held back until the memory window moved on.")
    if run['route'] == 'C':
        if host and host['seed_ms'] is not None:
            notes.append(f"Host hashed the file in {secs(host['seed_ms'])} before it could share it.")
        for r in rows:
            if r['role'] == 'friend':
                done = secs(r['torrent_done_at'] - host['seed_ready_at']) if r['torrent_done_at'] and host and host['seed_ready_at'] else 'not complete'
                notes.append(f"{r['b']}: got {mb(r['t_downloaded'])}, passed on {mb(r['t_uploaded'])}, whole file {done} after the host could share; "
                             f"metadata {'arrived' if r['metadata'] else 'never arrived'}; pairs {', '.join(r['pairs']) or 'none'}.")
            else:
                notes.append(f"{r['b']} (host): passed on {mb(r['t_uploaded'])} ({(r['t_uploaded'] or 0) / run['videoBytes']:.2f} copies); pairs {', '.join(r['pairs']) or 'none'}.")
    for n in notes:
        print(f'- {n}')
    return run, rows


def step2(results, runs):
    names = [n for n in runs if n.startswith('2') or n in ('1-c',)]
    names.sort(key=lambda n: (runs[n][0].get('play', 1), runs[n][0]['hostUpMbit'], runs[n][0]['friendUpMbit'] if runs[n][0]['share'] else 0))
    if not names:
        return
    print('\n### Step 2 against the design\'s best possible times\n')
    print('Best possible: the host sends at least one copy, and all uploads together send one copy per friend '
          '(the design\'s arithmetic, applied to this file). Measured: from the moment the host could share (hashing done) '
          'until the last friend had the whole file. "Watching" friends stream from the start (WebTorrent\'s sequential '
          'order); "download only" friends take the rarest piece first and play nothing, as when the file spreads before the evening.\n')
    print('| Run | Friends | Host up | Friends up | Best possible, this file | Measured, last friend complete | Measured ÷ best | Friends\' stalls (count, total) | Same arithmetic for the design\'s 2.0 GiB |')
    print('| --- | --- | --- | --- | --- | --- | --- | --- | --- |')
    for name in names:
        run, rows = runs[name]
        friend_up = run['friendUpMbit'] if run['share'] else 0
        best = best_time_s(run['videoBytes'], run['hostUpMbit'], friend_up)
        host = next((r for r in rows if r['role'] == 'host'), None)
        if host is None:
            continue  # a run still in progress, or one that lost its host
        dones = [r['torrent_done_at'] for r in rows if r['role'] == 'friend']
        measured = (max(dones) - host['seed_ready_at']) / 1000 if dones and all(dones) and host['seed_ready_at'] else None
        design = best_time_s(2 * 1024 ** 3, run['hostUpMbit'], friend_up) / 60
        friends = [r for r in rows if r['role'] == 'friend']
        stalls = f"{sum(r['stalls'] for r in friends)}, {secs(sum(r['stall_ms'] for r in friends))}" if run.get('play', 1) else '–'
        mode = 'watching' if run.get('play', 1) else 'download only'
        print(f"| `{run['label']}` | {mode} | {run['hostUpMbit']}{NBSP}Mbit/s | {friend_up}{NBSP}Mbit/s | {best / 60:.1f}{NBSP}min | "
              f"{f'{measured / 60:.1f}{NBSP}min' if measured else 'not complete'} | {f'{measured / best:.2f}' if measured else '–'} | {stalls} | {design:.0f}{NBSP}min |")


def census(results, names):
    print('\n### Step 4: every address the browser containers contacted\n')
    print('From each browser container\'s packet capture (all interfaces, so the container\'s own DNS lookups are included). '
          f'Known: `{SERVICE}` the test service, `{RELAY}` the STUN/TURN server, `198.18.0.101`–`104` the four homes\' routers '
          '(the other browsers\' public addresses), `10.201.N.254` the home\'s own router, `127.0.0.11` Docker\'s DNS inside the container, '
          f'`{MDNS}:5353` multicast DNS, which Chrome uses to announce the hidden `.local` names of its WebRTC host addresses and which '
          'never leaves the home network.\n')
    print('| Run | Browser | Address:port (protocol, packets) | DNS names asked | Anything else? |')
    print('| --- | --- | --- | --- | --- |')
    for name in names:
        run_dir = results / name
        for n in range(1, 5):
            pcap = run_dir / f'b{n}.pcap'
            if not pcap.exists():
                continue
            own = f'10.201.{n}.10'
            text = subprocess.run(['docker', 'run', '--rm', '-v', f'{run_dir}:/r:ro', IMAGE, 'tcpdump', '-nn', '-r', f'/r/b{n}.pcap'],
                                  capture_output=True, text=True).stdout
            peers = Counter()
            names_asked = Counter()
            for line in text.splitlines():
                m = re.search(r' (In|Out|M|B|P)\s+IP (\d+\.\d+\.\d+\.\d+)\.(\d+) > (\d+\.\d+\.\d+\.\d+)\.(\d+): (\S+)', line)
                if not m:
                    continue
                direction, src, sport, dst, dport, proto = m.groups()
                proto = 'tcp' if proto.startswith('Flags') else 'udp' if proto in ('UDP,',) or 'UDP' in line else proto.rstrip(',')
                if src == dst == '127.0.0.1':
                    continue  # Chrome's own loopback (DevTools)
                if 'port 53' in line or dport == '53' or sport == '53':
                    q = re.search(r' (A|AAAA|HTTPS|SRV|PTR)\? (\S+)', line)
                    if q:
                        names_asked[q.group(2).rstrip('.')] += 1
                    continue
                if dport == '5353' or sport == '5353':
                    proto = 'mDNS'
                remote, rport = (dst, dport) if src == own else (src, sport)
                if src != own and dst != own:
                    continue
                if remote.startswith('127.'):
                    continue
                if remote in ROUTERS or remote in (SERVICE, RELAY):
                    rport = rport if remote in (SERVICE, RELAY) else '*'
                peers[(remote, rport, proto)] += 1
            addr_text = ', '.join(f'{ip}:{p} ({pr}, {c})' for (ip, p, pr), c in sorted(peers.items()))
            known = {SERVICE, RELAY, *ROUTERS, f'10.201.{n}.254', MDNS}
            other = sorted({ip for (ip, _, _) in peers if ip not in known})
            print(f"| `{name}` | b{n} | {addr_text or 'none'} | {', '.join(f'{k} ({v})' for k, v in names_asked.items()) or 'none'} | {', '.join(other) or 'no'} |")


def main(argv):
    if argv and argv[0] in ('-h', '--help'):
        print(__doc__.strip())
        return 0
    args = [a for a in argv if not a.startswith('--')]
    results = Path(args[0] if args else Path.home() / 'tmp/watch-measure/results').expanduser()
    only = None
    if '--runs' in argv:
        only = argv[argv.index('--runs') + 1].split(',')
        args = [a for a in args if a != argv[argv.index('--runs') + 1]]
        results = Path(args[0] if args else Path.home() / 'tmp/watch-measure/results').expanduser()
    names = sorted(d.name for d in results.iterdir() if (d / 'run.json').exists() and (only is None or d.name in only))
    runs = {}
    print(f'## Part 1 results ({results})')
    for name in names:
        runs[name] = run_table(results / name)
    step2(results, runs)
    if '--no-census' not in argv:
        census(results, [n for n in names if runs[n][0]['route'] == 'C'])
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
