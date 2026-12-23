#!/usr/bin/env bash
# A real client with no GPU: Xvfb + Mesa llvmpipe (OpenGL on the CPU). Good for crashes, mixin failures and screenshots.
#   scripts/run-client-xvfb.sh            Fabric
#   scripts/run-client-xvfb.sh neoforge   NeoForge
set -euo pipefail
loader=${1:-fabric}
root=$(cd "$(dirname "$0")/.." && pwd)
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe

run="$root/$loader/build/run/clientTest"
mkdir -p "$run"
printf 'onboardAccessibility:false\npauseOnLostFocus:false\nguiScale:2\ntutorialStep:none\nnarrator:0\nrenderDistance:5\nsoundCategory_master:0.0\n' > "$run/options.txt"

cd "$root"
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew ":$loader:runClientTest" --console=plain
echo "Screenshots: $loader/build/run/clientTest/screenshots/"
