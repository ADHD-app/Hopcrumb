#!/bin/bash
# scripts/make-ambient-loop.sh <src|brown> <start_s> <name> <extra_filters>
# 60 s seamless loop: trim 64 s, filter, normalise to -26 LUFS, crossfade the last 4 s into the first 4 s,
# then OGG Opus 64 kb/s (Android) and AAC 96 kb/s in .m4a (iOS).
set -euo pipefail
src=$1; start=$2; name=$3; extra=${4:-anull}
L=60; X=4; out=${OUT_DIR:-out}; mkdir -p $out
if [ "$src" = brown ]; then
  ffmpeg -hide_banner -loglevel error -y -f lavfi -i "anoisesrc=color=brown:amplitude=0.6:sample_rate=48000:seed=7,aformat=channel_layouts=stereo" -t $((L+X)) -af "$extra" -ar 48000 $out/$name.raw.wav
else
  ffmpeg -hide_banner -loglevel error -y -ss $start -t $((L+X)) -i $src -af "aresample=48000,aformat=channel_layouts=stereo,$extra" $out/$name.raw.wav
fi
ffmpeg -hide_banner -loglevel error -y -i $out/$name.raw.wav -af "loudnorm=I=-26:TP=-3:LRA=7" -ar 48000 $out/$name.norm.wav
ffmpeg -hide_banner -loglevel error -y -i $out/$name.norm.wav -filter_complex \
  "[0]asplit[a][b];[a]atrim=0:$L,asetpts=PTS-STARTPTS,afade=t=in:d=$X:curve=qsin[main];[b]atrim=$L:$((L+X)),asetpts=PTS-STARTPTS,afade=t=out:d=$X:curve=qsin,apad=whole_dur=$L[tail];[main][tail]amix=inputs=2:normalize=0:duration=first" \
  -ar 48000 $out/$name.loop.wav
ffmpeg -hide_banner -loglevel error -y -i $out/$name.loop.wav -c:a libopus -b:a 64k -application audio $out/$name.ogg
afconvert -f m4af -d aac -b 96000 $out/$name.loop.wav $out/$name.m4a
ls -la $out/$name.ogg $out/$name.m4a | awk '{print $5, $9}'
