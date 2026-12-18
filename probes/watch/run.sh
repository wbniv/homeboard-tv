#!/usr/bin/env bash
# Runs one Part 1 measurement of docs/plans/2026-12-18-watch-together-measurements.md on this desktop, entirely in
# containers: the test service under wrangler dev (watch-svc), a local TURN/STUN server (watch-turn, standing in for
# Cloudflare's relay), and four simulated homes, each a router (watch-rN: NAT, upload limit, 10 ms each way) and a
# headless Chrome (watch-bN). Browser 1 is the host and has the file; browsers 2-4 are friends. The simulated internet
# (198.18.0.0/24) and the homes (10.201.N.0/24) are internal Docker networks, so nothing can reach the real internet.
# Results go to ~/tmp/watch-measure/results/LABEL; probes/watch/report.py turns them into tables.
# Every container and network is removed by name when the run ends.
#
# Usage: probes/watch/run.sh LABEL --route A|B|C [--video end|start] [--host-up MBIT] [--friend-up MBIT] [--share 0|1]
#                            [--strict HOME] [--relay 0|1] [--cap SECONDS] [--window SECONDS]
#                            [--play 0|1]
#   --strict N   home N may reach only the service and the relay (direct connections blocked)
#   --relay 1    pages get the local TURN server as well as STUN
#   --share 0    friends pass nothing on (route C)
#   --play 0     route C friends only download, rarest piece first (the file spreading before the evening)
set -euo pipefail
case "${1:-}" in -h|--help|'') sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;; esac
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
label=$1; shift
route=C video=end host_up=10 friend_up=10 share=1 strict=0 relay=0 cap=1800 window=90 play=1
while (($#)); do
  case $1 in
    --route) route=$2 ;; --video) video=$2 ;; --host-up) host_up=$2 ;; --friend-up) friend_up=$2 ;;
    --share) share=$2 ;; --strict) strict=$2 ;; --relay) relay=$2 ;; --cap) cap=$2 ;; --window) window=$2 ;; --play) play=$2 ;;
    *) echo "unknown option $1" >&2; exit 64 ;;
  esac
  shift 2
done

img=homeboard-watch-probe:part1
videodir=${WATCH_VIDEO_DIR:-$HOME/tmp/watch-measure/video}
res=$HOME/tmp/watch-measure/results/$label
room=$label
svc_ip=198.18.0.10 turn_ip=198.18.0.20
labels=(--label org.wbniv.project=homeboard-tv --label org.wbniv.purpose=watch-probe-part1 --label org.wbniv.source=homeboard-tv/probes/watch/run.sh)
log() { printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }

[[ -f $videodir/watch-$video.mp4 ]] || { echo "no $videodir/watch-$video.mp4: run probes/watch/make-video.sh" >&2; exit 1; }

teardown() {
  docker rm -f watch-b1 watch-b2 watch-b3 watch-b4 watch-r1 watch-r2 watch-r3 watch-r4 watch-svc watch-turn >/dev/null 2>&1 || true
  docker network rm watch-net watch-home1 watch-home2 watch-home3 watch-home4 >/dev/null 2>&1 || true
}

# Waits until a container's log shows a line, failing loudly if the container stops or the guard deadline passes.
wait_log() {
  local name=$1 pattern=$2 limit=$3
  local deadline=$((SECONDS + limit))
  # The signal is the log line; checking for it five times a second is not a guessed delay. grep reads to the end
  # (no -q): with pipefail, -q would make docker logs die of SIGPIPE on a long log and hide a line that is there.
  until docker logs "$name" 2>&1 | grep -- "$pattern" >/dev/null; do
    [[ $(docker inspect -f '{{.State.Running}}' "$name") == true && $SECONDS -lt $deadline ]] || break
    sleep 0.2
  done
  if ! docker logs "$name" 2>&1 | grep -- "$pattern" >/dev/null; then
    log "FAIL: $name did not print '$pattern' within ${limit}s"; docker logs --tail 30 "$name" >&2 || true; exit 1
  fi
}

teardown
trap teardown EXIT
rm -rf "$res"; mkdir -p "$res"
log "build $img"
docker build -q -t "$img" "$here" >/dev/null

docker network create --internal --subnet 198.18.0.0/24 watch-net >/dev/null
for n in 1 2 3 4; do docker network create --internal --subnet "10.201.$n.0/24" "watch-home$n" >/dev/null; done

turn_user=probe-$RANDOM turn_pass=$(head -c 12 /dev/urandom | base64 | tr -dc 'A-Za-z0-9')
ice='[{"urls":"stun:'$turn_ip':3478"}]'
if [[ $relay == 1 ]]; then
  ice='[{"urls":"stun:'$turn_ip':3478"},{"urls":["turn:'$turn_ip':3478?transport=udp","turn:'$turn_ip':3478?transport=tcp"],"username":"'$turn_user'","credential":"'$turn_pass'"}]'
fi
cat > "$res/run.json" <<EOF
{"label":"$label","route":"$route","video":"watch-$video.mp4","hostUpMbit":$host_up,"friendUpMbit":$friend_up,"share":$share,"strictHome":$strict,"relay":$relay,"play":$play,"capS":$cap,"windowS":$window,"started":"$(date -u +%Y-%m-%dT%H:%M:%SZ)","videoBytes":$(stat -c %s "$videodir/watch-$video.mp4")}
EOF

docker run -d --name watch-turn "${labels[@]}" --network watch-net --ip "$turn_ip" \
  -e LISTEN_IP="$turn_ip" -e TURN_USER="$turn_user" -e TURN_PASS="$turn_pass" "$img" net/turn.sh >/dev/null
docker run -d --name watch-svc "${labels[@]}" --network watch-net --ip "$svc_ip" --tmpfs /data:size=2g \
  -e ICE_SERVERS="$ice" "$img" net/service.sh >/dev/null
wait_log watch-turn 'Total General servers' 30
wait_log watch-svc 'Ready on' 120
log "service and relay up"

for n in 1 2 3 4; do
  up=$friend_up; [[ $n == 1 ]] && up=$host_up
  st=0; [[ $n == "$strict" ]] && st=1
  docker create --name "watch-r$n" "${labels[@]}" --network "watch-home$n" --ip "10.201.$n.254" \
    --cap-add NET_ADMIN --sysctl net.ipv4.ip_forward=1 -v "$res:/results" \
    -e NAME="h$n" -e UP_MBIT="$up" -e DELAY_MS=10 -e STRICT="$st" -e ALLOW="$svc_ip $turn_ip" "$img" net/router.sh >/dev/null
  docker network connect --ip "198.18.0.10$n" watch-net "watch-r$n"
  docker start "watch-r$n" >/dev/null
  wait_log "watch-r$n" 'router ready' 30
done
log "four homes up: host ${host_up} Mbit/s up, friends ${friend_up} Mbit/s up, strict home: $strict, relay: $relay"

for n in 1 2 3 4; do
  role=friend; [[ $n == 1 ]] && role=host
  docker run -d --name "watch-b$n" "${labels[@]}" --network "watch-home$n" --ip "10.201.$n.10" \
    --cap-add NET_ADMIN --cap-add NET_RAW --add-host "watch.test:$svc_ip" --shm-size 1g --memory 3g --ulimit core=0 \
    -v "$res:/results" -v "$videodir:/video:ro" \
    -e NAME="b$n" -e ROLE="$role" -e ROUTE="$route" -e ROOM="$room" -e FRIENDS=3 -e SHARE="$share" -e PLAY="$play" -e WINDOW_S="$window" \
    -e VIDEO="/video/watch-$video.mp4" -e GATEWAY="10.201.$n.254" -e CAP_S="$cap" -e SERVICE=http://watch.test:8787 \
    "$img" net/browser.sh >/dev/null
done
log "four browsers started; waiting for them to finish (cap ${cap}s each)"
codes=$(docker wait watch-b1 watch-b2 watch-b3 watch-b4 | tr '\n' ' ')
log "browser exit codes: $codes"
echo "$codes" > "$res/exit-codes.txt"

for c in watch-b1 watch-b2 watch-b3 watch-b4 watch-svc watch-turn; do docker logs "$c" > "$res/$c.log" 2>&1 || true; done
fetch() { docker exec watch-svc node -e "fetch('http://127.0.0.1:8787$1').then(r=>r.text()).then(t=>process.stdout.write(t))"; }
fetch "/b/$room/stats" > "$res/relay-stats.json" || true
fetch "/room/$room/tracker-log" > "$res/tracker-log.json" || true
for n in 1 2 3 4; do docker exec "watch-r$n" iptables -L FORWARD -v -x -n > "$res/h$n-iptables.txt" 2>&1 || true; done
log "results in $res"
