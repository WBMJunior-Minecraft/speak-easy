#!/usr/bin/env bash
# Speak Easy next to plain Minecraft (26.4 unless a version is given: run-mixed-servers.sh 26.2), with no GPU (same setup as run-client-xvfb.sh):
#   1. Speak Easy on a plain server without the mod (MixedServersClientTest.onVanillaServer).
#   2. A plain player, "Bob", on a Speak Easy server next to a Speak Easy player. Bob is a
#      real unmodded game on a second virtual screen; this script types for him with xdotool.
# Needs xvfb, xdotool and imagemagick. Results land in fabric/build/mixed/: the test log, the
# plain server's log, Bob's log, and a screenshot of Bob's chat (bob-chat.png).
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
out=$root/fabric/build/mixed
rm -rf "$out" && mkdir -p "$out"
if [ -d /usr/lib/jvm/java-25-openjdk-amd64 ]; then export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64; fi
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
loom=${GRADLE_USER_HOME:-$HOME/.gradle}/caches/fabric-loom
mc=${1:-26.4}

# Plain Minecraft's jars, from the copies Loom downloaded.
(cd "$root" && ./gradlew -q -I scripts/plain-classpath.gradle -Pmc="$mc" :fabric:printPlainClasspath -PplainClasspathOut="$out/plain-cp.txt")
client_cp="$loom/$mc/minecraft-client.jar:$(cat "$out/plain-cp.txt")"
asset_index=$(ls "$loom/assets/indexes" | grep "^$mc-" | sed 's/\.json$//' | tail -1)

pids=()
cleanup() { for p in "${pids[@]}"; do kill "$p" 2>/dev/null || true; done; }
trap cleanup EXIT

# 1. A plain server on port 25601.
srv=$out/plain-server
mkdir -p "$srv"
echo "eula=true" > "$srv/eula.txt"
printf "online-mode=false\nserver-port=25601\nenforce-secure-profile=false\nspawn-protection=0\nwhite-list=false\nenforce-whitelist=false\n" > "$srv/server.properties"
(cd "$srv" && exec "$java" -Xmx1G -jar "$loom/$mc/minecraft-server.jar" nogui > "$out/plain-server.log" 2>&1) &
pids+=($!)
for _ in $(seq 120); do grep -q 'Done (' "$out/plain-server.log" 2>/dev/null && break; sleep 1; done

# 2. The Speak Easy client tests, told where the plain server is and that Bob is coming.
(cd "$root" && SE_TEST_VANILLA_SERVER=localhost:25601 SE_TEST_VANILLA_PLAYER=1 bash scripts/run-client-xvfb.sh -Pmc="$mc" > "$out/client-test.log" 2>&1) &
test_pid=$!
wait_for() { for _ in $(seq "${2:-600}"); do grep -q "$1" "$out/client-test.log" 2>/dev/null && return 0; kill -0 "$test_pid" 2>/dev/null || return 1; sleep 1; done; return 1; }

# 3. Bob: plain Minecraft on its own virtual screen, joining the test's Speak Easy server.
wait_for "MIXED: ready for Bob" 900
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe SDL_VIDEO_FORCE_EGL=1
Xvfb :79 -screen 0 1280x720x24 +extension GLX +render -noreset > /dev/null 2>&1 &
pids+=($!)
sleep 2
bob=$out/bob
mkdir -p "$bob"
printf "onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\njoinedFirstServer:true\n" > "$bob/options.txt"
(DISPLAY=:79 exec "$java" -Xmx1500M -cp "$client_cp" net.minecraft.client.main.Main --username Bob --version "$mc" \
    --gameDir "$bob" --assetsDir "$loom/assets" --assetIndex "$asset_index" --accessToken 0 \
    --quickPlayMultiplayer localhost:25565 > "$out/bob.log" 2>&1) &
pids+=($!)

say() {
    local w
    w=$(DISPLAY=:79 xdotool search --name "Minecraft" | head -1)
    DISPLAY=:79 xdotool windowfocus "$w" 2>/dev/null || true
    DISPLAY=:79 xdotool key t; sleep 1
    DISPLAY=:79 xdotool type --delay 40 "$1"; sleep 0.3
    DISPLAY=:79 xdotool key Return; sleep 2
}

wait_for "MIXED: Bob can talk" 300
sleep 5
say "@Player0 hi from plain Minecraft :heart:"
wait_for "MIXED: Bob can join the channel" 120
sleep 3
say "/ch join mixed"
say "/ch talk mixed"
say "hello channel, Bob here"
say "/ch talk all"
say "/msg Player0 zorbleflax"
sleep 1
DISPLAY=:79 xdotool key t; sleep 2
DISPLAY=:79 import -window root "$out/bob-chat.png"
DISPLAY=:79 xdotool key Escape

wait "$test_pid" && status=0 || status=$?
grep -E "MIXED|mixed servers test passed|Client gametests failed|AssertionError" "$out/client-test.log" || true
# What Bob saw: the picture as text, the invite, the private message; never the channel talk
# from before he joined it.
grep "\[CHAT\]" "$out/bob.log" | sed 's/.*\[CHAT\] /Bob saw: /' || true
for want in "sent a picture" "invited you to" "whispers to you" "a word this server doesn't allow"; do
    grep -q "$want" "$out/bob.log" || { echo "Bob never saw: $want"; status=1; }
done
if grep -q "only channel members see this" "$out/bob.log"; then echo "Bob saw channel talk from before he joined"; status=1; fi
exit "$status"
