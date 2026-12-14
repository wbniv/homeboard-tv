#!/usr/bin/env bash
# Downloads videos from the WorldFoundryGDK channel (the owner's own, public) into artifacts/video-fixtures/real
# for the coverage matrix. Usage: dev/video-real-fixtures.sh [VIDEO_ID ...]   (default: the first test video)
# Uses the current yt-dlp from a private pip target, because the system copy goes stale within months and
# YouTube then answers 403. Rate-limited, one video at a time; never uses cookies or logins.
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,6p' "$0" | sed 's/^# \?//'; exit 0;; esac
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LIB="${YTLIB:-$ROOT/artifacts/video-fixtures/ytlib}"
OUT="$ROOT/artifacts/video-fixtures/real"
mkdir -p "$OUT"
[[ -d "$LIB/yt_dlp" ]] || python3 -m pip install -q --target "$LIB" -U "yt-dlp[default]"
ids=("$@"); [[ ${#ids[@]} -gt 0 ]] || ids=(TIk49kxEN4I)
for id in "${ids[@]}"; do
  [[ -s "$OUT/real_$id.mp4" ]] && { echo "have $id"; continue; }
  PYTHONPATH="$LIB" python3 -m yt_dlp --no-warnings --write-info-json --js-runtimes node --sleep-requests 1 \
    -f "bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]" --merge-output-format mp4 \
    -o "$OUT/real_%(id)s.%(ext)s" "https://www.youtube.com/watch?v=$id" || echo "FAILED $id" >&2
  sleep 2
done
