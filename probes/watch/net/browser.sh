#!/usr/bin/env bash
# One simulated viewer: routes through its home router (GATEWAY), records every packet header it sends or receives
# (all interfaces, loopback DNS included) to $RESULTS/$NAME.pcap for the address census, then runs the Chrome driver.
# Usage (inside the probe image, with NET_ADMIN and NET_RAW): net/browser.sh
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,4p' "$0" | sed 's/^# //'; exit 0 ;; esac
: "${NAME:?}" "${GATEWAY:?}" "${RESULTS:=/results}"
ip route replace default via "$GATEWAY"
tcpdump -i any -n -s 128 -Z root -w "$RESULTS/$NAME.pcap" 2>"$RESULTS/$NAME-tcpdump.log" &
dump=$!
# tcpdump says "listening on any" once its capture is open; wait for that line, not a guessed delay.
for _ in $(seq 100); do grep -q 'listening on' "$RESULTS/$NAME-tcpdump.log" && break; sleep 0.05; done
grep -q 'listening on' "$RESULTS/$NAME-tcpdump.log" || { echo "tcpdump did not start" >&2; exit 1; }
rc=0
node /opt/watch/driver/run.js || rc=$?
kill -INT "$dump"; wait "$dump" || true
exit "$rc"
