#!/usr/bin/env bash
# Runs the probe's test service under Cloudflare's local runtime (wrangler dev, i.e. workerd) inside the probe image.
# Assembles the page with the pinned WebTorrent bundle, then serves on 0.0.0.0:8787. Local R2 and Durable Objects
# live under /data. ICE_SERVERS (JSON) is handed to pages through /config. Prints wrangler's "Ready on" line when up.
# Usage (inside the probe image): net/service.sh
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,5p' "$0" | sed 's/^# //'; exit 0 ;; esac
cd /opt/watch/service
mkdir -p public
cp ../page/* public/
cp ../node_modules/webtorrent/dist/webtorrent.min.js ../node_modules/webtorrent/dist/sw.min.js public/
exec ../node_modules/.bin/wrangler dev --ip 0.0.0.0 --port 8787 --persist-to /data \
  --var "ICE_SERVERS:${ICE_SERVERS:-[]}" --show-interactive-dev-session=false --log-level info
