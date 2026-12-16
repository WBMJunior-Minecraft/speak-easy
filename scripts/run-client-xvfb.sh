#!/usr/bin/env bash
# Client correctness tests with no GPU: Xvfb + Mesa llvmpipe (OpenGL 4.5 on the CPU).
# Frame times here measure the CPU rasterizer, not the game, so treat them as meaningless.
# What this run is good for: crashes, mixin failures and screenshots of the chat box.
#   scripts/run-client-xvfb.sh            runs the Fabric client gametests
#
# Why the settings:
# - Minecraft 26.4 opens its window through SDL3 and asks for an sRGB-capable framebuffer.
#   Xvfb's GLX has no sRGB visuals, so plain GLX fails with "Couldn't find matching GLX visual".
#   SDL_VIDEO_FORCE_EGL=1 makes SDL use Mesa's EGL, which has them.
# - Vulkan is tried first and fails ("No Vulkan capable devices") because the game skips
#   CPU devices like lavapipe. That failure is expected; the game then uses OpenGL.
# - NeoForge has no client gametest runner, so client tests run on Fabric only.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
# Loom 1.19 needs Java 25; use this machine's if it has one where Debian puts it.
if [ -d /usr/lib/jvm/java-25-openjdk-amd64 ]; then export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64; fi
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe SDL_VIDEO_FORCE_EGL=1

display=${SE_XVFB_DISPLAY:-:77}
started=""
sock=/tmp/.X11-unix/X${display#:}
# A socket left by an Xvfb that died (for example after the machine restarted) is not a display.
if [ -S "$sock" ] && ! xdpyinfo -display "$display" >/dev/null 2>&1 && ! pgrep -f "Xvfb $display" >/dev/null; then
  rm -f "$sock" "/tmp/.X${display#:}-lock"
fi
if [ ! -S "$sock" ]; then
  Xvfb "$display" -screen 0 1280x720x24 +extension GLX +render -noreset >/dev/null 2>&1 &
  started=$!
  for _ in $(seq 50); do [ -S "$sock" ] && break; sleep 0.1; done
fi
cleanup() { [ -n "$started" ] && kill "$started" 2>/dev/null || true; }
trap cleanup EXIT


cd "$root"
DISPLAY=$display bash gradlew :fabric:runClientGameTest --console=plain "$@"
echo "Screenshots: fabric/build/run/clientGameTest/screenshots/"
