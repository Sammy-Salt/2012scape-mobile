#!/usr/bin/env bash
# Builds app_pojavlauncher/src/main/assets/singlerp/ from the desktop Single RS
# 2012 release: the world server + client (lowered to run on Java 17), the
# server's data/plugins, and the ~840 MB game cache.
#
#   scripts/prepare-singleplayer-assets.sh [EXTRACTED_BUNDLE_DIR]
#
# With no argument the Linux bundle is downloaded from the upstream release.
# Needs: python3, a JDK (javac) 17 or newer, and curl or gh for the download.
set -euo pipefail

UPSTREAM_REPO="${UPSTREAM_REPO:-kennethyork/single-rs-2012}"
UPSTREAM_TAG="${UPSTREAM_TAG:-v0.16.0}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app_pojavlauncher/src/main/assets/singlerp"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

BUNDLE="${1:-}"
if [ -z "$BUNDLE" ]; then
    echo "==> Downloading the desktop bundle from $UPSTREAM_REPO@$UPSTREAM_TAG"
    asset="Single-RS-2012-${UPSTREAM_TAG}-linux-x64.tar.gz"
    curl -fL --retry 3 -o "$WORK/bundle.tar.gz" \
        "https://github.com/$UPSTREAM_REPO/releases/download/$UPSTREAM_TAG/$asset"
    mkdir "$WORK/bundle"
    # The bundled Java 24 runtime is not needed: the phone has its own Java 17.
    tar -xzf "$WORK/bundle.tar.gz" -C "$WORK/bundle" --strip-components=1 --exclude='*/runtime'
    rm "$WORK/bundle.tar.gz"
    BUNDLE="$WORK/bundle"
fi
for f in client.jar world/world-server.jar cache/main_file_cache.dat2; do
    [ -f "$BUNDLE/$f" ] || { echo "Missing $BUNDLE/$f -- is this the extracted desktop bundle?" >&2; exit 1; }
done

echo "==> Building the Java 17 stand-in for java.lang.MatchException"
mkdir -p "$WORK/compat/src/rs/compat" "$WORK/compat/out"
cat > "$WORK/compat/src/rs/compat/MatchException.java" <<'JAVA'
package rs.compat;

/** Stand-in for java.lang.MatchException (Java 21), which Java 17 lacks. */
public final class MatchException extends RuntimeException {
    public MatchException(String message, Throwable cause) {
        super(message, cause);
    }
}
JAVA
cp "$ROOT/scripts/compat/rs/compat/SPMain.java" "$WORK/compat/src/rs/compat/"
javac -source 8 -target 8 -nowarn -d "$WORK/compat/out" "$WORK/compat/src/rs/compat/"*.java

echo "==> Lowering the jars to Java 17"
rm -rf "$OUT"
mkdir -p "$OUT/cache"
# The client chooses its renderer from darkan.android, a property the world
# server also reads (to switch to its Android class scanner), so the two cannot
# share it. Give the client its own name; the launcher sets darkan.safemode.
python3 "$ROOT/scripts/downgrade_jar.py" "$BUNDLE/client.jar" "$OUT/client.jar" \
    --swap darkan.android=darkan.safemode
python3 "$ROOT/scripts/downgrade_jar.py" "$BUNDLE/world/world-server.jar" "$OUT/world-server.jar" \
    --add "$WORK/compat/out/rs/compat/MatchException.class=rs/compat/MatchException.class" \
    --add "$WORK/compat/out/rs/compat/SPMain.class=rs/compat/SPMain.class" \
    --add "$WORK/compat/out/rs/compat/SPMain\$ButtonFixQueue.class=rs/compat/SPMain\$ButtonFixQueue.class"

echo "==> Packing the server's data and plugins"
(cd "$BUNDLE/world" && python3 - "$OUT/world-files.zip" <<'PY'
import os, sys, zipfile
with zipfile.ZipFile(sys.argv[1], "w", zipfile.ZIP_DEFLATED) as z:
    for top in ("data", "plugins"):
        for dirpath, _, files in os.walk(top):
            for name in files:
                z.write(os.path.join(dirpath, name))
PY
)

echo "==> Copying the game cache"
cp "$BUNDLE"/cache/main_file_cache.* "$OUT/cache/"
# Pre-answered "first time playing / graphics setup" prompt (a client settings
# file written by choosing Leave Alone), so the phone goes straight to login.
cp "$ROOT/scripts/assets/preferences2.dat" "$OUT/cache/preferences2.dat"

echo "==> Writing the manifest"
(cd "$OUT" && find . -type f ! -name manifest.txt | sed 's|^\./||' | LC_ALL=C sort \
    | while read -r f; do printf '%s\t%s\n' "$(stat -c %s "$f")" "$f"; done > manifest.txt)
echo "$(wc -l < "$OUT/manifest.txt") files, $(du -sh "$OUT" | cut -f1) total in $OUT"
