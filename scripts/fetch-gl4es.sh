#!/bin/sh
# Fetches the upstream gl4es sources used by the GPU drawing path into the NDK build tree (pinned commit).
set -e
DEST="$(dirname "$0")/../app_pojavlauncher/src/main/jni/gl4es_up"
COMMIT=806c808
rm -rf "$DEST"
git clone -q https://github.com/ptitSeb/gl4es "$DEST"
git -C "$DEST" checkout -q "$COMMIT"
rm -rf "$DEST/.git" "$DEST/tests" "$DEST/traces" "$DEST/media" "$DEST/debian"
