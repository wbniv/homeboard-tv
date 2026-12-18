#!/usr/bin/env bash
# Runs Part 1, steps 1-3, of docs/plans/2026-12-18-watch-together-measurements.md one after another (about three and a half hours),
# then the report. Each run is probes/watch/run.sh with the settings below; results go to ~/tmp/watch-measure/results.
#   step 1   routes A, B and C, four browsers, each 10 Mbit/s up, the index-at-end video, played to the end
#   step 1s  the same three routes with the index-at-start video, first 150 s only (time to first picture)
#   step 2   route C with the host at 10 Mbit/s and friends passing on nothing (1 Mbit/s link, refusing every
#            request), 2 Mbit/s or 5 Mbit/s up
#   step 3   route C with home 4 allowed to reach only the service and the relay: without the relay, then with it
#   step 2p  route C with friends only downloading, rarest piece first, as when the file spreads before the evening:
#            the case the design's best-possible table describes (host 10 with friends 0/2/5/10, host 5 and 20 with 5)
# Usage: probes/watch/part1.sh [RUN ...]   (default: all runs; names as in the list below, e.g. 2-c-share0)
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,12p' "$0" | sed 's/^# //'; exit 0 ;; esac
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
declare -A runs=(
  [1-a]='--route A --video end --cap 1500'
  [1-b]='--route B --video end --cap 1200'
  [1-c]='--route C --video end --cap 1200'
  [1s-a]='--route A --video start --cap 480'
  [1s-b]='--route B --video start --cap 150'
  [1s-c]='--route C --video start --cap 150'
  [2-c-share0]='--route C --friend-up 1 --share 0 --cap 2400'
  [2-c-up2]='--route C --friend-up 2 --cap 1800'
  [2-c-up5]='--route C --friend-up 5 --cap 1500'
  [3-c-blocked]='--route C --strict 4 --relay 0 --cap 720'
  [3-c-relay]='--route C --strict 4 --relay 1 --cap 1200'
  [3-c-blocked-shot]='--route C --strict 4 --relay 0 --cap 120'
  [2p-c-share0]='--route C --play 0 --friend-up 1 --share 0 --cap 1500'
  [2p-c-up2]='--route C --play 0 --friend-up 2 --cap 1200'
  [2p-c-up5]='--route C --play 0 --friend-up 5 --cap 900'
  [2p-c-up10]='--route C --play 0 --friend-up 10 --cap 900'
  [2p-c-h5-up5]='--route C --play 0 --host-up 5 --friend-up 5 --cap 1200'
  [2p-c-h20-up5]='--route C --play 0 --host-up 20 --friend-up 5 --cap 900'
)
order=(1-a 1-b 1-c 1s-a 1s-b 1s-c 2-c-share0 2-c-up2 2-c-up5 3-c-blocked 3-c-relay
       2p-c-share0 2p-c-up2 2p-c-up5 2p-c-up10 2p-c-h5-up5 2p-c-h20-up5)
(($#)) && order=("$@")
for name in "${order[@]}"; do
  [[ -n ${runs[$name]:-} ]] || { echo "unknown run $name" >&2; exit 64; }
  # shellcheck disable=SC2086
  "$here/run.sh" "$name" ${runs[$name]} || echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) run $name failed: $?"
done
python3 "$here/report.py" "$HOME/tmp/watch-measure/results"
