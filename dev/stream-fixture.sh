#!/usr/bin/env bash
# Generates the packaged test video for streaming checks (debug builds only): 10 minutes of H.264 and AAC with the time drawn large on
# the picture and a short beep every second, so a person or a captured frame can tell where each screen is and whether it has sound.
# Usage: dev/stream-fixture.sh [OUTPUT.mp4]
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,4p' "$0" | sed 's/^# //'; exit 0 ;; esac
cd "$(dirname "${BASH_SOURCE[0]}")/.."
out=${1:-launcher/app/src/debug/res/raw/stream_fixture.mp4}
mkdir -p "$(dirname "$out")"
ffmpeg -hide_banner -loglevel error -y \
  -f lavfi -i "color=c=0x101a23:s=640x360:r=10:d=600" \
  -f lavfi -i "aevalsrc='0.4*sin(2*PI*880*t)*lt(mod(t,1),0.08)':s=44100:d=600" \
  -vf "drawtext=font=Sans:text='%{pts\:hms}':fontsize=84:fontcolor=white:x=(w-text_w)/2:y=110,drawbox=x='mod(t\,60)/60*600':y=280:w=40:h=24:color=0x8fe3c7:t=fill" \
  -c:v libx264 -preset slow -crf 32 -profile:v main -pix_fmt yuv420p -g 20 -c:a aac -b:a 32k -ac 1 -movflags +faststart "$out"
ffprobe -v error -show_entries format=duration,size:stream=codec_name,width,height -of compact "$out"
