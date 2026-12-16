#!/usr/bin/env bash
# Pulls the pictures ScreenshotTest saved on the emulator into android/screenshots,
# and prints each one as base64 between markers so it can be read from the job log too.
set -u
out=screenshots
mkdir -p "$out"
adb pull /sdcard/Android/data/com.yonatanariel.melodl/files/shots/. "$out" >/dev/null 2>&1 || { echo "No screenshots found"; exit 0; }
for f in "$out"/*.png; do
  [ -e "$f" ] || continue
  small="${f%.png}.jpg"
  if command -v convert >/dev/null; then convert "$f" -resize 540x -quality 85 "$small"; else cp "$f" "$small"; fi
  name=$(basename "$small")
  echo "SHOT-BEGIN $name"
  base64 -w 4000 "$small" | sed "s/^/SHOT $name /"
  echo "SHOT-END $name"
done
