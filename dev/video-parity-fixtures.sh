#!/usr/bin/env bash
# Generates the fixtures for the VLC parity extras hardware checks on Cast1: circle test cards (picture size), a chapter
# clip (chapters), a flash-and-beep clip (audio delay), a tagged MP3 with cover art and a FLAC without (audio-only screen),
# and a two-clip M3U (Verification step 1). See docs/plans/2026-12-11-video-vlc-parity-extras.md, Verification.
# Needs ffmpeg with libx264, libmp3lame and drawtext. Usage: dev/video-parity-fixtures.sh OUTDIR
set -euo pipefail
case "${1:-}" in -h|--help|"") echo "Usage: $0 OUTDIR"; exit 0;; esac
out=$1; mkdir -p "$out"; cd "$out"
q=(-hide_banner -loglevel error -y)
# Circle test cards: a circle on a grid, so a stretched picture shows as an ellipse. 4:3 and 2.35:1, 20 s, timecode burned in.
card() { ffmpeg "${q[@]}" -f lavfi -i "color=c=0x203040:s=$1:d=20:r=25" -f lavfi -i "sine=f=440:d=20" \
  -vf "geq=lum='if(lt(hypot(X-W/2,Y-H/2),H*0.4)*gt(hypot(X-W/2,Y-H/2),H*0.38),235,if(eq(mod(X,40),0)+eq(mod(Y,40),0),120,40))':cb=128:cr=128,drawtext=text='%{pts\:hms}':x=20:y=20:fontsize=36:fontcolor=white" \
  -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest "$2"; }
card 960x720 card_4x3.mp4
card 1128x480 card_235x1.mp4
# Four named chapters (0, 15, 30, 45 s) in a 60 s timecode clip, as MKV and MP4.
cat > chapters.txt <<'EOF'
;FFMETADATA1
[CHAPTER]
TIMEBASE=1/1000
START=0
END=15000
title=Opening
[CHAPTER]
TIMEBASE=1/1000
START=15000
END=30000
title=Arrival
[CHAPTER]
TIMEBASE=1/1000
START=30000
END=45000
title=The heist
[CHAPTER]
TIMEBASE=1/1000
START=45000
END=60000
title=Credits
EOF
ffmpeg "${q[@]}" -f lavfi -i "testsrc2=s=1280x720:r=25:d=60" -f lavfi -i "sine=f=330:d=60" -i chapters.txt -map 0 -map 1 -map_metadata 2 -map_chapters 2 \
  -vf "drawtext=text='%{pts\:hms}':x=40:y=40:fontsize=64:fontcolor=white:box=1:boxcolor=black" -c:v libx264 -pix_fmt yuv420p -c:a aac chapters.mkv
ffmpeg "${q[@]}" -i chapters.mkv -map 0 -c copy chapters.mp4
# Flash and beep once a second, for audio delay: a white frame and a 1 kHz blip together at every whole second.
ffmpeg "${q[@]}" -f lavfi -i "color=c=black:s=1280x720:r=25:d=30" -f lavfi -i "sine=f=1000:d=30" \
  -vf "drawbox=c=white:t=fill:enable='lt(mod(t,1),0.08)',drawtext=text='%{pts\:hms}':x=40:y=40:fontsize=48:fontcolor=gray" \
  -af "volume=enable='gte(mod(t,1),0.08)':volume=0" -c:v libx264 -pix_fmt yuv420p -c:a aac sync_flash_beep.mp4
# Audio only: an MP3 with tags and embedded cover art, and a FLAC with tags and no art.
ffmpeg "${q[@]}" -f lavfi -i "color=c=0xE8A33D:s=600x600:d=1" -frames:v 1 cover.png
ffmpeg "${q[@]}" -f lavfi -i "sine=f=523:d=40" -i cover.png -map 0 -map 1 -c:a libmp3lame -b:a 128k -c:v png -id3v2_version 3 \
  -metadata title="Sunday Morning Market" -metadata artist="Bangkok Brass Collective" -metadata album="Field Recordings, Vol. 2" -metadata track="3/12" \
  -metadata:s:v title="Album cover" -metadata:s:v comment="Cover (front)" -disposition:v attached_pic audio_art.mp3
ffmpeg "${q[@]}" -f lavfi -i "sine=f=392:d=40" -ac 2 -ar 44100 -c:a flac -metadata title="ลมหนาว (Cold Wind)" -metadata artist="Bangkok Brass Collective" audio_noart.flac
# Step 1 (informational): a two-clip M3U next to two clips.
ffmpeg "${q[@]}" -f lavfi -i "testsrc2=s=640x360:r=25:d=8" -f lavfi -i "sine=f=440:d=8" -c:v libx264 -pix_fmt yuv420p -c:a aac clip_a.mp4
ffmpeg "${q[@]}" -f lavfi -i "testsrc2=s=640x360:r=25:d=8" -f lavfi -i "sine=f=660:d=8" -c:v libx264 -pix_fmt yuv420p -c:a aac clip_b.mp4
printf '#EXTM3U\n#EXTINF:8,Clip A\nclip_a.mp4\n#EXTINF:8,Clip B\nclip_b.mp4\n' > two.m3u
ls -l
