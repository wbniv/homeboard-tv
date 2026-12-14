#!/usr/bin/env bash
# Generates the video coverage fixtures: short clips with a visible timecode and a tone
# across containers, codecs, audio formats, subtitles and a resolution ladder.
#   artifacts/video-fixtures/assets  copied into the debug APK (never the release APK)
#   artifacts/video-fixtures/serve   the same files plus HLS, for HTTP URL tests
# Needs ffmpeg and ffprobe on the host. Output is not committed.
set -euo pipefail
usage() { echo "usage: dev/video-fixtures.sh [--clean]   (writes artifacts/video-fixtures; needs ffmpeg)"; }
case "${1:-}" in -h|--help) usage; exit 0;; esac
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$ROOT/artifacts/video-fixtures"
CLEAN=0; [[ "${1:-}" == "--clean" ]] && { CLEAN=1; rm -rf "$OUT"; }
command -v ffmpeg >/dev/null || { echo "ffmpeg not found" >&2; exit 1; }
A="$OUT/assets"; S="$OUT/serve"; T="$OUT/tmp"
mkdir -p "$A" "$S" "$T"
F=(ffmpeg -y -hide_banner -loglevel error -nostdin)
V() { echo "testsrc2=size=${1:-320x180}:rate=${2:-25}:duration=3"; }   # picture shows time and frame count
TONE() { echo "sine=frequency=${1:-440}:sample_rate=48000:duration=3"; }
printf 'name\tcontainer\tvideo\taudio\tsubtitles\texpect\n' > "$A/manifest.tsv"
row() { printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$@" >> "$A/manifest.tsv"; }

cat > "$T/en.srt" <<'SRT'
1
00:00:00,500 --> 00:00:02,500
English subtitle line
SRT
cat > "$T/es.ass" <<'ASS'
[Script Info]
ScriptType: v4.00+
PlayResX: 320
PlayResY: 180

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Arial,18,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,1,0,2,10,10,10,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
Dialogue: 0,0:00:00.50,0:00:02.50,Default,,0,0,0,,Linea de subtitulo
ASS

enc() { # name container video audio subtitles expect -- ffmpeg-args...
  local name="$1" cont="$2" vid="$3" aud="$4" subs="$5" expect="$6"; shift 7
  [[ -s "$A/$name" ]] || "${F[@]}" "$@" "$A/$name"   # an existing file is kept; --clean rebuilds everything
  row "$name" "$cont" "$vid" "$aud" "$subs" "$expect"; echo "ok $name"
}
x264=(-c:v libx264 -preset veryfast -pix_fmt yuv420p)

enc mp4_h264_aac.mp4 mp4 h264 aac - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a aac -shortest
enc mkv_hevc_aac_2audio_srt_ass.mkv matroska hevc "aac+aac" "srt+ass" play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE 440)" -f lavfi -i "$(TONE 880)" -i "$T/en.srt" -i "$T/es.ass" \
  -map 0:v -map 1:a -map 2:a -map 3 -map 4 -c:v libx265 -preset veryfast -pix_fmt yuv420p -tag:v hvc1 -c:a aac -c:s copy -metadata:s:a:0 language=eng -metadata:s:a:1 language=spa -metadata:s:s:0 language=eng -metadata:s:s:1 language=spa -shortest
enc webm_vp9_opus.webm webm vp9 opus - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v libvpx-vp9 -b:v 0 -crf 40 -deadline realtime -cpu-used 8 -c:a libopus -shortest
enc webm_vp8_vorbis.webm webm vp8 vorbis - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v libvpx -b:v 300k -c:a libvorbis -shortest
enc mkv_av1_opus.mkv matroska av1 opus - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v libsvtav1 -preset 10 -crf 45 -c:a libopus -shortest
enc avi_mpeg4_mp3.avi avi mpeg4-part2 mp3 - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v mpeg4 -vtag xvid -q:v 6 -c:a libmp3lame -shortest
enc avi_msmpeg4v3_mp3.avi avi msmpeg4v3 mp3 - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v msmpeg4 -q:v 6 -c:a libmp3lame -shortest
enc wmv_wmv2_wma.wmv asf wmv2 wmav2 - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v wmv2 -q:v 6 -c:a wmav2 -shortest
enc mpg_mpeg2_ac3.mpg mpeg-ps mpeg2 ac3 - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v mpeg2video -q:v 6 -c:a ac3 -shortest
enc ts_h264_aac.ts mpegts h264 aac - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a aac -shortest
enc ts_mpeg2_mp2.ts mpegts mpeg2 mp2 - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v mpeg2video -q:v 6 -c:a mp2 -shortest
enc flv_h264_aac.flv flv h264 aac - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a aac -shortest
enc ogv_theora_vorbis.ogv ogg theora vorbis - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v libtheora -q:v 5 -c:a libvorbis -shortest
enc 3gp_mpeg4_aac.3gp 3gp mpeg4-part2 aac - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v mpeg4 -q:v 6 -c:a aac -shortest
enc mov_prores_pcm.mov mov prores pcm - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" -c:v prores_ks -profile:v 0 -c:a pcm_s16le -shortest
enc mkv_h264_ac3.mkv matroska h264 ac3 - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a ac3 -shortest
enc mkv_h264_eac3.mkv matroska h264 eac3 - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a eac3 -shortest
enc mkv_h264_dts.mkv matroska h264 dts - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a dca -strict -2 -b:a 768k -shortest
enc mkv_h264_flac.mkv matroska h264 flac - play -- -f lavfi -i "$(V)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a flac -shortest
enc mp4_h264_interlaced.mp4 mp4 h264-interlaced aac - play -- -f lavfi -i "$(V 320x180 50)" -f lavfi -i "$(TONE)" -vf tinterlace=interleave_top -flags +ilme+ildct -c:v libx264 -preset veryfast -pix_fmt yuv420p -c:a aac -shortest
enc audio_only_flac.flac flac - flac - play -- -f lavfi -i "$(TONE)" -c:a flac
enc audio_only_mp3.mp3 mp3 - mp3 - play -- -f lavfi -i "$(TONE)" -c:a libmp3lame
enc audio_only_opus.ogg ogg - opus - play -- -f lavfi -i "$(TONE)" -c:a libopus

# Resolution ladder. "heavy" marks sizes Cast1 (1080p Chromecast HD) is not expected to decode smoothly.
for res in 1280x720:720p:play 1920x1080:1080p:play 3840x2160:2160p:heavy; do
  IFS=: read -r size label expect <<<"$res"
  # Ladder clips are 1.5 s (2160p also at a high CRF): they are for the "heavy" row, and the debug APK must stay under the
  # coordinator's 64 MiB upload limit.
  len=(-t 1.5); crf=30; [[ "$label" == 2160p ]] && crf=40
  enc "ladder_h264_${label}.mp4" mp4 "h264-$label" aac - "$expect" -- -f lavfi -i "$(V "$size")" -f lavfi -i "$(TONE)" "${x264[@]}" -crf "$crf" -c:a aac -shortest "${len[@]}"
  enc "ladder_hevc_${label}.mkv" matroska "hevc-$label" aac - "$expect" -- -f lavfi -i "$(V "$size")" -f lavfi -i "$(TONE)" -c:v libx265 -preset veryfast -crf "$((crf + 2))" -pix_fmt yuv420p -c:a aac -shortest "${len[@]}"
  enc "ladder_vp9_${label}.webm" webm "vp9-$label" opus - "$expect" -- -f lavfi -i "$(V "$size")" -f lavfi -i "$(TONE)" -c:v libvpx-vp9 -b:v 0 -crf "$((crf + 10))" -deadline realtime -cpu-used 8 -row-mt 1 -c:a libopus -shortest "${len[@]}"
done
enc ladder_h264_1080p60.mp4 mp4 h264-1080p60 aac - play -- -f lavfi -i "$(V 1920x1080 60)" -f lavfi -i "$(TONE)" "${x264[@]}" -crf 30 -c:a aac -shortest -t 1.5
enc ladder_hevc10_2160p.mp4 mp4 hevc-main10-2160p aac - heavy -- -f lavfi -i "$(V 3840x2160)" -f lavfi -i "$(TONE)" -c:v libx265 -preset veryfast -crf 42 -pix_fmt yuv420p10le -profile:v main10 -tag:v hvc1 -c:a aac -shortest -t 1.5

# New for the video widget with visualizers (docs/plans/2026-12-10-video-widget-with-visualizers.md). The oracle files carry
# signals with a known answer, so the Spectrum analyzer and Oscilloscope can be checked numerically. All "play".
V30() { echo "testsrc2=size=${1:-320x240}:rate=25:duration=${2:-30}"; }
sin() { echo "sine=frequency=$1:sample_rate=${2:-48000}:duration=${3:-30}"; }
ox=(-c:v libx264 -preset veryfast -pix_fmt yuv420p -crf 35)
oracle() { # name video audio -- ffmpeg args...
  local name="$1" vid="$2" aud="$3"; shift 4
  [[ -s "$A/$name" ]] || "${F[@]}" "$@" "$A/$name"
  row "$name" "${name##*.}" "$vid" "$aud" - play; echo "ok $name"
}
# the primary oracle: left 440 Hz, right 880 Hz, burned-in timecode
oracle oracle_stereo_440_880.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 440)" -f lavfi -i "$(sin 880)" \
  -filter_complex "[1:a][2:a]amerge=inputs=2[a]" -map 0:v -map "[a]" "${ox[@]}" -c:a aac -b:a 128k -shortest
oracle oracle_mono_1k.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 1000)" -af "pan=stereo|c0=c0|c1=c0" "${ox[@]}" -c:a aac -shortest
oracle oracle_sweep_20_20k.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "aevalsrc='sin(2*PI*20*30/log(1000)*(pow(1000,t/30)-1))':d=30:s=48000" \
  -af "pan=stereo|c0=c0|c1=c0" "${ox[@]}" -c:a aac -shortest
oracle oracle_steps.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 220 48000 5)" -f lavfi -i "$(sin 440 48000 5)" -f lavfi -i "$(sin 880 48000 5)" \
  -f lavfi -i "$(sin 1760 48000 5)" -filter_complex "[1:a][2:a][3:a][4:a]concat=n=4:v=0:a=1,aformat=channel_layouts=stereo[a]" -map 0:v -map "[a]" \
  "${ox[@]}" -c:a aac -t 20 -shortest
oracle oracle_silence_then_tone.mp4 h264 aac -- -f lavfi -i "$(V30 320x240 30)" -f lavfi -i "anullsrc=r=48000:cl=stereo:d=5" -f lavfi -i "$(sin 440 48000 25)" \
  -filter_complex "[2:a]aformat=channel_layouts=stereo[t];[1:a][t]concat=n=2:v=0:a=1[a]" -map 0:v -map "[a]" "${ox[@]}" -c:a aac -shortest
oracle oracle_square_100hz.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "aevalsrc='if(lt(mod(t*100,1),0.5),0.7,-0.7)':d=30:s=48000" \
  -af "pan=stereo|c0=c0|c1=c0" "${ox[@]}" -c:a aac -shortest
oracle oracle_click_train.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "aevalsrc='if(lt(mod(t,0.1),0.001),0.9,0)':d=30:s=48000" \
  -af "pan=stereo|c0=c0|c1=c0" "${ox[@]}" -c:a aac -shortest
oracle oracle_pink_noise.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "anoisesrc=color=pink:sample_rate=48000:amplitude=0.3:duration=30" \
  -af "pan=stereo|c0=c0|c1=c0" "${ox[@]}" -c:a aac -shortest
oracle oracle_full_scale.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "aevalsrc='sin(2*PI*1000*t)':d=30:s=48000" \
  -af "pan=stereo|c0=c0|c1=c0" "${ox[@]}" -c:a aac -shortest
oracle oracle_44k1.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 440 44100)" -f lavfi -i "$(sin 880 44100)" \
  -filter_complex "[1:a][2:a]amerge=inputs=2[a]" -map 0:v -map "[a]" "${ox[@]}" -c:a aac -ar 44100 -shortest
oracle oracle_96k.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 440 96000)" -f lavfi -i "$(sin 880 96000)" \
  -filter_complex "[1:a][2:a]amerge=inputs=2[a]" -map 0:v -map "[a]" "${ox[@]}" -c:a aac -ar 96000 -shortest
oracle oracle_51_surround.mp4 h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 220)" -f lavfi -i "$(sin 330)" -f lavfi -i "$(sin 440)" \
  -f lavfi -i "$(sin 550)" -f lavfi -i "$(sin 660)" -f lavfi -i "$(sin 80)" -filter_complex "[1:a][2:a][3:a][6:a][4:a][5:a]amerge=inputs=6,channelmap=channel_layout=5.1[a]" \
  -map 0:v -map "[a]" "${ox[@]}" -c:a aac -b:a 256k -shortest
oracle oracle_two_audio_tracks.mkv h264 "aac+aac" -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 440)" -f lavfi -i "$(sin 880)" \
  -map 0:v -map 1:a -map 2:a "${ox[@]}" -c:a aac -metadata:s:a:0 language=eng -metadata:s:a:0 title="440 Hz" -metadata:s:a:1 language=spa -metadata:s:a:1 title="880 Hz" -shortest
for fmt in "flac:-c:a flac" "mp3:-c:a libmp3lame" "opus:-c:a libopus"; do
  ext="${fmt%%:*}"; enc="${fmt#*:}"; n="oracle_stereo_440_880.$ext"
  [[ "$ext" == opus ]] && n="oracle_stereo_440_880.ogg"
  [[ -s "$A/$n" ]] || "${F[@]}" -f lavfi -i "$(sin 440)" -f lavfi -i "$(sin 880)" -filter_complex "[0:a][1:a]amerge=inputs=2[a]" -map "[a]" $enc "$A/$n"
  row "$n" "${n##*.}" - "${ext}" - play; echo "ok $n"
done
# layout: shapes and sizes the tile must letterbox
lay() { local name="$1" size="$2" vid="$3"; oracle "$name" "$vid" aac -- -f lavfi -i "$(V30 "$size" 4)" -f lavfi -i "$(sin 440 48000 4)" "${ox[@]}" -c:a aac -shortest; }
lay layout_4x3_320x240.mp4 320x240 h264-4x3
lay layout_16x9_1280x720.mp4 1280x720 h264-16x9
lay layout_21x9_2560x1080.mp4 2560x1080 h264-21x9
lay layout_portrait_720x1280.mp4 720x1280 h264-portrait
lay layout_square_480.mp4 480x480 h264-square
lay layout_tiny_160x120.mp4 160x120 h264-tiny
# sync: a white flash and a 1 kHz beep together each second
oracle sync_flash_beep.mp4 h264 aac -- -f lavfi -i "color=c=black:s=320x240:r=25:d=30,geq=lum='if(lt(mod(T,1),0.08),235,16)':cb=128:cr=128" \
  -f lavfi -i "aevalsrc='if(lt(mod(t,1),0.08),sin(2*PI*1000*t)*0.8,0)':d=30:s=48000" -af "pan=stereo|c0=c0|c1=c0" "${ox[@]}" -c:a aac -shortest
oracle vfr_variable_framerate.mp4 h264 aac -- -f lavfi -i "$(V30 320x240 20)" -f lavfi -i "$(sin 440 48000 20)" -vf "select='not(eq(mod(n,3),1))'" -fps_mode vfr \
  "${ox[@]}" -c:a aac -shortest
# seeking: two minutes, index at the end and at the front, so range requests and seeks are real
oracle seek_moov_at_end_120s.mp4 h264 aac -- -f lavfi -i "$(V30 320x240 120)" -f lavfi -i "$(sin 440 48000 120)" "${ox[@]}" -c:a aac -b:a 64k -shortest
oracle seek_faststart_120s.mp4 h264 aac -- -f lavfi -i "$(V30 320x240 120)" -f lavfi -i "$(sin 440 48000 120)" "${ox[@]}" -c:a aac -b:a 64k -movflags +faststart -shortest
oracle stress_10min_240p.mp4 h264 aac -- -f lavfi -i "$(V30 320x240 600)" -f lavfi -i "$(sin 440 48000 600)" "${ox[@]}" -crf 40 -c:a aac -b:a 48k -shortest

# Subtitles that last the whole clip, so a single frame can show whether they are drawn (player screen, 11 December).
python3 - "$T" <<'PY'
import sys
t=sys.argv[1]
open(t+'/always.srt','w').write("1\n00:00:00,000 --> 00:00:30,000\nSUBTITLE LINE ONE\nSecond line of the subtitle\n")
open(t+'/always.ass','w').write("""[Script Info]
ScriptType: v4.00+
PlayResX: 320
PlayResY: 240

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Arial,22,&H0000FFFF,&H000000FF,&H00000000,&H00000000,-1,0,0,0,100,100,0,0,1,2,0,2,10,10,20,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
Dialogue: 0,0:00:00.00,0:00:30.00,Default,,0,0,0,,ASS STYLED SUBTITLE
""")
PY
oracle sub_always_on_srt.mkv h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 440)" -i "$T/always.srt" -map 0:v -map 1:a -map 2 "${ox[@]}" -c:a aac -c:s srt -metadata:s:s:0 language=eng -shortest
oracle sub_always_on_ass.mkv h264 aac -- -f lavfi -i "$(V30)" -f lavfi -i "$(sin 440)" -i "$T/always.ass" -map 0:v -map 1:a -map 2 "${ox[@]}" -c:a aac -c:s ass -metadata:s:s:0 language=eng -shortest
cp "$T/always.srt" "$A/../serve/external_subtitle_en.srt" 2>/dev/null || true
# A flat-colour clip: any subtitle text stands out against it, so a captured frame can be checked by counting bright pixels.
oracle sub_static_srt.mkv h264 aac -- -f lavfi -i "color=c=0x203040:s=320x240:r=25:d=30" -f lavfi -i "$(sin 440)" -i "$T/always.srt" -map 0:v -map 1:a -map 2 "${ox[@]}" -c:a aac -c:s srt -metadata:s:s:0 language=eng -shortest

# Mangled files. "partial" = the recoverable part should play; "broken" = nothing playable.
junk() { head -c "$1" < <(yes 'GARBAGE-BYTES-NOT-MEDIA'); }       # deterministic noise (no pipe: yes dies of SIGPIPE)
cut_to() { head -c "$(( $(stat -c %s "$1") * $2 / 100 + ${3:-0} ))" "$1" > "$A/$4"; }
mangled() { row "$1" "$2" "$3" "$4" - "$5"; echo "ok $1"; }
# A: cut off early (an unfinished download or a dropped recording)
"${F[@]}" -f lavfi -i "$(V 320x180 25)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a aac -movflags +faststart -shortest "$T/faststart.mp4"
cut_to "$T/faststart.mp4" 60 0 mangled_mp4_faststart_truncated.mp4; mangled mangled_mp4_faststart_truncated.mp4 mp4 h264 aac partial
"${F[@]}" -f lavfi -i "$(V 320x180 25)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a aac -movflags frag_keyframe+empty_moov+default_base_moof -shortest "$T/frag.mp4"
cut_to "$T/frag.mp4" 60 0 mangled_mp4_fragmented_truncated.mp4; mangled mangled_mp4_fragmented_truncated.mp4 mp4 h264 aac partial
cut_to "$A/mkv_h264_flac.mkv" 60 0 mangled_mkv_truncated.mkv; mangled mangled_mkv_truncated.mkv matroska h264 flac partial
cut_to "$A/ts_h264_aac.ts" 60 77 mangled_ts_truncated_mid_packet.ts; mangled mangled_ts_truncated_mid_packet.ts mpegts h264 aac partial
cut_to "$A/avi_mpeg4_mp3.avi" 85 0 mangled_avi_missing_index.avi; mangled mangled_avi_missing_index.avi avi mpeg4-part2 mp3 partial
# B: damage in the middle
cp "$A/mkv_h264_flac.mkv" "$A/mangled_mkv_corrupt_middle.mkv"
mid=$(( $(stat -c %s "$A/mkv_h264_flac.mkv") / 2 )); junk 6144 | dd of="$A/mangled_mkv_corrupt_middle.mkv" bs=1 seek="$mid" conv=notrunc status=none
mangled mangled_mkv_corrupt_middle.mkv matroska h264 flac partial
cp "$A/ts_h264_aac.ts" "$A/mangled_ts_zeroed_gap.ts"
mid=$(( $(stat -c %s "$A/ts_h264_aac.ts") / 2 / 188 * 188 )); head -c 20000 < /dev/zero | dd of="$A/mangled_ts_zeroed_gap.ts" bs=1 seek="$mid" conv=notrunc status=none
mangled mangled_ts_zeroed_gap.ts mpegts h264 aac partial
# C: junk at the front, wrong extension, raw streams with no container
{ junk 3072; cat "$A/audio_only_mp3.mp3"; } > "$A/mangled_mp3_junk_prefix.mp3"; mangled mangled_mp3_junk_prefix.mp3 mp3 - mp3 partial
{ junk 4000; cat "$A/ts_h264_aac.ts"; } > "$A/mangled_ts_junk_prefix.ts"; mangled mangled_ts_junk_prefix.ts mpegts h264 aac partial
cp "$A/mp4_h264_aac.mp4" "$A/mangled_mp4_named_avi.avi"; mangled mangled_mp4_named_avi.avi mp4 h264 aac partial
cp "$A/mkv_h264_flac.mkv" "$A/mangled_mkv_named_mp4.mp4"; mangled mangled_mkv_named_mp4.mp4 matroska h264 flac partial
"${F[@]}" -i "$A/mp4_h264_aac.mp4" -c:v copy -an -bsf:v h264_mp4toannexb -f h264 "$A/raw_h264.h264"; row raw_h264.h264 raw h264 - - play
"${F[@]}" -i "$A/mp4_h264_aac.mp4" -vn -c:a copy -f adts "$A/raw_aac.aac"; row raw_aac.aac adts - aac - play
"${F[@]}" -i "$A/mkv_h264_ac3.mkv" -vn -c:a copy -f ac3 "$A/raw_ac3.ac3"; row raw_ac3.ac3 ac3 - ac3 - play
# D: timestamps that jump (two recordings joined end to end)
"${F[@]}" -f lavfi -i "$(V 320x180 25)" -f lavfi -i "$(TONE 880)" "${x264[@]}" -c:a aac -shortest -f mpegts "$T/second.ts"
cat "$A/ts_h264_aac.ts" "$T/second.ts" > "$A/mangled_ts_timestamp_jump.ts"; mangled mangled_ts_timestamp_jump.ts mpegts h264 aac partial
# E: nothing playable. An MP4 without its index (cut before the end) and files that are not media.
cut_to "$A/mp4_h264_aac.mp4" 33 0 broken_no_index.mp4; mangled broken_no_index.mp4 mp4 h264 aac broken
echo "This is a text file, not a video." > "$A/broken_not_media.mp4"; mangled broken_not_media.mp4 - - - broken
: > "$A/broken_empty.mp4"; mangled broken_empty.mp4 - - - broken

# Real footage the owner supplied (docs/testing/2026-12-10-video-player.md): any file in artifacts/video-fixtures/real
# is copied into the fixtures and listed as "play". Fetch the WorldFoundryGDK channel videos with dev/video-real-fixtures.sh.
if compgen -G "$OUT/real/*" >/dev/null; then
  for f in "$OUT"/real/*; do
    [[ -f "$f" ]] || continue
    [[ "$f" == *.info.json ]] && continue
    n="$(basename "$f")"; cp "$f" "$A/$n"
    vc=$(ffprobe -v error -select_streams v:0 -show_entries stream=codec_name -of csv=p=0 "$f" 2>/dev/null | head -1 || true)
    ac=$(ffprobe -v error -select_streams a:0 -show_entries stream=codec_name -of csv=p=0 "$f" 2>/dev/null | head -1 || true)
    row "$n" "${n##*.}" "${vc:--}" "${ac:--}" - play; echo "ok $n (real)"
  done
fi

# What an HTTP server shows for URL tests, including an HLS rendition.
cp -a "$A/." "$S/"
mkdir -p "$S/hls"
"${F[@]}" -f lavfi -i "$(V 640x360)" -f lavfi -i "$(TONE)" "${x264[@]}" -c:a aac -shortest -f hls -hls_time 1 -hls_playlist_type vod "$S/hls/launch.m3u8"
echo "ok hls/launch.m3u8"

if command -v ffprobe >/dev/null; then
  : > "$OUT/ffprobe.txt"
  for f in "$A"/*; do
    [[ "$f" == *.tsv ]] && continue
    printf '%s\t' "$(basename "$f")" >> "$OUT/ffprobe.txt"
    ffprobe -v error -show_entries stream=codec_type,codec_name,width,height -of csv=p=0 "$f" 2>&1 | tr '\n' ' ' >> "$OUT/ffprobe.txt" || true
    echo >> "$OUT/ffprobe.txt"
  done
fi
rm -rf "$T"
du -sh "$A" "$S" | sed 's/^/size /'
