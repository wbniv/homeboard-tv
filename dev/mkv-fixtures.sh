#!/usr/bin/env bash
# Generates the MKV conversion fixtures: the track layouts real MKV files carry, each
# with a sync marker (a white frame and a 1 kHz beep together, every 5 s) so a
# converted copy can be checked for audio/video drift.
#
#   launcher/app/src/test/resources/mkv-fixtures/  tiny 1 s clips, committed, read by
#                                                  MkvPreparationFixturesTest
#   launcher/app/src/test/resources/codec-fixtures/  the same tiny clips copied into MP4,
#                                                  committed, read by VideoCodecsTest
#   artifacts/mkv-fixtures/                        30 s 640x360 clips and two 22-minute
#                                                  clips (AAC, E-AC-3), not committed, for
#                                                  the host checks and the Pixel's timing
#
# Every fixture is synthetic (ffmpeg lavfi); none is copied from a real video.
# Needs ffmpeg and ffprobe on the host. See docs/testing/2026-12-18-nest-mkv-conversion.md.
set -euo pipefail

usage() {
  cat <<'EOF'
usage: dev/mkv-fixtures.sh [--tiny] [--samples] [--long] [--clean]

  --tiny     the committed 1 s clips under launcher/app/src/test/resources/mkv-fixtures,
             and MP4 copies of four of them under .../codec-fixtures
  --samples  30 s 640x360 clips under artifacts/mkv-fixtures
  --long     two 22-minute clips under artifacts/mkv-fixtures: H.264+AAC and H.264+E-AC-3 5.1
  --clean    delete what the chosen sets would write first
With no set named, all three are written. Existing files are kept unless --clean.
Needs ffmpeg and ffprobe.
EOF
}

TINY=0 SAMPLES=0 LONG=0 CLEAN=0
for arg in "$@"; do
  case "$arg" in
    -h|--help) usage; exit 0 ;;
    --tiny) TINY=1 ;;
    --samples) SAMPLES=1 ;;
    --long) LONG=1 ;;
    --clean) CLEAN=1 ;;
    *) usage >&2; exit 2 ;;
  esac
done
(( TINY + SAMPLES + LONG == 0 )) && { TINY=1; SAMPLES=1; LONG=1; }
command -v ffmpeg >/dev/null || { echo "ffmpeg not found" >&2; exit 1; }
command -v ffprobe >/dev/null || { echo "ffprobe not found" >&2; exit 1; }

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TINY_DIR="$ROOT/launcher/app/src/test/resources/mkv-fixtures"
ART_DIR="$ROOT/artifacts/mkv-fixtures"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
log() { printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }

# bitexact keeps encoder version strings out of the committed bytes.
F=(ffmpeg -y -hide_banner -loglevel error -nostdin -fflags +bitexact)
BX=(-flags:v +bitexact -flags:a +bitexact)
x264=(-c:v libx264 -preset veryfast -pix_fmt yuv420p)   # veryfast keeps x264's B-frames, as real files have
x265=(-c:v libx265 -preset veryfast -pix_fmt yuv420p -x265-params log-level=error)

# Inputs: picture with a white flash for one frame every 5 s; tone that beeps 100 ms every 5 s.
video() { # size rate seconds
  echo "testsrc2=size=$1:rate=$2:duration=$3,drawbox=enable='lt(mod(t,5),1/$2)':color=white:t=fill"
}
beep() { # seconds [frequency]
  echo "sine=frequency=${2:-1000}:sample_rate=48000:duration=$1,volume=enable='gte(mod(t,5),0.1)':volume=0"
}

cat > "$TMP/en.srt" <<'SRT'
1
00:00:00,200 --> 00:00:00,900
English subtitle line
SRT
cat > "$TMP/en.ass" <<'ASS'
[Script Info]
ScriptType: v4.00+
PlayResX: 640
PlayResY: 360

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Fixture Sans,28,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,1,0,2,10,10,10,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
Dialogue: 0,0:00:00.20,0:00:00.90,Default,,0,0,0,,{\b1}Styled subtitle line
ASS
# Not a real font: the bytes only stand in for the attachment real ASS releases carry.
printf 'fixture font placeholder\n' > "$TMP/FixtureSans.ttf"

# Manifest columns: "expect" is MkvPlan's answer (its toString) on a phone with Dolby decoders, as the
# Pixel 8 Pro has (REMUX, CONVERT, or REFUSE and the reason it names); "declared" is the
# Matroska TrackType of each track; "android" is what Android's Matroska extractor exposes
# (media/module/extractors/mkv/MatroskaExtractor.cpp skips A_AC3, A_EAC3, A_DTS and every
# subtitle track). The picture is ffmpeg input 0 and the beep input 1.
fixture() { # dir size rate seconds name expect declared android reason -- extra-inputs... -- output-args...
  local dir="$1" size="$2" rate="$3" secs="$4" name="$5" expect="$6" declared="$7" android="$8" reason="$9"; shift 10
  local inputs=() out=()
  while (( $# )) && [[ "$1" != -- ]]; do inputs+=("$1"); shift; done
  shift
  out=("$@")
  if [[ ! -s "$dir/$name" ]]; then
    "${F[@]}" -f lavfi -i "$(video "$size" "$rate" "$secs")" -f lavfi -i "$(beep "$secs")" "${inputs[@]}" \
      "${out[@]}" "${BX[@]}" -t "$secs" "$dir/$name"
  fi
  printf '%s\t%s\t%s\t%s\t%s\n' "$name" "$expect" "$declared" "$android" "$reason" >> "$dir/manifest.tsv"
  log "ok $dir/$name"
}

write_set() { # dir size rate seconds
  local d="$1" s="$2" r="$3" t="$4"
  (( CLEAN )) && rm -f "$d"/*.mkv "$d/manifest.tsv"
  mkdir -p "$d"
  printf 'name\texpect\tdeclared\tandroid\treason\n' > "$d/manifest.tsv"
  fixture "$d" "$s" "$r" "$t" h264_aac.mkv REMUX "video audio" "video/avc audio/mp4a-latm" "one H.264 and one AAC track" -- -- \
    -map 0:v -map 1:a "${x264[@]}" -c:a aac -b:a 96k
  fixture "$d" "$s" "$r" "$t" h264_ac3.mkv CONVERT "video audio" "video/avc" "AC-3 audio: Android drops the track; converted with the phone's decoder" -- -- \
    -map 0:v -map 1:a "${x264[@]}" -c:a ac3 -ac 6 -b:a 384k
  fixture "$d" "$s" "$r" "$t" h264_eac3.mkv CONVERT "video audio" "video/avc" "E-AC-3 audio: Android drops the track; converted with the phone's decoder" -- -- \
    -map 0:v -map 1:a "${x264[@]}" -c:a eac3 -ac 6 -b:a 256k
  # ffmpeg's DTS encoder is experimental (-strict -2); the stream is still a real DTS core.
  fixture "$d" "$s" "$r" "$t" h264_dts.mkv "REFUSE AUDIO_CODEC DTS" "video audio" "video/avc" "DTS audio: Android drops the track, and phones have no DTS decoder" -- -- \
    -map 0:v -map 1:a "${x264[@]}" -c:a dca -strict -2 -ac 6 -b:a 768k
  fixture "$d" "$s" "$r" "$t" hevc_aac.mkv "REFUSE VIDEO_CODEC H.265" "video audio" "video/hevc audio/mp4a-latm" "HEVC video is not H.264" -- -- \
    -map 0:v -map 1:a "${x265[@]}" -c:a aac -b:a 96k
  fixture "$d" "$s" "$r" "$t" h264_aac_2audio.mkv "REFUSE AUDIO_TRACKS 2" "video audio audio" "video/avc audio/mp4a-latm audio/mp4a-latm" "two audio tracks" -- \
    -f lavfi -i "$(beep "$t" 500)" -- \
    -map 0:v -map 1:a -map 2:a "${x264[@]}" -c:a aac -b:a 96k \
    -metadata:s:a:0 language=eng -metadata:s:a:1 language=jpn -disposition:a:0 default -disposition:a:1 0
  fixture "$d" "$s" "$r" "$t" h264_aac_srt.mkv "REFUSE SUBTITLES" "video audio subtitle" "video/avc audio/mp4a-latm" "an SRT subtitle track: Android hides it" -- \
    -i "$TMP/en.srt" -- \
    -map 0:v -map 1:a -map 2 "${x264[@]}" -c:a aac -b:a 96k -c:s srt -metadata:s:s:0 language=eng
  fixture "$d" "$s" "$r" "$t" h264_aac_ass_font.mkv "REFUSE SUBTITLES" "video audio subtitle" "video/avc audio/mp4a-latm" "an ASS subtitle track and a font attachment: Android hides the subtitle" -- \
    -i "$TMP/en.ass" -- \
    -map 0:v -map 1:a -map 2 "${x264[@]}" -c:a aac -b:a 96k -c:s ass -metadata:s:s:0 language=eng \
    -attach "$TMP/FixtureSans.ttf" -metadata:s:t mimetype=font/ttf
  # A Matroska file written to a pipe, as OBS and live recorders do: the Segment and
  # Clusters have unknown sizes and there are no Cues.
  if [[ ! -s "$d/h264_aac_live.mkv" ]]; then
    "${F[@]}" -f lavfi -i "$(video "$s" "$r" "$t")" -f lavfi -i "$(beep "$t")" -map 0:v -map 1:a \
      "${x264[@]}" -c:a aac -b:a 96k "${BX[@]}" -t "$t" -f matroska - > "$d/h264_aac_live.mkv"
  fi
  printf '%s\t%s\t%s\t%s\t%s\n' h264_aac_live.mkv REMUX "video audio" "video/avc audio/mp4a-latm" "written to a pipe: unknown-size Segment, no Cues" >> "$d/manifest.tsv"
  log "ok $d/h264_aac_live.mkv"
}

# The same streams in MP4 (no re-encoding), for the codec reader: H.264, H.265, AAC, AC-3, E-AC-3.
write_mp4s() { # from to
  local from="$1" to="$2" name
  (( CLEAN )) && rm -f "$to"/*.mp4
  mkdir -p "$to"
  for name in h264_aac h264_ac3 h264_eac3 hevc_aac; do
    if [[ ! -s "$to/$name.mp4" ]]; then
      local tag=()
      [[ "$name" == hevc_* ]] && tag=(-tag:v hvc1)   # hvc1, as phones and Apple write H.265
      "${F[@]}" -i "$from/$name.mkv" -map 0 -c copy "${tag[@]}" -movflags +faststart "$to/$name.mp4"
    fi
    log "ok $to/$name.mp4"
  done
}

if (( TINY )); then write_set "$TINY_DIR" 96x54 10 1; write_mp4s "$TINY_DIR" "$ROOT/launcher/app/src/test/resources/codec-fixtures"; fi
if (( SAMPLES )); then write_set "$ART_DIR" 640x360 25 30; fi
if (( LONG )); then
  mkdir -p "$ART_DIR"
  (( CLEAN )) && rm -f "$ART_DIR/long_h264_aac.mkv" "$ART_DIR/long_h264_eac3.mkv"
  if [[ ! -s "$ART_DIR/long_h264_aac.mkv" ]]; then
    # 22 minutes: past the 20-minute mark, enough samples for a moov of about a megabyte.
    "${F[@]}" -f lavfi -i "$(video 320x180 25 1320)" -f lavfi -i "$(beep 1320)" -map 0:v -map 1:a \
      "${x264[@]}" -crf 32 -c:a aac -b:a 64k "${BX[@]}" -t 1320 "$ART_DIR/long_h264_aac.mkv"
  fi
  # The same 22 minutes with E-AC-3 5.1, as Will's films have: the conversion's time per minute of video (plan step 4).
  if [[ ! -s "$ART_DIR/long_h264_eac3.mkv" ]]; then
    "${F[@]}" -f lavfi -i "$(video 320x180 25 1320)" -f lavfi -i "$(beep 1320)" -map 0:v -map 1:a \
      "${x264[@]}" -crf 32 -c:a eac3 -ac 6 -b:a 256k "${BX[@]}" -t 1320 "$ART_DIR/long_h264_eac3.mkv"
  fi
  {
    printf '%s\t%s\t%s\t%s\t%s\n' long_h264_aac.mkv REMUX "video audio" "video/avc audio/mp4a-latm" "22 minutes"
    printf '%s\t%s\t%s\t%s\t%s\n' long_h264_eac3.mkv CONVERT "video audio" "video/avc" "22 minutes, E-AC-3 5.1"
  } > "$ART_DIR/long.tsv"
  log "ok $ART_DIR/long_h264_aac.mkv"
  log "ok $ART_DIR/long_h264_eac3.mkv"
fi
