#!/usr/bin/env bash
# A local TURN and STUN server (coturn) standing in for Cloudflare's relay in Part 1. Listens on LISTEN_IP:3478 (UDP
# and TCP), relays from ports 49160-49260 on the same address, and accepts only TURN_USER/TURN_PASS, made up per run.
# Usage (inside the probe image): net/turn.sh
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,4p' "$0" | sed 's/^# //'; exit 0 ;; esac
: "${LISTEN_IP:?}" "${TURN_USER:?}" "${TURN_PASS:?}"
exec turnserver -n --listening-ip="$LISTEN_IP" --relay-ip="$LISTEN_IP" --listening-port=3478 \
  --min-port=49160 --max-port=49260 --lt-cred-mech --user="$TURN_USER:$TURN_PASS" --realm=watch.test \
  --fingerprint --no-tls --no-dtls --no-cli --log-file=stdout --simple-log --no-software-attribute
