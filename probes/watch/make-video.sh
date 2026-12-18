#!/usr/bin/env bash
# Generates the watch-together test video: 10 minutes of 1280x720 H.264 and AAC at about 5 Mbit/s, with the time drawn
# large on the picture and a short beep every second, so a captured frame shows where a player is and whether it has sound.
# Writes two versions to OUTDIR (default ~/tmp/watch-measure/video): watch-end.mp4 with the index (moov) at the end, as
# most recorders leave it, and watch-start.mp4 with it at the start. Moving pieces is what is measured, so the picture
# carries moving grain to make the encoder really spend about 5 Mbit/s rather than padding a still frame.
# Usage: probes/watch/make-video.sh [OUTDIR] [SECONDS]
set -euo pipefail
case "${1:-}" in -h|--help) sed -n '2,7p' "$0" | sed 's/^# //'; exit 0 ;; esac
out=${1:-$HOME/tmp/watch-measure/video}
secs=${2:-600}
mkdir -p "$out"
end="$out/watch-end.mp4" start="$out/watch-start.mp4"
ffmpeg -hide_banner -loglevel error -stats -y \
  -f lavfi -i "color=c=0x203040:s=1280x720:r=30:d=$secs" \
  -f lavfi -i "aevalsrc='0.4*sin(2*PI*880*t)*lt(mod(t,1),0.08)':s=48000:d=$secs" \
  -vf "noise=alls=18:allf=t,drawtext=font=Sans:text='%{pts\:hms}':fontsize=180:fontcolor=white:borderw=6:x=(w-text_w)/2:y=200,drawbox=x='mod(t\,60)/60*1200':y=560:w=80:h=48:color=0x8fe3c7:t=fill" \
  -c:v libx264 -preset veryfast -profile:v high -pix_fmt yuv420p -g 60 \
  -b:v 4800k -minrate 4800k -maxrate 4800k -bufsize 4800k -x264-params nal-hrd=cbr \
  -c:a aac -b:a 128k -ac 2 "$end"
ffmpeg -hide_banner -loglevel error -y -i "$end" -c copy -movflags +faststart "$start"
# Show where the index is in each file: the top-level boxes in order, with offsets.
python3 - "$end" "$start" <<'PY'
import struct, sys
for path in sys.argv[1:]:
    boxes, off = [], 0
    with open(path, 'rb') as f:
        while True:
            head = f.read(8)
            if len(head) < 8: break
            size, kind = struct.unpack('>I4s', head)
            if size == 1: size = struct.unpack('>Q', f.read(8))[0]
            boxes.append(f'{kind.decode()}@{off}')
            off += size; f.seek(off)
    print(path.rsplit('/', 1)[-1], ' '.join(boxes))
PY
ffprobe -v error -show_entries format=duration,size,bit_rate:stream=codec_name,width,height -of compact "$end"
