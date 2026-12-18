#!/usr/bin/env bash
# A simulated home router for the watch-together probe. It joins one home network (10.201.N.0/24) to the simulated
# internet (198.18.0.0/24), translates addresses like a home router (MASQUERADE: port-preserving, and it lets in only
# replies to what the home sent), limits the home's upload, adds a little delay each way, and logs its byte counters.
# Environment: NAME (for the log), UP_MBIT (upload limit), DELAY_MS (one way, each direction), STRICT=1 to let the home
# reach only the addresses in ALLOW (a home where direct connections are blocked), RESULTS (directory for the log).
# Prints "router ready" once configured; logs one JSON line a second to $RESULTS/$NAME-router.jsonl until stopped.
# Usage (inside the probe image, with NET_ADMIN): net/router.sh
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,8p' "$0" | sed 's/^# //'; exit 0 ;; esac
: "${NAME:?}" "${UP_MBIT:?}" "${DELAY_MS:=10}" "${STRICT:=0}" "${ALLOW:=}" "${RESULTS:=/results}"

wan=$(ip -o -4 addr show | awk '$4 ~ /^198\.18\./ {print $2}')
lan=$(ip -o -4 addr show | awk '$4 ~ /^10\.201\./ {print $2}')
[[ -n $wan && -n $lan ]] || { echo "router: missing an interface (wan=$wan lan=$lan)" >&2; exit 1; }

iptables -t nat -A POSTROUTING -o "$wan" -j MASQUERADE
# Like any home router, drop unsolicited packets from the internet to the router itself. Without this, a peer's early
# hole-punching packet is accepted locally, its conntrack entry is confirmed, and that entry then takes the port the
# home's own outgoing packet needs: MASQUERADE picks another port and the punch fails (seen 2026-12-18: every ICE check
# between homes went unanswered). A packet dropped here never gets its conntrack entry confirmed.
iptables -A INPUT -i "$wan" -m conntrack --ctstate ESTABLISHED,RELATED -j ACCEPT
iptables -A INPUT -i "$wan" -j DROP
if [[ $STRICT == 1 ]]; then
  iptables -P FORWARD DROP
  iptables -A FORWARD -m conntrack --ctstate ESTABLISHED,RELATED -j ACCEPT
  for ip in $ALLOW; do iptables -A FORWARD -i "$lan" -o "$wan" -d "$ip" -j ACCEPT; done
  iptables -A FORWARD -i "$lan" -j LOG --log-prefix "watch-blocked " 2>/dev/null || true
fi

# Upload: rate-limited, then delayed. Download: delayed only (the plan limits upload).
tc qdisc add dev "$wan" root handle 1: htb default 10
tc class add dev "$wan" parent 1: classid 1:10 htb rate "${UP_MBIT}mbit" ceil "${UP_MBIT}mbit" burst 15k
tc qdisc add dev "$wan" parent 1:10 handle 10: netem delay "${DELAY_MS}ms" limit 200
tc qdisc add dev "$lan" root netem delay "${DELAY_MS}ms" limit 2000

out="$RESULTS/$NAME-router.jsonl"
: > "$out"
echo "router ready name=$NAME wan=$wan lan=$lan up=${UP_MBIT}mbit delay=${DELAY_MS}ms strict=$STRICT allow=[$ALLOW]"
trap 'exit 0' TERM INT
while :; do
  printf '{"t":%s,"up":%s,"down":%s,"dropped":%s}\n' "$(date +%s%3N)" \
    "$(cat /sys/class/net/"$wan"/statistics/tx_bytes)" "$(cat /sys/class/net/"$wan"/statistics/rx_bytes)" \
    "$(iptables -L FORWARD -v -x -n 2>/dev/null | awk '/LOG/ {print $1; f=1} END {if (!f) print 0}')" >> "$out"
  sleep 1 & wait $!
done
