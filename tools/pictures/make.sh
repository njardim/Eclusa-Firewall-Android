#!/usr/bin/env bash
# Makes the pictures again: those of the README and of the store, and the icons in docs/icons.png.
#
# The app draws its own screens, so they are what a phone shows. If nothing has changed, neither do the
# files: "git status" shows what did. The app needs Java 21 and the Android SDK, and the phones around
# the screens need Node with Playwright (Chromium), Python with Pillow, and the font Inter.
set -euo pipefail
cd "$(dirname "$0")/../.."
dir=$PWD/app/build/pictures
rm -rf "$dir"
mkdir -p "$dir/final"

[ "$(fc-match -f '%{family}' Inter)" = Inter ] || { echo "The font Inter is not installed" >&2; exit 1; }
node tools/pictures/icons.js "$dir"
./gradlew -Ppictures testDebugUnitTest --rerun --tests '*PicturesTest' --console=plain -q
node tools/pictures/pictures.js "$dir"
python3 tools/pictures/save.py "$dir"
git status --short docs metadata
