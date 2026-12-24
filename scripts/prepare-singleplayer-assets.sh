#!/usr/bin/env bash
# Builds app_pojavlauncher/src/main/assets/singlerp/ from the desktop Single RS
# 2012 release: the world server + client (lowered to run on Java 17), the
# server's data/plugins, and the ~840 MB game cache.
#
#   scripts/prepare-singleplayer-assets.sh [EXTRACTED_BUNDLE_DIR]
#
# With no argument the Linux bundle is downloaded from the upstream release.
# Needs: python3, a JDK (javac) 17 or newer, Gradle 8.14.3, and curl or gh for the download.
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

echo "==> Building the patched Darkan client from the matching upstream source"
# The release bundle contains a prebuilt client.jar. Rasterizer changes must be
# compiled into that jar, so build the exact tagged client source and use its
# shaded jar while retaining the release bundle's server/cache/data.
curl -fL --retry 3 -o "$WORK/client-source.tar.gz" \
    "https://github.com/$UPSTREAM_REPO/archive/refs/tags/$UPSTREAM_TAG.tar.gz"
mkdir "$WORK/client-source"
tar -xzf "$WORK/client-source.tar.gz" -C "$WORK/client-source" --strip-components=1
CLIENT_SOURCE="$WORK/client-source/darkan-client"
[ -f "$CLIENT_SOURCE/build.gradle.kts" ] || { echo "Upstream client source layout changed" >&2; exit 1; }
python3 "$ROOT/scripts/patch-rasterizer.py" \
    "$CLIENT_SOURCE/src/main/java/com/rs/jagex/ChoppyItemFixClass.java"
# Multi-core span drawing (off unless the launcher passes -Ddarkan.rastthreads=N, a manual setting).
python3 "$ROOT/scripts/patch-rasterizer-mt.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
python3 "$ROOT/scripts/patch-texture-memo.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Optional GPU drawing through the client's own OpenGL renderer (only active with -Ddarkan.gpu=true, a manual setting).
python3 "$ROOT/scripts/patch-gpu.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Optional: skip the client's per-frame "CPU usage" sleep (only active with -Ddarkan.nosleep=true, a manual setting).
python3 "$ROOT/scripts/patch-cpusleep.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Offline client: drop the useless website bar at the top (Home/Forums/Support/Clans).
python3 "$ROOT/scripts/patch-hidebar.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Offline client: no crash when the water shader is unavailable (Graphics = High).
python3 "$ROOT/scripts/patch-shaderfallback.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Offline client: Min/Low/Mid graphics presets no longer shrink the Resizable game area.
python3 "$ROOT/scripts/patch-maxscreen.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Diagnostic: log what triggers a renderer rebuild (world map freeze investigation).
python3 "$ROOT/scripts/patch-toolkittrace.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Offline client: the world map no longer forces the software renderer (that froze the GPU view).
python3 "$ROOT/scripts/patch-worldmap-gl.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Offline client: optional auto-login (-Ddarkan.autologin) skips the login screen.
python3 "$ROOT/scripts/patch-autologin.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Offline client: web links no longer pop an invisible dialog that freezes the game.
python3 "$ROOT/scripts/patch-nobrowser.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
# Offline client: hint arrow lookup in cutscenes is bounds-checked (Major Nigel cutscene crash).
python3 "$ROOT/scripts/patch-hintarrow.py" "$CLIENT_SOURCE/src/main/java/com/rs/jagex"
(
    cd "$CLIENT_SOURCE"
    gradle --no-daemon clean shadowJar
)
PATCHED_CLIENT="$(find "$CLIENT_SOURCE/build/libs" -maxdepth 1 -type f -name '*-all.jar' -print -quit)"
[ -n "$PATCHED_CLIENT" ] || { echo "Patched client shadow JAR was not produced" >&2; exit 1; }
echo "Using patched client: $PATCHED_CLIENT"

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
cp "$ROOT/scripts/compat/rs/compat/SPMain.java" "$ROOT/scripts/compat/rs/compat/Profiler.java" "$ROOT/scripts/compat/rs/compat/GcWatch.java" "$ROOT/scripts/compat/rs/compat/CanvasRect.java" "$ROOT/scripts/compat/rs/compat/FreezeWatch.java" "$WORK/compat/src/rs/compat/"
javac -source 8 -target 8 -nowarn -d "$WORK/compat/out" "$WORK/compat/src/rs/compat/"*.java

echo "==> Lowering the jars to Java 17"
rm -rf "$OUT"
mkdir -p "$OUT/cache"
# The client chooses its renderer from darkan.android, a property the world
# server also reads (to switch to its Android class scanner), so the two cannot
# share it. Give the client its own name; the launcher sets darkan.safemode.
python3 "$ROOT/scripts/downgrade_jar.py" "$PATCHED_CLIENT" "$OUT/client.jar" \
    --swap darkan.android=darkan.safemode
# Everything compiled from scripts/compat goes into the server jar (MatchException, SPMain and its inner classes).
ADDS=()
for c in "$WORK"/compat/out/rs/compat/*.class; do
    ADDS+=(--add "$c=rs/compat/$(basename "$c")")
done
python3 "$ROOT/scripts/downgrade_jar.py" "$BUNDLE/world/world-server.jar" "$OUT/world-server.jar" "${ADDS[@]}"

echo "==> Replacing the Ollama bot chat with built-in phrase lists, adding Java town dialogue, dropping the Kotlin compiler"
# The bots only speak through a local LLM (Ollama), which a phone cannot run. scripts/server-patch holds a
# drop-in class with the same API that picks lines from phrase lists instead; it replaces the original.
mkdir -p "$WORK/patch"
javac --release 17 -proc:none -nowarn -cp "$OUT/world-server.jar" -d "$WORK/patch" \
    $(find "$ROOT/scripts/server-patch" -name '*.java')
python3 - "$OUT/world-server.jar" "$WORK/patch" <<'PY'
import os, shutil, sys, zipfile
jar, patch = sys.argv[1], sys.argv[2]
new = {}
for d, _, fs in os.walk(patch):
    for f in fs:
        full = os.path.join(d, f)
        new[os.path.relpath(full, patch).replace(os.sep, "/")] = full
OLD = "com/rs/game/content/world/npcs/SimulatedPlayerOllama"
tmp = jar + ".tmp"
with zipfile.ZipFile(jar) as zin, zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        n = item.filename
        # drop the old class and its inner classes, but keep SimulatedPlayerOllamaSettings
        if n == OLD + ".class" or n.startswith(OLD + "$") or n in new:
            continue
        # The embedded Kotlin compiler (~55 MB) is only used to run .plugin.kts scripts. The two scripts the
        # world shipped are plain Java now (TownsfolkDialogue), and the server skips scripts if it is missing.
        if n.startswith("org/jetbrains/kotlin/"):
            continue
        zout.writestr(item, zin.read(n))
    for n, full in new.items():
        zout.write(full, n)
shutil.move(tmp, jar)
print("patched", ", ".join(sorted(new)))
PY

# Extra NPC spawns the stock data lacks (Irena for Tourist Trap).
cp -r "$ROOT/scripts/assets/world-data/." "$BUNDLE/world/data/"

echo "==> Packing the server's data and plugins"
(cd "$BUNDLE/world" && python3 - "$OUT/world-files.zip" <<'PY'
import os, sys, zipfile
with zipfile.ZipFile(sys.argv[1], "w", zipfile.ZIP_DEFLATED) as z:
    for top in ("data", "plugins"):
        for dirpath, _, files in os.walk(top):
            for name in files:
                if name.endswith(".kts"):
                    continue  # scripts were replaced by compiled Java plugins; the Kotlin compiler is not shipped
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
