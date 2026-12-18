#!/bin/sh
# Run inside a disposable container with ffmpeg and ffprobe. No network needed.
set -eu
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
printf '1\n00:00:00,200 --> 00:00:01,700\nவணக்கம்\n\n' > Film.srt
ffmpeg -loglevel error -cpucount 1 \
    -f lavfi -i color=c=blue:s=1280x720:r=24:d=2 \
    -f lavfi -i sine=frequency=440:duration=2 \
    -f lavfi -i sine=frequency=220:duration=2 -i Film.srt \
    -map 0 -map 1 -map 2 -map 3 -c:v libx264 -threads 1 -preset ultrafast \
    -c:a aac -c:s mov_text -metadata:s:a:0 language=tam \
    -metadata:s:a:1 language=eng -metadata:s:s:0 language=tam Film.mp4
ffprobe -loglevel error -show_entries stream=codec_type,codec_name,height:stream_tags=language -of compact Film.mp4 > tracks
cat tracks
grep -q 'codec_type=video.*height=720' tracks
grep -q 'codec_type=audio.*language=tam' tracks
grep -q 'codec_type=audio.*language=eng' tracks
grep -q 'codec_type=subtitle.*language=tam' tracks
ffmpeg -loglevel error -cpucount 1 -i Film.mp4 -map 0:a:0 -map 0:v:0 -f null - -map 0:s:0 -c:s srt result.srt
grep -F 'வணக்கம்' result.srt
