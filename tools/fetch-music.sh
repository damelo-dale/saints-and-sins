#!/usr/bin/env bash
# Downloads the tracks in tools/music-tracks.txt and converts each to Ogg Vorbis in run/corinthio/music/<faction>/.
# Already converted tracks are skipped. Usage: bash tools/fetch-music.sh
set -u
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FF="$(ls "$LOCALAPPDATA"/Microsoft/WinGet/Packages/Gyan.FFmpeg*/ffmpeg-*/bin/ffmpeg.exe 2>/dev/null | head -1)"
[ -z "$FF" ] && FF=ffmpeg
SRC="$ROOT/run/corinthio/music-src"; OUT="$ROOT/run/corinthio/music"
UA="SaintsAndSinsMod/0.1 (music fetch script)"
ok=0; bad=0
while IFS='|' read -r fac name url; do
  case "$fac" in ''|\#*) continue;; esac
  dst="$OUT/$fac/$name.ogg"
  [ -s "$dst" ] && { ok=$((ok+1)); continue; }
  mkdir -p "$SRC/$fac" "$OUT/$fac"
  hint=""; case "$url" in *#*) hint="${url#*#}"; url="${url%%#*}";; esac
  file="$SRC/$fac/$(basename "${url%%\?*}")"
  if [ ! -s "$file" ] && ! curl -sSfL --retry 2 -A "$UA" -o "$file" "$url"; then
    echo "FAILED download: $name"; rm -f "$file"; bad=$((bad+1)); continue
  fi
  in="$file"
  case "$file" in *.zip)
    xd="${file%.zip}"; mkdir -p "$xd"; /c/Windows/System32/tar.exe -xf "$(cygpath -w "$file")" -C "$(cygpath -w "$xd")"
    in="$(find "$xd" -type f \( -iname '*.ogg' -o -iname '*.mp3' -o -iname '*.wav' \) | grep -i -- "$hint" | sort | head -1)"
    [ -z "$in" ] && { echo "FAILED unzip: $name"; bad=$((bad+1)); continue; };;
  esac
  if "$FF" -nostdin -loglevel error -y -i "$(cygpath -w "$in")" -vn -map_metadata -1 -c:a libvorbis -q:a 4 "$(cygpath -w "$dst")"; then
    ok=$((ok+1)); echo "ok: $fac/$name"
  else
    echo "FAILED convert: $name"; rm -f "$dst"; bad=$((bad+1))
  fi
done < "$ROOT/tools/music-tracks.txt"
echo "done: $ok ok, $bad failed"
